# CALLIFY

**Chat • Voice • Video • Connect** — Android application built with Kotlin, Jetpack Compose (Material 3), Firebase Authentication (Phone OTP), Cloud Firestore, DataStore, and Google Mobile Ads SDK.

- **Package / Application ID**: `com.aistudio.callify.vkmxra`
- **Current Version**: `1.0` (`versionCode = 1`)
- **Primary Theme**: Yellow (`#FFC107`) & Red (`#E53935`), Modern Dark Mode
- **Languages**: English (`en`) & Bengali (`bn`)

## Project Documentation
- **[Architecture Guide](docs/ARCHITECTURE.md)** — module map, state flow, navigation, security model, and platform boundaries.
- **[Database Schema & Compatibility](docs/DATABASE_SCHEMA.md)** — Firestore collections, optional fields, backward-compatibility rules, and safe migration steps.
- **[Development & Maintenance Guide](docs/DEVELOPMENT_GUIDE.md)** — surgical update policy, backup/release workflow, feature lookup table, and verification checklist.
- **[Version History](CHANGELOG.md)** — semantic changelog of Callify releases.

## Key Commands
Run Firestore security rule tests against the local emulator:
```bash
firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
```

Build debug APK (or use AI Studio's build tool):
```bash
./gradlew assembleDebug
```

## Change Policy
- Keep edits minimal and modular — never rebuild the entire app for a small feature request.
- Always preserve existing Firebase Authentication, user UIDs, `signingConfigs`, `applicationId`, and backward-compatible Firestore schemas.
- Always explain the planned changes and impact before applying major updates.
