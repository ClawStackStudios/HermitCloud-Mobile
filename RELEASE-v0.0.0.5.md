# HermitCloud Mobile v0.0.0.5 (Build 5)

**Local-First Photo Gallery, Sync Status Badges, Device Folders & Unified 60d/30d Trash**

## Added
- **Zero-Login Local-First Boot (`#11`)**: Opens directly to the photo timeline without requiring server login; server connection & **Claw In / Hatch** live in **Settings → Server & Auto-Backup**, with PIN/Biometric **Lock Shell** protecting both local-only and synced modes.
- **Room v3 & Local Media Engine (`#12`)**: Added `MIGRATION_2_3` (`backed_up_media.remote_asset_id` + `local_media_state`), bounded 32 MiB `LocalThumbnailLoader`, and reactive `LocalMediaRepository`.
- **Unified Gallery & Lower-Left Sync Badges (`#13`)**:
  - Merged `LOCAL_ONLY`, `SYNCED_ON_DEVICE`, and `CLOUD_ONLY` items chronologically with lower-left `CloudOff` (slash cloud) and `CloudDone` (check cloud) badges; Favorite hearts moved to top-left.
  - Hybrid `HorizontalPager` Lightbox plays local `Uri` photos/videos offline and `HC01` encrypted streams for cloud-only items, with single-tap backup and pinch-to-zoom.
- **Device Folders & Multi-Select Upload (`#14`)**: Browse on-device folders in **Library & Folders → Folders** and multi-select un-uploaded items via **`Upload Selected (N)`**.
- **Unified 60d Cloud / 30d Local Trash Bin (`#15`)**: Added optional *"Also move local device copy to Android Trash (30 days)"* checkbox, Android 11+ `MediaStore.createTrashRequest` / `createDeleteRequest` integration (with explicit warning on Android 7–10), unified Cloud + Device Trash sections, and **60-Day Cloud / 30-Day Local** policy notice in Settings.

## Verification
- Automated `scripts/audit_docs_drift.py` (Zero-ML gate, `<= 500` LOC ceiling, docs parity) — **PASS**
- Unit & Robolectric test suites & Debug APK CI (`#47603321191`) — **PASS**
