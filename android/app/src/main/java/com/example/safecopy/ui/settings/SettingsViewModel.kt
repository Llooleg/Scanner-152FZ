package com.example.safecopy.ui.settings

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.safecopy.data.export.CopyFileStore
import com.example.safecopy.data.reminder.ShareReminders
import com.example.safecopy.data.settings.AppDataReset
import com.example.safecopy.domain.auth.BiometricAvailability
import com.example.safecopy.domain.auth.BiometricKeyRepository
import com.example.safecopy.domain.auth.SessionManager
import com.example.safecopy.domain.documents.DocumentRepository
import com.example.safecopy.domain.recognition.RecognitionCache
import com.example.safecopy.domain.settings.SecuritySettings
import com.example.safecopy.domain.settings.SecuritySettingsRepository
import com.example.safecopy.domain.watermark.WatermarkTemplate
import com.example.safecopy.ui.auth.BiometricPurpose
import com.example.safecopy.ui.auth.BiometricRequest
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.crypto.Cipher
import javax.inject.Inject
import android.net.Uri
import com.example.safecopy.data.backup.BackupManager

enum class SettingsMessage { BiometricUnavailable, BiometricFailed, WipeFailed, StorageCleared, ClearStorageFailed }

enum class SettingsDeletion { Storage, AppData }

data class SettingsUiState(
    val biometricEnabled: Boolean = false,
    val autoLockMinutes: Int = SecuritySettings.DEFAULT_AUTO_LOCK_MINUTES,
    val blockScreenshots: Boolean = true,
    val hideInRecents: Boolean = true,
    val watermarkTemplate: WatermarkTemplate = WatermarkTemplate.DEFAULT,
    val biometricRequest: BiometricRequest? = null,
    val message: SettingsMessage? = null,
    val deletionInProgress: SettingsDeletion? = null,
    val backupMessage: String? = null,
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val biometricKeys: BiometricKeyRepository,
    private val biometricAvailability: BiometricAvailability,
    private val sessionManager: SessionManager,
    private val securitySettings: SecuritySettingsRepository,
    private val appDataReset: AppDataReset,
    private val documents: DocumentRepository,
    private val copyFiles: CopyFileStore,
    private val recognitionCache: RecognitionCache,
    private val shareReminders: ShareReminders,
    private val backupManager: BackupManager,
) : ViewModel() {
    private val initialSecurity = securitySettings.settings.value
    private val _uiState = MutableStateFlow(
        SettingsUiState(
            biometricEnabled = biometricKeys.isEnrolled(),
            autoLockMinutes = initialSecurity.autoLockMinutes,
            blockScreenshots = initialSecurity.blockScreenshots,
            hideInRecents = initialSecurity.hideInRecents,
            watermarkTemplate = initialSecurity.watermarkTemplate,
        )
    )
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            securitySettings.settings.collect { settings ->
                _uiState.update {
                    it.copy(
                        autoLockMinutes = settings.autoLockMinutes,
                        blockScreenshots = settings.blockScreenshots,
                        hideInRecents = settings.hideInRecents,
                        watermarkTemplate = settings.watermarkTemplate,
                    )
                }
            }
        }
    }

    fun setBiometricEnabled(enabled: Boolean) {
        if (_uiState.value.biometricRequest != null) return
        if (!enabled) {
            biometricKeys.disable()
            _uiState.update { it.copy(biometricEnabled = false) }
            return
        }
        if (!biometricAvailability.canUseStrongBiometric()) {
            _uiState.update { it.copy(message = SettingsMessage.BiometricUnavailable) }
            return
        }
        val cipher = runCatching { biometricKeys.createEnrollmentCipher() }.getOrNull()
        if (cipher == null) {
            _uiState.update { it.copy(message = SettingsMessage.BiometricUnavailable) }
            return
        }
        _uiState.update { it.copy(biometricRequest = BiometricRequest(cipher, BiometricPurpose.Enroll)) }
    }

    fun onBiometricAuthenticated(cipher: Cipher) {
        val enrolled = runCatching {
            biometricKeys.completeEnrollment(cipher, sessionManager.requireMasterKey())
        }.isSuccess
        if (!enrolled) biometricKeys.disable()
        _uiState.update {
            it.copy(
                biometricRequest = null,
                biometricEnabled = enrolled,
                message = if (enrolled) null else SettingsMessage.BiometricFailed,
            )
        }
    }

    fun onBiometricError(cancelledByUser: Boolean) {
        // Ключ уже создан, но не привязан — убираем, чтобы не висел.
        biometricKeys.disable()
        _uiState.update {
            it.copy(
                biometricRequest = null,
                biometricEnabled = false,
                message = if (cancelledByUser) null else SettingsMessage.BiometricFailed,
            )
        }
    }

    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    fun setAutoLockMinutes(minutes: Int) = securitySettings.setAutoLockMinutes(minutes)

    fun setBlockScreenshots(enabled: Boolean) = securitySettings.setBlockScreenshots(enabled)

    fun setHideInRecents(enabled: Boolean) = securitySettings.setHideInRecents(enabled)

    fun setWatermarkTemplate(template: WatermarkTemplate): Boolean =
        securitySettings.setWatermarkTemplate(template)

    fun deleteData(action: SettingsDeletion) {
        if (_uiState.value.deletionInProgress != null || !sessionManager.isUnlocked.value) return
        _uiState.update { it.copy(deletionInProgress = action, message = null) }
        val failure = when (action) {
            SettingsDeletion.Storage -> SettingsMessage.ClearStorageFailed
            SettingsDeletion.AppData -> SettingsMessage.WipeFailed
        }
        viewModelScope.launch {
            val message = try {
                when (action) {
                    SettingsDeletion.Storage -> {
                        withContext(Dispatchers.IO + NonCancellable) {
                            shareReminders.clear()
                            copyFiles.clearTemporary(requireSuccess = true)
                            recognitionCache.clear()
                            documents.clearStorage()
                        }
                        SettingsMessage.StorageCleared
                    }

                    SettingsDeletion.AppData -> {
                        if (withContext(Dispatchers.IO) { appDataReset.request() }) return@launch
                        failure
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w("SettingsViewModel", "Не удалось удалить данные SafeCopy", e)
                failure
            }
            _uiState.update { it.copy(deletionInProgress = null, message = message) }
        }
    }
    fun exportBackup(uri: Uri) {
        viewModelScope.launch {
            val result = backupManager.exportBackup(uri)
            val message = result.fold(
                onSuccess = { "Резервная копия создана" },
                onFailure = { "Ошибка: ${it.message}" }
            )
            _uiState.update { it.copy(backupMessage = message) }
        }
    }

    fun importBackup(uri: Uri) {
        viewModelScope.launch {
            val result = backupManager.importBackup(uri)
            val message = result.fold(
                onSuccess = { "Данные восстановлены" },
                onFailure = { "Ошибка: ${it.message}" }
            )
            _uiState.update { it.copy(backupMessage = message) }
        }
    }

    fun onBackupMessageShown() {
        _uiState.update { it.copy(backupMessage = null) }
    }
}

