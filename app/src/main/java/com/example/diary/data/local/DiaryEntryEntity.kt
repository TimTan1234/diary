package com.example.diary.data.local

data class DiaryEntryEntity(
    val id: String,
    val title: String,
    val content: String,
    val weather: String,
    val location: String,
    val status: String,
    val isBookmarked: Boolean,
    val fontFamily: String,
    val fontSizeSp: Float,
    val isBold: Boolean,
    val isItalic: Boolean,
    val contentStyleSpans: String,
    val createdAt: Long,
    val updatedAt: Long
)
