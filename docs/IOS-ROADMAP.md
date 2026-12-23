# iOS roadmap (Emmaus)

Short roadmap from the current Simulator foundation to a TestFlight/device build. No signing, archiving, or submission without owner approval.

## Milestones

1. **App icon & launch screen** — full icon set, launch screen artwork, splash.
2. **Onboarding** — first-run flow, translation selection.
3. **Library / Search + packs download** — search across translations, downloadable packs beyond the four bundled.
4. **TTS** — text-to-speech playback for passages.
5. **Verse card sharing** — shareable verse images.
6. **Sermon desk** — sermon notes/desk features parity with desktop.
7. **App Store assets, signing & TestFlight** — metadata, screenshots, `DEVELOPMENT_TEAM`, provisioning, archive, TestFlight (owner approval required).
8. **Accessibility** — VoiceOver labels, dynamic type, reduced motion.

## Current state

- Simulator build (`iphonesimulator`, `CODE_SIGNING_ALLOWED=NO`) succeeds on Xcode 27.2 / iOS SDK 27.2.
- Shared core from `Sources/Emmaus` is compiled into the iOS target; no copies.
- No tests yet; add unit/UI tests as features land.
