# Tech Context — HermitCloud Mobile

- **Language & UI**: Kotlin `2.2.10`, Jetpack Compose BOM `2024.09.00`, Material 3, Navigation Compose `2.8.9`.
- **Build & SDK**: Gradle `9.3.1`, AGP `9.1.1`, KSP `2.3.5`, `minSdk = 24`, `targetSdk = 36`, `compileSdk = 36`, Java `17`.
- **Persistence & Security**: Room `2.7.0` + `net.zetetic:sqlcipher-android:4.6.1` (16 KB page-aligned), `androidx.security:security-crypto:1.1.0-alpha06`, `androidx.biometric:biometric:1.2.0-alpha05`, DataStore `1.1.3`.
- **Networking & Background**: Ktor `2.3.12` (`OkHttp` `4.10.0` engine), `kotlinx.serialization` `1.7.3`, `WorkManager` `2.9.0`, `ExifInterface` `1.3.7`.
- **Test Runner**: JUnit 4 + Robolectric `4.16.1` (`sdk=34`).
