package com.sarish.seltosconnect.obd

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ObdParserTest {

    // --- dataBytes ---

    @Test fun rpmBytes() {
        val b = ObdParser.dataBytes(ElmReplies.RPM_1726, "01", "0C")!!
        assertArrayEquals(intArrayOf(0x1A, 0xF8), b)
        assertEquals(1726, (b[0] * 256 + b[1]) / 4)
    }

    @Test fun spacesAreIgnored() {
        assertArrayEquals(intArrayOf(0x0F, 0xA0), ObdParser.dataBytes(ElmReplies.RPM_SPACED, "01", "0C"))
        assertArrayEquals(intArrayOf(0x82), ObdParser.dataBytes(ElmReplies.COOLANT_90, "01", "05"))
    }

    @Test fun lowercasePidIsAccepted() {
        assertArrayEquals(intArrayOf(0x3E), ObdParser.dataBytes(ElmReplies.SPEED_62, "01", "0d"))
    }

    @Test fun noAnswerGivesNull() {
        assertNull(ObdParser.dataBytes(ElmReplies.NO_DATA, "01", "0C"))
        assertNull(ObdParser.dataBytes(ElmReplies.SEARCHING_THEN_NO_DATA, "01", "0C"))
        assertNull(ObdParser.dataBytes(ElmReplies.NEGATIVE_RESPONSE, "01", "12"))
        assertNull(ObdParser.dataBytes("", "01", "0C"))
    }

    @Test fun replyToAnotherPidIsNotMistaken() {
        assertNull(ObdParser.dataBytes(ElmReplies.SPEED_62, "01", "0C"))
    }

    @Test fun replyWithoutDataBytesGivesNull() {
        assertNull(ObdParser.dataBytes("410C\r\r>", "01", "0C"))
    }

    // --- supportedPids ---

    @Test fun supportedPidBitmap() {
        val s = ObdParser.supportedPids(ElmReplies.SUPPORTED_00, 0x00)
        // BE 3E B8 11
        val expected = setOf(
            0x01, 0x03, 0x04, 0x05, 0x06, 0x07,
            0x0B, 0x0C, 0x0D, 0x0E, 0x0F,
            0x11, 0x13, 0x14, 0x15,
            0x1C, 0x20,
        )
        assertEquals(expected, s)
    }

    @Test fun supportedPidsWithBaseOffset() {
        val s = ObdParser.supportedPids("4120A0000001\r\r>", 0x20)
        assertEquals(setOf(0x21, 0x23, 0x40), s)
    }

    @Test fun supportedPidsTwoEcusUsesFirstReplyOnly() {
        // Documents current behaviour: when two ECUs answer 0100, only the first line is read.
        val s = ObdParser.supportedPids(ElmReplies.SUPPORTED_00_TWO_ECUS, 0x00)
        assertTrue(0x0C in s)
        assertEquals(17, s.size)
    }

    @Test fun supportedPidsShortOrMissingReply() {
        assertEquals(emptySet<Int>(), ObdParser.supportedPids(ElmReplies.NO_DATA, 0x00))
        assertEquals(emptySet<Int>(), ObdParser.supportedPids("4100BE3E\r\r>", 0x00))
    }

    // --- voltage ---

    @Test fun voltage() {
        assertEquals(12.6, ObdParser.voltage(ElmReplies.ATRV)!!, 1e-9)
        assertEquals(9.8, ObdParser.voltage(ElmReplies.ATRV_CRANKING)!!, 1e-9)
        assertEquals(14.0, ObdParser.voltage(ElmReplies.ATRV_WHOLE)!!, 1e-9)
        assertNull(ObdParser.voltage("?\r\r>"))
    }

    // --- dtcs ---

    @Test fun canSingleFrame() {
        assertEquals(listOf("P0301", "P0420"), ObdParser.dtcs(ElmReplies.DTC_CAN_SINGLE, true, "43"))
    }

    @Test fun canNoCodes() {
        assertEquals(emptyList<String>(), ObdParser.dtcs(ElmReplies.DTC_CAN_NONE, true, "43"))
        assertEquals(emptyList<String>(), ObdParser.dtcs(ElmReplies.NO_DATA, true, "43"))
    }

    @Test fun canMultiFrame() {
        assertEquals(
            listOf("P0301", "P0420", "P0171", "P0133"),
            ObdParser.dtcs(ElmReplies.DTC_CAN_MULTI, true, "43"),
        )
    }

    @Test fun canTwoEcus() {
        assertEquals(listOf("P0301"), ObdParser.dtcs(ElmReplies.DTC_CAN_TWO_ECUS, true, "43"))
    }

    @Test fun canPending() {
        assertEquals(listOf("P0171"), ObdParser.dtcs(ElmReplies.PENDING_CAN, true, "47"))
        // A mode 07 reply must not be read as stored codes
        assertEquals(emptyList<String>(), ObdParser.dtcs(ElmReplies.PENDING_CAN, true, "43"))
    }

    @Test fun canAllLetterGroups() {
        assertEquals(
            listOf("P0133", "C0035", "B1101", "U0100"),
            ObdParser.dtcs(ElmReplies.DTC_CAN_ALL_GROUPS, true, "43"),
        )
    }

    @Test fun olderProtocolPaddedLines() {
        assertEquals(listOf("P0133"), ObdParser.dtcs(ElmReplies.DTC_KWP, false, "43"))
        assertEquals(
            listOf("P0301", "P0430", "P0171"),
            ObdParser.dtcs(ElmReplies.DTC_KWP_TWO_LINES, false, "43"),
        )
    }

    @Test fun duplicateCodesAreMerged() {
        assertEquals(listOf("P0301"), ObdParser.dtcs("43010301\r43010301\r\r>", true, "43"))
    }

    // --- decodeDtc ---

    @Test fun decodeDtcLetterAndDigit() {
        assertEquals("P0301", ObdParser.decodeDtc("0301"))
        assertEquals("P1234", ObdParser.decodeDtc("1234"))
        assertEquals("P2101", ObdParser.decodeDtc("2101"))
        assertEquals("P3000", ObdParser.decodeDtc("3000"))
        assertEquals("C0035", ObdParser.decodeDtc("4035"))
        assertEquals("C1201", ObdParser.decodeDtc("5201"))
        assertEquals("B0001", ObdParser.decodeDtc("8001"))
        assertEquals("B1101", ObdParser.decodeDtc("9101"))
        assertEquals("U0100", ObdParser.decodeDtc("C100"))
        assertEquals("U3FFF", ObdParser.decodeDtc("FFFF"))
    }

    // --- customValue ---

    @Test fun customValueMultiFrame() {
        // Byte 7 after "6101" is 0x5A = 90; as a temperature with offset -40 -> 50 °C
        assertEquals(50.0, ObdParser.customValue(ElmReplies.TCM_2101_MULTI, "2101", 7, 1.0, -40.0)!!, 1e-9)
        assertEquals(255.0, ObdParser.customValue(ElmReplies.TCM_2101_MULTI, "21 01", 0, 1.0, 0.0)!!, 1e-9)
        // Byte from the third frame
        assertEquals(0x7F.toDouble(), ObdParser.customValue(ElmReplies.TCM_2101_MULTI, "2101", 11, 1.0, 0.0)!!, 1e-9)
    }

    @Test fun customValueSingleFrame() {
        assertEquals(10.0, ObdParser.customValue(ElmReplies.ECU_220101_SINGLE, "220101", 0, 1.0, 0.0)!!, 1e-9)
        assertEquals(45.5, ObdParser.customValue(ElmReplies.ECU_220101_SINGLE, "220101", 1, 0.5, 0.0)!!, 1e-9)
    }

    @Test fun customValueOutOfRangeOrMissing() {
        assertNull(ObdParser.customValue(ElmReplies.ECU_220101_SINGLE, "220101", 2, 1.0, 0.0))
        assertNull(ObdParser.customValue(ElmReplies.NO_DATA, "2101", 0, 1.0, 0.0))
        assertNull(ObdParser.customValue(ElmReplies.ECU_220101_SINGLE, "2", 0, 1.0, 0.0))
    }
}
