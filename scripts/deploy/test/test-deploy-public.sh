#!/usr/bin/env bash
# T07c2: test of scripts/deploy/deploy-public.sh on a throwaway stack (compose project asaltamontes-dev-deploy, Caddy in
# `tls internal`, own container names, no host ports but Caddy's 18081/18444). Never touches the deployed stack.
# It builds a local "origin" and a clone from the current working tree, so it needs no network for git.
#
# Run from the repo root:  bash scripts/deploy/test/test-deploy-public.sh   (needs Docker and ~1.5 GB free RAM)
# Checks: missing env file, dirty tree and an invalid or unknown version fail with a clear message; --dry-run changes nothing; a real
# deploy (first deploy: no backup possible); a failing HTTPS smoke test fails the script; a second deploy pulls a new
# release, takes the pre-deploy backup and passes both smoke tests; deploying a previous version (rollback) works.
# T47b: the script deploys images by version and never builds. CI has not published anything for these throwaway
# versions, so the test builds the images once, tags them as v0.0.1..v0.0.3 locally and the script finds them already
# present (`pull --policy missing`). A version that does not exist anywhere must fail before changing anything.
set -euo pipefail
cd "$(dirname "$0")/../../.."
SRC=$PWD

PROJECT=${PROJECT:-asaltamontes-dev-deploy}
DOMAIN=t07c1.test
TMP=$(mktemp -d)
export COMPOSE_PROJECT_NAME=$PROJECT
fail() { echo "FAIL: $*"; exit 1; }
ok() { echo "ok: $*"; }

grep -v -E '^(COOKIE_SECURE|CORS_ALLOWED_ORIGINS|APP_BASE_URL|REGISTRATION_MODE|FRONTEND_PORT)=' .env.example > "$TMP/env"
cat >> "$TMP/env" <<EOF
COOKIE_SECURE=true
CORS_ALLOWED_ORIGINS=https://$DOMAIN
APP_BASE_URL=https://$DOMAIN
REGISTRATION_MODE=OPEN
APP_DOMAIN=$DOMAIN
ACME_EMAIL=test@example.com
CADDY_HTTP_PORT=18081
CADDY_HTTPS_PORT=18444
EOF
chmod 600 "$TMP/env"

cleanup() {
  if [ -d "$TMP/deploy" ] && [ "${KEEP:-0}" != 1 ]; then
    (cd "$TMP/deploy" && docker compose --env-file "$TMP/env" -f docker-compose.yml -f docker-compose.public.yml \
      -f scripts/public-proxy/test/docker-compose.test.yml down -v --remove-orphans >/dev/null 2>&1) || true
  fi
  rm -rf "$TMP"
}
trap cleanup EXIT

# Local origin + seed + clone, from the current working tree
git init -q --bare -b main "$TMP/origin.git"
git init -q -b main "$TMP/seed"
git -C "$SRC" ls-files -co --exclude-standard -z | tar --null -T - -cf - | tar -xf - -C "$TMP/seed"
git -C "$TMP/seed" -c user.name=t -c user.email=t@example.com add -A
git -C "$TMP/seed" -c user.name=t -c user.email=t@example.com commit -q -m "seed"
git -C "$TMP/seed" remote add origin "$TMP/origin.git"
git -C "$TMP/seed" tag v0.0.1
git -C "$TMP/seed" push -q origin main v0.0.1
git clone -q "$TMP/origin.git" "$TMP/deploy"
FIRST=$(git -C "$TMP/deploy" rev-parse HEAD)
echo "incoming change" > "$TMP/seed/incoming.txt"
git -C "$TMP/seed" add incoming.txt
git -C "$TMP/seed" -c user.name=t -c user.email=t@example.com commit -q -m "feat: a change that will come in"
git -C "$TMP/seed" tag v0.0.2
git -C "$TMP/seed" push -q origin main v0.0.2

cd "$TMP/deploy"
DEPLOY=scripts/deploy/deploy-public.sh
export EXTRA_COMPOSE_FILE=scripts/public-proxy/test/docker-compose.test.yml
export PUBLIC_BASE_URL=https://$DOMAIN:18444
export SKIP_CLEANUP=1 # the test machine also runs other stacks: never prune its images

# Images: one real build, the other versions are tags of the same image
REPO_IMG=ghcr.io/yagogefaell/asaltamontes
APP_VERSION=v0.0.1 docker compose --env-file "$TMP/env" -f docker-compose.yml build backend frontend
for v in v0.0.2 v0.0.3; do
  for svc in backend frontend; do docker tag "$REPO_IMG-$svc:v0.0.1" "$REPO_IMG-$svc:$v"; done
done
cleanup_images() { for v in v0.0.1 v0.0.2 v0.0.3; do for svc in backend frontend; do docker rmi "$REPO_IMG-$svc:$v" >/dev/null 2>&1 || true; done; done; }
trap 'cleanup; cleanup_images' EXIT

# 1. Clear failures
out=$(ENV_FILE=$TMP/nope.env bash $DEPLOY 2>&1) && fail "should fail without the variables file"
echo "$out" | grep -q "variables file" || fail "unclear message for a missing env file: $out"
ok "missing env file: clear message"
echo x > dirty.txt
out=$(ENV_FILE=$TMP/env bash $DEPLOY v0.0.1 2>&1) && fail "should fail with a dirty tree"
echo "$out" | grep -q "uncommitted changes" || fail "unclear message for a dirty tree: $out"
rm dirty.txt
ok "dirty tree: clear message"
for bad in main abc1234 1.2.3 v1.2; do
  out=$(ENV_FILE=$TMP/env bash $DEPLOY "$bad" 2>&1) && fail "should refuse '$bad' as a version"
  echo "$out" | grep -q "not a release version" || fail "unclear message for '$bad': $out"
done
ok "only vX.Y.Z is accepted (not a branch, a commit or a bare number)"
out=$(ENV_FILE=$TMP/env bash $DEPLOY v9.9.9 2>&1) && fail "should fail for a version that is not a tag"
echo "$out" | grep -q "not a release tag" || fail "unclear message for an unknown version: $out"
ok "unknown version: clear message"
git tag v9.9.9 # a tag whose images exist nowhere: the pull fails and nothing is changed
out=$(ENV_FILE=$TMP/env bash $DEPLOY v9.9.9 2>&1) && fail "should fail when the images cannot be pulled"
echo "$out" | grep -q "could not pull the v9.9.9 images" || fail "unclear message for a missing image: $out"
[ -z "$(docker ps -aq -f label=com.docker.compose.project="$PROJECT")" ] || fail "a failed pull created containers"
git tag -d v9.9.9 >/dev/null
ok "images that cannot be pulled: the script stops before changing anything"

# 2. Dry run: names the version, changes nothing
out=$(ENV_FILE=$TMP/env bash $DEPLOY --dry-run v0.0.2 2>&1) || { echo "$out"; fail "dry run failed"; }
echo "$out" | grep -q "Deploying v0.0.2" || fail "dry run does not name the version: $out"
echo "$out" | grep -q "dry-run.*pull" || fail "dry run does not show the pull"
[ "$(git rev-parse HEAD)" = "$FIRST" ] || fail "dry run moved HEAD"
[ -z "$(docker ps -aq -f label=com.docker.compose.project="$PROJECT")" ] || fail "dry run created containers"
ok "dry run: names the version, HEAD and containers untouched"

# 3. Real first deploy of v0.0.1 (no version given would pick the newest tag, v0.0.2: checked in step 5).
# The CA does not exist yet, so the HTTPS smoke test skips verification (-k) this time
echo "== free RAM (MB): $(free -m | awk '/^Mem:/{print $7}')"
export PUBLIC_CURL_OPTS="-k --resolve $DOMAIN:18444:127.0.0.1"
ENV_FILE=$TMP/env bash $DEPLOY v0.0.1 2>&1 | tee "$TMP/run1.log" || fail "first deploy failed"
grep -q "no backup taken" "$TMP/run1.log" || fail "first deploy should say no backup was possible"
backend_image=$(docker compose --env-file "$TMP/env" -f docker-compose.yml -f docker-compose.public.yml -f "$EXTRA_COMPOSE_FILE" \
  ps backend --format '{{.Image}}')
[ "$backend_image" = "$REPO_IMG-backend:v0.0.1" ] || fail "the backend runs '$backend_image', expected v0.0.1"
ok "first deploy done with v0.0.1, both smoke tests passed"

# 4. HTTPS smoke test fails clearly when the certificate is not trusted (no -k, no CA)
export PUBLIC_CURL_OPTS="--resolve $DOMAIN:18444:127.0.0.1"
out=$(ENV_FILE=$TMP/env bash $DEPLOY v0.0.1 2>&1) && fail "should fail when the certificate is not trusted"
echo "$out" | grep -q "over HTTPS failed" || fail "unclear message for the HTTPS smoke test: $out"
echo "$out" | grep -q "To go back: scripts/deploy/deploy-public.sh v0.0.1" || fail "the failure does not say how to go back: $out"
ok "untrusted certificate: the script fails with a clear message, shows the state and how to go back"

# 5. No version given: the newest release (v0.0.3 is published now), backup before, trusted CA this time
docker compose --env-file "$TMP/env" -f docker-compose.yml -f docker-compose.public.yml -f "$EXTRA_COMPOSE_FILE" \
  cp caddy:/data/caddy/pki/authorities/local/root.crt "$TMP/ca.crt" >/dev/null
echo "second change" > "$TMP/seed/second.txt"
git -C "$TMP/seed" add second.txt
git -C "$TMP/seed" -c user.name=t -c user.email=t@example.com commit -q -m "feat: second change"
git -C "$TMP/seed" tag v0.0.3
git -C "$TMP/seed" push -q origin main v0.0.3
export PUBLIC_CURL_OPTS="--cacert $TMP/ca.crt --resolve $DOMAIN:18444:127.0.0.1"
ENV_FILE=$TMP/env bash $DEPLOY 2>&1 | tee "$TMP/run2.log" || fail "second deploy failed"
grep -q "the newest release is v0.0.3" "$TMP/run2.log" || fail "without a version it should pick v0.0.3"
grep -q "saved /backups/predeploy/pre-deploy-" "$TMP/run2.log" || fail "no pre-deploy backup"
backend_image=$(docker compose --env-file "$TMP/env" -f docker-compose.yml -f docker-compose.public.yml -f "$EXTRA_COMPOSE_FILE" \
  ps backend --format '{{.Image}}')
[ "$backend_image" = "$REPO_IMG-backend:v0.0.3" ] || fail "the backend runs '$backend_image', expected v0.0.3"
ok "no argument deploys the newest release; backup taken before; certificate verified with the local CA"

# 6. Rollback = deploy the previous version (still on disk: no network needed)
ENV_FILE=$TMP/env bash $DEPLOY v0.0.1 2>&1 | tail -3 || fail "rollback to v0.0.1 failed"
[ "$(git rev-parse HEAD)" = "$FIRST" ] || fail "did not check out the tag of the previous version"
backend_image=$(docker compose --env-file "$TMP/env" -f docker-compose.yml -f docker-compose.public.yml -f "$EXTRA_COMPOSE_FILE" \
  ps backend --format '{{.Image}}')
[ "$backend_image" = "$REPO_IMG-backend:v0.0.1" ] || fail "after the rollback the backend runs '$backend_image', expected v0.0.1"
ok "rollback to the previous version (compose files of that tag, its images)"

echo "ALL OK"
