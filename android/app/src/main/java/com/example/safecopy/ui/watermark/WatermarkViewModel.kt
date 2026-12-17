package com.example.safecopy.ui.watermark

import android.graphics.Bitmap
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.safecopy.data.contacts.ContactNameReader
import com.example.safecopy.domain.journal.ShareLogRepository
import com.example.safecopy.domain.settings.SecuritySettingsRepository
import com.example.safecopy.domain.watermark.CopyCodeGenerator
import com.example.safecopy.domain.watermark.WatermarkDetails
import com.example.safecopy.processing.recognition.downscaledCopy
import com.example.safecopy.processing.watermark.WatermarkRenderer
import com.example.safecopy.ui.copyflow.WatermarkedCopy
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject

data class WatermarkUiState(
    /** null, пока экран не передал страницы. */
    val details: WatermarkDetails? = null,
    val pageCount: Int = 0,
    val currentPage: Int = 0,
    /** Уменьшенная текущая страница со знаком. */
    val preview: Bitmap? = null,
    val contactFailed: Boolean = false,
    val codeFailed: Boolean = false,
    val isGeneratingCode: Boolean = false,
    val isRendering: Boolean = false,
    /** Готовая копия — экран передаёт её дальше по конвейеру. */
    val rendered: WatermarkedCopy? = null,
) {
    val canProceed: Boolean
        get() = details?.isComplete == true && pageCount > 0 && !isRendering && !isGeneratingCode && !codeFailed
}

@HiltViewModel
class WatermarkViewModel @Inject constructor(
    private val codeGenerator: CopyCodeGenerator,
    private val contactNameReader: ContactNameReader,
    private val shareLogRepository: ShareLogRepository,
    private val securitySettings: SecuritySettingsRepository,
) : ViewModel() {

    private val _uiState = MutableStateFlow(WatermarkUiState())
    val uiState: StateFlow<WatermarkUiState> = _uiState.asStateFlow()

    private var pages: List<Bitmap> = emptyList()
    private var previewSources: List<Bitmap> = emptyList()
    private var previewJob: Job? = null
    private var codeJob: Job? = null

    /**
     * Вызывается экраном с замаскированными страницами. Повторные вызовы игнорируются.
     * [saved] — данные, введённые до возврата к маскированию: код и поля формы сохраняются.
     */
    fun start(maskedPages: List<Bitmap>, saved: WatermarkDetails?) {
        if (pages.isNotEmpty() || maskedPages.isEmpty()) return
        pages = maskedPages
        val savedDetails = saved?.copy(
            date = LocalDate.now(),
            template = securitySettings.settings.value.watermarkTemplate,
        )
        _uiState.update { it.copy(details = savedDetails, pageCount = maskedPages.size) }
        if (savedDetails == null) {
            generateUniqueCode()
        } else {
            refreshPreview()
        }
    }

    /** Копию с этим кодом уже отправили: новая получает другой код, чтобы код указывал на одного получателя. */
    fun onCodeIssued(code: String) {
        if (_uiState.value.details?.code == code) generateUniqueCode()
    }

    private fun generateUniqueCode() {
        codeJob?.cancel()
        _uiState.update { it.copy(isGeneratingCode = true, codeFailed = false) }
        codeJob = viewModelScope.launch {
            try {
                val code = codeGenerator.nextUnique(shareLogRepository::codeExists)
                val today = LocalDate.now()
                _uiState.update { state ->
                    val details = state.details ?: WatermarkDetails(
                        code = code,
                        date = today,
                        template = securitySettings.settings.value.watermarkTemplate,
                    )
                    state.copy(
                        details = details.copy(code = code, date = today),
                        isGeneratingCode = false,
                    )
                }
                refreshPreview()
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Не удалось создать уникальный код копии", e)
                _uiState.update { it.copy(isGeneratingCode = false, codeFailed = true) }
            }
        }
    }

    fun onRecipientChange(value: String) {
        _uiState.update { it.copy(contactFailed = false) }
        updateDetails { it.copy(recipient = value.take(WatermarkDetails.MAX_FIELD_LENGTH)) }
    }

    fun onPurposeChange(value: String) =
        updateDetails { it.copy(purpose = value.take(WatermarkDetails.MAX_FIELD_LENGTH)) }

    fun onOpacityChange(percent: Int) = updateDetails {
        it.copy(opacityPercent = percent.coerceIn(WatermarkDetails.MIN_OPACITY, WatermarkDetails.MAX_OPACITY))
    }

    fun onPageSelected(index: Int) {
        if (index !in pages.indices) return
        _uiState.update { it.copy(currentPage = index) }
        refreshPreview()
    }

    fun onContactPicked(contact: Uri) {
        viewModelScope.launch {
            val name = try {
                contactNameReader.read(contact)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.w(TAG, "Не удалось прочитать контакт", e)
                null
            }
            if (name != null) onRecipientChange(name) else onContactFailed()
        }
    }

    fun onContactFailed() = _uiState.update { it.copy(contactFailed = true) }

    fun onNext() {
        val state = _uiState.value
        val details = state.details ?: return
        if (!state.canProceed) return
        _uiState.update { it.copy(isRendering = true) }
        viewModelScope.launch {
            val rendered = withContext(Dispatchers.Default) { pages.map { WatermarkRenderer.render(it, details) } }
            _uiState.update { it.copy(isRendering = false, rendered = WatermarkedCopy(details, rendered)) }
        }
    }

    fun onRenderedHandled() = _uiState.update { it.copy(rendered = null) }

    private fun updateDetails(transform: (WatermarkDetails) -> WatermarkDetails) {
        _uiState.update { state -> state.copy(details = state.details?.let(transform)) }
        refreshPreview()
    }

    private fun refreshPreview() {
        previewJob?.cancel()
        previewJob = viewModelScope.launch {
            if (previewSources.isEmpty()) {
                previewSources = withContext(Dispatchers.Default) { pages.map { it.downscaledCopy(PREVIEW_SIDE) } }
            }
            val state = _uiState.value
            val details = state.details ?: return@launch
            val source = previewSources.getOrNull(state.currentPage) ?: return@launch
            val preview = withContext(Dispatchers.Default) { WatermarkRenderer.render(source, details) }
            _uiState.update { it.copy(preview = preview) }
        }
    }

    private companion object {
        const val TAG = "WatermarkViewModel"
        const val PREVIEW_SIDE = 1000
    }
}
