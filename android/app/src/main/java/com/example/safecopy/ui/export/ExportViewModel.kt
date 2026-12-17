package com.example.safecopy.ui.export

import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.safecopy.data.export.CopyFileStore
import com.example.safecopy.data.reminder.ShareReminders
import com.example.safecopy.domain.export.ExportFile
import com.example.safecopy.domain.export.ExportFormat
import com.example.safecopy.domain.export.ExportOptions
import com.example.safecopy.domain.journal.ShareChannel
import com.example.safecopy.domain.journal.ShareLogDraft
import com.example.safecopy.domain.journal.ShareLogRepository
import com.example.safecopy.domain.model.DocumentType
import com.example.safecopy.domain.watermark.WatermarkDetails
import com.example.safecopy.processing.export.CopyEncoder
import com.example.safecopy.processing.recognition.downscaledCopy
import com.example.safecopy.ui.copyflow.WatermarkedCopy
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

enum class ExportMessage { Saved, SaveFailed, ShareFailed, StorageDenied }

/** Готовые временные файлы, которые экран передаёт в системное меню «Поделиться». */
class ShareRequest(val uris: List<Uri>, val mimeType: String, val reminderCallback: IntentSender?)

data class ExportUiState(
    val documentType: DocumentType? = null,
    val details: WatermarkDetails? = null,
    val thumbnail: Bitmap? = null,
    val options: ExportOptions = ExportOptions(),
    val remindAfterSharing: Boolean = true,
    val isBusy: Boolean = false,
    val message: ExportMessage? = null,
    val shareRequest: ShareRequest? = null,
) {
    val canExport: Boolean get() = details != null && !isBusy
}

@HiltViewModel
class ExportViewModel @Inject constructor(
    private val encoder: CopyEncoder,
    private val fileStore: CopyFileStore,
    private val shareLogRepository: ShareLogRepository,
    private val shareReminders: ShareReminders,
) : ViewModel() {

    private val _uiState = MutableStateFlow(ExportUiState())
    val uiState: StateFlow<ExportUiState> = _uiState.asStateFlow()

    private var copy: WatermarkedCopy? = null
    private var documentId: Long? = null

    /** Вызывается экраном с готовой копией. Повторные вызовы игнорируются. */
    fun start(documentId: Long, type: DocumentType, newCopy: WatermarkedCopy) {
        if (copy != null) return
        this.documentId = documentId
        copy = newCopy
        _uiState.update { it.copy(documentType = type, details = newCopy.details) }
        viewModelScope.launch {
            val thumbnail = withContext(Dispatchers.Default) { newCopy.pages.first().downscaledCopy(THUMBNAIL_SIDE) }
            _uiState.update { it.copy(thumbnail = thumbnail) }
        }
    }

    fun onFormatChange(format: ExportFormat) =
        _uiState.update { it.copy(options = it.options.copy(format = format)) }

    fun onReduceResolutionChange(enabled: Boolean) =
        _uiState.update { it.copy(options = it.options.copy(reduceResolution = enabled)) }

    fun onReminderChange(enabled: Boolean) = _uiState.update { it.copy(remindAfterSharing = enabled) }

    fun onShare(remind: Boolean) = export(ExportMessage.ShareFailed) { files ->
        val uris = fileStore.writeTemporary(files)
        recordIssued(ShareChannel.SHARED)
        val callback = if (remind) {
            withContext(Dispatchers.IO) {
                runCatching { shareReminders.shareCallback() }
                    .onFailure { Log.w(TAG, "Не удалось подготовить напоминание", it) }
                    .getOrNull()
            }
        } else {
            null
        }
        _uiState.update { it.copy(shareRequest = ShareRequest(uris, files.first().mimeType, callback)) }
    }

    fun onSave() = export(ExportMessage.SaveFailed) { files ->
        fileStore.saveToDownloads(files)
        recordIssued(ShareChannel.SAVED_DOWNLOADS)
        _uiState.update { it.copy(message = ExportMessage.Saved) }
    }

    fun onStorageDenied() = _uiState.update { it.copy(message = ExportMessage.StorageDenied) }

    fun onShareHandled() = _uiState.update { it.copy(shareRequest = null) }

    fun onMessageShown() = _uiState.update { it.copy(message = null) }

    private suspend fun recordIssued(channel: ShareChannel) {
        val source = checkNotNull(copy)
        shareLogRepository.record(
            ShareLogDraft(
                documentId = checkNotNull(documentId),
                recipient = source.details.recipient,
                purpose = source.details.purpose,
                channel = channel,
                code = source.details.code,
            )
        )
    }

    private fun export(failure: ExportMessage, deliver: suspend (List<ExportFile>) -> Unit) {
        val state = _uiState.value
        val source = copy ?: return
        val type = state.documentType ?: return
        if (!state.canExport) return
        _uiState.update { it.copy(isBusy = true) }
        viewModelScope.launch {
            try {
                deliver(encoder.encode(source.pages, type, source.details.code, state.options))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Экспорт не удался", e)
                _uiState.update { it.copy(message = failure) }
            } finally {
                _uiState.update { it.copy(isBusy = false) }
            }
        }
    }

    /** Экран экспорта закрыт (или сессия заблокирована): временные копии больше не нужны. */
    override fun onCleared() {
        fileStore.clearTemporary()
    }

    private companion object {
        const val TAG = "ExportViewModel"
        const val THUMBNAIL_SIDE = 400
    }
}
