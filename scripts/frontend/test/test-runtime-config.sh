#!/usr/bin/env bash
# T47a: test of frontend/docker/40-runtime-config.sh (the nginx entrypoint hook that writes /config.js). No Docker:
# it runs the script against temporary directories, so it is safe on the shared server and in CI.
# Run from the repo root:  bash scripts/frontend/test/test-runtime-config.sh
set -euo pipefail
cd "$(dirname "$0")/../../.."
SCRIPT=$PWD/frontend/docker/40-runtime-config.sh
KILL=$PWD/frontend/docker/sw-kill.js
TMP=$(mktemp -d)
trap 'rm -rf "$TMP"' EXIT
fail() { echo "FAIL: $*"; exit 1; }
ok() { echo "ok: $*"; }

new_dirs() { # fresh html + runtime dirs with a "built" sw.js
  rm -rf "$TMP/html" "$TMP/rt"; mkdir -p "$TMP/html" "$TMP/rt"
  echo "// built sw" > "$TMP/html/sw.js"
  cp "$KILL" "$TMP/rt/sw-kill.js"
}
run() { env -i PATH="$PATH" HTML_DIR="$TMP/html" RUNTIME_DIR="$TMP/rt" "$@" sh "$SCRIPT" >"$TMP/out" 2>"$TMP/err"; }
# Evaluate the generated file as JavaScript and print the value of a key
value() { node -e "global.window={};require('$TMP/html/config.js');process.stdout.write(String(window.__APP_CONFIG__['$1']))"; }

# 1. No variables: valid file, empty id, both flags false
new_dirs; run
[ "$(value googleClientId)" = "" ] || fail "empty id expected"
[ "$(value pwaDisabled)" = "false" ] && [ "$(value pwaKillSwitch)" = "false" ] || fail "flags must default to false"
cmp -s "$TMP/html/sw.js" <(echo "// built sw") || fail "sw.js must stay untouched without the kill switch"
ok "without variables"

# 2. All variables
new_dirs; run GOOGLE_CLIENT_ID=123-abc_X.apps.googleusercontent.com PWA_DISABLED=true
[ "$(value googleClientId)" = "123-abc_X.apps.googleusercontent.com" ] || fail "client id not written"
[ "$(value pwaDisabled)" = "true" ] || fail "pwaDisabled not written"
ok "with variables"

# 3. Injection attempts are ignored, and the file is still valid JavaScript
new_dirs; run 'GOOGLE_CLIENT_ID=x"};alert(1);//' 'PWA_DISABLED=true";alert(1);"'
[ "$(value googleClientId)" = "" ] || fail "an id with quotes must be refused"
[ "$(value pwaDisabled)" = "false" ] || fail "a non boolean flag must be refused"
grep -q alert "$TMP/html/config.js" && fail "the payload reached config.js"
grep -q "unexpected characters" "$TMP/err" || fail "a warning was expected"
ok "invalid values are refused"

# 4. Kill switch swaps sw.js and removing it puts the built one back (restart keeps the container filesystem)
new_dirs; run PWA_KILL_SWITCH=true
[ "$(value pwaKillSwitch)" = "true" ] || fail "pwaKillSwitch not written"
cmp -s "$TMP/html/sw.js" "$KILL" || fail "sw.js must be the kill-switch worker"
run
cmp -s "$TMP/html/sw.js" <(echo "// built sw") || fail "the built sw.js must come back without the kill switch"
ok "kill switch is reversible"

# 5. Running twice is idempotent and leaves no temp files
new_dirs; run GOOGLE_CLIENT_ID=a; run GOOGLE_CLIENT_ID=b
[ "$(value googleClientId)" = "b" ] || fail "the second start must overwrite the config"
[ -z "$(find "$TMP/html" -name '.config.js.*')" ] || fail "temporary files left behind"
ok "idempotent"

# 6. The generated file does not depend on anything but its own variables (no secret leaks in)
new_dirs; run GOOGLE_CLIENT_SECRET=very-secret JWT_SECRET=also-secret
grep -qE 'very-secret|also-secret' "$TMP/html/config.js" && fail "unrelated variables leaked"
ok "no other variable is written"

# 7. Sentry (T27c): valid values are written, the DSN is optional
new_dirs; run SENTRY_FRONTEND_DSN=https://abc123@o1.ingest.de.sentry.io/456 SENTRY_ENVIRONMENT=staging SENTRY_RELEASE=v1.2.3
[ "$(value sentryDsn)" = "https://abc123@o1.ingest.de.sentry.io/456" ] || fail "sentry DSN not written"
[ "$(value sentryEnvironment)" = "staging" ] && [ "$(value sentryRelease)" = "v1.2.3" ] || fail "environment/release not written"
grep -q "sentry=on" "$TMP/out" || fail "the log must say sentry=on (and never print the DSN)"
grep -q abc123 "$TMP/out" && fail "the DSN must not be logged"
new_dirs; run
[ "$(value sentryDsn)" = "" ] && [ "$(value sentryEnvironment)" = "" ] && [ "$(value sentryRelease)" = "" ] || fail "sentry must default to empty"
grep -q "sentry=off" "$TMP/out" || fail "the log must say sentry=off"
new_dirs; run SENTRY_RELEASE=local
[ "$(value sentryRelease)" = "local" ] || fail "release local"
ok "sentry values"

# 8. Sentry: anything that is not a plain https DSN / plain name is refused, and the file stays valid JavaScript
for bad in 'http://abc@o1.ingest.de.sentry.io/456' 'https://o1.ingest.de.sentry.io/456' 'https://a@h/x' 'https://a@h/1"};alert(1);//' \
           'https://a@h/1 2' 'javascript:alert(1)' 'https://a@h/1</script>' 'https://a@h/1?x=1'; do
  new_dirs; run "SENTRY_FRONTEND_DSN=$bad"
  [ "$(value sentryDsn)" = "" ] || fail "DSN must be refused: $bad"
  grep -q alert "$TMP/html/config.js" && fail "the payload reached config.js: $bad"
done
new_dirs; run 'SENTRY_ENVIRONMENT=a b' 'SENTRY_RELEASE=v1";alert(1);"'
[ "$(value sentryEnvironment)" = "" ] && [ "$(value sentryRelease)" = "" ] || fail "invalid environment/release must be refused"
grep -q alert "$TMP/html/config.js" && fail "the payload reached config.js"
new_dirs; run SENTRY_ENVIRONMENT=$(printf 'a%.0s' $(seq 1 65))
[ "$(value sentryEnvironment)" = "" ] || fail "a name over 64 characters must be refused"
ok "invalid sentry values are refused"

echo "All runtime-config tests passed"
