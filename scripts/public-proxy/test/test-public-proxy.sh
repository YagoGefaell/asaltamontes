#!/usr/bin/env bash
# T07c1 / BUG-041: Caddy (tls internal) in front of nginx, on a throwaway test stack.
# Checks over HTTPS: HTTP->HTTPS redirect and HSTS, login, refresh with a Secure cookie, STOMP over WebSocket, photo
# upload and download, independent rate limit counters for two client IPs, and that a fake X-Forwarded-For is ignored.
#
# Run from the repo root:  bash scripts/public-proxy/test/test-public-proxy.sh
# Needs Docker and ~1.5 GB of free RAM (it builds and starts the whole stack). Never touches the deployed stack:
# own compose project (default asaltamontes-dev-proxy), own container names and no host ports but Caddy's 18080/18443.
# KEEP=1 leaves the stack up at the end (bring it down with: docker compose -p <project> ... down -v).
set -euo pipefail
cd "$(dirname "$0")/../../.."

PROJECT=${PROJECT:-asaltamontes-dev-proxy}
DOMAIN=t07c1.test
NET=${PROJECT}_asaltamontes-net
TMP=$(mktemp -d)
CURL_IMG=curlimages/curl:8.11.1
FILES=(-f docker-compose.yml -f docker-compose.public.yml -f scripts/public-proxy/test/docker-compose.test.yml)

case "$PROJECT" in asaltamontes|asaltamontes-prod|asaltamontes_prod) echo "refusing to use the production project name"; exit 1;; esac

# Throwaway env file: everything from .env.example, with the values this test needs
grep -v -E '^(COOKIE_SECURE|CORS_ALLOWED_ORIGINS|APP_BASE_URL|REGISTRATION_MODE|FRONTEND_PORT)=' .env.example > "$TMP/env"
cat >> "$TMP/env" <<EOF
COOKIE_SECURE=true
CORS_ALLOWED_ORIGINS=https://$DOMAIN
APP_BASE_URL=https://$DOMAIN
REGISTRATION_MODE=OPEN
APP_DOMAIN=$DOMAIN
ACME_EMAIL=test@example.com
CADDY_HTTP_PORT=18080
CADDY_HTTPS_PORT=18443
EOF
dc() { docker compose -p "$PROJECT" "${FILES[@]}" --env-file "$TMP/env" "$@"; }

cleanup() {
  docker rm -f t07c1-clientA t07c1-clientB t07c1-clientF >/dev/null 2>&1 || true
  if [ "${KEEP:-0}" != 1 ]; then dc down -v --remove-orphans >/dev/null 2>&1 || true; fi
  rm -rf "$TMP"
}
trap cleanup EXIT

fail() { echo "FAIL: $*"; exit 1; }
ok() { echo "ok: $*"; }
# cl <client> <curl args>: curl from inside the test network, trusting Caddy's local CA
cl() { local c=$1; shift; docker exec "$c" curl -sS --cacert /tmp/ca.crt "$@"; }
code() { cl "$@" -o /dev/null -w '%{http_code}'; }

echo "== Free memory (MB): $(free -m | awk '/^Mem:/{print $7}') available. Starting project $PROJECT"
dc up -d --build --wait --wait-timeout 420 || { dc logs --tail 40 >&2; fail "stack did not become healthy"; }

# Caddy's local root CA, trusted by the clients
dc cp caddy:/data/caddy/pki/authorities/local/root.crt "$TMP/ca.crt" >/dev/null || fail "no Caddy root certificate"
chmod 644 "$TMP/ca.crt" # the curl image runs as a non-root user
for c in A B F; do
  docker run -d --name "t07c1-client$c" --network "$NET" --entrypoint sleep "$CURL_IMG" 3600 >/dev/null
  docker cp "$TMP/ca.crt" "t07c1-client$c:/tmp/ca.crt"
done
BASE=https://$DOMAIN
IP_A=$(docker inspect -f "{{(index .NetworkSettings.Networks \"$NET\").IPAddress}}" t07c1-clientA)
IP_B=$(docker inspect -f "{{(index .NetworkSettings.Networks \"$NET\").IPAddress}}" t07c1-clientB)
[ "$IP_A" != "$IP_B" ] || fail "clients share an IP"
echo "== client A = $IP_A, client B = $IP_B"

# 1. HTTP -> HTTPS and HSTS (once only: nginx must not add a second one)
loc=$(cl t07c1-clientF -o /dev/null -w '%{redirect_url}' "http://$DOMAIN/")
[ "$loc" = "https://$DOMAIN/" ] || fail "HTTP does not redirect to HTTPS (got '$loc')"
ok "HTTP redirects to HTTPS"
hsts=$(cl t07c1-clientF -D - -o /dev/null "$BASE/" | grep -ci '^strict-transport-security: max-age=86400')
[ "$hsts" = 1 ] || fail "expected exactly one HSTS header, found $hsts"
ok "HSTS max-age=86400, single header"
[ "$(code t07c1-clientF "$BASE/")" = 200 ] || fail "SPA not served over HTTPS"
[ "$(code t07c1-clientF "$BASE/actuator/health")" = 200 ] || fail "/actuator/health over HTTPS"

# 2. Register (OPEN in the test stack) + login + Secure refresh cookie, from client F
reg() { # username
  cl t07c1-clientF -X POST "$BASE/auth/register" -H 'Content-Type: application/json' \
    -d "{\"fullName\":\"Test Runner\",\"username\":\"$1\",\"email\":\"$1@example.com\",\"password\":\"Montana-2026-x\",\"confirmPassword\":\"Montana-2026-x\",\"acceptedTermsVersion\":\"$(grep -h 'asaltamontes.legal.terms-version' backend/src/main/resources/application.properties | cut -d= -f2)\"}" \
    -o /dev/null -w '%{http_code}'
}
[ "$(reg proxytest1)" = 201 ] || fail "register"
ok "register"
cl t07c1-clientF -X POST "$BASE/auth/login" -H 'Content-Type: application/json' -c /tmp/jar -D /tmp/login.h \
  -d '{"username":"proxytest1","password":"Montana-2026-x"}' -o /tmp/login.json
TOKEN=$(docker exec t07c1-clientF cat /tmp/login.json | sed -n 's/.*"accessToken":"\([^"]*\)".*/\1/p')
[ -n "$TOKEN" ] || fail "login returned no access token"
docker exec t07c1-clientF grep -i '^set-cookie: refreshToken' /tmp/login.h | grep -qi 'secure' || fail "refresh cookie without Secure"
ok "login, refresh cookie has Secure"
r=$(cl t07c1-clientF -X POST "$BASE/auth/refresh" -b /tmp/jar -o /dev/null -w '%{http_code}')
[ "$r" = 200 ] || fail "refresh with the cookie gave $r"
[ "$(code t07c1-clientF -X POST "$BASE/auth/refresh")" = 401 ] || fail "refresh without cookie should be 401"
ok "refresh with cookie 200, without 401"

# 3. WebSocket (STOMP) through Caddy -> nginx -> backend
docker run --rm --network "$NET" -e NODE_EXTRA_CA_CERTS=/ca.crt \
  -v "$TMP/ca.crt:/ca.crt:ro" -v "$PWD/scripts/public-proxy/test/ws-check.mjs:/ws-check.mjs:ro" \
  node:24-alpine node /ws-check.mjs "wss://$DOMAIN/ws-asaltamontes" "$TOKEN" | grep -q CONNECTED || fail "STOMP CONNECT over wss"
ok "WebSocket: STOMP CONNECTED over wss"

# 4. Photo upload (generated 64x64 PNG; the backend re-encodes it) and download of the signed URL
python3 - "$TMP/photo.png" <<'PY'
import struct, sys, zlib
w = h = 64
raw = b''.join(b'\x00' + b''.join(bytes([(x * 4) % 256, (y * 4) % 256, 128]) for x in range(w)) for y in range(h))
def chunk(t, d): return struct.pack('>I', len(d)) + t + d + struct.pack('>I', zlib.crc32(t + d) & 0xffffffff)
open(sys.argv[1], 'wb').write(b'\x89PNG\r\n\x1a\n' + chunk(b'IHDR', struct.pack('>IIBBBBB', w, h, 8, 2, 0, 0, 0)) + chunk(b'IDAT', zlib.compress(raw)) + chunk(b'IEND', b''))
PY
docker cp "$TMP/photo.png" t07c1-clientF:/tmp/photo.png
cl t07c1-clientF -X POST "$BASE/api/media" -H "Authorization: Bearer $TOKEN" -F purpose=POST_IMAGE -F file=@/tmp/photo.png -o /tmp/media.json -w '%{http_code}' | grep -q 201 || fail "photo upload"
URL=$(docker exec t07c1-clientF sed -n 's/.*"large":"\([^"]*\)".*/\1/p' /tmp/media.json | sed 's/\\u0026/\&/g;s/&amp;/\&/g')
[ -n "$URL" ] || fail "upload answer without large URL: $(docker exec t07c1-clientF cat /tmp/media.json)"
case "$URL" in http*) ;; *) URL=$BASE$URL;; esac
[ "$(code t07c1-clientF "$URL")" = 200 ] || fail "signed photo URL not served ($URL)"
[ "$(code t07c1-clientF "$BASE/media/post-image/nope.jpg")" != 200 ] || fail "unsigned private photo served"
[ "$(code t07c1-clientF "$BASE/media/event-photo/nope.jpg")" != 200 ] || fail "unsigned event photo served"
ok "photo upload and signed download"

# 5. Rate limit: independent per client IP; a fake X-Forwarded-For changes nothing
login_bad() { # client username [extra curl args]
  local c=$1 u=$2; shift 2
  code "$c" -X POST "$BASE/auth/login" -H 'Content-Type: application/json' -d "{\"username\":\"$u\",\"password\":\"wrong-password\"}" "$@"
}
limited=""
for i in 1 2 3 4 5 6 7; do
  c=$(login_bad t07c1-clientA "nouser$i")
  if [ "$c" = 429 ]; then limited=$i; break; fi
  [ "$c" = 401 ] || fail "client A attempt $i: expected 401, got $c"
done
[ -n "$limited" ] && [ "$limited" -le 6 ] || fail "client A never got 429 (5 logins/min per IP)"
ok "client A ($IP_A) limited at attempt $limited"
c=$(login_bad t07c1-clientB "nouserB1"); [ "$c" = 401 ] || fail "client B must have its own counter (got $c)"
ok "client B ($IP_B) not affected: independent counter"
c=$(login_bad t07c1-clientB "nouserB2" -H "X-Forwarded-For: $IP_A"); [ "$c" = 401 ] || fail "B spoofing A's IP got $c (the header must be ignored)"
ok "B sending X-Forwarded-For: $IP_A is still counted as B"
c=$(login_bad t07c1-clientA "nouserA9" -H "X-Forwarded-For: 203.0.113.9"); [ "$c" = 429 ] || fail "A escaped its limit with a fake X-Forwarded-For (got $c)"
ok "A sending a fake X-Forwarded-For stays limited"
docker logs t07c1-frontend 2>&1 | grep -q "^$IP_A " || fail "nginx access log does not show A's real IP"
if docker logs t07c1-frontend 2>&1 | grep -q '^203\.0\.113\.9 '; then fail "fake IP reached nginx's view"; fi
ok "nginx sees the real client IPs (realip), never the fake one"

echo "ALL OK"
