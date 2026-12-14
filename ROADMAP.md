# ROADMAP.md — HermitCloud Mobile

## Milestone 1 — `v0.0.0.1 (Build 1)` Genesis Sovereign Vault (Shipped)

- [x] Native Kotlin 2.2 + Jetpack Compose BOM + AGP 9.1.1 + 16 KB page-aligned SQLCipher 4.6.1
- [x] 1:1 Web/Server Zero-Knowledge Cryptographic Parity (`hermitcloud-shellcryption-v1`, per-asset `FEK`, 4 MiB `HC01` chunked streams, 27-byte `ThumbHash` codec)
- [x] Sovereign Gateway, `LockScreen`, `Year → Month → Day` Timeline, `Lightbox`, `Explore`, `Albums`, and `Settings`

## Milestone 2 — `v0.0.0.2 (Build 2)` Crash Fix & Complete Auto-Backup Overhaul (Shipped)

- [x] Fix `ActivityResultRegistry` upper-16-bit `requestCode` crash (`fragment-ktx:1.8.6` + `appcompat:1.7.0`) ([#1](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/1))
- [x] Fix `PUT /api/uploads/:id/thumb` & `DELETE /api/assets/:id` JSON DTO mismatches ([#2](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/2))
- [x] Streaming $O(1)$-RAM Dedup HMAC, `withEphemeralKeys` isolation, and single-flight `401` token refresh ([#3](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/3))
- [x] Cold-start DataStore `readCurrent()`, paginated Images+Videos scanner, `setRequireOriginal`, Android 14+ partial-access UX, Folder filter & **Back Up Now** ([#4](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/4))
- [x] Robolectric `MainActivity` ActivityResult + Upload Pipeline regression tests ([#5](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/5))
- [x] Persistent SQLCipher `upload_queue` (`Migration(1, 2)`), reactive `ContentUriTriggers`, `dataSync` FGS live progress & notification channel ([#6](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/6))
- [x] Paginated `GET /api/assets` sync & direct Room asset upsert on upload completion ([#7](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/7))
- [x] Server-side upload chunk rate-limit bucket, disk-persisted resumable staging, and Web streaming HMAC ([`HermitCloud#1`](https://github.com/ClawStackStudios/HermitCloud/issues/1))

## Milestone 3 — `v0.0.0.3` & `v0.0.0.4` Local-First Gallery, Swipe Lightbox & Dedicated Trash Bin (Shipped)

- [x] Fullscreen `HorizontalPager` swipe in `LightboxScreen` ([#8](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/8)) & `Lock Shell` copy ([#9](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/9))
- [x] Local-First Gallery (`LocalMediaRepository`, `GalleryThumbTile` `CloudOff`/`CloudDone` badges, `Migration(2, 3)` `local_media_state`) ([#12](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/12), [#13](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/13))
- [x] Device Folders + Multi-Select `Upload Selected (N)` & Unified 60d Cloud / 30d Local `TrashBinScreen` ([#14](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/14), [#15](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/15))

## Milestone 4 — `v0.0.0.5 (Build 5)` Zero-Login Boot & Local+Synced PIN Lock (Shipped)

- [x] Zero-login boot directly into Local-First Gallery, Settings Gateway entry, and Local+Synced PIN/Biometric lock ([#11](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/11))

## Milestone 5 — `v0.0.0.6 (Build 6)` Agent-Free Floating Shell & Self-Hosted Notifications (Shipped)

- [x] `CloudDone` / `CloudOff` sync badges on `TrashBinScreen` & `ExploreScreen` Trash tiles ([#21](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/21))
- [x] Remove legacy agent key UI, API endpoints, DTOs & crypto helpers ([#23](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/23))
- [x] 3-tab floating FAB pill + detached right-side Search FAB ([#22](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/22))
- [x] Shared `VaultTopBar` (`+` Add, Bell, offline-cached Profile Initials) & Material 3 `PullToRefreshBox` ([#24](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/24))
- [x] Right-side slide-in `ProfileSlideDrawer` & retire `SettingsHubScreen` ([#25](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/25))
- [x] In-window `NotificationsModal`, Room `v4` (`cached_notifications`), and `404`-tolerant `/api/notifications` sync ([#26](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/26))
- [x] Living-doc parity & upgraded `audit_docs_drift.py` banned-term gate ([#27](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/27))

## Milestone 6 — `v0.0.0.7 (Build 7)` Human-Only Auth Wire-Contract Parity (Shipped)

- [x] Finalize human-only auth wire parity (`actorType` removal from `TokenExchangeResponseDto` & `MeResponseDto`, human-only DTO & non-`hu-` rejection tests) ([#36](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/36))
