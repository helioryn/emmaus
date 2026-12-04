# Promotion kit

Everything a post needs, and an honest note on where an account is required.
Do not auto-post the same text everywhere; each community has its own rules and
self-promotion is usually tolerated only when it is disclosed and useful.

## Canonical links

- Website / screenshots: **https://helioryn.github.io/emmaus/**
- Source: https://github.com/helioryn/emmaus
- Latest download: https://github.com/helioryn/emmaus/releases/latest
- Full APK (141 MB): https://github.com/helioryn/emmaus/releases/download/v1.3.3-android/Emmaus-1.3.3.apk
- Core APK (63 MB): https://github.com/helioryn/emmaus/releases/download/v1.3.3-android/Emmaus-1.3.3-core.apk
- Packs: https://github.com/helioryn/emmaus/releases/tag/packs-v1

## Copy

**One line**

> A free, offline study Bible for macOS and Android: 41 translations, Hebrew and
> Greek word study, 344,000 cross-references. No account, ads, or telemetry.

**Short post**

> I built Emmaus, a study Bible that runs entirely on your device.
>
> 41 public-domain translations, the Hebrew and Greek behind every word, 344,000
> cross-references, commentary, notes and reading plans. No account, no ads, no
> telemetry — free for personal and church use, source-available.
>
> macOS and Android. https://helioryn.github.io/emmaus/

**Show HN**

Title: `Show HN: Emmaus – an offline study Bible with 41 translations`

> I wanted a study Bible that did not need an account or a connection. The
> library is a single SQLite file generated from public-domain sources
> (eBible.org, STEPBible, Open Scriptures, openbible.info). The apps are native:
> SwiftUI on macOS and Kotlin/Compose on Android.
>
> The Android build is a 141 MB APK with everything, or 63 MB plus 3.7–22 MB
> translation packs. macOS builds from source until I can notarize a DMG.
>
> Code: https://github.com/helioryn/emmaus — happy to answer questions about the
> data pipeline or the UI.

**Product Hunt tagline**

> Scripture, opened. A free offline study Bible with the original languages.

## Where to post

| Place | Account needed | Notes |
|---|---|---|
| GitHub topics, Discussions, Releases | existing GitHub | Done: topics, landing page, announcement |
| IndexNow (Bing/Yandex/Seznam) | no | Submitted 30 Nov 2026 |
| Show HN | yes | Post a weekday morning US time; disclose you built it |
| r/opensource, r/androidapps, r/macapps | yes | Read each subreddit's self-promotion rule first |
| r/Bible, r/Christianity | yes | Frame as a free tool, not an ad; screenshots help |
| Product Hunt | yes | Needs the 1024×500 graphic from `docs/play/` |
| AlternativeTo | yes | List as an alternative to Logos/YouVersion; offline tag matters |
| Mastodon / X | yes | Use `docs/social/x-post.md` copy and the hero image |
| IzzyOnDroid | yes (GitHub issue) | FOSS apps with a GitHub release; fully offline by default, no proprietary service |
| F-Droid | yes (GitLab) | Needs reproducible builds and a review; optional proprietary service is an anti-feature to declare |
| `awesome-*` lists | yes (PR) | Submit only where end-user apps belong. `awesome-bible-developer-resources` explicitly excludes study apps; do not force it |

## Assets

- Hero / OG: `docs/screenshots/x-hero.jpg` (1800×1013)
- macOS: `docs/screenshots/desktop-study.jpg`
- Android: `docs/screenshots/android-{home,reader,search,settings,chinese}.jpg`
- Store graphics: `docs/play/icon-512.png`, `docs/play/feature-1024x500.png`

## After posting

- Reply to questions for the first few hours; that is what makes a post useful.
- Point Android users at the **full** APK unless they ask about size.
- Say plainly that macOS is source-only for now and why (notarization).
