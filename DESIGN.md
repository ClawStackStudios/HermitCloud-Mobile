# DESIGN.md — Reef Modernist Visual System (HermitCloud Mobile)

## 1. Design Philosophy

**HermitCloud Mobile** embodies the **Reef Modernist** visual language shared across **ClawStack Studios©™**:
- **Zero Tonal Drop-Shadow Noise**: Surfaces rely on crisp `0.dp` tonal elevation and `1.dp` structural hairline borders (`#1F2937` in Abyssal Dark, `#E2E8F0` in Ocean Mist Light) so user photography commands 100% of visual depth.
- **Dual Polarity + 6 Reef Swatches**: Ships with **Abyssal Dark** (`#0A0F14` base, `#111822` surface) as default and **Ocean Mist Light** (`#F8FAFC` base, `#FFFFFF` surface), paired with **Ocean Cyan** (`#06B6D4`) for primary vault controls and **Warm Amber** (`#F59E0B`) for notification highlights and cleartext LAN warnings.
- **Immersive Lightbox Invariant**: Regardless of Light or Dark shell polarity, `LightboxScreen` renders against pure `AbyssalBaseDark` (`#0A0F14`) so photo dynamic range is never washed out.

---

## 2. Floating Shell & Tile Anatomy

- **Shared `VaultTopBar`**: Houses Title + Subtitle on the left, optional `+` Add Media / Create Album (Slot 1), Notification Bell with unread dot (Slot 2), and `34.dp` circular Profile Initials Avatar (`PersonOutline` in Local-First mode, Slot 3).
- **Floating Bottom Controls (`FloatingBottomNavRow`)**: Translucent 3-tab floating FAB pill (`Photos`, `Explore`, `Albums`) paired with a detached `52.dp` circular Search FAB on its right. Anchored strictly with `navigationBarsPadding()` (never `imePadding()`), auto-hides during multi-select, and clears `96.dp` bottom grid/list `contentPadding`.
- **In-Window Overlays (`ProfileSlideDrawer` & `NotificationsModal`)**: Rendered inside the root `Box` strictly beneath `LockScreen` so neither overlay can leak over the lock screen.
- **Tile Corner Anatomy (`GalleryThumbTile`, `DecryptedThumbTile`, `TrashBadgePill`)**:
  - `TopStart`: Favorite heart (`CircleShape` dark scrim)
  - `TopEnd`: Multi-select circle
  - `BottomStart`: `CloudDone` (`OceanCyan`) / `CloudOff` sync badge or `TrashBadgePill` (`CloudDone` 60d / `CloudOff` 30d)
  - `BottomEnd`: Video duration pill

---

## 3. Ergonomics & Mobile Guardrails

- **Touch Targets**: All primary buttons, floating navigation destinations, PIN keys (`68.dp`), and segmented protocol controls (`56.dp`) meet or exceed `48.dp` accessibility minimums.
- **Edge-to-Edge & IME Discipline**: Root `Scaffold` sets `contentWindowInsets = WindowInsets(0, 0, 0, 0)` while individual screens apply `.statusBarsPadding()` and `.imePadding()` inside scrollable containers.
- **Instant Progressive Reveal**: Every cloud grid tile renders a smooth 27-byte `3×3` RGB `ThumbHash` placeholder decrypted from Layer-1 `privateExif` before streaming the WebP thumbnail.
