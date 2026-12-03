# AGENTS.md — HermitCloud Mobile Project Rules & Invariants

## 1. Meaning & Purpose

- **Mission**: Native Android companion (`Kotlin 2.2` + `Jetpack Compose` + `SQLCipher` + `Ktor`) for **HermitCloud©™**, the self-hosted, zero-knowledge chronological photo and video vault built for **ClawStack Studios©™**.
- **100% Zero Machine Learning by Principle**: Zero Google ML Kit, zero TFLite/ONNX models, zero facial recognition, zero background indexing burn. Organization is strictly chronological (`Year → Month → Day`), deterministic (`EXIF` camera facets, `#tags`, virtual albums), and optionally curated by Layer-2 `lb-` **LobsterKeys©™**.
- **Byte-for-Byte Web/Server Cryptographic Parity**: Uses `HERMITCLOUD_HKDF_INFO = "hermitcloud-shellcryption-v1"` (`ShellCryptionEngine.kt`) and 4 MiB `HC01` chunked `AES-256-GCM` streams (`AssetStreamCrypto.kt`) so photos uploaded from Android decrypt natively on Web and vice versa.

---

## 2. Top-Level Invariables

1. **Zero-Knowledge by Construction**: Plaintext `hu-` **ClawKeys©™**, unwrapped per-asset `FEK`s, decrypted thumbnails/originals, `ThumbHash` grids, GPS coordinates, and URL `#fragment` share secrets NEVER touch the network or unencrypted disk.
2. **Volatile RAM Zeroization on Retract**: Locking the vault (`VaultLockManager.lockVaultNow()`) immediately zeroizes `inMemoryShellKey` and `inMemoryDedupKey` (`ByteArray.fill(0)`) AND evicts the 32 MiB RAM `LruCache<String, Bitmap>` (`ThumbnailCacheManager.purgeVolatileMemory()`).
3. **Mandatory Tenant Scoping**: Every Room DAO query in `VaultDaos.kt` scopes strictly by `WHERE owner_uuid = :ownerUuid`.
4. **Sovereign Permission Minimalism (Option A)**: Default ingestion uses the system **Android Photo Picker** (`PickMultipleVisualMedia` — zero broad storage permission). Media permissions (`READ_MEDIA_IMAGES` / `READ_MEDIA_VIDEO` / `READ_EXTERNAL_STORAGE`) are requested ONLY if the user explicitly opts into `WorkManager` Camera Auto-Backup.
5. **16 KB Page-Size & Pure FOSS Reproducibility**: `sqlcipher-android:4.6.1`, `useLegacyPackaging = false`, and `dependenciesInfo { includeInApk = false; includeInBundle = true }`.
6. **File Granularity Ceiling**: Target `~150–300` lines per `.kt` file; **500 lines is the hard ceiling**.
7. **Zero Heavy Local Gradle Runs & Living Docs**: Never run `./gradlew` locally on constrained hosts — run `python3 scripts/audit_docs_drift.py` locally (`< 1s`) and verify via GitHub Actions Cloud CI (`gh run watch`).

---

## 3. Navigation & Seams

- **Crypto & Hardware Vault (`app/src/main/java/com/clawstack/hermitcloud/crypto/`)**: `ClawCrypto.kt`, `ShellCryptionEngine.kt`, `AssetStreamCrypto.kt`, `ThumbHashCodec.kt`, `EncryptedDeviceVault.kt`, `PinAuthManager.kt`, `BiometricAuthManager.kt`, `VaultLockManager.kt`.
- **Encrypted Cache & Transport (`data/`)**: `HermitCloudDatabase.kt` (SQLCipher 4.6.1), `ThumbnailCacheManager.kt`, `HcChunkedMediaDataSource.kt` (RAM-only encrypted video streaming), `AndroidMediaInspector.kt`, `KtorClientProvider.kt`, `HermitCloudApiClient.kt`, `VaultRepository.kt`, `MediaUploadManager.kt`, `AutoBackupWorker.kt`.
- **Reef Modernist Compose UI (`ui/`)**: `theme/{Color,Theme}.kt`, `components/{DecryptedThumbTile,SegmentedUrlBar,PinPadView,UploadProgressBanner}.kt`, `screens/{gateway,lock,timeline,lightbox,explore,albums,settings}/*`.
- **Verification Oracles (`app/src/test/`)**: `CryptoAndStreamTest.kt`, `VaultLockAndPinTest.kt`, `DatabaseScopingTest.kt`.
