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


# Loudness of each sound's peak: paws and thumps sit under the voice.
SOUNDS = {squeak: 0.4, chirp: 0.55, scamper: 0.3, leap: 0.6, thump: 0.6, trill: 0.55}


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
