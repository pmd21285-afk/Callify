# CALLIFY — Project Architecture

## Overview
Callify is a modular Android messaging, status, communities, calling, AdMob monetization, and Super Admin application built with **Kotlin**, **Jetpack Compose (Material 3)**, **Firebase Authentication (Phone OTP)**, **Cloud Firestore**, **Jetpack DataStore**, and **Google Mobile Ads SDK (`25.6.0`)**.

- **App Name**: `Callify` (`CALLIFY`)
- **Application ID**: `com.aistudio.callify.vkmxra` (do **not** change after release)
- **Namespace / Package**: `com.example`
- **SDK Levels**: `minSdk = 24`, `targetSdk = 37`, `compileSdk = 37`
- **Current Version**: `1.0` (`versionCode = 1`)
- **Default Theme**: Modern Dark (`#0D0D0D` / `#151515` / `#222222`) with Primary **Yellow (`#FFC107`)** and Secondary **Red (`#E53935`)**
- **Languages**: Bilingual English (`en`) and Bengali (`bn`)

---

## Architecture Pattern
Callify follows **MVVM + Repository** with unidirectional state flow (`StateFlow` / `Flow` collected via `collectAsStateWithLifecycle`):

```
UI Layer (Jetpack Compose Screens & Reusable Components)
        │  events / intents
        ▼
State Layer (CallifyViewModel, CallifyAdminViewModel)
        │  suspend calls / Flow observation
        ▼
Data Layer (CallifyRepository, CallifyAdminRepository, AuthHelper, DataStore)
        │  Firebase SDK / Local Storage
        ▼
Backend & Device Layer (Firebase Auth, Cloud Firestore, AdMob, Notifications, Ringtone, Contacts, Audio)
```

---

## Module & File Map

### Entry Point
- `app/src/main/java/com/example/MainActivity.kt`
  - `CallifyRootApp`: listens to `FirebaseAuth.AuthStateListener`, manages `language`, `themeMode`, `appTheme`, `fontSize`, and wraps UI in `CallifyTheme` + `LocalCallifyStrings`.
  - `CallifyAuthenticatedShell`: creates `CallifyViewModel` scoped to `user.uid`, initializes AdMob & notification channels, observes Firestore streams, routes notifications/ringtones using user preference flags, and hosts top-level navigation.

### Navigation & Route Priority
1. **Incoming / Active Call**: `ActiveCallOverlay` (`CallsScreen.kt`)
2. **Super Admin Console** (verified admin only): `SuperAdminScreen`
3. **Settings** (dedicated screen with `BackHandler`): `SettingsScreen`
4. **Active Chat**: `ChatDetailScreen`
5. **Active Community / Channel**: `CommunityDetailScreen`
6. **Main Scaffold** (adaptive: `NavigationBar` on phones, `NavigationRail` on screens `>= 680.dp`):
   - **4 Bottom Tabs**: `Chats`, `Updates`, `Communities`, `Calls`
   - **TopAppBar 3-Dot Main Menu (`⋮`)**: `New Group`, `New Broadcast`, `Linked Devices`, `Starred Messages`, `Read All`, `Events`, `Settings`, `Switch Account`

### Data Layer (`app/src/main/java/com/example/data/`)
| File | Responsibility |
| --- | --- |
| `Models.kt` | Firestore `@Keep` `@IgnoreExtraProperties` models (`UserProfile`, `DirectoryEntry`, `AdminRecord`, `Chat`, `Message`, `TypingIndicator`, `StatusUpdate`, `Community`, `CommunityPost`, `CallRecord`, `Report`, `PlatformSettings`, `AuditLog`, `ContactEntry`, `BlockedEntry`) and `UiState<T>`. |
| `Constants.kt` | App constants, `SUPER_ADMIN_PHONE` helper (`isSuperAdminPhone`), theme/chat-theme/font-size/privacy/status/wallpaper/ringtone presets. |
| `AuthHelper.kt` | Firebase Phone OTP (`sendPhoneOtp`, `verifyPhoneOtp`), Google Credential Manager helpers, and `signOutCallify`. |
| `CallifyRepository.kt` | All user-facing Firestore CRUD & real-time `Flow` observers (profiles, directory, chats, messages, typing, broadcast, read-all, starred, events, clear/delete chat, statuses, communities, calls, contacts, blocked, reports, backup timestamp, account deletion). |
| `CallifyAdminRepository.kt` | Admin-only Firestore reads/writes (users, moderation suspend/ban, groups/channels, reports, platform settings, audit logs, admin records). |
| `CallifyViewModel.kt` | Main UI state flows, active tab/chat/community/call/admin state, offline status, snackbar channel, and safe coroutine action runner. |
| `CallifyAdminViewModel.kt` | Admin console state flows and audited moderation actions. |
| `FirestoreError.kt` | Centralized Firestore operation logging/error handling helper. |

### UI Screens (`app/src/main/java/com/example/ui/screens/`)
| File | Responsibility |
| --- | --- |
| `AuthScreen.kt` | Minimalist sign-in screen: Language toggle, Country dial-code selector, and real Firebase Phone OTP login. |
| `ChatsScreen.kt` | Chat list, search, All/Groups/Archived filters, New Chat & New Group dialogs, external trigger signals from Main Menu/Settings. |
| `ChatDetailScreen.kt` | Real-time messages, reply/edit/delete/forward/star/pin/react/copy, voice note record/play, photo/video/PDF pickers, polls, events, disappearing timer, wallpaper, group info/members, E2E safety number, clear/delete chat, `enterToSend`, `chatTheme`. |
| `UpdatesScreen.kt` | 24h text/photo/video/voice status feed, viewer/reaction counters, collapsible Muted Updates section, Mute/Unmute owner & Delete own status. |
| `CommunitiesScreen.kt` | Communities & broadcast channels list, follow/unfollow, create community/channel, and `CommunityDetailScreen`. |
| `CallsScreen.kt` | Voice/video/group call history, call launcher, and `ActiveCallOverlay` with answer/decline/end and ringer silencing. |
| `SettingsScreen.kt` | Dedicated collapsible settings screen covering Account & Privacy, Chat Settings, Notifications, Appearance, Storage & Data, Call Settings, Help & Support, Rewards & Ads, and Super Admin entry (admin only). |
| `SettingsDialogs.kt` | Modular dialogs used by `SettingsScreen` (option picker, ringtone picker, QR profile, blocked users, contacts sync, support/report, info/about, delete account confirmation). |
| `MainMenuDialogs.kt` | Dialogs triggered from the 3-dot Main Menu (`NewBroadcastDialog`, `LinkedDevicesDialog`, `StarredMessagesDialog`, `EventsDialog`). |
| `SuperAdminScreen.kt` | Protected dashboard for user moderation, groups/channels, reports, analytics, announcements, platform settings, and audit logs. |

### Shared UI Components & Theme
- `ui/components/CallifyComponents.kt`: `UserAvatar`, `EmptyStatePanel`, `QrProfileMatrix`, time/color helpers.
- `ui/components/AdMobComponents.kt`: `CallifyBannerAd` and `CallifyNativeAdCard` (guarded with `try/catch`).
- `ui/theme/Color.kt`, `Theme.kt`, `Type.kt`: centralized Material 3 colors (Yellow/Red dark default, `gold`/`crimson`/`emerald` palettes), typography scaling (`small` 0.90x, `normal` 1.0x, `large` 1.12x), and shapes.

### Localization (`app/src/main/java/com/example/i18n/`)
- `Strings.kt`: typed localization interface with `en` and `bn` bundles provided via `LocalCallifyStrings`.

### Utilities (`app/src/main/java/com/example/util/`)
| File | Responsibility |
| --- | --- |
| `CallifyNotifications.kt` | Notification channels (`callify_messages_v2`, `callify_calls_v2`), high-priority message & incoming call notifications, tap-to-open `PendingIntent`. |
| `CallifyRingtonePlayer.kt` | Looping call ringtone, message chime, ringtone preview, vibration waveforms honoring `vibrationEnabled` and `callVibrationEnabled`. |
| `CallifyAudioRecorder.kt` | Local voice note recording & playback helper. |
| `CallifyCrypto.kt` | SHA-256 conversation safety number verification generator. |
| `ContactsReader.kt` | Runtime-permission `ContactsContract` reader for contact sync. |
| `AdRewardsStore.kt` | Jetpack DataStore persistence for reward credits and temporary ad-free window. |
| `RewardedAdManager.kt` | Preloading and safely displaying AdMob rewarded ads. |

---

## Security Model
- **Authentication**: Firebase Authentication Phone OTP. Existing users' UIDs must never be disrupted.
- **Authorization**: Enforced server-side in `/firestore.rules` (zero-trust default deny).
  - **Super Admin** is bound strictly to Firebase Auth verified phone claim (`request.auth.token.phone_number` matching the configured Super Admin number). No passwords or admin secrets are stored in client code.
  - Private profile fields live under `/users/{userId}`; public discovery lives under PII-free `/directory/{userId}`.
  - Chat messages, typing indicators, calls, and private community posts require membership (`memberUids` / `participantUids`).
- **Verification**: Rule behavior is tested with `/firestore.test.js` against the local Firestore Emulator.

---

## Current Platform Boundaries (External Setup Required)
The following features are represented safely in the UI/preferences layer and require external infrastructure to run end-to-end in production:
1. **Cloud media binary uploads** (photo/video/PDF/voice bytes): requires Firebase Cloud Storage bucket + Storage security rules.
2. **Background push delivery when app is closed**: requires Firebase Cloud Messaging (FCM) + trusted server/Cloud Function to send notifications.
3. **Cross-network live audio/video media streaming**: requires WebRTC TURN/STUN infrastructure alongside the existing Firestore call signaling records.
4. **WebAuthn Passkey enrollment**: requires a relying-party server endpoint validating passkey challenges.
5. **Production Ads**: replace sample AdMob IDs in `app/src/main/res/values/strings.xml` with your own AdMob app/unit IDs before Play Store release.
