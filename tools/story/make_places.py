"""What the places of the story sound like when nobody speaks: the hum of a hangar, a full canteen, wind and waves, a town, rooms with instruments, the base
in flames. Everything is made from noise and tones, only the murmur in the canteen is made from the voices of the story themselves, so many at once that
nobody can be understood.

Every place has a bed, which is a loop in stereo without a seam, and some of them have short sounds that come now and then. Writes sounds/place and their
entries in sounds.json. Client: story/Ambience.java."""
import json, os, subprocess, sys
import numpy as np
import soundfile as sf
from scipy.signal import butter, sosfilt, resample_poly

HERE = os.path.dirname(os.path.abspath(__file__)); ASSETS = os.path.join(HERE, '../../src/main/resources/assets/b2')
SR = 32000
R = np.random.default_rng(77)


def heard(x):
    """Only what an ear hears of it, and the small speakers of a laptop: hardly anything of the deep tones (A-weighting)."""
    f = np.maximum(np.fft.rfftfreq(x.shape[-1], 1 / SR), 1) ** 2
    return np.fft.irfft(np.fft.rfft(x) * 1.2589 * 12194 ** 2 * f ** 2 / ((f + 20.6 ** 2) * np.sqrt((f + 107.7 ** 2) * (f + 737.9 ** 2)) * (f + 12194 ** 2)), x.shape[-1])


def ogg(name, x, loud, peak, q):
    """@param x one or two rows, @param loud how loud it is for an ear: a bed on average, a single sound in its loudest tenth of a second"""
    x = np.atleast_2d(np.asarray(x, float)); x = x - x.mean(1, keepdims=True); n = SR // 10; e = (heard(x) ** 2).mean(0)
    x = x * loud / np.sqrt(e.mean() if len(x) == 2 else e[:max(1, e.size // n) * n].reshape(-1, min(n, e.size)).mean(1).max()); x = x * min(1, peak / np.abs(x).max())
    p = f'{ASSETS}/sounds/place/{name}.ogg'; os.makedirs(os.path.dirname(p), exist_ok=True)
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(SR), '-ac', str(len(x)), '-i', '-', '-c:a', 'libvorbis', '-q:a', str(q), p], input=(x.T * 32767).astype('<i2').tobytes(), check=True)
    return x


def T(sec): return np.arange(int(sec * SR)) / SR
def noise(sec): return R.standard_normal(int(sec * SR))
def sos(x, f, kind, o=2): return sosfilt(butter(o, f, kind, fs=SR, output='sos'), x)
def lp(x, f, o=2): return sos(x, f, 'low', o)
def hp(x, f, o=2): return sos(x, f, 'high', o)
def bp(x, lo, hi, o=2): return sos(x, [lo, hi], 'band', o)
def modes(sec, hz, decay, amp): t = T(sec); return sum(a * np.sin(2 * np.pi * h * t + R.random() * 6) * np.exp(-t * d) for h, d, a in zip(hz, decay, amp))


# ---- loops: everything in them goes around in a circle --------------------------------------------------------------------------------------

def shape(*points):
    """A spectrum from corners. @param points frequency and decibels"""
    f, d = np.log([p[0] for p in points]), [p[1] for p in points]
    return lambda x: 10 ** (np.interp(np.log(np.maximum(x, 1)), f, d) / 20)


def bed(sec, spectrum, wide=True):
    """Noise that repeats without a seam. Low tones come from everywhere, high ones from both sides."""
    n = int(sec * SR); f = np.fft.rfftfreq(n, 1 / SR); grain = lambda: np.exp(2j * np.pi * R.random(f.size)) * np.sqrt(-np.log(R.random(f.size) + 1e-12))
    m = spectrum(f); m[0] = 0
    if not wide: return np.fft.irfft(m * grain(), n)
    k = np.clip(1.05 - np.log2(np.maximum(f, 1) / 90) * .16, .25, .97); mid = grain()
    x = np.array([np.fft.irfft(m * (k * mid + np.sqrt(1 - k * k) * grain()), n) for _ in range(2)])
    return x / np.sqrt((x ** 2).mean())


def slow(sec, lo, hi, depth):
    """Something that swells and sinks, around 1."""
    n = int(sec * SR); f = np.fft.rfftfreq(n, 1 / SR); on = (f >= lo) & (f <= hi)
    x = np.fft.irfft(np.where(on, np.exp(2j * np.pi * R.random(f.size)), 0), n); return np.maximum(0, 1 + depth * x / x.std())


def hum(sec, hz, depth=0., wob=.2):
    """A tone that fits into the loop."""
    t = T(sec); c = round(hz * sec) / sec; w = max(1, round(wob * sec)) / sec
    return np.sin(2 * np.pi * c * t + depth * np.sin(2 * np.pi * w * t + R.random() * 6) + R.random() * 6)


def room(sec, tone, early=.03):
    """The answer of a room, one for each ear."""
    n = int(sec * SR); out = []
    for _ in range(2):
        x = lp(R.standard_normal(n), tone, 1) * np.exp(-np.arange(n) / SR * 6.9 / sec) * np.clip(np.arange(n) / SR / early, 0, 1)
        for _ in range(7): i = int(R.uniform(.004, early * 1.6) * SR); x[i] += R.choice((-1, 1)) * R.uniform(3, 7)
        out.append(x / np.sqrt((x ** 2).sum()))
    return np.array(out)


def ring(x, answer, mix):
    """What hangs over the end of the loop comes in again at its beginning."""
    n = x.shape[-1]; x = np.atleast_2d(x); x = np.repeat(x, 2, 0) if len(x) == 1 else x
    w = np.zeros((2, n)); m = min(n, answer.shape[1]); w[:, :m] = answer[:, :m]
    return (1 - mix) * x + mix * np.fft.irfft(np.fft.rfft(x) * np.fft.rfft(w), n)


def put(to, at, x, pan=0., loud=1.):
    """Lays a sound into a loop. @param pan -1 left to 1 right"""
    n = to.shape[1]; i = (int(at * SR) + np.arange(len(x))) % n; a = (pan + 1) * np.pi / 4
    np.add.at(to[0], i, x * loud * np.cos(a)); np.add.at(to[1], i, x * loud * np.sin(a))


# ---- single sounds -------------------------------------------------------------------------------------------------------------------------------

def clank(big):
    """A bar of steel that falls or is laid down."""
    f = R.uniform(150, 330) if big else R.uniform(420, 900); ratio = np.array([1, 2.76, 5.40, 8.93, 1.87, 3.9]); hz = f * ratio * R.uniform(.985, 1.015, 6); hz = hz[hz < 9000]
    x = modes(2.4, hz, R.uniform(3, 7, hz.size) * (1 + hz / 2600), R.uniform(.4, 1, hz.size) / (1 + hz / 1500)); hit = bp(noise(2.4), 300, 5000) * np.exp(-T(2.4) * 70) * 1.6
    return x + hit + lp(noise(2.4), 200) * np.exp(-T(2.4) * 30) * (4 if big else 1)


def ratchet():
    n = R.integers(10, 17); x = np.zeros(int(1.1 * SR)); step = R.uniform(.036, .046)
    for i in range(n):
        c = bp(noise(.03), 1800, 7000) * np.exp(-T(.03) * 260) + modes(.03, (2900, 4700), (190, 260), (.5, .3)); j = int(i * step * SR * R.uniform(.98, 1.02)); x[j:j + c.size] += c * R.uniform(.7, 1)
    return x


def impact_wrench():
    """Twenty-four blows a second, and the air that leaves it."""
    sec = R.uniform(.5, 1.1); t = T(sec + .5); x = np.zeros(t.size)
    for i in range(int(sec * 24)):
        c = modes(.05, (610, 930, 1720, 3300), (60, 70, 95, 130), (.7, 1, .6, .4)) + bp(noise(.05), 700, 4500) * np.exp(-T(.05) * 110) * .9; j = int(i / 24 * SR); x[j:j + c.size] += c * R.uniform(.8, 1)
    whine = np.sin(2 * np.pi * np.cumsum(np.interp(t, (0, .08, sec, sec + .25), (300, 940, 900, 200))) / SR) * np.interp(t, (0, .05, sec, sec + .25), (0, .22, .2, 0))
    return x + whine + hp(noise(sec + .5), 2600) * np.interp(t, (0, sec, sec + .03, sec + .5), (.04, .06, .25, 0))


def dish():
    """Cutlery on a plate, or a cup that is put down."""
    cup = R.random() < .35; f = R.uniform(1300, 2100) if cup else R.uniform(2100, 4200); ratio = np.array([1, 1.51, 2.27, 3.09, 3.9]); hz = f * ratio * R.uniform(.97, 1.03, 5); hz = hz[hz < 13000]
    one = lambda g: (modes(.35, hz, R.uniform(18, 34, hz.size) * (1 if cup else 1.7), R.uniform(.3, 1, hz.size)) + hp(noise(.35), 2500) * np.exp(-T(.35) * 190) * .8) * g
    x = np.zeros(int(.9 * SR)); at = 0
    for i in range(1 if cup else R.integers(1, 4)): c = one(R.uniform(.5, 1)); j = int(at * SR); x[j:j + c.size] += c; at += R.uniform(.06, .17)
    return x


def chair():
    sec = R.uniform(.3, .55); t = T(sec); f = np.linspace(R.uniform(38, 52), R.uniform(58, 84), t.size); stick = np.maximum(0, np.sin(2 * np.pi * np.cumsum(f) / SR)) ** 2
    return (bp(noise(sec), 220, 1300) + .4 * bp(noise(sec), 1800, 3200)) * (.15 + stick) * np.interp(t, (0, .04, sec - .08, sec), (0, 1, .8, 0))


def thud(near):
    """An explosion behind the hills: first the ground, then the air."""
    sec = 5.; t = T(sec); k = np.interp(t, np.linspace(0, sec, 34), R.uniform(.4, 1.5, 34)); rise = np.clip(t / (.02 if near else .09), 0, 1)
    x = (lp(noise(sec), 210 if near else 120, 2) * 9 + bp(noise(sec), 180, 620, 1) * (1.5 if near else .9)) * rise * np.exp(-t * (1.5 if near else .95)) * k + np.sin(2 * np.pi * np.cumsum(28 + 30 * np.exp(-t * 6)) / SR) * rise * np.exp(-t * 2.2) * 1.4
    return x + (bp(noise(sec), 200, 1400) * np.exp(-t * 7) * 1.4 if near else 0)


def crackle(sec, rate, lo=900, hi=6500):
    """Burning wood and wires: small cracks, a few large ones."""
    x = np.zeros((2, int(sec * SR)))
    for _ in range(int(sec * rate)):
        k = int(R.uniform(.002, .018) * SR); c = R.standard_normal(k) * np.exp(-np.arange(k) / k * 6); put(x, R.uniform(0, sec), c, R.uniform(-1, 1), R.random() ** 4 * 6 + .12)
    return np.array([bp(np.tile(y, 2), lo, hi)[y.size:] for y in x])


# ---- voices --------------------------------------------------------------------------------------------------------------------------------------------

def voices():
    """Sentences out of the story, lower or higher than they were spoken."""
    lines = json.load(open(os.path.join(HERE, '../../src/main/resources/data/b2/story/lines.json'), encoding='utf8')); keys = sorted(k for k, l in lines.items() if not k.startswith(('fx.', 'alarm.', 'ram.', 'ash.', 'night.', 'toast.all')) and l['ticks'] > 50)
    while True:
        for k in R.permutation(keys):
            p = f'{ASSETS}/sounds/story/{k.replace(".", "/")}.ogg'
            if not os.path.exists(p): continue
            x, sr = sf.read(p); x = x if x.ndim == 1 else x.mean(1); up = int(R.choice((84, 88, 92, 95, 106, 110, 115)))
            yield resample_poly(x, SR // 100 * 100 // up, sr // 100, padtype='line')


def murmur(sec, people, tone, source):
    """So many of them at once that nobody can be understood. @param people how many speak at the same time"""
    x = np.zeros((2, int(sec * SR))); said = 0
    while said < sec * people:
        v = next(source); v = v / np.sqrt((v ** 2).mean()); put(x, R.uniform(0, sec), v, R.uniform(-.95, .95), R.uniform(.45, 1)); said += v.size / SR
    return np.array([lp(np.tile(y, 2), tone, 2)[y.size:] for y in x])


# ---- the places --------------------------------------------------------------------------------------------------------------------------------------

def places():
    hall, mess, stone = room(2.9, 1900), room(.8, 3600), room(.5, 2400); source = voices(); beds = {}
    unit = lambda x: x / np.sqrt((x ** 2).mean())

    # ---- a hangar: much air, lamps that hum, somebody works at the other end
    s = 26.; x = bed(s, shape((20, -14), (60, 0), (160, -5), (420, -15), (1200, -26), (4000, -40), (12000, -60))) * slow(s, .04, .3, .10)
    lamps = .11 * hum(s, 100) + .07 * hum(s, 200, .2) + .03 * hum(s, 300, .3) + .018 * hum(s, 600, .4); work = np.zeros((2, int(s * SR)))
    for i in range(7): put(work, i * s / 7 + R.uniform(0, 2), lp(clank(R.random() < .4), 2400), R.uniform(-.9, .9), R.uniform(.05, .16))
    for i in range(3): put(work, R.uniform(0, s), lp(ratchet(), 3200), R.uniform(-.9, .9), R.uniform(.08, .16))
    beds['hangar'] = x + lamps + 3.4 * ring(work, hall, .8)

    # ---- the canteen in the evening
    s = 31.; x = .5 * bed(s, shape((20, -20), (100, -4), (250, 0), (700, -9), (2500, -24), (9000, -48))); crowd = unit(murmur(s, 7, 1500, source)) + .45 * unit(murmur(s, 3, 2300, source)); table = np.zeros((2, int(s * SR)))
    for i in range(46): put(table, R.uniform(0, s), dish(), R.uniform(-1, 1), R.random() ** 2 * .5 + .05)
    beds['canteen'] = x + 1.5 * ring(crowd, mess, .62) + 1.1 * ring(table, mess, .45)

    # ---- its kitchen in the morning: a fridge, an oven, something that simmers
    s = 19.; x = bed(s, shape((30, -12), (110, 0), (260, -7), (900, -19), (3000, -30), (9000, -50))); pan = np.zeros((2, int(s * SR)))
    for _ in range(int(s * 11)):
        k = R.uniform(.03, .09); f = R.uniform(320, 900); b = np.sin(2 * np.pi * np.cumsum(f * (1 + T(k) / k * .5)) / SR) * np.sin(np.pi * T(k) / k) ** 2; put(pan, R.uniform(0, s), b, R.uniform(-.1, .5), R.random() ** 2)
    beds['kitchen'] = x + .30 * hum(s, 50) + .22 * hum(s, 100, .2) + .08 * hum(s, 150, .2) + 1.3 * ring(pan, stone, .4) + .9 * bed(s, shape((1500, -40), (3500, 0), (7000, -2), (12000, -24))) * .10 * slow(s, .3, 3, .3)

    # ---- outside on the island: wind in gusts, and the sea below the rocks
    s = 37.; gust = slow(s, .03, .22, .34); wind = bed(s, shape((20, -10), (70, -4), (220, 0), (480, -5), (1100, -17), (3000, -34), (9000, -60))) * gust; howl = np.zeros((2, int(s * SR)))
    for f in (310, 420, 565): howl += bed(s, shape((f * .86, -60), (f * .97, 0), (f * 1.03, 0), (f * 1.16, -60))) * np.maximum(0, slow(s, .04, .3, 1.) - 1.15)
    surf, foam = bed(s, shape((60, -14), (200, 0), (700, -4), (1800, -14), (5000, -30), (12000, -50))), bed(s, shape((900, -40), (2400, 0), (6000, -3), (12000, -20))); swell, hiss = np.zeros(int(s * SR)), np.zeros(int(s * SR))
    for i in range(5):
        a = i * s / 5 + R.uniform(-1.2, 1.2); t = T(9.); g = R.uniform(.6, 1); j = (int(a * SR) + np.arange(t.size)) % swell.size
        np.add.at(swell, j, g * np.interp(t, (0, 2.6, 3.3, 9), (0, 1, .85, 0)) ** 1.6); np.add.at(hiss, j, g * np.interp(t, (0, 2.5, 3.5, 8.6, 9), (0, .05, 1, 0, 0)) ** 1.8)
    beds['shore'] = wind + .16 * howl + .55 * surf * swell + .10 * foam * hiss

    # ---- a town at the sea
    s = 33.; x = bed(s, shape((25, -8), (70, 0), (190, -5), (500, -13), (1400, -22), (4000, -38), (11000, -60))) * slow(s, .03, .2, .16); cars = np.zeros((2, int(s * SR)))
    for i in range(7):
        t = T(7.); tyres = bp(noise(7.), 260, 1700, 1) + 1.2 * lp(noise(7.), 170); where = np.tanh((t - 3.5) * R.uniform(.5, .9)) * R.choice((-1, 1)); near = np.exp(-((t - 3.5) / R.uniform(.9, 1.7)) ** 2) * R.uniform(.25, .9); j = (int((i * s / 7 + R.uniform(0, 3)) * SR) + np.arange(t.size)) % cars.shape[1]
        for c, k in ((0, np.cos((where + 1) * np.pi / 4)), (1, np.sin((where + 1) * np.pi / 4))): np.add.at(cars[c], j, tyres * near * k)
    beds['town'] = x + .55 * unit(cars) + .16 * unit(ring(murmur(s, 4, 1300, source), room(1.6, 1800), .9))

    # ---- a dark room with a radar: fans, and a transformer
    s = 23.; x = bed(s, shape((30, -16), (90, -4), (180, 0), (420, -8), (1100, -17), (3000, -27), (8000, -36), (14000, -48))) * slow(s, .1, .6, .06)
    beds['radar'] = x + .20 * hum(s, 118, .5, .3) + .13 * hum(s, 236, .7, .3) + .05 * hum(s, 354, .8, .4) + .10 * hum(s, 50) + .010 * hum(s, 5900, 1.5, .5)

    # ---- the cabin of an airliner at night
    s = 23.; x = bed(s, shape((20, -12), (45, -2), (110, 0), (240, -7), (600, -14), (1500, -20), (4000, -25), (9000, -36), (14000, -50))) * slow(s, .05, .5, .07)
    beds['cabin'] = x + .22 * hum(s, 86, .6, .15) + .17 * hum(s, 87.4, .6, .1) + .07 * hum(s, 172, .8, .2)

    # ---- the nose of a bomber: eight propellers that are never quite together
    s = 21.; x = .9 * bed(s, shape((25, -8), (70, 0), (240, -6), (700, -13), (1800, -21), (5000, -34), (12000, -56))) * slow(s, .5, 4, .10)
    for f in (68.2, 69.1, 70.3): x = x + sum(.34 / k ** .9 * hum(s, f * k, .25 * k, .13) for k in range(1, 9)) * R.uniform(.7, 1)
    rattle = np.zeros((2, int(s * SR)))
    for _ in range(int(s * 9)): put(rattle, R.uniform(0, s), modes(.06, (1900, 3100, 5200), (90, 120, 160), (.6, 1, .5)), R.uniform(-1, 1), R.random() ** 3)
    beds['bomber'] = x + .5 * rattle

    # ---- an office high above a town: a clock, and the wind at the panes
    s = 24.; x = bed(s, shape((30, -12), (90, 0), (210, -5), (500, -17), (1500, -31), (6000, -50))) * slow(s, .04, .25, .24); clock = np.zeros((2, int(s * SR)))
    for i in range(24): a = modes(.05, (2150, 3480, 5300) if i % 2 == 0 else (1780, 2960, 4700), (130, 170, 230), (1, .6, .35)) + hp(noise(.05), 1800) * np.exp(-T(.05) * 420) * .8; put(clock, i + .001, a, .45, .9)
    beds['office'] = x + 1.3 * ring(clock, room(.6, 3000), .35)

    # ---- the base after the bombs: fires, and the others that are still being hit
    s = 35.; roar = bed(s, shape((25, -12), (70, 0), (200, -3), (600, -10), (1600, -20), (5000, -34), (12000, -56))) * slow(s, .4, 5, .22) * slow(s, .04, .3, .18); far = np.zeros((2, int(s * SR)))
    for i in range(7): put(far, i * s / 7 + R.uniform(0, 3.5), thud(False), R.uniform(-.8, .8), R.uniform(.25, .7))
    beds['war'] = roar + .75 * crackle(s, 34) + .9 * far

    # ---- the same place when it is over: what is left burns down, and the wind goes through it
    s = 29.; wind = bed(s, shape((20, -12), (70, -4), (220, 0), (480, -6), (1100, -18), (3000, -35), (9000, -60))) * slow(s, .03, .22, .40); glow = bed(s, shape((25, -10), (80, 0), (240, -5), (700, -14), (1800, -24), (6000, -42))) * slow(s, .5, 4, .25)
    beds['embers'] = wind + .45 * glow + .85 * crackle(s, 11)

    # ---- under a roof in the rain
    s = 27.; rain = bed(s, shape((80, -26), (250, -12), (700, -2), (1500, 0), (2800, -7), (5000, -20), (11000, -44))) * slow(s, .06, .5, .12); wind = bed(s, shape((25, -10), (80, -1), (200, 0), (420, -8), (900, -24), (3000, -50))) * slow(s, .03, .25, .42); howl = np.zeros((2, int(s * SR))); drops = np.zeros((2, int(s * SR)))
    for f in (265, 388): howl += bed(s, shape((f * .88, -60), (f * .97, 0), (f * 1.03, 0), (f * 1.14, -60))) * np.maximum(0, slow(s, .05, .3, 1.) - 1.1)
    for _ in range(int(s * 60)): k = int(R.uniform(.003, .012) * SR); put(drops, R.uniform(0, s), R.standard_normal(k) * np.exp(-np.arange(k) / k * 5), R.uniform(-1, 1), R.random() ** 3 * 2)
    beds['storm'] = .75 * rain + .8 * wind + .15 * howl + .35 * np.array([bp(np.tile(y, 2), 600, 3600)[y.size:] for y in drops])

    for name, x in beds.items(): ogg(name, x, .05, .9, 1.5)
    return beds


def singles():
    """What comes now and then: somewhere around the camera, so they have only one row."""
    wet = lambda x, answer, mix, sec: (lambda y: y[0])(ring(np.pad(x, (0, int(sec * SR))), answer, mix)); far, mess, sky = room(3.1, 1700), room(.8, 3600), room(3.4, 900); made = {}
    def write(name, sounds):
        made[name] = len(sounds)
        for i, x in enumerate(sounds): x = x * np.interp(np.arange(x.size), (0, 60, x.size - 1200, x.size), (0, 1, 1, 0)); ogg(f'{name}_{i + 1}', x, .22, .9, 3)
    write('tool', [wet(lp(x, 4200), far, .72, 2.6) for x in (clank(True), clank(False), ratchet(), impact_wrench(), impact_wrench(), clank(False))])
    source = voices(); laughs = []
    for p, up in (('marek/laugh', 90), ('yuna/laugh', 112), ('ida/laugh', 88)):
        x, sr = sf.read(f'{ASSETS}/sounds/story/fx/{p}.ogg'); laughs.append(wet(lp(resample_poly(x if x.ndim == 1 else x.mean(1), SR // 100 * 100 // up, sr // 100), 1700), mess, .7, .7))
    write('mess', [*laughs, wet(chair(), mess, .5, .6), wet(chair(), mess, .5, .6), wet(dish(), mess, .5, .6)])
    def relay(): return modes(.08, (1450, 2600, 4100), (95, 130, 190), (1, .7, .4)) + bp(noise(.08), 900, 5000) * np.exp(-T(.08) * 210)
    def chatter(): x = np.zeros(int(1.2 * SR)); [x.__setitem__(slice(int(i * .052 * SR), int(i * .052 * SR) + int(.08 * SR)), x[int(i * .052 * SR):int(i * .052 * SR) + int(.08 * SR)] + relay() * R.uniform(.3, .8)) for i in range(16)]; return x
    def radio():
        # somebody far away on another frequency: two at once and backwards, or it would be a sentence out of the story
        v, w = (next(source)[int(.4 * SR):int(1.9 * SR)][::-1] for _ in range(2)); v = np.pad(v, (0, max(0, w.size - v.size)))[:int(1.5 * SR)]; v[:w.size] += .9 * w[:v.size]; v = bp(np.tanh(v / np.abs(v).max() * 4), 700, 1900, 3); n = bp(noise(v.size / SR), 900, 4200) * .22; k = np.interp(np.arange(v.size) / SR, (0, .02, v.size / SR - .03, v.size / SR), (0, 1, 1, 0)); return (v + n) * k
    write('desk', [relay(), wet(relay(), mess, .3, .3), chatter(), radio(), radio(), np.sin(2 * np.pi * 1180 * T(.12)) * np.interp(T(.12), (0, .006, .1, .12), (0, 1, 1, 0))])
    def horn(f):
        t = T(3.3); ph = 2 * np.pi * np.cumsum(f * np.interp(t, (0, .25, 2.6, 3.3), (.97, 1, 1, .96))) / SR; return lp(sum(np.sin(k * ph + k) / k ** .7 for k in range(1, 9)), 900) * np.interp(t, (0, .3, 2.5, 3.3), (0, 1, .9, 0))
    write('harbour', [wet(horn(82), sky, .75, 3.), wet(horn(110), sky, .8, 3.), wet(modes(3., (523, 1254, 1830, 2950), (1.6, 2.6, 4, 7), (1, .5, .3, .15)), sky, .7, 2.5)])
    write('guns', [wet(thud(True), sky, .5, 2.5), wet(thud(False), sky, .55, 2.5), wet(thud(False), sky, .55, 2.5), wet(lp(np.concatenate([thud(False)[:int(.55 * SR)], thud(True)[:int(3.2 * SR)]]), 600), sky, .5, 2.5)])
    def creak(): t = T(.7); f = np.interp(t, (0, .3, .7), (R.uniform(70, 110), R.uniform(130, 190), R.uniform(60, 100))); g = np.maximum(0, np.sin(2 * np.pi * np.cumsum(f) / SR)) ** 6; return bp(g * (1 + .5 * noise(.7)), 380, 2400) * np.interp(t, (0, .1, .5, .7), (0, 1, .7, 0))
    write('creak', [creak(), creak(), creak()])
    def drip(): f = R.uniform(900, 1700); t = T(.22); return np.sin(2 * np.pi * np.cumsum(f * (1 + 1.1 * np.exp(-t * 60))) / SR) * np.exp(-t * 26)
    write('drip', [wet(drip(), far, .6, 1.5) for _ in range(4)])
    return made


def main():
    beds, made = places(), singles()
    p = f'{ASSETS}/sounds.json'; s = {k: v for k, v in json.load(open(p, encoding='utf-8')).items() if not k.startswith('place.')}
    for name in sorted(beds): s[f'place.{name}'] = {'sounds': [{'name': f'b2:place/{name}', 'stream': True}]}
    for name, n in sorted(made.items()): s[f'place.{name}'] = {'sounds': [{'name': f'b2:place/{name}_{i + 1}', 'attenuation_distance': 48} for i in range(n)]}
    with open(p, 'w', encoding='utf-8') as f: json.dump(s, f, ensure_ascii=False, indent='\t'); f.write('\n')
    print(len(beds), 'beds,', sum(made.values()), 'single sounds')


if __name__ == '__main__': main()
