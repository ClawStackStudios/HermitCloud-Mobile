# HermitCloud Mobile v0.0.0.3 (Build 3)

**Folder Respect & Server-Only Trash Bin Retention**

## Fixed
- **Strict Device Folder Respect for Auto-Backup**: Added an explicit `autoBackupAllFolders` flag (default `false`) so enabling Auto-Backup never uploads unselected folders on the device. Enabling Auto-Backup or tapping **Back Up Now** with zero folders selected opens **Select Backup Folders** (`Folders: None`) instead of launching a full-device upload.
- **Atomic Folder Selection & Live In-Flight Enforcement**: `SettingsRepository.toggleAutoBackupBucket` now updates DataStore atomically (automatically clearing `autoBackupAllFolders` when a specific folder is selected), cancels any active immediate backup run when folder selections change, and `AutoBackupWorker` re-checks live folder settings before each item.

## Added
- **Server-Only Trash Bin & 30 / 60 / 90 Day Retention**:
  - Deleting photos in HermitCloud **never deletes local device photos** — only server vault copies move to **Explore → Trash**.
  - Added **Trash Bin Retention** (`30 days`, `60 days`, `90 days`) in **Settings → Server & Auto-Backup**, synced with the HermitCloud server (`GET /api/auth/me` & `PATCH /api/auth/profile`) for automated server-side purge of expired trashed items.
  - Added an explicit device-photo safety & active retention banner in **Explore → Trash** and updated the **Empty Trash** confirmation copy.

## Verification
- Automated `scripts/audit_docs_drift.py` (Zero-ML gate, `<= 500` LOC ceiling, docs parity) — **PASS**
- Unit & Robolectric test suites (`UploadPipelineTest`, `ActivityResultCrashRegressionTest`, crypto & vault tests) — **PASS**
- Requires HermitCloud Server `f1a5cb2`+ (migration `0004_trash_retention`) for server-synced 30/60/90-day Trash Bin retention.
