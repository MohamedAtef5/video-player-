package com.example.data.parser

import java.util.Locale
import kotlin.math.roundToInt

object FormatUtils {
    fun formatDuration(durationMs: Long): String {
        if (durationMs <= 0L) return "0:00"
        val totalSeconds = durationMs / 1000L
        val hours = totalSeconds / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return if (hours > 0L) {
            String.format(Locale.ROOT, "%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.ROOT, "%d:%02d", minutes, seconds)
        }
    }

    fun formatTimeLeft(positionMs: Long, durationMs: Long): String {
        val remainingMs = (durationMs - positionMs).coerceAtLeast(0L)
        val totalMinutes = (remainingMs / 60_000L).toInt()
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            remainingMs < 60_000L -> "${(remainingMs / 1000L).coerceAtLeast(1L)}s left"
            hours > 0 -> "${hours}h ${minutes}m left"
            else -> "${totalMinutes}m left"
        }
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 MB"
        val gb = bytes / (1024.0 * 1024.0 * 1024.0)
        if (gb >= 1.0) return String.format(Locale.ROOT, "%.1f GB", gb)
        val mb = bytes / (1024.0 * 1024.0)
        if (mb >= 1.0) return String.format(Locale.ROOT, "%.0f MB", mb)
        return String.format(Locale.ROOT, "%.0f KB", bytes / 1024.0)
    }

    fun formatResolution(width: Int, height: Int): String? {
        val maxDim = maxOf(width, height)
        val minDim = minOf(width, height)
        return when {
            maxDim >= 3800 || minDim >= 2100 -> "4K"
            maxDim >= 2500 || minDim >= 1400 -> "1440p"
            maxDim >= 1900 || minDim >= 1000 -> "1080p"
            maxDim >= 1200 || minDim >= 700 -> "720p"
            minDim >= 460 -> "480p"
            minDim > 0 -> "${minDim}p"
            else -> null
        }
    }

    fun formatSpeed(speed: Float): String {
        return when {
            speed == 1.0f -> "1x"
            speed == 2.0f -> "2x"
            speed == 1.5f -> "1.5x"
            speed == 0.5f -> "0.5x"
            else -> {
                val formatted = ((speed * 100).roundToInt() / 100f).toString()
                "${formatted.trimEnd('0').trimEnd('.')}x"
            }
        }
    }

    fun formatPercent(progress: Float): String {
        return "${(progress.coerceIn(0f, 1f) * 100f).roundToInt()}%"
    }
}
