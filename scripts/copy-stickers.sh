#!/usr/bin/env bash
# Copies the sticker SVGs the app actually shows from the wiki into core/ui's compose resources,
# named by manifest id (core/ui/src/commonMain/composeResources/files/stickers/<id>.svg).
#
#   scripts/copy-stickers.sh                          # copy, and remove stickers no longer referenced
#   scripts/copy-stickers.sh --check                  # exit 1 if the copied set is out of date
#   STICKERS_DIR=path/to/stickers scripts/copy-stickers.sh
#
# Referenced ids are every GroceryCatalogEntry("<id>", ...) in GroceryCatalog.kt, plus the ids listed
# one per line in scripts/sticker-ids.txt (for pictures used outside the catalog; # starts a comment).
# Rerun whenever either changes and commit the result. Only referenced stickers are bundled, to keep
# the apps small.
set -euo pipefail

root="$(cd "$(dirname "$0")/.." && pwd)"
stickers="${STICKERS_DIR:-$root/../rise-dc-wiki/raw/design/stickers}"
manifest="$stickers/manifest.csv"
catalog="$root/core/data/src/commonMain/kotlin/org/hack4impact/risedc/core/data/grocery/GroceryCatalog.kt"
extra="$root/scripts/sticker-ids.txt"
out="$root/core/ui/src/commonMain/composeResources/files/stickers"
check=false
[[ "${1:-}" == "--check" ]] && check=true

[[ -f "$manifest" ]] || { echo "No manifest at $manifest (set STICKERS_DIR)" >&2; exit 1; }

ids="$(
  {
    grep -oE 'GroceryCatalogEntry\("[^"]+"' "$catalog" | sed -E 's/.*\("//; s/"$//'
    [[ -f "$extra" ]] && sed -E 's/#.*//; s/[[:space:]]//g' "$extra" | grep -v '^$' || true
  } | sort -u
)"

tmp="$(mktemp -d)"
trap 'rm -rf "$tmp"' EXIT
status=0
for id in $ids; do
  # file,id,... : the first two columns never contain commas.
  file="$(awk -F, -v id="$id" 'NR > 1 && $2 == id { print $1; exit }' "$manifest")"
  if [[ -z "$file" || ! -f "$stickers/$file" ]]; then
    echo "Sticker $id is not in the manifest" >&2
    status=1
    continue
  fi
  cp "$stickers/$file" "$tmp/$id.svg"
done
[[ $status -eq 0 ]] || exit $status

if $check; then
  if diff -r -q "$tmp" "$out" >/dev/null 2>&1; then
    echo "Stickers are up to date."
  else
    echo "Stickers are out of date; run scripts/copy-stickers.sh" >&2
    exit 1
  fi
else
  mkdir -p "$out"
  rm -f "$out"/*.svg
  cp "$tmp"/*.svg "$out"/
  echo "Copied $(ls "$out" | wc -l | tr -d ' ') stickers ($(du -ch "$out"/*.svg | tail -1 | cut -f1)) to ${out#"$root"/}"
fi
