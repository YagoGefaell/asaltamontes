#!/usr/bin/env bash
# Prints (to stdout) the SQL of the load-test seed with its parameters, ready to pipe into psql (T28).
# It connects to nothing and writes nothing: the caller chooses WHERE it runs. See docs/ai/load-testing.md.
#
#   LT_PASSWORD='...' scripts/seed/seed.sh seed    | <psql>   create the seed data
#   scripts/seed/seed.sh cleanup                   | <psql>   remove ONLY the seed data (and what it generated)
#   LT_CONFIRM_WIPE=yes scripts/seed/seed.sh wipe  | <psql>   empty every table (real accounts too)
#   scripts/seed/seed.sh stats                     | <psql>   count what is there
#
# <psql> against the public server, from the laptop (the password travels inside the SSH tunnel, never in argv; the
# container is called postgres_db in docker-compose.yml, whatever the directory):
#   ssh vps 'docker exec -i postgres_db sh -c "psql -q -v ON_ERROR_STOP=1 -U \$POSTGRES_USER -d asaltamontes"'
#
# Optional variables (defaults in seed.sql): LT_USERS LT_POOL LT_COMMUNITIES LT_CHAT_ROOMS LT_MEMBERSHIPS LT_EVENTS
# LT_MESSAGES LT_FOLLOWS LT_POSTS LT_POPULAR_CAPACITY LT_POPULAR_EVENT_ID
set -euo pipefail

dir="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
mode="${1:-}"

int_var() { # int_var <psql variable> <env variable>: only emitted when the variable is set (and numeric)
  local value="${!2:-}"
  [ -z "$value" ] && return 0
  [[ "$value" =~ ^[0-9]+$ ]] || { echo "$2 must be a whole number" >&2; exit 2; }
  echo "\\set $1 $value"
}

case "$mode" in
  seed)
    : "${LT_PASSWORD:?Set LT_PASSWORD (plain password of the seed accounts, min. 12 characters)}"
    # Only safe characters: it goes into a psql \set line inside single quotes
    if ! [[ "$LT_PASSWORD" =~ ^[A-Za-z0-9._@%+=-]{12,64}$ ]]; then
      echo "LT_PASSWORD: 12 to 64 characters among A-Za-z0-9 . _ @ % + = -" >&2
      exit 2
    fi
    echo "\\set lt_password '$LT_PASSWORD'"
    int_var n_users LT_USERS; int_var n_pool LT_POOL; int_var n_communities LT_COMMUNITIES
    int_var chat_rooms LT_CHAT_ROOMS; int_var memberships LT_MEMBERSHIPS; int_var n_events LT_EVENTS
    int_var n_messages LT_MESSAGES; int_var n_follows LT_FOLLOWS; int_var n_posts LT_POSTS
    int_var popular_capacity LT_POPULAR_CAPACITY
    if [ -n "${LT_POPULAR_EVENT_ID:-}" ]; then
      [[ "$LT_POPULAR_EVENT_ID" =~ ^[0-9a-f-]{36}$ ]] || { echo "LT_POPULAR_EVENT_ID must be a UUID" >&2; exit 2; }
      echo "\\set popular_event_id '$LT_POPULAR_EVENT_ID'"
    fi
    cat "$dir/seed.sql"
    ;;
  cleanup)
    cat "$dir/cleanup.sql"
    ;;
  wipe)
    [ "${LT_CONFIRM_WIPE:-}" = "yes" ] || { echo "This empties the whole database. Repeat with LT_CONFIRM_WIPE=yes" >&2; exit 2; }
    echo "\\set i_know_this_deletes_everything yes"
    cat "$dir/wipe.sql"
    ;;
  stats)
    cat <<'SQL'
SELECT (SELECT count(*) FROM users) AS users,
       (SELECT count(*) FROM users WHERE email LIKE '%@loadtest.invalid') AS seed_users,
       (SELECT count(*) FROM communities) AS communities,
       (SELECT count(*) FROM events) AS events,
       (SELECT count(*) FROM event_attendees) AS attendees,
       (SELECT count(*) FROM messages) AS messages,
       (SELECT count(*) FROM refresh_sessions) AS sessions,
       pg_size_pretty(pg_database_size(current_database())) AS db_size;
SQL
    ;;
  *)
    echo "Usage: [LT_PASSWORD=...] $0 seed|cleanup|wipe|stats | <psql>" >&2
    exit 2
    ;;
esac
