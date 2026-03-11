package com.example.diary.data

import android.content.Context
import com.example.diary.data.local.DiaryDatabase
import com.example.diary.data.local.DiaryEntryDao
import com.example.diary.data.local.DiaryEntryEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.util.UUID

class DiaryRepository private constructor(
    private val diaryEntryDao: DiaryEntryDao
) {
    private val refreshTrigger = MutableStateFlow(0)

    fun observeEntries(): Flow<List<DiaryEntryEntity>> =
        refreshTrigger
            .onStart { emit(0) }
            .mapLatest {
                withContext(Dispatchers.IO) {
                    diaryEntryDao.getAll()
                }
            }

    suspend fun findEntryById(entryId: String): DiaryEntryEntity? =
        withContext(Dispatchers.IO) {
            diaryEntryDao.findById(entryId)
        }

    suspend fun saveDraft(
        entryId: String?,
        title: String,
        content: String,
        weather: String,
        location: String
    ): String = upsertEntry(
        entryId = entryId,
        title = title,
        content = content,
        weather = weather,
        location = location,
        status = EntryStatus.DRAFT,
        trimFields = false
    )

    suspend fun saveEntry(
        entryId: String?,
        title: String,
        content: String,
        weather: String,
        location: String
    ): String = upsertEntry(
        entryId = entryId,
        title = title,
        content = content,
        weather = weather,
        location = location,
        status = EntryStatus.COMPLETED,
        trimFields = true
    )

    private suspend fun upsertEntry(
        entryId: String?,
        title: String,
        content: String,
        weather: String,
        location: String,
        status: String,
        trimFields: Boolean
    ): String = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        val existingEntry = entryId?.let { diaryEntryDao.findById(it) }
        val finalEntryId = existingEntry?.id
            ?: entryId?.takeIf { it != "new" }
            ?: UUID.randomUUID().toString()

        val normalizedTitle = if (trimFields) title.trim() else title
        val normalizedContent = if (trimFields) content.trim() else content
        val normalizedWeather = if (trimFields) weather.trim() else weather
        val normalizedLocation = if (trimFields) location.trim() else location

        val entry = DiaryEntryEntity(
            id = finalEntryId,
            title = normalizedTitle,
            content = normalizedContent,
            weather = normalizedWeather,
            location = normalizedLocation,
            status = status,
            createdAt = existingEntry?.createdAt ?: now,
            updatedAt = now
        )

        diaryEntryDao.upsert(entry)
        refreshTrigger.update { it + 1 }
        finalEntryId
    }

    companion object {
        @Volatile
        private var INSTANCE: DiaryRepository? = null

        fun getInstance(context: Context): DiaryRepository {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: DiaryRepository(
                    diaryEntryDao = DiaryEntryDao(DiaryDatabase.getInstance(context))
                ).also { INSTANCE = it }
            }
        }
    }
}
