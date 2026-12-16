package com.sarish.seltosconnect.location

import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** One GPS reading, without Android types so the trip logic can be unit-tested. */
data class Fix(
    val time: Long,           // epoch millis
    val lat: Double,
    val lon: Double,
    val accuracyM: Float? = null,
    val speedKmh: Double? = null,
)

/** Great-circle distance in metres. */
fun distanceM(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Double {
    val r = 6_371_008.8
    val dLat = Math.toRadians(bLat - aLat)
    val dLon = Math.toRadians(bLon - aLon)
    val h = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * asin(sqrt(h.coerceIn(0.0, 1.0)))
}

fun distanceM(a: Fix, b: Fix) = distanceM(a.lat, a.lon, b.lat, b.lon)

/**
 * Cleans up phone GPS before it becomes trip distance, after Traccar's FilterHandler and DistanceHandler.
 *
 * Drops fixes that are invalid (0,0 or not finite), too inaccurate, out of order or duplicated, or that
 * imply a speed no Seltos reaches (a jump). Distance is measured from an anchor that only moves once
 * the car has gone [minMoveM], so standing-still jitter adds nothing but slow crawling still adds up.
 *
 * If [maxJumpsInARow] jumps come in a row, the earlier position was probably the bad one (say, a stale
 * fix before a tunnel), so the filter re-anchors on the new position without adding the jump to distance.
 */
class TrackFilter(
    private val maxAccuracyM: Float = 30f,
    private val minMoveM: Double = 8.0,
    private val maxSpeedKmh: Double = 220.0,
    private val maxJumpsInARow: Int = 5,
) {
    sealed interface Result {
        /** Use this fix. [addedM] is distance to add to the trip (0 while jittering in place). */
        data class Accepted(val fix: Fix, val addedM: Double) : Result
        data class Rejected(val reason: String) : Result
    }

    /** The last fix that counted toward distance. */
    var anchor: Fix? = null
        private set
    private var lastTime = Long.MIN_VALUE
    private var jumps = 0

    fun offer(f: Fix): Result {
        if (!f.lat.isFinite() || !f.lon.isFinite() || f.lat !in -90.0..90.0 || f.lon !in -180.0..180.0) {
            return Result.Rejected("invalid")
        }
        if (f.lat == 0.0 && f.lon == 0.0) return Result.Rejected("zero")
        if (f.accuracyM != null && f.accuracyM > maxAccuracyM) return Result.Rejected("inaccurate")
        if (f.time <= lastTime) return Result.Rejected("out of order")

        val a = anchor
        if (a == null) {
            anchor = f; lastTime = f.time
            return Result.Accepted(f, 0.0)
        }
        val d = distanceM(a, f)
        val secs = (f.time - a.time) / 1000.0
        if (secs > 0 && d / secs * 3.6 > maxSpeedKmh) {
            jumps++
            if (jumps < maxJumpsInARow) return Result.Rejected("jump")
            jumps = 0
            anchor = f; lastTime = f.time
            return Result.Accepted(f, 0.0)
        }
        jumps = 0
        lastTime = f.time
        if (d < minMoveM) return Result.Accepted(f, 0.0)
        anchor = f
        return Result.Accepted(f, d)
    }
}
