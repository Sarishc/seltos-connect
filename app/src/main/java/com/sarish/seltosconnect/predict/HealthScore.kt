package com.sarish.seltosconnect.predict

import com.sarish.seltosconnect.data.AnomalyAlert
import com.sarish.seltosconnect.obd.DtcReport

data class HealthLine(val label: String, val level: Int)   // level: 0 good, 1 watch, 2 act

data class HealthSummary(val score: Int?, val lines: List<HealthLine>)

/**
 * One number for "how is the car", out of 100. Transparent on purpose:
 * start at 100 and take points off for each thing the app actually knows is wrong.
 * Returns score = null until at least one source has real data.
 */
object HealthScore {
    fun compute(
        report: DtcReport?,
        battery: BatteryHealth,
        ivt: IvtStatus,
        alerts: List<AnomalyAlert>,
        now: Long = System.currentTimeMillis(),
    ): HealthSummary {
        var score = 100
        var known = false
        val lines = mutableListOf<HealthLine>()

        if (report != null) {
            known = true
            if (report.milOn) score -= 25
            score -= minOf(30, report.stored.size * 10)
            score -= minOf(10, report.pending.size * 5)
            val n = report.stored.size + report.pending.size
            lines += if (n == 0) HealthLine("No fault codes", 0)
                     else HealthLine("$n fault code${if (n > 1) "s" else ""}", if (report.milOn || report.stored.isNotEmpty()) 2 else 1)
        }

        when (battery.label) {
            "Good" -> { known = true; lines += HealthLine("Battery good", 0) }
            "Weak" -> { known = true; score -= 10; lines += HealthLine("Battery weak", 1) }
            "Replace soon" -> { known = true; score -= 25; lines += HealthLine("Battery needs replacing", 2) }
        }

        ivt.flaresPer100Km?.let { rate ->
            known = true
            when {
                rate < 1 -> lines += HealthLine("IVT healthy", 0)
                rate < 4 -> { score -= 5; lines += HealthLine("IVT: watch", 1) }
                else -> { score -= 15; lines += HealthLine("IVT: get checked", 2) }
            }
        }

        val recent = alerts.count { now - it.time < 7 * 86_400_000L }
        if (recent > 0) {
            score -= minOf(15, recent * 5)
            lines += HealthLine("$recent unusual reading${if (recent > 1) "s" else ""}", 1)
        }
        return HealthSummary(if (known || recent > 0) score.coerceIn(0, 100) else null, lines)
    }
}
