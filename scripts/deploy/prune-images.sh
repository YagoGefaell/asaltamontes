#!/usr/bin/env bash
# T47b: removes old versions of the app images from this server, keeping the newest KEEP (default 3) so a rollback
# does not need the network. Shared by deploy.yml (Pi) and deploy-public.sh (VPS). Never touches volumes and never
# removes the version in APP_VERSION nor an image a container uses (docker refuses and the error is ignored).
#   scripts/deploy/prune-images.sh [--dry-run] [--keep N]
# Environment:
#   APP_VERSION   version that is being deployed: always kept
#   IMAGE_REPOS   space-separated repositories to prune (default: the backend and frontend images in GHCR)
set -euo pipefail

KEEP=3
DRY_RUN=0
while [ $# -gt 0 ]; do
  case "$1" in
    --dry-run) DRY_RUN=1 ;;
    --keep)
      shift
      KEEP=${1:-}
      if ! [[ "$KEEP" =~ ^[0-9]+$ ]] || [ "$KEEP" -lt 1 ]; then echo "--keep needs a number >= 1" >&2; exit 2; fi
      ;;
    -h|--help) sed -n '2,9p' "$0"; exit 0 ;;
    *) echo "Unknown option: $1" >&2; exit 2 ;;
  esac
  shift
done

IMAGE_REPOS=${IMAGE_REPOS:-ghcr.io/yagogefaell/asaltamontes-backend ghcr.io/yagogefaell/asaltamontes-frontend}

for repo in $IMAGE_REPOS; do
  # Release tags (vX.Y.Z) present locally, newest first. Short-SHA tags and `local` are never version tags.
  mapfile -t versions < <(docker image ls "$repo" --format '{{.Tag}}' | grep -E '^v[0-9]+\.[0-9]+\.[0-9]+$' | sort -uV -r || true)
  if [ "${#versions[@]}" -le "$KEEP" ]; then
    echo "$repo: ${#versions[@]} version(s), nothing to remove"
    continue
  fi
  for old in "${versions[@]:$KEEP}"; do
    [ "$old" != "${APP_VERSION:-}" ] || continue
    id=$(docker image inspect -f '{{.Id}}' "$repo:$old" | sed 's/^sha256://' | cut -c1-12)
    # Every tag of that image (version and short SHA), otherwise the layers stay on disk under the SHA tag
    mapfile -t tags < <(docker image ls "$repo" --format '{{.ID}} {{.Tag}}' | awk -v id="$id" '$1 == id { print $2 }')
    for tag in "${tags[@]}"; do
      if [ "$DRY_RUN" = 1 ]; then
        echo "[dry-run] docker rmi $repo:$tag"
      elif docker rmi "$repo:$tag" >/dev/null 2>&1; then
        echo "removed $repo:$tag"
      else
        echo "kept $repo:$tag (in use)"
      fi
    done
  done
done

# Layers left without a tag by the removals above
if [ "$DRY_RUN" = 1 ]; then echo "[dry-run] docker image prune -f"; else docker image prune -f >/dev/null; fi
