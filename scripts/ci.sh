#!/bin/sh
# Ingram-0 CI via Forge-0 (vendored scripts/forge + forge.conf).
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
exec sh "$ROOT/scripts/forge" ci "$@"
