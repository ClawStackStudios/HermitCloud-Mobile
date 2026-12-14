package com.clawstack.hermitcloud.data.remote.models

import kotlinx.serialization.Serializable

@Serializable
data class ApiEnvelope<T>(
    val success: Boolean,
    val data: T? = null,
    val error: String? = null,
    val message: String? = null
)

@Serializable
data class HealthDto(
    val service: String = "HermitCloud",
    val version: String = "0.1.0",
    val status: String = "healthy",
    val zeroKnowledge: Boolean = true,
    val machineLearning: Boolean = false,
    val metadataEncryption: Boolean = false,
    val timestamp: String = ""
)

@Serializable
data class SignupStatusDto(
    val initialized: Boolean = true,
    val signupsAllowed: Boolean = true,
    val registrationOpen: Boolean = true,
    val disableSignupsEnforced: Boolean = false,
    val reason: String = "open",
    val inviteValid: Boolean = false,
    val inviteLabel: String? = null
)

@Serializable
data class RegisterRequestDto(
    val uuid: String,
    val username: String,
    val keyHash: String,
    val displayName: String? = null,
    val inviteToken: String? = null
)

@Serializable
data class RegisterResponseDto(
    val uuid: String,
    val username: String,
    val quotaBytes: Long = 0L,
    val createdAt: String = ""
)

@Serializable
data class TokenExchangeRequestDto(
    val keyHash: String
)

@Serializable
data class SessionUserDto(
    val uuid: String,
    val username: String,
    val quotaBytes: Long = 0L
)

@Serializable
data class TokenExchangeResponseDto(
    val token: String,
    val expiresAt: String = "",
    val actorType: String = "human",
    val user: SessionUserDto
)

@Serializable
data class MeResponseDto(
    val uuid: String,
    val username: String,
    val displayName: String = "",
    val avatarData: String = "",
    val trashRetentionDays: Int = 30,
    val actorType: String = "human",
    val usedBytes: Long = 0L,
    val quotaBytes: Long = 0L,
    val createdAt: String? = null
)

@Serializable
data class ProfileUpdateRequestDto(
    val displayName: String? = null,
    val avatarData: String? = null,
    val trashRetentionDays: Int? = null
)

@Serializable
data class ProfileUpdateResponseDto(
    val uuid: String,
    val username: String,
    val displayName: String = "",
    val avatarData: String = "",
    val trashRetentionDays: Int = 30
)

@Serializable
data class AssetDto(
    val id: String,
    val mediaKind: String = "image",
    val width: Int = 1,
    val height: Int = 1,
    val durationMs: Long = 0L,
    val sizeBytes: Long = 0L,
    val capturedAtMs: Long = 0L,
    val capturedYear: Int = 1970,
    val capturedMonth: Int = 1,
    val capturedDay: Int = 1,
    val fileName: String = "",
    val mimeType: String = "image/jpeg",
    val cameraLabel: String = "",
    val tags: List<String> = emptyList(),
    val isFavorite: Boolean = false,
    val archivedAt: String? = null,
    val trashedAt: String? = null,
    val createdAt: String = "",
    val updatedAt: String = "",
    val origBlobId: String? = null,
    val thumbBlobId: String? = null,
    val wrappedFek: String? = null,
    val privateExif: String? = null
)

@Serializable
data class AssetsListDto(
    val assets: List<AssetDto> = emptyList()
)

@Serializable
data class SingleAssetWrapperDto(
    val asset: AssetDto
)

@Serializable
data class TimelineDayBucketDto(val day: Int, val count: Int)

@Serializable
data class TimelineMonthBucketDto(
    val month: Int,
    val count: Int,
    val days: List<TimelineDayBucketDto> = emptyList()
)

@Serializable
data class TimelineYearBucketDto(
    val year: Int,
    val count: Int,
    val months: List<TimelineMonthBucketDto> = emptyList()
)

@Serializable
data class TimelineSummaryDto(
    val libraryCount: Int = 0,
    val favoritesCount: Int = 0,
    val archiveCount: Int = 0,
    val trashCount: Int = 0,
    val totalBytes: Long = 0L
)

@Serializable
data class TimelineHierarchyDto(
    val years: List<TimelineYearBucketDto> = emptyList(),
    val summary: TimelineSummaryDto = TimelineSummaryDto()
)

@Serializable
data class MemoriesResponseDto(
    val month: Int = 1,
    val day: Int = 1,
    val assets: List<AssetDto> = emptyList()
)

@Serializable
data class MediaKindCountsDto(val image: Int = 0, val video: Int = 0)

@Serializable
data class CameraFacetDto(val camera: String, val count: Int)

@Serializable
data class TagFacetDto(val tag: String, val count: Int)

@Serializable
data class FacetsResponseDto(
    val mediaKinds: MediaKindCountsDto = MediaKindCountsDto(),
    val cameras: List<CameraFacetDto> = emptyList(),
    val tags: List<TagFacetDto> = emptyList()
)

@Serializable
data class BatchAssetsRequestDto(
    val ids: List<String>,
    val action: String,
    val tag: String? = null
)

@Serializable
data class DedupCheckRequestDto(val hmacs: List<String>)

@Serializable
data class DedupCheckResponseDto(val existing: Map<String, String> = emptyMap())

@Serializable
data class InitUploadRequestDto(
    val assetId: String,
    val origBlobId: String,
    val thumbBlobId: String,
    val expectedPlainSizeBytes: Long,
    val expectedChunks: Int
)

@Serializable
data class InitUploadResponseDto(
    val uploadId: String,
    val assetId: String,
    val maxChunkBytes: Int = 4 * 1024 * 1024 + 4096
)

@Serializable
data class CompleteUploadRequestDto(
    val dedupHmac: String,
    val mediaKind: String,
    val width: Int,
    val height: Int,
    val durationMs: Long = 0L,
    val sizeBytes: Long,
    val capturedAtMs: Long,
    val capturedYear: Int,
    val capturedMonth: Int,
    val capturedDay: Int,
    val wrappedFek: String,
    val privateExif: String,
    val fileName: String,
    val mimeType: String,
    val cameraLabel: String = "",
    val tags: List<String> = emptyList()
)

@Serializable
data class CompleteUploadResponseDto(
    val duplicate: Boolean = false,
    val asset: AssetDto? = null
)

@Serializable
data class UploadThumbResponseDto(
    val thumbReceived: Boolean = true,
    val bytes: Long = 0L
)

@Serializable
data class UploadChunkResponseDto(
    val chunkIndex: Int = 0,
    val bytes: Long = 0L
)

@Serializable
data class DeleteAssetResponseDto(
    val deleted: Boolean = false,
    val permanent: Boolean = false
)

@Serializable
data class AlbumDto(
    val id: String,
    val title: String,
    val description: String = "",
    val coverAssetId: String? = null,
    val assetCount: Int = 0,
    val minCapturedAtMs: Long? = null,
    val maxCapturedAtMs: Long? = null,
    val createdByActor: String = "human",
    val createdAt: String = "",
    val updatedAt: String = ""
)

@Serializable
data class AlbumsListDto(val albums: List<AlbumDto> = emptyList())

@Serializable
data class AlbumDetailDto(val album: AlbumDto, val assets: List<AssetDto> = emptyList())

@Serializable
data class CreateAlbumRequestDto(
    val title: String,
    val description: String = "",
    val assetIds: List<String> = emptyList()
)

@Serializable
data class AlbumWrapperDto(val album: AlbumDto)

@Serializable
data class AlbumAssetsMutationDto(val assetIds: List<String>)

@Serializable
data class ReserveShareResponseDto(val shareId: String, val token: String)

@Serializable
data class ShareItemInputDto(
    val assetId: String,
    val shareWrappedFek: String,
    val shareSanitizedMeta: String
)

@Serializable
data class CreateShareRequestDto(
    val shareId: String,
    val token: String,
    val kind: String,
    val targetId: String,
    val titlePublic: String = "",
    val includeExif: Boolean = false,
    val expiresInHours: Int? = null,
    val items: List<ShareItemInputDto>
)

@Serializable
data class CreateShareResponseDto(
    val id: String,
    val token: String,
    val expiresAt: String? = null
)

@Serializable
data class ShareRecordDto(
    val id: String,
    val token: String,
    val kind: String,
    val targetId: String,
    val titlePublic: String = "",
    val includeExif: Boolean = false,
    val itemCount: Int = 0,
    val viewCount: Int = 0,
    val expiresAt: String? = null,
    val revokedAt: String? = null,
    val createdAt: String = ""
)

@Serializable
data class SharesListDto(val shares: List<ShareRecordDto> = emptyList())

@Serializable
data class NotificationDto(
    val id: String,
    val kind: String,
    val category: String,
    val title: String,
    val message: String,
    val targetType: String? = null,
    val targetId: String? = null,
    val readAt: String? = null,
    val createdAt: String
)

@Serializable
data class NotificationsListResponseDto(
    val items: List<NotificationDto> = emptyList(),
    val unreadCount: Int = 0
)

@Serializable
data class UnreadCountResponseDto(val unreadCount: Int = 0)

@Serializable
data class MarkReadResponseDto(val id: String, val readAt: String)

@Serializable
data class MarkAllReadResponseDto(val markedCount: Int = 0)

@Serializable
data class DeleteNotificationResponseDto(val deleted: Boolean = true)

@Serializable
data class ClearNotificationsResponseDto(val deletedCount: Int = 0)
