package com.clawstack.hermitcloud

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.clawstack.hermitcloud.crypto.*
import com.clawstack.hermitcloud.data.remote.KtorClientProvider
import com.clawstack.hermitcloud.data.remote.models.ApiEnvelope
import com.clawstack.hermitcloud.data.remote.models.UploadThumbResponseDto
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.ByteArrayInputStream

@RunWith(RobolectricTestRunner::class)
class UploadPipelineTest {

    @Test
    fun streamingDedupHmacMatchesChunkedBytesAcrossMultipleChunks() {
        val dedupKey = AssetStreamCrypto.deriveDedupKey(
            ClawCrypto.generateClawKey(),
            ClawCrypto.generateUuid()
        )
        val payload = ByteArray(2500) { idx -> ((idx * 17 + 3) and 0xFF).toByte() }
        val expected = AssetStreamCrypto.computeDedupHmacBytes(dedupKey, payload, chunkSize = 1024)
        val (streamed, totalBytes) = AssetStreamCrypto.computeDedupHmacFromStream(
            dedupKey = dedupKey,
            inputStream = ByteArrayInputStream(payload),
            chunkSize = 1024
        )
        assertEquals(payload.size.toLong(), totalBytes)
        assertEquals(expected, streamed)
    }

    @Test
    fun ephemeralKeyLeaseSurvivesForegroundLockZeroizationAndPickerSuppressionWorksOnce() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = EncryptedDeviceVault(context)
        vault.panicWipeAll()

        val huKey = ClawCrypto.generateClawKey()
        val ownerUuid = ClawCrypto.generateUuid()
        val shellKey = ShellCryptionEngine.deriveShellKey(huKey, ownerUuid)
        val dedupKey = AssetStreamCrypto.deriveDedupKey(huKey, ownerUuid)
        vault.saveSession("tok", "https://vault.local:6767", ownerUuid, "lucas", ClawCrypto.sha256Hex(huKey), shellKey, dedupKey)

        val lockManager = VaultLockManager(vault)
        lockManager.retractTimeout = RetractTimeout.IMMEDIATE
        lockManager.markUnlocked()

        // Suppressing next background lock preserves unlocked state for system Photo Picker
        lockManager.suppressNextBackgroundLockOnce()
        lockManager.onAppBackgrounded()
        assertFalse(lockManager.isLocked.value)

        // Ephemeral key lease stays non-zero even if UI retracts mid-operation
        val sealed = vault.withEphemeralKeys { s, d ->
            lockManager.lockVaultNow()
            assertTrue(lockManager.isLocked.value)
            assertNull(vault.getUnlockedShellKey())
            assertTrue(s.any { it != 0.toByte() })
            assertTrue(d.any { it != 0.toByte() })
            ShellCryptionEngine.encryptEnvelope("ok", s, "test:1")
        }
        assertNotNull(sealed)
        assertEquals("ok", ShellCryptionEngine.decryptEnvelope(sealed!!, shellKey, "test:1"))
    }

    @Test
    fun uploadThumbResponseDtoDecodesMixedBooleanAndIntPayload() {
        val raw = """{"success":true,"data":{"thumbReceived":true,"bytes":48192}}"""
        val env = KtorClientProvider.jsonConfig.decodeFromString<ApiEnvelope<UploadThumbResponseDto>>(raw)
        assertTrue(env.success)
        assertEquals(true, env.data?.thumbReceived)
        assertEquals(48192L, env.data?.bytes)
    }
}
