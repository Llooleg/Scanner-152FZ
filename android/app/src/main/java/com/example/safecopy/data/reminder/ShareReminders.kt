package com.example.safecopy.data.reminder

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentSender
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import com.example.safecopy.MainActivity
import com.example.safecopy.R
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.util.UUID
import java.util.concurrent.TimeUnit
import javax.inject.Inject

/** Хранит только номер поколения очистки. Напоминанию не нужны данные журнала и ключ хранилища. */
class ShareReminders @Inject constructor(@ApplicationContext private val context: Context) {
    private val preferences = context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    internal val generation get() = preferences.getLong(GENERATION, 0)

    fun shareCallback(): IntentSender {
        val callback = Intent(context, ShareTargetReceiver::class.java)
            .setData(Uri.fromParts("safecopy-reminder", UUID.randomUUID().toString(), null))
            .putExtra(GENERATION, generation)
        val mutable = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) PendingIntent.FLAG_MUTABLE else 0
        return PendingIntent.getBroadcast(context, 0, callback, PendingIntent.FLAG_ONE_SHOT or mutable).intentSender
    }

    internal suspend fun schedule(requestGeneration: Long) {
        mutex.withLock {
            if (requestGeneration != generation) return
            val work = OneTimeWorkRequestBuilder<ShareReminderWorker>()
                .setInputData(workDataOf(GENERATION to requestGeneration))
                .setInitialDelay(30, TimeUnit.DAYS)
                .addTag(WORK_TAG)
                .build()
            WorkManager.getInstance(context).enqueue(work).await()
        }
    }

    suspend fun clear() {
        mutex.withLock {
            // Даже запоздалый результат Sharesheet больше не сможет поставить старое напоминание.
            check(preferences.edit().putLong(GENERATION, generation + 1).commit())
            WorkManager.getInstance(context).cancelAllWorkByTag(WORK_TAG).await()
            context.getSystemService(NotificationManager::class.java)?.cancel(NOTIFICATION_ID)
        }
    }

    internal suspend fun notifyIfCurrent(requestGeneration: Long) {
        mutex.withLock {
            if (requestGeneration != generation) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
            ) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (!manager.areNotificationsEnabled()) return
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    context.getString(R.string.share_reminder_channel),
                    NotificationManager.IMPORTANCE_DEFAULT,
                )
            )
            val launch = Intent(context, MainActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            val openApp = PendingIntent.getActivity(context, 0, launch, PendingIntent.FLAG_IMMUTABLE)
            val text = context.getString(R.string.share_reminder_text)
            val notification = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_reminder_notification)
                .setContentTitle(context.getString(R.string.share_reminder_title))
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setContentIntent(openApp)
                .setAutoCancel(true)
                .setVisibility(NotificationCompat.VISIBILITY_PRIVATE)
                .build()
            manager.notify(NOTIFICATION_ID, notification)
        }
    }

    internal companion object {
        const val GENERATION = "reminder_generation"
        const val WORK_TAG = "share_reminder"
        private const val PREFERENCES = "share_reminders"
        private const val CHANNEL_ID = "copy_deletion_reminders"
        private const val NOTIFICATION_ID = 30

        // Receiver, Worker и очистка хранилища выполняются в одном процессе.
        private val mutex = Mutex()
    }
}
