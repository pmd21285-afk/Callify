# Callify Smart QR Connect — Zero-Budget Hosting & Setup Guide

Callify Smart QR Connect uses standard HTTPS Android App Links (`https://callify.app/u/<username>`) with a backward-compatible custom scheme (`callify://u/<username>`).

## 1. Security Model
- **Public Profile Link**: `https://callify.app/u/<username>` (contains **no secret token**, safe to copy and share publicly).
- **Smart QR Code Payload**: `https://callify.app/u/<username>?t=<rotatableToken>`
- **Firestore Directory**: Stores **only** `qrTokenHash = SHA-256(rotatableToken)` in `directory/{uid}.qrTokenHash` (never stores the raw token in Firestore).
- **Web Fallback (`public/u/index.html`)**: Uses `textContent` only (XSS-safe), never renders the `?t=` token in the page, and passes it strictly into the `Open in Callify` app intent.
- **Friend Requests (`friend_requests/{uidA__uidB}`)**: Deterministic ID prevents duplicates, Firestore rules enforce authentication, block checks (both directions), self-request prevention, and token hash verification.

## 2. Free Hosting Options ($0 / Zero-Budget)
### Option A: Firebase Hosting (Spark Free Plan)
1. Install Firebase CLI locally and run `firebase init hosting` (choose `public` as the public directory, single-page rewrite `/u/**` -> `/u/index.html`).
2. Copy `releases/callify-00.apk` to `public/download/callify-00.apk` (or update `#downloadApkBtn` href in `public/u/index.html` to a GitHub Releases APK link).
3. Ensure `public/.well-known/assetlinks.json` is served with `Content-Type: application/json` and no redirect.
4. Run `firebase deploy --only hosting`.
5. Connect your custom domain `callify.app` (free SSL included).

### Option B: GitHub Pages (Free)
1. Push the contents of `public/` to a GitHub Pages repository (e.g., `gh-pages` branch).
2. Add a custom domain `callify.app` with HTTPS enabled.
3. Add a `404.html` copy of `public/u/index.html` so `/u/<username>` resolves cleanly on static hosting.

## 3. Update `assetlinks.json` for Release / Play Store
Current `public/.well-known/assetlinks.json` contains the **debug keystore** SHA-256 fingerprint:
```
8B:31:E5:DB:74:B6:84:CB:97:F9:D2:C6:FB:1C:0E:C6:F4:47:75:3C:D3:A0:AA:75:85:2E:7F:38:00:7A:E9:DA
```
Before publishing to Google Play, append your **release** and **Play App Signing** SHA-256 certificate fingerprints to `sha256_cert_fingerprints`.

## 4. Real-Device Verification Checklist
1. Deploy `public/` over HTTPS and verify `https://callify.app/.well-known/assetlinks.json` returns `200 OK` JSON.
2. Verify Android App Link status on device: `adb shell pm get-app-links com.aistudio.callify.vkmxra` (should show `verified`).
3. **Installed App Flow (Phone A -> Phone B)**: Open My QR on Phone A, scan with Phone B's camera -> Callify opens directly to Phone A's profile with `Verified via Callify QR` -> tap **Add Friend / Send Request** -> Phone A accepts in **QR > Requests** -> both are connected as friends.
4. **Not-Installed Fallback**: Scan Phone A's QR with a phone without Callify -> browser opens `public/u/index.html` showing `@username`, **Open in Callify**, **Download Callify APK**, and **Google Play Store — Coming Soon**.
5. **Cold Start & Sign-In**: Force-close Callify (or sign out), open `https://callify.app/u/<username>` -> sign in -> app immediately routes to `@username`'s profile.
6. **QR Rotation**: Tap Refresh in My QR on Phone A -> scanning the old QR shows `QR token expired` and blocks friend request creation.
