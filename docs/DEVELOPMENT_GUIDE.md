# CALLIFY — Long-Term Development & Maintenance Guide

This guide defines the workflow for safely updating Callify over time without breaking existing features, Firebase Authentication, or user data.

---

## Core Engineering Rules
1. **Modular & Maintainable**: Keep screens focused, extract large dialogs/components into dedicated files (aim for `< 500` lines per file where practical), and keep business/Firebase logic inside `data/` repositories rather than Composables.
2. **Surgical Updates Only**: For small feature requests or bug fixes, modify **only** the affected files and lines. Never rebuild, rename, or replace the entire app.
3. **Explain Before Major Changes**: Before any major architectural refactor, database schema change, authentication change, dependency upgrade, or multi-screen redesign, clearly explain:
   - What will change and which files are affected
   - Whether existing user data / Auth / Firestore rules are impacted
   - How backward compatibility is preserved
   - Rollback/backup steps
4. **Preserve Critical Identity & Auth Files**: Never alter without an explicit migration request:
   - `applicationId` (`com.aistudio.callify.vkmxra`) in `app/build.gradle.kts`
   - `namespace` (`com.example`) in `app/build.gradle.kts`
   - `signingConfigs` (`release`, `debugConfig`) and `debug.keystore` / `debug.keystore.base64`
   - `majorCapabilities` in `metadata.json`
   - Firebase Authentication Phone OTP configuration and existing user UIDs
   - Verified Super Admin claim rule in `firestore.rules` (never store admin passwords or secrets in client code)
5. **Zero Fake / Dead Buttons**: Every interactive UI control must execute real logic, persist real state, or transparently state external server requirements.
6. **Accessibility & UI Standards**: Keep `>= 48.dp` touch targets, `contentDescription` on icons/images, `Modifier.testTag(...)` on primary actions, and centralized `MaterialTheme.colorScheme` / `LocalCallifyStrings`.

---

## Quick Lookup: Where to Edit Common Features

| Task | File(s) to Update |
| --- | --- |
| Colors / Theme palettes | `app/src/main/java/com/example/ui/theme/Color.kt`, `Theme.kt` |
| Typography / Font scaling | `app/src/main/java/com/example/ui/theme/Type.kt`, `Theme.kt` |
| English / Bengali labels | `app/src/main/java/com/example/i18n/Strings.kt` |
| Top bar, 4 bottom tabs, 3-dot Main Menu | `app/src/main/java/com/example/MainActivity.kt` |
| Main Menu popups (Broadcast, Linked Devices, Starred, Events) | `app/src/main/java/com/example/ui/screens/MainMenuDialogs.kt` |
| Settings categories / toggles | `app/src/main/java/com/example/ui/screens/SettingsScreen.kt`, `SettingsDialogs.kt` |
| Chat list / filters / New Group | `app/src/main/java/com/example/ui/screens/ChatsScreen.kt` |
| Messages / attachments / voice / chat menu | `app/src/main/java/com/example/ui/screens/ChatDetailScreen.kt` |
| Status updates / mute / delete | `app/src/main/java/com/example/ui/screens/UpdatesScreen.kt` |
| Communities & channels | `app/src/main/java/com/example/ui/screens/CommunitiesScreen.kt` |
| Calls / active call overlay | `app/src/main/java/com/example/ui/screens/CallsScreen.kt` |
| Phone OTP login screen | `app/src/main/java/com/example/ui/screens/AuthScreen.kt`, `data/AuthHelper.kt` |
| Notifications / ringtones / vibration | `util/CallifyNotifications.kt`, `util/CallifyRingtonePlayer.kt` |
| Super Admin dashboard | `ui/screens/SuperAdminScreen.kt`, `data/CallifyAdminViewModel.kt`, `data/CallifyAdminRepository.kt` |
| Ads / rewards | `ui/components/AdMobComponents.kt`, `util/RewardedAdManager.kt`, `util/AdRewardsStore.kt` |
| Firestore data models & queries | `data/Models.kt`, `data/CallifyRepository.kt`, `firebase-blueprint.json`, `firestore.rules` |

---

## Version History & Backup Workflow

This workspace container is not currently initialized as a local `.git` repository. Maintain history and backups using:

### Before Every Major Change
1. **Back up source code**: Push/sync to GitHub from AI Studio (or download a project ZIP backup) and tag/label it with the current version (e.g., `v1.0-pre-<feature>`).
2. **Back up Firestore data** (for production deployments): Run a scheduled or manual Firestore export in Google Cloud Console before any major data or rule migration.
3. **Keep old rules copy**: Save a backup of `/firestore.rules` and `/firebase-blueprint.json` before changing validation logic.
4. **Bump version for releases**: Increment `versionCode` (integer) and `versionName` (semantic `MAJOR.MINOR.PATCH`) in `app/build.gradle.kts` when preparing a new APK/AAB release.
5. **Update `/CHANGELOG.md`**: Record every added, changed, fixed, or deprecated item.

---

## Pre-Release Verification Checklist
- [ ] Only intended files were modified (no unrelated rewrites).
- [ ] `Models.kt`, `firebase-blueprint.json`, `firestore.rules`, and `firestore.test.js` remain in sync (if database fields changed).
- [ ] Firestore rules pass emulator tests:
  ```bash
  firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
  ```
- [ ] Updated `firestore.rules` deployed cleanly (only when changed).
- [ ] Android project compiles cleanly (`compile_applet` / `./gradlew assembleDebug`).
- [ ] Existing Phone OTP login, Chats, Updates, Communities, Calls, Settings, Ads, and Super Admin access remain intact.
- [ ] No hardcoded API keys, tokens, or admin passwords added to source code or documentation.
- [ ] `/CHANGELOG.md` updated with version notes.
