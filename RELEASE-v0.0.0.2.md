# HermitCloud Mobile `v0.0.0.2` (Build 2) — Crash Fix & Complete Auto-Backup Overhaul

Stability and end-to-end upload/auto-backup overhaul resolving the `ActivityResultRegistry` crash and all downstream mobile + server pipeline defects.

## Highlights

- **Fixed Instant Crash on `+` FAB, Auto-Backup Toggle & Gateway Pickers**: Pinned `androidx.fragment:fragment-ktx:1.8.6` and `androidx.appcompat:appcompat:1.7.0` alongside `activity:1.10.1` (resolving transitive `fragment:1.2.5` lower-16-bit `requestCode` crash), verified by `ActivityResultCrashRegressionTest`.
- **Upload Pipeline Fixes**: Typed `UploadThumbResponseDto` / `DeleteAssetResponseDto` deserialization, $O(1)$-RAM streaming `computeDedupHmacFromStream` for large 4K videos, direct Room asset upsert on completion, and `abortUpload` cleanup.
- **Zero-Knowledge Background Hardening**: `EncryptedDeviceVault.withEphemeralKeys` isolates background worker keys from foreground UI retraction, while `HermitCloudApiClient` performs single-flight `401` token refresh via `hashedKey`.
- **Photos + Videos Auto-Backup & Reactive Sync**: `MediaDiscoveryScanner` scans Images & Videos (`IS_PENDING = 0`, `IS_TRASHED = 0`, `setRequireOriginal` GPS EXIF preservation) with cold-start DataStore reads, Room v2 `Migration(1, 2)` (`upload_queue` + composite PK), reactive `ContentUriTriggers`, `dataSync` ForegroundService live progress, paginated `GET /api/assets` sync, **Back Up Now**, **Include Videos**, and **Folder Filter**.
