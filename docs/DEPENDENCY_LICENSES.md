# OSKHETRI Dependency License Register (Part 4/5)

Every active runtime, build, typography, and test dependency in `app/build.gradle.kts`, `gradle/libs.versions.toml`, and `app/src/main/res/font/` is verified below. Unused template libraries remain commented out to minimize APK size.

| Dependency / Asset | Version | Repository / Source | License | Purpose |
| :--- | :--- | :--- | :--- | :--- |
| `androidx.core:core-ktx` | `1.18.0` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | Android Kotlin extensions |
| `androidx.activity:activity-compose` | `1.10.1` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | Edge-to-edge Compose host, Photo Picker, SAF launchers |
| `androidx.compose:compose-bom` | `2024.09.00` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | Material 3, UI, Graphics, Tooling alignment |
| `androidx.compose.material3:material3` | BOM `2024.09.00` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | Material Design 3 UI components |
| `androidx.compose.material:material-icons-extended` | BOM `2024.09.00` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | Outlined iconography |
| `androidx.navigation:navigation-compose` | `2.8.9` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | Multi-route Compose navigation |
| `androidx.lifecycle:lifecycle-runtime-compose` | `2.8.7` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | Lifecycle-aware `StateFlow` collection |
| `androidx.lifecycle:lifecycle-viewmodel-compose` | `2.8.7` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | ViewModel factories & scoping |
| `androidx.room:room-runtime` / `room-ktx` / `room-compiler` | `2.7.0` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | Local SQLite persistence, DAOs, v5 migrations |
| `androidx.datastore:datastore-preferences` | `1.1.7` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | Persisted session token & language/user preferences |
| `androidx.camera:camera-core` / `camera2` / `lifecycle` / `view` | `1.5.0` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | CameraX live preview & ImageAnalysis pipeline |
| `com.google.mlkit:barcode-scanning` | `17.3.0` | `developers.google.com/ml-kit` | Google APIs Terms | On-device EAN/QR/UPC barcode decoding |
| `com.google.zxing:core` | `3.5.3` | `github.com/zxing/zxing` | Apache-2.0 | Offline UPI Collect QR matrix encoding |
| `io.coil-kt:coil-compose` | `2.7.0` | `github.com/coil-kt/coil` | Apache-2.0 | Local product image rendering |
| `org.jetbrains.kotlinx:kotlinx-coroutines-android` / `core` | `1.10.2` | `github.com/Kotlin/kotlinx.coroutines` | Apache-2.0 | Structured async & reactive Flows |
| `Inter` Font (`res/font/inter.ttf`) | v4.x | `github.com/rsms/inter` | SIL OFL 1.1 | Bundled primary UI typography |
| `Noto Sans` Regional Fonts (`noto_sans_devanagari`, `oriya`, `bengali`, `gujarati`, `gurmukhi`, `tamil`, `telugu`, `kannada`, `malayalam`) | Google Fonts 2024 | `github.com/notofonts/noto-fonts` | SIL OFL 1.1 | Bundled Unicode script rendering for all 11 Indian languages |
| `junit:junit` | `4.13.2` | `github.com/junit-team/junit4` | EPL-1.0 | JVM unit & integration testing |
| `org.robolectric:robolectric` | `4.16.1` | `github.com/robolectric/robolectric` | MIT | Local Android JVM UI test support |
| `org.jetbrains.kotlinx:kotlinx-coroutines-test` | `1.10.2` | `github.com/Kotlin/kotlinx.coroutines` | Apache-2.0 | Deterministic coroutine testing |
| `androidx.compose.ui:ui-test-junit4` | BOM `2024.09.00` | `androidx.googlesource.com/platform/frameworks/support` | Apache-2.0 | Compose UI & navigation testing |
