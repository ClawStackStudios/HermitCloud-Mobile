# Product Context — HermitCloud Mobile

## Why It Exists
Self-hosted photo vaults like Immich bundle multi-container Python ML daemons and store unencrypted server-side thumbnails and GPS coordinates. **HermitCloud Mobile** gives owners a fast, native Android companion where the home-lab server only ever stores sharded `.enc` ciphertext blobs and `MetadataGuard` tables — while preserving smooth progressive `ThumbHash` grids, pinch-to-zoom photos, and streamed encrypted video playback.

## Primary User Flows
1. **Gateway**: Bind `https://` or LAN `http://` Carapace endpoint (`6767`), **Claw In** via `.json` / `hu-` ClawKey or **Hatch Identity** with mandatory `.json` backup.
2. **Timeline & Ingestion**: Browse `Year → Month → Day` grid, pick media via Android Photo Picker, or toggle opt-in `WorkManager` Auto-Backup.
3. **Retraction**: BiometricPrompt + 6-digit PBKDF2 PIN lock zeroizing volatile RAM keys and cached `Bitmap`s on background timeout.
