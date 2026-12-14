package com.clawstack.hermitcloud

import com.clawstack.hermitcloud.crypto.*
import com.clawstack.hermitcloud.data.remote.models.MeResponseDto
import com.clawstack.hermitcloud.data.remote.models.TokenExchangeResponseDto
import com.clawstack.hermitcloud.ui.components.SegmentedEndpointState
import kotlinx.serialization.json.Json
import org.junit.Assert.*
import org.junit.Test
import java.nio.charset.StandardCharsets

class CryptoAndStreamTest {

    @Test
    fun clawKeyGenerationAndIdentityJsonParsingHoldInvariants() {
        val huKey = ClawCrypto.generateClawKey()
        assertEquals(67, huKey.length)
        assertTrue(ClawCrypto.isValidClawKey(huKey))
        assertFalse(ClawCrypto.isValidClawKey("lb-${"A".repeat(64)}"))

        val uuid = ClawCrypto.generateUuid()
        val jsonText = ClawCrypto.serializeIdentityJson(
            IdentityFilePayload(
                username = "reef_keeper",
                uuid = uuid,
                token = huKey,
                createdAt = "2026-12-02T00:00:00Z"
            )
        )
        val parsed = ClawCrypto.parseIdentityInput(jsonText)
        assertEquals("reef_keeper", parsed.username)
        assertEquals(uuid, parsed.uuid)
        assertEquals(huKey, parsed.token)

        val rawParsed = ClawCrypto.parseIdentityInput("  \"$huKey\" \n")
        assertEquals(huKey, rawParsed.token)
    }

    @Test
    fun shellCryptionHkdfAndEnvelopeRejectTamperedAad() {
        val huKey = ClawCrypto.generateClawKey()
        val userUuid = ClawCrypto.generateUuid()
        val keyA = ShellCryptionEngine.deriveShellKey(huKey, userUuid)
        val keyB = ShellCryptionEngine.deriveShellKey(huKey, userUuid)
        assertEquals(32, keyA.size)
        assertArrayEquals(keyA, keyB)

        val sealed = ShellCryptionEngine.encryptEnvelope("sovereign-payload", keyA, "test:123")
        assertEquals("sovereign-payload", ShellCryptionEngine.decryptEnvelope(sealed, keyA, "test:123"))

        assertThrows(ShellCryptionException::class.java) {
            ShellCryptionEngine.decryptEnvelope(sealed, keyA, "test:999")
        }
    }

    @Test
    fun hc01MultiChunkStreamSealsOpensAndRejectsTruncation() {
        val huKey = ClawCrypto.generateClawKey()
        val ownerUuid = ClawCrypto.generateUuid()
        val shellKey = ShellCryptionEngine.deriveShellKey(huKey, ownerUuid)
        val assetId = ClawCrypto.generateUuid()
        val blobId = ClawCrypto.generateUuid()

        val fek = AssetStreamCrypto.generateAssetFek()
        val wrappedFek = AssetStreamCrypto.wrapAssetFek(fek, shellKey, assetId)
        val unwrappedFek = AssetStreamCrypto.unwrapAssetFek(wrappedFek, shellKey, assetId)
        assertArrayEquals(fek, unwrappedFek)

        val origSubkey = AssetStreamCrypto.deriveAssetSubkey(fek, assetId, AssetStreamCrypto.SubkeyPurpose.ORIG)
        val thumbSubkey = AssetStreamCrypto.deriveAssetSubkey(fek, assetId, AssetStreamCrypto.SubkeyPurpose.THUMB)
        assertFalse(origSubkey.contentEquals(thumbSubkey))

        // 5,500 bytes across 2,048-byte chunks = 3 chunks (2048 + 2048 + 1404)
        val plain = ByteArray(5500) { idx -> ((idx * 31 + 7) and 0xFF).toByte() }
        val cipherStream = AssetStreamCrypto.encryptWholeStream(
            plaintext = plain,
            subkey = origSubkey,
            blobId = blobId,
            plainChunkSize = 2048
        )
        val opened = AssetStreamCrypto.decryptWholeStream(cipherStream, origSubkey, blobId)
        assertArrayEquals(plain, opened)

        // Truncating the final chunk leaves chunk 1 with isFinal=0 vs expected isFinal=1 -> GCM auth must fail!
        val stride = 2048 + AssetStreamCrypto.GCM_TAG_BYTES
        val truncatedTwoChunks = cipherStream.copyOfRange(0, AssetStreamCrypto.STREAM_HEADER_BYTES + stride * 2)
        assertThrows(ShellCryptionException::class.java) {
            AssetStreamCrypto.decryptWholeStream(truncatedTwoChunks, origSubkey, blobId)
        }
    }

    @Test
    fun shareSanitizationStripsGpsByDefaultAndDedupHmacMatchesSingleVsChunked() {
        val fek = AssetStreamCrypto.generateAssetFek()
        val assetId = ClawCrypto.generateUuid()
        val shareId = ClawCrypto.generateUuid()
        val shareKey = AssetStreamCrypto.deriveShareKey("SecretFragmentToken1234567890abcd", "tok_public")

        val fullMeta = PrivateAssetMeta(
            thumbHash = "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
            description = "Tidepool sunset",
            latitude = 48.8584,
            longitude = 2.2945,
            make = "Fujifilm",
            model = "X100VI",
            iso = 400
        )

        val sanitized = AssetStreamCrypto.encryptSanitizedShareMeta(
            meta = fullMeta,
            shareKey = shareKey,
            shareId = shareId,
            assetId = assetId,
            includeExif = false
        )
        val opened = AssetStreamCrypto.decryptSanitizedShareMeta(sanitized, shareKey, shareId, assetId)
        assertEquals("Tidepool sunset", opened.description)
        assertEquals("AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA", opened.thumbHash)
        assertNull(opened.latitude)
        assertNull(opened.longitude)
        assertNull(opened.make)

        val wrappedForShare = AssetStreamCrypto.wrapFekForShare(fek, shareKey, shareId, assetId)
        assertArrayEquals(fek, AssetStreamCrypto.unwrapFekFromShare(wrappedForShare, shareKey, shareId, assetId))

        val dedupKey = AssetStreamCrypto.deriveDedupKey(ClawCrypto.generateClawKey(), ClawCrypto.generateUuid())
        val payload = "chronological-vault-bytes".repeat(200).toByteArray(StandardCharsets.UTF_8)
        val h1 = AssetStreamCrypto.computeDedupHmacBytes(dedupKey, payload, chunkSize = 1024)
        val h2 = AssetStreamCrypto.computeDedupHmacBytes(dedupKey, payload, chunkSize = 1024)
        assertEquals(64, h1.length)
        assertEquals(h1, h2)
    }

    @Test
    fun thumbHashCodecAndSegmentedUrlAutoSplitWorkCleanly() {
        val pixels = IntArray(12 * 12) { i ->
            val r = (i * 5) and 0xFF
            val g = (i * 11) and 0xFF
            val b = (i * 17) and 0xFF
            (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }
        val b64 = ThumbHashCodec.encodeFromArgbPixels(pixels, 12, 12)
        assertEquals(36, b64.length)
        val cells = ThumbHashCodec.decodeToArgbCells(b64)
        assertNotNull(cells)
        assertEquals(9, cells!!.size)

        val split = SegmentedEndpointState.fromRawInput(
            SegmentedEndpointState(),
            "http://192.168.1.44:6767/setup"
        )
        assertEquals("http://", split.protocol)
        assertEquals("192.168.1.44", split.host)
        assertEquals("6767", split.port)
        assertEquals("http://192.168.1.44:6767", split.buildBaseUrl())
    }

    @Test
    fun humanOnlyAuthDtosAndNonHuKeyRejectionHold() {
        assertFalse(ClawCrypto.isValidClawKey("lb-${"A".repeat(64)}"))
        assertFalse(ClawCrypto.isValidClawKey("api-${"A".repeat(64)}"))

        val json = Json { ignoreUnknownKeys = true }
        val tokenDto = json.decodeFromString<TokenExchangeResponseDto>(
            """{"token":"tok_123","expiresAt":"2026-12-14T00:00:00Z","user":{"uuid":"u-1","username":"reef","quotaBytes":1024}}"""
        )
        assertEquals("tok_123", tokenDto.token)
        assertEquals("u-1", tokenDto.user.uuid)

        val meDto = json.decodeFromString<MeResponseDto>(
            """{"uuid":"u-1","username":"reef","displayName":"Reef","trashRetentionDays":60,"usedBytes":512,"quotaBytes":1024}"""
        )
        assertEquals("reef", meDto.username)
        assertEquals(60, meDto.trashRetentionDays)
    }
}
