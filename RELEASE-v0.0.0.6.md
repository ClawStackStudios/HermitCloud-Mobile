# HermitCloud Mobile v0.0.0.6 (Build 6)

**Reef Modernist Navigation, Profile Slide-Out Drawer, Notifications Center & Server-Parity Cleanup**

## Added
- **Floating Bottom Navigation & Unified Top Bar (`#22`, `#24`)**:
  - Added frosted `FloatingBottomNavRow` capsule (`Photos`, `Explore`, `Library`) with detached Search pill and `AlbumsComponents` refactor.
  - Added `VaultTopBar` with brand mark, cached-initial `ProfileAvatar`, and `Notifications` bell with unread badge, plus `PullToRefreshBox` across `Photos`, `Explore`, and `Albums`.
- **Profile Slide-Out Drawer (`#25`)**: Consolidated Server & Auto-Backup, Trash Bin, Lock Shell, and Claw Out into a right-edge `ProfileSlideDrawer`, retiring `SettingsHubScreen`.
- **Notifications Center (`#26`)**: Upgraded Room to `v4` (`MIGRATION_3_4` + `notifications` table), added `404`-tolerant `/api/notifications` sync (`NotificationRepository`), and built `NotificationsModal` with `BackHandler` support and zero-knowledge wipe on Lock / Claw Out.

## Changed
- **Trash Pill & Favorite Heart Parity (`#21`)**: Added `TrashBadgePill` (`🗑️ 59d`), relocated Favorite heart to `TopStart` on `DecryptedThumbTile`, and added the **Recent Trash** preview row in `ExploreScreen`.
- **Zero-ML & Server-Parity Cleanup (`#23`, `#27`)**: Removed client-side `lb-` LobsterKey management (`SettingsLobsterKeysScreen`, `/api/agent-keys` client methods, `ClawCrypto` `lb-` helpers), synced root documentation, and added banned-term checks to `scripts/audit_docs_drift.py`.

## Verification
- Automated `scripts/audit_docs_drift.py` (Zero-ML gate, `<= 500` LOC ceiling, docs parity) — **PASS**
- Unit & Robolectric test suites & Debug APK CI (`#49189255549`) — **PASS**
