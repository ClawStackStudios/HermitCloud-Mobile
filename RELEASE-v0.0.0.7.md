# HermitCloud Mobile v0.0.0.7 (Build 7)

**Human-Only Auth Wire-Contract Parity**

## Changed
- **Auth Wire Parity (`#36`)**: Removed residual `actorType` fields from `TokenExchangeResponseDto` and `MeResponseDto` in `ApiDtos.kt` to match `HermitCloud#5`'s human-only `/api/auth/token` and `/api/auth/me` JSON payloads.
- **Verification (`CryptoAndStreamTest.kt`)**: Added `humanOnlyAuthDtosAndNonHuKeyRejectionHold` verifying human-only DTO deserialization and rejection of `lb-` / `api-` tokens.

## Verification
- Automated `scripts/audit_docs_drift.py` (Zero-ML gate, `<= 500` LOC ceiling, docs parity) — **PASS**
- Unit & Robolectric test suites & Debug APK CI (`#49197102039`) — **PASS**
