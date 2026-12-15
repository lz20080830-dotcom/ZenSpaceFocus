package com.zenspace.focus.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.zenspace.focus.data.local.entity.ScheduledFocusEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ScheduledFocusDao {

    @Query("SELECT * FROM scheduled_focus ORDER BY startHour ASC, startMinute ASC, id ASC")
    fun observeAll(): Flow<List<ScheduledFocusEntity>>

    @Query("SELECT * FROM scheduled_focus ORDER BY startHour ASC, startMinute ASC, id ASC")
    suspend fun getAllOnce(): List<ScheduledFocusEntity>

    @Query("SELECT * FROM scheduled_focus WHERE id = :id LIMIT 1")
    suspend fun getByIdOnce(id: Long): ScheduledFocusEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ScheduledFocusEntity): Long

    @Update
    suspend fun update(entity: ScheduledFocusEntity)

    @Query("UPDATE scheduled_focus SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM scheduled_focus WHERE id = :id")
    suspend fun deleteById(id: Long)
}
