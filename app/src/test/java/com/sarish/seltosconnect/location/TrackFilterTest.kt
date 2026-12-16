package com.sarish.seltosconnect.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackFilterTest {
    // About 11.1 m per 0.0001 degree of latitude.
    private fun fix(sec: Int, lat: Double, lon: Double = 73.85, acc: Float? = 5f) = Fix(sec * 1000L, lat, lon, acc)
    private fun added(r: TrackFilter.Result) = (r as TrackFilter.Result.Accepted).addedM
    private fun reason(r: TrackFilter.Result) = (r as TrackFilter.Result.Rejected).reason

    @Test fun haversineMatchesAKnownDistance() {
        // 0.01 degree of latitude is about 1.112 km anywhere.
        assertEquals(1111.95, distanceM(18.50, 73.85, 18.51, 73.85), 0.5)
    }

    @Test fun rejectsZeroInvalidInaccurateAndOutOfOrder() {
        val f = TrackFilter()
        assertEquals("zero", reason(f.offer(Fix(1000, 0.0, 0.0, 5f))))
        assertEquals("invalid", reason(f.offer(Fix(1000, Double.NaN, 73.0, 5f))))
        assertEquals("inaccurate", reason(f.offer(fix(1, 18.5, acc = 45f))))
        added(f.offer(fix(2, 18.5)))
        assertEquals("out of order", reason(f.offer(fix(2, 18.5001))))
        assertEquals("out of order", reason(f.offer(fix(1, 18.5001))))
    }

    @Test fun jitterInPlaceAddsNothing() {
        val f = TrackFilter()
        f.offer(fix(0, 18.5))
        var total = 0.0
        for (i in 1..60) total += added(f.offer(fix(i, 18.5 + if (i % 2 == 0) 0.00003 else -0.00003)))
        assertEquals(0.0, total, 0.0)
    }

    @Test fun slowCrawlStillAddsUp() {
        // 5 m a second (18 km/h): each step is under the 8 m jitter floor, but the anchor waits for it.
        val f = TrackFilter()
        var total = 0.0
        for (i in 0..100) total += added(f.offer(fix(i, 18.5 + i * 0.000045)))
        assertEquals(500.0, total, 15.0)
    }

    @Test fun aSingleJumpIsDroppedAndTheTrackCarriesOn() {
        val f = TrackFilter()
        f.offer(fix(0, 18.5))
        added(f.offer(fix(1, 18.5002)))                       // 22 m in 1 s, fine
        assertEquals("jump", reason(f.offer(fix(2, 18.52))))  // 2 km in 1 s
        val d = added(f.offer(fix(3, 18.5004)))
        assertEquals(22.2, d, 1.0)
    }

    @Test fun manyJumpsInARowReanchorWithoutAddingDistance() {
        val f = TrackFilter(maxJumpsInARow = 3)
        f.offer(fix(0, 18.5))
        assertEquals("jump", reason(f.offer(fix(1, 18.6))))
        assertEquals("jump", reason(f.offer(fix(2, 18.6001))))
        assertEquals(0.0, added(f.offer(fix(3, 18.6002))), 0.0)
        assertTrue(added(f.offer(fix(4, 18.6004))) > 20)
    }

    @Test fun aLongGapIsNotAJump() {
        // Tunnel: 2 km after 2 minutes is 60 km/h, so it counts.
        val f = TrackFilter()
        f.offer(fix(0, 18.5))
        assertEquals(2224.0, added(f.offer(fix(120, 18.52))), 2.0)
    }
}
