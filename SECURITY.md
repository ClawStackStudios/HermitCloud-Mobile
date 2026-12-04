# SECURITY.md — HermitCloud Mobile Security Policy

## Supported Versions

| Version | Build | Supported |
|---|---|---|
| `0.0.0.4` | `4` | ✅ Active |
| `0.0.0.3` | `3` | ⚠️ Superseded (upgrade recommended) |
| `0.0.0.2` | `2` | ⚠️ Superseded (upgrade recommended) |
| `0.0.0.1` | `1` | ⚠️ Superseded (upgrade recommended) |

---

## Zero-Knowledge Security Architecture

1. **Client-Only Key Material**:
   - Your 67-character `hu-` **ClawKey©™** never leaves your device in plaintext. Authentication exchanges `SHA-256(huKey)` for a revocable bearer session token.
   - `ShellKey` (`hermitcloud-shellcryption-v1`) and `DedupKey` (`hermitcloud-dedup-hmac-v1`) are derived locally via `HKDF-SHA256`.
2. **Hardware-Backed Storage & Volatile Retraction**:
   - Long-lived session tokens and wrapped keys reside inside Android Keystore-backed `EncryptedSharedPreferences` (`AES256_SIV` keys + `AES256_GCM` values), with `android:allowBackup="false"` enforced in `AndroidManifest.xml`.
   - Cached timeline metadata is encrypted at rest via **SQLCipher 4.6.1** (`hermitcloud_encrypted.db`).
   - Triggering **Retract** (manual lock, background timeout, or negative clock-rollback detection) zeroizes RAM byte arrays and evicts all decrypted `Bitmap` thumbnails from memory.
3. **Screen Capture & Task Switcher Hardening**:
   - Release builds enable `WindowManager.LayoutParams.FLAG_SECURE` by default so Android Recents snapshots and unauthorized screen recorders cannot capture decrypted photos.
4. **Zero-ML & Zero Third-Party Telemetry**:
   - Zero Google ML Kit, zero Firebase/Crashlytics, zero analytics trackers, and `dependenciesInfo` disabled in APKs for FOSS binary auditability.

---

## Report a Vulnerability

Please report security vulnerabilities privately via email to **security@clawstack.com** or through GitHub Security Advisories (`security/advisories`) on `ClawStackStudios/HermitCloud-Mobile`. Do **not** open public issues for undisclosed cryptographic or authentication vulnerabilities.
