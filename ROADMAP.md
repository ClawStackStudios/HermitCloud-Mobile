# ROADMAP.md — HermitCloud Mobile

## Milestone 1 — `v0.0.0.1 (Build 1)` Genesis Sovereign Vault (Shipped)

- [x] Native Kotlin 2.2 + Jetpack Compose BOM + AGP 9.1.1 + 16 KB page-aligned SQLCipher 4.6.1
- [x] 1:1 Web/Server Zero-Knowledge Cryptographic Parity (`hermitcloud-shellcryption-v1`, per-asset `FEK`, 4 MiB `HC01` chunked streams, 27-byte `ThumbHash` codec)
- [x] Sovereign Gateway (`SegmentedUrlBar` with LAN HTTP & self-signed TLS, **Claw In** via `.json` / `hu-` ClawKey, **Hatch Identity** with mandatory `.json` backup)
- [x] Hardware-backed `EncryptedDeviceVault`, BiometricPrompt + 6-digit PBKDF2 PIN `LockScreen`, Auto-Retract timer, clock-rollback defense, and Local Panic Wipe
- [x] Chronological `Year → Month → Day` Timeline, `"On This Day"` memories, Explore (`Favorites`, `Videos`, `Cameras`, `#Tags`, `Archive`, `Trash`), Virtual Albums, and `#fragment` Zero-Knowledge Shares
- [x] System Android Photo Picker (`PickMultipleVisualMedia`) + Opt-in `WorkManager` Camera Auto-Backup (`AutoBackupWorker`)

## Milestone 2 — `v0.0.1.0` Offline & Media Polish

- [ ] Offline encrypted original pinning (`Pin for Offline`) with configurable storage budget
- [ ] Swipeable horizontal Lightbox pager across adjacent timeline days
- [ ] Zero-knowledge album-level `#fragment` multi-photo share creation on Android
- [ ] Google Takeout `.zip` archive local importer
