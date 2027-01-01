#!/usr/bin/env python3
"""Synthesize the short sound clips the demos play, as mono 16-bit WAV files.

Usage: scripts/synth-sounds.py

Every clip is built from noise, damped sines and simple filters, with a fixed
seed, so running the script again gives the same files. Nothing is recorded or
sampled, which keeps the clips free of any licence. The output goes to
composeApp/src/commonMain/composeResources/files/sounds/.
"""
import math
import pathlib
import random
import struct
import wave

ROOT = pathlib.Path(__file__).resolve().parent.parent
OUT = ROOT / "composeApp/src/commonMain/composeResources/files/sounds"


def seconds(duration, rate):
    return int(duration * rate)


def noise(n, rng):
    return [rng.uniform(-1.0, 1.0) for _ in range(n)]


def lowpass(signal, cutoff, rate):
    """One-pole low-pass."""
    a = math.exp(-2.0 * math.pi * cutoff / rate)
    out, y = [], 0.0
    for x in signal:
        y = (1 - a) * x + a * y
        out.append(y)
    return out


def highpass(signal, cutoff, rate):
    low = lowpass(signal, cutoff, rate)
    return [x - l for x, l in zip(signal, low)]


def bandpass(signal, centre, q, rate):
    """RBJ biquad band-pass, constant peak gain."""
    w = 2 * math.pi * centre / rate
    alpha = math.sin(w) / (2 * q)
    b0, b2 = alpha, -alpha
    a0, a1, a2 = 1 + alpha, -2 * math.cos(w), 1 - alpha
    out, x1, x2, y1, y2 = [], 0.0, 0.0, 0.0, 0.0
    for x in signal:
        y = (b0 * x + b2 * x2 - a1 * y1 - a2 * y2) / a0
        x2, x1, y2, y1 = x1, x, y1, y
        out.append(y)
    return out


def env_exp(n, rate, decay, attack=0.0015):
    """A fast attack and an exponential decay (decay = time to fall by e)."""
    a = max(1, seconds(attack, rate))
    return [(i / a) if i < a else math.exp(-(i - a) / (decay * rate)) for i in range(n)]


def damped_sine(n, rate, freq, decay, phase=0.0):
    return [math.sin(2 * math.pi * freq * i / rate + phase) * math.exp(-i / (decay * rate)) for i in range(n)]


def mix(*tracks):
    n = max(len(t) for t in tracks)
    return [sum(t[i] if i < len(t) else 0.0 for t in tracks) for i in range(n)]


def scale(signal, gain):
    return [x * gain for x in signal]


def mul(a, b):
    return [x * y for x, y in zip(a, b)]


def place(track, signal, start):
    for i, x in enumerate(signal):
        if 0 <= start + i < len(track):
            track[start + i] += x


def fade(signal, rate, fade_in=0.004, fade_out=0.01):
    n, out = len(signal), list(signal)
    fi, fo = max(1, seconds(fade_in, rate)), max(1, seconds(fade_out, rate))
    for i in range(min(fi, n)):
        out[i] *= i / fi
    for i in range(min(fo, n)):
        out[n - 1 - i] *= i / fo
    return out


def normalise(signal, peak=0.89):
    m = max(1e-9, max(abs(x) for x in signal))
    return [x * peak / m for x in signal]


def write(name, signal, rate):
    OUT.mkdir(parents=True, exist_ok=True)
    path = OUT / f"{name}.wav"
    with wave.open(str(path), "wb") as w:
        w.setnchannels(1)
        w.setsampwidth(2)
        w.setframerate(rate)
        w.writeframes(b"".join(struct.pack("<h", int(max(-1.0, min(1.0, x)) * 32767)) for x in signal))
    print(f"{path.relative_to(ROOT)}  {path.stat().st_size // 1024} KB")


# ---------- Soft toolkit (shared by the demos' clips; keep this block identical in every branch) ----------
# Real objects heard close by have no instant clicks, little energy up high and a small room around
# them. These helpers give a clip those three things and a quieter peak than normalise's.

SOFT_PEAK = 0.56


def soft_env(n, rate, attack, decay):
    """A raised-cosine rise over attack seconds, then an exponential fall (decay = time to fall by e)."""
    a = max(1, seconds(attack, rate))
    return [0.5 - 0.5 * math.cos(math.pi * i / a) if i < a else math.exp(-(i - a) / (decay * rate)) for i in range(n)]


def soft_attack(signal, rate, attack=0.004):
    """Eases the first attack seconds in on a raised cosine, so the clip never starts with a click."""
    a, out = max(1, seconds(attack, rate)), list(signal)
    for i in range(min(a, len(out))):
        out[i] *= 0.5 - 0.5 * math.cos(math.pi * i / a)
    return out


def soft_tilt(signal, rate, cutoff=3200):
    """A gentle high cut: two one-pole low-passes, so the highs fall away smoothly, as through a hand."""
    return lowpass(lowpass(signal, cutoff, rate), cutoff, rate)


def soft_mode(rng, n, rate, freq, q, decay, attack=0.002):
    """A resonance excited by a short noise burst: a wood or ceramic mode that rings a little, never a pure sine."""
    return mul(bandpass(noise(n, rng), freq, q, rate), soft_env(n, rate, attack, decay))


def soft_room(signal, rate, wet=0.12, length=0.09, decay=0.028, seed=7):
    """A tiny room: sparse velvet-noise reflections over length seconds, darkened, mixed in at wet."""
    taps, room = [], random.Random(seed)
    step = length / 48
    for k in range(48):
        t = k * step + room.uniform(0, step)
        taps.append((seconds(0.004 + t, rate), room.choice((-1.0, 1.0)) * math.exp(-t / decay)))
    norm = math.sqrt(sum(g * g for _, g in taps))
    tail = [0.0] * (len(signal) + seconds(length + 0.006, rate))
    for d, g in taps:
        g /= norm
        for i, x in enumerate(signal):
            tail[d + i] += x * g
    tail = lowpass(lowpass(tail, 2400, rate), 2400, rate)
    return [(signal[i] if i < len(signal) else 0.0) + wet * tail[i] for i in range(len(tail))]


def soft_finish(signal, rate, peak=SOFT_PEAK, attack=0.004, release=0.03):
    """The last step for every soft clip: a level of [peak], a raised-cosine start and a faded tail."""
    return fade(soft_attack(normalise(signal, peak), rate, attack), rate, 0.0, release)


# ---------- End of the soft toolkit ----------


# ---------- Typewriter ----------

def strike(rng, rate, body_freq, ring_freq):
    """A type bar hitting the platen: a sharp click, a wooden thunk and a faint metal ring."""
    n = seconds(0.11, rate)
    click = mul(highpass(noise(n, rng), 2500, rate), env_exp(n, rate, 0.004, 0.0004))
    thunk = mul(lowpass(noise(n, rng), 900, rate), env_exp(n, rate, 0.018))
    body = damped_sine(n, rate, body_freq, 0.022)
    ring = mix(damped_sine(n, rate, ring_freq, 0.03), scale(damped_sine(n, rate, ring_freq * 1.47, 0.02), 0.6))
    return fade(normalise(mix(scale(click, 1.0), scale(thunk, 1.6), scale(body, 0.5), scale(ring, 0.07))), rate, 0.0003, 0.02)


def bell(rate):
    """The margin bell: inharmonic partials of a small struck dome."""
    n = seconds(1.3, rate)
    partials = [(1.0, 1.0, 0.9), (2.76, 0.45, 0.5), (5.40, 0.25, 0.28), (8.93, 0.12, 0.16)]
    f0 = 2150
    tone = mix(*[scale(damped_sine(n, rate, f0 * r, d), a) for r, a, d in partials])
    tick = mul(highpass(noise(n, random.Random(7)), 3000, rate), env_exp(n, rate, 0.002, 0.0003))
    return fade(normalise(mix(tone, scale(tick, 0.4))), rate, 0.0003, 0.05)


def carriage_return(rng, rate):
    """The lever pushed: an accelerating zip of escapement clicks, then a bang on the stop."""
    n = seconds(0.55, rate)
    track = [0.0] * n
    t, gap = 0.0, 0.034
    while t < 0.40:
        c = seconds(0.012, rate)
        click = mul(bandpass(noise(c, rng), 3200, 2.5, rate), env_exp(c, rate, 0.003, 0.0003))
        place(track, scale(click, 0.55), seconds(t, rate))
        t += gap
        gap = max(0.011, gap * 0.9)
    m = seconds(0.14, rate)
    bang = mix(scale(mul(lowpass(noise(m, rng), 1200, rate), env_exp(m, rate, 0.03)), 1.8), scale(damped_sine(m, rate, 120, 0.05), 0.8))
    place(track, bang, seconds(0.41, rate))
    slide = mul(bandpass(noise(n, rng), 900, 0.8, rate), [0.12 * math.sin(math.pi * min(1, i / seconds(0.41, rate))) for i in range(n)])
    return fade(normalise(mix(track, slide)), rate, 0.002, 0.03)


def ratchet_tick(rng, rate):
    n = seconds(0.03, rate)
    click = mul(bandpass(noise(n, rng), 2600, 3.0, rate), env_exp(n, rate, 0.004, 0.0003))
    return fade(normalise(click, 0.7), rate, 0.0002, 0.006)


def sheet_release(rng, rate):
    """The sheet pulled free: a paper swish that rises and a soft flap at the end."""
    n = seconds(0.42, rate)
    swell = [math.sin(math.pi * min(1.0, i / n)) ** 1.6 for i in range(n)]
    swish = mul(bandpass(noise(n, rng), 2400, 0.7, rate), swell)
    m = seconds(0.06, rate)
    flap = mul(lowpass(noise(m, rng), 700, rate), env_exp(m, rate, 0.012))
    track = list(swish)
    place(track, scale(flap, 1.4), seconds(0.33, rate))
    return fade(normalise(track, 0.8), rate, 0.01, 0.04)


def tape(rng, rate):
    """Correction tape lifting a letter: a short dry scratch."""
    n = seconds(0.14, rate)
    grain = [x * (0.5 + 0.5 * rng.random()) for x in bandpass(noise(n, rng), 4200, 1.2, rate)]
    shape = [math.sin(math.pi * i / n) for i in range(n)]
    return fade(normalise(mul(grain, shape), 0.6), rate, 0.004, 0.02)


# ---------- Smoke ----------

def burn_loop(rng, rate):
    """A seamless loop of soft hiss and sparse crackles; its two halves are cross-faded so it repeats cleanly."""
    n = seconds(1.6, rate)
    total = n + seconds(0.3, rate)
    hiss = lowpass(highpass(noise(total, rng), 500, rate), 5000, rate)
    hiss = [x * (0.75 + 0.25 * math.sin(2 * math.pi * 0.9 * i / rate)) for i, x in enumerate(hiss)]
    crackle = [0.0] * total
    for _ in range(46):
        start = rng.randrange(total - 400)
        c = seconds(rng.uniform(0.002, 0.007), rate)
        pop = mul(highpass(noise(c, rng), 1800, rate), env_exp(c, rate, 0.0015, 0.0002))
        place(crackle, scale(pop, rng.uniform(0.3, 1.0)), start)
    raw = mix(scale(hiss, 0.5), scale(crackle, 0.9))
    x = seconds(0.3, rate)
    loop = raw[:n]
    for i in range(x):
        w = i / x
        loop[i] = raw[n + i] * (1 - w) + loop[i] * w
    return normalise(loop, 0.7)


def mist_whoosh(rng, rate):
    """Archive: a soft, airy swell that drifts up in pitch."""
    n = seconds(0.75, rate)
    base = noise(n, rng)
    out, chunk = [], seconds(0.025, rate)
    for s in range(0, n, chunk):
        f = 500 + 1300 * (s / n)
        out.extend(bandpass(base[s:s + chunk], f, 0.9, rate))
    shape = [math.sin(math.pi * min(1.0, i / n)) ** 1.3 for i in range(n)]
    return fade(normalise(mul(out, shape), 0.6), rate, 0.02, 0.05)


def inhale(rng, rate):
    """Undo: a breath drawn in, the smoke gathering back, rising to a soft stop."""
    n = seconds(0.6, rate)
    base = noise(n, rng)
    out, chunk = [], seconds(0.02, rate)
    for s in range(0, n, chunk):
        f = 400 + 2200 * (s / n) ** 1.5
        out.extend(bandpass(base[s:s + chunk], f, 1.1, rate))
    shape = [(i / n) ** 1.8 * (1 - max(0.0, (i / n - 0.92) / 0.08)) for i in range(n)]
    return fade(normalise(mul(out, shape), 0.6), rate, 0.01, 0.02)


def globe_swish(rng, rate):
    """The snow globe shaken: water sloshing behind glass, a low swell with a glassy edge."""
    n = seconds(0.55, rate)
    base = noise(n, rng)
    out, chunk = [], seconds(0.02, rate)
    for s in range(0, n, chunk):
        f = 380 + 520 * math.sin(math.pi * s / n)
        out.extend(bandpass(base[s:s + chunk], f, 1.4, rate))
    shape = [math.sin(math.pi * min(1.0, i / n)) ** 1.6 for i in range(n)]
    glass = scale(damped_sine(n, rate, 2350, 0.18), 0.05)
    return fade(normalise(mix(mul(out, shape), glass), 0.5), rate, 0.02, 0.06)


def music_box_phrase(rate):
    """A music box's comb plucked: five notes of a gentle phrase, each a bright decaying tine."""
    notes = [(0.00, 1046.5), (0.22, 1318.5), (0.44, 1568.0), (0.66, 1318.5), (0.92, 1760.0)]
    n = seconds(2.2, rate)
    out = [0.0] * n
    for start, f in notes:
        m = seconds(1.2, rate)
        tine = mix(damped_sine(m, rate, f, 0.45), scale(damped_sine(m, rate, f * 2.76, 0.12), 0.25))
        place(out, tine, seconds(start, rate))
    return fade(normalise(out, 0.55), rate, 0.002, 0.2)


def card_tick(rng, rate):
    """An index card flicking over the top of the wheel: a dry paper tick with a soft flap."""
    n = seconds(0.07, rate)
    tick = mul(highpass(noise(n, rng), 2400, rate), env_exp(n, rate, 0.006))
    flap = scale(mul(bandpass(noise(n, rng), 900, 1.2, rate), env_exp(n, rate, 0.02, attack=0.004)), 0.5)
    return fade(normalise(mix(tick, flap), 0.55), rate, 0.001, 0.01)


def book_slide(rng, rate):
    """A book drawn off the shelf: cloth sliding on wood, a band of noise that rises as it frees."""
    n = seconds(0.3, rate)
    base = noise(n, rng)
    out, chunk = [], seconds(0.015, rate)
    for s in range(0, n, chunk):
        f = 700 + 1300 * (s / n)
        out.extend(bandpass(base[s:s + chunk], f, 0.9, rate))
    shape = [math.sin(math.pi * min(1.0, i / n)) ** 1.2 for i in range(n)]
    return fade(normalise(mul(out, shape), 0.5), rate, 0.01, 0.05)


def book_open(rng, rate):
    """The cover laid open: a low board thump under a breath of paper."""
    n = seconds(0.18, rate)
    thump = mul(lowpass(noise(n, rng), 260, rate), env_exp(n, rate, 0.03, attack=0.002))
    body = scale(damped_sine(n, rate, 110, 0.05), 0.35)
    paper = scale(mul(bandpass(noise(n, rng), 3000, 0.8, rate), env_exp(n, rate, 0.05, attack=0.01)), 0.3)
    return fade(normalise(mix(thump, body, paper), 0.6), rate, 0.001, 0.03)


def page_turn(rng, rate):
    """A leaf flipped over its spine: a soft rush of air off the paper that swells and falls away."""
    n = seconds(0.22, rate)
    air = mul(bandpass(noise(n, rng), 1400, 0.7, rate), env_exp(n, rate, 0.07, attack=0.04))
    edge = scale(mul(highpass(noise(n, rng), 3500, rate), env_exp(n, rate, 0.04, attack=0.03)), 0.25)
    return fade(normalise(mix(air, edge), 0.45), rate, 0.004, 0.05)


def page_land(rng, rate):
    """A leaf lying down on the pages under it: a short, soft pat of paper."""
    n = seconds(0.05, rate)
    pat = mul(lowpass(noise(n, rng), 900, rate), env_exp(n, rate, 0.008, attack=0.001))
    crisp = scale(mul(bandpass(noise(n, rng), 2500, 1.0, rate), env_exp(n, rate, 0.005, attack=0.001)), 0.3)
    return fade(normalise(mix(pat, crisp), 0.4), rate, 0.0005, 0.01)


def ring_tick(rng, rate):
    """A book settling at the front of the ring: a short wooden click."""
    n = seconds(0.025, rate)
    click = mix(
        mul(bandpass(noise(n, rng), 2400, 4.0, rate), env_exp(n, rate, 0.003, 0.0002)),
        scale(damped_sine(n, rate, 2400, 0.004), 0.4),
    )
    return fade(normalise(click, 0.45), rate, 0.0002, 0.005)


# ---------- Paper bag ----------

def crinkles(rng, n, rate, per_second, bands, envelope):
    """Kraft paper crinkling: a scatter of tiny creases, each a few milliseconds of noise rung
    through one of the paper's resonances, louder or softer at random, and closer together
    where [envelope] is high."""
    track = [0.0] * n
    grain_cache = {}
    t = 0.0
    while True:
        gap = rng.expovariate(per_second)
        t += gap
        i = seconds(t, rate)
        if i >= n:
            break
        if rng.random() > envelope(i / n):
            continue
        centre = rng.choice(bands) * rng.uniform(0.8, 1.25)
        length = seconds(rng.uniform(0.002, 0.009), rate)
        key = (round(centre, -2), length)
        if key not in grain_cache:
            g = mul(bandpass(noise(length + 64, rng), centre, 2.2, rate)[64:], env_exp(length, rate, length / rate / 3, 0.0003))
            grain_cache[key] = normalise(g, 1.0)
        grain = grain_cache[key]
        place(track, scale(grain, rng.uniform(0.15, 1.0) ** 1.6), i)
    return track


def bag_drop(rng, rate):
    """Something dropped into a kraft grocery bag: the stiff mouth crinkles as it passes, the
    sides rustle against it, and it lands on the folded floor with a soft papery thump that the
    bag's body booms back."""
    n = seconds(0.34, rate)
    crinkle = crinkles(rng, n, rate, 900, [1800, 3200, 5400, 7600], lambda u: math.exp(-u * 5) * (0.35 + 0.65 * (u > 0.03)))
    rustle_env = [math.sin(math.pi * min(1.0, i / seconds(0.2, rate))) ** 2 if i < seconds(0.2, rate) else 0.0 for i in range(n)]
    rustle = mul(bandpass(noise(n, rng), 850, 0.8, rate), rustle_env)
    land = seconds(0.055, rate)
    m = seconds(0.16, rate)
    glide = [math.sin(2 * math.pi * (105 - 30 * i / m) * i / rate) * math.exp(-i / (0.035 * rate)) for i in range(m)]
    floor = mul(lowpass(noise(m, rng), 380, rate), env_exp(m, rate, 0.018))
    boom = damped_sine(m, rate, 190, 0.05)
    track = mix(scale(crinkle, 0.55), scale(rustle, 0.5))
    place(track, scale(mix(scale(glide, 0.9), scale(floor, 1.3), scale(boom, 0.25)), 0.9), land)
    # The crinkle the landing shakes from the walls.
    shake = crinkles(rng, m, rate, 500, [2600, 4400], lambda u: math.exp(-u * 7))
    place(track, scale(shake, 0.35), land + seconds(0.01, rate))
    return fade(normalise(track, 0.82), rate, 0.002, 0.04)


def bag_lift(rng, rate):
    """Something lifted out of the bag: it slides up against the paper, a dry rising scrape with
    the mouth crinkling as it clears."""
    n = seconds(0.3, rate)
    sweep = [0.0] * n
    src = noise(n, rng)
    # A band that rises as the thing slides up and out.
    step = seconds(0.01, rate)
    for start in range(0, n, step):
        u = start / n
        chunk = bandpass(src[max(0, start - 64):start + step], 1100 + 2600 * u, 1.1, rate)[-min(step, n - start):]
        for k, x in enumerate(chunk):
            sweep[start + k] = x
    shape = [math.sin(math.pi * min(1.0, i / n)) ** 1.4 for i in range(n)]
    crinkle = crinkles(rng, n, rate, 700, [2400, 4200, 6400], lambda u: 0.2 + 0.8 * max(0.0, (u - 0.45) / 0.55))
    track = mix(scale(mul(sweep, shape), 0.6), scale(crinkle, 0.5))
    return fade(normalise(track, 0.62), rate, 0.01, 0.05)


def bag_tip(rng, rate):
    """The bag tipped toward you to look inside: a slow sweep of stiff paper bending, a broad
    rustle that swells and settles, with creases popping along it."""
    n = seconds(0.46, rate)
    swell = [math.sin(math.pi * min(1.0, i / n)) ** 1.8 for i in range(n)]
    body = mul(mix(scale(bandpass(noise(n, rng), 700, 0.6, rate), 0.8), scale(bandpass(noise(n, rng), 2600, 0.9, rate), 0.5)), swell)
    crinkle = crinkles(rng, n, rate, 600, [1600, 3000, 5200], lambda u: math.sin(math.pi * u) ** 1.2)
    track = mix(scale(body, 0.6), scale(crinkle, 0.45))
    return fade(normalise(track, 0.55), rate, 0.02, 0.06)
# ---------- Star stickers ----------

def stick_slip(rng, rate, n, start, end, count, lo, hi, gain_from, gain_to):
    """A run of tiny releases, as adhesive lets go in stick-slip jumps: each a short band of
    noise ringing at its own pitch, closer together and higher as the peel speeds up."""
    track = [0.0] * n
    s0, s1 = seconds(start, rate), seconds(end, rate)
    for k in range(count):
        u = k / max(1, count - 1)
        # Jumps bunch up towards the end of the run: the peel front accelerates.
        at = s0 + int((s1 - s0) * (u ** 0.7)) + rng.randint(-seconds(0.002, rate), seconds(0.002, rate))
        m = seconds(rng.uniform(0.0015, 0.004), rate)
        f = rng.uniform(lo, hi) * (1 + 0.6 * u)
        click = mul(bandpass(noise(m, rng), f, 3.0, rate), env_exp(m, rate, m / rate / 3, 0.0002))
        g = (gain_from + (gain_to - gain_from) * u) * rng.uniform(0.35, 1.0)
        place(track, scale(click, g), at)
    return track


def sticker_peel(rng, rate):
    """A foil star peeled off its liner: the tack crackling as it lets go in quick stick-slip
    jumps that rise and speed up, a thin tearing hiss under them, and the freed paper flicking."""
    n = seconds(0.3, rate)
    crackle = stick_slip(rng, rate, n, 0.004, 0.2, 46, 1800, 4200, 0.5, 1.0)
    hiss_src = noise(n, rng)
    hiss, chunk = [], seconds(0.01, rate)
    for s in range(0, n, chunk):
        hiss.extend(bandpass(hiss_src[s:s + chunk], 2600 + 3400 * (s / n), 1.1, rate))
    shape = [math.sin(math.pi * min(1.0, i / seconds(0.22, rate))) ** 1.5 if i < seconds(0.22, rate) else 0.0 for i in range(n)]
    hiss = scale(mul(hiss, shape), 0.22)
    flick = [0.0] * n
    m = seconds(0.06, rate)
    place(flick, scale(mul(bandpass(noise(m, rng), 700, 1.4, rate), env_exp(m, rate, 0.016, 0.003)), 0.5), seconds(0.2, rate))
    return fade(normalise(mix(crackle, hiss, flick), 0.6), rate, 0.001, 0.04)


def sticker_press(rng, rate):
    """A star pressed down with a thumb: a soft felt thud through the paper, the adhesive
    squeezing flat, and the faint crinkle of the foil settling into its embossing."""
    n = seconds(0.16, rate)
    thud = mul(lowpass(noise(n, rng), 320, rate), env_exp(n, rate, 0.022, 0.003))
    body = scale(damped_sine(n, rate, 96, 0.035), 0.5)
    squish = scale(mul(bandpass(noise(n, rng), 1300, 2.0, rate), env_exp(n, rate, 0.01, 0.004)), 0.35)
    crinkle = stick_slip(rng, rate, n, 0.006, 0.05, 9, 5200, 8200, 0.18, 0.08)
    return fade(normalise(mix(thud, body, squish, crinkle), 0.7), rate, 0.0008, 0.03)


def sticker_settle(rng, rate):
    """A star laid back on the sheet: a dry pat of paper on paper and a whisper of tack."""
    n = seconds(0.07, rate)
    pat = mul(lowpass(noise(n, rng), 1100, rate), env_exp(n, rate, 0.009, 0.001))
    crisp = scale(mul(bandpass(noise(n, rng), 2900, 1.2, rate), env_exp(n, rate, 0.006, 0.001)), 0.4)
    tack = stick_slip(rng, rate, n, 0.004, 0.03, 5, 2500, 4000, 0.12, 0.06)
    return fade(normalise(mix(pat, crisp, tack), 0.4), rate, 0.0005, 0.015)
# ---------- Mailbox ----------

def tin_ring(n, rate, f0, decay, detune=2.5):
    """A thin galvanized panel ringing: inharmonic plate modes, each a close pair that beats."""
    modes = [(1.0, 1.0, 1.0), (1.59, 0.62, 0.8), (2.14, 0.45, 0.62), (2.65, 0.3, 0.5), (3.48, 0.2, 0.36), (4.91, 0.1, 0.24)]
    out = []
    for r, a, d in modes:
        f = f0 * r
        out.append(scale(damped_sine(n, rate, f, decay * d), a * 0.6))
        out.append(scale(damped_sine(n, rate, f + detune * r, decay * d, 1.3), a * 0.4))
    return mix(*out)


def tin_tunk(rng, rate):
    """The mailbox's door or flag landing on tin: a dull knock, then the box rings and beats briefly."""
    n = seconds(0.7, rate)
    knock = mul(bandpass(noise(n, rng), 1100, 1.6, rate), env_exp(n, rate, 0.012, 0.0006))
    thump = damped_sine(n, rate, 170, 0.035)
    ring = tin_ring(n, rate, 560, 0.22)
    rattle = mul(highpass(noise(n, rng), 3500, rate), env_exp(n, rate, 0.03, 0.002))
    return fade(normalise(mix(scale(knock, 1.2), scale(thump, 0.7), scale(ring, 0.55), scale(rattle, 0.12)), 0.8), rate, 0.0003, 0.06)


def flag_twang(rng, rate):
    """The flag swinging up: its spring-steel arm twangs with a wobble, over a light knock on the stop."""
    n = seconds(0.62, rate)
    out, phase = [], 0.0
    for i in range(n):
        t = i / rate
        glide = 330 * (400 / 330) ** (t / 0.06) if t < 0.06 else 400 * (350 / 400) ** min(1.0, (t - 0.06) / 0.34)
        f = glide + 18 * math.sin(2 * math.pi * 15 * t)
        phase += 2 * math.pi * f / rate
        tone = math.sin(phase) + 0.35 * math.sin(2 * phase + 0.4) + 0.12 * math.sin(3 * phase)
        out.append(tone * min(1.0, t / 0.004) * math.exp(-t / 0.16))
    ping = scale(damped_sine(n, rate, 1760, 0.06), 0.25)
    knock = mul(bandpass(noise(n, rng), 1300, 2.0, rate), env_exp(n, rate, 0.01, 0.0005))
    ring = tin_ring(n, rate, 610, 0.12)
    return fade(normalise(mix(scale(out, 0.55), ping, scale(knock, 0.6), scale(ring, 0.25)), 0.7), rate, 0.0003, 0.05)


def door_creak(rng, rate):
    """The door swinging down on its hinge: stick-slip pulses quickening through the hinge's resonances."""
    n = seconds(0.36, rate)
    pulses, t = [0.0] * n, 0.0
    while True:
        p = t / 0.36
        hz = 38 + 110 * p * p
        t += (1 / hz) * rng.uniform(0.82, 1.18)
        i = int(t * rate)
        if i >= n:
            break
        pulses[i] = rng.uniform(0.6, 1.0)
    body = mix(scale(bandpass(pulses, 880, 9.0, rate), 1.0), scale(bandpass(pulses, 2150, 7.0, rate), 0.55), scale(bandpass(pulses, 430, 5.0, rate), 0.4))
    swell = [math.sin(math.pi * min(1.0, i / n)) ** 0.7 for i in range(n)]
    air = mul(bandpass(noise(n, rng), 1500, 1.2, rate), [s * 0.04 for s in swell])
    return fade(normalise(mix(mul(body, swell), air), 0.45), rate, 0.004, 0.04)


def envelope_slip(rng, rate):
    """An envelope sliding in over tin: dry paper hiss that swells and stops with a soft pat."""
    n = seconds(0.26, rate)
    hiss = highpass(bandpass(noise(n, rng), 3200, 0.8, rate), 1800, rate)
    swell = [math.sin(math.pi * i / (0.85 * n)) ** 1.5 if i < 0.85 * n else 0.0 for i in range(n)]
    grain = [1.0 + 0.5 * math.sin(2 * math.pi * 47 * i / rate) for i in range(n)]
    pat = [0.0] * n
    m = seconds(0.04, rate)
    place(pat, mul(lowpass(noise(m, rng), 1400, rate), env_exp(m, rate, 0.007, 0.0008)), seconds(0.215, rate))
    return fade(normalise(mix(mul(mul(hiss, swell), grain), scale(pat, 1.6)), 0.4), rate, 0.004, 0.02)


def mail_tick(rate):
    """The count on the flag ticking: a small bright tick off the tin."""
    n = seconds(0.07, rate)
    tick = mix(damped_sine(n, rate, 2350, 0.012), scale(damped_sine(n, rate, 3870, 0.007), 0.5), scale(damped_sine(n, rate, 1180, 0.02), 0.3))
    return fade(normalise(tick, 0.35), rate, 0.0003, 0.01)
# ---------- Padlock ----------

def chirp(n, rate, f0, f1, sweep, decay):
    """A damped sine whose pitch glides exponentially from f0 to f1 over sweep seconds."""
    out, phase = [], 0.0
    for i in range(n):
        t = i / rate
        f = f1 if t >= sweep else f0 * (f1 / f0) ** (t / sweep)
        phase += 2 * math.pi * f / rate
        out.append(math.sin(phase) * math.exp(-t / decay))
    return out


def modes(n, rate, partials):
    """A struck metal body: inharmonic partials (freq, gain, decay), each ringing down on its own."""
    return mix(*[scale(damped_sine(n, rate, f, d, phase=f * 0.37), a) for f, a, d in partials])


def brass_impact(rng, rate, n, weight):
    """One hit of the shackle on the brass body: a hard tick, a thud of mass, and the block's ring."""
    tick = mul(highpass(noise(n, rng), 2500, rate), env_exp(n, rate, 0.0018, 0.0002))
    thud = mul(lowpass(noise(n, rng), 600, rate), env_exp(n, rate, 0.028))
    body = chirp(n, rate, 150, 72, 0.22, 0.085)
    block = modes(n, rate, [(1180, 0.6, 0.12), (1734, 0.45, 0.09), (2611, 0.3, 0.07), (3487, 0.18, 0.05), (4953, 0.1, 0.03)])
    return mix(scale(tick, 0.9), scale(thud, 1.5 * weight), scale(body, 0.75 * weight), scale(block, 0.32))


def padlock_clunk(rng, rate):
    """The shackle dropping home: the latch snapping, a heavy brass hit, a small bounce and a ring."""
    n = seconds(0.6, rate)
    track = [0.0] * n
    latch = mix(
        mul(bandpass(noise(n, rng), 4200, 5.0, rate), env_exp(n, rate, 0.0015, 0.0002)),
        scale(damped_sine(n, rate, 4200, 0.004), 0.3),
    )
    place(track, scale(latch, 0.35), 0)
    place(track, brass_impact(rng, rate, n, 1.0), seconds(0.006, rate))
    # The body bounces once on the shackle and lands again, lighter.
    place(track, scale(brass_impact(rng, rate, n, 0.5), 0.34), seconds(0.044, rate))
    # The hardened steel shackle sings on after the brass has stopped.
    place(track, scale(modes(n, rate, [(2213, 0.2, 0.34), (6094, 0.07, 0.18), (11950, 0.02, 0.06)]), 0.55), seconds(0.006, rate))
    return fade(normalise(track), rate, 0.0002, 0.06)


def padlock_pop(rng, rate):
    """The shackle springing open: the latch letting go, and the spring's short twang."""
    n = seconds(0.24, rate)
    release = mix(
        mul(bandpass(noise(n, rng), 3200, 5.0, rate), env_exp(n, rate, 0.0016, 0.0002)),
        scale(damped_sine(n, rate, 3200, 0.005), 0.35),
    )
    twang = mix(chirp(n, rate, 640, 420, 0.09, 0.05), scale(chirp(n, rate, 1920, 1260, 0.09, 0.03), 0.18))
    coil = mul(damped_sine(n, rate, 180, 0.04), [0.5 + 0.5 * math.sin(2 * math.pi * 31 * i / rate) for i in range(n)])
    ring = damped_sine(n, rate, 2213, 0.08)
    track = mix(scale(release, 1.0), scale(twang, 0.45), scale(coil, 0.25), scale(ring, 0.12))
    return fade(normalise(track, 0.7), rate, 0.0002, 0.03)


def padlock_rattle(rng, rate):
    """A loose shackle knocking in its holes: three small metal ticks, each quieter."""
    n = seconds(0.1, rate)
    track = [0.0] * n
    for at, freq, gain in [(0.0, 3400, 1.0), (0.024, 2900, 0.7), (0.052, 3700, 0.45)]:
        tick = mix(
            mul(bandpass(noise(n, rng), freq, 7.0, rate), env_exp(n, rate, 0.004, 0.0002)),
            scale(damped_sine(n, rate, freq * 0.65, 0.008), 0.4),
        )
        place(track, scale(tick, gain), seconds(at, rate))
    return fade(normalise(track, 0.5), rate, 0.0002, 0.01)


def padlock_swing(rng, rate):
    """The keyhole cover turning on its rivet: a soft brass scrape that ends in a small tick."""
    n = seconds(0.17, rate)
    track = [0.0] * n
    w = seconds(0.075, rate)
    swell = [math.sin(math.pi * i / w) if i < w else 0.0 for i in range(n)]
    scrape = mul(bandpass(noise(n, rng), 1900, 3.0, rate), swell)
    place(track, scale(scrape, 0.5), 0)
    stop = mix(
        mul(bandpass(noise(n, rng), 2600, 6.0, rate), env_exp(n, rate, 0.003, 0.0002)),
        scale(damped_sine(n, rate, 1300, 0.03), 0.25),
    )
    place(track, stop, w)
    return fade(normalise(track, 0.45), rate, 0.002, 0.02)


# ---------- Pencil cup ----------

def pencil_clink(rng, rate):
    """A tool landing in the glazed cup: a dull wooden knock on stoneware and a short, muffled ceramic note."""
    n = seconds(0.24, rate)
    wood = mix(soft_mode(rng, n, rate, 900, 2.5, 0.012, attack=0.004), scale(soft_mode(rng, n, rate, 1700, 3.0, 0.008, attack=0.004), 0.5))
    body = soft_mode(rng, n, rate, 320, 1.8, 0.02, attack=0.005)
    glaze = mix(soft_mode(rng, n, rate, 1850, 22.0, 0.05, attack=0.004), scale(soft_mode(rng, n, rate, 2950, 20.0, 0.03, attack=0.004), 0.4))
    hit = mix(scale(wood, 1.0), scale(body, 0.9), scale(glaze, 0.55))
    return soft_finish(soft_room(soft_tilt(hit, rate, 3000), rate, 0.13), rate, SOFT_PEAK, 0.004, 0.04)


def pencil_lift(rng, rate):
    """A tool leaping out of the cup: a light wooden scuff on the rim, like a pencil drawn out of a mug."""
    n = seconds(0.11, rate)
    scuff = mul(bandpass(noise(n, rng), 1100, 1.4, rate), soft_env(n, rate, 0.012, 0.025))
    tap = soft_mode(rng, n, rate, 650, 2.0, 0.012, attack=0.004)
    return soft_finish(soft_room(soft_tilt(mix(scuff, scale(tap, 0.6)), rate, 2600), rate, 0.1), rate, 0.42, 0.005, 0.03)


def pencil_pick(rng, rate):
    """A tool picked: a soft breath of air as it flies up into its sheet."""
    n = seconds(0.22, rate)
    air = bandpass(lowpass(noise(n, rng), 3000, rate), 1400, 0.8, rate)
    env = [math.sin(math.pi * min(1.0, i / (0.22 * rate))) ** 2 for i in range(n)]
    return soft_finish(soft_room(soft_tilt(mul(air, env), rate, 2800), rate, 0.1), rate, 0.24, 0.02, 0.05)


# ---------- Locket ----------
# Small gold heard close to the ear: the catch and the lid are soft knocks with a short, muffled ring of the gold,
# the photo a quiet glassy note, the strip and the chain light brushes and ticks. Built with the soft toolkit.


def locket_open(rng, rate):
    """The catch letting go: a small muffled click and the lid's short ring of gold."""
    n = seconds(0.22, rate)
    click = mix(soft_mode(rng, n, rate, 2100, 3.0, 0.006, attack=0.006), scale(soft_mode(rng, n, rate, 700, 2.0, 0.012, attack=0.006), 0.6))
    ring = mix(soft_mode(rng, n, rate, 2600, 24.0, 0.06, attack=0.006), scale(soft_mode(rng, n, rate, 3900, 22.0, 0.035, attack=0.006), 0.3))
    return soft_finish(soft_room(soft_tilt(mix(click, scale(ring, 0.45)), rate, 3000), rate, 0.12), rate, 0.19, 0.004, 0.04)


def locket_snap(rng, rate):
    """The lid snapping shut: a soft knock of gold on gold, then the case ringing briefly."""
    n = seconds(0.32, rate)
    knock = mix(soft_mode(rng, n, rate, 1500, 2.5, 0.01, attack=0.006), scale(soft_mode(rng, n, rate, 420, 1.8, 0.02, attack=0.005), 0.8))
    ring = mix(soft_mode(rng, n, rate, 3100, 26.0, 0.08, attack=0.006), scale(soft_mode(rng, n, rate, 1900, 18.0, 0.04, attack=0.006), 0.4))
    return soft_finish(soft_room(soft_tilt(mix(knock, scale(ring, 0.5)), rate, 3000), rate, 0.13), rate, SOFT_PEAK, 0.004, 0.05)


def locket_place(rng, rate):
    """A photo settling behind the glass: a soft glassy note and a breath of air."""
    n = seconds(0.42, rate)
    note = mix(soft_mode(rng, n, rate, 3300, 34.0, 0.12, attack=0.005), scale(soft_mode(rng, n, rate, 4950, 30.0, 0.07, attack=0.005), 0.3))
    air = mul(bandpass(lowpass(noise(n, rng), 3000, rate), 1500, 0.8, rate), soft_env(n, rate, 0.015, 0.03))
    return soft_finish(soft_room(soft_tilt(mix(note, scale(air, 0.25)), rate, 3500), rate, 0.14), rate, 0.2, 0.005, 0.06)


def locket_lift(rng, rate):
    """A photo lifted off the strip: a short, light brush."""
    n = seconds(0.07, rate)
    brush = mul(bandpass(noise(n, rng), 1500, 1.3, rate), soft_env(n, rate, 0.01, 0.018))
    return soft_finish(soft_room(soft_tilt(brush, rate, 2800), rate, 0.1), rate, 0.045, 0.005, 0.02)


def locket_back(rng, rate):
    """A photo sliding home: a lower, longer brush."""
    n = seconds(0.09, rate)
    brush = mul(bandpass(noise(n, rng), 1100, 1.3, rate), soft_env(n, rate, 0.013, 0.028))
    return soft_finish(soft_room(soft_tilt(brush, rate, 2600), rate, 0.1), rate, 0.045, 0.006, 0.025)


def locket_chain(rng, rate):
    """The chain let go: three tiny links ticking, uneven and dying away."""
    n = seconds(0.03, rate)
    track = [0.0] * seconds(0.11, rate)
    for start, freq, gain in ((0.0, 2400, 1.0), (0.026, 2650, 0.7), (0.059, 2900, 0.45)):
        tick = mix(soft_mode(rng, n, rate, freq, 8.0, 0.006, attack=0.005), scale(soft_mode(rng, n, rate, 900, 2.0, 0.005, attack=0.005), 0.5))
        place(track, scale(tick, gain), seconds(start, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 3000), rate, 0.1), rate, 0.045, 0.003, 0.02)


# ---------- Birdcage ----------

def canary_syllable(rng, rate, f0, f1, dur, trill=34, depth=0.06):
    """One note of a canary: a pitch glide with a fast trill on it, a breath of air at its start, never a pure beep."""
    n = seconds(dur, rate)
    phase, tone = 0.0, []
    for i in range(n):
        t = i / n
        f = f0 * (f1 / f0) ** t * (1 + depth * math.sin(2 * math.pi * trill * i / rate))
        phase += 2 * math.pi * f / rate
        # A little of the second harmonic, so it has a throat behind it.
        tone.append(math.sin(phase) + 0.18 * math.sin(2 * phase + 0.4))
    shape = [math.sin(math.pi * min(1.0, i / n)) ** 1.6 for i in range(n)]
    breath = mul(bandpass(noise(n, rng), (f0 + f1) / 2, 1.4, rate), soft_env(n, rate, 0.004, dur * 0.25))
    return mix(mul(tone, shape), scale(breath, 0.35))


def birdcage_clips(rng, rate):
    """The cage's five sounds: a small canary heard through the bars, linen and a muffled brass ring."""
    chirp = [0.0] * seconds(0.56, rate)
    for i, (f0, f1, start, dur) in enumerate([(1950, 2400, 0.0, 0.075), (2350, 1900, 0.085, 0.065),
                                               (2000, 2450, 0.17, 0.07), (2400, 1950, 0.25, 0.06),
                                               (2050, 2600, 0.34, 0.13)]):
        place(chirp, scale(canary_syllable(rng, rate, f0, f1, dur), 0.85 if i < 4 else 1.0), seconds(start, rate))
    # The cover settling over the cage: a soft fall of cloth, and the brass foot barely touched under it.
    n = seconds(0.5, rate)
    settle = mix(mul(bandpass(lowpass(noise(n, rng), 1400, rate), 420, 0.9, rate), soft_env(n, rate, 0.022, 0.11)),
                 scale(soft_mode(rng, n, rate, 1500, 18, 0.05, attack=0.005), 0.12),
                 scale(soft_mode(rng, n, rate, 320, 3, 0.03, attack=0.006), 0.5))
    # Lifting it: linen drawn up, and the ring above the dome giving a small, dull chink.
    n = seconds(0.4, rate)
    lift = mix(mul(bandpass(lowpass(noise(n, rng), 1600, rate), 700, 1.0, rate), soft_env(n, rate, 0.03, 0.08)),
               [0.0] * seconds(0.24, rate) + scale(soft_mode(rng, seconds(0.16, rate), rate, 1700, 20, 0.04, attack=0.004), 0.16))
    # A message stirring the cloth while muted.
    n = seconds(0.28, rate)
    rustle = mul(bandpass(lowpass(noise(n, rng), 1500, rate), 650, 1.3, rate), soft_env(n, rate, 0.014, 0.045))
    # The hem swinging past.
    n = seconds(0.22, rate)
    swish = mul(bandpass(lowpass(noise(n, rng), 2000, rate), 800, 0.8, rate),
                [math.sin(math.pi * i / n) ** 2 for i in range(n)])
    peaks = {"birdcage_chirp": (chirp, 0.36, 2400, 0.12), "birdcage_settle": (settle, SOFT_PEAK, 1800, 0.12),
             "birdcage_lift": (lift, 0.42, 2200, 0.12), "birdcage_rustle": (rustle, 0.2, 2000, 0.1),
             "birdcage_swish": (swish, 0.27, 2200, 0.1)}
    return {name: soft_finish(soft_room(soft_tilt(c, rate, cut), rate, wet), rate, peak, 0.004, 0.03)
            for name, (c, peak, cut, wet) in peaks.items()}


# ---------- Zipper ----------
# A fabric zipper heard close: the brass is small and wrapped in tape, so every sound is a muffled
# tick with a cloth body under it, never a bright click.


def zip_clack(rng, rate):
    """The pull's tab falling flat on the tape: a soft knock of brass on cloth."""
    n = seconds(0.07, rate)
    track = mix(
        soft_mode(rng, n, rate, 420, 2.2, 0.012, attack=0.006),
        scale(soft_mode(rng, n, rate, 1150, 2.6, 0.008, attack=0.006), 0.6),
        scale(soft_mode(rng, n, rate, 2300, 18, 0.035, attack=0.006), 0.4),
    )
    return soft_finish(soft_room(soft_tilt(track, rate, 2800), rate, 0.11), rate, SOFT_PEAK, 0.006, 0.03)


def zip_tick(rng, rate):
    """The tab bouncing on the tape, or the tag passing a letter: a tiny, dull tick."""
    n = seconds(0.04, rate)
    track = mix(
        soft_mode(rng, n, rate, 1500, 2.8, 0.006, attack=0.007),
        scale(soft_mode(rng, n, rate, 2500, 16, 0.016, attack=0.007), 0.3),
    )
    return soft_finish(soft_room(soft_tilt(track, rate, 2800), rate, 0.1), rate, 0.36, 0.007, 0.02)


def zip_teeth(rng, rate):
    """Teeth passing the pull: a little run of soft grains over a breath of cloth."""
    n = seconds(0.05, rate)
    track = [0.0] * n
    for i in range(4):
        grain = soft_mode(rng, seconds(0.02, rate), rate, 1500 + rng.random() * 800, 2.2, 0.004, attack=0.003)
        place(track, scale(grain, 1.0 - i * 0.12), seconds(0.0015 + i * 0.006 + rng.random() * 0.0015, rate))
    cloth = mul(bandpass(noise(n, rng), 900, 1.2, rate), soft_env(n, rate, 0.006, 0.014))
    track = mix(track, scale(cloth, 0.5))
    return soft_finish(soft_room(soft_tilt(track, rate, 2700), rate, 0.1), rate, 0.36, 0.003, 0.02)


def zip_lift(rng, rate):
    """The pull taken: its tab lifting off the tape, a scuff of cloth and a light tick of brass."""
    n = seconds(0.06, rate)
    scuff = mul(bandpass(noise(n, rng), 1200, 1.3, rate), soft_env(n, rate, 0.01, 0.022))
    track = mix(scuff, scale(soft_mode(rng, n, rate, 2000, 18, 0.025, attack=0.004), 0.3))
    return soft_finish(soft_room(soft_tilt(track, rate, 2800), rate, 0.11), rate, 0.36, 0.004, 0.025)


# ---------- Key hook ----------

def key_tink(rng, rate):
    """Small keys touching on their ring: two muffled brass rings a moment apart, never a pure tone."""
    n = seconds(0.2, rate)
    track = [0.0] * n
    place(track, mix(soft_mode(rng, n, rate, 2300, 24, 0.06, 0.004), scale(soft_mode(rng, n, rate, 3900, 20, 0.03, 0.004), 0.3)), 0)
    place(track, scale(soft_mode(rng, n, rate, 2050, 24, 0.045, 0.004), 0.55), seconds(0.022, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 3000), rate, 0.12), rate, 0.28, 0.004, 0.03)


def key_clack(rng, rate):
    """A set landing on its hook: a soft knock on the wooden board, the brass hook's short ring, a key after."""
    n = seconds(0.14, rate)
    track = [0.0] * n
    place(track, soft_mode(rng, n, rate, 1100, 2.5, 0.01, 0.004), 0)
    place(track, scale(soft_mode(rng, n, rate, 300, 2.0, 0.014, 0.005), 0.8), 0)
    place(track, scale(soft_mode(rng, n, rate, 1800, 20, 0.04, 0.004), 0.45), 0)
    place(track, scale(soft_mode(rng, n, rate, 2200, 24, 0.03, 0.004), 0.25), seconds(0.015, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 2800), rate, 0.12), rate, 0.56, 0.004, 0.03)


def key_lift(rng, rate):
    """A set taken off its hook: the ring sliding off the brass, a soft scuff with a faint ring in it."""
    n = seconds(0.08, rate)
    scuff = mul(bandpass(noise(n, rng), 1400, 1.4, rate), soft_env(n, rate, 0.01, 0.025))
    track = mix(scuff, scale(soft_mode(rng, n, rate, 2100, 20, 0.025, 0.004), 0.2))
    return soft_finish(soft_room(soft_tilt(track, rate, 3000), rate, 0.11), rate, 0.21, 0.004, 0.03)


# ---------- Paper fan ----------

def sweep_bandpass(signal, f0, f1, q, dur, rate):
    """RBJ band-pass whose centre glides exponentially from f0 to f1 over dur seconds, as WebAudio's ramp."""
    out, x1, x2, y1, y2 = [], 0.0, 0.0, 0.0, 0.0
    for i, x in enumerate(signal):
        t = min(1.0, i / (dur * rate))
        w = 2 * math.pi * f0 * (f1 / f0) ** t / rate
        alpha = math.sin(w) / (2 * q)
        a0, a1, a2 = 1 + alpha, -2 * math.cos(w), 1 - alpha
        y = (alpha * x - alpha * x2 - a1 * y1 - a2 * y2) / a0
        x2, x1, y2, y1 = x1, x, y1, y
        out.append(y)
    return out


def swell(n, rate, dur):
    """The prototype's sweep envelope: up from silence over a quarter of dur, exponentially, and back down by dur."""
    out, up = [], dur * 0.25
    for i in range(n):
        t = i / rate
        if t < up:
            out.append(0.0001 * (1 / 0.0001) ** (t / up))
        elif t < dur:
            out.append(0.0001 ** ((t - up) / (dur - up)))
        else:
            out.append(0.0)
    return out


def paper_sweep(rng, rate, f0, f1, q, dur, gain):
    """One of the prototype's sweep()s: noise through a gliding band-pass, swelled in and out."""
    n = seconds(dur + 0.02, rate)
    return scale(mul(sweep_bandpass(noise(n, rng), f0, f1, q, dur, rate), swell(n, rate, dur)), gain)


def paperfan_fwap(rng, rate):
    """The fan flicked open: a soft rush of paper through the air, and the leaf filling out with a muffled pop."""
    track = [0.0] * seconds(0.3, rate)
    place(track, paper_sweep(rng, rate, 500, 1800, 0.9, 0.17, 0.32), seconds(0.06, rate))
    n = seconds(0.08, rate)
    pop = mul(bandpass(noise(n, rng), 900, 1.3, rate), soft_env(n, rate, 0.006, 0.018))
    place(track, scale(pop, 0.12), seconds(0.11, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 2800), rate, 0.11), rate, SOFT_PEAK, 0.004, 0.04)


def paperfan_click(rng, rate):
    """The leading guard settling home: a light knock of lacquered bamboo."""
    n = seconds(0.1, rate)
    knock = mix(soft_mode(rng, n, rate, 1400, 3.0, 0.008, attack=0.004), scale(soft_mode(rng, n, rate, 700, 2.5, 0.012, attack=0.005), 0.7))
    return soft_finish(soft_room(soft_tilt(knock, rate, 2800), rate, 0.11), rate, 0.48, 0.004, 0.03)


def paperfan_swish(rng, rate):
    """The fan starting to fold: a soft, falling swish of paper."""
    swish = paper_sweep(rng, rate, 1600, 600, 0.9, 0.2, 0.16)
    return soft_finish(soft_room(soft_tilt(swish, rate, 2600), rate, 0.1), rate, 0.28, 0.006, 0.04)


def paperfan_clack(rng, rate):
    """The guards meeting as the fan shuts: two small, muffled knocks of bamboo."""
    track = [0.0] * seconds(0.12, rate)
    n = seconds(0.07, rate)
    place(track, mix(soft_mode(rng, n, rate, 1100, 2.5, 0.01, attack=0.004), scale(soft_mode(rng, n, rate, 520, 2.0, 0.014, attack=0.005), 0.6)), 0)
    place(track, scale(soft_mode(rng, n, rate, 1300, 2.5, 0.008, attack=0.004), 0.5), seconds(0.03, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 2700), rate, 0.11), rate, 0.35, 0.004, 0.03)


# ---------- Sticky notes ----------

def note_grain(rng, rate):
    """One crackle of paper coming away from its glue: a soft band of noise around 1.5 kHz and, now
    and then, a quieter fibre giving way after it."""
    n = seconds(0.05, rate)
    grain = mul(bandpass(noise(n, rng), 1500, 1.3, rate), soft_env(n, rate, 0.005, 0.007))
    fibre = [0.0] * n
    m = seconds(0.03, rate)
    place(fibre, scale(soft_mode(rng, m, rate, 2100, 2.0, 0.004, attack=0.004), 0.3), seconds(0.012, rate))
    return soft_finish(soft_room(soft_tilt(mix(grain, fibre), rate, 2800), rate, 0.08), rate, 0.25, 0.005, 0.006)


def note_tick(rng, rate):
    """The pull crossing the line where letting go takes the note off: a small papery tick, a
    fingernail on card rather than a beep."""
    n = seconds(0.07, rate)
    tick = mix(soft_mode(rng, n, rate, 1100, 6.0, 0.009, attack=0.004), scale(soft_mode(rng, n, rate, 620, 2.5, 0.007, attack=0.004), 0.6))
    return soft_finish(soft_room(soft_tilt(tick, rate, 2600), rate, 0.10), rate, 0.063, 0.004, 0.01)


def note_rip(rng, rate):
    """The note coming off its glue: six soft grains of paper parting, about 18 ms apart."""
    n = seconds(0.16, rate)
    track = [0.0] * n
    for i in range(6):
        d = rng.uniform(0.015, 0.03)
        m = seconds(d + 0.012, rate)
        grain = mul(bandpass(noise(m, rng), rng.uniform(1200, 2200), 1.2, rate), soft_env(m, rate, 0.004, d / 3))
        place(track, scale(grain, 1.0 - i * 0.08), seconds(i * 0.018 + rng.uniform(-0.003, 0.003) + 0.004, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 2800), rate, 0.10), rate, 0.22, 0.005, 0.02)


def note_stick(rng, rate):
    """The note pressed onto a pad: a soft, close thump of paper on paper, felt more than heard."""
    n = seconds(0.14, rate)
    thud = mul(lowpass(noise(n, rng), 380, rate), soft_env(n, rate, 0.006, 0.03))
    body = soft_mode(rng, n, rate, 120, 3.0, 0.035, attack=0.006)
    paper = soft_mode(rng, n, rate, 900, 2.0, 0.01, attack=0.005)
    return soft_finish(soft_room(soft_tilt(mix(scale(thud, 0.6), scale(body, 0.5), scale(paper, 0.15)), rate, 2600), rate, 0.10), rate, 0.56, 0.006, 0.02)


def note_pat(rng, rate):
    """A note pressed back flat onto the screen: a muffled pat of a fingertip on paper."""
    n = seconds(0.14, rate)
    pat = mul(lowpass(noise(n, rng), 600, rate), soft_env(n, rate, 0.006, 0.028))
    body = soft_mode(rng, n, rate, 240, 2.0, 0.025, attack=0.006)
    return soft_finish(soft_room(soft_tilt(mix(pat, scale(body, 0.4)), rate, 2600), rate, 0.10), rate, 0.35, 0.006, 0.02)


def note_lift(rng, rate):
    """A pad's top note lifting off to go back, or a tapped corner lifting: a light breath of paper."""
    n = seconds(0.07, rate)
    env = [math.sin(math.pi * i / n) ** 2 for i in range(n)]
    flick = mul(bandpass(lowpass(noise(n, rng), 3000, rate), 1300, 1.0, rate), env)
    return soft_finish(soft_room(soft_tilt(flick, rate, 3000), rate, 0.10), rate, 0.17, 0.006, 0.01)


# ---------- Paint roller ----------

def web_tone(n, rate, start, f0, f1, dur, gain, wave="sine"):
    """The prototype's tone(): a pitch gliding exponentially from f0 to f1 over dur, its level
    rising exponentially to gain in 12 ms and falling away to nothing by dur."""
    out = [0.0] * n
    phase = 0.0
    a = seconds(0.012, rate)
    m = seconds(dur, rate)
    s0 = seconds(start, rate)
    for i in range(min(m, n - s0)):
        t = i / rate
        f = f0 * (f1 / f0) ** min(1.0, t / dur)
        phase += 2 * math.pi * f / rate
        if wave == "triangle":
            x = 2 / math.pi * math.asin(math.sin(phase))
        else:
            x = math.sin(phase)
        if i < a:
            g = 0.0001 * (gain / 0.0001) ** (i / a)
        else:
            g = gain * (0.0001 / gain) ** ((i - a) / max(1, m - a))
        out[s0 + i] = x * g
    return out


def roller_dip(rng, rate):
    """The roller rolled in the tray's paint: a low wet bloop falling from 180 to 90 Hz, and a
    smaller one after it."""
    n = seconds(0.2, rate)
    clip = mix(web_tone(n, rate, 0.0, 180, 90, 0.16, 0.14), web_tone(n, rate, 0.05, 320, 140, 0.12, 0.06))
    return soft_finish(soft_room(clip, rate, 0.08), rate, 0.45, 0.003, 0.02)


def roller_set(rng, rate):
    """The roller set down in its tray: a light plastic tick over a soft low knock."""
    n = seconds(0.1, rate)
    clip = mix(web_tone(n, rate, 0.0, 900, 820, 0.05, 0.05, "triangle"), web_tone(n, rate, 0.01, 220, 180, 0.07, 0.06))
    return soft_finish(soft_room(clip, rate, 0.08), rate, 0.25, 0.002, 0.015)


def roller_roll(rng, rate):
    """A seamless loop of the wet nap rolling on the wall: brownish noise with a sticky crackle in
    it, band-passed at 700 Hz, its two ends cross-faded so it repeats cleanly."""
    n = seconds(1.6, rate)
    total = n + seconds(0.3, rate)
    raw, b = [], 0.0
    for _ in range(total):
        b = (b + rng.uniform(-1.0, 1.0) * 0.08) * 0.985
        raw.append(b * 3 + ((rng.random() - 0.5) * 0.9 if rng.random() < 0.004 else 0.0))
    raw = bandpass(raw, 700, 0.7, rate)
    x = seconds(0.3, rate)
    loop = raw[:n]
    for i in range(x):
        w = i / x
        loop[i] = raw[n + i] * (1 - w) + loop[i] * w
    return normalise(loop, 0.5)


# ---------- French press ----------
# A small glass press on the table: the words pouring in and out are soft rushes of band-passed noise
# gliding up or down, as the prototype's WebAudio bursts, with a glassy tink as the mesh lands and
# small glugs as the summary pours. Built with the soft toolkit.

def press_envelope(n, rate, dur):
    """The prototype's burst envelope: up from silence over min(20 ms, dur / 3), exponentially, and down again by dur."""
    out, up = [], min(0.02, dur / 3)
    for i in range(n):
        t = i / rate
        if t < up:
            out.append(0.0001 * (1 / 0.0001) ** (t / up))
        elif t < dur:
            out.append(0.0001 ** ((t - up) / (dur - up)))
        else:
            out.append(0.0)
    return out


def press_burst(rng, rate, f0, q, dur, f1=None):
    """One of the prototype's bursts: noise through a band-pass at f0 (gliding to f1), in its envelope."""
    n = seconds(dur + 0.02, rate)
    signal = noise(n, rng)
    shaped = sweep_bandpass(signal, f0, f1, q, dur, rate) if f1 else bandpass(signal, f0, q, rate)
    return mul(shaped, press_envelope(n, rate, dur))


def press_tone(rate, f0, f1, dur):
    """The prototype's tone(): a sine gliding exponentially from f0 to f1, falling away over dur."""
    n = seconds(dur + 0.02, rate)
    out, phase = [], 0.0
    for i in range(n):
        t = min(1.0, i / (dur * rate))
        phase += 2 * math.pi * f0 * (f1 / f0) ** t / rate
        out.append(math.sin(phase) * (0.0001 ** t if i < dur * rate else 0.0))
    return out


def press_pour(rng, rate):
    """The words pouring into the press: a soft rush of paper and water rising from 500 to 1700 Hz."""
    rush = press_burst(rng, rate, 500, 1.4, 1.1, 1700)
    return soft_finish(soft_room(soft_tilt(rush, rate, 3000), rate, 0.1), rate, 0.5, 0.01, 0.06)


def press_rise(rng, rate):
    """The grounds stirring up and the words pouring out: the same rush, falling from 1700 to 520 Hz."""
    rush = press_burst(rng, rate, 1700, 1.4, 1.0, 520)
    return soft_finish(soft_room(soft_tilt(rush, rate, 3000), rate, 0.1), rate, 0.45, 0.01, 0.06)


def press_tick(rng, rate):
    """A few words landing in the glass: a tiny, bright tick of 20 ms."""
    tick = press_burst(rng, rate, 5600, 3.0, 0.02)
    return soft_finish(soft_room(soft_tilt(tick, rate, 6000), rate, 0.08), rate, 0.2, 0.002, 0.006)


def press_tink(rng, rate):
    """The mesh reaching the bottom: a small glassy tink and a soft knock of the plunger."""
    track = mix(scale(press_tone(rate, 2650, 2630, 0.3), 0.05), scale(press_tone(rate, 3980, 3960, 0.18), 0.025))
    n = seconds(0.11, rate)
    thud = mul(lowpass(lowpass(noise(n, rng), 260, rate), 260, rate), press_envelope(n, rate, 0.09))
    track = mix(track, scale(normalise(thud, 1.0), 0.1))
    return soft_finish(soft_room(soft_tilt(track, rate, 4200), rate, 0.12), rate, SOFT_PEAK, 0.004, 0.05)


def press_glug(rng, rate):
    """The summary pouring from the spout: a little glug, a tone rising 150 to 240 Hz with a wet grain."""
    tone = press_tone(rate, 150, 240, 0.08)
    grain = press_burst(rng, rate, 700, 4.0, 0.06)
    track = mix(scale(tone, 0.1), scale(normalise(grain, 1.0), 0.05))
    return soft_finish(soft_room(soft_tilt(track, rate, 3000), rate, 0.1), rate, 0.5, 0.004, 0.02)


def press_lift(rng, rate):
    """The plunger starting up: a short breath rising from 900 to 2200 Hz."""
    breath = press_burst(rng, rate, 900, 2.0, 0.25, 2200)
    return soft_finish(soft_room(soft_tilt(breath, rate, 3200), rate, 0.1), rate, 0.3, 0.008, 0.04)


def press_hiss(rng, rate):
    """The mesh moving through the coffee, looped: noise low-passed at 520 Hz, its ends crossfaded so it loops."""
    n, x = seconds(2.0, rate), seconds(0.2, rate)
    hiss = soft_tilt(bandpass(noise(n + x, rng), 260, 0.4, rate), rate, 520)
    loop = hiss[x:n]
    for i in range(x):
        a = i / x
        loop[i] = loop[i] * a + hiss[n + i] * (1 - a)
    return normalise(loop, 0.5)
# ---------- Photocopier ----------

def ramp_down(n, rate, gain, dur):
    """WebAudio's exponentialRampToValueAtTime(.0001, dur) from gain: the prototype's every burst and tone."""
    k = math.log(0.0001 / gain)
    m = max(1, seconds(dur, rate))
    return [gain * math.exp(k * min(1.0, i / m)) if i < m else 0.0 for i in range(n)]


def burst(rng, rate, n, freq, q, dur, gain, kind="bandpass"):
    """The prototype's burst(): noise through a filter, ramped down over dur."""
    raw = noise(n, rng)
    if kind == "lowpass":
        sig = lowpass(lowpass(raw, freq, rate), freq, rate)
    elif kind == "highpass":
        sig = highpass(raw, freq, rate)
    else:
        sig = bandpass(raw, freq, q, rate)
    return mul(sig, ramp_down(n, rate, gain, dur))


def glide_tone(rate, n, f0, f1, dur, gain, saw=False):
    """The prototype's tone(): a sine (or a soft triangle) gliding exponentially from f0 to f1, ramped down."""
    out, ph = [], 0.0
    m = max(1, seconds(dur, rate))
    env = ramp_down(n, rate, gain, dur)
    for i in range(n):
        f = f0 * (f1 / f0) ** min(1.0, i / m)
        ph += 2 * math.pi * f / rate
        v = (2 / math.pi) * math.asin(math.sin(ph)) if saw else math.sin(ph)
        out.append(v * env[i])
    return out


def motor(rng, rate, n, dur, gain):
    """The copier's motor: a low filtered rumble with a faint 96 Hz buzz under it, in and out on short ramps."""
    def env(v):
        e = []
        for i in range(n):
            t = i / rate
            if t < 0.08:
                e.append(0.0001 * (v / 0.0001) ** (t / 0.08))
            elif t < max(0.1, dur - 0.14):
                e.append(v)
            elif t < dur:
                u = (t - max(0.1, dur - 0.14)) / (dur - max(0.1, dur - 0.14))
                e.append(v * (0.0001 / v) ** u)
            else:
                e.append(0.0)
        return e
    rumble = mul(lowpass(lowpass(noise(n, rng), 260, rate), 260, rate), env(gain))
    buzz = []
    for i in range(n):
        x = (i * 96 / rate) % 1.0
        buzz.append(2 * x - 1)
    buzz = mul(lowpass(lowpass(buzz, 340, rate), 340, rate), env(gain * 0.22))
    return mix(scale(rumble, 3.0), buzz)


def copier_clip(signal, rate, peak):
    return soft_finish(soft_room(soft_tilt(signal, rate, 3400), rate, 0.08), rate, peak, 0.003, 0.02)


def copier_rise(rng, rate):
    """The copier rising into view: a low, soft push of air."""
    n = seconds(0.32, rate)
    return copier_clip(burst(rng, rate, n, 320, 0.8, 0.28, 0.05, "lowpass"), rate, 0.22)


def copier_lidup(rng, rate):
    """The lid lifting on its hinge: a small plastic scuff and a short rising creak."""
    n = seconds(0.18, rate)
    return copier_clip(mix(burst(rng, rate, n, 900, 2, 0.12, 0.05), glide_tone(rate, n, 170, 230, 0.14, 0.02, saw=True)), rate, 0.16)


def copier_thunk(rng, rate):
    """The lid shutting on the glass: a dull plastic thunk, a knock and a faint click of the latch."""
    n = seconds(0.2, rate)
    body = glide_tone(rate, n, 110, 68, 0.15, 0.22)
    knock = burst(rng, rate, n, 520, 0.9, 0.09, 0.24, "lowpass")
    click = burst(rng, rate, n, 2300, 3, 0.03, 0.06)
    return copier_clip(mix(body, knock, click), rate, 0.56)


def copier_slap(rng, rate):
    """The card landing face down on the glass: a light slap of card stock."""
    n = seconds(0.09, rate)
    return copier_clip(mix(burst(rng, rate, n, 1500, 1.4, 0.06, 0.12), burst(rng, rate, n, 420, 1, 0.05, 0.08, "lowpass")), rate, 0.3)


def copier_beep(rng, rate):
    """Start pressed: one short, quiet beep at G6."""
    n = seconds(0.11, rate)
    return copier_clip(glide_tone(rate, n, 1568, 1568, 0.09, 0.06), rate, 0.12)


def copier_hum(rng, rate):
    """The scan: the motor running for 1.2 s, with the lamp's faint hiss over it."""
    n = seconds(1.26, rate)
    hiss = [0.0] * n
    place(hiss, burst(rng, rate, n, 2600, 0.7, 1.08, 0.018), seconds(0.05, rate))
    return copier_clip(mix(motor(rng, rate, n, 1.2, 0.12), hiss), rate, 0.3)


def copier_paper(rng, rate):
    """The copy sliding out of the slot: a dry paper hiss, a brighter one after it."""
    n = seconds(0.48, rate)
    second = [0.0] * n
    place(second, burst(rng, rate, n, 5200, 0.8, 0.3, 0.03, "highpass"), seconds(0.12, rate))
    return copier_clip(mix(burst(rng, rate, n, 2800, 0.6, 0.45, 0.06, "highpass"), second), rate, 0.18)


def copier_feed(rng, rate):
    """The rollers taking a copy back in: the motor for .9 s and the paper hissing through."""
    n = seconds(0.96, rate)
    hiss = [0.0] * n
    place(hiss, burst(rng, rate, n, 2600, 0.6, 0.7, 0.05, "highpass"), seconds(0.1, rate))
    return copier_clip(mix(motor(rng, rate, n, 0.9, 0.09), hiss), rate, 0.28)


def copier_lift(rng, rate):
    """A card lifted off the list or the glass: a tiny brush of air."""
    n = seconds(0.12, rate)
    return copier_clip(burst(rng, rate, n, 3200, 1, 0.1, 0.03, "highpass"), rate, 0.09)


def copier_settle(rng, rate):
    """A card settling into its place: a small, soft tap."""
    n = seconds(0.08, rate)
    return copier_clip(mix(burst(rng, rate, n, 1800, 1.2, 0.05, 0.07), burst(rng, rate, n, 600, 1, 0.04, 0.05, "lowpass")), rate, 0.22)


def copier_tick(rng, rate):
    """The menu opening: a tiny tick."""
    n = seconds(0.04, rate)
    return copier_clip(burst(rng, rate, n, 3200, 4, 0.02, 0.06), rate, 0.1)
# ---------- Pigeonhole rack ----------

def swept_bandpass(signal, f0, f1, q, rate):
    """An RBJ band-pass whose centre glides exponentially from f0 to f1 over the signal."""
    out, x1, x2, y1, y2, n = [], 0.0, 0.0, 0.0, 0.0, max(1, len(signal) - 1)
    for i, x in enumerate(signal):
        w = 2 * math.pi * f0 * (f1 / f0) ** (i / n) / rate
        alpha = math.sin(w) / (2 * q)
        a0, a1, a2 = 1 + alpha, -2 * math.cos(w), 1 - alpha
        y = (alpha * x - alpha * x2 - a1 * y1 - a2 * y2) / a0
        x2, x1, y2, y1 = x1, x, y1, y
        out.append(y)
    return out


def pigeonhole_lift(rng, rate):
    """A message lifted off the list: a short breath of air off the paper."""
    n = seconds(0.08, rate)
    env = [math.sin(math.pi * i / n) ** 2 for i in range(n)]
    air = mul(bandpass(highpass(noise(n, rng), 1800, rate), 3000, 0.9, rate), env)
    return soft_finish(soft_room(soft_tilt(air, rate, 3600), rate, 0.10), rate, 0.14, 0.006, 0.01)


def pigeonhole_fold(rng, rate):
    """The letter folding in thirds: two soft paper creases, the second a little lower."""
    track = [0.0] * seconds(0.12, rate)
    n = seconds(0.05, rate)
    place(track, soft_mode(rng, n, rate, 2300, 2.2, 0.008, attack=0.003), 0)
    place(track, scale(soft_mode(rng, n, rate, 1600, 2.2, 0.01, attack=0.003), 0.8), seconds(0.045, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 3000), rate, 0.10), rate, 0.22, 0.003, 0.02)


def pigeonhole_slide(rng, rate):
    """A letter sliding into a cubby over oak: paper on wood, its band falling as it goes in."""
    n = seconds(0.24, rate)
    env = soft_env(n, rate, 0.02, 0.08)
    hiss = mul(swept_bandpass(lowpass(noise(n, rng), 4000, rate), 2200, 900, 0.9, rate), env)
    return soft_finish(soft_room(soft_tilt(hiss, rate, 3000), rate, 0.10), rate, 0.24, 0.01, 0.04)


def pigeonhole_tock(rng, rate):
    """The letter coming to rest in its cubby: a muffled knock on oak and its low wooden note."""
    n = seconds(0.16, rate)
    knock = mul(lowpass(noise(n, rng), 650, rate), soft_env(n, rate, 0.003, 0.018))
    body = soft_mode(rng, n, rate, 210, 4.0, 0.04, attack=0.004)
    return soft_finish(soft_room(soft_tilt(mix(knock, scale(body, 0.7)), rate, 2400), rate, 0.12), rate, 0.5, 0.004, 0.03)


def pigeonhole_rack(rng, rate):
    """The rack sliding up from below: a low rumble of a wooden cabinet on its runners."""
    n = seconds(0.32, rate)
    rumble = mul(lowpass(lowpass(noise(n, rng), 320, rate), 260, rate), soft_env(n, rate, 0.04, 0.12))
    hum = mul(chirp(n, rate, 95, 72, 0.28, 0.12), soft_env(n, rate, 0.03, 0.12))
    return soft_finish(soft_room(mix(rumble, scale(hum, 0.2)), rate, 0.12), rate, 0.36, 0.02, 0.06)


def pigeonhole_tick(rng, rate):
    """A cubby lighting up under the letter: a tiny bright tick, a fingernail on the brass plate."""
    n = seconds(0.04, rate)
    tick = soft_mode(rng, n, rate, 3400, 5.0, 0.004, attack=0.002)
    return soft_finish(soft_room(soft_tilt(tick, rate, 4200), rate, 0.08), rate, 0.07, 0.002, 0.008)
# ---------- CRT picture-in-picture ----------
# An old portable TV, from the prototype's WebAudio: oscillators and noise bursts whose gain falls
# exponentially to nothing over each one's length, as `exponentialRampToValueAtTime(.0001, …)`.


def crt_ramp(n, rate, gain, dur, start=0.0):
    """A gain set at start and ramped exponentially down to .0001 over dur seconds, then silent."""
    s0, m = seconds(start, rate), seconds(dur, rate)
    return [gain * (0.0001 / gain) ** ((i - s0) / m) if s0 <= i < s0 + m else 0.0 for i in range(n)]


def crt_tone(n, rate, f0, f1, dur, gain, shape="sine", start=0.0):
    """An oscillator gliding exponentially from f0 to f1 over dur, under its falling gain."""
    out, phase, s0, m = [0.0] * n, 0.0, seconds(start, rate), seconds(dur, rate)
    env = crt_ramp(n, rate, gain, dur, start)
    for i in range(s0, min(n, s0 + m)):
        f = f0 * (f1 / f0) ** ((i - s0) / m)
        phase += f / rate
        p = phase % 1.0
        v = math.sin(2 * math.pi * p) if shape == "sine" else 4 * abs(p - 0.5) - 1
        out[i] = v * env[i]
    return out


def crt_burst(rng, n, rate, freq, q, dur, gain, kind="bandpass", start=0.0):
    """Filtered noise under a falling gain, as the prototype's burst()."""
    src = noise(n, rng)
    if kind == "lowpass":
        shaped = lowpass(lowpass(src, freq, rate), freq, rate)
    elif kind == "highpass":
        shaped = highpass(highpass(src, freq, rate), freq, rate)
    else:
        shaped = bandpass(src, freq, q, rate)
    return mul(shaped, crt_ramp(n, rate, gain, dur, start))


def crt_off(rng, rate):
    """The tube switching off: the flyback whine cutting out and the soft thump of it letting go."""
    n = seconds(0.26, rate)
    hit = mix(
        crt_tone(n, rate, 7800, 7600, 0.16, 0.012),
        crt_tone(n, rate, 150, 42, 0.22, 0.16),
        crt_burst(rng, n, rate, 420, 0.8, 0.09, 0.22, "lowpass"),
    )
    return soft_finish(soft_room(hit, rate, 0.1), rate, 0.5, 0.003, 0.03)


def crt_fly(rng, rate):
    """The dot in flight: a soft band of air and a faint rising tone."""
    n = seconds(0.36, rate)
    air = mix(crt_burst(rng, n, rate, 1600, 1.2, 0.34, 0.035), crt_tone(n, rate, 900, 1400, 0.3, 0.008))
    return soft_finish(soft_room(soft_tilt(air, rate, 3600), rate, 0.1), rate, 0.2, 0.01, 0.04)


def crt_on(rng, rate):
    """The set warming up: a crackle of static, the low hum of it coming on and a small tick."""
    n = seconds(0.34, rate)
    warm = mix(
        crt_burst(rng, n, rate, 4200, 0.6, 0.26, 0.09, "highpass"),
        crt_tone(n, rate, 118, 122, 0.32, 0.05, "triangle"),
        crt_burst(rng, n, rate, 900, 2.0, 0.05, 0.08, start=0.02),
    )
    return soft_finish(soft_room(warm, rate, 0.1), rate, 0.36, 0.003, 0.03)
# ---------- Rubber band ----------

def band_tone(rate, f0, f1, dur, kind="triangle", vib=0.0):
    """The prototype's tone(): a pitch gliding from f0 to f1 (exponentially) over dur, a 6 ms rise and an
    exponential fall, through a 1.8 kHz low-pass; vib wobbles the pitch by 4 % at that rate, as a band does."""
    n = seconds(dur + 0.02, rate)
    out, phase = [], 0.0
    for i in range(n):
        t = i / rate
        f = f0 * (f1 / f0) ** min(1.0, t / dur)
        if vib:
            f += f0 * 0.04 * math.sin(2 * math.pi * vib * t)
        phase += f / rate
        x = phase % 1.0
        v = 4 * abs(x - 0.5) - 1 if kind == "triangle" else math.sin(2 * math.pi * phase)
        env = (t / 0.006) if t < 0.006 else math.exp(-(t - 0.006) / (dur / 9.2))
        out.append(v * env)
    return lowpass(out, 1800, rate)


def band_burst(rng, rate, freq, q, dur, kind="bandpass"):
    """The prototype's burst(): noise through a filter, falling to nothing over dur."""
    n = seconds(dur + 0.02, rate)
    src = noise(n, rng)
    if kind == "highpass":
        src = highpass(src, freq, rate)
    elif kind == "lowpass":
        src = lowpass(lowpass(src, freq, rate), freq, rate)
    else:
        src = bandpass(src, freq, q, rate)
    return mul(src, soft_env(n, rate, 0.003, dur / 9.2))


def band_mix(*parts):
    """Mixes (gain, track) pairs, laid from the start."""
    n = max(len(t) for _, t in parts)
    out = [0.0] * n
    for g, t in parts:
        for i, x in enumerate(t):
            out[i] += g * x
    return out


def band_clips(rng, rate):
    """The rubber band's clips, from the prototype's snd() recipes, softened like the rest."""
    clips = {
        # A soft whoosh off the field and a small rising chirp.
        "band_send": (band_mix((0.05, band_burst(rng, rate, 1800, 0.8, 0.14, "highpass")), (0.035, band_tone(rate, 620, 880, 0.09))), 0.22),
        # The finger taking hold of the latex: a dull pat.
        "band_grab": (band_burst(rng, rate, 500, 1.5, 0.05, "lowpass"), 0.3),
        # Pulled far enough: a short low creak and a tick of stretched rubber.
        "band_taut": (band_mix((0.05, band_tone(rate, 210, 230, 0.12)), (0.04, band_burst(rng, rate, 2600, 6, 0.03))), 0.22),
        # Let go short: the band boings back, wobbling.
        "band_boing": (band_tone(rate, 150, 120, 0.44, vib=22), 0.4),
        # Yanked home: a thump, a snap and a falling twang.
        "band_yank": (band_mix((0.3, band_burst(rng, rate, 260, 1, 0.09, "lowpass")), (0.14, band_burst(rng, rate, 1400, 2, 0.05)), (0.07, band_tone(rate, 260, 90, 0.16))), SOFT_PEAK),
        # The bubble bursting into its letters: a short airy pop.
        "band_burst": (band_burst(rng, rate, 3200, 0.9, 0.12, "highpass"), 0.24),
        # A letter landing in the field.
        "band_tick": (band_burst(rng, rate, 2400, 4, 0.025), 0.2),
        # The window ran out: a snap and a wobbling twang that falls.
        "band_twang": (band_mix((0.18, band_burst(rng, rate, 3000, 3, 0.03)), (0.1, band_tone(rate, 330, 170, 0.42, vib=26)), (0.05, band_tone(rate, 165, 120, 0.3, "sine"))), 0.45),
    }
    return {name: soft_finish(soft_room(soft_tilt(clip, rate, 3000), rate, 0.1), rate, peak, 0.004, 0.03)
            for name, (clip, peak) in clips.items()}
# ---------- Coin sorter ----------
# Small coins in a chrome tray heard close by: a nickel ring as one lands in its tube, dry metal
# ticks over the slots and a rattle in the funnel, a felt pat as a row tips, and a soft card knock
# as one opens back onto its line. Built with the soft toolkit.


def coin_clink(rng, rate):
    """A coin landing on the others in a tube: a small tick and a bright, short nickel ring."""
    n = seconds(0.26, rate)
    tick = mul(bandpass(noise(n, rng), 5200, 4.0, rate), soft_env(n, rate, 0.002, 0.007))
    ring = mix(soft_mode(rng, n, rate, 4300, 60.0, 0.08, attack=0.003), scale(soft_mode(rng, n, rate, 6900, 50.0, 0.045, attack=0.003), 0.45))
    after = [0.0] * n
    place(after, scale(mul(bandpass(noise(n, rng), 4800, 6.0, rate), soft_env(n, rate, 0.002, 0.005)), 0.3), seconds(0.05, rate))
    hit = mix(scale(tick, 0.8), scale(ring, 0.9), after)
    return soft_finish(soft_room(soft_tilt(hit, rate, 5200), rate, 0.12), rate, 0.42, 0.003, 0.05)


def coin_rattle(rng, rate):
    """A coin dropping into the funnel heap: two quick metal ticks against the others and a faint ring."""
    n = seconds(0.11, rate)
    a = mul(bandpass(noise(n, rng), 3000, 5.0, rate), soft_env(n, rate, 0.002, 0.01))
    b = [0.0] * n
    place(b, scale(mul(bandpass(noise(n, rng), 3600, 6.0, rate), soft_env(n, rate, 0.002, 0.007)), 0.6), seconds(0.035, rate))
    ring = soft_mode(rng, n, rate, 3100, 40.0, 0.03, attack=0.003)
    return soft_finish(soft_room(soft_tilt(mix(a, b, scale(ring, 0.3)), rate, 4200), rate, 0.1), rate, 0.3, 0.003, 0.03)


def coin_tick(rng, rate):
    """A coin rolling over a slot too small for it: a tiny dry tick off the rail."""
    n = seconds(0.04, rate)
    tick = mul(bandpass(noise(n, rng), 2600, 8.0, rate), soft_env(n, rate, 0.0015, 0.005))
    return soft_finish(soft_room(soft_tilt(tick, rate, 4000), rate, 0.08), rate, 0.16, 0.002, 0.015)


def coin_tip(rng, rate):
    """A row tipping up on its edge: a soft, low pat."""
    n = seconds(0.09, rate)
    pat = mul(lowpass(noise(n, rng), 900, rate), soft_env(n, rate, 0.004, 0.02))
    return soft_finish(soft_room(soft_tilt(pat, rate, 2000), rate, 0.08), rate, 0.14, 0.004, 0.03)


def coin_out(rng, rate):
    """A coin slipping out of the bottom of its tube: a short brush of metal on metal."""
    n = seconds(0.06, rate)
    brush = mul(bandpass(noise(n, rng), 2200, 3.0, rate), soft_env(n, rate, 0.003, 0.01))
    return soft_finish(soft_room(soft_tilt(brush, rate, 3600), rate, 0.08), rate, 0.14, 0.003, 0.02)


def coin_thunk(rng, rate):
    """A row opening back onto its line: a muffled card knock with a light tap on top."""
    n = seconds(0.14, rate)
    knock = mul(lowpass(lowpass(noise(n, rng), 320, rate), 320, rate), soft_env(n, rate, 0.004, 0.03))
    tap = mul(bandpass(noise(n, rng), 1700, 2.0, rate), soft_env(n, rate, 0.002, 0.006))
    return soft_finish(soft_room(soft_tilt(mix(knock, scale(tap, 0.15)), rate, 2400), rate, 0.1), rate, SOFT_PEAK, 0.004, 0.04)
# ---------- Decoder ring ----------

def decoder_tick(rng, rate):
    """A letter of the brass dial passing the pointer: a tiny, bright ratchet tick with a faint ring."""
    n = seconds(0.04, rate)
    tick = mul(bandpass(noise(n, rng), 4200, 6, rate), soft_env(n, rate, 0.002, 0.006))
    ring = scale(soft_mode(rng, n, rate, 2900, 30, 0.012, attack=0.002), 0.25)
    return soft_finish(soft_room(soft_tilt(mix(tick, ring), rate, 5200), rate, 0.08), rate, 0.2, 0.002, 0.01)


def decoder_settle(rng, rate):
    """A letter clicking down into its slot: a soft card-reel click."""
    n = seconds(0.04, rate)
    click = mul(bandpass(noise(n, rng), 3000, 4, rate), soft_env(n, rate, 0.002, 0.007))
    return soft_finish(soft_room(soft_tilt(click, rate, 4800), rate, 0.08), rate, 0.16, 0.002, 0.01)


def decoder_done(rng, rate):
    """Every letter in English: a small brass chime, two partials over a soft click, never a pure tone."""
    track = [0.0] * seconds(0.6, rate)
    n = seconds(0.55, rate)
    place(track, mix(soft_mode(rng, n, rate, 1568, 60, 0.16, 0.004), scale(damped_sine(n, rate, 1564, 0.14), 0.04)), 0)
    place(track, scale(soft_mode(rng, n, rate, 2349, 60, 0.11, 0.004), 0.5), seconds(0.01, rate))
    m = seconds(0.04, rate)
    place(track, scale(mul(bandpass(noise(m, rng), 3000, 3, rate), soft_env(m, rate, 0.002, 0.008)), 0.6), 0)
    return soft_finish(soft_room(soft_tilt(track, rate, 4200), rate, 0.12), rate, 0.36, 0.004, 0.08)


def decoder_back(rng, rate):
    """Back in Spanish: one lower brass note over a soft click."""
    track = [0.0] * seconds(0.42, rate)
    n = seconds(0.4, rate)
    place(track, mix(soft_mode(rng, n, rate, 1175, 60, 0.11, 0.004), scale(damped_sine(n, rate, 1172, 0.1), 0.04)), 0)
    m = seconds(0.04, rate)
    place(track, scale(mul(bandpass(noise(m, rng), 2400, 3, rate), soft_env(m, rate, 0.002, 0.008)), 0.6), 0)
    return soft_finish(soft_room(soft_tilt(track, rate, 3800), rate, 0.12), rate, 0.3, 0.004, 0.06)


# ---------- Spider refresh ----------

def spider_tone(rate, f0, f1, dur, decay, triangle=False):
    """The prototype's tone(): a pitch glide from f0 to f1 over dur, a little odd harmonic for a triangle."""
    n = seconds(dur + 0.05, rate)
    body = chirp(n, rate, f0, f1, dur, decay)
    if triangle:
        body = mix(body, scale(chirp(n, rate, f0 * 3, f1 * 3, dur, decay * 0.6), 0.11))
    return mul(body, soft_env(n, rate, 0.008, decay))


def spider_steps(rng, rate, count, span):
    """Tiny feet: soft high ticks, each 2.3 to 3 kHz, spread over span seconds."""
    track = [0.0] * seconds(span + 0.06, rate)
    for i in range(count):
        f = 2300 + rng.random() * 700
        n = seconds(0.03, rate)
        tick = mix(damped_sine(n, rate, f, 0.006), scale(mul(bandpass(noise(n, rng), f, 5, rate), soft_env(n, rate, 0.001, 0.004)), 0.5))
        place(track, scale(tick, 0.7 + rng.random() * 0.3), seconds((i + rng.random() * 0.6) * span / count, rate))
    return track


def spider_arm(rng, rate):
    """Pulled past the threshold, its eyes go wide: a small rising tick."""
    return soft_finish(soft_room(soft_tilt(spider_tone(rate, 1180, 1460, 0.03, 0.03, True), rate, 5200), rate, 0.06), rate, 0.22, 0.002, 0.02)


def spider_disarm(rng, rate):
    """Back above the threshold: the same tick, falling and quieter."""
    return soft_finish(soft_room(soft_tilt(spider_tone(rate, 900, 760, 0.03, 0.03, True), rate, 4800), rate, 0.06), rate, 0.14, 0.002, 0.02)


def spider_patter(rng, rate):
    """It peeks out or scurries home: six tiny steps over half a second."""
    return soft_finish(soft_room(soft_tilt(spider_steps(rng, rate, 6, 0.55), rate, 5200), rate, 0.08), rate, 0.2, 0.002, 0.03)


def spider_climb(rng, rate):
    """It climbs its thread with the posts: a long run of tiny steps."""
    return soft_finish(soft_room(soft_tilt(spider_steps(rng, rate, 20, 1.95), rate, 5200), rate, 0.08), rate, 0.18, 0.002, 0.05)


def spider_spin(rng, rate):
    """It spins its ball of silk: four soft high whispers."""
    track = [0.0] * seconds(0.95, rate)
    for i in range(4):
        n = seconds(0.2, rate)
        whisper = mul(bandpass(noise(n, rng), 5600, 3, rate), soft_env(n, rate, 0.06, 0.05))
        place(track, whisper, seconds(i * 0.24, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 6200), rate, 0.1), rate, 0.16, 0.01, 0.06)


def spider_catch(rng, rate):
    """The ball opens into the new posts: a soft low pluck and its octave."""
    track = mix(spider_tone(rate, 392, 389, 0.45, 0.18, True), scale(spider_tone(rate, 784, 780, 0.3, 0.12), 0.35))
    return soft_finish(soft_room(soft_tilt(track, rate, 3600), rate, 0.12), rate, 0.3, 0.006, 0.08)


def spider_settle(rng, rate):
    """It docks and the posts settle: two warm notes, the second a beat later."""
    track = [0.0] * seconds(0.75, rate)
    place(track, spider_tone(rate, 659, 657, 0.5, 0.2), 0)
    place(track, scale(spider_tone(rate, 988, 985, 0.55, 0.2), 0.66), seconds(0.1, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 3800), rate, 0.12), rate, 0.26, 0.006, 0.08)


def spider_empty(rng, rate):
    """Nothing new: two small falling notes."""
    track = [0.0] * seconds(0.5, rate)
    place(track, spider_tone(rate, 440, 400, 0.2, 0.1), 0)
    place(track, scale(spider_tone(rate, 392, 350, 0.26, 0.12), 0.8), seconds(0.16, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 3400), rate, 0.1), rate, 0.22, 0.006, 0.06)
# ---------- Grave undo ----------
# A moonlit graveyard in a snackbar, heard close and soft: a dry tick as the swipe arms, a hushed
# whoosh as the row flies off, a muffled thud into the soil, a crumble of dirt and a faint low "ooo"
# as the hand comes up, and two knuckle clicks and a soft lift as it hands the task back. The
# prototype's WebAudio shots: filtered noise whose cutoff glides, and gliding sines, through the
# soft toolkit.


def grave_shot(rng, rate, mode, f0, f1, gain, attack, dur, q=0.7, delay=0.0):
    """The prototype's noiseShot(): noise through a filter gliding from f0 to f1 (exponentially) over
    dur, with an exponential rise to gain over attack and a fall to nothing at dur."""
    n = seconds(delay + dur + 0.05, rate)
    src = noise(n, rng)
    low = band = 0.0
    out = []
    for i, x in enumerate(src):
        t = i / rate - delay
        if t < 0:
            out.append(0.0)
            continue
        f = f0 * (f1 / f0) ** min(1.0, t / dur)
        k = 2 * math.sin(math.pi * min(f, rate / 6) / rate)
        high = x - low - band / q
        band += k * high
        low += k * band
        v = low if mode == "lowpass" else band
        if t < attack:
            env = 0.0001 * (gain / 0.0001) ** (t / attack)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - attack) / (dur - attack))
        else:
            env = 0.0
        out.append(v * env)
    return out


def grave_tone(rate, f0, f1, gain, attack, dur, delay=0.0, vib=0.0):
    """The prototype's tone(): a sine gliding from f0 to f1 over dur, a vib Hz-deep wobble at 5 Hz,
    rising to gain over attack and falling to nothing at dur."""
    n = seconds(delay + dur + 0.05, rate)
    out, phase = [], 0.0
    for i in range(n):
        t = i / rate - delay
        if t < 0:
            out.append(0.0)
            continue
        f = f0 * (f1 / f0) ** min(1.0, t / dur) + vib * math.sin(2 * math.pi * 5 * t)
        phase += f / rate
        if t < attack:
            env = 0.0001 * (gain / 0.0001) ** (t / attack)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - attack) / (dur - attack))
        else:
            env = 0.0
        out.append(math.sin(2 * math.pi * phase) * env)
    return out


def grave_clips(rng, rate):
    """The grave's clips, from the prototype's sTick/sSwipe/sThud/sCrumble/sOoo/sClick/sLift."""
    crumble = band_mix(*[(1.0, grave_shot(rng, rate, "bandpass", 900 + rng.random() * 900, 600, 0.03 + rng.random() * 0.03, 0.003, 0.05 + rng.random() * 0.05, 2.5, i * 0.07 + rng.random() * 0.04)) for i in range(9)])
    clips = {
        # The swipe passing the line: a tiny dry tick.
        "grave_tick": (grave_shot(rng, rate, "bandpass", 3200, 2400, 0.035, 0.002, 0.03, 3), 0.16),
        # The row flying off: a hushed whoosh that darkens.
        "grave_swipe": (grave_shot(rng, rate, "lowpass", 1600, 300, 0.05, 0.04, 0.45), 0.2),
        # Into the soil: a muffled thud with a low body under it.
        "grave_thud": (band_mix((1.0, grave_shot(rng, rate, "lowpass", 320, 110, 0.14, 0.006, 0.3)), (1.0, grave_tone(rate, 88, 52, 0.09, 0.006, 0.32))), SOFT_PEAK),
        # The hand pushing up: dirt crumbling.
        "grave_crumble": (crumble, 0.22),
        # And under it, a faint low "ooo", a quarter second in.
        "grave_ooo": (band_mix((1.0, grave_tone(rate, 300, 270, 0.018, 0.35, 1.4, 0.25, 6)), (1.0, grave_tone(rate, 450, 405, 0.008, 0.4, 1.3, 0.3, 6))), 0.12),
        # Two knuckle clicks as the hand lets go.
        "grave_click": (band_mix((1.0, grave_shot(rng, rate, "bandpass", 2600, 2200, 0.06, 0.001, 0.025, 4)), (1.0, grave_shot(rng, rate, "bandpass", 3000, 2500, 0.05, 0.001, 0.025, 4, 0.075))), 0.2),
        # The task lifting home: a soft rising breath.
        "grave_lift": (grave_shot(rng, rate, "bandpass", 500, 2200, 0.025, 0.2, 0.7, 1.2), 0.14),
    }
    return {name: soft_finish(soft_room(soft_tilt(clip, rate, 3200), rate, 0.1), rate, peak, 0.002, 0.03)
            for name, (clip, peak) in clips.items()}
# ---------- Frost freeze card ----------
# A card freezing and thawing, heard close and small: a bright little chime as the switch flips,
# dry ticks as the ice grows, a glassy shimmer when it has set, a soft hiss of melt under the thumb,
# a drip off the card's edge, and a warm rising note when it is clear. The prototype's WebAudio:
# filtered noise and gliding tones, through the soft toolkit.


def frost_tone(rate, f0, f1, gain, dur, kind="sine", delay=0.0):
    """The prototype's tone(): a sine or triangle gliding from f0 to f1 over dur, rising to gain in
    6 ms and falling to nothing at dur."""
    n = seconds(delay + dur + 0.03, rate)
    out, phase = [], 0.0
    for i in range(n):
        t = i / rate - delay
        if t < 0:
            out.append(0.0)
            continue
        f = f0 * (f1 / f0) ** min(1.0, t / dur)
        phase += f / rate
        if t < 0.006:
            env = 0.0001 * (gain / 0.0001) ** (t / 0.006)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - 0.006) / (dur - 0.006))
        else:
            env = 0.0
        p = phase % 1.0
        wave = math.sin(2 * math.pi * phase) if kind == "sine" else 4 * abs(p - 0.5) - 1
        out.append(wave * env)
    return out


def frost_clips(rng, rate):
    """The card's clips, from the prototype's snd('freeze'|'set'|'thawed'|'drip'), crackle() and hiss()."""
    clips = {
        "frost_freeze": (frost_tone(rate, 1800, 1500, 0.015, 0.12, "triangle"), 0.18),
        "frost_tick": (grave_shot(rng, rate, "bandpass", 5000, 5000, 0.03, 0.001, 0.02, 1.2), 0.12),
        "frost_drip": (frost_tone(rate, 1100, 2090, 0.05, 0.07), 0.2),
        "frost_set": (band_mix((1.0, frost_tone(rate, 2400, 2300, 0.012, 0.5, "triangle")), (0.66, frost_tone(rate, 3200, 3150, 0.008, 0.45, "triangle", 0.05))), 0.16),
        "frost_thawed": (frost_tone(rate, 520, 640, 0.03, 0.18), 0.22),
    }
    out = {name: soft_finish(soft_room(soft_tilt(clip, rate, 4200), rate, 0.08), rate, peak, 0.002, 0.02)
           for name, (clip, peak) in clips.items()}
    return out


def frost_hiss(rng, rate):
    """The melt under the thumb: noise through the prototype's 900 Hz low-pass, a seamless loop whose
    end is cross-faded into its start; the app sets its volume as the thaw goes."""
    n = seconds(1.4, rate)
    x = seconds(0.2, rate)
    raw = lowpass(noise(n + x, rng), 900, rate)
    loop = raw[:n]
    for i in range(x):
        w = i / x
        loop[i] = raw[n + i] * (1 - w) + loop[i] * w
    return normalise(loop, 0.3)

# ---------- Hold it to the light ----------
# A message lifted to the window: a soft paper pick and a small tick as it leaves the chat, a breath
# of paper rising, a warm two-note glow when the light comes through, and a hush as it settles back.
# The prototype's WebAudio: band-passed noise and gliding tones, each rising exponentially over a
# fraction of its length and falling to nothing by its end, through the soft toolkit.


def watermark_tone(rate, f0, f1, gain, dur, kind="sine", delay=0.0):
    """The prototype's tone(): a sine or triangle gliding from f0 to f1 over dur, rising to gain over
    a quarter of it and falling to nothing at dur."""
    n = seconds(delay + dur + 0.03, rate)
    attack = dur * 0.25
    out, phase = [], 0.0
    for i in range(n):
        t = i / rate - delay
        if t < 0:
            out.append(0.0)
            continue
        f = f0 * (f1 / f0) ** min(1.0, t / dur)
        phase += f / rate
        if t < attack:
            env = 0.0001 * (gain / 0.0001) ** (t / attack)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - attack) / (dur - attack))
        else:
            env = 0.0
        p = phase % 1.0
        wave = math.sin(2 * math.pi * phase) if kind == "sine" else 4 * abs(p - 0.5) - 1
        out.append(wave * env)
    return out


def watermark_noise(rng, rate, freq, gain, dur, q, delay=0.0):
    """The prototype's noise(): noise band-passed at freq, rising to gain over 30 % of dur and
    falling to nothing at dur."""
    return grave_shot(rng, rate, "bandpass", freq, freq, gain, dur * 0.3, dur, q, delay)


def watermark_clips(rng, rate):
    """The message's clips, from the prototype's snd('pick'|'lift'|'glow'|'lower'), at its levels
    against each other."""
    clips = {
        "watermark_pick": (band_mix((1.0, watermark_noise(rng, rate, 3200, 0.02, 0.16, 1.2)), (1.0, watermark_tone(rate, 520, 540, 0.012, 0.08))), 0.2),
        "watermark_lift": (band_mix((1.0, watermark_noise(rng, rate, 2400, 0.018, 0.5, 0.6)), (1.0, watermark_noise(rng, rate, 5200, 0.008, 0.35, 1.0, 0.08))), 0.18),
        "watermark_glow": (band_mix((1.0, watermark_tone(rate, 659, 661, 0.010, 1.4, "triangle")), (1.0, watermark_tone(rate, 988, 990, 0.006, 1.6, "sine", 0.05))), 0.1),
        "watermark_lower": (watermark_noise(rng, rate, 1800, 0.016, 0.45, 0.6), 0.16),
    }
    return {name: soft_finish(soft_room(soft_tilt(clip, rate, 4200), rate, 0.08), rate, peak, 0.002, 0.03)
            for name, (clip, peak) in clips.items()}


# ---------- Marble chisel crop ----------
# A chisel driven into white marble, heard close: a mallet's bright tink on steel with a grit of
# crumbs, three of them a little apart in pitch; a faint high tick as a returning chip fuses into
# the stone; and the polish, two soft rising sine glides. The prototype's strike(), fuseTick() and
# polishSound(), through the soft toolkit.


def marble_clips(rng, rate):
    """The crop's clips, from the prototype's strike(v) at full strength, its fuse tick and its polish."""
    clips = {}
    for i, (f, grit) in enumerate([(2300, 3200), (2850, 4200), (3400, 5200)], start=1):
        clips[f"marble_strike_{i}"] = (band_mix((1.0, frost_tone(rate, f, f * 0.94, 0.018, 0.06, "triangle")), (1.0, grave_shot(rng, rate, "bandpass", grit, grit, 0.05, 0.001, 0.05, 1.2))), 0.22)
    clips["marble_fuse"] = (grave_shot(rng, rate, "bandpass", 5200, 5200, 0.012, 0.001, 0.03, 2.5), 0.1)
    clips["marble_polish"] = (band_mix((1.0, frost_tone(rate, 1500, 2100, 0.006, 1.3)), (0.66, frost_tone(rate, 2250, 3000, 0.004, 1.1, "sine", 0.1))), 0.12)
    return {name: soft_finish(soft_room(soft_tilt(clip, rate, 4200), rate, 0.08), rate, peak, 0.002, 0.02)
            for name, (clip, peak) in clips.items()}
# ---------- Jack-o'-lantern ----------
# A candle in a carved pumpkin: the prototype's air() bursts, noise through a filter whose
# frequency glides exponentially, in an exponential rise and fall, as WebAudio's ramps. Built with
# the soft toolkit.

def lantern_filter(signal, kind, f0, f1, q, dur, rate):
    """An RBJ low-, high- or band-pass whose frequency glides exponentially from f0 to f1 over dur seconds."""
    if kind == "bandpass":
        return sweep_bandpass(signal, f0, f1, q, dur, rate)
    out, x1, x2, y1, y2 = [], 0.0, 0.0, 0.0, 0.0
    for i, x in enumerate(signal):
        t = min(1.0, i / (dur * rate))
        w = 2 * math.pi * f0 * (f1 / f0) ** t / rate
        alpha = math.sin(w) / (2 * q)
        cw = math.cos(w)
        if kind == "lowpass":
            b0, b1, b2 = (1 - cw) / 2, 1 - cw, (1 - cw) / 2
        else:
            b0, b1, b2 = (1 + cw) / 2, -(1 + cw), (1 + cw) / 2
        a0, a1, a2 = 1 + alpha, -2 * cw, 1 - alpha
        y = (b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2) / a0
        x2, x1, y2, y1 = x1, x, y1, y
        out.append(y)
    return out


def lantern_air(rng, rate, kind, f0, f1, peak, attack, dur, q=0.7):
    """The prototype's air(): noise through a gliding filter, up to peak over attack and down to silence by dur."""
    n = seconds(dur + 0.05, rate)
    env = []
    for i in range(n):
        t = i / rate
        if t < attack:
            env.append(0.0001 * (peak / 0.0001) ** (t / attack))
        elif t < dur:
            env.append(peak * (0.0001 / peak) ** ((t - attack) / (dur - attack)))
        else:
            env.append(0.0)
    return mul(lantern_filter(noise(n, rng), kind, f0, f1, q, dur, rate), env)


def lantern_strike(rng, rate):
    """A match struck: a bright scratch rising from 2.6 to 4.2 kHz, and a softer rasp falling after it."""
    track = [0.0] * seconds(0.35, rate)
    place(track, lantern_air(rng, rate, "highpass", 2600, 4200, 0.09, 0.01, 0.14, 0.8), 0)
    place(track, lantern_air(rng, rate, "bandpass", 1800, 900, 0.05, 0.02, 0.22, 1.2), seconds(0.06, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 5200), rate, 0.10), rate, 0.30, 0.003, 0.03)


def lantern_catch(rng, rate):
    """The candle catching: a low, soft whoomp of air opening from 260 to 900 Hz."""
    clip = lantern_air(rng, rate, "lowpass", 260, 900, 0.2, 0.12, 0.7, 0.9)
    return soft_finish(soft_room(clip, rate, 0.12), rate, 0.42, 0.01, 0.08)


def lantern_blow(rng, rate):
    """A breath across the flame: a rush rising from 700 to 1700 Hz and a low gust falling under it."""
    track = [0.0] * seconds(0.7, rate)
    place(track, lantern_air(rng, rate, "bandpass", 700, 1700, 0.22, 0.06, 0.5, 0.6), 0)
    place(track, lantern_air(rng, rate, "lowpass", 500, 180, 0.1, 0.02, 0.5, 0.8), seconds(0.12, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 4200), rate, 0.10), rate, 0.45, 0.01, 0.08)


def lantern_crackle(rng, rate):
    """The wick crackling: a tiny bright tick, played now and then while it burns."""
    clip = lantern_air(rng, rate, "bandpass", 4000, 2400, 0.035, 0.003, 0.03, 3)
    return soft_finish(soft_room(soft_tilt(clip, rate, 6000), rate, 0.06), rate, 0.12, 0.002, 0.01)


# ---------- Sand mandala ----------
# Fine sand and a singing bowl, as the prototype's WebAudio: a loop of sparse crackle through a high
# band-pass, whose level follows how much sand moves, and bowls of slowly beating sines.


def sand_hiss(rng, rate):
    """The prototype's hiss: sparse crackle rather than smooth noise, as grains are single, through a
    5.2 kHz band-pass of Q 0.7; its two ends cross-faded so it loops cleanly."""
    n = seconds(2.0, rate)
    x = seconds(0.25, rate)
    total = n + x
    raw = [(1.0 if rng.random() < 0.35 else 0.2) * rng.uniform(-1.0, 1.0) for _ in range(total)]
    raw = bandpass(raw, 5200, 0.7, rate)
    loop = raw[:n]
    for i in range(x):
        w = i / x
        loop[i] = raw[n + i] * (1 - w) + loop[i] * w
    return normalise(loop, 0.5)


def sand_bowl_tone(rate, f, gain, dur):
    """The prototype's bowl(): a sine rising to gain in 40 ms and dying away exponentially by dur."""
    out = []
    for i in range(seconds(dur + 0.05, rate)):
        t = i / rate
        if t < 0.04:
            env = 0.0001 * (gain / 0.0001) ** (t / 0.04)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - 0.04) / (dur - 0.04))
        else:
            env = 0.0
        out.append(math.sin(2 * math.pi * f * t) * env)
    return out


def sand_bowl(rate, *partials):
    return band_mix(*[(1.0, sand_bowl_tone(rate, f, g, d)) for f, g, d in partials])


def sand_clips(rng, rate):
    """The mandala's clips: its hiss, the bowl when it is complete, the low bowl as the history is
    cleared and the light one as the sweep lets go. The bowls keep the prototype's levels against
    each other, scaled so the loudest peaks at 0.6."""
    bowl = sand_bowl(rate, (220, 0.05, 3.6), (221.6, 0.04, 3.4), (587, 0.018, 2.4), (1046, 0.006, 1.6))
    settle = sand_bowl(rate, (147, 0.04, 2.6), (392, 0.012, 1.8))
    sweep = sand_bowl(rate, (330, 0.012, 1.2))
    k = 0.6 / max(abs(v) for v in bowl)
    return {
        "sand_hiss": sand_hiss(rng, rate),
        "sand_bowl": [v * k for v in bowl],
        "sand_settle": [v * k for v in settle],
        "sand_sweep": [v * k for v in sweep],
    }


# ---------- Under-drawing ----------
# Graphite and a wet brush on paper, as the prototype's WebAudio noise(): band-passed noise rising
# exponentially over the first 30% and falling away by the end, through grave_shot. The five clips
# keep the prototype's levels against each other.


def underdrawing_clips(rng, rate):
    """The feed's clips, from the prototype's snd('pencil'|'nib'|'wash'|'erase'|'tick')."""
    def shot(f, gain, dur, q, delay=0.0):
        return grave_shot(rng, rate, "bandpass", f, f, gain, dur * 0.3, dur, q, delay)

    clips = {
        "underdrawing_pencil": band_mix(*[(1.0, shot(3800 + k * 300, 0.006, 0.12, 3, k * 0.14)) for k in range(4)]),
        "underdrawing_nib": band_mix((1.0, shot(5200, 0.004, 0.2, 5)), (1.0, shot(5600, 0.003, 0.18, 5, 0.25))),
        "underdrawing_wash": shot(700, 0.012, 1.1, 0.6),
        "underdrawing_erase": shot(2400, 0.008, 0.6, 1.2),
        "underdrawing_tick": shot(3000, 0.01, 0.05, 6),
    }
    clips = {name: soft_room(soft_tilt(clip, rate, 6000), rate, 0.08) for name, clip in clips.items()}
    k = 0.5 / max(max(abs(v) for v in clip) for clip in clips.values())
    return {name: fade(soft_attack([v * k for v in clip], rate, 0.002), rate, 0.0, 0.02)
            for name, clip in clips.items()}


# ---------- Cloud steam backup ----------
# A photo library backing up as steam and raining back, as the prototype's WebAudio: a soft hiss of
# steam whose level follows the wisps, a high tick as each photo is safe, a two-note done, a rising
# start, a low falling rain note and small rising drips as the drops land.


def cloud_tone(rate, f0, f1, dur, gain, kind="sine", delay=0.0):
    """The prototype's tone(): a sine or triangle gliding from f0 to f1 over dur, rising to gain in
    10 ms and falling to nothing at dur."""
    n = seconds(delay + dur + 0.03, rate)
    out, phase = [], 0.0
    for i in range(n):
        t = i / rate - delay
        if t < 0:
            out.append(0.0)
            continue
        f = f0 * (f1 / f0) ** min(1.0, t / dur)
        phase += f / rate
        if t < 0.01:
            env = 0.0001 * (gain / 0.0001) ** (t / 0.01)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - 0.01) / (dur - 0.01))
        else:
            env = 0.0
        p = phase % 1.0
        wave = math.sin(2 * math.pi * phase) if kind == "sine" else 4 * abs(p - 0.5) - 1
        out.append(wave * env)
    return out


def cloud_clips(rng, rate, soft):
    """The library's clips, from the prototype's snd('safe'|'done'|'start'|'rain'), drip() and
    hiss(). They keep the prototype's levels against each other, scaled so the loudest, a drip at
    its loudest, peaks at 0.6: the app plays each drip at its own level and pitch. The safe tick and
    the drip are made at the bottom of their pitch ranges, 1900 Hz and 1150 Hz, and the app raises
    them by rate."""
    clips = {
        "cloud_safe": cloud_tone(rate, 1900, 1900, 0.25, 0.006, "triangle"),
        "cloud_done": band_mix((1.0, cloud_tone(rate, 660, 660, 0.6, 0.02)), (1.0, cloud_tone(rate, 990, 990, 0.7, 0.014, delay=0.12))),
        "cloud_start": cloud_tone(rate, 420, 520, 0.3, 0.015),
        "cloud_rain": cloud_tone(rate, 300, 260, 0.5, 0.012),
        "cloud_drip": cloud_tone(rate, 1150, 1150 * 1.6, 0.06, 0.038),
    }
    k = 0.6 / max(max(abs(v) for v in clip) for clip in clips.values())
    out = {name: [v * k for v in clip] for name, clip in clips.items()}
    # The hiss: noise through the prototype's 1400 Hz band-pass of Q 0.6, its two ends cross-faded
    # so it loops cleanly, at the prototype's 0.035 against the clips above.
    n = seconds(2.0, soft)
    x = seconds(0.25, soft)
    raw = bandpass(noise(n + x, rng), 1400, 0.6, soft)
    loop = raw[:n]
    for i in range(x):
        w = i / x
        loop[i] = raw[n + i] * (1 - w) + loop[i] * w
    out["cloud_hiss"] = normalise(loop, min(0.6, 0.035 * k))
    return out


# ---------- Ship in a bottle ----------
# A ship folding into a bottle, heard small and close: a papery rustle as the masts fold, a glassy
# tink as it slides through the neck, wooden creaks as the masts rise, the cork pressed in, and a
# pop as it comes out. The prototype's WebAudio tone() and noise(): gliding sines and triangles, and
# band-passed noise, each rising in an exponential ramp and dying away.


def amber_noise(rng, rate, cutoff, q, gain, attack, dur):
    """The prototype's noise(): noise through a fixed low-pass, a straight rise to gain over attack
    and a straight fall to nothing at dur."""
    n = seconds(dur + 0.02, rate)
    env = []
    for i in range(n):
        t = i / rate
        if t < attack:
            env.append(0.0001 + (gain - 0.0001) * t / attack)
        elif t < dur:
            env.append(gain + (0.0001 - gain) * (t - attack) / (dur - attack))
        else:
            env.append(0.0)
    return mul(lantern_filter(noise(n, rng), "lowpass", cutoff, cutoff, q, dur, rate), env)


def amber_tone(rate, f0, f1, dur, gain, kind="sine"):
    """The prototype's tone(): a sine or triangle gliding from f0 to f1 over dur, rising to gain in
    12 ms and falling to nothing at dur."""
    n = seconds(dur + 0.03, rate)
    out, phase = [], 0.0
    for i in range(n):
        t = i / rate
        f = f0 * (f1 / f0) ** min(1.0, t / dur)
        phase += f / rate
        if t < 0.012:
            env = 0.0001 * (gain / 0.0001) ** (t / 0.012)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - 0.012) / (dur - 0.012))
        else:
            env = 0.0
        p = phase % 1.0
        wave = math.sin(2 * math.pi * phase) if kind == "sine" else 4 * abs(p - 0.5) - 1
        out.append(wave * env)
    return out


def amber_clips(rng, rate):
    """The amber's clips, from the prototype's snd('pour'|'tink'|'lift'|'land'|'tap'|'soften'|'plip')."""
    clips = {
        "amber_pour": (amber_noise(rng, rate, 380, 0.7, 0.05, 0.9, 2.4), 0.16),
        "amber_tink": (band_mix((1.0, amber_tone(rate, 1760, 1752, 0.9, 0.03)), (1.0, amber_tone(rate, 2637, 2630, 0.6, 0.012))), 0.16),
        "amber_lift": (amber_noise(rng, rate, 900, 0.5, 0.022, 0.25, 0.7), 0.12),
        "amber_land": (band_mix((1.0, amber_tone(rate, 520, 500, 0.14, 0.035, "triangle")), (1.0, amber_tone(rate, 1560, 1550, 0.25, 0.01))), 0.2),
        "amber_tap": (amber_tone(rate, 880, 860, 0.05, 0.02), 0.12),
        "amber_soften": (amber_noise(rng, rate, 300, 0.6, 0.04, 0.5, 1.8), 0.14),
        "amber_plip": (amber_tone(rate, 760, 360, 0.1, 0.035), 0.18),
    }
    return {name: soft_finish(soft_room(soft_tilt(clip, rate, 4200), rate, 0.08), rate, peak, 0.002, 0.02)
            for name, (clip, peak) in clips.items()}


def ship_tone(rate, f0, f1, dur, gain, kind="sine", delay=0.0):
    """The prototype's tone(): a sine or triangle gliding exponentially from f0 to f1 over dur,
    rising to gain in 12 ms and falling to nothing at dur."""
    n = seconds(delay + dur + 0.02, rate)
    out, phase = [], 0.0
    for i in range(n):
        t = i / rate - delay
        if t < 0:
            out.append(0.0)
            continue
        f = f0 * (f1 / f0) ** min(1.0, t / dur)
        phase += f / rate
        if t < 0.012:
            env = 0.0001 * (gain / 0.0001) ** (t / 0.012)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - 0.012) / (dur - 0.012))
        else:
            env = 0.0
        p = phase % 1.0
        wave = math.sin(2 * math.pi * phase) if kind == "sine" else 4 * abs(p - 0.5) - 1
        out.append(wave * env)
    return out


def ship_noise(rng, rate, dur, f, gain, q=0.7, delay=0.0):
    """The prototype's noise(): white noise through a band-pass at f of Q q, rising to gain over the
    first 30% of dur and falling to nothing at dur."""
    n = seconds(delay + dur + 0.05, rate)
    band = bandpass(noise(n, rng), f, q, rate)
    out = []
    for i, x in enumerate(band):
        t = i / rate - delay
        if t < 0:
            out.append(0.0)
            continue
        rise = dur * 0.3
        if t < rise:
            env = 0.0001 * (gain / 0.0001) ** (t / rise)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - rise) / (dur - rise))
        else:
            env = 0.0
        out.append(x * env)
    return out


def ship_clips(rng, rate):
    """The ship's clips, from the prototype's snd('fold'|'tink'|'creak'|'cork'|'pop'). They keep the
    prototype's levels against each other, scaled so the loudest peaks at 0.6."""
    clips = {
        "ship_fold": band_mix((1.0, ship_noise(rng, rate, 0.45, 2400, 0.02, 0.9)), (1.0, ship_noise(rng, rate, 0.35, 1800, 0.015, 0.9, 0.25))),
        "ship_tink": band_mix((1.0, ship_tone(rate, 2650, 2600, 0.35, 0.016, "triangle")), (1.0, ship_tone(rate, 3980, 3950, 0.25, 0.008))),
        "ship_creak": band_mix((1.0, ship_tone(rate, 240, 190, 0.07, 0.02, "triangle")), (1.0, ship_noise(rng, rate, 0.06, 700, 0.01, 3))),
        "ship_cork": band_mix((1.0, ship_tone(rate, 170, 95, 0.14, 0.05)), (1.0, ship_noise(rng, rate, 0.08, 900, 0.015, 1.5))),
        "ship_pop": ship_tone(rate, 320, 760, 0.07, 0.03),
    }
    k = 0.6 / max(max(abs(v) for v in clip) for clip in clips.values())
    return {name: [v * k for v in clip] for name, clip in clips.items()}


# ---------- Crystal ball search ----------
# Glass and breath: a tiny tick per key, a pentatonic tink as each letter lands in the ball, a
# shimmer as each suggestion rides out, a swallow as the ball clouds and takes everything back, and
# a stir of air when the mist is touched. The prototype's WebAudio tone() and air(), at its levels
# against each other.

CRYSTAL_PENTA = [0, 2, 4, 7, 9, 12, 14]


def crystal_tone(rate, f0, f1, dur, gain, at=0.0, attack=0.008):
    """The prototype's tone(): a sine gliding from f0 to f1 over dur, rising to gain over attack and
    falling to nothing 50 ms after dur, all exponentially, as WebAudio's ramps."""
    n = seconds(at + dur + 0.08, rate)
    end = dur + 0.05
    out, phase = [], 0.0
    for i in range(n):
        t = i / rate - at
        if t < 0:
            out.append(0.0)
            continue
        f = f0 * (f1 / f0) ** min(1.0, t / dur)
        phase += f / rate
        if t < attack:
            env = 0.0001 * (gain / 0.0001) ** (t / attack)
        elif t < end:
            env = gain * (0.0001 / gain) ** ((t - attack) / (end - attack))
        else:
            env = 0.0
        out.append(math.sin(2 * math.pi * phase) * env)
    return out


def crystal_air(rng, rate, f0, f1, peak, attack, dur, q):
    """The prototype's air(): noise through a band-pass gliding from f0 to f1, swelled to peak over
    attack and gone by dur."""
    n = seconds(dur + 0.05, rate)
    band = sweep_bandpass(noise(n, rng), f0, f1, q, dur, rate)
    env = []
    for i in range(n):
        t = i / rate
        if t < attack:
            env.append(0.0001 * (peak / 0.0001) ** (t / attack))
        elif t < dur:
            env.append(peak * (0.0001 / peak) ** ((t - attack) / (dur - attack)))
        else:
            env.append(0.0)
    return mul(band, env)


def crystal_clips(rng, rate):
    """The ball's clips, from the prototype's keyTick(), tink(n), shimmer(k), swallow() and stir(),
    scaled together so the loudest peaks at 0.6."""
    clips = {"crystal_key": crystal_tone(rate, 1700, 1300, 0.018, 0.01)}
    for n, step in enumerate(CRYSTAL_PENTA, start=1):
        f = 1046 * 2 ** (step / 12)
        clips[f"crystal_tink_{n}"] = mix(crystal_tone(rate, f, f * 0.997, 0.5, 0.02), crystal_tone(rate, f * 2.76, f * 2.75, 0.22, 0.006))
    for k, f in enumerate([523.3, 659.3, 784, 987.8], start=1):
        tracks = [crystal_tone(rate, f, f * 1.002, 1.1, 0.016, 0, 0.16), crystal_tone(rate, f * 2, f * 2.004, 0.7, 0.005, 0.04, 0.2)]
        if k == 1:
            tracks.append(crystal_air(rng, rate, 2600, 3800, 0.025, 0.25, 1.2, 2))
        clips[f"crystal_shimmer_{k}"] = mix(*tracks)
    clips["crystal_swallow"] = mix(
        crystal_air(rng, rate, 1100, 260, 0.09, 0.22, 1.1, 0.7),
        crystal_tone(rate, 988, 659, 0.7, 0.018, 0.05, 0.05),
        crystal_tone(rate, 1480, 990, 0.6, 0.007, 0.1, 0.05),
    )
    clips["crystal_stir"] = crystal_air(rng, rate, 700, 1300, 0.03, 0.1, 0.4, 0.9)
    k = 0.6 / max(max(abs(v) for v in clip) for clip in clips.values())
    return {name: fade([v * k for v in clip], rate, 0.0, 0.01) for name, clip in clips.items()}


# ---------- Shadow sculpture launch ----------
# A dark room with a small brass spotlight, heard close and quiet: a click and a low warm hum as the
# lamp comes on, a soft glassy note as the shadow locks into the logo, a dry brush as the lamp is
# gripped, a light pentatonic note as each piece lands in its slot (the app plays it at the piece's
# pitch), a hush of air as the pieces gather back, and a small high tone at the Home screen. The
# prototype's WebAudio tone() and noise(), through the soft toolkit.


def sculpture_tone(rate, f0, f1, gain, dur, kind="sine"):
    """The prototype's tone(): a sine or triangle gliding from f0 to f1 over dur, rising to gain in
    15 ms and falling to nothing at dur."""
    n = seconds(dur + 0.03, rate)
    out, phase = [], 0.0
    for i in range(n):
        t = i / rate
        f = f0 * (f1 / f0) ** min(1.0, t / dur)
        phase += f / rate
        if t < 0.015:
            env = 0.0001 * (gain / 0.0001) ** (t / 0.015)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - 0.015) / (dur - 0.015))
        else:
            env = 0.0
        p = phase % 1.0
        wave = math.sin(2 * math.pi * phase) if kind == "sine" else 4 * abs(p - 0.5) - 1
        out.append(wave * env)
    return out


def sculpture_clips(rng, rate):
    """The launch's clips, from the prototype's snd('on'|'lock'|'grab'|'land'|'gather'|'home')."""
    clips = {
        "sculpture_on": (band_mix((1.0, grave_shot(rng, rate, "bandpass", 2400, 2400, 0.03, 0.015, 0.05, 3)), (1.0, sculpture_tone(rate, 140, 120, 0.012, 0.5))), 0.16),
        "sculpture_lock": (sculpture_tone(rate, 660, 662, 0.014, 0.9, "triangle"), 0.14),
        "sculpture_grab": (grave_shot(rng, rate, "bandpass", 1800, 1800, 0.012, 0.018, 0.06, 2), 0.12),
        # G5, the middle of the prototype's pentatonic run; the app resamples it to each piece's note.
        "sculpture_land": (sculpture_tone(rate, 784, 784 * 1.003, 0.01, 0.35, "triangle"), 0.1),
        # G6, for the top of the run, which G5 can't reach within the player's rate range.
        "sculpture_land_high": (sculpture_tone(rate, 1568, 1568 * 1.003, 0.01, 0.35, "triangle"), 0.1),
        "sculpture_gather": (grave_shot(rng, rate, "bandpass", 700, 700, 0.02, 0.24, 0.8, 0.6), 0.16),
        "sculpture_home": (sculpture_tone(rate, 880, 880, 0.008, 0.18), 0.12),
    }
    return {name: soft_finish(soft_room(soft_tilt(clip, rate, 4200), rate, 0.08), rate, peak, 0.002, 0.02)
            for name, (clip, peak) in clips.items()}


# ---------- Tree-ring jump to date ----------
# The prototype's snd(): a tiny triangle tick as a finger crosses a ring, a soft two-note settle as
# the slice is fully grown, and a single low note as the chat lands on the month. Its tone() is the
# frost card's.


def treering_clips(rate):
    """The slice's clips, from the prototype's snd('tick'|'settle'|'land')."""
    clips = {
        "treering_tick": (frost_tone(rate, 1650, 1155, 0.012, 0.025, "triangle"), 0.14),
        "treering_settle": (band_mix((1.0, frost_tone(rate, 330, 300, 0.03, 0.22)), (1.0, frost_tone(rate, 495, 470, 0.012, 0.18, "sine", 0.01))), 0.22),
        "treering_land": (frost_tone(rate, 420, 380, 0.03, 0.14), 0.22),
    }
    return {name: soft_finish(soft_room(soft_tilt(clip, rate, 4200), rate, 0.08), rate, peak, 0.002, 0.02)
            for name, (clip, peak) in clips.items()}
# ---------- Jack-o'-lantern ----------
# A candle in a carved pumpkin: the prototype's air() bursts, noise through a filter whose
# frequency glides exponentially, in an exponential rise and fall, as WebAudio's ramps. Built with
# the soft toolkit.

def lantern_filter(signal, kind, f0, f1, q, dur, rate):
    """An RBJ low-, high- or band-pass whose frequency glides exponentially from f0 to f1 over dur seconds."""
    if kind == "bandpass":
        return sweep_bandpass(signal, f0, f1, q, dur, rate)
    out, x1, x2, y1, y2 = [], 0.0, 0.0, 0.0, 0.0
    for i, x in enumerate(signal):
        t = min(1.0, i / (dur * rate))
        w = 2 * math.pi * f0 * (f1 / f0) ** t / rate
        alpha = math.sin(w) / (2 * q)
        cw = math.cos(w)
        if kind == "lowpass":
            b0, b1, b2 = (1 - cw) / 2, 1 - cw, (1 - cw) / 2
        else:
            b0, b1, b2 = (1 + cw) / 2, -(1 + cw), (1 + cw) / 2
        a0, a1, a2 = 1 + alpha, -2 * cw, 1 - alpha
        y = (b0 * x + b1 * x1 + b2 * x2 - a1 * y1 - a2 * y2) / a0
        x2, x1, y2, y1 = x1, x, y1, y
        out.append(y)
    return out


def lantern_air(rng, rate, kind, f0, f1, peak, attack, dur, q=0.7):
    """The prototype's air(): noise through a gliding filter, up to peak over attack and down to silence by dur."""
    n = seconds(dur + 0.05, rate)
    env = []
    for i in range(n):
        t = i / rate
        if t < attack:
            env.append(0.0001 * (peak / 0.0001) ** (t / attack))
        elif t < dur:
            env.append(peak * (0.0001 / peak) ** ((t - attack) / (dur - attack)))
        else:
            env.append(0.0)
    return mul(lantern_filter(noise(n, rng), kind, f0, f1, q, dur, rate), env)


def lantern_strike(rng, rate):
    """A match struck: a bright scratch rising from 2.6 to 4.2 kHz, and a softer rasp falling after it."""
    track = [0.0] * seconds(0.35, rate)
    place(track, lantern_air(rng, rate, "highpass", 2600, 4200, 0.09, 0.01, 0.14, 0.8), 0)
    place(track, lantern_air(rng, rate, "bandpass", 1800, 900, 0.05, 0.02, 0.22, 1.2), seconds(0.06, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 5200), rate, 0.10), rate, 0.30, 0.003, 0.03)


def lantern_catch(rng, rate):
    """The candle catching: a low, soft whoomp of air opening from 260 to 900 Hz."""
    clip = lantern_air(rng, rate, "lowpass", 260, 900, 0.2, 0.12, 0.7, 0.9)
    return soft_finish(soft_room(clip, rate, 0.12), rate, 0.42, 0.01, 0.08)


def lantern_blow(rng, rate):
    """A breath across the flame: a rush rising from 700 to 1700 Hz and a low gust falling under it."""
    track = [0.0] * seconds(0.7, rate)
    place(track, lantern_air(rng, rate, "bandpass", 700, 1700, 0.22, 0.06, 0.5, 0.6), 0)
    place(track, lantern_air(rng, rate, "lowpass", 500, 180, 0.1, 0.02, 0.5, 0.8), seconds(0.12, rate))
    return soft_finish(soft_room(soft_tilt(track, rate, 4200), rate, 0.10), rate, 0.45, 0.01, 0.08)


def lantern_crackle(rng, rate):
    """The wick crackling: a tiny bright tick, played now and then while it burns."""
    clip = lantern_air(rng, rate, "bandpass", 4000, 2400, 0.035, 0.003, 0.03, 3)
    return soft_finish(soft_room(soft_tilt(clip, rate, 6000), rate, 0.06), rate, 0.12, 0.002, 0.01)


# ---------- Sand mandala ----------
# Fine sand and a singing bowl, as the prototype's WebAudio: a loop of sparse crackle through a high
# band-pass, whose level follows how much sand moves, and bowls of slowly beating sines.


def sand_hiss(rng, rate):
    """The prototype's hiss: sparse crackle rather than smooth noise, as grains are single, through a
    5.2 kHz band-pass of Q 0.7; its two ends cross-faded so it loops cleanly."""
    n = seconds(2.0, rate)
    x = seconds(0.25, rate)
    total = n + x
    raw = [(1.0 if rng.random() < 0.35 else 0.2) * rng.uniform(-1.0, 1.0) for _ in range(total)]
    raw = bandpass(raw, 5200, 0.7, rate)
    loop = raw[:n]
    for i in range(x):
        w = i / x
        loop[i] = raw[n + i] * (1 - w) + loop[i] * w
    return normalise(loop, 0.5)


def sand_bowl_tone(rate, f, gain, dur):
    """The prototype's bowl(): a sine rising to gain in 40 ms and dying away exponentially by dur."""
    out = []
    for i in range(seconds(dur + 0.05, rate)):
        t = i / rate
        if t < 0.04:
            env = 0.0001 * (gain / 0.0001) ** (t / 0.04)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - 0.04) / (dur - 0.04))
        else:
            env = 0.0
        out.append(math.sin(2 * math.pi * f * t) * env)
    return out


def sand_bowl(rate, *partials):
    return band_mix(*[(1.0, sand_bowl_tone(rate, f, g, d)) for f, g, d in partials])


def sand_clips(rng, rate):
    """The mandala's clips: its hiss, the bowl when it is complete, the low bowl as the history is
    cleared and the light one as the sweep lets go. The bowls keep the prototype's levels against
    each other, scaled so the loudest peaks at 0.6."""
    bowl = sand_bowl(rate, (220, 0.05, 3.6), (221.6, 0.04, 3.4), (587, 0.018, 2.4), (1046, 0.006, 1.6))
    settle = sand_bowl(rate, (147, 0.04, 2.6), (392, 0.012, 1.8))
    sweep = sand_bowl(rate, (330, 0.012, 1.2))
    k = 0.6 / max(abs(v) for v in bowl)
    return {
        "sand_hiss": sand_hiss(rng, rate),
        "sand_bowl": [v * k for v in bowl],
        "sand_settle": [v * k for v in settle],
        "sand_sweep": [v * k for v in sweep],
    }


def stripes_slide(rng, rate):
    n = seconds(2.0, rate)
    x = seconds(0.25, rate)
    raw = bandpass(noise(n + x, rng), 2600, 0.6, rate)
    loop = raw[:n]
    # The end faded into the start, so it loops without a click.
    for i in range(x):
        w = i / x
        loop[i] = raw[n + i] * (1 - w) + loop[i] * w
    return normalise(loop, 0.24)


def stripes_paw(rate):
    out, phase = [], 0.0
    for i in range(seconds(0.13, rate)):
        t = i / rate
        phase += 2 * math.pi * 105 * (58 / 105) ** min(1.0, t / 0.09) / rate
        if t < 0.008:
            gain = 0.0001 * (0.05 / 0.0001) ** (t / 0.008)
        else:
            gain = 0.05 * (0.0001 / 0.05) ** ((t - 0.008) / 0.122)
        out.append(math.sin(phase) * gain)
    return normalise(out, 0.6)


def stripes_clips(rng, rate):
    # The two peaks keep the prototype's levels against each other.
    return {"stripes_slide": stripes_slide(rng, rate), "stripes_paw": stripes_paw(rate)}


# ---------- Stereo card ----------
# A card slid in its holder: the paper under the finger, a print picked up, the click and two-note
# ring of the lock, and the card put away. The prototype's snd(), through the soft toolkit.


def stereo_tone(rate, f, dur, gain, kind="sine", delay=0.0):
    """The prototype's tone(): rising to gain in 10 ms and falling to nothing at dur."""
    out = []
    for i in range(seconds(delay + dur + 0.02, rate)):
        t = i / rate - delay
        if t < 0 or t >= dur:
            env = 0.0
        elif t < 0.01:
            env = 0.0001 * (gain / 0.0001) ** (t / 0.01)
        else:
            env = gain * (0.0001 / gain) ** ((t - 0.01) / (dur - 0.01))
        p = (f * t) % 1.0
        wave = math.sin(2 * math.pi * f * t) if kind == "sine" else 4 * abs(p - 0.5) - 1
        out.append(wave * env)
    return out


def stereo_noise(rng, rate, freq, dur, gain, q=0.8):
    """The prototype's noise(): band-passed at freq, rising to gain over 35 % of dur."""
    return grave_shot(rng, rate, "bandpass", freq, freq, gain, dur * 0.35, dur, q)


def stereo_clips(rng, rate):
    """The card's clips, from the prototype's snd('slide'|'grab'|'lock'|'keep'), at its levels
    against each other, the lock the loudest."""
    raw = {
        "stereo_slide": stereo_noise(rng, rate, 1500, 0.5, 0.02),
        "stereo_grab": stereo_noise(rng, rate, 2200, 0.07, 0.012),
        "stereo_lock": band_mix(
            (1.0, stereo_noise(rng, rate, 2600, 0.035, 0.07, 2)),
            (1.0, stereo_tone(rate, 210, 0.09, 0.05, "triangle")),
            (1.0, stereo_tone(rate, 523, 1.1, 0.012, "sine", 0.05)),
            (1.0, stereo_tone(rate, 784, 1.2, 0.009, "sine", 0.09)),
        ),
        "stereo_keep": band_mix(
            (1.0, stereo_noise(rng, rate, 900, 0.3, 0.02)),
            (1.0, stereo_tone(rate, 392, 0.5, 0.012, "sine", 0.1)),
        ),
    }
    soft = {name: soft_room(soft_tilt(clip, rate, 4200), rate, 0.08) for name, clip in raw.items()}
    k = 0.35 / max(abs(v) for v in soft["stereo_lock"])
    return {name: soft_finish(clip, rate, k * max(abs(v) for v in clip), 0.002, 0.02)
            for name, clip in soft.items()}


# ---------- Secret mirror privacy ----------
# The prototype's snd(): a long hiss falling as the balances go and one rising as they come back, a
# breath of noise as the mirror is taken, a faint ping as it nears a ring, and a chime over a low
# knock as it is set down.

def secretmirror_clips(rng, rate):
    """The mirror's clips, from the prototype's snd('fall'|'rise'|'grab'|'set'|'near')."""
    def hiss(f0, f1, gain, dur):
        return lantern_air(rng, rate, "bandpass", f0, f1, gain, dur * 0.4, dur, 0.8)

    def tone(f, gain, dur):
        return frost_tone(rate, f, f, gain, dur)

    clips = {
        "secretmirror_fall": (hiss(2600, 700, 0.03, 1.3), 0.2),
        "secretmirror_rise": (hiss(700, 2600, 0.03, 1.2), 0.2),
        "secretmirror_grab": (hiss(2400, 1800, 0.015, 0.08), 0.1),
        "secretmirror_set": (band_mix((1.0, tone(1244, 0.02, 0.9)), (1.0, tone(1871, 0.01, 0.6)), (1.0, tone(210, 0.05, 0.12))), 0.3),
        "secretmirror_near": (tone(1661, 0.008, 0.35), 0.1),
    }
    return {name: soft_finish(soft_room(soft_tilt(clip, rate, 4200), rate, 0.08), rate, peak, 0.002, 0.02)
            for name, (clip, peak) in clips.items()}


def charcoal_clips(rng, rate):
    """The rubbing's clips, from the prototype's snd('paper'|'read'|'tick'|'done') and hum()."""
    def tone(f, gain, dur, start=0.0):
        return web_tone(seconds(start + dur + 0.03, rate), rate, start, f, f, dur, gain, "triangle")

    paper = [grave_shot(rng, rate, "bandpass", f, f, gain, dur * 0.35, dur, 0.7, delay)
             for f, gain, dur, delay in [(3200, 0.02, 0.5, 0.0), (1500, 0.012, 0.4, 0.08)]]
    clips = {
        "charcoal_paper": (mix(*paper), 0.16),
        "charcoal_tick": (tone(1300, 0.004, 0.05), 0.07),
        "charcoal_done": (mix(tone(523, 0.012, 0.6), tone(784, 0.01, 0.8, 0.09)), 0.2),
    }
    for i, f in enumerate([392, 440, 523, 587], start=1):
        clips[f"charcoal_read_{i}"] = (tone(f, 0.016, 0.7), 0.22)
    out = {name: soft_finish(soft_room(soft_tilt(clip, rate, 4200), rate, 0.08), rate, peak, 0.002, 0.03)
           for name, (clip, peak) in clips.items()}
    # A loop has no room and no faded ends: its end is cross-faded into its start instead.
    n, x = seconds(1.4, rate), seconds(0.2, rate)
    raw = bandpass(noise(n + x, rng), 1900, 0.5, rate)
    loop = raw[:n]
    for i in range(x):
        w = i / x
        loop[i] = raw[n + i] * (1 - w) + loop[i] * w
    out["charcoal_rub"] = normalise(loop, 0.25)
    return out


# ---------- Pinhole room camera ----------
# A dark room with a brass cover over a hole, and an autumn street outside: the prototype's snd()
# and ambience(), its noise bursts and tones at their own gains against each other.


def pinhole_at(rate, delay, clip):
    """[clip], started [delay] seconds in."""
    return [0.0] * seconds(delay, rate) + clip


def pinhole_street(rng, rate):
    """The street heard through the hole, looped: noise low-passed at 520 Hz, its end crossfaded into
    its start at equal power; the app sets its volume as the light comes in."""
    n, x = seconds(3.0, rate), seconds(0.4, rate)
    raw = soft_tilt(noise(n + x, rng), rate, 520)
    loop = raw[:n]
    for i in range(x):
        a = i / x
        loop[i] = loop[i] * math.sqrt(a) + raw[n + i] * math.sqrt(1 - a)
    return normalise(loop, 0.09)


def pinhole_clips(rng, fast, soft):
    """The room's clips, from the prototype's snd('grab'|'shut'|'thumb'|'turn'|'found') and birds."""

    def burst(rate, f, gain, dur, q):
        return grave_shot(rng, rate, "bandpass", f, f, gain, dur * 0.3, dur, q)

    def chirps(rate, pitch, count):
        return band_mix(*[
            (1.0, pinhole_at(rate, i * 0.13, sculpture_tone(rate, pitch, pitch * (0.8 if i % 2 else 1.22), 0.006, 0.09)))
            for i in range(count)
        ])

    clips = {
        "pinhole_grab": (fast, band_mix((1.0, burst(fast, 2600, 0.02, 0.06, 3)), (1.0, pinhole_at(fast, 0.05, burst(fast, 1500, 0.012, 0.35, 2)))), 0.12),
        "pinhole_shut": (fast, band_mix((1.0, burst(fast, 1900, 0.035, 0.05, 4)), (1.0, sculpture_tone(fast, 420, 400, 0.012, 0.12, "triangle"))), 0.16),
        "pinhole_thumb": (fast, burst(fast, 300, 0.03, 0.08, 1), 0.12),
        "pinhole_turn": (soft, burst(soft, 420, 0.012, 2.0, 0.5), 0.08),
        "pinhole_found": (fast, band_mix((1.0, sculpture_tone(fast, 659, 660, 0.014, 0.5, "triangle")), (1.0, pinhole_at(fast, 0.12, sculpture_tone(fast, 880, 881, 0.012, 0.7, "triangle")))), 0.26),
        "pinhole_bird_1": (fast, chirps(fast, 2750, 3), 0.07),
        "pinhole_bird_2": (fast, chirps(fast, 3250, 4), 0.07),
    }
    out = {name: (rate, soft_finish(soft_room(soft_tilt(clip, rate, 4200), rate, 0.08), rate, peak, 0.002, 0.02))
           for name, (rate, clip, peak) in clips.items()}
    out["pinhole_street"] = (soft, pinhole_street(rng, soft))
    return out


def footprints_clips(rng, rate):
    """The snow map's clips, from the prototype's snd('crunch'|'swish'|'fall'): lantern_air has its envelope."""
    def burst(centre, gain, q, attack, dur):
        return lantern_air(rng, rate, "bandpass", centre, centre, gain, dur * attack, dur, q)

    crunch = [0.0] * seconds(0.21, rate)
    place(crunch, burst(900, 0.022, 0.9, 0.2, 0.13), 0)
    place(crunch, burst(2300, 0.012, 1.4, 0.2, 0.11), seconds(0.045, rate))
    clips = {
        # The quietest, because it repeats with every step.
        "footprints_crunch": (crunch, 0.12),
        "footprints_swish": (burst(3450, 0.03, 0.6, 0.4, 0.24), 0.2),
        "footprints_fall": (burst(420, 0.03, 0.5, 0.4, 3.2), 0.24),
    }
    return {name: soft_finish(soft_room(soft_tilt(clip, rate, 5200), rate, 0.08), rate, peak, 0.002, 0.02)
            for name, (clip, peak) in clips.items()}


def pianoroll_pluck(rate, freq, gain, dur):
    """The prototype's pluck(): a triangle and two quiet sine partials, each dying sooner the higher it is."""
    partials = ((1.0, 1.0, "triangle"), (2.0, 0.35, "sine"), (3.01, 0.12, "sine"))
    return band_mix(*((1.0, frost_tone(rate, freq * m, freq * m, gain * a, dur / m, kind)) for m, a, kind in partials))


def pianoroll_clips(rate):
    """The roll's notes, from the prototype's snd('note'|'open'): the three notes are an octave apart, and the
    app reaches the ones between by rate."""
    clips = {
        "pianoroll_note_1": (pianoroll_pluck(rate, 196, 0.05, 0.75), 0.2),
        "pianoroll_note_2": (pianoroll_pluck(rate, 392, 0.05, 0.75), 0.2),
        "pianoroll_note_3": (pianoroll_pluck(rate, 784, 0.05, 0.75), 0.2),
        "pianoroll_open": (pianoroll_pluck(rate, 147, 0.03, 0.5), 0.12),
    }
    return {name: soft_finish(soft_room(soft_tilt(clip, rate, 4200), rate, 0.08), rate, peak, 0.002, 0.02)
            for name, (clip, peak) in clips.items()}


# ---------- Vanishing glass ----------
# A photo editor: a figure drains to glass with a falling hiss and two high pings, its colour comes
# back on a rising one, two notes each for a saved copy and for what is gone, and oil that is heard
# only while it moves.


def vanishingglass_clips(rng, rate):
    """The editor's clips, from the prototype's snd('drain'|'color'|'set'|'gone') and its flow."""
    def hiss(f0, f1, gain, dur):
        return lantern_air(rng, rate, "bandpass", f0, f1, gain, dur * 0.4, dur, 0.8)

    def tone(f, dur, gain, delay=0.0):
        return web_tone(seconds(delay + dur + 0.03, rate), rate, delay, f, f, dur, gain)

    raw = {
        "vanishingglass_drain": mix(
            hiss(1900, 500, 0.022, 1.1), tone(1568, 1.5, 0.013, 0.75), tone(2637, 1.1, 0.006, 0.78)),
        "vanishingglass_color": hiss(500, 1500, 0.02, 1.0),
        "vanishingglass_set": mix(tone(660, 0.5, 0.018), tone(988, 0.7, 0.014, 0.1)),
        "vanishingglass_gone": mix(tone(330, 0.7, 0.02), tone(495, 0.8, 0.012, 0.05)),
    }
    clips = {name: soft_room(soft_tilt(clip, rate, 4200), rate, 0.08) for name, clip in raw.items()}
    # One scale for all of them, so they keep the prototype's levels against each other.
    k = 0.3 / max(abs(v) for clip in clips.values() for v in clip)
    out = {name: soft_finish(clip, rate, k * max(abs(v) for v in clip), 0.002, 0.02)
           for name, clip in clips.items()}
    # The flow at its loudest, which the app turns down with the oil's speed. A loop has no room and
    # no faded ends: its end is cross-faded into its start instead. The prototype's Q of 3 is in dB.
    n, x = seconds(1.6, rate), seconds(0.3, rate)
    flow = scale(lantern_filter(noise(n + x, rng), "lowpass", 360, 360, 10 ** (3 / 20), 1.6, rate), 0.05 * k)
    loop = flow[:n]
    for i in range(x):
        w = i / x
        loop[i] = flow[n + i] * (1 - w) + loop[i] * w
    out["vanishingglass_flow"] = loop
    print("vanishingglass peaks", {name: round(max(abs(v) for v in clip), 3) for name, clip in out.items()})
    return out


# ---------- Cold breath captions ----------

def coldbreath_murmur(rate, pitch, formants):
    """One syllable of the prototype's murmur(): a falling saw through two formants and a low-pass."""
    dur = 0.23
    n = seconds(dur + 0.02, rate)
    saw, phase = [], 0.0
    for i in range(n):
        f = pitch * (1.03 + (0.94 - 1.03) * min(1.0, i / (dur * rate)))
        phase = (phase + f / rate) % 1.0
        saw.append(2.0 * phase - 1.0)
    swell = []
    for i in range(n):
        t = i / rate
        up = dur * 0.3
        swell.append(t / up if t < up else max(0.0, (dur - t) / (dur - up)))
    voice = mix(*[scale(bandpass(saw, centre, q, rate), gain) for centre, q, gain in formants])
    return lowpass_q(mul(voice, scale(swell, 0.05)), 1400, 10 ** (1 / 20), rate)


def lowpass_q(signal, cutoff, q, rate):
    """RBJ biquad low-pass, as WebAudio's."""
    w = 2 * math.pi * cutoff / rate
    alpha = math.sin(w) / (2 * q)
    b1 = 1 - math.cos(w)
    a0, a1, a2 = 1 + alpha, -2 * math.cos(w), 1 - alpha
    out, x1, x2, y1, y2 = [], 0.0, 0.0, 0.0, 0.0
    for x in signal:
        y = (b1 / 2 * x + b1 * x1 + b1 / 2 * x2 - a1 * y1 - a2 * y2) / a0
        x2, x1, y2, y1 = x1, x, y1, y
        out.append(y)
    return out


def coldbreath_hiss(rng, rate, f0, f1, dur, gain, q=0.8):
    """The prototype's hiss(): noise through a gliding band-pass, up to gain at 40% and down again."""
    n = seconds(dur, rate)
    up, env = dur * 0.4, []
    for i in range(n):
        t = i / rate
        if t < up:
            env.append(0.0001 * (gain / 0.0001) ** (t / up))
        else:
            env.append(gain * (0.0001 / gain) ** ((t - up) / (dur - up)))
    return mul(sweep_bandpass(noise(n, rng), f0, f1, q, dur, rate), env)


def coldbreath_clips(rng, rate):
    """The two voices, three vowels each, a breath, and the air turning cold and warm."""
    clips = {}
    for who, pitch, f1, spread, f2 in [("her", 196, 480, 220, 1250), ("him", 112, 380, 160, 950)]:
        for i in range(3):
            formants = [(f1 + spread * (i + 0.5) / 3, 5, 0.8), (f2, 7, 0.16)]
            clips[f"coldbreath_{who}_{i + 1}"] = coldbreath_murmur(rate, pitch, formants)
    clips["coldbreath_breath"] = coldbreath_hiss(rng, rate, 2100, 1300, 0.32, 0.006)
    clips["coldbreath_cold"] = coldbreath_hiss(rng, rate, 420, 1500, 1.5, 0.014, 1.4)
    clips["coldbreath_warm"] = coldbreath_hiss(rng, rate, 1100, 320, 1.3, 0.012, 1.2)
    # One gain for all nine, so they stay as loud against each other as the prototype has them.
    k = 0.3 / max(abs(x) for name, clip in clips.items() if "_h" in name for x in clip)
    return {name: fade(scale(clip, k), rate) for name, clip in clips.items()}
# ---------- Leaf veins outline ----------
# The prototype's tone() and its rustle: a sine at each vein, two for opening and a low one for
# landing, and crackle through a band-pass, high for the green leaf and low for the dry one.


def leafveins_tone(rate, f, dur, gain, delay=0.0):
    """Rising to gain in 15 ms and dying away exponentially by dur."""
    out = []
    for i in range(seconds(delay + dur + 0.02, rate)):
        t = i / rate - delay
        if t < 0 or t >= dur:
            env = 0.0
        elif t < 0.015:
            env = 0.0001 * (gain / 0.0001) ** (t / 0.015)
        else:
            env = gain * (0.0001 / gain) ** ((t - 0.015) / (dur - 0.015))
        out.append(math.sin(2 * math.pi * f * t) * env)
    return out


def leafveins_rustle(rng, rate, freq):
    """The prototype's noise, swelling on rare crackles, band-passed at freq; its two ends cross-faded
    so it loops cleanly."""
    n = seconds(2.0, rate)
    x = seconds(0.25, rate)
    level, raw = 0.0, []
    for _ in range(n + x):
        level = level * 0.97 + (rng.random() * 2 if rng.random() < 0.004 else 0.12)
        raw.append(rng.uniform(-1.0, 1.0) * min(1.0, level * 0.3))
    raw = bandpass(raw, freq, 0.6, rate)
    loop = raw[:n]
    for i in range(x):
        w = i / x
        loop[i] = raw[n + i] * (1 - w) + loop[i] * w
    return normalise(loop, 0.4)


def leafveins_clips(rng, rate):
    """The tones are at 440 Hz, and the app reaches each vein's pitch by rate. They keep the
    prototype's levels against each other, the landing the loudest at 0.5."""
    tones = {
        "leafveins_vein": mix(leafveins_tone(rate, 440, 0.5, 0.018), leafveins_tone(rate, 440 * 2.01, 0.22, 0.006)),
        "leafveins_open": mix(leafveins_tone(rate, 440, 0.9, 0.022), leafveins_tone(rate, 660, 0.8, 0.012, 0.09)),
        "leafveins_land": leafveins_tone(rate, 165, 0.3, 0.03),
    }
    k = 0.5 / max(abs(v) for v in tones["leafveins_land"])
    clips = {name: scale(clip, k) for name, clip in tones.items()}
    clips["leafveins_rustle_bright"] = leafveins_rustle(rng, rate, 3000)
    clips["leafveins_rustle_dull"] = leafveins_rustle(rng, rate, 900)
    return clips
def sunprint_hiss(rng, rate, duration, f0, f1, gain):
    """The prototype's hiss: noise through a band-pass gliding from f0 to f1, swelling to gain at 0.4 of the way."""
    n = seconds(duration, rate)
    top, low = int(n * 0.4), 0.0001
    out, x1, x2, y1, y2 = [], 0.0, 0.0, 0.0, 0.0
    for i, x in enumerate(noise(n, rng)):
        w = 2 * math.pi * f0 * (f1 / f0) ** (i / n) / rate
        alpha = math.sin(w) / (2 * 0.8)
        y = (alpha * x - alpha * x2 + 2 * math.cos(w) * y1 - (1 - alpha) * y2) / (1 + alpha)
        x2, x1, y2, y1 = x1, x, y1, y
        level = low * (gain / low) ** (i / top) if i < top else gain * (low / gain) ** ((i - top) / (n - top))
        out.append(y * level)
    return out


def sunprint_water(rng, rate, duration=3.0, seam=0.25):
    n, over = seconds(duration, rate), seconds(seam, rate)
    water = lowpass(bandpass(noise(n + over, rng), 1150, 0.5, rate), 2600, rate)
    loop = water[:n]
    for i in range(over):
        t = i / over
        loop[i] = water[i] * math.sin(t * math.pi / 2) + water[n + i] * math.cos(t * math.pi / 2)
    return normalise(loop)


def sunprint_hum(rate, duration=10.0):
    """Ten seconds holds a whole number of cycles of all three, so the loop has no seam."""
    parts = [(196.0, 0.5), (293.7, 0.32), (392.6, 0.2)]
    return [sum(g * math.sin(2 * math.pi * f * i / rate) for f, g in parts) for i in range(seconds(duration, rate))]


def sunprint_clips(rng, rate):
    """The sun print's sounds at the prototype's own levels; the water and the hum are at full level, for the app to turn down."""
    brush = sunprint_hiss(rng, rate, 0.55, 900, 1700, 0.035)
    second = sunprint_hiss(rng, rate, 0.6, 1000, 1500, 0.028)
    return {
        "sunprint_brush": (rate, mix(brush, [0.0] * seconds(0.5, rate) + second)),
        "sunprint_lift": (rate, sunprint_hiss(rng, rate, 0.6, 500, 1100, 0.02)),
        "sunprint_pick": (rate, sunprint_hiss(rng, rate, 0.07, 1900, 1400, 0.025)),
        "sunprint_drop": (rate, sunprint_hiss(rng, rate, 0.10, 1200, 700, 0.02)),
        "sunprint_water": (rate, sunprint_water(rng, rate)),
        # At 8000 Hz: nothing in the hum is over 400 Hz, and its ten seconds stay small.
        "sunprint_hum": (8000, sunprint_hum(8000)),
    }


# ---------- Pepper's ghost ----------
# A chair that stands in a room as a reflection: the prototype's snd() and its slide noise.


def ghost_tone(rate, f, gain, dur, attack=0.008):
    """The prototype's tone(): a sine rising exponentially to gain over attack, then dying away by dur."""
    out = []
    for i in range(seconds(dur + 0.03, rate)):
        t = i / rate
        if t < attack:
            env = 0.0001 * (gain / 0.0001) ** (t / attack)
        elif t < dur:
            env = gain * (0.0001 / gain) ** ((t - attack) / (dur - attack))
        else:
            env = 0.0
        out.append(math.sin(2 * math.pi * f * t) * env)
    return out


def ghost_slide(rng, rate):
    """The chair dragged over the floor, looped: the app sets its volume by the chair's speed."""
    n, x = seconds(1.4, rate), seconds(0.2, rate)
    raw = bandpass(noise(n + x, rng), 420, 0.7, rate)
    loop = raw[:n]
    for i in range(x):
        a = i / x
        loop[i] = loop[i] * math.sqrt(a) + raw[n + i] * math.sqrt(1 - a)
    return normalise(loop, 0.16)


def ghost_clips(rng, rate):
    """The page's clips, from the prototype's snd('grab'|'ting'|'ting2'|'set'|'flat'|'thud'|'brush')."""
    def hiss(f0, f1, gain, dur):
        return lantern_air(rng, rate, "bandpass", f0, f1, gain, dur * 0.4, dur, 0.8)

    def tones(*parts):
        return band_mix(*((1.0, ghost_tone(rate, *part)) for part in parts))

    clips = {
        "ghost_grab": (hiss(3200, 2200, 0.012, 0.09), 0.1),
        "ghost_ting": (tones((1568, 0.012, 1.6), (2489, 0.006, 1.1), (3951, 0.003, 0.6)), 0.2),
        "ghost_ting_low": (tones((1319, 0.009, 1.2), (2093, 0.004, 0.8)), 0.16),
        "ghost_set": (tones((220, 0.022, 1.2, 0.12), (330, 0.014, 1.2, 0.16), (440, 0.007, 0.9, 0.2)), 0.26),
        "ghost_flat": (band_mix((1.0, ghost_tone(rate, 150, 0.04, 0.14)), (1.0, hiss(900, 500, 0.02, 0.12))), 0.24),
        "ghost_thud": (band_mix((1.0, ghost_tone(rate, 96, 0.06, 0.16)), (1.0, hiss(500, 300, 0.018, 0.07))), 0.3),
        "ghost_brush": (hiss(1500, 3000, 0.016, 0.7), 0.16),
    }
    out = {name: soft_finish(soft_room(soft_tilt(clip, rate, 4200), rate, 0.08), rate, peak, 0.002, 0.02)
           for name, (clip, peak) in clips.items()}
    # A loop has no room and no faded ends.
    out["ghost_slide"] = ghost_slide(rng, rate)
    return out
# ---------- Punched calendar repeat ----------


def calendar_hiss(rng, rate, f0, f1, gain, dur, delay=0.0):
    """The prototype's hiss(): paper noise through a band-pass gliding from f0 to f1, loudest a third in."""
    return [0.0] * seconds(delay, rate) + lantern_air(rng, rate, "bandpass", f0, f1, gain, dur * 0.35, dur, 0.9)


def calendar_clips(rng, rate):
    """The punched calendar's clips, from the prototype's snd() recipes, softened like the rest."""

    def paper(start, step, end):
        return band_mix(*[(1.0, calendar_hiss(rng, rate, start + i * step, end, 0.013, 0.13, i * 0.075)) for i in range(4)])

    clips = {
        # Four brushes of paper, rising as the page folds and falling as it opens.
        "punchedcalendar_fold": (paper(1500, 260, 2300), 0.2),
        "punchedcalendar_open": (paper(2500, -260, 1300), 0.2),
        "punchedcalendar_grab": (calendar_hiss(rng, rate, 2100, 1500, 0.012, 0.09), 0.13),
        "punchedcalendar_stack": (band_mix((1.0, calendar_hiss(rng, rate, 900, 500, 0.03, 0.07)), (1.0, frost_tone(rate, 150, 90, 0.03, 0.09))), 0.3),
        "punchedcalendar_cut": (band_mix((1.0, frost_tone(rate, 190, 70, 0.10, 0.13)), (1.0, calendar_hiss(rng, rate, 3400, 1500, 0.05, 0.05)), (1.0, frost_tone(rate, 2100, 2100, 0.012, 0.05, "sine", 0.012))), 0.42),
        "punchedcalendar_tick": (calendar_hiss(rng, rate, 4200, 3000, 0.010, 0.03), 0.09),
        "punchedcalendar_pat": (band_mix((1.0, calendar_hiss(rng, rate, 1700, 900, 0.022, 0.05)), (1.0, frost_tone(rate, 260, 180, 0.015, 0.06))), 0.2),
        "punchedcalendar_pick": (calendar_hiss(rng, rate, 2600, 3300, 0.012, 0.05), 0.12),
    }
    return {name: soft_finish(soft_tilt(clip, rate, 4200), rate, peak, 0.002, 0.02) for name, (clip, peak) in clips.items()}
# ---------- Geode ----------

def geode_env(n, rate, gain, rise, end):
    """The prototype's gain ramp: exponential from near silence up to gain over rise, and back by end."""
    floor = 0.0001
    top, last = max(1, seconds(rise, rate)), max(2, seconds(end, rate))
    return [floor * (gain / floor) ** (i / top) if i < top else
            gain * (floor / gain) ** (min(1.0, (i - top) / max(1, last - top))) for i in range(n)]


def geode_hiss(rng, rate, dur, freq, gain, q, at):
    n = seconds(dur, rate)
    return mul(bandpass(noise(n, rng), freq, q, rate), geode_env(n, rate, gain, dur * at, dur))


def geode_tone(rate, freq, dur, gain, attack=0.006):
    n = seconds(dur, rate)
    return mul([math.sin(2 * math.pi * freq * i / rate) for i in range(n)], geode_env(n, rate, gain, attack, dur))


def geode_parts(rate, parts):
    """Each part placed at its own start, in seconds."""
    track = [0.0] * max(seconds(start, rate) + len(signal) for start, signal in parts)
    for start, signal in parts:
        place(track, signal, seconds(start, rate))
    return track


def geode_clips(rng, rate):
    """The stone's sounds, from the prototype's snd(): a tick as the seam is traced, a knock for a tap, the
    crack with its five chimes, the close, the thud of the halves meeting, and a photo out and back."""
    hiss = lambda *args: geode_hiss(rng, rate, *args)
    tone = lambda *args: geode_tone(rate, *args)
    chimes = [(0.38 + i * 0.09, tone(f, 1.1, 0.006, 0.03)) for i, f in enumerate([1568, 2093, 2637, 3136, 2349])]
    clips = {
        "geode_tick": (hiss(0.03, 2600, 0.012, 3, 0.2), 0.12),
        "geode_knock": (geode_parts(rate, [(0, hiss(0.04, 700, 0.05, 2, 0.1)), (0, tone(180, 0.07, 0.03))]), 0.3),
        "geode_crack": (geode_parts(rate, [
            (0, hiss(0.05, 1500, 0.11, 1.4, 0.05)),
            (0.035, hiss(0.06, 900, 0.08, 1.6, 0.06)),
            (0.09, hiss(0.05, 2300, 0.04, 2, 0.06)),
            (0, tone(150, 0.12, 0.05)),
            (0.1, hiss(0.7, 420, 0.035, 0.8, 0.3)),
        ] + chimes), 0.42),
        "geode_shut": (hiss(0.5, 420, 0.03, 0.8, 0.5), 0.2),
        "geode_thud": (geode_parts(rate, [(0, hiss(0.05, 600, 0.10, 1.2, 0.06)), (0, tone(130, 0.13, 0.07))]), 0.38),
        "geode_lift": (geode_parts(rate, [(0, tone(1175, 0.8, 0.009, 0.03)), (0.07, tone(1760, 0.8, 0.007, 0.03))]), 0.16),
        "geode_drop": (geode_parts(rate, [(0, tone(1760, 0.5, 0.006, 0.03)), (0.08, tone(1175, 0.7, 0.008, 0.03))]), 0.16),
    }
    return {name: soft_finish(clip, rate, peak, 0.002, 0.02) for name, (clip, peak) in clips.items()}


# ---------- Ribbed glass bars ----------

def ribbedglass_sweep(rng, rate, f0, f1):
    """The prototype's door and melt: noise through a band-pass that moves in a straight line from f0 to f1
    over .4 s, loudest at .16 s and gone by .5 s."""
    n = seconds(0.5, rate)
    out, x1, x2, y1, y2 = [], 0.0, 0.0, 0.0, 0.0
    for i, x in enumerate(noise(n, rng)):
        w = 2 * math.pi * (f0 + (f1 - f0) * min(1.0, i / (0.4 * rate))) / rate
        alpha = math.sin(w) / (2 * 0.9)
        a0, a1, a2 = 1 + alpha, -2 * math.cos(w), 1 - alpha
        y = (alpha * x - alpha * x2 - a1 * y1 - a2 * y2) / a0
        x2, x1, y2, y1 = x1, x, y1, y
        out.append(y)
    return mul(out, geode_env(n, rate, 1.0, 0.16, 0.5))


def ribbedglass_clips(rng, rate):
    """The glass's sounds, from the prototype's snd(): a tick for a tab or a like, the door's slide and the
    melt under a finger."""
    tick = mix(geode_tone(rate, 2100, 0.16, 0.016, 0.004), geode_tone(rate, 3370, 0.16, 0.007, 0.004))
    clips = {
        "ribbedglass_tick": (tick, 0.12),
        "ribbedglass_slide": (ribbedglass_sweep(rng, rate, 320, 620), 0.16),
        "ribbedglass_melt": (ribbedglass_sweep(rng, rate, 900, 380), 0.16),
    }
    return {name: soft_finish(clip, rate, peak, 0.002, 0.02) for name, (clip, peak) in clips.items()}


def knittedwool_clips(rng, rate):
    """The wool's sounds, from the prototype's snd(): a soft press, a few needle clicks, and a longer run of
    them for a whole room knitting."""
    hiss = lambda dur, freq, gain, q=0.9: geode_hiss(rng, rate, dur, freq, gain, q, 0.25)

    def needles(count):
        parts = []
        for i in range(count):
            parts.append((i * 0.075, hiss(0.035, 2300 + (i % 2) * 500, 0.012, 5)))
            parts.append((i * 0.075, hiss(0.07, 700, 0.012)))
        return geode_parts(rate, parts)

    clips = {
        "knittedwool_press": (hiss(0.16, 320, 0.035), 0.2),
        "knittedwool_needles": (needles(3), 0.18),
        "knittedwool_wave": (needles(11), 0.22),
    }
    return {name: soft_finish(clip, rate, peak, 0.002, 0.02) for name, (clip, peak) in clips.items()}


def sinkplug_tone(rate, f0, f1, dur, gain):
    """The prototype's tone(): a sine sliding from f0 to f1, under its gain ramp."""
    n = seconds(dur, rate)
    phase, out = 0.0, []
    for i, level in enumerate(geode_env(n, rate, gain, 0.008, dur)):
        phase += 2 * math.pi * f0 * (f1 / f0) ** (i / n) / rate
        out.append(math.sin(phase) * level)
    return out


def sinkplug_run(rng, rate, duration=1.5, seam=0.2):
    """Water running down the drain: a narrow band of noise, its end folded into its start."""
    n, over = seconds(duration, rate), seconds(seam, rate)
    water = bandpass(noise(n + over, rng), 780, 2.4, rate)
    loop = water[:n]
    for i in range(over):
        t = i / over
        loop[i] = water[i] * math.sin(t * math.pi / 2) + water[n + i] * math.cos(t * math.pi / 2)
    return normalise(loop, 0.28)


def sinkplug_clips(rng, rate):
    """The plug's sounds, from the prototype's snd(): the pop as it comes out, the seat as it goes
    home, a drop for a typed letter, and the gurgle of the last water."""
    tone = lambda *args: sinkplug_tone(rate, *args)
    clips = {
        "sinkplug_pop": (geode_parts(rate, [(0, tone(190, 520, 0.09, 0.06)), (0.03, tone(3100, 2500, 0.05, 0.006))]), 0.3),
        "sinkplug_seat": (geode_parts(rate, [(0.1, tone(420, 170, 0.1, 0.05))]), 0.26),
        "sinkplug_drop": (geode_parts(rate, [(0.14, tone(750, 1250, 0.07, 0.018))]), 0.12),
        "sinkplug_gurgle": (geode_parts(rate, [
            (i * 0.075, tone(230 + i * 60, 420 + i * 90, 0.08, 0.035 - i * 0.006)) for i in range(4)
        ]), 0.24),
    }
    out = {name: soft_finish(clip, rate, peak, 0.002, 0.02) for name, (clip, peak) in clips.items()}
    out["sinkplug_run"] = sinkplug_run(rng, rate)
    return out


# ---------- Fridge door menu ----------


def fridgedoor_hum(rate):
    """A second holds a whole number of cycles of both tones, so the loop has no seam."""
    return normalise([math.sin(2 * math.pi * 120 * i / rate) + 0.3 * math.sin(2 * math.pi * 241 * i / rate)
                      for i in range(rate)], 0.5)


def fridgedoor_clips(rng, rate):
    """The door's sounds, from the prototype's snd(): the seal giving, the door meeting it again, and the hum
    of the light, which the app turns down to follow the light."""
    def thud(freq, dur, gain):
        return frost_tone(rate, freq, freq * 0.55, gain, dur)

    give = [0.0] * seconds(0.93, rate)
    place(give, lantern_air(rng, rate, "bandpass", 260, 900, 0.1, 0.024, 0.16, 0.9), 0)
    place(give, lantern_air(rng, rate, "lowpass", 900, 300, 0.025, 0.12, 0.8, 0.9), seconds(0.08, rate))
    place(give, thud(130, 0.1, 0.05), 0)
    shut = band_mix((1.0, thud(92, 0.2, 0.16)), (1.0, lantern_air(rng, rate, "lowpass", 700, 160, 0.12, 0.024, 0.16, 0.9)))
    clips = {"fridgedoor_give": (give, 0.3), "fridgedoor_shut": (shut, 0.42)}
    return {name: soft_finish(soft_tilt(clip, rate, 4200), rate, peak, 0.002, 0.02) for name, (clip, peak) in clips.items()}


def waterglass_clips(rng, rate):
    """The glass's sounds, from the prototype's snd(): a soft touch, a ring as the glass stands still, and
    the water sliding, which is looped."""
    touch = geode_tone(rate, 2240, 0.18, 0.005, 0.004)
    ring = mix(
        geode_tone(rate, 1870, 0.5, 0.016, 0.004),
        geode_tone(rate, 3120, 0.35, 0.007, 0.004),
        geode_tone(rate, 4790, 0.2, 0.003, 0.004),
    )
    # Noise through a band-pass, its end faded into its start so that it repeats cleanly.
    n, x = seconds(1.6, rate), seconds(0.3, rate)
    raw = bandpass(noise(n + x, rng), 620, 1.4, rate)
    water = raw[:n]
    for i in range(x):
        water[i] = raw[n + i] * (1 - i / x) + water[i] * (i / x)
    return {
        "waterglass_touch": soft_finish(touch, rate, 0.03, 0.002, 0.02),
        "waterglass_set": soft_finish(ring, rate, 0.13, 0.002, 0.02),
        "waterglass_slide": normalise(water, 0.1),
    }


def bedsheet_wind(rng, rate, centre):
    """The cloth in the air, from the prototype's looped noise: low while it drifts, high while it
    rushes. The tail is cross-faded into the head so it repeats cleanly."""
    n = seconds(1.6, rate)
    fade = seconds(0.3, rate)
    body = bandpass(noise(n + fade, rng), centre, 0.6, rate)
    loop = body[:n]
    for i in range(fade):
        w = i / fade
        loop[i] = body[i] * math.sqrt(w) + body[n + i] * math.sqrt(1 - w)
    return normalise(loop, SOFT_PEAK)


def buttermelt_note(rate, f0, f1):
    """The prototype's snd(): a sine sliding from f0 to f1 over .16 s, at its level in .015 s and gone by
    .24 s."""
    out, phase = [], 0.0
    for i in range(seconds(0.24, rate)):
        t = i / rate
        phase += 2 * math.pi * f0 * (f1 / f0) ** (min(t, 0.16) / 0.16) / rate
        level = 1e-3 ** (1 - t / 0.015) if t < 0.015 else 1e-3 ** ((t - 0.015) / 0.225)
        out.append(math.sin(phase) * level)
    return out


def buttermelt_clips(rng, rate):
    """The pan's sounds, from the prototype's: a soft drop, a low landing, a note that rises on Undo, and two
    seconds of sizzle to loop, whose volume follows the heat."""
    n = seconds(2.0, rate)
    # A spit every 125 samples on average, as often each second as the prototype's at 44.1 kHz.
    crackle = [(rng.random() * 2 - 1) * (0.35 + (1.6 if rng.random() < 0.008 else 0)) for _ in range(n)]
    notes = {
        "buttermelt_drop": (buttermelt_note(rate, 210, 150), 0.1),
        "buttermelt_land": (buttermelt_note(rate, 130, 70), 0.34),
        "buttermelt_back": (buttermelt_note(rate, 260, 420), 0.1),
    }
    clips = {name: soft_finish(clip, rate, peak, 0.002, 0.02) for name, (clip, peak) in notes.items()}
    # Filtered as the second of two turns, so the loop's end runs into its start without a click.
    clips["buttermelt_sizzle"] = normalise(bandpass(crackle + crackle, 4600, 0.5, rate)[n:], 0.16)
    return clips


# ---------- Tea steep ----------


def teasteep_clips(rng, rate):
    """The bag going in, the lemon squeezed, a drop of it and a drip of tea, from the prototype's snd()."""
    def swell(n, top, dur):
        # The prototype's gain: an exponential rise from next to nothing until top, then the same way down.
        return [1e-4 ** (1 - i / rate / top) if i / rate < top else 1e-4 ** min(1.0, (i / rate - top) / (dur - top))
                for i in range(n)]

    def wash(dur, cutoff):
        n = seconds(dur, rate)
        return mul(lowpass(noise(n, rng), cutoff, rate), swell(n, dur * 0.3, dur))

    def plink(f0, f1, dur):
        n = seconds(dur, rate)
        tone, phase = [], 0.0
        for i in range(n):
            phase += 2 * math.pi * f0 * (f1 / f0) ** min(1.0, i / rate / (dur * 0.5)) / rate
            tone.append(math.sin(phase))
        return mul(tone, swell(n, 0.012, dur))

    dip = [0.0] * seconds(0.7, rate)
    place(dip, scale(wash(0.7, 420), 0.05), 0)
    place(dip, scale(plink(240, 420, 0.25), 0.02), seconds(0.05, rate))
    clips = {
        "teasteep_dip": (dip, 0.34),
        "teasteep_squeeze": (wash(0.35, 1500), 0.2),
        "teasteep_drop": (plink(620, 1150, 0.22), 0.26),
        "teasteep_drip": (plink(460, 820, 0.2), 0.18),
    }
    return {name: soft_finish(soft_tilt(clip, rate, 4200), rate, peak, 0.002, 0.02) for name, (clip, peak) in clips.items()}


# ---------- Soap drop ----------

def soapdrop_tone(rate, f0, f1, dur, gain):
    """The prototype's tone(): a sine sliding from f0 to f1 over six tenths of dur, under its gain ramp."""
    n = seconds(dur, rate)
    phase, out = 0.0, []
    for i, level in enumerate(geode_env(n, rate, gain, 0.008, dur)):
        phase += 2 * math.pi * f0 * (f1 / f0) ** min(1.0, i / (dur * 0.6 * rate)) / rate
        out.append(math.sin(phase) * level)
    return out


def soapdrop_hush(rng, rate, f0, f1, dur, gain):
    """The prototype's hush(): noise through a gliding band-pass, up in a line over a quarter of dur and
    down by its end."""
    n, up = seconds(dur, rate), max(1, seconds(dur * 0.25, rate))
    env = [0.0001 + (gain - 0.0001) * i / up if i < up else
           gain * (0.0001 / gain) ** ((i - up) / max(1, n - up)) for i in range(n)]
    return mul(sweep_bandpass(noise(n, rng), f0, f1, 0.7, dur, rate), env)


def soapdrop_clips(rng, rate):
    """The soap's sounds, from the prototype's snd(): a drop and a hush as the controls leave, a longer
    falling hush as they come back, and a plip as the last ring closes."""
    clips = {
        "soapdrop_open": geode_parts(rate, [
            (0, soapdrop_tone(rate, 620, 1150, 0.11, 0.05)),
            (0, soapdrop_hush(rng, rate, 900, 3200, 0.42, 0.022)),
        ]),
        "soapdrop_close": soapdrop_hush(rng, rate, 1800, 420, 0.6, 0.018),
        "soapdrop_plip": soapdrop_tone(rate, 760, 430, 0.16, 0.028),
    }
    # One scale for all three keeps them as loud beside one another as in the prototype.
    scale = 0.3 / max(abs(x) for x in clips["soapdrop_open"])
    return {name: soft_finish(clip, rate, max(abs(x) for x in clip) * scale, 0.002, 0.02)
            for name, clip in clips.items()}


# ---------- Puffer jacket player ----------

def puffernylon_hiss(rng, rate, dur, f0, f1, gain):
    """The prototype's rustle: grainy noise through a band-pass that glides from f0 to f1, loudest a quarter
    of the way in."""
    n = seconds(dur, rate)
    out, x1, x2, y1, y2 = [], 0.0, 0.0, 0.0, 0.0
    for i in range(n):
        x = rng.uniform(-1.0, 1.0) * (0.35 + 0.65 * rng.random() ** 3)
        w = 2 * math.pi * f0 * (f1 / f0) ** (i / n) / rate
        alpha = math.sin(w) / (2 * 0.7)
        y = (alpha * (x - x2) + 2 * math.cos(w) * y1 - (1 - alpha) * y2) / (1 + alpha)
        x2, x1, y2, y1 = x1, x, y1, y
        out.append(y)
    return mul(out, geode_env(n, rate, gain, dur * 0.25, dur))


def puffernylon_note(rate, freq):
    """One note of the prototype's tune, a triangle wave that the player plays faster or slower."""
    n = seconds(1.1, rate)
    wave_ = [2 / math.pi * math.asin(math.sin(2 * math.pi * freq * i / rate)) for i in range(n)]
    return mul(wave_, geode_env(n, rate, 0.5, 0.02, 1.1))


def puffernylon_clips(rng, rate):
    """The jacket's sounds, from the prototype's snd() and music(): a press, the air coming back, the wave of a
    skip, the rustle of play and pause, and a low and a high note for the tune."""
    hiss = lambda *args: puffernylon_hiss(rng, rate, *args)
    clips = {
        "puffernylon_press": (hiss(0.16, 2600, 900, 0.05), 0.3),
        "puffernylon_refill": (hiss(0.9, 500, 1500, 0.016), 0.1),
        "puffernylon_wave": (hiss(1.0, 700, 2400, 0.03), 0.2),
        "puffernylon_rustle": (hiss(0.3, 3200, 2000, 0.02), 0.14),
        "puffernylon_note_low": (puffernylon_note(rate, 220), 0.5),
        "puffernylon_note_high": (puffernylon_note(rate, 440), 0.5),
    }
    return {name: soft_finish(clip, rate, peak, 0.002, 0.02) for name, (clip, peak) in clips.items()}


def main():
    rng = random.Random(2026)
    fast, soft = 44100, 22050
    for i, (body, ring) in enumerate([(165, 2600), (148, 2380), (182, 2850)], start=1):
        write(f"strike_{i}", strike(rng, fast, body, ring), fast)
    write("bell", bell(fast), fast)
    write("carriage_return", carriage_return(rng, fast), fast)
    write("ratchet_tick", ratchet_tick(rng, fast), fast)
    write("sheet_release", sheet_release(rng, soft), soft)
    write("tape", tape(rng, fast), fast)
    write("burn_loop", burn_loop(rng, soft), soft)
    write("mist_whoosh", mist_whoosh(rng, soft), soft)
    write("inhale", inhale(rng, soft), soft)
    write("globe_swish", globe_swish(rng, soft), soft)
    write("music_box_phrase", music_box_phrase(soft), soft)


    # Its own seed, so the clips added after it on the shared rng stay the same.
    write("card_tick", card_tick(random.Random(1016), fast), fast)
    shelf = random.Random(1018)
    write("book_slide", book_slide(shelf, soft), soft)
    write("book_open", book_open(shelf, fast), fast)
    # The draws of the page flip the leaf sounds replaced, so the ring tick after them stays the same.
    noise(seconds(0.14, fast), shelf)
    noise(seconds(0.14, fast), shelf)
    write("ring_tick", ring_tick(shelf, fast), fast)
    leaf = random.Random(1019)
    write("page_turn", page_turn(leaf, fast), fast)
    write("page_land", page_land(leaf, fast), fast)
    bag = random.Random(1021)
    write("bag_drop", bag_drop(bag, fast), fast)
    write("bag_lift", bag_lift(bag, fast), fast)
    write("bag_tip", bag_tip(bag, fast), fast)
    sticker = random.Random(1021)
    write("sticker_peel", sticker_peel(sticker, fast), fast)
    write("sticker_press", sticker_press(sticker, fast), fast)
    write("sticker_settle", sticker_settle(sticker, fast), fast)
    tin = random.Random(1021)
    write("tin_tunk", tin_tunk(tin, fast), fast)
    write("flag_twang", flag_twang(tin, fast), fast)
    write("door_creak", door_creak(tin, fast), fast)
    write("envelope_slip", envelope_slip(tin, fast), fast)
    write("mail_tick", mail_tick(fast), fast)
    lock = random.Random(1021)
    write("padlock_clunk", padlock_clunk(lock, fast), fast)
    write("padlock_pop", padlock_pop(lock, fast), fast)
    write("padlock_rattle", padlock_rattle(lock, fast), fast)
    write("padlock_swing", padlock_swing(lock, fast), fast)
    cup = random.Random(1022)
    write("pencil_clink", pencil_clink(cup, fast), fast)
    write("pencil_lift", pencil_lift(cup, fast), fast)
    write("pencil_pick", pencil_pick(cup, fast), fast)
    locket = random.Random(1022)
    write("locket_open", locket_open(locket, fast), fast)
    write("locket_snap", locket_snap(locket, fast), fast)
    write("locket_place", locket_place(locket, fast), fast)
    write("locket_lift", locket_lift(locket, fast), fast)
    write("locket_back", locket_back(locket, fast), fast)
    write("locket_chain", locket_chain(locket, fast), fast)
    for name, clip in birdcage_clips(random.Random(1022), fast).items():
        write(name, clip, fast)
    zipper = random.Random(1022)
    write("zip_clack", zip_clack(zipper, fast), fast)
    write("zip_tick", zip_tick(zipper, fast), fast)
    write("zip_teeth", zip_teeth(zipper, fast), fast)
    write("zip_lift", zip_lift(zipper, fast), fast)
    keys = random.Random(1022)
    write("key_tink", key_tink(keys, fast), fast)
    write("key_clack", key_clack(keys, fast), fast)
    write("key_lift", key_lift(keys, fast), fast)
    fan = random.Random(1022)
    write("paperfan_fwap", paperfan_fwap(fan, fast), fast)
    write("paperfan_click", paperfan_click(fan, fast), fast)
    write("paperfan_swish", paperfan_swish(fan, fast), fast)
    write("paperfan_clack", paperfan_clack(fan, fast), fast)
    note = random.Random(1022)
    write("note_grain", note_grain(note, fast), fast)
    write("note_tick", note_tick(note, fast), fast)
    write("note_rip", note_rip(note, fast), fast)
    write("note_stick", note_stick(note, fast), fast)
    write("note_pat", note_pat(note, fast), fast)
    write("note_lift", note_lift(note, fast), fast)
    roller = random.Random(1027)
    write("roller_dip", roller_dip(roller, fast), fast)
    write("roller_set", roller_set(roller, fast), fast)
    write("roller_roll", roller_roll(roller, fast), fast)
    press = random.Random(1027)
    write("press_pour", press_pour(press, fast), fast)
    write("press_rise", press_rise(press, fast), fast)
    write("press_tick", press_tick(press, fast), fast)
    write("press_tink", press_tink(press, fast), fast)
    write("press_glug", press_glug(press, fast), fast)
    write("press_lift", press_lift(press, fast), fast)
    write("press_hiss", press_hiss(press, soft), soft)
    copier = random.Random(1027)
    write("copier_rise", copier_rise(copier, fast), fast)
    write("copier_lidup", copier_lidup(copier, fast), fast)
    write("copier_thunk", copier_thunk(copier, fast), fast)
    write("copier_slap", copier_slap(copier, fast), fast)
    write("copier_beep", copier_beep(copier, fast), fast)
    write("copier_hum", copier_hum(copier, fast), fast)
    write("copier_paper", copier_paper(copier, fast), fast)
    write("copier_feed", copier_feed(copier, fast), fast)
    write("copier_lift", copier_lift(copier, fast), fast)
    write("copier_settle", copier_settle(copier, fast), fast)
    write("copier_tick", copier_tick(copier, fast), fast)
    rack = random.Random(1027)
    write("pigeonhole_lift", pigeonhole_lift(rack, fast), fast)
    write("pigeonhole_fold", pigeonhole_fold(rack, fast), fast)
    write("pigeonhole_slide", pigeonhole_slide(rack, fast), fast)
    write("pigeonhole_tock", pigeonhole_tock(rack, fast), fast)
    write("pigeonhole_rack", pigeonhole_rack(rack, fast), fast)
    write("pigeonhole_tick", pigeonhole_tick(rack, fast), fast)
    crt = random.Random(1027)
    write("crt_off", crt_off(crt, fast), fast)
    write("crt_fly", crt_fly(crt, fast), fast)
    write("crt_on", crt_on(crt, fast), fast)
    for name, clip in band_clips(random.Random(1027), fast).items():
        write(name, clip, fast)
    coins = random.Random(1027)
    write("coin_clink", coin_clink(coins, fast), fast)
    write("coin_rattle", coin_rattle(coins, fast), fast)
    write("coin_tick", coin_tick(coins, fast), fast)
    write("coin_tip", coin_tip(coins, fast), fast)
    write("coin_out", coin_out(coins, fast), fast)
    write("coin_thunk", coin_thunk(coins, fast), fast)
    ring = random.Random(1027)
    write("decoder_tick", decoder_tick(ring, fast), fast)
    write("decoder_settle", decoder_settle(ring, fast), fast)
    write("decoder_done", decoder_done(ring, fast), fast)
    write("decoder_back", decoder_back(ring, fast), fast)
    spider = random.Random(1028)
    write("spider_arm", spider_arm(spider, fast), fast)
    write("spider_disarm", spider_disarm(spider, fast), fast)
    write("spider_patter", spider_patter(spider, fast), fast)
    write("spider_climb", spider_climb(spider, soft), soft)
    write("spider_spin", spider_spin(spider, fast), fast)
    write("spider_catch", spider_catch(spider, fast), fast)
    write("spider_settle", spider_settle(spider, fast), fast)
    write("spider_empty", spider_empty(spider, fast), fast)
    for name, clip in grave_clips(random.Random(1028), fast).items():
        write(name, clip, fast)
    # At 22050 Hz: the hiss sits at 5.2 kHz and the bowls under 1.1 kHz, and the bowl's 3.6 s stay
    # under the clip size limit.
    for name, clip in sand_clips(random.Random(1108), soft).items():
        write(name, clip, soft)
    lantern = random.Random(1028)
    write("lantern_strike", lantern_strike(lantern, fast), fast)
    write("lantern_catch", lantern_catch(lantern, fast), fast)
    write("lantern_blow", lantern_blow(lantern, fast), fast)
    write("lantern_crackle", lantern_crackle(lantern, fast), fast)
    frost = random.Random(1108)
    for name, clip in frost_clips(frost, fast).items():
        write(name, clip, fast)
    write("frost_hiss", frost_hiss(frost, soft), soft)
    for name, clip in underdrawing_clips(random.Random(1218), fast).items():
        write(name, clip, fast)
    for name, clip in marble_clips(random.Random(1218), fast).items():
        write(name, clip, fast)
    for name, clip in ship_clips(random.Random(1218), fast).items():
        write(name, clip, fast)
    for name, clip in cloud_clips(random.Random(1218), fast, soft).items():
        write(name, clip, soft if name == "cloud_hiss" else fast)
    # At 22050 Hz: nothing in them is over 5.2 kHz, and the glow's 1.6 s stay small.
    for name, clip in watermark_clips(random.Random(1218), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the clips sit under 4.2 kHz, and the pour's 2.4 s stays small.
    for name, clip in amber_clips(random.Random(1218), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest partial, the top tink's, sits at 6.5 kHz.
    for name, clip in crystal_clips(random.Random(1218), soft).items():
        write(name, clip, soft)
    for name, clip in sculpture_clips(random.Random(1218), fast).items():
        write(name, clip, fast)
    for name, clip in treering_clips(fast).items():
        write(name, clip, fast)
    # At 22050 Hz: the slide sits around 2.6 kHz, and its 2 s loop stays small.
    for name, clip in stripes_clips(random.Random(1222), soft).items():
        write(name, clip, soft)
    for name, clip in stereo_clips(random.Random(1222), fast).items():
        write(name, clip, fast)
    # At 22050 Hz: nothing in them is over 2.6 kHz.
    for name, clip in secretmirror_clips(random.Random(1222), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest thing in them is the paper's 3.2 kHz.
    for name, clip in charcoal_clips(random.Random(1222), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the turn's hush and the street sit under 1 kHz, and are the long ones.
    for name, (rate, clip) in pinhole_clips(random.Random(1222), fast, soft).items():
        write(name, clip, rate)
    # At 22050 Hz: the highest band, the swish's, sits under 4 kHz, and the fall's 3.2 s stay small.
    for name, clip in footprints_clips(random.Random(1222), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest partial, the top note's third, sits at 2.4 kHz.
    for name, clip in pianoroll_clips(soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest ping is at 2.6 kHz and the flow is under 500 Hz.
    for name, clip in vanishingglass_clips(random.Random(1222), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest band, the breath's, starts at 2.1 kHz.
    for name, clip in coldbreath_clips(random.Random(1231), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest band, the bright rustle's, sits around 3 kHz.
    for name, clip in leafveins_clips(random.Random(1231), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest partial, the ting's third, sits at 4 kHz.
    for name, clip in ghost_clips(random.Random(1231), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest band, the pick's, sits under 2 kHz.
    for name, (rate, clip) in sunprint_clips(random.Random(1231), soft).items():
        write(name, clip, rate)
    # At 22050 Hz: the highest band, the tick's, sits at 4.2 kHz.
    for name, clip in calendar_clips(random.Random(1231), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest thing in them is the top chime at 3.1 kHz.
    for name, clip in geode_clips(random.Random(1231), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest thing in them is the tick's partial at 3.4 kHz.
    for name, clip in ribbedglass_clips(random.Random(1231), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest band, the second needle's, sits at 2.8 kHz.
    for name, clip in knittedwool_clips(random.Random(1231), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest thing in them is the pop's click at 3.1 kHz.
    for name, clip in sinkplug_clips(random.Random(1231), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest band, the seal's, tops out at 900 Hz.
    for name, clip in fridgedoor_clips(random.Random(101), soft).items():
        write(name, clip, soft)
    # At 8000 Hz: the hum is two tones under 250 Hz.
    write("fridgedoor_hum", fridgedoor_hum(8000), 8000)
    # At 22050 Hz: the highest thing in them is the ring's top partial at 4.8 kHz.
    for name, clip in waterglass_clips(random.Random(1231), soft).items():
        write(name, clip, soft)
    write("bedsheet_low", bedsheet_wind(random.Random(1232), soft, 500), soft)
    write("bedsheet_high", bedsheet_wind(random.Random(1233), soft, 1500), soft)
    # At 22050 Hz: the sizzle is a band round 4.6 kHz.
    for name, clip in buttermelt_clips(random.Random(1231), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the drop's glide ends at 1150 Hz.
    for name, clip in teasteep_clips(random.Random(3141), soft).items():
        write(name, clip, soft)
    for name, clip in soapdrop_clips(random.Random(104), soft).items():
        write(name, clip, soft)
    # At 22050 Hz: the highest band, the rustle's, starts at 3.2 kHz.
    for name, clip in puffernylon_clips(random.Random(1231), soft).items():
        write(name, clip, soft)


if __name__ == "__main__":
    main()
