package com.clawstack.hermitcloud.data.local

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.LruCache
import com.clawstack.hermitcloud.crypto.AssetStreamCrypto
import com.clawstack.hermitcloud.crypto.PrivateAssetMeta
import com.clawstack.hermitcloud.crypto.ThumbHashCodec
import com.clawstack.hermitcloud.data.remote.HermitCloudApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Two-tier zero-knowledge thumbnail & private metadata cache:
 * - Tier 1 (Disk): Opaque `HC01` ciphertext files in `cacheDir/encrypted_thumbs/{thumbBlobId}.enc`.
 * - Tier 2 (RAM): Bounded 32 MiB `LruCache<String, Bitmap>` + `PrivateAssetMeta` map,
 *   100% purged whenever `VaultLockManager.lockVaultNow()` retracts the shell.
 */
class ThumbnailCacheManager(
    context: Context,
    private val apiClient: HermitCloudApiClient
) {
    private val encryptedDiskDir = File(context.cacheDir, "encrypted_thumbs").apply { mkdirs() }

    private val bitmapCache = object : LruCache<String, Bitmap>(32 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = maxOf(1, value.AllocationByteCountKb())
    }

    private val metaCache = ConcurrentHashMap<String, PrivateAssetMeta>()
    private val inFlightLocks = ConcurrentHashMap<String, Mutex>()

    private fun Bitmap.AllocationByteCountKb(): Int = allocationByteCount / 1024

    fun getCachedBitmap(assetId: String): Bitmap? = synchronized(bitmapCache) {
        bitmapCache.get(assetId)
    }

    fun getCachedPrivateMeta(assetId: String): PrivateAssetMeta? = metaCache[assetId]

    fun decryptAndCacheMeta(
        assetId: String,
        wrappedFek: String?,
        privateExif: String?,
        shellKey: ByteArray
    ): PrivateAssetMeta? {
        metaCache[assetId]?.let { return it }
        if (wrappedFek.isNullOrBlank() || privateExif.isNullOrBlank()) return null
        return runCatching {
            val fek = AssetStreamCrypto.unwrapAssetFek(wrappedFek, shellKey, assetId)
            val meta = AssetStreamCrypto.decryptPrivateMeta(privateExif, fek, assetId)
            fek.fill(0)
            metaCache[assetId] = meta
            meta
        }.getOrNull()
    }

    fun decodePlaceholderBitmap(
        assetId: String,
        wrappedFek: String?,
        privateExif: String?,
        shellKey: ByteArray
    ): Bitmap? {
        val meta = decryptAndCacheMeta(assetId, wrappedFek, privateExif, shellKey) ?: return null
        return ThumbHashCodec.decodeToSmoothBitmap(meta.thumbHash, targetSize = 24)
    }

    suspend fun loadDecryptedThumbnail(
        assetId: String,
        thumbBlobId: String?,
        wrappedFek: String?,
        shellKey: ByteArray
    ): Bitmap? = withContext(Dispatchers.IO) {
        getCachedBitmap(assetId)?.let { return@withContext it }
        if (thumbBlobId.isNullOrBlank() || wrappedFek.isNullOrBlank()) return@withContext null

        val lock = inFlightLocks.getOrPut(assetId) { Mutex() }
        lock.withLock {
            getCachedBitmap(assetId)?.let { return@withLock it }

            runCatching {
                val diskFile = File(encryptedDiskDir, "$thumbBlobId.enc")
                val cipherBytes = if (diskFile.exists() && diskFile.length() > 20) {
                    diskFile.readBytes()
                } else {
                    val fetched = apiClient.downloadEncryptedThumb(assetId)
                    diskFile.writeBytes(fetched)
                    fetched
                }

                val fek = AssetStreamCrypto.unwrapAssetFek(wrappedFek, shellKey, assetId)
                val thumbSubkey = AssetStreamCrypto.deriveAssetSubkey(
                    fek = fek,
                    assetId = assetId,
                    purpose = AssetStreamCrypto.SubkeyPurpose.THUMB
                )
                fek.fill(0)

                val plainWebp = AssetStreamCrypto.decryptWholeStream(cipherBytes, thumbSubkey, thumbBlobId)
                thumbSubkey.fill(0)

                val decoded = BitmapFactory.decodeByteArray(plainWebp, 0, plainWebp.size)
                plainWebp.fill(0)

                if (decoded != null) {
                    synchronized(bitmapCache) {
                        bitmapCache.put(assetId, decoded)
                    }
                }
                decoded
            }.getOrNull()
        }.also {
            inFlightLocks.remove(assetId)
        }
    }

    fun purgeVolatileMemory() {
        synchronized(bitmapCache) {
            bitmapCache.evictAll()
        }
        metaCache.clear()
    }

    fun wipeDiskAndMemory() {
        purgeVolatileMemory()
        encryptedDiskDir.listFiles()?.forEach { runCatching { it.delete() } }
    }
}
