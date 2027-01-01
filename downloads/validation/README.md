# Emmaus 1.3.0 validation builds

These are preview builds from `fix/1.3.0-complete` for owner validation. They are not a tagged or public release.

- `Emmaus-macOS-universal-1.3.0.zip` is a universal Apple Silicon + Intel app for macOS 14 and later. It bundles `bible.db`. It is ad-hoc signed and not notarized; on first launch, use Finder's **Open** action if macOS blocks it.
- `Emmaus-Android-debug-1.3.0.apk` is a debug-signed sideload build and bundles the Bible library. Install it by opening the APK on the device and allowing installs from that source when Android asks.

To fetch these files from this branch in an existing checkout:

```sh
git switch fix/1.3.0-complete
git lfs pull --include="downloads/validation/*"
```

Physical-device checks are still needed for both builds.
