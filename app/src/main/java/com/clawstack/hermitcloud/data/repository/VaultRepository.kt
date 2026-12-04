package com.clawstack.hermitcloud.data.repository

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.clawstack.hermitcloud.crypto.*
import com.clawstack.hermitcloud.data.local.HermitCloudDatabase
import com.clawstack.hermitcloud.data.local.ThumbnailCacheManager
import com.clawstack.hermitcloud.data.local.entities.AlbumEntity
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.data.media.HcChunkedMediaDataSource
import com.clawstack.hermitcloud.data.remote.HermitCloudApiClient
import com.clawstack.hermitcloud.data.remote.models.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class VaultRepository(
    private val deviceVault: EncryptedDeviceVault,
    private val database: HermitCloudDatabase,
    private val apiClient: HermitCloudApiClient,
    private val thumbnailCache: ThumbnailCacheManager
) {
    private val syncMutex = Mutex()
    private val json = Json { ignoreUnknownKeys = true }

    fun observeLibraryAssets(): Flow<List<AssetEntity>> {
        val owner = deviceVault.getOwnerUuid() ?: return emptyFlow()
        return database.assetDao().observeLibraryAssets(owner)
    }

    fun observeFavoriteAssets(): Flow<List<AssetEntity>> {
        val owner = deviceVault.getOwnerUuid() ?: return emptyFlow()
        return database.assetDao().observeFavoriteAssets(owner)
    }

    fun observeArchivedAssets(): Flow<List<AssetEntity>> {
        val owner = deviceVault.getOwnerUuid() ?: return emptyFlow()
        return database.assetDao().observeArchivedAssets(owner)
    }

    fun observeTrashedAssets(): Flow<List<AssetEntity>> {
        val owner = deviceVault.getOwnerUuid() ?: return emptyFlow()
        return database.assetDao().observeTrashedAssets(owner)
    }

    fun observeAlbums(): Flow<List<AlbumEntity>> {
        val owner = deviceVault.getOwnerUuid() ?: return emptyFlow()
        return database.albumDao().observeAlbums(owner)
    }

    fun decodeTags(tagsJson: String): List<String> =
        runCatching { json.decodeFromString<List<String>>(tagsJson) }.getOrDefault(emptyList())

    suspend fun upsertSyncedAsset(dto: AssetDto) = withContext(Dispatchers.IO) {
        val ownerUuid = deviceVault.getOwnerUuid() ?: return@withContext
        database.assetDao().upsertAll(listOf(dto.toEntity(ownerUuid)))
    }

    suspend fun syncVault(): Result<TimelineSummaryDto> = withContext(Dispatchers.IO) {
        val ownerUuid = deviceVault.getOwnerUuid()
            ?: return@withContext Result.failure(IllegalStateException("No active owner session"))

        syncMutex.withLock {
            runCatching {
                val hierarchy = apiClient.getTimelineHierarchy()
                val library = ArrayList<AssetDto>()
                var offset = 0
                while (true) {
                    val page = apiClient.listAssets(view = "library", limit = 500, offset = offset)
                    library.addAll(page)
                    if (page.size < 500) break
                    offset += page.size
                }
                val archived = apiClient.listAssets(view = "archive", limit = 500)
                val trashed = apiClient.listAssets(view = "trash", limit = 500)
                val allDtos = (library + archived + trashed).distinctBy { it.id }

                val mapped = allDtos.map { it.toEntity(ownerUuid) }
                database.assetDao().upsertAll(mapped)
                if (allDtos.isNotEmpty()) {
                    database.assetDao().pruneMissingLibraryIds(ownerUuid, allDtos.map { it.id })
                } else {
                    database.assetDao().deleteAllForOwner(ownerUuid)
                }

                val albums = apiClient.listAlbums()
                database.albumDao().deleteAllForOwner(ownerUuid)
                database.albumDao().upsertAll(
                    albums.map { a ->
                        AlbumEntity(
                            id = a.id,
                            ownerUuid = ownerUuid,
                            title = a.title,
                            description = a.description,
                            coverAssetId = a.coverAssetId,
                            assetCount = a.assetCount,
                            updatedAt = a.updatedAt
                        )
                    }
                )
                hierarchy.summary
            }
        }
    }

    suspend fun batchAssets(ids: List<String>, action: String, tag: String? = null): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                apiClient.batchAssets(ids, action, tag)
                syncVault()
                Unit
            }
        }

    suspend fun emptyTrash(): Result<Int> = withContext(Dispatchers.IO) {
        runCatching {
            val count = apiClient.emptyTrash()
            syncVault()
            count
        }
    }

    suspend fun permanentlyDeleteAsset(assetId: String): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            apiClient.deleteAsset(assetId, permanent = true)
            val owner = deviceVault.getOwnerUuid()
            if (owner != null) {
                database.assetDao().deleteById(owner, assetId)
            }
            Unit
        }
    }

    suspend fun loadFullPhotoBitmap(asset: AssetEntity): Bitmap? = withContext(Dispatchers.IO) {
        val shellKey = deviceVault.getUnlockedShellKey() ?: return@withContext null
        val origBlobId = asset.origBlobId ?: return@withContext null
        val wrappedFek = asset.wrappedFek ?: return@withContext null

        runCatching {
            val cipherStream = apiClient.downloadEncryptedOriginalRange(asset.id)
            val fek = AssetStreamCrypto.unwrapAssetFek(wrappedFek, shellKey, asset.id)
            val origSubkey = AssetStreamCrypto.deriveAssetSubkey(
                fek,
                asset.id,
                AssetStreamCrypto.SubkeyPurpose.ORIG
            )
            fek.fill(0)

            val plainBytes = AssetStreamCrypto.decryptWholeStream(cipherStream, origSubkey, origBlobId)
            origSubkey.fill(0)

            // Cap decode dimensions at ~2560px to stay smooth on mobile GPUs
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(plainBytes, 0, plainBytes.size, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > 2560) {
                sample *= 2
            }
            val bitmap = BitmapFactory.decodeByteArray(
                plainBytes,
                0,
                plainBytes.size,
                BitmapFactory.Options().apply { inSampleSize = sample }
            )
            plainBytes.fill(0)
            bitmap
        }.getOrNull()
    }

    fun buildStreamingVideoDataSource(asset: AssetEntity): HcChunkedMediaDataSource? {
        val shellKey = deviceVault.getUnlockedShellKey() ?: return null
        val origBlobId = asset.origBlobId ?: return null
        val wrappedFek = asset.wrappedFek ?: return null
        return runCatching {
            val fek = AssetStreamCrypto.unwrapAssetFek(wrappedFek, shellKey, asset.id)
            val origSubkey = AssetStreamCrypto.deriveAssetSubkey(
                fek,
                asset.id,
                AssetStreamCrypto.SubkeyPurpose.ORIG
            )
            fek.fill(0)
            HcChunkedMediaDataSource(
                apiClient = apiClient,
                assetId = asset.id,
                origBlobId = origBlobId,
                origSubkey = origSubkey,
                plainSizeBytes = asset.sizeBytes
            )
        }.getOrNull()
    }

    /**
     * Mints a zero-knowledge `/s/:token#<ShareSecret>` link where the secret
     * NEVER touches the server and GPS coordinates are stripped by default.
     */
    suspend fun createZeroKnowledgeAssetShare(
        asset: AssetEntity,
        titlePublic: String = "",
        includeExif: Boolean = false,
        expiresInHours: Int? = 168
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val shellKey = deviceVault.getUnlockedShellKey()
                ?: throw IllegalStateException("Vault is retracted")
            val serverUrl = (deviceVault.getServerUrl() ?: "").trimEnd('/')
            val wrappedFek = asset.wrappedFek ?: throw IllegalStateException("Missing wrapped FEK")
            val privateExif = asset.privateExif ?: throw IllegalStateException("Missing private metadata")

            val reserved = apiClient.reserveShareToken()
            // 32-char Base62 URL-fragment secret (never transmitted to server)
            val shareSecret = ClawCrypto.generateClawKey().removePrefix("hu-").take(32)
            val shareKey = AssetStreamCrypto.deriveShareKey(shareSecret, reserved.token)

            val fek = AssetStreamCrypto.unwrapAssetFek(wrappedFek, shellKey, asset.id)
            val meta = AssetStreamCrypto.decryptPrivateMeta(privateExif, fek, asset.id)

            val shareWrappedFek = AssetStreamCrypto.wrapFekForShare(
                fek = fek,
                shareKey = shareKey,
                shareId = reserved.shareId,
                assetId = asset.id
            )
            val sanitizedMeta = AssetStreamCrypto.encryptSanitizedShareMeta(
                meta = meta,
                shareKey = shareKey,
                shareId = reserved.shareId,
                assetId = asset.id,
                includeExif = includeExif
            )
            fek.fill(0)
            shareKey.fill(0)

            apiClient.createShare(
                CreateShareRequestDto(
                    shareId = reserved.shareId,
                    token = reserved.token,
                    kind = "asset",
                    targetId = asset.id,
                    titlePublic = titlePublic.ifBlank { asset.fileName },
                    includeExif = includeExif,
                    expiresInHours = expiresInHours,
                    items = listOf(
                        ShareItemInputDto(
                            assetId = asset.id,
                            shareWrappedFek = shareWrappedFek,
                            shareSanitizedMeta = sanitizedMeta
                        )
                    )
                )
            )
            "$serverUrl/s/${reserved.token}#$shareSecret"
        }
    }

    private fun AssetDto.toEntity(ownerUuid: String): AssetEntity {
        return AssetEntity(
            id = id,
            ownerUuid = ownerUuid,
            mediaKind = mediaKind,
            width = width,
            height = height,
            durationMs = durationMs,
            sizeBytes = sizeBytes,
            capturedAtMs = capturedAtMs,
            capturedYear = capturedYear,
            capturedMonth = capturedMonth,
            capturedDay = capturedDay,
            fileName = fileName,
            mimeType = mimeType,
            cameraLabel = cameraLabel,
            tagsJson = json.encodeToString(tags),
            isFavorite = isFavorite,
            archivedAt = archivedAt,
            trashedAt = trashedAt,
            origBlobId = origBlobId,
            thumbBlobId = thumbBlobId,
            wrappedFek = wrappedFek,
            privateExif = privateExif,
            updatedAt = updatedAt
        )
    }

    fun clearAllLocalData() {
        thumbnailCache.wipeDiskAndMemory()
    }
}
