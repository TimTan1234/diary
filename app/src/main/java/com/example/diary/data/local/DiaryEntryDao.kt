package com.example.diary.data.local

import android.content.ContentValues
import android.database.Cursor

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

    fun upsert(entry: DiaryEntryEntity) {
        val values = ContentValues().apply {
            put("id", entry.id)
            put("title", entry.title)
            put("content", entry.content)
            put("weather", entry.weather)
            put("location", entry.location)
            put("status", entry.status)
            put("createdAt", entry.createdAt)
            put("updatedAt", entry.updatedAt)
        }

        database.writableDatabase.insertWithOnConflict(
            "diary_entries",
            null,
            values,
            android.database.sqlite.SQLiteDatabase.CONFLICT_REPLACE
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
            createdAt = getLong(getColumnIndexOrThrow("createdAt")),
            updatedAt = getLong(getColumnIndexOrThrow("updatedAt"))
        )
    }
}
