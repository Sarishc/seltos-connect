package com.sarish.seltosconnect.data

import android.content.Context
import com.sarish.seltosconnect.location.RoutePoint
import com.sarish.seltosconnect.location.Stop

/**
 * Sample data for testing on an emulator or showing the app without a car.
 * Launch with `--ez demo true`. Only fills an empty app, so it never overwrites real data.
 */
object DemoData {
    fun seedIfEmpty(c: Context) {
        if (Store.reminders(c).isNotEmpty() || Store.trips(c).isNotEmpty()) return
        val now = System.currentTimeMillis()
        val day = 86_400_000L

        Store.setOdometer(c, 8420)
        Store.saveReminder(c, Reminder(1, "PUC certificate", now - 3 * day, null, ""))
        Store.saveReminder(c, Reminder(2, "Periodic service", now + 12 * day, 10_000, "2nd free service"))
        Store.saveReminder(c, Reminder(3, "Insurance renewal", now + 214 * day, null, ""))
        Store.saveReminder(c, Reminder(4, "Tyre rotation", null, 10_000, ""))

        Store.saveFuel(c, FuelEntry(11, now - 30 * day, 35.0, 3640.0, 7180, true))
        Store.saveFuel(c, FuelEntry(12, now - 16 * day, 30.2, 3150.0, 7630, true))
        Store.saveFuel(c, FuelEntry(13, now - 2 * day, 32.5, 3390.0, 8130, true))

        Store.addTrip(c, Trip(21, now - 2 * day, now - 2 * day + 41 * 60_000, 18.4, 78.0, 1, 1, 6.0, 0, 1.21, 2))
        val t22 = now - day
        val stop = Stop(t22 + 11 * 60_000, t22 + 19 * 60_000, 18.5205, 73.8567)
        Store.addTrip(
            c, Trip(22, t22, t22 + 26 * 60_000, 11.2, 64.0, 0, 0, 3.5, 0, 0.71, 0, stops = listOf(stop)),
            demoRoute(t22),
        )

        Store.saveParking(c, Parking(18.5362, 73.8930, 6f, now - 12 * 60_000))

        listOf(12.6 to 10.7, 12.6 to 10.6, 12.5 to 10.6, 12.6 to 10.7, 12.6 to 10.6).forEachIndexed { i, (rest, min) ->
            Store.addCrank(c, CrankEvent(now - (10 - i * 2) * day, rest, min))
        }
        Store.addAlert(c, AnomalyAlert(now - 2 * day, "idle_rpm", "idle RPM (warm)", 940.0, 690.0, 780.0))
    }

    /** A made-up drive across Pune that ends at the demo parking spot, via the demo stop. */
    private fun demoRoute(start: Long): List<RoutePoint> {
        val legs = listOf(18.5590 to 73.8070, 18.5450 to 73.8280, 18.5205 to 73.8567, 18.5290 to 73.8740, 18.5362 to 73.8930)
        val out = mutableListOf<RoutePoint>()
        var t = start
        legs.zipWithNext().forEachIndexed { i, (a, b) ->
            for (k in 0 until 15) {
                val f = k / 15.0
                val wiggle = kotlin.math.sin(f * Math.PI * 2) * 0.0015
                out += RoutePoint(t, a.first + (b.first - a.first) * f + wiggle, a.second + (b.second - a.second) * f - wiggle, 32.0)
                t += 20_000
            }
            if (i == 1) t += 8 * 60_000   // the stop
        }
        out += RoutePoint(t, legs.last().first, legs.last().second, 0.0)
        return out
    }
}
