#!/usr/bin/env bash
# BUG-225: restore.sh --force must not touch the target database when the dump is missing, invalid or fails
# to restore. Uses fake PostgreSQL client tools that log their calls (no Docker needed).
# Run: bash scripts/backup/test/test-restore-guard.sh
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
TMP=$(mktemp -d); trap 'rm -rf "$TMP"' EXIT
mkdir -p "$TMP/bin"

# Every tool logs its call; pg_restore fails on "bad" dumps (--list) and on "broken" ones (the restore itself)
for tool in dropdb createdb psql; do
  printf '#!/usr/bin/env bash\necho "%s $*" >> "%s/calls.log"\n[ "%s" != psql ] || echo 1\n' \
    "$tool" "$TMP" "$tool" > "$TMP/bin/$tool"
done
cat > "$TMP/bin/pg_restore" <<EOS
#!/usr/bin/env bash
echo "pg_restore \$*" >> "$TMP/calls.log"
dump=\${*: -1}
grep -q bad "\$dump" && exit 1
[ "\$1" = --list ] || ! grep -q broken "\$dump"
EOS
chmod +x "$TMP/bin/"*
echo bad > "$TMP/bad.dump"; echo broken > "$TMP/broken.dump"; echo good > "$TMP/good.dump"

run() { : > "$TMP/calls.log"; PATH="$TMP/bin:$PATH" PGDATABASE=live bash "$HERE/../restore.sh" "$@" > "$TMP/out.log" 2>&1; }
fail() { echo "FAIL: $1"; cat "$TMP/out.log" "$TMP/calls.log"; exit 1; }
touched() { grep -Eq '(dropdb|createdb) (--if-exists )?live$|RENAME|pg_restore .*--dbname=live ' "$TMP/calls.log"; }

run "$TMP/missing.dump" live --force && fail "missing dump should fail"
[ -s "$TMP/calls.log" ] && fail "missing dump: no database command expected"

run "$TMP/bad.dump" live --force && fail "invalid dump should fail"
grep -qv 'pg_restore --list' "$TMP/calls.log" && fail "invalid dump: only pg_restore --list expected"

run "$TMP/broken.dump" live --force && fail "failed restore should fail"
touched && fail "failed restore: the live database must not be touched"
[ "$(tail -1 "$TMP/calls.log")" = 'dropdb --if-exists live_restore' ] || fail "failed restore: staging db not dropped"

run "$TMP/good.dump" live --force || fail "good dump should restore"
grep -q 'pg_restore --no-owner --exit-on-error --dbname=live_restore' "$TMP/calls.log" || fail "restore not staged"
grep -q 'dropdb --if-exists live_old' "$TMP/calls.log" || fail "old database not dropped after the swap"

run "$TMP/good.dump" live && fail "live database without --force should be refused"
[ -s "$TMP/calls.log" ] && fail "refused restore: no database command expected"
echo "OK"
