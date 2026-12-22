#!/usr/bin/env bash
# Assemble published or staged installers without rebuilding or re-signing them.
# Run from the repository root with a GitHub release JSON file and an asset directory.
set -euo pipefail
export LC_ALL=C TZ=UTC
metadata="$(realpath "${1:?Missing release JSON}")"
assets="$(realpath "${2:?Missing release asset directory}")"
version=$(sed -nE 's/^[[:space:]]*versionName = "([^"]+)".*/\1/p' app/build.gradle.kts)
[[ -n "$version" && "$(jq -r .tag_name "$metadata")" == "v$version" ]] || {
  echo "Release and application versions differ" >&2
  exit 1
}

name="OffconAI-$version-offline"
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
pack="$work/$name"
mkdir -p "$pack"/{android,desktop,licenses}
cp LICENSE "$pack/licenses/OffconAI-Apache-2.0.txt"
cp third_party/sea-glass/LICENSE "$pack/licenses/Sea-Glass-Apache-2.0.txt"
cat > "$pack/INSTALL.md" <<EOF
# OffconAI $version offline installers

Choose one package for your platform. Bring a compatible model file for offline inference.

- Android users can install the universal APK or the smaller APK matching their device architecture.
- Windows x86_64 users can run the installer or extract the portable archive and launch \`OffconAI Desktop.exe\`.
- Linux x86_64 users can install the Debian package or extract the archive and run \`OffconAI Desktop/bin/OffconAI Desktop\`. Unlock the system credential store before opening the app.

Run \`sha256sum -c SHA256SUMS\` in this directory to verify the included files.
EOF

files=(
  app-{arm64-v8a,universal,x86_64}-release.apk
  OffconAI-desktop-linux-x86_64.{deb,zip}
  OffconAI-desktop-windows-x86_64{-setup.exe,.zip}
)
cd "$assets"
for file in "${files[@]}"; do
  digest=$(jq -er --arg file "$file" '.assets[] | select(.name == $file and .state == "uploaded") | .digest' "$metadata")
  [[ "$digest" == "sha256:$(sha256sum "$file" | cut -d' ' -f1)" ]] || {
    echo "GitHub digest mismatch for $file" >&2
    exit 1
  }
  if [[ "$file" == *.apk ]]; then
    cp "$file" "$pack/android/"
  else
    cp "$file" "$pack/desktop/"
  fi
done

(
  cd "$pack"
  sha256sum INSTALL.md android/* desktop/* licenses/* > SHA256SUMS
  sha256sum -c SHA256SUMS
  # Keep the outer archive stable when the same files are downloaded again.
  chmod 644 INSTALL.md SHA256SUMS android/* desktop/* licenses/*
  touch -t 200001010000 INSTALL.md SHA256SUMS android/* desktop/* licenses/*
  cd "$work"
  zip -q -X "$name.zip" "$name"/{INSTALL.md,SHA256SUMS,android/*,desktop/*,licenses/*}
  unzip -tq "$name.zip"
)
mv "$work/$name.zip" .
sums="OffconAI-$version-SHA256SUMS.txt"
sha256sum "$name.zip" "${files[@]}" > "$sums"
sha256sum -c "$sums"
