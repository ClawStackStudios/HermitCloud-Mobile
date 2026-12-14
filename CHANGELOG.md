# Changelog

All notable changes to **HermitCloud Mobile** are documented in this file.

## [0.0.0.7] — 2026-12-13 (Build 7)

### Changed
- **Human-Only Auth Wire Parity (`#36`)**: Removed residual `actorType` fields from `TokenExchangeResponseDto` and `MeResponseDto` in `ApiDtos.kt` to match `HermitCloud#5`'s human-only `/api/auth/token` and `/api/auth/me` JSON payloads, with unit test coverage verifying human-only DTO deserialization and `lb-` / `api-` key rejection.

## [0.0.0.6] — 2026-12-13 (Build 6)

### Added
- **Floating Bottom Navigation & Reef Modernist Top Bar (`#22`, `#24`)**: Frosted floating navigation capsule (`Photos`, `Explore`, `Library`) with detached Search pill and `VaultTopBar` featuring brand mark, account `ProfileAvatar` (cached display-name initials), and `Notifications` bell with unread badge, plus `PullToRefreshBox` across primary tabs.
- **Profile Slide-Out Drawer & Notifications Center (`#25`, `#26`)**: Right-edge `ProfileSlideDrawer` consolidating Server & Auto-Backup settings, Trash Bin shortcut, Lock Shell, and Claw Out; Room `v4` (`MIGRATION_3_4`, `notifications` table) + `404`-tolerant `/api/notifications` sync + in-window `NotificationsModal` with `BackHandler` and zero-knowledge wipe on Lock/Claw Out.

### Changed
- **Trash Pill & Favorite Heart Parity (`#21`)**: Replaced corner trash text with `TrashBadgePill` (`🗑️ 59d`), moved Favorite heart to `TopStart` on `DecryptedThumbTile`, and added the **Recent Trash** preview row in `ExploreScreen`.
- **Server-Parity & Zero-ML Cleanup (`#23`, `#27`)**: Retired client-side `lb-` LobsterKey UI/RPC/helpers (`SettingsLobsterKeysScreen`), updated architecture/security/design docs, and enforced banned-term & drift checks in `scripts/audit_docs_drift.py`.

## [0.0.0.5] — 2026-12-05 (Build 5)

### Added
- **Zero-Login Local-First Gallery (`#11`, `#12`, `#13`)**: App boots directly to the unified `PhotosTimelineScreen` without requiring server login; server **Claw In / Hatch** moved to **Settings → Server & Auto-Backup**. Room `v2 → v3` migration (`backed_up_media.remote_asset_id` + `local_media_state`), 32 MiB `LocalThumbnailLoader`, and `LocalMediaRepository`.
- **Lower-Left Cloud Sync Badges & Hybrid Lightbox (`#13`)**: Lower-left `CloudOff` (slash cloud) / `CloudDone` (check cloud) badges on every tile, Favorite hearts relocated to top-left, and `HorizontalPager` hybrid Lightbox playing local `Uri` media offline and `HC01` streams for cloud-only items.
- **Device Folders & Multi-Select Upload (`#14`)**: Added **Folders** browser in `AlbumsScreen` → `DeviceFolderDetailScreen(bucketId)` with multi-select **`Upload Selected (N)`** for un-uploaded items.
- **Unified 60d Cloud / 30d Local Trash Bin (`#15`)**: Added `LocalTrashHelper` (Android 11+ 30-day OS Trash + API 24–29 permanent-delete warning), optional *"Also move local device copy to Android Trash"* checkbox, unified Cloud + Device Trash in `TrashBinScreen`, and `TrashPolicyNoticeCard` in Settings.

## [0.0.0.4] — 2026-12-04 (Build 4)

### Added
- **Dedicated Full-Screen Trash Bin (`TrashBinScreen`)**: Accessible 1 tap from the new prominent **Trash Bin (N)** utility card at the top of **Albums** and via **Open Trash Bin** inside **Settings → Server & Auto-Backup**.
- **Trash Recovery & Countdown UX**: Per-item `Nd left` auto-purge countdown badges, inline `30d / 60d / 90d` server-synced retention chips, **Restore All**, **Empty Trash**, single-item **Restore / Delete Forever** dialog on tap, and multi-select restore on long-press (local device photos are never deleted).

## [0.0.0.3] — 2026-12-04 (Build 3)

### Fixed
- **Strict Device Folder Respect for Auto-Backup**: Added explicit `autoBackupAllFolders` flag (default `false`) so enabling Auto-Backup never uploads unselected folders on the device. Tapping **Auto-Backup** or **Back Up Now** with zero folders selected now opens the folder picker (`Folders: None`) instead of starting a full-device upload.
- **Atomic Folder Selection & Live Worker Enforcement**: `SettingsRepository.toggleAutoBackupBucket` now updates DataStore atomically (clearing `autoBackupAllFolders` when a specific folder is chosen), cancels in-flight immediate backup runs on folder changes, and `AutoBackupWorker` re-checks live folder settings before each item.

### Added
- **Server-Only Trash Bin & 30 / 60 / 90 Day Retention**: Deleting photos in HermitCloud never deletes local device files — only server vault copies move to **Explore → Trash**. Added `TrashRetentionCard` (`30`, `60`, `90` days) in `Settings → Server & Auto-Backup` synced via `GET /api/auth/me` & `PATCH /api/auth/profile`, plus an explicit device-safety & retention banner in the Trash tab.

## [0.0.0.2] — 2026-12-03 (Build 2)

### Fixed
- **ActivityResultRegistry Instant Crash**: Explicitly pinned `androidx.fragment:fragment-ktx:1.8.6` and `androidx.appcompat:appcompat:1.7.0` (resolving transitive `fragment:1.2.5` vs `activity:1.10.1` upper-16-bit `requestCode` crash on `+` FAB Photo Picker, Auto-Backup permission toggle, and Gateway `.json` import/export).
- **Upload Wire Deserialization**: Replaced `Map<String, Boolean>` on `PUT /api/uploads/:id/thumb` and `DELETE /api/assets/:id` with typed `@Serializable` DTOs (`UploadThumbResponseDto`, `UploadChunkResponseDto`, `DeleteAssetResponseDto`).
- **O(1)-RAM Streaming Dedup HMAC**: Replaced full-file `ArrayList<ByteArray>` buffering in `computeUriDedupHmac` with streaming `AssetStreamCrypto.computeDedupHmacFromStream`, preventing OOM on large videos.
- **Key Zeroization Isolation & 24h Token Auto-Refresh**: Added `EncryptedDeviceVault.withEphemeralKeys` so background workers never mutate UI `inMemoryShellKey`, plus single-flight `401` token refresh via persisted `hashedKey`.
- **Cold-Start Auto-Backup & Failure Handling**: `AutoBackupWorker` now reads DataStore directly (`readCurrent()`), marks `backed_up_media` only on confirmed `Uploaded`/`Duplicate` outcomes, and suppresses `RetractTimeout.IMMEDIATE` during system Photo Picker / permission modals.

### Added
- **Expanded Media Discovery & Controls**: `MediaDiscoveryScanner` covering Images + Videos (`IS_PENDING = 0`, `IS_TRASHED = 0`, up to 250 items per run), `ACCESS_MEDIA_LOCATION` + `MediaStore.setRequireOriginal` GPS preservation, Android 14+ `READ_MEDIA_VISUAL_USER_SELECTED` partial-access warning, **Back Up Now** trigger, **Include Videos** toggle, and **Device Folder** selector in `Settings → Server & Auto-Backup`.
- **Regression Tests**: `ActivityResultCrashRegressionTest` and `UploadPipelineTest`.

## [0.0.0.1] — 2026-12-02 (Build 1)

### Added
- **Zero-Knowledge Cryptographic Core**: Full 1:1 parity with HermitCloud Web/Server (`ShellCryptionEngine` using `hermitcloud-shellcryption-v1`, `AssetStreamCrypto` per-asset `FEK` 3-subkey derivation, 4 MiB `HC01` chunked `AES-256-GCM` stream encryption/decryption, owner-keyed `HMAC-SHA256` deduplication, and 27-byte `ThumbHashCodec`).
- **Hardware-Sealed Device Vault & Auto-Retract**: `EncryptedDeviceVault`, `BiometricAuthManager`, 100k-iteration PBKDF2 `PinAuthManager` with 5-attempt lockout, `VaultLockManager` with volatile RAM zeroization, decrypted `Bitmap` LRU eviction, and negative clock-rollback defense.
- **Sovereign Gateway**: `SegmentedUrlBar` supporting `https://`, LAN `http://`, and self-signed Home-Lab TLS certificates; **Claw In** (`.json` Identity File or 67-char `hu-` ClawKey) and **Hatch Identity** with mandatory `.json` backup confirmation and single-use `inv_` invite tokens.
- **Reef Modernist UI & Encrypted Playback**: Chronological `Year → Month → Day` `PhotosTimelineScreen`, pinch-to-zoom `LightboxScreen`, RAM-only HTTP `Range` encrypted video player (`HcChunkedMediaDataSource`), `ExploreScreen` (`Favorites`, `Videos`, `Cameras`, `#Tags`, `Archive`, `Trash`), `AlbumsScreen`, `#fragment` share links, and 5 `Settings` sub-screens (`Abyssal Dark` + `Ocean Mist Light` + 6 Reef accents).
- **Camera Ingestion (Option A)**: Zero-permission Android Photo Picker (`PickMultipleVisualMedia`) + opt-in `WorkManager` `AutoBackupWorker`.
