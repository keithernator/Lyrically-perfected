#!/usr/bin/env python3
"""Procedural sample-track generator for Lyrically.

Composes five original instrumental tracks (chord pads, bass, melody,
drums, echo-space reverb) and writes them to assets/audio/*.mp3.

Usage:
    pip install numpy soundfile
    python tools/generate_audio.py

Deterministic: every track is seeded, so re-running reproduces the
exact same audio. No copyrighted material is used.
"""
from __future__ import annotations

import math
import os

import numpy as np
import soundfile as sf

SR = 32000  # sample rate (Hz)
OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "assets", "audio")

QUALITIES = {
    "maj": [0, 4, 7],
    "min": [0, 3, 7],
    "maj7": [0, 4, 7, 11],
    "m7": [0, 3, 7, 10],
    "7": [0, 4, 7, 10],
}


# ---------------------------------------------------------------- helpers

def t_arr(n: int) -> np.ndarray:
    return np.arange(n, dtype=np.float64) / SR


def midi_freq(m: float) -> float:
    return 440.0 * (2.0 ** ((m - 69) / 12.0))


def adsr(n: int, a: float, d: float, s: float, r: float) -> np.ndarray:
    """Attack/decay/sustain/release envelope of exactly n samples."""
    env = np.zeros(n)
    a_n = min(int(a * SR), n)
    d_n = min(int(d * SR), n - a_n)
    r_n = min(int(r * SR), n - a_n - d_n)
    s_n = n - a_n - d_n - r_n
    i = 0
    if a_n:
        env[i:i + a_n] = np.linspace(0.0, 1.0, a_n, endpoint=False)
        i += a_n
    if d_n:
        env[i:i + d_n] = np.linspace(1.0, s, d_n, endpoint=False)
        i += d_n
    if s_n:
        env[i:i + s_n] = s
        i += s_n
    if r_n:
        env[i:i + r_n] = np.linspace(s, 0.0, r_n)
    return env


# ---------------------------------------------------------------- voices

def v_pad(f0: float, dur: float, vel: float) -> np.ndarray:
    n = max(int(dur * SR), 1)
    tt = t_arr(n)
    x = np.zeros(n)
    for dt, amp in ((1.0, 1.0), (1.004, 0.55), (0.996, 0.55), (2.0, 0.16), (3.0, 0.06)):
        x += amp * np.sin(2 * np.pi * f0 * dt * tt)
    env = adsr(n, a=min(0.5, dur * 0.35), d=0.25, s=0.72, r=min(0.9, dur * 0.45))
    return x * env * vel / 2.4


def v_pluck(f0: float, dur: float, vel: float, bright: float = 2.4) -> np.ndarray:
    n = max(int(dur * SR), 1)
    tt = t_arr(n)
    x = np.zeros(n)
    for k, amp in ((1, 1.0), (2, 0.45), (3, 0.22), (4, 0.12), (5, 0.06)):
        x += amp * np.sin(2 * np.pi * f0 * k * tt) * np.exp(-tt * (bright + k * 0.9))
    atk = np.minimum(tt / 0.004, 1.0)
    return x * atk * vel / 1.9


def v_piano(f0: float, dur: float, vel: float) -> np.ndarray:
    n = max(int(dur * SR), 1)
    tt = t_arr(n)
    x = np.zeros(n)
    for k in range(1, 9):
        f = f0 * k * (1 + 0.0004 * k * k)  # slight inharmonicity
        if f > SR / 2 - 500:
            break
        x += (1.0 / (k ** 1.35)) * np.sin(2 * np.pi * f * tt) * np.exp(-tt * (1.1 + 0.55 * k))
    atk = np.minimum(tt / 0.003, 1.0)
    return x * atk * vel / 1.6


def v_bass(f0: float, dur: float, vel: float) -> np.ndarray:
    n = max(int(dur * SR), 1)
    tt = t_arr(n)
    x = (np.sin(2 * np.pi * f0 * tt)
         + 0.22 * np.sin(4 * np.pi * f0 * tt)
         + 0.07 * np.sin(6 * np.pi * f0 * tt))
    env = adsr(n, 0.008, 0.09, 0.72, min(0.18, dur * 0.35))
    return x * env * vel / 1.3


def v_kick(vel: float) -> np.ndarray:
    n = int(0.28 * SR)
    tt = t_arr(n)
    freqs = 48 + 90 * np.exp(-tt * 30)
    phase = 2 * np.pi * np.cumsum(freqs) / SR
    body = np.sin(phase) * np.exp(-tt * 7)
    click_n = int(0.01 * SR)
    body[:click_n] += 0.35 * np.exp(-t_arr(click_n) * 220) * np.sin(
        2 * np.pi * 1200 * t_arr(click_n))
    return body * vel


def v_snare(vel: float, rng: np.random.Generator, bright: float = 1.0) -> np.ndarray:
    n = int(0.22 * SR)
    tt = t_arr(n)
    nz = rng.standard_normal(n)
    nz = nz - np.concatenate(([0.0], nz[:-1]))  # crude high-pass on noise
    tone = np.sin(2 * np.pi * 186 * tt) * np.exp(-tt * 32)
    return (0.75 * nz * np.exp(-tt * 22) + 0.5 * tone) * vel * bright


def v_hat(vel: float, rng: np.random.Generator, decay: float = 90.0) -> np.ndarray:
    n = int(0.07 * SR)
    nz = rng.standard_normal(n)
    nz = nz - np.concatenate(([0.0], nz[:-1]))
    return nz * np.exp(-t_arr(n) * decay) * vel * 0.5


def v_shaker(vel: float, rng: np.random.Generator) -> np.ndarray:
    n = int(0.09 * SR)
    nz = rng.standard_normal(n)
    nz = nz - np.concatenate(([0.0], nz[:-1]))
    return nz * np.exp(-t_arr(n) * 36) * vel * 0.4


# ---------------------------------------------------------------- mixer / fx

class Mix:
    def __init__(self, n_samples: int):
        self.buf = np.zeros((n_samples, 2))

    def add(self, start_s: float, sig: np.ndarray, gain: float = 1.0, pan: float = 0.0):
        i0 = int(start_s * SR)
        i1 = min(i0 + len(sig), len(self.buf))
        if i1 <= i0 or i0 < 0:
            return
        seg = sig[: i1 - i0] * gain
        ang = (np.clip(pan, -1.0, 1.0) + 1.0) * math.pi / 4.0
        self.buf[i0:i1, 0] += seg * math.cos(ang)
        self.buf[i0:i1, 1] += seg * math.sin(ang)


def echo_space(x: np.ndarray) -> np.ndarray:
    """Cheap 'reverb': irregular decaying echo taps + gentle lowpass."""
    taps = [(0.0231, 0.62), (0.0317, 0.55), (0.0413, 0.48), (0.0531, 0.42),
            (0.0677, 0.34), (0.0831, 0.26), (0.1013, 0.19), (0.1231, 0.13)]
    y = np.zeros_like(x)
    for d_s, g in taps:
        d = int(d_s * SR)
        y[d:] += g * x[: len(x) - d]
    k = np.ones(10) / 10.0
    y[:, 0] = np.convolve(y[:, 0], k, mode="same")
    y[:, 1] = np.convolve(y[:, 1], k, mode="same")
    return y


# ---------------------------------------------------------------- arrangement

def build_track(cfg: dict) -> np.ndarray:
    bpm = cfg["bpm"]
    beat = 60.0 / bpm
    bar = 4 * beat
    prog = cfg["prog"]  # list of (root_midi, quality) per bar
    n_bars = len(prog)
    seed = cfg["seed"]
    rng = np.random.default_rng(seed)
    mrng = np.random.default_rng(seed * 7 + 1)  # melody decisions

    total_s = bar * n_bars + 2.8
    dry = Mix(int(total_s * SR))
    send = Mix(int(total_s * SR))

    style = cfg["style"]
    swing = cfg.get("swing", 0.10 if style in ("lofi", "pop") else 0.0)

    def swung(step16: int, base: float) -> float:
        """Delay every other 8th note slightly for groove."""
        return base + (swing * (beat / 2) if step16 % 4 == 2 else 0.0)

    major_key = cfg.get("major", False)
    scale = [0, 2, 4, 7, 9] if major_key else [0, 3, 5, 7, 10]
    mel_root = prog[0][0] + 24
    prev_deg = 2

    for bi, (root, qual) in enumerate(prog):
        t0 = bi * bar
        chord = [root + iv for iv in QUALITIES[qual]]
        sec = "intro" if bi < 4 else ("A" if bi < 16 else ("B" if bi < 22 else "A2"))

        # --- pad: chord voices, spread across the stereo field
        for j, m in enumerate(chord):
            pan = -0.5 + 1.0 * (j / max(len(chord) - 1, 1))
            f = midi_freq(m + 12)
            sig = v_pad(f, bar * 1.02, 0.32 if sec != "intro" else 0.26)
            dry.add(t0, sig, 0.55, pan * 0.7)
            send.add(t0, sig, 0.28, pan * 0.9)

        # --- bass
        if sec != "intro" or bi >= 2:
            root_f = midi_freq(root)
            if style == "ambient":
                dry.add(t0, v_bass(root_f, beat * 3.6, 0.60), 0.9)
            else:
                dry.add(t0, v_bass(root_f, beat * 1.1, 0.72), 0.95)
                dry.add(t0 + 2 * beat, v_bass(root_f, beat * 0.9, 0.58), 0.9)
                if style in ("synth", "pop"):
                    dry.add(t0 + 3.5 * beat, v_bass(midi_freq(root + 12), beat * 0.5, 0.36), 0.8)

        # --- drums
        drums_on = sec in ("A", "A2") or (sec == "B" and style != "ambient")
        light = sec == "B"
        if drums_on:
            kick_steps = [0, 8] if style == "ambient" else ([0, 8, 11] if style == "synth" else [0, 6, 8])
            for st in kick_steps:
                dry.add(swung(st, t0 + st * beat / 4), v_kick(0.85 if not light else 0.6), 0.95)
            if style != "ambient":
                for st in (4, 12):
                    dry.add(swung(st, t0 + st * beat / 4),
                            v_snare(0.62 if not light else 0.45, rng,
                                    bright=cfg.get("snare_bright", 1.0)), 0.9, pan=0.05)
            hat_every = 2 if style != "ambient" else 4
            for st in range(0, 16, hat_every):
                vel = 0.5 if st % 4 == 0 else 0.32
                if style == "lofi":
                    dry.add(swung(st, t0 + st * beat / 4),
                            v_hat(vel, rng, decay=70), 0.7, pan=0.25)
                elif style == "pop":
                    dry.add(swung(st, t0 + st * beat / 4), v_shaker(vel, rng), 0.8, pan=0.3)
                else:
                    dry.add(swung(st, t0 + st * beat / 4), v_hat(vel, rng), 0.65, pan=0.25)
        elif sec == "intro" and bi == 2 and style != "ambient":
            for st in range(0, 16, 4):
                dry.add(t0 + st * beat / 4, v_hat(0.3, rng), 0.6, pan=0.2)

        # --- melody (seeded random-walk over the pentatonic scale)
        mel_on = sec in ("A", "A2") or (sec == "B" and style in ("synth", "pop"))
        if mel_on:
            rhythm_choices = [(0.0, 1.5), (1.0, 1.0), (1.5, 0.5), (2.5, 1.2), (3.0, 1.0), (0.5, 0.9)]
            n_events = 2 if sec == "B" else 3
            for e in range(n_events):
                pos, dur_beats = rhythm_choices[int(mrng.integers(0, len(rhythm_choices)))]
                prev_deg = int(np.clip(prev_deg + mrng.integers(-2, 3), 0, len(scale) - 1))
                oct_up = int(mrng.integers(0, 2)) * 12
                f = midi_freq(mel_root + scale[prev_deg] + oct_up)
                dur = dur_beats * beat
                if cfg.get("piano_lead"):
                    sig = v_piano(f, min(dur * 1.6, 2.2), 0.52)
                else:
                    sig = v_pluck(f, min(dur * 1.4, 1.8), 0.52, bright=cfg.get("lead_bright", 2.4))
                tt = swung(0, t0 + pos * beat)
                dry.add(tt, sig, 0.85, pan=-0.12)
                send.add(tt, sig, 0.42, -0.12)

        # --- arpeggio layer (synth style)
        if style == "synth" and sec in ("A", "A2"):
            arp = [chord[i % len(chord)] + 12 for i in range(8)]
            for st, m in enumerate(arp):
                f = midi_freq(m + 12)
                sig = v_pluck(f, beat * 0.5, 0.30, bright=4.2)
                dry.add(swung(st * 2, t0 + st * 2 * beat / 4), sig, 0.6, pan=0.35 * (-1) ** st)
                send.add(t0 + st * 2 * beat / 4, sig, 0.25, 0.3)

    # --- mix bus
    wet = echo_space(send.buf) * 0.55
    mix = dry.buf + wet
    peak = np.max(np.abs(mix))
    if peak > 0:
        mix = mix / peak * 0.92
    mix = np.tanh(mix * 1.18) / math.tanh(1.18)  # soft limiter
    mix = mix / max(np.max(np.abs(mix)), 1e-9) * 0.89

    # fades
    fade_in = int(1.0 * SR)
    fade_out = int(2.6 * SR)
    mix[:fade_in] *= np.linspace(0.0, 1.0, fade_in)[:, None]
    mix[-fade_out:] *= np.linspace(1.0, 0.0, fade_out)[:, None]
    return mix


# ---------------------------------------------------------------- tracks

def four_bars(a, b, c, d, times=8):
    return [a, b, c, d] * times


TRACKS = [
    dict(slug="midnight-transit", bpm=82, seed=11, style="lofi", major=False,
         piano_lead=True, lead_bright=1.9, snare_bright=0.85,
         prog=four_bars((53, "m7"), (49, "maj7"), (56, "maj7"), (51, "7"))),
    dict(slug="paper-planets", bpm=68, seed=23, style="ambient", major=True,
         lead_bright=2.0, swing=0.0,
         prog=four_bars((48, "maj7"), (45, "m7"), (41, "maj7"), (43, "7"))),
    dict(slug="cassette-sunrise", bpm=92, seed=37, style="pop", major=True,
         snare_bright=1.15, lead_bright=2.8,
         prog=four_bars((55, "maj7"), (52, "m7"), (48, "maj7"), (50, "7"))),
    dict(slug="rain-on-glass", bpm=72, seed=53, style="lofi", major=False,
         piano_lead=True, lead_bright=1.7, snare_bright=0.8, swing=0.06,
         prog=four_bars((50, "m7"), (46, "maj7"), (41, "maj7"), (48, "7"))),
    dict(slug="analog-dreams", bpm=100, seed=71, style="synth", major=False,
         lead_bright=3.2, snare_bright=1.2,
         prog=four_bars((45, "min"), (41, "maj"), (48, "maj"), (43, "maj"))),
]


def main():
    os.makedirs(OUT_DIR, exist_ok=True)
    for cfg in TRACKS:
        audio = build_track(cfg)
        assert not np.isnan(audio).any()
        assert np.max(np.abs(audio)) > 0.05
        path = os.path.join(OUT_DIR, cfg["slug"] + ".mp3")
        sf.write(path, audio, SR, format="MP3")
        dur = audio.shape[0] / SR
        print(f"{cfg['slug']:18s} {dur:6.1f}s  peak={np.max(np.abs(audio)):.2f}  "
              f"rms={np.sqrt(np.mean(audio ** 2)):.3f}  -> {os.path.relpath(path)}")


if __name__ == "__main__":
    main()
