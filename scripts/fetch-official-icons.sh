#!/bin/sh
# Downloads the official Satisfactory pictures (item icons + the transparent building renders of the build menu)
# for the "Game pictures" setting into src/main/resources/META-INF/resources/icons/official/.
#
# The pictures are game assets (© Coffee Stain Studios) and are NOT in the git repo. They come from the
# SatisfactoryTools repo (extracted from the game files), pinned to one commit. Without them the app works as
# before and the setting only offers PioneerLab's own drawn icons.
#
# Usage (repo root): sh scripts/fetch-official-icons.sh   (needs curl or wget, runs again only for missing files)
set -u
COMMIT=fb43f813c03eb306b0e8d0047a8c53ae010044e0
BASE="https://raw.githubusercontent.com/greeny/SatisfactoryTools/$COMMIT/www/assets/images/items"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
TARGET="$ROOT/src/main/resources/META-INF/resources/icons/official"
mkdir -p "$TARGET/resources" "$TARGET/machines"

download() {
    if command -v curl >/dev/null 2>&1; then
        curl -fsSL --retry 2 -o "$2" "$1"
    else
        wget -q -O "$2" "$1"
    fi
}

tr -d '\r' < "$ROOT/scripts/official-icons.tsv" | while IFS="$(printf '\t')" read -r name source; do
    case "$name" in ''|'#'*) continue ;; esac
    file="$TARGET/$name.png"
    [ -s "$file" ] && continue
    # items are shown small (chips, lists): 64 px; machines get the 256 px render
    case "$name" in machines/*) size=256 ;; *) size=64 ;; esac
    if download "$BASE/${source}_$size.png" "$file.part"; then
        mv "$file.part" "$file"
    else
        rm -f "$file.part"
        echo "could not download $name ($source)" >&2
    fi
done
echo "official pictures: $(find "$TARGET" -name '*.png' | wc -l) files in $TARGET"
