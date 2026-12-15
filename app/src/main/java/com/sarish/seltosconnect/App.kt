package com.sarish.seltosconnect

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.sarish.seltosconnect.obd.ObdManager
import com.sarish.seltosconnect.reminders.ReminderWorker
import java.util.concurrent.TimeUnit

class App : Application() {

    override fun onCreate() {
        super.onCreate()
        instance = this
        obd = ObdManager(this)
        createChannels()
        WorkManager.getInstance(this).enqueueUniquePeriodicWork(
            "reminder-check",
            ExistingPeriodicWorkPolicy.KEEP,
            PeriodicWorkRequestBuilder<ReminderWorker>(1, TimeUnit.DAYS).build()
        )
    }

    private fun createChannels() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CH_REMINDERS, "Service & document reminders", NotificationManager.IMPORTANCE_DEFAULT)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_TRIP, "Trip recording", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_PARKING, "Parking spot", NotificationManager.IMPORTANCE_LOW)
        )
        nm.createNotificationChannel(
            NotificationChannel(CH_ALERTS, "Car health alerts", NotificationManager.IMPORTANCE_HIGH)
        )
    }

    companion object {
        const val CH_REMINDERS = "reminders"
        const val CH_TRIP = "trip"
        const val CH_PARKING = "parking"
        const val CH_ALERTS = "alerts"

        lateinit var instance: App
            private set
        lateinit var obd: ObdManager
            private set
    }
}
