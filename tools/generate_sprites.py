#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.11"
# dependencies = ["Pillow==12.0.0", "numpy==2.3.5"]
# ///
"""Generate the room, props, UI and launcher art.

Deterministic: re-running yields identical pixels. Outputs to
app/src/main/res/. The cat has its own generator, tools/generate_cat.py.

Everything is drawn at one shared art resolution (a phone is about 180 art
pixels wide) and scaled by whole device pixels at runtime, so never resize an
individual sprite: redraw it at the size it should appear.
"""
from __future__ import annotations

import math
import random

import numpy as np
from generate_cat import STAGES, bowl, sit
from PIL import Image
from pixelart import (
    BLUE, BROWN, CREAM, FLOOR, GOLD, GREEN, GREY, INK, ORANGE, OUTLINE, PINK, PLUM, RED, RES, TEAL, WHITE, WOOD,
    Canvas, bezier, hex_rgba,
)  # fmt: skip

KEY = {
    "K": INK, "O": OUTLINE, "W": WHITE, "c": CREAM[2], "C": CREAM[3], "d": CREAM[1], "D": CREAM[0],
    "r": RED[2], "R": RED[1], "p": RED[3], "P": RED[4], "q": RED[0],
    "y": GOLD[3], "Y": GOLD[4], "o": GOLD[2], "h": GOLD[1],
    "b": BLUE[3], "B": BLUE[2], "l": BLUE[4], "n": BLUE[1], "L": BLUE[5],
    "g": GREEN[2], "G": GREEN[3], "e": GREEN[1],
    "w": WOOD[3], "x": WOOD[2], "X": WOOD[1], "z": WOOD[4],
    "a": GREY[3], "A": GREY[4], "s": GREY[2], "S": GREY[1],
    "m": PLUM[3], "M": PLUM[2], "v": PLUM[4], "V": PLUM[1],
}  # fmt: skip


def art(name, rows, outline=None):
    pad = 1 if outline else 0
    c = Canvas(len(rows[0]) + pad * 2, len(rows) + pad * 2)
    c.stamp(pad, pad, rows, KEY)
    if outline:
        c.outline(outline)
    c.save(name)
    return c


# -- room shell --------------------------------------------------------------

WALL = [hex_rgba(h) for h in ("#5f9c97", "#73afa3", "#80baab", "#93c8b5", "#b4dcc4")]


def wall():
    """Striped wallpaper with a paw-and-sprig motif. Tiles both ways."""
    c = Canvas(32, 32)
    c.rect(0, 0, 32, 32, WALL[2])
    for x in (0, 16):
        c.rect(x, 0, 8, 32, WALL[1])
        c.rect(x, 0, 1, 32, WALL[0])
        c.rect(x + 8, 0, 1, 32, WALL[3])
        for y in range(1, 32, 4):
            c.dot(x + 4, y, WALL[2])
    sprig = [".L.", "LLL", ".L.", ".L."]
    k = {"L": WALL[4]}
    c.stamp(11, 4, ["L.L.L", ".....", ".LLL.", "LLLLL", ".L.L."], k)
    c.stamp(27, 20, ["L.L.L", ".....", ".LLL.", "LLLLL", ".L.L."], k)
    c.stamp(12, 21, sprig, k)
    c.stamp(28, 5, sprig, k)
    c.save("wall")

    c = Canvas(16, 9)
    for y, col in enumerate([CREAM[3], CREAM[3], CREAM[2], CREAM[2], CREAM[1], CREAM[2], CREAM[1], CREAM[0], WALL[0]]):
        c.rect(0, y, 16, 1, col)
    c.save("crown")

    # Wainscot: moulding, recessed panels, skirting board.
    c = Canvas(28, 40)
    c.rect(0, 0, 28, 40, CREAM[2])
    c.rect(0, 0, 28, 1, WHITE)
    c.rect(0, 1, 28, 2, CREAM[3])
    c.rect(0, 3, 28, 1, CREAM[1])
    c.rect(0, 4, 28, 1, CREAM[0])
    c.rect(3, 8, 22, 20, CREAM[1])
    c.rect(4, 9, 21, 19, CREAM[3])
    c.rect(4, 9, 20, 18, hex_rgba("#f5d7b1"))
    c.rect(4, 9, 20, 1, CREAM[1])
    c.rect(4, 9, 1, 18, CREAM[1])
    c.rect(0, 5, 1, 27, CREAM[1])
    c.rect(1, 5, 1, 27, CREAM[3])
    c.rect(0, 32, 28, 1, CREAM[0])
    c.rect(0, 33, 28, 1, WHITE)
    c.rect(0, 34, 28, 4, CREAM[3])
    c.rect(0, 38, 28, 1, CREAM[1])
    c.rect(0, 39, 28, 1, WOOD[0])
    c.save("wainscot")


def floor():
    """Staggered planks with grain and knots."""
    rng = random.Random(7)
    c = Canvas(96, 40)
    for row in range(4):
        y = row * 10
        joints = [(row * 37 + 11) % 96, (row * 37 + 59) % 96]
        joints.sort()
        for x in range(96):
            plank = sum(x >= j for j in joints) % 2
            c.rect(x, y, 1, 10, FLOOR[3 + (plank + row) % 2])
        c.rect(0, y, 96, 1, FLOOR[5])
        c.rect(0, y + 9, 96, 1, FLOOR[1])
        for _ in range(6):
            gx, gy, w = rng.randrange(96), y + rng.randrange(2, 8), rng.randrange(5, 17)
            for i in range(w):
                x = (gx + i) % 96
                base = c.px[gy, x]
                c.dot(x, gy, FLOOR[3] if tuple(base) == FLOOR[4] else FLOOR[2])
        for j in joints:
            c.rect(j, y, 1, 9, FLOOR[1])
            c.rect((j + 1) % 96, y + 1, 1, 8, FLOOR[5])
            c.dot((j + 3) % 96, y + 3, FLOOR[1])
            c.dot((j - 3) % 96, y + 3, FLOOR[1])
        if row % 2:
            c.stamp(rng.randrange(8, 88), y + 4, [".rr.", "r..r", ".rr."], {"r": FLOOR[2]})
    c.save("floor")


# -- sky through the window --------------------------------------------------


def cloud(c, x, y, s, cols):
    for dx, dy, r in ((-5, 1, 3), (0, -1, 4.5), (5, 1, 3.4)):
        for wrap in (-c.w, 0, c.w):
            c.fill(c.ellipse(x + dx * s + wrap, y + dy * s, r * s * 1.2, r * s), cols, clip=c.ys < y + 3 * s)


def clouds(name, cols):
    """See-through strip that drifts across the still sky. Wraps sideways and stays above the hills."""
    c = Canvas(96, 32)
    cloud(c, 20, 14, 1.0, cols)
    cloud(c, 68, 22, 0.75, cols)
    c.save(name)


def sky(name, bands, stars=False, hills=None, moon=False):
    """Everything outside that stays put. Only the 48 columns behind the panes are kept."""
    c = Canvas(96, 52)
    cols = [hex_rgba(b) for b in bands]
    n = len(cols)
    for y in range(52):
        f = y / 44 * (n - 1)
        i = min(int(f), n - 2)
        for x in range(96):
            # Ordered dither between bands, the way 16-bit skies were done.
            t = ((x % 2) * 2 + (y % 2) * 3) % 4 / 4 + 0.125
            c.dot(x, y, cols[i + 1] if f - i > t else cols[i])
    if stars:
        rng = random.Random(3)
        for _ in range(26):
            c.dot(rng.randrange(96), rng.randrange(32), GOLD[5] if rng.random() < 0.5 else BLUE[4])
        for x, y in ((12, 8), (70, 14)):
            c.stamp(x, y, [".l.", "lWl", ".l."], KEY)
    if moon:
        c.fill(c.ellipse(46, 13, 7, 7), GOLD[3:])
        c.fill(c.ellipse(49.5, 11, 6, 6), [cols[1]])
    for amp, base, per, col in hills or []:
        for x in range(96):
            y = base + math.sin(x / 96 * math.tau * per) * amp + math.sin(x / 96 * math.tau * per * 3 + 1) * amp * 0.25
            c.rect(x, y, 1, 52, hex_rgba(col))
            c.dot(x, y, tuple(min(255, v + 22) for v in hex_rgba(col)[:3]) + (255,))
    c.px = c.px[:, 24:72]
    c.save(name)


def skies():
    clouds("clouds_dawn", ramp4("#e08aa0", "#ffc0a8", "#ffe3c4"))
    sky("sky_dawn", ["#8d8fd0", "#d79ac0", "#ffb7a0", "#ffe0a6"],
        hills=[(3, 38, 2, "#8a7fa8"), (3, 44, 1, "#6d8d8e")])  # fmt: skip
    clouds("clouds_day", ramp4("#a9cdec", "#e6f3fb", "#ffffff"))
    sky("sky_day", ["#5c9fe0", "#7dbdf0", "#a8daf7", "#dff4f4"],
        hills=[(3, 38, 2, "#7fc0a0"), (3, 44, 1, "#5fa866")])  # fmt: skip
    clouds("clouds_dusk", ramp4("#8f4f8c", "#d9708a", "#ffa27c"))
    sky("sky_dusk", ["#5b4a96", "#b0609c", "#f0806e", "#ffc870"],
        hills=[(3, 38, 2, "#6d4a7c"), (3, 44, 1, "#4d3f63")])  # fmt: skip
    sky("sky_night", ["#191a45", "#25285e", "#363c7d", "#4b5796"], stars=True, moon=True,
        hills=[(3, 38, 2, "#2a2f63"), (3, 44, 1, "#1d2248")])  # fmt: skip


def ramp4(*h):
    return [hex_rgba(x) for x in h]


# -- furniture ---------------------------------------------------------------


def curtain_row(c, y, outer, w, left, fold_scale=1.0):
    """One row of a red curtain in folds, [w] pixels inward from its [outer] edge."""
    step = 1 if left else -1
    for i in range(w):
        fold = math.sin(i * 1.5 * fold_scale + y * 0.05) * 1.3 + (0.6 if left else 0)
        c.dot(outer + i * step, y, RED[3 if fold > 0.9 else 2 if fold > -0.5 else 1])
    c.dot(outer + w * step, y, RED[0])
    c.dot(outer - step, y, RED[0])


def curtains():
    """The curtains from the gold ties down to the floor, wide enough at the bottom for a cat."""
    for left in (True, False):
        c = Canvas(36, 66)
        for y in range(65):
            # Swells out quickly under the tie, then falls almost straight.
            spread = 1 - (1 - min(1.0, y / 60)) ** 2.4
            out = 12 - round(11 * spread)
            w = 9 + round(24 * spread)
            curtain_row(c, y, out if left else 35 - out, w, left, fold_scale=1 - 0.55 * spread)
            if y in (62, 63):
                for i in range(w):
                    c.dot(out + i if left else 35 - out - i, y, GOLD[2 + (i + y) % 2])
        for x in range(36):
            if c.px[64, x, 3]:
                c.dot(x, 64, RED[0])
        c.save("curtain_left" if left else "curtain_right")


def window():
    """Curtained window. The panes are left transparent for the sky."""
    c = Canvas(80, 72)
    c.rect(12, 8, 56, 56, OUTLINE)
    c.rect(13, 9, 54, 54, WOOD[4])
    c.rect(13, 9, 54, 1, WOOD[5])
    c.rect(13, 9, 1, 54, WOOD[5])
    c.rect(16, 12, 48, 47, WOOD[2])
    panes = [(17, 13, 22, 21), (41, 13, 22, 21), (17, 37, 22, 21), (41, 37, 22, 21)]
    c.rect(39, 12, 2, 47, WOOD[4])
    c.rect(16, 34, 48, 3, WOOD[4])
    c.rect(16, 34, 48, 1, WOOD[5])
    c.rect(16, 36, 48, 1, WOOD[2])
    c.rect(9, 62, 62, 5, WOOD[4])
    c.rect(9, 62, 62, 1, WOOD[5])
    c.rect(9, 66, 62, 1, WOOD[2])
    c.rect(8, 67, 64, 1, OUTLINE)
    c.rect(8, 62, 1, 5, OUTLINE)
    c.rect(71, 62, 1, 5, OUTLINE)
    for x, y, w, h in panes:
        c.rect(x, y, w, h, (0, 0, 0, 0))
    # Curtains gathered by a gold tie. Below it they are curtains(), which the cat can hide behind.
    for left in (True, False):
        for y in range(6, 48):
            reach = 21 - 12 * math.sin(min(y / 46, 1) * math.pi / 2)
            curtain_row(c, y, 6 if left else 73, int(reach), left)
        x = 6 if left else 64
        c.rect(x - 1, 45, 11, 2, GOLD[3])
        c.rect(x - 1, 47, 11, 1, GOLD[1])
    # Valance
    for x in range(4, 76):
        drop = 11 + int(2.4 * abs(math.sin((x - 4) / 72 * math.pi * 6)))
        for y in range(4, drop):
            c.dot(x, y, RED[3] if y < 6 else RED[2] if (x // 3) % 4 else RED[1])
        c.dot(x, drop, GOLD[3])
        c.dot(x, drop + 1, RED[0])
    c.rect(2, 1, 76, 3, WOOD[3])
    c.rect(2, 1, 76, 1, WOOD[5])
    c.rect(2, 4, 76, 1, WOOD[1])
    for x in (0, 76):
        c.fill(c.ellipse(x + 2, 2.5, 2.4, 2.4), GOLD[1:5])
    # Succulent on the sill
    c.rect(28, 57, 8, 5, RED[3])
    c.rect(28, 57, 8, 1, RED[4])
    c.rect(34, 58, 2, 4, RED[2])
    for a in range(5):
        ang = math.pi + a * math.pi / 4
        c.fill(c.ellipse(32 + math.cos(ang) * 3, 56 + math.sin(ang) * 3, 2, 2), GREEN[1:5])
    c.save("window")


def leaf(c, spine, wide, tone, stalk=0.3):
    """A leaf along [spine], bare for the first part of it."""
    inside = np.zeros((c.h, c.w), dtype=bool)
    lit = np.zeros((c.h, c.w))
    for i, (x, y) in enumerate(spine):
        t = i / 24
        r = max(0.7, wide * math.sin(math.pi * min(1, max(0, t - stalk) / (1 - stalk)) ** 0.8)) if t > stalk else 0.8
        m = (c.xs - x) ** 2 + (c.ys - y) ** 2 <= r * r
        inside |= m
        lit = np.where(m, -((c.xs - x) * 0.4 + (c.ys - y) * 0.8) / r, lit)
    c.fill((inside, -lit * 0.4, -lit * 0.8), GREEN[1:5], bias=tone - 0.05, line=GREEN[0])
    for x, y in spine[9:23]:
        c.dot(x, y, GREEN[1])


def plant():
    """Big leafy floor plant in a woven pot, bushy enough to hide a cat."""
    c = Canvas(46, 66)
    # Arching leaves, back to front: (tip x, tip y, arch height, width, shade)
    leaves = [
        (8, 13, 4, 5.0, -0.2), (38, 11, 4, 5.0, -0.24), (22, 4, 2, 5.4, -0.12), (4, 25, 10, 5.2, -0.1),
        (42, 24, 10, 5.2, -0.18), (14, 9, 3, 5.2, 0.02), (32, 8, 3, 5.2, -0.04), (4, 37, 16, 5.2, 0.0),
        (42, 38, 16, 5.2, -0.1), (15, 23, 6, 5.6, 0.12), (31, 25, 6, 5.6, 0.06), (7, 46, 20, 4.8, 0.08),
        (39, 47, 20, 4.8, -0.02), (17, 36, 10, 5.4, 0.16), (29, 38, 10, 5.4, 0.08),
    ]  # fmt: skip
    for tx, ty, arch, wide, tone in leaves:
        spine = bezier((23, 50), (23 + (tx - 23) * 0.15, 40 - arch), (23 + (tx - 23) * 0.7, ty - arch * 0.4), (tx, ty), 24)
        leaf(c, spine, wide, tone)
    pot = c.poly([(7, 47), (39, 47), (35.5, 64), (10.5, 64)])
    c.fill(pot, [BROWN[3]], line=OUTLINE)
    for y in range(47, 64):
        for x in range(7, 40):
            if pot[0][y, x]:
                weave = ((x + (y // 2) * 2) // 2) % 2
                lit = 4 if x < 19 else 3 if x < 31 else 2
                c.dot(x, y, BROWN[lit + weave * (lit > 2)])
    c.rect(6, 46, 34, 3, BROWN[5])
    c.rect(6, 48, 34, 1, BROWN[2])
    c.outline()
    c.save("plant")


def fallen_plant():
    """The plant on its side: pot to the left, leaves flattened on the floor, and soil everywhere."""
    c = Canvas(80, 50)
    ground = 45
    # Soil first, as the leaves lie on it.
    c.fill(c.ellipse(29, ground - 1, 15, 5), BROWN[:3], bias=0.1)
    c.fill(c.ellipse(24, ground - 5, 7, 6), BROWN[:3], bias=0.15)
    rng = random.Random(3)
    for _ in range(26):
        x, y = 22 + rng.random() * 40, ground - 1 + rng.random() * 5
        c.stamp(int(x), int(y), rng.choice((["ab"], ["a"], ["ab", ".b"])), {"a": BROWN[1], "b": BROWN[0]})
    leaves = [
        (62, 12, -4, 5.0, -0.2), (72, 30, 2, 5.0, -0.2), (50, 6, -8, 5.0, -0.12), (76, 38, 4, 4.8, -0.14),
        (66, 20, -3, 5.2, -0.04), (40, 7, -10, 4.8, -0.02), (70, 43, 8, 4.6, -0.06), (56, 15, -5, 5.4, 0.04),
        (60, 41, 8, 4.8, 0.0), (61, 30, 1, 5.6, 0.08), (46, 17, -6, 5.2, 0.14), (50, 40, 6, 5.0, 0.1), (48, 30, 0, 5.4, 0.16),
    ]  # fmt: skip
    for tx, ty, arch, wide, tone in leaves:
        spine = bezier((17, 27), (26, 27 + arch), (17 + (tx - 17) * 0.7, ty + arch * 0.4), (tx, ty), 24)
        leaf(c, spine, wide, tone)
    pot = c.poly([(2, 15), (19, 11), (19, 43), (2, 39.5)])
    c.fill(pot, [BROWN[3]], line=OUTLINE)
    for y in range(8, 46):
        for x in range(2, 20):
            if pot[0][y, x]:
                weave = ((y + (x // 2) * 2) // 2) % 2
                lit = 4 if y < 22 else 3 if y < 32 else 2
                c.dot(x, y, BROWN[lit + weave * (lit > 2)])
    c.rect(18, 10, 3, 34, BROWN[5])
    c.rect(18, 10, 1, 34, BROWN[2])
    c.outline()
    c.save("plant_fallen")


def gift():
    """Something small under a big leaf from the plant. The leaf is lifted off when it is opened."""
    c = Canvas(36, 22)
    leaf(c, bezier((1, 19), (7, 8), (22, 2), (34, 18), 24), 7.5, 0.1, stalk=0.12)
    # It sags over a lump in the middle.
    lump = c.ellipse(19, 13, 8, 7)
    c.fill(lump, GREEN[2:6], bias=0.02, clip=c.px[..., 3] > 0)
    for x, y in bezier((4, 14), (10, 7), (22, 5), (33, 17), 30):
        c.dot(x, y, GREEN[1])
    for x, y, dx in ((10, 9, -1), (15, 7, -1), (21, 7, 1), (26, 10, 1)):
        for i in range(1, 5):
            c.dot(x + dx * i * 0.6, y + i, GREEN[1])
    c.outline()
    c.save("gift")


def sock():
    """One of yours, with a hole in the toe."""
    c = Canvas(16, 16)
    c.fill(c.poly([(5, 1), (11, 1), (11, 9), (5, 10)]), BLUE[2:5])
    c.fill(c.tube([(8, 9), (6, 11.5), (3.5, 12)], 3), BLUE[2:5])
    c.rect(5, 1, 6, 2, CREAM[3])
    c.rect(5, 4, 6, 1, RED[3])
    c.rect(5, 7, 6, 1, RED[3])
    c.fill(c.ellipse(9.5, 10.5, 1.8, 1.8), CREAM[2:4])
    c.fill(c.ellipse(2.8, 12, 1.4, 1.8), PLUM[1:3])
    c.outline()
    c.save("sock")


def tangled_curtain():
    """The left curtain, out of its tie and wound around a cat: at rest, wriggling left and right, and about to burst."""
    w, h = 60, 105
    s = Canvas(w * 4, h)
    for i, (dx, dy, wide, tall) in enumerate(((0, 0, 19, 14), (-3, 1, 18, 15), (4, -1, 19, 16), (0, -4, 21, 19))):
        c = Canvas(w, h)
        cx, cy = 29 + dx, h - 2 - tall
        # Cloth lying on the floor around it, with the gold hem.
        c.fill(c.poly([(3, h - 6), (12, h - 13), (50, h - 13), (57, h - 5), (52, h - 2), (6, h - 2)]), RED[0:3], bias=0.2)
        # Hanging from under the valance, over the lump.
        left = bezier((20, 0), (20, 40), (cx - wide * 0.55, cy - tall * 1.9), (cx - wide * 0.9, cy - 2), 20)
        right = bezier((44, 0), (43, 40), (cx + wide * 0.5, cy - tall * 1.9), (cx + wide * 0.88, cy - 3), 20)
        c.fill(c.poly(left + right[::-1]), [RED[2]])
        c.fill(c.ellipse(cx, cy, wide, tall), RED[1:5])
        for k in range(9):
            a = k / 8
            for n in range(120):
                t = n / 119
                y = t * (h - 9)
                j = min(int(np.searchsorted([q[1] for q in left], y)), 20)
                lx, rx = left[j][0], right[j][0]
                if y > cy - 2:
                    # Down the lump, the folds bulge with it.
                    half = wide * math.sqrt(max(0.0, 1 - ((y - cy) / tall) ** 2)) * 0.94
                    lx, rx = cx - half, cx + half
                x = lx + (rx - lx) * a
                if k in (0, 8):
                    continue
                c.dot(x, y, RED[1] if k % 2 else (RED[3] if a < 0.75 else RED[2]))
                if k % 2 and a < 0.6:
                    c.dot(x + 1, y, RED[3])
        for x in range(4, 56):
            y = h - 4 + round(math.sin(x * 0.45 + i) * 0.9)
            c.dot(x, y, GOLD[2 + x % 2])
            c.dot(x, y + 1, GOLD[1])
        c.outline()
        s.paste(c, i * w, 0)
    s.save("curtain_tangled")


def cat_tree():
    """Scratching post with a perch, a dangling toy and a cubby to hide in."""
    c = Canvas(44, 74)
    for x, top in ((5, 12), (29, 32)):
        for y in range(top, 42):
            for i in range(7):
                rope = (y + i // 3) % 3
                col = [GOLD[1], hex_rgba("#d9b07a"), hex_rgba("#efd0a0")][rope]
                if i > 4:
                    col = hex_rgba("#a9764a") if rope == 0 else hex_rgba("#c2935f")
                c.dot(x + i, y, col)
        c.rect(x, top, 1, 42 - top, hex_rgba("#a9764a"))
    for x, y, w in ((1, 7, 22), (20, 27, 23)):
        c.rect(x, y, w, 7, PLUM[3])
        c.rect(x, y, w, 3, PLUM[4])
        c.rect(x, y, w, 1, PLUM[5])
        c.rect(x, y + 6, w, 1, PLUM[2])
        for i in range(x, x + w, 3):
            c.dot(i, y + 7, PLUM[3])
    # The cubby: a carpeted box with a round door.
    c.rect(2, 41, 40, 31, PLUM[3])
    c.rect(2, 41, 40, 3, PLUM[4])
    c.rect(2, 41, 40, 1, PLUM[5])
    c.rect(2, 44, 40, 1, PLUM[2])
    c.rect(39, 45, 3, 27, PLUM[2])
    c.rect(2, 70, 40, 2, PLUM[2])
    for x, y in ((5, 48), (9, 66), (6, 58), (36, 49), (34, 67), (37, 60)):
        c.dot(x, y, PLUM[4])
    door = c.ellipse(21.5, 58.5, 12.5, 11.5)[0] & (c.ys < 70)
    inside = c.ellipse(21.5, 58.5, 11, 10)[0] & (c.ys < 70)
    c.px[door] = PLUM[5]
    c.px[door & (c.xs > 25)] = PLUM[4]
    c.px[inside] = PLUM[0]
    c.px[inside & (c.ys > 67)] = PLUM[1]
    c.rect(37, 34, 1, 8, WHITE)
    c.fill(c.ellipse(37.5, 44.5, 3, 3), RED[1:5], line=OUTLINE)
    c.outline()
    c.save("cat_tree")


def wall_decor():
    # Framed fish, every cat's favourite old master.
    c = Canvas(28, 24)
    c.rect(1, 1, 26, 22, GOLD[2])
    c.rect(1, 1, 26, 1, GOLD[4])
    c.rect(1, 1, 1, 22, GOLD[4])
    c.rect(1, 22, 26, 1, GOLD[0])
    c.rect(26, 1, 1, 22, GOLD[0])
    c.rect(4, 4, 20, 16, GOLD[0])
    c.rect(5, 5, 18, 14, BLUE[3])
    c.rect(5, 14, 18, 5, BLUE[2])
    c.fill(c.ellipse(13.5, 11.5, 5.4, 3.4), ORANGE)
    c.fill(c.poly([(18, 11.5), (22, 8), (22, 15)]), ORANGE[1:3])
    c.dot(10, 10, INK)
    c.rect(14, 9, 1, 5, WHITE)
    c.dot(7, 8, WHITE)
    c.dot(6, 6, BLUE[5])
    c.outline()
    c.save("picture")

    # Two short planks between uprights, for what the cat brings home. Four finds of 16x16 stand on them.
    c = Canvas(52, 46)
    for y in (19, 40):
        c.rect(1, y, 50, 4, WOOD[3])
        c.rect(1, y, 50, 1, WOOD[5])
        c.rect(1, y + 3, 50, 1, WOOD[2])
    for x in (3, 46):
        c.rect(x, 2, 3, 43, WOOD[4])
        c.rect(x, 2, 1, 43, WOOD[5])
        c.rect(x + 2, 2, 1, 43, WOOD[2])
        c.rect(x, 1, 3, 1, WOOD[5])
    c.outline()
    c.save("shelf")


def lead():
    """The way to the park: a red lead over a brass hook."""
    c = Canvas(24, 27)
    c.fill(c.ellipse(12, 5, 4, 3.5), GOLD[1:5])
    for pts in ([(11, 5), (3, 10), (5, 20), (11, 21)], [(12, 5), (22, 11), (19, 21), (12, 20)], [(12, 5), (8, 10), (9, 16), (13, 17)]):
        c.fill(c.tube(bezier(*pts), 1.2), RED[1:4], line=RED[0])
    c.fill(c.ellipse(12, 5, 2.2, 2), GOLD[2:5], line=GOLD[0])
    c.fill(c.tube([(14, 16), (15.5, 20)], 1.3), GREY[2:5])
    ring = c.ellipse(16, 22.5, 2.7, 2.9)[0] & ~c.ellipse(16, 22.5, 1.2, 1.4)[0]
    c.px[ring] = GREY[4]
    c.outline()
    c.save("lead")


def night_light():
    """Mushroom night light that plugs in under the window."""
    for name, on in (("night_light", False), ("night_light_on", True)):
        c = Canvas(14, 14)
        c.rect(5, 7, 4, 5, GOLD[5] if on else CREAM[2])
        c.rect(8, 7, 1, 5, GOLD[3] if on else CREAM[0])
        c.fill(c.ellipse(7, 6.5, 5.6, 5), RED[3:] if on else RED[1:5], clip=c.ys < 8)
        for x, y in ((5, 4), (8, 3), (10, 6), (3, 6)):
            c.dot(x, y, WHITE)
        c.outline()
        c.save(name)


def glow():
    """Dithered halo for the night light, added over the darkened room."""
    c = Canvas(64, 64)
    bayer = [[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]
    for y in range(64):
        for x in range(64):
            level = max(0.0, 1 - math.hypot(x - 31.5, y - 31.5) / 32) * 5
            step = int(level + (bayer[y % 4][x % 4] + 0.5) / 16)
            if step:
                c.dot(x, y, (255, 150, 70, step * 17))
    c.save("glow")


def rug():
    c = Canvas(120, 46)
    cx, cy = 60, 22
    rings = [(58, 21, BLUE[0]), (57, 20, BLUE[2]), (52, 17.6, CREAM[2]), (50, 16.6, BLUE[1]), (40, 12.6, RED[2]),
             (38, 11.7, CREAM[3]), (30, 8.4, BLUE[2]), (28, 7.5, BLUE[3])]  # fmt: skip
    for rx, ry, col in rings:
        c.fill(c.ellipse(cx, cy, rx, ry), [col])
    for a in range(0, 360, 9):
        ang = math.radians(a)
        c.dot(cx + math.cos(ang) * 45, cy + math.sin(ang) * 14.6, GOLD[4])
        c.dot(cx + math.cos(ang) * 45 + 1, cy + math.sin(ang) * 14.6, GOLD[3])
        c.dot(cx + math.cos(ang) * 34, cy + math.sin(ang) * 10, RED[3])
    # Woven texture
    for y in range(46):
        for x in range(120):
            if c.px[y, x, 3] and (x + y * 2) % 4 == 0:
                c.px[y, x, :3] = (c.px[y, x, :3] * 0.94).astype(np.uint8)
    paw = ["...WW...WW...", "...WW...WW...", ".............", "WW...WWW...WW", "WW.WWWWWWW.WW", "..WWWWWWWWW..",
           "..WWWWWWWWW..", "...WWW.WWW..."]  # fmt: skip
    c.stamp(54, 18, paw, {"W": BLUE[5]})
    for a in range(-80, 81, 5):
        for s in (-1, 1):
            ang = math.radians(a)
            c.dot(cx + s * (math.cos(ang) * 59), cy + math.sin(ang) * 21, CREAM[3])
    c.rect(30, 44, 60, 1, (43, 26, 51, 60))
    c.save("rug")


def bed():
    """Cat bed in two layers, so a sleeping cat sits down inside it."""
    back = Canvas(60, 34)
    back.fill(back.ellipse(30, 18, 28, 14), BLUE[1:5], bias=-0.05)
    back.fill(back.ellipse(30, 18.5, 21, 9), CREAM[:4], line=BLUE[0], bias=-0.05)
    for x, y in ((18, 16), (26, 14), (36, 14), (43, 17), (31, 19), (22, 20), (39, 21)):
        back.stamp(x, y, ["p.p", ".p."], {"p": CREAM[1]})
    back.outline()
    back.save("bed_back")

    front = Canvas(60, 34)
    ring = front.ellipse(30, 18, 28, 14)
    hole = front.ellipse(30, 16.5, 22, 9.5)[0]
    front.fill(ring, BLUE[1:5], bias=0.06, clip=(front.ys > 18) & ~hole)
    for a in range(20, 170, 25):
        ang = math.radians(a)
        front.stamp(29 + math.cos(ang) * 25, 18 + math.sin(ang) * 11.4, ["l.", ".l"], KEY)
    front.stamp(26, 26, ["C.CC.C", ".CCCC.", ".CCCC."], KEY)
    solid = front.px[..., 3] > 0
    full = Canvas(60, 34)
    full.px[ring[0]] = OUTLINE
    full.outline()
    rim = (full.px[..., 3] > 0) & ~ring[0] & (front.ys > 18)
    front.px[rim & ~solid] = OUTLINE
    front.save("bed_front")


# -- props -------------------------------------------------------------------


def bowls():
    bowl(filled=False).save("bowl")
    bowl(filled=True).save("bowl_full")


def food():
    c = Canvas(32, 32)
    c.fill(c.poly([(7, 7), (25, 7), (26.5, 30), (5.5, 30)]), [TEAL[2]])
    c.rect(7, 8, 3, 21, TEAL[3])
    c.rect(22, 8, 4, 21, TEAL[1])
    c.rect(6, 28, 20, 2, TEAL[1])
    for x in range(6, 26, 2):
        c.rect(x, 2, 2, 5, TEAL[3] if x % 4 else TEAL[2])
    c.rect(6, 2, 20, 1, TEAL[4])
    c.rect(6, 6, 20, 1, TEAL[0])
    c.fill(c.ellipse(16, 18, 8, 7.4), CREAM[1:], bias=0.1, line=TEAL[0])
    c.fill(c.ellipse(15, 18, 5, 3.2), ORANGE)
    c.fill(c.poly([(18.5, 18), (22.5, 14.5), (22.5, 21.5)]), ORANGE[1:3])
    c.dot(12, 17, INK)
    c.rect(15, 16, 1, 4, ORANGE[4])
    c.outline()
    c.save("food")


def scoop():
    """Slotted litter scoop, handle at top left."""
    c = Canvas(32, 32)
    c.fill(c.tube([(4.5, 4.5), (13, 13)], 2.5), RED[1:5])
    c.dot(4, 4, RED[0])
    body = c.poly([(10, 15), (15, 10), (28, 16), (30, 23), (23, 30), (16, 28)])
    c.fill(body, [GREY[4]], line=OUTLINE)
    c.fill(c.poly([(13, 16.5), (16.5, 13), (26.5, 17.5), (28, 22.6), (22.6, 28), (17.5, 26.5)]), [GREY[2]])
    for i in range(3):
        c.fill(c.tube([(17 + i * 3.4, 23.6 - i * 3.6 + 1), (21 + i * 3, 26 - i * 3)], 0.95), [INK])
    c.fill(c.tube([(11.5, 15), (15, 11.5)], 0.7), [WHITE])
    c.fill(c.tube([(23, 29), (29, 23)], 0.6), [GREY[5]])
    c.outline()
    c.save("scoop")


def brush():
    """Grooming brush seen from the side, handle at bottom left."""
    c = Canvas(32, 32)
    for i in range(6):
        x, y = 13.5 + i * 2.5, 19.5 - i * 2.5
        c.fill(c.tube([(x, y), (x + 5, y + 5)], 0.8), [CREAM[3] if i % 2 else CREAM[1]])
    c.fill(c.tube([(4.5, 27.5), (12, 20)], 2.3), BLUE[1:5])
    c.fill(c.tube([(12, 19), (25, 6)], 3.2), BLUE[1:5])
    c.dot(4, 28, BLUE[0])
    c.outline()
    c.save("brush")


def yarn(c, cx, cy, r, spin):
    c.fill(c.ellipse(cx, cy, r, r), RED[1:5], bias=0.05)
    inside = c.ellipse(cx, cy, r - 0.6, r - 0.6)[0]
    ca, sa = math.cos(spin), math.sin(spin)
    u = (c.xs - cx) * ca + (c.ys - cy) * sa
    v = -(c.xs - cx) * sa + (c.ys - cy) * ca
    bend = u + v * v / (r * 2.2)
    c.px[inside & ((bend % 3.4) < 1.0) & (v < r * 0.25)] = RED[1]
    c.px[inside & (((v + u * u / (r * 2.4)) % 3.4) < 1.0) & (v >= r * 0.25)] = RED[1]
    c.dot(cx - r * 0.45, cy - r * 0.5, RED[5])
    c.dot(cx - r * 0.45 + 1, cy - r * 0.5, RED[5])


def toy():
    c = Canvas(32, 32)
    c.fill(c.tube(bezier((20, 24), (30, 22), (24, 30), (30, 29)), 0.9), [RED[2]])
    yarn(c, 14.5, 16, 11, 0.6)
    c.outline()
    c.save("toy")
    # Rolling strip for the floor: 4 frames of 18x18.
    s = Canvas(72, 18)
    for i in range(4):
        f = Canvas(18, 18)
        yarn(f, 9, 9.5, 7, i * math.pi / 4)
        f.outline()
        s.paste(f, i * 18, 0)
    s.save("yarn")


def toy_mouse(c, x, y, lean):
    """A mouse hanging by its tail from (x, y), its nose [lean] pixels to the side."""

    def at(down, side=0.0):
        return x + lean * (down / 18) ** 1.3 + side, y + down

    c.fill(c.tube([at(0), at(3), at(7)], 0.5), [PINK[2]])
    body = c.tube([at(7.6), at(12)], 3.4, 4.2)
    c.fill(body, GREY[1:4], bias=0.1)
    for side in (-1, 1):
        ex, ey = at(11.6, side * 4.2)
        c.fill(c.ellipse(ex, ey, 2.4, 2.4), GREY[1:4], line=OUTLINE)
        c.fill(c.ellipse(ex, ey, 1.3, 1.3), [PINK[3]])
    c.fill(c.tube([at(12.6), at(16.2)], 3.7, 1.9), GREY[3:6], bias=0.1, line=OUTLINE)
    for side in (-2, 2):
        ex, ey = at(13.6, side)
        c.dot(ex, ey, INK)
    c.dot(*at(17.4), PINK[1])


def mouse():
    """The toy mouse on a string: three 20x20 frames (out to the left, hanging, out to the right) and the tray icon."""
    s = Canvas(60, 20)
    for i, lean in enumerate((-4, 0, 4)):
        f = Canvas(20, 20)
        toy_mouse(f, 10.5, 0.5, lean)
        f.outline()
        s.paste(f, i * 20, 0)
    s.save("mouse")
    c = Canvas(32, 32)
    c.fill(c.tube(bezier((4, 29), (3, 14), (10, 4), (22, 3)), 1.3), BROWN[2:6])
    toy_mouse(c, 22.5, 11, 0)
    c.outline()
    c.fill(c.tube([(22.5, 4), (22.5, 11)], 0.5), [CREAM[3]])
    c.save("mouse_toy")


def poop():
    """Four frames of 20x22, with wafting stink."""
    s = Canvas(80, 22)
    for i in range(4):
        c = Canvas(20, 22)
        for y, rx, ry in ((18.2, 7.6, 2.9), (14.4, 5.6, 2.7), (11.0, 3.5, 2.3)):
            c.fill(c.ellipse(10, y, rx, ry), BROWN[1:5], bias=0.05, line=BROWN[0])
        c.fill(c.poly([(8, 10.5), (12.4, 10.5), (12.2, 6.2)]), BROWN[2:4])
        c.dot(7, 13, BROWN[5])
        c.dot(5, 17, BROWN[5])
        c.dot(6, 17, BROWN[5])
        c.outline()
        for k, x in enumerate((3, 16)):
            for j in range(5):
                y = 8 - ((i + k * 2) % 4) - j
                if y >= 0:
                    c.dot(x + (1 if (j // 2 + i) % 2 else 0), y, GREEN[4][:3] + (210 - j * 34,))
        s.paste(c, i * 20, 0)
    s.save("poop")


def adoption_box(name, w):
    """Room for three kittens, whose heads look out over the front. See LitterBox.kt."""
    back = Canvas(w, 46)
    back.rect(8, 12, w - 16, 14, BROWN[2])
    back.rect(8, 12, w - 16, 2, BROWN[1])
    back.outline()
    back.save(f"{name}_back")
    c = Canvas(w, 46)
    c.rect(6, 18, w - 12, 26, BROWN[4])
    c.rect(6, 18, w - 12, 1, BROWN[5])
    c.rect(w - 12, 19, 6, 25, BROWN[3])
    c.rect(6, 41, w - 12, 3, BROWN[3])
    c.fill(c.poly([(6, 18), (1, 25), (1, 29), (6, 23)]), [BROWN[5]], line=OUTLINE)
    c.fill(c.poly([(w - 6, 18), (w - 1, 25), (w - 1, 29), (w - 6, 23)]), [BROWN[3]], line=OUTLINE)
    for x, y in ((10, 38), (12, 38), (w - 20, 22), (w - 18, 22), (w - 16, 22)):
        c.dot(x, y, BROWN[3])
    # A big heart where the shipping label would go
    c.stamp(w // 2 - 4, 24, [".rr..rr.", "rPPrrppr", "rPpppppr", "rppppprr", ".rppprr.", "..rprr..", "...rr..."], KEY)
    c.outline()
    c.save(f"{name}_front")


def adoption_boxes():
    adoption_box("box", 108)
    adoption_box("box_wide", 150)


# -- UI ----------------------------------------------------------------------


def nine(name, size, fill, frame):
    c = Canvas(size, size)
    n = size - 1
    c.rect(2, 0, size - 4, size, OUTLINE)
    c.rect(1, 1, size - 2, size - 2, OUTLINE)
    c.rect(0, 2, size, size - 4, OUTLINE)
    lit, mid, dark = frame
    c.rect(2, 1, size - 4, size - 2, mid)
    c.rect(1, 2, size - 2, size - 4, mid)
    c.rect(2, 1, size - 4, 1, lit)
    c.rect(1, 2, 1, size - 4, lit)
    c.rect(2, n - 1, size - 4, 1, dark)
    c.rect(n - 1, 2, 1, size - 4, dark)
    c.rect(4, 4, size - 8, size - 8, dark)
    c.rect(5, 5, size - 9, size - 9, lit)
    c.rect(5, 5, size - 10, size - 10, fill)
    c.save(name)
    return c


def flat_nine(name, size, face, lit, dark, tall=0, line=OUTLINE):
    """Chunky button face; [tall] is the visible lip under it."""
    c = Canvas(size, size)
    c.rect(2, 0, size - 4, size, line)
    c.rect(1, 1, size - 2, size - 2, line)
    c.rect(0, 2, size, size - 4, line)
    c.rect(2, 1, size - 4, size - 2, face)
    c.rect(1, 2, size - 2, size - 4, face)
    c.rect(2, 1, size - 4, 1, lit)
    c.dot(1, 2, lit)
    if tall:
        c.rect(1, size - 2 - tall, size - 2, tall, dark)
        c.rect(2, size - 2, size - 4, 1, dark)
    c.save(name)


def ui():
    nine("ui_panel", 16, CREAM[3], (WOOD[4], WOOD[3], WOOD[2]))
    nine("ui_tray", 16, WOOD[1], (WOOD[4], WOOD[3], WOOD[2]))
    flat_nine("ui_slot", 12, hex_rgba("#5a2f3c"), WOOD[0], WOOD[0], line=WOOD[0])
    flat_nine("ui_card", 12, WHITE, WHITE, CREAM[1], tall=2, line=CREAM[0])
    flat_nine("ui_card_active", 12, GOLD[4], GOLD[5], GOLD[2], tall=2, line=GOLD[0])
    flat_nine("ui_button", 12, RED[2], RED[4], RED[1], tall=3)
    flat_nine("ui_button_pressed", 12, RED[1], RED[1], RED[1])
    flat_nine("ui_button_quiet", 12, CREAM[2], CREAM[4], CREAM[1], tall=3)
    flat_nine("ui_button_quiet_pressed", 12, CREAM[1], CREAM[1], CREAM[1])
    flat_nine("ui_button_off", 12, GREY[3], GREY[4], GREY[2], tall=3)
    flat_nine("ui_icon_button", 12, WOOD[3], WOOD[5], WOOD[1], tall=2)
    flat_nine("ui_bubble", 12, WHITE, WHITE, CREAM[1], tall=1)
    flat_nine("ui_bar", 8, PLUM[1], INK, INK)

    # Tail for the bubble; its top row covers the bubble's bottom border.
    c = Canvas(9, 6)
    c.stamp(0, 0, ["OWWWWWWWO", ".OWWWWWO.", ".OWWWWO..", "..OWWO...", "..OWO....", "..OO....."], KEY)
    c.save("ui_bubble_tail")

    for on in (True, False):
        c = Canvas(28, 16)
        c.rect(3, 2, 22, 12, OUTLINE)
        c.rect(1, 4, 26, 8, OUTLINE)
        c.rect(2, 3, 24, 10, OUTLINE)
        body = GREEN if on else GREY
        c.rect(3, 3, 22, 10, body[2])
        c.rect(2, 4, 24, 8, body[2])
        c.rect(3, 3, 22, 2, body[1])
        x = 20 if on else 8
        c.fill(c.ellipse(x, 8, 6.2, 6.2), CREAM[1:], line=OUTLINE, bias=0.1)
        for px, py in ((-2, -2), (0, -3), (2, -2)):
            c.dot(x + px - 0.5, 8 + py, PINK[2] if on else CREAM[0])
        c.rect(x - 2, 8, 3, 2, PINK[2] if on else CREAM[0])
        c.outline()
        c.save("ui_toggle_on" if on else "ui_toggle_off")


def icons():
    art("ic_hunger", [
        "......OOOO..", ".....OPpprO.", "....OPpprrrO", "....OpprrrrO", "....OprrrrRO", "....OrrrrRO.",
        "...OWOrRRO..", "..OWCOOOO...", "OOWCO.......", "OWCO........", "OCWO........", ".OO.........",
    ])  # fmt: skip
    art("ic_clean", [
        "....OOOO....", "..OOLlllOO..", ".OLLlbbblbO.", ".OLWlbbbblO.", "OLWlbbbbblbO", "OllbbbbbbblO",
        "OlbbbbbbblBO", "OlbbbbbblBBO", ".ObbbbblBBO.", ".OBblllBBnO.", "..OOBBBnOO..", "....OOOO....",
    ])  # fmt: skip
    art("ic_happy", [
        "............", ".OOO....OOO.", "OPPpO..OpprO", "OPWppOOppprO", "OPpppppppprO", "OppppppppprO",
        ".OpppppprrO.", "..OpppprrO..", "...OpprrO...", "....OrrO....", ".....OO.....", "............",
    ])  # fmt: skip
    art("ic_energy", [
        "......OOOO..", ".....OYYyO..", "....OYYyO...", "...OYYyO....", "..OYYyOOOO..", ".OYYyyyyoO..",
        ".OOOOyyoO...", "....OyoO....", "...OyoO.....", "...OoO......", "..OoO.......", "..OO........",
    ])  # fmt: skip
    art("ic_menu", [
        "............", "...CC..CC...", "...CC..CC...", "CC.CC..CC.CC", "CC........CC", "CC..CCCC..CC",
        "...CCCCCC...", "..CCCCCCCC..", "..CCCCCCCC..", "..CCCCCCCC..", "...CC..CC...", "............",
    ])  # fmt: skip
    art("ic_settings", [
        "....OOOO....", ".OO.OAAO.OO.", "OAAOOAAOOAAO", "OAaaaaaaaaAO", ".OaaaOOaaaO.", "OOaaO..OaaOO",
        "OAaaO..OaaaO", "OOaaaOOaaaOO", ".OaaaaaaaaO.", "OaasOaaOsaaO", ".OO.OssO.OO.", "....OOOO....",
    ])  # fmt: skip
    art("ic_back", [
        "............", ".....OO.....", "....OCO.....", "...OCCOOOOO.", "..OCCCCCCCO.", ".OCCCCCCCCO.",
        "..OdddddddO.", "...OddOOOOO.", "....OdO.....", ".....OO.....", "............", "............",
    ])  # fmt: skip
    art("ic_star", [
        ".....OO.....", "....OYYO....", "....OYYO....", "OOOOYYyyOOOO", "OYYYYyyyyyoO", ".OYYyyyyyoO.",
        "..OyyyyyoO..", "..OyyyyyoO..", ".OyyyooyyoO.", ".OyooOOooyO.", ".OOO....OOO.", "............",
    ])  # fmt: skip
    art("ic_pencil", [
        "........OO..", ".......OprO.", "......OPprrO", ".....OYOprRO", "....OYyoORO.", "...OYyohOO..",
        "..OYyohO....", ".OCyohO.....", ".OCChO......", ".OOCO.......", ".OOO........", "............",
    ])  # fmt: skip
    # One for each place the cat can still search
    paw = [
        "............", "...XX..XX...", "...XX..XX...", "XX.XX..XX.XX", "XX........XX", "XX..XXXX..XX",
        "...XXXXXX...", "..XXXXXXXX..", "..XXXXXXXX..", "..XXXXXXXX..", "...XX..XX...", "............",
    ]  # fmt: skip
    art("ic_paw", [row.replace("X", "x") for row in paw])
    art("ic_paw_used", [row.replace("X", "d") for row in paw])
    art("ic_home", [
        ".....OO.....", "....OprO....", "...OprrrO...", "..OprrrrrO..", ".OprrrrrrRO.", "OOOOOOOOOOOO",
        ".OCCCCCCCdO.", ".OCCOOOCCdO.", ".OCCOxOCCdO.", ".OCCOxOCCdO.", ".OOOOOOOOOO.", "............",
    ])  # fmt: skip


def particles():
    art("fx_heart", [".OO.OO.", "OPpOprO", "OPppprO", "OppprrO", ".OprrO.", "..OrO..", "...O..."])
    art("fx_zzz", ["OOOOOOO", "OLLLLLO", "OOOOLOO", ".OLLOO.", "OLLOOOO", "OLLLLLO", "OOOOOOO"])
    art("fx_tear", ["..O..", ".OLO.", ".OlO.", "OLlbO", "OlbBO", ".OOO."])
    # Wavy stink lines
    art("fx_yuck", [".g....g....", "..G....G...", "..G....G..g", ".G....G...G", "G....G...G.", "G....G...G.", ".G....G...G", "..G....G..G",
                    "..g....g.g."])  # fmt: skip
    art("fx_crumb", ["Oo.", "ohO", ".O."])
    art("fx_note", ["..OOOOOOO", "..OyyyyyO", "..OyOOOyO", "..OyO.OyO", "OOOyOOOyO", "OyyyOyyyO", "OyyyOyyyO", ".OOO.OOO."])
    # Butterfly: wings open, wings up, 9x8 each
    b = Canvas(18, 8)
    b.stamp(0, 0, [".OO...OO.", "OYYO.OYYO", "OYyOOOyYO", ".OyyOyyO.", "..OOOOO..", ".OyoOoyO.", ".OoO.OoO.", "..O...O.."], KEY)
    b.stamp(9, 0, ["...O.O...", "..OYOYO..", "..OYOYO..", "..OyOyO..", "...OOO...", "..OoOoO..", "..OoOoO..", "...O.O..."], KEY)
    b.save("fx_butterfly")
    # Twinkle: 4 frames of 7x7
    s = Canvas(28, 7)
    frames = [
        [".......", ".......", "...Y...", "..YWY..", "...Y...", ".......", "......."],
        [".......", "...Y...", "...W...", ".YWWWY.", "...W...", "...Y...", "......."],
        ["...Y...", "...W...", "..YWY..", "YWWWWWY", "..YWY..", "...W...", "...Y..."],
        [".......", ".Y...Y.", ".......", "...W...", ".......", ".Y...Y.", "......."],
    ]
    for i, f in enumerate(frames):
        s.stamp(i * 7, 0, f, KEY)
    s.save("fx_sparkle")

    for name, w in (("shadow", 38), ("shadow_small", 28)):
        c = Canvas(w, 7)
        c.fill(c.ellipse(w / 2, 3.5, w / 2, 3.5), [(*INK[:3], 72)])
        c.save(name)


# -- launcher and notification icons -----------------------------------------


def launcher():
    """Adaptive icon at 108 art pixels, plus legacy bitmaps for API < 26."""
    face = sit(STAGES["adult"], 0.6, 1.0)
    big = Canvas(108, 108)
    cat = np.asarray(face.image().resize((128, 128), Image.NEAREST))
    # Scale x2 and crop to head and shoulders, centred in the safe zone.
    ys, xs = np.nonzero(cat[..., 3])
    ox, oy = 54 - 62, 30 - ys.min()
    for y, x in zip(ys, xs, strict=True):
        tx, ty = x + ox, y + oy
        if 0 <= tx < 108 and 0 <= ty < 108:
            big.px[ty, tx] = cat[y, x]
    bg = Canvas(108, 108)
    for y in range(108):
        for x in range(108):
            stripe = ((x + y) // 12) % 2
            bg.dot(x, y, WALL[2 + stripe])
    bg.fill(bg.ellipse(54, 52, 35, 35), [WALL[4]])
    bg.rect(0, 84, 108, 24, FLOOR[3])
    bg.rect(0, 84, 108, 2, WOOD[0])
    for y in range(94, 108, 10):
        bg.rect(0, y, 108, 1, FLOOR[1])
    for density, px in (("mdpi", 108), ("hdpi", 162), ("xhdpi", 216), ("xxhdpi", 324), ("xxxhdpi", 432)):
        d = RES / f"mipmap-{density}"
        d.mkdir(exist_ok=True)
        fg_img = big.image().resize((432, 432), Image.NEAREST).resize((px, px), Image.BOX)
        bg_img = bg.image().resize((432, 432), Image.NEAREST).resize((px, px), Image.BOX)
        fg_img.save(d / "ic_launcher_foreground.png", optimize=True)
        bg_img.save(d / "ic_launcher_background.png", optimize=True)
        # Legacy: the visible 72dp of the adaptive icon with rounded corners.
        size = px * 48 // 108
        legacy = Image.alpha_composite(bg_img, fg_img).crop((px // 6, px // 6, px - px // 6, px - px // 6))
        legacy = legacy.resize((size, size), Image.BOX)
        yy, xx = np.mgrid[0:size, 0:size]
        half, inset, rad = size / 2, size * 0.06, size * 0.2
        q = np.maximum(np.abs(np.stack([xx, yy]) + 0.5 - half) - (half - inset - rad), 0)
        a = np.array(legacy)
        a[..., 3] = np.where(np.hypot(q[0], q[1]) <= rad, 255, 0)
        Image.fromarray(a, "RGBA").save(d / "ic_launcher.png", optimize=True)


def main():
    for draw in (wall, floor, skies, curtains, window, plant, fallen_plant, tangled_curtain, gift, sock, cat_tree, wall_decor, lead, night_light, glow, rug, bed, bowls, food, scoop, toy, brush, mouse, poop,
                 adoption_boxes, ui, icons, particles, launcher):  # fmt: skip
        draw()
    print(f"Wrote sprites to {RES}")


if __name__ == "__main__":
    main()
