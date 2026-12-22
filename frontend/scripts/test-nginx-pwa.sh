#!/usr/bin/env bash
# T26b: comprueba con nginx real (contenedor efímero, sin puertos publicados ni red) que sw.js y workbox-*.js se
# sirven con `Cache-Control: no-cache` y tipo JavaScript, y que /assets/ sigue siendo inmutable.
# Uso: cd frontend && npm run build && bash scripts/test-nginx-pwa.sh
set -euo pipefail
cd "$(dirname "$0")/.."

[ -f dist/sw.js ] || { echo "Falta dist/sw.js: ejecuta 'npm run build'"; exit 1; }
WB=$(cd dist && ls workbox-*.js | head -1)
ASSET=$(cd dist/assets && ls inter-latin-400-normal-*.woff2 | head -1)

# BUG-146: no log format may write the query string ($request, $request_uri, $args, $query_string)
if grep -nE '^\s*log_format\b.*\$(request|request_uri|args|query_string)\b' nginx.conf; then
  echo "FAIL un log_format escribe la query string"; exit 1
fi
grep -qE '^\s*access_log /var/log/nginx/access.log no_query;' nginx.conf || { echo "FAIL falta el access_log no_query del servidor"; exit 1; }
echo "ok   log de acceso sin query string"

# BUG-226: nginx debe dejar pasar todo lo que el backend acepta (multipart max-request-size), para que el rechazo
# por tamaño lo haga siempre el backend con su JSON y no nginx con un 413 en HTML.
NGINX_MB=$(sed -nE 's/^\s*client_max_body_size ([0-9]+)m;.*/\1/p' nginx.conf | head -1)
BACKEND_MB=$(sed -nE 's/^spring\.servlet\.multipart\.max-request-size=([0-9]+)MB.*/\1/p' \
  ../backend/src/main/resources/application.properties)
[ -n "$NGINX_MB" ] && [ -n "$BACKEND_MB" ] && [ "$NGINX_MB" -gt "$BACKEND_MB" ] \
  || { echo "FAIL client_max_body_size (${NGINX_MB:-?}m) no supera max-request-size (${BACKEND_MB:-?}MB)"; exit 1; }
echo "ok   client_max_body_size ${NGINX_MB}m > max-request-size ${BACKEND_MB}MB"

docker run --rm \
  --add-host backend:127.0.0.1 \
  -v "$PWD/nginx.conf:/etc/nginx/conf.d/default.conf:ro" \
  -v "$PWD/proxy_headers.inc:/etc/nginx/conf.d/proxy_headers.inc:ro" \
  -v "$PWD/realip.inc:/etc/nginx/conf.d/realip.inc:ro" \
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
    # BUG-226: una subida de 10.5 MB pasa nginx hacia el backend (aqui no hay backend: 502, no 413)
    head -c 11010048 /dev/zero > /tmp/big
    # curl y no wget: el wget de busybox no manda Content-Length y nginx no llega a aplicar el limite
    st=$(curl -s -o /dev/null -w "%{http_code}" --data-binary @/tmp/big "http://127.0.0.1/api/media" || true)
    if [ "$st" = 413 ]; then echo "FAIL /api/media 10.5 MB cortado por nginx ($st)"; fail=1; else echo "ok   /api/media 10.5 MB llega al backend ($st)"; fi
    exit $fail
  '
