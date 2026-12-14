# SECURITY.md — HermitCloud Mobile Security Policy

## Supported Versions

| Version | Build | Supported |
|---|---|---|
| `0.0.0.7` | `7` | ✅ Active |
| `0.0.0.6` | `6` | ❌ Superseded |
| `0.0.0.5` | `5` | ❌ Superseded |
| `0.0.0.4` | `4` | ⚠️ Superseded (upgrade recommended) |
| `0.0.0.3` | `3` | ⚠️ Superseded (upgrade recommended) |
| `0.0.0.2` | `2` | ⚠️ Superseded (upgrade recommended) |
| `0.0.0.1` | `1` | ⚠️ Superseded (upgrade recommended) |

---

## Zero-Knowledge Security Architecture

1. **Client-Only Key Material (100% Human-Sovereign)**:
   - Your 67-character `hu-` **ClawKey©™** never leaves your device in plaintext. Authentication exchanges `SHA-256(huKey)` for a revocable bearer session token.
   - `ShellKey` (`hermitcloud-shellcryption-v1`) and `DedupKey` (`hermitcloud-dedup-hmac-v1`) are derived locally via `HKDF-SHA256`.
   - Zero third-party agent keys or agent sessions exist in HermitCloud Mobile.
2. **Hardware-Backed Storage, Local-First Lock & `Lock Shell`**:
   - Long-lived session tokens, wrapped keys, and cached `displayName` reside inside Android Keystore-backed `EncryptedSharedPreferences` (`AES256_SIV` keys + `AES256_GCM` values), with `android:allowBackup="false"` enforced in `AndroidManifest.xml`.
   - Cached timeline metadata and `cached_notifications` are encrypted at rest via **SQLCipher 4.6.1** (`hermitcloud_encrypted.db`, Room `v4`) and scoped strictly by `owner_uuid`.
   - **Local-First PIN / Biometric Lock**: Users browsing strictly on-device can arm a 6-digit PBKDF2 PIN or Biometric prompt without connecting a server.
   - Triggering **Lock Shell** (manual lock, background timeout, or negative clock-rollback detection) zeroizes RAM byte arrays, evicts all decrypted `Bitmap` thumbnails from memory, and auto-closes all in-window overlays (`ProfileSlideDrawer`, `NotificationsModal`) rendered strictly beneath `LockScreen`.
   - **Disconnect / Panic Wipe**: Disconnecting purges `displayName` and `cached_notifications` for the active `owner_uuid`; Panic Wipe deletes the entire SQLCipher database and Keystore preferences.
3. **Unified Trash Retention Boundaries (60d Cloud / 30d Local)**:
   - Cloud Vault Trash retains deleted server assets for **60 days**; Android 11+ (`API 30+`) OS Trash retains device media for **30 days** (`API 24–29` explicitly warns before immediate local deletion).
4. **Screen Capture & Task Switcher Hardening**:
   - Release builds enable `WindowManager.LayoutParams.FLAG_SECURE` by default so Android Recents snapshots and unauthorized screen recorders cannot capture decrypted photos or in-window notification modals.
5. **Zero-ML & Zero Third-Party Telemetry**:
   - Zero Google ML Kit, zero Firebase/Crashlytics/FCM, zero analytics trackers, and `dependenciesInfo` disabled in APKs for FOSS binary auditability.

---

## Report a Vulnerability

Please report security vulnerabilities privately via email to **security@clawstack.com** or through GitHub Security Advisories (`security/advisories`) on `ClawStackStudios/HermitCloud-Mobile`. Do **not** open public issues for undisclosed cryptographic or authentication vulnerabilities.
