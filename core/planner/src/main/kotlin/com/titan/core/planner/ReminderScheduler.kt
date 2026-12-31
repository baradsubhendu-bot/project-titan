package com.titan.core.planner

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import java.util.concurrent.TimeUnit

/** WorkManager-backed reminder scheduler compatible with Android Doze & background restrictions. */
class ReminderWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        val title = inputData.getString("title") ?: "Titan Reminder"
        // Actual notification dispatch is wired via a NotificationCompat helper in :app
        android.util.Log.i("TitanReminder", "Reminder triggered: $title")
        return Result.success()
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

    fun cancelReminder(id: String) {
        WorkManager.getInstance(context).cancelAllWorkByTag("titan_reminder_$id")
    }
}
