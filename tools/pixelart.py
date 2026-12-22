"""Shared pixel-art toolkit: one palette, plus shape, shading and outline helpers.

Imported by generate_cat.py and generate_sprites.py. Everything here is
deterministic, so re-running the generators yields identical pixels.

Shapes are described in continuous coordinates, sampled on the pixel grid and
shaded by quantising a surface normal onto a short, hue-shifted colour ramp
(shadows lean plum, highlights lean butter). That is what gives the art its
16-bit look.
"""
from __future__ import annotations

import math
from pathlib import Path

import numpy as np
from PIL import Image

RES = Path(__file__).parent.parent / "app" / "src" / "main" / "res"
OUT = RES / "drawable-nodpi"


def hex_rgba(h: str, a: int = 255) -> tuple[int, int, int, int]:
    h = h.lstrip("#")
    return int(h[0:2], 16), int(h[2:4], 16), int(h[4:6], 16), a


def ramp(*colors: str) -> list[tuple[int, int, int, int]]:
    """Dark-to-light list of colours."""
    return [hex_rgba(c) for c in colors]


INK = hex_rgba("#2b1a33")
OUTLINE = hex_rgba("#46202f")
WHITE = hex_rgba("#fffdf4")

ORANGE = ramp("#9c4325", "#c9602a", "#e8883a", "#f7ab52", "#ffcb7a")
STRIPE = ramp("#7c2f24", "#9c4325", "#b9532a", "#cf6a30", "#dd8040")
CREAM = ramp("#c68f78", "#e6bd98", "#fbe2bd", "#fff3da", "#fffdf4")
PINK = ramp("#b34a63", "#dd6f7f", "#f59a9a", "#ffc2b8", "#ffe0d6")
WOOD = ramp("#4a2638", "#6e3a42", "#95564b", "#b97a58", "#d9a070", "#f0c48f")
FLOOR = ramp("#7a4a4e", "#935d57", "#ab7263", "#bd8570", "#cf9b80", "#dfb294")
TEAL = ramp("#23415a", "#2f6470", "#458b86", "#6db09a", "#a2d2b0", "#d5efcd")
BLUE = ramp("#2c2f66", "#3f55a0", "#5583cf", "#7db4ea", "#b5dcf7", "#e6f6fd")
PLUM = ramp("#2b1a33", "#46294f", "#6b3f70", "#955d8e", "#c088ae", "#e6b8cb")
RED = ramp("#6e1f3c", "#a52e48", "#d64a55", "#f0766a", "#ffaa8c", "#ffd7bc")
GOLD = ramp("#8a4a2c", "#c27a30", "#eaa93c", "#ffd25c", "#ffeb9c", "#fffbd9")
GREEN = ramp("#1f4a46", "#2f6e4e", "#4b9857", "#7cc065", "#b4e07e", "#e2f7b0")
GREY = ramp("#3d3a55", "#5f5f7c", "#8788a3", "#b0b4c8", "#d6dae6", "#f5f7fb")
BROWN = ramp("#3f2030", "#5e3238", "#80493f", "#a3664a", "#c48a5e", "#e2b483")


class Canvas:
    """RGBA pixel buffer with shaded-shape drawing."""

    def __init__(self, w: int, h: int, light_x: float = -0.5):
        self.w, self.h = w, h
        self.px = np.zeros((h, w, 4), dtype=np.uint8)
        n = math.sqrt(light_x**2 + 0.72**2 + 0.55**2)
        self.light = (light_x / n, -0.72 / n, 0.55 / n)
        ys, xs = np.mgrid[0:h, 0:w]
        self.xs, self.ys = xs + 0.5, ys + 0.5

    # -- shape samplers: each returns (inside mask, nx, ny) ------------------

    def ellipse(self, cx, cy, rx, ry, rot=0.0):
        c, s = math.cos(rot), math.sin(rot)
        dx, dy = self.xs - cx, self.ys - cy
        u, v = (dx * c + dy * s) / rx, (-dx * s + dy * c) / ry
        return u * u + v * v <= 1.0, u * c - v * s, u * s + v * c

    def tube(self, pts, r0, r1=None):
        """Thick polyline whose radius tapers from r0 to r1."""
        r1 = r0 if r1 is None else r1
        best = np.full((self.h, self.w), np.inf)
        nx, ny = np.zeros_like(best), np.zeros_like(best)
        n = len(pts) - 1
        for i in range(n):
            (ax, ay), (bx, by) = pts[i], pts[i + 1]
            ex, ey = bx - ax, by - ay
            ll = ex * ex + ey * ey or 1e-9
            t = np.clip(((self.xs - ax) * ex + (self.ys - ay) * ey) / ll, 0, 1)
            r = r0 + (r1 - r0) * (i + t) / n
            ddx, ddy = (self.xs - ax - t * ex) / r, (self.ys - ay - t * ey) / r
            d = np.hypot(ddx, ddy)
            m = d < best
            best = np.where(m, d, best)
            nx, ny = np.where(m, ddx, nx), np.where(m, ddy, ny)
        return best <= 1.0, nx, ny

    def poly(self, pts):
        inside = np.zeros((self.h, self.w), dtype=bool)
        j = len(pts) - 1
        for i in range(len(pts)):
            (xi, yi), (xj, yj) = pts[i], pts[j]
            if yi != yj:
                cross = (yi > self.ys) != (yj > self.ys)
                inside ^= cross & (self.xs < (xj - xi) * (self.ys - yi) / (yj - yi) + xi)
            j = i
        zero = np.zeros((self.h, self.w))
        return inside, zero, zero

    # -- painting ------------------------------------------------------------

    def shade(self, nx, ny, levels, bias=0.0):
        nz = np.sqrt(np.clip(1 - nx * nx - ny * ny, 0, 1))
        lx, ly, lz = self.light
        v = np.clip((nx * lx + ny * ly + nz * lz + 0.45) / 1.45 + bias, 0, 0.999)
        return (v * levels).astype(int)

    def fill(self, shape, colors, bias=0.0, line=None, clip=None, pattern=None, pattern_colors=None):
        """Paint a shaded shape.

        line: colour for the seam drawn where the shape's rim overlaps paint
        that is already there, which separates e.g. a leg from the body.
        pattern: boolean mask painted with pattern_colors at the same shade.
        """
        mask, nx, ny = shape
        if clip is not None:
            mask = mask & clip
        idx = self.shade(nx, ny, len(colors), bias)
        col = np.array(colors, dtype=np.uint8)[idx]
        if pattern is not None:
            pcol = np.array(pattern_colors, dtype=np.uint8)[np.clip(idx, 0, len(pattern_colors) - 1)]
            col = np.where(pattern[..., None], pcol, col)
        if line is not None:
            under = self.px[..., 3] > 0
            col = np.where((edge(mask) & near(under & ~mask))[..., None], np.array(line, dtype=np.uint8), col)
        self.px[mask] = col[mask]
        return mask

    def dot(self, x, y, color):
        x, y = int(x), int(y)
        if 0 <= x < self.w and 0 <= y < self.h:
            self.px[y, x] = color

    def rect(self, x, y, w, h, color):
        x0, y0 = max(int(x), 0), max(int(y), 0)
        self.px[y0 : max(int(y + h), 0), x0 : max(int(x + w), 0)] = color

    def stamp(self, x, y, rows, key, mirror=False):
        """Draw hand-placed pixels. '.' and ' ' are transparent."""
        for dy, row in enumerate(rows):
            for dx, ch in enumerate(row[::-1] if mirror else row):
                if ch not in ". ":
                    self.dot(x + dx, y + dy, key[ch])

    def outline(self, color=OUTLINE):
        solid = self.px[..., 3] > 0
        self.px[near(solid) & ~solid] = color

    def paste(self, other: "Canvas", x=0, y=0):
        for sy in range(max(0, -y), min(other.h, self.h - y)):
            for sx in range(max(0, -x), min(other.w, self.w - x)):
                if other.px[sy, sx, 3]:
                    self.px[y + sy, x + sx] = other.px[sy, sx]

    def image(self) -> Image.Image:
        return Image.fromarray(self.px, "RGBA")

    def save(self, name: str):
        OUT.mkdir(parents=True, exist_ok=True)
        self.image().save(OUT / f"{name}.png", optimize=True)


def near(mask):
    """Pixels 4-adjacent to the mask."""
    out = np.zeros_like(mask)
    out[1:] |= mask[:-1]
    out[:-1] |= mask[1:]
    out[:, 1:] |= mask[:, :-1]
    out[:, :-1] |= mask[:, 1:]
    return out


def edge(mask):
    """Pixels of the mask that touch its outside."""
    return mask & near(~mask)


def bezier(p0, p1, p2, p3, n=14):
    out = []
    for i in range(n + 1):
        t = i / n
        a, b, c, d = (1 - t) ** 3, 3 * t * (1 - t) ** 2, 3 * t * t * (1 - t), t**3
        out.append(
            (a * p0[0] + b * p1[0] + c * p2[0] + d * p3[0], a * p0[1] + b * p1[1] + c * p2[1] + d * p3[1])
        )
    return out
