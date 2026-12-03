# Decisions Made — HermitCloud Mobile

## Option-A Dual Camera Ingestion (System Photo Picker + Opt-In WorkManager Auto-Backup) — 2026-12-02 13:04

**Context**: Choosing how HermitCloud Mobile ingests photos and videos on Android while preserving sovereign privacy and minimal permissions.
**Options considered**:
- Broad `READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` required upfront on launch — intrusive for users who only want selective encrypted uploads.
- Manual Android Photo Picker (`PickMultipleVisualMedia`, zero storage permission) by default + opt-in `WorkManager` `AutoBackupWorker` in `Settings → Server & Auto-Backup` requesting media permissions only when toggled on.
**Chosen**: Option A — Photo Picker default + opt-in `WorkManager` Auto-Backup with owner-keyed `HMAC-SHA256` deduplication.
**Why**: Respects sovereign minimalism out of the box while giving home-lab owners hands-free encrypted camera backup when desired.
**Confidence**: high — matches Google Play photo permission policy and user preference.
**Outcome**: Implemented in `PhotosTimelineScreen.kt`, `MediaUploadManager.kt`, `AutoBackupWorker.kt`, and `SettingsGeneralScreens.kt`.
**Pattern reference**: New pattern — first instance in `HermitCloud-Mobile`.

## RAM-Only `MediaDataSource` for Encrypted Video Streaming — 2026-12-02 17:30

**Context**: Playing multi-chunk `HC01` encrypted videos inside `LightboxScreen` without exhausting heap or leaking plaintext `.mp4` temp files to disk.
**Options considered**:
- Decrypt full video to `cacheDir` temp file and delete on close — risks residual plaintext blocks on flash storage if process crashes.
- Implement `android.media.MediaDataSource` (`HcChunkedMediaDataSource`) translating `readAt(position, ...)` into HTTP `Range` requests per 4 MiB `HC01` chunk in RAM.
**Chosen**: `HcChunkedMediaDataSource` with single-chunk volatile RAM caching zeroized on `close()`.
**Why**: Preserves HermitCloud's zero-plaintext-on-disk invariant while keeping memory bounded to ~4 MiB regardless of video duration.
**Confidence**: high — `MediaDataSource` is native since API 23 (`minSdk = 24`).
**Outcome**: Implemented in `HcChunkedMediaDataSource.kt` and wired into `LightboxScreen.kt`.
**Pattern reference**: Mobile counterpart to `HermitCloud` web Range chunked streaming.
