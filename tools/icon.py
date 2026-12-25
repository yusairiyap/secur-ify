"""Draws secur-ify's mark, two layered tabs with a ticked shield on the front one, into every file
that holds it: the launcher icon, the mark inside the app (ic_mark) and docs/icon.svg.
Change the shape or colours here, then: pip install skia-pathops && python3 tools/icon.py"""
from pathlib import Path as File

from pathops import LineCap, LineJoin, Path, PathVerb, difference, union

ROOT = File(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
# Everything is placed on Android's 108 dp canvas, where a round of 66 in the middle is always seen.
GAP = 3.6  # between the two tabs
LIGHT, DEEP, BACK, SHIELD = "4A7DFF", "1746D8", "9FC0FF", "1F52E0"
K = 0.5522847


def tab(x, y, w, h, r):
    p, k = Path(), r * (1 - K)
    p.moveTo(x + r, y)
    p.lineTo(x + w - r, y)
    p.cubicTo(x + w - k, y, x + w, y + k, x + w, y + r)
    p.lineTo(x + w, y + h - r)
    p.cubicTo(x + w, y + h - k, x + w - k, y + h, x + w - r, y + h)
    p.lineTo(x + r, y + h)
    p.cubicTo(x + k, y + h, x, y + h - k, x, y + h - r)
    p.lineTo(x, y + r)
    p.cubicTo(x, y + k, x + k, y, x + r, y)
    p.close()
    return p


def shield(x, y):
    """Around the middle [x], [y]. The right side is written down, the left side mirrors it."""
    steps = [
        ((3.6, -11.4), (7.6, -10.0), (12.0, -9.7)),
        ((12.9, -9.6), (13.5, -9.0), (13.5, -8.1)),
        ((13.5, -5.7), (13.5, -3.2), (13.5, -0.8)),
        ((13.5, 7.3), (8.2, 12.6), (0.7, 15.1)),
        ((0.5, 15.2), (0.2, 15.2), (0.0, 15.2)),
    ]
    p, at = Path(), (0.0, -14.4)
    p.moveTo(x, y + at[1])
    back = []
    for a, b, c in steps:
        p.cubicTo(x + a[0], y + a[1], x + b[0], y + b[1], x + c[0], y + c[1])
        back.append((b, a, at))
        at = c
    for a, b, c in reversed(back):
        p.cubicTo(x - a[0], y + a[1], x - b[0], y + b[1], x - c[0], y + c[1])
    p.close()
    return p


def tick():
    p = Path()
    p.moveTo(42.8, 59.3)
    p.lineTo(47.3, 63.8)
    p.lineTo(55.6, 54.8)
    p.stroke(4, LineCap.ROUND_CAP, LineJoin.ROUND_JOIN, 4)
    p.convertConicsToQuads()
    return joined(p)


def cut(one, other):
    out = Path()
    difference([one], [other], out.getPen())
    return out


def joined(*parts):
    out = Path()
    union(parts, out.getPen())
    return out


def text(p, dx=0.0, dy=0.0):
    """The path as Android and SVG write it, moved by [dx] and [dy]."""
    n = lambda pts: " ".join(f"{x + dx:.2f},{y + dy:.2f}" for x, y in pts)
    letter = {PathVerb.MOVE: "M", PathVerb.LINE: "L", PathVerb.QUAD: "Q", PathVerb.CUBIC: "C", PathVerb.CLOSE: "Z"}
    return "".join(letter[v] + n(pts) for v, pts in p)


front = tab(27, 38, 44, 42, 11.5)
behind = cut(tab(41, 27, 40.5, 41, 11.5), tab(27 - GAP, 38 - GAP, 44 + 2 * GAP, 42 + 2 * GAP, 11.5 + GAP))
guard, check = shield(49, 59), tick()
# In one colour the shield is a hole in the tab, and the tick stands in it.
cutout = joined(cut(front, guard), check)

HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- {} Made by tools/icon.py. -->\n'
SPACE = 'xmlns:android="http://schemas.android.com/apk/res/android"'


def vector(note, size, paths, dp=None):
    dp = dp or size
    body = "".join(
        f'    <path android:fillColor="#FF{color}" android:fillAlpha="{alpha}"\n        android:pathData="{d}" />\n'
        for color, alpha, d in paths
    )
    return (
        HEAD.format(note) + f'<vector {SPACE}\n    android:width="{dp}dp" android:height="{dp}dp"\n'
        f'    android:viewportWidth="{size}" android:viewportHeight="{size}">\n{body}</vector>\n'
    )


W = "FFFFFF"
MOVE = (28 - 54.25, 28 - 53.5)  # the middle of the two tabs, put in the middle of a 56 canvas
(RES / "drawable/ic_launcher_fg.xml").write_text(vector(
    "The launcher icon's picture: two tabs, the front one with a ticked shield.", 108,
    [(BACK, 1, text(behind)), (W, 1, text(front)), (SHIELD, 1, text(guard)), (W, 1, text(check))]))
(RES / "drawable/ic_launcher_mono.xml").write_text(vector(
    "The launcher icon in one colour, for themed icons.", 108, [(W, 0.55, text(behind)), (W, 1, text(cutout))]))
(RES / "drawable/ic_mark.xml").write_text(vector(
    "secur-ify's mark for use inside the app. White, so it can be tinted.", 56,
    [(W, 0.55, text(behind, *MOVE)), (W, 1, text(cutout, *MOVE))], 24))
(RES / "drawable/ic_launcher_bg.xml").write_text(HEAD.format("The launcher icon's background, lit from the top left.") + f'''<vector {SPACE}
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="0" android:startY="0" android:endX="108" android:endY="108">
                <item android:offset="0" android:color="#FF{LIGHT}" />
                <item android:offset="1" android:color="#FF{DEEP}" />
            </gradient>
        </aapt:attr>
    </path>
</vector>
''')
(ROOT / "docs/icon.svg").write_text(f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" width="512" height="512" role="img" aria-label="secur-ify">
<!-- Made by tools/icon.py -->
<defs><linearGradient id="a" gradientUnits="userSpaceOnUse" x1="0" y1="0" x2="108" y2="108"><stop stop-color="#{LIGHT}"/><stop offset="1" stop-color="#{DEEP}"/></linearGradient></defs>
<rect x="18" y="18" width="72" height="72" rx="21" fill="url(#a)"/>
<path fill="#{BACK}" d="{text(behind)}"/>
<path fill="#fff" d="{text(front)}"/>
<path fill="#{SHIELD}" d="{text(guard)}"/>
<path fill="#fff" d="{text(check)}"/>
</svg>
''')
print("Icon drawn")
