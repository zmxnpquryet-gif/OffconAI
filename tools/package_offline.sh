#!/usr/bin/env bash
# Build the self-contained OffconAI installer pack for the current host.
#
#   ./tools/package_offline.sh
#   OFFCON_SKIP_ANDROID=1 ./tools/package_offline.sh
#   OFFCON_SKIP_DESKTOP=1 ./tools/package_offline.sh
#
# The pack contains signed release APKs, the desktop distributable, checksums,
# licenses, and install notes. No model weights are included: OffconAI's model
# downloads remain explicit user actions.
set -euo pipefail

ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$ROOT"

if ! command -v java >/dev/null 2>&1 && [ -z "${JAVA_HOME:-}" ]; then
  echo "error: install JDK 21 (or export JAVA_HOME) before packaging." >&2
  exit 1
fi

VERSION="${OFFCON_VERSION:-$(sed -nE 's/^[[:space:]]*versionName[[:space:]]*=[[:space:]]*"([^"]+)".*/\1/p' app/build.gradle.kts | head -1)}"
if [ -z "$VERSION" ]; then
  echo "error: could not read versionName from app/build.gradle.kts" >&2
  exit 1
fi

HOST_OS="$(uname -s)"
HOST_ARCH="$(uname -m)"
case "$HOST_OS" in
  Linux*) OS_LABEL="linux" ;;
  Darwin*) OS_LABEL="macos" ;;
  MINGW*|MSYS*|CYGWIN*) OS_LABEL="windows" ;;
  *) OS_LABEL="$(printf '%s' "$HOST_OS" | tr '[:upper:]' '[:lower:]')" ;;
esac
case "$HOST_ARCH" in
  x86_64|amd64) ARCH_LABEL="x86_64" ;;
  arm64|aarch64) ARCH_LABEL="arm64" ;;
  *) ARCH_LABEL="$HOST_ARCH" ;;
esac

OUT="${OFFCON_DIST_DIR:-$ROOT/dist}"
PACK_NAME="OffconAI-${VERSION}-offline-${OS_LABEL}-${ARCH_LABEL}"
PACK_DIR="$OUT/$PACK_NAME"
rm -rf "$PACK_DIR" "$OUT/${PACK_NAME}.zip"
mkdir -p "$PACK_DIR/licenses" "$PACK_DIR/android" "$PACK_DIR/desktop"

echo "==> OffconAI ${VERSION} offline pack -> ${PACK_DIR}"

# ---------------------------------------------------------------------------
# Android: signed per-ABI release APKs plus the universal fallback.
# ---------------------------------------------------------------------------
if [ "${OFFCON_SKIP_ANDROID:-0}" != "1" ]; then
  if [ -z "${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}" ] && [ ! -f local.properties ]; then
    echo "error: set ANDROID_HOME or create local.properties with sdk.dir before packaging Android." >&2
    exit 1
  fi

  SIGNING_MODE="official"
  if [ -z "${KEYSTORE_PATH:-}" ] || [ -z "${STORE_PASSWORD:-}" ] || [ -z "${KEY_PASSWORD:-}" ]; then
    if [ -f keystore.properties ]; then
      SIGNING_MODE="keystore.properties"
    else
      SIGNING_MODE="local-throwaway"
      KS_DIR="$ROOT/build/offline-signing"
      mkdir -p "$KS_DIR"
      export KEYSTORE_PATH="$KS_DIR/offline.jks"
      export STORE_PASSWORD="offline-local"
      export KEY_PASSWORD="offline-local"
      export KEY_ALIAS="upload"
      if [ ! -f "$KEYSTORE_PATH" ]; then
        keytool -genkeypair -v \
          -keystore "$KEYSTORE_PATH" \
          -storepass "$STORE_PASSWORD" \
          -alias "$KEY_ALIAS" \
          -keypass "$KEY_PASSWORD" \
          -keyalg RSA -keysize 2048 -validity 3650 \
          -dname "CN=OffconAI Local Packaging,O=OffconAI,C=US" >/dev/null 2>&1
      fi
      echo "warning: no release signing credentials found; APK is signed with a local throwaway key." >&2
    fi
  fi

  ./gradlew :app:assembleRelease -Poffcon.abiSplits=true --console=plain
  shopt -s nullglob
  apks=(app/build/outputs/apk/release/*.apk)
  if [ "${#apks[@]}" -eq 0 ]; then
    echo "error: no APKs produced by :app:assembleRelease" >&2
    exit 1
  fi
  cp "${apks[@]}" "$PACK_DIR/android/"
  echo "    Android: ${#apks[@]} APK(s), signing=${SIGNING_MODE}"
else
  echo "    Android: skipped"
fi

# ---------------------------------------------------------------------------
# Desktop: self-contained application image for this host.
# ---------------------------------------------------------------------------
if [ "${OFFCON_SKIP_DESKTOP:-0}" != "1" ]; then
  ./gradlew :desktop:createDistributable --console=plain
  DIST_DIR="desktop/build/compose/binaries/main/app/OffconAI Desktop"
  if [ ! -d "$DIST_DIR" ]; then
    echo "error: missing desktop distributable at $DIST_DIR" >&2
    exit 1
  fi

  if [ "$OS_LABEL" = "linux" ]; then
    (cd "desktop/build/compose/binaries/main/app" && \
      zip -qr "$PACK_DIR/desktop/OffconAI-desktop-linux-${ARCH_LABEL}.zip" "OffconAI Desktop")

    if command -v dpkg-deb >/dev/null 2>&1; then
      DEB_ROOT="$ROOT/build/offline-deb"
      rm -rf "$DEB_ROOT"
      mkdir -p "$DEB_ROOT/DEBIAN" \
        "$DEB_ROOT/opt/offconai-desktop" \
        "$DEB_ROOT/usr/bin" \
        "$DEB_ROOT/usr/share/applications" \
        "$DEB_ROOT/usr/share/icons/hicolor/256x256/apps"
      cp -r "$DIST_DIR"/* "$DEB_ROOT/opt/offconai-desktop/"
      ln -s "/opt/offconai-desktop/bin/OffconAI Desktop" "$DEB_ROOT/usr/bin/offcon-desktop"
      sed 's|^Exec=.*|Exec=/usr/bin/offcon-desktop|' desktop/installer/linux/offconai-desktop.desktop \
        > "$DEB_ROOT/usr/share/applications/offconai-desktop.desktop"
      install -m 0644 desktop/assets/offcon.png "$DEB_ROOT/usr/share/icons/hicolor/256x256/apps/offconai-desktop.png"
      printf '%s\n' \
        "Package: offconai-desktop" \
        "Version: ${VERSION}" \
        "Section: utils" \
        "Priority: optional" \
        "Architecture: amd64" \
        "Maintainer: OffconAI <noreply@offconai.local>" \
        "Description: OffconAI Desktop - Compose Multiplatform local-first AI workspace" \
        > "$DEB_ROOT/DEBIAN/control"
      dpkg-deb --build "$DEB_ROOT" "$PACK_DIR/desktop/OffconAI-desktop-linux-${ARCH_LABEL}.deb"
      rm -rf "$DEB_ROOT"
    else
      echo "warning: dpkg-deb not found; skipping .deb" >&2
    fi
  elif [ "$OS_LABEL" = "windows" ]; then
    (cd "desktop/build/compose/binaries/main/app" && \
      zip -qr "$PACK_DIR/desktop/OffconAI-desktop-windows-${ARCH_LABEL}.zip" "OffconAI Desktop")
    if command -v iscc >/dev/null 2>&1; then
      iscc "/DAppVer=${VERSION}" "/DRepoRoot=$ROOT" \
        "/DDistDir=$DIST_DIR" "/DOutputDir=$PACK_DIR/desktop" \
        "desktop/installer/windows/offcon-desktop.iss" || \
        echo "warning: Inno Setup failed; the portable zip is still in the pack." >&2
    else
      echo "warning: ISCC not found; the portable Windows zip is in the pack without a setup wizard." >&2
    fi
  elif [ "$OS_LABEL" = "macos" ]; then
    (cd "desktop/build/compose/binaries/main/app" && \
      zip -qr "$PACK_DIR/desktop/OffconAI-desktop-macos-${ARCH_LABEL}.zip" "OffconAI Desktop")
  else
    (cd "desktop/build/compose/binaries/main/app" && \
      zip -qr "$PACK_DIR/desktop/OffconAI-desktop-${OS_LABEL}-${ARCH_LABEL}.zip" "OffconAI Desktop")
  fi
  echo "    Desktop: $(ls -1 "$PACK_DIR/desktop" | tr '\n' ' ')"
else
  echo "    Desktop: skipped"
fi

# ---------------------------------------------------------------------------
# Install notes, licenses, and checksums.
# ---------------------------------------------------------------------------
cp LICENSE "$PACK_DIR/licenses/OffconAI-Apache-2.0.txt"
cp third_party/sea-glass/LICENSE "$PACK_DIR/licenses/Sea-Glass-Apache-2.0.txt"

cat > "$PACK_DIR/INSTALL.md" <<EOF
# OffconAI ${VERSION} — offline installer pack

This pack contains everything needed to install the app without a network
connection. Model weights are intentionally not included; download or copy a
GGUF / LiteRT-LM model on the device before starting a chat.

## Android

1. Copy the APK for the device ABI (\`arm64-v8a\` or \`x86_64\`) or the universal
   APK to the device.
2. Allow installation from the file manager, open the APK, and install.
3. The bundled llama.cpp/LiteRT runtimes, Sea Glass design system, and speech
   libraries are inside the APK. No Play Services or runtime asset download is
   required.

## Linux desktop

- \`OffconAI-desktop-linux-x86_64.deb\`: \`sudo apt install ./OffconAI-desktop-linux-x86_64.deb\`
- \`OffconAI-desktop-linux-x86_64.zip\`: extract and run \`OffconAI Desktop/bin/OffconAI Desktop\`.

## Windows desktop

- Run \`OffconAI-desktop-windows-x86_64-setup.exe\` when present, or extract the
  portable zip and run \`OffconAI Desktop/OffconAI Desktop.exe\`.

## Notes

- Build: ${VERSION}
- Host used for this pack: ${OS_LABEL} ${ARCH_LABEL}
- The local build signs APKs with a throwaway key when no release keystore is
  configured. Use official signing credentials for a public release.
- \`SHA256SUMS\` covers every file in this directory except itself.
EOF

(
  cd "$PACK_DIR"
  find . -maxdepth 3 -type f ! -name SHA256SUMS -print0 | sort -z | xargs -0 sha256sum > SHA256SUMS
)

(cd "$OUT" && zip -qr "${PACK_NAME}.zip" "$PACK_NAME")
echo "==> ${OUT}/${PACK_NAME}.zip"
