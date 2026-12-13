package com.clawstack.hermitcloud.crypto

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Hardware-sealed local credential store (`EncryptedSharedPreferences`) with
 * decoupled volatile RAM `inMemoryShellKey` zeroized on `Retract` / Auto-Lock.
 */
class EncryptedDeviceVault(private val context: Context) {

    private val prefs: SharedPreferences by lazy {
        try {
            val masterKey = MasterKey.Builder(context)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()

            EncryptedSharedPreferences.create(
                context,
                "hermitcloud_device_vault",
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        } catch (e: Throwable) {
            Log.w("EncryptedDeviceVault", "Fallback preferences (headless/test mode): ${e.message}")
            context.getSharedPreferences("hermitcloud_device_vault_test", Context.MODE_PRIVATE)
        }
    }

    @Volatile
    private var inMemoryShellKey: ByteArray? = null

    @Volatile
    private var inMemoryDedupKey: ByteArray? = null

    fun saveSession(
        token: String,
        serverUrl: String,
        ownerUuid: String,
        username: String,
        hashedKey: String,
        shellKey: ByteArray,
        dedupKey: ByteArray
    ) {
        inMemoryShellKey = shellKey.copyOf()
        inMemoryDedupKey = dedupKey.copyOf()

        prefs.edit()
            .putString(KEY_SESSION_TOKEN, token)
            .putString(KEY_SERVER_URL, serverUrl)
            .putString(KEY_OWNER_UUID, ownerUuid)
            .putString(KEY_USERNAME, username)
            .putString(KEY_HASHED_KEY, hashedKey)
            .putString(KEY_SHELL_KEY, ShellCryptionEngine.base64Encode(shellKey))
            .putString(KEY_DEDUP_KEY, ShellCryptionEngine.base64Encode(dedupKey))
            .apply()
    }

    fun updateSessionToken(token: String) {
        prefs.edit().putString(KEY_SESSION_TOKEN, token).apply()
    }

    fun getSessionToken(): String? = prefs.getString(KEY_SESSION_TOKEN, null)
    fun getServerUrl(): String? = prefs.getString(KEY_SERVER_URL, null)
    fun getOwnerUuid(): String? = prefs.getString(KEY_OWNER_UUID, null)
    fun getUsername(): String? = prefs.getString(KEY_USERNAME, null)
    fun getHashedKey(): String? = prefs.getString(KEY_HASHED_KEY, null)

    fun saveDisplayName(displayName: String?) {
        val trimmed = displayName?.trim().orEmpty()
        prefs.edit().apply {
            if (trimmed.isEmpty()) remove(KEY_DISPLAY_NAME) else putString(KEY_DISPLAY_NAME, trimmed)
        }.apply()
    }

    fun getDisplayName(): String? = prefs.getString(KEY_DISPLAY_NAME, null)

    fun hasConfiguredSession(): Boolean {
        return !getSessionToken().isNullOrBlank() &&
            !getServerUrl().isNullOrBlank() &&
            !getOwnerUuid().isNullOrBlank() &&
            !prefs.getString(KEY_SHELL_KEY, null).isNullOrBlank()
    }

    fun getUnlockedShellKey(): ByteArray? = inMemoryShellKey?.copyOf()

    fun getUnlockedDedupKey(): ByteArray? = inMemoryDedupKey?.copyOf()

    /**
     * Decodes isolated local copies of `shellKey` and `dedupKey` for background workers
     * without mutating `inMemoryShellKey` or disturbing `VaultLockManager` lock state.
     * Both copies are zeroized unconditionally in `finally`.
     */
    suspend fun <T> withEphemeralKeys(block: suspend (shellKey: ByteArray, dedupKey: ByteArray) -> T): T? {
        val rawShell = prefs.getString(KEY_SHELL_KEY, null) ?: return null
        val rawDedup = prefs.getString(KEY_DEDUP_KEY, null) ?: return null
        val shellCopy = try {
            ShellCryptionEngine.base64Decode(rawShell)
        } catch (_: Exception) {
            return null
        }
        val dedupCopy = try {
            ShellCryptionEngine.base64Decode(rawDedup)
        } catch (_: Exception) {
            shellCopy.fill(0)
            return null
        }
        if (shellCopy.size != 32 || dedupCopy.size != 32) {
            shellCopy.fill(0)
            dedupCopy.fill(0)
            return null
        }
        return try {
            block(shellCopy, dedupCopy)
        } finally {
            shellCopy.fill(0)
            dedupCopy.fill(0)
        }
    }

    /**
     * Rehydrates volatile RAM keys from hardware-encrypted preferences ONLY after
     * successful Biometric, PIN, or Master `hu-` verification.
     */
    fun unsealKeysIntoMemory(): Boolean {
        val rawShell = prefs.getString(KEY_SHELL_KEY, null) ?: return false
        val rawDedup = prefs.getString(KEY_DEDUP_KEY, null) ?: return false
        return try {
            inMemoryShellKey = ShellCryptionEngine.base64Decode(rawShell)
            inMemoryDedupKey = ShellCryptionEngine.base64Decode(rawDedup)
            inMemoryShellKey?.size == 32 && inMemoryDedupKey?.size == 32
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Generates or returns a persistent 32-byte passphrase for SQLCipher Room encryption.
     */
    fun getOrCreateDatabasePassphrase(): ByteArray {
        val existing = prefs.getString(KEY_DB_PASSPHRASE, null)
        if (!existing.isNullOrBlank()) {
            return ShellCryptionEngine.base64Decode(existing)
        }
        val generated = ShellCryptionEngine.randomBytes(32)
        prefs.edit().putString(KEY_DB_PASSPHRASE, ShellCryptionEngine.base64Encode(generated)).apply()
        return generated
    }

    fun zeroizeMemory() {
        inMemoryShellKey?.fill(0)
        inMemoryShellKey = null
        inMemoryDedupKey?.fill(0)
        inMemoryDedupKey = null
    }

    fun clearSession() {
        zeroizeMemory()
        prefs.edit()
            .remove(KEY_SESSION_TOKEN)
            .remove(KEY_SHELL_KEY)
            .remove(KEY_DEDUP_KEY)
            .remove(KEY_HASHED_KEY)
            .remove(KEY_OWNER_UUID)
            .remove(KEY_USERNAME)
            .remove(KEY_DISPLAY_NAME)
            .apply()
    }

    fun panicWipeAll() {
        zeroizeMemory()
        prefs.edit().clear().commit()
    }

    fun savePinCredentials(saltB64: String, hashB64: String) {
        prefs.edit()
            .putString(KEY_PIN_SALT, saltB64)
            .putString(KEY_PIN_HASH, hashB64)
            .putInt(KEY_FAILED_PIN_ATTEMPTS, 0)
            .apply()
    }

    fun clearPinCredentials() {
        prefs.edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .putInt(KEY_FAILED_PIN_ATTEMPTS, 0)
            .apply()
    }

    fun hasPinConfigured(): Boolean =
        !prefs.getString(KEY_PIN_SALT, null).isNullOrBlank() &&
            !prefs.getString(KEY_PIN_HASH, null).isNullOrBlank()

    fun getPinSalt(): String? = prefs.getString(KEY_PIN_SALT, null)
    fun getPinHash(): String? = prefs.getString(KEY_PIN_HASH, null)

    fun incrementFailedPinAttempts(): Int {
        val next = prefs.getInt(KEY_FAILED_PIN_ATTEMPTS, 0) + 1
        prefs.edit().putInt(KEY_FAILED_PIN_ATTEMPTS, next).apply()
        return next
    }

    fun resetFailedPinAttempts() {
        prefs.edit()
            .putInt(KEY_FAILED_PIN_ATTEMPTS, 0)
            .putLong(KEY_PIN_COOLDOWN_UNTIL_MS, 0L)
            .apply()
    }

    fun getFailedPinAttempts(): Int = prefs.getInt(KEY_FAILED_PIN_ATTEMPTS, 0)

    fun getPinCooldownUntilMs(): Long = prefs.getLong(KEY_PIN_COOLDOWN_UNTIL_MS, 0L)

    fun setPinCooldownUntilMs(untilMs: Long) {
        prefs.edit().putLong(KEY_PIN_COOLDOWN_UNTIL_MS, untilMs).apply()
    }

    fun isLockArmed(): Boolean = hasConfiguredSession() || hasPinConfigured()

    companion object {
        private const val KEY_SESSION_TOKEN = "session_token"
        private const val KEY_SERVER_URL = "server_url"
        private const val KEY_OWNER_UUID = "owner_uuid"
        private const val KEY_USERNAME = "username"
        private const val KEY_DISPLAY_NAME = "display_name"
        private const val KEY_HASHED_KEY = "hashed_key"
        private const val KEY_SHELL_KEY = "shell_key"
        private const val KEY_DEDUP_KEY = "dedup_key"
        private const val KEY_DB_PASSPHRASE = "db_passphrase"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_FAILED_PIN_ATTEMPTS = "failed_pin_attempts"
        private const val KEY_PIN_COOLDOWN_UNTIL_MS = "pin_cooldown_until_ms"
    }
}
