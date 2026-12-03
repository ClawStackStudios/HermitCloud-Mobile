package com.clawstack.hermitcloud.data.remote

import com.clawstack.hermitcloud.crypto.EncryptedDeviceVault
import com.clawstack.hermitcloud.data.remote.models.*
import io.ktor.client.HttpClient
import io.ktor.client.request.*
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.client.statement.readBytes
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess

class ApiException(
    val statusCode: Int,
    val code: String,
    override val message: String
) : Exception(message)

/**
 * Typed HTTP client targeting the HermitCloud Carapace API (`/api/` endpoints).
 */
class HermitCloudApiClient(
    private val deviceVault: EncryptedDeviceVault,
    private val allowSelfSignedProvider: () -> Boolean,
    private val onUnauthorized: () -> Unit
) {
    @Volatile
    private var cachedKey: Pair<String, Boolean>? = null

    @Volatile
    private var cachedClient: HttpClient? = null

    private fun clientFor(overrideBaseUrl: String? = null): HttpClient {
        val url = (overrideBaseUrl ?: deviceVault.getServerUrl() ?: "").trim().trimEnd('/')
        if (url.isBlank()) throw ApiException(0, "NO_SERVER_URL", "Server URL is not configured")
        val allowSelfSigned = allowSelfSignedProvider()
        val key = url to allowSelfSigned
        val current = cachedClient
        if (current != null && cachedKey == key) return current

        synchronized(this) {
            if (cachedClient != null && cachedKey == key) return cachedClient!!
            cachedClient?.close()
            val fresh = KtorClientProvider.createClient(
                baseUrl = url,
                allowSelfSigned = allowSelfSigned,
                onUnauthorized = if (overrideBaseUrl == null) onUnauthorized else null
            )
            cachedKey = key
            cachedClient = fresh
            return fresh
        }
    }

    private fun HttpRequestBuilder.attachBearer() {
        val token = deviceVault.getSessionToken()
            ?: throw ApiException(401, "NO_SESSION", "Vault session is not authenticated")
        header(HttpHeaders.Authorization, "Bearer $token")
    }

    private suspend inline fun <reified T> unwrapEnvelope(response: HttpResponse): T {
        val raw = response.bodyAsText()
        val env = try {
            KtorClientProvider.jsonConfig.decodeFromString<ApiEnvelope<T>>(raw)
        } catch (e: Exception) {
            throw ApiException(
                response.status.value,
                "MALFORMED_RESPONSE",
                "Unexpected response (${response.status.value}): ${raw.take(120)}"
            )
        }
        if (!response.status.isSuccess() || !env.success || env.data == null) {
            throw ApiException(
                statusCode = response.status.value,
                code = env.error ?: "API_ERROR",
                message = env.message ?: "Request failed (${response.status.value})"
            )
        }
        return env.data
    }

    suspend fun getHealth(baseUrlOverride: String? = null): HealthDto {
        val res = clientFor(baseUrlOverride).get("api/health")
        return unwrapEnvelope(res)
    }

    suspend fun getSignupStatus(baseUrlOverride: String? = null, inviteToken: String? = null): SignupStatusDto {
        val res = clientFor(baseUrlOverride).get("api/public/signup-status") {
            if (!inviteToken.isNullOrBlank()) parameter("invite", inviteToken.trim())
        }
        return unwrapEnvelope(res)
    }

    suspend fun registerOwner(baseUrl: String, payload: RegisterRequestDto): RegisterResponseDto {
        val res = clientFor(baseUrl).post("api/auth/register") {
            contentType(ContentType.Application.Json)
            setBody(payload)
        }
        return unwrapEnvelope(res)
    }

    suspend fun exchangeToken(baseUrl: String, keyHash: String): TokenExchangeResponseDto {
        val res = clientFor(baseUrl).post("api/auth/token") {
            contentType(ContentType.Application.Json)
            setBody(TokenExchangeRequestDto(keyHash = keyHash))
        }
        return unwrapEnvelope(res)
    }

    suspend fun getMe(): MeResponseDto {
        val res = clientFor().get("api/auth/me") { attachBearer() }
        return unwrapEnvelope(res)
    }

    suspend fun updateProfile(displayName: String?, avatarData: String? = null): ProfileUpdateResponseDto {
        val res = clientFor().patch("api/auth/profile") {
            attachBearer()
            contentType(ContentType.Application.Json)
            setBody(ProfileUpdateRequestDto(displayName = displayName, avatarData = avatarData))
        }
        return unwrapEnvelope(res)
    }

    suspend fun logout() {
        runCatching {
            clientFor().post("api/auth/logout") { attachBearer() }
        }
    }

    suspend fun getTimelineHierarchy(): TimelineHierarchyDto {
        val res = clientFor().get("api/timeline/hierarchy") { attachBearer() }
        return unwrapEnvelope(res)
    }

    suspend fun getMemories(): MemoriesResponseDto {
        val res = clientFor().get("api/timeline/memories") { attachBearer() }
        return unwrapEnvelope(res)
    }

    suspend fun getFacets(): FacetsResponseDto {
        val res = clientFor().get("api/timeline/facets") { attachBearer() }
        return unwrapEnvelope(res)
    }

    suspend fun listAssets(
        view: String = "library",
        year: Int? = null,
        month: Int? = null,
        day: Int? = null,
        albumId: String? = null,
        camera: String? = null,
        tag: String? = null,
        query: String? = null,
        limit: Int = 500
    ): List<AssetDto> {
        val res = clientFor().get("api/assets") {
            attachBearer()
            parameter("view", view)
            parameter("limit", limit)
            if (year != null) parameter("year", year)
            if (month != null) parameter("month", month)
            if (day != null) parameter("day", day)
            if (!albumId.isNullOrBlank()) parameter("albumId", albumId)
            if (!camera.isNullOrBlank()) parameter("camera", camera)
            if (!tag.isNullOrBlank()) parameter("tag", tag)
            if (!query.isNullOrBlank()) parameter("q", query)
        }
        return unwrapEnvelope<AssetsListDto>(res).assets
    }

    suspend fun batchAssets(ids: List<String>, action: String, tag: String? = null) {
        val res = clientFor().post("api/assets/batch") {
            attachBearer()
            contentType(ContentType.Application.Json)
            setBody(BatchAssetsRequestDto(ids = ids, action = action, tag = tag))
        }
        unwrapEnvelope<Map<String, Int>>(res)
    }

    suspend fun deleteAsset(assetId: String, permanent: Boolean = false) {
        val res = clientFor().delete("api/assets/$assetId") {
            attachBearer()
            if (permanent) parameter("permanent", "true")
        }
        unwrapEnvelope<Map<String, Boolean>>(res)
    }

    suspend fun emptyTrash(): Int {
        val res = clientFor().delete("api/assets/trash/empty") { attachBearer() }
        return unwrapEnvelope<Map<String, Int>>(res)["purgedCount"] ?: 0
    }

    suspend fun downloadEncryptedThumb(assetId: String): ByteArray {
        val res = clientFor().get("api/assets/$assetId/thumb") { attachBearer() }
        if (!res.status.isSuccess()) {
            throw ApiException(res.status.value, "THUMB_FETCH_FAILED", "Thumbnail download failed (${res.status.value})")
        }
        return res.readBytes()
    }

    suspend fun downloadEncryptedOriginalRange(
        assetId: String,
        startByte: Long? = null,
        endByteInclusive: Long? = null
    ): ByteArray {
        val res = clientFor().get("api/assets/$assetId/original") {
            attachBearer()
            if (startByte != null && endByteInclusive != null) {
                header(HttpHeaders.Range, "bytes=$startByte-$endByteInclusive")
            } else if (startByte != null) {
                header(HttpHeaders.Range, "bytes=$startByte-")
            }
        }
        if (!res.status.isSuccess()) {
            throw ApiException(res.status.value, "ORIG_FETCH_FAILED", "Original stream fetch failed (${res.status.value})")
        }
        return res.readBytes()
    }

    suspend fun checkDedup(hmacs: List<String>): Map<String, String> {
        val res = clientFor().post("api/uploads/check-dedup") {
            attachBearer()
            contentType(ContentType.Application.Json)
            setBody(DedupCheckRequestDto(hmacs = hmacs))
        }
        return unwrapEnvelope<DedupCheckResponseDto>(res).existing
    }

    suspend fun initUpload(payload: InitUploadRequestDto): InitUploadResponseDto {
        val res = clientFor().post("api/uploads/init") {
            attachBearer()
            contentType(ContentType.Application.Json)
            setBody(payload)
        }
        return unwrapEnvelope(res)
    }

    suspend fun putUploadThumb(uploadId: String, encryptedBytes: ByteArray) {
        val res = clientFor().put("api/uploads/$uploadId/thumb") {
            attachBearer()
            contentType(ContentType.Application.OctetStream)
            setBody(encryptedBytes)
        }
        unwrapEnvelope<Map<String, Boolean>>(res)
    }

    suspend fun putUploadChunk(uploadId: String, chunkIndex: Int, wireBytes: ByteArray) {
        val res = clientFor().put("api/uploads/$uploadId/chunk/$chunkIndex") {
            attachBearer()
            contentType(ContentType.Application.OctetStream)
            setBody(wireBytes)
        }
        unwrapEnvelope<Map<String, Int>>(res)
    }

    suspend fun completeUpload(uploadId: String, payload: CompleteUploadRequestDto): CompleteUploadResponseDto {
        val res = clientFor().post("api/uploads/$uploadId/complete") {
            attachBearer()
            contentType(ContentType.Application.Json)
            setBody(payload)
        }
        return unwrapEnvelope(res)
    }

    suspend fun listAlbums(): List<AlbumDto> {
        val res = clientFor().get("api/albums") { attachBearer() }
        return unwrapEnvelope<AlbumsListDto>(res).albums
    }

    suspend fun getAlbum(albumId: String): AlbumDetailDto {
        val res = clientFor().get("api/albums/$albumId") { attachBearer() }
        return unwrapEnvelope(res)
    }

    suspend fun createAlbum(title: String, description: String = "", assetIds: List<String> = emptyList()): AlbumDto {
        val res = clientFor().post("api/albums") {
            attachBearer()
            contentType(ContentType.Application.Json)
            setBody(CreateAlbumRequestDto(title = title, description = description, assetIds = assetIds))
        }
        return unwrapEnvelope<AlbumWrapperDto>(res).album
    }

    suspend fun addAssetsToAlbum(albumId: String, assetIds: List<String>) {
        val res = clientFor().post("api/albums/$albumId/assets") {
            attachBearer()
            contentType(ContentType.Application.Json)
            setBody(AlbumAssetsMutationDto(assetIds = assetIds))
        }
        unwrapEnvelope<Map<String, Int>>(res)
    }

    suspend fun deleteAlbum(albumId: String) {
        val res = clientFor().delete("api/albums/$albumId") { attachBearer() }
        unwrapEnvelope<Map<String, Boolean>>(res)
    }

    suspend fun reserveShareToken(): ReserveShareResponseDto {
        val res = clientFor().post("api/shares/reserve-token") { attachBearer() }
        return unwrapEnvelope(res)
    }

    suspend fun createShare(payload: CreateShareRequestDto): CreateShareResponseDto {
        val res = clientFor().post("api/shares") {
            attachBearer()
            contentType(ContentType.Application.Json)
            setBody(payload)
        }
        return unwrapEnvelope(res)
    }

    suspend fun listShares(): List<ShareRecordDto> {
        val res = clientFor().get("api/shares") { attachBearer() }
        return unwrapEnvelope<SharesListDto>(res).shares
    }

    suspend fun revokeShare(shareId: String) {
        val res = clientFor().delete("api/shares/$shareId") { attachBearer() }
        unwrapEnvelope<Map<String, Boolean>>(res)
    }

    suspend fun listLobsterKeys(): List<LobsterKeyDto> {
        val res = clientFor().get("api/agent-keys") { attachBearer() }
        return unwrapEnvelope(res)
    }

    suspend fun mintLobsterKey(payload: MintLobsterKeyRequestDto): LobsterKeyDto {
        val res = clientFor().post("api/agent-keys") {
            attachBearer()
            contentType(ContentType.Application.Json)
            setBody(payload)
        }
        return unwrapEnvelope(res)
    }

    suspend fun revokeLobsterKey(id: String) {
        val res = clientFor().patch("api/agent-keys/$id/revoke") { attachBearer() }
        unwrapEnvelope<Map<String, Boolean>>(res)
    }

    suspend fun deleteLobsterKey(id: String) {
        val res = clientFor().delete("api/agent-keys/$id") { attachBearer() }
        unwrapEnvelope<Map<String, Boolean>>(res)
    }
}
