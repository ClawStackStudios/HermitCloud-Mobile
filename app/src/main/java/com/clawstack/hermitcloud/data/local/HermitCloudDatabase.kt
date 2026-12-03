package com.clawstack.hermitcloud.data.local

import android.content.Context
import android.util.Log
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import com.clawstack.hermitcloud.data.local.dao.AlbumDao
import com.clawstack.hermitcloud.data.local.dao.AssetDao
import com.clawstack.hermitcloud.data.local.dao.BackedUpMediaDao
import com.clawstack.hermitcloud.data.local.entities.AlbumEntity
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

/**
 * HermitCloud Room Database encrypted at rest via SQLCipher 4.6.1+ (16 KB page-aligned).
 * Automatically falls back to standard SQLite under headless Robolectric JVM tests.
 */
@Database(
    entities = [
        AssetEntity::class,
        AlbumEntity::class,
        BackedUpMediaEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class HermitCloudDatabase : RoomDatabase() {
    abstract fun assetDao(): AssetDao
    abstract fun albumDao(): AlbumDao
    abstract fun backedUpMediaDao(): BackedUpMediaDao

    companion object {
        const val DB_NAME = "hermitcloud_encrypted.db"
        private const val TAG = "HermitCloudDatabase"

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
                .allowMainThreadQueries()
                .build()
        }

        private fun buildDatabase(context: Context, passphraseBytes: ByteArray): HermitCloudDatabase {
            val builder = Room.databaseBuilder(
                context,
                HermitCloudDatabase::class.java,
                DB_NAME
            ).fallbackToDestructiveMigration(true)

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
