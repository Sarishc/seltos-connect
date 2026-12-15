package com.sarish.seltosconnect.obd

/**
 * Parsing for ELM327 replies. Assumes the adapter was set up with
 * ATE0 (no echo), ATS0 (no spaces) and ATH0 (no headers).
 */
object ObdParser {

    private fun isHex(c: Char) = c in '0'..'9' || c in 'A'..'F'

    private fun lines(resp: String): List<String> =
        resp.uppercase()
            .split('\r', '\n')
            .map { it.replace(" ", "").trim() }
            .filter { it.isNotEmpty() }

    /** Data bytes after e.g. "410C" in a reply to "010C". Null if the car didn't answer. */
    fun dataBytes(resp: String, mode: String, pid: String): IntArray? {
        val expect = (mode.toInt(16) + 0x40).toString(16).uppercase().padStart(2, '0') + pid.uppercase()
        for (line in lines(resp)) {
            val idx = line.indexOf(expect)
            if (idx < 0) continue
            val hex = line.substring(idx + expect.length).takeWhile(::isHex)
            if (hex.length < 2) continue
            return hex.chunked(2).filter { it.length == 2 }.map { it.toInt(16) }.toIntArray()
        }
        return null
    }

    /** Decode a "supported PIDs" bitmap reply (0100, 0120, 0140...). */
    fun supportedPids(resp: String, base: Int): Set<Int> {
        val b = dataBytes(resp, "01", "%02X".format(base)) ?: return emptySet()
        if (b.size < 4) return emptySet()
        val out = mutableSetOf<Int>()
        for (i in 0 until 32) {
            if ((b[i / 8] shr (7 - i % 8)) and 1 == 1) out += base + i + 1
        }
        return out
    }

    /** "12.6V" from ATRV -> 12.6 */
    fun voltage(resp: String): Double? =
        Regex("""(\d+(\.\d+)?)V""").find(resp.uppercase())?.groupValues?.get(1)?.toDoubleOrNull()

    /**
     * Parse a reply to mode 03 (stored) or 07 (pending) into codes like "P0301".
     * Handles single-frame CAN, multi-frame CAN ("0:" "1:" lines) and older protocols.
     */
    fun dtcs(resp: String, isCan: Boolean, replyMode: String): List<String> {
        val ls = lines(resp).filterNot { it.startsWith("NODATA") || it.startsWith("SEARCHING") }
        val multi = ls.any { it.length > 2 && it[1] == ':' }
        val codes = mutableListOf<String>()

        if (isCan) {
            val segments: List<String> = if (multi) {
                // Drop the byte-count line (e.g. "00A"), strip "0:" / "1:" prefixes, join.
                listOf(ls.filter { it.length > 2 && it[1] == ':' }.joinToString("") { it.substring(2) })
            } else ls
            for (seg in segments) {
                val start = seg.indexOf(replyMode)
                if (start < 0) continue
                val body = seg.substring(start + 2).takeWhile(::isHex)
                if (body.length < 2) continue
                val count = body.substring(0, 2).toInt(16)
                body.substring(2).chunked(4).take(count).filter { it.length == 4 }.forEach { codes += it }
            }
        } else {
            for (line in ls) {
                if (!line.startsWith(replyMode)) continue
                line.substring(2).takeWhile(::isHex).chunked(4).filter { it.length == 4 }.forEach { codes += it }
            }
        }
        return codes.filter { it != "0000" }.map(::decodeDtc).distinct()
    }

    /** "0301" -> "P0301", "C123" -> "U0123"-style decoding per SAE J2012. */
    fun decodeDtc(hex4: String): String {
        val n = hex4[0].digitToInt(16)
        val letter = "PCBU"[n shr 2]
        val digit = n and 3
        return "$letter$digit${hex4.substring(1)}"
    }

    /**
     * Value from a manufacturer-specific request such as "2101" or "220101" sent to
     * another module (e.g. the gearbox). Handles multi-frame replies.
     * byteIndex counts data bytes after the response prefix (61.. or 62....), starting at 0.
     */
    fun customValue(resp: String, cmd: String, byteIndex: Int, scale: Double, offset: Double): Double? {
        val ls = lines(resp)
        val multi = ls.any { it.length > 2 && it[1] == ':' }
        val payload = if (multi) ls.filter { it.length > 2 && it[1] == ':' }.joinToString("") { it.substring(2) }
                      else ls.joinToString("")
        val c = cmd.uppercase().replace(" ", "")
        if (c.length < 2) return null
        val prefix = (c.substring(0, 2).toInt(16) + 0x40).toString(16).uppercase() + c.substring(2)
        val i = payload.indexOf(prefix)
        if (i < 0) return null
        val data = payload.substring(i + prefix.length).takeWhile(::isHex)
        val pos = byteIndex * 2
        if (pos + 2 > data.length) return null
        return data.substring(pos, pos + 2).toInt(16) * scale + offset
    }
}
