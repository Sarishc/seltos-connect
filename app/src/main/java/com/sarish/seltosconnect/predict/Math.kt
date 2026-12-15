package com.sarish.seltosconnect.predict

import com.sarish.seltosconnect.data.CrankEvent
import com.sarish.seltosconnect.data.FuelEntry
import kotlin.math.sqrt

/** Pure calculations, kept free of Android so they are easy to test. */

data class FuelStats(val avgKmpl: Double?, val lastKmpl: Double?, val costPerKm: Double?, val totalSpend: Double, val fills: Int)

object FuelMath {
    /**
     * Full-tank to full-tank method: km between two full fills divided by the litres
     * put in at every fill after the first one, up to and including the second.
     */
    fun stats(entries: List<FuelEntry>): FuelStats {
        val withOdo = entries.filter { it.odometer != null }.sortedBy { it.odometer }
        var km = 0.0; var litres = 0.0; var amount = 0.0
        var lastKmpl: Double? = null
        var anchor: FuelEntry? = null
        var pendingL = 0.0; var pendingAmt = 0.0
        for (e in withOdo) {
            if (anchor == null) { if (e.fullTank) anchor = e; continue }
            pendingL += e.litres; pendingAmt += e.amountInr
            if (e.fullTank) {
                val d = (e.odometer!! - anchor.odometer!!).toDouble()
                if (d > 0 && pendingL > 0) {
                    km += d; litres += pendingL; amount += pendingAmt
                    lastKmpl = d / pendingL
                }
                anchor = e; pendingL = 0.0; pendingAmt = 0.0
            }
        }
        return FuelStats(
            avgKmpl = if (litres > 0) km / litres else null,
            lastKmpl = lastKmpl,
            costPerKm = if (km > 0) amount / km else null,
            totalSpend = entries.sumOf { it.amountInr },
            fills = entries.size,
        )
    }

    /** Petrol: stoichiometric AFR 14.7, density 0.745 kg/L. Returns litres per hour. */
    fun litresPerHourFromMaf(mafGps: Double): Double = mafGps / 14.7 / 745.0 * 3600.0

    /**
     * Speed-density estimate when the engine has no MAF sensor:
     * air g/s = MAP * displacement * (rpm/120) / (R * T) * VE.
     */
    fun mafFromMap(mapKpa: Double, rpm: Double, intakeC: Double, displacementL: Double = 1.497, ve: Double = 0.85): Double {
        val tK = intakeC + 273.15
        val airKgPerS = (mapKpa * 1000.0) * (displacementL / 1000.0) * (rpm / 120.0) / (287.05 * tK) * ve
        return airKgPerS * 1000.0
    }
}

data class BatteryHealth(
    val label: String,           // "Good", "Weak", "Replace soon", "Learning"
    val lastMinV: Double?,
    val lastRestV: Double?,
    val slopePerMonth: Double?,  // change in cranking-minimum volts per 30 days
    val daysToFailure: Int?,     // until cranking minimum is forecast to hit 9.6 V
    val samples: Int,
)

object BatteryMath {
    const val FAIL_V = 9.6

    fun health(events: List<CrankEvent>, now: Long = System.currentTimeMillis()): BatteryHealth {
        if (events.size < 3) {
            return BatteryHealth("Learning", events.lastOrNull()?.minV, events.lastOrNull()?.restV, null, null, events.size)
        }
        val recent = events.sortedBy { it.time }.takeLast(40)
        val t0 = recent.first().time
        val xs = recent.map { (it.time - t0) / 86_400_000.0 }
        val ys = recent.map { it.minV }
        val (slope, intercept) = linearFit(xs, ys)
        val lastMin = ys.takeLast(3).average()
        val lastRest = recent.takeLast(3).map { it.restV }.average()
        val nowX = (now - t0) / 86_400_000.0
        val predictedNow = intercept + slope * nowX
        val days = if (slope < -0.0005 && xs.last() - xs.first() >= 7) {
            ((FAIL_V - predictedNow) / slope).toInt().coerceAtLeast(0)
        } else null
        val label = when {
            lastMin < FAIL_V || lastRest < 12.0 -> "Replace soon"
            lastMin < 10.2 || lastRest < 12.3 || (days != null && days < 60) -> "Weak"
            else -> "Good"
        }
        return BatteryHealth(label, lastMin, lastRest, slope * 30, days, events.size)
    }

    /** Least squares y = intercept + slope * x. */
    fun linearFit(xs: List<Double>, ys: List<Double>): Pair<Double, Double> {
        val n = xs.size
        val mx = xs.average(); val my = ys.average()
        var num = 0.0; var den = 0.0
        for (i in 0 until n) { num += (xs[i] - mx) * (ys[i] - my); den += (xs[i] - mx) * (xs[i] - mx) }
        val slope = if (den == 0.0) 0.0 else num / den
        return slope to (my - slope * mx)
    }
}

/**
 * Running mean / variance. Exact for the first [window] samples, then an exponential
 * moving estimate, so the baseline slowly follows the car as it ages.
 */
class Baseline(var n: Long = 0, var mean: Double = 0.0, var variance: Double = 0.0) {
    fun add(x: Double, window: Long = 3000) {
        n++
        val a = 1.0 / minOf(n, window)
        val d = x - mean
        mean += a * d
        variance = (1 - a) * (variance + a * d * d)
    }
    val std: Double get() = sqrt(maxOf(variance, 0.0))
}
