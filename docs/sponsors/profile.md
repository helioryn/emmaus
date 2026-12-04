# GitHub Sponsors profile — copy to paste

These are the fields for <https://github.com/sponsors/accounts>. The profile
cannot be created by an agent: GitHub requires the account owner to accept the
terms, verify identity, and enter payout and tax details.

## Short bio (160 characters)

> Free, offline study Bible for macOS and Android. No ads, accounts, telemetry,
> or paid features. Sponsorship covers notarization, hosting, and maintenance.

## Introduction

```markdown
Emmaus is a free, offline study Bible for macOS and Android: 41 translations
(four bundled, the rest one-click packs), the original languages, 344,000
cross-references, commentary, and a local notebook. No account, no ads, no
telemetry, no paid features.

I build and maintain it as a solo project. Sponsorship covers the boring,
necessary costs that keep it trustworthy:

- Apple Developer Program — $99/year, so macOS builds are notarized and open
  without a security warning.
- Google Play Console — $25 one-time.
- Domain and hosting for the website and update feed — about $20/year.
- Test devices and storage for the translation packs.

Sponsoring does not unlock anything — every tool is already available to
everyone — and it does not buy influence over the text or the study material.
If you would rather not sponsor, starring or sharing the project helps just as
much.

Thank you for reading. The point of Emmaus is the text, not the fundraising.
```

## Tiers

| Monthly | Name | Description |
|---|---|---|
| $3 | Supporter | Covers a share of hosting. Your name in the sponsors list if you make it public. |
| $10 | Patron | Covers the domain and hosting outright. Same access; no extra features. |
| $25 | Church or ministry | For a congregation or small ministry that uses Emmaus weekly. No extra features; recognition if you want it. |
| $100 one-time | Notarization fund | A one-time contribution toward the Apple Developer fee. |

Suggested tier blurbs:

- **Supporter** — "A few dollars a month toward hosting and the update feed. No
  extra features — everything is already unlocked."
- **Patron** — "Covers the domain and hosting. Thank you. Still no extra
  features: the app stays the same for everyone."
- **Church or ministry** — "For a church, school, or ministry that uses Emmaus
  every week. The free licence already covers you; this is optional support."
- **Notarization fund** — "A one-time gift toward the $99/year Apple Developer
  Program, so macOS builds open without a warning."

Do **not** offer feature unlocks, early access, votes on content, or support
SLA as sponsor benefits. Keep recognition optional (GitHub already lists public
sponsors).

## Payout setup notes

- Requirements: 18+, a supported country, a bank account, tax information, and
  two-factor authentication on the GitHub account.
- GitHub uses Stripe Connect for payouts in many regions; the dashboard links
  to it during onboarding.
- Sponsorships are not tax-deductible unless you register a charity. Say so
  plainly.

## After approval

1. Check that <https://github.com/sponsors/helioryn> loads the profile.
2. Set the in-app donation URL:
   - Android: `android/app/src/main/java/com/btaylor/emmaus/data/Support.kt`,
     `DONATION_URL = "https://github.com/sponsors/helioryn"`.
   - macOS: `Sources/Emmaus/Support.swift`, same value in `donationURL`.
3. Commit and release a patch build. The Support card then shows **Donate**;
   until then it points at `SPONSORS.md` and says the page is not open yet.
4. Add the same link to the website and the store listings once the site chat
   has the page.
