package com.zenspace.focus.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.zenspace.focus.data.local.entity.WhitelistSpaceAppEntity
import com.zenspace.focus.data.local.entity.WhitelistSpaceEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface WhitelistDao {
    @Query("SELECT * FROM whitelist_spaces ORDER BY sort_order ASC, created_at_ms ASC")
    fun observeSpaces(): Flow<List<WhitelistSpaceEntity>>

    @Query("SELECT * FROM whitelist_spaces ORDER BY sort_order ASC, created_at_ms ASC")
    suspend fun getSpacesOnce(): List<WhitelistSpaceEntity>

    @Insert
    suspend fun insertSpace(space: WhitelistSpaceEntity): Long

    @Query("UPDATE whitelist_spaces SET name = :newName WHERE id = :spaceId")
    suspend fun renameSpace(spaceId: Long, newName: String)

    @Query("DELETE FROM whitelist_spaces WHERE id = :spaceId")
    suspend fun deleteSpace(spaceId: Long)

    @Query("SELECT package_name FROM whitelist_space_apps WHERE space_id = :spaceId")
    fun observePackagesForSpace(spaceId: Long): Flow<List<String>>

    @Query("SELECT package_name FROM whitelist_space_apps WHERE space_id = :spaceId")
    suspend fun getPackagesForSpaceOnce(spaceId: Long): List<String>

    @Query("SELECT space_id, COUNT(*) AS app_count FROM whitelist_space_apps GROUP BY space_id")
    fun observeSpaceAppCounts(): Flow<List<SpaceAppCount>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun addAppToSpace(entity: WhitelistSpaceAppEntity)

    @Query("DELETE FROM whitelist_space_apps WHERE space_id = :spaceId AND package_name = :packageName")
    suspend fun removeAppFromSpace(spaceId: Long, packageName: String)
}

data class SpaceAppCount(
    val space_id: Long,
    val app_count: Int,
)
