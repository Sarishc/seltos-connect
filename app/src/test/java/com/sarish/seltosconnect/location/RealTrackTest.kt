package com.sarish.seltosconnect.location

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Runs a real recorded car trip (ci/testdata/ved_trip_gps_obd.csv: 7 minutes, 3.9 km with three
 * traffic-light waits, from the Vehicle Energy Dataset, Ann Arbor) through the trip logic the
 * trip recorder uses: GPS clean-up, stops, which trips to keep, route thinning and GPX export.
 */
class RealTrackTest {
    private data class Row(val t: Long, val lat: Double, val lon: Double, val kmh: Double)
    private val rows = File("../ci/testdata/ved_trip_gps_obd.csv").readLines().drop(1).filter { it.isNotBlank() }.map {
        val c = it.split(',')
        Row((c[0].toDouble() * 1000).toLong() + T0, c[1].toDouble(), c[2].toDouble(), c[3].toDouble())
    }
    private val rawM = rows.zipWithNext { a, b -> distanceM(a.lat, a.lon, b.lat, b.lon) }.sum()

    @Test fun distanceMatchesTheRecordedPath() {
        val f = TrackFilter()
        var m = 0.0
        rows.forEach { r -> (f.offer(Fix(r.t, r.lat, r.lon, 5f, r.kmh)) as? TrackFilter.Result.Accepted)?.let { m += it.addedM } }
        assertEquals(3880.0, rawM, 30.0)
        assertTrue("trip distance $m m vs recorded path $rawM m", m in rawM * 0.9..rawM * 1.001)
    }

    @Test fun trafficLightsAreNotStopsAndTheTripIsKept() {
        val seg = TripSegmenter()
        rows.forEach { seg.update(it.t, it.kmh, true, it.lat, it.lon) }
        val out = seg.finish(rows.last().t, rawM)
        assertTrue("stops: ${out.stops}", out.stops.isEmpty())
        assertTrue(out.keep)
        assertEquals(291.0, out.movingMs / 1000.0, 15.0)
    }

    @Test fun routeIsThinnedButKeepsItsEnds() {
        val rec = RouteRecorder()
        rows.forEach { rec.add(RoutePoint(it.t, it.lat, it.lon, it.kmh)) }
        val pts = rec.points()
        assertTrue("${pts.size} of ${rows.size} points kept", pts.size in 50 until rows.size / 2)
        assertEquals(rows.first().lat, pts.first().lat, 0.0)
        assertEquals(rows.last().lat, pts.last().lat, 0.0)
        val back = RouteCodec.decode(RouteCodec.encode(pts))
        assertEquals(pts.size, back.size)
        val gpx = Gpx.write("Real trip", pts)
        assertEquals(pts.size, Regex("<trkpt ").findAll(gpx).count())
    }

    companion object { const val T0 = 1_700_000_000_000L }
}
