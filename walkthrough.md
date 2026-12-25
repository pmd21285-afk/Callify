# Security Summary

**Reviewed Files**: 12 (`firestore.rules`, `firestore.test.js`, `Models.kt`, `Constants.kt`, `IdentityResolver.kt`, `CallifyRepository.kt`, `CallifyAdminRepository.kt`, `SettingsScreen.kt`, `SuperAdminScreen.kt`, `MainActivity.kt`, `CallifySecurityHardeningTest.kt`, `CallifyPrivateSearchAndFilterTest.kt`)
**Issues Resolved**: 7

### Issues Resolved
| Area | File | Line | What Was Happening | Impact | Status | How It Was Fixed |
|---|---|---|---|---|---|---|
| Public Directory Phone Privacy | `firestore.rules` / `CallifyRepository.kt` | 129-135 / 478 | Phone numbers and `phoneDigits` could be written to `/directory/{userId}` without explicit user consent, and `ensureUserProfile` auto-published `user.phoneNumber` at login. | High | Fixed | Added `phonePublicConsent` (default `false`) in `Models.kt`, `CallifyRepository.kt`, and `SettingsScreen.kt`; `firestore.rules` rejects non-empty `phone`/`phoneDigits` unless `phonePublicConsent == true`; `IdentityResolver.sanitizePublicDirectoryEntry` strips phone data if consent is absent. |
| Hidden Profile Lookup (`directory` `get`) | `firestore.rules` | 536 | Signed-in users could fetch a non-searchable `/directory/{userId}` document directly by knowing `userId` (`allow get: if isSignedIn()`). | Medium | Fixed | Restricted `directory` `allow get` to `isOwner(userId) || resource == null || resource.data.searchable == true || isAdmin()`. |
| Client-Side Admin Action Spoofing | `SuperAdminScreen.kt` | 317 | Suspend/Ban action visibility checked user-editable `u.phoneHint != SUPER_ADMIN_PHONE`, allowing any user to spoof `phoneHint` in their profile to hide moderation actions from UI. | Medium | Fixed | Replaced `phoneHint` comparison with verified `u.userId != currentUserId` and admin role checks (`isSuperAdmin || !isTargetAdmin`) plus backend enforcement in `CallifyAdminRepository.kt` and `firestore.rules`. |
| Admin PII & Role UI Exposure | `SuperAdminScreen.kt` / `SettingsScreen.kt` | 469 / 421 | Hardcoded Super Admin phone and Gmail (`pmd21285@gmail.com`) were rendered in Admin Roles UI even to appointed moderators, and `SettingsScreen` labeled all moderators as "Verified Super Admin". | Low | Fixed | Removed hardcoded Super Admin phone/email string from `SuperAdminScreen.kt`, separated Super Admin vs Moderator labels in `SettingsScreen.kt`, and gated Official Update Story UI strictly to `isSuperAdmin`. |
| Moderator Self/Peer Escalation & Case-Sensitive Email | `firestore.rules` / `CallifyAdminRepository.kt` | 27, 463 / 119 | Appointed moderators could target themselves or another admin on `/users/{userId}` updates, and `isSuperAdmin()` matched `email` case-sensitively. | High | Fixed | Restricted non-Super-Admin moderator updates on `/users/{userId}` to exclude self and existing admins; normalized email check with `.lower()`; rejected anonymous or blank claims in `Constants.isSuperAdminClaims`. |
| Private Status & Community Access | `firestore.rules` | 620, 676 | Non-owners could update reactions/viewers on `'contacts'`-only statuses, and outsiders could post into or react inside `'private'` communities. | Medium | Fixed | Restricted non-owner status updates to `existing().privacy == 'everyone'`, and verified parent community visibility/membership on community post creation and reaction updates. |
| Missing Document Guard on Username Delete | `firestore.rules` | 1097 | Deleting a nonexistent `/usernames/{username}` document could fail evaluating `existing().uid`. | Low | Fixed | Added `resource != null` check before `existing().uid == request.auth.uid` on `/usernames/{username}` `allow delete`. |

### Safeguards Verified
| Area | File | How It's Protected |
|---|---|---|
| Super Admin Identity | `firestore.rules` / `Constants.kt` | Requires verified Firebase Auth claims (`phone_number == '+8801991718722'` or `email_verified == true` with `email.lower() == 'pmd21285@gmail.com'`), rejecting anonymous accounts and ignoring spoofable Firestore fields like `phoneHint`. |
| `@username` Search & Email Isolation | `firestore.rules` / `IdentityResolver.kt` | Searchable `@username` lookup works across `/directory/{userId}` and `/usernames/{username}` while banning email strings in public directory fields and isolating `/users/{userId}` to owners and admins. |
| Smart Update Publishing (`app_updates/latest`) | `firestore.rules` / `UpdateVerificationManager.kt` | Only verified Super Admin can write HTTPS-only, non-placeholder, 64-char SHA-256 update manifests; Android verifies SHA-256 and V2/V3 signing certificate (`8b31e5db...`) before invoking PackageInstaller. |
| P2P Media & Multi-Device Push | `firestore.rules` | Enforces participant-only access, SHA-256 format, MIME allowlist, and size bounds on `mediaTransfers`, plus owner-only isolation on `/users/{userId}/devices/{deviceId}`. |

## PoC Verification

### 1. Public Directory Phone Exposure Without Consent

#### Summary
| Field | Value |
|---|---|
| Issue Type | Missing Consent & PII Exposure in Public Directory |
| Impact | High |
| Affected File | `firestore.rules:133` & `IdentityResolver.kt:42` |
| Test Scenario | Authenticated user attempts to write `phone: "+8801712345678"` and `phoneDigits: "8801712345678"` to `/directory/{uid}` with `phonePublicConsent: false` (or omitted), while another user searches by `@username` and `phoneDigits`. |

#### How It Was Fixed
Both Android client persistence (`CallifyRepository.kt`) and server-side security rules (`firestore.rules`) require explicit `phonePublicConsent == true` before storing or returning `phone`/`phoneDigits` in `/directory/{userId}`. `IdentityResolver.sanitizePublicDirectoryEntry` also strips phone numbers from legacy entries lacking consent.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | Signed-in client sends `/directory/{uid}` write with `phone` / `phoneDigits` while `phonePublicConsent` is `false` or omitted | Request enters `/directory/{userId}` `allow create`/`allow update` |
| 2 | `isValidDirectoryEntry(incoming())` evaluates lines 133–135 in `firestore.rules` | Condition requires `phonePublicConsent == true` or empty `phone`/`phoneDigits` -> returns **false** |
| 3 | Firestore rejects write with `PERMISSION_DENIED`; consented `@username`-only document remains searchable with empty `phone`/`phoneDigits` | **Handled Safely** |

#### Conclusion
**Fix Verified** - Neither direct Firestore writes nor client search results can expose a user's phone number in the public directory without explicit opt-in consent, while `@username` search continues to work normally.

---

### 2. Super Admin Spoofing via `phoneHint` and Moderator Escalation

#### Summary
| Field | Value |
|---|---|
| Issue Type | Authorization Bypass via Client-Editable Field & Self/Peer Moderation |
| Impact | High |
| Affected File | `SuperAdminScreen.kt:317` & `firestore.rules:464` |
| Test Scenario | Ordinary user sets `phoneHint: "+8801991718722"` in `/users/{uid}`; appointed moderator attempts to suspend themselves, appoint another admin, read `audit_logs`, or publish to `app_updates/latest`. |

#### How It Was Fixed
UI checks in `SuperAdminScreen.kt` were updated to compare verified `userId` and admin status instead of user-editable `phoneHint`. Server-side rules in `firestore.rules` validate only Firebase Auth token claims (`phone_number` / verified Google `email`), block self/peer admin moderation, and restrict `admins`, `audit_logs`, and `app_updates/latest` writes exclusively to verified Super Admin.

#### Step-by-Step Trace
| Step | What Happens in the Code | Outcome |
|---|---|---|
| 1 | User writes `phoneHint: "+8801991718722"` to own `/users/{uid}` profile and tries to read `audit_logs` or write `app_updates/latest` | Token claims lack `+8801991718722` and `pmd21285@gmail.com` (`email_verified == true`) |
| 2 | `isSuperAdmin()` at `firestore.rules:20-29` evaluates `request.auth.token` claims | Evaluates to **false** (`PERMISSION_DENIED`) |
| 3 | Appointed moderator attempts self-suspension on `/users/{modUid}` or `admins` write | Blocked by `request.auth.uid != userId` (`firestore.rules:464`) and `isSuperAdmin()` (`firestore.rules:550`) |

#### Conclusion
**Fix Verified** - Ordinary users and appointed moderators cannot spoof Super Admin identity, escalate privileges, modify `admins`, or publish Smart Update manifests.
