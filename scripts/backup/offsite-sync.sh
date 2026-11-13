#!/usr/bin/env bash
# Encrypted off-site copy of the backups with restic (T07c3, D-029). Runs on the HOST of the public server (VPS),
# every night after the daily dump, from the systemd timer in scripts/backup/systemd/; it can also be run by hand:
#
#   scripts/backup/offsite-sync.sh [run]                      back up, apply retention, weekly partial check
#   scripts/backup/offsite-sync.sh init                       create the restic repository (once)
#   scripts/backup/offsite-sync.sh snapshots                  list the snapshots
#   scripts/backup/offsite-sync.sh check [--read-data]        verify the repository (optionally re-reading 10% of the data)
#   scripts/backup/offsite-sync.sh restore <snapshot|latest> <empty host dir>
#
# restic runs in a container (image RESTIC_IMAGE, pinned) that mounts the compose volumes READ-ONLY:
#   <project>_postgres_backups -> /backups  (daily/, weekly/, predeploy/ dumps of the backup service; the media tar.gz
#                                           copies in /backups/media are excluded: the images go raw, see below)
#   <project>_media_data       -> /media    (the uploaded images, raw: restic deduplicates them between days)
# The `backup` service is not touched. Nothing here can modify the data.
#
# Configuration: directory OFFSITE_CONFIG_DIR (default /etc/asaltamontes-offsite, permissions 700) with
#   offsite.env      KEY=VALUE lines, read as data (not executed):
#                      OFFSITE_REPOSITORY   required, e.g. sftp://uXXXXX@uXXXXX.your-storagebox.de:23/asaltamontes
#                      OFFSITE_PROJECT      compose project name, prefix of the volumes (default asaltamontes)
#                      OFFSITE_KEEP_DAILY / _WEEKLY / _MONTHLY      retention (default 14 / 8 / 6)
#                      OFFSITE_MAX_DUMP_AGE_HOURS                   refuse to copy an older newest dump (default 26)
#                      OFFSITE_CHECK_WEEKDAY                        day of `check --read-data-subset` (1-7, default 7)
#                      OFFSITE_PING_URL     optional healthchecks.io ping URL (T27d): /start, success and /fail pings of
#                                           `run`, so a missing or failed night (dump or copy) raises an alert
#   restic-password  the repository password (600). Keep a copy OUTSIDE the server: without it nothing can be restored.
#   id_ed25519, known_hosts   SSH key and host key of the storage (only for sftp repositories)
#
# Result: OFFSITE_STATE_DIR/status (default $STATE_DIRECTORY from systemd, else /var/lib/asaltamontes-offsite) holds
# "ok|failed <date> <detail>". Any failure exits non-zero, so the systemd unit fails and shows in `systemctl --failed`.
# Restore recipe: README, "Off-site copy (VPS)".
set -euo pipefail

CONFIG_DIR=${OFFSITE_CONFIG_DIR:-/etc/asaltamontes-offsite}
STATE_DIR=${OFFSITE_STATE_DIR:-${STATE_DIRECTORY:-/var/lib/asaltamontes-offsite}}
RESTIC_IMAGE=${RESTIC_IMAGE:-restic/restic:0.18.0}
CACHE_VOLUME=${OFFSITE_CACHE_VOLUME:-asaltamontes-offsite-cache}
CONTAINER=asaltamontes-offsite-$$
HOST_TAG=asaltamontes   # fixed restic --host: the container hostname changes on every run

log() { echo "$(date '+%F %T') offsite: $*"; }
PING_URL=
# ping <suffix> <message>: tells the external monitor (T27d) how `run` went; never fails the copy itself
ping() {
  [ -n "$PING_URL" ] && [ "$cmd" = run ] || return 0
  curl -fsS -m 10 --retry 3 -o /dev/null --data-raw "$2" "$PING_URL$1" \
    || log "WARNING: could not reach the monitor ($PING_URL$1)"
}
die() { log "ERROR: $*" >&2; ping /fail "$*"; exit 1; }

# conf <KEY> <default>: value of KEY in offsite.env (last occurrence, optional quotes), or the default
conf() {
  local value
  value=$(grep -E "^$1=" "$CONFIG_DIR/offsite.env" 2>/dev/null | tail -n 1 | cut -d= -f2- || true)
  value=${value#\"}; value=${value%\"}; value=${value#\'}; value=${value%\'}
  echo "${value:-$2}"
}

number() { case "$2" in ''|*[!0-9]*) die "$1 must be a number (got '$2')" ;; esac; }

cmd=${1:-run}
case "$cmd" in
  -h|--help) sed -n '2,30p' "$0"; exit 0 ;;
  run|init|snapshots|check|restore) shift || true ;;
  *) echo "Unknown command: $cmd (see --help)" >&2; exit 2 ;;
esac

[ -d "$CONFIG_DIR" ] || die "configuration directory $CONFIG_DIR not found (see README 'Off-site copy (VPS)')"
[ -r "$CONFIG_DIR/offsite.env" ] || die "$CONFIG_DIR/offsite.env not found or not readable"
if [ ! -r "$CONFIG_DIR/restic-password" ] || [ ! -s "$CONFIG_DIR/restic-password" ]; then
  die "$CONFIG_DIR/restic-password missing, empty or not readable"
fi
command -v docker >/dev/null || die "docker not found"

REPOSITORY=$(conf OFFSITE_REPOSITORY '')
[ -n "$REPOSITORY" ] || die "OFFSITE_REPOSITORY is not set in $CONFIG_DIR/offsite.env"
PROJECT=$(conf OFFSITE_PROJECT asaltamontes)
KEEP_DAILY=$(conf OFFSITE_KEEP_DAILY 14);     number OFFSITE_KEEP_DAILY "$KEEP_DAILY"
KEEP_WEEKLY=$(conf OFFSITE_KEEP_WEEKLY 8);    number OFFSITE_KEEP_WEEKLY "$KEEP_WEEKLY"
KEEP_MONTHLY=$(conf OFFSITE_KEEP_MONTHLY 6);  number OFFSITE_KEEP_MONTHLY "$KEEP_MONTHLY"
MAX_AGE_HOURS=$(conf OFFSITE_MAX_DUMP_AGE_HOURS 26); number OFFSITE_MAX_DUMP_AGE_HOURS "$MAX_AGE_HOURS"
CHECK_WEEKDAY=$(conf OFFSITE_CHECK_WEEKDAY 7); number OFFSITE_CHECK_WEEKDAY "$CHECK_WEEKDAY"
url=$(conf OFFSITE_PING_URL '')
case "$url" in
  ''|https://*) PING_URL=$url ;;
  *) die "OFFSITE_PING_URL must start with https:// (got '$url')" ;;
esac
[ $((KEEP_DAILY + KEEP_WEEKLY + KEEP_MONTHLY)) -gt 0 ] || die "the retention keeps nothing (all OFFSITE_KEEP_* are 0)"

BACKUPS_VOLUME="${PROJECT}_postgres_backups"
MEDIA_VOLUME="${PROJECT}_media_data"

# Base `docker run` for restic. Extra mounts are added by the callers.
DOCKER=(docker run --rm --name "$CONTAINER"
  -e RESTIC_REPOSITORY="$REPOSITORY" -e RESTIC_PASSWORD_FILE=/config/restic-password -e RESTIC_CACHE_DIR=/cache
  -e TZ="${TZ:-Europe/Madrid}"
  -v "$CONFIG_DIR":/config:ro -v "$CACHE_VOLUME":/cache)
RESTIC_OPTS=()
case "$REPOSITORY" in
  sftp:*)
    [ -r "$CONFIG_DIR/id_ed25519" ] || die "$CONFIG_DIR/id_ed25519 not found (SSH key of the storage)"
    [ -s "$CONFIG_DIR/known_hosts" ] || die "$CONFIG_DIR/known_hosts missing or empty (host key of the storage)"
    # BatchMode: never wait for a password prompt; the timeouts turn an unreachable storage into a quick failure
    RESTIC_OPTS+=(-o "sftp.args=-i /config/id_ed25519 -o UserKnownHostsFile=/config/known_hosts -o StrictHostKeyChecking=yes -o BatchMode=yes -o ConnectTimeout=30 -o ServerAliveInterval=30 -o ServerAliveCountMax=4")
    ;;
  /*) DOCKER+=(-v "$REPOSITORY":"$REPOSITORY") ;;   # local repository: only for tests and emergencies
esac

cleanup() { docker rm -f "$CONTAINER" >/dev/null 2>&1 || true; }
trap cleanup EXIT

# restic <docker mounts...> -- <restic args...>
restic() {
  local mounts=()
  while [ "$1" != -- ]; do mounts+=("$1"); shift; done
  shift
  "${DOCKER[@]}" "${mounts[@]}" "$RESTIC_IMAGE" "${RESTIC_OPTS[@]}" "$@"
}

DATA_MOUNTS=(-v "$BACKUPS_VOLUME":/backups:ro -v "$MEDIA_VOLUME":/media:ro)

status_file="$STATE_DIR/status"
set_status() {
  mkdir -p "$STATE_DIR"
  echo "$1 $(date '+%F %T') ${2:-}" > "$status_file.tmp" && mv "$status_file.tmp" "$status_file"
}

volume_exists() { docker volume inspect "$1" >/dev/null 2>&1; }

# fail <what was being done>: marks the copy as failed and exits non-zero (the systemd unit fails)
fail() { log "FAILED while $1"; set_status failed "$1"; ping /fail "failed while $1"; exit 1; }

do_run() {
  mkdir -p "$STATE_DIR"
  exec 9>"$STATE_DIR/lock"
  flock -n 9 || { log "another copy is running, nothing to do"; return 0; }
  ping /start ""

  volume_exists "$BACKUPS_VOLUME" || fail "checking the volumes: $BACKUPS_VOLUME not found (OFFSITE_PROJECT=$PROJECT?)"
  volume_exists "$MEDIA_VOLUME" || fail "checking the volumes: $MEDIA_VOLUME not found (OFFSITE_PROJECT=$PROJECT?)"

  # A stale newest dump means the daily backup is broken: copying it again would hide it behind an "ok"
  local found newest media
  found=$("${DOCKER[@]}" "${DATA_MOUNTS[@]}" --entrypoint sh "$RESTIC_IMAGE" -c \
    "find /backups/daily -name '*.dump' -mmin -$((MAX_AGE_HOURS * 60)) | sort | tail -n 1; echo; cat /backups/media/status 2>/dev/null || true") \
    || fail "reading the backups volume"
  newest=$(printf '%s\n' "$found" | sed -n 1p)
  # Local image copy of the backup service (backup-media.sh): only reported, the images go raw to the copy anyway
  media=$(printf '%s\n' "$found" | sed -n 3p)
  case "$media" in ok*) ;; *) log "WARNING: local image copy status: ${media:-none} (see README 'Backups')" ;; esac
  [ -n "$newest" ] || fail "checking the dumps: none newer than ${MAX_AGE_HOURS} h in $BACKUPS_VOLUME/daily (is the backup service running?)"
  log "newest dump: ${newest#/backups/}"

  restic -- cat config >/dev/null || fail "opening the repository $REPOSITORY (unreachable, wrong password or not initialised?)"
  restic -- unlock || fail "removing stale locks"

  log "backing up /backups (dumps) and /media (images)"
  restic "${DATA_MOUNTS[@]}" -- backup --host "$HOST_TAG" --tag nightly --exclude /backups/media \
    --exclude '*.partial' --exclude '.tmp-*' /backups /media || fail "uploading"

  # Grouped by host only, so snapshots with other paths (e.g. if the copied folders change) still rotate
  restic -- forget --host "$HOST_TAG" --group-by host --keep-daily "$KEEP_DAILY" --keep-weekly "$KEEP_WEEKLY" \
    --keep-monthly "$KEEP_MONTHLY" --prune || fail "applying the retention"

  if [ "$(date +%u)" = "$CHECK_WEEKDAY" ]; then
    restic -- check --read-data-subset=10% || fail "checking the repository (10% of the data)"
  else
    restic -- check || fail "checking the repository"
  fi

  local snapshot
  snapshot=$(restic -- snapshots --host "$HOST_TAG" --latest 1 --json | grep -o '"short_id":"[0-9a-f]*"' | tail -n 1 | cut -d'"' -f4)
  set_status ok "snapshot ${snapshot:-?}"
  log "done (snapshot ${snapshot:-?})"
  ping "" "ok: snapshot ${snapshot:-?}, newest dump ${newest#/backups/daily/}, local image copy: ${media:-none}"
}

case "$cmd" in
  run) do_run ;;
  init)
    log "creating the repository $REPOSITORY"
    restic -- init
    ;;
  snapshots) restic -- snapshots --host "$HOST_TAG" "$@" ;;
  check)
    if [ "${1:-}" = --read-data ]; then restic -- check --read-data-subset=10%; else restic -- check; fi
    ;;
  restore)
    snapshot=${1:?usage: offsite-sync.sh restore <snapshot|latest> <empty host dir>}
    target=${2:?usage: offsite-sync.sh restore <snapshot|latest> <empty host dir>}
    mkdir -p "$target"
    target=$(cd "$target" && pwd)
    [ -z "$(ls -A "$target")" ] || die "$target is not empty: restore into an empty directory"
    log "restoring $snapshot into $target"
    # Files come back owned by the user running this script, not by root
    "${DOCKER[@]}" -v "$target":/restore --entrypoint sh "$RESTIC_IMAGE" -c \
      'restic "$@" && chown -R '"$(id -u):$(id -g)"' /restore' sh \
      "${RESTIC_OPTS[@]}" restore "$snapshot" --host "$HOST_TAG" --target /restore
    log "restored: $target/backups (dumps) and $target/media (images)"
    ;;
esac
