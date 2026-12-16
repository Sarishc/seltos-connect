package com.sarish.seltosconnect.predict

import com.sarish.seltosconnect.data.FuelEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FuelMathTest {
    private var nextId = 0L
    private fun fill(odo: Int?, litres: Double, amount: Double, full: Boolean) =
        FuelEntry(id = ++nextId, time = nextId * 1000, litres = litres, amountInr = amount, odometer = odo, fullTank = full)

    @Test fun fullToFullAcrossAPartialFill() {
        val s = FuelMath.stats(listOf(
            fill(10_000, 40.0, 4000.0, true),    // anchor, its litres are not counted
            fill(10_300, 20.0, 2000.0, false),
            fill(10_700, 25.0, 2500.0, true),    // 700 km on 45 L
            fill(11_150, 30.0, 3000.0, true),    // 450 km on 30 L
        ))
        assertEquals(1150.0 / 75.0, s.avgKmpl!!, 1e-9)
        assertEquals(15.0, s.lastKmpl!!, 1e-9)
        assertEquals(7500.0 / 1150.0, s.costPerKm!!, 1e-9)
        assertEquals(11_500.0, s.totalSpend, 1e-9)
        assertEquals(4, s.fills)
    }

    @Test fun orderIsByOdometerNotListOrder() {
        val a = fill(10_000, 40.0, 4000.0, true)
        val b = fill(10_500, 35.0, 3500.0, true)
        assertEquals(500.0 / 35.0, FuelMath.stats(listOf(b, a)).avgKmpl!!, 1e-9)
    }

    @Test fun fillsBeforeTheFirstFullTankAreSkipped() {
        val s = FuelMath.stats(listOf(
            fill(9_800, 10.0, 1000.0, false),
            fill(10_000, 40.0, 4000.0, true),
            fill(10_600, 40.0, 4000.0, true),
        ))
        assertEquals(15.0, s.avgKmpl!!, 1e-9)
        assertEquals(9000.0, s.totalSpend, 1e-9)
    }

    @Test fun notEnoughDataGivesNulls() {
        val s = FuelMath.stats(listOf(fill(10_000, 40.0, 4000.0, true), fill(10_300, 20.0, 2000.0, false)))
        assertNull(s.avgKmpl); assertNull(s.lastKmpl); assertNull(s.costPerKm)
        assertEquals(6000.0, s.totalSpend, 1e-9)
        assertEquals(2, s.fills)

        val empty = FuelMath.stats(emptyList())
        assertNull(empty.avgKmpl); assertEquals(0, empty.fills)
    }

    @Test fun fillsWithoutOdometerCountOnlyTowardsSpend() {
        val s = FuelMath.stats(listOf(
            fill(10_000, 40.0, 4000.0, true),
            fill(null, 10.0, 1000.0, false),
            fill(10_600, 40.0, 4000.0, true),
        ))
        assertEquals(15.0, s.avgKmpl!!, 1e-9)
        assertEquals(9000.0, s.totalSpend, 1e-9)
        assertEquals(3, s.fills)
    }

    @Test fun litresPerHourFromMaf() {
        assertEquals(3.2872209, FuelMath.litresPerHourFromMaf(10.0), 1e-6)
        assertEquals(0.0, FuelMath.litresPerHourFromMaf(0.0), 0.0)
    }

    @Test fun mafFromMapSpeedDensity() {
        // 1.5 L, 100 kPa, 2000 rpm, 25 °C, VE 0.85
        assertEquals(24.779761, FuelMath.mafFromMap(100.0, 2000.0, 25.0), 1e-5)
        // Warm idle: 35 kPa, 800 rpm, 40 °C intake
        assertEquals(3.302992, FuelMath.mafFromMap(35.0, 800.0, 40.0), 1e-5)
        // Doubling rpm doubles airflow
        assertEquals(2 * FuelMath.mafFromMap(50.0, 1500.0, 30.0), FuelMath.mafFromMap(50.0, 3000.0, 30.0), 1e-9)
    }
}
