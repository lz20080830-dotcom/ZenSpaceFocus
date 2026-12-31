package com.zenspace.focus.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "focus_sessions")
data class FocusSessionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    @ColumnInfo(name = "mode")
    val mode: String,
    @ColumnInfo(name = "start_time_ms")
    val startTimeMs: Long,
    @ColumnInfo(name = "planned_end_time_ms")
    val plannedEndTimeMs: Long,
    @ColumnInfo(name = "actual_end_time_ms")
    val actualEndTimeMs: Long,
    @ColumnInfo(name = "planned_duration_min")
    val plannedDurationMin: Int,
    @ColumnInfo(name = "is_completed")
    val isCompleted: Boolean,
    @ColumnInfo(name = "space_id")
    val spaceId: Long? = null,
    @ColumnInfo(name = "note_summary")
    val noteSummary: String = "",
)
