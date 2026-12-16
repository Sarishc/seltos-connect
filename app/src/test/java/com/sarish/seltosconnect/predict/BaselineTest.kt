package com.sarish.seltosconnect.predict

import org.junit.Assert.assertEquals
import org.junit.Test

class BaselineTest {
    @Test fun exactMeanAndPopulationStdForEarlySamples() {
        val b = Baseline()
        listOf(2.0, 4.0, 4.0, 4.0, 5.0, 5.0, 7.0, 9.0).forEach { b.add(it) }
        assertEquals(8L, b.n)
        assertEquals(5.0, b.mean, 1e-12)
        assertEquals(2.0, b.std, 1e-12)
    }

    @Test fun singleSampleHasNoSpread() {
        val b = Baseline().apply { add(90.0) }
        assertEquals(90.0, b.mean, 0.0)
        assertEquals(0.0, b.std, 0.0)
    }

    @Test fun afterTheWindowItFollowsDrift() {
        val b = Baseline()
        repeat(10) { b.add(90.0, window = 10) }
        assertEquals(90.0, b.mean, 1e-12)
        repeat(50) { b.add(100.0, window = 10) }
        // An exact mean over 60 samples would be 98.3; the moving estimate is much closer to 100
        assertEquals(100.0, b.mean, 0.1)
    }

    @Test fun restoredStateContinues() {
        val a = Baseline()
        listOf(1.0, 2.0, 3.0).forEach { a.add(it) }
        val restored = Baseline(a.n, a.mean, a.variance)
        a.add(10.0); restored.add(10.0)
        assertEquals(a.mean, restored.mean, 0.0)
        assertEquals(a.variance, restored.variance, 0.0)
    }

    @Test fun negativeVarianceIsClampedForStd() {
        assertEquals(0.0, Baseline(5, 1.0, -1e-12).std, 0.0)
    }
}
