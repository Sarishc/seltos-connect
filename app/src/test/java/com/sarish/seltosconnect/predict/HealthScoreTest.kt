package com.sarish.seltosconnect.predict

import com.sarish.seltosconnect.data.AnomalyAlert
import com.sarish.seltosconnect.obd.DtcReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HealthScoreTest {
    private val now = 1_700_000_000_000L
    private val day = 86_400_000L
    private val learning = BatteryHealth("Learning", null, null, null, null, 0)
    private val noIvt = IvtStatus(0, 0.0, null, 0, null)

    private fun battery(label: String) = BatteryHealth(label, 10.5, 12.6, 0.0, null, 10)
    private fun ivt(per100: Double) = IvtStatus(1, 100.0, per100, 4, null)
    private fun alert(ageDays: Double) = AnomalyAlert(now - (ageDays * day).toLong(), "k", "Coolant", 110.0, 85.0, 95.0)
    private fun dtc(mil: Boolean, stored: Int, pending: Int) =
        DtcReport(mil, stored, List(stored) { "P03%02d".format(it) }, List(pending) { "P01%02d".format(it) })

    @Test fun nothingKnownGivesNoScore() {
        val s = HealthScore.compute(null, learning, noIvt, emptyList(), now)
        assertNull(s.score)
        assertEquals(emptyList<HealthLine>(), s.lines)
    }

    @Test fun cleanScanIsFull() {
        val s = HealthScore.compute(dtc(false, 0, 0), learning, noIvt, emptyList(), now)
        assertEquals(100, s.score)
        assertEquals(listOf(HealthLine("No fault codes", 0)), s.lines)
    }

    @Test fun faultCodes() {
        val s = HealthScore.compute(dtc(true, 2, 1), learning, noIvt, emptyList(), now)
        assertEquals(100 - 25 - 20 - 5, s.score)
        assertEquals(listOf(HealthLine("3 fault codes", 2)), s.lines)
    }

    @Test fun pendingOnlyIsWatch() {
        val s = HealthScore.compute(dtc(false, 0, 1), learning, noIvt, emptyList(), now)
        assertEquals(95, s.score)
        assertEquals(listOf(HealthLine("1 fault code", 1)), s.lines)
    }

    @Test fun codeDeductionsAreCapped() {
        val s = HealthScore.compute(dtc(false, 6, 4), learning, noIvt, emptyList(), now)
        assertEquals(100 - 30 - 10, s.score)
    }

    @Test fun battery() {
        assertEquals(100, HealthScore.compute(null, battery("Good"), noIvt, emptyList(), now).score)
        assertEquals(90, HealthScore.compute(null, battery("Weak"), noIvt, emptyList(), now).score)
        val r = HealthScore.compute(null, battery("Replace soon"), noIvt, emptyList(), now)
        assertEquals(75, r.score)
        assertEquals(listOf(HealthLine("Battery needs replacing", 2)), r.lines)
    }

    @Test fun ivtFlareRate() {
        assertEquals(100, HealthScore.compute(null, learning, ivt(0.5), emptyList(), now).score)
        assertEquals(95, HealthScore.compute(null, learning, ivt(1.0), emptyList(), now).score)
        assertEquals(85, HealthScore.compute(null, learning, ivt(4.0), emptyList(), now).score)
    }

    @Test fun onlyAlertsFromTheLastWeekCount() {
        val s = HealthScore.compute(null, learning, noIvt, listOf(alert(1.0), alert(6.9), alert(8.0)), now)
        assertEquals(90, s.score)
        assertEquals(listOf(HealthLine("2 unusual readings", 1)), s.lines)
        assertNull(HealthScore.compute(null, learning, noIvt, listOf(alert(8.0)), now).score)
    }

    @Test fun alertDeductionIsCapped() {
        val s = HealthScore.compute(null, battery("Good"), noIvt, List(10) { alert(0.5) }, now)
        assertEquals(85, s.score)
    }

    @Test fun scoreNeverBelowZero() {
        val s = HealthScore.compute(dtc(true, 5, 5), battery("Replace soon"), ivt(10.0), List(5) { alert(1.0) }, now)
        assertEquals(0, s.score)
        assertEquals(4, s.lines.size)
    }
}
