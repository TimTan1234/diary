package com.example.diary.ui.viewmodel

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.diary.data.DiaryMediaType
import com.example.diary.data.DiaryRepository
import com.example.diary.data.EntryStatus
import com.example.diary.data.autodetect.LocationWeatherDetector
import com.example.diary.data.local.DiaryEntryEntity
import com.example.diary.data.local.DiaryMediaEntity
import com.example.diary.util.DateFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import kotlin.math.max
import kotlin.math.min

private const val DEFAULT_FONT_FAMILY = "sans"
private const val DEFAULT_FONT_SIZE_SP = 18f
private const val EDITOR_STATE_PREFS = "diary_editor_state"
private const val KEY_LAST_EDITING_DRAFT_ID = "last_editing_draft_id"

data class ContentStyleSpan(
    val start: Int,
    val end: Int,
    val fontFamily: String? = null,
    val fontSizeSp: Float? = null,
    val isBold: Boolean? = null,
    val isItalic: Boolean? = null
)

data class DiaryAttachmentUiItem(
    val id: String,
    val uri: String,
    val type: String,
    val displayName: String
)

data class DiaryEditorUiState(
    val entryId: String? = null,
    val dateLabel: String = DateFormatter.formatDay(System.currentTimeMillis()),
    val title: String = "",
    val content: String = "",
    val weather: String = "",
    val location: String = "",
    val autoWeather: String = "",
    val autoLocation: String = "",
    val isDraft: Boolean = true,
    val isBookmarked: Boolean = false,
    val fontFamily: String = DEFAULT_FONT_FAMILY,
    val fontSizeSp: Float = DEFAULT_FONT_SIZE_SP,
    val isBold: Boolean = false,
    val isItalic: Boolean = false,
    val contentStyleSpans: List<ContentStyleSpan> = emptyList(),
    val mediaItems: List<DiaryAttachmentUiItem> = emptyList(),
    val shouldRequestLocationPermission: Boolean = false,
    val isSaving: Boolean = false,
    val errorMessage: String? = null
)

private data class DiaryDraftSnapshot(
    val title: String,
    val content: String,
    val weather: String,
    val location: String,
    val isBookmarked: Boolean,
    val fontFamily: String,
    val fontSizeSp: Float,
    val isBold: Boolean,
    val isItalic: Boolean,
    val styleSignature: String,
    val mediaCount: Int,
    val isDraft: Boolean
) {
    fun isBlank(): Boolean {
        return title.isBlank() &&
            content.isBlank() &&
            weather.isBlank() &&
            location.isBlank() &&
            mediaCount == 0
    }

    fun hasSameContent(other: DiaryDraftSnapshot): Boolean {
        return title == other.title &&
            content == other.content &&
            weather == other.weather &&
            location == other.location &&
            isBookmarked == other.isBookmarked &&
            fontFamily == other.fontFamily &&
            fontSizeSp == other.fontSizeSp &&
            isBold == other.isBold &&
            isItalic == other.isItalic &&
            styleSignature == other.styleSignature &&
            mediaCount == other.mediaCount
    }

    companion object {
        fun fromState(state: DiaryEditorUiState): DiaryDraftSnapshot {
            return DiaryDraftSnapshot(
                title = state.title,
                content = state.content,
                weather = state.weather,
                location = state.location,
                isBookmarked = state.isBookmarked,
                fontFamily = state.fontFamily,
                fontSizeSp = state.fontSizeSp,
                isBold = state.isBold,
                isItalic = state.isItalic,
                styleSignature = serializeContentStyleSpans(state.contentStyleSpans),
                mediaCount = state.mediaItems.size,
                isDraft = state.isDraft
            )
        }

        val Empty = DiaryDraftSnapshot(
            title = "",
            content = "",
            weather = "",
            location = "",
            isBookmarked = false,
            fontFamily = DEFAULT_FONT_FAMILY,
            fontSizeSp = DEFAULT_FONT_SIZE_SP,
            isBold = false,
            isItalic = false,
            styleSignature = "",
            mediaCount = 0,
            isDraft = true
        )
    }
}

class DiaryEditorViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DiaryRepository.getInstance(application)
    private val locationWeatherDetector = LocationWeatherDetector(application.applicationContext)
    private val editorPrefs = application.getSharedPreferences(EDITOR_STATE_PREFS, Context.MODE_PRIVATE)

    private val _uiState = MutableStateFlow(DiaryEditorUiState())
    val uiState: StateFlow<DiaryEditorUiState> = _uiState.asStateFlow()

    private var loadedEntryId: String? = null
    private var autoSaveJob: Job? = null
    private var latestSavedSnapshot: DiaryDraftSnapshot = DiaryDraftSnapshot.Empty

    private var autoDetectionSucceededForCurrentEntry = false
    private var autoDetectionInProgress = false
    private var autoDetectionAttemptCount = 0
    private var lastAutoDetectionAttemptAtMs = 0L
    private var locationPermissionRequestTriggeredForCurrentEntry = false

    fun loadEntry(entryId: String?) {
        if (loadedEntryId == entryId) return
        loadedEntryId = entryId
        autoSaveJob?.cancel()

        if (entryId.isNullOrBlank() || entryId == "new") {
            viewModelScope.launch {
                val draftIdToRecover = getLastEditingDraftId()
                val recoveredDraft = if (draftIdToRecover.isNullOrBlank()) {
                    null
                } else {
                    repository.findEntryById(draftIdToRecover)?.takeIf { it.status == EntryStatus.DRAFT }
                }

                if (recoveredDraft != null) {
                    loadedEntryId = recoveredDraft.id
                    applyLoadedEntry(recoveredDraft)
                } else {
                    clearLastEditingDraftId()
                    resetAutoDetectionState()
                    _uiState.value = DiaryEditorUiState(entryId = null)
                    latestSavedSnapshot = DiaryDraftSnapshot.Empty
                    triggerInitialAutoDetectionIfNeeded()
                }
            }
            return
        }

        viewModelScope.launch {
            val existingEntry = repository.findEntryById(entryId)
            if (existingEntry == null) {
                clearLastEditingDraftId()
                resetAutoDetectionState()
                _uiState.update {
                    it.copy(
                        entryId = null,
                        shouldRequestLocationPermission = false,
                        errorMessage = "Entry not found. Starting a new one instead."
                    )
                }
                latestSavedSnapshot = DiaryDraftSnapshot.fromState(_uiState.value)
                triggerInitialAutoDetectionIfNeeded()
                return@launch
            }

            applyLoadedEntry(existingEntry)
        }
    }

    private suspend fun applyLoadedEntry(existingEntry: DiaryEntryEntity) {
        val attachments = repository.getMediaByEntryId(existingEntry.id)
            .map { it.toUiItem() }

        val parsedSpans = parseContentStyleSpans(existingEntry.contentStyleSpans)
            .sanitize(existingEntry.content.length)

        val loadedState = DiaryEditorUiState(
            entryId = existingEntry.id,
            dateLabel = DateFormatter.formatDay(existingEntry.createdAt),
            title = existingEntry.title,
            content = existingEntry.content,
            weather = existingEntry.weather,
            location = existingEntry.location,
            autoWeather = existingEntry.weather,
            autoLocation = existingEntry.location,
            isDraft = existingEntry.status == EntryStatus.DRAFT,
            isBookmarked = existingEntry.isBookmarked,
            fontFamily = existingEntry.fontFamily,
            fontSizeSp = existingEntry.fontSizeSp.coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP),
            isBold = existingEntry.isBold,
            isItalic = existingEntry.isItalic,
            contentStyleSpans = parsedSpans,
            mediaItems = attachments,
            shouldRequestLocationPermission = false
        )
        _uiState.value = loadedState
        latestSavedSnapshot = DiaryDraftSnapshot.fromState(loadedState)

        if (loadedState.isDraft) {
            setLastEditingDraftId(loadedState.entryId)
        } else {
            clearLastEditingDraftId()
        }

        resetAutoDetectionState()
        if (loadedState.weather.isNotBlank() || loadedState.location.isNotBlank()) {
            autoDetectionSucceededForCurrentEntry = true
        } else {
            triggerInitialAutoDetectionIfNeeded()
        }
    }

    fun onEditorForegrounded() {
        if (shouldRetryAutoDetection()) {
            detectAndPersistInitialMetadata(force = false)
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        locationPermissionRequestTriggeredForCurrentEntry = true
        _uiState.update { it.copy(shouldRequestLocationPermission = false) }
        if (granted) {
            detectAndPersistInitialMetadata(force = true)
        }
    }

    fun onTitleChange(value: String) {
        _uiState.update { it.copy(title = value, isDraft = true, errorMessage = null) }
        scheduleAutoSave()
    }

    fun onContentChange(value: String) {
        onContentFieldChanged(value, value.length, value.length)
    }

    fun onContentFieldChanged(value: String, selectionStart: Int, selectionEnd: Int) {
        val currentState = _uiState.value
        if (value == currentState.content) {
            if (selectionStart != selectionEnd) {
                _uiState.update { it.copy(errorMessage = null) }
            }
            return
        }

        val adjustedSpans = adjustSpansForTextChange(
            oldText = currentState.content,
            newText = value,
            spans = currentState.contentStyleSpans
        )

        _uiState.update {
            it.copy(
                content = value,
                contentStyleSpans = adjustedSpans,
                isDraft = true,
                errorMessage = null
            )
        }

        if (selectionStart != selectionEnd) {
            _uiState.update { it.copy(errorMessage = null) }
        }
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

    fun applyFontFamilyToSelection(fontFamily: String, selectionStart: Int, selectionEnd: Int) {
        _uiState.update { it.copy(fontFamily = fontFamily, errorMessage = null) }
        applyStyleToSelection(
            selectionStart = selectionStart,
            selectionEnd = selectionEnd,
            fontFamily = fontFamily
        )
    }

    fun applyFontSizeDeltaToSelection(delta: Float, selectionStart: Int, selectionEnd: Int) {
        val nextSize = (_uiState.value.fontSizeSp + delta).coerceIn(MIN_FONT_SIZE_SP, MAX_FONT_SIZE_SP)
        _uiState.update { it.copy(fontSizeSp = nextSize, errorMessage = null) }
        applyStyleToSelection(
            selectionStart = selectionStart,
            selectionEnd = selectionEnd,
            fontSizeSp = nextSize
        )
    }

    fun applyBoldToSelection(selectionStart: Int, selectionEnd: Int) {
        val targetBold = !_uiState.value.isBold
        _uiState.update { it.copy(isBold = targetBold, errorMessage = null) }
        applyStyleToSelection(
            selectionStart = selectionStart,
            selectionEnd = selectionEnd,
            isBold = targetBold
        )
    }

    fun applyItalicToSelection(selectionStart: Int, selectionEnd: Int) {
        val targetItalic = !_uiState.value.isItalic
        _uiState.update { it.copy(isItalic = targetItalic, errorMessage = null) }
        applyStyleToSelection(
            selectionStart = selectionStart,
            selectionEnd = selectionEnd,
            isItalic = targetItalic
        )
    }

    private fun applyStyleToSelection(
        selectionStart: Int,
        selectionEnd: Int,
        fontFamily: String? = null,
        fontSizeSp: Float? = null,
        isBold: Boolean? = null,
        isItalic: Boolean? = null
    ) {
        val currentState = _uiState.value
        val textLength = currentState.content.length
        val start = min(selectionStart, selectionEnd).coerceIn(0, textLength)
        val end = max(selectionStart, selectionEnd).coerceIn(0, textLength)

        if (start >= end) {
            _uiState.update {
                it.copy(errorMessage = "Highlight text first to apply text settings.")
            }
            return
        }

        val span = ContentStyleSpan(
            start = start,
            end = end,
            fontFamily = fontFamily,
            fontSizeSp = fontSizeSp,
            isBold = isBold,
            isItalic = isItalic
        )

        val updatedSpans = (currentState.contentStyleSpans + span)
            .sanitize(textLength)

        _uiState.update {
            it.copy(
                contentStyleSpans = updatedSpans,
                isDraft = true,
                errorMessage = null
            )
        }
        scheduleAutoSave()
    }

    fun insertEmoji(emoji: String) {
        if (emoji.isBlank()) return
        _uiState.update {
            val separator = if (it.content.isBlank()) "" else " "
            it.copy(
                content = it.content + separator + emoji,
                contentStyleSpans = adjustSpansForTextChange(
                    oldText = it.content,
                    newText = it.content + separator + emoji,
                    spans = it.contentStyleSpans
                ),
                isDraft = true,
                errorMessage = null
            )
        }
        scheduleAutoSave()
    }

    fun toggleBookmark() {
        viewModelScope.launch {
            val state = _uiState.value
            val targetValue = !state.isBookmarked

            val ensuredEntryId = ensureEntryIdForDraft(state)
            val bookmarked = repository.setEntryBookmarked(ensuredEntryId, targetValue)

            if (bookmarked) {
                _uiState.update {
                    it.copy(
                        entryId = ensuredEntryId,
                        isBookmarked = targetValue,
                        errorMessage = null
                    )
                }
                latestSavedSnapshot = DiaryDraftSnapshot.fromState(_uiState.value)
            } else {
                _uiState.update { it.copy(errorMessage = "Failed to update bookmark.") }
            }
        }
    }

    fun onMediaCaptured(
        mediaPath: String,
        type: String,
        fileName: String,
        insertAtPosition: Int? = null
    ) {
        if (mediaPath.isBlank()) return

        viewModelScope.launch {
            val current = _uiState.value
            val mediaType = when (type) {
                DiaryMediaType.PHOTO -> DiaryMediaType.PHOTO
                DiaryMediaType.VIDEO -> DiaryMediaType.VIDEO
                else -> DiaryMediaType.PHOTO
            }
            val normalizedFileName = fileName.ifBlank {
                mediaPath.substringAfterLast('/').substringAfterLast('\\')
            }.ifBlank {
                if (mediaType == DiaryMediaType.VIDEO) "video.mp4" else "photo.jpg"
            }

            val ensuredEntryId = ensureEntryIdForDraft(current)
            val savedMedia = repository.addMedia(
                entryId = ensuredEntryId,
                uri = mediaPath,
                type = mediaType,
                fileName = normalizedFileName
            )

            val latestState = _uiState.value
            val marker = MediaMarker(
                type = mediaType,
                fileName = normalizedFileName,
                size = MEDIA_SIZE_MEDIUM
            )
            val updatedContent = upsertMediaMarker(
                existingContent = latestState.content,
                marker = marker,
                position = insertAtPosition
            )
            val adjustedSpans = adjustSpansForTextChange(
                oldText = latestState.content,
                newText = updatedContent,
                spans = latestState.contentStyleSpans
            )

            val updatedState = latestState.copy(
                entryId = ensuredEntryId,
                content = updatedContent,
                contentStyleSpans = adjustedSpans,
                mediaItems = latestState.mediaItems + savedMedia.toUiItem(),
                isDraft = true,
                errorMessage = null
            )
            _uiState.value = updatedState
            persistDraftIfNeeded()
        }
    }

    fun moveMediaMarkerToCursor(mediaId: String, cursorPosition: Int) {
        if (mediaId.isBlank()) return

        val currentState = _uiState.value
        val targetItem = currentState.mediaItems.firstOrNull { it.id == mediaId } ?: return
        val existingMarker = findMediaMarkerByFileName(
            existingContent = currentState.content,
            fileName = targetItem.displayName
        ) ?: MediaMarker(
            type = targetItem.type,
            fileName = targetItem.displayName,
            size = MEDIA_SIZE_MEDIUM
        )

        val movedContent = upsertMediaMarker(
            existingContent = currentState.content,
            marker = existingMarker,
            position = cursorPosition
        )

        if (movedContent == currentState.content) return

        val adjustedSpans = adjustSpansForTextChange(
            oldText = currentState.content,
            newText = movedContent,
            spans = currentState.contentStyleSpans
        )

        _uiState.update {
            it.copy(
                content = movedContent,
                contentStyleSpans = adjustedSpans,
                isDraft = true,
                errorMessage = null
            )
        }
        scheduleAutoSave()
    }

    fun moveMediaMarkerByLine(mediaId: String, delta: Int) {
        if (mediaId.isBlank() || delta == 0) return

        val currentState = _uiState.value
        val targetItem = currentState.mediaItems.firstOrNull { it.id == mediaId } ?: return
        val movedContent = moveMediaMarkerLineByDelta(
            existingContent = currentState.content,
            fileName = targetItem.displayName,
            delta = delta
        )

        if (movedContent == currentState.content) return

        val adjustedSpans = adjustSpansForTextChange(
            oldText = currentState.content,
            newText = movedContent,
            spans = currentState.contentStyleSpans
        )

        _uiState.update {
            it.copy(
                content = movedContent,
                contentStyleSpans = adjustedSpans,
                isDraft = true,
                errorMessage = null
            )
        }
        scheduleAutoSave()
    }

    fun updateMediaMarkerSize(mediaId: String, size: String) {
        if (mediaId.isBlank()) return
        if (size !in setOf(MEDIA_SIZE_SMALL, MEDIA_SIZE_MEDIUM, MEDIA_SIZE_LARGE)) return

        val currentState = _uiState.value
        val targetItem = currentState.mediaItems.firstOrNull { it.id == mediaId } ?: return
        val currentMarker = findMediaMarkerByFileName(
            existingContent = currentState.content,
            fileName = targetItem.displayName
        ) ?: MediaMarker(
            type = targetItem.type,
            fileName = targetItem.displayName,
            size = MEDIA_SIZE_MEDIUM
        )

        val updatedMarker = currentMarker.copy(size = size)
        if (updatedMarker == currentMarker) return

        val updatedContent = replaceMediaMarkerByFileName(
            existingContent = currentState.content,
            fileName = targetItem.displayName,
            replacement = updatedMarker
        )

        if (updatedContent == currentState.content) return

        val adjustedSpans = adjustSpansForTextChange(
            oldText = currentState.content,
            newText = updatedContent,
            spans = currentState.contentStyleSpans
        )

        _uiState.update {
            it.copy(
                content = updatedContent,
                contentStyleSpans = adjustedSpans,
                isDraft = true,
                errorMessage = null
            )
        }
        scheduleAutoSave()
    }

    fun removeMedia(mediaId: String) {
        if (mediaId.isBlank()) return

        viewModelScope.launch {
            val removedItem = _uiState.value.mediaItems.firstOrNull { it.id == mediaId }
            repository.deleteMedia(mediaId)
            removedItem?.uri?.deleteLocalMediaFileIfExists()

            _uiState.update { state ->
                val cleanedContent = removedItem?.let { item ->
                    removeMediaMarkerFromTextByFileName(
                        existingContent = state.content,
                        fileName = item.displayName
                    )
                } ?: state.content

                val adjustedSpans = adjustSpansForTextChange(
                    oldText = state.content,
                    newText = cleanedContent,
                    spans = state.contentStyleSpans
                )

                state.copy(
                    content = cleanedContent,
                    contentStyleSpans = adjustedSpans,
                    mediaItems = state.mediaItems.filterNot { media -> media.id == mediaId },
                    isDraft = true
                )
            }
            persistDraftIfNeeded()
        }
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

        if (currentState.title.isBlank() && currentState.content.isBlank() && currentState.mediaItems.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Title, content, or media is required.") }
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
                    location = currentState.location,
                    isBookmarked = currentState.isBookmarked,
                    fontFamily = currentState.fontFamily,
                    fontSizeSp = currentState.fontSizeSp,
                    isBold = currentState.isBold,
                    isItalic = currentState.isItalic,
                    contentStyleSpans = serializeContentStyleSpans(currentState.contentStyleSpans)
                )
            }.onSuccess { savedId ->
                val normalizedTitle = currentState.title.trim()
                val normalizedContent = currentState.content.trim()
                val normalizedWeather = currentState.weather.trim()
                val normalizedLocation = currentState.location.trim()

                val savedState = currentState.copy(
                    entryId = savedId,
                    title = normalizedTitle,
                    content = normalizedContent,
                    weather = normalizedWeather,
                    location = normalizedLocation,
                    isDraft = false,
                    isSaving = false,
                    shouldRequestLocationPermission = false
                )

                _uiState.value = savedState
                latestSavedSnapshot = DiaryDraftSnapshot.fromState(savedState)
                clearLastEditingDraftId()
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

    fun deleteEntry(onSuccess: () -> Unit) {
        val currentState = _uiState.value
        if (currentState.isSaving) return

        autoSaveJob?.cancel()

        val targetEntryId = currentState.entryId
        if (targetEntryId.isNullOrBlank()) {
            loadedEntryId = null
            latestSavedSnapshot = DiaryDraftSnapshot.Empty
            clearLastEditingDraftId()
            resetAutoDetectionState()
            _uiState.value = DiaryEditorUiState(entryId = null)
            onSuccess()
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isSaving = true, errorMessage = null) }

            runCatching {
                repository.deleteEntry(targetEntryId)
            }.onSuccess { deleted ->
                if (!deleted) {
                    _uiState.update {
                        it.copy(
                            isSaving = false,
                            errorMessage = "Entry no longer exists."
                        )
                    }
                    return@onSuccess
                }

                loadedEntryId = null
                latestSavedSnapshot = DiaryDraftSnapshot.Empty
                clearLastEditingDraftId()
                resetAutoDetectionState()
                _uiState.value = DiaryEditorUiState(entryId = null)
                onSuccess()
            }.onFailure {
                _uiState.update {
                    it.copy(
                        isSaving = false,
                        errorMessage = "Failed to delete entry. Please try again."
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

    private fun triggerInitialAutoDetectionIfNeeded() {
        if (autoDetectionSucceededForCurrentEntry || autoDetectionInProgress) return

        val state = _uiState.value
        if (state.weather.isNotBlank() || state.location.isNotBlank()) {
            autoDetectionSucceededForCurrentEntry = true
            return
        }

        if (locationWeatherDetector.hasLocationPermission()) {
            detectAndPersistInitialMetadata(force = true)
        } else if (!locationPermissionRequestTriggeredForCurrentEntry) {
            locationPermissionRequestTriggeredForCurrentEntry = true
            _uiState.update { it.copy(shouldRequestLocationPermission = true) }
        }
    }

    private fun shouldRetryAutoDetection(): Boolean {
        if (autoDetectionSucceededForCurrentEntry || autoDetectionInProgress) return false
        if (!locationWeatherDetector.hasLocationPermission()) return false

        val state = _uiState.value
        if (state.weather.isNotBlank() || state.location.isNotBlank()) return false

        if (autoDetectionAttemptCount >= AUTO_DETECTION_MAX_ATTEMPTS) return false

        val now = System.currentTimeMillis()
        val elapsed = now - lastAutoDetectionAttemptAtMs
        return elapsed >= AUTO_DETECTION_RETRY_COOLDOWN_MS
    }

    private fun detectAndPersistInitialMetadata(force: Boolean) {
        if (!force && !shouldRetryAutoDetection()) return
        if (autoDetectionInProgress) return
        if (!locationWeatherDetector.hasLocationPermission()) return

        autoDetectionInProgress = true
        autoDetectionAttemptCount += 1
        lastAutoDetectionAttemptAtMs = System.currentTimeMillis()

        viewModelScope.launch {
            val metadata = locationWeatherDetector.detect()
            autoDetectionInProgress = false

            if (metadata == null) return@launch

            val latestState = _uiState.value
            if (latestState.weather.isNotBlank() || latestState.location.isNotBlank()) {
                autoDetectionSucceededForCurrentEntry = true
                return@launch
            }

            val updatedState = latestState.copy(
                weather = metadata.weather,
                location = metadata.location,
                autoWeather = metadata.weather,
                autoLocation = metadata.location,
                isDraft = true,
                shouldRequestLocationPermission = false
            )
            _uiState.value = updatedState

            runCatching {
                repository.saveDraft(
                    entryId = updatedState.entryId,
                    title = updatedState.title,
                    content = updatedState.content,
                    weather = updatedState.weather,
                    location = updatedState.location,
                    isBookmarked = updatedState.isBookmarked,
                    fontFamily = updatedState.fontFamily,
                    fontSizeSp = updatedState.fontSizeSp,
                    isBold = updatedState.isBold,
                    isItalic = updatedState.isItalic,
                    contentStyleSpans = serializeContentStyleSpans(updatedState.contentStyleSpans)
                )
            }.onSuccess { savedId ->
                val savedState = _uiState.value.copy(entryId = savedId, isDraft = true)
                _uiState.value = savedState
                latestSavedSnapshot = DiaryDraftSnapshot.fromState(savedState)
                setLastEditingDraftId(savedId)
                autoDetectionSucceededForCurrentEntry = true
            }
        }
    }

    private suspend fun ensureEntryIdForDraft(state: DiaryEditorUiState): String {
        if (!state.entryId.isNullOrBlank()) return state.entryId

        val savedId = repository.saveDraft(
            entryId = null,
            title = state.title,
            content = state.content,
            weather = state.weather,
            location = state.location,
            isBookmarked = state.isBookmarked,
            fontFamily = state.fontFamily,
            fontSizeSp = state.fontSizeSp,
            isBold = state.isBold,
            isItalic = state.isItalic,
            contentStyleSpans = serializeContentStyleSpans(state.contentStyleSpans)
        )

        _uiState.update { it.copy(entryId = savedId, isDraft = true) }
        latestSavedSnapshot = DiaryDraftSnapshot.fromState(_uiState.value)
        setLastEditingDraftId(savedId)
        return savedId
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
                location = currentState.location,
                isBookmarked = currentState.isBookmarked,
                fontFamily = currentState.fontFamily,
                fontSizeSp = currentState.fontSizeSp,
                isBold = currentState.isBold,
                isItalic = currentState.isItalic,
                contentStyleSpans = serializeContentStyleSpans(currentState.contentStyleSpans)
            )
        }.onSuccess { savedId ->
            latestSavedSnapshot = snapshot
            _uiState.update {
                it.copy(
                    entryId = savedId,
                    isDraft = true
                )
            }
            setLastEditingDraftId(savedId)
        }
    }

    private fun resetAutoDetectionState() {
        autoDetectionSucceededForCurrentEntry = false
        autoDetectionInProgress = false
        autoDetectionAttemptCount = 0
        lastAutoDetectionAttemptAtMs = 0L
        locationPermissionRequestTriggeredForCurrentEntry = false
    }

    private fun getLastEditingDraftId(): String? {
        return editorPrefs.getString(KEY_LAST_EDITING_DRAFT_ID, null)
    }

    private fun setLastEditingDraftId(entryId: String?) {
        if (entryId.isNullOrBlank()) return
        editorPrefs.edit().putString(KEY_LAST_EDITING_DRAFT_ID, entryId).apply()
    }

    private fun clearLastEditingDraftId() {
        editorPrefs.edit().remove(KEY_LAST_EDITING_DRAFT_ID).apply()
    }

    private data class MediaMarker(
        val type: String,
        val fileName: String,
        val size: String
    ) {
        fun toLine(): String {
            val icon = if (type == DiaryMediaType.VIDEO) "🎥" else "📷"
            return "$icon $fileName [size:$size]"
        }
    }

    private fun parseMediaMarkerLine(line: String): MediaMarker? {
        val trimmed = line.trim()
        val (type, body) = when {
            trimmed.startsWith("📷 ") -> DiaryMediaType.PHOTO to trimmed.removePrefix("📷 ").trim()
            trimmed.startsWith("🎥 ") -> DiaryMediaType.VIDEO to trimmed.removePrefix("🎥 ").trim()
            else -> return null
        }

        val sizeRegex = Regex("""\s+\[size:(small|medium|large)]$""")
        val sizeMatch = sizeRegex.find(body)
        val size = sizeMatch?.groupValues?.getOrNull(1) ?: MEDIA_SIZE_MEDIUM
        val fileName = body.removeSuffix(sizeMatch?.value.orEmpty()).trim()
        if (fileName.isBlank()) return null

        return MediaMarker(
            type = type,
            fileName = fileName,
            size = size
        )
    }

    private fun findMediaMarkerByFileName(existingContent: String, fileName: String): MediaMarker? {
        return existingContent.lineSequence()
            .mapNotNull { parseMediaMarkerLine(it) }
            .firstOrNull { marker -> marker.fileName == fileName }
    }

    private fun upsertMediaMarker(existingContent: String, marker: MediaMarker, position: Int?): String {
        val contentWithoutMarker = removeMediaMarkerFromTextByFileName(
            existingContent = existingContent,
            fileName = marker.fileName
        )

        return insertMediaMarkerIntoText(
            existingContent = contentWithoutMarker,
            marker = marker,
            position = position
        )
    }

    private fun replaceMediaMarkerByFileName(
        existingContent: String,
        fileName: String,
        replacement: MediaMarker
    ): String {
        val lines = existingContent.lines().toMutableList()
        val index = lines.indexOfFirst { line ->
            parseMediaMarkerLine(line)?.fileName == fileName
        }

        if (index < 0) {
            return upsertMediaMarker(existingContent, replacement, position = existingContent.length)
        }

        lines[index] = replacement.toLine()
        return lines.joinToString("\n").trim()
    }

    private fun removeMediaMarkerFromTextByFileName(existingContent: String, fileName: String): String {
        return existingContent
            .lineSequence()
            .filterNot { line ->
                parseMediaMarkerLine(line)?.fileName == fileName
            }
            .joinToString("\n")
            .trim()
    }

    private fun insertMediaMarkerIntoText(existingContent: String, marker: MediaMarker, position: Int?): String {
        val markerLine = marker.toLine()
        if (existingContent.isBlank()) {
            return markerLine
        }

        val safePosition = (position ?: existingContent.length).coerceIn(0, existingContent.length)
        val before = existingContent.substring(0, safePosition).trimEnd('\n')
        val after = existingContent.substring(safePosition).trimStart('\n')

        return listOf(before, markerLine, after)
            .filter { it.isNotBlank() }
            .joinToString("\n")
    }

    private fun moveMediaMarkerLineByDelta(existingContent: String, fileName: String, delta: Int): String {
        if (existingContent.isBlank()) return existingContent

        val lines = existingContent.lines().toMutableList()
        val sourceIndex = lines.indexOfFirst { line ->
            parseMediaMarkerLine(line)?.fileName == fileName
        }
        if (sourceIndex < 0 || lines.isEmpty()) return existingContent

        val targetIndex = (sourceIndex + delta).coerceIn(0, lines.lastIndex)
        if (targetIndex == sourceIndex) return existingContent

        val markerLine = lines.removeAt(sourceIndex)
        lines.add(targetIndex, markerLine)
        return lines.joinToString("\n").trim()
    }

    private fun DiaryMediaEntity.toUiItem(): DiaryAttachmentUiItem {
        val displayName = fileName.takeIf { it.isNotBlank() }
            ?: uri.substringAfterLast('/').substringAfterLast('\\').ifBlank {
                if (type == DiaryMediaType.VIDEO) "video" else "photo"
            }

        return DiaryAttachmentUiItem(
            id = id,
            uri = uri,
            type = type,
            displayName = displayName
        )
    }

    override fun onCleared() {
        autoSaveJob?.cancel()
        super.onCleared()
    }

    companion object {
        private const val AUTO_SAVE_DEBOUNCE_MS = 1200L
        private const val AUTO_DETECTION_RETRY_COOLDOWN_MS = 5_000L
        private const val AUTO_DETECTION_MAX_ATTEMPTS = 4

        const val FONT_FAMILY_SANS = "sans"
        const val FONT_FAMILY_SERIF = "serif"
        const val FONT_FAMILY_MONO = "mono"
        const val MIN_FONT_SIZE_SP = 14f
        const val MAX_FONT_SIZE_SP = 30f
        const val MEDIA_SIZE_SMALL = "small"
        const val MEDIA_SIZE_MEDIUM = "medium"
        const val MEDIA_SIZE_LARGE = "large"
    }
}

private fun String.deleteLocalMediaFileIfExists() {
    if (startsWith("content://")) return

    val path = if (startsWith("file://")) {
        android.net.Uri.parse(this).path.orEmpty()
    } else {
        this
    }

    if (path.isBlank()) return
    runCatching {
        val file = File(path)
        if (file.exists()) {
            file.delete()
        }
    }
}

private fun serializeContentStyleSpans(spans: List<ContentStyleSpan>): String {
    if (spans.isEmpty()) return ""

    return spans.joinToString(";") { span ->
        listOf(
            span.start.toString(),
            span.end.toString(),
            span.fontFamily.orEmpty(),
            span.fontSizeSp?.toString().orEmpty(),
            span.isBold?.toString().orEmpty(),
            span.isItalic?.toString().orEmpty()
        ).joinToString("|")
    }
}

private fun parseContentStyleSpans(raw: String): List<ContentStyleSpan> {
    if (raw.isBlank()) return emptyList()

    return raw.split(";")
        .mapNotNull { token ->
            val parts = token.split("|")
            if (parts.size < 6) return@mapNotNull null

            val start = parts[0].toIntOrNull() ?: return@mapNotNull null
            val end = parts[1].toIntOrNull() ?: return@mapNotNull null
            if (start >= end) return@mapNotNull null

            ContentStyleSpan(
                start = start,
                end = end,
                fontFamily = parts[2].takeIf { it.isNotBlank() },
                fontSizeSp = parts[3].toFloatOrNull(),
                isBold = parts[4].toBooleanStrictOrNull(),
                isItalic = parts[5].toBooleanStrictOrNull()
            )
        }
}

private fun List<ContentStyleSpan>.sanitize(textLength: Int): List<ContentStyleSpan> {
    return this
        .mapNotNull { span ->
            val safeStart = span.start.coerceIn(0, textLength)
            val safeEnd = span.end.coerceIn(0, textLength)
            if (safeStart >= safeEnd) {
                null
            } else {
                span.copy(start = safeStart, end = safeEnd)
            }
        }
        .sortedBy { it.start }
}

private fun adjustSpansForTextChange(
    oldText: String,
    newText: String,
    spans: List<ContentStyleSpan>
): List<ContentStyleSpan> {
    if (oldText == newText || spans.isEmpty()) {
        return spans.sanitize(newText.length)
    }

    val minLength = min(oldText.length, newText.length)
    var prefixLength = 0
    while (prefixLength < minLength && oldText[prefixLength] == newText[prefixLength]) {
        prefixLength += 1
    }

    var oldTail = oldText.length
    var newTail = newText.length
    while (oldTail > prefixLength && newTail > prefixLength && oldText[oldTail - 1] == newText[newTail - 1]) {
        oldTail -= 1
        newTail -= 1
    }

    val oldChangedEnd = oldTail
    val newChangedEnd = newTail
    val delta = (newChangedEnd - prefixLength) - (oldChangedEnd - prefixLength)

    val adjusted = spans.mapNotNull { span ->
        when {
            span.end <= prefixLength -> span
            span.start >= oldChangedEnd -> {
                span.copy(
                    start = span.start + delta,
                    end = span.end + delta
                )
            }
            else -> null
        }
    }

    return adjusted.sanitize(newText.length)
}

