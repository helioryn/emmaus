#!/bin/bash
# Build a distributable Emmaus.dmg, optionally signed and notarized.
#
#   bash tools/release_macos.sh                       # ad-hoc DMG for testing
#   EMMAUS_SIGN_IDENTITY="Developer ID Application: Name (TEAMID)" \
#   EMMAUS_NOTARY_PROFILE="emmaus-notary" \
#   bash tools/release_macos.sh                       # signed + notarized
#
# One-time setup:
#   xcrun notarytool store-credentials emmaus-notary \
#     --apple-id "you@example.com" --team-id TEAMID --password "app-specific-password"
#
# The ad-hoc build is for local testing only: Gatekeeper rejects it on any other
# Mac. Only a Developer ID signature plus notarization makes the DMG open cleanly.
set -euo pipefail
cd "$(dirname "$0")/.."

IDENTITY="${EMMAUS_SIGN_IDENTITY:-}"
PROFILE="${EMMAUS_NOTARY_PROFILE:-}"
VERSION="${EMMAUS_VERSION:-1.3.0}"

bash build_app.sh

APP="dist/Emmaus.app"
DMG="dist/Emmaus-${VERSION}.dmg"
ENTITLEMENTS="Resources/Emmaus.entitlements"

if [ -n "$IDENTITY" ]; then
  echo "Signing with: $IDENTITY"
  codesign --force --deep --options runtime --timestamp \
    --entitlements "$ENTITLEMENTS" --sign "$IDENTITY" "$APP"
  codesign --verify --deep --strict --verbose=1 "$APP"
else
  echo "No EMMAUS_SIGN_IDENTITY set: the app keeps its ad-hoc signature."
  echo "That is fine locally, but Gatekeeper will reject it on another Mac."
fi

echo "Packaging $DMG"
STAGE="$(mktemp -d)"
trap 'rm -rf "$STAGE"' EXIT
cp -R "$APP" "$STAGE/"
ln -s /Applications "$STAGE/Applications"
rm -f "$DMG"
hdiutil create -volname "Emmaus" -srcfolder "$STAGE" -ov -format UDZO "$DMG" >/dev/null
hdiutil verify "$DMG" >/dev/null
echo "DMG written: $DMG"

if [ -n "$IDENTITY" ]; then
  codesign --force --timestamp --sign "$IDENTITY" "$DMG"
fi

if [ -n "$PROFILE" ]; then
  echo "Submitting for notarization with profile: $PROFILE"
  xcrun notarytool submit "$DMG" --keychain-profile "$PROFILE" --wait
  xcrun stapler staple "$DMG"
  spctl -a -t open --context context:primary-signature -v "$DMG"
  echo "Notarized and stapled: $DMG"
else
  echo "No EMMAUS_NOTARY_PROFILE set: skipping notarization."
fi

ls -lh "$DMG"
