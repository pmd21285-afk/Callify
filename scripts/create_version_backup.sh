#!/usr/bin/env bash
set -euo pipefail

# Callify Zero-Budget Immutable Version Backup Manager
# Usage:
#   ./scripts/create_version_backup.sh <VERSION_TAG> [LABEL] [NOTES]
# Examples:
#   ./scripts/create_version_backup.sh V1.0 Original "Initial verified baseline"
#   ./scripts/create_version_backup.sh V1.1 Update "Offline delivery & UI polish"

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT_DIR"

VERSION_TAG="${1:-}"
LABEL="${2:-Update}"
NOTES="${3:-Version backup created on $(date -u +%Y-%m-%d)}"

if [[ -z "$VERSION_TAG" ]]; then
  echo "Usage: $0 <VERSION_TAG e.g. V1.1> [Label e.g. Update|Original] [Notes]" >&2
  exit 1
fi

if [[ ! "$VERSION_TAG" =~ ^V[0-9]+(\.[0-9]+)*$ ]]; then
  echo "Error: VERSION_TAG must look like V1.0, V1.1, V1.2 (got '$VERSION_TAG')." >&2
  exit 1
fi

DATE_UTC="$(date -u +%Y-%m-%d)"
OUT_DIR="$ROOT_DIR/backups/source/versions"
APK_DIR="$ROOT_DIR/backups/apk"
mkdir -p "$OUT_DIR" "$APK_DIR"

TARGET_ZIP="$OUT_DIR/Callify_${VERSION_TAG}_${LABEL}.zip"

# Strict No-Overwrite Guard
if [[ -e "$TARGET_ZIP" ]]; then
  echo "REFUSED: '$TARGET_ZIP' already exists. Old version backups are immutable and never overwritten." >&2
  exit 2
fi

zip -r -q "$TARGET_ZIP" . \
  -x ".git/*" \
  -x ".gradle/*" \
  -x ".kotlin/*" \
  -x "build/*" \
  -x "app/build/*" \
  -x ".build-outputs/*" \
  -x ".android-preview/*" \
  -x ".aistudio/*" \
  -x ".idea/*" \
  -x "node_modules/*" \
  -x "functions/node_modules/*" \
  -x "public/assets/*" \
  -x "backups/*" \
  -x "releases/*.apk" \
  -x "callify/*.apk" \
  -x "*.apk" \
  -x "*.zip" \
  -x "*.iml" \
  -x ".env" \
  -x "local.properties" \
  -x "debug.keystore" \
  -x "debug.keystore.base64" \
  -x "my-upload-key.jks" \
  -x "*.jks" \
  -x "*.keystore" \
  -x "*.pem" \
  -x "*.p12" \
  -x "*-debug.log"

ZIP_SIZE_BYTES="$(stat -c%s "$TARGET_ZIP")"
ZIP_SHA256="$(sha256sum "$TARGET_ZIP" | awk '{print $1}')"
FILE_COUNT="$(zipinfo -1 "$TARGET_ZIP" | wc -l | tr -d ' ')"

# Optionally export APK if assembled
APK_SOURCE=""
if [[ -f "$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk" ]]; then
  APK_SOURCE="$ROOT_DIR/app/build/outputs/apk/debug/app-debug.apk"
elif [[ -f "$ROOT_DIR/.build-outputs/app-debug.apk" ]]; then
  APK_SOURCE="$ROOT_DIR/.build-outputs/app-debug.apk"
fi

APK_BACKUP_NAME="Callify_${VERSION_TAG}_${LABEL}_debug_${DATE_UTC}.apk"
APK_BACKUP_PATH="$APK_DIR/$APK_BACKUP_NAME"
APK_SHA256="none"
if [[ -n "$APK_SOURCE" && ! -e "$APK_BACKUP_PATH" ]]; then
  cp "$APK_SOURCE" "$APK_BACKUP_PATH"
  APK_SHA256="$(sha256sum "$APK_BACKUP_PATH" | awk '{print $1}')"
fi

echo "Created immutable backup: $TARGET_ZIP"
echo "Files: $FILE_COUNT | Size: $ZIP_SIZE_BYTES bytes | SHA-256: $ZIP_SHA256"
if [[ "$APK_SHA256" != "none" ]]; then
  echo "APK exported: $APK_BACKUP_PATH | SHA-256: $APK_SHA256"
fi

# Append to CHECKSUMS.sha256 without overwriting prior entries
touch "$ROOT_DIR/backups/CHECKSUMS.sha256"
(
  cd "$ROOT_DIR/backups"
  sha256sum "source/versions/$(basename "$TARGET_ZIP")" >> CHECKSUMS.sha256
  if [[ "$APK_SHA256" != "none" ]]; then
    sha256sum "apk/$APK_BACKUP_NAME" >> CHECKSUMS.sha256
  fi
)

# Record metadata in VERSION_HISTORY.md
if [[ ! -f "$ROOT_DIR/backups/VERSION_HISTORY.md" ]]; then
  cat > "$ROOT_DIR/backups/VERSION_HISTORY.md" <<'EOF'
# Callify Version Backup History

| Version | Archive | Date (UTC) | Files | Size (Bytes) | Source SHA-256 | APK Export | Notes |
| --- | --- | --- | --- | --- | --- | --- | --- |
EOF
fi
echo "| ${VERSION_TAG} | \`source/versions/$(basename "$TARGET_ZIP")\` | ${DATE_UTC} | ${FILE_COUNT} | ${ZIP_SIZE_BYTES} | \`${ZIP_SHA256}\` | \`${APK_BACKUP_NAME}\` | ${NOTES} |" >> "$ROOT_DIR/backups/VERSION_HISTORY.md"
