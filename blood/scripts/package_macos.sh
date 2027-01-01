#!/usr/bin/env bash
# Build the Blood desktop port for macOS (universal arm64 + x86_64) and wrap
# it in a normal Emmaus-Blood.app bundle with the core library inside.
set -euo pipefail
ROOT="$(cd "$(dirname "$0")/../.." && pwd)"
cd "$ROOT/blood"
export PATH="$HOME/.blood/bin:$PATH"

blood build emmaus.app.main -o target/emmaus-blood-app-arm64
if [ "${SKIP_X64:-0}" != "1" ]; then
  blood build emmaus.app.main -o target/emmaus-blood-app-x64 --target x86_64-apple-darwin
  lipo -create target/emmaus-blood-app-arm64 target/emmaus-blood-app-x64 -output target/emmaus-blood-app
else
  cp target/emmaus-blood-app-arm64 target/emmaus-blood-app
fi

APP="dist/Emmaus-Blood.app"
rm -rf "$APP"
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources"
cp target/emmaus-blood-app "$APP/Contents/MacOS/Emmaus"
chmod +x "$APP/Contents/MacOS/Emmaus"
cp ../Resources/AppIcon.icns "$APP/Contents/Resources/AppIcon.icns"
cp ../Resources/bible.db "$APP/Contents/Resources/bible.db"

cat > "$APP/Contents/Info.plist" <<'PLIST'
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>CFBundleDevelopmentRegion</key><string>en</string>
  <key>CFBundleDisplayName</key><string>Emmaus Blood</string>
  <key>CFBundleExecutable</key><string>Emmaus</string>
  <key>CFBundleIconFile</key><string>AppIcon</string>
  <key>CFBundleIdentifier</key><string>com.helioryn.emmaus.blood</string>
  <key>CFBundleInfoDictionaryVersion</key><string>6.0</string>
  <key>CFBundleName</key><string>Emmaus</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleShortVersionString</key><string>1.3.0</string>
  <key>CFBundleVersion</key><string>130</string>
  <key>LSMinimumSystemVersion</key><string>14.0</string>
  <key>NSHighResolutionCapable</key><true/>
  <key>NSPrincipalClass</key><string>NSApplication</string>
</dict>
</plist>
PLIST

echo "built $ROOT/blood/$APP ($(du -sh "$APP" | cut -f1))"
