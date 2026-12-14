# Agent instructions

Read [`HANDOFF.md`](HANDOFF.md) first. It records the current commit and versions,
what is verified versus unverified, release blockers, secret locations, build and
test commands, and the next recommended sequence.

Key rules:

- **Licence/repo reset:** read
  [`docs/handoff/HANDOFF-2026-12-04.md`](docs/handoff/HANDOFF-2026-12-04.md)
  before changing the licence, version numbers, or repository visibility.
- Do not add ads, telemetry, subscriptions, accounts, or feature paywalls.
- Do not rewrite pushed commits or force-push `main`; use feature branches.
- Keep data licenses and attributions intact (`DATA-LICENSES.md`).
- Run the relevant tests and report observed results, not assumptions.
- Sparkle is intentionally **not** a SwiftPM dependency; use
  `tools/ensure_sparkle.sh` (see the handoff).
- Android database schema changes: `docs/ANDROID_DATABASE_MIGRATIONS.md`.
- **Version bumps.** Every new build or release increments the patch number:
  1.6.0 → 1.6.1 → 1.6.2, and so on. Never rebuild or re-upload an existing
  version number. Bump all of these together so the platforms agree:
  `versionCode` (add 1, never reuse a value) and `versionName` in
  `android/app/build.gradle.kts`; `APP_VERSION` and `APP_BUILD` in
  `build_app.sh`; and the `EMMAUS_VERSION` default in `tools/release_macos.sh`.

## Website (helioryn.com)

The site is a separate repo at `../Project-Harpoon-Website`
(`helioryn/helioryn-web`). Read it there; never keep a clone inside this repo.

**A release is not done until the website and the update feed both carry it.**
Runbook, failure modes and commands: [`docs/WEBSITE-RELEASE.md`](docs/WEBSITE-RELEASE.md).

After `vX.Y.Z` builds and publishes, in this order:

1. **Merge the site PR** (`release/emmaus-X.Y.Z`) that the dispatch opens. If it
   is missing, run
   `gh workflow run emmaus-release-dispatch.yml -R helioryn/helioryn-web`;
   the same workflow also retries daily at 09:17 UTC.
2. **Write the site copy** in `../Project-Harpoon-Website` (run these there): a
   changelog entry (`content/changelog/emmaus-X.Y.Z.mdx`), the production mark
   (`npm run release -- note emmaus X.Y.Z …` then `mark`), and any changed copy
   (`installedSize` in `lib/emmaus.ts`, per-platform summaries on `/emmaus`,
   `lib/projects.ts` prose).
3. **Publish the Sparkle feed after step 1 merges**, not before, or the deploy
   gate blocks it: `bash tools/publish_appcast.sh X.Y.Z`, then confirm
   `https://helioryn.com/appcast.xml` carries `X.Y.Z`.
4. **Verify:** `npm run check:emmaus` in the site repo, `/emmaus` shows `X.Y.Z`,
   and every download link resolves.

Facts the workflow relies on:

- Asset names are a contract: `Emmaus-X.Y.Z.dmg`, `Emmaus-X.Y.Z.apk`,
  `emmaus_X.Y.Z_amd64.deb`, `emmaus_X.Y.Z_x86_64.rpm`,
  `Emmaus-X.Y.Z-x86_64.AppImage`, `emmaus_X.Y.Z_amd64.tar.gz`, `bible.db`,
  `SHA256SUMS-X.Y.Z.txt`.
- Tagging runs `.github/workflows/release.yml`: preflight checks the four
  version files and `versionCode`, builds from the previous release's
  `bible.db` (`db_tag` overrides), publishes, then calls
  `.github/workflows/notify-website.yml`.
- Secrets: `EMMAUS_TESTING_KEYSTORE_BASE64`, `EMMAUS_KEYSTORE_PASSWORD`,
  `EMMAUS_KEY_ALIAS`, `EMMAUS_KEY_PASSWORD`, `WEBSITE_DISPATCH_TOKEN`.
  Rehearse with `gh workflow run release.yml -f tag=vX.Y.Z` (dry run).
- **Notarization is deferred by choice (11 Dec 2026).** The DMG ships ad-hoc
  signed; Sparkle updates and the website are unaffected. Gatekeeper still
  needs right-click → Open for a new install. Do not block a release on a
  Developer ID.

## Two agents, one machine

- One agent per checkout. If another session may be using a repo, use a
  `git worktree`; never `git checkout` a branch in a tree someone else is using.
- Before committing, confirm `git rev-parse --abbrev-ref HEAD` is the branch you
  meant to be on.
