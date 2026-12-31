package com.titan.core.planner

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** WorkManager-backed reminder worker that posts a real Android notification. */
class ReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val title = inputData.getString("title") ?: "Titan Reminder"
        val id = inputData.getString("id") ?: title
        showNotification(applicationContext, id.hashCode(), title)
        return Result.success()
    }

    companion object {
        private const val CHANNEL_ID = "titan_reminders"

        fun showNotification(context: Context, notifId: Int, text: String) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val ch = NotificationChannel(CHANNEL_ID, "Titan Reminders", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Scheduled reminders and morning briefs from PROJECT TITAN"
                }
                nm.createNotificationChannel(ch)
            }
            val n = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(android.R.drawable.ic_popup_reminder)
                .setContentTitle("PROJECT TITAN Reminder")
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .setAutoCancel(true)
                .build()
            nm.notify(notifId, n)
        }
    }
}

class ReminderScheduler(private val context: Context) {
    fun scheduleReminder(id: String, title: String, delayMinutes: Long) {
        val data = Data.Builder()
            .putString("id", id)
            .putString("title", title)
            .build()
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(delayMinutes.coerceAtLeast(1), TimeUnit.MINUTES)
            .setInputData(data)
            .addTag("titan_reminder_$id")
            .build()
        WorkManager.getInstance(context).enqueue(request)
    }

    fun showImmediate(title: String) {
        ReminderWorker.showNotification(context, title.hashCode(), title)
    }

    fun cancelReminder(id: String) {
        WorkManager.getInstance(context).cancelAllWorkByTag("titan_reminder_$id")
    }
}
