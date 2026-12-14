package com.clawstack.hermitcloud.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.clawstack.hermitcloud.data.local.entities.NotificationEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface NotificationDao {

    @Query("SELECT * FROM cached_notifications WHERE owner_uuid = :ownerUuid ORDER BY created_at DESC")
    fun observeAll(ownerUuid: String): Flow<List<NotificationEntity>>

    @Query("SELECT COUNT(*) FROM cached_notifications WHERE owner_uuid = :ownerUuid AND read_at IS NULL")
    fun observeUnreadCount(ownerUuid: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(items: List<NotificationEntity>)

    @Query("UPDATE cached_notifications SET read_at = :readAt WHERE owner_uuid = :ownerUuid AND id = :id AND read_at IS NULL")
    suspend fun markRead(ownerUuid: String, id: String, readAt: String)

    @Query("UPDATE cached_notifications SET read_at = :readAt WHERE owner_uuid = :ownerUuid AND read_at IS NULL")
    suspend fun markAllRead(ownerUuid: String, readAt: String)

    @Query("DELETE FROM cached_notifications WHERE owner_uuid = :ownerUuid AND id = :id")
    suspend fun deleteById(ownerUuid: String, id: String)

    @Query("DELETE FROM cached_notifications WHERE owner_uuid = :ownerUuid")
    suspend fun clearAll(ownerUuid: String)

    @Transaction
    suspend fun replaceAll(ownerUuid: String, items: List<NotificationEntity>) {
        clearAll(ownerUuid)
        if (items.isNotEmpty()) {
            upsertAll(items)
        }
    }
}
