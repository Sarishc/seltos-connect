package com.sarish.seltosconnect.obd

/** Plain-English meanings for common generic codes, plus a fallback by code family. */
object DtcDescriptions {

    private val known = mapOf(
        "P0011" to "Camshaft timing over-advanced (bank 1)",
        "P0016" to "Crankshaft / camshaft position correlation",
        "P0030" to "O2 sensor heater circuit (bank 1, sensor 1)",
        "P0100" to "Mass air flow (MAF) circuit malfunction",
        "P0101" to "Mass air flow sensor range / performance",
        "P0106" to "Manifold pressure (MAP) sensor range / performance",
        "P0113" to "Intake air temperature sensor high input",
        "P0115" to "Engine coolant temperature circuit",
        "P0117" to "Coolant temperature sensor low input",
        "P0118" to "Coolant temperature sensor high input",
        "P0121" to "Throttle position sensor range / performance",
        "P0128" to "Coolant below thermostat regulating temperature",
        "P0130" to "O2 sensor circuit (bank 1, sensor 1)",
        "P0133" to "O2 sensor slow response (bank 1, sensor 1)",
        "P0171" to "System too lean (bank 1)",
        "P0172" to "System too rich (bank 1)",
        "P0201" to "Injector circuit – cylinder 1",
        "P0234" to "Turbo overboost condition",
        "P0299" to "Turbo underboost",
        "P0300" to "Random / multiple cylinder misfire",
        "P0301" to "Cylinder 1 misfire",
        "P0302" to "Cylinder 2 misfire",
        "P0303" to "Cylinder 3 misfire",
        "P0304" to "Cylinder 4 misfire",
        "P0325" to "Knock sensor circuit",
        "P0335" to "Crankshaft position sensor circuit",
        "P0340" to "Camshaft position sensor circuit",
        "P0401" to "EGR flow insufficient",
        "P0420" to "Catalytic converter efficiency below threshold",
        "P0441" to "EVAP purge flow incorrect",
        "P0442" to "EVAP small leak detected (check fuel cap)",
        "P0455" to "EVAP large leak detected (check fuel cap)",
        "P0456" to "EVAP very small leak detected",
        "P0500" to "Vehicle speed sensor",
        "P0505" to "Idle air control system",
        "P0562" to "System voltage low",
        "P0563" to "System voltage high",
        "P0606" to "Engine computer (ECM) processor fault",
        "P0700" to "Transmission control system – check transmission codes",
        "P0715" to "Transmission input speed sensor",
        "P2002" to "Diesel particulate filter efficiency below threshold",
        "P2463" to "Diesel particulate filter soot accumulation",
        "U0100" to "Lost communication with engine computer",
        "U0121" to "Lost communication with ABS module",
    )

    fun describe(code: String): String = known[code] ?: family(code)

    private fun family(code: String): String {
        if (code.length < 5) return "Unknown code"
        val sys = when (code[0]) {
            'P' -> "Powertrain"; 'C' -> "Chassis"; 'B' -> "Body"; 'U' -> "Network"; else -> "Unknown"
        }
        val maker = if (code[1] == '1' || code[1] == '3') " (Kia/Hyundai-specific)" else ""
        val area = if (code[0] == 'P') when (code[2]) {
            '0', '1', '2' -> "fuel & air metering"
            '3' -> "ignition / misfire"
            '4' -> "emission controls"
            '5' -> "speed & idle control"
            '6' -> "engine computer & outputs"
            '7', '8', '9' -> "transmission"
            else -> "powertrain"
        } else "system"
        return "$sys – $area$maker. Look this code up for your engine."
    }
}
