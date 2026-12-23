# Tools

Helper scripts used to build or maintain repository assets. They are run by
hand, not by the app builds, unless noted.

## App icon

All Emmaus icon assets are generated from one source artwork:

- `tools/icon-master.png` — the owner-approved **Book-path emblem** (mockup 3),
  revised 2026-12-22: a warm chestnut-brown rounded tile with subtle thin-line
  gold mosaic linework and a gold border, an open book whose page bends into a
  winding path, and a fine gold lantern (visible glass housing, gently wavy
  flame).
  1024×1024 opaque render; the white margin/shadow outside the tile is cropped
  away by the generator.

Regenerate every derived icon with:

```bash
python3 tools/make_icons.py
```

The script uses only the Python 3 standard library (no Pillow/ImageMagick), so
it runs on CI and macOS alike. It crops the rounded tile out of the master,
applies an anti-aliased rounded-square mask matching the previous icon
geometry (4.3 % transparent margin, corner radius 200 on the 936px tile), and
resizes with Lanczos-3. Do not edit the derived files by hand.

Outputs:

| File | Platform / use | Size and format |
|---|---|---|
| `Resources/AppIcon.icns` | macOS bundle (`build_app.sh` copies it; `EmmausApp.swift` sets the Dock icon) | ICNS with PNG chunks `icp4`–`ic14` (16, 32, 64, 128, 256, 512, 1024 and @2x aliases) |
| `Resources/AppIcon.iconset/icon_*.png` | Local Xcode/iconset output (gitignored, not committed) | 16–1024 PNG |
| `Resources/AppIcon-1024.png` | Local reference render (gitignored, not committed) | 1024 PNG |
| `ios/Emmaus/Assets.xcassets/AppIcon.appiconset/AppIcon-1024.png` | iOS app icon (`CFBundleIconName` / `ASSETCATALOG_COMPILER_APPICON_NAME = AppIcon`) | 1024×1024 opaque RGB, no alpha; rounded tile placed on the brown `#A5491C` background that matches the tile edge |
| `android/app/src/main/res/mipmap-{mdpi,hdpi,xhdpi,xxhdpi,xxxhdpi}/ic_launcher.png` | Android legacy launcher icon | 48/72/96/144/192 PNG with transparent corners |
| `android/app/src/main/res/mipmap-{...}/ic_launcher_foreground.png` | Android adaptive-icon foreground (`mipmap-anydpi-v26/ic_launcher.xml`) | 108/162/216/324/432 opaque full-bleed brown tile + emblem; the gold tile border is omitted, and the tile background inside the border is edge-clamped outwards so the 108dp layer has no seams. Emblem content stays within a 37.4dp radius of centre (same extent as the previous foreground), centred for circle/squircle masks. Background colour is `@color/ic_launcher_background` (`values/colors.xml`, `#A5491C`; inert because the foreground is opaque) |
| `docs/play/icon-512.png` | Play Store listing icon and AppImage icon (`desktop/package_linux.sh` copies it to `emmaus.png`) | 512 PNG, rounded tile with transparent corners |
| `desktop/src/main/resources/icon.png` | Linux jpackage icon (`iconFile` in `desktop/build.gradle.kts`) and the Compose window icon (`Main.kt`) | 512 PNG, rounded tile with transparent corners |
| `desktop/src/main/resources/icon.ico` | Windows jpackage/MSI icon (`iconFile` in `desktop/build.gradle.kts`) and the Compose window icon on Windows | Multi-size ICO (16, 24, 32, 48, 64, 128, 256), PNG-compressed entries |

`desktop/build.gradle.kts` also points macOS jpackage at
`../Resources/AppIcon.icns`.

Not generated here:

- `android/app/src/main/res/drawable/ic_notification.xml` is a separate
  notification vector, unchanged.
- Android 13 themed-icon `<monochrome>` layer is not set yet (the adaptive icon
  has background + foreground only).
- Website favicons/social images live in the `helioryn-web` repository and are
  updated separately.

Platform builds that display the icon natively (macOS `.app`/Dock, iOS
simulator, Windows MSI, Android launcher masks) still need an on-device visual
check in addition to CI.
