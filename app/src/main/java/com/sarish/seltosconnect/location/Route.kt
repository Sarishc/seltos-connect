package com.sarish.seltosconnect.location

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** One point of a saved route. Speed is km/h, or null when the phone didn't report one. */
data class RoutePoint(val time: Long, val lat: Double, val lon: Double, val speedKmh: Double? = null)

/**
 * Collects a journey's route, keeping a point only every [minGapM] metres (or [maxGapMs] when crawling),
 * so a 100 km drive is a few thousand points instead of one a second.
 */
class RouteRecorder(private val minGapM: Double = 20.0, private val maxGapMs: Long = 60_000L) {
    private val pts = mutableListOf<RoutePoint>()
    private var pending: RoutePoint? = null

    fun add(p: RoutePoint) {
        val last = pts.lastOrNull()
        if (last == null || distanceM(last.lat, last.lon, p.lat, p.lon) >= minGapM ||
            (p.time - last.time >= maxGapMs && distanceM(last.lat, last.lon, p.lat, p.lon) >= 5.0)
        ) {
            pts += p; pending = null
        } else {
            pending = p   // kept aside so the route ends where the car did
        }
    }

    /** The route, with its true last point. Points after [endTime] (a trailing stop) are left out. */
    fun points(endTime: Long = Long.MAX_VALUE): List<RoutePoint> =
        (pts + listOfNotNull(pending)).filter { it.time <= endTime }
}

/** Compact text form for storage: one "time,lat,lon,speed" line per point. */
object RouteCodec {
    fun encode(points: List<RoutePoint>): String = buildString {
        points.forEach { p ->
            append(p.time).append(',')
            append("%.6f".format(Locale.US, p.lat)).append(',')
            append("%.6f".format(Locale.US, p.lon)).append(',')
            p.speedKmh?.let { append("%.1f".format(Locale.US, it)) }
            append('\n')
        }
    }

    fun decode(text: String): List<RoutePoint> = text.lineSequence().mapNotNull { line ->
        val f = line.split(',')
        if (f.size < 3) return@mapNotNull null
        val t = f[0].toLongOrNull() ?: return@mapNotNull null
        val lat = f[1].toDoubleOrNull() ?: return@mapNotNull null
        val lon = f[2].toDoubleOrNull() ?: return@mapNotNull null
        RoutePoint(t, lat, lon, f.getOrNull(3)?.toDoubleOrNull())
    }.toList()
}

/** GPX 1.1, which Google Earth, OsmAnd, Strava and most map apps open. Stops become waypoints. */
object Gpx {
    private fun iso(t: Long) = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        .apply { timeZone = TimeZone.getTimeZone("UTC") }.format(Date(t))

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
    private fun c(v: Double) = "%.6f".format(Locale.US, v)

    fun write(name: String, points: List<RoutePoint>, stops: List<Stop> = emptyList()): String = buildString {
        append("""<?xml version="1.0" encoding="UTF-8"?>""").append('\n')
        append("""<gpx version="1.1" creator="Seltos Connect" xmlns="http://www.topografix.com/GPX/1/1">""").append('\n')
        append("  <metadata><name>").append(esc(name)).append("</name></metadata>\n")
        stops.forEach { s ->
            append("  <wpt lat=\"").append(c(s.lat)).append("\" lon=\"").append(c(s.lon)).append("\">")
            append("<time>").append(iso(s.start)).append("</time>")
            append("<name>").append(esc("Stop, %.0f min".format(Locale.US, s.minutes))).append("</name></wpt>\n")
        }
        append("  <trk><name>").append(esc(name)).append("</name><trkseg>\n")
        points.forEach { p ->
            append("    <trkpt lat=\"").append(c(p.lat)).append("\" lon=\"").append(c(p.lon)).append("\">")
            append("<time>").append(iso(p.time)).append("</time></trkpt>\n")
        }
        append("  </trkseg></trk>\n</gpx>\n")
    }
}

/**
 * Fits lat/lon into a [width] x [height] box with [pad] around it, north up, keeping the shape
 * (a degree of longitude is shorter than a degree of latitude away from the equator).
 */
class RouteProjection(points: List<RoutePoint>, private val width: Float, private val height: Float, private val pad: Float) {
    private val minLat = points.minOfOrNull { it.lat } ?: 0.0
    private val maxLat = points.maxOfOrNull { it.lat } ?: 0.0
    private val minLon = points.minOfOrNull { it.lon } ?: 0.0
    private val maxLon = points.maxOfOrNull { it.lon } ?: 0.0
    private val kx = kotlin.math.cos(Math.toRadians((minLat + maxLat) / 2))
    private val scale: Double
    private val offX: Double
    private val offY: Double

    init {
        val spanX = ((maxLon - minLon) * kx).coerceAtLeast(1e-9)
        val spanY = (maxLat - minLat).coerceAtLeast(1e-9)
        scale = minOf((width - 2 * pad) / spanX, (height - 2 * pad) / spanY)
        offX = (width - spanX * scale) / 2
        offY = (height - spanY * scale) / 2
    }

    fun x(lon: Double) = (offX + (lon - minLon) * kx * scale).toFloat()
    fun y(lat: Double) = (height - offY - (lat - minLat) * scale).toFloat()
}
