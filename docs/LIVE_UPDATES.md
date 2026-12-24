# Live updates

## Android (sideload channel)

`UpdateChecker` reads the latest GitHub release
(`api.github.com/repos/helioryn/emmaus/releases/latest`), selects the full APK
(excluding the `-core` build), and compares its semantic version with the
installed `versionName`. A check runs at most once a day after the library is
ready, and on demand from Settings → Check for updates.

When an update exists:

1. A dialog shows the version and release notes.
2. **Download & install** streams the APK to `cache/updates/`, reports progress
   and verifies the release asset's full SHA-256 digest. A release whose APK
   asset has no `sha256:` digest (or a malformed one) is refused before the
   download starts; it is never offered to the installer.
3. Before the installer opens, `UpdateInstaller.isTrustedUpdate` checks that the
   file is the same package, has a higher `versionCode`, and is signed by the same
   certificate as the installed app. On API 28+ signers come from
   `GET_SIGNING_CERTIFICATES` (`SigningInfo`); older devices use the legacy
   `GET_SIGNATURES` fallback. Empty signer sets on either side are rejected
   instead of comparing equal.
4. Android shows its own install confirmation. The user must allow installs from
   Emmaus the first time.

There is no update server and no telemetry. GitHub is the source of truth, the
same place the APK is published.

### Play installs

The GitHub updater is skipped when the installer package is `com.android.vending`
(Play). Play builds should use Play In-App Updates and Play's own signing; the
GitHub APK has a different certificate, so it would be rejected by design.

### Release signing

The Android sideload APK is signed by the release workflow with the testing
keystore. The keystore passwords reach Gradle through the environment
(`EMMAUS_KEYSTORE_PASSWORD`, `EMMAUS_KEY_ALIAS`, `EMMAUS_KEY_PASSWORD`), never
as `-P` command-line arguments. After `apksigner verify --print-certs` the
workflow requires exactly one signer certificate whose SHA-256 matches the
repository variable `EMMAUS_APK_CERT_SHA256`; an unset variable or a mismatch
fails the release before the APK is uploaded. Maintainers set that variable once
to the sideload key's certificate digest (read it from a published APK with
`apksigner verify --print-certs`). Dry runs without the keystore build an
unsigned APK and skip this check.

### Known limitations

- The APK is ~76 MB; the download is not resumable.
- GitHub's unauthenticated API allows 60 requests/hour. Daily checks stay far
  below that; manual checks use the same quota.
- The release tag is `vX.Y.Z` (older builds used `vX.Y.Z-android`) and must
  include an APK asset named with the version. Non-version tags such as
  `packs-v2` are ignored.
- `versionCode` must increase; the updater refuses equal or lower versions.
- The `REQUEST_INSTALL_PACKAGES` permission is required for the system installer.
  Play may ask for a declaration; Play builds do not use this path.
- Android may block background downloads on metered connections depending on the
  system; the check itself is tiny.

## macOS (Sparkle 2)

The app embeds Sparkle 2 and checks `https://helioryn.com/appcast.xml`
daily. Updates are EdDSA-signed; the public key is in `Info.plist`
(`SUPublicEDKey`). “Check for Updates…” is in the app menu and Settings → Updates.

- The Sparkle release zip is downloaded and checksum-verified by
  `tools/ensure_sparkle.sh`, then embedded by `build_app.sh`.
- The app is built universal (`--arch arm64 --arch x86_64`); `build_app.sh`,
  CI and the release DMG job fail unless `lipo -archs` reports both `arm64` and
  `x86_64` for Emmaus and Sparkle. Release copy must say “macOS 14+ (Apple
  Silicon and Intel)”.
- The appcast is generated with Sparkle’s `generate_appcast` from the DMG and
  published at `https://helioryn.com/appcast.xml` (the `public/appcast.xml` file
  in the website repo). The feed carries one signed item per published release.
- The private signing key lives in the login keychain (Sparkle account
  `ed25519`); an exported copy must be backed up securely and never committed.
- The DMG is ad-hoc signed today. Sparkle can deliver the update, but **new
  installs still need notarization** (P0.3) to pass Gatekeeper. Treat this as
  update plumbing ready for the Developer ID build, not a public channel yet.
- A check ran on this machine (`SULastCheckTime` was recorded); the update dialog
  and replacement were not observed because a full-screen app occupies the
  current Space.

## Testing

- Unit: `UpdateCheckerTest` covers version ordering, release parsing, full-vs-core
  asset selection, non-Android releases, missing/malformed digests, and a
  fail-closed checksum check against a local server. `UpdateInstallerTest` covers
  matching, mismatched and empty signer sets.
- Manual: install an older build, open Settings → Check for updates, confirm the
  dialog, download, and complete the Android installer. Verify that an APK with
  the wrong signature is rejected before installation.

### Publishing a Sparkle update

1. Bump `EMMAUS_VERSION` / `EMMAUS_BUILD` and build the DMG with
   `bash tools/release_macos.sh`.
2. Create a `vX.Y.Z` release and upload the DMG.
3. Generate the feed with the Sparkle tools (the private key is in the login
   keychain under the `ed25519` account; an exported key can be passed with
   `--ed-key-file`):

   ```bash
   mkdir -p /tmp/appcast && cp dist/Emmaus-X.Y.Z.dmg /tmp/appcast/
   /path/to/generate_appcast --ed-key-file /secure/sparkle.key \
     --download-url-prefix "https://github.com/helioryn/emmaus/releases/download/vX.Y.Z/" \
     /tmp/appcast
   ```

4. Copy `appcast.xml` to `public/appcast.xml` in `helioryn-web`, commit, and let
   the Cloudflare Pages deploy run. The feed URL never changes.
5. Back up the private key somewhere durable and offline. Losing it means future
   releases cannot update existing installs.

**Do not** commit the private key, and do not regenerate it casually: a new key
breaks updates for everyone on the old one.
