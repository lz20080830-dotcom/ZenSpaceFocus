package com.zenspace.focus.service

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.zenspace.focus.MainActivity
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * 夜间固定自动超禅调度器（固定保留，不可删除）：
 * - 每日 00:25 弹出提前 5 分钟无声强弹窗，并进入锁定窗口（不可手动关闭）
 * - 每日 00:30 自动启动超禅并锁定至当日 06:00（中途不可退出、不可修改）
 *
 * 使用 AlarmManager.setAlarmClock 以获得最高唤醒优先级（绕过 Doze 并在 Android 12-16 上
 * 合法获得后台启动前台服务豁免）。
 */
object NightAutoZenScheduler {

    const val ACTION_NIGHT_REMINDER = "com.zenspace.focus.action.NIGHT_AUTO_ZEN_REMINDER"
    const val ACTION_NIGHT_START = "com.zenspace.focus.action.NIGHT_AUTO_ZEN_START"

    private const val REQ_CODE_REMINDER = 3001
    private const val REQ_CODE_START = 3002

    val REMINDER_TIME: LocalTime = LocalTime.of(0, 25)
    val START_TIME: LocalTime = LocalTime.of(0, 30)
    val END_TIME: LocalTime = LocalTime.of(6, 0)

    /**
     * 判断当前是否处于「不可手动修改/关闭自动超禅」的锁定窗口（00:25 提醒开始至 06:00 结束）。
     */
    fun isInNightLockWindow(now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())): Boolean {
        val t = now.toLocalTime()
        return !t.isBefore(REMINDER_TIME) && t.isBefore(END_TIME)
    }

    fun scheduleAll(context: Context) {
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        val nextReminder = nextTriggerMillis(now, REMINDER_TIME)
        val nextStart = nextTriggerMillis(now, START_TIME)

        scheduleExact(context, nextReminder, ACTION_NIGHT_REMINDER, REQ_CODE_REMINDER)
        scheduleExact(context, nextStart, ACTION_NIGHT_START, REQ_CODE_START)
    }

    fun scheduleNextReminder(context: Context) {
        val now = ZonedDateTime.now(ZoneId.systemDefault()).plusMinutes(1)
        val nextReminder = nextTriggerMillis(now, REMINDER_TIME)
        scheduleExact(context, nextReminder, ACTION_NIGHT_REMINDER, REQ_CODE_REMINDER)
    }

    fun scheduleNextStart(context: Context) {
        val now = ZonedDateTime.now(ZoneId.systemDefault()).plusMinutes(1)
        val nextStart = nextTriggerMillis(now, START_TIME)
        scheduleExact(context, nextStart, ACTION_NIGHT_START, REQ_CODE_START)
    }

    fun cancelAll(context: Context) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        am.cancel(buildReceiverPendingIntent(context, ACTION_NIGHT_REMINDER, REQ_CODE_REMINDER))
        am.cancel(buildReceiverPendingIntent(context, ACTION_NIGHT_START, REQ_CODE_START))
    }

    /**
     * 计算本次 00:30 自动超禅对应的目标结束时间戳（当天 06:00:00）。
     * 若在 00:30..05:59 触发，结束时间为当天 06:00；否则顺延至次日 06:00。
     */
    fun computeTargetEndTimestampMs(now: ZonedDateTime = ZonedDateTime.now(ZoneId.systemDefault())): Long {
        val zone = now.zone
        val todayEnd = ZonedDateTime.of(now.toLocalDate(), END_TIME, zone)
        val target = if (now.isBefore(todayEnd)) {
            todayEnd
        } else {
            ZonedDateTime.of(now.toLocalDate().plusDays(1), END_TIME, zone)
        }
        return target.toInstant().toEpochMilli()
    }

    private fun nextTriggerMillis(now: ZonedDateTime, targetTime: LocalTime): Long {
        val zone = now.zone
        val todayTarget = ZonedDateTime.of(now.toLocalDate(), targetTime, zone)
        val scheduled = if (todayTarget.isAfter(now)) {
            todayTarget
        } else {
            ZonedDateTime.of(LocalDate.from(now).plusDays(1), targetTime, zone)
        }
        return scheduled.toInstant().toEpochMilli()
    }

    private fun scheduleExact(
        context: Context,
        triggerAtMillis: Long,
        action: String,
        requestCode: Int,
    ) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val operation = buildReceiverPendingIntent(context, action, requestCode)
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

    private fun buildReceiverPendingIntent(
        context: Context,
        action: String,
        requestCode: Int,
    ): PendingIntent {
        val intent = Intent(context, NightAutoZenReceiver::class.java).apply {
            this.action = action
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }
}
