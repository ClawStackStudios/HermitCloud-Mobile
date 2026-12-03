package com.clawstack.hermitcloud.data.media

import android.media.MediaDataSource
import com.clawstack.hermitcloud.crypto.AssetStreamCrypto
import com.clawstack.hermitcloud.crypto.StreamHeaderInfo
import com.clawstack.hermitcloud.data.remote.HermitCloudApiClient
import kotlinx.coroutines.runBlocking
import kotlin.math.ceil

/**
 * Zero-disk-plaintext random-access `MediaDataSource` for Android `MediaPlayer`.
 *
 * Translates arbitrary plaintext byte-offset reads (`readAt`) into HTTP 206 Range
 * requests aligned to `4 MiB + 16 B` `HC01` AES-GCM chunks, keeping only the active
 * chunk decrypted in RAM and zeroizing it on eviction or `close()`.
 */
class HcChunkedMediaDataSource(
    private val apiClient: HermitCloudApiClient,
    private val assetId: String,
    private val origBlobId: String,
    private val origSubkey: ByteArray,
    private val plainSizeBytes: Long
) : MediaDataSource() {

    @Volatile
    private var headerInfo: StreamHeaderInfo? = null

    @Volatile
    private var cachedChunkIndex: Int = -1

    @Volatile
    private var cachedPlainChunk: ByteArray? = null

    private val lock = Any()

    private fun ensureHeader(): StreamHeaderInfo {
        headerInfo?.let { return it }
        synchronized(lock) {
            headerInfo?.let { return it }
            val headerBytes = runBlocking {
                apiClient.downloadEncryptedOriginalRange(
                    assetId = assetId,
                    startByte = 0L,
                    endByteInclusive = (AssetStreamCrypto.STREAM_HEADER_BYTES - 1).toLong()
                )
            }
            val parsed = AssetStreamCrypto.parseStreamHeader(headerBytes)
            headerInfo = parsed
            return parsed
        }
    }

    private fun loadChunk(chunkIdx: Int, info: StreamHeaderInfo): ByteArray {
        synchronized(lock) {
            if (cachedChunkIndex == chunkIdx && cachedPlainChunk != null) {
                return cachedPlainChunk!!
            }
            cachedPlainChunk?.fill(0)
            cachedPlainChunk = null

            val totalChunks = maxOf(1, ceil(plainSizeBytes.toDouble() / info.plainChunkSize).toInt())
            val isFinal = chunkIdx == totalChunks - 1
            val expectedPlainLen = if (isFinal) {
                (plainSizeBytes - chunkIdx.toLong() * info.plainChunkSize).toInt().coerceAtLeast(0)
            } else {
                info.plainChunkSize
            }
            val encryptedChunkLen = expectedPlainLen + AssetStreamCrypto.GCM_TAG_BYTES
            val encStart = AssetStreamCrypto.STREAM_HEADER_BYTES.toLong() +
                chunkIdx.toLong() * (info.plainChunkSize + AssetStreamCrypto.GCM_TAG_BYTES).toLong()
            val encEnd = encStart + encryptedChunkLen - 1L

            val cipherSlice = runBlocking {
                apiClient.downloadEncryptedOriginalRange(assetId, encStart, encEnd)
            }
            val decrypted = AssetStreamCrypto.decryptStreamChunk(
                subkey = origSubkey,
                baseNonce = info.baseNonce,
                blobId = origBlobId,
                chunkIndex = chunkIdx,
                isFinal = isFinal,
                ciphertextWithTag = cipherSlice
            )
            cachedChunkIndex = chunkIdx
            cachedPlainChunk = decrypted
            return decrypted
        }
    }

    override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
        if (position < 0L || position >= plainSizeBytes) return -1
        if (size <= 0) return 0
        return try {
            val info = ensureHeader()
            val chunkIdx = (position / info.plainChunkSize).toInt()
            val offsetInChunk = (position % info.plainChunkSize).toInt()
            val chunkBytes = loadChunk(chunkIdx, info)
            val available = chunkBytes.size - offsetInChunk
            if (available <= 0) return -1
            val toCopy = minOf(size, available)
            System.arraycopy(chunkBytes, offsetInChunk, buffer, offset, toCopy)
            toCopy
        } catch (_: Exception) {
            -1
        }
    }

    override fun getSize(): Long = plainSizeBytes

    override fun close() {
        synchronized(lock) {
            cachedPlainChunk?.fill(0)
            cachedPlainChunk = null
            cachedChunkIndex = -1
            origSubkey.fill(0)
        }
    }
}
