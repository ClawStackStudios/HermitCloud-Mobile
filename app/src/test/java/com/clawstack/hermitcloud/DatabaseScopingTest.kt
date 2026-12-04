package com.clawstack.hermitcloud

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.clawstack.hermitcloud.crypto.ClawCrypto
import com.clawstack.hermitcloud.data.local.HermitCloudDatabase
import com.clawstack.hermitcloud.data.local.entities.AlbumEntity
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class DatabaseScopingTest {

    private lateinit var db: HermitCloudDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = HermitCloudDatabase.getInMemoryDatabase(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun roomQueriesEnforceStrictOwnerUuidTenantIsolation() = runTest {
        val ownerA = ClawCrypto.generateUuid()
        val ownerB = ClawCrypto.generateUuid()

        val assetA1 = sampleAsset(id = "a-lib", ownerUuid = ownerA, isFavorite = true)
        val assetA2 = sampleAsset(id = "a-trash", ownerUuid = ownerA, trashedAt = "2026-12-02T00:00:00Z")
        val assetB1 = sampleAsset(id = "b-lib", ownerUuid = ownerB, isFavorite = true)

        db.assetDao().upsertAll(listOf(assetA1, assetA2, assetB1))
        db.albumDao().upsertAll(
            listOf(
                AlbumEntity("alb-a", ownerA, "Reef Dives", "", null, 1, "2026-12-02T00:00:00Z"),
                AlbumEntity("alb-b", ownerB, "Other Peer", "", null, 1, "2026-12-02T00:00:00Z")
            )
        )
        db.backedUpMediaDao().markBackedUp(
            BackedUpMediaEntity(
                mediaStoreKey = "img:101",
                ownerUuid = ownerA,
                dedupHmac = "hmacA",
                dateModifiedSec = 1_700_000_000L,
                backedUpAtMs = 1_700_000_000_000L
            )
        )

        val aLib = db.assetDao().observeLibraryAssets(ownerA).first()
        val aTrash = db.assetDao().observeTrashedAssets(ownerA).first()
        val bLib = db.assetDao().observeLibraryAssets(ownerB).first()

        assertEquals(listOf("a-lib"), aLib.map { it.id })
        assertEquals(listOf("a-trash"), aTrash.map { it.id })
        assertEquals(listOf("b-lib"), bLib.map { it.id })

        // Cross-tenant lookup by ID returns null
        assertNull(db.assetDao().getAssetById(ownerA, "b-lib"))
        assertNotNull(db.assetDao().getAssetById(ownerB, "b-lib"))

        assertEquals(listOf("alb-a"), db.albumDao().observeAlbums(ownerA).first().map { it.id })
        assertTrue(db.backedUpMediaDao().isBackedUp(ownerA, "img:101"))
        assertFalse(db.backedUpMediaDao().isBackedUp(ownerB, "img:101"))

        db.uploadQueueDao().upsert(
            com.clawstack.hermitcloud.data.local.entities.UploadQueueEntity(
                id = "q-1",
                ownerUuid = ownerA,
                sourceUri = "content://media/1",
                mediaStoreKey = "img:101",
                sourceKind = "auto",
                state = "pending",
                createdAtMs = 1_700_000_000_000L,
                updatedAtMs = 1_700_000_000_000L
            )
        )
        assertEquals(1, db.uploadQueueDao().observePendingCount(ownerA).first())
        assertEquals(0, db.uploadQueueDao().observePendingCount(ownerB).first())

        // Purging ownerA never touches ownerB
        db.assetDao().deleteAllForOwner(ownerA)
        assertTrue(db.assetDao().observeLibraryAssets(ownerA).first().isEmpty())
        assertEquals(1, db.assetDao().observeLibraryAssets(ownerB).first().size)
    }

    private fun sampleAsset(
        id: String,
        ownerUuid: String,
        isFavorite: Boolean = false,
        archivedAt: String? = null,
        trashedAt: String? = null
    ): AssetEntity {
        return AssetEntity(
            id = id,
            ownerUuid = ownerUuid,
            mediaKind = "image",
            width = 1920,
            height = 1080,
            durationMs = 0L,
            sizeBytes = 204_800L,
            capturedAtMs = 1_733_100_000_000L,
            capturedYear = 2026,
            capturedMonth = 12,
            capturedDay = 2,
            fileName = "$id.jpg",
            mimeType = "image/jpeg",
            cameraLabel = "Pixel 9 Pro",
            tagsJson = "[\"reef\"]",
            isFavorite = isFavorite,
            archivedAt = archivedAt,
            trashedAt = trashedAt,
            origBlobId = ClawCrypto.generateUuid(),
            thumbBlobId = ClawCrypto.generateUuid(),
            wrappedFek = "{}",
            privateExif = "{}",
            updatedAt = "2026-12-02T00:00:00Z"
        )
    }
}
