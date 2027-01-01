#!/bin/bash
# Generate a signed Sparkle appcast from a published DMG and push it to the
# website (helioryn-web, hosted on Cloudflare and deployed through forge-0; no
# GitHub Actions, no Wrangler). Required for every macOS release: run it after
# the DMG is attached to a GitHub release. Nothing else runs this step
# automatically.
#
#   bash tools/publish_appcast.sh 1.0.4
#   bash tools/publish_appcast.sh 1.0.4 --dry-run
#
# The feed is signed with the EdDSA key in the login Keychain (account
# "ed25519"). Never hand-edit public/appcast.xml afterwards: the signature will
# no longer match.
set -euo pipefail
cd "$(dirname "$0")/.."

VERSION="${1:-}"
DRY_RUN=0
if [ "${2:-}" = "--dry-run" ]; then
    DRY_RUN=1
fi
if [ -z "$VERSION" ]; then
    echo "usage: bash tools/publish_appcast.sh X.Y.Z [--dry-run]" >&2
    exit 2
fi

SPARKLE_VERSION="2.10.1"
# SHA-256 of Sparkle-$SPARKLE_VERSION.tar.xz, the upstream GitHub release asset:
# https://github.com/sparkle-project/Sparkle/releases/download/2.10.1/Sparkle-2.10.1.tar.xz
# Checked before the tools are extracted or reused (mirrors ensure_sparkle.sh),
# so a tampered download never runs on the signing Mac.
SPARKLE_TOOLS_SHA256="1a856d2a9edb8e628de88121d7be04cf0e2167f8641650b78fca00b14244cf27"
TOOLS_DIR="${EMMAUS_SPARKLE_TOOLS:-$HOME/Library/Caches/Emmaus/sparkle-tools/$SPARKLE_VERSION}"
FEED_URL="https://helioryn.com/appcast.xml"
WEB_REPO="helioryn/helioryn-web"
DMG_NAME="Emmaus-$VERSION.dmg"

sha256() {
    if command -v shasum >/dev/null 2>&1; then
        shasum -a 256 "$1" | cut -d' ' -f1
    else
        sha256sum "$1" | cut -d' ' -f1
    fi
}

ensure_tools() {
    local stamp="$TOOLS_DIR/.sha256"
    if [ -x "$TOOLS_DIR/bin/generate_appcast" ] && [ -f "$stamp" ] \
        && [ "$(cat "$stamp")" = "$SPARKLE_TOOLS_SHA256" ]; then
        return
    fi
    mkdir -p "$TOOLS_DIR"
    local tarball="$TOOLS_DIR/Sparkle-$SPARKLE_VERSION.tar.xz"
    if [ ! -f "$tarball" ]; then
        echo "Downloading Sparkle $SPARKLE_VERSION tools..." >&2
        curl -L --fail --retry 3 --max-time 300 \
            -o "$tarball" \
            "https://github.com/sparkle-project/Sparkle/releases/download/$SPARKLE_VERSION/Sparkle-$SPARKLE_VERSION.tar.xz"
    fi
    local actual
    actual="$(sha256 "$tarball")"
    if [ "$actual" != "$SPARKLE_TOOLS_SHA256" ]; then
        echo "Sparkle $SPARKLE_VERSION tools checksum mismatch: expected $SPARKLE_TOOLS_SHA256, got $actual ($tarball)" >&2
        echo "Remove the cached file and retry." >&2
        exit 1
    fi
    tar -xf "$tarball" -C "$TOOLS_DIR"
    [ -x "$TOOLS_DIR/bin/generate_appcast" ] || {
        echo "generate_appcast missing after extracting Sparkle tools" >&2
        exit 1
    }
    printf '%s\n' "$SPARKLE_TOOLS_SHA256" > "$stamp"
}

ensure_tools

WORK="$(mktemp -d "${TMPDIR:-/tmp}/emmaus-appcast.XXXXXX")"
trap 'rm -rf "$WORK"' EXIT

if [ -f "dist/$DMG_NAME" ]; then
    cp "dist/$DMG_NAME" "$WORK/"
else
    echo "dist/$DMG_NAME is missing; downloading it from the v$VERSION release..." >&2
    gh release download "v$VERSION" --repo helioryn/emmaus \
        --pattern "$DMG_NAME" --dir "$WORK"
    gh release download "v$VERSION" --repo helioryn/emmaus \
        --pattern "SHA256SUMS-$VERSION.txt" --dir "$WORK"
    SUMS="$WORK/SHA256SUMS-$VERSION.txt"
    [ -f "$SUMS" ] || {
        echo "release v$VERSION has no SHA256SUMS-$VERSION.txt; refusing an unverified DMG" >&2
        exit 1
    }
    EXPECTED="$(awk -v name="$DMG_NAME" '$2 == name || $2 == "*" name { print $1; exit }' "$SUMS")"
    [ -n "$EXPECTED" ] || {
        echo "SHA256SUMS-$VERSION.txt does not list $DMG_NAME" >&2
        exit 1
    }
    ACTUAL="$(sha256 "$WORK/$DMG_NAME")"
    if [ "$ACTUAL" != "$EXPECTED" ]; then
        echo "DMG checksum mismatch: expected $EXPECTED, got $ACTUAL" >&2
        exit 1
    fi
fi

echo "Generating appcast for $VERSION..."
"$TOOLS_DIR/bin/generate_appcast" \
    --download-url-prefix "https://github.com/helioryn/emmaus/releases/download/v$VERSION/" \
    --maximum-versions 0 \
    "$WORK"

FEED="$WORK/appcast.xml"
[ -f "$FEED" ] || { echo "generate_appcast did not write appcast.xml" >&2; exit 1; }
grep -q "sparkle:shortVersionString>$VERSION<" "$FEED" || {
    echo "generated feed does not contain $VERSION" >&2
    exit 1
}
grep -q "sparkle-signatures:" "$FEED" || {
    echo "generated feed is not signed; check SURequireSignedFeed in the app" >&2
    exit 1
}

if [ "$DRY_RUN" = "1" ]; then
    echo "Dry run: generated $FEED (not published)."
    exit 0
fi

SHA="$(gh api "repos/$WEB_REPO/contents/public/appcast.xml" --jq .sha)"
CONTENT="$(base64 -i "$FEED" | tr -d '\n')"
gh api -X PUT "repos/$WEB_REPO/contents/public/appcast.xml" \
    -f message="Update Emmaus appcast for $VERSION" \
    -f content="$CONTENT" \
    -f sha="$SHA" \
    -f branch=main \
    --jq '"Published appcast commit " + .commit.sha'

# forge-0 deploys the site to Cloudflare; give it a few minutes to reach the edge.
for _ in $(seq 1 36); do
    if curl -fsS -m 20 "$FEED_URL" | grep -q "sparkle:shortVersionString>$VERSION<"; then
        echo "Live feed now carries $VERSION: $FEED_URL"
        exit 0
    fi
    sleep 5
done

echo "Published, but $FEED_URL has not updated after 3 minutes." >&2
echo "Check the forge-0 deploy for $WEB_REPO (Cloudflare Pages)." >&2
exit 1
