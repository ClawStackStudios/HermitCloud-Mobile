# Active Context — HermitCloud Mobile (Sliding Window: Latest 10)

## Current Focus
- Genesis `v0.0.0.1 (Build 1)` Android client scaffold complete; pushing to `ClawStackStudios/HermitCloud-Mobile` and verifying GitHub Actions Cloud CI (`audit_docs_drift.py`, `testDebugUnitTest`, `assembleDebug`).

## Recent Events
1. **2026-12-02 — Stroke 1–3 Core Bedrock**: Initialized Gradle 9.3.1, AGP 9.1.1, Kotlin 2.2.10, Compose BOM 2024.09.00, 16 KB page-aligned SQLCipher 4.6.1, Ktor 2.3.12, `ShellCryptionEngine` (`hermitcloud-shellcryption-v1`), `AssetStreamCrypto` (`HC01` 4 MiB chunked streams), `ThumbHashCodec`, `EncryptedDeviceVault`, `VaultLockManager`, `HcChunkedMediaDataSource`, `MediaUploadManager`, and `AutoBackupWorker`.
2. **2026-12-02 — Stroke 4 Reef Modernist Compose UI**: Implemented `HermitCloudTheme` (`Abyssal Dark` + `Ocean Mist Light` + 6 Reef accents), `GatewayScreen`, `LockScreen`, `PhotosTimelineScreen`, `LightboxScreen`, `ExploreScreen`, `AlbumsScreen`, `AlbumDetailScreen`, 5 `Settings` sub-screens, and `MainActivity`.
3. **2026-12-02 — Stroke 5 Verification & Docs**: Authored `CryptoAndStreamTest`, `VaultLockAndPinTest`, `DatabaseScopingTest`, root docs, `scripts/audit_docs_drift.py`, and `.github/workflows/{ci,pr-check,release}.yml`.
