# HermitCloud Mobile `v0.0.0.1` (Build 1) — Genesis Sovereign Android Vault

Initial native Android companion release (`com.clawstack.hermitcloud`) for the self-hosted **HermitCloud** zero-knowledge photo and video vault.

## Highlights

- **1:1 Zero-Knowledge Web/Server Parity**: Derives `ShellKey` (`hermitcloud-shellcryption-v1`) and per-asset 256-bit `FEK` subkeys locally, encrypting thumbnails, originals, 27-byte `ThumbHash` grids, and GPS coordinates in 4 MiB `HC01` `AES-256-GCM` chunks before upload.
- **100% Zero Machine Learning & Pure FOSS Packaging**: Zero Google ML Kit, zero telemetry, 16 KB page-aligned `SQLCipher 4.6.1`, and `dependenciesInfo` excluded from APKs.
- **Sovereign Gateway & Home-Lab Networking**: Segmented `https://` / `http://` + host + port (`6767`) endpoint bar with self-signed TLS support, **Claw In**, **Hatch Identity**, and `inv_` single-use invite tokens.
- **Hardware-Backed Shell Retraction**: Android Keystore `EncryptedSharedPreferences`, BiometricPrompt + 6-digit PBKDF2 PIN `LockScreen`, Auto-Retract timer, negative clock-rollback defense, and `FLAG_SECURE` Recents protection.
- **Chronological Timeline & Option-A Camera Ingestion**: `Year → Month → Day` photo grid, RAM-only encrypted HTTP `Range` video player, `#fragment` share links, Android Photo Picker, and opt-in `WorkManager` Camera Auto-Backup.
