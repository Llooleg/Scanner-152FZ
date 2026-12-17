package com.example.safecopy.data.reminder

import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.service.chooser.ChooserResult
import android.util.Log
import androidx.core.content.IntentCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Планирует напоминание после выбора приложения в системном меню отправки. */
class ShareTargetReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (!intent.hasExtra(ShareReminders.GENERATION) || !intent.hasSelectedTarget()) return
        val generation = intent.getLongExtra(ShareReminders.GENERATION, -1)
        val result = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                ShareReminders(context.applicationContext).schedule(generation)
            } catch (e: Exception) {
                Log.w("ShareTargetReceiver", "Не удалось запланировать напоминание", e)
            } finally {
                result.finish()
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun Intent.hasSelectedTarget(): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.VANILLA_ICE_CREAM) {
            val result = IntentCompat.getParcelableExtra(this, Intent.EXTRA_CHOOSER_RESULT, ChooserResult::class.java)
            if (result != null) return result.selectedComponent != null
        }
        return IntentCompat.getParcelableExtra(this, Intent.EXTRA_CHOSEN_COMPONENT, ComponentName::class.java) != null
    }
}
