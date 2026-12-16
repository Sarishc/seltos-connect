package com.sarish.seltosconnect.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTest {
    @Test fun recorderThinsToAboutTwentyMetres() {
        val r = RouteRecorder()
        for (i in 0..1000) r.add(RoutePoint(i * 1000L, 18.5 + i * 0.00005, 73.85))   // ~5.6 m a second
        val pts = r.points()
        assertTrue(pts.size in 250..300)   // 5.56 km / 20 m
        assertEquals(1000_000L, pts.last().time)   // the real last point is kept
    }

    @Test fun recorderLeavesOutATrailingStop() {
        val r = RouteRecorder()
        for (i in 0..10) r.add(RoutePoint(i * 1000L, 18.5 + i * 0.0003, 73.85))
        assertEquals(6, r.points(endTime = 5000).size)
    }

    @Test fun codecRoundTrips() {
        val pts = listOf(RoutePoint(1L, 18.123456, 73.654321, 42.5), RoutePoint(2L, -33.9, 151.2, null))
        val back = RouteCodec.decode(RouteCodec.encode(pts))
        assertEquals(pts, back)
        assertNull(back[1].speedKmh)
        assertEquals(1, RouteCodec.decode("junk\n5,18.1,73.2,\n").size)
    }

    @Test fun gpxHasTrackPointsWaypointsAndUtcTimes() {
        val gpx = Gpx.write(
            "Drive <home> & back",
            listOf(RoutePoint(0, 18.5, 73.85), RoutePoint(60_000, 18.51, 73.86)),
            listOf(Stop(120_000, 720_000, 18.51, 73.86)),
        )
        assertTrue(gpx.startsWith("<?xml"))
        assertTrue(gpx.contains("""<gpx version="1.1""""))
        assertEquals(2, Regex("<trkpt ").findAll(gpx).count())
        assertTrue(gpx.contains("""<trkpt lat="18.500000" lon="73.850000"><time>1970-01-01T00:00:00Z</time>"""))
        assertTrue(gpx.contains("<name>Stop, 10 min</name>"))
        assertTrue(gpx.contains("Drive &lt;home&gt; &amp; back"))
    }

    @Test fun projectionFitsTheBoxNorthUp() {
        val pts = listOf(RoutePoint(0, 18.50, 73.80), RoutePoint(1, 18.60, 73.90))
        val p = RouteProjection(pts, 300f, 200f, 10f)
        // Taller than wide once longitude is shrunk, so height decides the scale.
        assertEquals(190f, p.y(18.50), 0.01f)
        assertEquals(10f, p.y(18.60), 0.01f)
        assertTrue(p.x(73.80) >= 10f && p.x(73.90) <= 290f)
        assertTrue(p.x(73.90) > p.x(73.80))
        assertEquals(150f, (p.x(73.80) + p.x(73.90)) / 2, 0.01f)
    }
}
