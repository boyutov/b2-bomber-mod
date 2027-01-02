"""Synthesizes what flies past somebody: the engines of aircraft and rockets, and bullets.

The engines are loops of noise and tones, as somebody would hear them who flies along. The way to the ear is added while the game runs, see AirSynth:
how long the sound takes, so that everything gets higher and lower by itself, what comes back from the ground, and what the air swallows.
"""
import os, sys, numpy as np, soundfile as sf
from make_sounds import SR, OUT, ogg, loop_noise, loop_tone, band, bp, lp, hp, T, hall, modes, at

rng = np.random.default_rng(23)

def flat(lo, hi, slope):
    """A wide hump: rises below lo, falls with the given power above it, and ends at hi."""
    return lambda f: np.where(f > 4, (f / lo) ** 1.4 / (1 + (f / lo) ** 2) ** ((1.4 + slope) / 2) / (1 + (f / hi) ** 6), 0)

# ---- the engine itself ------------------------------------------------------------------------------------------------------------------------

def whine(sec, blades, shaft, seed):
    """The compressor: one tone with its sisters, and between them the saw of the blades, each a little different."""
    r = np.random.default_rng(seed); x = np.zeros(int(sec * SR))
    for k in range(4, int(blades / shaft * 1.9)):
        near = np.exp(-((k * shaft - blades) / (blades * .34)) ** 2); x += near * (.25 + r.random()) * loop_tone(sec, k * shaft, .5 + r.random(), .2 + .5 * r.random()) * np.roll(1 + .35 * loop_noise(sec, band(.5, 4, .4), seed + k) / 2.2, r.integers(SR))
    x += 1.5 * loop_tone(sec, blades, 1.1, .3) + .6 * loop_tone(sec, blades * 2.02, 1.4, .4)
    x = x / x.std(); hiss = loop_noise(sec, flat(blades * 1.6, 9500, .6), seed + 90)
    return (x + .75 * hiss) * (1 + .12 * loop_noise(sec, band(2, 12, .3), seed + 91))

def roar(sec, peak, seed):
    """The torn air behind the nozzle."""
    x = loop_noise(sec, flat(peak, 7000, 1.05), seed); gust = loop_noise(sec, band(1.2, 9, .5), seed + 1)
    return x * (1 + .20 * np.clip(gust, -2, 2))

def crackle(sec, seed):
    """Full afterburner: hundreds of little shocks a second, all of them upwards, that tear like cloth."""
    r = np.random.default_rng(seed); n = int(sec * SR); x = np.zeros(n)
    for _ in range(int(sec * 210)):
        i = r.integers(n); k = int(SR * r.uniform(.0012, .006)); a = r.random() ** 3.2 * 5 + .25; s = np.linspace(1, -.55, k) * np.exp(-np.linspace(0, 1.6, k)); j = (i + np.arange(k)) % n; x[j] += a * s
    x = np.fft.irfft(np.fft.rfft(x) * (np.fft.rfftfreq(n, 1 / SR) > 60), n); x /= x.std()
    tear = np.exp(.9 * loop_noise(sec, flat(420, 5000, .7), seed + 1)); tear = (tear - tear.mean()) / tear.std()
    return (x + .8 * tear) * (1 + .3 * np.clip(loop_noise(sec, band(3, 26, .3), seed + 2), -1.5, 2.5))

def aircraft():
    s = 6.
    ogg('air/whine', whine(s, 2650, 168, 401), peak=.8)
    ogg('air/roar', roar(s, 210, 411), peak=.89)
    ogg('air/crackle', np.tanh(crackle(s, 421) * .42), peak=.89)
    # those with four large engines
    ogg('air/whine_big', whine(s, 1380, 74, 441), peak=.8)
    ogg('air/roar_big', roar(s, 105, 451), peak=.89)
    # a rocket: nothing but hiss and thunder
    ogg('air/rocket', loop_noise(4., flat(900, 9000, .5), 901) + .8 * roar(4., 260, 903), peak=.85)

# ---- bullets ------------------------------------------------------------------------------------------------------------------------------------------

def grit(sec, n, lo, hi, late=.02):
    """Small things that come down again."""
    x = np.zeros(int(sec * SR))
    for _ in range(n):
        i = int((late + rng.random() ** 1.7 * (sec - late - .03)) * SR); k = int(SR * rng.uniform(.002, .012)); k = min(k, x.size - i); x[i:i + k] += rng.standard_normal(k) * np.exp(-np.arange(k) / k * 5) * rng.random() ** 2
    return bp(x, lo, hi)

def bullets():
    for i in range(6):
        # it is faster than its own sound: one clap of two edges less than a thousandth of a second apart, and the torn air behind it
        gap = int(SR * rng.uniform(.0005, .0009)); n = int(.34 * SR); x = np.zeros(n); x[40] = 1; x[40 + gap] = -.9; x = hp(x, 700) * 9 + lp(x, 2600) * 5
        t = T(.34); hiss = bp(rng.standard_normal(n), 1100, 7800) * (np.exp(-t * rng.uniform(110, 150)) + .16 * np.exp(-t * rng.uniform(22, 32))) * np.clip((t - .0008) / .001, 0, 1)
        f = np.exp(np.interp(t, (0, .05, .34), np.log((rng.uniform(4200, 5400), 2600, 1500)))); sing = np.sin(2 * np.pi * np.cumsum(f) / SR) * np.exp(-t * 34) * .07
        y = x / np.abs(x).max() * 1.5 + .62 * hiss / np.abs(hiss).max() + sing; back = np.zeros(n); d = int(SR * rng.uniform(.011, .026)); back[d:] = lp(y, 1500)[:-d] * .34
        ogg(f'shot/crack{i + 1}', np.tanh((y + back) * 1.4), peak=.9)
    for i in range(4):
        # close to the ear: only air, and it is over at once
        t = T(.30); k = np.exp(-((t - .085) / .030) ** 2); f = np.interp(t, (0, .07, .1, .3), (5200, 4700, 2100, 1500)) * rng.uniform(.9, 1.1)
        ogg(f'shot/whiz{i + 1}', (bp(rng.standard_normal(t.size), 1200, 7000) * .55 + np.sin(2 * np.pi * np.cumsum(f) / SR + 3 * loop_noise(.30, band(40, 400, .5), 950 + i)[:t.size]) * .8) * k, peak=.85)
        # one that has hit something hard and tumbles away
        t = T(.95); f = np.interp(t, (0, .1, .95), (rng.uniform(2300, 3000), rng.uniform(2000, 2400), rng.uniform(700, 1000))); spin = 1 + .8 * np.sin(2 * np.pi * np.cumsum(np.interp(t, (0, .95), (rng.uniform(95, 130), 46))) / SR)
        ogg(f'shot/ricochet{i + 1}', hall(at(1.0, (0, bp(rng.standard_normal(int(.05 * SR)), 1500, 8000) * np.exp(-T(.05) * 120) * 2.2), (.004, (np.sin(2 * np.pi * np.cumsum(f) / SR) + .3 * np.sin(4.1 * np.pi * np.cumsum(f) / SR)) * spin * np.exp(-t * 4.2) * np.clip(t / .01, 0, 1) * .55)), .8, .2, 2600), peak=.7)
    for i in range(4):
        r = rng.uniform
        thud = lambda f, d, k: (np.sin(2 * np.pi * np.cumsum(f * (1 + 1.3 * np.exp(-T(.4) * 75))) / SR) * np.exp(-T(.4) * d) + lp(rng.standard_normal(int(.4 * SR)), f * 3.2) * np.exp(-T(.4) * d * 1.25) * 3.4) * k
        # earth swallows it
        ogg(f'shot/soil{i + 1}', at(.6, (0, thud(r(118, 150), 24, 1.5)), (.0, bp(rng.standard_normal(int(.2 * SR)), 260, 1500) * np.exp(-T(.2) * 30) * 1.15), (.0, grit(.58, 34, 500, 4200, .05) * 1.1)), peak=.85)
        ogg(f'shot/stone{i + 1}', hall(at(.6, (0, bp(rng.standard_normal(int(.12 * SR)), 1100, 8500) * np.exp(-T(.12) * 78) * 2.5), (0, thud(r(130, 170), 34, .9)), (0, modes(.2, (r(1500, 2100), r(2700, 3500)), (46, 62), (.35, .25))), (0, grit(.58, 46, 1400, 7800, .03) * 1.3)), .5, .16, 2600), peak=.85)
        ogg(f'shot/metal{i + 1}', hall(at(.8, (0, bp(rng.standard_normal(int(.06 * SR)), 1400, 9000) * np.exp(-T(.06) * 130) * 1.7), (0, modes(.75, [h * r(.94, 1.06) for h in (410, 830, 1370, 2210, 3390, 4720)], (9, 12, 15, 20, 28, 40), (.55, .9, .8, .55, .4, .25))), (0, thud(150, 40, .5))), .5, .14, 3200), peak=.8)
        ogg(f'shot/wood{i + 1}', at(.45, (0, modes(.35, (r(190, 240), r(430, 520), r(900, 1200)), (26, 34, 48), (1.3, .8, .4))), (0, bp(rng.standard_normal(int(.1 * SR)), 900, 5200) * np.exp(-T(.1) * 70) * 1.3), (0, grit(.4, 18, 900, 5200, .02))), peak=.8)
        t = T(.8); ogg(f'shot/water{i + 1}', at(.8, (0, thud(r(160, 220), 42, .7)), (.0, bp(rng.standard_normal(t.size), 700, 6200) * np.clip(t / .018, 0, 1) * np.exp(-t * 9.5) * .9), (.05, np.sin(2 * np.pi * np.cumsum(np.interp(t, (0, .09), (r(380, 460), r(820, 980)))) / SR) * np.exp(-t * 34) * .6)), peak=.7)
        # into the own aircraft: one feels it more than one hears it
        ogg(f'shot/hull{i + 1}', hall(at(.7, (0, thud(r(88, 112), 17, 1.5)), (0, modes(.6, [h * r(.93, 1.07) for h in (152, 312, 505, 830)], (14, 17, 22, 30), (1.0, 1.0, .8, .45))), (.0, bp(rng.standard_normal(int(.3 * SR)), 420, 2100) * np.exp(-T(.3) * 26) * .9), (.06, modes(.4, (r(900, 1300), r(1700, 2300)), (16, 22), (.10, .07)))), .35, .2, 900), peak=.9)
    # the cannon of somebody else: near it rips, far away only the thumps arrive
    n = 30; hit = lambda: (np.sin(2 * np.pi * (96 + 70 * np.exp(-T(.30) * 50)) * T(.30)) * np.exp(-T(.30) * 19) * 2 + lp(rng.standard_normal(int(.3 * SR)), 420) * np.exp(-T(.30) * 24) * 7) * rng.uniform(.7, 1.2)
    k = int(1.2 * SR); x = at(1.2 + .9, *[(j * .04 + rng.uniform(0, .004), hit()) for j in range(n)]); y = x[:k].copy(); y[:x.size - k] += x[k:]
    ogg('shot/cannon_far', lp(y, 900), peak=.89)

def raw(to):
    """The loops as plain numbers, for tools/soundtest."""
    os.makedirs(to, exist_ok=True)
    for name in ('air/whine', 'air/roar', 'air/crackle', 'air/whine_big', 'air/roar_big', 'air/rocket', 'cannon', 'shot/cannon_far'):
        x, sr = sf.read(os.path.join(OUT, name + '.ogg'), dtype='float32'); assert sr == SR
        (x if x.ndim == 1 else x.mean(1)).tofile(os.path.join(to, {'cannon': 'gun', 'shot/cannon_far': 'gun_far'}.get(name, os.path.basename(name)) + '.f32'))

if __name__ == '__main__':
    if sys.argv[1:2] == ['raw']: raw(sys.argv[2])
    else: aircraft(); bullets()
