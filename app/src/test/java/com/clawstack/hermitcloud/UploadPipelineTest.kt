package com.clawstack.hermitcloud

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.clawstack.hermitcloud.crypto.*
import com.clawstack.hermitcloud.data.local.SettingsRepository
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

    @Test
    fun autoBackupFolderSelectionDefaultsToEmptyAndClearsAllFoldersWhenBucketToggled() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)
        repo.setAutoBackupAllFolders(false)
        repo.setAutoBackupBucketIds(emptySet())

        val initial = repo.readCurrent()
        assertFalse(initial.autoBackupAllFolders)
        assertTrue(initial.autoBackupBucketIds.isEmpty())

        // Enabling All Folders persists true
        repo.setAutoBackupAllFolders(true)
        assertTrue(repo.readCurrent().autoBackupAllFolders)

        // Selecting a specific folder automatically turns off All Folders
        repo.toggleAutoBackupBucket("bucket_camera")
        val singleFolder = repo.readCurrent()
        assertFalse(singleFolder.autoBackupAllFolders)
        assertEquals(setOf("bucket_camera"), singleFolder.autoBackupBucketIds)

        // Toggling a second folder keeps both selected
        repo.toggleAutoBackupBucket("bucket_trip")
        assertEquals(setOf("bucket_camera", "bucket_trip"), repo.readCurrent().autoBackupBucketIds)

        // Deselecting leaves only the remaining folder and does NOT re-enable All Folders
        repo.toggleAutoBackupBucket("bucket_camera")
        val afterDeselect = repo.readCurrent()
        assertFalse(afterDeselect.autoBackupAllFolders)
        assertEquals(setOf("bucket_trip"), afterDeselect.autoBackupBucketIds)
    }

    @Test
    fun trashRetentionDaysPersistsOnly30Or60Or90Days() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = SettingsRepository(context)

        repo.setTrashRetentionDays(60)
        assertEquals(60, repo.readCurrent().trashRetentionDays)

        repo.setTrashRetentionDays(90)
        assertEquals(90, repo.readCurrent().trashRetentionDays)

        // Unsupported values normalize safely back to 30 days
        repo.setTrashRetentionDays(45)
        assertEquals(30, repo.readCurrent().trashRetentionDays)
    }

    @Test
    fun localOnlyPinLockAndCooldownWorkWithoutServerSession() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = EncryptedDeviceVault(context)
        vault.panicWipeAll()

        assertFalse(vault.hasConfiguredSession())
        assertFalse(vault.isLockArmed())

        PinAuthManager.enrollPin("246810", vault)
        assertTrue(vault.hasPinConfigured())
        assertTrue(vault.isLockArmed())

        val lockManager = VaultLockManager(vault)
        assertTrue(lockManager.isLocked.value)

        // Wrong attempts trigger 30s cooldown instead of permanent lockout when Local-Only
        repeat(4) {
            assertTrue(PinAuthManager.verifyPin("000000", vault) is PinVerifyResult.Invalid)
        }
        val fifth = PinAuthManager.verifyPin("000000", vault)
        assertTrue(fifth is PinVerifyResult.Cooldown)

        // Clearing cooldown allows valid PIN to unlock Local-Only mode without a ShellKey
        vault.resetFailedPinAttempts()
        assertEquals(PinVerifyResult.Success, PinAuthManager.verifyPin("246810", vault))
        assertTrue(lockManager.unlockWithBiometricOrPinSuccess())
        assertFalse(lockManager.isLocked.value)

        lockManager.lockVaultNow()
        assertTrue(lockManager.isLocked.value)
    }
}
