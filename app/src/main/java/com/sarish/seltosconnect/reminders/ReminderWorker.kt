package com.sarish.seltosconnect.reminders

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.sarish.seltosconnect.App
import com.sarish.seltosconnect.MainActivity
import com.sarish.seltosconnect.data.Reminder
import com.sarish.seltosconnect.data.Store
import java.util.concurrent.TimeUnit

enum class DueState { OK, SOON, OVERDUE, NONE }

object Due {
    const val SOON_DAYS = 15L
    const val SOON_KM = 500

    fun state(r: Reminder, odo: Int?, now: Long = System.currentTimeMillis()): DueState {
        val states = mutableListOf<DueState>()
        r.dueDate?.let {
            val days = TimeUnit.MILLISECONDS.toDays(it - now)
            states += when { it < now -> DueState.OVERDUE; days <= SOON_DAYS -> DueState.SOON; else -> DueState.OK }
        }
        if (r.dueKm != null && odo != null) {
            val left = r.dueKm - odo
            states += when { left <= 0 -> DueState.OVERDUE; left <= SOON_KM -> DueState.SOON; else -> DueState.OK }
        }
        return states.maxByOrNull { it.ordinal } ?: DueState.NONE
    }
}

/** Runs once a day and notifies about anything due soon or overdue. */
class ReminderWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {

    override suspend fun doWork(): Result {
        val c = applicationContext
        val odo = Store.estimatedOdometer(c)
        val nm = c.getSystemService(NotificationManager::class.java)
        Store.reminders(c).forEach { r ->
            val st = Due.state(r, odo)
            if (st == DueState.SOON || st == DueState.OVERDUE) {
                val open = PendingIntent.getActivity(
                    c, 3, Intent(c, MainActivity::class.java).putExtra("tab", 3), PendingIntent.FLAG_IMMUTABLE
                )
                val n = NotificationCompat.Builder(c, App.CH_REMINDERS)
                    .setSmallIcon(android.R.drawable.ic_popup_reminder)
                    .setContentTitle(if (st == DueState.OVERDUE) "${r.title} is overdue" else "${r.title} due soon")
                    .setContentText(describe(r, odo))
                    .setContentIntent(open)
                    .setAutoCancel(true)
                    .build()
                try { nm.notify(r.id.toInt(), n) } catch (_: SecurityException) { }
            }
        }
        return Result.success()
    }

    companion object {
        fun describe(r: Reminder, odo: Int?): String {
            val parts = mutableListOf<String>()
            r.dueDate?.let {
                val days = TimeUnit.MILLISECONDS.toDays(it - System.currentTimeMillis())
                parts += if (days < 0) "${-days} days ago" else if (days == 0L) "today" else "in $days days"
            }
            if (r.dueKm != null) {
                parts += if (odo != null) {
                    val left = r.dueKm - odo
                    if (left <= 0) "%,d km over".format(-left) else "in %,d km".format(left)
                } else "at %,d km".format(r.dueKm)
            }
            return parts.joinToString(" · ").ifEmpty { "No due date set" }
        }
    }
}
