package com.sarish.seltosconnect.obd

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/**
 * A pretend ELM327 dongle for emulator and CI testing, used by debug builds only
 * (connect to [ADDRESS]). It answers the same AT and OBD-II commands as a real adapter,
 * so [ObdManager]'s full parse path runs, with a scripted drive:
 * engine off for 4 s, a crank, a short idle, then a gentle pull up to ~60 km/h.
 * Stored codes P0301 and P0420 and pending P0171 are present until mode 04 clears them.
 *
 * The scripted readings are invented: they say nothing about a real Seltos. A [Replay] of a
 * recorded drive (ci/testdata) can stand in for them; fault codes stay scripted either way.
 */
class FakeElm327(
    private val clock: () -> Long = System::currentTimeMillis,
    /** Optional recorded drive to play back instead of the scripted one (see [Replay]). */
    private val replay: Replay? = null,
    /** Playback speed for [replay]: 1.0 is real time. */
    private val replaySpeed: Double = 1.0,
) {

    private val t0 = clock()
    private val pending = StringBuilder()
    private val replies = ArrayDeque<Byte>()
    private val lock = Any()
    @Volatile private var closed = false
    private var cleared = false

    private val supported = setOf(0x01, 0x04, 0x05, 0x06, 0x07, 0x0B, 0x0C, 0x0D, 0x0F, 0x11, 0x20, 0x2F) +
        (if (replay?.hasMaf == true) setOf(0x10) else emptySet())

    /** The replay sample for "now", or null when playing the scripted drive. */
    private fun sample(): Replay.Sample? = replay?.at(seconds() * replaySpeed)

    val input: InputStream = object : InputStream() {
        override fun available(): Int = synchronized(lock) { replies.size }
        override fun read(): Int {
            val deadline = System.currentTimeMillis() + 3000
            while (true) {
                synchronized(lock) {
                    if (replies.isNotEmpty()) return replies.removeFirst().toInt() and 0xFF
                    if (closed) return -1
                }
                if (System.currentTimeMillis() > deadline) return -1
                Thread.sleep(5)
            }
        }
        override fun close() { closed = true }
    }

    val output: OutputStream = object : OutputStream() {
        override fun write(b: Int) {
            if (closed) throw IOException("Simulated dongle closed")
            val ch = b.toChar()
            if (ch == '\r') {
                val cmd = pending.toString().trim().uppercase().replace(" ", "")
                pending.clear()
                val reply = respond(cmd) + "\r\r>"
                synchronized(lock) { reply.toByteArray().forEach { replies.addLast(it) } }
            } else if (ch != '\n') {
                pending.append(ch)
            }
        }
        override fun close() { closed = true }
    }

    private fun seconds() = (clock() - t0) / 1000.0

    /** Engine speed for the scripted drive. */
    private fun rpm(): Int {
        sample()?.rpm?.let { return it.toInt() }
        val s = seconds()
        return when {
            s < 4 -> 0
            s < 5 -> 220                          // cranking
            s < 10 -> 780                         // warm idle
            else -> (1200 + speed() * 10).coerceAtMost(2400)
        }
    }

    private fun speed(): Int {
        sample()?.speed?.let { return it.toInt() }
        val s = seconds()
        return if (s < 10) 0 else ((s - 10) * 6).toInt().coerceAtMost(60)
    }

    private fun hex(vararg b: Int) = b.joinToString("") { "%02X".format(it and 0xFF) }

    private fun bitmap(base: Int): String {
        val bytes = IntArray(4)
        for (pid in supported) {
            val i = pid - base - 1
            if (i in 0..31) bytes[i / 8] = bytes[i / 8] or (1 shl (7 - i % 8))
        }
        return hex(*bytes)
    }

    private fun respond(cmd: String): String {
        if (cmd.startsWith("AT")) return when {
            cmd == "ATZ" -> "ELM327 v1.5"
            cmd == "ATRV" -> sample()?.volts?.let { "%.1fV".format(java.util.Locale.US, it) }
                ?: if (rpm() >= 300) "14.2V" else if (rpm() > 0) "10.7V" else "12.6V"
            cmd == "ATDPN" -> "A6"
            else -> "OK"
        }
        val engineOn = rpm() >= 300
        val r = sample()
        if (r != null) replayReply(cmd, r)?.let { return it }
        return when (cmd) {
            "0100" -> "4100" + bitmap(0x00)
            "0120" -> "4120" + bitmap(0x20)
            "0101" -> if (cleared) "4101" + hex(0x00, 0x07, 0xE5, 0x00) else "4101" + hex(0x82, 0x07, 0xE5, 0x00)
            "0104" -> "4104" + hex(if (engineOn) 90 else 0)
            "0105" -> "4105" + hex(88 + 40)
            "0106" -> "4106" + hex(128 + 3)
            "0107" -> "4107" + hex(128 + 2)
            "010B" -> "410B" + hex(if (engineOn) 45 else 100)
            "010C" -> rpm().let { "410C" + hex((it * 4) shr 8, (it * 4) and 0xFF) }
            "010D" -> "410D" + hex(speed())
            "010F" -> "410F" + hex(35 + 40)
            "0111" -> "4111" + hex(if (speed() in 1..59) 51 else 0)
            "012F" -> "412F" + hex(158)
            "03" -> if (cleared) "4300" else "4302" + "0301" + "0420"
            "07" -> if (cleared) "4700" else "4701" + "0171"
            "04" -> { cleared = true; "44" }
            else -> "NO DATA"
        }
    }

    /** Mode 01 replies from a recorded sample, encoded the way a car's ECU would send them. */
    private fun replayReply(cmd: String, r: Replay.Sample): String? {
        fun pct(v: Double) = (v * 255 / 100).toInt().coerceIn(0, 255)
        fun trim(v: Double) = (v * 128 / 100 + 128).toInt().coerceIn(0, 255)
        return when (cmd) {
            // engine speed is sent in quarter-rpm steps, so keep the recording's fraction
            "010C" -> r.rpm?.let { Math.round(it * 4).toInt().let { v -> "410C" + hex(v shr 8, v and 0xFF) } }
            "0104" -> r.load?.let { "4104" + hex(pct(it)) }
            "0105" -> r.coolant?.let { "4105" + hex(it.toInt() + 40) }
            "0106" -> r.stft?.let { "4106" + hex(trim(it)) }
            "0107" -> r.ltft?.let { "4107" + hex(trim(it)) }
            "010B" -> r.map?.let { "410B" + hex(it.toInt()) }
            "010F" -> r.iat?.let { "410F" + hex(it.toInt() + 40) }
            "0110" -> r.maf?.let { (it * 100).toInt().let { v -> "4110" + hex(v shr 8, v and 0xFF) } }
            "0111" -> r.throttle?.let { "4111" + hex(pct(it)) }
            "012F" -> r.fuel?.let { "412F" + hex(pct(it)) }
            else -> null
        }
    }

    /**
     * A recorded drive: one row per sample, columns by name (t_s, rpm, speed, throttle, load,
     * coolant, map, iat, volts, fuel, stft, ltft, maf); blank cells mean "not recorded" and fall
     * back to the scripted values. Plays once and then holds the last sample.
     */
    class Replay(val samples: List<Sample>) {
        data class Sample(
            val t: Double, val rpm: Double?, val speed: Double?, val throttle: Double?, val load: Double?,
            val coolant: Double?, val map: Double?, val iat: Double?, val volts: Double?, val fuel: Double?,
            val stft: Double?, val ltft: Double?, val maf: Double?,
        )

        val hasMaf = samples.any { it.maf != null }

        fun at(t: Double): Sample {
            var lo = 0; var hi = samples.size - 1
            while (lo < hi) { val mid = (lo + hi + 1) / 2; if (samples[mid].t <= t) lo = mid else hi = mid - 1 }
            return samples[lo]
        }

        companion object {
            fun parse(csv: String): Replay {
                val lines = csv.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
                val head = lines.first().split(',').map { it.trim().lowercase() }
                fun idx(n: String) = head.indexOf(n)
                val cols = listOf("t_s", "rpm", "speed", "throttle", "load", "coolant", "map", "iat", "volts", "fuel", "stft", "ltft", "maf").map(::idx)
                val rows = lines.drop(1).map { line ->
                    val c = line.split(',')
                    val v = cols.map { i -> if (i < 0 || i >= c.size) null else c[i].trim().toDoubleOrNull()?.takeIf { !it.isNaN() } }
                    Sample(v[0] ?: 0.0, v[1], v[2], v[3], v[4], v[5], v[6], v[7], v[8], v[9], v[10], v[11], v[12])
                }
                require(rows.isNotEmpty()) { "replay has no rows" }
                return Replay(rows.sortedBy { it.t })
            }
        }
    }

    companion object {
        /** Pass this to [ObdManager.connect] in a debug build to use the simulator. */
        const val ADDRESS = "SIMULATOR"
    }
}
