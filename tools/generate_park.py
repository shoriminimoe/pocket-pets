#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.11"
# dependencies = ["Pillow==12.0.0", "numpy==2.3.5"]
# ///
"""Generate the park: its scenery, the places to search, and everything there is to find.

Deterministic, and on the same art-pixel grid as the living room. Outputs to
app/src/main/res/. Names start with park_ and find_.
"""
from __future__ import annotations

import math
import random

import numpy as np
from pixelart import (
    BLUE, BROWN, CREAM, GOLD, GREEN, GREY, INK, ORANGE, OUTLINE, PINK, PLUM, RED, RES, TEAL, WHITE, WOOD,
    Canvas, bezier, edge, hex_rgba, near,
)  # fmt: skip

KEY = {
    "K": INK, "O": OUTLINE, "W": WHITE, "c": CREAM[2], "C": CREAM[3], "d": CREAM[1], "D": CREAM[0],
    "r": RED[2], "R": RED[1], "p": RED[3], "P": RED[4], "q": RED[0],
    "y": GOLD[3], "Y": GOLD[4], "o": GOLD[2], "h": GOLD[1],
    "b": BLUE[3], "B": BLUE[2], "l": BLUE[4], "n": BLUE[1], "L": BLUE[5],
    "g": GREEN[2], "G": GREEN[3], "e": GREEN[1], "E": GREEN[4],
    "w": BROWN[3], "x": BROWN[2], "X": BROWN[1], "z": BROWN[4], "Z": BROWN[5],
    "a": GREY[3], "A": GREY[4], "s": GREY[2], "S": GREY[1],
    "m": PLUM[3], "M": PLUM[2], "v": PLUM[4], "V": PLUM[5],
    "i": PINK[2], "I": PINK[3], "j": PINK[1], "t": TEAL[2], "T": TEAL[3],
}  # fmt: skip

GRASS = [hex_rgba(h) for h in ("#4f9a58", "#62ad60", "#74bd68", "#8aca72", "#a9dc84")]
PATH = [hex_rgba(h) for h in ("#a9764f", "#c49468", "#dbb285", "#e9c99c", "#f5dfb6")]
FAR = [hex_rgba(h) for h in ("#3f8a72", "#4f9c78", "#63ad7d", "#7bbd85")]

# -- scenery -----------------------------------------------------------------


def sky(name, bands, far, near, stars=False):
    """Sky down to two rows of hills. Tiles sideways."""
    c = Canvas(270, 170)
    cols = [hex_rgba(b) for b in bands]
    n = len(cols)
    for y in range(170):
        f = y / 140 * (n - 1)
        i = min(int(f), n - 2)
        for x in range(270):
            t = ((x % 2) * 2 + (y % 2) * 3) % 4 / 4 + 0.125
            c.dot(x, y, cols[i + 1] if f - i > t else cols[i])
    if stars:
        rng = random.Random(5)
        for _ in range(90):
            c.dot(rng.randrange(270), rng.randrange(120), GOLD[5] if rng.random() < 0.5 else BLUE[4])
    for base, amp, waves, col in ((128, 9, 2, far), (143, 6, 3, near)):
        for x in range(270):
            a = x / 270 * math.tau * waves
            y = base + math.sin(a) * amp + math.sin(a * 2 + 1) * amp * 0.35
            c.rect(x, y, 1, 170, hex_rgba(col))
            c.dot(x, y, tuple(min(255, v + 22) for v in hex_rgba(col)[:3]) + (255,))
    c.save(name)


def skies():
    sky("park_sky_dawn", ["#8d8fd0", "#d79ac0", "#ffb7a0", "#ffe0a6"], "#a08fb4", "#7f9a9a")
    sky("park_sky_day", ["#5c9fe0", "#7dbdf0", "#a8daf7", "#dff4f4"], "#8ccab0", "#6fb67e")
    sky("park_sky_dusk", ["#5b4a96", "#b0609c", "#f0806e", "#ffc870"], "#8a5a8c", "#5e4f78")
    sky("park_sky_night", ["#191a45", "#25285e", "#363c7d", "#4b5796"], "#333a70", "#262c58", stars=True)
    c = Canvas(24, 24)
    c.fill(c.ellipse(11, 12, 10, 10), GOLD[3:])
    bite = c.ellipse(16, 9, 8.6, 8.6)[0]
    c.px[bite] = 0
    c.save("park_moon")


def leafy(c, blobs, colors, seed, line=None, speckle=0.13):
    """Foliage: overlapping round clumps, lit from the top left, with loose leaves on them."""
    rng = random.Random(seed)
    for x, y, rx, ry, bias in blobs:
        mask = c.fill(c.ellipse(x, y, rx, ry), colors, bias=bias, line=line)
        for py, px in np.argwhere(mask):
            if rng.random() < speckle:
                lit = (px - x) * 0.5 + (py - y) * 0.8 < 0
                c.dot(px, py, colors[-1 if lit and rng.random() < 0.6 else 1 if not lit else -2])


def treeline():
    """Trees at the far edge of the grass. Tiles sideways."""
    c = Canvas(180, 58)
    rng = random.Random(11)
    row = []
    for i in range(12):
        x = i * 15 + rng.uniform(-3, 3)
        row.append((x, 32 + rng.uniform(-9, 5), rng.uniform(11, 15), rng.uniform(13, 18), rng.uniform(-0.12, 0.05)))
    wrapped = [(x + s, y, rx, ry, b) for x, y, rx, ry, b in row for s in (-180, 0, 180)]
    leafy(c, wrapped, FAR, seed=2, line=FAR[0], speckle=0.08)
    c.rect(0, 40, 180, 18, FAR[0])
    # A clipped hedge along the bottom.
    for x in range(180):
        top = 40 + (1 if (x // 6) % 2 else 0)
        for y in range(top, 58):
            c.dot(x, y, GREEN[2] if (x * 7 + y * 13) % 11 < 6 else GREEN[1])
        c.dot(x, top, GREEN[3])
        c.dot(x, top + 1, GREEN[3] if x % 3 else GREEN[2])
        c.dot(x, 57, GREEN[0])
    c.save("park_treeline")


def grass():
    """Mown stripes of light and dark with tufts and tiny flowers. Tiles both ways."""
    c = Canvas(96, 64)
    rng = random.Random(4)
    c.rect(0, 0, 96, 64, GRASS[2])
    for y in range(64):
        for x in range(96):
            wave = math.sin((x + y * 1.5) / 96 * math.tau) + math.sin(y / 64 * math.tau)
            if wave > 0.9 and (x + y) % 2 == 0 or wave > 1.35:
                c.dot(x, y, GRASS[3])
            elif wave < -0.9 and (x + y) % 2 == 0 or wave < -1.35:
                c.dot(x, y, GRASS[1])
    for _ in range(34):
        x, y = rng.randrange(1, 92), rng.randrange(2, 61)
        c.stamp(x, y, rng.choice((["l.l", ".d."], ["l..", "dl."], [".l", "d."])), {"l": GRASS[4], "d": GRASS[0]})
    for _ in range(5):
        x, y = rng.randrange(2, 92), rng.randrange(2, 60)
        c.stamp(x, y, [".f.", "fyf", ".f."], {"f": rng.choice((WHITE, PINK[3])), "y": GOLD[3]})
    c.save("park_grass")


def path():
    """A sandy path that wanders up and down. Tiles sideways."""
    c = Canvas(180, 56)
    rng = random.Random(8)
    for x in range(180):
        a = x / 180 * math.tau
        mid = 28 + math.sin(a) * 8 + math.sin(a * 2 + 0.7) * 2.5
        half = 14 + math.sin(a * 3) * 1.4
        ragged = 1 if (x * 7) % 11 < 4 else 0
        top, bottom = round(mid - half) + ragged, round(mid + half) - ragged
        c.rect(x, top - 1, 1, 1, GRASS[0])
        c.rect(x, top, 1, bottom - top, PATH[2])
        c.rect(x, top, 1, 2, PATH[1])
        c.rect(x, bottom - 2, 1, 2, PATH[3])
        c.rect(x, bottom, 1, 1, GRASS[0])
    for _ in range(150):
        x, y = rng.randrange(180), rng.randrange(6, 50)
        if tuple(c.px[y, x]) == PATH[2]:
            c.dot(x, y, rng.choice((PATH[1], PATH[3], PATH[3], PATH[4])))
    for _ in range(9):
        x, y = rng.randrange(4, 172), rng.randrange(14, 44)
        if tuple(c.px[y, x]) in PATH and tuple(c.px[y + 2, x + 3]) in PATH:
            c.stamp(x, y, [".aa.", "aAAs", ".ss."], {"a": GREY[3], "A": GREY[4], "s": PATH[0]})
    c.save("park_path")


def path_start():
    """Where the path comes in through the gate and turns along the park. Its right edge meets the left edge of park_path."""
    c = Canvas(110, 164)
    rng = random.Random(15)
    spine = bezier((38, -6), (38, 70), (40, 134), (112, 133.6), 60)
    lane = c.tube(spine, 11, 14.2)[0]
    ragged = ((c.xs.astype(int) * 7 + c.ys.astype(int) * 5) % 11) < 4
    lane &= ~(edge(lane) & ragged)
    c.px[near(lane) & ~lane] = GRASS[0]
    c.px[lane] = PATH[2]
    for y, x in np.argwhere(lane):
        if y < 3 or x > 106:
            continue
        if not lane[max(y - 2, 0), x] or not lane[y, max(x - 2, 0)]:
            c.dot(x, y, PATH[1])
        elif not lane[min(y + 2, 163), x] or not lane[y, min(x + 2, 109)]:
            c.dot(x, y, PATH[3])
        elif rng.random() < 0.03:
            c.dot(x, y, rng.choice((PATH[1], PATH[3], PATH[4])))
    c.save("park_path_start")


def tree():
    """Just a tree, for shade."""
    c = Canvas(70, 100)
    trunk(c, 35, 52, 96, 5.5)
    leafy(c, [(35, 44, 27, 20, -0.22), (17, 38, 15, 14, -0.1), (53, 38, 15, 14, -0.18), (25, 24, 17, 15, 0.02),
              (45, 24, 17, 15, -0.06), (35, 14, 15, 11, 0.1), (34, 34, 16, 12, 0.04)], GREEN[1:5], 3, line=GREEN[0])  # fmt: skip
    c.outline()
    c.save("park_tree")


def trunk(c, x, top, bottom, r):
    c.fill(c.tube([(x, top), (x, bottom - 5)], r * 0.85, r), BROWN[1:5])
    for side in (-1, 1):
        c.fill(c.tube([(x + side * r * 0.4, bottom - 9), (x + side * r * 1.5, bottom - 1.5)], r * 0.6, 1.4), BROWN[1:5])
    for i, y in enumerate(range(int(top), bottom - 6, 5)):
        c.rect(x - r * 0.5 + (i * 3) % int(r + 1), y, 1, 3, BROWN[1])


# -- places to search --------------------------------------------------------


def gate():
    """The way in and the way home: a gap in the hedge, with two brick posts and an iron gate standing open."""
    c = Canvas(64, 70)
    # The path goes on through the gap and out of sight.
    for y in range(44, 68):
        half = 7 + (y - 44) * 0.24
        c.rect(16, y, 32, 1, GRASS[2 if y > 50 else 1])
        c.rect(32 - half, y, half * 2, 1, PATH[2])
        c.rect(32 - half, y, 1, 1, PATH[1])
        c.rect(32 + half - 1, y, 1, 1, PATH[3])
    for x in (2, 48):
        c.rect(x, 14, 14, 54, RED[1])
        for y in range(14, 68, 5):
            c.rect(x, y, 14, 1, CREAM[0])
            for bx in range(((y // 5) % 2) * 4, 14, 8):
                c.rect(x + bx, y, 1, 5, CREAM[0])
        c.rect(x, 14, 2, 54, RED[2])
        c.rect(x + 12, 14, 2, 54, RED[0])
        c.rect(x - 1, 10, 16, 4, GREY[3])
        c.rect(x - 1, 10, 16, 1, GREY[4])
        c.fill(c.ellipse(x + 7, 6, 4.4, 4.4), GREY[1:5])
    # Arch
    for x in range(16, 48):
        y = 14 - math.sin((x - 16) / 32 * math.pi) * 10
        c.rect(x, y, 1, 2, PLUM[1])
    for x0, step in ((16, 1), (47, -1)):
        for i in range(0, 9, 3):
            top = 26 - i
            c.rect(x0 + i * step, top, 1, 64 - top + i // 2, PLUM[1])
            c.dot(x0 + i * step, top - 1, GOLD[3])
        for y in (34, 56):
            c.rect(min(x0, x0 + 8 * step), y, 9, 1, PLUM[1])
    c.outline()
    # No threshold: the path runs straight through.
    for y in (43, 68):
        line = (c.px[y] == OUTLINE).all(axis=1) & (c.xs[0] > 17) & (c.xs[0] < 47)
        c.px[y, line] = 0
    c.save("park_gate")


def bush():
    c = Canvas(54, 42)
    leafy(c, [(27, 27, 24, 13, -0.2), (13, 24, 12, 12, -0.06), (41, 24, 12, 12, -0.14), (21, 15, 12, 11, 0.06),
              (35, 15, 11, 10, 0.0), (27, 27, 12, 9, 0.04)], GREEN[1:5], 6, line=GREEN[0])  # fmt: skip
    for x, y in ((12, 20), (19, 11), (30, 9), (40, 18), (25, 24), (34, 28), (14, 31), (44, 28)):
        c.stamp(x, y, ["Pr", "rR"], KEY)
    c.outline()
    c.save("park_bush")


def bench():
    c = Canvas(62, 40)
    for x in (7, 52):
        c.rect(x, 4, 3, 34, GREY[1])
        c.rect(x, 4, 1, 34, GREY[2])
        c.rect(x - 2, 36, 7, 2, GREY[1])
    for y in (4, 11):
        c.rect(2, y, 58, 5, WOOD[3])
        c.rect(2, y, 58, 1, WOOD[5])
        c.rect(2, y + 4, 58, 1, WOOD[2])
    c.rect(1, 20, 60, 4, WOOD[4])
    c.rect(1, 20, 60, 1, WOOD[5])
    c.rect(1, 24, 60, 3, WOOD[2])
    for x, y, w in ((12, 6, 9), (32, 13, 12), (40, 6, 7), (18, 22, 14), (44, 22, 8)):
        c.rect(x, y, w, 1, WOOD[2] if y < 20 else WOOD[3])
    c.outline()
    c.save("park_bench")


def flowers():
    c = Canvas(56, 34)
    rng = random.Random(9)
    leafy(c, [(28, 27, 26, 6, -0.12), (15, 24, 11, 7, 0.0), (40, 24, 12, 7, -0.05)], GREEN[1:5], 12, line=GREEN[0], speckle=0.25)
    heads = [(6, 15), (13, 9), (20, 16), (26, 7), (32, 15), (38, 8), (45, 14), (50, 20), (10, 21), (28, 20), (41, 20), (18, 23)]
    for i, (x, y) in enumerate(heads):
        c.rect(x, y + 2, 1, 27 - y, GREEN[1])
        petal, dark = ((RED[3], RED[2]), (GOLD[3], GOLD[2]), (PLUM[4], PLUM[3]), (WHITE, CREAM[2]))[i % 4]
        c.stamp(x - 2, y - 2, [".p.p.", "ppppp", ".pyd.", "pdddp", ".d.d."], {"p": petal, "d": dark, "y": GOLD[4] if i % 4 != 1 else BROWN[2]})
        if rng.random() < 0.6:
            c.dot(x + 1, y + 6, GREEN[3])
    c.outline()
    c.save("park_flowers")


def log():
    """A fallen trunk, hollow at the near end."""
    c = Canvas(66, 32)
    c.fill(c.tube([(12, 19), (54, 17)], 10.5, 9.5), BROWN[1:5])
    for i in range(16):
        x, y = 16 + (i * 13) % 38, 11 + (i * 7) % 15
        c.rect(x, y, 5 + i % 4, 1, BROWN[2] if y < 18 else BROWN[1])
    c.fill(c.ellipse(12, 19, 8.5, 10.5), [BROWN[4]], line=BROWN[1])
    c.fill(c.ellipse(12, 19, 6.6, 8.6), [BROWN[5]])
    c.fill(c.ellipse(12.5, 19.5, 5, 7), [INK])
    c.fill(c.ellipse(13.5, 21, 3.4, 5), [PLUM[1]])
    c.fill(c.tube([(44, 9), (49, 3)], 2.6, 2), BROWN[1:5], line=BROWN[1])
    for x, w in ((24, 12), (37, 7), (52, 8)):
        for i in range(w):
            c.rect(x + i, 8, 1, 2 + (i * 5) % 4, GREEN[3 if i % 3 else 4])
    for x, s in ((57, 1), (30, 0)):
        c.stamp(x, 3 + s * 4, [".rr.", "rWrr", "rrrW", ".CC.", ".CC."], KEY)
    c.outline()
    c.save("park_log")


def pond():
    """Water with a rim of stones and lily pads. The fish are drawn separately."""
    c = Canvas(150, 74)
    c.fill(c.ellipse(75, 38, 73, 34), [GRASS[0]])
    c.fill(c.ellipse(75, 37.5, 70, 31.5), [PATH[1]])
    c.fill(c.ellipse(75, 38.5, 67, 29), [BLUE[1]])
    c.fill(c.ellipse(75, 40, 65.5, 27.5), [BLUE[2]])
    c.fill(c.ellipse(75, 44, 55, 20), [hex_rgba("#6499dd")])
    c.fill(c.ellipse(78, 48, 38, 12.5), [BLUE[3]])
    for x, y, w in ((38, 28, 14), (92, 24, 18), (60, 39, 10), (104, 44, 16), (30, 46, 9), (72, 55, 20), (86, 34, 8)):
        c.rect(x, y, w, 1, BLUE[4])
        c.rect(x + 3, y + 1, w - 7, 1, BLUE[3])
    rng = random.Random(21)
    for i in range(40):
        a = i / 40 * math.tau
        x, y = 75 + math.cos(a) * 69.5, 38 + math.sin(a) * 31.5
        if 0.35 < a < 1.0 or 3.9 < a < 4.3:
            continue
        r = rng.uniform(3, 4.8)
        c.fill(c.ellipse(x, y, r * 1.25, r * 0.85), GREY[1:5], bias=rng.uniform(-0.1, 0.1), line=GREY[0])
    for x, y, r, bloom in ((92, 16, 7, True), (108, 34, 8, False), (118, 40, 5.5, True), (97, 60, 5.5, False)):
        c.fill(c.ellipse(x, y + 1, r, r * 0.5), [BLUE[1]])
        c.fill(c.ellipse(x, y, r, r * 0.5), GREEN[2:5], clip=~((c.xs > x) & (abs(c.ys - y) < (c.xs - x) * 0.3)))
        if bloom:
            c.stamp(x - 3, y - 4, [".I.I.", "IWIWI", ".iyi."], KEY)
    c.save("park_pond")


def reeds():
    c = Canvas(36, 56)
    rng = random.Random(14)
    for i in range(17):
        x = 3 + i * 1.9
        lean, top = rng.uniform(-5, 5), rng.uniform(8, 26)
        foot = 50 + 4 * math.sin(i / 16 * math.pi) - (i * 5) % 3
        c.fill(c.tube(bezier((18 + (x - 18) * 0.8, foot), (x, 40), (x + lean * 0.4, top + 10), (x + lean, top)), 1.3, 0.6), [GREEN[1 + i % 3]])
    for x, top, lean in ((8, 8, -1), (17, 3, 1), (26, 9, 2), (31, 17, 1)):
        c.fill(c.tube([(18 + (x - 18) * 0.8, 50), (x + lean, top)], 0.6), [GREEN[1]])
        c.fill(c.tube([(x + lean, top + 2), (x + lean * 0.8, top + 10)], 1.9), BROWN[1:4])
    c.outline()
    c.save("park_reeds")


def leaves():
    """A raked pile of autumn leaves."""
    c = Canvas(64, 36)
    rng = random.Random(17)
    heap = np.zeros((c.h, c.w), dtype=bool)
    for x, y, rx, ry in ((32, 32, 27, 9), (28, 26, 18, 14), (40, 28, 15, 10), (25, 19, 9, 8)):
        heap |= c.ellipse(x, y, rx, ry)[0]
    heap &= c.ys < 33
    c.px[heap] = ORANGE[0]
    pairs = ((RED[3], RED[1]), (GOLD[3], GOLD[1]), (ORANGE[3], ORANGE[1]), (ORANGE[2], ORANGE[0]), (RED[2], RED[0]))
    shapes = (["..a..", "aaaab", ".aab.", ".a.b."], [".aa.", "aaab", "abb.", "b..."], ["a.a.", "aaab", ".ab.", "..b."])
    spots = [tuple(q) for q in np.argwhere(heap)]
    # Bottom to top, so that every leaf lies on the ones below it.
    for y, x in sorted(rng.sample(spots, 105), key=lambda q: -q[0]):
        light, dark = rng.choice(pairs)
        c.stamp(x - 2, min(y - 2, 29), rng.choice(shapes), {"a": light, "b": dark}, mirror=rng.random() < 0.5)
    for x, y in ((1, 30), (58, 29), (54, 24)):
        c.stamp(x, y, shapes[1], {"a": ORANGE[3], "b": ORANGE[1]})
    c.outline()
    c.save("park_leaves")


def wall():
    """A low old wall of loose stones, with moss."""
    c = Canvas(74, 38)
    rng = random.Random(23)
    c.rect(2, 8, 70, 28, GREY[0])
    for row, y in enumerate((9, 16, 23, 30)):
        x = 2 - (row % 2) * 5
        while x < 72:
            w = rng.randrange(9, 16)
            x0, x1 = max(x, 2), min(x + w - 1, 72)
            tone = rng.choice((2, 2, 3))
            c.rect(x0, y, x1 - x0, 6, GREY[tone])
            c.rect(x0, y, x1 - x0, 1, GREY[tone + 1])
            c.rect(x0, y + 5, x1 - x0, 1, GREY[tone - 1])
            if rng.random() < 0.5 and x1 - x0 > 5:
                c.dot(x0 + 3, y + 3, GREY[tone - 1])
            x += w
    # One stone is missing: a dark hole to poke a paw in.
    c.rect(43, 23, 11, 7, INK)
    c.rect(43, 28, 11, 2, PLUM[1])
    for x in range(0, 74, 1):
        if (x // 9) % 3 != 1:
            c.rect(x, 7 + (x * 3) % 2, 1, 2 + (x * 5) % 4, GREEN[3 if x % 4 else 4] if x < 72 and x > 1 else (0, 0, 0, 0))
    c.outline()
    c.save("park_wall")


def hollow_tree():
    """A huge old oak with a door-sized hole."""
    c = Canvas(96, 134)
    c.fill(c.poly([(32, 60), (64, 60), (69, 112), (82, 131), (14, 131), (27, 112)]), [BROWN[3]])
    body = c.poly([(32, 60), (64, 60), (69, 112), (82, 131), (14, 131), (27, 112)])[0]
    for py, px in np.argwhere(body):
        f = (px - 48) / 26
        grain = math.sin(px * 1.35 + math.sin(py * 0.16) * 1.6)
        tone = 4 if f < -0.35 else 3 if f < 0.35 else 2
        if grain > 0.75:
            tone -= 1
        c.dot(px, py, BROWN[tone])
    c.fill(c.ellipse(47, 103, 13.5, 18.5), [BROWN[4]])
    c.fill(c.ellipse(47.5, 104, 11.5, 16.5), [INK])
    c.fill(c.ellipse(49, 109, 8, 10.5), [PLUM[1]])
    leafy(c, [(48, 52, 40, 18, -0.24), (20, 46, 19, 17, -0.08), (76, 46, 19, 17, -0.18), (32, 28, 22, 19, 0.0),
              (64, 28, 22, 19, -0.08), (48, 14, 20, 13, 0.08), (47, 40, 22, 14, 0.04)], GREEN[1:5], 31, line=GREEN[0])  # fmt: skip
    for x, y in ((19, 127), (72, 126), (60, 129)):
        c.stamp(x, y, ["l.l", "dld"], {"l": GRASS[4], "d": GRASS[0]})
    c.outline()
    c.save("park_hollow_tree")


# -- things to find -----------------------------------------------------------


def find(name, draw):
    """One find in a 16x16 cell, standing on its bottom row."""
    c = Canvas(16, 16)
    draw(c)
    c.outline()
    foot = int(np.flatnonzero(c.px[..., 3].any(axis=1))[-1])
    c.px = np.roll(c.px, 15 - foot, axis=0)
    c.save(f"find_{name}")


def feather(c):
    c.stamp(1, 1, ["...........Ll.", ".........LlWb.", ".......LllWbb.", "......LllWbbB.", ".....LllWbbB..", "....LllWbb.n..",
                   "....ll.WbbBn..", "....llWbbBn...", "....lWbb.n....", "....WbbBn.....", "...WBBn.......", "..W...........", ".W............"], KEY)  # fmt: skip


def acorn(c):
    c.fill(c.ellipse(8, 9.5, 4.4, 5.3), GOLD[0:4])
    c.fill(c.ellipse(8, 5.6, 5.4, 3), BROWN[1:4], clip=c.ys < 8)
    c.rect(7, 1, 2, 2, BROWN[2])
    for x in range(4, 13, 2):
        c.dot(x, 6, BROWN[1])


def pine_cone(c):
    c.fill(c.ellipse(8, 8.5, 4.8, 6.3), BROWN[1:4])
    for y in range(4, 15, 3):
        for x in range(3 + (y % 2) * 2, 14, 4):
            if c.px[y, x, 3]:
                c.stamp(x - 1, y - 1, ["zZz", ".X."], KEY)


def pebble(c):
    c.fill(c.ellipse(8, 10.5, 6, 4), GREY[1:5])
    c.rect(5, 11, 6, 1, GREY[4])


def red_leaf(c):
    c.stamp(2, 1, ["......p.....", ".....pp.....", ".p...ppr..p.", ".pppppprrrr.", "..pppprrrr..", "ppppprprrrrr",
                   ".pppprrprrr.", "..pprrrrrr..", ".pp..rr..rr.", ".....R......", "....R.......", "....R......."], KEY)  # fmt: skip


def bottle_cap(c):
    for i in range(12):
        a = i / 12 * math.tau
        c.fill(c.ellipse(8 + math.cos(a) * 5.4, 8.5 + math.sin(a) * 5.4, 1.2, 1.2), [RED[1 if a < math.pi else 2]])
    c.fill(c.ellipse(8, 8.5, 5, 5), [RED[2]])
    c.stamp(5, 5, ["..W...", "..WW..", "WWWWWW", ".WWWW.", ".WWWW.", ".W..W."], KEY)


def button(c):
    c.fill(c.ellipse(8, 8.5, 6, 6), TEAL[2:5])
    c.fill(c.ellipse(8, 8.5, 4.2, 4.2), [TEAL[2]])
    c.fill(c.ellipse(8.3, 8.8, 3.8, 3.8), [TEAL[3]])
    for x, y in ((6, 7), (9, 7), (6, 10), (9, 10)):
        c.dot(x, y, INK)


def snail_shell(c):
    c.fill(c.ellipse(8.5, 8, 5.8, 5.8), CREAM[0:4])
    for i in range(46):
        a, r = i * 0.32, 5.2 - i * 0.11
        c.dot(8.5 + math.cos(a) * r, 8 + math.sin(a) * r, BROWN[2])
    c.fill(c.ellipse(4.5, 12.5, 3, 1.6), CREAM[1:4], line=BROWN[2])


def daisy(c):
    c.fill(c.tube([(8, 8), (8.5, 14.5)], 0.6), [GREEN[2]])
    c.fill(c.ellipse(11, 12.5, 2, 1), [GREEN[3]])
    for i in range(8):
        a = i / 8 * math.tau
        c.fill(c.ellipse(8 + math.cos(a) * 3.8, 6 + math.sin(a) * 3.8, 1.7, 1.7), [WHITE if i % 2 else CREAM[3]], line=CREAM[1])
    c.fill(c.ellipse(8, 6, 2.1, 2.1), GOLD[2:4])


def twig(c):
    c.fill(c.tube([(2.5, 13), (7, 9), (13, 3)], 1.3, 0.8), BROWN[2:5])
    c.fill(c.tube([(7, 9), (6.5, 4)], 0.8, 0.6), BROWN[2:5])
    c.fill(c.tube([(9, 7), (13, 8.5)], 0.7, 0.6), BROWN[2:4])
    c.stamp(12, 9, ["GE", "gG"], KEY)


def chestnut(c):
    c.fill(c.poly([(8, 1.5), (13.5, 7), (14, 11), (11, 14.5), (5, 14.5), (2, 11), (2.5, 7)]), [RED[0]])
    c.fill(c.ellipse(8, 9, 5.4, 5.2), [RED[0], BROWN[2], BROWN[3], BROWN[4]])
    c.rect(4, 13, 8, 2, CREAM[1])
    c.rect(5, 6, 2, 2, BROWN[5])


def eggshell(c):
    c.fill(c.ellipse(8, 8, 5.6, 6.5), BLUE[3:6], clip=c.ys > 7)
    for x in range(3, 14):
        c.rect(x, 5 + abs((x % 4) - 2), 1, 3, BLUE[4 if x < 9 else 3])
    for x, y in ((5, 11), (9, 12), (11, 9), (7, 9)):
        c.dot(x, y, BLUE[2])


def paper_boat(c):
    c.fill(c.poly([(8, 1.5), (12.5, 9), (3.5, 9)]), [WHITE])
    c.fill(c.poly([(8, 1.5), (12.5, 9), (8, 9)]), [GREY[4]])
    c.fill(c.poly([(1, 8), (15, 8), (11.5, 14), (4.5, 14)]), [GREY[5]])
    c.fill(c.poly([(8, 11), (15, 8), (11.5, 14), (4.5, 14)]), [GREY[4]])
    c.rect(4, 9, 8, 1, GREY[3])


def ribbon(c):
    for side in (-1, 1):
        c.fill(c.tube([(8, 7), (8 + side * 3, 13.5)], 1.2), PINK[0:2])
        c.fill(c.ellipse(8 + side * 3.4, 5.5, 3, 3), PINK[1:4], line=PINK[0])
        c.dot(8 + side * 3.4, 5.5, PINK[0])
    c.fill(c.ellipse(8, 6.2, 1.5, 1.7), PINK[2:4], line=PINK[0])


def tennis_ball(c):
    c.fill(c.ellipse(8, 8.5, 6, 6), [GREEN[3], hex_rgba("#c5e04a"), hex_rgba("#def26a"), hex_rgba("#f0fb9a")])
    for cx in (0.5, 15.5):
        ring = c.ellipse(cx, 8.5, 5, 6)[0] & ~c.ellipse(cx, 8.5, 4, 5)[0] & (c.px[..., 3] > 0)
        c.px[ring] = WHITE


def marble(c):
    c.fill(c.ellipse(8, 9, 5.4, 5.4), BLUE[1:5])
    c.fill(c.tube(bezier((4, 11), (7, 6), (9, 13), (12, 7)), 1.1, 0.8), [BLUE[5]])
    c.stamp(5, 5, ["WW", "W."], KEY)


def clover(c):
    c.fill(c.tube(bezier((8, 7), (8, 10), (9, 12), (11, 14)), 0.6), [GREEN[1]])
    for x, y in ((5, 4), (11, 4), (5, 9.5), (11, 9.5)):
        c.fill(c.ellipse(x, y, 2.9, 2.7), GREEN[2:5], line=GREEN[1])
    for x, y in ((5, 4), (10, 4), (5, 9), (10, 9)):
        c.dot(x, y, GREEN[5])


def key(c):
    ring = c.ellipse(5, 5, 3.8, 3.8)[0] & ~c.ellipse(5, 5, 1.7, 1.7)[0]
    c.px[ring] = GREY[4]
    c.fill(c.tube([(7, 7), (13, 13)], 1.1), [GREY[3]])
    for i in range(6):
        c.dot(7 + i, 7 + i, GREY[5])
    c.stamp(9, 12, ["aa", "a."], KEY)
    c.stamp(12, 9, [".a", "aa"], KEY)
    c.dot(3, 3, WHITE)


def coin(c):
    c.fill(c.ellipse(8, 8.5, 6, 6), GOLD[1:5])
    c.fill(c.ellipse(8, 8.5, 4.4, 4.4), [GOLD[1]])
    c.fill(c.ellipse(8.4, 8.9, 4, 4), [GOLD[2]])
    # A cat's head, of course.
    c.stamp(5, 6, ["Y....Y", "YY..YY", "YYYYYY", "YhYYhY", ".YYYY."], KEY)


def fossil(c):
    c.fill(c.ellipse(8, 9, 6.4, 5.4), GREY[1:4])
    for i in range(40):
        a, r = i * 0.3 + 0.6, 4.3 - i * 0.1
        c.dot(8 + math.cos(a) * r * 1.1, 9 + math.sin(a) * r, CREAM[2] if i % 4 else CREAM[0])


def star_stone(c):
    points = [(8 + math.sin(i / 10 * math.tau) * (7 if i % 2 == 0 else 3.3), 8.5 - math.cos(i / 10 * math.tau) * (7 if i % 2 == 0 else 3.3)) for i in range(10)]
    c.fill(c.poly(points), [PLUM[4]])
    lit = c.poly(points)[0]
    c.px[lit & (c.xs + c.ys < 14)] = PLUM[5]
    c.px[lit & (c.xs - c.ys > 1.5)] = PLUM[3]
    c.stamp(6, 6, [".W.", "WWW", ".W."], KEY)


COMMON = (feather, acorn, pine_cone, pebble, red_leaf, bottle_cap, button, snail_shell, daisy, twig, chestnut, eggshell,
          paper_boat, ribbon, tennis_ball, marble)  # fmt: skip
RARE = (clover, key, coin, fossil, star_stone)


def finds():
    for draw in COMMON + RARE:
        find(draw.__name__, draw)


# -- fish --------------------------------------------------------------------


def swimmer(c, x, y, long, tall, colors, line, fins):
    """A fish seen from the side, swimming to the left, with its middle at (x, y)."""
    c.fill(c.poly([(x + long * 0.55, y), (x + long + 2.2, y - tall - 0.4), (x + long + 1.2, y), (x + long + 2.2, y + tall + 0.4)]), fins, line=line)
    c.fill(c.poly([(x - long * 0.3, y - tall * 0.7), (x + long * 0.2, y - tall - 1.9), (x + long * 0.6, y - tall * 0.4)]), fins)
    c.fill(c.ellipse(x, y, long, tall), colors, line=line)
    c.dot(x - long * 0.55, y - tall * 0.3, INK)


def fish(kind, c, x, y, size=1.0):
    if kind == "goldfish":
        swimmer(c, x, y, 4.4 * size, 2.7 * size, ORANGE[2:6], ORANGE[1], [ORANGE[3], ORANGE[4]])
    elif kind == "koi":
        swimmer(c, x, y, 5.0 * size, 2.4 * size, [GREY[4], CREAM[3], WHITE], GREY[3], [CREAM[3], WHITE])
        body = c.ellipse(x, y, 5.0 * size - 0.5, 2.4 * size - 0.4)[0]
        for bx, r in ((-2.6, 1.5), (1.4, 1.9)):
            c.px[body & c.ellipse(x + bx * size, y - 0.9 * size, r * size, 1.5 * size)[0]] = RED[2]
        c.dot(x - 5.0 * size * 0.55, y - 2.4 * size * 0.3, INK)
    elif kind == "moonfish":
        swimmer(c, x, y, 3.8 * size, 3.5 * size, PLUM[2:5], PLUM[1], [PLUM[4], PLUM[5]])
        # A crescent on its side.
        for dx, dy in ((1, -1), (0, 0), (0, 1), (1, 2)):
            c.dot(x + dx, y + dy, GOLD[5])
    else:
        swimmer(c, x, y, 4.6 * size, 2.0 * size, GREY[1:5], GREY[0], [GREY[2], GREY[3]])


def bowl(kind):
    """A special fish at home, in the same 16x16 cell as the other finds."""

    def draw(c):
        glass = c.ellipse(8, 8.6, 7, 6.2)
        c.fill(glass, [BLUE[5]], clip=c.ys > 3)
        c.fill(c.ellipse(8, 8.6, 5.9, 5.2), [BLUE[3]], clip=c.ys > 5)
        c.rect(4, 2, 8, 1, WHITE)
        c.rect(3, 3, 10, 1, BLUE[5])
        for x in range(4, 12):
            c.dot(x, 13, GOLD[2 + x % 2])
        fish(kind, c, 7.2, 9.2, 0.8)
        c.stamp(3, 6, ["W", "W"], KEY)
        c.dot(12, 5, WHITE)

    return draw


HEADINGS = 8
SHADOW = hex_rgba("#2c4590")


def shadows():
    """A fish under water, from above: a row for each heading, clockwise from east, plain in columns 0-2 and glimmering in 3-5."""
    cell = 20
    out = Canvas(cell * 6, cell * HEADINGS)
    for row in range(HEADINGS):
        a = row / HEADINGS * math.tau
        for col in range(6):
            c = Canvas(cell, cell)
            sway = (0, 1, -1)[col % 3]

            def at(along, across):
                # The pond is seen at an angle, so everything is flatter up and down.
                return (
                    cell / 2 + math.cos(a) * along - math.sin(a) * across,
                    cell / 2 + (math.sin(a) * along + math.cos(a) * across) * 0.62,
                )

            c.fill(c.poly([at(-2.5, sway * 0.5), at(-8.5, sway * 1.8 - 3.4), at(-6.6, sway * 1.4), at(-8.5, sway * 1.8 + 3.4)]), [SHADOW])
            for i in range(28):
                # Blunt at the nose, thin at the root of the tail.
                t = i / 27
                wide = 3.3 * math.sin(math.pi * (0.12 + 0.88 * t)) ** 0.7 + 0.5
                x, y = at(7 - t * 11, sway * max(0.0, t - 0.4))
                c.fill(c.ellipse(x, y, max(0.7, wide * abs(math.sin(a)) + 0.6 * abs(math.cos(a))),
                                 max(0.7, wide * 0.62 * abs(math.cos(a)) + 0.6 * abs(math.sin(a)))), [SHADOW])  # fmt: skip
            if col >= 3:
                for i, (along, across) in enumerate(((4, -0.6), (1, 0.8), (-2, 0))):
                    c.dot(*at(along, across), GOLD[5] if (i + col) % 3 == 0 else GOLD[3])
            out.paste(c, col * cell, row * cell)
    out.save("park_fish_shadow")


def fishing_spot():
    """The lighter water in front of the cat, rippling."""
    out = Canvas(34 * 3, 18)
    for i in range(3):
        c = Canvas(34, 18)
        c.fill(c.ellipse(17, 9, 14.5, 7), [BLUE[3]])
        c.fill(c.ellipse(17, 9, 12.5, 5.8), [BLUE[4]])
        c.fill(c.ellipse(17, 9, 9.5 - i * 0.5, 4.2 - i * 0.2), [hex_rgba("#a5d2f6")])
        ring = c.ellipse(17, 9, 14 + i, 6.6 + i * 0.6)[0] & ~c.ellipse(17, 9, 13 + i, 5.8 + i * 0.6)[0]
        c.px[ring & ((c.xs + i * 3) % 9 < 6)] = BLUE[5]
        out.paste(c, i * 34, 0)
    out.save("park_fishing_spot")


def splash():
    """Up, open and down again."""
    w, h = 32, 28
    out = Canvas(w * 5, h)
    for i in range(5):
        c = Canvas(w, h)
        rise = (6, 14, 18, 13, 5)[i]
        spread = (4, 7, 10, 12, 13)[i]
        if i < 4:
            for k in (-1, -0.45, 0.45, 1):
                top = h - 6 - rise * (1 - abs(k) * 0.35)
                c.fill(c.tube(bezier((16 + k * 3, h - 5), (16 + k * spread * 0.5, top), (16 + k * spread * 0.9, top - 1), (16 + k * spread, top + 4)),
                              2.4 - i * 0.4, 1.0), [BLUE[3], BLUE[4], BLUE[5], WHITE])  # fmt: skip
        for k in range(7):
            x = 16 + (k - 3) * spread * 0.38
            y = h - 7 - rise * (1.15 - abs(k - 3) * 0.2) + (k % 2) * 3
            if i and y < h - 4:
                c.rect(x, y, 2 if i < 3 else 1, 2, WHITE if k % 2 else BLUE[5])
        rim = c.ellipse(16, h - 4.5, spread + 2, 3.4)[0] & ~c.ellipse(16, h - 4.5, spread + 0.6, 2.4)[0]
        c.px[rim] = BLUE[5]
        out.paste(c, i * w, 0)
    out.save("fx_splash")


SPECIAL = ("goldfish", "koi", "moonfish")


def fishes():
    for kind in SPECIAL:
        find(kind, bowl(kind))
    for kind in (*SPECIAL, "plain"):
        c = Canvas(16, 16)
        fish(kind, c, 7, 8)
        c.outline()
        c.save(f"fish_{kind}")
    shadows()
    fishing_spot()
    splash()


def main():
    for draw in (skies, treeline, grass, path, path_start, tree, gate, bush, bench, flowers, log, pond, reeds, leaves, wall, hollow_tree, finds, fishes):
        draw()
    print(f"Wrote the park to {RES}")


if __name__ == "__main__":
    main()
