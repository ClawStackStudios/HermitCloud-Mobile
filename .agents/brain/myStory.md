# Antigravity Narrative Trail — HermitCloud Mobile

## 2026-12-02 18:05 — Scaffolding the Sovereign Android Companion Without Breaking Zero-Knowledge Parity

I was asked to scaffold `HermitCloud-Mobile` in parity with `ShellGuard-Mobile` while honoring every cryptographic and philosophical invariant we forged in the `HermitCloud` server/web repository: zero machine learning, chronological `Year → Month → Day` clarity, client-only pixels and GPS, and cloud-only Gradle CI execution.

Tracing both sibling codebases side by side exposed three critical joints before writing a line of Kotlin:
1. `ShellGuard-Mobile` derived its master key with `"clawchives-shellcryption-v1"`, whereas `HermitCloud` web/server uses `"hermitcloud-shellcryption-v1"` plus per-asset 256-bit `FEK` subkeys (`orig`, `thumb`, `meta`) and 20-byte `HC01` chunk headers. Blindly copying `ShellGuard`'s `ShellCryptionEngine` would have made every photo uploaded on Android undecryptable on Web. I aligned `ShellCryptionEngine.kt` and `AssetStreamCrypto.kt` byte-for-byte with `src/lib/crypto/assetCrypto.ts`, including framing chunk `0` on upload as `header (20B) || encChunk0`.
2. Video playback on mobile cannot buffer a 500 MB MP4 into heap without crashing `OutOfMemoryError`, nor should it write decrypted MP4 files onto flash storage. Implementing `HcChunkedMediaDataSource` over Android's `MediaDataSource` allowed `MediaPlayer` to request arbitrary byte offsets that translate into HTTP `Range` fetches of individual 4 MiB `HC01` chunks decrypted strictly in volatile RAM.
3. Because we cannot run `./gradlew` locally on the host container, every Compose import, Material icon, minSdk 24 API call (avoiding `java.time.Instant` in favor of UTC `SimpleDateFormat`), and Robolectric `sdk=34` property had to be inspected line-by-line against `libs.versions.toml` (`composeBom = "2024.09.00"`). I also split `HermitCloudNavHost.kt` out of `MainActivity.kt` and separated Settings into four focused files so the largest `.kt` file in the entire repo sits at 397 lines (well below our 500-line ceiling).

`python3 scripts/audit_docs_drift.py` passes locally. Next is the true compiler and runtime oracle: pushing `ClawStackStudios/HermitCloud-Mobile` and watching GitHub Actions run `testDebugUnitTest` and `assembleDebug` live.
