package com.example.safecopy.ui.journal

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.safecopy.domain.journal.ShareLogEntry
import com.example.safecopy.domain.journal.ShareLogRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject

data class JournalUiState(
    val entries: List<ShareLogEntry> = emptyList(),
    val query: String = "",
    val isLoading: Boolean = true,
    val loadFailed: Boolean = false,
) {
    val visibleEntries: List<ShareLogEntry>
        get() {
            val query = query.trim()
            if (query.isEmpty()) return entries
            return entries.filter { it.code.contains(query, ignoreCase = true) }
        }
}

@HiltViewModel
class JournalViewModel @Inject constructor(
    shareLogRepository: ShareLogRepository,
) : ViewModel() {
    private val query = MutableStateFlow("")

    val uiState: StateFlow<JournalUiState> = combine(
        shareLogRepository.observeEntries(),
        query,
    ) { entries, query ->
        JournalUiState(entries = entries, query = query, isLoading = false)
    }.catch { e ->
        Log.w(TAG, "Не удалось прочитать журнал отправок", e)
        emit(JournalUiState(query = query.value, isLoading = false, loadFailed = true))
    }.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5_000),
        JournalUiState(),
    )

    fun onQueryChange(value: String) {
        query.value = value
    }

    private companion object {
        const val TAG = "JournalViewModel"
    }
}
