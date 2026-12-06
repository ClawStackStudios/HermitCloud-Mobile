package com.clawstack.hermitcloud.data.repository

import android.content.Context
import android.net.Uri
import com.clawstack.hermitcloud.crypto.AssetStreamCrypto
import com.clawstack.hermitcloud.crypto.ClawCrypto
import com.clawstack.hermitcloud.crypto.EncryptedDeviceVault
import com.clawstack.hermitcloud.data.media.AndroidMediaInspector
import com.clawstack.hermitcloud.data.remote.HermitCloudApiClient
import com.clawstack.hermitcloud.data.remote.models.CompleteUploadRequestDto
import com.clawstack.hermitcloud.data.remote.models.InitUploadRequestDto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.max

data class UploadJobState(
    val id: String,
    val fileName: String,
    val status: String, // "hashing" | "encrypting" | "uploading" | "done" | "duplicate" | "error"
    val progressPct: Int,
    val errorMessage: String? = null
)

sealed interface UploadOutcome {
    data class Uploaded(val dedupHmac: String, val remoteAssetId: String? = null) : UploadOutcome
    data class Duplicate(val dedupHmac: String, val remoteAssetId: String? = null) : UploadOutcome
    data class Failed(val errorMessage: String) : UploadOutcome
}

/**
 * Bounded-memory 4 MiB `HC01` chunked uploader matching `photoIngestionService.ts`.
 * Uses isolated ephemeral key copies and $O(1)$-RAM streaming HMAC calculation.
 */
class MediaUploadManager(
    private val appContext: Context,
    private val deviceVault: EncryptedDeviceVault,
    private val apiClient: HermitCloudApiClient,
    private val vaultRepository: VaultRepository
) {
    private val uploadMutex = Mutex()
    private val _jobs = MutableStateFlow<List<UploadJobState>>(emptyList())
    val jobs: StateFlow<List<UploadJobState>> = _jobs.asStateFlow()

    fun dismissCompletedJobs() {
        _jobs.value = _jobs.value.filter { it.status == "hashing" || it.status == "encrypting" || it.status == "uploading" }
    }

    suspend fun uploadUris(uris: List<Uri>): Pair<Int, Int> = withContext(Dispatchers.IO) {
        if (uris.isEmpty()) return@withContext 0 to 0

        val result = deviceVault.withEphemeralKeys { shellKey, dedupKey ->
            var uploaded = 0
            var duplicates = 0
            for (uri in uris) {
                when (uploadSingleUri(uri = uri, shellKey = shellKey, dedupKey = dedupKey)) {
                    is UploadOutcome.Uploaded -> uploaded += 1
                    is UploadOutcome.Duplicate -> duplicates += 1
                    is UploadOutcome.Failed -> Unit
                }
            }
            uploaded to duplicates
        } ?: throw IllegalStateException("Vault is not configured — Claw In before uploading")

        if (result.first > 0) {
            vaultRepository.syncVault()
        }
        result
    }

    suspend fun uploadSingleUri(
        uri: Uri,
        shellKey: ByteArray,
        dedupKey: ByteArray,
        fallbackModifiedMs: Long = System.currentTimeMillis()
    ): UploadOutcome = uploadMutex.withLock {
        withContext(Dispatchers.IO) {
            val jobId = ClawCrypto.generateUuid()
            updateJob(UploadJobState(jobId, "Inspecting media…", "hashing", 8))

            var activeUploadId: String? = null
            try {
                val (dedupHmac, actualPlainSize) = computeUriDedupHmacAndSize(uri, dedupKey)
                if (actualPlainSize <= 0L) {
                    val msg = "Media stream is empty or unreadable"
                    updateJob(UploadJobState(jobId, "Skipped unreadable file", "error", 100, msg))
                    return@withContext UploadOutcome.Failed(msg)
                }

                val inspected = AndroidMediaInspector.inspectUri(appContext, uri, fallbackModifiedMs)
                updateJob(UploadJobState(jobId, inspected.fileName, "hashing", 18))

                val existing = apiClient.checkDedup(listOf(dedupHmac))
                if (existing.containsKey(dedupHmac)) {
                    updateJob(UploadJobState(jobId, inspected.fileName, "duplicate", 100))
                    return@withContext UploadOutcome.Duplicate(dedupHmac, existing[dedupHmac])
                }

                updateJob(UploadJobState(jobId, inspected.fileName, "encrypting", 30))
                val assetId = ClawCrypto.generateUuid()
                val origBlobId = ClawCrypto.generateUuid()
                val thumbBlobId = ClawCrypto.generateUuid()
                val fek = AssetStreamCrypto.generateAssetFek()

                val wrappedFek = AssetStreamCrypto.wrapAssetFek(fek, shellKey, assetId)
                val privateExif = AssetStreamCrypto.encryptPrivateMeta(inspected.privateMeta, fek, assetId)
                val thumbSubkey = AssetStreamCrypto.deriveAssetSubkey(fek, assetId, AssetStreamCrypto.SubkeyPurpose.THUMB)
                val origSubkey = AssetStreamCrypto.deriveAssetSubkey(fek, assetId, AssetStreamCrypto.SubkeyPurpose.ORIG)
                fek.fill(0)

                val encryptedThumb = try {
                    AssetStreamCrypto.encryptWholeStream(
                        plaintext = inspected.thumbWebpBytes,
                        subkey = thumbSubkey,
                        blobId = thumbBlobId
                    )
                } finally {
                    thumbSubkey.fill(0)
                }

                val chunkSize = AssetStreamCrypto.DEFAULT_PLAIN_CHUNK_BYTES
                val totalChunks = max(1, ceil(actualPlainSize.toDouble() / chunkSize).toInt())

                updateJob(UploadJobState(jobId, inspected.fileName, "uploading", 42))
                val init = apiClient.initUpload(
                    InitUploadRequestDto(
                        assetId = assetId,
                        origBlobId = origBlobId,
                        thumbBlobId = thumbBlobId,
                        expectedPlainSizeBytes = actualPlainSize,
                        expectedChunks = totalChunks
                    )
                )
                activeUploadId = init.uploadId
                apiClient.putUploadThumb(init.uploadId, encryptedThumb)

                val streamHeader = AssetStreamCrypto.createStreamHeader(chunkSize)
                try {
                    val stream = AndroidMediaInspector.openOriginalStream(appContext, uri)
                        ?: throw IllegalStateException("Unable to reopen media stream for encryption")
                    stream.use { input ->
                        val buffer = ByteArray(chunkSize)
                        for (c in 0 until totalChunks) {
                            var readTotal = 0
                            while (readTotal < chunkSize) {
                                val n = input.read(buffer, readTotal, chunkSize - readTotal)
                                if (n <= 0) break
                                readTotal += n
                            }
                            val plainSlice = buffer.copyOfRange(0, readTotal)
                            val encSlice = AssetStreamCrypto.encryptStreamChunk(
                                subkey = origSubkey,
                                baseNonce = streamHeader.baseNonce,
                                blobId = origBlobId,
                                chunkIndex = c,
                                isFinal = c == totalChunks - 1,
                                plaintext = plainSlice
                            )
                            val wireBytes = if (c == 0) {
                                ByteArray(streamHeader.headerBytes.size + encSlice.size).also { combined ->
                                    System.arraycopy(streamHeader.headerBytes, 0, combined, 0, streamHeader.headerBytes.size)
                                    System.arraycopy(encSlice, 0, combined, streamHeader.headerBytes.size, encSlice.size)
                                }
                            } else {
                                encSlice
                            }
                            apiClient.putUploadChunk(init.uploadId, c, wireBytes)
                            val pct = 45 + (((c + 1) * 45) / totalChunks)
                            updateJob(UploadJobState(jobId, inspected.fileName, "uploading", pct))
                        }
                    }
                } finally {
                    origSubkey.fill(0)
                }

                val complete = apiClient.completeUpload(
                    init.uploadId,
                    CompleteUploadRequestDto(
                        dedupHmac = dedupHmac,
                        mediaKind = inspected.mediaKind,
                        width = inspected.width,
                        height = inspected.height,
                        durationMs = inspected.durationMs,
                        sizeBytes = actualPlainSize,
                        capturedAtMs = inspected.capturedAtMs,
                        capturedYear = inspected.capturedYear,
                        capturedMonth = inspected.capturedMonth,
                        capturedDay = inspected.capturedDay,
                        wrappedFek = wrappedFek,
                        privateExif = privateExif,
                        fileName = inspected.fileName,
                        mimeType = inspected.mimeType,
                        cameraLabel = inspected.cameraLabel
                    )
                )
                activeUploadId = null
                complete.asset?.let { vaultRepository.upsertSyncedAsset(it) }
                val resolvedAssetId = complete.asset?.id ?: assetId
                if (complete.duplicate) {
                    updateJob(UploadJobState(jobId, inspected.fileName, "duplicate", 100))
                    UploadOutcome.Duplicate(dedupHmac, resolvedAssetId)
                } else {
                    updateJob(UploadJobState(jobId, inspected.fileName, "done", 100))
                    UploadOutcome.Uploaded(dedupHmac, resolvedAssetId)
                }
            } catch (e: Exception) {
                activeUploadId?.let { apiClient.abortUpload(it) }
                val msg = e.message ?: "Upload failed"
                updateJob(UploadJobState(jobId, "Upload failed", "error", 100, msg))
                UploadOutcome.Failed(msg)
            }
        }
    }

    suspend fun computeUriDedupHmacAndSize(uri: Uri, dedupKey: ByteArray): Pair<String, Long> =
        withContext(Dispatchers.IO) {
            val stream = AndroidMediaInspector.openOriginalStream(appContext, uri)
                ?: return@withContext "" to 0L
            stream.use { input ->
                AssetStreamCrypto.computeDedupHmacFromStream(
                    dedupKey = dedupKey,
                    inputStream = input,
                    chunkSize = AssetStreamCrypto.DEFAULT_PLAIN_CHUNK_BYTES
                )
            }
        }

    private fun updateJob(next: UploadJobState) {
        val current = _jobs.value.toMutableList()
        val idx = current.indexOfFirst { it.id == next.id }
        if (idx >= 0) current[idx] = next else current.add(0, next)
        _jobs.value = current.take(25)
    }
}
