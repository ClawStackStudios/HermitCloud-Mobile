package com.clawstack.hermitcloud.crypto

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.CopyOnWriteArrayList

enum class RetractTimeout(val label: String, val millis: Long) {
    IMMEDIATE("Immediately on background", 0L),
    ONE_MINUTE("After 1 minute", 60_000L),
    FIVE_MINUTES("After 5 minutes", 300_000L),
    FIFTEEN_MINUTES("After 15 minutes", 900_000L),
    NEVER("Manual Retract only", -1L);

    companion object {
        fun fromMillis(ms: Long): RetractTimeout =
            entries.firstOrNull { it.millis == ms } ?: FIVE_MINUTES
    }
}

/**
 * Coordinates in-place Auto-Retract / Vault Lock across app lifecycle transitions.
 * Zeroizes volatile RAM keys AND invokes registered cache-purge hooks (e.g. decrypted Bitmap LRU).
 */
class VaultLockManager(
    private val deviceVault: EncryptedDeviceVault,
    private val clockMillis: () -> Long = { System.currentTimeMillis() }
) {
    private val _isLocked = MutableStateFlow(
        deviceVault.isLockArmed() &&
            (!deviceVault.hasConfiguredSession() || deviceVault.getUnlockedShellKey() == null)
    )
    val isLocked: StateFlow<Boolean> = _isLocked.asStateFlow()

    @Volatile
    private var backgroundedAtMs: Long? = null

    @Volatile
    private var suppressNextBackgroundLock: Boolean = false

    @Volatile
    var retractTimeout: RetractTimeout = RetractTimeout.FIVE_MINUTES

    private val lockListeners = CopyOnWriteArrayList<() -> Unit>()

    fun registerOnLockListener(listener: () -> Unit) {
        lockListeners.add(listener)
    }

    fun suppressNextBackgroundLockOnce() {
        suppressNextBackgroundLock = true
    }

    fun lockVaultNow() {
        deviceVault.zeroizeMemory()
        for (listener in lockListeners) {
            runCatching { listener() }
        }
        if (deviceVault.isLockArmed()) {
            _isLocked.value = true
        }
    }

    fun markUnlocked() {
        backgroundedAtMs = null
        suppressNextBackgroundLock = false
        _isLocked.value = false
    }

    fun unlockWithBiometricOrPinSuccess(): Boolean {
        if (!deviceVault.hasConfiguredSession()) {
            markUnlocked()
            return true
        }
        val ok = deviceVault.unsealKeysIntoMemory()
        if (ok) {
            markUnlocked()
        }
        return ok
    }

    fun unlockWithClawKey(rawClawKey: String): Boolean {
        val storedHash = deviceVault.getHashedKey() ?: return false
        val clean = ClawCrypto.cleanKeyString(rawClawKey)
        if (!ClawCrypto.isValidClawKey(clean)) return false
        val candidateHash = ClawCrypto.sha256Hex(clean)
        if (!ClawCrypto.constantTimeEquals(candidateHash, storedHash)) return false
        return unlockWithBiometricOrPinSuccess()
    }

    fun onAppBackgrounded() {
        if (!deviceVault.isLockArmed()) return
        if (suppressNextBackgroundLock) {
            suppressNextBackgroundLock = false
            return
        }
        if (retractTimeout == RetractTimeout.IMMEDIATE) {
            lockVaultNow()
        } else if (retractTimeout != RetractTimeout.NEVER) {
            backgroundedAtMs = clockMillis()
        }
    }

    fun onAppForegrounded() {
        if (!deviceVault.isLockArmed()) return
        if (deviceVault.hasConfiguredSession() && deviceVault.getUnlockedShellKey() == null) {
            _isLocked.value = true
            return
        }
        val bg = backgroundedAtMs ?: return
        backgroundedAtMs = null
        if (retractTimeout == RetractTimeout.NEVER) return

        val elapsed = clockMillis() - bg
        // Clock-rollback defense: negative elapsed locks immediately
        if (elapsed < 0L || elapsed >= retractTimeout.millis) {
            lockVaultNow()
        }
    }
}
