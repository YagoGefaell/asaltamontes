#!/usr/bin/env bash
# T07c3: off-site copy with restic against a SIMULATED destination (a local restic repository in a temp dir).
# Needs Docker. Uses throwaway volumes with the prefix asaltamontes-offsite-test_ (never the real ones).
# Run: bash scripts/backup/test/test-offsite-sync.sh
# Covers: missing configuration, repository not initialised, first copy (dumps + raw images, media tar.gz excluded),
# retention (rotation), restore round trip, refusal to restore into a non-empty dir, stale dump, unreachable storage,
# and the pings to the external monitor (T27d, with a fake curl that records them).
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
SCRIPT="$HERE/../offsite-sync.sh"
IMAGE=${RESTIC_IMAGE:-restic/restic:0.18.0}
PROJECT=asaltamontes-offsite-test
CACHE=asaltamontes-offsite-test-cache
TMP=$(mktemp -d)

cleanup() {
  # the repository is written by root inside the container
  docker run --rm -v "$TMP":/t --entrypoint sh "$IMAGE" -c 'rm -rf /t/* /t/.[!.]*' >/dev/null 2>&1 || true
  rm -rf "$TMP"
  docker volume rm -f "${PROJECT}_postgres_backups" "${PROJECT}_media_data" "$CACHE" >/dev/null 2>&1 || true
}
trap cleanup EXIT

fail() { echo "FAIL: $*"; echo "--- last output:"; cat "$TMP/out.log" 2>/dev/null || true; exit 1; }
pass() { echo "ok - $*"; }

# in_volumes <sh command>: runs a shell with both test volumes mounted read-write
in_volumes() {
  docker run --rm -v "${PROJECT}_postgres_backups":/backups -v "${PROJECT}_media_data":/media --entrypoint sh "$IMAGE" -c "$1"
}
# restic_direct <restic args>: plain restic on the simulated repository (to create old snapshots and inspect it)
restic_direct() {
  docker run --rm -e RESTIC_REPOSITORY="$TMP/repo" -e RESTIC_PASSWORD=test-password -v "$TMP/repo":"$TMP/repo" \
    -v "${PROJECT}_postgres_backups":/backups:ro -v "${PROJECT}_media_data":/media:ro "$IMAGE" "$@"
}
# sync <args>: the script under test with the test configuration; output in $TMP/out.log, returns its exit code
sync() {
  local code=0
  PATH="$TMP/bin:$PATH" OFFSITE_CONFIG_DIR="$TMP/config" OFFSITE_STATE_DIR="$TMP/state" OFFSITE_CACHE_VOLUME="$CACHE" RESTIC_IMAGE="$IMAGE" \
    timeout 300 bash "$SCRIPT" "$@" > "$TMP/out.log" 2>&1 || code=$?
  return "$code"
}
# last_ping: "<url> | <body>" of the newest ping sent by the script
last_ping() { tail -n 1 "$TMP/pings.log" 2>/dev/null; }
snapshot_count() { restic_direct snapshots --json | grep -o '"short_id"' | wc -l; }

docker pull -q "$IMAGE" >/dev/null

# fake curl: records the pings ("<url> | <body>"); fails like an unreachable monitor while $TMP/monitor-down exists
mkdir -p "$TMP/bin"
cat > "$TMP/bin/curl" <<EOS
#!/usr/bin/env bash
[ -f "$TMP/monitor-down" ] && exit 7
data=; prev=
for a in "\$@"; do [ "\$prev" = --data-raw ] && data=\$a; prev=\$a; done
echo "\${!#} | \$data" >> "$TMP/pings.log"
EOS
chmod +x "$TMP/bin/curl"

# ---------- configuration missing ----------
sync && fail "should fail without a configuration directory"
grep -q "configuration directory .* not found" "$TMP/out.log" || fail "unclear message without configuration"
pass "missing configuration is refused"

mkdir -p "$TMP/config" "$TMP/repo"
cat > "$TMP/config/offsite.env" <<EOF
OFFSITE_REPOSITORY=$TMP/repo
OFFSITE_PROJECT=$PROJECT
OFFSITE_KEEP_DAILY=3
OFFSITE_KEEP_WEEKLY=0
OFFSITE_KEEP_MONTHLY=0
OFFSITE_CHECK_WEEKDAY=$(date +%u)
OFFSITE_PING_URL=https://hc-ping.example/uuid
EOF
printf 'test-password' > "$TMP/config/restic-password"
chmod 600 "$TMP/config/restic-password"

# ---------- volumes with a recent dump, a predeploy dump, images and a media tar.gz ----------
docker volume create "${PROJECT}_postgres_backups" >/dev/null
docker volume create "${PROJECT}_media_data" >/dev/null
in_volumes 'mkdir -p /backups/daily /backups/weekly /backups/predeploy /backups/media /media/avatar \
  && echo dump-today > /backups/daily/asaltamontes-20261111-0330.dump \
  && echo predeploy > /backups/predeploy/predeploy-1.dump \
  && echo "ok 2026-11-11 03:31:00 media-20261111.tar.gz" > /backups/media/status \
  && echo tarball > /backups/media/media-20261111.tar.gz \
  && head -c 200000 /dev/urandom > /media/avatar/photo.jpg'

# ---------- repository not initialised ----------
sync run && fail "should fail when the repository is not initialised"
grep -q '^failed .*opening the repository' "$TMP/state/status" || fail "status should say failed opening the repository"
grep -qx 'https://hc-ping.example/uuid/start | ' "$TMP/pings.log" || fail "no /start ping"
last_ping | grep -q '^https://hc-ping.example/uuid/fail | failed while opening the repository' || fail "no /fail ping"
pass "uninitialised repository fails, is recorded in the status file and pings /fail"

# ---------- first copy ----------
sync init || fail "init"
sync run || fail "first run"
grep -q '^ok .*snapshot [0-9a-f]' "$TMP/state/status" || fail "status should be ok with the snapshot id"
restic_direct ls latest > "$TMP/ls.txt"
grep -qx /backups/daily/asaltamontes-20261111-0330.dump "$TMP/ls.txt" || fail "daily dump not in the snapshot"
grep -qx /backups/predeploy/predeploy-1.dump "$TMP/ls.txt" || fail "predeploy dump not in the snapshot"
grep -qx /media/avatar/photo.jpg "$TMP/ls.txt" || fail "image not in the snapshot"
grep -q '/backups/media' "$TMP/ls.txt" && fail "the media tar.gz copies must be excluded"
grep -q 'check --read-data-subset\|read data' "$TMP/out.log" || grep -q 'no errors were found' "$TMP/out.log" \
  || fail "the weekly check did not run"
last_ping | grep -q '^https://hc-ping.example/uuid | ok: snapshot [0-9a-f]*, newest dump asaltamontes-20261111-0330.dump, local image copy: ok ' \
  || fail "no success ping with the summary (got: $(last_ping))"
pass "first copy: dumps and raw images uploaded, media tar.gz excluded, repository checked, success pinged"

# ---------- retention: 6 old daily snapshots + today's, keep-daily 3 -> 3 left ----------
# (the old ones have other paths on purpose: the rotation groups by host only)
for d in 5 6 7 8 9 10; do
  restic_direct backup --host asaltamontes --tag nightly --time "$(date -d "-$d days" '+%F 04:00:00')" \
    /backups/daily >/dev/null
done
[ "$(snapshot_count)" -eq 7 ] || fail "expected 7 snapshots before the rotation, got $(snapshot_count)"
sync run || fail "run with old snapshots"
[ "$(snapshot_count)" -eq 3 ] || fail "expected 3 snapshots after the rotation (keep-daily 3), got $(snapshot_count)"
pass "retention keeps the newest OFFSITE_KEEP_DAILY days"

# ---------- restore round trip ----------
sync restore latest "$TMP/restored" || fail "restore"
[ "$(cat "$TMP/restored/backups/daily/asaltamontes-20261111-0330.dump")" = dump-today ] || fail "restored dump differs"
want=$(in_volumes 'md5sum < /media/avatar/photo.jpg')
got=$(md5sum < "$TMP/restored/media/avatar/photo.jpg")
[ "$want" = "$got" ] || fail "restored image differs"
[ "$(stat -c %u "$TMP/restored/media/avatar/photo.jpg")" = "$(id -u)" ] || fail "restored files should belong to the caller"
sync restore latest "$TMP/restored" && fail "restore into a non-empty directory should be refused"
grep -q 'is not empty' "$TMP/out.log" || fail "unclear message for a non-empty target"
pass "restore brings back the same dumps and images, and refuses a non-empty target"

# ---------- stale dump: the daily backup is broken ----------
# shellcheck disable=SC2016  # expanded inside the container on purpose
in_volumes 'touch -d "@$(( $(date +%s) - 2 * 86400 ))" /backups/daily/*.dump'
before=$(snapshot_count)
sync run && fail "should fail when the newest dump is older than 26 h"
grep -q '^failed .*checking the dumps' "$TMP/state/status" || fail "status should say failed checking the dumps"
[ "$(snapshot_count)" -eq "$before" ] || fail "no snapshot should be made with a stale dump"
in_volumes 'touch /backups/daily/*.dump'
last_ping | grep -q '/fail | failed while checking the dumps' || fail "a stale dump should ping /fail"
pass "a stale dump fails the copy instead of uploading it again, and pings /fail"

# ---------- unreachable storage (sftp to a closed port) ----------
cp -r "$TMP/config" "$TMP/config-ok"
sed -i "s#^OFFSITE_REPOSITORY=.*#OFFSITE_REPOSITORY=sftp://nobody@127.0.0.1:1/asaltamontes#" "$TMP/config/offsite.env"
sync run && fail "should fail when the storage is unreachable (no SSH key)"
grep -q 'id_ed25519 not found' "$TMP/out.log" || fail "unclear message without the SSH key"
last_ping | grep -q '/fail | .*id_ed25519 not found' || fail "a configuration error should ping /fail"
printf 'not-a-key\n' > "$TMP/config/id_ed25519"
printf '[127.0.0.1]:1 ssh-ed25519 AAAAC3NzaC1lZDI1NTE5AAAAIOMqqnkVzrm0SdG6UOoqKLsabgH5C9okWi0dh2l9GKJl\n' > "$TMP/config/known_hosts"
start=$(date +%s)
sync run && fail "should fail when the storage is unreachable"
[ $(( $(date +%s) - start )) -lt 120 ] || fail "an unreachable storage should fail quickly"
grep -q '^failed .*opening the repository' "$TMP/state/status" || fail "status should say failed opening the repository"
pass "unreachable storage fails quickly with a failed status"

rm -rf "$TMP/config"; mv "$TMP/config-ok" "$TMP/config"
sync run || fail "run after the storage is back"
grep -q '^ok ' "$TMP/state/status" || fail "status should be ok again"
pass "the next copy recovers the ok status"

# ---------- monitor unreachable: the copy still succeeds ----------
touch "$TMP/monitor-down"
sync run || fail "an unreachable monitor must not fail the copy"
grep -q 'WARNING: could not reach the monitor' "$TMP/out.log" || fail "an unreachable monitor should be logged"
rm "$TMP/monitor-down"
pass "an unreachable monitor is logged and does not fail the copy"

# ---------- invalid ping URL ----------
sed -i 's#^OFFSITE_PING_URL=.*#OFFSITE_PING_URL=http://insecure.example/x#' "$TMP/config/offsite.env"
sync run && fail "a non-https ping URL should be refused"
grep -q 'must start with https://' "$TMP/out.log" || fail "unclear message for a non-https ping URL"
pass "a non-https ping URL is refused"

echo "OK"
