package com.zenspace.focus.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.zenspace.focus.MainActivity
import com.zenspace.focus.data.local.entity.ScheduledFocusEntity
import com.zenspace.focus.domain.model.FocusMode
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * 自定义定时专注（轻禅 / 超禅）精确闹钟调度器：
 * - 为每条启用的自定义规则分配独立 requestCode，互不干扰，也与固定 00:30–06:00 夜间超禅独立
 * - 支持按星期（周一至周日 bitmask）重复与跨午夜时段（例如 22:30 – 00:15）
 * - 支持提前 5 分钟触发无声强弹窗提醒
 */
object CustomScheduleManager {

    const val ACTION_CUSTOM_REMINDER = "com.zenspace.focus.action.CUSTOM_SCHEDULE_REMINDER"
    const val ACTION_CUSTOM_START = "com.zenspace.focus.action.CUSTOM_SCHEDULE_START"
    const val EXTRA_SCHEDULE_ID = "extra_schedule_id"
    const val EXTRA_PLANNED_END_MS = "extra_planned_end_ms"
    const val EXTRA_PLANNED_START_MS = "extra_planned_start_ms"

    private const val REQ_CODE_BASE = 40000

    private fun reminderReqCode(id: Long): Int = REQ_CODE_BASE + ((id % 10000L).toInt() * 2)
    private fun startReqCode(id: Long): Int = reminderReqCode(id) + 1

    fun scheduleRule(context: Context, rule: ScheduledFocusEntity) {
        if (!rule.enabled || rule.daysMask == 0 || rule.id <= 0L) {
            cancelRule(context, rule.id)
            return
        }
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        val nextStart = nextStartZonedDateTime(rule, now)
        if (nextStart == null) {
            cancelRule(context, rule.id)
            return
        }

        val plannedEndMs = computeEndForStart(rule, nextStart).toInstant().toEpochMilli()
        scheduleExact(
            context = context,
            triggerAtMillis = nextStart.toInstant().toEpochMilli(),
            action = ACTION_CUSTOM_START,
            ruleId = rule.id,
            requestCode = startReqCode(rule.id),
            plannedEndMs = plannedEndMs,
        )

        if (rule.remindBefore5Min) {
            val nextReminder = nextReminderZonedDateTime(rule, now)
            if (nextReminder != null) {
                scheduleExact(
                    context = context,
                    triggerAtMillis = nextReminder.toInstant().toEpochMilli(),
                    action = ACTION_CUSTOM_REMINDER,
                    ruleId = rule.id,
                    requestCode = reminderReqCode(rule.id),
                    plannedStartMs = nextReminder.plusMinutes(5).toInstant().toEpochMilli(),
                )
            } else {
                cancelSingle(context, ACTION_CUSTOM_REMINDER, rule.id, reminderReqCode(rule.id))
            }
        } else {
            cancelSingle(context, ACTION_CUSTOM_REMINDER, rule.id, reminderReqCode(rule.id))
        }
    }

    fun scheduleNextStartAfterTrigger(context: Context, rule: ScheduledFocusEntity) {
        if (!rule.enabled || rule.daysMask == 0 || rule.id <= 0L) return
        val after = ZonedDateTime.now(ZoneId.systemDefault()).plusMinutes(1)
        val nextStart = nextStartZonedDateTime(rule, after) ?: return
        scheduleExact(
            context = context,
            triggerAtMillis = nextStart.toInstant().toEpochMilli(),
            action = ACTION_CUSTOM_START,
            ruleId = rule.id,
            requestCode = startReqCode(rule.id),
            plannedEndMs = computeEndForStart(rule, nextStart).toInstant().toEpochMilli(),
        )
    }

    fun scheduleNextReminderAfterTrigger(context: Context, rule: ScheduledFocusEntity) {
        if (!rule.enabled || !rule.remindBefore5Min || rule.daysMask == 0 || rule.id <= 0L) return
        val after = ZonedDateTime.now(ZoneId.systemDefault()).plusMinutes(1)
        val nextReminder = nextReminderZonedDateTime(rule, after) ?: return
        scheduleExact(
            context = context,
            triggerAtMillis = nextReminder.toInstant().toEpochMilli(),
            action = ACTION_CUSTOM_REMINDER,
            ruleId = rule.id,
            requestCode = reminderReqCode(rule.id),
            plannedStartMs = nextReminder.plusMinutes(5).toInstant().toEpochMilli(),
        )
    }

    fun cancelRule(context: Context, ruleId: Long) {
        if (ruleId <= 0L) return
        cancelSingle(context, ACTION_CUSTOM_REMINDER, ruleId, reminderReqCode(ruleId))
        cancelSingle(context, ACTION_CUSTOM_START, ruleId, startReqCode(ruleId))
    }

    fun rescheduleAll(context: Context, rules: List<ScheduledFocusEntity>) {
        rules.forEach { rule ->
            if (rule.enabled) {
                scheduleRule(context, rule)
            } else {
                cancelRule(context, rule.id)
            }
        }
    }

    /**
     * 计算本规则从触发时刻起对应的目标结束时间戳。
     * 若结束时刻 <= 开始时刻，则视为跨午夜至次日结束时刻。
     */
    fun computeEndForStart(rule: ScheduledFocusEntity, start: ZonedDateTime): ZonedDateTime {
        val startTime = LocalTime.of(rule.startHour.coerceIn(0, 23), rule.startMinute.coerceIn(0, 59))
        val endTime = LocalTime.of(rule.endHour.coerceIn(0, 23), rule.endMinute.coerceIn(0, 59))
        val spansMidnight = !endTime.isAfter(startTime)
        val endDate = if (spansMidnight) start.toLocalDate().plusDays(1) else start.toLocalDate()
        return ZonedDateTime.of(endDate, endTime, start.zone)
    }

    /**
     * 严格解析本次闹钟对应的当前有效专注窗口结束时间；若闹钟因省电/关机延迟到窗口已结束，
     * 返回 null 以丢弃过期触发，杜绝顺延次日导致 24–30 小时误锁。
     */
    fun resolveActiveWindowEndMs(
        rule: ScheduledFocusEntity,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault()),
        plannedEndMs: Long = -1L,
    ): Long? {
        val nowMs = now.toInstant().toEpochMilli()
        if (plannedEndMs > 0L) {
            return if (nowMs < plannedEndMs - 30_000L) plannedEndMs else null
        }
        val zone = now.zone
        val startTime = LocalTime.of(rule.startHour.coerceIn(0, 23), rule.startMinute.coerceIn(0, 59))
        for (dayOffset in -1L..0L) {
            val baseDate = now.toLocalDate().plusDays(dayOffset)
            if (!isDayEnabled(rule.daysMask, baseDate.dayOfWeek)) continue
            val startZdt = ZonedDateTime.of(baseDate, startTime, zone)
            val endZdt = computeEndForStart(rule, startZdt)
            if (!now.isBefore(startZdt.minusMinutes(2)) && now.isBefore(endZdt.minusSeconds(30))) {
                return endZdt.toInstant().toEpochMilli()
            }
        }
        return null
    }

    fun computeTargetEndTimestampMs(
        rule: ScheduledFocusEntity,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault()),
    ): Long {
        resolveActiveWindowEndMs(rule, now)?.let { return it }
        val nextStart = nextStartZonedDateTime(rule, now.minusMinutes(1))
            ?: ZonedDateTime.of(
                now.toLocalDate(),
                LocalTime.of(rule.startHour.coerceIn(0, 23), rule.startMinute.coerceIn(0, 59)),
                now.zone,
            )
        return computeEndForStart(rule, nextStart).toInstant().toEpochMilli()
    }

    /**
     * 若自定义规则为「超禅」且已开启，在「开始前 5 分钟提醒至结束」窗口内不可手动关闭或删除。
     */
    fun isInSuperZenLockWindow(
        rule: ScheduledFocusEntity,
        now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault()),
    ): Boolean {
        if (!rule.enabled || rule.focusMode() != FocusMode.SUPER_ZEN || rule.daysMask == 0) {
            return false
        }
        val zone = now.zone
        val startTime = LocalTime.of(rule.startHour.coerceIn(0, 23), rule.startMinute.coerceIn(0, 59))
        val endTime = LocalTime.of(rule.endHour.coerceIn(0, 23), rule.endMinute.coerceIn(0, 59))
        val spansMidnight = !endTime.isAfter(startTime)

        // 检查昨天、今天、明天作为规则起始日，覆盖跨午夜与提前 5 分钟跨零点（如 00:02 开始 -> 前一天 23:57 提醒）
        for (dayOffset in -1L..1L) {
            val baseDate = now.toLocalDate().plusDays(dayOffset)
            if (!isDayEnabled(rule.daysMask, baseDate.dayOfWeek)) continue
            val startZdt = ZonedDateTime.of(baseDate, startTime, zone)
            val lockStart = startZdt.minusMinutes(5)
            val endDate = if (spansMidnight) baseDate.plusDays(1) else baseDate
            val endZdt = ZonedDateTime.of(endDate, endTime, zone)
            if (!now.isBefore(lockStart) && now.isBefore(endZdt)) {
                return true
            }
        }
        return false
    }

    fun isDayEnabled(daysMask: Int, dayOfWeek: DayOfWeek): Boolean {
        val bit = 1 shl (dayOfWeek.value - 1) // Monday=1 -> bit 0 ... Sunday=7 -> bit 6
        return (daysMask and bit) != 0
    }

    fun computeDurationMinutes(startHour: Int, startMinute: Int, endHour: Int, endMinute: Int): Int {
        val startTotal = startHour * 60 + startMinute
        val endTotal = endHour * 60 + endMinute
        val diff = if (endTotal > startTotal) endTotal - startTotal else (24 * 60 - startTotal) + endTotal
        return diff.coerceAtLeast(1)
    }

    fun formatTime(hour: Int, minute: Int): String =
        String.format(Locale.US, "%02d:%02d", hour.coerceIn(0, 23), minute.coerceIn(0, 59))

    fun formatDays(daysMask: Int): String {
        return when (daysMask) {
            ScheduledFocusEntity.ALL_DAYS_MASK -> "每天"
            ScheduledFocusEntity.WEEKDAYS_MASK -> "工作日"
            ScheduledFocusEntity.WEEKENDS_MASK -> "周末"
            0 -> "未选日期"
            else -> {
                val labels = listOf("一", "二", "三", "四", "五", "六", "日")
                val picked = labels.mapIndexedNotNull { idx, label ->
                    if ((daysMask and (1 shl idx)) != 0) label else null
                }
                "周" + picked.joinToString("、")
            }
        }
    }

    private fun nextStartZonedDateTime(rule: ScheduledFocusEntity, after: ZonedDateTime): ZonedDateTime? {
        val zone = after.zone
        val startTime = LocalTime.of(rule.startHour.coerceIn(0, 23), rule.startMinute.coerceIn(0, 59))
        val today = after.toLocalDate()
        for (offset in 0L..7L) {
            val date = today.plusDays(offset)
            if (!isDayEnabled(rule.daysMask, date.dayOfWeek)) continue
            val candidate = ZonedDateTime.of(date, startTime, zone)
            if (candidate.isAfter(after)) return candidate
        }
        return null
    }

    private fun nextReminderZonedDateTime(rule: ScheduledFocusEntity, after: ZonedDateTime): ZonedDateTime? {
        val zone = after.zone
        val startTime = LocalTime.of(rule.startHour.coerceIn(0, 23), rule.startMinute.coerceIn(0, 59))
        val today = after.toLocalDate()
        for (offset in 0L..8L) {
            val date = today.plusDays(offset)
            if (!isDayEnabled(rule.daysMask, date.dayOfWeek)) continue
            val reminder = ZonedDateTime.of(date, startTime, zone).minusMinutes(5)
            if (reminder.isAfter(after)) return reminder
        }
        return null
    }

    private fun scheduleExact(
        context: Context,
        triggerAtMillis: Long,
        action: String,
        ruleId: Long,
        requestCode: Int,
        plannedEndMs: Long = -1L,
        plannedStartMs: Long = -1L,
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val operation = buildReceiverPendingIntent(
            context = context,
            action = action,
            ruleId = ruleId,
            requestCode = requestCode,
            plannedEndMs = plannedEndMs,
            plannedStartMs = plannedStartMs,
        )
        val canExact = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            am.canScheduleExactAlarms()
        } else {
            true
        }

        if (canExact) {
            val showIntent = PendingIntent.getActivity(
                context,
                requestCode,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val clockInfo = AlarmManager.AlarmClockInfo(triggerAtMillis, showIntent)
            am.setAlarmClock(clockInfo, operation)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerAtMillis, operation)
        }
    }

    private fun cancelSingle(context: Context, action: String, ruleId: Long, requestCode: Int) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(buildReceiverPendingIntent(context, action, ruleId, requestCode))
    }

    private fun buildReceiverPendingIntent(
        context: Context,
        action: String,
        ruleId: Long,
        requestCode: Int,
        plannedEndMs: Long = -1L,
        plannedStartMs: Long = -1L,
    ): PendingIntent {
        val intent = Intent(context, CustomScheduleReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_SCHEDULE_ID, ruleId)
            if (plannedEndMs > 0L) putExtra(EXTRA_PLANNED_END_MS, plannedEndMs)
            if (plannedStartMs > 0L) putExtra(EXTRA_PLANNED_START_MS, plannedStartMs)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
