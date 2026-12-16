package com.sarish.seltosconnect.data

import android.content.Context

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
        Store.addTrip(c, Trip(22, now - day, now - day + 26 * 60_000, 11.2, 64.0, 0, 0, 3.5, 0, 0.71, 0))

        Store.saveParking(c, Parking(18.5362, 73.8930, 6f, now - 12 * 60_000))

        listOf(12.6 to 10.7, 12.6 to 10.6, 12.5 to 10.6, 12.6 to 10.7, 12.6 to 10.6).forEachIndexed { i, (rest, min) ->
            Store.addCrank(c, CrankEvent(now - (10 - i * 2) * day, rest, min))
        }
        Store.addAlert(c, AnomalyAlert(now - 2 * day, "idle_rpm", "idle RPM (warm)", 940.0, 690.0, 780.0))
    }
}
