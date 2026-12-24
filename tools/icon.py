"""Draws secur-ify's mark, a tilted globe with a keyhole, into every file that holds it:
the launcher icon, the mark inside the app (ic_mark) and docs/icon.svg.
Change the shape or colours here, then: pip install skia-pathops && python3 tools/icon.py"""
from math import cos, radians, sin
from pathlib import Path as File

from pathops import LineCap, LineJoin, Path, PathVerb, difference, intersection

ROOT = File(__file__).resolve().parent.parent
RES = ROOT / "app/src/main/res"
MID, R, LENS, GAP, TILT = 54, 27, 12.2, 3.5, 20  # on Android's 108 dp canvas, where a round of 66 is always seen
BLUE, SKY, TEAL, HOLE = "4A6BFF", "2496EE", "12CFA0", "1B57C9"
K = 0.5522847


def oval(rx, ry):
    p, x, y = Path(), MID, MID
    p.moveTo(x, y - ry)
    p.cubicTo(x + rx * K, y - ry, x + rx, y - ry * K, x + rx, y)
    p.cubicTo(x + rx, y + ry * K, x + rx * K, y + ry, x, y + ry)
    p.cubicTo(x - rx * K, y + ry, x - rx, y + ry * K, x - rx, y)
    p.cubicTo(x - rx, y - ry * K, x - rx * K, y - ry, x, y - ry)
    p.close()
    return p


def line(y, bow):
    p = Path()
    p.moveTo(MID - R - 4, y)
    p.quadTo(MID, y + 2 * bow, MID + R + 4, y)
    p.stroke(GAP, LineCap.BUTT_CAP, LineJoin.MITER_JOIN, 4)
    return p


def keyhole(s=1.0):
    p, x, y = Path(), MID, MID - 0.6
    a = lambda dx, dy: (x + dx * s, y + dy * s)
    r = 6.8
    c = -2.8
    p.moveTo(*a(0, c - r))
    p.cubicTo(*a(r * K, c - r), *a(r, c - r * K), *a(r, c))
    p.cubicTo(*a(r, c + 2.6), *a(5.5, c + 4.7), *a(3.5, 3.1))
    p.lineTo(*a(5.3, 9.7))
    p.cubicTo(*a(5.6, 10.7), *a(4.9, 11.6), *a(3.85, 11.6))
    p.lineTo(*a(-3.85, 11.6))
    p.cubicTo(*a(-4.9, 11.6), *a(-5.6, 10.7), *a(-5.3, 9.7))
    p.lineTo(*a(-3.5, 3.1))
    p.cubicTo(*a(-5.5, c + 4.7), *a(-r, c + 2.6), *a(-r, c))
    p.cubicTo(*a(-r, c - r * K), *a(-r * K, c - r), *a(0, c - r))
    p.close()
    return p


def cut(op, one, *others):
    out = Path()
    op([one], list(others), out.getPen())
    return out


def tilt(p, by=TILT):
    c, s = cos(radians(by)), sin(radians(by))
    return p.transform(c, s, -s, c, MID - c * MID + s * MID, MID - s * MID - c * MID)


def text(p, dx=0.0):
    """The path as Android and SVG write it, moved by [dx] both ways."""
    n = lambda pts: " ".join(f"{x + dx:.2f},{y + dx:.2f}" for x, y in pts)
    letter = {PathVerb.MOVE: "M", PathVerb.LINE: "L", PathVerb.QUAD: "Q", PathVerb.CUBIC: "C", PathVerb.CLOSE: "Z"}
    return "".join(letter[v] + n(pts) for v, pts in p)


lens = tilt(oval(LENS, R))
sides = tilt(cut(difference, oval(R, R), oval(LENS + GAP, R + 2), line(43.6, -2.5), line(64.4, 2.5)))
hole = keyhole()
door = cut(difference, lens, hole)

HEAD = '<?xml version="1.0" encoding="utf-8"?>\n<!-- {} Made by tools/icon.py. -->\n'
SPACE = 'xmlns:android="http://schemas.android.com/apk/res/android"'


def vector(note, size, paths, dp=None):
    dp = dp or size
    body = "".join(
        f'    <path android:fillColor="#{color}" android:fillAlpha="{alpha}"\n        android:pathData="{d}" />\n'
        for color, alpha, d in paths
    )
    return (
        HEAD.format(note) + f'<vector {SPACE}\n    android:width="{dp}dp" android:height="{dp}dp"\n'
        f'    android:viewportWidth="{size}" android:viewportHeight="{size}">\n{body}</vector>\n'
    )


W = "FFFFFFFF"
BOX = 2 * R + 2
(RES / "drawable/ic_launcher_fg.xml").write_text(vector(
    "The launcher icon's picture: a tilted globe, and a keyhole for what stays yours.", 108,
    [(W, 0.76, text(sides)), (W, 1, text(lens)), ("FF" + HOLE, 1, text(hole))]))
(RES / "drawable/ic_launcher_mono.xml").write_text(vector(
    "The launcher icon in one colour, for themed icons.", 108, [(W, 1, text(sides)), (W, 1, text(door))]))
(RES / "drawable/ic_mark.xml").write_text(vector(
    "secur-ify's mark for use inside the app. White, so it can be tinted.", BOX,
    [(W, 0.76, text(sides, R + 1 - MID)), (W, 1, text(door, R + 1 - MID))], 24))
(RES / "drawable/ic_launcher_bg.xml").write_text(HEAD.format("The launcher icon's background, lit from the top left.") + f'''<vector {SPACE}
    xmlns:aapt="http://schemas.android.com/aapt"
    android:width="108dp" android:height="108dp"
    android:viewportWidth="108" android:viewportHeight="108">
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="linear" android:startX="18" android:startY="18" android:endX="90" android:endY="90">
                <item android:offset="0" android:color="#FF{BLUE}" />
                <item android:offset="0.5" android:color="#FF{SKY}" />
                <item android:offset="1" android:color="#FF{TEAL}" />
            </gradient>
        </aapt:attr>
    </path>
    <path android:pathData="M0,0h108v108h-108z">
        <aapt:attr name="android:fillColor">
            <gradient android:type="radial" android:centerX="34" android:centerY="22" android:gradientRadius="62"
                android:startColor="#40FFFFFF" android:endColor="#00FFFFFF" />
        </aapt:attr>
    </path>
</vector>
''')
(ROOT / "docs/icon.svg").write_text(f'''<svg xmlns="http://www.w3.org/2000/svg" viewBox="18 18 72 72" width="512" height="512" role="img" aria-label="secur-ify">
<!-- Made by tools/icon.py -->
<defs>
<linearGradient id="a" gradientUnits="userSpaceOnUse" x1="18" y1="18" x2="90" y2="90"><stop stop-color="#{BLUE}"/><stop offset=".5" stop-color="#{SKY}"/><stop offset="1" stop-color="#{TEAL}"/></linearGradient>
<radialGradient id="b" gradientUnits="userSpaceOnUse" cx="34" cy="22" r="62"><stop stop-color="#fff" stop-opacity=".25"/><stop offset="1" stop-color="#fff" stop-opacity="0"/></radialGradient>
</defs>
<rect x="18" y="18" width="72" height="72" rx="20" fill="url(#a)"/><rect x="18" y="18" width="72" height="72" rx="20" fill="url(#b)"/>
<path fill="#fff" fill-opacity=".76" d="{text(sides)}"/>
<path fill="#fff" d="{text(lens)}"/>
<path fill="#{HOLE}" d="{text(hole)}"/>
</svg>
''')
print("Icon drawn")
