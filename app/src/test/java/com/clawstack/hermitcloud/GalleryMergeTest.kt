package com.clawstack.hermitcloud

import android.net.Uri
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import com.clawstack.hermitcloud.data.local.entities.LocalMediaStateEntity
import com.clawstack.hermitcloud.data.repository.LocalMediaItem
import com.clawstack.hermitcloud.data.repository.SyncStatus
import com.clawstack.hermitcloud.data.repository.mergeGalleryItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class GalleryMergeTest {

    @Test
    fun mergeGalleryItemsProducesLocalOnlySyncedAndCloudOnlyWithoutDuplicates() {
        val localOnly = LocalMediaItem(
            mediaStoreKey = "img:10",
            mediaStoreId = 10L,
            uri = Uri.parse("content://media/external/images/media/10"),
            isVideo = false,
            fileName = "local_only.jpg",
            mimeType = "image/jpeg",
            bucketId = "cam",
            bucketName = "Camera",
            width = 4000,
            height = 3000,
            durationMs = null,
            sizeBytes = 2048L,
            dateTakenMs = 3_000_000L,
            dateModifiedSec = 3_000L
        )
        val syncedLocal = localOnly.copy(
            mediaStoreKey = "img:20",
            mediaStoreId = 20L,
            uri = Uri.parse("content://media/external/images/media/20"),
            fileName = "synced.jpg",
            dateTakenMs = 2_000_000L
        )
        val archivedLocal = localOnly.copy(
            mediaStoreKey = "img:30",
            mediaStoreId = 30L,
            uri = Uri.parse("content://media/external/images/media/30"),
            fileName = "archived.jpg",
            dateTakenMs = 4_000_000L
        )

        val remoteSynced = AssetEntity(
            id = "asset-20",
            ownerUuid = "owner-1",
            fileName = "synced.jpg",
            mimeType = "image/jpeg",
            mediaKind = "photo",
            sizeBytes = 2048L,
            width = 4000,
            height = 3000,
            durationMs = 0L,
            capturedAtMs = 2_000_000L,
            capturedYear = 2026,
            capturedMonth = 12,
            capturedDay = 5,
            cameraLabel = "Pixel",
            tagsJson = "[]",
            isFavorite = true,
            trashedAt = null,
            archivedAt = null,
            thumbBlobId = "t-20",
            origBlobId = "o-20",
            wrappedFek = "w-20",
            privateExif = "e-20",
            updatedAt = "2026-12-05T00:00:00Z"
        )
        val remoteCloudOnly = remoteSynced.copy(
            id = "asset-99",
            fileName = "cloud_only.jpg",
            capturedAtMs = 1_000_000L,
            isFavorite = false
        )

        val merged = mergeGalleryItems(
            localMedia = listOf(localOnly, syncedLocal, archivedLocal),
            remoteAssets = listOf(remoteSynced, remoteCloudOnly),
            backedUpEntries = listOf(
                BackedUpMediaEntity(
                    mediaStoreKey = "img:20",
                    ownerUuid = "owner-1",
                    dedupHmac = "hmac-20",
                    dateModifiedSec = 2_000L,
                    backedUpAtMs = 2_100_000L,
                    remoteAssetId = "asset-20"
                )
            ),
            localStates = mapOf(
                "img:10" to LocalMediaStateEntity(mediaStoreKey = "img:10", isFavorite = true),
                "img:30" to LocalMediaStateEntity(mediaStoreKey = "img:30", archivedAt = "2026-12-05T00:00:00Z")
            )
        )

        assertEquals(3, merged.size)
        // Sorted descending by capturedAtMs: localOnly (3M), synced (2M), cloudOnly (1M)
        assertEquals("img:10", merged[0].id)
        assertEquals(SyncStatus.LOCAL_ONLY, merged[0].syncStatus)
        assertTrue(merged[0].isFavorite)
        assertNotNull(merged[0].localItem)
        assertNull(merged[0].remoteAsset)

        assertEquals("asset-20", merged[1].id)
        assertEquals(SyncStatus.SYNCED_ON_DEVICE, merged[1].syncStatus)
        assertTrue(merged[1].isFavorite)
        assertNotNull(merged[1].localItem)
        assertNotNull(merged[1].remoteAsset)

        assertEquals("asset-99", merged[2].id)
        assertEquals(SyncStatus.CLOUD_ONLY, merged[2].syncStatus)
        assertNull(merged[2].localItem)
        assertNotNull(merged[2].remoteAsset)
    }
}
