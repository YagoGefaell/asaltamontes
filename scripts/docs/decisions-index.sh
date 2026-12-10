#!/usr/bin/env bash
# Builds docs/ai/DECISIONS-INDEX.md from docs/ai/DECISIONS.md: one line per decision
# (number, title, date and the start of its "Decisión" bullet), so agents read ~4k tokens
# instead of the whole log and grep only the D-xxx they need.
#   scripts/docs/decisions-index.sh          rewrite the index
#   scripts/docs/decisions-index.sh --check  fail if the index is out of date (CI)
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/../.." && pwd)
SRC="$ROOT/docs/ai/DECISIONS.md"
DST="$ROOT/docs/ai/DECISIONS-INDEX.md"

render() {
  cat <<'HEAD'
# Índice de decisiones

Generado por `scripts/docs/decisions-index.sh` a partir de [`DECISIONS.md`](DECISIONS.md): **no se edita a mano**.
Lee este índice y abre solo las decisiones que necesites: `grep -n -A12 '^## D-012' docs/ai/DECISIONS.md`.
`⚠` = la decisión menciona que sustituye a otra o que ha sido sustituida: léela entera antes de aplicarla.

HEAD
  LC_ALL=C awk -v max=140 '
    function flush() {
      if (id == "") return
      if (summary == "") summary = first
      gsub(/\*\*/, "", summary)
      # Byte-based on purpose (LC_ALL=C): same output with mawk and gawk; drop a cut UTF-8 tail.
      if (length(summary) > max) { summary = substr(summary, 1, max); sub(/[\200-\377]+$/, "", summary); summary = summary "…" }
      printf "- **%s** %s%s — %s\n", id, title, (replaced ? " ⚠" : ""), summary
    }
    /^## D-[0-9]+/ {
      flush()
      id = $2; title = $0; sub(/^## D-[0-9]+[^ ]* · /, "", title)
      summary = ""; first = ""; replaced = 0; next
    }
    id != "" && /^## / { flush(); id = ""; next }
    id == "" { next }
    /[Ss]ustitu/ { replaced = 1 }
    summary == "" && /^- \*\*Decisi/ { line = $0; sub(/^- \*\*Decisi[^:]*:\*\* */, "", line); summary = line }
    first == "" && /^- / { first = $0; sub(/^- (\*\*[^*]*:\*\* *)?/, "", first) }
    END { flush() }
  ' "$SRC"
}

if [[ "${1:-}" == "--check" ]]; then
  if ! diff -q <(render) "$DST" >/dev/null 2>&1; then
    echo "docs/ai/DECISIONS-INDEX.md is out of date: run scripts/docs/decisions-index.sh" >&2
    exit 1
  fi
else
  render > "$DST"
fi
