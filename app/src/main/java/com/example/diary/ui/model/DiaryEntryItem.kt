package com.example.diary.ui.model

data class DiaryEntryItem(
    val id: String,
    val title: String,
    val preview: String,
    val weather: String,
    val location: String,
    val isDraft: Boolean,
    val updatedAt: Long
)
