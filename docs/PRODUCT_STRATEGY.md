# Emmaus — product strategy

**Status:** working document · 1 December 2026 · applies to 1.4.0

## What Emmaus is

A native, offline study Bible for macOS and Android. The whole library is local:
41 public-domain translations, the Hebrew and Greek texts, 344,000 cross-references,
five commentary sets, lexicons, interlinear data, notes, highlights, reading plans,
search and reminders. No account, no ads, no telemetry, no paywall. PolyForm Noncommercial code;
the data keeps its own licenses.

It is already a real product, not a prototype: both apps build, ship, and have been
used. It is not yet a *released* product on either store.

## Recommendation

**Keep Emmaus free, and treat it as Helioryn's flagship public work rather than a
revenue product.**

Reasons:

1. **The product's promise is the differentiator.** "No account, no ads, no
   telemetry, works offline" is only credible if there is no commercial pressure to
   weaken it. A subscription would put the app in the same category as Logos,
   Accordance, Olive Tree and YouVersion's ecosystem, where it cannot win.
2. **The market does not reward another paid Bible app.** Paid study software is
   dominated by deep, expensive ecosystems with copyrighted translations and
   original-language datasets. Emmaus competes on a different axis: privacy,
   offline reliability, public-domain breadth and native performance.
3. **Distribution is nearly free.** GitHub Releases hosts the APKs and translation
   packs; GitHub Pages hosts the site and policy. The costs are the two store fees,
   a domain, and maintenance time — not infrastructure.
4. **The value to Helioryn is credibility.** A free, well-made, uncompromising tool
   is a better advertisement for the studio than a paywalled app with three users.

### What not to do

- No ads, sponsorship placements inside the reading experience, or affiliate links.
- No feature paywalls, "pro" translations, or account-gated sync.
- No AI rewriting or generated commentary presented as source material.
- No relicensing of bundled data. The code is PolyForm Noncommercial; commercial licences are separate.

## Intended audience

Primary:

- **Individual readers who study**, not just read: people who look up a word, compare
  translations, follow cross-references, and keep notes.
- **People with unreliable or expensive connectivity** — travel, rural areas,
  restricted networks, retreats, classrooms without Wi-Fi.
- **Privacy-conscious users** who do not want a reading account or cloud history.

Secondary:

- **Pastors, teachers and small groups** preparing talks, with no budget for Logos.
- **Students of Hebrew and Greek** who need a free interlinear and lexicon.
- **Offline/field workers** who need a durable local library.

Not the target, at least initially: large churches needing presentation software,
seminary libraries needing cataloguing, or users who expect licensed modern
translations (NIV, NASB, NKJV) bundled. The app ships public-domain and freely
licensed texts; licensed ones are not included.

## Positioning and identity

**Name.** Emmaus is the road where two disciples met the risen Christ and had the
Scriptures opened to them (Luke 24). It signals thoughtful, patient study rather
than a feed. Risks: several ministries and at least one Bible college use the name;
trademark clearance is needed before store distribution.

**Promise.** *Scripture, opened.* — a study desk, not a verse-of-the-day.

**What the app should feel like.** Quiet, typographic, fast, and honest. Serif
Scripture, restrained chrome, no gamification beyond a reading streak. The study
panel is a workspace, not a dashboard.

**Differentiators to protect:**

1. Works fully offline, including search and original languages.
2. No account, no analytics, no server.
3. Public-domain breadth (41 translations) with transparent licensing.
4. Native on both platforms — no web view.
5. Small optional packs instead of one huge install (in progress).
6. A reading experience that respects attention.

Avoid becoming "an AI Bible chatbot". AI may later help *find* material — for
example, locating cross-references or summarizing a commentary the app already
ships — only when citations are visible and verifiable. It must never generate
scripture or present invented commentary as a source.

## How Helioryn benefits

- **Credibility and craft.** A polished free product is a durable portfolio piece.
- **Trust with a non-technical audience.** The privacy stance is legible to normal
  users, unlike a compliance whitepaper.
- **A reason to return to the brand.** Readers who use the app weekly see Helioryn
  regularly, without advertising.
- **Inbound for services.** Institutions that adopt Emmaus may want setup, training,
  accessibility work, or custom data pipelines.
- **A testbed** for local-first, offline, privacy-preserving software patterns that
  apply to other Helioryn work.

It will not, realistically, become a significant direct revenue line.

## Sustainability options

| Option | Realistic? | Assessment |
|---|---|---|
| **Donations** (GitHub Sponsors, Ko-fi, Liberapay) | Yes, modest | Worth setting up; expect tens, not thousands, per month unless the app gets press. Must not gate features. |
| **Sponsorships** (churches, ministries, schools) | Yes, with effort | A "supported by" page and a transparent policy; avoid in-app ads. Best after public traction. |
| **Institutional deployment / training** | Yes | The realistic revenue path: install, configure packs, train staff, migrate notes. Priced as a service, not a license. |
| **Companion services** | Possibly | Data conversion, custom translation packs, accessibility audits, white-label *forks under their own name* (GPL permits it). |
| **Grants** | Possible | Bible software, digital humanities, and theological libraries fund open tools; requires a track record and a proposal. |
| **Paid app / subscription** | No | Contradicts the promise, shrinks the audience, and does not solve the licensing problem. |

**Recommendation:** enable donations and a sponsorship page **after** release, and
sell institutional setup/training only when asked. Do not build billing, accounts,
or entitlement systems.

## Costs and obligations

Recurring:

- Apple Developer Program **$99/year** (required for notarization and any App Store
  presence).
- Google Play **$25 one-time**; personal accounts need **12 testers for 14 continuous
  days** before production.
- Domain + hosting: **~$12–20/year**; GitHub Pages/Releases cover it at $0.
- No licensed-translation service is used: every bundled text is public domain or
  freely licensed, and the remaining translations are distributed as packs under
  their own licences. Donations are therefore not entangled with a non-commercial
  content licence.
- Maintenance: releases, OS updates, translation/data corrections, accessibility,
  security reports. A solo maintainer should budget a few hours per month outside
  feature work.

Legal/ethical obligations:

- Preserve the PolyForm Noncommercial licence for code; commercial use needs a paid licence. The name and icon are not
  licensed with the code.
- Preserve data attributions (CC BY, CC BY-SA, public domain) in the app and in
  redistribution documentation.
- Do not bundle copyrighted translations. Pack texts keep their own licences and
  attributions.
- Confirm the "Emmaus" name is clear for app-store use.

## The first year, realistically

- **Now → release:** finish notarized macOS and Play closed testing; no new features.
- **First 6 months:** listen to users; accessibility; pack downloads; keep translations
  correct; publish a donation page.
- **6–12 months:** decide on iOS based on demand; only then consider opt-in encrypted
  sync. No AI features until the study core is trusted.

The measure of success is not downloads. It is: a reader opens it on a plane, looks
up a word, writes a note, and comes back the next day — with no account and no
network.
