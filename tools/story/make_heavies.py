"""Three aircraft of the story: the airliner of the delegation, the bomber of Meridan and the one without a cockpit. Mesh, a simple mesh for the
distance, texture and what shines by itself.

Axes and tools as in make_fighter.py. The texture is painted by the place of every pixel on the hull: two plan views, whose halves mirror each
other, and one view of each side.
"""
import math, os, sys
import cairocffi as cairo, cv2, numpy as np
from PIL import Image
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
import make_fighter as f
from make_fighter import Mesh, airfoil, curve

A = f.A
SW = ('dark', 'metal', 'tyre', 'leg', 'lip', 'burner', 'red', 'green', 'white', 'glass', 'eye', 'blue')
COLOURS = dict(dark=(.04, .045, .05), metal=(.50, .52, .54), tyre=(.06, .06, .065), leg=(.78, .79, .78), lip=(.70, .72, .74), burner=(.10, .08, .07), red=(1, .12, .10), green=(.10, 1, .35), white=(.95, .95, .93), glass=(.07, .10, .13), eye=(.10, .30, .34), blue=(.18, .37, .62))
GLOW = dict(burner=(.95, .55, .28), red=(1, .14, .10), green=(.12, 1, .35), white=(1, 1, .95), eye=(.35, 1., 1.))


class Kind:
    """Where everything lies on the texture of one aircraft. size: longest z, widest x, lowest and highest y."""
    def __init__(self, name, scale, z0, z1, x1, y0, y1):
        self.name, self.s, self.z0, self.x1, self.y0, self.y1 = name, scale, z0, x1, y0, y1
        self.w = int((z1 - z0) * scale) + 16
        plan, side = int(x1 * scale) + 8, int((y1 - y0) * scale) + 8
        self.top, self.bottom, self.right, self.left = 8, 8 + plan, 8 + 2 * plan, 8 + 2 * plan + side
        self.swatch = {n: (8 + i * 46, 8 + 2 * plan + 2 * side) for i, n in enumerate(SW)}
        need = 8 + 2 * plan + 2 * side + 48
        self.W, self.H = 1024 if self.w <= 1024 else 2048, 512 if need <= 512 else 1024 if need <= 1024 else 2048
        assert self.w <= self.W and need <= self.H, (name, self.w, need)

    def place(self, q, island):
        n = np.cross(q[2] - q[0], q[3] - q[1])
        if island == 'hull':
            n = n / (np.linalg.norm(n) + 1e-9)
            if abs(n[1]) > .55 or abs(n[1]) > abs(n[0]):
                return np.stack([8 + (q[:, 2] - self.z0) * self.s, (self.top if n[1] > 0 else self.bottom) + np.abs(q[:, 0]) * self.s], 1)
            return np.stack([8 + (q[:, 2] - self.z0) * self.s, (self.right if n[0] > 0 else self.left) + (self.y1 - q[:, 1]) * self.s], 1)
        o, d = self.swatch[island], np.abs(n)
        keep = [a for a in range(3) if a != int(np.argmax(d))]
        return np.array(o) + 5 + np.clip((q[:, keep] - q[:, keep].min(0)) * 14, 0, 30)


def ring(z, half, top, bottom, middle, n, power=1.):
    t = (np.arange(n) + .5) * 2 * math.pi / n; c, s = np.cos(t), np.sin(t)
    return np.stack([half * np.sign(c) * np.abs(c) ** power, middle + np.where(s > 0, top - middle, middle - bottom) * np.sign(s) * np.abs(s) ** power, np.full(n, z)], 1)


def wing(m, side, xs, lead, trail, y, thick, n=9, upright=False, caps='b', part='body'):
    """A wing, or a fin when upright: then x counts upwards from the ground and y is the distance from the middle."""
    c, h = airfoil(n)
    rings = []
    for x in xs:
        chord = lead(x) + c * (trail(x) - lead(x)); across = h * thick(x)
        rings.append(np.stack([np.full(len(c), side * x), y(x) + across, chord], 1) if not upright else np.stack([side * y(x) + across, np.full(len(c), x), chord], 1))
    m.loft(part, rings, 'hull', caps=caps)


def lamp(m, name, p, size=.22): m.box('lamp_' + name, p, (size, size * .7, size * 1.4), name)


def wheel(m, x, y, z, r, w, part='gear'): m.tube(part, [(x - w / 2, y, z), (x + w / 2, y, z)], [r, r], 12, 'tyre'); m.tube(part, [(x - w / 2 - .02, y, z), (x + w / 2 + .02, y, z)], [r * .5, r * .5], 8, 'leg')


# ---- the airliner -------------------------------------------------------------------------------------------------------------------------

def liner(detail):
    m = Mesh(); fine = detail > .7; n = 26 if fine else 10
    z = np.array([-17, -16.7, -16.1, -15.2, -14, -12.6, -10.5, -7, -2, 3, 7, 9.5, 11.6, 13.4, 15, 16.2]) if fine else np.array([-17, -15.6, -12.6, -4, 5, 9.5, 13, 16.2])
    half = curve(z, (-17, .06), (-16.7, .42), (-16.1, .82), (-15.2, 1.25), (-14, 1.62), (-12.6, 1.86), (-10.5, 1.95), (7, 1.95), (9.5, 1.82), (11.6, 1.46), (13.4, 1.02), (15, .58), (16.2, .26))
    top = curve(z, (-17, 3.05), (-16.7, 3.40), (-16.1, 3.86), (-15.2, 4.58), (-14, 5.22), (-12.6, 5.56), (-10.5, 5.66), (7, 5.66), (9.5, 5.64), (11.6, 5.56), (13.4, 5.42), (15, 5.22), (16.2, 5.0))
    low = curve(z, (-17, 2.95), (-16.7, 2.62), (-16.1, 2.32), (-15.2, 2.02), (-14, 1.80), (-12.6, 1.68), (-10.5, 1.64), (5, 1.64), (7, 1.74), (9.5, 2.22), (11.6, 2.86), (13.4, 3.46), (15, 4.06), (16.2, 4.5))
    m.loft('body', [ring(a, h, t, b, (t + b) / 2, n) for a, h, t, b in zip(z, half, top, low)], 'hull', caps='ab')
    m.loft('body', [ring(a, h, t, b, b + .5, 14 if fine else 8) for a, h, t, b in ((-5.4, .5, 2.2, 1.6), (-3.6, 1.9, 2.5, 1.36), (2.6, 1.95, 2.5, 1.34), (4.8, .5, 2.2, 1.62))], 'hull', caps='ab')
    for side in (-1, 1):
        xs = (1.62, 3.2, 6, 9, 12, 14.6, 16) if fine else (1.62, 6, 16)
        lead, trail = (lambda x: np.interp(x, (1.3, 6, 16), (-4.3, -.55, 4.55))), (lambda x: np.interp(x, (1.3, 6, 16), (3.4, 3.65, 6.05)))
        wing(m, side, xs, lead, trail, lambda x: 2.35 + .085 * (x - 1.3), lambda x: np.interp(x, (1.3, 6, 16), (.42, .24, .08)), 8 if fine else 4)
        # the ends of the wings are turned up
        c, h = airfoil(5)
        m.loft('body', [np.stack([side * (16 + a * .55 + h * .05), np.full(len(c), 3.6 + a * 1.9), 4.6 + a * 1.35 + c * (1.45 - .75 * a)], 1) for a in (0, .35, 1)], 'blue', caps='b')
        wing(m, side, (.5, 3, 6.1) if fine else (.5, 6.1), lambda x: np.interp(x, (.5, 6.1), (12.3, 14.9)), lambda x: np.interp(x, (.5, 6.1), (15.6, 16.6)), lambda x: 4.72 + .07 * x, lambda x: np.interp(x, (.5, 6.1), (.17, .06)), 6 if fine else 4)
        # engines
        k = 18 if fine else 8; ex, ey = side * 5.5, 1.62
        r = lambda a, q: np.stack([ex + q * np.cos(np.arange(k) * 2 * math.pi / k), ey + q * np.sin(np.arange(k) * 2 * math.pi / k), np.full(k, a)], 1)
        m.loft('body', [r(a, q) for a, q in ((-4.9, .92), (-4.55, 1.06), (-3.4, 1.12), (-1.7, 1.02), (-.75, .86))], 'hull')
        m.loft('body', [r(-4.9, .92), r(-4.97, .86), r(-4.86, .80)], 'lip', towards=(0, 0, -1))
        m.loft('body', [r(-4.86, .80), r(-4.2, .76)], 'dark', inside=True); m.lid('body', np.concatenate([r(-4.2, .76), r(-4.2, .76)[:1]]), (0, 0, -1), 'dark')
        m.tube('body', [(ex, ey, -4.55), (ex, ey, -4.2)], [.04, .24], 8, 'metal', caps='')
        m.loft('body', [r(-.75, .86), r(-.75, .60)], 'dark', towards=(0, 0, 1)); m.loft('body', [r(-.75, .60), r(.35, .42)], 'metal'); m.lid('body', np.concatenate([r(.35, .42), r(.35, .42)[:1]]), (0, 0, 1), 'burner')
        m.box('body', (ex, 2.62, -1.7), (.22, .75, 3.4), 'hull')
        lamp(m, 'red' if side < 0 else 'green', (side * 15.9, 3.62, 4.7))
        for dz in (-.55, .55): wheel(m, side * 2.75, .52, 1.4 + dz, .52, .62)
        m.box('gear', (side * 2.75, 1.4, 1.4), (.22, 1.9, .26), 'leg'); m.box('gear', (side * 2.2, 1.5, 1.4), (.06, 1.0, 1.5), 'leg')
    wing(m, 1, (4.9, 6.4, 8.6, 10.5) if fine else (4.9, 10.5), lambda x: np.interp(x, (4.9, 6.4, 10.5), (9.4, 11.1, 14.4)), lambda x: np.interp(x, (4.9, 10.5), (15.5, 16.8)), lambda x: 0, lambda x: np.interp(x, (4.9, 10.5), (.24, .08)), 7 if fine else 4, True)
    lamp(m, 'white', (0, 4.75, 16.3)); m.box('beacon', (0, 5.78, -1), (.18, .2, .3), 'red')
    for x in (-.28, .28): wheel(m, x, .42, -13, .42, .3)
    m.box('gear', (0, 1.2, -13), (.18, 1.5, .2), 'leg')
    return m


def liner_paint(p, n, kind):
    x, y, z = np.abs(p[..., 0]), p[..., 1], p[..., 2]; side = np.abs(n[..., 0]) > .42
    c = np.ones(p.shape) * (.93, .935, .94); glow = np.zeros(p.shape)
    body = x < 2.02
    c[(y < 2.75) & body & (n[..., 1] < .5)] = (.70, .73, .76)
    # the colours of both countries run along the hull and up the tail
    wave = 2.92 + .10 * np.sin(z * .33) + np.clip(z - 7, 0, None) ** 1.55 * .16
    tail = (y > 5.3) & (z > 8) & (x < .5)
    for low, high, col in ((0, .30, (.18, .37, .62)), (.30, .42, (.93, .935, .94)), (.42, .72, (.91, .52, .18))): c[body & (y > wave + low) & (y < wave + high) & (y > 2.4)] = col
    c[tail] = (.18, .37, .62)
    # the sun of the north and the dove between the two
    r = np.hypot(z - 14.4, y - 8.2); c[tail & (r < 1.32)] = (.95, .95, .95); c[tail & (r < 1.12)] = (.91, .52, .18)
    dove = tail & (np.abs((y - 8.25) - .55 * np.sin((z - 14.4) * 2.1)) < .16) & (np.abs(z - 14.4) < 1.0); c[dove] = (.97, .97, .97)
    win = side & body & (y > 3.96) & (y < 4.34) & (z > -12.2) & (z < 10.4) & ((z + 40) % .82 < .36) & (np.abs(z + 1.0) > .5)
    c[win] = (.10, .13, .17); glow[win] = (1., .80, .48)
    c[body & side & (((np.abs(z + 13.0) < .56) | (np.abs(z - 11.0) < .5)) & (np.abs(np.abs(y - 3.75) - .92) < .035) | (np.abs(np.abs(z + 13.0) - .56) < .03) & (np.abs(y - 3.75) < .92))] = (.45, .47, .50)
    # the windows of the pilots
    front = body & (z > -15.75) & (z < -14.62) & (y > 3.98 + (z + 15.75) * .20) & (y < 4.52 + (z + 15.75) * .30) & (x > .06) & (np.abs(x - .72) > .035)
    c[front] = (.06, .08, .10); glow[front] = (.10, .16, .20)
    for a in np.arange(-15, 16, 2.7): c[body & (np.abs(z - a) < .018)] *= .82
    wing_ = ~body
    c[wing_ & (y < 4.4) & (z > -5)] = (.80, .82, .84)
    c[wing_ & (np.abs(z - (np.interp(x, (1.3, 6, 16), (3.4, 3.65, 6.05)) - np.interp(x, (1.3, 16), (1.5, .7)))) < .03)] = (.42, .44, .46)
    c[wing_ & (z < np.interp(x, (1.3, 6, 16), (-4.3, -.55, 4.55)) + .22) & (y < 4.4)] = (.62, .64, .66)
    nac = (np.abs(x - 5.5) < 1.2) & (z < -.6) & (y < 2.9); c[nac] = (.90, .905, .91); c[nac & (np.abs(z + 3.0) < .28)] = (.18, .37, .62); c[nac & (np.abs(z + 2.45) < .12)] = (.91, .52, .18)
    return c, glow


# ---- the bomber ------------------------------------------------------------------------------------------------------------------------------

def raider(detail):
    m = Mesh(); fine = detail > .7; n = 22 if fine else 10
    z = np.array([-14, -13.7, -13, -12, -10.6, -9, -6, -2, 3, 7, 10, 12.4, 14]) if fine else np.array([-14, -13, -10.6, -4, 4, 10, 14])
    half = curve(z, (-14, .10), (-13.7, .46), (-13, .78), (-12, 1.0), (-10.6, 1.16), (-9, 1.24), (3, 1.26), (7, 1.12), (10, .84), (12.4, .56), (14, .36))
    top = curve(z, (-14, 3.02), (-13.7, 3.32), (-13, 3.62), (-12, 3.92), (-10.6, 4.26), (-9, 4.32), (-2, 4.26), (7, 4.14), (10, 3.98), (12.4, 3.76), (14, 3.52))
    low = curve(z, (-14, 2.92), (-13.7, 2.62), (-13, 2.30), (-12, 2.02), (-10.6, 1.80), (-9, 1.70), (3, 1.70), (7, 1.92), (10, 2.32), (12.4, 2.62), (14, 2.78))
    m.loft('body', [ring(a, h, t, b, (t + b) / 2, n) for a, h, t, b in zip(z, half, top, low)], 'hull', caps='ab')
    for side in (-1, 1):
        lead, trail = (lambda x: np.interp(x, (.9, 4.6, 14), (-5.0, -1.2, 5.6))), (lambda x: np.interp(x, (.9, 4.6, 14), (3.6, 3.9, 8.1)))
        wing(m, side, (1.2, 2.6, 4.6, 7.5, 10.8, 14) if fine else (1.2, 4.6, 14), lead, trail, lambda x: 3.05 - .022 * x, lambda x: np.interp(x, (.9, 4.6, 14), (.44, .28, .08)), 8 if fine else 4)
        k = 16 if fine else 8; cx = side * 1.86
        r = lambda a, q, y=2.98: np.stack([cx + q * np.cos(np.arange(k) * 2 * math.pi / k), y + q * np.sin(np.arange(k) * 2 * math.pi / k), np.full(k, a)], 1)
        m.loft('body', [r(a, q) for a, q in ((-5.6, .74), (-5.0, .86), (-2, .92), (3, .88), (5.2, .72), (6.0, .62))], 'hull')
        m.loft('body', [r(-5.6, .74), r(-5.66, .68), r(-5.5, .64)], 'lip', towards=(0, 0, -1)); m.loft('body', [r(-5.5, .64), r(-4.4, .56)], 'dark', inside=True); m.lid('body', np.concatenate([r(-4.4, .56), r(-4.4, .56)[:1]]), (0, 0, -1), 'dark')
        m.loft('body', [r(6.0, .62), r(5.96, .54), r(5.2, .50)], 'dark', inside=True); m.lid('body', np.concatenate([r(5.2, .50), r(5.2, .50)[:1]]), (0, 0, 1), 'burner')
        # pods at the rear edge of the wings, for the wheels
        m.loft('body', [ring(a, h, 2.86 + h, 2.86 - h, 2.86, 10 if fine else 6) + (side * 5.1, 0, 0) for a, h in ((.6, .10), (1.6, .42), (4.4, .52), (6.6, .38), (8.0, .06))], 'hull', caps='ab')
        wing(m, side, (.4, 2.4, 4.9) if fine else (.4, 4.9), lambda x: np.interp(x, (.4, 4.9), (10.2, 13.3)), lambda x: np.interp(x, (.4, 4.9), (13.2, 14.8)), lambda x: 4.55 + .05 * x, lambda x: np.interp(x, (.4, 4.9), (.15, .05)), 6 if fine else 4)
        lamp(m, 'red' if side < 0 else 'green', (side * 13.95, 2.78, 6.2))
        for dz in (-.5, .5): wheel(m, side * 5.1, .46, 3.8 + dz, .46, .5)
        m.box('gear', (side * 5.1, 1.5, 3.8), (.2, 1.9, .24), 'leg')
    wing(m, 1, (3.8, 5.2, 7, 8.9) if fine else (3.8, 8.9), lambda x: np.interp(x, (3.8, 8.9), (7.6, 12.2)), lambda x: np.interp(x, (3.8, 8.9), (13.4, 14.9)), lambda x: 0, lambda x: np.interp(x, (3.8, 8.9), (.20, .07)), 7 if fine else 4, True)
    m.tube('body', [(-.16, 3.16, 13.9), (-.16, 3.16, 15.1)], [.05, .04], 6, 'dark'); m.tube('body', [(.16, 3.16, 13.9), (.16, 3.16, 15.1)], [.05, .04], 6, 'dark')
    lamp(m, 'white', (0, 9.0, 14.5), .16)
    for x in (-.24, .24): wheel(m, x, .38, -10, .38, .26)
    m.box('gear', (0, 1.15, -10), (.16, 1.4, .18), 'leg')
    return m


def raider_paint(p, n, kind):
    x, y, z = np.abs(p[..., 0]), p[..., 1], p[..., 2]; rng = np.random.default_rng(8)
    c = np.ones(p.shape); glow = np.zeros(p.shape)
    # sand and brown above, pale below
    blot = sum(a * np.sin(x * u + v + a * 3) * np.sin(z * w + v * 1.7) for a, u, w, v in ((1, .55, .42, 1.2), (.7, .9, .33, 4.1), (.5, 1.6, .8, 2.2)))
    c[:] = (.76, .64, .44); c[blot > .28] = (.52, .38, .24); c[blot < -.55] = (.44, .42, .27)
    under = (n[..., 1] < -.25) | (y < 2.35) & (x < 1.4); c[under] = (.66, .73, .77)
    body = x < 1.3
    # a dark nose without paint for the radar, and the windows of the crew
    c[body & (z < -13.15)] = (.16, .15, .14)
    front = body & (z > -12.15) & (z < -11.05) & (y > 3.62 + (z + 12.15) * .10) & (y < 4.05 + (z + 12.15) * .26); c[front] = (.05, .07, .09); glow[front] = (.16, .10, .05)
    for a in np.arange(-13, 14, 2.1): c[body & (np.abs(z - a) < .02)] *= .72
    c[body & (n[..., 1] < -.5) & ((np.abs(np.abs(x) - .8) < .025) & (z > -4) & (z < 4) | (x < .8) & (np.abs(np.abs(z) - 4) < .03) | (x < .02) & (np.abs(z) < 4))] = (.30, .33, .35)
    # the red field of the south with its pale crescent
    for zz, yy, r in ((9.3, None, .62),):
        d = np.hypot(z - zz, y - 3.2); m_ = body & (np.abs(n[..., 0]) > .4) & (d < r); c[m_] = (.72, .22, .15); c[m_ & (d < r * .74) & (np.hypot(z - zz - .17, y - 3.2) > r * .56)] = (.93, .87, .70)
    d = np.hypot(x - 9.6, z - 5.1); w = d < 1.12; c[w] = (.72, .22, .15); c[w & (d < .84) & (np.hypot(x - 9.6, z - 5.42) > .64)] = (.93, .87, .70)
    fin = (x < .4) & (y > 4.4) & (z > 7); c[fin & (y > 7.2) & (y < 8.0)] = (.72, .22, .15)
    pods = (np.abs(x - 1.86) < .95) & (z > 4.2) & (y < 3.95) & (y > 2.0); c[pods] = c[pods] * np.clip(1.5 - (z[pods] - 4.2) * .5, .45, 1)[:, None]
    c[~body & (np.abs(z - (np.interp(x, (.9, 4.6, 14), (3.6, 3.9, 8.1)) - .95)) < .028) & (x > 2.9)] *= .6
    return c, glow


# ---- the one without a cockpit --------------------------------------------------------------------------------------------------------------------

NEMO_X = (0, .7, 1.5, 2.4, 3.6, 5.4, 7.3, 8.4)
def nemo_lead(x): return np.interp(x, NEMO_X, (-5.9, -5.0, -3.9, -2.75, -1.35, .65, 2.75, 3.95))
def nemo_trail(x): return np.interp(x, NEMO_X, (3.9, 3.2, 2.5, 3.1, 3.9, 3.0, 3.75, 4.35))
def nemo_thick(x): return np.interp(x, NEMO_X, (.92, .86, .70, .44, .27, .19, .10, .04))


def nemo(detail):
    m = Mesh(); fine = detail > .7
    c, h = airfoil(11 if fine else 5)
    for side in (-1, 1):
        rings = [np.stack([np.full(len(c), side * x), 1.95 + .02 * x + np.where(h > 0, h * 1.12, h * .74) * nemo_thick(x), nemo_lead(x) + c * (nemo_trail(x) - nemo_lead(x))], 1) for x in (NEMO_X if fine else (0, 1.5, 3.6, 8.4))]
        m.loft('body', rings, 'hull', caps='b')
        # mouths on the back, slits at the end
        m.add('body', [[(side * .28, 2.93, -1.7), (side * 1.12, 2.80, -1.35), (side * 1.12, 2.50, -1.5), (side * .28, 2.55, -1.9)]], 'dark', towards=(0, .2, -1))
        m.loft('body', [np.array([(side * .28, 2.93, -1.7), (side * 1.12, 2.80, -1.35)]), np.array([(side * .28, 2.86, .8), (side * 1.12, 2.62, .8)])], 'hull', closed=False, towards=(0, 1, 0))
        m.add('body', [[(side * .3, 2.42, 2.55), (side * 1.25, 2.30, 2.15), (side * 1.25, 2.22, 2.2), (side * .3, 2.30, 2.6)]], 'burner', towards=(0, 0, 1))
        m.box('gear', (side * 1.9, .95, 1.1), (.12, 1.5, .14), 'leg'); wheel(m, side * 1.9, .34, 1.1, .34, .22)
        # the doors under the belly
        m.box('door_' + ('L' if side < 0 else 'R'), (side * .36, 1.30, -.6), (.70, .04, 3.0), 'dark')
        lamp(m, 'red' if side < 0 else 'green', (side * 8.3, 2.12, 3.95), .10)
    m.box('eye', (0, 1.36, -.6), (1.3, .03, 2.8), 'eye'); m.box('eye', (0, 1.78, -5.72), (.34, .10, .16), 'eye')
    m.box('gear', (0, .9, -3.4), (.1, 1.4, .12), 'leg'); wheel(m, 0, .3, -3.4, .3, .18)
    return m


def nemo_paint(p, n, kind):
    x, z = np.abs(p[..., 0]), p[..., 2]
    c = np.ones(p.shape) * (.075, .082, .092); glow = np.zeros(p.shape)
    edge = (z < nemo_lead(x) + .34) | (z > nemo_trail(x) - .30); c[edge] = (.13, .14, .155)
    # joints in the shape of teeth, with a cold light in them
    seam = np.zeros(x.shape, bool)
    for a, b in ((1.5, .24), (3.6, .22), (5.4, .2)): seam |= np.abs(x - a - b * np.abs(((z + 20) % .8) / .4 - 1)) < .022
    for a in (-2.9, .4): seam |= (np.abs(z - a - .2 * np.abs(((x + 20) % .8) / .4 - 1)) < .022) & (x < 2.6)
    c[seam] = (.16, .175, .19); glow[seam] = (.12, .42, .46)
    rim = z > nemo_trail(x) - .10; glow[rim] = (.05, .17, .19)
    return c, glow


KINDS = (('liner', Kind('liner', 28, -17.1, 16.9, 16.75, 0, 10.9), liner, liner_paint), ('raider', Kind('raider', 32, -14.1, 15.2, 14.1, 0, 9.3), raider, raider_paint), ('nemo', Kind('nemo', 40, -6, 4.6, 8.5, .2, 3.2), nemo, nemo_paint))


# the part of the plan view on the picture of the shadow: half the width, the front end, the length. The same numbers stand in GroundShadow.
SHADOWS = dict(liner=(19, -19, 38), raider=(16, -16, 34), nemo=(10, -7.5, 14))


def shadow(near, name):
    half, front, length = SHADOWS[name]
    m = np.zeros((512, 512), np.uint8)
    for chunk in (c[0] for part, chunks in near.parts.items() if not part.startswith(('gear', 'lamp', 'door')) for c in chunks):
        for q in chunk: cv2.fillConvexPoly(m, np.round(np.stack([(q[:, 0] + half) / 2 / half * 512, (q[:, 2] - front) / length * 512], 1) * 16).astype(np.int32), 255, cv2.LINE_AA, 4)
    m = cv2.resize(cv2.GaussianBlur(m, (0, 0), 6), (256, 256), interpolation=cv2.INTER_AREA)
    Image.fromarray(np.dstack([m * 0, m * 0, m * 0, m])).save(A + f'textures/effect/shadow_{name}.png')
    with open(A + f'textures/effect/shadow_{name}.png.mcmeta', 'w') as o: o.write(open(A + 'textures/effect/shadow.png.mcmeta').read())


def main():
    for name, kind, build, paint in KINDS:
        if len(sys.argv) > 1 and name not in sys.argv[1:]: continue
        f.W, f.H, f.S, f.place, f.LOOSE = kind.W, kind.H, kind.s, kind.place, ('gear', 'lamp', 'beacon', 'eye', 'door')
        near, far = build(1), build(.4)
        # from afar nobody sees wheels and doors, and everything is one piece
        far.parts = {'body': sum((v for k, v in far.parts.items() if not k.startswith(('gear', 'eye', 'door', 'lamp', 'beacon'))), [])}
        f.write(near, name + '.obj'); f.write(far, name + '_far.obj')
        points, normals, used, near_ = seen = f.surface(near)
        n = normals[tuple(near_)]; n = n / np.maximum(np.linalg.norm(n, axis=-1, keepdims=True), 1e-6)
        im, glow = paint(points, n, kind); im = im.astype(np.float32)
        rng = np.random.default_rng(3); H, W = kind.H, kind.W
        noise = lambda w, h: cv2.resize(rng.normal(0, 1, (h, w)).astype(np.float32), (W, H), interpolation=cv2.INTER_CUBIC)
        dirt = 1 if name == 'raider' else .45
        im *= (1 + dirt * (.040 * noise(48, 48) + .045 * noise(40, 420)) + .012 * rng.normal(0, 1, (H, W)).astype(np.float32))[..., None]
        im *= (.46 + .54 * f.shadow(near, *seen))[..., None]
        glow = glow.astype(np.float32)
        for s, (x, y) in kind.swatch.items():
            im[y:y + 42, x:x + 42] = COLOURS[s]; glow[y:y + 42, x:x + 42] = GLOW.get(s, (0, 0, 0))
        full = np.full((H, W, 1), 255, np.uint8)
        Image.fromarray(np.concatenate([np.clip(im * 255, 0, 255).astype(np.uint8), full], -1)).save(A + f'textures/entity/{name}.png', optimize=True)
        Image.fromarray(np.concatenate([np.clip(glow * 255, 0, 255).astype(np.uint8), full], -1)).save(A + f'textures/entity/{name}_e.png', optimize=True)
        for t in (name, name + '_e'):
            with open(A + f'textures/entity/{t}.png.mcmeta', 'w') as o: o.write('{\n\t"texture": {\n\t\t"blur": true,\n\t\t"clamp": true\n\t}\n}\n')
        shadow(near, name)
        print(name, W, H)


if __name__ == '__main__': main()
