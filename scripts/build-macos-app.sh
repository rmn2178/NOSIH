#!/usr/bin/env bash
set -euo pipefail

# Build a standalone native macOS Nosih.app bundle and archive it as a .zip file.
#
# Usage:
#   ./scripts/build-macos-app.sh [--binary PATH] [--output-dir DIR] [--zip-name NAME] [--version VER]

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "${SCRIPT_DIR}/.." && pwd)"

BINARY_PATH="${REPO_ROOT}/target/release/nosih"
OUTPUT_DIR="${REPO_ROOT}/dist"
ARCH="$(uname -m)"
if [[ "${ARCH}" == "arm64" || "${ARCH}" == "aarch64" ]]; then
  DEFAULT_ZIP="Nosih-macos-arm64.app.zip"
else
  DEFAULT_ZIP="Nosih-macos-x86_64.app.zip"
fi
ZIP_NAME="${DEFAULT_ZIP}"
APP_VERSION="0.1.0"

while [[ $# -gt 0 ]]; do
  case "$1" in
    --binary)
      BINARY_PATH="$2"
      shift 2
      ;;
    --output-dir)
      OUTPUT_DIR="$2"
      shift 2
      ;;
    --zip-name)
      ZIP_NAME="$2"
      shift 2
      ;;
    --version)
      APP_VERSION="$2"
      shift 2
      ;;
    -h|--help)
      echo "Usage: $0 [--binary PATH] [--output-dir DIR] [--zip-name NAME] [--version VER]"
      exit 0
      ;;
    *)
      echo "Unknown option: $1" >&2
      exit 1
      ;;
  esac
done

if [[ ! -f "${BINARY_PATH}" ]]; then
  echo "Error: compiled binary not found at '${BINARY_PATH}'." >&2
  echo "Build it first with: cargo build --release --bin nosih" >&2
  exit 1
fi

mkdir -p "${OUTPUT_DIR}"
OUTPUT_DIR="$(cd "${OUTPUT_DIR}" && pwd)"
STAGE_DIR="$(mktemp -d)"
trap 'rm -rf "${STAGE_DIR}"' EXIT

APP_DIR="${STAGE_DIR}/Nosih.app"
CONTENTS_DIR="${APP_DIR}/Contents"
MACOS_DIR="${CONTENTS_DIR}/MacOS"
RESOURCES_DIR="${CONTENTS_DIR}/Resources"

mkdir -p "${MACOS_DIR}" "${RESOURCES_DIR}"

# Install the compiled native Rust desktop binary directly as Contents/MacOS/nosih
# so double-clicking Nosih.app launches the native WKWebView window with no Terminal or browser tab.
cp "${BINARY_PATH}" "${MACOS_DIR}/nosih"
chmod +x "${MACOS_DIR}/nosih"

# Create macOS Info.plist with NSAllowsLocalNetworking enabled for the internal loopback WebView runtime.
cat > "${CONTENTS_DIR}/Info.plist" << EOF
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>CFBundleName</key>
  <string>Nosih</string>
  <key>CFBundleDisplayName</key>
  <string>Nosih</string>
  <key>CFBundleIdentifier</key>
  <string>io.nosih.desktop</string>
  <key>CFBundleVersion</key>
  <string>${APP_VERSION}</string>
  <key>CFBundleShortVersionString</key>
  <string>${APP_VERSION}</string>
  <key>CFBundleExecutable</key>
  <string>nosih</string>
  <key>CFBundlePackageType</key>
  <string>APPL</string>
  <key>LSMinimumSystemVersion</key>
  <string>12.0</string>
  <key>NSHighResolutionCapable</key>
  <true/>
  <key>NSAppTransportSecurity</key>
  <dict>
    <key>NSAllowsLocalNetworking</key>
    <true/>
  </dict>
</dict>
</plist>
EOF

# Copy the .app bundle into OUTPUT_DIR for DMG packaging or local use.
rm -rf "${OUTPUT_DIR}/Nosih.app"
cp -R "${APP_DIR}" "${OUTPUT_DIR}/Nosih.app"

ZIP_PATH="${OUTPUT_DIR}/${ZIP_NAME}"
rm -f "${ZIP_PATH}"

if command -v ditto >/dev/null 2>&1; then
  ditto -c -k --sequesterRsrc --keepParent "${APP_DIR}" "${ZIP_PATH}"
else
  (cd "${STAGE_DIR}" && zip -rqy "${ZIP_PATH}" Nosih.app)
fi

echo "Created native macOS bundle: ${OUTPUT_DIR}/Nosih.app"
echo "Created native macOS archive: ${ZIP_PATH}"
