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
(`helioryn/helioryn-web`). Read it there; do not clone it inside this
repository — a nested copy goes stale without anyone noticing.

Full release chain, failure modes and commands:
[`docs/WEBSITE-RELEASE.md`](docs/WEBSITE-RELEASE.md).

- Its `lib/emmaus.ts` is the only place the site's version and installer links
  live. Do not hand-edit the website from here; the release workflow asks the
  site to update itself.
- Release assets must keep these names: `Emmaus-X.Y.Z.dmg`, `Emmaus-X.Y.Z.apk`,
  `emmaus_X.Y.Z_amd64.deb`, `bible.db`, `SHA256SUMS-X.Y.Z.txt`.
- Tagging `vX.Y.Z` runs `.github/workflows/release.yml`: it checks the four
  version files and that `versionCode` moved forward, builds from the previous
  release's `bible.db` (`db_tag` overrides), publishes, then calls
  `.github/workflows/notify-website.yml` (`repository_dispatch`,
  `event_type: emmaus-release`).
- `release.yml` needs `EMMAUS_TESTING_KEYSTORE_BASE64`,
  `EMMAUS_KEYSTORE_PASSWORD`, `EMMAUS_KEY_ALIAS` and `EMMAUS_KEY_PASSWORD`; the
  notify step needs `WEBSITE_DISPATCH_TOKEN` (fine-grained PAT for
  `helioryn-web`, Contents: read and write). Rehearse with
  `gh workflow run release.yml -f tag=vX.Y.Z`.

## Two agents, one machine

- One agent per checkout. If another session may be using a repo, use a
  `git worktree`; never `git checkout` a branch in a tree someone else is using.
- Before committing, confirm `git rev-parse --abbrev-ref HEAD` is the branch you
  meant to be on.
