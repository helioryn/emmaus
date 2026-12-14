#!/bin/bash
# Build the Linux distributables: .deb, .rpm, AppImage and a portable tarball.
# Run on Linux with rpm/rpmbuild and FUSE (libfuse2 or libfuse2t64) available.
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
./gradlew test packageDeb packageRpm packageAppImage createDistributable \
    --no-daemon --stacktrace

DEB=$(find build/compose/binaries/main/deb -maxdepth 1 -name '*.deb' | head -1)
RPM=$(find build/compose/binaries/main/rpm -maxdepth 1 -name '*.rpm' | head -1)
APPIMAGE=$(find build/compose/binaries/main -maxdepth 3 -name '*.AppImage' -type f | head -1)
APPDIR=$(find build/compose/binaries/main/app -maxdepth 1 -mindepth 1 -type d | head -1)

echo "deb=${DEB:-<none>}"
echo "rpm=${RPM:-<none>}"
echo "appimage=${APPIMAGE:-<none>}"
echo "appdir=${APPDIR:-<none>}"
if [ -z "$APPIMAGE" ] || [ -z "$APPDIR" ]; then
    find build/compose/binaries/main -maxdepth 3 -print | head -40
fi

for artifact in "$DEB" "$RPM" "$APPIMAGE" "$APPDIR"; do
    [ -e "$artifact" ] || {
        echo "missing package output: ${artifact:-<none>}" >&2
        echo "check that rpm, dpkg-dev and libfuse2 are installed" >&2
        exit 1
    }
done

cp "$DEB" "$OUT/emmaus_${VERSION}_amd64.deb"
cp "$RPM" "$OUT/emmaus_${VERSION}_x86_64.rpm"
cp "$APPIMAGE" "$OUT/Emmaus-${VERSION}-x86_64.AppImage"
tar -czf "$OUT/emmaus_${VERSION}_amd64.tar.gz" \
    -C "$(dirname "$APPDIR")" "$(basename "$APPDIR")"

ls -lh \
    "$OUT/emmaus_${VERSION}_amd64.deb" \
    "$OUT/emmaus_${VERSION}_x86_64.rpm" \
    "$OUT/Emmaus-${VERSION}-x86_64.AppImage" \
    "$OUT/emmaus_${VERSION}_amd64.tar.gz"
