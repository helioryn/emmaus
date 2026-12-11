# Releasing Emmaus for macOS

Two signatures matter, and they are different:

- **Ad-hoc** (`codesign --sign -`) is what `build_app.sh` produces. It runs on the
  machine that built it. Any other Mac shows “Emmaus cannot be opened because the
  developer cannot be verified.”
- **Developer ID + notarization** is what a download needs. The app still is not
  in the Mac App Store; this is the outside-the-store route.

> **Status (11 December 2026):** notarization is deferred by choice. Releases
> ship ad-hoc signed. Sparkle updates work; a new install still needs
> right-click → Open. Do not block a release on a Developer ID.

## One-time setup

Requires an [Apple Developer Program](https://developer.apple.com/programs/)
membership ($99/year) and a **Developer ID Application** certificate in your
login keychain.

```bash
security find-identity -v -p codesigning
# should list: "Developer ID Application: Your Name (TEAMID)"

xcrun notarytool store-credentials emmaus-notary \
  --apple-id "you@example.com" \
  --team-id TEAMID \
  --password "app-specific-password"
```

The app-specific password comes from appleid.apple.com → Sign-In and Security.

## Build a DMG

```bash
# Local test build (ad-hoc, not distributable)
bash tools/release_macos.sh

# Signed, notarized, stapled
EMMAUS_SIGN_IDENTITY="Developer ID Application: Your Name (TEAMID)" \
EMMAUS_NOTARY_PROFILE=emmaus-notary \
bash tools/release_macos.sh
```

Output: `dist/Emmaus-1.1.0.dmg`.

What the script does:

1. `build_app.sh` compiles and assembles `dist/Emmaus.app` with the library.
2. Re-signs the app with the hardened runtime and `Resources/Emmaus.entitlements`.
3. Creates a compressed DMG with an `/Applications` shortcut.
4. Signs the DMG, submits it to `notarytool`, waits, staples the ticket and
   verifies with `spctl`.

## Verify like a user

```bash
spctl -a -t open --context context:primary-signature -v dist/Emmaus-1.1.0.dmg
# accepted

# On a different Mac, with quarantine applied:
xattr -w com.apple.quarantine "0081;00000000;Safari;" dist/Emmaus-1.1.0.dmg
open dist/Emmaus-1.1.0.dmg
```

If Gatekeeper still complains, notarization did not finish: check
`xcrun notarytool log <submission-id> --keychain-profile emmaus-notary`.

## Notes

- Version and build number come from `EMMAUS_VERSION` / `EMMAUS_BUILD`, defaulting
  to 1.1.0 / 2. Bump both for a release.
- The app is not sandboxed. It reads only its bundled database and the user’s
  Application Support folder; it stores no credentials.
- The DMG includes the ~227 MB core database (KJV, BSB, HEB, GRK plus the study
  library). The other translations are one-click packs from GitHub releases.
