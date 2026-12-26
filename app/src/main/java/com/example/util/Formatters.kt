package com.example.util

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.max

object Formatters {
    fun durationClock(millis: Long): String {
        val totalSeconds = max(0L, millis / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    }

    fun durationShort(millis: Long): String {
        val totalSeconds = max(0L, millis / 1000L)
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0) {
            String.format(Locale.US, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun durationHumanPt(minutes: Int, seconds: Int): String = buildString {
        if (minutes > 0) {
            append(minutes)
            append(if (minutes == 1) " min" else " min")
        }
        if (seconds > 0 || minutes == 0) {
            if (isNotEmpty()) append(" ")
            append(seconds)
            append(" s")
        }
    }

    fun bytes(sizeBytes: Long): String {
        if (sizeBytes <= 0L) return "0 MB"
        val kb = 1024.0
        val mb = kb * 1024.0
        val gb = mb * 1024.0
        return when {
            sizeBytes >= gb -> String.format(Locale.getDefault(), "%.1f GB", sizeBytes / gb)
            sizeBytes >= mb -> String.format(Locale.getDefault(), "%.1f MB", sizeBytes / mb)
            else -> String.format(Locale.getDefault(), "%.0f KB", sizeBytes / kb)
        }
    }

    fun dateTimePt(millis: Long): String {
        val fmt = SimpleDateFormat("dd MMM • HH:mm", Locale.forLanguageTag("pt-BR"))
        return fmt.format(Date(millis))
    }

    fun datePt(millis: Long): String {
        val fmt = SimpleDateFormat("dd 'de' MMM, yyyy", Locale.forLanguageTag("pt-BR"))
        return fmt.format(Date(millis))
    }

    fun timePt(millis: Long): String {
        val fmt = SimpleDateFormat("HH:mm", Locale.forLanguageTag("pt-BR"))
        return fmt.format(Date(millis))
    }

    fun countdownPt(targetMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val diff = targetMs - nowMs
        if (diff <= 0L) return "Expirado"
        val totalMin = diff / 60_000L
        val days = totalMin / (60 * 24)
        val hours = (totalMin % (60 * 24)) / 60
        val mins = totalMin % 60
        return when {
            days > 0 -> "em ${days}d ${hours}h"
            hours > 0 -> "em ${hours}h ${mins}min"
            mins > 0 -> "em ${mins} min"
            else -> "em menos de 1 min"
        }
    }
}
