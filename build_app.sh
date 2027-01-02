#!/bin/bash
# Build Emmaus.app.
#
#   bash build_app.sh            # full build, bundles Resources/bible.db
#   bash build_app.sh --no-db    # build without the library (CI, UI work);
#                                # written to dist/Emmaus-nodb.app so it cannot
#                                # shadow a runnable copy in dist/ or the Dock
#   EMMAUS_SDK=/path/to/SDK.sdk bash build_app.sh   # force an SDK
set -euo pipefail
cd "$(dirname "$0")"

NO_DB=0
for arg in "$@"; do
  case "$arg" in
    --no-db) NO_DB=1 ;;
    *) echo "unknown option: $arg" >&2; exit 2 ;;
  esac
done

# Pick an SDK that can actually expand SwiftUI's macros. On a CLT-only machine
# the newest installed SDK can ship a SwiftUI whose macros the installed
# toolchain cannot load ("plugin for module 'SwiftUIMacros' not found"), so probe
# each candidate with a tiny typecheck instead of guessing.
usable_sdk() {
  local sdk="$1" dir probe
  dir="$(mktemp -d)"
  probe="$dir/probe.swift"
  printf 'import SwiftUI\nstruct P: View { @State var x = 0\n var body: some View { Text("\\(x)") } }\n' > "$probe"
  if swiftc -typecheck -sdk "$sdk" "$probe" >/dev/null 2>&1; then rm -rf "$dir"; return 0; fi
  rm -rf "$dir"
  return 1
}

SDK="${EMMAUS_SDK:-}"
if [ -n "$SDK" ]; then
  [ -d "$SDK" ] || { echo "EMMAUS_SDK not found: $SDK" >&2; exit 1; }
  echo "Using SDK (forced): $SDK"
else
  candidates=()
  if [ "$(xcode-select -p)" = "/Library/Developer/CommandLineTools" ]; then
    while IFS= read -r s; do candidates+=("$s"); done < <(
      ls -d /Library/Developer/CommandLineTools/SDKs/MacOSX*.sdk 2>/dev/null \
        | grep -v '/MacOSX\.sdk$' | sort -Vr
    )
  fi
  candidates+=("$(xcrun --sdk macosx --show-sdk-path)")

  for s in "${candidates[@]}"; do
    if usable_sdk "$s"; then SDK="$s"; break; fi
    echo "Skipping SDK (SwiftUI macros unavailable): $s"
  done
  [ -n "${SDK:-}" ] || { echo "No usable macOS SDK found. Set EMMAUS_SDK." >&2; exit 1; }
  echo "Using SDK: $SDK"
fi
SPARKLE_DIR="$(bash tools/ensure_sparkle.sh)"
# Universal build (Apple Silicon + Intel): a single-slice arm64 app fails on
# Intel Macs with "You can't open the application 'Emmaus' because it's not
# supported on this system." SwiftPM writes multi-arch products under
# .build/apple/Products/Release instead of .build/release.
SDKROOT="$SDK" swift build -c release --arch arm64 --arch x86_64 \
  -Xswiftc -F -Xswiftc "$SPARKLE_DIR" \
  -Xlinker -F -Xlinker "$SPARKLE_DIR" \
  -Xlinker -framework -Xlinker Sparkle \
  -Xlinker -rpath -Xlinker "@executable_path/../Frameworks"
BIN=".build/apple/Products/Release/Emmaus"
[ -x "$BIN" ] || BIN=".build/release/Emmaus"
[ -x "$BIN" ] || { echo "missing build product: Emmaus" >&2; exit 1; }

# Fail the build if either slice is absent: the DMG must run on both Apple
# Silicon and Intel Macs.
require_universal() {
  local bin="$1" label="$2" archs
  [ -e "$bin" ] || { echo "missing binary: $label ($bin)" >&2; exit 1; }
  archs="$(lipo -archs "$bin")"
  case " $archs " in *" arm64 "*) ;; *)
    echo "error: $label is not universal — missing arm64 slice (lipo -archs: $archs)" >&2; exit 1 ;;
  esac
  case " $archs " in *" x86_64 "*) ;; *)
    echo "error: $label is not universal — missing x86_64 slice (lipo -archs: $archs)" >&2; exit 1 ;;
  esac
  echo "$label archs: $archs"
}

APP="dist/Emmaus.app"
BUNDLE_ID="com.btaylor.emmaus"
DISPLAY_NAME="Emmaus"
APP_VERSION="${EMMAUS_VERSION:-1.3.1}"
APP_BUILD="${EMMAUS_BUILD:-15}"
if [ "$NO_DB" = "1" ]; then
  # A build without the library cannot start. Keep it out of the path people
  # launch, and give it its own identifier so LaunchServices never picks it
  # when the Dock asks for the real app.
  APP="dist/Emmaus-nodb.app"
  BUNDLE_ID="com.btaylor.emmaus.nodb"
  DISPLAY_NAME="Emmaus (no library)"
fi
mkdir -p "$APP/Contents/MacOS" "$APP/Contents/Resources"
rm -f "$APP/Contents/Resources/bible.db"
cp "$BIN" "$APP/Contents/MacOS/Emmaus"
require_universal "$BIN" "Emmaus"
mkdir -p "$APP/Contents/Frameworks"
rm -rf "$APP/Contents/Frameworks/Sparkle.framework"
cp -R "$SPARKLE_DIR/Sparkle.framework" "$APP/Contents/Frameworks/Sparkle.framework"
SPARKLE_BIN="$APP/Contents/Frameworks/Sparkle.framework/Sparkle"
[ -e "$SPARKLE_BIN" ] || SPARKLE_BIN="$APP/Contents/Frameworks/Sparkle.framework/Versions/Current/Sparkle"
if [ -e "$SPARKLE_BIN" ]; then
  SPARKLE_SOURCE_BIN="$SPARKLE_DIR/Sparkle.framework/Sparkle"
  [ -e "$SPARKLE_SOURCE_BIN" ] || SPARKLE_SOURCE_BIN="$SPARKLE_DIR/Sparkle.framework/Versions/Current/Sparkle"
  require_universal "$SPARKLE_SOURCE_BIN" "Sparkle"
fi
if [ "$NO_DB" = "1" ]; then
  echo "Skipping bible.db (--no-db). This build is for inspection only."
else
  DB_SOURCE="${EMMAUS_DB_SOURCE:-Resources/bible.db}"
  [ -f "$DB_SOURCE" ] || { echo "missing database: $DB_SOURCE" >&2; exit 1; }
  cp "$DB_SOURCE" "$APP/Contents/Resources/bible.db"
  echo "Library: $DB_SOURCE"
fi

if [ -f Resources/AppIcon.icns ]; then cp Resources/AppIcon.icns "$APP/Contents/Resources/AppIcon.icns"; fi
[ -f Resources/journey-scene-v2.webp ] || { echo "missing Resources/journey-scene-v2.webp" >&2; exit 1; }
cp Resources/journey-scene-v2.webp "$APP/Contents/Resources/journey-scene-v2.webp"
[ -f "$APP/Contents/Resources/journey-scene-v2.webp" ] || { echo "journey-scene-v2.webp was not bundled" >&2; exit 1; }

cat > "$APP/Contents/Info.plist" <<PLIST
<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE plist PUBLIC "-//Apple//DTD PLIST 1.0//EN" "http://www.apple.com/DTDs/PropertyList-1.0.dtd">
<plist version="1.0">
<dict>
  <key>CFBundleName</key><string>${DISPLAY_NAME}</string>
  <key>CFBundleDisplayName</key><string>${DISPLAY_NAME}</string>
  <key>CFBundleIdentifier</key><string>${BUNDLE_ID}</string>
  <key>CFBundleExecutable</key><string>Emmaus</string>
  <key>CFBundlePackageType</key><string>APPL</string>
  <key>CFBundleShortVersionString</key><string>${APP_VERSION}</string>
  <key>CFBundleVersion</key><string>${APP_BUILD}</string>
  <key>CFBundleInfoDictionaryVersion</key><string>6.0</string>
  <key>CFBundleIconFile</key><string>AppIcon</string>
  <key>LSMinimumSystemVersion</key><string>14.0</string>
  <key>LSApplicationCategoryType</key><string>public.app-category.reference</string>
  <key>NSHighResolutionCapable</key><true/>
  <key>NSPrincipalClass</key><string>NSApplication</string>
  <key>NSSupportsAutomaticGraphicsSwitching</key><true/>
  <key>SUFeedURL</key><string>https://helioryn.com/appcast.xml</string>
  <key>SURequireSignedFeed</key><true/>
  <key>SUVerifyUpdateBeforeExtraction</key><true/>
  <key>NSHumanReadableCopyright</key><string>Copyright © 2026 Helioryn. All rights reserved.</string>
  <key>SUPublicEDKey</key><string>FlvZfJ0qNItraJW1s7iAqOjSx9f2BXtSl0gmzDsnt7s=</string>
  <key>SUEnableAutomaticChecks</key><false/>
  <key>SUAllowsAutomaticUpdates</key><true/>
  <key>SUScheduledCheckInterval</key><integer>86400</integer>
</dict>
</plist>
PLIST

codesign --force --deep --sign - "$APP" >/dev/null 2>&1 || true
echo "Built $APP"
