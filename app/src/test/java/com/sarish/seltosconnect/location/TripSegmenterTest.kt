package com.sarish.seltosconnect.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TripSegmenterTest {
    private val lat = 18.52; private val lon = 73.85

    /** Drive the segmenter one second at a time. */
    private class Drive(val seg: TripSegmenter = TripSegmenter()) {
        var t = 0L
        var autoEnded = false
        fun run(seconds: Int, kmh: Double?, engineOn: Boolean? = null) {
            repeat(seconds) {
                t += 1000
                if (seg.update(t, kmh, engineOn, 18.52, 73.85)) autoEnded = true
            }
        }
    }

    @Test fun trafficLightIsNotAStop() {
        val d = Drive()
        d.run(300, 40.0); d.run(90, 0.0); d.run(300, 40.0)
        assertTrue(d.seg.finish(d.t, 6000.0).stops.isEmpty())
    }

    @Test fun fiveMinutesStillIsAStop() {
        val d = Drive()
        d.run(300, 40.0); d.run(400, 1.0); d.run(300, 40.0)
        val stops = d.seg.finish(d.t, 6000.0).stops
        assertEquals(1, stops.size)
        assertEquals(301_000L, stops[0].start)
        assertEquals(701_000L, stops[0].end)
        assertEquals(lat, stops[0].lat, 0.0); assertEquals(lon, stops[0].lon, 0.0)
        assertFalse(stops[0].engineOff)
    }

    @Test fun engineOffForAMinuteIsAStopEvenIfShort() {
        val d = Drive()
        d.run(300, 40.0, true); d.run(5, 0.0, true); d.run(90, 0.0, false); d.run(300, 40.0, true)
        val stops = d.seg.finish(d.t, 6000.0).stops
        assertEquals(1, stops.size)
        assertTrue(stops[0].engineOff)
    }

    @Test fun lostSpeedWhileStillKeepsTheStopGoing() {
        // Basement car park: GPS gone, OBD unplugged, car not moving.
        val d = Drive()
        d.run(300, 40.0); d.run(10, 0.0); d.run(400, null); d.run(60, 30.0)
        assertEquals(1, d.seg.finish(d.t, 6000.0).stops.size)
    }

    @Test fun aStopAtTheEndIsCutFromTheJourney() {
        val d = Drive()
        d.run(600, 40.0); d.run(400, 0.0)
        val o = d.seg.finish(d.t, 6000.0)
        assertEquals(601_000L, o.end)
        assertTrue(o.stops.isEmpty())
    }

    @Test fun aShortPauseAtTheEndIsNotCut() {
        val d = Drive()
        d.run(600, 40.0); d.run(30, 0.0)
        assertEquals(d.t, d.seg.finish(d.t, 6000.0).end)
    }

    @Test fun carParkShuffleIsNotKept() {
        val d = Drive()
        d.run(40, 8.0); d.run(20, 0.0)
        assertFalse(d.seg.finish(d.t, 90.0).keep)
    }

    @Test fun shortButLongEnoughTripsAreKept() {
        val by = Drive(); by.run(120, 30.0)
        assertTrue(by.seg.finish(by.t, 1000.0).keep)            // 1 km
        val slow = Drive(); slow.run(400, 6.0)
        assertTrue(slow.seg.finish(slow.t, 300.0).keep)         // 6+ minutes moving in a jam
    }

    @Test fun anHourStillEndsTheJourney() {
        val d = Drive()
        d.run(600, 40.0); d.run(59 * 60, 0.0)
        assertFalse(d.autoEnded)
        d.run(61, 0.0)
        assertTrue(d.autoEnded)
    }

    @Test fun movingTimeIgnoresGapsBetweenUpdates() {
        val seg = TripSegmenter()
        seg.update(0, 40.0, null, lat, lon)
        seg.update(600_000, 40.0, null, lat, lon)   // ten minutes with no update counts as 5 s
        assertEquals(5_000L, seg.finish(600_000, 0.0).movingMs)
    }
}
