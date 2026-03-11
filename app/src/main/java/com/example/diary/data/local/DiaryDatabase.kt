package com.example.diary.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.diary.data.EntryStatus

class DiaryDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onCreate(database: SQLiteDatabase) {
        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS diary_entries (
                id TEXT PRIMARY KEY,
                title TEXT NOT NULL,
                content TEXT NOT NULL,
                weather TEXT NOT NULL,
                location TEXT NOT NULL,
                status TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )
    }

    override fun onUpgrade(database: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            database.execSQL(
                "ALTER TABLE diary_entries ADD COLUMN status TEXT NOT NULL DEFAULT '${EntryStatus.COMPLETED}'"
            )
        }

        if (oldVersion > newVersion) {
            database.execSQL("DROP TABLE IF EXISTS diary_entries")
            onCreate(database)
        }
    }

    companion object {
        private const val DATABASE_NAME = "diary.db"
        private const val DATABASE_VERSION = 2

        @Volatile
        private var INSTANCE: DiaryDatabase? = null

        fun getInstance(context: Context): DiaryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: DiaryDatabase(context).also { INSTANCE = it }
            }
        }
    }
}
