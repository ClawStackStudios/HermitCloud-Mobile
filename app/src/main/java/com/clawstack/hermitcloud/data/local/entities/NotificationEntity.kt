package com.clawstack.hermitcloud.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cached_notifications",
    indices = [
        Index(value = ["owner_uuid", "created_at"])
    ]
)
data class NotificationEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "owner_uuid")
    val ownerUuid: String,
    val kind: String,
    val category: String,
    val title: String,
    val message: String,
    @ColumnInfo(name = "target_type")
    val targetType: String? = null,
    @ColumnInfo(name = "target_id")
    val targetId: String? = null,
    @ColumnInfo(name = "read_at")
    val readAt: String? = null,
    @ColumnInfo(name = "created_at")
    val createdAt: String
)
