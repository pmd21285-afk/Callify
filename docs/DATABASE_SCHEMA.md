# CALLIFY — Database Schema & Backward Compatibility Guide

All persistent app data lives in **Cloud Firestore** (database ID configured in `app/src/main/res/values/firebase_applet_config.xml`).
The machine-readable schema source of truth is `/firebase-blueprint.json`, enforced by `/firestore.rules` and verified by `/firestore.test.js`.

---

## Backward Compatibility Rules (MANDATORY)

When adding features or modifying data structures in future updates:

1. **Additive-Only Changes**: Add new fields as **optional** with safe default values in Kotlin (`Models.kt`). Older user documents without the new field must still deserialize cleanly.
2. **Never Rename or Delete Active Fields**: Renaming a field or changing its type (e.g., `String` -> `Long`, `Boolean` -> `String`) breaks existing user documents and older app builds. If a new format is needed, introduce a new field name (e.g., `fieldV2`) and fall back to the old field.
3. **Keep Required Field Lists Stable**: Never add a brand-new field to `hasAll([...])` in `firestore.rules` `update` rules in a way that blocks older documents lacking that field.
4. **Sync All 4 Files Together**: Whenever adding/changing a Firestore field or enum value:
   - `app/src/main/java/com/example/data/Models.kt`
   - `firebase-blueprint.json`
   - `firestore.rules` (`isValid*` helper + `create`/`update` key allowlists)
   - `firestore.test.js` (add or update emulator test)
5. **Preserve Auth & UID Paths**: Documents under `/users/{userId}`, `/directory/{userId}`, `/chats/*`, `/calls/*`, and `/admins/*` are keyed by Firebase Auth UID. Never change Auth provider rules or document key conventions without an explicit migration plan.
6. **Avoid Broad Destructive Migrations**: Never wipe or bulk-rewrite production collections from the Android client.
7. **Always Use `@IgnoreExtraProperties`**: All Firestore DTOs in `Models.kt` carry `@Keep` and `@IgnoreExtraProperties` so future server/client fields never crash older app versions.

---

## Collections Overview

| Path | Entity | Access Model | Key Query Pattern |
| --- | --- | --- | --- |
| `/users/{userId}` | `UserProfile` | Owner get/create/update; Admin get/list/suspend/ban; Super Admin delete | Document get by `uid` |
| `/users/{userId}/contacts/{contactId}` | `ContactEntry` | Owner only | Subcollection list |
| `/users/{userId}/blocked/{blockedUid}` | `BlockedEntry` | Owner only | Subcollection list |
| `/directory/{userId}` | `DirectoryEntry` | Signed-in read (searchable); Owner update; Admin toggle searchable; Super Admin delete | `whereEqualTo("searchable", true)` |
| `/admins/{adminUid}` | `AdminRecord` | Self/Admin get; Admin list; Super Admin create/delete | Document get by `uid` |
| `/chats/{chatId}` | `Chat` | Members or Admin | `whereArrayContains("memberUids", uid)` |
| `/chats/{chatId}/messages/{messageId}` | `Message` | Members (via denormalized `memberUids`) or Admin | `whereArrayContains("memberUids", uid)` |
| `/chats/{chatId}/typing/{uid}` | `TypingIndicator` | Members (via denormalized `memberUids`) or Admin | `whereArrayContains("memberUids", uid)` |
| `/statuses/{statusId}` | `StatusUpdate` | Owner or `privacy == "everyone"` or Admin | `whereEqualTo("privacy", "everyone")` / `whereEqualTo("ownerId", uid)` |
| `/communities/{communityId}` | `Community` | Members or `visibility == "public"` or Admin | `whereEqualTo("visibility", "public")` / `whereArrayContains("memberUids", uid)` |
| `/communities/{communityId}/posts/{postId}` | `CommunityPost` | Public or member (via denormalized `memberUids`) or Admin | Aligned query matching rule |
| `/calls/{callId}` | `CallRecord` | Participants or Admin | `whereArrayContains("participantUids", uid)` |
| `/reports/{reportId}` | `Report` | Creator create/get; Admin read/update/resolve | Admin list |
| `/platform_settings/{settingId}` | `PlatformSettings` | Signed-in read (`global`); Super Admin write | Document get `global` |
| `/audit_logs/{logId}` | `AuditLog` | Admin read; Admin create (immutable, no update/delete) | Admin list |

---

## Local DataStore (Client-Only Preferences)
Stored safely on-device via `AdRewardsStore.kt` (does **not** affect Firestore schema):
- `rewardCredits: Int`
- `adFreeUntilMillis: Long`

---

## Safe Schema Change Procedure
1. **Back up first**: Export/sync project (GitHub or ZIP) and note the change in `/CHANGELOG.md`.
2. **Add optional field** with default in `Models.kt`.
3. **Update `firebase-blueprint.json`** with property name, type, and enum (if any).
4. **Update `firestore.rules`** allowlist and `isOpt*` validator (never break existing docs).
5. **Run emulator rules tests**:
   ```bash
   firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
   ```
6. **Deploy rules** only after all tests pass.
7. **Compile app** and verify existing accounts still open cleanly.
