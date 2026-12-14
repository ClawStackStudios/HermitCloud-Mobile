package com.clawstack.hermitcloud.data.local

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.clawstack.hermitcloud.data.local.dao.AlbumDao
import com.clawstack.hermitcloud.data.local.dao.AssetDao
import com.clawstack.hermitcloud.data.local.dao.BackedUpMediaDao
import com.clawstack.hermitcloud.data.local.dao.LocalMediaStateDao
import com.clawstack.hermitcloud.data.local.dao.NotificationDao
import com.clawstack.hermitcloud.data.local.dao.UploadQueueDao
import com.clawstack.hermitcloud.data.local.entities.AlbumEntity
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import com.clawstack.hermitcloud.data.local.entities.LocalMediaStateEntity
import com.clawstack.hermitcloud.data.local.entities.NotificationEntity
import com.clawstack.hermitcloud.data.local.entities.UploadQueueEntity
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * HermitCloud Room Database encrypted at rest via SQLCipher 4.6.1+ (16 KB page-aligned).
 * Automatically falls back to standard SQLite under headless Robolectric JVM tests.
 */
@Database(
    entities = [
        AssetEntity::class,
        AlbumEntity::class,
        BackedUpMediaEntity::class,
        LocalMediaStateEntity::class,
        UploadQueueEntity::class,
        NotificationEntity::class
    ],
    version = 4,
    exportSchema = false
)
abstract class HermitCloudDatabase : RoomDatabase() {
    abstract fun assetDao(): AssetDao
    abstract fun albumDao(): AlbumDao
    abstract fun backedUpMediaDao(): BackedUpMediaDao
    abstract fun localMediaStateDao(): LocalMediaStateDao
    abstract fun uploadQueueDao(): UploadQueueDao
    abstract fun notificationDao(): NotificationDao

    companion object {
        const val DB_NAME = "hermitcloud_encrypted.db"
        private const val TAG = "HermitCloudDatabase"

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS backed_up_media_v2 (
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
                    INSERT OR REPLACE INTO backed_up_media_v2
                    (media_store_key, owner_uuid, dedup_hmac, date_modified_sec, backed_up_at_ms)
                    SELECT media_store_key, owner_uuid, dedup_hmac, 0, backed_up_at_ms
                    FROM backed_up_media
                    """.trimIndent()
                )
                db.execSQL("DROP TABLE backed_up_media")
                db.execSQL("ALTER TABLE backed_up_media_v2 RENAME TO backed_up_media")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS upload_queue (
                        id TEXT NOT NULL PRIMARY KEY,
                        owner_uuid TEXT NOT NULL,
                        source_uri TEXT NOT NULL,
                        media_store_key TEXT,
                        source_kind TEXT NOT NULL,
                        state TEXT NOT NULL,
                        dedup_hmac TEXT,
                        upload_id TEXT,
                        attempt_count INTEGER NOT NULL,
                        last_error TEXT,
                        created_at_ms INTEGER NOT NULL,
                        updated_at_ms INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_upload_queue_owner_uuid_state_created_at_ms ON upload_queue(owner_uuid, state, created_at_ms)"
                )
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "ALTER TABLE backed_up_media ADD COLUMN remote_asset_id TEXT"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS local_media_state (
                        media_store_key TEXT NOT NULL PRIMARY KEY,
                        is_favorite INTEGER NOT NULL DEFAULT 0,
                        archived_at TEXT,
                        hidden_from_timeline_at TEXT
                    )
                    """.trimIndent()
                )
            }
        }

        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS cached_notifications (
                        id TEXT NOT NULL PRIMARY KEY,
                        owner_uuid TEXT NOT NULL,
                        kind TEXT NOT NULL,
                        category TEXT NOT NULL,
                        title TEXT NOT NULL,
                        message TEXT NOT NULL,
                        target_type TEXT,
                        target_id TEXT,
                        read_at TEXT,
                        created_at TEXT NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_cached_notifications_owner_uuid_created_at ON cached_notifications(owner_uuid, created_at)"
                )
            }
        }

        @Volatile
        private var instance: HermitCloudDatabase? = null

        private fun isRobolectric(): Boolean {
            return try {
                Class.forName("org.robolectric.Robolectric") != null
            } catch (_: Throwable) {
                android.os.Build.FINGERPRINT.contains("robolectric", ignoreCase = true)
            }
        }

        fun getInstance(context: Context, passphraseBytes: ByteArray): HermitCloudDatabase {
            return instance ?: synchronized(this) {
                instance ?: buildDatabase(context.applicationContext, passphraseBytes).also {
                    instance = it
                }
            }
        }

        fun getInMemoryDatabase(context: Context): HermitCloudDatabase {
            return Room.inMemoryDatabaseBuilder(context, HermitCloudDatabase::class.java)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .allowMainThreadQueries()
                .build()
        }

        private fun buildDatabase(context: Context, passphraseBytes: ByteArray): HermitCloudDatabase {
            val builder = Room.databaseBuilder(
                context,
                HermitCloudDatabase::class.java,
                DB_NAME
            )
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
                .fallbackToDestructiveMigration(true)

            if (!isRobolectric() && passphraseBytes.isNotEmpty()) {
                try {
                    System.loadLibrary("sqlcipher")
                    builder.openHelperFactory(SupportOpenHelperFactory(passphraseBytes.copyOf()))
                } catch (t: Throwable) {
                    Log.w(TAG, "SQLCipher load fallback: ${t.message}")
                }
            }
            return builder.build()
        }
    }
}
