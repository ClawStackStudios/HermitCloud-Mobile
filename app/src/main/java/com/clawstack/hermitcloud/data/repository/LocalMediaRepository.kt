package com.clawstack.hermitcloud.data.repository

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import androidx.core.content.ContextCompat
import com.clawstack.hermitcloud.data.local.dao.LocalMediaStateDao
import com.clawstack.hermitcloud.data.local.entities.LocalMediaStateEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

data class LocalMediaItem(
    val mediaStoreKey: String,
    val mediaStoreId: Long,
    val uri: Uri,
    val isVideo: Boolean,
    val fileName: String,
    val mimeType: String,
    val bucketId: String,
    val bucketName: String,
    val width: Int,
    val height: Int,
    val durationMs: Long?,
    val sizeBytes: Long,
    val dateTakenMs: Long,
    val dateModifiedSec: Long,
    val dateExpiresSec: Long? = null
)

data class DeviceFolderSummary(
    val bucketId: String,
    val bucketName: String,
    val itemCount: Int,
    val coverMediaStoreKey: String?,
    val coverUri: Uri?,
    val coverIsVideo: Boolean,
    val latestDateTakenMs: Long
)

/**
 * Reactive repository for on-device `MediaStore` photos and videos plus local-only Room metadata
 * (favorites / archived state for un-uploaded items).
 */
class LocalMediaRepository(
    context: Context,
    private val localMediaStateDao: LocalMediaStateDao
) {
    private val appContext = context.applicationContext
    private val manualRefreshTick = MutableStateFlow(0L)

    fun notifyMediaChanged() {
        manualRefreshTick.value = manualRefreshTick.value + 1L
    }

    fun hasMediaReadPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val img = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.READ_MEDIA_IMAGES
            ) == PackageManager.PERMISSION_GRANTED
            val vid = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.READ_MEDIA_VIDEO
            ) == PackageManager.PERMISSION_GRANTED
            val partial = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                ContextCompat.checkSelfPermission(
                    appContext,
                    Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
                ) == PackageManager.PERMISSION_GRANTED
            } else {
                false
            }
            img || vid || partial
        } else {
            ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.READ_EXTERNAL_STORAGE
            ) == PackageManager.PERMISSION_GRANTED
        }
    }

    private fun observeMediaStoreChanges(): Flow<Long> = callbackFlow {
        val handler = Handler(Looper.getMainLooper())
        var seq = 0L
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) {
                seq += 1L
                trySend(seq)
            }
        }
        trySend(seq)
        runCatching {
            appContext.contentResolver.registerContentObserver(
                MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
            appContext.contentResolver.registerContentObserver(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                true,
                observer
            )
        }
        awaitClose {
            runCatching { appContext.contentResolver.unregisterContentObserver(observer) }
        }
    }.conflate()

    fun observeLocalMedia(): Flow<List<LocalMediaItem>> {
        return combine(observeMediaStoreChanges(), manualRefreshTick) { _, _ ->
            queryAllLocalMedia()
        }
    }

    fun observeDeviceFolders(): Flow<List<DeviceFolderSummary>> {
        return observeLocalMedia().map { items ->
            items
                .filter { it.bucketId.isNotBlank() }
                .groupBy { it.bucketId }
                .map { (bucketId, bucketItems) ->
                    val sorted = bucketItems.sortedByDescending { it.dateTakenMs }
                    val cover = sorted.firstOrNull()
                    DeviceFolderSummary(
                        bucketId = bucketId,
                        bucketName = cover?.bucketName?.ifBlank { "Device Folder" } ?: "Device Folder",
                        itemCount = sorted.size,
                        coverMediaStoreKey = cover?.mediaStoreKey,
                        coverUri = cover?.uri,
                        coverIsVideo = cover?.isVideo ?: false,
                        latestDateTakenMs = cover?.dateTakenMs ?: 0L
                    )
                }
                .sortedWith(compareByDescending<DeviceFolderSummary> { it.itemCount }.thenBy { it.bucketName.lowercase() })
        }
    }

    fun observeFolderMedia(bucketId: String): Flow<List<LocalMediaItem>> {
        return observeLocalMedia().map { items ->
            items.filter { it.bucketId == bucketId }
        }
    }

    fun observeLocalMediaStates(): Flow<Map<String, LocalMediaStateEntity>> {
        return localMediaStateDao.observeAllStates().map { list ->
            list.associateBy { it.mediaStoreKey }
        }
    }

    suspend fun toggleFavorite(mediaStoreKey: String): Boolean {
        val current = localMediaStateDao.getState(mediaStoreKey)
        val next = !(current?.isFavorite ?: false)
        if (current == null) {
            localMediaStateDao.upsertState(
                LocalMediaStateEntity(
                    mediaStoreKey = mediaStoreKey,
                    isFavorite = next
                )
            )
        } else {
            localMediaStateDao.setFavorite(mediaStoreKey, next)
        }
        return next
    }

    suspend fun setArchived(mediaStoreKey: String, archived: Boolean) {
        val archivedAt = if (archived) nowUtcIso() else null
        val current = localMediaStateDao.getState(mediaStoreKey)
        if (current == null) {
            localMediaStateDao.upsertState(
                LocalMediaStateEntity(
                    mediaStoreKey = mediaStoreKey,
                    archivedAt = archivedAt
                )
            )
        } else {
            localMediaStateDao.setArchivedAt(mediaStoreKey, archivedAt)
        }
    }

    suspend fun queryAllLocalMedia(): List<LocalMediaItem> = withContext(Dispatchers.IO) {
        if (!hasMediaReadPermission()) return@withContext emptyList()
        val images = queryCollection(
            collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            isVideo = false,
            trashedOnly = false
        )
        val videos = queryCollection(
            collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            isVideo = true,
            trashedOnly = false
        )
        (images + videos).sortedByDescending { it.dateTakenMs }
    }

    suspend fun queryTrashedLocalMedia(): List<LocalMediaItem> = withContext(Dispatchers.IO) {
        if (!hasMediaReadPermission()) return@withContext emptyList()
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return@withContext emptyList()
        val images = queryCollection(
            collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            isVideo = false,
            trashedOnly = true
        )
        val videos = queryCollection(
            collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
            isVideo = true,
            trashedOnly = true
        )
        (images + videos).sortedByDescending { it.dateExpiresSec ?: it.dateModifiedSec }
    }

    private fun queryCollection(
        collectionUri: Uri,
        isVideo: Boolean,
        trashedOnly: Boolean
    ): List<LocalMediaItem> {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.Images.ImageColumns.BUCKET_ID)
            add(MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.Video.VideoColumns.DURATION)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_MODIFIED)
            if (trashedOnly && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                add(MediaStore.MediaColumns.DATE_EXPIRES)
            }
        }.toTypedArray()

        val results = ArrayList<LocalMediaItem>()
        runCatching {
            val cursor = if (trashedOnly && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val queryArgs = Bundle().apply {
                    putInt(MediaStore.QUERY_ARG_MATCH_TRASHED, MediaStore.MATCH_ONLY)
                    putString(
                        android.content.ContentResolver.QUERY_ARG_SQL_SORT_ORDER,
                        "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
                    )
                }
                appContext.contentResolver.query(collectionUri, projection, queryArgs, null)
            } else {
                appContext.contentResolver.query(
                    collectionUri,
                    projection,
                    null,
                    null,
                    "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
                )
            }

            cursor?.use { c ->
                val idCol = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val mimeCol = c.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
                val bucketIdCol = c.getColumnIndex(MediaStore.Images.ImageColumns.BUCKET_ID)
                val bucketNameCol = c.getColumnIndex(MediaStore.Images.ImageColumns.BUCKET_DISPLAY_NAME)
                val widthCol = c.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val heightCol = c.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
                val durationCol = c.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
                val sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val takenCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val modCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val expiresCol = if (trashedOnly && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    c.getColumnIndex(MediaStore.MediaColumns.DATE_EXPIRES)
                } else {
                    -1
                }

                while (c.moveToNext()) {
                    val id = c.getLong(idCol)
                    val keyPrefix = if (isVideo) "vid" else "img"
                    val uri = ContentUris.withAppendedId(collectionUri, id)
                    val modSec = if (modCol >= 0 && !c.isNull(modCol)) c.getLong(modCol) else 0L
                    val takenMs = if (takenCol >= 0 && !c.isNull(takenCol)) c.getLong(takenCol) else 0L
                    val effectiveTakenMs = if (takenMs > 0L) takenMs else (modSec * 1000L)
                    val durationMs = if (isVideo && durationCol >= 0 && !c.isNull(durationCol)) {
                        c.getLong(durationCol).takeIf { it > 0L }
                    } else {
                        null
                    }
                    val expiresSec = if (expiresCol >= 0 && !c.isNull(expiresCol)) c.getLong(expiresCol) else null

                    results.add(
                        LocalMediaItem(
                            mediaStoreKey = "$keyPrefix:$id",
                            mediaStoreId = id,
                            uri = uri,
                            isVideo = isVideo,
                            fileName = if (nameCol >= 0 && !c.isNull(nameCol)) c.getString(nameCol) else "media_$id",
                            mimeType = if (mimeCol >= 0 && !c.isNull(mimeCol)) {
                                c.getString(mimeCol)
                            } else if (isVideo) {
                                "video/mp4"
                            } else {
                                "image/jpeg"
                            },
                            bucketId = if (bucketIdCol >= 0 && !c.isNull(bucketIdCol)) c.getString(bucketIdCol) else "",
                            bucketName = if (bucketNameCol >= 0 && !c.isNull(bucketNameCol)) c.getString(bucketNameCol) else "Device Folder",
                            width = if (widthCol >= 0 && !c.isNull(widthCol)) c.getInt(widthCol) else 0,
                            height = if (heightCol >= 0 && !c.isNull(heightCol)) c.getInt(heightCol) else 0,
                            durationMs = durationMs,
                            sizeBytes = if (sizeCol >= 0 && !c.isNull(sizeCol)) c.getLong(sizeCol) else 0L,
                            dateTakenMs = effectiveTakenMs,
                            dateModifiedSec = modSec,
                            dateExpiresSec = expiresSec
                        )
                    )
                }
            }
        }
        return results
    }

    private fun nowUtcIso(): String {
        val fmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        fmt.timeZone = TimeZone.getTimeZone("UTC")
        return fmt.format(Date())
    }
}
