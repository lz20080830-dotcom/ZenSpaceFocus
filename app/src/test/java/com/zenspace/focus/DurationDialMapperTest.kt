package com.zenspace.focus

import com.zenspace.focus.domain.model.DurationDialMapper
import org.junit.Assert.assertEquals
import org.junit.Test

class DurationDialMapperTest {

    @Test
    fun tickToMinutesAndBack_allThreeSegments() {
        // 精细段 1..60 分钟
        assertEquals(1, DurationDialMapper.tickToMinutes(0))
        assertEquals(60, DurationDialMapper.tickToMinutes(59))
        assertEquals(0, DurationDialMapper.minutesToTick(1))
        assertEquals(59, DurationDialMapper.minutesToTick(60))

        // 长时段 75 分钟 .. 24 小时
        assertEquals(75, DurationDialMapper.tickToMinutes(60))
        assertEquals(1440, DurationDialMapper.tickToMinutes(151))
        assertEquals(60, DurationDialMapper.minutesToTick(75))
        assertEquals(151, DurationDialMapper.minutesToTick(1440))

        // 跨日段 25 小时 .. 72 小时
        assertEquals(1500, DurationDialMapper.tickToMinutes(152))
        assertEquals(4320, DurationDialMapper.tickToMinutes(199))
        assertEquals(152, DurationDialMapper.minutesToTick(1500))
        assertEquals(199, DurationDialMapper.minutesToTick(4320))

        // 全刻度往返一致
        for (tick in DurationDialMapper.MIN_TICK..DurationDialMapper.MAX_TICK) {
            val mins = DurationDialMapper.tickToMinutes(tick)
            assertEquals("Round-trip mismatch at tick=$tick", tick, DurationDialMapper.minutesToTick(mins))
        }
    }

    @Test
    fun formatters_coverEdgeCases() {
        assertEquals("25 分钟", DurationDialMapper.formatDuration(25))
        assertEquals("2 小时", DurationDialMapper.formatDuration(120))
        assertEquals("1 小时 30 分钟", DurationDialMapper.formatDuration(90))
        assertEquals("00:00", DurationDialMapper.formatRemainingMillis(0L))
        assertEquals("01:00", DurationDialMapper.formatRemainingMillis(60_000L))
        assertEquals("01:00:01", DurationDialMapper.formatRemainingMillis(3_600_001L))
    }
}
