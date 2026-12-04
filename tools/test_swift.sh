#!/bin/bash
# Runs the Swift test suite with Sparkle linked. XCTest needs full Xcode; the
# Command Line Tools can build the app but not run these tests.
set -euo pipefail
cd "$(dirname "$0")/.."
SPARKLE_DIR="$(bash tools/ensure_sparkle.sh)"
DYLD_FRAMEWORK_PATH="$SPARKLE_DIR" swift test \
  -Xswiftc -F -Xswiftc "$SPARKLE_DIR" \
  -Xlinker -F -Xlinker "$SPARKLE_DIR" \
  -Xlinker -framework -Xlinker Sparkle \
  -Xlinker -rpath -Xlinker "@executable_path/../Frameworks" \
  -Xlinker -rpath -Xlinker "$SPARKLE_DIR"
