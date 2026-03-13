package com.example.diary.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.diary.data.DiaryRepository
import com.example.diary.data.EntryStatus
import com.example.diary.ui.model.DiaryEntryItem
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class HomeViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = DiaryRepository.getInstance(application)

    val entries: StateFlow<List<DiaryEntryItem>> = repository.observeEntries()
        .map { entries ->
            entries
                .map { entry ->
                    val safeTitle = entry.title.ifBlank { "Untitled Entry" }
                    val previewText = if (entry.content.length > 120) {
                        "${entry.content.take(120)}..."
                    } else {
                        entry.content
                    }

                    DiaryEntryItem(
                        id = entry.id,
                        title = safeTitle,
                        preview = previewText.ifBlank { "No content yet" },
                        weather = entry.weather.ifBlank { "Unknown" },
                        location = entry.location.ifBlank { "Unknown" },
                        isDraft = entry.status == EntryStatus.DRAFT,
                        isBookmarked = entry.isBookmarked,
                        updatedAt = entry.updatedAt
                    )
                }
                .sortedWith(
                    compareByDescending<DiaryEntryItem> { it.isBookmarked }
                        .thenByDescending { it.updatedAt }
                )
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5_000),
            initialValue = emptyList()
        )

    fun deleteEntries(entryIds: Set<String>) {
        if (entryIds.isEmpty()) return

        viewModelScope.launch {
            entryIds.forEach { entryId ->
                repository.deleteEntry(entryId)
            }
        }
    }
}
