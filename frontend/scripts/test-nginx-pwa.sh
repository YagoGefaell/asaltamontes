#!/usr/bin/env bash
# T26b: comprueba con nginx real (contenedor efímero, sin puertos publicados ni red) que sw.js y workbox-*.js se
# sirven con `Cache-Control: no-cache` y tipo JavaScript, y que /assets/ sigue siendo inmutable.
# Uso: cd frontend && npm run build && bash scripts/test-nginx-pwa.sh
set -euo pipefail
cd "$(dirname "$0")/.."

[ -f dist/sw.js ] || { echo "Falta dist/sw.js: ejecuta 'npm run build'"; exit 1; }
WB=$(cd dist && ls workbox-*.js | head -1)
ASSET=$(cd dist/assets && ls inter-latin-400-normal-*.woff2 | head -1)

docker run --rm \
  --add-host backend:127.0.0.1 \
  -v "$PWD/nginx.conf:/etc/nginx/conf.d/default.conf:ro" \
  -v "$PWD/proxy_headers.inc:/etc/nginx/conf.d/proxy_headers.inc:ro" \
  -v "$PWD/dist:/usr/share/nginx/html:ro" \
  nginx:alpine sh -c '
    set -e
    nginx -t >/dev/null 2>&1
    nginx
    sleep 1
    fail=0
    check() { # path, expected header regex (case-insensitive), label
      hdrs=$(wget -S -q -O /dev/null "http://127.0.0.1$1" 2>&1 || true)
      if echo "$hdrs" | grep -qiE "$2"; then echo "ok   $1  $3"; else echo "FAIL $1  $3"; echo "$hdrs"; fail=1; fi
    }
    check /sw.js "Cache-Control: no-cache" "no-cache"
    check /sw.js "Content-Type: application/javascript" "tipo JS"
    check /'"$WB"' "Cache-Control: no-cache" "no-cache"
    check /'"$WB"' "Content-Type: application/javascript" "tipo JS"
    check /index.html "Cache-Control: no-cache" "no-cache"
    check /manifest.webmanifest "Content-Type: application/manifest\+json" "tipo manifest"
    check /assets/'"$ASSET"' "Cache-Control: public, max-age=31536000, immutable" "inmutable"
    exit $fail
  '
