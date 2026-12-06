package com.clawstack.hermitcloud.crypto

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.security.MessageDigest
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * 100,000-iteration PBKDF2-HMAC-SHA256 6-digit PIN manager with constant-time equality.
 */
object PinAuthManager {
    private const val PBKDF2_ITERATIONS = 100_000
    private const val KEY_LENGTH_BITS = 256
    private const val SALT_BYTES = 16

    suspend fun enrollPin(pin: String, vault: EncryptedDeviceVault) = withContext(Dispatchers.Default) {
        require(pin.length in 4..8 && pin.all { it.isDigit() }) {
            "PIN must be 4 to 8 digits"
        }
        val salt = ShellCryptionEngine.randomBytes(SALT_BYTES)
        val hash = derivePinHash(pin.toCharArray(), salt)
        vault.savePinCredentials(
            saltB64 = ShellCryptionEngine.base64Encode(salt),
            hashB64 = ShellCryptionEngine.base64Encode(hash)
        )
    }

    suspend fun verifyPin(
        pin: String,
        vault: EncryptedDeviceVault,
        maxAttempts: Int = 5
    ): PinVerifyResult = withContext(Dispatchers.Default) {
        val saltB64 = vault.getPinSalt() ?: return@withContext PinVerifyResult.NotConfigured
        val expectedHashB64 = vault.getPinHash() ?: return@withContext PinVerifyResult.NotConfigured

        val now = System.currentTimeMillis()
        val cooldownUntil = vault.getPinCooldownUntilMs()
        if (!vault.hasConfiguredSession() && cooldownUntil > now) {
            val secs = (((cooldownUntil - now) + 999L) / 1000L).toInt().coerceAtLeast(1)
            return@withContext PinVerifyResult.Cooldown(secs)
        }

        if (vault.hasConfiguredSession() && vault.getFailedPinAttempts() >= maxAttempts) {
            return@withContext PinVerifyResult.LockedOut(maxAttempts)
        }

        val salt = ShellCryptionEngine.base64Decode(saltB64)
        val expectedHash = ShellCryptionEngine.base64Decode(expectedHashB64)
        val candidate = derivePinHash(pin.toCharArray(), salt)

        if (MessageDigest.isEqual(candidate, expectedHash)) {
            vault.resetFailedPinAttempts()
            PinVerifyResult.Success
        } else {
            val attempts = vault.incrementFailedPinAttempts()
            if (attempts >= maxAttempts) {
                if (vault.hasConfiguredSession()) {
                    PinVerifyResult.LockedOut(maxAttempts)
                } else {
                    vault.setPinCooldownUntilMs(now + LOCAL_COOLDOWN_MS)
                    vault.incrementFailedPinAttempts() // keep counter >= maxAttempts until reset
                    PinVerifyResult.Cooldown((LOCAL_COOLDOWN_MS / 1000L).toInt())
                }
            } else {
                PinVerifyResult.Invalid(remainingAttempts = maxAttempts - attempts)
            }
        }
    }

    private const val LOCAL_COOLDOWN_MS = 30_000L

    private fun derivePinHash(pinChars: CharArray, salt: ByteArray): ByteArray {
        val spec = PBEKeySpec(pinChars, salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
        return try {
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
            pinChars.fill('\u0000')
        }
    }
}

sealed interface PinVerifyResult {
    data object Success : PinVerifyResult
    data object NotConfigured : PinVerifyResult
    data class Invalid(val remainingAttempts: Int) : PinVerifyResult
    data class Cooldown(val remainingSeconds: Int) : PinVerifyResult
    data class LockedOut(val maxAttempts: Int) : PinVerifyResult
}
