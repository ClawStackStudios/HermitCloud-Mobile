# ROADMAP.md — HermitCloud Mobile

## Milestone 1 — `v0.0.0.1 (Build 1)` Genesis Sovereign Vault (Shipped)

- [x] Native Kotlin 2.2 + Jetpack Compose BOM + AGP 9.1.1 + 16 KB page-aligned SQLCipher 4.6.1
- [x] 1:1 Web/Server Zero-Knowledge Cryptographic Parity (`hermitcloud-shellcryption-v1`, per-asset `FEK`, 4 MiB `HC01` chunked streams, 27-byte `ThumbHash` codec)
- [x] Sovereign Gateway, `LockScreen`, `Year → Month → Day` Timeline, `Lightbox`, `Explore`, `Albums`, and `Settings`

## Milestone 2 — `v0.0.0.2 (Build 2)` Crash Fix & Reliable Auto-Backup (Stroke A — Shipped)

- [x] Fix `ActivityResultRegistry` upper-16-bit `requestCode` crash (`fragment-ktx:1.8.6` + `appcompat:1.7.0`) ([#1](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/1))
- [x] Fix `PUT /api/uploads/:id/thumb` & `DELETE /api/assets/:id` JSON DTO mismatches ([#2](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/2))
- [x] Streaming $O(1)$-RAM Dedup HMAC, `withEphemeralKeys` isolation, and single-flight `401` token refresh ([#3](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/3))
- [x] Cold-start DataStore `readCurrent()`, paginated Images+Videos scanner, `setRequireOriginal`, Android 14+ partial-access UX, Folder filter & **Back Up Now** ([#4](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/4))
- [x] Robolectric `MainActivity` ActivityResult + Upload Pipeline regression tests ([#5](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/5))

## Milestone 3 — `v0.0.0.3` Persistent Queue, Reactive Triggers & Resumable Sync (Stroke B — Planned)

- [ ] Persistent SQLCipher `upload_queue` (`Migration(1, 2)`), reactive `ContentUriTriggers`, and Android 14–16 `dataSync` FGS live progress ([#6](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/6))
- [ ] Paginated `GET /api/assets` sync & direct Room upsert on upload completion ([#7](https://github.com/ClawStackStudios/HermitCloud-Mobile/issues/7))
- [ ] Server-side upload chunk rate-limit bucket, disk-persisted resumable staging, and Web streaming HMAC ([`HermitCloud#1`](https://github.com/ClawStackStudios/HermitCloud/issues/1))

## Milestone 4 — `v0.0.1.0` Offline & Media Polish

- [ ] Offline encrypted original pinning (`Pin for Offline`) with configurable storage budget
- [ ] Swipeable horizontal Lightbox pager across adjacent timeline days
- [ ] Zero-knowledge album-level `#fragment` multi-photo share creation on Android
- [ ] Google Takeout `.zip` archive local importer
