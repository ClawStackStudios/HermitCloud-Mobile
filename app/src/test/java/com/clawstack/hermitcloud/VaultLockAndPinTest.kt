package com.clawstack.hermitcloud

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.clawstack.hermitcloud.crypto.*
import kotlinx.coroutines.test.runTest
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class VaultLockAndPinTest {

    private lateinit var context: Context
    private lateinit var vault: EncryptedDeviceVault

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        vault = EncryptedDeviceVault(context)
        vault.panicWipeAll()
    }

    @Test
    fun retractZeroizesMemoryAndInvokesCachePurgeAndDefendsClockRollback() {
        var fakeClockMs = 1_000_000L
        val lockManager = VaultLockManager(vault) { fakeClockMs }
        var cachePurgedCount = 0
        lockManager.registerOnLockListener { cachePurgedCount += 1 }

        val huKey = ClawCrypto.generateClawKey()
        val ownerUuid = ClawCrypto.generateUuid()
        val shellKey = ShellCryptionEngine.deriveShellKey(huKey, ownerUuid)
        val dedupKey = AssetStreamCrypto.deriveDedupKey(huKey, ownerUuid)

        vault.saveSession(
            token = "sess_123",
            serverUrl = "https://vault.local:6767",
            ownerUuid = ownerUuid,
            username = "lucas",
            hashedKey = ClawCrypto.sha256Hex(huKey),
            shellKey = shellKey,
            dedupKey = dedupKey
        )
        lockManager.markUnlocked()
        assertFalse(lockManager.isLocked.value)
        assertNotNull(vault.getUnlockedShellKey())

        // Timeout elapsed -> auto-locks & purges volatile cache
        lockManager.retractTimeout = RetractTimeout.ONE_MINUTE
        lockManager.onAppBackgrounded()
        fakeClockMs += 61_000L
        lockManager.onAppForegrounded()

        assertTrue(lockManager.isLocked.value)
        assertNull(vault.getUnlockedShellKey())
        assertNull(vault.getUnlockedDedupKey())
        assertEquals(1, cachePurgedCount)

        // Wrong ClawKey rejected; genuine ClawKey unseals
        assertFalse(lockManager.unlockWithClawKey(ClawCrypto.generateClawKey()))
        assertTrue(lockManager.unlockWithClawKey(huKey))
        assertFalse(lockManager.isLocked.value)
        assertNotNull(vault.getUnlockedShellKey())

        // Clock-rollback defense: negative elapsed time locks immediately
        lockManager.onAppBackgrounded()
        fakeClockMs -= 5_000L
        lockManager.onAppForegrounded()
        assertTrue(lockManager.isLocked.value)
        assertEquals(2, cachePurgedCount)
    }

    @Test
    fun pinEnrollmentVerifiesAndEnforcesFiveAttemptLockout() = runTest {
        PinAuthManager.enrollPin("739182", vault)
        assertTrue(vault.hasPinConfigured())

        val ok = PinAuthManager.verifyPin("739182", vault)
        assertEquals(PinVerifyResult.Success, ok)

        repeat(4) { attempt ->
            val bad = PinAuthManager.verifyPin("000000", vault, maxAttempts = 5)
            assertTrue(bad is PinVerifyResult.Invalid)
            assertEquals(4 - attempt, (bad as PinVerifyResult.Invalid).remainingAttempts)
        }

        val fifthLocal = PinAuthManager.verifyPin("000000", vault, maxAttempts = 5)
        assertTrue(fifthLocal is PinVerifyResult.Cooldown)

        // Even valid PIN remains in cooldown until timer expires or reset
        val duringCooldown = PinAuthManager.verifyPin("739182", vault, maxAttempts = 5)
        assertTrue(duringCooldown is PinVerifyResult.Cooldown)

        // With a configured server session, 5 wrong attempts enforce LockedOut(5) until hu- ClawKey recovery
        vault.resetFailedPinAttempts()
        val huKey = ClawCrypto.generateClawKey()
        val ownerUuid = ClawCrypto.generateUuid()
        vault.saveSession(
            token = "tok",
            serverUrl = "https://vault.local:6767",
            ownerUuid = ownerUuid,
            username = "lucas",
            hashedKey = ClawCrypto.sha256Hex(huKey),
            shellKey = ShellCryptionEngine.deriveShellKey(huKey, ownerUuid),
            dedupKey = AssetStreamCrypto.deriveDedupKey(huKey, ownerUuid)
        )
        repeat(4) {
            assertTrue(PinAuthManager.verifyPin("000000", vault, maxAttempts = 5) is PinVerifyResult.Invalid)
        }
        val fifthSynced = PinAuthManager.verifyPin("000000", vault, maxAttempts = 5)
        assertEquals(PinVerifyResult.LockedOut(5), fifthSynced)
        val afterLockout = PinAuthManager.verifyPin("739182", vault, maxAttempts = 5)
        assertEquals(PinVerifyResult.LockedOut(5), afterLockout)
    }
}
