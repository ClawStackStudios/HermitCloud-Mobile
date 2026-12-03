# Changelog

All notable changes to **HermitCloud Mobile** are documented in this file.

## [0.0.0.1] — 2026-12-02 (Build 1)

### Added
- **Zero-Knowledge Cryptographic Core**: Full 1:1 parity with HermitCloud Web/Server (`ShellCryptionEngine` using `hermitcloud-shellcryption-v1`, `AssetStreamCrypto` per-asset `FEK` 3-subkey derivation, 4 MiB `HC01` chunked `AES-256-GCM` stream encryption/decryption, owner-keyed `HMAC-SHA256` deduplication, and 27-byte `ThumbHashCodec`).
- **Hardware-Sealed Device Vault & Auto-Retract**: `EncryptedDeviceVault`, `BiometricAuthManager`, 100k-iteration PBKDF2 `PinAuthManager` with 5-attempt lockout, `VaultLockManager` with volatile RAM zeroization, decrypted `Bitmap` LRU eviction, and negative clock-rollback defense.
- **Sovereign Gateway**: `SegmentedUrlBar` supporting `https://`, LAN `http://`, and self-signed Home-Lab TLS certificates; **Claw In** (`.json` Identity File or 67-char `hu-` ClawKey) and **Hatch Identity** with mandatory `.json` backup confirmation and single-use `inv_` invite tokens.
- **Reef Modernist UI & Encrypted Playback**: Chronological `Year → Month → Day` `PhotosTimelineScreen`, pinch-to-zoom `LightboxScreen`, RAM-only HTTP `Range` encrypted video player (`HcChunkedMediaDataSource`), `ExploreScreen` (`Favorites`, `Videos`, `Cameras`, `#Tags`, `Archive`, `Trash`), `AlbumsScreen`, `#fragment` share links, and 5 `Settings` sub-screens (`Abyssal Dark` + `Ocean Mist Light` + 6 Reef accents).
- **Camera Ingestion (Option A)**: Zero-permission Android Photo Picker (`PickMultipleVisualMedia`) + opt-in `WorkManager` `AutoBackupWorker`.
