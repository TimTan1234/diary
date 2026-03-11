package com.example.diary.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.diary.data.DiaryRepository
import com.example.diary.data.EntryStatus
import com.example.diary.util.DateFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DiaryEditorUiState(
    val entryId: String? = null,
    val dateLabel: String = DateFormatter.formatDay(System.currentTimeMillis()),
    val title: String = "",
    val content: String = "",
    val weather: String = "",
    val location: String = "",
    val isDraft: Boolean = true,
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)

private data class DiaryDraftSnapshot(
    val title: String,
    val content: String,
    val weather: String,
    val location: String,
    val isDraft: Boolean
) {
    fun isBlank(): Boolean {
        return title.isBlank() && content.isBlank() && weather.isBlank() && location.isBlank()
    }

    fun hasSameContent(other: DiaryDraftSnapshot): Boolean {
        return title == other.title &&
            content == other.content &&
            weather == other.weather &&
            location == other.location
    }

    companion object {
        fun fromState(state: DiaryEditorUiState): DiaryDraftSnapshot {
            return DiaryDraftSnapshot(
                title = state.title,
                content = state.content,
                weather = state.weather,
                location = state.location,
                isDraft = state.isDraft
            )
        }

        val Empty = DiaryDraftSnapshot(
            title = "",
            content = "",
            weather = "",
            location = "",
            isDraft = true
        )
    }
}

class DiaryEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DiaryRepository.getInstance(application)

    private val _uiState = MutableStateFlow(DiaryEditorUiState())
    val uiState: StateFlow<DiaryEditorUiState> = _uiState.asStateFlow()

    private var loadedEntryId: String? = null
    private var autoSaveJob: Job? = null
    private var latestSavedSnapshot: DiaryDraftSnapshot = DiaryDraftSnapshot.Empty

    fun loadEntry(entryId: String?) {
        if (loadedEntryId == entryId) return
        loadedEntryId = entryId
        autoSaveJob?.cancel()

        if (entryId.isNullOrBlank() || entryId == "new") {
            _uiState.value = DiaryEditorUiState(entryId = null)
            latestSavedSnapshot = DiaryDraftSnapshot.Empty
            return
        }

        viewModelScope.launch {
            val existingEntry = repository.findEntryById(entryId)
            if (existingEntry == null) {
                _uiState.update {
                    it.copy(
                        entryId = null,
                        errorMessage = "Entry not found. Starting a new one instead."
                    )
                }
                latestSavedSnapshot = DiaryDraftSnapshot.fromState(_uiState.value)
                return@launch
            }

            val loadedState = DiaryEditorUiState(
                entryId = existingEntry.id,
                dateLabel = DateFormatter.formatDay(existingEntry.createdAt),
                title = existingEntry.title,
                content = existingEntry.content,
                weather = existingEntry.weather,
                location = existingEntry.location,
                isDraft = existingEntry.status == EntryStatus.DRAFT
            )
            _uiState.value = loadedState
            latestSavedSnapshot = DiaryDraftSnapshot.fromState(loadedState)
        }
    }

    fun onTitleChange(value: String) {
        _uiState.update { it.copy(title = value, isDraft = true, errorMessage = null) }
        scheduleAutoSave()
    }

    fun onContentChange(value: String) {
        _uiState.update { it.copy(content = value, isDraft = true, errorMessage = null) }
        scheduleAutoSave()
    }

    fun onWeatherChange(value: String) {
        _uiState.update { it.copy(weather = value, isDraft = true, errorMessage = null) }
        scheduleAutoSave()
    }

    fun onLocationChange(value: String) {
        _uiState.update { it.copy(location = value, isDraft = true, errorMessage = null) }
        scheduleAutoSave()
    }

    fun markAsDraft() {
        _uiState.update { it.copy(isDraft = true, errorMessage = null) }
        scheduleAutoSave()
    }

    fun flushPendingAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            persistDraftIfNeeded()
        }
    }

    fun saveEntry(onSuccess: () -> Unit) {
        val currentState = _uiState.value
        if (currentState.isSaving) return

        if (currentState.title.isBlank() && currentState.content.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Title or content is required.") }
            return
        }

        autoSaveJob?.cancel()

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }
            runCatching {
                repository.saveEntry(
                    entryId = currentState.entryId,
                    title = currentState.title,
                    content = currentState.content,
                    weather = currentState.weather,
                    location = currentState.location
                )
            }.onSuccess { savedId ->
                val normalizedTitle = currentState.title.trim()
                val normalizedContent = currentState.content.trim()
                val normalizedWeather = currentState.weather.trim()
                val normalizedLocation = currentState.location.trim()

                latestSavedSnapshot = DiaryDraftSnapshot(
                    title = normalizedTitle,
                    content = normalizedContent,
                    weather = normalizedWeather,
                    location = normalizedLocation,
                    isDraft = false
                )

                _uiState.update {
                    it.copy(
                        entryId = savedId,
                        title = normalizedTitle,
                        content = normalizedContent,
                        weather = normalizedWeather,
                        location = normalizedLocation,
                        isDraft = false,
                        isSaving = false
                    )
                }
                onSuccess()
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Failed to save entry. Please try again."
                    )
                }
            }
        }
    }

    private fun scheduleAutoSave() {
        autoSaveJob?.cancel()
        autoSaveJob = viewModelScope.launch {
            delay(AUTO_SAVE_DEBOUNCE_MS)
            persistDraftIfNeeded()
        }
    }

    private suspend fun persistDraftIfNeeded() {
        val currentState = _uiState.value
        if (currentState.isSaving) return

        val draftState = currentState.copy(isDraft = true)
        val snapshot = DiaryDraftSnapshot.fromState(draftState)

        if (snapshot.isBlank() && currentState.entryId == null) return
        if (!currentState.isDraft && snapshot.hasSameContent(latestSavedSnapshot)) return
        if (snapshot == latestSavedSnapshot) return

        runCatching {
            repository.saveDraft(
                entryId = currentState.entryId,
                title = currentState.title,
                content = currentState.content,
                weather = currentState.weather,
                location = currentState.location
            )
        }.onSuccess { savedId ->
            latestSavedSnapshot = snapshot
            _uiState.update {
                it.copy(
                    entryId = savedId,
                    isDraft = true
                )
            }
        }
    }

    override fun onCleared() {
        autoSaveJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val AUTO_SAVE_DEBOUNCE_MS = 1200L
    }
}
