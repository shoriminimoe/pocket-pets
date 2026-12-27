#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.11"
# dependencies = ["Pillow==12.0.0", "numpy==2.3.5"]
# ///
"""Generate the cat sprite sheets, one per growth stage.

Writes cat_<stage>_<coat>.png for each of STAGES and COATS. Each is an 8-column
sheet of 64x64 cells with the feet on y=60. Rows (see CatAnimations.kt):

    0..3  walk south / north / west / east   8 frames
    4     sit: 0-3 breathing + tail, 4 half blink, 5 blink, 6 ear flick, 7 look
    5     sleep, curled up                   4 frames
    6     eat, facing west                   4 frames
    7     play, facing east                  8 frames
    8     loved: eyes shut, purring          4 frames
    9     sad: ears down                     4 frames
    10    hungry: meowing                    4 frames
    11    run west                           8 frames
    12    run east                           8 frames
    13    play, facing west                  8 frames, as row 7
    14    worn out: flopped on its side      4 frames
    15    sniff, facing west: 0-2 sniffing, 3-4 nose in the air
    16    wet: 0-1 dripping, 2-5 shaking itself dry
    17    in its bowl, which is part of the drawing: 0-3 asleep, 4 just woken;
          5-6 sitting and looking the other way, as if nothing happened

Also writes tell_<stage>_<coat>.png: 3 rows of 4 cells of 32x32 with what shows
of a cat that is hiding. See tells().

The cat is a small rig: every pose is built from the same parts. The stages
differ only in the proportions in STAGES, the coats only in what is in COATS.
"""
from __future__ import annotations

import math
import random
from dataclasses import dataclass, field, replace

import numpy as np
from pixelart import (
    BLUE, BROWN, CREAM, GOLD, GREEN, INK, ORANGE, PINK, PLUM, RED, STRIPE, WHITE, Canvas, bezier, ramp,
)  # fmt: skip

CELL = 64
COLS = 8
ROWS = 18
GROUND = 59.5
TAU = math.tau

Ramp = list[tuple[int, int, int, int]]


@dataclass(frozen=True)
class Patch:
    """An oval of another colour, in fractions of the part of the body that it is on."""

    colors: Ramp
    x: float
    y: float
    rx: float
    ry: float


@dataclass(frozen=True)
class Coat:
    """The colours of a cat, dark to light. Whatever is None is like the rest of it."""

    fur: Ramp = field(default_factory=lambda: ORANGE)
    stripe: Ramp | None = field(default_factory=lambda: STRIPE)
    white: Ramp = field(default_factory=lambda: CREAM)  # bib, belly, muzzle and socks
    eyes: Ramp = field(default_factory=lambda: GREEN)
    mouth: tuple[int, int, int, int] = STRIPE[0]
    points: Ramp | None = None  # ears, muzzle, legs and tail
    ears: tuple[Ramp, Ramp] | None = None  # the cat's right and left
    tail: Ramp | None = None
    patches: tuple[Patch, ...] = ()

    @property
    def ramps(self):
        """Every ramp in the coat, once."""
        every = [self.fur, self.stripe, self.white, self.points, self.tail, *(self.ears or ()), *(p.colors for p in self.patches)]
        out = []
        for r in every:
            if r is not None and r not in out:
                out.append(r)
        return out

    @property
    def key(self):
        """For the hand-placed pixels."""
        return KEY | {"G": self.eyes[3], "g": self.eyes[2], "L": self.eyes[4], "M": self.mouth}


BLACK = ramp("#2f2440", "#3a2f4e", "#4a3e60", "#5f5378", "#7f7396")
SMOKE = ramp("#2f2440", "#41365a", "#54476c", "#695d84", "#8579a0")
SILVER = ramp("#55556f", "#74758f", "#9496ad", "#b4b7c9", "#d3d6e2")
SLATE = ramp("#3d3a55", "#4b4a66", "#5f5f7c", "#74758f", "#8788a3")
SNOW = ramp("#a99bb0", "#d3c8d2", "#ece6e6", "#faf6ee", "#fffdf4")
MILK = ramp("#b08a78", "#d8b898", "#f0dcbc", "#fbeed6", "#fffaf0")
COCOA = ramp("#33222e", "#46303a", "#5e4248", "#785a58", "#957470")

# In the order of domain/Coat.kt.
COATS = {
    "ginger": Coat(),
    "grey_tabby": Coat(SILVER, SLATE, SNOW),
    "black": Coat(BLACK, None, SMOKE, eyes=GOLD, mouth=INK),
    "tuxedo": Coat(BLACK, None, SNOW),
    "white": Coat(SNOW, None, SNOW, eyes=BLUE),
    "calico": Coat(
        SNOW, None, SNOW, ears=(ORANGE, BLACK), tail=BLACK,
        patches=(Patch(ORANGE, 0.12, 0.18, 0.34, 0.42), Patch(BLACK, 0.88, 0.30, 0.27, 0.46)),
    ),
    "siamese": Coat(MILK, None, MILK, eyes=BLUE, mouth=INK, points=COCOA),
}  # fmt: skip


@dataclass(frozen=True)
class Build:
    head: tuple[float, float]  # head radii
    ear: float
    body: float  # torso radius
    length: float  # torso length, side view
    leg: float  # leg length
    paw: float  # leg radius
    tail: float
    tail_r: float
    big_eyes: bool
    coat: Coat = Coat()


STAGES = {
    "baby": Build((10.5, 8.6), 6.0, 6.3, 7.5, 4.5, 2.2, 10.0, 1.9, False),
    "juvenile": Build((11.2, 9.0), 8.0, 6.8, 13.0, 8.0, 2.3, 16.0, 1.9, True),
    "adult": Build((12.8, 10.2), 8.0, 8.4, 16.0, 9.0, 2.7, 18.0, 2.2, True),
}

KEY = {
    "K": INK, "W": WHITE, "G": GREEN[3], "g": GREEN[2], "L": GREEN[4],
    "N": PINK[1], "n": PINK[2], "M": STRIPE[0], "s": STRIPE[1], "R": PINK[0], "b": (125, 180, 234, 255),
}  # fmt: skip

EYE = {
    True: {
        "open": [".KKK.", "KWWKK", "KWWKK", "KKKKK", "KgGWK", ".KKK."],
        "half": [".....", ".....", ".KKK.", "KWKKK", "KgGGK", ".KKK."],
        "shut": [".....", ".....", ".....", "K...K", ".KKK.", "....."],
        "happy": [".....", ".....", ".KKK.", "K...K", "K...K", "....."],
        "sad": ["....K", "..KKK", "KWWKK", "KWKKK", "KgGWK", ".KKK."],
    },
    False: {
        "open": [".KK.", "KWKK", "KWKK", "KgGK", ".KK."],
        "half": ["....", "....", ".KK.", "KgGK", ".KK."],
        "shut": ["....", "....", "K..K", ".KK.", "...."],
        "happy": ["....", ".KK.", "K..K", "K..K", "...."],
        "sad": ["...K", ".KKK", "KWKK", "KgGK", ".KK."],
    },
}


def turned(c):
    """Whether the drawing will be mirrored. The light comes from the other side then."""
    return c.light[0] > 0


def fur(c, b, shape, pattern=None, seam=False, flip=False, clip=None, bias=0.0):
    """Fill a big part of the body with the coat: stripes where [pattern] is, and patches."""
    coat = b.coat
    line = coat.fur[0] if seam else None
    c.fill(shape, coat.fur, bias, line, clip, pattern if coat.stripe else None, coat.stripe)
    mask = shape[0] if clip is None else shape[0] & clip
    if not coat.patches or not mask.any():
        return
    ys, xs = np.nonzero(shape[0])
    u = (c.xs - xs.min()) / (xs.max() - xs.min() + 1)
    v = (c.ys - ys.min()) / (ys.max() - ys.min() + 1)
    if flip:
        u = 1 - u
    ragged = 0.2 * np.sin(u * 47) + 0.2 * np.sin(v * 41)
    for p in coat.patches:
        on = ((u - p.x) / p.rx) ** 2 + ((v - p.y) / p.ry) ** 2 < 1 + ragged
        c.fill(shape, p.colors, bias, clip=mask & on)


def plain(c, b, shape, seam=False, bias=0.0):
    """Fill a small part of the body, with neither stripes nor patches."""
    c.fill(shape, b.coat.fur, bias, b.coat.fur[0] if seam else None)


def sock(c, b, shape, bias=0.0, far=False):
    colors = b.coat.points or b.coat.white
    c.fill(shape, colors[:3] if far else colors[1:], bias, None if far else colors[0])


def stripes(c: Canvas, cx, cy, period, width, lean=0.0, phase=0.0):
    return ((c.xs - cx + (c.ys - cy) * lean + phase) % period) < width


def ear(c, b, hx, hy, side, droop=0.0, back=False, flick=0.0):
    """One ear. side is -1 left, +1 right."""
    rx, ry = b.head
    inner = (hx + side * rx * 0.22, hy - ry * 0.72)
    outer = (hx + side * rx * 0.93, hy - ry * 0.18)
    tip = (
        hx + side * (rx * 0.78 + droop * b.ear * 0.75 + flick * 2.2),
        hy - ry * 0.55 - b.ear * (1 - droop * 0.8) + abs(flick),
    )
    coat = b.coat
    # Seen from behind, or mirrored later, its right ear is on the other side.
    right = (side < 0) != (back or turned(c))
    colors = coat.points or (coat.ears[0 if right else 1] if coat.ears else coat.fur)
    c.fill(c.poly([inner, tip, outer]), colors, bias=0.0 if side < 0 else -0.16)
    if not back:

        def mix(p, q, t):
            return p[0] + (q[0] - p[0]) * t, p[1] + (q[1] - p[1]) * t

        mid = mix(inner, outer, 0.5)
        c.fill(c.poly([mix(inner, mid, 0.42), mix(tip, mid, 0.3), mix(outer, mid, 0.36)]), PINK[1:4], bias=-0.1)


def head(c, b, hx, hy, eyes="open", mouth="smile", look=0, droop=0.0, flick=0.0, turn=0.0):
    """Face-on head. turn shifts the features toward +x for three-quarter views."""
    rx, ry = b.head
    ear(c, b, hx - turn * 0.3, hy, -1, droop)
    ear(c, b, hx - turn * 0.3, hy, 1, droop, flick=flick)
    skull = c.ellipse(hx, hy, rx, ry)
    # Tabby "M" and cheek stripes follow the skull.
    fx = hx + turn
    brow = (c.ys < hy - ry * 0.42) & (abs(c.xs - fx) < 5.2) & (abs(((c.xs - fx + 1.5) % 4) - 1.5) < 1.0)
    cheek = (abs(c.xs - hx) > rx * 0.74) & (((c.ys - hy + 1) % 4) < 1.6) & (c.ys > hy - 1)
    fur(c, b, skull, brow | cheek, seam=True, flip=turned(c), bias=0.05)

    # Muzzle
    my = hy + ry * 0.48
    for side in (-1, 1):
        shape = c.ellipse(fx + side * 2.4, my, 3.6, 3.0)
        if b.coat.points:
            c.fill(shape, b.coat.points[1:4], clip=skull[0])
        else:
            c.fill(shape, b.coat.white[1:], bias=0.12, clip=skull[0])

    key = b.coat.key
    x0, y0 = round(fx), round(hy)
    shape = EYE[b.big_eyes][eyes]
    w = len(shape[0])
    gap = 3 if b.big_eyes else 2
    ey = y0 - (3 if b.big_eyes else 2)
    c.stamp(x0 - gap - w + look, ey, shape, key)
    c.stamp(x0 + gap + look, ey, shape, key, mirror=eyes == "sad")

    ny = y0 + round(ry * 0.27)
    c.stamp(x0 - 1, ny, ["NN"], key)
    if mouth == "smile":
        c.stamp(x0 - 3, ny + 1, ["..MM..", "M.MM.M", ".M..M."], key)
    elif mouth == "frown":
        c.stamp(x0 - 2, ny + 1, [".MM.", ".MM.", "M..M"], key)
    elif mouth == "meow":
        c.stamp(x0 - 2, ny + 1, [".MM.", "MRRM", "MNNM", ".MM."], key)
    elif mouth == "chew":
        c.stamp(x0 - 2, ny + 1, [".MM.", "MMMM"], key)
    # Blush
    if eyes == "happy" or not b.big_eyes:
        for s in (-1, 1):
            bx = x0 + s * round(rx * 0.62) - (1 if s > 0 else 0)
            c.dot(bx, ny, PINK[2])
            c.dot(bx + 1, ny, PINK[2])


def leg(c, b, x, y, foot_x, foot_y, far=False):
    """Leg from hip (x, y) to foot, with a sock."""
    bias = -0.24 if far else 0.0
    knee = ((x + foot_x) / 2, (y + foot_y) / 2)
    shape = c.tube([(x, y), knee, (foot_x, foot_y - b.paw)], b.paw * 1.15, b.paw)
    colors = b.coat.points or b.coat.fur
    c.fill(shape, colors, bias=bias, line=None if far else colors[0])
    sock(c, b, c.ellipse(foot_x + 0.5, foot_y - b.paw * 0.75, b.paw * 1.25, b.paw * 0.95), 0.05, far)


def tail(c, b, pts, seam=True):
    shape = c.tube(pts, b.tail_r, b.tail_r * 0.92)
    # Rings along the tail, and a dark tip.
    tipx, tipy = pts[-1]
    tip = (c.xs - tipx) ** 2 + (c.ys - tipy) ** 2 < (b.tail_r * 1.9) ** 2
    rings = ((abs(c.xs - pts[0][0]) + abs(c.ys - pts[0][1])) % 6) < 2.2
    coat = b.coat
    colors = coat.points or coat.tail or coat.fur
    marks = (rings | tip) if colors is coat.fur and coat.stripe else None
    c.fill(shape, colors, line=colors[0] if seam else None, pattern=marks, pattern_colors=coat.stripe)


# -- poses -------------------------------------------------------------------


def walk_side(b, t, light=-0.5):
    """Walking toward +x. t in [0, 1)."""
    c = Canvas(CELL, CELL, light)
    bob = -abs(math.sin(TAU * t)) * 1.2
    cx = 32 - b.head[0] * 0.35
    back, front = cx - b.length / 2, cx + b.length / 2
    by = GROUND - b.leg - b.body * 0.72 + bob
    hip = by + b.body * 0.35

    def step(phase):
        a = TAU * (t + phase)
        return math.cos(a) * b.leg * 0.5, max(0.0, -math.sin(a)) * b.leg * 0.32

    sway = math.sin(TAU * t) * 2
    tail_pts = bezier(
        (back - b.body * 0.5, by - b.body * 0.25),
        (back - b.body - b.tail * 0.42, by - 1),
        (back - b.body - b.tail * 0.42 + sway * 0.4, by - b.tail * 0.62),
        (back - b.body - b.tail * 0.05 + sway, by - b.tail * 0.86),
    )
    tail(c, b, tail_pts, seam=False)
    for x, ph in ((back, 0.75), (front, 0.25)):
        dx, lift = step(ph)
        leg(c, b, x + 2.4, hip, x + 2.4 + dx, GROUND - lift - 0.6, far=True)
    torso = c.tube([(back, by), (cx, by + 0.4), (front, by - 0.4)], b.body, b.body * 0.95)
    st = stripes(c, cx, by, 5, 2, lean=0.25) & (c.ys < by + b.body * 0.15)
    fur(c, b, torso, st)
    belly = c.ellipse(cx + 1, by + b.body * 0.98, b.length * 0.55, b.body * 0.34)
    c.fill(belly, b.coat.white[1:4], bias=-0.1, clip=torso[0])
    for x, ph in ((back, 0.25), (front, 0.75)):
        dx, lift = step(ph)
        leg(c, b, x - 0.6, hip, x - 0.6 + dx, GROUND - lift)
    hb = math.sin(TAU * t * 2 + 0.8) * 0.5
    head(c, b, front + b.head[0] * 0.55, by - b.body * 0.55 - b.head[1] * 0.42 + hb, turn=b.head[0] * 0.24)
    c.outline()
    return c


def run_side(b, t, light=-0.5):
    """Galloping toward +x: legs reach out together, then gather under the body."""
    c = Canvas(CELL, CELL, light)
    stretch = math.cos(TAU * t)  # 1 reaching out, -1 gathered
    air = max(0.0, stretch) * 2.2
    cx = 33.5 - b.head[0] * 0.35
    half = b.length / 2 + stretch * b.body * 0.16
    back, front = cx - half, cx + half
    by = GROUND - b.leg * 0.72 - b.body * 0.72 - air
    arch = -max(0.0, -stretch) * b.body * 0.3
    hip = by + b.body * 0.3
    foot = GROUND - air * 1.2
    reach = b.leg * 0.5 + b.body * 0.45

    tail_pts = bezier(
        (back - b.body * 0.5, by - b.body * 0.2),
        (back - b.body - b.tail * 0.2, by - 1),
        (back - b.body - b.tail * 0.34, by - b.tail * 0.12 - stretch),
        (back - b.body - b.tail * 0.4, by - b.tail * 0.42 - stretch * 2),
    )
    tail(c, b, tail_pts, seam=False)
    # The far pair runs a little behind the near one.
    late = math.cos(TAU * (t - 0.1))
    leg(c, b, back + 2.4, hip, back + 2.4 - late * reach, foot - 0.8, far=True)
    leg(c, b, front + 2.4, hip, front + 2.4 + late * reach, foot - 0.8, far=True)
    torso = c.tube([(back, by), (cx, by + arch), (front, by - 0.6)], b.body, b.body * 0.95)
    st = stripes(c, cx, by, 5, 2, lean=0.25) & (c.ys < by + b.body * 0.15)
    fur(c, b, torso, st)
    belly = c.ellipse(cx + 1, by + b.body * 0.98, b.length * 0.55, b.body * 0.34)
    c.fill(belly, b.coat.white[1:4], bias=-0.1, clip=torso[0])
    leg(c, b, back - 0.6, hip, back - 0.6 - stretch * reach, foot)
    leg(c, b, front - 0.6, hip, front - 0.6 + stretch * reach, foot)
    head(c, b, front + b.head[0] * 0.6, by - b.body * 0.45 - b.head[1] * 0.36, turn=b.head[0] * 0.24, droop=0.15)
    c.outline()
    return c


def walk_front(b, t):
    c = Canvas(CELL, CELL)
    s = math.sin(TAU * t)
    bob = -abs(math.cos(TAU * t)) * 1.1
    r = b.body * 0.98
    by = GROUND - b.leg - r * 0.62 + bob
    tail(
        c, b,
        bezier((32, by - r * 0.4), (32 + r, by - b.tail * 0.5), (32 + r * 2.2 + s, by - b.tail * 0.5),
               (32 + r * 2.0 + s * 2, by - r * 0.6 - b.tail * 0.72)),
        seam=False,
    )  # fmt: skip
    for side in (-1, 1):
        lift = max(0.0, side * s) * b.leg * 0.3
        leg(c, b, 32 + side * r * 0.72, by + r * 0.3, 32 + side * r * 0.82, GROUND - 1.5 - lift, far=True)
    chest = c.ellipse(32, by, r, r * 1.05)
    fur(c, b, chest, bias=-0.04)
    for side in (-1, 1):
        lift = max(0.0, -side * s) * b.leg * 0.42
        leg(c, b, 32 + side * r * 0.42, by + r * 0.2, 32 + side * r * 0.40, GROUND - lift)
    c.fill(c.ellipse(32, by - r * 0.05, r * 0.52, r * 0.72), b.coat.white[1:], bias=0.02)
    head(c, b, 32 + s * 0.6, by - r * 0.62 - b.head[1] * 0.5)
    c.outline()
    return c


def walk_back(b, t):
    c = Canvas(CELL, CELL)
    s = math.sin(TAU * t)
    bob = -abs(math.cos(TAU * t)) * 1.1
    r = b.body
    by = GROUND - b.leg - r * 0.62 + bob
    hx, hy = 32 + s * 0.5, by - r * 0.62 - b.head[1] * 0.5
    for side in (-1, 1):
        ear(c, b, hx, hy, side, back=True)
    skull = c.ellipse(hx, hy, *b.head)
    nape = (abs(((c.xs - hx + 2) % 4) - 2) < 1.0) & (abs(c.xs - hx) < 6.5) & (c.ys < hy + 2)
    fur(c, b, skull, nape, seam=True, flip=True)
    for side in (-1, 1):
        lift = max(0.0, side * s) * b.leg * 0.3
        leg(c, b, 32 + side * r * 0.45, by + r * 0.3, 32 + side * r * 0.45, GROUND - 1.5 - lift, far=True)
    rump = c.ellipse(32, by, r, r * 1.05)
    bars = (((c.ys - by) % 4.5) < 1.7) & (abs(c.xs - 32) > r * 0.25)
    fur(c, b, rump, bars, seam=True, flip=True)
    for side in (-1, 1):
        lift = max(0.0, -side * s) * b.leg * 0.42
        leg(c, b, 32 + side * r * 0.62, by + r * 0.25, 32 + side * r * 0.66, GROUND - lift)
    tail(
        c, b,
        bezier((32, by), (32 - s, by - b.tail * 0.4), (32 + 3 + s * 2, by - b.tail * 0.7),
               (32 - 2 + s * 4, by - b.tail * 0.98)),
    )  # fmt: skip
    c.outline()
    return c


def sit(b, breath=0.0, wag=0.0, **face):
    """Sitting, facing the viewer. breath 0..1 raises chest and head."""
    c = Canvas(CELL, CELL)
    r = b.body * 1.06
    h = b.leg * 0.8 + b.body * 1.62
    top = GROUND - h - breath
    x = 31.0
    tail(
        c, b,
        bezier((x + r * 0.5, GROUND - 2.6), (x + r + b.tail * 0.5, GROUND - 1.5),
               (x + r + b.tail * 0.52 + wag, GROUND - b.tail * 0.42),
               (x + r + b.tail * 0.2 + wag * 2.4, GROUND - b.tail * 0.62)),
        seam=False,
    )  # fmt: skip
    torso = c.tube([(x, top + r * 0.6), (x, GROUND - r * 0.92)], r * 0.76, r)
    st = (((c.ys - GROUND) % 5) < 2) & (abs(c.xs - x) > r * 0.55)
    fur(c, b, torso, st, seam=True)
    for side in (-1, 1):
        plain(c, b, c.ellipse(x + side * r * 0.82, GROUND - r * 0.52, r * 0.5, r * 0.52), seam=True)
        sock(c, b, c.ellipse(x + side * r * 0.95, GROUND - 1.4, b.paw * 1.2, 1.5))
    for side in (-1, 1):
        leg(c, b, x + side * b.paw * 1.0, GROUND - b.leg * 0.72, x + side * b.paw * 1.1, GROUND)
    c.fill(c.ellipse(x, top + r * 0.98, r * 0.56, r * 0.82), b.coat.white[1:], bias=0.05)
    head(c, b, x, top - b.head[1] * 0.32 + 0.2, **face)
    c.outline()
    return c


def sleep(b, breath):
    c = Canvas(CELL, CELL)
    rx = b.length * 0.5 + b.body * 1.0
    ry = b.body * 0.98 + breath * 0.9
    cx, cy = 33.0, GROUND - ry
    back = c.ellipse(cx, cy, rx, ry)
    st = stripes(c, cx, cy, 5.5, 2.2, lean=-0.3) & (c.ys < cy + 1)
    fur(c, b, back, st)
    hy = GROUND - b.head[1] * 0.94 + breath * 0.3
    hx = cx - rx * 0.46
    plain(c, b, c.ellipse(cx + rx * 0.5, GROUND - ry * 0.6, rx * 0.42, ry * 0.58), seam=True)
    head(c, b, hx, hy, eyes="shut", droop=0.12)
    tail(
        c, b,
        bezier((cx + rx * 0.86, GROUND - 4), (cx + rx * 0.8, GROUND - 1.2), (cx + rx * 0.3, GROUND - 1.4),
               (hx + b.head[0] * 0.35, GROUND - b.tail_r)),
    )  # fmt: skip
    c.outline()
    return c


def eat(b, t):
    """Head down in the bowl, facing +x (mirrored to face west)."""
    chew = math.sin(TAU * t)
    return at_bowl(b, chew, dip=chew * 0.9, eyes="happy" if t < 0.5 else "shut", mouth="chew" if chew > 0 else "smile")


def sniff(b, i):
    """A close look at the food, and then it isn't good enough. Facing +x (mirrored to face west)."""
    if i < 3:
        return at_bowl(b, (0, 0.5, 1)[i], dip=(-3, -1.2, 0)[i], eyes="open", mouth="smile")
    # Head up and away, eyes shut.
    return at_bowl(b, (-0.6, 0.6)[i - 3], dip=-b.head[1] * 0.75, eyes="shut", mouth="frown", back_off=b.head[0] * 0.3)


def at_bowl(b, wag, dip, eyes, mouth, back_off=0.0):
    c = Canvas(CELL, CELL, 0.5)
    cx = 31 - b.head[0] * 0.2
    back, front = cx - b.length / 2, cx + b.length / 2
    by = GROUND - b.leg * 0.85 - b.body * 0.7
    low = by + b.body * 0.3
    tail(
        c, b,
        bezier((back - b.body * 0.5, by), (back - b.body - b.tail * 0.3, by + 2),
               (back - b.body - b.tail * 0.42, by - b.tail * 0.4 + wag),
               (back - b.body - b.tail * 0.1 + wag * 1.6, by - b.tail * 0.62)),
        seam=False,
    )  # fmt: skip
    leg(c, b, back + 2.4, by, back + 3, GROUND - 0.6, far=True)
    leg(c, b, front + 2, low, front + 3.4, GROUND - 0.6, far=True)
    torso = c.tube([(back, by), (cx, by), (front, low)], b.body, b.body * 0.86)
    st = stripes(c, cx, by, 5, 2, lean=0.2) & (c.ys < by + b.body * 0.2)
    fur(c, b, torso, st)
    plain(c, b, c.ellipse(back, by + b.body * 0.3, b.body * 0.75, b.body * 0.8), seam=True)
    leg(c, b, back - 0.6, by + b.body * 0.5, back, GROUND)
    leg(c, b, front - 0.6, low, front + 0.6, GROUND)
    hy = GROUND - b.head[1] * 1.12 + dip
    head(c, b, front + b.head[0] * 0.72 - back_off, hy, eyes=eyes, mouth=mouth, turn=b.head[0] * 0.24)
    c.outline()
    return c


def play(b, i, light=-0.5):
    """Crouch, wiggle, pounce, bat. Facing +x."""
    c = Canvas(CELL, CELL, light)
    # frame: (rear height, front height, jump, paw reach, paw height, eyes)
    rear, frontd, jump, reach, paw_y, eyes = [
        (1.0, 0.2, 0, 0.0, 0.0, "open"),
        (1.15, 0.2, 0, 0.0, 0.0, "open"),
        (1.0, 0.2, 0, 0.0, 0.0, "open"),
        (0.9, 1.1, 5, 0.6, 7.0, "open"),
        (1.1, 0.8, 7, 1.0, 5.0, "open"),
        (0.9, 0.3, 0, 1.0, 1.0, "happy"),
        (0.95, 0.35, 0, 0.8, 4.0, "happy"),
        (0.9, 0.3, 0, 1.0, 0.5, "happy"),
    ][i]
    wig = [0, 1.2, -1.2, 0, 0, 0, 0.6, 0][i]
    g = GROUND - jump
    cx = 26 - b.head[0] * 0.15
    back, front = cx - b.length / 2 + wig, cx + b.length / 2
    yb = g - b.leg * rear * 0.8 - b.body * 0.72
    yf = g - b.leg * frontd * 0.8 - b.body * 0.72
    tail(
        c, b,
        bezier((back - b.body * 0.4, yb), (back - b.body - b.tail * 0.3, yb - 2),
               (back - b.body * 0.9 - wig * 2, yb - b.tail * 0.6),
               (back - b.body * 0.2 - wig * 3, yb - b.tail * 0.86)),
        seam=False,
    )  # fmt: skip
    leg(c, b, back + 2.5, yb + 1, back + 2.5 - jump * 0.6, g - 0.6, far=True)
    leg(c, b, front + 2, yf + 2, front + 5 + reach * 4, g - 0.8 - paw_y * 0.6, far=True)
    torso = c.tube([(back, yb), (cx, (yb + yf) / 2), (front, yf)], b.body, b.body * 0.9)
    st = stripes(c, cx, (yb + yf) / 2, 5, 2, lean=0.25) & (c.ys < (yb + yf) / 2 + b.body * 0.1)
    fur(c, b, torso, st)
    plain(c, b, c.ellipse(back, yb + b.body * 0.3, b.body * 0.75, b.body * 0.8), seam=True)
    leg(c, b, back - 0.5, yb + b.body * 0.5, back - jump * 0.7, g)
    head(c, b, front + b.head[0] * 0.5, yf - b.head[1] * 0.62, eyes=eyes, turn=b.head[0] * 0.24)
    leg(c, b, front + 1, yf + b.body * 0.5, front + 4 + reach * 6, g - paw_y)
    c.outline()
    return c


def worn_out(b, breath, mouth):
    """Flopped on its side, belly to the viewer, getting its breath back."""
    c = Canvas(CELL, CELL)
    r = b.body * 0.92 + breath * 0.7
    cx = 32 - b.head[0] * 0.5
    back, front = cx - b.length * 0.5, cx + b.length * 0.42
    by = GROUND - r
    tail(
        c, b,
        bezier((back - b.body * 0.4, GROUND - 3), (back - b.body - 1, GROUND - 1),
               (back - b.body - b.tail * 0.3, GROUND - 2),
               (back - b.body - b.tail * 0.3, GROUND - b.tail * 0.4 - breath)),
        seam=False,
    )  # fmt: skip
    torso = c.tube([(back, by), (front, by)], r, r)
    st = stripes(c, cx, by, 5.5, 2.2, lean=0.2) & (c.ys < by - r * 0.1)
    fur(c, b, torso, st)
    c.fill(c.ellipse(cx, GROUND - r * 0.62, b.length * 0.5 + r * 0.35, r * 0.6), b.coat.white[1:], bias=0.04, clip=torso[0])
    # Both pairs of legs lie stretched out along the floor.
    for x, side in ((back + 1, -1), (front - 1, 1)):
        leg(c, b, x, GROUND - r * 0.5, x + side * b.leg * 0.4, GROUND - 0.4)
    head(c, b, front + b.head[0] * 0.78, GROUND - b.head[1] * 0.92 - breath * 0.4, eyes="happy", mouth=mouth, droop=0.3)
    c.outline()
    return c


DROP = {"w": BLUE[5], "b": BLUE[3]}


def wet(b, i):
    """Soaked and offended, dripping (0-1), and shaking itself dry (2-5)."""
    shaking = i >= 2
    c = sit(b, 0.0, 0.6 if i % 2 else -0.6, eyes="shut" if shaking else "half", mouth="frown", droop=0.55)
    # Wet fur is a shade darker.
    dry = c.px.copy()
    for colors in b.coat.ramps:
        for lighter, darker in zip(colors[1:], colors):
            c.px[(dry == np.array(lighter, dtype=dry.dtype)).all(axis=-1)] = darker
    if shaking:
        # A twist that runs down the body, over still paws.
        still = c.px.copy()
        for y in range(int(GROUND) - 4):
            c.px[y] = np.roll(still[y], round(math.sin(y * 0.33 + i * TAU / 4) * 1.6), axis=0)
    # A puddle under it, and water everywhere.
    puddle = c.ellipse(31, GROUND + 0.5, b.head[0] * 1.5, 2.6)[0] & (c.px[..., 3] == 0)
    c.px[puddle] = BLUE[4]
    top = int(GROUND) - round(b.leg * 0.8 + b.body * 1.62 + b.head[1] * 1.2)
    wide = round(b.head[0]) + 3
    if shaking:
        for side in (-1, 1):
            for k in range(6):
                x = 31 + side * (wide + (k * 5 + i * 3) % 9)
                c.stamp(x - (side < 0), top - 4 + k * 5 + (i + k) % 3, ["wb"] if k % 2 else ["ww", "wb"], DROP)
    else:
        for x, y in ((-wide, 9), (wide - 1, 13), (-wide + 4, 21), (wide - 4, 24), (-3, 25), (3, 19)):
            c.stamp(31 + x, top + y + i * 2, [".w", "ww", "wb"], DROP)
    return c


def bowl(filled, outlined=True):
    c = Canvas(32, 20)
    c.fill(c.poly([(3, 9), (29, 9), (26.5, 18.5), (5.5, 18.5)]), [RED[2]])
    c.rect(5, 10, 5, 8, RED[3])
    c.rect(23, 10, 5, 8, RED[1])
    c.rect(5, 17, 22, 1, RED[1])
    c.fill(c.ellipse(16, 9, 13.5, 4), [RED[3]])
    c.rect(6, 6, 12, 1, RED[4])
    c.fill(c.ellipse(16, 9, 11, 2.7), PLUM[1:3])
    if filled:
        c.fill(c.ellipse(16, 7.5, 10, 4.3), BROWN[2:5])
        rng = random.Random(5)
        for _ in range(11):
            x, y = rng.randrange(8, 23), rng.randrange(4, 10)
            c.stamp(x, y, ["ab", "bc"], {"a": GOLD[2], "b": BROWN[3], "c": BROWN[1]})
    c.stamp(13, 12, [".WWW..W", "WWWWWWW", ".WWW..W"], KEY)
    c.dot(14, 13, RED[1])
    if outlined:
        c.outline()
    return c


def in_bowl(b, breath, awake=False):
    """Curled up in its empty bowl. A kitten fits; a grown cat hangs over the sides."""
    c = Canvas(CELL, CELL)
    left, top = 16, 40
    c.paste(bowl(filled=False, outlined=False), left, top)
    rim = top + 9
    # The front of the bowl hides whatever is lower than its near edge.
    x = np.clip((c.xs - left - 16) / 13.5, -1, 1)
    inside = (c.ys < rim + 3.6 * np.sqrt(1 - x * x)) & (abs(c.xs - left - 16) < 13.5)
    big = b.body * 0.98 + b.length * 0.5
    over = big > 13
    rx, ry = big + (0.5 if over else 1.5), b.body * 0.86 + breath * 0.8
    cx, cy = 33.5, rim + 1.5 - ry * (0.8 if over else 0.62)
    body = c.ellipse(cx, cy, rx, ry)
    st = stripes(c, cx, cy, 5.5, 2.2, lean=-0.3) & (c.ys < cy + 2)
    # What hangs over the sides sags a little.
    fur(c, b, body, st, clip=inside | (c.ys < rim + (2 if over else -1)))
    if over:
        for side, long in ((1, 0.75), (-1, 0.5)):
            leg(c, b, cx + side * rx * 0.62, cy + ry * 0.3, cx + side * (rx * 0.62 + 2), rim + 2 + b.leg * long + breath * 0.3)
    hx, hy = cx - rx * (0.42 if over else 0.2), rim - b.head[1] * (0.86 if over else 0.5) + breath * 0.3
    head(c, b, hx, hy, eyes="half" if awake else "shut", mouth="frown" if awake else "smile", droop=0.35 if awake else 0.12)
    if over:
        # Its chin is on the edge, and a paw beside it.
        sock(c, b, c.ellipse(hx + b.head[0] * 0.95, rim + 2.5, b.paw * 1.3, b.paw))
    end = 6 if over else 3
    tail(
        c, b,
        bezier((cx + rx * 0.55, rim - 2), (cx + rx * 0.9, rim - 1), (left + 32.5, rim + 1),
               (left + 31.5 + (breath if over else 0), rim + end)),
    )  # fmt: skip
    c.outline()
    return c


def mirror(c: Canvas) -> Canvas:
    c.px = c.px[:, ::-1].copy()
    return c


def sheet(b: Build) -> Canvas:
    out = Canvas(CELL * COLS, CELL * ROWS)

    def put(row, frames):
        for col, f in enumerate(frames):
            out.paste(f, col * CELL, row * CELL)

    eight = [i / 8 for i in range(8)]
    breath = [0.0, 0.6, 1.0, 0.6]
    wag = [0.0, 1.0, 1.6, 0.6]
    put(0, [walk_front(b, t) for t in eight])
    put(1, [walk_back(b, t) for t in eight])
    # West is east re-lit and mirrored, so the light stays top-left.
    put(2, [mirror(walk_side(b, t, light=0.5)) for t in eight])
    put(3, [walk_side(b, t) for t in eight])
    put(4, [sit(b, breath[i], wag[i]) for i in range(4)] + [
        sit(b, 0.6, 0.6, eyes="half"),
        sit(b, 0.6, 0.6, eyes="shut"),
        sit(b, 0.0, 0.0, flick=1.0),
        sit(b, 0.0, 0.0, look=1),
    ])  # fmt: skip
    put(5, [sleep(b, x) for x in (0.0, 0.5, 1.0, 0.5)])
    put(6, [mirror(eat(b, t)) for t in (0.0, 0.25, 0.5, 0.75)])
    put(7, [play(b, i) for i in range(8)])
    put(8, [sit(b, breath[i], wag[i] * 1.4, eyes="happy") for i in range(4)])
    put(9, [sit(b, breath[i] * 0.4, -0.4, eyes="sad", mouth="frown", droop=0.75) for i in range(4)])
    put(10, [sit(b, breath[i], wag[i], mouth="meow" if i in (1, 2) else "smile") for i in range(4)])
    put(11, [mirror(run_side(b, t, light=0.5)) for t in eight])
    put(12, [run_side(b, t) for t in eight])
    put(13, [mirror(play(b, i, light=0.5)) for i in range(8)])
    put(14, [worn_out(b, breath[i], "meow" if i in (1, 2) else "smile") for i in range(4)])
    put(15, [mirror(sniff(b, i)) for i in range(5)])
    put(16, [wet(b, i) for i in range(6)])
    put(17, [in_bowl(b, x) for x in (0.0, 0.5, 1.0, 0.5)] + [in_bowl(b, 0.6, awake=True)] + [
        sit(b, x, x, look=2, turn=b.head[0] * 0.2, mouth="chew") for x in (0.0, 0.8)
    ])  # fmt: skip
    return out


# -- hide and seek -----------------------------------------------------------

TELL = 32


def tell_tail(b, i):
    """A tail curling out to the right from behind something."""
    c = Canvas(TELL, TELL)
    out = (0.45, 0.85, 1, 1)[i]
    sway = (0, 0, 1.6, -1.6)[i]
    long = b.tail * 1.05
    # Steep, so all of it stays on the plant's side of what the player can tap.
    wide = min(long * 0.95, 11.5)
    pts = bezier((1, 26), (1 + wide * 0.6 * out, 28), (1 + wide * out, 24),
                 (1 + wide * 0.9 * out + sway, 26 - long * 0.85 * out), n=20)  # fmt: skip
    tail(c, b, pts, seam=False)
    c.outline()
    return c


def tell_paws(b, i):
    """Two front paws, toes showing under a hem at the top of the bottom few rows."""
    c = Canvas(TELL, TELL)
    out = (1, 3, 3, 3)[i]
    for side in (-1, 1):
        tap = 1 if (i == 2 and side < 0) or (i == 3 and side > 0) else 0
        x, y = 16 + side * b.paw * 1.6, TELL - 4.5 + out - tap
        c.fill(c.ellipse(x, y - b.paw, b.paw * 1.2, b.paw * 2), b.coat.points or b.coat.fur)
        sock(c, b, c.ellipse(x, y - b.paw * 0.5, b.paw * 1.5, b.paw * 1.15))
        for toe in (-1, 1):
            c.dot(round(x + toe * 0.8 - 0.5), y, (b.coat.points or b.coat.white)[0])
    c.outline()
    return c


def tell_eyes(b, i):
    """Two eyes shining in the dark, in the middle of the cell."""
    c = Canvas(TELL, TELL)
    if i == 3:
        rows = ["....", "....", "LLLL", "...."] if not b.big_eyes else [".....", ".....", ".....", "LLLLL", "....."]
    elif i == 0:
        rows = ["....", "....", "LKKL", ".LL."] if not b.big_eyes else [".....", ".....", "LLKLL", "LGKGL", ".LLL."]
    else:
        rows = [".LL.", "LWKL", "LKKL", ".LL."] if not b.big_eyes else [".LLL.", "LWKLL", "LLKLL", "LGKGL", ".LLL."]
    w, gap = len(rows[0]), 2
    c.stamp(16 - gap - w, 14, rows, b.coat.key)
    c.stamp(16 + gap, 14, rows, b.coat.key)
    return c


def tells(b):
    """What gives a hidden cat away: one row each of tail, paws and eyes. See HideAndSeek.kt."""
    s = Canvas(TELL * 4, TELL * 3)
    for row, draw in enumerate((tell_tail, tell_paws, tell_eyes)):
        for i in range(4):
            s.paste(draw(b, i), i * TELL, row * TELL)
    return s


def main():
    for stage, build in STAGES.items():
        for name, coat in COATS.items():
            cat = replace(build, coat=coat)
            sheet(cat).save(f"cat_{stage}_{name}")
            tells(cat).save(f"tell_{stage}_{name}")
        print(f"cat_{stage}_*.png, tell_{stage}_*.png")


if __name__ == "__main__":
    main()
