package com.clawstack.hermitcloud

import android.content.Context
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.clawstack.hermitcloud.crypto.ClawCrypto
import com.clawstack.hermitcloud.data.local.HermitCloudDatabase
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import com.clawstack.hermitcloud.data.repository.LocalMediaRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class LocalMediaAndMigrationTest {

    private lateinit var context: Context
    private lateinit var db: HermitCloudDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = HermitCloudDatabase.getInMemoryDatabase(context)
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun migration2To3AddsRemoteAssetIdAndLocalMediaStateTable() {
        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(null)
                .callback(object : SupportSQLiteOpenHelper.Callback(2) {
                    override fun onCreate(db: SupportSQLiteDatabase) {
                        db.execSQL(
                            """
                            CREATE TABLE backed_up_media (
                                media_store_key TEXT NOT NULL,
                                owner_uuid TEXT NOT NULL,
                                dedup_hmac TEXT NOT NULL,
                                date_modified_sec INTEGER NOT NULL DEFAULT 0,
                                backed_up_at_ms INTEGER NOT NULL,
                                PRIMARY KEY(owner_uuid, media_store_key)
                            )
                            """.trimIndent()
                        )
                        db.execSQL(
                            """
                            INSERT INTO backed_up_media (media_store_key, owner_uuid, dedup_hmac, date_modified_sec, backed_up_at_ms)
                            VALUES ('img:42', 'owner-1', 'hmac-42', 1700000000, 1700000000000)
                            """.trimIndent()
                        )
                    }

                    override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                })
                .build()
        )

        val sqliteDb = helper.writableDatabase
        HermitCloudDatabase.MIGRATION_2_3.migrate(sqliteDb)

        sqliteDb.query("SELECT media_store_key, remote_asset_id FROM backed_up_media WHERE owner_uuid = 'owner-1'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("img:42", c.getString(0))
            assertTrue(c.isNull(1))
        }

        sqliteDb.execSQL(
            """
            INSERT INTO local_media_state (media_store_key, is_favorite, archived_at)
            VALUES ('img:42', 1, '2026-12-05T00:00:00Z')
            """.trimIndent()
        )
        sqliteDb.query("SELECT is_favorite, archived_at FROM local_media_state WHERE media_store_key = 'img:42'").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals(1, c.getInt(0))
            assertEquals("2026-12-05T00:00:00Z", c.getString(1))
        }
        helper.close()
    }

    @Test
    fun backedUpMediaDaoAndLocalMediaRepositoryPersistRemoteIdAndFavorites() = runTest {
        val ownerA = ClawCrypto.generateUuid()
        val ownerB = ClawCrypto.generateUuid()
        val assetId = ClawCrypto.generateUuid()

        db.backedUpMediaDao().markBackedUp(
            BackedUpMediaEntity(
                mediaStoreKey = "img:99",
                ownerUuid = ownerA,
                dedupHmac = "hmac99",
                dateModifiedSec = 1_700_000_000L,
                backedUpAtMs = 1_700_000_000_000L,
                remoteAssetId = assetId
            )
        )

        val backedUpA = db.backedUpMediaDao().observeAllBackedUp(ownerA).first()
        val backedUpB = db.backedUpMediaDao().observeAllBackedUp(ownerB).first()
        assertEquals(1, backedUpA.size)
        assertEquals(assetId, backedUpA.first().remoteAssetId)
        assertTrue(backedUpB.isEmpty())

        val localRepo = LocalMediaRepository(context, db.localMediaStateDao())
        assertTrue(localRepo.toggleFavorite("img:99"))
        localRepo.setArchived("img:99", true)

        val stateMap = localRepo.observeLocalMediaStates().first()
        val state = stateMap["img:99"]
        assertNotNull(state)
        assertTrue(state!!.isFavorite)
        assertNotNull(state.archivedAt)

        assertFalse(localRepo.toggleFavorite("img:99"))
        localRepo.setArchived("img:99", false)
        val updated = localRepo.observeLocalMediaStates().first()["img:99"]
        assertNotNull(updated)
        assertFalse(updated!!.isFavorite)
        assertNull(updated.archivedAt)
    }
}
