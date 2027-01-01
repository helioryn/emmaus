#!/usr/bin/env bash
# Build and package the Blood desktop port for Linux (arm64) inside the
# prepared Docker container (see blood/README.md for the one-time setup).
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
CONTAINER="${EMMAUS_LINUX_CONTAINER:-emmaus-linux}"
ARCH="${EMMAUS_LINUX_ARCH:-arm64}"
cd "$ROOT/blood"

TARGET="emmaus-blood-app-linux-${ARCH}"
docker exec "$CONTAINER" sh -c "cd /repo/blood && export PATH=/opt/blood:\$PATH BLOOD_CC=/opt/wgpu-native/bin/wgpu-clang && blood build emmaus.app.main -o target/${TARGET}"

OUT="dist/linux-${ARCH}"
rm -rf "$OUT"
mkdir -p "$OUT/lib"
docker cp "$CONTAINER:/repo/blood/target/${TARGET}" "$OUT/emmaus-blood"
docker cp "$CONTAINER:/opt/wgpu-native/lib/libwgpu_native.so" "$OUT/lib/libwgpu_native.so"
chmod +x "$OUT/emmaus-blood"
cp ../Resources/bible.db "$OUT/bible.db"

cat > "$OUT/emmaus-blood.desktop" <<'DESKTOP'
[Desktop Entry]
Type=Application
Name=Emmaus Blood
Comment=Offline study Bible (Blood port)
Exec=emmaus-blood
Terminal=false
Categories=Education;Religion;
DESKTOP

cat > "$OUT/install.sh" <<'INSTALL'
#!/bin/sh
# Install Emmaus Blood for the current user (no root needed).
set -eu
HERE=$(cd "$(dirname "$0")" && pwd)
PREFIX="${PREFIX:-$HOME/.local}"
mkdir -p "$PREFIX/bin" "$PREFIX/lib" "$PREFIX/share/Emmaus-Blood" "$PREFIX/share/applications"
cp "$HERE/emmaus-blood" "$PREFIX/bin/emmaus-blood"
cp "$HERE/lib/libwgpu_native.so" "$PREFIX/lib/libwgpu_native.so"
cp "$HERE/bible.db" "$PREFIX/share/Emmaus-Blood/bible.db"
sed "s#Exec=emmaus-blood#Exec=$PREFIX/bin/emmaus-blood#" "$HERE/emmaus-blood.desktop" > "$PREFIX/share/applications/emmaus-blood.desktop"
echo "Installed. Run: EMMAUS_DB=$PREFIX/share/Emmaus-Blood/bible.db $PREFIX/bin/emmaus-blood"
echo "(On your desktop launcher, set the same EMMAUS_DB or put bible.db in ~/.local/share/Emmaus/bible.db.)"
INSTALL
chmod +x "$OUT/install.sh"

cat > "$OUT/README.txt" <<'README'
Emmaus Blood 1.3.0 — Linux ${ARCH}
=================================
Run ./emmaus-blood (it finds ./bible.db beside the binary, or set EMMAUS_DB).
Requires the usual desktop libraries: Wayland/X11, xkbcommon, XCB, FreeType,
HarfBuzz, Fontconfig and a Vulkan driver. libwgpu_native.so is bundled in lib/.
Personal data lives in ~/.local/share/Emmaus/user.db (same SQLite schema as macOS).
Install with PREFIX=$HOME/.local ./install.sh. Unsigned local preview, not store-signed.
README

tar -czf "dist/Emmaus-Blood-1.3.0-linux-${ARCH}.tar.gz" -C dist "linux-${ARCH}"
echo "built $ROOT/blood/dist/Emmaus-Blood-1.3.0-linux-${ARCH}.tar.gz ($(du -sh "dist/Emmaus-Blood-1.3.0-linux-${ARCH}.tar.gz" | cut -f1))"
