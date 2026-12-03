# Episodic Decision Log — HermitCloud Mobile (Sliding Window: Max 20)

## 2026-12-02 — Cross-Platform HKDF & HC01 Wire Seam
Aligned `ShellCryptionEngine.HERMITCLOUD_HKDF_INFO` to `"hermitcloud-shellcryption-v1"` (diverging intentionally from `ShellGuard`'s `"clawchives-shellcryption-v1"`) and prefixed `HC01` 20-byte stream headers onto chunk `0` in `MediaUploadManager.kt` to match `HermitCloud/src/server/routes/uploads.ts`.

## 2026-12-02 — Light Mode Polarity & Granularity Split
Wired `HermitCloudTheme` `else -> lightScheme` (`Ocean Mist Light`) instead of `ShellGuard-Mobile`'s hardcoded dark fallback, and extracted `HermitCloudNavHost.kt` so `MainActivity.kt` stays at 204 lines (max file across repo: 397 lines).

## 2026-12-02 — API 24 Safe Timestamps & Robolectric SDK 34 Pin
Used UTC `SimpleDateFormat` instead of `java.time.Instant` to avoid `minSdk = 24` `NewApi` lint traps without coreLibraryDesugaring, and pinned `sdk=34` in `robolectric.properties` so `compileSdk = 36` runs cleanly on Robolectric 4.16.1.
