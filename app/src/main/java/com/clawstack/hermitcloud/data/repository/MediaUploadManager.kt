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

/**
 *Bounded-memory 4 MiB `HC01` chunked uploader matching `photoIngestionService.ts`.
 */
class MediaUploadManager(
    private val appContext: Context,
    private val deviceVault: EncryptedDeviceVault,
    private val apiClient: HermitCloudApiClient,
    private val vaultRepository: VaultRepository
) {
    private val _jobs = MutableStateFlow<List<UploadJobState>>(emptyList())
    val jobs: StateFlow<List<UploadJobState>> = _jobs.asStateFlow()

    fun dismissCompletedJobs() {
        _jobs.value = _jobs.value.filter { it.status == "hashing" || it.status == "encrypting" || it.status == "uploading" }
    }

    suspend fun uploadUris(uris: List<Uri>): Pair<Int, Int> = withContext(Dispatchers.IO) {
        val shellKey = deviceVault.getUnlockedShellKey()
            ?: throw IllegalStateException("Vault is retracted — unlock before uploading")
        val dedupKey = deviceVault.getUnlockedDedupKey()
            ?: throw IllegalStateException("Missing deduplication key")

        var uploaded = 0
        var duplicates = 0

        for (uri in uris) {
            val jobId = ClawCrypto.generateUuid()
            updateJob(UploadJobState(jobId, "Inspecting media…", "hashing", 8))

            try {
                val inspected = AndroidMediaInspector.inspectUri(appContext, uri)
                updateJob(UploadJobState(jobId, inspected.fileName, "hashing", 18))

                val dedupHmac = computeUriDedupHmac(uri, dedupKey)
                val existing = apiClient.checkDedup(listOf(dedupHmac))
                if (existing.containsKey(dedupHmac)) {
                    duplicates += 1
                    updateJob(UploadJobState(jobId, inspected.fileName, "duplicate", 100))
                    continue
                }

                updateJob(UploadJobState(jobId, inspected.fileName, "encrypting", 32))
                val assetId = ClawCrypto.generateUuid()
                val origBlobId = ClawCrypto.generateUuid()
                val thumbBlobId = ClawCrypto.generateUuid()
                val fek = AssetStreamCrypto.generateAssetFek()

                val wrappedFek = AssetStreamCrypto.wrapAssetFek(fek, shellKey, assetId)
                val privateExif = AssetStreamCrypto.encryptPrivateMeta(inspected.privateMeta, fek, assetId)
                val thumbSubkey = AssetStreamCrypto.deriveAssetSubkey(fek, assetId, AssetStreamCrypto.SubkeyPurpose.THUMB)
                val origSubkey = AssetStreamCrypto.deriveAssetSubkey(fek, assetId, AssetStreamCrypto.SubkeyPurpose.ORIG)
                fek.fill(0)

                val encryptedThumb = AssetStreamCrypto.encryptWholeStream(
                    plaintext = inspected.thumbWebpBytes,
                    subkey = thumbSubkey,
                    blobId = thumbBlobId
                )
                thumbSubkey.fill(0)

                val chunkSize = AssetStreamCrypto.DEFAULT_PLAIN_CHUNK_BYTES
                val totalChunks = max(1, ceil(inspected.sizeBytes.toDouble() / chunkSize).toInt())

                updateJob(UploadJobState(jobId, inspected.fileName, "uploading", 42))
                val init = apiClient.initUpload(
                    InitUploadRequestDto(
                        assetId = assetId,
                        origBlobId = origBlobId,
                        thumbBlobId = thumbBlobId,
                        expectedPlainSizeBytes = inspected.sizeBytes,
                        expectedChunks = totalChunks
                    )
                )
                apiClient.putUploadThumb(init.uploadId, encryptedThumb)

                val streamHeader = AssetStreamCrypto.createStreamHeader(chunkSize)
                appContext.contentResolver.openInputStream(uri)?.use { stream ->
                    val buffer = ByteArray(chunkSize)
                    for (c in 0 until totalChunks) {
                        var readTotal = 0
                        while (readTotal < chunkSize) {
                            val n = stream.read(buffer, readTotal, chunkSize - readTotal)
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
                origSubkey.fill(0)

                apiClient.completeUpload(
                    init.uploadId,
                    CompleteUploadRequestDto(
                        dedupHmac = dedupHmac,
                        mediaKind = inspected.mediaKind,
                        width = inspected.width,
                        height = inspected.height,
                        durationMs = inspected.durationMs,
                        sizeBytes = inspected.sizeBytes,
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
                uploaded += 1
                updateJob(UploadJobState(jobId, inspected.fileName, "done", 100))
            } catch (e: Exception) {
                updateJob(UploadJobState(jobId, "Upload failed", "error", 100, e.message))
            }
        }

        if (uploaded > 0) {
            vaultRepository.syncVault()
        }
        uploaded to duplicates
    }

    suspend fun computeUriDedupHmac(uri: Uri, dedupKey: ByteArray): String = withContext(Dispatchers.IO) {
        val chunkSize = AssetStreamCrypto.DEFAULT_PLAIN_CHUNK_BYTES
        val chunks = ArrayList<ByteArray>()
        appContext.contentResolver.openInputStream(uri)?.use { stream ->
            val buf = ByteArray(chunkSize)
            while (true) {
                var readTotal = 0
                while (readTotal < chunkSize) {
                    val n = stream.read(buf, readTotal, chunkSize - readTotal)
                    if (n <= 0) break
                    readTotal += n
                }
                if (readTotal <= 0) break
                chunks.add(buf.copyOfRange(0, readTotal))
            }
        }
        if (chunks.isEmpty()) chunks.add(ByteArray(0))
        AssetStreamCrypto.computeDedupHmacFromChunks(dedupKey, chunks.asSequence())
    }

    private fun updateJob(next: UploadJobState) {
        val current = _jobs.value.toMutableList()
        val idx = current.indexOfFirst { it.id == next.id }
        if (idx >= 0) current[idx] = next else current.add(0, next)
        _jobs.value = current.take(25)
    }
}
