<div align="center">
  <img src="store-assets/hermitcloud-logo.jpg" alt="HermitCloud Logo" width="140" />
  <h1>HermitCloud Mobile©™</h1>
  <p><strong>Sovereign, Zero-Knowledge Chronological Photo & Video Vault for Android — Zero ML</strong></p>

  <p>
    <img src="https://img.shields.io/badge/version-v0.0.0.7%20(Build%207)-06B6D4?style=flat-square" alt="Version v0.0.0.7 (Build 7)" />
    <img src="https://img.shields.io/badge/platform-Android%207.0%2B%20(API%2024--36)-10B981?style=flat-square" alt="Android API 24-36" />
    <img src="https://img.shields.io/badge/crypto-ShellCryption%20%2B%20HC01%20AES--256--GCM-F59E0B?style=flat-square" alt="ShellCryption AES-256-GCM" />
    <img src="https://img.shields.io/badge/ML%20%2F%20Telemetry-Zero-E4048A?style=flat-square" alt="Zero ML" />
    <a href="LICENSE"><img src="https://img.shields.io/badge/license-AGPL--3.0-blue?style=flat-square" alt="License AGPL-3.0" /></a>
  </p>
</div>

<p align="center">
  <img src="store-assets/hermitcloud-feature-graphic.jpg" alt="HermitCloud Reef Modernist Banner" width="820" />
</p>

---

## Overview

**HermitCloud Mobile** (`com.clawstack.hermitcloud`) is the native Kotlin + Jetpack Compose Android client for the self-hosted **HermitCloud** Carapace vault in the **ClawStack Studios©™** ecosystem.

- **Zero-Login Local-First Gallery**: Opens directly into your device photo & video library (`LocalMediaRepository`) with `CloudOff` / `CloudDone` sync badges, Device Folders, and multi-select batch upload — connecting a self-hosted **HermitCloud** server is 100% opt-in.
- **Zero-Knowledge Pixel & GPS Opacity**: Every uploaded photo and video receives a random 256-bit File Encryption Key (`FEK`) wrapped under your `hu-` **ClawKey©™** (`hermitcloud-shellcryption-v1`). Thumbnails, originals, 27-byte `ThumbHash` placeholders, and GPS coordinates are encrypted client-side in bounded 4 MiB `HC01` `AES-256-GCM` chunks before touching the wire.
- **100% Zero Machine Learning & Zero Agent Keys**: Zero Google ML Kit, zero facial recognition, zero CLIP/ONNX models, zero telemetry SDKs, and zero agent access keys. Memories are organized strictly chronologically (`Year → Month → Day`) and deterministically (`EXIF` camera facets, `#tags`, virtual albums, device folders).
- **Hardware-Backed `Lock Shell`**: Session keys are sealed inside Android Keystore (`EncryptedSharedPreferences`), Room `v4` metadata is encrypted at rest via 16 KB page-aligned **SQLCipher 4.6.1**, and triggering **Lock Shell** immediately zeroizes RAM keys, purges decrypted `Bitmap` caches, and auto-closes all in-window overlays beneath `LockScreen`.

---

## Core Capabilities

| Capability | Implementation |
|---|---|
| **Floating Shell & Contextual Search** | 3-tab floating FAB pill (`Photos`, `Explore`, `Albums`) + detached `52.dp` circular Search FAB (`FloatingBottomNavRow`), `VaultTopBar` (`+` Add, Notification Bell, `34.dp` Profile Initials Avatar), and Material 3 `PullToRefreshBox`. |
| **Right-Side Profile & Settings Drawer** | In-window `ProfileSlideDrawer` housing offline-cached Initials, Storage Quota bar (or Local-First `Connect Server` CTA), `Lock Shell`, `Disconnect`, 4 Settings screens, and `Trash Bin`. |
| **Self-Hosted Notification Bell Modal** | In-window `NotificationsModal` synced via `/api/notifications` (`404`-tolerant for older servers) and cached in Room `v4` (`cached_notifications`) — zero FCM/Google Play Services. |
| **Sovereign Gateway** | Opt-in **Claw In** via `.json` Identity File or 67-char `hu-` ClawKey, or **Hatch Identity** on device with mandatory `.json` backup confirmation and single-use `inv_` invite support. |
| **Home-Lab & Tailscale Ready** | Segmented `https://` / `http://` + host + port (`6767`) endpoint bar supporting private LAN cleartext HTTP and opt-in self-signed TLS certificates. |
| **Unified Trash Bin (60d / 30d)** | Dedicated `TrashBinScreen` with `CloudDone` (`60d` Cloud Vault Trash) and `CloudOff` (`30d` Android 11+ OS Trash) badges (`TrashBadgePill`). |
| **Encrypted Lightbox & Streaming** | Fullscreen `HorizontalPager` swipe, pinch-to-zoom, RAM-only `MediaDataSource` HTTP `Range` chunked decryption (`HcChunkedMediaDataSource`), and Layer-1 EXIF + GPS drawer. |
| **Camera Ingestion (Option A)** | Zero-permission **Android Photo Picker** (`PickMultipleVisualMedia`) by default, plus Device Folder multi-select upload and opt-in `WorkManager` **Camera Auto-Backup** with owner-keyed `HMAC-SHA256` deduplication. |
| **Zero-Knowledge `#fragment` Shares** | Re-wraps asset `FEK`s under ephemeral `#ShareSecret` URL fragments (never transmitted to the server) while stripping GPS coordinates by default. |

---

## Documentation Map

- [AGENTS.md](AGENTS.md) — Sovereign architectural invariants & contributor guardrails
- [ARCHITECTURE.md](ARCHITECTURE.md) — Cryptographic hierarchy, `HC01` stream framing, SQLCipher Room `v4` & Local-First topology
- [DESIGN.md](DESIGN.md) — Reef Modernist visual language (`Abyssal Dark` + `Ocean Mist Light`) & floating shell anatomy
- [SECURITY.md](SECURITY.md) — Threat model, Zero-Knowledge boundaries & responsible disclosure
- [ROADMAP.md](ROADMAP.md) — Milestone ladder for HermitCloud Mobile
- [CHANGELOG.md](CHANGELOG.md) — Chronological release log
- [CONTRIBUTING.md](CONTRIBUTING.md) — Cloud-first CI workflow & documentation drift audit
- [LICENSE](LICENSE) — GNU Affero General Public License v3.0 (`AGPL-3.0`)
