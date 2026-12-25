# Changelog

All notable changes to **CALLIFY** (`com.aistudio.callify.vkmxra`) are documented in this file.
This project follows [Semantic Versioning](https://semver.org/) (`MAJOR.MINOR.PATCH`).

---

## [Unreleased]
- Switched `AuthScreen` to 100% free Firebase **Google Sign-In** (Jetpack Credential Manager) to avoid Firebase Phone OTP `BILLING_NOT_ENABLED` on the Spark plan.
- Kept existing Firestore rules and Phone OTP Super Admin claim backward compatible while also authorizing verified Google email `pmd21285@gmail.com` server-side in `firestore.rules`.
- Upgraded `CallsScreen` with **Call History** (`কল তালিকা`) and **Saved Numbers** (`সেভ নাম্বার`) filter tabs, live contact search, **Add Account/Number** dialog (optional Callify `@username` auto-link + registered account quick-pick), device contact import (`READ_CONTACTS`), and `deleteContact` helper in `CallifyRepository`.
- Enabled 1-tap **Audio** and **Video** calling from both Call History and Saved Numbers (in-app Callify signaling for linked accounts; zero-permission `Intent.ACTION_DIAL` fallback for plain phone numbers on Audio Call).
- Restyled `ActiveCallOverlay` to the Callify Yellow/Red dark theme.
- Added **WhatsApp-style Phone Number → Callify ID lookup** across `ChatsScreen`, `NewChatDialog`, `CallsScreen`, and `AddAccountNumberDialog` via reusable `DirectoryLookupCard` and `NotOnCallifyNumberCard`.
- Added optional backward-compatible `phone` and `phoneDigits` fields on `/directory` (`Models.kt`, `firestore.rules`, `firebase-blueprint.json`), synced via `updatePhoneNumber` in Settings → Change Phone Number. Verified 7/7 emulator tests and deployed rules.
- Added WhatsApp-style **`CallNumberDialog` dialpad** (`Call a number` card + FAB in `CallsScreen`) with country code picker, numeric keypad, live Callify ID lookup, 1-tap Audio/Video/Chat for registered accounts, and zero-permission system Dialer + Save + Invite for unregistered numbers.
- **Complete Firebase Media Sharing Fix**:
  - Added `firebase-storage` SDK and built `ChatMediaRepository` targeting `gs://<google_storage_bucket>` with real progress streaming (`0% → 100%`), HTTPS download URL resolution, MIME/size validation, custom participant metadata (`allowedUids`), zero-permission `DownloadManager` downloads to `Downloads/Callify/`, and actionable error handling for `404` missing bucket / `PERMISSION_DENIED` / network failures.
  - Added zero-trust `/storage.rules` (`allow read, write: if false;` default, sender-only immutable uploads, `allowedUids` read check, `allow list: if false;`, size limits 15 MB image / 50 MB video / 25 MB document / 5 MB avatar).
  - Extended `Message` (`Models.kt`), `firebase-blueprint.json`, `CallifyRepository.sendMessage`, and `/firestore.rules` with optional backward-compatible `mediaUrl` (HTTPS-only), `storagePath`, `mediaMime`, and `mediaSizeBytes` fields; verified **8/8 emulator rules tests** in `firestore.test.js`.
  - Built `ChatMediaComponents` (`MediaUploadPreviewDialog`, `ChatImageBubbleContent`, `ChatVideoBubbleContent`, `ChatDocumentBubbleContent`, pinch-to-zoom `FullScreenImageDialog`, streaming `FullScreenVideoDialog` with `VideoView` + `MediaController`) and wired them into `ChatDetailScreen` alongside cloud voice note upload and `CallifyAudioPlayer.playUrl`.
  - Preserved media URL and metadata when forwarding messages; blocked sending messages until upload finishes.
- **Midnight Teal + Electric Emerald UI Redesign**:
  - Updated `Color.kt` and `Theme.kt` to default to Midnight Teal (`#06191F` / `#0A2128` / `#0F2C36`) with Electric Emerald (`#00E676`) accent and crisp light mode (`#F5F9F8` / `#FFFFFF`), while preserving selectable `gold` and `crimson` palettes.
  - Added `CreateMenuBottomSheet`, `NewGroupFullScreen`, `NewContactFullScreen`, `QrCodeFullScreen` (with zero-permission MediaStore gallery export), and `EventsFullScreen` (`Upcoming`/`Past` toggle + Create Event dialog).
  - Updated `MainActivity` header (Callify logo + `CALLIFY` + `Connect • Chat • Grow`, Search, QR, `⋮` menu), bottom navigation styling, `ChatsScreen`, `CallsScreen`, `ActiveCallOverlay`, `CommunitiesScreen`, `UpdatesScreen`, `SettingsScreen` (Profile view), `SuperAdminScreen` (Admin Dashboard card menu + Super Admin Active badge), and `AuthScreen`.

## [1.0.0] - 2026-12-20
### Added
- **Core Messaging & Social**: Real-time 1-to-1 and group chats, typing indicators, replies, edits, soft-delete, forwarding, starring, pinning, emoji reactions, polls, scheduled events, disappearing message timer, chat wallpapers, E2E SHA-256 safety number verification, voice note recording/playback, photo/video/PDF document pickers, and `ContactsContract` sync.
- **Updates (Status)**: 24-hour expiring text/photo/video/voice statuses with viewer/reaction counts, privacy selector, collapsible Muted Updates section, mute/unmute owner, and delete own status.
- **Communities & Channels**: Public and private communities/channels with follow/unfollow, announcements, and post reactions.
- **Calls**: Voice, video, and group call signaling/history with `ActiveCallOverlay`, looping ringtone, vibration waveforms, notification alerts, and ringer silencing.
- **Main Menu (`⋮`) & 4-Tab Navigation**: Bottom bar with `Chats`, `Updates`, `Communities`, `Calls`; overflow menu with `New Group`, `New Broadcast`, `Linked Devices`, `Starred Messages`, `Read All`, `Events`, `Settings`, and `Switch Account`.
- **Organized Settings**: Dedicated collapsible screen covering Account & Privacy, Chat Settings, Notifications, Appearance, Storage & Data (live cache size & clear cache), Call Settings, Help & Support, Rewards & Ads, and Account Deletion. All user preferences persist in Cloud Firestore with backward-compatible defaults.
- **Localization & Theme**: Bilingual English (`en`) and Bengali (`bn`), Yellow (`#FFC107`) + Red (`#E53935`) Modern Dark theme default, switchable `gold`/`crimson`/`emerald` app themes, `chatTheme` bubble accents, and scaled typography (`small`/`normal`/`large`).
- **Authentication & Super Admin**: Minimalist Phone OTP sign-in screen (language + country dial code + phone OTP). Super Admin console (`users`, moderation, groups/channels, reports, analytics, announcements, platform settings, audit logs) strictly enforced by Firebase Auth verified phone claim in `firestore.rules`.
- **Monetization**: Google Mobile Ads SDK (`25.6.0`) Banner, Native, and Rewarded ads (credits + temporary ad-free window stored in DataStore) using sample/test IDs.
- **Long-Term Maintainability Foundation**: Added `/README.md`, `/docs/ARCHITECTURE.md`, `/docs/DATABASE_SCHEMA.md`, `/docs/DEVELOPMENT_GUIDE.md`, and `/CHANGELOG.md`; synchronized `/firebase-blueprint.json` with `Models.kt` and deployed `firestore.rules`.

### Security
- Zero-trust Firestore rules verified by 5/5 emulator tests (`firestore.test.js`) and deployed.
- Private user preferences isolated to owner/admin; discovery directory contains no PII.
- Zero hardcoded admin passwords or secrets in client code or documentation.
