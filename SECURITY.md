# Security policy

## Reporting a vulnerability

**Please do not open a public issue.**

Report privately through GitHub's [private vulnerability reporting](../../security/advisories/new),
or by email to **security@helioryn.com**.

Include:

- What the issue is and where (file, screen, or endpoint)
- Steps to reproduce, or a proof of concept
- The version, platform, and build (macOS or Android)
- Whether it can expose a user's notes or reading history, or make the app run
  code or install an update it should not

You will get an acknowledgement within **3 business days** and an assessment within
**10 business days**. If the report is valid, a fix and a coordinated disclosure
date will be agreed with you, and you will be credited unless you prefer not to be.

## Scope

In scope:

- The macOS, Android, Linux and Windows applications in this repository
- Data handling: notes, highlights, bookmarks, reading history
- Translation-pack download and verification
- Update checks and installation (Android APK, macOS Sparkle)
- The import and database-generation scripts in `tools/` (for example, path
  traversal or unexpected code execution from a malicious source file)
- Anything that could silently send user data off-device

Out of scope:

- Vulnerabilities in third-party dependencies that are already public and have no
  exploit path in this app (report those upstream, but tell us)
- Issues requiring physical access to an unlocked, already-compromised device
- Denial of service by feeding the app a corrupted database you built yourself
- The lack of code signing on development builds

## How this app handles sensitive data

- **Bible text, notes, highlights, and history** are stored locally in
  `~/Library/Application Support/Emmaus/user.db` on macOS and in app-private
  storage on Android. Nothing is uploaded.
- **No credentials are stored.** The former API.Bible key integration was removed
  in 1.0.0; the app has no accounts, tokens, or API keys.
- **Export** (JSON and Markdown) is initiated by the user and written wherever they
  choose. Android cloud backup is disabled, so notes are not copied to a Google
  account.
- **Translation packs** are downloaded over HTTPS from this repository's releases.
  The manifest is validated (translation code, file name, 64-hex SHA-256) and every
  pack is hashed before it is opened. A missing checksum fails closed.
- **Android updates** must have the same package name and signing certificate as the
  installed app and a higher `versionCode`; GitHub's SHA-256 digest is required and
  verified, so an update without a digest is refused (fail closed).
- **Android release signing** passes keystore passwords to Gradle through the
  environment, not `-P` command-line arguments. Before a sideload APK is
  approved, the owner runs `tools/verify_android_apk.sh` with
  `EMMAUS_APK_CERT_SHA256` set to the expected sideload certificate digest. The
  script requires a valid APK signature and exactly one signer matching that
  digest; a missing value or mismatch fails closed.
- **macOS updates** use Sparkle 2.10.1 with EdDSA-signed archives. The app now sets
  `SURequireSignedFeed`, so an unsigned appcast item is refused. The DMG itself is
  ad-hoc signed and not notarized or store-signed, by policy; Gatekeeper trust
  for the first install comes from the website and the published SHA-256.
- There is **no telemetry, crash uploader, or analytics SDK** in the project. A pull
  request that adds one will be rejected.

### Cryptography used

No custom cryptography is implemented. The app relies on:

- **SHA-256** (`MessageDigest` / CryptoKit) for pack and download integrity.
- **Ed25519** (Sparkle) for macOS update authenticity.
- **Android APK signature verification** (the platform `PackageManager`) for update
  authenticity.
- **TLS** through the platform HTTP stacks; cleartext traffic is disabled on Android.

### Local checks

The repository uses `scripts/forge` for local verification. Run
`./scripts/forge ci --quick --no-cache` for localization and Python importer
checks, then run the Android and desktop Gradle test/build tasks on the
appropriate development machine. The macOS Swift app and XCTest suite require
macOS with Xcode. GitHub stores the repository and release assets; this project
does not run GitHub Actions.

### Known limitations

- Notes and reading history are stored in plaintext in app-private storage. They are
  not encrypted at rest; rely on the device's full-disk encryption and lock screen.
  Any change to add a passphrase or SQLCipher would be a separate feature.
- Pack trust is anchored in GitHub over HTTPS plus SHA-256. The manifest is not
  separately signed, so a compromise of the GitHub release could publish a
  malicious pack. Packs are data-only SQLite files, schema-validated and opened
  read-only; they cannot execute code, but they can supply wrong text or metadata.
- The macOS build is ad-hoc signed and never store-signed, so the first
  download is trusted only through the website and the published checksum.
  Verify the checksum before opening it.

## Supported versions

The `main` branch and the latest release are supported. There are no long-term
support branches; fixes ship forward. This policy covers the current release
line (1.3.x) and later releases.

## Safe harbour

We will not pursue legal action against researchers who follow this policy, test
only against their own installation, avoid privacy violations and data
destruction, and give us reasonable time to fix the issue before disclosure.
