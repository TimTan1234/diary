package com.example.diary.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DateFormatter {
    fun formatDay(timestamp: Long): String {
        val format = SimpleDateFormat("MMMM dd, yyyy", Locale.getDefault())
        return format.format(Date(timestamp))
    }

    fun formatShortDay(timestamp: Long): String {
        val format = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault())
        return format.format(Date(timestamp))
    }
}
