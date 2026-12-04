package com.clawstack.hermitcloud.crypto

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import kotlin.math.ceil
import kotlin.math.max

@Serializable
data class PrivateAssetMeta(
    val thumbHash: String? = null,
    val description: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val make: String? = null,
    val model: String? = null,
    val lens: String? = null,
    val fNumber: Double? = null,
    val exposureTime: String? = null,
    val iso: Int? = null,
    val originalCapturedIso: String? = null
)

data class StreamHeaderInfo(
    val headerBytes: ByteArray,
    val baseNonce: ByteArray,
    val plainChunkSize: Int
)

/**
 * HermitCloud Per-Asset FEK Subkeys, HC-STREAM-v1 (`HC01`) 4 MiB Chunked Stream,
 * Share Key Re-Wrapping, and Owner-Keyed Deduplication HMAC.
 *
 * Byte-for-byte compatible with `HermitCloud/src/lib/crypto/assetCrypto.ts`.
 */
object AssetStreamCrypto {
    const val DEFAULT_PLAIN_CHUNK_BYTES = 4 * 1024 * 1024 // 4 MiB
    const val STREAM_HEADER_BYTES = 20 // 4B "HC01" + 4B uint32BE + 12B baseNonce
    const val GCM_TAG_BYTES = 16

    private val STREAM_MAGIC = byteArrayOf(0x48, 0x43, 0x30, 0x31) // "HC01"
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    enum class SubkeyPurpose(val wireName: String) {
        ORIG("orig"),
        THUMB("thumb"),
        META("meta")
    }

    fun generateAssetFek(): ByteArray = ShellCryptionEngine.randomBytes(32)

    fun wrapAssetFek(fek: ByteArray, shellKey: ByteArray, assetId: String): String {
        if (fek.size != 32) throw ShellCryptionException("FEK must be 32 bytes")
        return ShellCryptionEngine.encryptEnvelope(
            plaintext = ShellCryptionEngine.base64Encode(fek),
            key32 = shellKey,
            aad = "assets_fek:$assetId"
        )
    }

    fun unwrapAssetFek(wrappedFek: String, shellKey: ByteArray, assetId: String): ByteArray {
        val b64 = ShellCryptionEngine.decryptEnvelope(wrappedFek, shellKey, "assets_fek:$assetId")
        val raw = ShellCryptionEngine.base64Decode(b64)
        if (raw.size != 32) throw ShellCryptionException("Unwrapped FEK has invalid byte length")
        return raw
    }

    fun deriveShareKey(shareSecret: String, shareToken: String): ByteArray {
        return ShellCryptionEngine.deriveHkdfKey(shareSecret, shareToken, "hermitcloud-share-v1")
    }

    fun wrapFekForShare(fek: ByteArray, shareKey: ByteArray, shareId: String, assetId: String): String {
        if (fek.size != 32) throw ShellCryptionException("FEK must be 32 bytes")
        return ShellCryptionEngine.encryptEnvelope(
            plaintext = ShellCryptionEngine.base64Encode(fek),
            key32 = shareKey,
            aad = "share_fek:$shareId:$assetId"
        )
    }

    fun unwrapFekFromShare(wrappedFek: String, shareKey: ByteArray, shareId: String, assetId: String): ByteArray {
        val b64 = ShellCryptionEngine.decryptEnvelope(wrappedFek, shareKey, "share_fek:$shareId:$assetId")
        val raw = ShellCryptionEngine.base64Decode(b64)
        if (raw.size != 32) throw ShellCryptionException("Unwrapped share FEK has invalid byte length")
        return raw
    }

    fun deriveAssetSubkey(fek: ByteArray, assetId: String, purpose: SubkeyPurpose): ByteArray {
        if (fek.size != 32) throw ShellCryptionException("FEK must be 32 bytes")
        return ShellCryptionEngine.hkdfSha256(
            ikm = fek,
            salt = assetId.toByteArray(StandardCharsets.UTF_8),
            info = "hc-asset-${purpose.wireName}-v1".toByteArray(StandardCharsets.UTF_8),
            length = 32
        )
    }

    fun encryptPrivateMeta(meta: PrivateAssetMeta, fek: ByteArray, assetId: String): String {
        val metaKey = deriveAssetSubkey(fek, assetId, SubkeyPurpose.META)
        return ShellCryptionEngine.encryptEnvelope(json.encodeToString(meta), metaKey, "assets_meta:$assetId")
    }

    fun decryptPrivateMeta(envelopeJson: String, fek: ByteArray, assetId: String): PrivateAssetMeta {
        val metaKey = deriveAssetSubkey(fek, assetId, SubkeyPurpose.META)
        val plain = ShellCryptionEngine.decryptEnvelope(envelopeJson, metaKey, "assets_meta:$assetId")
        return try {
            json.decodeFromString<PrivateAssetMeta>(plain)
        } catch (e: Exception) {
            throw ShellCryptionException("Decrypted private metadata is malformed", e)
        }
    }

    fun encryptSanitizedShareMeta(
        meta: PrivateAssetMeta,
        shareKey: ByteArray,
        shareId: String,
        assetId: String,
        includeExif: Boolean
    ): String {
        val clean = if (includeExif) meta else PrivateAssetMeta(
            thumbHash = meta.thumbHash,
            description = meta.description
        )
        return ShellCryptionEngine.encryptEnvelope(
            json.encodeToString(clean),
            shareKey,
            "share_meta:$shareId:$assetId"
        )
    }

    fun decryptSanitizedShareMeta(
        envelopeJson: String,
        shareKey: ByteArray,
        shareId: String,
        assetId: String
    ): PrivateAssetMeta {
        val raw = ShellCryptionEngine.decryptEnvelope(envelopeJson, shareKey, "share_meta:$shareId:$assetId")
        return json.decodeFromString(raw)
    }

    fun deriveChunkNonce(baseNonce: ByteArray, chunkIndex: Int): ByteArray {
        if (baseNonce.size < 12) throw ShellCryptionException("Base nonce must be 12 bytes")
        val iv = baseNonce.copyOf(12)
        iv[8] = (iv[8].toInt() xor ((chunkIndex ushr 24) and 0xFF)).toByte()
        iv[9] = (iv[9].toInt() xor ((chunkIndex ushr 16) and 0xFF)).toByte()
        iv[10] = (iv[10].toInt() xor ((chunkIndex ushr 8) and 0xFF)).toByte()
        iv[11] = (iv[11].toInt() xor (chunkIndex and 0xFF)).toByte()
        return iv
    }

    fun createStreamHeader(plainChunkSize: Int = DEFAULT_PLAIN_CHUNK_BYTES): StreamHeaderInfo {
        if (plainChunkSize < 1024 || plainChunkSize > 64 * 1024 * 1024) {
            throw ShellCryptionException("Invalid stream chunk size: $plainChunkSize")
        }
        val baseNonce = ShellCryptionEngine.randomBytes(12)
        val header = ByteBuffer.allocate(STREAM_HEADER_BYTES).order(ByteOrder.BIG_ENDIAN).apply {
            put(STREAM_MAGIC)
            putInt(plainChunkSize)
            put(baseNonce)
        }.array()
        return StreamHeaderInfo(headerBytes = header, baseNonce = baseNonce, plainChunkSize = plainChunkSize)
    }

    fun parseStreamHeader(streamPrefix: ByteArray): StreamHeaderInfo {
        if (streamPrefix.size < STREAM_HEADER_BYTES) {
            throw ShellCryptionException("Stream truncated before HC01 header completed")
        }
        for (i in 0 until 4) {
            if (streamPrefix[i] != STREAM_MAGIC[i]) {
                throw ShellCryptionException("Unrecognized ciphertext stream magic (expected HC01)")
            }
        }
        val buf = ByteBuffer.wrap(streamPrefix, 0, STREAM_HEADER_BYTES).order(ByteOrder.BIG_ENDIAN)
        buf.position(4)
        val plainChunkSize = buf.int
        if (plainChunkSize < 1024 || plainChunkSize > 64 * 1024 * 1024) {
            throw ShellCryptionException("Corrupt stream chunk size in HC01 header")
        }
        val baseNonce = ByteArray(12)
        buf.get(baseNonce)
        return StreamHeaderInfo(
            headerBytes = streamPrefix.copyOfRange(0, STREAM_HEADER_BYTES),
            baseNonce = baseNonce,
            plainChunkSize = plainChunkSize
        )
    }

    fun encryptStreamChunk(
        subkey: ByteArray,
        baseNonce: ByteArray,
        blobId: String,
        chunkIndex: Int,
        isFinal: Boolean,
        plaintext: ByteArray
    ): ByteArray {
        val iv = deriveChunkNonce(baseNonce, chunkIndex)
        val aad = "$blobId:$chunkIndex:${if (isFinal) 1 else 0}".toByteArray(StandardCharsets.UTF_8)
        return ShellCryptionEngine.aesGcmSealBytes(plaintext, subkey, iv, aad)
    }

    fun decryptStreamChunk(
        subkey: ByteArray,
        baseNonce: ByteArray,
        blobId: String,
        chunkIndex: Int,
        isFinal: Boolean,
        ciphertextWithTag: ByteArray
    ): ByteArray {
        val iv = deriveChunkNonce(baseNonce, chunkIndex)
        val aad = "$blobId:$chunkIndex:${if (isFinal) 1 else 0}".toByteArray(StandardCharsets.UTF_8)
        return ShellCryptionEngine.aesGcmOpenBytes(ciphertextWithTag, subkey, iv, aad)
    }

    fun encryptWholeStream(
        plaintext: ByteArray,
        subkey: ByteArray,
        blobId: String,
        plainChunkSize: Int = DEFAULT_PLAIN_CHUNK_BYTES
    ): ByteArray {
        val info = createStreamHeader(plainChunkSize)
        val totalChunks = max(1, ceil(plaintext.size.toDouble() / plainChunkSize).toInt())
        val parts = ArrayList<ByteArray>(totalChunks + 1)
        parts.add(info.headerBytes)
        var totalSize = info.headerBytes.size

        for (i in 0 until totalChunks) {
            val start = i * plainChunkSize
            val end = minOf(start + plainChunkSize, plaintext.size)
            val slice = plaintext.copyOfRange(start, end)
            val enc = encryptStreamChunk(
                subkey = subkey,
                baseNonce = info.baseNonce,
                blobId = blobId,
                chunkIndex = i,
                isFinal = i == totalChunks - 1,
                plaintext = slice
            )
            parts.add(enc)
            totalSize += enc.size
        }

        val out = ByteArray(totalSize)
        var pos = 0
        for (p in parts) {
            System.arraycopy(p, 0, out, pos, p.size)
            pos += p.size
        }
        return out
    }

    fun decryptWholeStream(encryptedStream: ByteArray, subkey: ByteArray, blobId: String): ByteArray {
        val info = parseStreamHeader(encryptedStream)
        val encryptedStride = info.plainChunkSize + GCM_TAG_BYTES
        val bodyLen = encryptedStream.size - STREAM_HEADER_BYTES
        if (bodyLen < GCM_TAG_BYTES) {
            throw ShellCryptionException("Encrypted stream missing authenticated payload")
        }
        val totalChunks = ceil(bodyLen.toDouble() / encryptedStride).toInt()
        val parts = ArrayList<ByteArray>(totalChunks)
        var plainTotal = 0

        for (i in 0 until totalChunks) {
            val start = STREAM_HEADER_BYTES + i * encryptedStride
            val end = minOf(start + encryptedStride, encryptedStream.size)
            val ctSlice = encryptedStream.copyOfRange(start, end)
            val pt = decryptStreamChunk(
                subkey = subkey,
                baseNonce = info.baseNonce,
                blobId = blobId,
                chunkIndex = i,
                isFinal = i == totalChunks - 1,
                ciphertextWithTag = ctSlice
            )
            parts.add(pt)
            plainTotal += pt.size
        }

        val out = ByteArray(plainTotal)
        var pos = 0
        for (p in parts) {
            System.arraycopy(p, 0, out, pos, p.size)
            pos += p.size
        }
        return out
    }

    fun deriveDedupKey(huKey: String, userUuid: String): ByteArray {
        return ShellCryptionEngine.hkdfSha256(
            ikm = huKey.trim().toByteArray(StandardCharsets.UTF_8),
            salt = userUuid.trim().toByteArray(StandardCharsets.UTF_8),
            info = "hermitcloud-dedup-hmac-v1".toByteArray(StandardCharsets.UTF_8),
            length = 32
        )
    }

    fun computeDedupHmacFromChunks(dedupKey: ByteArray, chunks: Sequence<ByteArray>): String {
        val chunkMacs = ArrayList<ByteArray>()
        var totalBytes = 0L
        var index = 0
        for (chunk in chunks) {
            val prefix = ByteBuffer.allocate(4 + chunk.size).order(ByteOrder.BIG_ENDIAN).apply {
                putInt(index)
                put(chunk)
            }.array()
            index += 1
            chunkMacs.add(ShellCryptionEngine.hmacSha256(dedupKey, prefix))
            totalBytes += chunk.size.toLong()
        }
        val summary = ByteBuffer.allocate(chunkMacs.size * 32 + 8).order(ByteOrder.BIG_ENDIAN).apply {
            for (m in chunkMacs) put(m)
            putInt(((totalBytes ushr 32) and 0xFFFFFFFFL).toInt())
            putInt((totalBytes and 0xFFFFFFFFL).toInt())
        }.array()
        return ClawCrypto.bytesToHex(ShellCryptionEngine.hmacSha256(dedupKey, summary))
    }

    fun computeDedupHmacBytes(
        dedupKey: ByteArray,
        bytes: ByteArray,
        chunkSize: Int = DEFAULT_PLAIN_CHUNK_BYTES
    ): String {
        if (bytes.isEmpty()) {
            return computeDedupHmacFromChunks(dedupKey, sequenceOf(ByteArray(0)))
        }
        val seq = sequence {
            var offset = 0
            while (offset < bytes.size) {
                val end = minOf(offset + chunkSize, bytes.size)
                yield(bytes.copyOfRange(offset, end))
                offset = end
            }
        }
        return computeDedupHmacFromChunks(dedupKey, seq)
    }

    /**
     * Computes the exact same chained 4 MiB chunk HMAC-SHA256 in constant ~4 MiB RAM
     * by streaming directly from `inputStream` into `javax.crypto.Mac`, and returns
     * `(dedupHmacHex, actualTotalPlainBytes)`.
     */
    fun computeDedupHmacFromStream(
        dedupKey: ByteArray,
        inputStream: java.io.InputStream,
        chunkSize: Int = DEFAULT_PLAIN_CHUNK_BYTES
    ): Pair<String, Long> {
        val mac = javax.crypto.Mac.getInstance("HmacSHA256")
        val keySpec = javax.crypto.spec.SecretKeySpec(dedupKey, "HmacSHA256")
        mac.init(keySpec)

        val chunkMacs = ArrayList<ByteArray>()
        val buf = ByteArray(chunkSize)
        val idxBuf = ByteBuffer.allocate(4).order(ByteOrder.BIG_ENDIAN)
        var totalBytes = 0L
        var index = 0

        while (true) {
            var readTotal = 0
            while (readTotal < chunkSize) {
                val n = inputStream.read(buf, readTotal, chunkSize - readTotal)
                if (n <= 0) break
                readTotal += n
            }
            if (readTotal <= 0) break
            mac.reset()
            idxBuf.clear()
            idxBuf.putInt(index)
            mac.update(idxBuf.array(), 0, 4)
            mac.update(buf, 0, readTotal)
            chunkMacs.add(mac.doFinal())
            totalBytes += readTotal.toLong()
            index += 1
        }

        if (chunkMacs.isEmpty()) {
            mac.reset()
            idxBuf.clear()
            idxBuf.putInt(0)
            mac.update(idxBuf.array(), 0, 4)
            chunkMacs.add(mac.doFinal())
        }

        val summary = ByteBuffer.allocate(chunkMacs.size * 32 + 8).order(ByteOrder.BIG_ENDIAN).apply {
            for (m in chunkMacs) put(m)
            putInt(((totalBytes ushr 32) and 0xFFFFFFFFL).toInt())
            putInt((totalBytes and 0xFFFFFFFFL).toInt())
        }.array()
        return ClawCrypto.bytesToHex(ShellCryptionEngine.hmacSha256(dedupKey, summary)) to totalBytes
    }
}
