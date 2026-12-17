package com.example.safecopy.domain.settings

import com.example.safecopy.domain.watermark.WatermarkTemplate
import kotlinx.coroutines.flow.StateFlow

/** Пользовательские параметры защиты разблокированного приложения. */
data class SecuritySettings(
    val autoLockMinutes: Int = DEFAULT_AUTO_LOCK_MINUTES,
    val blockScreenshots: Boolean = true,
    val hideInRecents: Boolean = true,
    val watermarkTemplate: WatermarkTemplate = WatermarkTemplate.DEFAULT,
) {
    init {
        require(autoLockMinutes in AUTO_LOCK_OPTIONS) { "Недопустимый интервал автоблокировки" }
    }

    companion object {
        const val DEFAULT_AUTO_LOCK_MINUTES = 1
        val AUTO_LOCK_OPTIONS = listOf(1, 5, 15, 30)
    }
}

interface SecuritySettingsRepository {
    val settings: StateFlow<SecuritySettings>

    fun setAutoLockMinutes(minutes: Int)

    fun setBlockScreenshots(enabled: Boolean)

    fun setHideInRecents(enabled: Boolean)

    fun setWatermarkTemplate(template: WatermarkTemplate): Boolean
}
