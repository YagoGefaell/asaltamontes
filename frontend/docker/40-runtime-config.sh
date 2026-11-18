#!/bin/sh
# T47a: runs when the nginx container starts (the official image executes /docker-entrypoint.d/*.sh).
# Writes /config.js from the environment so ONE image serves different environments (Pi, VPS):
#   GOOGLE_CLIENT_ID  public OAuth client id (not a secret). Empty/absent: the app uses its build-time value or hides Google login.
#   PWA_DISABLED      "true": the app does not register the service worker.
#   PWA_KILL_SWITCH   "true": sw.js is replaced by a worker that clears the caches and unregisters itself.
#   SENTRY_FRONTEND_DSN, SENTRY_ENVIRONMENT, SENTRY_RELEASE (T27c): error reporting. Empty DSN = off (no SDK, no requests).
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

# Sentry DSN (https://<key>@<host>/<project id>), environment (production, staging) and release (v1.2.3, local).
# Same strictness: only the characters those can have, so nothing can break out of the JavaScript string.
sentry_dsn=${SENTRY_FRONTEND_DSN:-}
case "$sentry_dsn" in
  '') ;;
  https://*[!A-Za-z0-9:@./-]*) warn "SENTRY_FRONTEND_DSN has unexpected characters: ignored"; sentry_dsn='' ;;
  https://?*@?*/[0-9]*) case "${sentry_dsn##*/}" in *[!0-9]*) warn "SENTRY_FRONTEND_DSN has no numeric project id: ignored"; sentry_dsn='' ;; esac ;;
  *) warn "SENTRY_FRONTEND_DSN is not an https DSN: ignored"; sentry_dsn='' ;;
esac
name() { # name, value -> the value if it is a short plain name, else empty
  case "$2" in
    *[!A-Za-z0-9._-]*) warn "$1 has unexpected characters: ignored"; echo '' ;;
    *) if [ "${#2}" -gt 64 ]; then warn "$1 is too long: ignored"; echo ''; else echo "$2"; fi ;;
  esac
}
sentry_environment=$(name SENTRY_ENVIRONMENT "${SENTRY_ENVIRONMENT:-}")
sentry_release=$(name SENTRY_RELEASE "${SENTRY_RELEASE:-}")
pwa_disabled=$(bool PWA_DISABLED "${PWA_DISABLED:-}")
pwa_kill_switch=$(bool PWA_KILL_SWITCH "${PWA_KILL_SWITCH:-}")

tmp=$(mktemp "$HTML_DIR/.config.js.XXXXXX")
cat > "$tmp" <<EOF
// Generated at container start (T47a). Do not edit.
window.__APP_CONFIG__ = {
  googleClientId: "$google_client_id",
  pwaDisabled: "$pwa_disabled",
  pwaKillSwitch: "$pwa_kill_switch",
  sentryDsn: "$sentry_dsn",
  sentryEnvironment: "$sentry_environment",
  sentryRelease: "$sentry_release"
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

echo "runtime-config: config.js written (googleClientId=$([ -n "$google_client_id" ] && echo set || echo empty), pwaDisabled=$pwa_disabled, pwaKillSwitch=$pwa_kill_switch, sentry=$([ -n "$sentry_dsn" ] && echo on || echo off))"
