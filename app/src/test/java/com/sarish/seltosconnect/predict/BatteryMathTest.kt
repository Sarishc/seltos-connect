package com.sarish.seltosconnect.predict

import com.sarish.seltosconnect.data.CrankEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BatteryMathTest {
    private val day = 86_400_000L
    private val t0 = 1_700_000_000_000L

    /** One crank a day, minimum voltage falling by [perDay]. */
    private fun daily(days: Int, startMin: Double, perDay: Double, rest: Double = 12.6) =
        (0 until days).map { CrankEvent(t0 + it * day, rest, startMin + perDay * it) }

    @Test fun learningUntilThreeStarts() {
        val h = BatteryMath.health(daily(2, 10.8, 0.0))
        assertEquals("Learning", h.label)
        assertEquals(2, h.samples)
        assertEquals(10.8, h.lastMinV!!, 1e-9)
        assertNull(h.daysToFailure)
        assertEquals("Learning", BatteryMath.health(emptyList()).label)
    }

    @Test fun steadyBatteryIsGood() {
        val ev = daily(20, 10.8, 0.0)
        val h = BatteryMath.health(ev, now = ev.last().time)
        assertEquals("Good", h.label)
        assertNull(h.daysToFailure)
        assertEquals(0.0, h.slopePerMonth!!, 1e-9)
    }

    @Test fun slowDeclineForecastsFailure() {
        val ev = daily(30, 10.8, -0.01)
        val h = BatteryMath.health(ev, now = ev.last().time)
        assertEquals(-0.3, h.slopePerMonth!!, 1e-9)
        // predicted now 10.51 V, 0.91 V above 9.6 at 0.01 V/day -> about 91 days
        assertTrue("days=${h.daysToFailure}", h.daysToFailure!! in 90..91)
        assertEquals("Good", h.label)
    }

    @Test fun fastDeclineIsWeak() {
        val ev = daily(20, 11.0, -0.03)
        val h = BatteryMath.health(ev, now = ev.last().time)
        assertTrue("days=${h.daysToFailure}", h.daysToFailure!! in 27..28)
        assertEquals("Weak", h.label)
    }

    @Test fun forecastNeedsAWeekOfHistory() {
        val ev = daily(5, 11.0, -0.05)
        assertNull(BatteryMath.health(ev, now = ev.last().time).daysToFailure)
    }

    @Test fun forecastNeverNegative() {
        val ev = daily(10, 10.0, -0.02)
        val h = BatteryMath.health(ev, now = ev.last().time + 100 * day)
        assertEquals(0, h.daysToFailure)
    }

    @Test fun lowCrankingVoltageMeansReplace() {
        val ev = daily(5, 9.4, 0.0)
        assertEquals("Replace soon", BatteryMath.health(ev, now = ev.last().time).label)
    }

    @Test fun lowRestingVoltage() {
        assertEquals("Replace soon", BatteryMath.health(daily(5, 10.8, 0.0, rest = 11.9)).label)
        assertEquals("Weak", BatteryMath.health(daily(5, 10.8, 0.0, rest = 12.2)).label)
        assertEquals("Weak", BatteryMath.health(daily(5, 10.0, 0.0)).label)
    }

    @Test fun usesOnlyTheLast40Starts() {
        // 40 old bad starts then 40 good ones: only the good ones count
        val bad = (0 until 40).map { CrankEvent(t0 + it * day, 12.6, 9.0) }
        val good = (40 until 80).map { CrankEvent(t0 + it * day, 12.6, 10.8) }
        val h = BatteryMath.health(bad + good, now = good.last().time)
        assertEquals("Good", h.label)
        assertEquals(80, h.samples)
    }

    @Test fun linearFitExactLine() {
        val (slope, intercept) = BatteryMath.linearFit(listOf(0.0, 1.0, 2.0, 3.0), listOf(1.0, 3.0, 5.0, 7.0))
        assertEquals(2.0, slope, 1e-12)
        assertEquals(1.0, intercept, 1e-12)
    }

    @Test fun linearFitNoSpreadInX() {
        val (slope, intercept) = BatteryMath.linearFit(listOf(2.0, 2.0, 2.0), listOf(1.0, 2.0, 3.0))
        assertEquals(0.0, slope, 0.0)
        assertEquals(2.0, intercept, 1e-12)
    }
}
