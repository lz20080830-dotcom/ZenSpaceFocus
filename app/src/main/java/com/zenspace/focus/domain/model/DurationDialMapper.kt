package com.zenspace.focus.domain.model

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * 1 分钟到 72 小时三段式非线性时间盘映射器：
 * - 刻度 0..59   -> 1 分钟 .. 60 分钟（每格 1 分钟）
 * - 刻度 60..151 -> 1 小时 15 分 .. 24 小时（每格 15 分钟）
 * - 刻度 152..199 -> 25 小时 .. 72 小时（每格 1 小时）
 */
object DurationDialMapper {
    const val MIN_TICK = 0
    const val MAX_TICK = 199
    const val TOTAL_TICKS = 200

    private val timeOnlyFormatter = DateTimeFormatter.ofPattern("HH:mm", Locale.CHINA)
    private val dateTimeFormatter = DateTimeFormatter.ofPattern("MM月dd日 HH:mm", Locale.CHINA)

    fun tickToMinutes(tick: Int): Int {
        val clamped = tick.coerceIn(MIN_TICK, MAX_TICK)
        return when {
            clamped <= 59 -> clamped + 1
            clamped <= 151 -> 60 + (clamped - 59) * 15
            else -> 1440 + (clamped - 151) * 60
        }
    }

    fun minutesToTick(minutes: Int): Int {
        val clamped = minutes.coerceIn(1, 72 * 60)
        return when {
            clamped <= 60 -> clamped - 1
            clamped <= 1440 -> 59 + ((clamped - 60 + 7) / 15).coerceIn(1, 92)
            else -> 151 + ((clamped - 1440 + 30) / 60).coerceIn(1, 48)
        }
    }

    fun formatDuration(minutes: Int): String {
        val hours = minutes / 60
        val mins = minutes % 60
        return when {
            hours == 0 -> "${mins} 分钟"
            mins == 0 -> "${hours} 小时"
            else -> "${hours} 小时 ${mins} 分钟"
        }
    }

    fun formatRemainingMillis(remainingMs: Long): String {
        val totalSeconds = (remainingMs.coerceAtLeast(0L) + 999L) / 1000L
        val hours = totalSeconds / 3600
        val minutes = (totalSeconds % 3600) / 60
        val seconds = totalSeconds % 60
        return if (hours > 0) {
            String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format(Locale.US, "%02d:%02d", minutes, seconds)
        }
    }

    fun formatEstimatedEndTime(durationMinutes: Int, nowMs: Long = System.currentTimeMillis()): String {
        val zone = ZoneId.systemDefault()
        val nowZdt = Instant.ofEpochMilli(nowMs).atZone(zone)
        val endZdt = Instant.ofEpochMilli(nowMs + durationMinutes * 60_000L).atZone(zone)
        val showDate = durationMinutes >= 24 * 60 || endZdt.toLocalDate() != nowZdt.toLocalDate()
        return if (showDate) {
            "预计 ${endZdt.format(dateTimeFormatter)} 结束"
        } else {
            "预计今日 ${endZdt.format(timeOnlyFormatter)} 结束"
        }
    }
}
