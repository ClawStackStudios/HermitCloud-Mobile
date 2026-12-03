# Runtime Environment — HermitCloud Mobile

- **JDK**: Java 17 (Zulu 17 in GitHub Actions Cloud CI)
- **Gradle**: `9.3.1` (`-Xmx2048m`, non-daemon CI mode `--no-daemon`)
- **Android SDK**: `compileSdk = 36`, `targetSdk = 36`, `minSdk = 24`
- **Default Carapace Server Port**: `6767` (`https://` or LAN `http://`)
- **Execution Rule**: Zero heavy `./gradlew` runs on constrained local hosts; verify via `python3 scripts/audit_docs_drift.py` locally and GitHub Actions Cloud CI remotely.
