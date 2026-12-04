# HermitCloud Mobile v0.0.0.4 (Build 4)

**Dedicated Full-Screen Trash Bin & Quick-Access Placement**

## Added
- **Prominent Trash Bin Card in Albums**: Added a dedicated **Trash Bin (N)** utility card at the top of **Albums** showing live trashed item count, red highlight when non-empty, and active auto-purge window (`30 / 60 / 90` days) — keeping the bottom navbar clean at 4 tabs.
- **Dedicated Full-Screen `TrashBinScreen`**:
  - Per-item **`Nd left`** countdown badges before automatic server purge.
  - Inline **`30d / 60d / 90d`** retention chips synced with your HermitCloud server (`PATCH /api/auth/profile`).
  - **Restore All**, **Empty Trash**, single-item **Restore / Delete Forever** dialog on tap, and multi-select restore on long-press.
  - Explicit reassurance that **local device photos are never deleted** — only server vault copies move to Trash.
- **Settings Shortcut**: Added an **Open Trash Bin (N)** button directly inside **Settings → Server & Auto-Backup** (`TrashRetentionCard`).

## Verification
- Automated `scripts/audit_docs_drift.py` (Zero-ML gate, `<= 500` LOC ceiling, docs parity) — **PASS**
- Unit & Robolectric test suites & Debug APK CI (`#47349135137`) — **PASS**
