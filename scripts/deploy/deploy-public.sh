#!/usr/bin/env bash
# Manual deploy of the public server (VPS, T07c2, D-029, T47b). Run by hand from the clone of the repo:
#   cd ~/asaltamontes && scripts/deploy/deploy-public.sh [--dry-run] [<vX.Y.Z>]
# It deploys the IMAGES that CI published in GHCR for that release (nothing is built here); the clone is only needed
# for the compose files and scripts, which are checked out at the same tag. Without an argument: the newest release.
# Going back = running it with the previous version (see README "Public server (VPS)"; Flyway migrations are NOT
# undone, hence the backup taken first). Needs `docker login ghcr.io` once (token with read:packages).
#
# Environment:
#   ENV_FILE            variables of the app (default /etc/asaltamontes.env, permissions 600)
# Only for tests (scripts/deploy/test/test-deploy-public.sh):
#   EXTRA_COMPOSE_FILE  one more compose file, applied last
#   PUBLIC_BASE_URL     base URL of the public smoke test (default https://$APP_DOMAIN)
#   PUBLIC_CURL_OPTS    extra curl options for that test (e.g. --cacert, --resolve)
#   SKIP_CLEANUP=1      do not prune images/build cache (the machine is shared with other stacks)
set -euo pipefail

ENV_FILE=${ENV_FILE:-/etc/asaltamontes.env}
DRY_RUN=0
REF=
for arg in "$@"; do
  case "$arg" in
    --dry-run) DRY_RUN=1 ;;
    -h|--help) sed -n '2,15p' "$0"; exit 0 ;;
    -*) echo "Unknown option: $arg" >&2; exit 2 ;;
    *) REF=$arg ;;
  esac
done
if [ -n "$REF" ] && ! [[ "$REF" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "ERROR: '$REF' is not a release version: pass vX.Y.Z (e.g. v1.2.3), or nothing for the newest release" >&2
  exit 2
fi

cd "$(dirname "$0")/../.."

# Everything below is one brace group, so bash parses it whole before running: `git checkout` replaces this very file
# with the one of the deployed version, and bash must not carry on reading the new text at the old offset.
{

step() { echo; echo "==> $*"; }
die() { echo "ERROR: $*" >&2; exit 1; }
# run <description-of-what-it-does> <command...>: executes it, or only prints it with --dry-run
run() { if [ "$DRY_RUN" = 1 ]; then echo "[dry-run] $*"; else "$@"; fi; }

COMPOSE=(docker compose --env-file "$ENV_FILE" -f docker-compose.yml -f docker-compose.public.yml)
if [ -n "${EXTRA_COMPOSE_FILE:-}" ]; then COMPOSE+=(-f "$EXTRA_COMPOSE_FILE"); fi

# ---------- 1. Preconditions ----------
step "Checking preconditions"
[ -f docker-compose.public.yml ] || die "run it from the clone of the repo (docker-compose.public.yml not found)"
[ -r "$ENV_FILE" ] || die "variables file $ENV_FILE not found or not readable (set ENV_FILE, see README 'Public server (VPS)')"
perms=$(stat -c '%a' "$ENV_FILE")
if [ "$perms" != 600 ]; then echo "WARNING: $ENV_FILE has permissions $perms, it should be 600"; fi
command -v docker >/dev/null || die "docker not found"
# Secrets: a value that still holds a shell substitution (e.g. JWT_SECRET=$(openssl rand ...) written literally, which
# compose does not evaluate) or a short one is a mistake that would only show up as a broken login later.
for var in JWT_SECRET DATABASE_PASSWORD MEDIA_SIGNING_SECRET; do
  value=$(grep -E "^${var}=" "$ENV_FILE" | tail -n 1 | cut -d= -f2- || true)
  value=${value#\"}; value=${value%\"}; value=${value#\'}; value=${value%\'}
  if [ -z "$value" ]; then
    [ "$var" = MEDIA_SIGNING_SECRET ] && continue   # optional: derived from JWT_SECRET
    die "$var is missing or empty in $ENV_FILE"
  fi
  # shellcheck disable=SC2016  # the patterns are literal on purpose
  case "$value" in
    *'$('*|*'`'*) die "$var in $ENV_FILE contains a shell substitution ('\$(' or a backtick): the file is not a shell script, write the generated value itself (e.g. the output of 'openssl rand -base64 48')" ;;
  esac
  [ "${#value}" -ge 32 ] || die "$var in $ENV_FILE has ${#value} characters, at least 32 are required"
done
[ -z "$(git status --porcelain)" ] || { git status --short; die "the working tree has uncommitted changes: commit, stash or discard them first"; }

# ---------- 2. Version and code ----------
step "Fetching the tags"
git fetch --tags --prune --force origin
if [ -z "$REF" ]; then
  REF=$(git tag --list 'v[0-9]*.[0-9]*.[0-9]*' | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | sort -V | tail -n 1 || true)
  [ -n "$REF" ] || die "there is no release tag vX.Y.Z in the repository"
  echo "No version given: the newest release is $REF"
fi
git rev-parse --verify --quiet "refs/tags/$REF^{commit}" >/dev/null || die "'$REF' is not a release tag of the repository"
# What is running now, to say how to go back if the new one fails (the image tag is the version)
PREVIOUS=$("${COMPOSE[@]}" ps backend --format '{{.Image}}' 2>/dev/null | head -n 1 | sed 's/^.*://' || true)
[[ "$PREVIOUS" =~ ^v[0-9]+\.[0-9]+\.[0-9]+$ ]] || PREVIOUS=''
echo "Deploying $REF ($(git rev-parse --short "$REF^{commit}")); running now: ${PREVIOUS:-nothing}"
if [ "$DRY_RUN" = 1 ]; then
  echo "[dry-run] git checkout $REF (compose files and scripts of that version)"
  echo "[dry-run] docker compose pull: ghcr.io/yagogefaell/asaltamontes-{backend,frontend}:$REF"
else
  git checkout --quiet "$REF"
fi
export APP_VERSION=$REF

# ---------- 3. Configuration ----------
step "Validating the compose configuration"
"${COMPOSE[@]}" config -q || die "docker compose config failed: check $ENV_FILE (APP_DOMAIN and ACME_EMAIL are required)"
APP_DOMAIN=$("${COMPOSE[@]}" config --format json | jq -r '.services.caddy.environment.APP_DOMAIN // empty')
[ -n "$APP_DOMAIN" ] || die "APP_DOMAIN is empty in $ENV_FILE"
PUBLIC_BASE_URL=${PUBLIC_BASE_URL:-https://$APP_DOMAIN}
echo "Domain: $APP_DOMAIN"

# ---------- 4. Backup before touching anything ----------
step "Database backup before the deploy"
if [ "$DRY_RUN" = 1 ]; then
  echo "[dry-run] pg_dump into /backups/predeploy of the backup service (keeps the newest 5)"
elif [ -z "$("${COMPOSE[@]}" ps -q backup 2>/dev/null)" ]; then
  echo "The backup service is not running (first deploy?): no backup taken"
else
  # shellcheck disable=SC2016 # the script must expand inside the container, not here
  "${COMPOSE[@]}" exec -T backup bash -c '
    set -euo pipefail
    mkdir -p /backups/predeploy
    file=/backups/predeploy/pre-deploy-$(date +%Y%m%d-%H%M%S).dump
    pg_dump --format=custom --compress=9 --file="$file.partial" "$PGDATABASE"
    mv "$file.partial" "$file"
    echo "saved $file ($(du -h "$file" | cut -f1))"
    ls -1t /backups/predeploy/*.dump | tail -n +6 | xargs -r rm -f
  ' || die "the pre-deploy backup failed: nothing has been changed (fix it or deploy by hand knowingly)"
fi

# ---------- 5. Pull and start ----------
step "Pulling the images of $REF (the current version keeps serving)"
# Only what is missing: a version already on this server (a rollback) needs no network. Release tags are not meant to be overwritten (do not re-run a published release).
if [ "$DRY_RUN" = 1 ]; then
  echo "[dry-run] ${COMPOSE[*]} pull --policy missing backend frontend"
else
  "${COMPOSE[@]}" pull --policy missing backend frontend \
    || die "could not pull the $REF images: is the release published (GitHub Actions 'Container images' finished)? Is this server logged in ('docker login ghcr.io' with a read:packages token)? Nothing has been changed"
fi
step "Starting the new version"
# --no-build: a missing image must fail, never be built here under a version name
run "${COMPOSE[@]}" up -d --no-build --remove-orphans --wait --wait-timeout 300

# ---------- 6. Smoke tests ----------
smoke_failed() {
  echo "ERROR: $1" >&2
  "${COMPOSE[@]}" ps || true
  "${COMPOSE[@]}" logs --tail 150 backend frontend caddy || true
  echo "To go back: scripts/deploy/deploy-public.sh ${PREVIOUS:-<previous version>}; the database backup is in /backups/predeploy (README)." >&2
  exit 1
}
if [ "$DRY_RUN" = 1 ]; then
  step "Smoke tests"
  echo "[dry-run] inside the compose network: /actuator/health, / and POST /auth/refresh = 401"
  echo "[dry-run] through $PUBLIC_BASE_URL: the same three"
else
  step "Smoke test inside the compose network"
  backend_curl() { "${COMPOSE[@]}" exec -T backend curl -sS "$@"; }
  backend_curl -f --retry 10 --retry-delay 3 --retry-all-errors http://frontend/actuator/health >/dev/null \
    || smoke_failed "/actuator/health does not answer inside the network"
  backend_curl -f -o /dev/null http://frontend/ || smoke_failed "the SPA does not answer inside the network"
  code=$(backend_curl -o /dev/null -w '%{http_code}' -X POST http://frontend/auth/refresh || true)
  [ "$code" = 401 ] || smoke_failed "POST /auth/refresh answered $code inside the network (expected 401)"
  echo "ok"

  step "Smoke test through $PUBLIC_BASE_URL"
  # shellcheck disable=SC2206 # intentional word splitting of the extra options
  opts=(${PUBLIC_CURL_OPTS:-})
  curl -fsS "${opts[@]}" --retry 12 --retry-delay 5 --retry-all-errors "$PUBLIC_BASE_URL/actuator/health" >/dev/null \
    || smoke_failed "/actuator/health over HTTPS failed (certificate, DNS or Caddy?)"
  curl -fsS "${opts[@]}" -o /dev/null "$PUBLIC_BASE_URL/" || smoke_failed "the SPA over HTTPS failed"
  code=$(curl -s "${opts[@]}" -o /dev/null -w '%{http_code}' -X POST "$PUBLIC_BASE_URL/auth/refresh" || true)
  [ "$code" = 401 ] || smoke_failed "POST /auth/refresh over HTTPS answered $code (expected 401)"
  echo "ok"
fi

# ---------- 7. Cleanup (never volumes) ----------
step "Removing old image versions (the 3 newest are kept to go back)"
if [ "${SKIP_CLEANUP:-0}" = 1 ]; then
  echo "skipped (SKIP_CLEANUP=1, tests on a shared machine)"
else
  if [ "$DRY_RUN" = 1 ]; then scripts/deploy/prune-images.sh --dry-run --keep 3; else scripts/deploy/prune-images.sh --keep 3; fi
  run docker system df
fi
used=$(df --output=pcent / | tail -1 | tr -dc '0-9')
echo "Disk usage: ${used}%"
if [ "$used" -ge 80 ]; then echo "WARNING: the disk is at ${used}%"; fi

echo
if [ "$DRY_RUN" = 1 ]; then echo "Dry run finished: nothing was changed."; else echo "Deploy finished: $REF"; fi
  exit 0
}
