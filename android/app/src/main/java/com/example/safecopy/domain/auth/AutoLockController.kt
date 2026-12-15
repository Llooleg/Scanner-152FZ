package com.example.safecopy.domain.auth

import com.example.safecopy.domain.settings.SecuritySettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Запускает автоблокировку в фоне и отменяет её при возврате в приложение. */
class AutoLockController(
    private val sessionManager: SessionManager,
    private val settingsRepository: SecuritySettingsRepository,
    private val scope: CoroutineScope,
) {
    private var job: Job? = null

    fun onForeground() {
        job?.cancel()
        job = null
    }

    fun onBackground() {
        job?.cancel()
        job = if (sessionManager.isUnlocked.value) {
            val minutes = settingsRepository.settings.value.autoLockMinutes
            scope.launch {
                delay(minutes * MILLIS_PER_MINUTE)
                sessionManager.lock()
            }
        } else {
            null
        }
    }

    private companion object {
        const val MILLIS_PER_MINUTE = 60_000L
    }
}
