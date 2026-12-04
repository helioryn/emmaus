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
