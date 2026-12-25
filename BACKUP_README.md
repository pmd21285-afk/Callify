# CALLIFY — Permanent Source Backup, Restoration & Version Management Guide

- **App Name**: Callify
- **Application ID (Package Name)**: `com.aistudio.callify.vkmxra`
- **Namespace**: `com.example`
- **Version**: `V1.0` (`versionName = "1.0"`, `versionCode = 1`)
- **Backup Date**: `2026-12-24`
- **Original Immutable Source Archive**: `backups/source/Callify_Original_Source_2026-12-24.zip`
- **Versioned Baseline Archive**: `backups/source/versions/Callify_V1.0_Original.zip`
- **APK Backup**: `backups/apk/Callify_V1.0_Original_debug_2026-12-24.apk`
- **Budget Policy**: 100% Zero-Budget (Local ZIP + Local APK + Free Spark Plan Firebase + Free Git/GitHub optional)

---

## ১. প্রজেক্ট কীভাবে আবার Open করবেন (How to Re-Open the Project)

1. `Callify_Original_Source_2026-12-24.zip` ফাইলটি একটি ফাঁকা ফোল্ডারে Extract করুন (যেমন `Callify_Project/`)।
2. **Android Studio** খুলুন → **File → Open** → Extract করা `Callify_Project/` ফোল্ডারটি সিলেক্ট করুন।
3. **JDK 17 বা JDK 21** Gradle JDK হিসেবে সিলেক্ট করুন (**Settings → Build, Execution, Deployment → Build Tools → Gradle → Gradle JDK**)।
4. Android Studio প্রথমবার Gradle Sync করবে এবং `gradle/wrapper/gradle-wrapper.properties` অনুযায়ী **Gradle 9.3.1** ব্যবহার করবে।
5. (কমান্ড-লাইন ব্যবহার করলে) টার্মিনাল খুলে প্রজেক্ট রুটে যান এবং:
   ```bash
   chmod +x gradlew
   ./gradlew tasks
   ```

---

## ২. কীভাবে APK Build করবেন (How to Build the APK)

### ধাপ A — Debug Keystore প্রস্তুত করা (নিরাপত্তার কারণে Keystore ZIP-এর বাইরে রাখা হয়েছে)
প্রজেক্টের `app/build.gradle.kts`-এ `signingConfigs` রুট ফোল্ডারে `debug.keystore` আশা করে (alias: `androiddebugkey`, password: `android`)।
- আপনার আলাদাভাবে নিরাপদ রাখা `debug.keystore` ফাইলটি প্রজেক্ট রুটে কপি করুন, **অথবা** লোকাল টেস্টিংয়ের জন্য নিচের কমান্ড দিয়ে একটি নতুন Debug Keystore তৈরি করুন:
  ```bash
  keytool -genkeypair -v -keystore debug.keystore -storepass android \
    -alias androiddebugkey -keypass android -keyalg RSA -keysize 2048 \
    -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
  ```

### ধাপ B — Unit Test ও Debug APK Build চালানো
```bash
# 1. সব Unit ও Robolectric Startup Test চালান
./gradlew :app:testDebugUnitTest --console=plain

# 2. Installable Debug APK তৈরি করুন
./gradlew :app:assembleDebug --console=plain
```
তৈরি হওয়া APK পাওয়া যাবে:
`app/build/outputs/apk/debug/app-debug.apk`

Android Studio GUI থেকে করতে চাইলে: **Build → Generate App Bundles or APKs → Generate APKs**।

---

## ৩. প্রয়োজনীয় Software ও Configuration (Required Environment)

| Component | Version / Requirement |
| --- | --- |
| **Android Studio** | Ladybug / Meerkat / Otter (2024.2+) বা নতুন |
| **JDK** | Java 17 বা Java 21 (`sourceCompatibility = VERSION_11`) |
| **Gradle Wrapper** | `9.3.1` (`gradle/wrapper/gradle-wrapper.properties`) |
| **Android Gradle Plugin (AGP)** | `9.1.1` (`gradle/libs.versions.toml`) |
| **Kotlin / Compose BOM** | Kotlin `2.4.21`, Compose BOM `2026.06.01`, KSP `2.3.14` |
| **Android SDK** | `compileSdk = 37`, `targetSdk = 37`, `minSdk = 24` |
| **Firebase CLI & Node.js** *(ঐচ্ছিক)* | Firestore Rules টেস্ট (`firestore.test.js`) বা Rules Deploy-এর জন্য |

---

## ৪. Firebase Project কীভাবে Connect করবেন (Firebase Setup Guide)

Callify অ্যাপের Firebase কনফিগারেশন ইতিমধ্যেই নিচের ফাইলগুলোতে সংযুক্ত আছে:
- **Firebase Project ID**: `next-6ffe8`
- **Firestore Named Database ID**: `ai-studio-android-callify-ee0d4062-2f1d-471a-8e97-a59778526aac` (`app/src/main/res/values/firebase_applet_config.xml`)
- **Client Config**: `app/google-services.json` (`com.aistudio.callify.vkmxra`)
- **Security Rules & Schema**: `firestore.rules`, `storage.rules`, `firebase-blueprint.json`, `firebase.json`

নতুন কম্পিউটার বা নতুন Firebase প্রজেক্টে কানেক্ট করতে চাইলে:
1. Firebase Console (`https://console.firebase.google.com`) থেকে প্রজেক্টে যান (**Spark Free Plan**)।
2. নতুন Keystore ব্যবহার করলে (`keytool -list -v -keystore debug.keystore -alias androiddebugkey`) পাওয়া **SHA-1 ও SHA-256** ফিঙ্গারপ্রিন্ট Firebase Project Settings → Android App (`com.aistudio.callify.vkmxra`)-এ যোগ করুন, নাহলে **Google Sign-In** কাজ করবে না।
3. প্রয়োজন হলে নতুন `google-services.json` ডাউনলোড করে `app/google-services.json`-এ রাখুন।
4. Firestore Rules লোকাল এমুলেটরে পরীক্ষা করতে:
   ```bash
   firebase emulators:exec --only firestore --project demo-no-project "node --test firestore.test.js"
   ```

---

## ৫. প্রয়োজনীয় ফাইলগুলোর তালিকা (Included & Excluded Inventory)

### Backup ZIP-এ যা সংরক্ষিত আছে:
- `app/src/main/java/com/example/` — সমস্ত Kotlin ও Jetpack Compose UI, `MainActivity.kt`, Chat/Call/WebRTC/Offline Queue/Stories/Stickers/Settings/Admin কোড
- `app/src/main/res/` — ড্রয়েবল, আইকন, `strings.xml`, `themes.xml`, `file_paths.xml`, `firebase_applet_config.xml`
- `app/src/main/AndroidManifest.xml` — পারমিশন, Service, Receiver, `FileProvider`
- `app/src/test/java/com/example/` — ৩৮টি Unit ও Robolectric Startup/Offline Queue/P2P টেস্ট
- `app/build.gradle.kts`, `app/proguard-rules.pro`, `app/google-services.json`
- `build.gradle.kts`, `settings.gradle.kts`, `gradle.properties`, `gradlew`, `gradle/libs.versions.toml`, `gradle/wrapper/`
- `firebase.json`, `firebase-blueprint.json`, `firestore.rules`, `firestore.test.js`, `storage.rules`, `functions/` (`index.js`, `pushHandlers.js`, `package.json`, `test/`)
- `README.md`, `BACKUP_README.md`, `CHANGELOG.md`, `docs/`, `metadata.json`, `.env.example`, `.gitignore`, `scripts/create_version_backup.sh`

### নিরাপত্তার জন্য যা ZIP থেকে বাদ দেওয়া হয়েছে:
- `.env` (লোকাল API/secret পরিবেশ ফাইল)
- `debug.keystore`, `debug.keystore.base64`, `my-upload-key.jks`, `*.keystore`, `*.jks` (সাইন করার গোপন কী)
- `local.properties` (মেশিন-নির্দিষ্ট SDK পাথ)
- `.gradle/`, `build/`, `app/build/`, `.build-outputs/`, `.kotlin/`, `node_modules/`, `functions/node_modules/` (পুনঃতৈরিযোগ্য বিল্ড ক্যাশ)
- `backups/`, `releases/*.apk`, `callify/*.apk` (অতিরিক্ত বড় বাইনারি যেন ZIP-এর ভেতর ঢুকে না পড়ে)

---

## ৬. Signing Keystore ও Secret নিরাপদ Backup নির্দেশনা (Security Rule)

- **কখনোই** `.env`, `my-upload-key.jks`, `debug.keystore`, বা কোনো Firebase Service Account Private Key-কে পাবলিক Git বা শেয়ার করা ZIP-এ রাখবেন না।
- আপনার নিজের ফোনে বা অফলাইন এনক্রিপ্টেড ড্রাইভে / পাসওয়ার্ড-প্রোটেক্টেড USB-তে আলাদাভাবে সংরক্ষণ করুন:
  1. `my-upload-key.jks` (ভবিষ্যতের Play Store Release কী — হারিয়ে গেলে Play Store অ্যাপ আপডেট করা যাবে না) এবং এর `storePassword` / `keyPassword` / `keyAlias`।
  2. `debug.keystore` (যাতে Firebase SHA-1 ফিঙ্গারপ্রিন্ট অপরিবর্তিত থাকে)।
  3. `.env` (যদি ভবিষ্যতে কোনো থার্ড-পার্টি API কী যোগ করেন)।

---

## ৭. Future Version Management System (ভবিষ্যৎ ভার্সন ব্যবস্থাপনা)

ভবিষ্যতে প্রতিবার নতুন আপডেট করার আগে বা পরে নিচের কমান্ড ব্যবহার করে **নতুন ভার্সন ZIP** তৈরি করবেন — পুরোনো কোনো ভার্সন বা `Callify_Original_Source_2026-12-24.zip` কখনো Overwrite বা Delete হবে না:

```bash
# উদাহরণ: নতুন আপডেটের পর V1.1 ব্যাকআপ তৈরি
./scripts/create_version_backup.sh V1.1 Update "Added new feature description"

# পরের আপডেটে V1.2 ব্যাকআপ তৈরি
./scripts/create_version_backup.sh V1.2 Update "Bug fixes and improvements"
```

### ফোল্ডার কাঠামো:
```text
backups/
├── README.md
├── CHECKSUMS.sha256
├── VERSION_HISTORY.json
├── VERSION_HISTORY.md
├── source/
│   ├── Callify_Original_Source_2026-12-24.zip    # স্থায়ী Original Backup (অপরিবর্তনীয়)
│   └── versions/
│       ├── Callify_V1.0_Original.zip              # Baseline V1.0
│       ├── Callify_V1.1_Update.zip                # ভবিষ্যৎ আপডেট (উদাহরণ)
│       └── Callify_V1.2_Update.zip                # ভবিষ্যৎ আপডেট (উদাহরণ)
└── apk/
    ├── Callify_V1.0_Original_debug_2026-12-24.apk
    └── Callify_V1.0_BUILD_INFO.md
```
