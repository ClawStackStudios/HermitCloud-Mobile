# System Patterns — HermitCloud Mobile

1. **Manual Constructor DI (`AppContainer`)**: Single `DefaultAppContainer` owned by `HermitCloudApp` — zero Dagger/Hilt reflection overhead.
2. **Two-Tier Encrypted Thumbnail Cache (`ThumbnailCacheManager`)**: Tier 1 stores opaque `.enc` streams on disk (`cacheDir/encrypted_thumbs`); Tier 2 holds a 32 MiB RAM `LruCache<String, Bitmap>` evicted via `VaultLockManager` listener on every shell retraction.
3. **RAM-Only Encrypted Video `MediaDataSource` (`HcChunkedMediaDataSource`)**: Streams 4 MiB `HC01` chunks over HTTP `Range` directly into `MediaPlayer` without writing decrypted `.mp4` files to flash storage.
4. **Strict `owner_uuid` SQLCipher Scoping**: Every Room query in `VaultDaos.kt` filters by `owner_uuid`.
