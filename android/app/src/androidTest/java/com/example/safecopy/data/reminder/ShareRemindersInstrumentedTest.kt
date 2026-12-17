package com.example.safecopy.data.reminder

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Intent
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.await
import androidx.work.workDataOf
import com.example.safecopy.MainActivity
import com.example.safecopy.R
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.TimeUnit

/** Запускается в тестовой установке: удаляет её отложенные напоминания. */
@RunWith(AndroidJUnit4::class)
class ShareRemindersInstrumentedTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val reminders = ShareReminders(context)
    private val workManager = WorkManager.getInstance(context)

    @Before
    @After
    fun cancelTestWork() = runBlocking { reminders.clear() }

    @Suppress("DEPRECATION")
    @Test
    fun chooserSelectionSchedulesReminderForThirtyDays() = runBlocking {
        val before = System.currentTimeMillis()
        val callback = reminders.shareCallback()
        callback.sendIntent(
            context,
            0,
            Intent().putExtra(Intent.EXTRA_CHOSEN_COMPONENT, ComponentName(context, MainActivity::class.java)),
            null,
            null,
        )

        val work = withTimeout(10_000) {
            workManager.getWorkInfosByTagFlow(ShareReminders.WORK_TAG)
                .first { jobs -> jobs.any { it.state == WorkInfo.State.ENQUEUED } }
                .single { it.state == WorkInfo.State.ENQUEUED }
        }
        val delayMillis = TimeUnit.DAYS.toMillis(30)
        assertTrue(work.nextScheduleTimeMillis in (before + delayMillis)..(System.currentTimeMillis() + delayMillis))
    }

    @Test
    fun clearingStorageCancelsPendingWorkAndRejectsLateCallback() = runBlocking {
        val oldGeneration = reminders.generation
        reminders.schedule(oldGeneration)
        assertTrue(hasPendingReminder())

        reminders.clear()
        reminders.schedule(oldGeneration)
        assertTrue(!hasPendingReminder())
    }

    @Test
    fun dueReminderPostsGenericNotification() = runBlocking {
        val manager = checkNotNull(context.getSystemService(NotificationManager::class.java))
        assumeTrue(manager.areNotificationsEnabled())
        val work = OneTimeWorkRequestBuilder<ShareReminderWorker>()
            .setInputData(workDataOf(ShareReminders.GENERATION to reminders.generation))
            .addTag(ShareReminders.WORK_TAG)
            .build()
        workManager.enqueue(work).await()

        val finished = withTimeout(10_000) {
            workManager.getWorkInfoByIdFlow(work.id).first { it?.state?.isFinished == true }
        }
        assertEquals(WorkInfo.State.SUCCEEDED, finished?.state)
        val title = context.getString(R.string.share_reminder_title)
        assertTrue(manager.activeNotifications.any { it.notification.extras.getCharSequence("android.title") == title })
    }

    private suspend fun hasPendingReminder(): Boolean =
        workManager.getWorkInfosByTagFlow(ShareReminders.WORK_TAG).first().any { !it.state.isFinished }
}
