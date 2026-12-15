package com.sarish.seltosconnect

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat

object Notify {
    /** tab: 0 Live, 1 Health, 2 My car, 3 Reminders, 4 AI */
    fun send(c: Context, channel: String, id: Int, title: String, text: String, tab: Int, icon: Int = android.R.drawable.stat_notify_error) {
        val open = PendingIntent.getActivity(
            c, id, Intent(c, MainActivity::class.java).putExtra("tab", tab),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val n = NotificationCompat.Builder(c, channel)
            .setSmallIcon(icon)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        try { c.getSystemService(NotificationManager::class.java).notify(id, n) } catch (_: SecurityException) { }
    }
}
