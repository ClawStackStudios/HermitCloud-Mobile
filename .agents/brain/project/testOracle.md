# Test Oracle — HermitCloud Mobile

## Automated Gates (`.github/workflows/ci.yml`)
1. `python3 scripts/audit_docs_drift.py` — Version parity, Zero-ML dependency check, `<= 500` line ceiling, `RELEASE-PLAY.md` `< 500` chars, hyperlink integrity.
2. `./gradlew testDebugUnitTest --no-daemon`:
   - `CryptoAndStreamTest`: `ClawCrypto`, `ShellCryptionEngine` (`hermitcloud-shellcryption-v1`), `AssetStreamCrypto` multi-chunk `HC01` + truncation defense + GPS stripping + `DedupHmac`, `ThumbHashCodec`.
   - `VaultLockAndPinTest` (Robolectric SDK 34): `EncryptedDeviceVault` zeroization, `VaultLockManager` timeout + cache-purge callback + clock-rollback defense, `PinAuthManager` 5-attempt lockout.
   - `DatabaseScopingTest` (Robolectric SDK 34): Strict `owner_uuid` isolation across `AssetDao`, `AlbumDao`, and `BackedUpMediaDao`.
3. `./gradlew assembleDebug --no-daemon` — Full KSP Room codegen, Compose compiler, resource linking, and APK packaging.
