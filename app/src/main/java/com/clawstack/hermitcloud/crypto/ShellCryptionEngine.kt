package com.clawstack.hermitcloud.crypto

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.charset.StandardCharsets
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

@Serializable
data class EncryptedEnvelopeV1(
    val v: Int = 1,
    val alg: String = "AES-GCM-256",
    val iv: String,
    val ct: String,
    val aad: String
)

class ShellCryptionException(message: String, cause: Throwable? = null) : SecurityException(message, cause)

/**
 * HermitCloud Layer-1 ShellCryption Engine (100% byte-compatible with `src/lib/crypto/shellCryption.ts`).
 */
object ShellCryptionEngine {
    const val HERMITCLOUD_HKDF_INFO = "hermitcloud-shellcryption-v1"
    private const val ALGORITHM = "AES/GCM/NoPadding"
    private const val TAG_LENGTH_BIT = 128
    const val GCM_IV_LENGTH_BYTES = 12

    private val secureRandom = SecureRandom()
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun randomBytes(length: Int): ByteArray = ByteArray(length).also { secureRandom.nextBytes(it) }

    fun deriveHkdfKey(
        ikmString: String,
        saltString: String,
        infoString: String = HERMITCLOUD_HKDF_INFO
    ): ByteArray {
        if (ikmString.isEmpty() || saltString.isEmpty()) {
            throw ShellCryptionException("Key derivation requires non-empty input key material and salt")
        }
        return hkdfSha256(
            ikm = ikmString.toByteArray(StandardCharsets.UTF_8),
            salt = saltString.toByteArray(StandardCharsets.UTF_8),
            info = infoString.toByteArray(StandardCharsets.UTF_8),
            length = 32
        )
    }

    fun deriveShellKey(huKey: String, userUuid: String): ByteArray {
        return deriveHkdfKey(huKey.trim(), userUuid.trim(), HERMITCLOUD_HKDF_INFO)
    }

    fun aesGcmSealBytes(
        plaintext: ByteArray,
        key32: ByteArray,
        iv12Bytes: ByteArray,
        aadBytes: ByteArray
    ): ByteArray {
        if (key32.size != 32) throw ShellCryptionException("AES-GCM-256 requires a 32-byte key")
        if (iv12Bytes.size != GCM_IV_LENGTH_BYTES) throw ShellCryptionException("AES-GCM requires a 12-byte IV")
        return try {
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key32, "AES"), GCMParameterSpec(TAG_LENGTH_BIT, iv12Bytes))
            cipher.updateAAD(aadBytes)
            cipher.doFinal(plaintext)
        } catch (e: Exception) {
            throw ShellCryptionException("AES-GCM encryption failed: ${e.message}", e)
        }
    }

    fun aesGcmOpenBytes(
        ciphertextWithTag: ByteArray,
        key32: ByteArray,
        iv12Bytes: ByteArray,
        aadBytes: ByteArray
    ): ByteArray {
        if (key32.size != 32) throw ShellCryptionException("AES-GCM-256 requires a 32-byte key")
        if (iv12Bytes.size != GCM_IV_LENGTH_BYTES) throw ShellCryptionException("AES-GCM requires a 12-byte IV")
        return try {
            val cipher = Cipher.getInstance(ALGORITHM)
            cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key32, "AES"), GCMParameterSpec(TAG_LENGTH_BIT, iv12Bytes))
            cipher.updateAAD(aadBytes)
            cipher.doFinal(ciphertextWithTag)
        } catch (e: Exception) {
            throw ShellCryptionException("AES-GCM decryption or authentication tag verification failed", e)
        }
    }

    fun encryptEnvelope(plaintext: String, key32: ByteArray, aad: String): String {
        val iv = randomBytes(GCM_IV_LENGTH_BYTES)
        val ct = aesGcmSealBytes(
            plaintext = plaintext.toByteArray(StandardCharsets.UTF_8),
            key32 = key32,
            iv12Bytes = iv,
            aadBytes = aad.toByteArray(StandardCharsets.UTF_8)
        )
        return json.encodeToString(
            EncryptedEnvelopeV1(
                v = 1,
                alg = "AES-GCM-256",
                iv = base64Encode(iv),
                ct = base64Encode(ct),
                aad = aad
            )
        )
    }

    fun decryptEnvelope(envelopeJson: String, key32: ByteArray, expectedAad: String): String {
        val parsed = try {
            json.decodeFromString<EncryptedEnvelopeV1>(envelopeJson)
        } catch (e: Exception) {
            throw ShellCryptionException("Invalid ShellCryption JSON envelope", e)
        }
        if (parsed.v != 1 || parsed.alg != "AES-GCM-256") {
            throw ShellCryptionException("Unsupported ShellCryption envelope version or algorithm")
        }
        if (parsed.aad != expectedAad) {
            throw ShellCryptionException("AAD mismatch: expected \"$expectedAad\", got \"${parsed.aad}\"")
        }
        val iv = base64Decode(parsed.iv)
        val ct = base64Decode(parsed.ct)
        val pt = aesGcmOpenBytes(ct, key32, iv, expectedAad.toByteArray(StandardCharsets.UTF_8))
        return String(pt, StandardCharsets.UTF_8)
    }

    fun hkdfSha256(ikm: ByteArray, salt: ByteArray, info: ByteArray, length: Int = 32): ByteArray {
        val prkMac = Mac.getInstance("HmacSHA256")
        val actualSalt = if (salt.isEmpty()) ByteArray(32) else salt
        prkMac.init(SecretKeySpec(actualSalt, "HmacSHA256"))
        val prk = prkMac.doFinal(ikm)

        val expandMac = Mac.getInstance("HmacSHA256")
        expandMac.init(SecretKeySpec(prk, "HmacSHA256"))
        var prev = ByteArray(0)
        val out = ByteArray(length)
        var offset = 0
        var counter = 1
        while (offset < length) {
            expandMac.reset()
            expandMac.update(prev)
            expandMac.update(info)
            expandMac.update(counter.toByte())
            prev = expandMac.doFinal()
            val toCopy = minOf(prev.size, length - offset)
            System.arraycopy(prev, 0, out, offset, toCopy)
            offset += toCopy
            counter += 1
        }
        return out
    }

    fun hmacSha256(key: ByteArray, data: ByteArray): ByteArray {
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(key, "HmacSHA256"))
        return mac.doFinal(data)
    }

    fun base64Encode(bytes: ByteArray): String {
        return try {
            java.util.Base64.getEncoder().encodeToString(bytes)
        } catch (_: Throwable) {
            android.util.Base64.encodeToString(bytes, android.util.Base64.NO_WRAP)
        }
    }

    fun base64Decode(raw: String): ByteArray {
        return try {
            java.util.Base64.getDecoder().decode(raw.trim())
        } catch (_: Throwable) {
            android.util.Base64.decode(raw.trim(), android.util.Base64.DEFAULT)
        }
    }
}
