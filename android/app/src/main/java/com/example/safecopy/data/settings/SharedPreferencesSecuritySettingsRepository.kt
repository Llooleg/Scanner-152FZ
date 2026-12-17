package com.example.safecopy.data.settings

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.example.safecopy.domain.settings.SecuritySettings
import com.example.safecopy.domain.settings.SecuritySettingsRepository
import com.example.safecopy.domain.watermark.WatermarkTemplate
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject

/** Небольшие несекретные настройки хранятся в SharedPreferences и доступны до разблокировки хранилища. */
class SharedPreferencesSecuritySettingsRepository @Inject constructor(
    @ApplicationContext context: Context,
) : SecuritySettingsRepository {
    private val prefs = context.getSharedPreferences(PREFERENCES_NAME, Context.MODE_PRIVATE)
    private val _settings = MutableStateFlow(prefs.readSettings())
    override val settings: StateFlow<SecuritySettings> = _settings.asStateFlow()

    override fun setAutoLockMinutes(minutes: Int) = update { it.copy(autoLockMinutes = minutes) }

    override fun setBlockScreenshots(enabled: Boolean) = update { it.copy(blockScreenshots = enabled) }

    override fun setHideInRecents(enabled: Boolean) = update { it.copy(hideInRecents = enabled) }

    @Synchronized
    override fun setWatermarkTemplate(template: WatermarkTemplate): Boolean {
        val current = _settings.value
        if (!prefs.edit().putString(KEY_WATERMARK_TEMPLATE, template.pattern).commit()) {
            prefs.edit { putString(KEY_WATERMARK_TEMPLATE, current.watermarkTemplate.pattern) }
            return false
        }
        _settings.value = current.copy(watermarkTemplate = template)
        return true
    }

    @Synchronized
    private fun update(transform: (SecuritySettings) -> SecuritySettings) {
        val updated = transform(_settings.value)
        prefs.edit(commit = true) {
            putInt(KEY_AUTO_LOCK_MINUTES, updated.autoLockMinutes)
            putBoolean(KEY_BLOCK_SCREENSHOTS, updated.blockScreenshots)
            putBoolean(KEY_HIDE_IN_RECENTS, updated.hideInRecents)
        }
        _settings.value = updated
    }

    private fun SharedPreferences.readSettings() = SecuritySettings(
        autoLockMinutes = getInt(KEY_AUTO_LOCK_MINUTES, SecuritySettings.DEFAULT_AUTO_LOCK_MINUTES)
            .takeIf { it in SecuritySettings.AUTO_LOCK_OPTIONS }
            ?: SecuritySettings.DEFAULT_AUTO_LOCK_MINUTES,
        blockScreenshots = getBoolean(KEY_BLOCK_SCREENSHOTS, true),
        hideInRecents = getBoolean(KEY_HIDE_IN_RECENTS, true),
        watermarkTemplate = runCatching { getString(KEY_WATERMARK_TEMPLATE, null) }.getOrNull()
            ?.let(WatermarkTemplate::parse) ?: WatermarkTemplate.DEFAULT,
    )

    private companion object {
        const val PREFERENCES_NAME = "safecopy_security_settings"
        const val KEY_AUTO_LOCK_MINUTES = "auto_lock_minutes"
        const val KEY_BLOCK_SCREENSHOTS = "block_screenshots"
        const val KEY_HIDE_IN_RECENTS = "hide_in_recents"
        const val KEY_WATERMARK_TEMPLATE = "watermark_template"
    }
}
