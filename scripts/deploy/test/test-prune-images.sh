#!/usr/bin/env bash
# T47b: test of scripts/deploy/prune-images.sh with throwaway images of a fake repository (example.invalid/...).
# It never touches the app images. Needs Docker and a local image of postgres:17-alpine (or any base: BASE=...).
# Run from the repo root:  bash scripts/deploy/test/test-prune-images.sh
set -euo pipefail
cd "$(dirname "$0")/../../.."

BASE=${BASE:-postgres:17-alpine}
REPO=example.invalid/prune-test/app
export IMAGE_REPOS=$REPO
fail() { echo "FAIL: $*"; exit 1; }
ok() { echo "ok: $*"; }
tags() { docker image ls "$REPO" --format '{{.Tag}}' | sort -V | tr '\n' ' '; }
cleanup() { docker image ls "$REPO" --format '{{.Repository}}:{{.Tag}}' | xargs -r docker rmi -f >/dev/null 2>&1 || true; }
trap cleanup EXIT
cleanup

# Five versions, each a different image (an empty layer with a label), two of them also tagged with a short SHA
for v in 1.0.9 1.0.10 1.1.0 1.2.0 1.10.0; do
  printf 'FROM %s\nLABEL t47b.version=%s\n' "$BASE" "$v" | docker build -q -t "$REPO:v$v" - >/dev/null
done
docker tag "$REPO:v1.0.9" "$REPO:abc1234"
docker tag "$REPO:v1.0.10" "$REPO:def5678"
docker tag "$REPO:v1.10.0" "$REPO:local-sha"

out=$(bash scripts/deploy/prune-images.sh --dry-run) || fail "dry run failed"
before=$(tags)
echo "$out" | grep -q "docker rmi $REPO:v1.0.9" || fail "dry run does not list v1.0.9: $out"
[ "$(tags)" = "$before" ] || fail "dry run removed something"
ok "dry run lists the old versions and removes nothing"

bash scripts/deploy/prune-images.sh >/dev/null || fail "prune failed"
expected=$(printf '%s\n' v1.1.0 v1.2.0 v1.10.0 local-sha | sort -V | tr '\n' ' ')
[ "$(tags)" = "$expected" ] || fail "after pruning: '$(tags)', expected '$expected' (3 newest versions, numeric order, SHA tags of removed ones gone)"
ok "keeps the 3 newest versions (v1.10.0 is newer than v1.2.0) and removes the SHA tags of the old ones"

APP_VERSION=v1.1.0 bash scripts/deploy/prune-images.sh --keep 1 >/dev/null || fail "prune --keep 1 failed"
expected=$(printf '%s\n' v1.1.0 v1.10.0 local-sha | sort -V | tr '\n' ' ')
[ "$(tags)" = "$expected" ] || fail "with --keep 1 and APP_VERSION=v1.1.0: '$(tags)', expected '$expected'"
ok "APP_VERSION is never removed"

if bash scripts/deploy/prune-images.sh --keep 0 2>/dev/null; then fail "--keep 0 should be refused"; fi
ok "--keep 0 refused"

echo "ALL OK"
