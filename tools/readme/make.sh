#!/bin/bash
# Makes the README's banner and the pictures in docs/FEATURES.md again: draws the demo pages, photographs the real screens on them
# (tools/shots.sh), and sets those on the cards in cards.html. Needs node with Playwright and Pillow.
# Usage: tools/readme/make.sh [--cards] (only the cards, with the screens from last time)
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)
export SHOTS_WORK=${SHOTS_WORK:-${TMPDIR:-/tmp}/securify-shots}
W=$SHOTS_WORK/readme
mkdir -p "$W/fonts"
rm -rf "$W/cards"
if [ ! -f "$W/fonts/fonts.css" ]; then
    (cd "$W" && npm install --silent --no-save --prefix . @fontsource-variable/bricolage-grotesque @fontsource-variable/figtree)
    cp "$W"/node_modules/@fontsource-variable/{bricolage-grotesque/files/bricolage-grotesque-latin-wght-normal,figtree/files/figtree-latin-wght-normal}.woff2 "$W/fonts/"
    cat > "$W/fonts/fonts.css" <<'C'
@font-face{font-family:"Bricolage Grotesque";src:url(bricolage-grotesque-latin-wght-normal.woff2);font-weight:200 800}
@font-face{font-family:Figtree;src:url(figtree-latin-wght-normal.woff2);font-weight:300 900}
C
fi
if [ "${1:-}" != --cards ]; then
    node "$HERE/pages.mjs" "$W" "$SHOTS_WORK/pages"
    "$HERE/../shots.sh" '*ScreensTestReadme*'
fi
node "$HERE/cards.mjs" "$W" "$SHOTS_WORK/pictures"
python3 - "$W/cards" "$HERE/../../docs/readme" <<'P'
import sys
from pathlib import Path
from PIL import Image
out = Path(sys.argv[2]); out.mkdir(parents=True, exist_ok=True)
for f in sorted(Path(sys.argv[1]).glob("*.png")):
    to = out / (f.stem + ".webp")
    Image.open(f).save(to, quality=86, method=6)
    print(f"{to.name} {to.stat().st_size // 1024} KB")
P
