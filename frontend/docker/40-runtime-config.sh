#!/bin/sh
# T47a: runs when the nginx container starts (the official image executes /docker-entrypoint.d/*.sh).
# Writes /config.js from the environment so ONE image serves different environments (Pi, VPS):
#   GOOGLE_CLIENT_ID  public OAuth client id (not a secret). Empty/absent: the app uses its build-time value or hides Google login.
#   PWA_DISABLED      "true": the app does not register the service worker.
#   PWA_KILL_SWITCH   "true": sw.js is replaced by a worker that clears the caches and unregisters itself.
# Values are validated, never interpolated blindly: an invalid one is ignored with a warning (fail closed).
set -eu

HTML_DIR=${HTML_DIR:-/usr/share/nginx/html}
RUNTIME_DIR=${RUNTIME_DIR:-/opt/runtime}
CONFIG="$HTML_DIR/config.js"

warn() { echo "runtime-config: $*" >&2; }

bool() { # name, value -> "true" | "false"
  case "$2" in
    true) echo true ;;
    ''|false) echo false ;;
    *) warn "$1 must be true or false, got an invalid value: ignored" ; echo false ;;
  esac
}

google_client_id=${GOOGLE_CLIENT_ID:-}
# Google client ids are like 123-abc.apps.googleusercontent.com. Anything else (quotes, spaces, </script>) is refused.
case "$google_client_id" in
  *[!A-Za-z0-9._-]*) warn "GOOGLE_CLIENT_ID has unexpected characters: ignored"; google_client_id='' ;;
esac
pwa_disabled=$(bool PWA_DISABLED "${PWA_DISABLED:-}")
pwa_kill_switch=$(bool PWA_KILL_SWITCH "${PWA_KILL_SWITCH:-}")

tmp=$(mktemp "$HTML_DIR/.config.js.XXXXXX")
cat > "$tmp" <<EOF
// Generated at container start (T47a). Do not edit.
window.__APP_CONFIG__ = {
  googleClientId: "$google_client_id",
  pwaDisabled: "$pwa_disabled",
  pwaKillSwitch: "$pwa_kill_switch"
};
EOF
chmod 644 "$tmp"
mv "$tmp" "$CONFIG"

# Kill switch at runtime: the built sw.js is kept aside once, and put back when the variable is removed
# (a plain `docker restart` keeps the container filesystem, so the swap must be reversible).
if [ -f "$HTML_DIR/sw.js" ] && [ ! -f "$RUNTIME_DIR/sw.orig.js" ]; then
  cp "$HTML_DIR/sw.js" "$RUNTIME_DIR/sw.orig.js"
fi
if [ "$pwa_kill_switch" = true ] && [ -f "$RUNTIME_DIR/sw-kill.js" ]; then
  cp "$RUNTIME_DIR/sw-kill.js" "$HTML_DIR/sw.js"
elif [ -f "$RUNTIME_DIR/sw.orig.js" ]; then
  cp "$RUNTIME_DIR/sw.orig.js" "$HTML_DIR/sw.js"
fi

echo "runtime-config: config.js written (googleClientId=$([ -n "$google_client_id" ] && echo set || echo empty), pwaDisabled=$pwa_disabled, pwaKillSwitch=$pwa_kill_switch)"
