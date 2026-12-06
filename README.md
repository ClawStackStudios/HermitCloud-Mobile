<div align="center">
  <img src="store-assets/hermitcloud-logo.jpg" alt="HermitCloud Logo" width="140" />
  <h1>HermitCloud Mobile©™</h1>
  <p><strong>Sovereign, Zero-Knowledge Chronological Photo & Video Vault for Android — Zero ML</strong></p>

  <p>
    <img src="https://img.shields.io/badge/version-v0.0.0.5%20(Build%205)-06B6D4?style=flat-square" alt="Version v0.0.0.5 (Build 5)" />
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

- **Zero-Knowledge Pixel & GPS Opacity**: Every photo and video receives a random 256-bit File Encryption Key (`FEK`) wrapped under your `hu-` **ClawKey©™** (`hermitcloud-shellcryption-v1`). Thumbnails, originals, 27-byte `ThumbHash` placeholders, and GPS coordinates are encrypted client-side in bounded 4 MiB `HC01` `AES-256-GCM` chunks before touching the wire.
- **100% Zero Machine Learning**: Zero Google ML Kit, zero facial recognition, zero CLIP/ONNX models, and zero telemetry SDKs. Your memories are organized deterministically (`Year → Month → Day`, EXIF camera facets, `#tags`, virtual albums) with optional Layer-2 `lb-` **LobsterKey©™** curation.
- **Hardware-Backed Shell Retraction**: Session keys are sealed inside Android Keystore (`EncryptedSharedPreferences`), Room metadata is encrypted at rest via 16 KB page-aligned **SQLCipher 4.6.1**, and locking the vault (`Retract`) immediately zeroizes RAM keys and purges decrypted `Bitmap` caches.

---

## Core Capabilities

| Capability | Implementation |
|---|---|
| **Sovereign Gateway** | **Claw In** via `.json` Identity File or 67-char `hu-` ClawKey, or **Hatch Identity** on device with mandatory `.json` backup confirmation and single-use `inv_` invite support. |
| **Home-Lab & Tailscale Ready** | Segmented `https://` / `http://` + host + port (`6767`) endpoint bar supporting private LAN cleartext HTTP and opt-in self-signed TLS certificates. |
| **Chronological Timeline** | Fast `Year → Month → Day` grid with instant client-decrypted `ThumbHash` placeholders, Year jump chips, `"On This Day"` memories, and multi-select batch operations. |
| **Encrypted Lightbox & Streaming** | Pinch-to-zoom full-resolution photo viewer, RAM-only `MediaDataSource` HTTP `Range` chunked decryption for encrypted videos (`HcChunkedMediaDataSource`), and Layer-1 EXIF + GPS drawer. |
| **Camera Ingestion (Option A)** | Zero-permission **Android Photo Picker** (`PickMultipleVisualMedia`) by default, plus opt-in `WorkManager` background **Camera Auto-Backup** with owner-keyed `HMAC-SHA256` deduplication. |
| **Zero-Knowledge `#fragment` Shares** | Re-wraps asset `FEK`s under ephemeral `#ShareSecret` URL fragments (never transmitted to the server) while stripping GPS coordinates by default. |

---

## Documentation Map

- [AGENTS.md](AGENTS.md) — Sovereign architectural invariants & contributor guardrails
- [ARCHITECTURE.md](ARCHITECTURE.md) — Cryptographic hierarchy, `HC01` stream framing, SQLCipher & DI topology
- [DESIGN.md](DESIGN.md) — Reef Modernist visual language (`Abyssal Dark` + `Ocean Mist Light`)
- [SECURITY.md](SECURITY.md) — Threat model, Zero-Knowledge boundaries & responsible disclosure
- [ROADMAP.md](ROADMAP.md) — Milestone ladder for HermitCloud Mobile
- [CHANGELOG.md](CHANGELOG.md) — Chronological release log
- [CONTRIBUTING.md](CONTRIBUTING.md) — Cloud-first CI workflow & documentation drift audit
- [LICENSE](LICENSE) — GNU Affero General Public License v3.0 (`AGPL-3.0`)
