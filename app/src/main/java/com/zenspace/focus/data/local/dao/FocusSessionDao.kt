package com.zenspace.focus.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import com.zenspace.focus.data.local.entity.FocusSessionEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface FocusSessionDao {
    @Insert
    suspend fun insert(session: FocusSessionEntity): Long

    @Query(
        """
        UPDATE focus_sessions
        SET actual_end_time_ms = :actualEndTimeMs,
            is_completed = :isCompleted,
            note_summary = :noteSummary
        WHERE id = :sessionId
        """
    )
    suspend fun finishSession(
        sessionId: Long,
        actualEndTimeMs: Long,
        isCompleted: Boolean,
        noteSummary: String,
    )

    @Query("UPDATE focus_sessions SET note_summary = '' WHERE id = :sessionId")
    suspend fun clearNoteSummary(sessionId: Long)

    @Query("SELECT * FROM focus_sessions ORDER BY start_time_ms DESC")
    fun observeAllSessions(): Flow<List<FocusSessionEntity>>

    @Query("SELECT * FROM focus_sessions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): FocusSessionEntity?
}
