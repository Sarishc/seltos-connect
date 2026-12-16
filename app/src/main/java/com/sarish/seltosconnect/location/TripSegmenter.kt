package com.sarish.seltosconnect.location

/** A stop inside a journey: where the car stood still, and for how long. */
data class Stop(
    val start: Long,
    val end: Long,
    val lat: Double,
    val lon: Double,
    val engineOff: Boolean = false,
) {
    val minutes get() = (end - start) / 60_000.0
}

/**
 * Thresholds, after Traccar's trip report defaults (report.trip.minimal*). Traccar uses 300 s, 500 m,
 * 300 s and 3600 s; the moving speed is higher than Traccar's because phone GPS drifts at a standstill.
 */
data class TripRules(
    /** Above this the car is moving; at or below it, standing still. */
    val movingKmh: Double = 5.0,
    /** Standing still this long is a stop. */
    val minStopMs: Long = 5 * 60_000L,
    /** Or this long with the engine off (OBD reports RPM 0), like Traccar's ignition rule. */
    val engineOffStopMs: Long = 60_000L,
    /** A journey must cover this far ... */
    val minTripM: Double = 500.0,
    /** ... or be moving this long, or it is a car-park shuffle and isn't saved. */
    val minMovingMs: Long = 5 * 60_000L,
    /** Standing still this long ends the journey, for a trip left running or a car still on Bluetooth. */
    val autoEndMs: Long = 60 * 60_000L,
    /** Gaps between updates longer than this don't count as time spent moving. */
    val maxTickMs: Long = 5_000L,
)

/** What the journey looks like when it ends. */
data class TripOutcome(
    /** When the journey really ended: the start of a stop it ended in, or the time it was closed. */
    val end: Long,
    val stops: List<Stop>,
    val movingMs: Long,
    val keep: Boolean,
)

/**
 * Splits one recording into moving and stopped spans, after Traccar's MotionProcessor:
 * the car must stand still a while before it counts as a stop, so traffic lights and toll queues
 * don't, and a short car-park shuffle isn't saved as a journey.
 *
 * Feed it about once a second. A null speed (no GPS, no OBD) keeps whatever state the car was in.
 */
class TripSegmenter(private val rules: TripRules = TripRules()) {

    private var lastT: Long? = null
    private var movingMs = 0L
    private var stillSince: Long? = null
    private var stillLat = 0.0
    private var stillLon = 0.0
    private var engineOffMs = 0L
    private val stops = mutableListOf<Stop>()

    val stopsSoFar: List<Stop> get() = stops.toList()
    val isStill get() = stillSince != null

    /**
     * @param engineOn true/false from OBD RPM when the dongle is connected, else null.
     * @param lat, lon the latest good GPS position, if any; used to place a stop.
     * @return true when the car has stood still for [TripRules.autoEndMs] and the journey should end.
     */
    fun update(t: Long, speedKmh: Double?, engineOn: Boolean?, lat: Double?, lon: Double?): Boolean {
        val dt = lastT?.let { (t - it).coerceIn(0L, rules.maxTickMs) } ?: 0L
        lastT = t

        when {
            speedKmh != null && speedKmh > rules.movingKmh -> {
                closeStill(t)
                movingMs += dt
            }
            speedKmh != null -> {
                if (stillSince == null) {
                    stillSince = t; engineOffMs = 0L
                    stillLat = lat ?: Double.NaN; stillLon = lon ?: Double.NaN
                } else if (engineOn == false) {
                    engineOffMs += dt
                }
                if (stillLat.isNaN() && lat != null && lon != null) { stillLat = lat; stillLon = lon }
            }
            else -> if (stillSince != null && engineOn == false) engineOffMs += dt
        }
        val since = stillSince ?: return false
        return t - since >= rules.autoEndMs
    }

    private fun qualifies(start: Long, end: Long) =
        end - start >= rules.minStopMs || engineOffMs >= rules.engineOffStopMs

    private fun closeStill(t: Long) {
        val s = stillSince ?: return
        if (qualifies(s, t) && !stillLat.isNaN()) {
            stops += Stop(s, t, stillLat, stillLon, engineOff = engineOffMs >= rules.engineOffStopMs)
        }
        stillSince = null
    }

    /** Close the journey at [t]. A stop it ended in is not listed and is cut from the journey's end. */
    fun finish(t: Long, distanceM: Double): TripOutcome {
        val s = stillSince
        val end = if (s != null && qualifies(s, t)) s else t
        val keep = distanceM >= rules.minTripM || movingMs >= rules.minMovingMs
        return TripOutcome(end, stops.toList(), movingMs, keep)
    }
}
