# Consolidated Learnings — HermitCloud Mobile

## Cross-Platform HermitCloud Crypto Invariants
- **HKDF Info Domain Strings**:
  - Master ShellKey: `"hermitcloud-shellcryption-v1"` (`salt = ownerUuid`)
  - Dedup HMAC Key: `"hermitcloud-dedup-hmac-v1"` (`salt = ownerUuid`)
  - Share Key: `"hermitcloud-share-v1"` (`salt = shareToken`)
  - Asset Subkeys: `"hc-asset-{orig|thumb|meta}-v1"` (`salt = assetId`)
- **Upload Chunk `0` Framing**: `PUT /api/uploads/:id/chunk/0` requires `20-byte HC01 header || encChunk0`; subsequent chunks send `encChunk_i` only.

## Android Build & Test Guardrails
- **Robolectric + SDK 36**: Always include `app/src/test/resources/robolectric.properties` with `sdk=34`.
- **16 KB Page Alignment & FOSS APK**: Set `useLegacyPackaging = false` under `packaging.jniLibs` and `dependenciesInfo { includeInApk = false; includeInBundle = true }`.
