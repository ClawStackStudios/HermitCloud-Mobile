package com.clawstack.hermitcloud

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.clawstack.hermitcloud.crypto.EncryptedDeviceVault
import com.clawstack.hermitcloud.crypto.ThumbnailCacheManager
import com.clawstack.hermitcloud.crypto.VaultLockManager
import com.clawstack.hermitcloud.ui.components.computeProfileInitials
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class ProfileDrawerAndInitialsTest {

    @Test
    fun computeProfileInitialsHandlesDisplayNameUsernameAndBlank() {
        assertEquals("LP", computeProfileInitials("Lucas P", "lucas"))
        assertEquals("AL", computeProfileInitials("alice", "alice_u"))
        assertEquals("RK", computeProfileInitials("   ", "rk_owner"))
        assertNull(computeProfileInitials("  ", ""))
        assertNull(computeProfileInitials(null, null))
    }

    @Test
    fun deviceVaultCachesDisplayNameAndClearsOnSessionWipe() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = EncryptedDeviceVault(context)
        vault.panicWipeAll()

        vault.saveDisplayName("  Lucas P  ")
        assertEquals("Lucas P", vault.getDisplayName())

        vault.clearSession()
        assertNull(vault.getDisplayName())
    }

    @Test
    fun vaultLockNowArmsLockStateForDrawerAutoDismissal() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val vault = EncryptedDeviceVault(context)
        vault.panicWipeAll()
        val cache = ThumbnailCacheManager(context) { ByteArray(0) }
        val lockManager = VaultLockManager(vault, cache)

        vault.savePinCredentials("salt", "hash")
        lockManager.unlockWithPinOrBiometric()
        assertFalse(lockManager.isLocked.value)

        lockManager.lockVaultNow()
        assertTrue(lockManager.isLocked.value)
    }
}
