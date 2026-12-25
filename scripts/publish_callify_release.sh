#!/usr/bin/env bash
set -euo pipefail

# Callify Zero-Budget Smart Update Release Publisher Helper
# Prepares a verified update manifest JSON + optional FCM data payload template.
# Refuses fake, HTTP, or placeholder URLs. Does NOT deploy anything automatically.
#
# Usage:
#   bash scripts/publish_callify_release.sh \
#     --apk backups/apk/Callify_V1.5.2_PrivateSearchBar_debug_2026-12-25.apk \
#     --full-url "https://<your-real-release-host>/Callify_v1.5.3.apk" \
#     [--patch-file releases/patch_4_to_5.patch --from-version 4 --patch-url "https://<host>/patch_4_to_5.patch"] \
#     [--expected-cert-sha256 "8b31e5db74b684cb97f9d2c6fb1c0ec6f447753cd3a0aa75852e7f38007ae9da"] \
#     [--title "Callify Update"] \
#     [--notes "Bug fixes and improvements"] \
#     [--mandatory]

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

APK_PATH=""
FULL_URL=""
PATCH_FILE=""
PATCH_URL=""
FROM_VERSION=""
EXPECTED_CERT=""
TITLE="Callify Smart Update"
NOTES="Performance improvements and bug fixes"
IS_MANDATORY="false"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --apk) APK_PATH="$2"; shift 2 ;;
    --full-url) FULL_URL="$2"; shift 2 ;;
    --patch-file) PATCH_FILE="$2"; shift 2 ;;
    --patch-url) PATCH_URL="$2"; shift 2 ;;
    --from-version) FROM_VERSION="$2"; shift 2 ;;
    --expected-cert-sha256) EXPECTED_CERT="$2"; shift 2 ;;
    --title) TITLE="$2"; shift 2 ;;
    --notes) NOTES="$2"; shift 2 ;;
    --mandatory) IS_MANDATORY="true"; shift 1 ;;
    *) echo "Unknown argument: $1" >&2; exit 1 ;;
  esac
done

validate_https_url() {
  local label="$1"
  local url="$2"
  local lower
  lower="$(echo "$url" | tr '[:upper:]' '[:lower:]')"
  if [[ ! "$url" =~ ^https://[^[:space:]]+$ ]]; then
    echo "ERROR: $label must be a valid HTTPS URL (got '$url')." >&2
    exit 2
  fi
  for marker in "<your-username>" "your-username" "placeholder" "example.com" "github.com/callify/releases" "raw.githubusercontent.com/callify/releases"; do
    if [[ "$lower" == *"$marker"* ]]; then
      echo "ERROR: $label contains forbidden placeholder marker '$marker'." >&2
      exit 2
    fi
  done
}

if [[ -z "$APK_PATH" || ! -f "$APK_PATH" ]]; then
  echo "ERROR: --apk must point to an existing APK file." >&2
  exit 1
fi
validate_https_url "--full-url" "$FULL_URL"

SDK_ROOT="${ANDROID_SDK_ROOT:-/opt/android/sdk}"
AAPT2="$(find "$SDK_ROOT/build-tools" -name aapt2 2>/dev/null | sort -V | tail -n 1 || true)"
APKSIGNER="$(find "$SDK_ROOT/build-tools" -name apksigner 2>/dev/null | sort -V | tail -n 1 || true)"

if [[ -z "$AAPT2" || -z "$APKSIGNER" ]]; then
  echo "ERROR: aapt2 or apksigner not found under $SDK_ROOT/build-tools." >&2
  exit 1
fi

BADGING_ALL="$("$AAPT2" dump badging "$APK_PATH")"
BADGING="$(printf '%s\n' "$BADGING_ALL" | sed -n '1p')"
PKG_NAME="$(printf '%s\n' "$BADGING" | sed -n "s/^package: name='\([^']*\)'.*/\1/p")"
VERSION_CODE="$(printf '%s\n' "$BADGING" | sed -n "s/.*versionCode='\([^']*\)'.*/\1/p")"
VERSION_NAME="$(printf '%s\n' "$BADGING" | sed -n "s/.*versionName='\([^']*\)'.*/\1/p")"

if [[ -z "$PKG_NAME" || -z "$VERSION_CODE" || -z "$VERSION_NAME" ]]; then
  echo "ERROR: Could not parse package metadata from APK." >&2
  exit 1
fi

VERIFY_OUT="$("$APKSIGNER" verify --verbose --print-certs "$APK_PATH")"
CERT_SHA256="$(printf '%s\n' "$VERIFY_OUT" | sed -n 's/.*certificate SHA-256 digest: \([a-fA-F0-9]\{64\}\).*/\1/p' | sed -n '1p' | tr '[:upper:]' '[:lower:]')"

if [[ -z "$CERT_SHA256" ]]; then
  echo "ERROR: APK digital signature could not be verified." >&2
  exit 3
fi

if [[ -n "$EXPECTED_CERT" ]]; then
  EXP_LOWER="$(echo "$EXPECTED_CERT" | tr '[:upper:]' '[:lower:]')"
  if [[ "$CERT_SHA256" != "$EXP_LOWER" ]]; then
    echo "ERROR: Signing certificate mismatch! Expected $EXP_LOWER, got $CERT_SHA256" >&2
    exit 3
  fi
fi

APK_SIZE="$(stat -c%s "$APK_PATH")"
APK_SHA256="$(sha256sum "$APK_PATH" | awk '{print tolower($1)}')"
RELEASE_DATE="$(date -u +%Y-%m-%d)"

DELTA_JSON="[]"
SIZE_LABEL="$(python3 -c "b=$APK_SIZE; print(f'{b/(1024*1024):.1f} MB')")"

if [[ -n "$PATCH_FILE" || -n "$PATCH_URL" || -n "$FROM_VERSION" ]]; then
  if [[ -z "$PATCH_FILE" || ! -f "$PATCH_FILE" || -z "$PATCH_URL" || -z "$FROM_VERSION" ]]; then
    echo "ERROR: Delta patch requires --patch-file, --patch-url, and --from-version together." >&2
    exit 1
  fi
  validate_https_url "--patch-url" "$PATCH_URL"
  PATCH_SIZE="$(stat -c%s "$PATCH_FILE")"
  PATCH_SHA256="$(sha256sum "$PATCH_FILE" | awk '{print tolower($1)}')"
  if (( PATCH_SIZE >= APK_SIZE )); then
    echo "WARN: Patch ($PATCH_SIZE bytes) is not smaller than full APK ($APK_SIZE bytes); omitting delta entry." >&2
  else
    DELTA_JSON="$(python3 - <<EOF
import json
print(json.dumps([{
  "fromVersionCode": int("$FROM_VERSION"),
  "patchUrl": "$PATCH_URL",
  "patchSha256": "$PATCH_SHA256",
  "patchSizeBytes": int("$PATCH_SIZE"),
  "targetApkSha256": "$APK_SHA256"
}], indent=2))
EOF
)"
    SIZE_LABEL="$(python3 -c "b=$PATCH_SIZE; print(f'{b/(1024*1024):.1f} MB')")"
  fi
fi

OUT_DIR="$ROOT_DIR/releases/v${VERSION_NAME}"
mkdir -p "$OUT_DIR"
MANIFEST_OUT="$OUT_DIR/update_manifest_v${VERSION_NAME}.json"
FCM_OUT="$OUT_DIR/fcm_update_payload_v${VERSION_NAME}.json"

python3 - <<EOF
import json
notes = [n.strip() for n in """$NOTES""".split(";") if n.strip()]
manifest = {
    "versionCode": int("$VERSION_CODE"),
    "versionName": "$VERSION_NAME",
    "title": "$TITLE",
    "releaseDate": "$RELEASE_DATE",
    "releaseNotes": notes,
    "fullApkUrl": "$FULL_URL",
    "fullApkSha256": "$APK_SHA256",
    "fullApkSizeBytes": int("$APK_SIZE"),
    "deltaUpdates": json.loads("""$DELTA_JSON"""),
    "isMandatory": "$IS_MANDATORY" == "true",
}
with open("$MANIFEST_OUT", "w", encoding="utf-8") as f:
    json.dump(manifest, f, indent=2)

fcm = {
    "message": {
        "topic": "callify_updates",
        "data": {
            "type": "app_update",
            "versionCode": "$VERSION_CODE",
            "versionName": "$VERSION_NAME",
            "sizeLabel": "$SIZE_LABEL",
            "title": "CALLIFY UPDATE AVAILABLE",
            "body": "A new version of Callify is available! Update now to enjoy the latest features and improvements."
        }
    }
}
with open("$FCM_OUT", "w", encoding="utf-8") as f:
    json.dump(fcm, f, indent=2)
EOF

echo "=== RELEASE MANIFEST GENERATED ==="
echo "Package:       $PKG_NAME"
echo "Version:       v$VERSION_NAME (versionCode=$VERSION_CODE)"
echo "APK Size:      $APK_SIZE bytes"
echo "APK SHA-256:   $APK_SHA256"
echo "Signer SHA256: $CERT_SHA256"
echo "Manifest:      $MANIFEST_OUT"
echo "FCM Template:  $FCM_OUT"
echo ""
echo "Next steps (Zero-Budget Firebase Spark):"
echo "  1. Upload APK (and optional patch) to your real HTTPS release host."
echo "  2. Update Firestore document app_updates/latest (via Firebase Console or Super Admin)."
echo "  3. Active/background clients auto-notify once via Firestore listener / WorkManager."
echo "  4. For instant server-side push to closed devices, send $FCM_OUT via a trusted Admin SDK script."
