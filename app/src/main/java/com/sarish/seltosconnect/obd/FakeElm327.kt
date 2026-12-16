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
 * These readings are invented: they say nothing about a real Seltos.
 */
class FakeElm327(private val clock: () -> Long = System::currentTimeMillis) {

    private val t0 = clock()
    private val pending = StringBuilder()
    private val replies = ArrayDeque<Byte>()
    private val lock = Any()
    @Volatile private var closed = false
    private var cleared = false

    private val supported = setOf(0x01, 0x04, 0x05, 0x06, 0x07, 0x0B, 0x0C, 0x0D, 0x0F, 0x11, 0x20, 0x2F)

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
        val s = seconds()
        return when {
            s < 4 -> 0
            s < 5 -> 220                          // cranking
            s < 10 -> 780                         // warm idle
            else -> (1200 + speed() * 10).coerceAtMost(2400)
        }
    }

    private fun speed(): Int {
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
            cmd == "ATRV" -> if (rpm() >= 300) "14.2V" else if (rpm() > 0) "10.7V" else "12.6V"
            cmd == "ATDPN" -> "A6"
            else -> "OK"
        }
        val engineOn = rpm() >= 300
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

    companion object {
        /** Pass this to [ObdManager.connect] in a debug build to use the simulator. */
        const val ADDRESS = "SIMULATOR"
    }
}
