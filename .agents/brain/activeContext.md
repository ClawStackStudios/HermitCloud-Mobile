# Active Context — HermitCloud Mobile (Sliding Window: Latest 10)

## Current Focus
- `v0.0.0.2 (Build 2)` — Stroke A complete: fixed `fragment:1.2.5` vs `activity:1.10.1` `requestCode` instant crash + all 6 P0 upload/auto-backup pipeline defects, added `MediaDiscoveryScanner`, Android 14+ partial-access UX, **Back Up Now**, and Robolectric regression tests. Running CI & closing Issues `#1`–`#5`.

## Recent Events
1. **2026-12-03 — Crash Forensics & 19-Rung Blueprint**: Verified `fragment:1.2.5` in `manifest-merger-release-report.txt` as the deterministic root cause of all 4 `ActivityResultRegistry` crashes; identified 6 downstream P0 upload/auto-backup defects.
2. **2026-12-03 — GitHub Milestones & Issues**: Registered Milestone 1 (`v0.0.0.2`, `#1`–`#5`), Milestone 2 (`v0.0.0.3`, `#6`–`#7`), and server-side `HermitCloud#1`.
3. **2026-12-03 — Stroke A Implementation (`v0.0.0.2`)**: Pinned `fragment-ktx:1.8.6` & `appcompat:1.7.0`, fixed `UploadThumbResponseDto`/`DeleteAssetResponseDto`, added $O(1)$-RAM `computeDedupHmacFromStream`, `withEphemeralKeys`, single-flight `401` refresh, `readCurrent()`, `MediaDiscoveryScanner`, and `ActivityResultCrashRegressionTest` + `UploadPipelineTest`.
