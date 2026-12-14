package com.clawstack.hermitcloud.data.repository

import com.clawstack.hermitcloud.crypto.EncryptedDeviceVault
import com.clawstack.hermitcloud.data.local.HermitCloudDatabase
import com.clawstack.hermitcloud.data.local.entities.NotificationEntity
import com.clawstack.hermitcloud.data.remote.ApiException
import com.clawstack.hermitcloud.data.remote.HermitCloudApiClient
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * Self-hosted pull/sync repository for `/api/notifications` backed by Room v4 (`cached_notifications`).
 * Gracefully tolerates HTTP 404 when connected to older `v0.0.0.1` servers.
 */
class NotificationRepository(
    private val deviceVault: EncryptedDeviceVault,
    private val database: HermitCloudDatabase,
    private val apiClient: HermitCloudApiClient
) {
    private val dao = database.notificationDao()

    fun observeNotifications(): Flow<List<NotificationEntity>> {
        val owner = deviceVault.getOwnerUuid() ?: return flowOf(emptyList())
        return dao.observeAll(owner)
    }

    fun observeUnreadCount(): Flow<Int> {
        val owner = deviceVault.getOwnerUuid() ?: return flowOf(0)
        return dao.observeUnreadCount(owner)
    }

    suspend fun syncNotifications(): Result<List<NotificationEntity>> {
        val owner = deviceVault.getOwnerUuid()
        if (owner.isNullOrBlank() || !deviceVault.hasConfiguredSession()) {
            return Result.success(emptyList())
        }
        return runCatching {
            val res = apiClient.listNotifications(limit = 50, unreadOnly = false)
            val entities = res.items.map { dto ->
                NotificationEntity(
                    id = dto.id,
                    ownerUuid = owner,
                    kind = dto.kind,
                    category = dto.category,
                    title = dto.title,
                    message = dto.message,
                    targetType = dto.targetType,
                    targetId = dto.targetId,
                    readAt = dto.readAt,
                    createdAt = dto.createdAt
                )
            }
            dao.replaceAll(owner, entities)
            entities
        }.recoverCatching { err ->
            if (err is ApiException && err.statusCode == 404) {
                dao.clearAll(owner)
                emptyList()
            } else {
                throw err
            }
        }
    }

    suspend fun markRead(id: String) {
        val owner = deviceVault.getOwnerUuid() ?: return
        val nowIso = utcNowIso()
        dao.markRead(owner, id, nowIso)
        runCatching { apiClient.markNotificationRead(id) }
    }

    suspend fun markAllRead() {
        val owner = deviceVault.getOwnerUuid() ?: return
        val nowIso = utcNowIso()
        dao.markAllRead(owner, nowIso)
        runCatching { apiClient.markAllNotificationsRead() }
    }

    suspend fun deleteNotification(id: String) {
        val owner = deviceVault.getOwnerUuid() ?: return
        dao.deleteById(owner, id)
        runCatching { apiClient.deleteNotification(id) }
    }

    suspend fun clearAll() {
        val owner = deviceVault.getOwnerUuid() ?: return
        dao.clearAll(owner)
        runCatching { apiClient.clearAllNotifications() }
    }

    suspend fun clearLocalCacheForOwner(ownerUuid: String?) {
        if (!ownerUuid.isNullOrBlank()) {
            dao.clearAll(ownerUuid)
        }
    }

    private fun utcNowIso(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }
        return fmt.format(Date())
    }
}
