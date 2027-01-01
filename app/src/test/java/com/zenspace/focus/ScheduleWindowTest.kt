package com.zenspace.focus

import com.zenspace.focus.data.local.entity.ScheduledFocusEntity
import com.zenspace.focus.domain.model.FocusMode
import com.zenspace.focus.service.CustomScheduleManager
import com.zenspace.focus.service.NightAutoZenScheduler
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class ScheduleWindowTest {

    private val zone = ZoneId.of("Asia/Shanghai")

    @Test
    fun customSchedule_normalAndDelayedWithinWindow_returnsPlannedEnd() {
        val rule = ScheduledFocusEntity(
            id = 1L,
            mode = FocusMode.SUPER_ZEN.name,
            startHour = 20,
            startMinute = 0,
            endHour = 21,
            endMinute = 0,
            daysMask = ScheduledFocusEntity.ALL_DAYS_MASK,
            enabled = true,
        )
        val start = ZonedDateTime.of(2026, 5, 10, 20, 0, 0, 0, zone)
        val expectedEnd = ZonedDateTime.of(2026, 5, 10, 21, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expectedEnd, CustomScheduleManager.computeEndForStart(rule, start).toInstant().toEpochMilli())

        // 延迟 15 分钟到达仍在窗口内
        val delayed = ZonedDateTime.of(2026, 5, 10, 20, 15, 0, 0, zone)
        assertEquals(expectedEnd, CustomScheduleManager.resolveActiveWindowEndMs(rule, delayed, expectedEnd))
        assertEquals(expectedEnd, CustomScheduleManager.resolveActiveWindowEndMs(rule, delayed, -1L))
    }

    @Test
    fun customSchedule_expiredDelayedAlarm_returnsNullInsteadOfNextDayLock() {
        val rule = ScheduledFocusEntity(
            id = 2L,
            mode = FocusMode.SUPER_ZEN.name,
            startHour = 20,
            startMinute = 0,
            endHour = 21,
            endMinute = 0,
            daysMask = ScheduledFocusEntity.ALL_DAYS_MASK,
            enabled = true,
        )
        val plannedEnd = ZonedDateTime.of(2026, 5, 10, 21, 0, 0, 0, zone).toInstant().toEpochMilli()
        // 延迟到 21:05 才到达：必须丢弃，绝不能顺延到次日 21:00 误锁 24 小时
        val expiredNow = ZonedDateTime.of(2026, 5, 10, 21, 5, 0, 0, zone)
        assertNull(CustomScheduleManager.resolveActiveWindowEndMs(rule, expiredNow, plannedEnd))
        assertNull(CustomScheduleManager.resolveActiveWindowEndMs(rule, expiredNow, -1L))
    }

    @Test
    fun customSchedule_midnightSpanningWindow_resolvesCorrectlyAfterMidnight() {
        val rule = ScheduledFocusEntity(
            id = 3L,
            mode = FocusMode.SUPER_ZEN.name,
            startHour = 22,
            startMinute = 30,
            endHour = 1,
            endMinute = 0,
            daysMask = ScheduledFocusEntity.ALL_DAYS_MASK,
            enabled = true,
        )
        val afterMidnight = ZonedDateTime.of(2026, 5, 11, 0, 15, 0, 0, zone)
        val expectedEnd = ZonedDateTime.of(2026, 5, 11, 1, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expectedEnd, CustomScheduleManager.resolveActiveWindowEndMs(rule, afterMidnight, -1L))
        assertTrue(CustomScheduleManager.isInSuperZenLockWindow(rule, afterMidnight))

        val afterEnd = ZonedDateTime.of(2026, 5, 11, 1, 5, 0, 0, zone)
        assertNull(CustomScheduleManager.resolveActiveWindowEndMs(rule, afterEnd, -1L))
        assertFalse(CustomScheduleManager.isInSuperZenLockWindow(rule, afterEnd))
    }

    @Test
    fun nightAutoZen_delayedPastMorning_returnsNullInsteadOfDaytimeLock() {
        val valid = ZonedDateTime.of(2026, 5, 11, 0, 35, 0, 0, zone)
        val expectedEnd = ZonedDateTime.of(2026, 5, 11, 6, 0, 0, 0, zone).toInstant().toEpochMilli()
        assertEquals(expectedEnd, NightAutoZenScheduler.resolveActiveNightEndMs(valid, expectedEnd))
        assertNotNull(NightAutoZenScheduler.resolveActiveNightEndMs(valid, -1L))

        // 上午 08:00 开机收到延迟广播：必须丢弃，不可误锁至次日 06:00
        val morning = ZonedDateTime.of(2026, 5, 11, 8, 0, 0, 0, zone)
        assertNull(NightAutoZenScheduler.resolveActiveNightEndMs(morning, expectedEnd))
        assertNull(NightAutoZenScheduler.resolveActiveNightEndMs(morning, -1L))
    }
}
