# DESIGN.md — Reef Modernist Visual System (HermitCloud Mobile)

## 1. Design Philosophy

**HermitCloud Mobile** embodies the **Reef Modernist** visual language shared across **ClawStack Studios©™**:
- **Zero Tonal Drop-Shadow Noise**: Surfaces rely on crisp `0.dp` tonal elevation and `1.dp` structural hairline borders (`#1F2937` in Abyssal Dark, `#E2E8F0` in Ocean Mist Light) so user photography commands 100% of visual depth.
- **Dual Polarity + 6 Reef Swatches**: Ships with **Abyssal Dark** (`#0A0F14` base, `#111822` surface) as default and **Ocean Mist Light** (`#F8FAFC` base, `#FFFFFF` surface), paired with **Ocean Cyan** (`#06B6D4`) for human vault controls and **Warm Amber** (`#F59E0B`) for `lb-` agent keys and cleartext LAN warnings.
- **Immersive Lightbox Invariant**: Regardless of Light or Dark shell polarity, `LightboxScreen` renders against pure `AbyssalBaseDark` (`#0A0F14`) so photo dynamic range is never washed out.

---

## 2. Ergonomics & Mobile Guardrails

- **Touch Targets**: All primary buttons, bottom navigation destinations, PIN keys (`68.dp`), and segmented protocol controls (`56.dp`) meet or exceed `48.dp` accessibility minimums.
- **Edge-to-Edge & IME Discipline**: Root `Scaffold` sets `contentWindowInsets = WindowInsets(0, 0, 0, 0)` while individual screens apply `.statusBarsPadding()`, `.navigationBarsPadding()`, and `.imePadding()` inside scrollable containers.
- **Instant Progressive Reveal**: Every grid tile (`DecryptedThumbTile`) renders a smooth 27-byte `3×3` RGB `ThumbHash` placeholder decrypted from Layer-1 `privateExif` before streaming the WebP thumbnail.
