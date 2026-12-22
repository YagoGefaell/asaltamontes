#!/usr/bin/env bash
# Restores a dump made by backup-loop.sh into a database (T07b). Runs inside the `backup` service:
#
#   docker compose exec backup /scripts/restore.sh /backups/daily/<file>.dump <target_database>
#
# The target database is created empty if it does not exist. Restoring over the live database
# ("asaltamontes") requires stopping the backend first and passing --force: it replaces it.
# The dump is checked before touching anything, and with --force it is restored into "<target>_restore"
# first: the old database is replaced only if the whole restore succeeded (BUG-225).
set -euo pipefail

dump=${1:?usage: restore.sh <dump file> <target database> [--force]}
target=${2:?usage: restore.sh <dump file> <target database> [--force]}
force=${3:-}

if [ "$target" = "$PGDATABASE" ] && [ "$force" != "--force" ]; then
  echo "Refusing to restore over the live database '$target' without --force (stop the backend first)." >&2
  exit 1
fi

[ -r "$dump" ] || { echo "Cannot read dump '$dump': nothing was touched." >&2; exit 1; }
pg_restore --list "$dump" > /dev/null || { echo "'$dump' is not a valid dump: nothing was touched." >&2; exit 1; }

db_exists() { [ "$(psql -d postgres -tAc "SELECT 1 FROM pg_database WHERE datname = '$1'")" = 1 ]; }

if [ "$force" != "--force" ]; then
  db_exists "$target" || createdb "$target"
  pg_restore --no-owner --exit-on-error --dbname="$target" "$dump"
  echo "Restored $dump into '$target'."
  exit 0
fi

staging="${target}_restore"
dropdb --if-exists "$staging"
createdb "$staging"
if ! pg_restore --no-owner --exit-on-error --dbname="$staging" "$dump"; then
  dropdb --if-exists "$staging"
  echo "Restore of $dump failed: '$target' was left untouched." >&2
  exit 1
fi

# Swap names in one transaction: closes leftover connections to the old database, renames it aside and drops it
if db_exists "$target"; then
  old="${target}_old"
  dropdb --if-exists "$old"
  psql -d postgres -v ON_ERROR_STOP=1 -qo /dev/null <<SQL
SELECT pg_terminate_backend(pid) FROM pg_stat_activity WHERE datname = '$target' AND pid <> pg_backend_pid();
BEGIN;
ALTER DATABASE "$target" RENAME TO "$old";
ALTER DATABASE "$staging" RENAME TO "$target";
COMMIT;
SQL
  dropdb --if-exists "$old"
else
  psql -d postgres -v ON_ERROR_STOP=1 -qc "ALTER DATABASE \"$staging\" RENAME TO \"$target\""
fi
echo "Restored $dump into '$target'."
