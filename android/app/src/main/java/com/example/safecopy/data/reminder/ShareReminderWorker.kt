package com.example.safecopy.data.reminder

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

class ShareReminderWorker(context: Context, parameters: WorkerParameters) : CoroutineWorker(context, parameters) {
    override suspend fun doWork(): Result {
        ShareReminders(applicationContext).notifyIfCurrent(inputData.getLong(ShareReminders.GENERATION, -1))
        return Result.success()
    }
}
