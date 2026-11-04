#!/usr/bin/env bash
# T07c2: test of scripts/deploy/deploy-public.sh on a throwaway stack (compose project asaltamontes-dev-deploy, Caddy in
# `tls internal`, own container names, no host ports but Caddy's 18081/18444). Never touches the deployed stack.
# It builds a local "origin" and a clone from the current working tree, so it needs no network for git.
#
# Run from the repo root:  bash scripts/deploy/test/test-deploy-public.sh   (needs Docker and ~1.5 GB free RAM)
# Checks: missing env file, dirty tree and wrong branch fail with a clear message; --dry-run changes nothing; a real
# deploy (first deploy: no backup possible); a failing HTTPS smoke test fails the script; a second deploy pulls a new
# commit, takes the pre-deploy backup and passes both smoke tests; deploying a previous commit works.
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
git -C "$TMP/seed" push -q origin main
git clone -q "$TMP/origin.git" "$TMP/deploy"
FIRST=$(git -C "$TMP/deploy" rev-parse HEAD)
echo "incoming change" > "$TMP/seed/incoming.txt"
git -C "$TMP/seed" add incoming.txt
git -C "$TMP/seed" -c user.name=t -c user.email=t@example.com commit -q -m "feat: a change that will come in"
git -C "$TMP/seed" push -q origin main

cd "$TMP/deploy"
DEPLOY=scripts/deploy/deploy-public.sh
export EXTRA_COMPOSE_FILE=scripts/public-proxy/test/docker-compose.test.yml
export PUBLIC_BASE_URL=https://$DOMAIN:18444
export SKIP_CLEANUP=1 # the test machine also runs other stacks: never prune its images

# 1. Clear failures
out=$(ENV_FILE=$TMP/nope.env bash $DEPLOY 2>&1) && fail "should fail without the variables file"
echo "$out" | grep -q "variables file" || fail "unclear message for a missing env file: $out"
ok "missing env file: clear message"
echo x > dirty.txt
out=$(ENV_FILE=$TMP/env bash $DEPLOY 2>&1) && fail "should fail with a dirty tree"
echo "$out" | grep -q "uncommitted changes" || fail "unclear message for a dirty tree: $out"
rm dirty.txt
ok "dirty tree: clear message"
git checkout -q -b other
out=$(ENV_FILE=$TMP/env bash $DEPLOY 2>&1) && fail "should fail outside main"
echo "$out" | grep -q "not on main" || fail "unclear message for the wrong branch: $out"
git checkout -q main
ok "wrong branch: clear message"

# 2. Dry run: shows the incoming commits, changes nothing
out=$(ENV_FILE=$TMP/env bash $DEPLOY --dry-run 2>&1) || { echo "$out"; fail "dry run failed"; }
echo "$out" | grep -q "a change that will come in" || fail "dry run does not list the incoming commit"
[ "$(git rev-parse HEAD)" = "$FIRST" ] || fail "dry run moved HEAD"
[ -z "$(docker ps -aq -f label=com.docker.compose.project="$PROJECT")" ] || fail "dry run created containers"
ok "dry run: lists the incoming commits, HEAD and containers untouched"

# 3. Real first deploy. The CA does not exist yet, so the HTTPS smoke test skips verification (-k) this time
echo "== free RAM (MB): $(free -m | awk '/^Mem:/{print $7}')"
export PUBLIC_CURL_OPTS="-k --resolve $DOMAIN:18444:127.0.0.1"
ENV_FILE=$TMP/env bash $DEPLOY 2>&1 | tee "$TMP/run1.log" || fail "first deploy failed"
grep -q "no backup taken" "$TMP/run1.log" || fail "first deploy should say no backup was possible"
[ "$(git rev-parse HEAD)" != "$FIRST" ] || fail "the incoming commit was not pulled"
ok "first deploy done, incoming commit pulled, both smoke tests passed"

# 4. HTTPS smoke test fails clearly when the certificate is not trusted (no -k, no CA)
export PUBLIC_CURL_OPTS="--resolve $DOMAIN:18444:127.0.0.1"
out=$(ENV_FILE=$TMP/env bash $DEPLOY 2>&1) && fail "should fail when the certificate is not trusted"
echo "$out" | grep -q "over HTTPS failed" || fail "unclear message for the HTTPS smoke test: $out"
ok "untrusted certificate: the script fails with a clear message and shows the state"

# 5. Second deploy with another incoming commit: backup before, trusted CA this time
docker compose --env-file "$TMP/env" -f docker-compose.yml -f docker-compose.public.yml -f "$EXTRA_COMPOSE_FILE" \
  cp caddy:/data/caddy/pki/authorities/local/root.crt "$TMP/ca.crt" >/dev/null
echo "second change" > "$TMP/seed/second.txt"
git -C "$TMP/seed" add second.txt
git -C "$TMP/seed" -c user.name=t -c user.email=t@example.com commit -q -m "feat: second change"
git -C "$TMP/seed" push -q origin main
export PUBLIC_CURL_OPTS="--cacert $TMP/ca.crt --resolve $DOMAIN:18444:127.0.0.1"
ENV_FILE=$TMP/env bash $DEPLOY 2>&1 | tee "$TMP/run2.log" || fail "second deploy failed"
grep -q "second change" "$TMP/run2.log" || fail "second deploy does not list the incoming commit"
grep -q "saved /backups/predeploy/pre-deploy-" "$TMP/run2.log" || fail "no pre-deploy backup"
ok "second deploy: backup taken before, certificate verified with the local CA"

# 6. Back to a previous version
ENV_FILE=$TMP/env bash $DEPLOY "$FIRST" 2>&1 | tail -3 || fail "deploy of a previous commit failed"
[ "$(git rev-parse HEAD)" = "$FIRST" ] || fail "did not check out the previous commit"
ok "deploy of a previous commit (detached HEAD)"

echo "ALL OK"
