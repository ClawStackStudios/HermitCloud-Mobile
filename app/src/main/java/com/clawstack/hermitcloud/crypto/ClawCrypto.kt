package com.clawstack.hermitcloud.crypto

import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.UUID

@Serializable
data class IdentityFilePayload(
    val username: String,
    val uuid: String,
    val token: String,
    val createdAt: String? = null
)

object ClawCrypto {
    private const val BASE62 = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"
    val CLAW_KEY_RE = Regex("^hu-[0-9A-Za-z]{64}$")
    val LOBSTER_KEY_RE = Regex("^lb-[0-9A-Za-z]{64}$")
    val INVITE_TOKEN_RE = Regex("^inv_[0-9a-fA-F]{16,96}$")

    private val secureRandom = SecureRandom()
    private val prettyJson = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = false
    }

    private fun randomBase62(length: Int): String {
        val sb = StringBuilder(length)
        // Rejection sampling below 248 (62 * 4 = 248) eliminates modulo bias
        val buf = ByteArray(1)
        while (sb.length < length) {
            secureRandom.nextBytes(buf)
            val v = buf[0].toInt() and 0xFF
            if (v < 248) {
                sb.append(BASE62[v % 62])
            }
        }
        return sb.toString()
    }

    fun generateClawKey(): String = "hu-${randomBase62(64)}"

    fun generateLobsterKey(): String = "lb-${randomBase62(64)}"

    fun generateUuid(): String = UUID.randomUUID().toString().lowercase()

    fun isValidClawKey(raw: String): Boolean = CLAW_KEY_RE.matches(cleanKeyString(raw))

    fun isValidLobsterKey(raw: String): Boolean = LOBSTER_KEY_RE.matches(cleanKeyString(raw))

    fun cleanKeyString(raw: String): String {
        var cleaned = raw.removePrefix("\uFEFF").trim()
        if ((cleaned.startsWith("\"") && cleaned.endsWith("\"")) ||
            (cleaned.startsWith("'") && cleaned.endsWith("'"))
        ) {
            cleaned = cleaned.substring(1, cleaned.length - 1).trim()
        }
        return cleaned
    }

    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(input.trim().toByteArray(StandardCharsets.UTF_8))
        return bytesToHex(digest)
    }

    fun bytesToHex(bytes: ByteArray): String {
        val out = CharArray(bytes.size * 2)
        val hexChars = "0123456789abcdef"
        for (i in bytes.indices) {
            val v = bytes[i].toInt() and 0xFF
            out[i * 2] = hexChars[v ushr 4]
            out[i * 2 + 1] = hexChars[v and 0x0F]
        }
        return String(out)
    }

    fun constantTimeEquals(a: String, b: String): Boolean {
        val aBytes = a.toByteArray(StandardCharsets.UTF_8)
        val bBytes = b.toByteArray(StandardCharsets.UTF_8)
        return MessageDigest.isEqual(aBytes, bBytes)
    }

    /**
     * Parses a HermitCloud or ClawStack `.json` identity file (or raw `hu-` key string).
     */
    fun parseIdentityInput(rawText: String): IdentityFilePayload {
        val cleaned = cleanKeyString(rawText)
        if (cleaned.toByteArray(StandardCharsets.UTF_8).size > 64 * 1024) {
            throw IllegalArgumentException("Identity file exceeds 64 KB limit")
        }
        if (CLAW_KEY_RE.matches(cleaned)) {
            return IdentityFilePayload(username = "", uuid = "", token = cleaned)
        }

        val element = try {
            prettyJson.parseToJsonElement(cleaned)
        } catch (_: Exception) {
            throw IllegalArgumentException("Identity file is not valid JSON or a 67-char hu- ClawKey")
        }

        val obj = element as? JsonObject
            ?: throw IllegalArgumentException("Identity file must be a JSON object")

        fun strField(vararg keys: String): String {
            for (k in keys) {
                val prim = obj[k]?.let { runCatching { it.jsonPrimitive.content }.getOrNull() }
                if (!prim.isNullOrBlank()) return cleanKeyString(prim)
            }
            return ""
        }

        val token = strField("token", "key", "secret", "identityKey")
        if (!CLAW_KEY_RE.matches(token)) {
            throw IllegalArgumentException("Identity JSON does not contain a valid 67-char hu- ClawKey")
        }

        val username = strField("username", "user", "displayName")
        val uuid = strField("uuid", "id")
        val createdAt = strField("createdAt").ifBlank { null }

        return IdentityFilePayload(
            username = username,
            uuid = uuid,
            token = token,
            createdAt = createdAt
        )
    }

    fun serializeIdentityJson(payload: IdentityFilePayload): String {
        return prettyJson.encodeToString(payload)
    }

    fun identityFileName(username: String): String {
        val safe = username.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_").ifBlank { "owner" }
        return "hermitcloud_identity_$safe.json"
    }
}
