#!/usr/bin/env bash
# BUG-224: every ${VAR} the backend reads in application*.properties must reach the container through the
# `backend.environment` block of docker-compose.yml; otherwise setting it in .env does nothing, silently.
# Variables deliberately not passed go in EXCEPTIONS with the reason.
set -euo pipefail
cd "$(dirname "$0")/../.."

# VAR  # reason
EXCEPTIONS=(
)

app_vars=$(grep -ohE '\$\{[A-Z_][A-Z0-9_]*' backend/src/main/resources/application*.properties | sed 's/^\${//' | sort -u)
compose_vars=$(docker compose --env-file .env.example -f docker-compose.yml config --format json \
  | jq -r '.services.backend.environment | keys[]' | sort -u)

missing=()
for var in $app_vars; do
  grep -qxF "$var" <<<"$compose_vars" && continue
  [[ " ${EXCEPTIONS[*]-} " == *" $var "* ]] && continue
  missing+=("$var")
done

if ((${#missing[@]})); then
  echo "Read by the backend but not passed in docker-compose.yml (backend.environment):" >&2
  printf '  %s\n' "${missing[@]}" >&2
  echo "Add them to the compose (and .env.example + README), or to EXCEPTIONS in $0 with the reason." >&2
  exit 1
fi
echo "OK: all $(wc -w <<<"$app_vars") backend variables are passed by docker-compose.yml"
