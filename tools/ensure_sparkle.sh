#!/bin/bash
# Downloads the verified Sparkle release used to build Emmaus. Sparkle is not a
# SwiftPM dependency here because its binary artifact download hangs on some
# networks; the same official zip is fetched directly.
#
# Prints the directory that contains Sparkle.framework.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VERSION="2.10.1"
DEST="${EMMAUS_SPARKLE_CACHE:-$HOME/Library/Caches/Emmaus}/sparkle/$VERSION"
FW="$DEST/Sparkle.xcframework/macos-arm64_x86_64/Sparkle.framework"
URL="https://github.com/sparkle-project/Sparkle/releases/download/${VERSION}/Sparkle-for-Swift-Package-Manager.zip"
CHECKSUM="4c2e48a3e50ebcc2c88a58a4c7264a1a99c3c31857ce754357afb9cdb323022a"

if [ ! -d "$FW" ]; then
  mkdir -p "$DEST"
  ZIP="$DEST/Sparkle.zip"
  echo "Downloading Sparkle $VERSION" >&2
  curl -L --fail --retry 3 --max-time 180 -o "$ZIP" "$URL"
  ACTUAL=$(shasum -a 256 "$ZIP" | cut -d' ' -f1)
  if [ "$ACTUAL" != "$CHECKSUM" ]; then
    echo "Sparkle checksum mismatch" >&2
    exit 1
  fi
  unzip -q -o "$ZIP" -d "$DEST"
fi

[ -d "$FW" ] || { echo "Sparkle.framework missing" >&2; exit 1; }
dirname "$FW"
