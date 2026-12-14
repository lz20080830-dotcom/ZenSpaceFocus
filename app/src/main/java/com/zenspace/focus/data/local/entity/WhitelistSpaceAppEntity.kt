package com.zenspace.focus.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

@Entity(
    tableName = "whitelist_space_apps",
    primaryKeys = ["space_id", "package_name"],
    foreignKeys = [
        ForeignKey(
            entity = WhitelistSpaceEntity::class,
            parentColumns = ["id"],
            childColumns = ["space_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["space_id"])],
)
data class WhitelistSpaceAppEntity(
    @ColumnInfo(name = "space_id")
    val spaceId: Long,
    @ColumnInfo(name = "package_name")
    val packageName: String,
)
