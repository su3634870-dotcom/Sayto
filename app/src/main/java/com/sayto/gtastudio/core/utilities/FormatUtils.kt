package com.sayto.gtastudio.core.utilities

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object FormatUtils {
    fun formatFileSize(bytes: Long): String {
        if (bytes < 0L) return "—"
        if (bytes < 1024L) return "$bytes B"
        val kb = bytes / 1024.0
        if (kb < 1024.0) return String.format(Locale.US, "%.1f KB", kb)
        val mb = kb / 1024.0
        if (mb < 1024.0) return String.format(Locale.US, "%.2f MB", mb)
        val gb = mb / 1024.0
        return String.format(Locale.US, "%.2f GB", gb)
    }

    fun formatTimestamp(timestampMillis: Long, isArabic: Boolean): String {
        val locale = if (isArabic) Locale("ar") else Locale.US
        val pattern = "yyyy-MM-dd • HH:mm"
        return SimpleDateFormat(pattern, locale).format(Date(timestampMillis))
    }

    fun formatDurationMillis(millis: Int): String {
        val totalSeconds = (millis.coerceAtLeast(0)) / 1000
        val minutes = totalSeconds / 60
        val seconds = totalSeconds % 60
        return String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }

    fun extractExtension(fileName: String): String {
        val dotIndex = fileName.lastIndexOf('.')
        return if (dotIndex > 0 && dotIndex < fileName.length - 1) {
            fileName.substring(dotIndex + 1).lowercase(Locale.US)
        } else {
            ""
        }
    }
}
