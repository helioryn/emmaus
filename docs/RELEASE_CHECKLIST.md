# Emmaus — release checklist

Consolidated gates for all three builds. Platform-specific detail lives in
[`RELEASE-macOS.md`](RELEASE-macOS.md) and [`play/release-checklist.md`](play/release-checklist.md).

**Current builds:** macOS 1.0.6 build 7 · Android 1.0.6 versionCode 7 · Linux
1.0.6 preview. **Released as a beta** (ad-hoc DMG, signed sideload APK, Linux
`.deb`/`.rpm`/AppImage/tarball). Notarization is deferred by choice; Play closed
testing is still open.

---

## CI release (optional)

`.github/workflows/release.yml` builds and publishes from a tag:

```bash
# rehearse: builds and keeps the assets as artifacts, publishes nothing
gh workflow run release.yml -f tag=v1.0.6

# release: publish through the tag
git tag v1.0.6 && git push origin v1.0.6
```

- Preflight refuses a tag whose version does not match all four version files, or
  whose `versionCode` did not move forward.
- `bible.db` is downloaded from the previous release (`db_tag` overrides it). If
  the release changes translations, rebuild and upload `bible.db` first.
- Needs the `EMMAUS_TESTING_KEYSTORE_BASE64`, `EMMAUS_KEYSTORE_PASSWORD`,
  `EMMAUS_KEY_ALIAS` and `EMMAUS_KEY_PASSWORD` secrets for the signed APK.
- The DMG is ad-hoc signed; notarization stays local (see `RELEASE-macOS.md`).
- After publishing it calls `notify-website.yml`, which needs
  `WEBSITE_DISPATCH_TOKEN` (fine-grained PAT for `helioryn/helioryn-web`,
  Contents: read and write).

The manual checks below still apply to the release you are about to call
production; CI builds the binaries, it does not verify them by hand.

---

## macOS

### One-time

> **Notarization is deferred by choice (11 December 2026).** Releases ship
> ad-hoc signed. Skip the three items below until a Developer ID is wanted; do
> not block a release on them.

- [ ] Apple Developer Program active ($99/year).
- [ ] Developer ID Application certificate in the login keychain
      (`security find-identity -v -p codesigning`).
- [ ] Notary profile (`xcrun notarytool store-credentials emmaus-notary …`).
- [ ] Decide Intel support. The current binary is arm64-only; build universal if
      macOS 14 Intel Macs are in scope.
- [ ] Trademark check for the app name.

### Every release

- [ ] Bump `EMMAUS_VERSION` and `EMMAUS_BUILD` (or edit the defaults in
      `build_app.sh`).
- [ ] `bash tools/smoke.sh` passes.
- [ ] `swift build` has no new warnings.
- [ ] Build and verify the library: app opens at the expected chapter, search works,
      original languages render, notes save.
- [ ] Clean install: onboarding appears, can be completed or skipped, settings applied,
      no crash on the second launch.
- [ ] Check the About card version matches the bundle.
- [ ] `EMMAUS_SIGN_IDENTITY=… EMMAUS_NOTARY_PROFILE=… bash tools/release_macos.sh`
      produces a signed, notarized, stapled DMG.
- [ ] `spctl -a -t open --context context:primary-signature -v dist/Emmaus-X.dmg`
      accepts.
- [ ] Install from the DMG on a different Mac with quarantine; confirm Gatekeeper
      opens it.
- [ ] Record SHA-256 of the DMG.
- [ ] Publish release notes and the DMG (if distributing).

### Not claimed until verified

- Notarization, Gatekeeper acceptance, Intel compatibility, auto-update.

---

## Android

### One-time

- [ ] Google Play Console account ($25 one-time).
- [ ] Upload key present (`bash tools/make-upload-key.sh`); back up the keystore and
      password. Enroll in Play App Signing.
- [ ] Play listing: name, short/full description (`docs/play/listing.md`), category,
      contact.
- [ ] Graphics: 512×512 icon, 1024×500 feature graphic, phone screenshots
      (`docs/play/`).
- [ ] Privacy policy URL: https://helioryn.com/privacy
- [ ] Data safety answers (`docs/play/data-safety.md`); content rating; ads
      declaration (none).
- [ ] Target audience and app access declarations.
- [ ] Trademark check for the app name.

### Every release

- [ ] Bump `versionCode`/`versionName` in `android/app/build.gradle.kts`.
- [ ] `./gradlew :app:testDebugUnitTest`.
- [ ] `./gradlew :app:connectedDebugAndroidTest` (device/emulator; currently 7 tests).
- [ ] `./gradlew :app:lintDebug` — 0 errors.
- [ ] `./gradlew :app:assembleRelease` for the sideload APK (testing key).
- [ ] `./gradlew :app:bundleRelease -PplayUpload` for the Play AAB (upload key).
- [ ] Verify signer: AAB `CN=Emmaus Upload`; APK `CN=Emmaus Testing`.
- [ ] Clean install on the minimum API (26) and a current device:
  - onboarding completes/skips, theme and text size apply;
  - notification permission flow works, test notification appears;
  - core build: packs download, install, open, search, remove;
  - full build: all translations available, Packs shows Bundled;
  - notes/highlights/bookmarks survive restart;
  - tablet two-pane at ≥840 dp.
- [ ] Update install over the previous version keeps data.
- [ ] Record SHA-256 of both APKs.
- [ ] Upload to GitHub Releases and/or Play.

### Play gates

- [ ] Internal testing track: install from Play, not sideload.
- [ ] Closed testing: **12 testers opted in for 14 continuous days** (personal
      accounts created after 13 Nov 2023) before production access.
- [ ] Android vitals watched during the test (crashes/ANRs).
- [ ] Production rollout: staged percentage, rollback plan.

### Not claimed until verified

- Play production availability, device matrix beyond the emulator/one phone,
  TalkBack pass.

---

## Linux (preview)

- [ ] `cd desktop && ./gradlew test packageDeb` passes; CI attaches the `.deb`
      to the release as `emmaus_X.Y.Z_amd64.deb`.
- [ ] On a Linux desktop, open it with `--db=/path/bible.db` (or place the
      library beside the app): reader, study panel, search, dictionary, topics.
- [ ] `bible.db` is attached to the release; the `.deb` does not bundle it.
- Not claimed yet: plans, sermons, notes, packs, TTS, AppImage, automatic
  library bundling.

---

## Website (helioryn.com)

Full runbook: [`WEBSITE-RELEASE.md`](WEBSITE-RELEASE.md). A release is not done
until:

- [ ] Release workflow green; DMG, APK, `.deb`, `bible.db` and checksums attached.
- [ ] Site PR merged (`release/emmaus-X.Y.Z`); `lib/emmaus.ts` and the download
      cards show `X.Y.Z`.
- [ ] Changelog entry `content/changelog/emmaus-X.Y.Z.mdx` and the production
      mark in `lib/releases.json` (`../Project-Harpoon-Website`).
- [ ] Per-platform summaries, installed size and any headline copy reviewed on
      `/emmaus`.
- [ ] `bash tools/publish_appcast.sh X.Y.Z` run **after** the site merge; the
      live feed carries `X.Y.Z`.
- [ ] `npm run check:emmaus` green in the site repo.

## Cross-platform checks

- [ ] Version numbers and release notes agree across platforms.
- [ ] The website download links point at the current artifacts.
- [ ] Privacy policy and data licenses are still accurate; new sources are recorded in
      `DATA-LICENSES.md` in the same change.
- [ ] No API key, keystore, `.env`, or personal data in the repository or artifacts.
- [ ] `git status` clean; CI green on the release commit.
- [ ] Translation pack manifest and hashes still match the hosted files.

## Known limits to disclose

- macOS: source/DMG only until notarized; arm64-only today.
- Android: Play closed testing pending; GitHub APK is the current channel.
- Notes are local-only; no sync. Export as JSON/Markdown.
- First launch unpacks the library (~227 MB) and needs free space; extra translations are one-click packs.
- No analytics or crash reporting by design; bugs need user-provided details.
