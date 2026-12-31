#!/bin/sh
# Pre-commit = Forge-0 check-in gate (cached CI, seconds). Local only.
set -eu
ROOT="$(cd "$(dirname "$0")/.." && pwd)"; cd "$ROOT"
HOOK=".git/hooks/pre-commit"
if [ -e "$HOOK" ] && ! grep -q 'forge.*gate checkin' "$HOOK"; then
  echo "install-hooks: existing pre-commit hook not ours — left alone" >&2; exit 1
fi
cat > "$HOOK" <<'HOOK'
#!/bin/sh
exec sh "$(git rev-parse --show-toplevel)/scripts/forge" gate checkin --staged
HOOK
chmod +x "$HOOK" 2>/dev/null || true
echo "installed $HOOK. Bypass once: git commit --no-verify"
