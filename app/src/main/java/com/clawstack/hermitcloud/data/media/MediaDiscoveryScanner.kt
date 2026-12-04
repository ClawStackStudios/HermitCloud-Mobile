package com.clawstack.hermitcloud.data.media

import android.content.ContentUris
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.MediaStore

data class DiscoveredMediaItem(
    val mediaStoreKey: String,
    val uri: Uri,
    val bucketId: String,
    val bucketName: String,
    val dateModifiedSec: Long,
    val fallbackCapturedMs: Long
)

data class DeviceMediaBucket(
    val bucketId: String,
    val bucketName: String,
    val itemCount: Int
)

/**
 * Paginated MediaStore scanner covering BOTH Images and Videos, filtering out
 * `IS_PENDING` / `IS_TRASHED` captures and respecting user-selected device folders.
 */
object MediaDiscoveryScanner {

    fun discoverMedia(
        context: Context,
        includeVideos: Boolean,
        allowAllFolders: Boolean,
        allowedBucketIds: Set<String>,
        maxResults: Int = 500
    ): List<DiscoveredMediaItem> {
        if (!allowAllFolders && allowedBucketIds.isEmpty()) {
            return emptyList()
        }
        val results = ArrayList<DiscoveredMediaItem>()
        val settleCutoffSec = (System.currentTimeMillis() / 1000L) - 5L

        queryCollection(
            context = context,
            collectionUri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            keyPrefix = "img",
            settleCutoffSec = settleCutoffSec,
            allowAllFolders = allowAllFolders,
            allowedBucketIds = allowedBucketIds,
            limit = maxResults,
            out = results
        )

        if (includeVideos && results.size < maxResults) {
            queryCollection(
                context = context,
                collectionUri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                keyPrefix = "vid",
                settleCutoffSec = settleCutoffSec,
                allowAllFolders = allowAllFolders,
                allowedBucketIds = allowedBucketIds,
                limit = maxResults - results.size,
                out = results
            )
        }

        results.sortByDescending { it.dateModifiedSec }
        return results.take(maxResults)
    }

    fun listDeviceBuckets(context: Context): List<DeviceMediaBucket> {
        val counts = LinkedHashMap<String, Pair<String, Int>>()
        val uris = listOf(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            MediaStore.Video.Media.EXTERNAL_CONTENT_URI
        )
        val projection = arrayOf(
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME
        )
        for (collection in uris) {
            runCatching {
                context.contentResolver.query(collection, projection, null, null, null)?.use { cursor ->
                    val bIdCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                    val bNameCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                    while (cursor.moveToNext()) {
                        val bId = if (bIdCol >= 0 && !cursor.isNull(bIdCol)) cursor.getString(bIdCol) else continue
                        val bName = if (bNameCol >= 0 && !cursor.isNull(bNameCol)) cursor.getString(bNameCol) else "Device Folder"
                        val prev = counts[bId]
                        counts[bId] = (prev?.first ?: bName) to ((prev?.second ?: 0) + 1)
                    }
                }
            }
        }
        return counts.entries
            .map { (id, pair) -> DeviceMediaBucket(id, pair.first, pair.second) }
            .sortedByDescending { it.itemCount }
    }

    private fun queryCollection(
        context: Context,
        collectionUri: Uri,
        keyPrefix: String,
        settleCutoffSec: Long,
        allowAllFolders: Boolean,
        allowedBucketIds: Set<String>,
        limit: Int,
        out: MutableList<DiscoveredMediaItem>
    ) {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATE_TAKEN,
            MediaStore.MediaColumns.BUCKET_ID,
            MediaStore.MediaColumns.BUCKET_DISPLAY_NAME
        )

        val selectionParts = ArrayList<String>()
        val selectionArgs = ArrayList<String>()
        selectionParts.add("${MediaStore.MediaColumns.DATE_MODIFIED} <= ?")
        selectionArgs.add(settleCutoffSec.toString())

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            selectionParts.add("${MediaStore.MediaColumns.IS_PENDING} = 0")
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            selectionParts.add("${MediaStore.MediaColumns.IS_TRASHED} = 0")
        }

        val selection = selectionParts.joinToString(" AND ")
        runCatching {
            context.contentResolver.query(
                collectionUri,
                projection,
                selection,
                selectionArgs.toTypedArray(),
                "${MediaStore.MediaColumns.DATE_MODIFIED} DESC"
            )?.use { cursor ->
                val idCol = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val modCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED)
                val takenCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
                val bIdCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_ID)
                val bNameCol = cursor.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)

                var collected = 0
                while (cursor.moveToNext() && collected < limit) {
                    val bucketId = if (bIdCol >= 0 && !cursor.isNull(bIdCol)) cursor.getString(bIdCol) else ""
                    val bucketName = if (bNameCol >= 0 && !cursor.isNull(bNameCol)) cursor.getString(bNameCol) else ""
                    if (!allowAllFolders && !allowedBucketIds.contains(bucketId)) {
                        continue
                    }
                    val id = cursor.getLong(idCol)
                    val modSec = if (modCol >= 0 && !cursor.isNull(modCol)) cursor.getLong(modCol) else 0L
                    val takenMs = if (takenCol >= 0 && !cursor.isNull(takenCol)) cursor.getLong(takenCol) else 0L
                    val fallbackMs = if (takenMs > 0L) takenMs else (modSec * 1000L).coerceAtLeast(System.currentTimeMillis())

                    out.add(
                        DiscoveredMediaItem(
                            mediaStoreKey = "$keyPrefix:$id",
                            uri = ContentUris.withAppendedId(collectionUri, id),
                            bucketId = bucketId,
                            bucketName = bucketName,
                            dateModifiedSec = modSec,
                            fallbackCapturedMs = fallbackMs
                        )
                    )
                    collected += 1
                }
            }
        }
    }
}
