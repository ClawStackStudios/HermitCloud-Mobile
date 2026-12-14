# CONTRIBUTING.md — HermitCloud Mobile

Thank you for contributing to **HermitCloud Mobile** (`ClawStack Studios©™`)!

## Core Engineering Rules

1. **Zero-Knowledge, Zero-ML & Agent-Free Invariant**: Never introduce analytics SDKs, crash reporters, FCM/Google Play Services, Google ML Kit, third-party agent keys, or server-side plaintext exposure of `hu-` keys, `FEK`s, pixels, `ThumbHash` grids, or GPS coordinates.
2. **File Granularity**: Keep every `.kt` file focused (`~150–300` lines target; **500 lines hard ceiling**).
3. **Cloud-First Verification**: Do not run heavy `./gradlew` builds on constrained local developer hosts. Instead:
   - Run `python3 scripts/audit_docs_drift.py` locally (`< 1s`) to verify documentation parity, the 500-line ceiling, and zero banned/stale terms in living docs.
   - Push your branch (`feat/**`, `fix/**`, `docs/**`, `chore/**`) and tail GitHub Actions Cloud CI (`gh run watch`), which executes `audit_docs_drift.py`, `./gradlew testDebugUnitTest --no-daemon`, and `./gradlew assembleDebug --no-daemon`.
4. **Conventional Commits**: Use Conventional Commits (`feat:`, `fix:`, `docs:`, `refactor:`, `chore:`) with Two-Layer Attribution (`User:` / `AI:`).
