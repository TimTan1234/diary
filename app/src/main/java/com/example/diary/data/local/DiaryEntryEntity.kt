package com.example.diary.data.local

data class DiaryEntryEntity(
    val id: String,
    val title: String,
    val content: String,
    val weather: String,
    val location: String,
    val status: String,
    val createdAt: Long,
    val updatedAt: Long
)
