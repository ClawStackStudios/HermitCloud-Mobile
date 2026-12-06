package com.clawstack.hermitcloud.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.clawstack.hermitcloud.data.local.entities.AlbumEntity
import com.clawstack.hermitcloud.data.local.entities.AssetEntity
import com.clawstack.hermitcloud.data.local.entities.BackedUpMediaEntity
import com.clawstack.hermitcloud.data.local.entities.LocalMediaStateEntity
import com.clawstack.hermitcloud.data.local.entities.UploadQueueEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface AssetDao {
    @Query(
        """
        SELECT * FROM cached_assets
        WHERE owner_uuid = :ownerUuid AND trashed_at IS NULL AND archived_at IS NULL
        ORDER BY captured_at_ms DESC
        """
    )
    fun observeLibraryAssets(ownerUuid: String): Flow<List<AssetEntity>>

    @Query(
        """
        SELECT * FROM cached_assets
        WHERE owner_uuid = :ownerUuid AND trashed_at IS NULL AND is_favorite = 1
        ORDER BY captured_at_ms DESC
        """
    )
    fun observeFavoriteAssets(ownerUuid: String): Flow<List<AssetEntity>>

    @Query(
        """
        SELECT * FROM cached_assets
        WHERE owner_uuid = :ownerUuid AND trashed_at IS NULL AND archived_at IS NOT NULL
        ORDER BY captured_at_ms DESC
        """
    )
    fun observeArchivedAssets(ownerUuid: String): Flow<List<AssetEntity>>

    @Query(
        """
        SELECT * FROM cached_assets
        WHERE owner_uuid = :ownerUuid AND trashed_at IS NOT NULL
        ORDER BY captured_at_ms DESC
        """
    )
    fun observeTrashedAssets(ownerUuid: String): Flow<List<AssetEntity>>

    @Query("SELECT * FROM cached_assets WHERE owner_uuid = :ownerUuid AND id = :assetId LIMIT 1")
    suspend fun getAssetById(ownerUuid: String, assetId: String): AssetEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(assets: List<AssetEntity>)

    @Query("DELETE FROM cached_assets WHERE owner_uuid = :ownerUuid AND id NOT IN (:keepIds)")
    suspend fun pruneMissingLibraryIds(ownerUuid: String, keepIds: List<String>)

    @Query("DELETE FROM cached_assets WHERE owner_uuid = :ownerUuid")
    suspend fun deleteAllForOwner(ownerUuid: String)

    @Query("DELETE FROM cached_assets WHERE owner_uuid = :ownerUuid AND id = :assetId")
    suspend fun deleteById(ownerUuid: String, assetId: String)
}

@Dao
interface AlbumDao {
    @Query("SELECT * FROM cached_albums WHERE owner_uuid = :ownerUuid ORDER BY updated_at DESC")
    fun observeAlbums(ownerUuid: String): Flow<List<AlbumEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(albums: List<AlbumEntity>)

    @Query("DELETE FROM cached_albums WHERE owner_uuid = :ownerUuid")
    suspend fun deleteAllForOwner(ownerUuid: String)
}

@Dao
interface BackedUpMediaDao {
    @Query("SELECT EXISTS(SELECT 1 FROM backed_up_media WHERE owner_uuid = :ownerUuid AND media_store_key = :key)")
    suspend fun isBackedUp(ownerUuid: String, key: String): Boolean

    @Query("SELECT * FROM backed_up_media WHERE owner_uuid = :ownerUuid")
    fun observeAllBackedUp(ownerUuid: String): Flow<List<BackedUpMediaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun markBackedUp(entry: BackedUpMediaEntity)

    @Query("SELECT COUNT(*) FROM backed_up_media WHERE owner_uuid = :ownerUuid")
    suspend fun countBackedUp(ownerUuid: String): Int
}

@Dao
interface LocalMediaStateDao {
    @Query("SELECT * FROM local_media_state")
    fun observeAllStates(): Flow<List<LocalMediaStateEntity>>

    @Query("SELECT * FROM local_media_state WHERE media_store_key = :key")
    suspend fun getState(key: String): LocalMediaStateEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertState(state: LocalMediaStateEntity)

    @Query("UPDATE local_media_state SET is_favorite = :isFavorite WHERE media_store_key = :key")
    suspend fun setFavorite(key: String, isFavorite: Boolean)

    @Query("UPDATE local_media_state SET archived_at = :archivedAt WHERE media_store_key = :key")
    suspend fun setArchivedAt(key: String, archivedAt: String?)

    @Query("DELETE FROM local_media_state WHERE media_store_key = :key")
    suspend fun deleteState(key: String)
}

@Dao
interface UploadQueueDao {
    @Query("SELECT COUNT(*) FROM upload_queue WHERE owner_uuid = :ownerUuid AND state IN ('pending', 'uploading', 'failed_retryable')")
    fun observePendingCount(ownerUuid: String): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: UploadQueueEntity)

    @Query("UPDATE upload_queue SET state = :state, dedup_hmac = COALESCE(:dedupHmac, dedup_hmac), upload_id = COALESCE(:uploadId, upload_id), last_error = :lastError, updated_at_ms = :updatedAtMs WHERE id = :id")
    suspend fun updateProgress(
        id: String,
        state: String,
        dedupHmac: String? = null,
        uploadId: String? = null,
        lastError: String? = null,
        updatedAtMs: Long = System.currentTimeMillis()
    )

    @Query("DELETE FROM upload_queue WHERE owner_uuid = :ownerUuid")
    suspend fun deleteAllForOwner(ownerUuid: String)
}
