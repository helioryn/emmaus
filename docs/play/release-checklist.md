# Play release checklist

The code side is done; what remains is Play Console work that needs the account.

## 1. Build the upload

Create the upload key once (both files are gitignored; back them up):

```bash
bash tools/make-upload-key.sh
# android/emmaus-upload.jks + android/keystore.properties
```

Then build the Play bundle with the upload key:

```bash
cd android
./gradlew :app:bundleRelease -PplayUpload
# android/app/build/outputs/bundle/release/app-release.aab
```

Enroll in **Play App Signing**. The upload key only proves the bundle came from
you; Google holds the app-signing key. The sideload APK keeps the older testing
key so people can still update the GitHub build.

Version comes from `android/app/build.gradle.kts` (`versionCode` must increase on
every upload; it is currently 3 / 1.1.0).

## 2. Create the app

Console → Create app:

- Name: `Emmaus — Offline Study Bible`
- Default language: English (United States)
- App or game: App, Free
- Declarations: no ads, no in-app purchases

Then fill:

- **Store listing** — copy from `docs/play/listing.md`. Ready-made assets:
  `docs/play/icon-512.png`, `docs/play/feature-1024x500.png`, and four
  1080×1920 captures in `docs/play/screenshots/`.
- **App content** — privacy policy URL **https://helioryn.github.io/emmaus/privacy/**, data safety from
  `docs/play/data-safety.md`, content rating questionnaire, target audience, ads
  declaration.
- **Release → Production → Countries** can stay untouched until closed testing
  passes.

## 3. Closed testing (the calendar gate)

Personal developer accounts created after 13 Nov 2023 must run a closed test with
**at least 12 testers opted in for 14 continuous days** before production access.

- Create a closed track, upload the AAB, add testers by email list or Google Group.
- Testers install from the Play link, not from an APK. Ask them to keep it
  installed for the full two weeks.
- Start this before the feature work is finished; the 14 days run in parallel.

## 4. Production

After the closed test requirement is met:

- Promote the tested build (or upload a new one with a higher `versionCode`).
- Roll out to a small percentage first; watch Android vitals for crashes/ANRs.
- Keep the APK on GitHub Releases for people without Play.

## Known limits to disclose honestly

- The first launch unpacks ~227 MB and needs about 350 MB free.
- The other translations are downloaded as packs from the project's releases.
- iOS is not available; macOS builds from source.
