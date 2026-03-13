package com.example.diary.data.local

import android.content.ContentValues
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import com.example.diary.data.EntryStatus

class DiaryEntryDao(private val database: DiaryDatabase) {

    fun getAll(): List<DiaryEntryEntity> {
        val query = "SELECT * FROM diary_entries ORDER BY updatedAt DESC"
        database.readableDatabase.rawQuery(query, null).use { cursor ->
            return buildList {
                while (cursor.moveToNext()) {
                    add(cursor.toDiaryEntry())
                }
            }
        }
    }

    fun findById(entryId: String): DiaryEntryEntity? {
        val query = "SELECT * FROM diary_entries WHERE id = ? LIMIT 1"
        database.readableDatabase.rawQuery(query, arrayOf(entryId)).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toDiaryEntry() else null
        }
    }

    fun findLatestDraft(): DiaryEntryEntity? {
        val query = "SELECT * FROM diary_entries WHERE status = ? ORDER BY updatedAt DESC LIMIT 1"
        database.readableDatabase.rawQuery(query, arrayOf(EntryStatus.DRAFT)).use { cursor ->
            return if (cursor.moveToFirst()) cursor.toDiaryEntry() else null
        }
    }

    fun upsert(entry: DiaryEntryEntity) {
        val values = ContentValues().apply {
            put("id", entry.id)
            put("title", entry.title)
            put("content", entry.content)
            put("weather", entry.weather)
            put("location", entry.location)
            put("status", entry.status)
            put("isBookmarked", if (entry.isBookmarked) 1 else 0)
            put("fontFamily", entry.fontFamily)
            put("fontSizeSp", entry.fontSizeSp)
            put("isBold", if (entry.isBold) 1 else 0)
            put("isItalic", if (entry.isItalic) 1 else 0)
            put("contentStyleSpans", entry.contentStyleSpans)
            put("createdAt", entry.createdAt)
            put("updatedAt", entry.updatedAt)
        }

        database.writableDatabase.insertWithOnConflict(
            "diary_entries",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun updateBookmark(entryId: String, isBookmarked: Boolean): Int {
        val values = ContentValues().apply {
            put("isBookmarked", if (isBookmarked) 1 else 0)
            put("updatedAt", System.currentTimeMillis())
        }

        return database.writableDatabase.update(
            "diary_entries",
            values,
            "id = ?",
            arrayOf(entryId)
        )
    }

    fun deleteById(entryId: String): Int {
        return database.writableDatabase.delete(
            "diary_entries",
            "id = ?",
            arrayOf(entryId)
        )
    }

    fun getAllMedia(): List<DiaryMediaEntity> {
        val query = "SELECT * FROM diary_media ORDER BY createdAt DESC"
        database.readableDatabase.rawQuery(query, null).use { cursor ->
            return buildList {
                while (cursor.moveToNext()) {
                    add(cursor.toDiaryMedia())
                }
            }
        }
    }

    fun getMediaByEntryId(entryId: String): List<DiaryMediaEntity> {
        val query = "SELECT * FROM diary_media WHERE entryId = ? ORDER BY createdAt ASC"
        database.readableDatabase.rawQuery(query, arrayOf(entryId)).use { cursor ->
            return buildList {
                while (cursor.moveToNext()) {
                    add(cursor.toDiaryMedia())
                }
            }
        }
    }

    fun insertMedia(media: DiaryMediaEntity) {
        val values = ContentValues().apply {
            put("id", media.id)
            put("entryId", media.entryId)
            put("uri", media.uri)
            put("fileName", media.fileName)
            put("type", media.type)
            put("createdAt", media.createdAt)
        }

        database.writableDatabase.insertWithOnConflict(
            "diary_media",
            null,
            values,
            SQLiteDatabase.CONFLICT_REPLACE
        )
    }

    fun deleteMediaById(mediaId: String): Int {
        return database.writableDatabase.delete(
            "diary_media",
            "id = ?",
            arrayOf(mediaId)
        )
    }

    fun deleteMediaByEntryId(entryId: String): Int {
        return database.writableDatabase.delete(
            "diary_media",
            "entryId = ?",
            arrayOf(entryId)
        )
    }

    private fun Cursor.toDiaryEntry(): DiaryEntryEntity {
        return DiaryEntryEntity(
            id = getString(getColumnIndexOrThrow("id")),
            title = getString(getColumnIndexOrThrow("title")),
            content = getString(getColumnIndexOrThrow("content")),
            weather = getString(getColumnIndexOrThrow("weather")),
            location = getString(getColumnIndexOrThrow("location")),
            status = getString(getColumnIndexOrThrow("status")),
            isBookmarked = getInt(getColumnIndexOrThrow("isBookmarked")) == 1,
            fontFamily = getString(getColumnIndexOrThrow("fontFamily")),
            fontSizeSp = getDouble(getColumnIndexOrThrow("fontSizeSp")).toFloat(),
            isBold = getInt(getColumnIndexOrThrow("isBold")) == 1,
            isItalic = getInt(getColumnIndexOrThrow("isItalic")) == 1,
            contentStyleSpans = getString(getColumnIndexOrThrow("contentStyleSpans")),
            createdAt = getLong(getColumnIndexOrThrow("createdAt")),
            updatedAt = getLong(getColumnIndexOrThrow("updatedAt"))
        )
    }

    private fun Cursor.toDiaryMedia(): DiaryMediaEntity {
        val fileNameIndex = getColumnIndex("fileName")
        val mediaUri = getString(getColumnIndexOrThrow("uri"))
        return DiaryMediaEntity(
            id = getString(getColumnIndexOrThrow("id")),
            entryId = getString(getColumnIndexOrThrow("entryId")),
            uri = mediaUri,
            fileName = if (fileNameIndex >= 0) {
                getString(fileNameIndex).orEmpty()
            } else {
                mediaUri.substringAfterLast('/').substringAfterLast('\\')
            },
            type = getString(getColumnIndexOrThrow("type")),
            createdAt = getLong(getColumnIndexOrThrow("createdAt"))
        )
    }
}
