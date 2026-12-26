#!/usr/bin/env -S uv run --script
# /// script
# requires-python = ">=3.11"
# dependencies = ["numpy==2.3.5"]
# ///
"""Generate the game's sound effects as small WAV files in res/raw.

Every sound is a pulse or triangle wave with a moving pitch, like the sound
chips the 16-bit look comes from. The output is deterministic.
"""

from __future__ import annotations

import wave
from pathlib import Path

import numpy as np

RAW = Path(__file__).resolve().parent.parent / "app/src/main/res/raw"
RATE = 22_050
# Waves are drawn this much finer and averaged down, which keeps high notes clean.
OVERSAMPLE = 8


def curve(ms, *points):
    """A line through (position 0..1, value) points, one value per fine sample."""
    n = int(RATE * ms / 1000) * OVERSAMPLE
    xs, ys = zip(*points, strict=True)
    return np.interp(np.linspace(0, 1, n), xs, ys)


def down(x):
    return x.reshape(-1, OVERSAMPLE).mean(axis=1)


def voice(pitch, duty=0.5, soft=0.0, vibrato=0.0, rate=0.0):
    """Pulse wave following pitch in Hz. soft blends in a triangle; vibrato is a share of the pitch."""
    t = np.arange(len(pitch)) / (RATE * OVERSAMPLE)
    pitch = pitch * (1 + vibrato * np.sin(2 * np.pi * rate * t))
    phase = np.cumsum(pitch / (RATE * OVERSAMPLE)) % 1
    pulse = np.where(phase < duty, 1.0, -1.0) - (2 * duty - 1)
    triangle = 4 * np.abs(phase - 0.5) - 1
    return down(pulse * (1 - soft) + triangle * soft)


def noise(ms, seed, smooth=1):
    x = np.random.default_rng(seed).uniform(-1, 1, int(RATE * ms / 1000))
    return np.convolve(x, np.ones(smooth) / smooth, mode="same")


def shaped(x, *points, fade_ms=4):
    """Apply a loudness curve, and fade both ends to silence so nothing clicks."""
    xs, ys = zip(*points, strict=True)
    x = x * np.interp(np.linspace(0, 1, len(x)), xs, ys)
    n = int(RATE * fade_ms / 1000)
    ramp = np.linspace(0, 1, n)
    x[:n] *= ramp
    x[-n:] *= ramp[::-1]
    return x


def gap(ms):
    return np.zeros(int(RATE * ms / 1000))


def roll(x, hz, depth):
    """The flutter in a cat's "prrt"."""
    t = np.arange(len(x)) / RATE
    return x * (1 - depth * (0.5 + 0.5 * np.cos(2 * np.pi * hz * t)))


def squeak():
    def blip(low, high):
        return shaped(voice(curve(62, (0, low), (0.7, high), (1, high * 0.94)), duty=0.5, soft=0.6), (0, 1), (1, 0.5))

    return np.concatenate([blip(1800, 2400), gap(16), blip(2000, 2600)])


def chirp():
    x = voice(curve(220, (0, 500), (0.55, 620), (1, 900)), duty=0.3, soft=0.4)
    return shaped(roll(x, 34, 0.75), (0, 0.6), (0.6, 1), (1, 0.5))


def scamper():
    out = np.zeros(int(RATE * 0.42))
    for i, at in enumerate((0, 95, 180, 255, 320, 375)):
        tick = shaped(noise(34, seed=i, smooth=3), (0, 1), (0.35, 0.4), (1, 0), fade_ms=2)
        start = int(RATE * at / 1000)
        out[start : start + len(tick)] += tick * (1.0 if i % 2 == 0 else 0.7)
    return out


def leap():
    x = voice(curve(200, (0, 400), (0.35, 480), (0.8, 1000), (1, 860)), duty=0.3, soft=0.35)
    return shaped(roll(x, 40, 0.35), (0, 0.5), (0.5, 1), (0.85, 0.9), (1, 0.2))


def thump():
    # The pulse's overtones carry it on phone speakers, which can't play 70 Hz.
    body = shaped(voice(curve(120, (0, 160), (1, 70)), duty=0.4, soft=0.5), (0, 1), (0.3, 0.6), (1, 0))
    puff = shaped(noise(120, seed=9, smooth=5), (0, 1), (0.25, 0.3), (1, 0))
    return body + puff * 0.8


def trill():
    def warble(ms, low, high):
        x = voice(curve(ms, (0, low), (0.4, high), (1, low * 1.12)), duty=0.3, soft=0.45, vibrato=0.05, rate=26)
        return shaped(x, (0, 0.7), (0.4, 1), (1, 0.35))

    return np.concatenate([warble(150, 560, 760), gap(20), warble(150, 660, 900), gap(20), warble(210, 780, 1120)])


def muffled(x, width):
    """Dulls a sound, as if it came from inside a box or behind a curtain."""
    kernel = np.hanning(width + 2)[1:-1]
    return np.convolve(x, kernel / kernel.sum(), mode="same")


def rustle():
    """Leaves, cloth or cardboard, pushed twice."""
    out = np.zeros(int(RATE * 0.32))
    for i, (at, ms, loud) in enumerate(((0, 90, 0.8), (55, 70, 0.6), (130, 110, 1.0), (205, 100, 0.55))):
        puff = noise(ms, seed=20 + i, smooth=2)
        # Fast flutter breaks the hiss up into crackles.
        puff = shaped(roll(puff, 70 + 12 * i, 0.8), (0, 0.2), (0.25, 1), (1, 0))
        start = int(RATE * at / 1000)
        out[start : start + len(puff)] += puff * loud
    return out


def giggle():
    """ "Mrr-hrr-hrr", with a paw over the mouth."""

    def hrr(ms, high, low):
        x = voice(curve(ms, (0, high * 0.9), (0.25, high), (1, low)), duty=0.35, soft=0.4)
        return shaped(roll(x, 38, 0.5), (0, 0.6), (0.3, 1), (1, 0.1))

    parts = [hrr(130, 620, 520), gap(28), hrr(85, 700, 540), gap(26), hrr(85, 760, 580), gap(26), hrr(110, 700, 480)]
    x = muffled(np.concatenate(parts), 18)
    return shaped(x, (0, 1), (1, 0.8))


def meow():
    """ "Mrr-ow?": a rolled start, a bright open middle, and a little question at the end."""
    pitch = curve(430, (0, 430), (0.18, 520), (0.45, 760), (0.7, 640), (0.88, 520), (1, 560))
    bright = voice(pitch, duty=0.25, soft=0.25, vibrato=0.012, rate=7)
    dark = muffled(voice(pitch, duty=0.4, soft=0.6), 16)
    # The mouth opens for the "ow" and closes again.
    mouth = np.interp(np.linspace(0, 1, len(pitch) // OVERSAMPLE), (0, 0.15, 0.4, 0.65, 1), (0, 0.1, 1, 0.6, 0))
    x = dark * (1 - mouth) + bright * mouth
    n = int(len(x) * 0.22)
    x[:n] = roll(x[:n], 36, 0.6)
    return shaped(x, (0, 0.4), (0.2, 0.8), (0.45, 1), (0.75, 0.6), (1, 0.05), fade_ms=8)


def pickup():
    """A small, round pop as something leaves the tray."""
    return shaped(voice(curve(75, (0, 420), (1, 900)), duty=0.5, soft=0.7), (0, 1), (0.6, 0.8), (1, 0))


def clatter(ms, count, seed, low, high, fall):
    """Many little hard things landing. Each is a short ping with some grit in it."""
    rng = np.random.default_rng(seed)
    out = np.zeros(int(RATE * ms / 1000))
    for i in range(count):
        at = (i + rng.uniform(0, 0.8)) / (count + 1)
        size = rng.uniform(14, 26)
        pitch = rng.uniform(low, high)
        ping = voice(curve(size, (0, pitch), (1, pitch * 0.7)), duty=0.4, soft=0.5)
        bit = ping * 0.6 + noise(size, seed=seed * 100 + i, smooth=2)[: len(ping)] * 0.6
        bit = shaped(bit, (0, 1), (0.3, 0.45), (1, 0), fade_ms=1.5)
        start = min(int(at * len(out)), len(out) - len(bit))
        out[start : start + len(bit)] += bit * rng.uniform(0.6, 1) * (1 - fall * at)
    return out


def pour():
    """Kibble rattling into the bowl."""
    return shaped(clatter(520, 22, seed=3, low=700, high=1500, fall=0.5), (0, 1), (0.85, 0.9), (1, 0.2))


def crunch():
    """One bite: a crack, then smaller bits between the teeth."""
    crack = shaped(noise(60, seed=41, smooth=3), (0, 1), (0.3, 0.5), (1, 0), fade_ms=2)
    bits = clatter(150, 7, seed=6, low=350, high=800, fall=0.6)
    out = np.zeros(int(RATE * 0.17))
    out[: len(crack)] += crack
    out[-len(bits) :] += bits * 0.8
    return out


def snuffle():
    """Two short breaths in through the nose."""

    def breath(ms, seed, loud):
        x = noise(ms, seed=seed, smooth=2) - 0.6 * noise(ms, seed=seed, smooth=9)
        return shaped(x, (0, 0.1), (0.6, loud), (1, 0), fade_ms=8)

    return np.concatenate([breath(95, 51, 0.8), gap(55), breath(120, 52, 1.0)])


def purr():
    """Breathing out, then in, with the motor running."""

    def breath(ms, pitch, hz, dull):
        # Well above a real purr's 25 Hz, which phone speakers can't play; that is in the flutter.
        x = voice(curve(ms, (0, pitch), (0.5, pitch * 1.08), (1, pitch * 0.95)), duty=0.15, soft=0.0)
        x = muffled(x + noise(ms, seed=int(pitch), smooth=4)[: len(x)] * 0.5, dull)
        return shaped(roll(x, hz, 0.9), (0, 0.2), (0.3, 1), (0.75, 0.9), (1, 0.1), fade_ms=20)

    return np.concatenate([breath(620, 230, 24, 7), breath(520, 270, 27, 10) * 0.7])


def scoop():
    """A scrape along the floor, and something landing in the scoop."""
    scrape = noise(190, seed=61, smooth=3)
    scrape = shaped(roll(scrape, 55, 0.5), (0, 0.2), (0.7, 0.8), (1, 0.1))
    plop = shaped(voice(curve(110, (0, 460), (0.3, 300), (1, 620)), duty=0.4, soft=0.5), (0, 1), (1, 0))
    return np.concatenate([scrape * 0.6, gap(25), plop])


def brush():
    """Two strokes through thick fur."""

    def stroke(ms, seed):
        x = noise(ms, seed=seed, smooth=4)
        return shaped(roll(x, 85, 0.35), (0, 0.1), (0.35, 1), (1, 0), fade_ms=10)

    return np.concatenate([stroke(200, 71), gap(50), stroke(240, 72)])


def bounce():
    """A ball of yarn: three soft hops, each smaller."""

    def hop(ms, high, loud):
        return shaped(voice(curve(ms, (0, high), (1, high * 0.55)), duty=0.5, soft=0.85), (0, loud), (1, 0))

    parts = [hop(90, 340, 1), gap(75), hop(75, 380, 0.65), gap(45), hop(60, 420, 0.4)]
    return muffled(np.concatenate(parts), 10)


def tick():
    """A button: a soft clunk, as if through thick cloth. It is heard the most, so it stays in the background."""
    body = voice(curve(75, (0, 340), (0.3, 250), (1, 237.5)), duty=0.5, soft=1.0)
    tap = shaped(noise(26, seed=81, smooth=12), (0, 1), (1, 0))
    body[: len(tap)] += tap * 0.8
    return shaped(muffled(body, 30), (0, 1), (0.3, 0.45), (0.65, 0.12), (1, 0), fade_ms=5)


def mix(ms, *parts):
    """Lays (start in ms, sound) parts over each other."""
    out = np.zeros(int(RATE * ms / 1000))
    for at, x in parts:
        i = int(RATE * at / 1000)
        x = x[: len(out) - i]
        out[i : i + len(x)] += x
    return out


def drop(pitch, ms=55):
    """A bubble closing: a round note that slides up."""
    return shaped(voice(curve(ms, (0, pitch), (1, pitch * 1.7)), soft=1.0), (0, 1), (0.4, 0.6), (1, 0), fade_ms=2)


def splash():
    """A paw slapping the pond, the spray, and drops falling back."""
    body = shaped(voice(curve(130, (0, 300), (0.4, 150), (1, 260)), soft=0.9), (0, 1), (1, 0)) * 0.7
    slap = shaped(noise(70, 111, 6), (0, 1), (1, 0), fade_ms=2) * 1.8
    # The hiss gets duller as the water falls.
    sharp, dull = (x / np.abs(x).max() for x in (noise(480, 112, 2), noise(480, 112, 10)))
    t = np.linspace(0, 1, len(sharp))
    spray = shaped(sharp * (1 - t) + dull * t, (0, 0.2), (0.15, 1), (0.45, 0.4), (1, 0))
    drops = ((260, 560, 0.45), (340, 900, 0.35), (400, 680, 0.35), (490, 1010, 0.25), (580, 760, 0.18))
    return mix(660, (0, slap), (0, body), (20, spray * 0.8), *((at, drop(pitch, 50) * loud) for at, pitch, loud in drops))


def shake():
    """Wet fur flapping from side to side, and drops flying off it."""
    parts, at = [], 0
    for i in range(12):
        flap = shaped(noise(85, 120 + i, 4 if i % 2 else 6), (0, 0.1), (0.35, 1), (1, 0), fade_ms=6)
        parts.append((at, flap * np.interp(i, (0, 3, 8, 11), (0.5, 1, 0.9, 0.3))))
        at += 88 if i <= 8 else 102
    rng = np.random.default_rng(5)
    for _ in range(9):
        parts.append((rng.uniform(150, 1120), drop(rng.uniform(900, 1700), 28) * rng.uniform(0.06, 0.15)))
    return mix(1250, *parts)


def tweet():
    """A small bird somewhere above: two falling notes, twice, and a trill."""

    def note(ms, start, top, end, loud):
        return shaped(voice(curve(ms, (0, start), (0.3, top), (1, end)), soft=1.0), (0, 0.3), (0.3, loud), (1, 0), fade_ms=8)

    def call(loud):
        return np.concatenate([note(85, 3000, 3700, 3100, loud), gap(35), note(120, 2700, 2900, 2300, loud), gap(110)])

    ending = [x for i in range(5) for x in (note(38, 2900, 3500, 2900, 0.8 - 0.1 * i), gap(18))]
    return np.concatenate([call(1.0), call(0.8), *ending])


def cricket():
    """Three soft chirrs in the grass."""

    def chirr(loud):
        x = roll(voice(curve(170, (0, 3900), (1, 4000)), soft=1.0), 29, 0.95)
        return shaped(x, (0, 0.4), (0.4, loud), (1, loud * 0.5), fade_ms=10)

    return np.concatenate([chirr(0.8), gap(190), chirr(1.0), gap(190), chirr(0.7)])


def gate():
    """The latch, and an old hinge."""
    clink = shaped(voice(curve(45, (0, 1500), (1, 1380)), duty=0.3, soft=0.5), (0, 1), (0.2, 0.4), (1, 0), fade_ms=1.5)
    rng = np.random.default_rng(8)
    pitches = np.interp(range(14), (0, 5, 10, 13), (420, 620, 540, 700))
    creak = voice(curve(520, *((i / 13, pitch * rng.uniform(0.95, 1.05)) for i, pitch in enumerate(pitches))), duty=0.2, soft=0.45)
    creak = shaped(muffled(roll(creak, 47, 0.7), 9), (0, 0.1), (0.3, 0.8), (0.75, 0.7), (1, 0), fade_ms=15)
    return mix(720, (0, clink * 0.7), (55, clink * 0.45), (150, creak * 0.6))


# Loudness of each sound's peak: paws and thumps sit under the voice, birds and crickets far away.
SOUNDS = {
    squeak: 0.4, chirp: 0.55, scamper: 0.3, leap: 0.6, thump: 0.6, trill: 0.55, rustle: 0.35, giggle: 0.5, meow: 0.5,
    pickup: 0.3, pour: 0.4, crunch: 0.4, snuffle: 0.3, purr: 0.5, scoop: 0.4, brush: 0.3, bounce: 0.5, tick: 0.15,
    splash: 0.5, shake: 0.35, tweet: 0.16, cricket: 0.1, gate: 0.3,
}  # fmt: skip


def main():
    RAW.mkdir(parents=True, exist_ok=True)
    for make, peak in SOUNDS.items():
        x = make()
        pcm = np.round(x / np.abs(x).max() * peak * 32_767).astype("<i2")
        with wave.open(str(RAW / f"{make.__name__}.wav"), "wb") as f:
            f.setnchannels(1)
            f.setsampwidth(2)
            f.setframerate(RATE)
            f.writeframes(pcm.tobytes())
        print(f"{make.__name__}.wav  {len(pcm) * 1000 // RATE} ms")


if __name__ == "__main__":
    main()
