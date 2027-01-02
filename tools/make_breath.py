"""Makes the breath of the one whom the player plays. He has no voice and no words, because everybody thinks his own, but he is alive.

Nobody has been recorded for it. A breath is noise that the mouth and the throat give a shape, and this shape is taken from breaths between the words of the
story: how loud each part of the spectrum is from the beginning to the end. New noise goes through it, as long and as strong as it is needed.
"""
import os, numpy as np, soundfile as sf
from scipy.ndimage import gaussian_filter1d
from make_sounds import SR, OUT, ogg, bp, lp, hp, T, hall, at

rng = np.random.default_rng(31); N, H = 1024, 128; WIN = np.hanning(N + 1)[:-1]
# recording, from, to
THERE = {'in1': ('canteen/guard2b', .02, .50), 'in2': ('alarm/guard4', 3.72, 4.16), 'in3': ('fx/guard/breath', .50, .98), 'in4': ('ram/vera7_near', .68, 1.10),
    'out1': ('fx/guard/breath', 1.06, 1.56), 'out2': ('fx/guard/breath', .02, .44), 'out3': ('fx/oskar/breath', 0, .62), 'out4': ('alarm/guard3', 2.20, 2.72),
    'sob1': ('after/yuna4', 1.27, 1.55), 'sob2': ('after/yuna4', 1.60, 1.86), 'sob3': ('after/yuna4', 1.90, 2.30)}
FREQ = np.fft.rfftfreq(N, 1 / SR); KNOWN = {}

def shape(name):
    """Loudness over time and frequency, smooth in both."""
    if name not in KNOWN:
        f, a, b = THERE[name]; x, sr = sf.read(os.path.join(OUT, 'story', f + '.ogg')); x = np.pad((x if x.ndim == 1 else x.mean(1))[int(a * sr):int(b * sr)], 512)
        s = np.array([np.abs(np.fft.rfft(x[i:i + 1024] * np.hanning(1024))) ** 2 for i in range(0, x.size - 1024, 64)]); s = gaussian_filter1d(gaussian_filter1d(s, 3, axis=1), 5, axis=0)
        s = np.array([np.interp(FREQ, np.fft.rfftfreq(1024, 1 / sr), q) for q in s]); KNOWN[name] = s / s.mean()
    return KNOWN[name]

def breath(names, sec, rise=.25, fall=.45, wider=1., bright=0., shake=0., hold=1.):
    """@param names whose shape, mixed, @param rise, fall part of the time in which it comes and goes, @param wider of the throat, @param bright decibels for each octave above 1 kHz, @param shake how much it trembles"""
    k = int(sec * SR / H) + N // H; u = np.linspace(0, 1, k); S = 0
    for n in names:
        s = shape(n); i = np.clip(.12 + .76 * u, 0, 1) * (s.shape[0] - 1); j = i.astype(int); q = (i - j)[:, None]; S = S + (s[j] * (1 - q) + s[np.minimum(j + 1, s.shape[0] - 1)] * q) * rng.uniform(.6, 1)
    S = np.array([np.interp(FREQ / wider, FREQ, q) for q in S]); S = S / S.mean(1, keepdims=True)
    loud = np.minimum(1, np.minimum((u / rise) ** 1.3, ((1 - u) / fall) ** 1.5)) ** hold; loud = loud * np.exp(.13 * gaussian_filter1d(rng.standard_normal(k), 2.2) * 2)
    if shake: loud *= 1 - shake * (.5 + .5 * np.sin(2 * np.pi * np.cumsum(9.5 + 1.6 * gaussian_filter1d(rng.standard_normal(k), 6) * 3) * H / SR + rng.uniform(0, 6)))
    A = np.sqrt(S) * (np.maximum(FREQ, 60) / 1000) ** (bright / 6.02) * loud[:, None]; x = np.zeros(k * H + N)
    for i in range(k): x[i * H:i * H + N] += np.fft.irfft(A[i] * (rng.standard_normal(FREQ.size) + 1j * rng.standard_normal(FREQ.size))) * WIN
    x = hp(x, 130); return x / np.abs(x).max()

def out(name, x, peak): ogg('breath/' + name, x, peak=peak, q=4)

def free():
    u = rng.uniform; ins, outs = ['in1', 'in2', 'in3', 'in4'], ['out1', 'out2', 'out3', 'out4']; two = lambda l: list(rng.choice(l, 2, replace=False))
    for i in range(3):
        out(f'calm_in{i + 1}', breath(two(ins), u(.85, 1.1), .45, .35, u(.95, 1.02), -1.5), .30); out(f'calm_out{i + 1}', breath(two(outs), u(1.1, 1.4), .18, .75, u(.93, 1.0), -2.5), .28)
        # afraid: it trembles on its way in and out
        out(f'fear_in{i + 1}', breath(two(ins), u(.50, .68), .2, .25, u(1.0, 1.06), .5, .62), .50); out(f'fear_out{i + 1}', breath(two(outs), u(.6, .85), .12, .6, u(.98, 1.05), -.5, .55), .46)
        # all at once
        out(f'gasp{i + 1}', breath(two(ins), u(.30, .38), .55, .16, u(1.02, 1.08), 1.5), .72)
        deep = breath(two(ins), u(.75, .95), .5, .25, u(.94, 1.0), -1); long = breath(two(outs), u(1.5, 1.9), .10, .85, u(.92, .97), -2.5)
        out(f'sigh{i + 1}', at(deep.size / SR + long.size / SR + .2, (0, deep * .55), (deep.size / SR + .03, long)), .52)
        # cheeks full of air, and then it is over
        puff = lp(breath(two(outs), u(1.1, 1.4), .06, .8, .9, -4), 1500); out(f'relief{i + 1}', puff * (1 + .3 * np.sin(2 * np.pi * np.cumsum(np.linspace(24, 15, puff.size)) / SR)), .58)
        # through the teeth
        teeth = hp(breath(['in1', 'in4'], u(.45, .6), .25, .3, 1.1, 4), 2300); back = breath(two(outs), u(.55, .75), .1, .7, .98, -1, .5); out(f'pain{i + 1}', at(teeth.size / SR + back.size / SR + .25, (0, teeth * .8), (teeth.size / SR + .12, back * .8)), .55)
        sobs = [breath([f'sob{j}'], u(.20, .27), .3, .3, u(.95, 1.0), -1.5) for j in (1, 2, 3)]; last = breath(two(outs), u(.7, .95), .12, .75, 1, -1.5, .6); t = [0, .30, .58, .98]; out(f'sob{i + 1}', at(2.1, *[(a, y * k) for a, y, k in zip(t, sobs + [last], (.7, .85, 1, .8))]), .52)
    for i in range(4):
        out(f'run_in{i + 1}', breath(two(ins), u(.34, .42), .35, .3, u(.98, 1.03), 0), .55); out(f'run_out{i + 1}', breath(two(outs), u(.36, .48), .12, .6, u(.95, 1.0), -1), .60)

def mask():
    """In the cockpit: air that comes out of a hose when he draws it, and goes out through a valve."""
    u = rng.uniform
    for i in range(4):
        d = u(.75, .98); x = breath(['in1', 'in3'], d, .22, .2, 1.05, 1); hiss = bp(rng.standard_normal(x.size), 1700, 5600); hiss *= np.interp(np.arange(x.size) / x.size, (0, .06, .7, .86, 1), (0, 1, .8, 0, 0)) / np.abs(hiss).max()
        click = np.exp(-T(.03) * 260) * np.sin(2 * np.pi * 640 * T(.03)); box = lambda y: y + .8 * bp(y, 520, 880) + .5 * bp(y, 1500, 1900)
        out(f'mask_in{i + 1}', box(at(d + .25, (0, click * .35), (.01, lp(x, 3200) * .7), (.01, hiss * .42), (d * .84, click * .22))), .42)
        d = u(.8, 1.15); y = lp(breath(['out1', 'out3'], d, .1, .7, .9, -2), 1150); flap = 1 - .45 * (.5 + .5 * np.sin(2 * np.pi * np.cumsum(np.full(y.size, u(31, 38))) / SR)) * np.interp(np.arange(y.size) / y.size, (0, .1, .5, 1), (1, 1, .4, 0))
        out(f'mask_out{i + 1}', box(at(d + .2, (0, click * .28), (.005, y * flap))), .42)
    for i in range(3):
        # pressed against the weight of a tight turn: shut, a little air, shut again
        a = lp(breath(['out2'], u(.16, .2), .08, .5, 1, 0), 2600); b = lp(breath(['in3'], u(.16, .22), .3, .2, 1.08, 2), 4200); thump = np.exp(-T(.06) * 90) * np.sin(2 * np.pi * 150 * T(.06))
        out(f'mask_press{i + 1}', at(.75, (0, thump * .5), (.01, a), (.27, b * .8), (.47, thump * .6)), .46)

if __name__ == '__main__': free(); mask()
