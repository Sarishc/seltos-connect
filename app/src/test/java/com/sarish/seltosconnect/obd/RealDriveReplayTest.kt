package com.sarish.seltosconnect.obd

import com.sarish.seltosconnect.predict.FuelMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Plays a real recorded drive (ci/testdata/etios_drive_replay.csv: 15 minutes of a 1.5 L petrol
 * Toyota Etios from a cold start, carOBD dataset) through the simulated ELM327 and decodes every
 * reply with the app's own parser and maths, as the Live tab does. Checks the numbers that come out
 * match what the car's ECU recorded.
 */
class RealDriveReplayTest {
    private val csv = File("../ci/testdata/etios_drive_replay.csv").readText()
    private val replay = FakeElm327.Replay.parse(csv)
    private var now = 0L
    private val elm = FakeElm327(clock = { now }, replay = replay)

    private fun send(cmd: String): String {
        (cmd + "\r").forEach { elm.output.write(it.code) }
        val sb = StringBuilder()
        while (true) {
            val b = elm.input.read()
            if (b < 0 || b.toChar() == '>') break
            sb.append(b.toChar())
        }
        return sb.toString()
    }
    private fun pid(p: String) = ObdParser.dataBytes(send("01$p"), "01", p)

    @Test fun replayHasTheWholeDrive() {
        assertEquals(900, replay.samples.size)
        assertEquals(0.0, replay.samples.first().t, 0.0)
        assertEquals(899.0, replay.samples.last().t, 0.0)
    }

    @Test fun everyReadingDecodesToWhatTheCarRecorded() {
        for (s in listOf(0, 10, 60, 180, 300, 450, 600, 750, 899)) {
            now = s * 1000L
            val r = replay.samples[s]
            val rpm = pid("0C")!!.let { (it[0] * 256 + it[1]) / 4.0 }
            assertEquals("rpm at ${s}s", r.rpm!!, rpm, 0.13)
            assertEquals("speed at ${s}s", r.speed!!.toInt(), pid("0D")!![0])
            if (r.rpm >= 300) {   // the app reads these only with the engine running
                assertEquals("coolant at ${s}s", r.coolant!!.toInt(), pid("05")!![0] - 40)
                assertEquals("MAP at ${s}s", r.map!!.toInt(), pid("0B")!![0])
                assertEquals("intake air at ${s}s", r.iat!!.toInt(), pid("0F")!![0] - 40)
                assertEquals("load at ${s}s", r.load!!, pid("04")!![0] * 100 / 255.0, 0.5)
                assertEquals("throttle at ${s}s", r.throttle!!, pid("11")!![0] * 100 / 255.0, 0.5)
                assertEquals("fuel level at ${s}s", r.fuel!!, pid("2F")!![0] * 100 / 255.0, 0.5)
                assertEquals("short trim at ${s}s", r.stft!!, (pid("06")!![0] - 128) * 100 / 128.0, 0.8)
            }
            val v = ObdParser.voltage(send("ATRV"))
            assertNotNull(v); assertEquals("battery at ${s}s", r.volts!!, v!!, 0.06)
        }
    }

    @Test fun coldStartWarmsUpLikeTheRealEngine() {
        now = 6_000; val cold = pid("05")!![0] - 40
        now = 899_000; val warm = pid("05")!![0] - 40
        assertEquals(39, cold)
        assertTrue("warmed to $warm °C", warm in 80..95)
    }

    @Test fun noMafSoTheAppFallsBackToTheMapEstimate() {
        assertEquals("NO DATA", send("0110").trim())
        assertTrue(0x10 !in ObdParser.supportedPids(send("0100"), 0x00))
    }

    /** The fuel estimate the app shows (speed-density from MAP) over the real drive. */
    @Test fun fuelEstimateOverTheRealDriveIsPlausible() {
        var litres = 0.0; var km = 0.0
        for (s in replay.samples) {
            val rpm = s.rpm ?: 0.0
            if (rpm < 300) continue
            val air = FuelMath.mafFromMap(s.map!!, rpm, s.iat!!)
            litres += FuelMath.litresPerHourFromMaf(air) / 3600.0
            km += (s.speed ?: 0.0) / 3600.0
        }
        assertEquals(5.42, km, 0.05)
        val kmpl = km / litres
        assertTrue("estimated $kmpl km/l for a cold-start city drive", kmpl in 8.0..18.0)
    }

    @Test fun mafRecordingIsServedWhenPresent() {
        val ved = FakeElm327.Replay.parse(File("../ci/testdata/ved_trip_gps_obd.csv").readText())
        var t = 0L
        val e = FakeElm327(clock = { t }, replay = ved)
        t = 30_000
        fun s(c: String): String { (c + "\r").forEach { e.output.write(it.code) }
            val sb = StringBuilder(); while (true) { val b = e.input.read(); if (b < 0 || b.toChar() == '>') break; sb.append(b.toChar()) }; return sb.toString() }
        assertTrue(0x10 in ObdParser.supportedPids(s("0100"), 0x00))
        val maf = ObdParser.dataBytes(s("0110"), "01", "10")!!.let { (it[0] * 256 + it[1]) / 100.0 }
        assertEquals(ved.at(30.0).maf!!, maf, 0.01)
    }
}
