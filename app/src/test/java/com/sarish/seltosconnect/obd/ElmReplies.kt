package com.sarish.seltosconnect.obd

/**
 * ELM327 replies as the adapter sends them after ATE0 / ATS0 / ATH0, including the
 * carriage returns and the '>' prompt. These follow the ELM327 datasheet and SAE J1979
 * formats; they are not yet captured from the Seltos itself. When the dongle arrives,
 * paste real captures in here (keep the \r and '>') and the tests will run against them.
 */
object ElmReplies {
    // 0100 on CAN, engine ECU: PIDs 01-20 supported bitmap
    const val SUPPORTED_00 = "SEARCHING...\r4100BE3EB811\r\r>"
    // 0100 answered by two ECUs (engine and gearbox) on the same bus
    const val SUPPORTED_00_TWO_ECUS = "4100BE3EB811\r410080000001\r\r>"

    const val RPM_1726 = "410C1AF8\r\r>"                 // (0x1A*256 + 0xF8) / 4
    const val RPM_SPACED = "41 0C 0F A0 \r\r>"           // adapter left with ATS1
    const val SPEED_62 = "410D3E\r\r>"
    const val COOLANT_90 = "4105 82\r\r>"                // 0x82 - 40
    const val NO_DATA = "NO DATA\r\r>"
    const val SEARCHING_THEN_NO_DATA = "SEARCHING...\rUNABLE TO CONNECT\r\r>"
    const val NEGATIVE_RESPONSE = "7F0112\r\r>"

    const val ATRV = "12.6V\r\r>"
    const val ATRV_CRANKING = "9.8V\r\r>"
    const val ATRV_WHOLE = "14V\r\r>"

    // Mode 03, CAN, single frame: 2 codes P0301, P0420
    const val DTC_CAN_SINGLE = "430203010420\r\r>"
    // Mode 03, CAN, no codes
    const val DTC_CAN_NONE = "4300\r\r>"
    // Mode 03, CAN, multi-frame (ISO-TP): byte count line, then numbered frames. 4 codes.
    const val DTC_CAN_MULTI = "00A\r0:430403010420\r1:01710133000000\r\r>"
    // Mode 03, CAN, two ECUs answer: engine has P0301, gearbox has none
    const val DTC_CAN_TWO_ECUS = "43010301\r4300\r\r>"
    // Mode 07 (pending), CAN: one code P0171
    const val PENDING_CAN = "47010171\r\r>"
    // Mode 03 on ISO 9141-2 / KWP: no count byte, 3 codes per line, padded with 0000
    const val DTC_KWP = "4301330000000000\r\r>"
    const val DTC_KWP_TWO_LINES = "430301043001\r4301710000000000\r\r>"
    // Codes in every letter group: P0133, C0035, B1101, U0100
    const val DTC_CAN_ALL_GROUPS = "4304013340359101C100\r\r>"

    // Manufacturer request 2101 to the gearbox, multi-frame
    const val TCM_2101_MULTI = "03E\r0:6101FFFFFFFF\r1:0000005A3C1200\r2:7F000000000000\r\r>"
    // Manufacturer request 220101, single frame
    const val ECU_220101_SINGLE = "6201010A5B\r\r>"
}
