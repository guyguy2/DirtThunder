#!/usr/bin/env python3
"""
Dirt Thunder 16-bit SNES/Genesis Hybrid Rock Music & Synth SFX Generator.
Generates 4 seamless looping music tracks (-6.0 dB peak) and 16 punchy SFX clips (-0.7 dB peak)
as 16-bit mono PCM .wav at 22050 Hz.

Run via:
  uv run --no-project --with numpy python3 scripts/generate_audio.py
"""
import math
import os
import wave

import numpy as np

SR = 22050
REPO_DIR = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
MUSIC_DIR = os.path.join(REPO_DIR, "app", "src", "main", "assets", "music")
SFX_DIR = os.path.join(REPO_DIR, "app", "src", "main", "assets", "sfx")


def midi_to_hz(midi: float) -> float:
    return 440.0 * (2.0 ** ((midi - 69.0) / 12.0))


def write_wav(path: str, samples: np.ndarray, target_peak_db: float) -> None:
    os.makedirs(os.path.dirname(path), exist_ok=True)
    # Remove tiny DC offset
    samples = samples.astype(np.float64) - np.mean(samples)
    peak = float(np.max(np.abs(samples)))
    target_amp = 10.0 ** (target_peak_db / 20.0)
    if peak > 1e-9:
        samples = samples * (target_amp / peak)
    samples = np.clip(samples, -0.999, 0.999)
    pcm = (samples * 32767.0).astype(np.int16)
    with wave.open(path, "wb") as wf:
        wf.setnchannels(1)
        wf.setsampwidth(2)
        wf.setframerate(SR)
        wf.writeframes(pcm.tobytes())


def fm_bass_note(freq: float, dur: float, mod_index: float = 2.6, amp: float = 0.65) -> np.ndarray:
    """Genesis-style metallic FM slap bass."""
    n = int(SR * dur)
    t = np.arange(n) / SR
    mod_env = np.exp(-t * 14.0) * mod_index + 0.35
    mod = np.sin(2.0 * np.pi * (freq * 2.0) * t) * mod_env
    car = np.sin(2.0 * np.pi * freq * t + mod)
    sub = np.sin(2.0 * np.pi * freq * 0.5 * t) * 0.35
    env = np.minimum(1.0, t / 0.005) * np.exp(-t * 5.2)
    # Smooth end ramp to prevent clicks
    fade = min(int(0.01 * SR), n // 4)
    if fade > 0:
        env[-fade:] *= np.linspace(1.0, 0.0, fade)
    return (np.tanh((car + sub) * 1.4) * env * amp)


def overdrive_guitar_note(freq: float, dur: float, amp: float = 0.52) -> np.ndarray:
    """SNES-style distorted power-chord / lead rock guitar."""
    n = int(SR * dur)
    t = np.arange(n) / SR
    vibrato = 1.0 + 0.006 * np.sin(2.0 * np.pi * 6.0 * t) * np.minimum(1.0, t / 0.12)
    phase = 2.0 * np.pi * np.cumsum(freq * vibrato) / SR
    # Harmonic-rich saw + 5th harmonic crunch
    wave_sig = (
        0.55 * np.sin(phase)
        + 0.30 * np.sin(2.0 * phase)
        + 0.22 * np.sin(3.0 * phase)
        + 0.14 * np.sin(4.0 * phase)
        + 0.18 * np.sin(1.498 * phase)  # power fifth grit
    )
    driven = np.tanh(wave_sig * 2.9)
    env = np.minimum(1.0, t / 0.008) * (0.45 + 0.55 * np.exp(-t * 3.8))
    fade = min(int(0.014 * SR), n // 4)
    if fade > 0:
        env[-fade:] *= np.linspace(1.0, 0.0, fade)
    return driven * env * amp


def power_chord(root_midi: float, dur: float, amp: float = 0.38) -> np.ndarray:
    n = int(SR * dur)
    t = np.arange(n) / SR
    f1 = midi_to_hz(root_midi)
    f5 = midi_to_hz(root_midi + 7)
    f8 = midi_to_hz(root_midi + 12)
    sig = (
        np.sin(2.0 * np.pi * f1 * t)
        + 0.75 * np.sin(2.0 * np.pi * f5 * t)
        + 0.55 * np.sin(2.0 * np.pi * f8 * t)
        + 0.35 * np.sin(4.0 * np.pi * f1 * t)
    )
    driven = np.tanh(sig * 2.2)
    env = np.minimum(1.0, t / 0.006) * np.exp(-t * 4.5)
    fade = min(int(0.012 * SR), n // 4)
    if fade > 0:
        env[-fade:] *= np.linspace(1.0, 0.0, fade)
    return driven * env * amp


def epiano_chord(midis: list[float], dur: float, amp: float = 0.34) -> np.ndarray:
    n = int(SR * dur)
    t = np.arange(n) / SR
    sig = np.zeros(n)
    for m in midis:
        f = midi_to_hz(m)
        mod = np.sin(2.0 * np.pi * f * 3.0 * t) * np.exp(-t * 10.0) * 1.1
        sig += np.sin(2.0 * np.pi * f * t + mod)
    sig /= max(1, len(midis))
    env = np.minimum(1.0, t / 0.006) * np.exp(-t * 3.6)
    fade = min(int(0.012 * SR), n // 4)
    if fade > 0:
        env[-fade:] *= np.linspace(1.0, 0.0, fade)
    return sig * env * amp


def kick_drum(amp: float = 0.85) -> np.ndarray:
    dur = 0.16
    n = int(SR * dur)
    t = np.arange(n) / SR
    freq = 155.0 * np.exp(-t * 28.0) + 46.0
    phase = 2.0 * np.pi * np.cumsum(freq) / SR
    click = np.exp(-t * 140.0) * 0.45
    body = np.sin(phase) * np.exp(-t * 17.0)
    return np.tanh((body + click) * 1.3) * amp


def snare_drum(rng: np.random.Generator, amp: float = 0.62) -> np.ndarray:
    dur = 0.15
    n = int(SR * dur)
    t = np.arange(n) / SR
    noise = rng.uniform(-1.0, 1.0, n)
    # Crude band emphasis via 1st diff mix
    hp = np.diff(noise, prepend=0.0)
    tone = np.sin(2.0 * np.pi * 195.0 * t) * np.exp(-t * 26.0) * 0.45
    snap = (noise * 0.6 + hp * 0.4) * np.exp(-t * 19.0)
    return np.tanh((snap + tone) * 1.2) * amp


def hihat(rng: np.random.Generator, open_hat: bool = False, amp: float = 0.24) -> np.ndarray:
    dur = 0.11 if open_hat else 0.045
    n = int(SR * dur)
    t = np.arange(n) / SR
    noise = rng.uniform(-1.0, 1.0, n)
    hp = np.diff(np.diff(noise, prepend=0.0), prepend=0.0) * 0.5
    decay = 22.0 if open_hat else 68.0
    return hp * np.exp(-t * decay) * amp


def tom_hit(pitch_hz: float, amp: float = 0.55) -> np.ndarray:
    dur = 0.18
    n = int(SR * dur)
    t = np.arange(n) / SR
    freq = pitch_hz * (0.65 + 0.35 * np.exp(-t * 18.0))
    phase = 2.0 * np.pi * np.cumsum(freq) / SR
    return np.sin(phase) * np.exp(-t * 14.0) * amp


def add_at(buf: np.ndarray, start_idx: int, clip: np.ndarray) -> None:
    if start_idx >= len(buf):
        return
    end = min(len(buf), start_idx + len(clip))
    buf[start_idx:end] += clip[: end - start_idx]


def make_music_loop(
    bpm: float,
    bars: int,
    bass_pattern: list[int | None],
    lead_pattern: list[tuple[int, int, int]],  # (step16, midi, len_steps)
    chord_bars: list[int],
    funky_shop: bool = False,
    seed: int = 42,
) -> np.ndarray:
    rng = np.random.default_rng(seed)
    steps_per_bar = 16
    total_steps = bars * steps_per_bar
    step_sec = 60.0 / bpm / 4.0
    total_samples = int(round(total_steps * step_sec * SR))
    buf = np.zeros(total_samples, dtype=np.float64)

    kick = kick_drum(0.80)
    snare = snare_drum(rng, 0.56)
    hat_c = hihat(rng, False, 0.22)
    hat_o = hihat(rng, True, 0.25)

    for step in range(total_steps):
        idx = int(round(step * step_sec * SR))
        s_bar = step % 16
        bar_idx = step // 16

        # Drums
        if funky_shop:
            if s_bar in (0, 6, 10):
                add_at(buf, idx, kick * 0.9)
            if s_bar in (4, 12):
                add_at(buf, idx, snare * 0.85)
            if s_bar % 2 == 0:
                add_at(buf, idx, hat_o if s_bar == 14 else hat_c)
        else:
            if s_bar in (0, 8, 10) or (bar_idx % 2 == 1 and s_bar == 14):
                add_at(buf, idx, kick)
            if s_bar in (4, 12):
                add_at(buf, idx, snare)
            if s_bar % 2 == 0:
                add_at(buf, idx, hat_o if s_bar == 14 else hat_c)
            # Tom fill at end of every 4th bar
            if bar_idx % 4 == 3 and s_bar in (12, 13, 14, 15):
                tom_pitches = {12: 210.0, 13: 180.0, 14: 150.0, 15: 120.0}
                add_at(buf, idx, tom_hit(tom_pitches[s_bar], 0.52))

        # Bass
        b_midi = bass_pattern[step % len(bass_pattern)]
        if b_midi is not None:
            add_at(buf, idx, fm_bass_note(midi_to_hz(b_midi), step_sec * 1.65, mod_index=2.8 if not funky_shop else 3.4, amp=0.58))

        # Rhythm Chords
        root = chord_bars[bar_idx % len(chord_bars)]
        if funky_shop:
            if s_bar in (0, 6, 10, 14):
                add_at(buf, idx, epiano_chord([root + 12, root + 15, root + 19, root + 22], step_sec * 2.2, amp=0.38))
        else:
            if s_bar in (0, 3, 6, 8, 11, 14):
                add_at(buf, idx, power_chord(root + 12, step_sec * 2.1, amp=0.32))

    # Lead melody
    for step, midi, length_steps in lead_pattern:
        if 0 <= step < total_steps:
            idx = int(round(step * step_sec * SR))
            dur = step_sec * length_steps * 0.95
            if funky_shop:
                add_at(buf, idx, epiano_chord([midi, midi + 12], dur, amp=0.34))
            else:
                add_at(buf, idx, overdrive_guitar_note(midi_to_hz(midi), dur, amp=0.48))

    # Gentle loop-boundary crossfade (12 ms) so wrap-around is 100% click-free
    fade = int(0.012 * SR)
    ramp = np.linspace(0.0, 1.0, fade)
    buf[:fade] *= ramp
    buf[-fade:] *= ramp[::-1]
    return buf


def generate_music() -> None:
    # 1. theme_title.wav (136 BPM, 8 bars = ~14.1s stadium rock intro anthem in E minor)
    title_bass = [
        40, None, 40, 43, 45, None, 47, 45, 40, None, 40, 43, 47, None, 45, 43,
        36, None, 36, 40, 43, None, 45, 43, 38, None, 38, 42, 45, None, 47, 45,
    ]
    title_chords = [40, 40, 36, 38, 40, 40, 36, 38]
    title_lead = [
        (0, 64, 3), (3, 67, 3), (6, 69, 2), (8, 71, 4), (12, 69, 2), (14, 67, 2),
        (16, 64, 3), (19, 67, 3), (22, 71, 2), (24, 74, 4), (28, 71, 4),
        (32, 72, 3), (35, 71, 3), (38, 67, 2), (40, 69, 4), (44, 67, 2), (46, 64, 2),
        (48, 66, 3), (51, 69, 3), (54, 71, 2), (56, 74, 6), (62, 71, 2),
        (64, 76, 3), (67, 74, 3), (70, 71, 2), (72, 69, 3), (75, 67, 3), (78, 64, 2),
        (80, 67, 3), (83, 69, 3), (86, 71, 2), (88, 76, 6), (94, 74, 2),
        (96, 72, 4), (100, 71, 2), (102, 69, 2), (104, 67, 4), (108, 64, 4),
        (112, 69, 4), (116, 71, 4), (120, 74, 4), (124, 71, 4),
    ]
    write_wav(
        os.path.join(MUSIC_DIR, "theme_title.wav"),
        make_music_loop(136.0, 8, title_bass, title_lead, title_chords, seed=101),
        target_peak_db=-6.0,
    )

    # 2. theme_race_a.wav (148 BPM, 12 bars = ~19.5s high-energy off-road rock in D minor)
    race_a_bass = [
        38, 38, 50, 38, 41, 38, 45, 38, 38, 38, 50, 38, 43, 45, 48, 45,
        34, 34, 46, 34, 38, 34, 41, 34, 36, 36, 48, 36, 40, 43, 45, 43,
    ]
    race_a_chords = [38, 38, 34, 36, 38, 38, 41, 43, 34, 36, 38, 45]
    race_a_lead = [
        (0, 62, 2), (2, 65, 2), (4, 69, 2), (6, 72, 2), (8, 74, 4), (12, 72, 2), (14, 69, 2),
        (16, 65, 2), (18, 69, 2), (20, 72, 2), (22, 69, 2), (24, 67, 4), (28, 65, 4),
        (32, 70, 3), (35, 69, 3), (38, 65, 2), (40, 67, 4), (44, 69, 4),
        (48, 72, 3), (51, 70, 3), (54, 67, 2), (56, 69, 6), (62, 65, 2),
        (64, 74, 2), (66, 74, 2), (68, 77, 2), (70, 74, 2), (72, 72, 2), (74, 69, 2), (76, 72, 4),
        (80, 74, 2), (82, 72, 2), (84, 69, 2), (86, 65, 2), (88, 69, 6), (94, 67, 2),
        (96, 65, 3), (99, 69, 3), (102, 72, 2), (104, 77, 4), (108, 76, 4),
        (112, 74, 3), (115, 72, 3), (118, 70, 2), (120, 69, 6), (126, 67, 2),
        (128, 70, 2), (130, 74, 2), (132, 77, 4), (136, 76, 2), (138, 74, 2), (140, 72, 4),
        (144, 72, 2), (146, 76, 2), (148, 79, 4), (152, 77, 2), (154, 76, 2), (156, 74, 4),
        (160, 74, 4), (164, 72, 2), (166, 69, 2), (168, 65, 4), (172, 69, 4),
        (176, 69, 3), (179, 73, 3), (182, 76, 2), (184, 74, 6), (190, 69, 2),
    ]
    write_wav(
        os.path.join(MUSIC_DIR, "theme_race_a.wav"),
        make_music_loop(148.0, 12, race_a_bass, race_a_lead, race_a_chords, seed=202),
        target_peak_db=-6.0,
    )

    # 3. theme_race_b.wav (158 BPM, 12 bars = ~18.2s grittier late-circuit anthem in A minor)
    race_b_bass = [
        33, 33, 45, 33, 36, 33, 38, 40, 33, 33, 45, 33, 43, 40, 38, 36,
        36, 36, 48, 36, 38, 36, 40, 43, 38, 38, 50, 38, 43, 40, 38, 35,
    ]
    race_b_chords = [33, 33, 36, 38, 33, 33, 41, 40, 36, 38, 40, 40]
    race_b_lead = [
        (0, 69, 2), (2, 72, 2), (4, 74, 2), (6, 76, 2), (8, 79, 3), (11, 76, 3), (14, 74, 2),
        (16, 72, 2), (18, 74, 2), (20, 76, 4), (24, 72, 2), (26, 69, 2), (28, 67, 4),
        (32, 72, 2), (34, 76, 2), (36, 79, 4), (40, 76, 2), (42, 74, 2), (44, 72, 4),
        (48, 74, 2), (50, 76, 2), (52, 79, 2), (54, 81, 2), (56, 79, 4), (60, 76, 4),
        (64, 81, 3), (67, 79, 3), (70, 76, 2), (72, 74, 2), (74, 72, 2), (76, 74, 4),
        (80, 76, 2), (82, 74, 2), (84, 72, 2), (86, 69, 2), (88, 72, 6), (94, 74, 2),
        (96, 77, 4), (100, 76, 2), (102, 74, 2), (104, 72, 4), (108, 69, 4),
        (112, 76, 4), (116, 74, 2), (118, 72, 2), (120, 71, 4), (124, 68, 4),
        (128, 72, 2), (130, 74, 2), (132, 76, 4), (136, 79, 4), (140, 76, 4),
        (144, 74, 2), (146, 76, 2), (148, 79, 4), (152, 81, 4), (156, 79, 4),
        (160, 76, 3), (163, 79, 3), (166, 81, 2), (168, 83, 4), (172, 81, 4),
        (176, 79, 2), (178, 76, 2), (180, 74, 2), (182, 72, 2), (184, 71, 4), (188, 76, 4),
    ]
    write_wav(
        os.path.join(MUSIC_DIR, "theme_race_b.wav"),
        make_music_loop(158.0, 12, race_b_bass, race_b_lead, race_b_chords, seed=303),
        target_peak_db=-6.0,
    )

    # 4. theme_shop.wav (116 BPM, 8 bars = ~16.5s funky Speed Shop garage groove in G minor)
    shop_bass = [
        43, None, 43, None, None, 46, 48, None, 43, None, 50, 48, 46, None, 41, 42,
        48, None, 48, None, None, 51, 53, None, 50, None, 48, 46, 43, None, 41, None,
    ]
    shop_chords = [43, 43, 48, 50, 43, 46, 48, 50]
    shop_lead = [
        (2, 67, 2), (6, 70, 2), (10, 74, 3), (14, 72, 2),
        (18, 70, 2), (22, 67, 2), (26, 65, 4),
        (34, 72, 2), (38, 75, 2), (42, 74, 3), (46, 72, 2),
        (50, 74, 4), (56, 72, 2), (58, 70, 2), (60, 67, 4),
        (66, 67, 2), (70, 70, 2), (74, 74, 2), (76, 77, 4),
        (82, 75, 2), (86, 74, 2), (90, 70, 4),
        (98, 72, 2), (102, 75, 2), (106, 77, 3), (110, 75, 2),
        (114, 74, 4), (120, 70, 2), (122, 69, 2), (124, 67, 4),
    ]
    write_wav(
        os.path.join(MUSIC_DIR, "theme_shop.wav"),
        make_music_loop(116.0, 8, shop_bass, shop_lead, shop_chords, funky_shop=True, seed=404),
        target_peak_db=-6.0,
    )


def generate_sfx() -> None:
    rng = np.random.default_rng(777)

    # 1. engine_loop.wav: seamless integer-cycle V8 off-road rumble (~0.75s)
    f0 = 52.0
    cycles = 39
    n = int(round(cycles * SR / f0))
    t = np.arange(n) / SR
    # Exact integer harmonics -> 100% seamless zero-click loop!
    base_f = cycles / (n / SR)
    eng = (
        0.55 * np.sin(2 * np.pi * base_f * t)
        + 0.45 * np.sin(2 * np.pi * base_f * 2 * t + 0.4)
        + 0.35 * np.sin(2 * np.pi * base_f * 3 * t + 1.1)
        + 0.25 * np.sin(2 * np.pi * base_f * 4 * t + 0.2)
        + 0.18 * np.sin(2 * np.pi * base_f * 6 * t)
        + 0.12 * np.sin(2 * np.pi * base_f * 8 * t)
    )
    lope = 0.82 + 0.18 * np.sin(2 * np.pi * (base_f * 0.5) * t)
    eng = np.tanh(eng * 2.2) * lope
    write_wav(os.path.join(SFX_DIR, "engine_loop.wav"), eng, target_peak_db=-0.7)

    # 2. nitro_boost.wav: pressurized hiss + rising jet-turbo roar
    dur = 0.65
    n = int(SR * dur)
    t = np.arange(n) / SR
    noise = rng.uniform(-1.0, 1.0, n)
    freq = 180.0 + 780.0 * (1.0 - np.exp(-t * 5.0))
    phase = 2 * np.pi * np.cumsum(freq) / SR
    turbo = np.tanh(np.sin(phase) * 2.2 + 0.5 * np.sin(phase * 1.5))
    hiss = np.diff(noise, prepend=0.0) * 0.7
    env = np.minimum(1.0, t / 0.02) * np.exp(-t * 2.8)
    write_wav(os.path.join(SFX_DIR, "nitro_boost.wav"), (turbo * 0.65 + hiss * 0.55) * env, -0.7)

    # 3. jump_launch.wav: crisp upward whoosh + spring pop
    dur = 0.28
    n = int(SR * dur)
    t = np.arange(n) / SR
    freq = 170.0 + 540.0 * (t / dur) ** 1.4
    phase = 2 * np.pi * np.cumsum(freq) / SR
    sig = (np.sin(phase) + 0.4 * np.sin(2 * phase)) * np.minimum(1.0, t / 0.01) * np.exp(-t * 7.5)
    write_wav(os.path.join(SFX_DIR, "jump_launch.wav"), sig, -0.7)

    # 4. land_soft.wav: tight damped suspension thump
    dur = 0.16
    n = int(SR * dur)
    t = np.arange(n) / SR
    freq = 120.0 * np.exp(-t * 22.0) + 48.0
    phase = 2 * np.pi * np.cumsum(freq) / SR
    sig = np.sin(phase) * np.exp(-t * 22.0) + rng.uniform(-0.25, 0.25, n) * np.exp(-t * 45.0)
    write_wav(os.path.join(SFX_DIR, "land_soft.wav"), sig, -0.7)

    # 5. land_hard.wav: heavy chassis thud + metallic rattle
    dur = 0.30
    n = int(SR * dur)
    t = np.arange(n) / SR
    freq = 145.0 * np.exp(-t * 16.0) + 38.0
    phase = 2 * np.pi * np.cumsum(freq) / SR
    thud = np.tanh(np.sin(phase) * 2.4) * np.exp(-t * 11.0)
    rattle = (np.sin(2 * np.pi * 620 * t) * np.sin(2 * np.pi * 42 * t) + rng.uniform(-0.6, 0.6, n)) * np.exp(-t * 16.0) * 0.45
    write_wav(os.path.join(SFX_DIR, "land_hard.wav"), thud + rattle, -0.7)

    # 6. mud_splat.wav: low-pass squelch
    dur = 0.22
    n = int(SR * dur)
    t = np.arange(n) / SR
    noise = rng.uniform(-1.0, 1.0, n)
    # Moving average low-pass for wet mud texture
    kernel = np.ones(11) / 11.0
    lp = np.convolve(noise, kernel, mode="same")
    squelch = np.sin(2 * np.pi * (160.0 - 90.0 * (t / dur)) * t) * 0.55
    sig = (lp * 1.4 + squelch) * np.minimum(1.0, t / 0.01) * np.exp(-t * 13.0)
    write_wav(os.path.join(SFX_DIR, "mud_splat.wav"), sig, -0.7)

    # 7. water_splash.wav: crisp splash spray burst
    dur = 0.26
    n = int(SR * dur)
    t = np.arange(n) / SR
    noise = rng.uniform(-1.0, 1.0, n)
    bp = np.diff(np.convolve(noise, np.ones(4) / 4.0, mode="same"), prepend=0.0)
    shimmer = np.sin(2 * np.pi * (680.0 + 320.0 * np.sin(2 * np.pi * 18 * t)) * t) * 0.18
    sig = (bp * 1.8 + shimmer) * np.minimum(1.0, t / 0.008) * np.exp(-t * 10.5)
    write_wav(os.path.join(SFX_DIR, "water_splash.wav"), sig, -0.7)

    # 8. truck_bump.wav: crunchy 16-bit metallic fender clank
    dur = 0.19
    n = int(SR * dur)
    t = np.arange(n) / SR
    clank = (
        np.sin(2 * np.pi * 240 * t)
        + 0.7 * np.sin(2 * np.pi * 395 * t)
        + 0.5 * np.sin(2 * np.pi * 610 * t)
        + rng.uniform(-0.8, 0.8, n)
    )
    sig = np.tanh(clank * 2.0) * np.exp(-t * 21.0)
    write_wav(os.path.join(SFX_DIR, "truck_bump.wav"), sig, -0.7)

    # 9. tire_bounce.wav: rubbery low-mid thump
    dur = 0.15
    n = int(SR * dur)
    t = np.arange(n) / SR
    freq = 95.0 + 75.0 * np.sin(2 * np.pi * 9.0 * t) * np.exp(-t * 14.0)
    phase = 2 * np.pi * np.cumsum(freq) / SR
    sig = np.tanh(np.sin(phase) * 1.6) * np.exp(-t * 17.0)
    write_wav(os.path.join(SFX_DIR, "tire_bounce.wav"), sig, -0.7)

    # 10. pickup_cash.wav: bright dual-tone 16-bit coin chime
    dur = 0.34
    n = int(SR * dur)
    t = np.arange(n) / SR
    sig = np.zeros(n)
    half = int(0.085 * SR)
    t1 = np.arange(half) / SR
    t2 = np.arange(n - half) / SR
    sig[:half] = (np.sin(2 * np.pi * 988 * t1) + 0.35 * np.sin(2 * np.pi * 1976 * t1)) * np.exp(-t1 * 12.0)
    sig[half:] = (np.sin(2 * np.pi * 1318 * t2) + 0.35 * np.sin(2 * np.pi * 2636 * t2)) * np.exp(-t2 * 9.5)
    write_wav(os.path.join(SFX_DIR, "pickup_cash.wav"), sig, -0.7)

    # 11. pickup_nitro.wav: rising arpeggiated FM power-up sting
    dur = 0.36
    n = int(SR * dur)
    sig = np.zeros(n)
    notes = [523.25, 659.25, 783.99, 1046.5]
    seg = n // len(notes)
    for i, f in enumerate(notes):
        s = i * seg
        e = min(n, s + seg)
        ti = np.arange(e - s) / SR
        mod = np.sin(2 * np.pi * f * 2 * ti) * 1.8
        sig[s:e] = np.sin(2 * np.pi * f * ti + mod) * np.exp(-ti * 8.0)
    write_wav(os.path.join(SFX_DIR, "pickup_nitro.wav"), sig, -0.7)

    # 12. countdown_beep.wav: crisp arcade start-light tone
    dur = 0.22
    n = int(SR * dur)
    t = np.arange(n) / SR
    sig = (np.sin(2 * np.pi * 587.33 * t) + 0.3 * np.sin(2 * np.pi * 1174.66 * t)) * np.minimum(1.0, t / 0.005) * np.exp(-t * 10.0)
    write_wav(os.path.join(SFX_DIR, "countdown_beep.wav"), sig, -0.7)

    # 13. race_go_horn.wav: punchy stadium airhorn chord blast
    dur = 0.55
    n = int(SR * dur)
    t = np.arange(n) / SR
    horn = (
        np.sin(2 * np.pi * 440.0 * t)
        + 0.8 * np.sin(2 * np.pi * 554.37 * t)
        + 0.75 * np.sin(2 * np.pi * 659.25 * t)
        + 0.65 * np.sin(2 * np.pi * 880.0 * t)
    )
    env = np.minimum(1.0, t / 0.015) * (0.85 * np.exp(-t * 3.2) + 0.15)
    fade = int(0.05 * SR)
    env[-fade:] *= np.linspace(1.0, 0.0, fade)
    write_wav(os.path.join(SFX_DIR, "race_go_horn.wav"), np.tanh(horn * 1.9) * env, -0.7)

    # 14. lap_fanfare.wav: quick rising lap ding
    dur = 0.38
    n = int(SR * dur)
    sig = np.zeros(n)
    for i, f in enumerate([659.25, 880.0, 1174.66]):
        s = int(i * 0.09 * SR)
        e = min(n, s + int(0.20 * SR))
        ti = np.arange(e - s) / SR
        sig[s:e] += (np.sin(2 * np.pi * f * ti) + 0.35 * np.sin(2 * np.pi * f * 2 * ti)) * np.exp(-ti * 10.0)
    write_wav(os.path.join(SFX_DIR, "lap_fanfare.wav"), sig, -0.7)

    # 15. finish_victory.wav: checkered-flag brass chord + crowd roar burst
    dur = 1.15
    n = int(SR * dur)
    t = np.arange(n) / SR
    sig = np.zeros(n)
    # 4-note brass fanfare: C5-E5-G5-C6
    fanfare = [(0.0, 523.25, 0.14), (0.14, 659.25, 0.14), (0.28, 783.99, 0.16), (0.44, 1046.5, 0.65)]
    for st, f, d in fanfare:
        s = int(st * SR)
        e = min(n, s + int(d * SR))
        ti = np.arange(e - s) / SR
        brass = np.tanh((np.sin(2 * np.pi * f * ti) + 0.6 * np.sin(4 * np.pi * f * ti) + 0.4 * np.sin(6 * np.pi * f * ti)) * 1.5)
        sig[s:e] += brass * np.minimum(1.0, ti / 0.01) * np.exp(-ti * 2.5) * 0.7
    # Filtered stadium cheer bed
    crowd = np.convolve(rng.uniform(-1.0, 1.0, n), np.ones(6) / 6.0, mode="same")
    sig += crowd * np.minimum(1.0, t / 0.15) * np.exp(-t * 1.4) * 0.32
    write_wav(os.path.join(SFX_DIR, "finish_victory.wav"), sig, -0.7)

    # 16. shop_wrench.wav: pneumatic impact-wrench purchase zzz-clank!
    dur = 0.32
    n = int(SR * dur)
    t = np.arange(n) / SR
    burst = ((np.sin(2 * np.pi * 24.0 * t) > 0).astype(np.float64) * 0.7 + 0.3)
    whine = np.sin(2 * np.pi * (820.0 + 360.0 * t / dur) * t)
    rattle = rng.uniform(-0.8, 0.8, n)
    sig = np.tanh((whine * 0.65 + rattle * 0.55) * burst * 1.8) * np.minimum(1.0, t / 0.01) * np.exp(-t * 6.5)
    write_wav(os.path.join(SFX_DIR, "shop_wrench.wav"), sig, -0.7)


def main() -> None:
    os.makedirs(MUSIC_DIR, exist_ok=True)
    os.makedirs(SFX_DIR, exist_ok=True)
    generate_music()
    generate_sfx()
    print("Generated 4 music loops and 16 SFX clips.")


if __name__ == "__main__":
    main()
