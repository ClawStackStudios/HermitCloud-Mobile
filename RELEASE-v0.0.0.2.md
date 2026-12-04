# HermitCloud Mobile `v0.0.0.2` (Build 2) — Crash Fix & Reliable Auto-Backup

Stability and upload pipeline overhaul resolving the `ActivityResultRegistry` crash and 6 downstream upload/auto-backup issues.

## Highlights

- **Fixed Instant Crash on `+` FAB, Auto-Backup Toggle & Gateway Pickers**: Pinned `androidx.fragment:fragment-ktx:1.8.6` and `androidx.appcompat:appcompat:1.7.0` alongside `activity:1.10.1` (resolving transitive `fragment:1.2.5` lower-16-bit `requestCode` crash), verified by `ActivityResultCrashRegressionTest`.
- **Upload Pipeline Fixes**: Typed `UploadThumbResponseDto` / `DeleteAssetResponseDto` deserialization, $O(1)$-RAM streaming `computeDedupHmacFromStream` for large 4K videos, and `abortUpload` cleanup on failure.
- **Zero-Knowledge Background Hardening**: `EncryptedDeviceVault.withEphemeralKeys` isolates background worker keys from foreground UI retraction, while `HermitCloudApiClient` performs single-flight `401` token refresh via `hashedKey`.
- **Photos + Videos Auto-Backup**: `MediaDiscoveryScanner` scans Images & Videos (`IS_PENDING = 0`, `IS_TRASHED = 0`, `setRequireOriginal` GPS EXIF preservation) with cold-start DataStore reads, Android 14+ partial-access detection, **Back Up Now**, **Include Videos**, and **Folder Filter** in `Settings → Server & Auto-Backup`.
