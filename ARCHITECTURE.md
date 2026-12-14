# ARCHITECTURE.md — HermitCloud Mobile

## 1. System Topology

```mermaid
flowchart TD
    classDef ui fill:#111822,stroke:#06B6D4,stroke-width:2px,color:#F0F6FC
    classDef repo fill:#182230,stroke:#10B981,stroke-width:2px,color:#F0F6FC
    classDef crypto fill:#2B1F0E,stroke:#F59E0B,stroke-width:2px,color:#F0F6FC
    classDef net fill:#111822,stroke:#E4048A,stroke-width:2px,color:#F0F6FC

    UI["Jetpack Compose Shell<br/>(FloatingBottomNavRow · VaultTopBar · ProfileSlideDrawer · NotificationsModal)"]:::ui
    LOCK["VaultLockManager + LockScreen<br/>(BiometricPrompt · 6-Digit PBKDF2 PIN · Lock Shell)"]:::crypto
    LOCAL["LocalMediaRepository + LocalThumbnailLoader + LocalTrashHelper<br/>(Zero-Login MediaStore · 30d OS Trash)"]:::repo
    REPO["VaultRepository & NotificationRepository & MediaUploadManager<br/>(WorkManager AutoBackupWorker · 404-Tolerant /api/notifications)"]:::repo
    CACHE["ThumbnailCacheManager<br/>(Disk .enc Ciphertext + 32 MiB RAM LRU)"]:::repo
    DB["HermitCloudDatabase (Room 2.7 · v4 · SQLCipher 4.6.1 · 16 KB Aligned)<br/>assets · albums · backed_up_media · upload_queue · local_media_state · cached_notifications"]:::crypto
    VAULT["EncryptedDeviceVault<br/>(Android Keystore AES256-GCM + Offline displayName + Volatile RAM Keys)"]:::crypto
    API["HermitCloudApiClient<br/>(Ktor 2.3 + OkHttp · LAN HTTP & Self-Signed TLS)"]:::net

    UI --> LOCK
    UI --> LOCAL
    UI --> REPO
    UI --> CACHE
    LOCAL --> DB
    REPO --> DB
    REPO --> API
    REPO --> VAULT
    CACHE --> API
    LOCK --> VAULT
    LOCK --> CACHE
```

---

## 2. Zero-Knowledge Cryptographic Hierarchy (1:1 Web Parity)

1. **Identity & Authentication (`ClawCrypto.kt`)**:
   - Human owner identity is a 67-character Base62 `hu-` **ClawKey©™** (`^hu-[0-9A-Za-z]{64}$`).
   - Only `SHA-256(huKey)` touches `/api/auth/register` or `/api/auth/token`.
2. **Master ShellKey & DedupKey (`ShellCryptionEngine.kt`, `AssetStreamCrypto.kt`)**:
   - `ShellKey = HKDF-SHA256(ikm = huKey, salt = ownerUuid, info = "hermitcloud-shellcryption-v1", len = 32)`.
   - `DedupKey = HKDF-SHA256(ikm = huKey, salt = ownerUuid, info = "hermitcloud-dedup-hmac-v1", len = 32)`.
3. **Per-Asset File Encryption Key (`FEK`) & 3 Subkeys**:
   - Every uploaded photo or video receives a fresh 256-bit `FEK`, wrapped inside a v1 JSON AES-GCM envelope (`aad = "assets_fek:<assetId>"`).
   - Three domain-separated subkeys derive from `FEK`:
     - `hc-asset-orig-v1` — Original 4 MiB `HC01` stream
     - `hc-asset-thumb-v1` — 512px WebP thumbnail `HC01` stream
     - `hc-asset-meta-v1` — `privateExif` envelope (`ThumbHash`, GPS coordinates, camera optics)
4. **`HC01` 4 MiB Chunked Stream Framing**:
   - 20-byte header: `"HC01"` (4B) + `plainChunkSize` (`uint32BE`, 4B) + `baseNonce` (12B).
   - Chunk `i` nonce XORs `uint32BE(i)` into the tail 4 bytes of `baseNonce`, with AAD `"${blobId}:${chunkIndex}:${isFinal ? 1 : 0}"` preventing chunk reordering or tail truncation.
   - `HcChunkedMediaDataSource` translates Android `MediaPlayer` byte offsets into HTTP `Range` requests and decrypts individual 4 MiB chunks strictly in volatile RAM.

---

## 3. Unified Local + Cloud Data Flow & Room `v4` Schema

1. **`GalleryItem` Merge (`VaultRepository.kt` + `LocalMediaRepository.kt`)**:
   - Merges on-device `MediaStore` items with remote SQLCipher `assets` using `backed_up_media.remote_asset_id` and `dedup_hmac` to derive `SyncStatus` (`LOCAL_ONLY`, `BACKED_UP`, `CLOUD_ONLY`) for `GalleryThumbTile` badges.
2. **Room `v4` Migrations (`HermitCloudDatabase.kt`)**:
   - `MIGRATION_1_2`: Composite `(owner_uuid, media_store_key)` key on `backed_up_media` + `upload_queue`.
   - `MIGRATION_2_3`: `backed_up_media.remote_asset_id` + `local_media_state` (local-first favorites & archive/hide state).
   - `MIGRATION_3_4`: `cached_notifications` (`owner_uuid`-scoped cache for `/api/notifications`, registered in both `getInMemoryDatabase` and `buildDatabase`).
3. **Graceful `404` Notification Sync (`NotificationRepository.kt`)**:
   - Pulls `/api/notifications` on boot, Pull-to-Refresh, and modal open; treats `HTTP 404` from older `v0.0.0.1` servers as an empty list without surfacing an error.
