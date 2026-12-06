package com.clawstack.hermitcloud.data.repository

import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import com.clawstack.hermitcloud.data.local.entities.LocalMediaStateEntity
import java.util.Calendar
import java.util.TimeZone

enum class SyncStatus {
    LOCAL_ONLY,
    SYNCED_ON_DEVICE,
    CLOUD_ONLY
}

data class GalleryItem(
    val id: String,
    val syncStatus: SyncStatus,
    val localItem: LocalMediaItem?,
    val remoteAsset: AssetEntity?,
    val capturedAtMs: Long,
    val capturedYear: Int,
    val capturedMonth: Int,
    val capturedDay: Int,
    val isVideo: Boolean,
    val durationMs: Long?,
    val fileName: String,
    val cameraLabel: String,
    val tagsJson: String,
    val isFavorite: Boolean,
    val width: Int,
    val height: Int,
    val sizeBytes: Long
)

/**
 * Merges on-device `MediaStore` items, backed-up mapping rows, local state (favorites/archive),
 * and synced server `AssetEntity` rows into a single chronological list without duplicates.
 */
fun mergeGalleryItems(
    localMedia: List<LocalMediaItem>,
    remoteAssets: List<AssetEntity>,
    backedUpEntries: List<BackedUpMediaEntity>,
    localStates: Map<String, LocalMediaStateEntity>
): List<GalleryItem> {
    val backedUpByKey = backedUpEntries.associateBy { it.mediaStoreKey }
    val remoteById = remoteAssets.associateBy { it.id }
    val matchedRemoteIds = HashSet<String>()
    val result = ArrayList<GalleryItem>(localMedia.size + remoteAssets.size)
    val cal = Calendar.getInstance(TimeZone.getDefault())

    for (local in localMedia) {
        val localState = localStates[local.mediaStoreKey]
        if (localState?.archivedAt != null) {
            continue
        }

        val backedUp = backedUpByKey[local.mediaStoreKey]
        val remote = backedUp?.remoteAssetId?.let { remoteById[it] }
        if (remote != null) {
            matchedRemoteIds.add(remote.id)
        }

        val syncStatus = if (backedUp != null || remote != null) {
            SyncStatus.SYNCED_ON_DEVICE
        } else {
            SyncStatus.LOCAL_ONLY
        }

        val capturedMs = remote?.capturedAtMs ?: local.dateTakenMs
        val year: Int
        val month: Int
        val day: Int
        if (remote != null) {
            year = remote.capturedYear
            month = remote.capturedMonth
            day = remote.capturedDay
        } else {
            cal.timeInMillis = capturedMs
            year = cal.get(Calendar.YEAR)
            month = cal.get(Calendar.MONTH) + 1
            day = cal.get(Calendar.DAY_OF_MONTH)
        }

        result.add(
            GalleryItem(
                id = remote?.id ?: local.mediaStoreKey,
                syncStatus = syncStatus,
                localItem = local,
                remoteAsset = remote,
                capturedAtMs = capturedMs,
                capturedYear = year,
                capturedMonth = month,
                capturedDay = day,
                isVideo = local.isVideo || (remote?.mediaKind == "video"),
                durationMs = local.durationMs ?: remote?.durationMs,
                fileName = local.fileName.ifBlank { remote?.fileName ?: "" },
                cameraLabel = remote?.cameraLabel ?: local.bucketName,
                tagsJson = remote?.tagsJson ?: "[]",
                isFavorite = (remote?.isFavorite == true) || (localState?.isFavorite == true),
                width = if (local.width > 0) local.width else (remote?.width ?: 0),
                height = if (local.height > 0) local.height else (remote?.height ?: 0),
                sizeBytes = if (local.sizeBytes > 0L) local.sizeBytes else (remote?.sizeBytes ?: 0L)
            )
        )
    }

    for (remote in remoteAssets) {
        if (remote.id in matchedRemoteIds) continue
        result.add(
            GalleryItem(
                id = remote.id,
                syncStatus = SyncStatus.CLOUD_ONLY,
                localItem = null,
                remoteAsset = remote,
                capturedAtMs = remote.capturedAtMs,
                capturedYear = remote.capturedYear,
                capturedMonth = remote.capturedMonth,
                capturedDay = remote.capturedDay,
                isVideo = remote.mediaKind == "video",
                durationMs = remote.durationMs,
                fileName = remote.fileName,
                cameraLabel = remote.cameraLabel,
                tagsJson = remote.tagsJson,
                isFavorite = remote.isFavorite,
                width = remote.width,
                height = remote.height,
                sizeBytes = remote.sizeBytes
            )
        )
    }

    return result.sortedByDescending { it.capturedAtMs }
}
