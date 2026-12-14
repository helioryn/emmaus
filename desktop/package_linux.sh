#!/bin/bash
# Build the Linux distributables: .deb, .rpm, a real AppImage and a portable
# tarball. Run on Linux; the AppImage tool is downloaded and checksum-verified.
#
#   bash package_linux.sh            # version from build.gradle.kts
#   bash package_linux.sh 1.0.6      # explicit version
#   EMMAUS_DIST=/tmp/out bash package_linux.sh
set -euo pipefail
cd "$(dirname "$0")"

VERSION="${1:-$(grep -m1 '^version = ' build.gradle.kts | sed -E 's/.*"([^"]+)".*/\1/')}"
OUT="${EMMAUS_DIST:-../dist}"
mkdir -p "$OUT"

echo "Building Linux packages for $VERSION..."
./gradlew test packageDeb packageRpm createDistributable \
    --no-daemon --stacktrace

DEB=$(find build/compose/binaries/main/deb -maxdepth 1 -name '*.deb' | head -1)
RPM=$(find build/compose/binaries/main/rpm -maxdepth 1 -name '*.rpm' | head -1)
APPDIR=$(find build/compose/binaries/main/app -maxdepth 1 -mindepth 1 -type d | head -1)

for artifact in "$DEB" "$RPM" "$APPDIR"; do
    [ -e "$artifact" ] || {
        echo "missing package output: ${artifact:-<none>}" >&2
        echo "check that rpm and dpkg-dev are installed" >&2
        exit 1
    }
done

cp "$DEB" "$OUT/emmaus_${VERSION}_amd64.deb"
cp "$RPM" "$OUT/emmaus_${VERSION}_x86_64.rpm"
tar -czf "$OUT/emmaus_${VERSION}_amd64.tar.gz" \
    -C "$(dirname "$APPDIR")" "$(basename "$APPDIR")"

# Compose's "AppImage" target is jpackage's app-image directory, not an
# AppImage file. Build the real one from that directory with appimagetool.
APPIMAGETOOL_VERSION="1.9.1"
APPIMAGETOOL_SHA256="ed4ce84f0d9caff66f50bcca6ff6f35aae54ce8135408b3fa33abfc3cb384eb0"
TOOL_DIR="${EMMAUS_APPIMAGETOOL_DIR:-$HOME/.cache/emmaus/appimagetool/$APPIMAGETOOL_VERSION}"
TOOL="$TOOL_DIR/appimagetool-x86_64.AppImage"
if [ ! -x "$TOOL" ]; then
    mkdir -p "$TOOL_DIR"
    echo "Downloading appimagetool $APPIMAGETOOL_VERSION..."
    curl -L --fail --retry 3 --max-time 300 -o "$TOOL" \
        "https://github.com/AppImage/appimagetool/releases/download/$APPIMAGETOOL_VERSION/appimagetool-x86_64.AppImage"
    ACTUAL=$(sha256sum "$TOOL" | cut -d' ' -f1)
    if [ "$ACTUAL" != "$APPIMAGETOOL_SHA256" ]; then
        echo "appimagetool checksum mismatch: $ACTUAL" >&2
        exit 1
    fi
    chmod +x "$TOOL"
fi

ICON="../docs/play/icon-512.png"
[ -f "$ICON" ] || { echo "missing AppImage icon: $ICON" >&2; exit 1; }

APP_ROOT="$(mktemp -d)"
trap 'rm -rf "$APP_ROOT"' EXIT
cp -a "$APPDIR"/. "$APP_ROOT"/
cat > "$APP_ROOT/AppRun" <<'EOF'
#!/bin/sh
HERE="$(dirname "$(readlink -f "$0")")"
exec "$HERE/bin/Emmaus" "$@"
EOF
chmod +x "$APP_ROOT/AppRun"
cat > "$APP_ROOT/Emmaus.desktop" <<'EOF'
[Desktop Entry]
Type=Application
Name=Emmaus
Comment=A free, offline study Bible
Exec=Emmaus
Icon=emmaus
Categories=Education;Literature;
Terminal=false
EOF
cp "$ICON" "$APP_ROOT/emmaus.png"
APPIMAGE_EXTRACT_AND_RUN=1 ARCH=x86_64 \
    "$TOOL" "$APP_ROOT" "$OUT/Emmaus-${VERSION}-x86_64.AppImage"

ls -lh \
    "$OUT/emmaus_${VERSION}_amd64.deb" \
    "$OUT/emmaus_${VERSION}_x86_64.rpm" \
    "$OUT/Emmaus-${VERSION}-x86_64.AppImage" \
    "$OUT/emmaus_${VERSION}_amd64.tar.gz"
