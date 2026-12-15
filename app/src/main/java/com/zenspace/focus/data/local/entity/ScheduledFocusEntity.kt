package com.zenspace.focus.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.zenspace.focus.domain.model.FocusMode

/**
 * 用户自由增添的自定义定时专注规则（支持轻禅 / 超禅、跨午夜时间段、按星期重复、提前 5 分钟无声强弹窗）。
 */
@Entity(tableName = "scheduled_focus")
data class ScheduledFocusEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0L,
    val name: String = "",
    val mode: String = FocusMode.LIGHT_ZEN.name,
    val startHour: Int = 20,
    val startMinute: Int = 0,
    val endHour: Int = 21,
    val endMinute: Int = 0,
    val daysMask: Int = ALL_DAYS_MASK,
    val spaceId: Long? = null,
    val remindBefore5Min: Boolean = true,
    val enabled: Boolean = true,
    val createdAtMs: Long = System.currentTimeMillis(),
) {
    fun focusMode(): FocusMode = FocusMode.fromNameOrDefault(mode)

    companion object {
        const val ALL_DAYS_MASK: Int = 0b1111111     // 周一至周日
        const val WEEKDAYS_MASK: Int = 0b0011111     // 周一至周五
        const val WEEKENDS_MASK: Int = 0b1100000     // 周六至周日
    }
}
