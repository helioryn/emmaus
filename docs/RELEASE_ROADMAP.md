# Emmaus — release roadmap

**Baseline:** 1.4.0 builds at `aa8d0e8`, December 2026.
Complexity: S (days), M (1–2 weeks), L (3+ weeks). “Blocks” means it blocks a
public release of that platform.

## P0 — must fix before public release

### P0.1 Android database versioning and migration — done
- **Problem:** the bundled database is copied once; no version check against the
  asset. A future schema change leaves existing installs on the old file.
- **Why:** silent breakage after an update is the worst failure mode for an offline app.
- **Solution:** write a `db.version` asset when the library is built; on launch compare
  it with a marker file (and `meta.schema`); recopy atomically when newer. Keep user
  data in its own store, never in the library file.
- **Complexity:** M. **Depends on:** build pipeline (`tools/import_*.py`, `sync_assets.sh`).
- **Blocks:** Play release.

### P0.2 Android storage errors must be visible
- **Problem:** `UserStore` still catches exceptions on save/load/import without
  reporting; a failed write is invisible.
- **Why:** losing notes silently destroys trust.
- **Solution:** mirror the macOS `persist` pattern; expose an error state and a
  dismissible banner or toast. Do not update in-memory state before the write lands.
- **Complexity:** S. **Depends on:** none. **Blocks:** Play release.

### P0.3 Notarized macOS build
- **Problem:** ad-hoc signature, arm64-only; Gatekeeper rejects the DMG elsewhere,
  Intel Macs cannot run it.
- **Why:** no credible public download without it.
- **Solution:** Apple Developer Program, Developer ID certificate, hardened runtime,
  `tools/release_macos.sh` (already written), universal build if Intel is supported,
  verify on a clean Mac.
- **Complexity:** S once the account exists. **Depends on:** $99 membership.
- **Blocks:** macOS public release.

### P0.4 Play closed testing
- **Problem:** no Play listing; personal accounts need 12 testers for 14 continuous days.
- **Why:** calendar gate, cannot be compressed later.
- **Solution:** create the app, upload the signed AAB, listing, privacy URL
  (https://helioryn.github.io/emmaus/privacy/), data safety, content rating, assets
  from `docs/play/`, start the closed test.
- **Complexity:** S code, 14+ days calendar. **Depends on:** Play account, P0.1/P0.2.
- **Blocks:** Play release.

### P0.5 Naming confirmation
- **Problem:** “Emmaus” is used by other ministries.
- **Why:** a launch can be forced into a rename.
- **Solution:** run a trademark search for the app name in the relevant classes;
  budget for a rename if needed. (The API.Bible licensing question no longer
  applies: the integration was removed and all bundled texts are freely licensed.)
- **Complexity:** S (correspondence), external latency. **Depends on:** none.
- **Blocks:** monetisation plans and store submission.

### P0.6 Verify onboarding on both platforms
- **Problem:** Android onboarding is manually verified; macOS onboarding compiles but
  was not observed; no automated coverage.
- **Why:** first-run is the whole first impression.
- **Solution:** clean-install runs on a phone and a Mac, including permission denial,
  skip, theme switch, reminders, plan selection; fix any layout issues.
- **Complexity:** S. **Depends on:** 1.4.0 builds.
- **Blocks:** release.

### P0.7 Search and database errors must not look like empty results
- **Problem:** reads record `lastError`, but search/UI does not show it; a corrupt DB
  or bad query appears as “no verses found”.
- **Why:** users cannot distinguish “nothing matched” from “something broke”.
- **Solution:** check the connection error after search and show a banner with a retry;
  the same for pack open failures.
- **Complexity:** S. **Depends on:** P0.2 pattern. **Blocks:** no, but should ship with 1.4.x.

## P1 — important for a professional release

### P1.1 Accessibility passes
VoiceOver on macOS and TalkBack on Android across reader, study panel, packs, plans,
notebook and onboarding. Add Dynamic Type / font scaling on macOS. **M.**
Not a store blocker, but the README should not claim more than verified.

### P1.2 UI and navigation tests
Compose UI tests for onboarding, reader navigation, search and plans; macOS UI tests
where feasible. **M.** Depends on a stable test host and the 475 MB DB (use a small
fixture or the core DB).

### P1.3 Pack lifecycle hardening
Verify SHA-256 on manual import; avoid closing a pack connection while a query is
running; make metadata scanning lazy or cached. **S–M.**

### P1.4 Make core + packs the default
Ship the 63 MB APK / 197 MB Mac app, with packs downloaded from the catalog. Keep the
full build available as an offline bundle. **M.** Depends on pack lifecycle and
hosting (already done).

### P1.5 App updates
- **Android sideload:** implemented in 1.5.0 — GitHub release check, download,
  signature/version verification, system installer.
- **Android Play:** Play In-App Updates once the closed test exists.
- **macOS:** implemented with Sparkle 2 and a signed appcast on Pages; still
  needs notarization (P0.3) before public use.

Without the macOS updater, Mac users stay on old releases.

### P1.6 Diagnostics without telemetry
A user-initiated “Export diagnostics” file (versions, DB schema, recent errors, no
notes) so bugs are debuggable without analytics. **S.**

### P1.7 Search coverage
Either index more translations into FTS or make the literal/folded fallback visibly
explained and ranked. **M.** Data rebuild required; decide against install size.

## P2 — future improvements

- **iOS MVP:** shared Foundation core, reader/study/search, packs first. **L.**
- **Opt-in, end-to-end encrypted sync:** file-based or self-hosted; no required account. **L.**
- **More public-domain translations**, with license review per text. **S** each.
- **Play Asset Delivery** for packs, so Play handles downloads. **M.**
- **Widgets and deep links** (verse of the day, continue reading). **M.**
- **AI research assistance with citations** only after the study core is trusted; must
  retrieve from bundled sources, never generate scripture or commentary. **L.**
- **Localisation of the UI** (currently English; translations are content). **M.**

## P3 — optional sustainability

- Donations page (GitHub Sponsors/Liberapay) after release; no in-app ads.
- Sponsorship page with a named-supporters policy.
- Institutional setup/training: install, packs, backups, accessibility; service pricing.
- Grants for open Bible software / digital humanities.
- Companion tools (data conversion, custom packs) under the Helioryn name.
- White-label deployments under the deployer’s own name (GPL permits; name/icon do not).

## Sequencing

1. **This week:** P0.2, P0.7, P0.6, then submit Play closed testing (P0.3/P0.4 run in
   parallel with Apple account work). Run the name search (P0.5).
2. **Before public macOS:** P0.3 and P1.5; universal build decision.
3. **First month after release:** P1.1, P1.2, P1.3, P1.6.
4. **Then:** P1.4, iOS decision, and only after that sync/AI discussions.

No feature work should delay P0.1–P0.7.
