package com.clawstack.hermitcloud.data.local.entities

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cached_assets",
    indices = [
        Index(value = ["owner_uuid", "trashed_at", "archived_at", "captured_at_ms"]),
        Index(value = ["owner_uuid", "captured_year", "captured_month", "captured_day"])
    ]
)
data class AssetEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "owner_uuid")
    val ownerUuid: String,
    @ColumnInfo(name = "media_kind")
    val mediaKind: String,
    val width: Int,
    val height: Int,
    @ColumnInfo(name = "duration_ms")
    val durationMs: Long,
    @ColumnInfo(name = "size_bytes")
    val sizeBytes: Long,
    @ColumnInfo(name = "captured_at_ms")
    val capturedAtMs: Long,
    @ColumnInfo(name = "captured_year")
    val capturedYear: Int,
    @ColumnInfo(name = "captured_month")
    val capturedMonth: Int,
    @ColumnInfo(name = "captured_day")
    val capturedDay: Int,
    @ColumnInfo(name = "file_name")
    val fileName: String,
    @ColumnInfo(name = "mime_type")
    val mimeType: String,
    @ColumnInfo(name = "camera_label")
    val cameraLabel: String,
    @ColumnInfo(name = "tags_json")
    val tagsJson: String,
    @ColumnInfo(name = "is_favorite")
    val isFavorite: Boolean,
    @ColumnInfo(name = "archived_at")
    val archivedAt: String?,
    @ColumnInfo(name = "trashed_at")
    val trashedAt: String?,
    @ColumnInfo(name = "orig_blob_id")
    val origBlobId: String?,
    @ColumnInfo(name = "thumb_blob_id")
    val thumbBlobId: String?,
    @ColumnInfo(name = "wrapped_fek")
    val wrappedFek: String?,
    @ColumnInfo(name = "private_exif")
    val privateExif: String?,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String
)

@Entity(
    tableName = "cached_albums",
    indices = [Index(value = ["owner_uuid", "updated_at"])]
)
data class AlbumEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "owner_uuid")
    val ownerUuid: String,
    val title: String,
    val description: String,
    @ColumnInfo(name = "cover_asset_id")
    val coverAssetId: String?,
    @ColumnInfo(name = "asset_count")
    val assetCount: Int,
    @ColumnInfo(name = "updated_at")
    val updatedAt: String
)

@Entity(
    tableName = "backed_up_media",
    primaryKeys = ["owner_uuid", "media_store_key"]
)
data class BackedUpMediaEntity(
    @ColumnInfo(name = "media_store_key")
    val mediaStoreKey: String,
    @ColumnInfo(name = "owner_uuid")
    val ownerUuid: String,
    @ColumnInfo(name = "dedup_hmac")
    val dedupHmac: String,
    @ColumnInfo(name = "date_modified_sec")
    val dateModifiedSec: Long = 0L,
    @ColumnInfo(name = "backed_up_at_ms")
    val backedUpAtMs: Long,
    @ColumnInfo(name = "remote_asset_id")
    val remoteAssetId: String? = null
)

@Entity(tableName = "local_media_state")
data class LocalMediaStateEntity(
    @PrimaryKey
    @ColumnInfo(name = "media_store_key")
    val mediaStoreKey: String,
    @ColumnInfo(name = "is_favorite")
    val isFavorite: Boolean = false,
    @ColumnInfo(name = "archived_at")
    val archivedAt: String? = null,
    @ColumnInfo(name = "hidden_from_timeline_at")
    val hiddenFromTimelineAt: String? = null
)

@Entity(
    tableName = "upload_queue",
    indices = [Index(value = ["owner_uuid", "state", "created_at_ms"])]
)
data class UploadQueueEntity(
    @PrimaryKey
    val id: String,
    @ColumnInfo(name = "owner_uuid")
    val ownerUuid: String,
    @ColumnInfo(name = "source_uri")
    val sourceUri: String,
    @ColumnInfo(name = "media_store_key")
    val mediaStoreKey: String?,
    @ColumnInfo(name = "source_kind")
    val sourceKind: String, // "manual" | "auto"
    val state: String, // "pending" | "uploading" | "completed" | "duplicate" | "failed_retryable" | "failed_terminal"
    @ColumnInfo(name = "dedup_hmac")
    val dedupHmac: String? = null,
    @ColumnInfo(name = "upload_id")
    val uploadId: String? = null,
    @ColumnInfo(name = "attempt_count")
    val attemptCount: Int = 0,
    @ColumnInfo(name = "last_error")
    val lastError: String? = null,
    @ColumnInfo(name = "created_at_ms")
    val createdAtMs: Long,
    @ColumnInfo(name = "updated_at_ms")
    val updatedAtMs: Long
)
