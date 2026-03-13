package com.example.diary.data

import android.content.Context
import com.example.diary.data.local.DiaryDatabase
import com.example.diary.data.local.DiaryEntryDao
import com.example.diary.data.local.DiaryEntryEntity
import com.example.diary.data.local.DiaryMediaEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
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
            .map {
                withContext(Dispatchers.IO) {
                    diaryEntryDao.getAll()
                }
            }

    fun observeMedia(): Flow<List<DiaryMediaEntity>> =
        refreshTrigger
            .onStart { emit(0) }
            .map {
                withContext(Dispatchers.IO) {
                    diaryEntryDao.getAllMedia()
                }
            }

    suspend fun findEntryById(entryId: String): DiaryEntryEntity? =
        withContext(Dispatchers.IO) {
            diaryEntryDao.findById(entryId)
        }

    suspend fun findLatestDraftEntry(): DiaryEntryEntity? =
        withContext(Dispatchers.IO) {
            diaryEntryDao.findLatestDraft()
        }

    suspend fun getMediaByEntryId(entryId: String): List<DiaryMediaEntity> =
        withContext(Dispatchers.IO) {
            diaryEntryDao.getMediaByEntryId(entryId)
        }

    suspend fun saveDraft(
        entryId: String?,
        title: String,
        content: String,
        weather: String,
        location: String,
        isBookmarked: Boolean = false,
        fontFamily: String = "sans",
        fontSizeSp: Float = 18f,
        isBold: Boolean = false,
        isItalic: Boolean = false,
        contentStyleSpans: String = ""
    ): String = upsertEntry(
        entryId = entryId,
        title = title,
        content = content,
        weather = weather,
        location = location,
        isBookmarked = isBookmarked,
        fontFamily = fontFamily,
        fontSizeSp = fontSizeSp,
        isBold = isBold,
        isItalic = isItalic,
        contentStyleSpans = contentStyleSpans,
        status = EntryStatus.DRAFT,
        trimFields = false
    )

    suspend fun saveEntry(
        entryId: String?,
        title: String,
        content: String,
        weather: String,
        location: String,
        isBookmarked: Boolean = false,
        fontFamily: String = "sans",
        fontSizeSp: Float = 18f,
        isBold: Boolean = false,
        isItalic: Boolean = false,
        contentStyleSpans: String = ""
    ): String = upsertEntry(
        entryId = entryId,
        title = title,
        content = content,
        weather = weather,
        location = location,
        isBookmarked = isBookmarked,
        fontFamily = fontFamily,
        fontSizeSp = fontSizeSp,
        isBold = isBold,
        isItalic = isItalic,
        contentStyleSpans = contentStyleSpans,
        status = EntryStatus.COMPLETED,
        trimFields = true
    )

    suspend fun setEntryBookmarked(entryId: String, isBookmarked: Boolean): Boolean =
        withContext(Dispatchers.IO) {
            val affectedRows = diaryEntryDao.updateBookmark(entryId, isBookmarked)
            if (affectedRows > 0) {
                refreshTrigger.update { it + 1 }
                true
            } else {
                false
            }
        }

    suspend fun addMedia(entryId: String, uri: String, type: String, fileName: String): DiaryMediaEntity =
        withContext(Dispatchers.IO) {
            val media = DiaryMediaEntity(
                id = UUID.randomUUID().toString(),
                entryId = entryId,
                uri = uri,
                fileName = fileName,
                type = type,
                createdAt = System.currentTimeMillis()
            )
            diaryEntryDao.insertMedia(media)
            refreshTrigger.update { it + 1 }
            media
        }

    suspend fun deleteMedia(mediaId: String): Boolean = withContext(Dispatchers.IO) {
        val affectedRows = diaryEntryDao.deleteMediaById(mediaId)
        if (affectedRows > 0) {
            refreshTrigger.update { it + 1 }
            true
        } else {
            false
        }
    }

    suspend fun deleteEntry(entryId: String): Boolean = withContext(Dispatchers.IO) {
        diaryEntryDao.deleteMediaByEntryId(entryId)
        val affectedRows = diaryEntryDao.deleteById(entryId)
        if (affectedRows > 0) {
            refreshTrigger.update { it + 1 }
            true
        } else {
            false
        }
    }

    private suspend fun upsertEntry(
        entryId: String?,
        title: String,
        content: String,
        weather: String,
        location: String,
        isBookmarked: Boolean,
        fontFamily: String,
        fontSizeSp: Float,
        isBold: Boolean,
        isItalic: Boolean,
        contentStyleSpans: String,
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
            isBookmarked = isBookmarked,
            fontFamily = fontFamily,
            fontSizeSp = fontSizeSp,
            isBold = isBold,
            isItalic = isItalic,
            contentStyleSpans = contentStyleSpans,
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
