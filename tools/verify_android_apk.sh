#!/usr/bin/env bash
# Fail-closed signer check for an owner-built Android sideload APK.
# Usage: EMMAUS_APK_CERT_SHA256=<expected digest> tools/verify_android_apk.sh app.apk
set -euo pipefail

apk="${1:-}"
if [[ -z "$apk" || ! -f "$apk" ]]; then
  echo "usage: EMMAUS_APK_CERT_SHA256=<sha256> $0 <apk>" >&2
  exit 2
fi

expected="${EMMAUS_APK_CERT_SHA256:-}"
if [[ -z "$expected" ]]; then
  echo "EMMAUS_APK_CERT_SHA256 is required; refusing to approve this APK." >&2
  exit 2
fi
expected="${expected//:/}"
expected="${expected,,}"
if [[ ! "$expected" =~ ^[0-9a-f]{64}$ ]]; then
  echo "EMMAUS_APK_CERT_SHA256 must be a 64-character SHA-256 digest." >&2
  exit 2
fi

apksigner="$(command -v apksigner || true)"
if [[ -z "$apksigner" ]]; then
  sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
  if [[ -n "$sdk" ]]; then
    for candidate in "$sdk"/build-tools/*/apksigner; do
      if [[ -x "$candidate" ]]; then apksigner="$candidate"; fi
    done
  fi
fi
if [[ -z "$apksigner" ]]; then
  echo "apksigner was not found on PATH or under ANDROID_SDK_ROOT/ANDROID_HOME." >&2
  exit 2
fi

output="$("$apksigner" verify --verbose --print-certs "$apk" 2>&1)" || {
  printf '%s\n' "$output" >&2
  echo "APK signature verification failed." >&2
  exit 1
}
signer_count="$(printf '%s\n' "$output" | sed -nE 's/^Number of signers: ([0-9]+).*$/\1/p' | tail -n 1)"
mapfile -t certs < <(printf '%s\n' "$output" | sed -nE \
  -e 's/^Signer #[0-9]+ certificate SHA-256 digest: ([[:xdigit:]:]+).*$/\1/p' \
  -e 's/^V[0-9.]+ Signer: certificate SHA-256 digest: ([[:xdigit:]:]+).*$/\1/p' | tr '[:upper:]' '[:lower:]' | tr -d ':' | sort -u)
if [[ "$signer_count" != "1" || "${#certs[@]}" -ne 1 ]]; then
  echo "Expected exactly one APK signer certificate; found ${signer_count:-unknown}." >&2
  exit 1
fi
actual="${certs[0]//:/}"
actual="${actual,,}"
if [[ ! "$actual" =~ ^[0-9a-f]{64}$ || "$actual" != "$expected" ]]; then
  echo "APK signer SHA-256 does not match EMMAUS_APK_CERT_SHA256." >&2
  exit 1
fi
echo "APK signature verified; signer certificate matches the configured SHA-256."
