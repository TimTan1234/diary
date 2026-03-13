package com.example.diary.data.local

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.example.diary.data.EntryStatus

class DiaryDatabase private constructor(context: Context) :
    SQLiteOpenHelper(context.applicationContext, DATABASE_NAME, null, DATABASE_VERSION) {

    override fun onConfigure(database: SQLiteDatabase) {
        super.onConfigure(database)
        database.setForeignKeyConstraintsEnabled(true)
    }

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
                isBookmarked INTEGER NOT NULL DEFAULT 0,
                fontFamily TEXT NOT NULL DEFAULT 'sans',
                fontSizeSp REAL NOT NULL DEFAULT 18,
                isBold INTEGER NOT NULL DEFAULT 0,
                isItalic INTEGER NOT NULL DEFAULT 0,
                contentStyleSpans TEXT NOT NULL DEFAULT '',
                createdAt INTEGER NOT NULL,
                updatedAt INTEGER NOT NULL
            )
            """.trimIndent()
        )

        database.execSQL(
            """
            CREATE TABLE IF NOT EXISTS diary_media (
                id TEXT PRIMARY KEY,
                entryId TEXT NOT NULL,
                uri TEXT NOT NULL,
                fileName TEXT NOT NULL,
                type TEXT NOT NULL,
                createdAt INTEGER NOT NULL,
                FOREIGN KEY(entryId) REFERENCES diary_entries(id) ON DELETE CASCADE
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

        if (oldVersion < 3) {
            database.execSQL("ALTER TABLE diary_entries ADD COLUMN isBookmarked INTEGER NOT NULL DEFAULT 0")
            database.execSQL("ALTER TABLE diary_entries ADD COLUMN fontFamily TEXT NOT NULL DEFAULT 'sans'")
            database.execSQL("ALTER TABLE diary_entries ADD COLUMN fontSizeSp REAL NOT NULL DEFAULT 18")
            database.execSQL("ALTER TABLE diary_entries ADD COLUMN isBold INTEGER NOT NULL DEFAULT 0")
            database.execSQL("ALTER TABLE diary_entries ADD COLUMN isItalic INTEGER NOT NULL DEFAULT 0")
        }

        if (oldVersion < 4) {
            database.execSQL(
                """
                CREATE TABLE IF NOT EXISTS diary_media (
                    id TEXT PRIMARY KEY,
                    entryId TEXT NOT NULL,
                    uri TEXT NOT NULL,
                    fileName TEXT NOT NULL DEFAULT '',
                    type TEXT NOT NULL,
                    createdAt INTEGER NOT NULL,
                    FOREIGN KEY(entryId) REFERENCES diary_entries(id) ON DELETE CASCADE
                )
                """.trimIndent()
            )
        }

        if (oldVersion < 5) {
            database.execSQL("ALTER TABLE diary_entries ADD COLUMN contentStyleSpans TEXT NOT NULL DEFAULT ''")
        }

        if (oldVersion < 6) {
            database.execSQL("ALTER TABLE diary_media ADD COLUMN fileName TEXT NOT NULL DEFAULT ''")
        }

        if (oldVersion > newVersion) {
            database.execSQL("DROP TABLE IF EXISTS diary_media")
            database.execSQL("DROP TABLE IF EXISTS diary_entries")
            onCreate(database)
        }
    }

    companion object {
        private const val DATABASE_NAME = "diary.db"
        private const val DATABASE_VERSION = 6

        @Volatile
        private var INSTANCE: DiaryDatabase? = null

        fun getInstance(context: Context): DiaryDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: DiaryDatabase(context).also { INSTANCE = it }
            }
        }
    }
}
