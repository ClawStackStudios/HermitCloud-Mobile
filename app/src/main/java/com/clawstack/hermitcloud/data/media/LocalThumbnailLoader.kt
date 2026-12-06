package com.clawstack.hermitcloud.data.media

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Bounded 32 MiB in-memory thumbnail loader for local `MediaStore` photos and videos.
 * Uses `ContentResolver.loadThumbnail` on API 29+ and `MediaStore.*.Thumbnails` on API 24-28.
 */
class LocalThumbnailLoader(
    context: Context
) {
    private val appContext = context.applicationContext

    private val bitmapCache = object : LruCache<String, Bitmap>(32 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = maxOf(1, value.allocationByteCount / 1024)
    }

    private val inFlightLocks = ConcurrentHashMap<String, Mutex>()

    fun getCachedBitmap(mediaStoreKey: String): Bitmap? = synchronized(bitmapCache) {
        bitmapCache.get(mediaStoreKey)
    }

    fun clearCache() {
        synchronized(bitmapCache) {
            bitmapCache.evictAll()
        }
    }

    suspend fun loadThumbnail(
        mediaStoreKey: String,
        uri: Uri,
        isVideo: Boolean,
        sizePx: Int = 360
    ): Bitmap? = withContext(Dispatchers.IO) {
        getCachedBitmap(mediaStoreKey)?.let { return@withContext it }

        val lock = inFlightLocks.computeIfAbsent(mediaStoreKey) { Mutex() }
        lock.withLock {
            getCachedBitmap(mediaStoreKey)?.let { return@withContext it }

            val decoded = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    appContext.contentResolver.loadThumbnail(uri, Size(sizePx, sizePx), null)
                } else {
                    loadLegacyThumbnail(uri, isVideo)
                }
            }.getOrNull()

            if (decoded != null) {
                synchronized(bitmapCache) {
                    bitmapCache.put(mediaStoreKey, decoded)
                }
            }
            decoded
        }
    }

    @Suppress("DEPRECATION")
    private fun loadLegacyThumbnail(uri: Uri, isVideo: Boolean): Bitmap? {
        val id = runCatching { ContentUris.parseId(uri) }.getOrNull() ?: return null
        val cr = appContext.contentResolver
        return if (isVideo) {
            MediaStore.Video.Thumbnails.getThumbnail(
                cr,
                id,
                MediaStore.Video.Thumbnails.MINI_KIND,
                null
            )
        } else {
            MediaStore.Images.Thumbnails.getThumbnail(
                cr,
                id,
                MediaStore.Images.Thumbnails.MINI_KIND,
                null
            )
        }
    }
}
