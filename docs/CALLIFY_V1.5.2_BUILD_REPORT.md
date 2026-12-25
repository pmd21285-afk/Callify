# Callify V1.5.2 — Build & Recovery Report

- **Project Name**: Callify
- **Application ID**: `com.aistudio.callify.vkmxra`
- **Version**: `1.5.2` (`versionCode = 4`)
- **Build Toolchain**: Gradle `9.3.1`, Kotlin `2.2.21`, `compileSdk = 37`, `minSdk = 24`, `targetSdk = 37`
- **Firebase Plan**: Spark Free Plan (Zero-Budget; `firestore.rules` not auto-deployed)

## Verification Summary
1. **Applet Compilation (`compile_applet`)**: PASS
2. **Android Unit & Robolectric Tests (`:app:testDebugUnitTest`)**: **95 / 95 PASS** across 16 test suites (`fail=0, err=0, skip=0`)
3. **Firestore Security Rules Emulator Suite (`firestore.test.js`)**: **16 / 16 PASS** (`fail=0`)
4. **APK Verification (`aapt2` + `apksigner`)**:
   - Package: `com.aistudio.callify.vkmxra`
   - Version: `versionName='1.5.2'`, `versionCode='4'`
   - V2 Signer Certificate SHA-256: `8b31e5db74b684cb97f9d2c6fb1c0ec6f447753cd3a0aa75852e7f38007ae9da`
   - Security-hardened code verified in DEX (`phonePublicConsent` present)

## Code Editor Diagnosis
- Workspace source files (`app/src/`), Gradle configs (`settings.gradle.kts`, `build.gradle.kts`, `app/build.gradle.kts`, `gradle/libs.versions.toml`), and Firebase files (`app/google-services.json`, `firestore.rules`) are **intact and uncorrupted**.
- The `"Loading code..."` hang in `aistudio.google.com/app...` on Android Chrome is caused on the **Google AI Studio frontend / mobile browser session side**, outside the Android build container.
- All existing features, UI design, and prior backups remain preserved.
