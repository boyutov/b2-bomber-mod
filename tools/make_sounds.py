"""Synthesizes every sound of the mod from noise and tones, so nothing has to be licensed."""
import numpy as np, os, subprocess, sys
from scipy.signal import butter, sosfilt, lfilter
SR = 32000; OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/b2/sounds')
R = np.random.default_rng(5)

def ogg(name, x, sr=SR, peak=.89, q=4):
    x = np.asarray(x, float); x = x / max(np.abs(x).max(), 1e-9) * peak; os.makedirs(os.path.dirname(f'{OUT}/{name}.ogg'), exist_ok=True)
    subprocess.run(['ffmpeg', '-y', '-loglevel', 'error', '-f', 's16le', '-ar', str(sr), '-ac', '1', '-i', '-', '-c:a', 'libvorbis', '-q:a', str(q), f'{OUT}/{name}.ogg'], input=(x * 32767).astype('<i2').tobytes(), check=True)

def loop_noise(sec, mag, seed=None):
    """Noise that repeats without a click: random phases, given spectrum."""
    n = int(sec * SR); f = np.fft.rfftfreq(n, 1 / SR); r = np.random.default_rng(seed) if seed is not None else R
    x = np.fft.irfft(mag(f) * np.exp(2j * np.pi * r.random(f.size)) * (.4 + r.random(f.size)), n); return x / x.std()
def loop_tone(sec, hz, depth=.0, wob=.3):
    n = int(sec * SR); t = np.arange(n) / SR; c = round(hz * sec) / sec; w = round(wob * sec) / sec if wob * sec >= 1 else 1 / sec
    return np.sin(2 * np.pi * c * t + depth * np.sin(2 * np.pi * w * t))
def band(lo, hi, slope=1.): return lambda f: np.where(f > 1, 1 / (1 + (lo / np.maximum(f, 1)) ** 4) / (1 + (f / hi) ** 4) / np.maximum(f, 20) ** slope * 100, 0)
def bp(x, lo, hi, o=2): return sosfilt(butter(o, [lo, hi], 'band', fs=SR, output='sos'), x)
def lp(x, f, o=2): return sosfilt(butter(o, f, 'low', fs=SR, output='sos'), x)
def hp(x, f, o=2): return sosfilt(butter(o, f, 'high', fs=SR, output='sos'), x)
def T(sec): return np.arange(int(sec * SR)) / SR
def noise(sec): return R.standard_normal(int(sec * SR))
def hall(x, sec=1.2, mix=.35, tone=2200):
    n = int(sec * SR); ir = lp(R.standard_normal(n) * np.exp(-np.arange(n) / SR * 5.5 / sec), tone); ir /= np.sqrt((ir ** 2).sum()); m = x.size + n
    y = np.fft.irfft(np.fft.rfft(x, m) * np.fft.rfft(ir, m), m); y[:x.size] += x * (1 - mix) / mix * .8; return y
def modes(sec, hz, decay, amp): t = T(sec); return sum(a * np.sin(2 * np.pi * h * t + R.random() * 6) * np.exp(-t * d) for h, d, a in zip(hz, decay, amp))
def at(n, *parts):
    y = np.zeros(int(n * SR))
    for sec, x in parts: i = int(sec * SR); m = min(x.size, y.size - i); y[i:i + m] += x[:m]
    return y

def main():
    s = 5.
    slow = lambda seed, d: 1 + d * loop_noise(s, band(.6, 5, .5), seed) / 2.2
    roar = loop_noise(s, band(55, 950, .75), 1) * slow(2, .22); hiss = loop_noise(s, band(1400, 7000, .3), 3) * slow(4, .12)
    whine = sum(a * loop_tone(s, h, .9, .4) for h, a in ((1480, .5), (2310, .8), (2960, .35), (4620, .22))) * slow(5, .25)
    rumble = loop_noise(s, band(24, 130, .5), 6) * slow(7, .35)
    ogg('engine_near', roar + .34 * hiss + .26 * whine + .85 * rumble)
    crack = np.maximum(loop_noise(s, band(6, 60, .2), 8), 0) ** 1.6
    ogg('engine_far', loop_noise(s, band(28, 260, .8), 9) * (.75 + .42 * crack) + .18 * loop_noise(s, band(200, 900, .9), 10))
    ogg('engine_cabin', loop_noise(s, band(40, 330, .9), 11) * slow(12, .15) + .16 * loop_noise(s, band(700, 3200, .5), 13) + .10 * loop_tone(s, 400) + .05 * loop_tone(s, 800) + .06 * loop_tone(s, 1190, .5))
    ogg('wind', loop_noise(s, band(260, 1900, .7), 14) * slow(15, .45))
    pops = np.zeros(int(s * SR))
    for _ in range(150):
        i = R.integers(pops.size - 900); k = R.integers(60, 800); pops[i:i + k] += R.standard_normal(k) * np.exp(-np.arange(k) / k * 6) * R.random() ** 2 * 7
    ogg('fire', loop_noise(s, band(60, 700, .7), 16) * slow(17, .5) + hp(pops, 900) * .55)

    t = T(4.6); env = np.clip(t / .25, 0, 1) * np.clip((4.45 - t) / .25, 0, 1); f = 74 + 30 * np.clip(t / 1.2, 0, 1) + 4 * np.sin(t * 5); ph = 2 * np.pi * np.cumsum(f) / SR
    motor = sum(np.sin(ph * k) / k for k in (1, 2, 3, 5, 8, 13)) * .55 + bp(noise(4.6), 300, 2600) * .55 * (.8 + .2 * np.sign(np.sin(ph * 2)))
    clunk = lambda g=1.: (lp(noise(.5), 420) * np.exp(-T(.5) * 26) * 9 + modes(.5, (62, 118, 410, 933, 1710), (15, 18, 26, 34, 42), (3., 2., .7, .45, .25))) * g
    ogg('gear_move', hall(at(5.3, (0, motor * env), (.02, clunk(.7)), (4.42, clunk(1.5))), .7, .25))
    t = T(1.7); env = np.clip(t / .12, 0, 1) * np.clip((1.62 - t) / .15, 0, 1)
    ogg('bay_move', hall(at(2.2, (0, (bp(noise(1.7), 180, 1500) + .8 * np.sin(2 * np.pi * (52 * t + 9 * t * t))) * env), (1.55, clunk(1.7))), .9, .3))
    ogg('bomb_release', hall(at(.9, (0, clunk(1.3)), (.05, bp(noise(.6), 400, 2400) * np.exp(-T(.6) * 9) * 1.4)), .5, .25))
    t = T(3.4); f = 1500 * np.exp(-t * .28); w = np.sin(2 * np.pi * np.cumsum(f) / SR) * .5 + bp(noise(3.4), 500, 1900) * .8
    ogg('bomb_fall', w * np.clip(t / 1.4, 0, 1) ** 1.5 * np.clip((3.4 - t) / .06, 0, 1), peak=.7)

    def boom(sec, low, body, crackle):
        t = T(sec); sub = np.sin(2 * np.pi * np.cumsum(26 + 62 * np.exp(-t * 7)) / SR) * np.exp(-t * low) * 2.4
        x = lp(noise(sec), 300) * np.exp(-t * body) * 11 + bp(noise(sec), 180, 2600) * np.exp(-t * body * 2.6) * 2.6 + hp(noise(sec), 2500) * np.exp(-t * 42) * 1.6
        d = np.zeros(t.size)
        for _ in range(crackle):
            i = int((.15 + R.random() ** 1.6 * (sec - .5)) * SR); k = R.integers(200, 2600); k = min(k, d.size - i); d[i:i + k] += bp(R.standard_normal(k), 300, 5000) * np.exp(-np.arange(k) / k * 6) * R.random() ** 2 * 3 * np.exp(-i / SR * .9)
        return np.tanh((sub + x) * .75) * 1.2 + d
    ogg('explosion_near', hall(boom(4.2, 1.4, 2.6, 90), 2.2, .30, 1500))
    ogg('explosion_huge', hall(at(6., (0, boom(5., 1.0, 1.7, 170)), (.42, boom(3.5, 1.6, 2.8, 50) * .7), (.95, boom(3.5, 1.8, 3.0, 40) * .55), (1.7, boom(3, 2, 3.2, 30) * .4)), 3.0, .32, 1300))
    t = T(6.5); far = lp(noise(6.5), 150, 3) * 8 * (np.clip(t / .12, 0, 1) * np.exp(-t * .75)) * (1 + .7 * np.interp(t, np.linspace(0, 6.5, 40), R.standard_normal(40)))
    ogg('explosion_far', hall(far + .6 * np.sin(2 * np.pi * 33 * t) * np.exp(-t * 1.5), 2.5, .5, 500))
    parts = [(R.random() ** 1.5 * 1.5, (modes(.8, R.uniform(140, 2600, 7), R.uniform(9, 28, 7), R.random(7)) * 1.1 + bp(noise(.8), 250, 4200) * np.exp(-T(.8) * 17)) * R.uniform(.4, 1.3)) for _ in range(26)]
    ogg('crash', hall(at(2.6, (0, lp(noise(1.2), 260) * np.exp(-T(1.2) * 6) * 9), *parts), 1.0, .25))
    t = T(.62); f = 760 + 120 * np.sin(t * 34) - 260 * t
    ogg('tyre', (np.sign(np.sin(2 * np.pi * np.cumsum(f) / SR)) * .35 + bp(noise(.62), 700, 3000)) * np.clip(t / .015, 0, 1) * np.exp(-t * 6.5))
    ogg('eject', hall(at(2.2, (0, clunk(1.5)), (.03, bp(noise(2.1), 120, 5200) * (np.clip(T(2.1) / .03, 0, 1) * np.exp(-T(2.1) * 2.1)) * 3.2)), .8, .2))
    t = T(.09); ogg('ping', np.sin(2 * np.pi * 1320 * t) * np.exp(-t * 34) * np.clip(t / .003, 0, 1), peak=.5)
    t = T(.28); ogg('locked', np.sin(2 * np.pi * (1050 + 500 * (t > .1)) * t) * np.clip(np.minimum(t, .28 - t) / .006, 0, 1), peak=.6)
    t = T(.16); ogg('beep', np.sign(np.sin(2 * np.pi * 930 * t)) * np.clip(np.minimum(t, .16 - t) / .005, 0, 1) * .5, peak=.45)
    t = T(3.0); whoosh = (bp(noise(3.), 140, 3800) * 2.4 + lp(noise(3.), 180) * 7) * np.clip(t / .05, 0, 1) * (np.exp(-t * 1.25) + .25 * np.exp(-t * .5))
    ogg('rocket_launch', hall(at(3.3, (0, clunk(.8)), (.06, whoosh)), 1.2, .22, 2600))
    pop = lambda: np.concatenate([lp(noise(.16), 900) * np.exp(-T(.16) * 34) * 6, np.zeros(0)]); fizz = lambda: hp(noise(1.5), 2400) * np.clip(T(1.5) / .03, 0, 1) * np.exp(-T(1.5) * 2.6) * .8
    ogg('decoys', hall(at(2.4, *[(d, pop()) for d in (.02, .17, .32)], *[(d + .03, fizz()) for d in (.02, .17, .32)]), .9, .2, 3200))
    t = T(.11); ogg('alarm', np.sin(2 * np.pi * (1480 - 420 * (t > .055)) * t) * np.clip(np.minimum(t, .11 - t) / .004, 0, 1), peak=.6)
    t = T(.07); ogg('switch', (bp(noise(.07), 900, 5000) * np.exp(-t * 90) + modes(.07, (2100, 3300), (70, 90), (.5, .4))), peak=.6)
    mission(); fighter()

def round_off(x):
    """Whatever hangs over the end of a loop goes on at its beginning."""
    n = int(SR * 1.2); y = x[:n].copy(); y[:x.size - n] += x[n:]; return y

def fighter():
    # the cannon: 25 rounds a second, each a crack, a thump and the clatter of the action
    n = 30; shot = lambda: (bp(noise(.30), 500, 6500) * np.exp(-T(.30) * 70) * 2.6 + lp(noise(.30), 260) * np.exp(-T(.30) * 26) * 9 + np.sin(2 * np.pi * (64 + 70 * np.exp(-T(.30) * 60)) * T(.30)) * np.exp(-T(.30) * 22) * 2.2 + modes(.30, (940, 1730, 2650), (60, 75, 90), (.35, .3, .2))) * R.uniform(.85, 1.1)
    ogg('cannon', np.tanh(round_off(at(1.2 + .4, *[(k * .04, shot()) for k in range(n)])) * .8))
    ogg('cannon_end', hall(at(.5, (0, np.tanh(shot() * .8))), 1.3, .55, 1500), peak=.8)
    # afterburners: a deep roar that tears
    s = 5.; tear = np.maximum(loop_noise(s, band(14, 90, .3), 31), 0) ** 1.8
    ogg('burner', loop_noise(s, band(22, 240, .7), 32) * (.55 + .7 * tear) + .5 * loop_noise(s, band(180, 1400, .8), 33) * (.35 + tear))
    # the speed of sound: two claps, one right after the other, and thunder behind them
    t = T(3.4); clap = lambda: lp(noise(1.1), 240) * np.exp(-T(1.1) * 9) * 10 + bp(noise(1.1), 240, 1500) * np.exp(-T(1.1) * 26) * 2
    ogg('boom', hall(at(3.4, (0, clap()), (.13, clap() * .9), (.1, lp(noise(3.2), 120) * np.clip(T(3.2) / .1, 0, 1) * np.exp(-T(3.2) * 1.6) * 7)), 2.6, .4, 700))
    # a round on metal, and one that goes into the ground
    ogg('strike', at(.32, (0, bp(noise(.3), 900, 7000) * np.exp(-T(.3) * 60) * 2.2), (0, modes(.3, (610, 1190, 1930, 3120, 4400), (16, 21, 26, 36, 50), (.9, .8, .6, .4, .3)))), peak=.75)
    ogg('impact', at(.5, (0, lp(noise(.4), 700) * np.exp(-T(.4) * 24) * 7), (.01, bp(noise(.45), 900, 4200) * np.exp(-T(.45) * 13) * .8)), peak=.75)

def mission():
    # siren of the enemy base: a horn that climbs, holds and dies away, heard across a valley
    t = T(7.6); f = np.interp(t, (0, 1.9, 3.6, 7.6), (210, 610, 640, 230)); ph = 2 * np.pi * np.cumsum(f * (1 + .004 * np.sin(2 * np.pi * 5.2 * t))) / SR
    horn = bp(sum(np.sin(k * ph) / k ** .8 for k in range(1, 9)) * (1 + .22 * np.sign(np.sin(6 * ph))), 240, 2400) * np.interp(t, (0, .5, 5.6, 7.5, 7.6), (0, 1, 1, .02, 0))
    ogg('siren', hall(horn, 2.4, .42, 1500), peak=.8)
    # a shell from the ground bursts in the air
    t = T(1.5); ogg('flak', hall((lp(noise(1.5), 420) * np.exp(-t * 11) * 9 + bp(noise(1.5), 500, 4200) * np.exp(-t * 24) * 3 + np.sin(2 * np.pi * (70 + 60 * np.exp(-t * 20)) * t) * np.exp(-t * 9) * 1.6), 1.1, .25, 1800))

def story():
    # small signs for the player: soft bells and a felt hammer
    def bell(hz, sec, k=1.): t = T(sec); return k * (np.sin(2 * np.pi * hz * t) + .32 * np.sin(2 * np.pi * hz * 2.76 * t) * np.exp(-t * 9) + .12 * np.sin(2 * np.pi * hz * 5.4 * t) * np.exp(-t * 18)) * np.exp(-t * 5.2) * np.clip(t / .004, 0, 1)
    ogg('ui_goal', hall(at(1.1, (0, bell(587, .9, .7)), (.11, bell(880, .9))), .9, .3, 3000), peak=.5)
    ogg('ui_done', hall(at(1.5, (0, bell(659, .9, .7)), (.09, bell(880, .9, .8)), (.18, bell(1318, 1.2))), 1.1, .3, 3600), peak=.55)
    ogg('ui_ring', hall(at(1.0, (0, bell(784, .9)), (.02, bell(1175, .8, .5))), .9, .35, 3600), peak=.55)
    ogg('ui_ask', hall(at(.5, (0, lp(noise(.08), 900) * np.exp(-T(.08) * 60) * 3), (0, bell(440, .4, .35))), .4, .25, 2400), peak=.4)
    ogg('ui_choice', at(.3, (0, bp(noise(.05), 900, 5200) * np.exp(-T(.05) * 110) * 2), (.004, modes(.22, (740, 1510), (24, 40), (.9, .4)))), peak=.45)
    ogg('ui_remember', hall(at(1.6, (0, bell(392, 1.4, .8)), (.16, bell(466, 1.3, .6)), (.0, lp(noise(.5), 300) * np.exp(-T(.5) * 9) * 1.4)), 1.4, .4, 2400), peak=.5)
    # the key of a radio, pressed without a word
    key = lambda k: at(.16, (0, bp(noise(.03), 700, 3400) * np.exp(-T(.03) * 160) * 3 * k), (.0, bp(noise(.14), 500, 3200) * .16 * np.exp(-T(.14) * 14)), (.1, bp(noise(.03), 900, 3600) * np.exp(-T(.03) * 190) * 1.7 * k))
    ogg('click', key(1.), peak=.5)
    # nothing but interference
    s = 4.; f = loop_noise(s, band(500, 3400, .2), 61) * (.55 + .45 * np.clip(loop_noise(s, band(3, 30, .2), 62), -1, 1)); w = loop_tone(s, 1130, 9., .7) * np.clip(loop_noise(s, band(1, 6, .3), 63), 0, 1) * .5
    ogg('static', np.tanh((f * .5 + w) * 1.2), peak=.6)
    # the clock of eleven seconds
    ogg('tick', at(.2, (0, modes(.18, (1900, 3300, 5200), (55, 70, 90), (1., .6, .4))), (0, lp(noise(.05), 600) * np.exp(-T(.05) * 90) * 2)), peak=.5)
    # the heart of somebody who is afraid
    beat = lambda k: lp(noise(.3), 90) * np.exp(-T(.3) * 17) * 8 * k + np.sin(2 * np.pi * 52 * T(.3)) * np.exp(-T(.3) * 15) * 1.6 * k
    ogg('heart', at(1.2, (0, beat(1.)), (.26, beat(.7))), peak=.8)
    # a low blow for a title, and a shock for the moment when something ends
    t = T(5.); ogg('hit_low', hall((np.sin(2 * np.pi * np.cumsum(34 + 40 * np.exp(-t * 9)) / SR) * np.exp(-t * 1.1) * 2.2 + lp(noise(5.), 160) * np.exp(-t * 1.6) * 5 + bp(noise(5.), 300, 1800) * np.exp(-t * 7) * .8), 3., .45, 900), peak=.85)
    t = T(3.2); rise = np.clip(t / 3., 0, 1) ** 2.2
    ogg('riser', (bp(noise(3.2), 300, 4200) * .5 + sum(np.sin(2 * np.pi * np.cumsum(h * (1 + .9 * rise)) / SR) for h in (110, 164.8, 220.7)) * .5) * rise * np.clip((3.2 - t) / .03, 0, 1), peak=.6)
    # a cassette goes into its box and starts
    ogg('tape', hall(at(1.8, (0, bp(noise(.2), 500, 3800) * np.exp(-T(.2) * 40) * 2.4), (.24, modes(.3, (330, 910, 1710), (26, 34, 48), (1.4, .8, .5))), (.62, bp(noise(.06), 700, 4200) * np.exp(-T(.06) * 90) * 3), (.7, bp(noise(1.05), 1800, 6200) * .10 * np.clip(T(1.05) / .1, 0, 1))), .5, .22), peak=.6)
    # paper that is folded
    r = np.zeros(int(.9 * SR))
    for _ in range(46): i = R.integers(r.size - 1200); k = R.integers(80, 900); r[i:i + k] += R.standard_normal(k) * np.exp(-np.arange(k) / k * 5) * R.random() ** 1.6
    ogg('paper', hp(r, 1700) * np.clip(np.sin(np.pi * T(.9) / .9) * 1.6, 0, 1), peak=.45)

def war():
    """What belongs to the scenes after the bombs, and a few small things."""
    global R
    R = np.random.default_rng(77)
    # ears that ring after an explosion: everything else is far away
    t = T(7.); ring = sum(a * np.sin(2 * np.pi * h * t + .6 * np.sin(2 * np.pi * .7 * t)) for h, a in ((3950, 1.), (5230, .45), (6080, .22))) * np.clip(t / .03, 0, 1) * np.exp(-t * .55)
    ogg('ringing', ring * .5 + lp(noise(7.), 210) * np.exp(-t * .7) * 1.5 + lp(noise(7.), 75) * np.exp(-t * 2.5) * 7, peak=.5)
    # a camera: two clicks and the spring between them
    ogg('shutter', hall(at(.5, (0, bp(noise(.03), 1200, 7000) * np.exp(-T(.03) * 190) * 3), (.012, modes(.12, (1300, 2700), (60, 80), (.7, .5))), (.09, bp(noise(.03), 900, 6000) * np.exp(-T(.03) * 170) * 2.4), (.1, modes(.12, (980, 2100), (70, 90), (.6, .4)))), .3, .2), peak=.6)
    # somebody falls; a wrench falls on concrete
    ogg('fall', hall(at(.9, (0, lp(noise(.4), 260) * np.exp(-T(.4) * 20) * 8), (.13, lp(noise(.4), 420) * np.exp(-T(.4) * 26) * 4), (.05, bp(noise(.5), 700, 2600) * np.exp(-T(.5) * 12) * .5)), .4, .2, 1500), peak=.75)
    ogg('clang', hall(at(1.9, (0, modes(1.4, (1180, 2310, 3480, 5160, 6900), (7, 9, 12, 16, 22), (1., .8, .6, .4, .3))), (.27, modes(.9, (1260, 2440, 3600, 5300), (10, 13, 17, 22), (.5, .45, .3, .2))), (.43, modes(.6, (1210, 2380, 3550), (14, 18, 24), (.3, .25, .15))), (.53, modes(.5, (1240, 2420), (18, 24), (.18, .12)))), 1.6, .4, 5200), peak=.6)
    # bombs that fall somewhere else, through walls
    parts = [(x, lp(noise(1.6), 70) * np.exp(-T(1.6) * 3.4) * k * 9) for x, k in ((.1, 1.), (1.25, .6), (1.7, .85), (3.1, .5), (4.2, .9), (4.55, .55))]
    ogg('rumble', hall(at(6.4, *parts), 2.2, .45, 260), peak=.8)
    # gulls over the harbour
    def gull(f0, sec):
        t = T(sec); f = f0 * (1 + .34 * np.sin(np.pi * np.clip(t / sec, 0, 1)) ** .7 - .18 * t / sec) * (1 + .012 * np.sin(2 * np.pi * 27 * t)); ph = 2 * np.pi * np.cumsum(f) / SR
        return (np.sin(ph) + .55 * np.sin(2 * ph) + .3 * np.sin(3 * ph)) * np.sin(np.pi * t / sec) ** .6
    ogg('gulls', hp(hall(at(6., (.1, gull(1150, .5)), (.72, gull(1190, .42) * .9), (1.2, gull(1160, .38) * .8), (1.66, gull(1120, .36) * .6), (3.3, gull(980, .55) * .35), (3.95, gull(1010, .5) * .3), (4.9, gull(1240, .34) * .22)), 2.2, .4, 4200), 500), peak=.45)
    # wood and plaster that come down
    r = np.zeros(int(2.6 * SR))
    for _ in range(150):
        i = int(min(.999, R.beta(1.5, 3.6)) * (r.size - 5000)); k = R.integers(300, 4800); r[i:i + k] += bp(R.standard_normal(k), 120, 400 + 3200 * R.random()) * np.exp(-np.arange(k) / k * 6) * R.random() ** 1.5 * 2
    ogg('rubble', hall(r + lp(noise(2.6), 120) * np.exp(-T(2.6) * 1.8) * 5, .9, .25, 2600), peak=.75)
    # the last breath of an engine that burns
    t = T(4.5); f = np.interp(t, (0, 3.2, 4.5), (300, 120, 60)); ph = 2 * np.pi * np.cumsum(f * (1 + .03 * np.sign(np.sin(2 * np.pi * 9 * t)))) / SR
    ogg('dying', np.tanh(bp(sum(np.sin(k * ph) / k for k in range(1, 7)), 90, 2600) * 1.4 + lp(noise(4.5), 800) * .9) * np.interp(t, (0, .2, 3.5, 4.5), (0, 1, .7, 0)), peak=.6)
    # a window that bursts, and its pieces on the floor
    g = np.zeros(int(1.9 * SR)); n = bp(noise(.5), 1800, 9000) * np.exp(-T(.5) * 16) * 2.2; g[:n.size] += n
    for _ in range(85):
        i = int((R.random() ** 2.1) * (g.size - 9000)); m = modes(.18, 2400 + 6200 * R.random(3), 26 + 40 * R.random(3), (.5, .35, .25)) * R.random() ** 1.4; g[i:i + m.size] += m * (1 - .6 * i / g.size)
    ogg('glass', hall(g, .5, .22, 6500), peak=.7)
    # two of them very low overhead: first nearly nothing, then everything at once
    t = T(5.); k = np.exp(-np.clip(1.5 - t, 0, None) * 3.2) * np.exp(-np.clip(t - 1.5, 0, None) * 1.15); hum = np.interp(t, (0, 1.35, 1.75, 5), (420, 400, 250, 190)); ph = 2 * np.pi * np.cumsum(hum) / SR
    ogg('jet_low', np.tanh((lp(noise(5.), 900) * 2.2 + bp(noise(5.), 700, 4200) * np.interp(t, (0, 1.5, 2.2, 5), (.9, 1., .35, .1)) + lp(noise(5.), 110) * 7 + .25 * np.sin(ph) + .15 * np.sin(2.02 * ph)) * k * 1.3), peak=.85)


if __name__ == '__main__':
    if sys.argv[1:] == ['story']: story(); sys.exit()
    if sys.argv[1:] == ['war']: war(); sys.exit()
    main(); story(); war(); fs = [f for f in os.listdir(OUT) if f.endswith('.ogg')]; print(len(fs), 'sounds', sum(os.path.getsize(f'{OUT}/{f}') for f in fs) // 1024, 'KB')
