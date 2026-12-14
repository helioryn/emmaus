# Releasing to the website (helioryn.com)

Read this before tagging a release. It covers how a release reaches the site,
what is automatic, what is still written by hand, and the two ways the chain can
break.

**Short version:** push a `vX.Y.Z` tag → the release workflow builds and publishes
the binaries → the site is asked to update itself → a pull request appears in
`helioryn/helioryn-web` → merge it → the site deploys → regenerate the signed
Sparkle feed so installed Macs are offered the update. If that request is missing
or fails, the site finds the new release by itself within a day.

## Definition of done

A release is finished when all of these are true:

- [ ] all four version files bumped and committed to `main`;
- [ ] `vX.Y.Z` pushed and the Release workflow green, with the DMG, APK, `.deb`,
      `bible.db` and checksums attached;
- [ ] the site PR merged and the deploy green — `lib/emmaus.ts` is `X.Y.Z` and
      the download cards match;
- [ ] the site changelog has an `emmaus-X.Y.Z` entry and the production mark
      points at it;
- [ ] `https://helioryn.com/appcast.xml` carries `X.Y.Z` (publish **after** the
      site version merge);
- [ ] `/emmaus` and `/projects/emmaus` read correctly: installed size, platform
      summaries, any headline changes.

The first three are wired end to end. The rest are yours; sections 4–6 explain
each. Keep this checklist in step with the release, not the other way round.

---

## 1. The contract

The site is a separate repository at `../Project-Harpoon-Website`
(`helioryn/helioryn-web`). It is read from there; it must not be cloned inside
this repository — the old `.web/` copy was removed because it went stale.

The site's `lib/emmaus.ts` owns the version and every installer link. The release
workflow produces these assets; the site reads the four downloads and ignores the
checksum file (it is for people):

| Platform | Asset |
|---|---|
| macOS | `Emmaus-X.Y.Z.dmg` |
| Android | `Emmaus-X.Y.Z.apk` |
| Linux (Debian/Ubuntu) | `emmaus_X.Y.Z_amd64.deb` |
| Linux (Fedora/openSUSE) | `emmaus_X.Y.Z_x86_64.rpm` |
| Linux (portable) | `Emmaus-X.Y.Z-x86_64.AppImage` |
| Linux (tarball) | `emmaus_X.Y.Z_amd64.tar.gz` |
| Library | `bible.db` |
| Checksums | `SHA256SUMS-X.Y.Z.txt` |

The release workflow produces exactly these. Do not rename them without changing
the website's updater and check in the same change.

## 2. What a tag does

Push `vX.Y.Z` (or run the workflow by hand). `.github/workflows/release.yml`
then runs four jobs and a notifier.

**Preflight** refuses to continue unless:

- the tag exists and is `vX.Y.Z`;
- no release is already published for it (a dry run may reuse it);
- all four version files match the tag:
  `android/app/build.gradle.kts` (`versionName`),
  `build_app.sh` (`APP_VERSION`),
  `tools/release_macos.sh` (the `EMMAUS_VERSION` default),
  `desktop/build.gradle.kts` (`version`); and
- `versionCode` is greater than the previous release's. Android will not install
  over an older number, so this is checked rather than trusted.

**Build**

- macOS: downloads `bible.db`, verifies it, then `tools/release_macos.sh`
  produces an ad-hoc-signed DMG (not notarized).
- Android: downloads the same library, `sync_assets.sh` copies it in, and
  `:app:assembleRelease` signs the APK with the testing key.
- Linux: `desktop/package_linux.sh` builds the `.deb`, `.rpm`, AppImage and
  portable tarball.

**Publish** creates `vX.Y.Z` with the DMG, APK, `.deb`, `bible.db` and
`SHA256SUMS-X.Y.Z.txt`.

**Notify** calls `.github/workflows/notify-website.yml`, which sends a
`repository_dispatch` to `helioryn/helioryn-web` with
`event_type: emmaus-release` and `client_payload.tag`. The call is explicit
because a release created with `GITHUB_TOKEN` does not fire the `release` event.

### The library (`bible.db`)

The ~238 MB library is not committed. By default the build reuses the `bible.db`
from the previous release. If this release changes the library (new translation,
new commentary), rebuild it and pass the tag that carries the new file:

```sh
gh workflow run release.yml -f tag=vX.Y.Z -f db_tag=<tag-with-new-db>
```

or upload the new `bible.db` to a release first and point `db_tag` at it.

## 3. What the site does with the dispatch

`.github/workflows/emmaus-release-dispatch.yml` in `helioryn-web` listens on
three triggers:

- `repository_dispatch` (`emmaus-release`) — the normal path from a release;
- `workflow_dispatch` — a manual run, optionally with a tag;
- `schedule` — **daily at 09:17 UTC**, the fallback when the dispatch never
  arrives.

It resolves the tag (input, else the latest release), runs
`npm run update:emmaus -- vX.Y.Z`, then `npm run check:emmaus`, then opens or
updates a PR on `release/emmaus-X.Y.Z`. It never auto-merges.

The updater rewrites in `lib/emmaus.ts`:

- the version;
- the macOS, Android, every Linux format and the library links;
- the size shown for each.

It leaves the translation-packs link alone and **fails loudly** if an expected
asset is missing. A missing `.deb` or `bible.db` is a hard error, not a silent
stale link.

`npm run check:emmaus` then verifies the version matches the latest release,
every download URL resolves, displayed sizes match the assets, no entry points at
a different tag, and (on a machine that has this repo) that all four version
files agree with the site. It also warns when `public/appcast.xml` carries a
different version from the site, which is the stale-update-feed case.

## 4. Merging the PR

Merging to `main` runs `.github/workflows/deploy.yml`: `check:emmaus`,
`check:releases`, `npm run build`, then Wrangler deploys `out/` to Cloudflare
Pages.

**Merge promptly.** Once a new release is the latest, any push to the site repo
fails the `check:emmaus` gate until the version bump lands — including unrelated
copy changes.

## 5. The macOS update feed (appcast)

The download page and the Sparkle update feed are separate. Installed Macs check
`https://helioryn.com/appcast.xml` daily; it is `public/appcast.xml` in the
website repo, signed with the EdDSA key in the login keychain (account
`ed25519`). It does **not** update itself when a release publishes — regenerate
it after the DMG exists:

```sh
bash tools/publish_appcast.sh X.Y.Z
```

The script downloads the DMG if needed, generates and signs the feed, commits
`public/appcast.xml` to the site's `main` through the GitHub API, then waits for
the feed to serve the new version.

**Order matters.** The site's deploy gate fails while `lib/emmaus.ts` is behind
the latest release, so:

1. tag and publish the release;
2. merge the site version-bump PR (the automatic one, or the daily run's);
3. run `publish_appcast.sh`.

Run it before step 2 and the commit lands, but the deploy fails `check:emmaus`,
so the feed never reaches Cloudflare and the script times out.

`npm run check:emmaus` now warns when the feed's version differs from the site's,
so a stale feed shows up in deploy logs. Never hand-edit `public/appcast.xml`:
the signature covers the file.

## 6. Automatic vs manual

Automatic once the PR merges:

- version string and all four download links and sizes;
- anything that reads `emmaus.version` or a download `meta`: the hero badge,
  download cards, metadata, the project page prose.

Still written by hand, per release:

- **"What's new"** on `/emmaus` (`newFeatures` in `app/emmaus/page.tsx`). It is
  the product story, not a changelog: extend it only when the release adds a
  headline capability. The auto-PR body asks you to look.
- **Changelog entry** in `content/changelog/emmaus-X.Y.Z.mdx`. The quickest
  route is `npm run release -- note emmaus X.Y.Z --summary "…" --change "…"`
  from the site repo.
- **Production mark**, only when the build is the one you stand behind:
  `npm run release -- mark emmaus X.Y.Z` (requires the changelog entry).
- `installedSize` in the site's `lib/emmaus.ts` (currently 240 MB) if the app
  bundle changed, and the per-platform download summaries or `/emmaus` /
  `lib/projects.ts` copy if the release changes what the app does.
- The signed Sparkle feed, `bash tools/publish_appcast.sh X.Y.Z` (section 5).
- This repo's `README.md` / `HANDOFF.md`.

## 7. Secrets and current state

In `helioryn/emmaus`:

- `EMMAUS_TESTING_KEYSTORE_BASE64`, `EMMAUS_KEYSTORE_PASSWORD`,
  `EMMAUS_KEY_ALIAS`, `EMMAUS_KEY_PASSWORD` — set. The APK is signed with the
  testing key, so existing installs upgrade rather than conflict.
- `WEBSITE_DISPATCH_TOKEN` — set on 11 December 2026 (repository secret; a
  fine-grained PAT for `helioryn/helioryn-web` with Contents: read and write).
  Refresh it when it expires; the daily site run covers the gap.

In `helioryn/helioryn-web`: `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`.

The appcast publisher runs on your machine, not in CI: it uses your `gh` login
(write access to `helioryn-web`) and the Sparkle `ed25519` key in the login
keychain. Back that key up offline; losing it means existing installs cannot be
updated.

The DMG is ad-hoc signed. Notarization is **deferred by choice** (11 December
2026): Sparkle updates and the website work, but a new install needs
right-click → Open. Do not block a release on a Developer ID.

## 8. When things go wrong

| Symptom | Cause | Fix |
|---|---|---|
| Release workflow fails at preflight | a version file does not match the tag, or `versionCode` did not increase | bump all four files, commit, re-tag with a new patch |
| Publish fails with `failed to run git: ... not a git repository` | the publish job has no checkout | pass `--repo "$GITHUB_REPOSITORY"` to `gh release create` (fixed in 547d8c0) |
| macOS job cancelled with no steps | the `macos-latest` runner queue timed out (1.0.6 hit this four times) | build the DMG locally with `bash tools/release_macos.sh`, create the release from that DMG plus the CI APK/Linux assets, then dispatch `emmaus-release` manually |
| Release publishes, "Notify the website" fails | `WEBSITE_DISPATCH_TOKEN` missing or expired | add/refresh the PAT; the daily run covers the gap |
| Site PR not created | dispatch failed and the daily run has not fired yet | run `gh workflow run emmaus-release-dispatch.yml -R helioryn/helioryn-web` |
| Dispatch pushes `release/emmaus-X.Y.Z`, then fails at "Open a pull request" | the site repo does not allow Actions to create PRs | enable *Settings → Actions → General → Allow GitHub Actions to create and approve pull requests* in `helioryn-web` |
| Dispatch job fails in `update` | the release is missing `.deb` or `bible.db`, or a download label changed | publish the missing asset, or update the updater and the site together |
| Deploys fail after a release | `check:emmaus` sees the site behind the latest release | merge the version-bump PR |
| Macs are never offered the update | the appcast was not regenerated, or it was published before the version bump merged | run `bash tools/publish_appcast.sh X.Y.Z` after the PR merges |
| APK will not install over the old one | built with a different key | build with `emmaus-testing.jks` in `android/` (CI does this from the secrets) |

## 9. Commands

App side:

```sh
# rehearse: builds, keeps assets as workflow artifacts, publishes nothing
gh workflow run release.yml -f tag=vX.Y.Z

# release
git tag vX.Y.Z && git push origin vX.Y.Z

# publish from an existing tag (without re-tagging)
gh workflow run release.yml -f tag=vX.Y.Z -f dry_run=false

# custom library
gh workflow run release.yml -f tag=vX.Y.Z -f db_tag=<db-release>

# after the site PR merges: sign and publish the Sparkle feed
bash tools/publish_appcast.sh X.Y.Z
```

Site side (`../Project-Harpoon-Website`):

```sh
npm run update:emmaus -- vX.Y.Z   # rewrite the version and links
npm run check:emmaus              # the gate
npm run build                     # static export

npm run release -- note emmaus X.Y.Z --summary "…" --change "…"
npm run release -- mark emmaus X.Y.Z
npm run release -- status
```

## 10. Version bumps

Bump all of these together or preflight will refuse the tag:

- `android/app/build.gradle.kts` — `versionCode` (add 1, never reuse) and
  `versionName`
- `build_app.sh` — `APP_VERSION` and `APP_BUILD`
- `tools/release_macos.sh` — the `EMMAUS_VERSION` default
- `desktop/build.gradle.kts` — `version`

Never rebuild or re-upload an existing version. Bump the patch number.

## 11. Working alongside the website

- One agent per checkout. If another session may be using a repo, use a
  `git worktree`; never `git checkout` a branch in a tree someone else is using.
- Confirm `git rev-parse --abbrev-ref HEAD` is the branch you meant before
  committing.
- Do not edit the website from this repo. The release workflow asks the site to
  update itself; the site's own agents own its copy.
