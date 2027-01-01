"""The fighter BK-52, an invented aircraft: the mesh with its moving parts, a simple version for the distance, the texture and its light-emitting pixels.
The cockpit has a mesh and a texture of its own, see make_cockpit.py.

Axes as in the game: +x right wing, +y up, -z nose, the wheels stand on y = 0. Needs numpy, scipy, Pillow, opencv, cairocffi and embreex.
"""
import math, os
import cairocffi as cairo, cv2, numpy as np
from PIL import Image
from scipy.interpolate import PchipInterpolator
from scipy.ndimage import distance_transform_edt

A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/b2/')
LOOSE = ('gear', 'glass', 'canopy', 'brake', 'marks')          # parts that throw no shade on the others
W, H, S = 2048, 1024, 44          # texture size, pixels per block
Z0, X0, YT = -11.6, -7.6, 4.75     # corner of the plan views, top of the side views
TOP, BOTTOM, LEFT, RIGHT = (8, 8), (980, 8), (8, 690), (980, 690)
FIN = {(-1, 1): (8, 850), (-1, -1): (234, 850), (1, 1): (460, 850), (1, -1): (686, 850)}   # (side, outer or inner face)
PIPE, INSIDE = (920, 850, 200, 74), (920, 932, 200, 84)
NUMBER, NAME = (1520, 856, 230, 124), (1520, 988, 230, 32)     # what is written on the nose and on the fins
SECOND = 240     # so far to the right of the number there is room for another
OPEN = (-7.45, -4.8, 5, 10)        # the hole for the cockpit: from, to, first and last of the 32 corners of a ring that lie at its edge
SWATCH = {n: (1150 + i % 8 * 44, 850 + i // 8 * 44) for i, n in enumerate(('dark', 'metal', 'tyre', 'leg', 'seat', 'suit', 'helmet', 'visor', 'tub', 'frame', 'glass', 'red', 'green', 'white', 'door', 'lip', 'mirror'))}


class Mesh:
    def __init__(self):
        self.parts = {}

    def add(self, part, quads, island, inside=False, towards=None):
        """quads: n x 4 x 3. They are turned so that the surface looks away from its middle, or towards it, or in a given direction."""
        q = np.asarray(quads, float)
        n = np.cross(q[:, 2] - q[:, 0], q[:, 3] - q[:, 1])
        keep = np.linalg.norm(n, axis=1) > 1e-7
        q, n = q[keep], n[keep]
        c = q.mean(1)
        if n.sum(0) @ np.asarray(towards) < 0 if towards is not None else ((n * (c - c.mean(0))).sum() < 0) != inside: q = q[:, ::-1]
        self.parts.setdefault(part, []).append((q, island))

    def place(self, part, points, at, towards):
        """A grid of points with a given place on the texture for each of them."""
        p, at = np.asarray(points, float), np.asarray(at, float)
        cells = lambda r: np.stack([r[:-1, :-1], r[1:, :-1], r[1:, 1:], r[:-1, 1:]], 2).reshape(-1, 4, r.shape[-1])
        q, t = cells(p), cells(at)
        if np.cross(q[:, 2] - q[:, 0], q[:, 3] - q[:, 1]).sum(0) @ np.asarray(towards) < 0: q, t = q[:, ::-1], t[:, ::-1]
        for a, b in zip(q, t): self.parts.setdefault(part, []).append((a[None], ('at', b)))

    def loft(self, part, rings, island, closed=True, inside=False, caps='', towards=None):
        r = np.asarray(rings, float)
        if closed: r = np.concatenate([r, r[:, :1]], 1)
        self.add(part, np.stack([r[:-1, :-1], r[1:, :-1], r[1:, 1:], r[:-1, 1:]], 2).reshape(-1, 4, 3), island, inside, towards)
        for end in caps:
            ring = r[0 if end == 'a' else -1]
            self.lid(part, ring, ring.mean(0) - r[1 if end == 'a' else -2].mean(0), island)

    def lid(self, part, ring, towards, island):
        """A flat face over a ring of points."""
        ring, m = np.asarray(ring, float), np.mean(ring[:-1], 0)
        fan = np.array([[m, a, b, m] for a, b in zip(ring[:-1], ring[1:])])
        if np.cross(fan[:, 1] - fan[:, 0], fan[:, 2] - fan[:, 0]).sum(0) @ np.asarray(towards) < 0: fan = fan[:, ::-1]
        self.parts.setdefault(part, []).append((fan, island))

    def box(self, part, centre, size, island):
        c, h = np.array(centre, float), np.array(size, float) / 2
        v = lambda x, y, z: c + h * (x, y, z)
        self.add(part, [[v(-1, -1, -1), v(1, -1, -1), v(1, 1, -1), v(-1, 1, -1)], [v(-1, -1, 1), v(-1, 1, 1), v(1, 1, 1), v(1, -1, 1)], [v(-1, -1, -1), v(-1, 1, -1), v(-1, 1, 1), v(-1, -1, 1)],
                        [v(1, -1, -1), v(1, -1, 1), v(1, 1, 1), v(1, 1, -1)], [v(-1, 1, -1), v(1, 1, -1), v(1, 1, 1), v(-1, 1, 1)], [v(-1, -1, -1), v(-1, -1, 1), v(1, -1, 1), v(1, -1, -1)]], island)

    def tube(self, part, points, radii, n, island, caps='ab'):
        p = np.asarray(points, float)
        d = p[-1] - p[0]
        d /= np.linalg.norm(d)
        u = np.cross(d, (0, 0, 1) if abs(d[2]) < .9 else (1, 0, 0))
        u /= np.linalg.norm(u)
        v = np.cross(d, u)
        t = np.arange(n) * 2 * math.pi / n
        self.loft(part, [q + r * (np.cos(t)[:, None] * u + np.sin(t)[:, None] * v) for q, r in zip(p, radii)], island, caps=caps)


def skin(z, t):
    """A ring of the fuselage at z: x and y at the angles t, a quarter turn is the top."""
    half = curve(z, (-11, .015), (-10.3, .26), (-9, .56), (-7.5, .80), (-6, .93), (-4, 1.02), (0, 1.05), (3.6, .95), (5.6, .72), (7.4, .40), (9.2, .15))
    top = curve(z, (-11, 2.60), (-10.3, 2.80), (-9, 3.10), (-7.5, 3.36), (-6, 3.50), (-4, 3.60), (0, 3.66), (4, 3.50), (7, 3.18), (9.2, 2.86))
    bottom = curve(z, (-11, 2.57), (-10.3, 2.38), (-9, 2.14), (-7.5, 1.99), (-6, 1.91), (-4, 1.88), (0, 1.88), (4, 1.96), (7, 2.14), (9.2, 2.44))
    middle = curve(z, (-11, 2.585), (-9, 2.63), (-6, 2.72), (-3, 2.82), (4, 2.80), (9.2, 2.66))
    sharp = curve(z, (-11, .8), (-7, .78), (-3, .9), (0, 1), (9.2, 1))
    c, s = np.cos(t), np.sin(t)
    return half * np.sign(c) * np.abs(c) ** sharp, middle + np.where(s > 0, top - middle, middle - bottom) * np.sign(s) * np.abs(s) ** (1 / sharp)


def on_top(z, x):
    """Height of the fuselage at a distance from the middle."""
    t = np.linspace(0, math.pi / 2, 200)
    a, b = skin(z, t)
    return np.interp(x, a[::-1], b[::-1])


def beside(z, y):
    """Half width of the fuselage at a height."""
    t = np.linspace(-math.pi / 2, math.pi / 2, 400)
    a, b = skin(z, t)
    return np.interp(y, b, a)


def spine(z, t, lift=0.):
    """The back behind the canopy: x and y at the angles t from the right to the left."""
    half = curve(z, (-5.1, .49), (-4, .48), (-1.5, .40), (2.5, .30), (6.2, .10)) + lift
    top = curve(z, (-5.1, 4.18), (-4.6, 4.18), (-3, 4.10), (0, 3.94), (3, 3.72), (6.2, 3.32)) + lift
    return half * np.cos(t) * (1.2 - .2 * np.sin(t)), 3.15 + (top - 3.15) * np.sin(t) ** .8


def canopy(z, t, lift=0.):
    """The glass over the cockpit: x and y at the angles t from the right to the left. It stands on the fuselage."""
    half = curve(z, (-8.5, .04), (-8.2, .27), (-7.9, .39), (-7.45, .485), (-7, .525), (-6, .56), (-5.2, .575), (-4.55, .555))
    top = curve(z, (-8.5, 3.23), (-8.2, 3.52), (-7.9, 3.79), (-7.45, 4.12), (-7, 4.34), (-6.3, 4.49), (-5.6, 4.48), (-5, 4.36), (-4.55, 4.20))
    foot = on_top(z, half) - .02
    c, s = np.cos(t), np.clip(np.sin(t), 0, 1)
    return (half + lift) * np.sign(c) * np.abs(c) ** .72 * (1 + .10 * np.abs(np.sin(2 * t))), foot + (top + lift - foot) * s ** .86


def curve(z, *points):
    a = np.array(points, float)
    return PchipInterpolator(a[:, 0], a[:, 1])(z)


def oval(n, half, top, bottom, middle, power_x=1., power_y=1.):
    t = (np.arange(n) + .5) * 2 * math.pi / n
    c, s = np.cos(t), np.sin(t)
    return half * np.sign(c) * np.abs(c) ** power_x, middle + np.where(s > 0, top - middle, middle - bottom) * np.sign(s) * np.abs(s) ** power_y


def airfoil(n):
    """Upper side from the trailing to the leading edge, then the lower side back; chord 0..1, thickness -1..1."""
    c = (1 - np.cos(np.linspace(0, math.pi, n))) / 2
    t = 2.6 * np.sqrt(c) * (1 - c) ** 1.05 / 1.02
    return np.concatenate([c[::-1], c[1:-1]]), np.concatenate([t[::-1], -t[1:-1]])


# wing planform: leading edge, hinge of the elevons, trailing edge, height and thickness at a distance from the middle
def leading(x): return np.interp(x, (.6, 1.45, 3.3, 7.05, 7.35), (-5.1, -4.0, .55, 4.55, 5.2))
def trailing(x): return np.interp(x, (.6, 7.05, 7.35), (7.15, 6.35, 6.3))
def hinge(x): return trailing(x) - np.interp(x, (.6, 7.35), (1.15, .55))
def wing_y(x): return 2.86 - .028 * x
def wing_t(x): return np.interp(x, (.6, 1.45, 3.3, 7.35), (.25, .23, .17, .035))


def build(detail):
    m = Mesh()
    fine = detail > .7
    n = lambda k: max(6, int(round(k * detail / 2)) * 2)

    # fuselage, with a soft edge along the nose and a hole for the cockpit
    z = np.array([-11, -10.75, -10.3, -9.6, -8.8, -8.1, -7.45, -6.7, -6, -5.4, -4.8, -4, -3, -1.6, 0, 1.8, 3.6, 5.2, 6.8, 8.2, 9.2]) if fine else np.array([-11, -10.3, -9, -7, -5, -2, 2, 5.2, 9.2])
    k = n(32)
    t = (np.arange(k + 1) + .5) * 2 * math.pi / k
    r = np.array([np.stack([*skin(a, t), np.full(k + 1, a)], 1) for a in z])
    q = np.stack([r[:-1, :-1], r[1:, :-1], r[1:, 1:], r[:-1, 1:]], 2)
    solid = np.ones(q.shape[:2], bool)
    if fine: solid[np.ix_((z[:-1] > OPEN[0] - .01) & (z[1:] < OPEN[1] + .01), (np.arange(k) >= OPEN[2]) & (np.arange(k) < OPEN[3]))] = False
    m.add('body', q[solid], 'hull')
    m.lid('body', r[0], (0, 0, -1), 'hull')
    m.lid('body', r[-1], (0, 0, 1), 'hull')
    # spine behind the canopy
    z = np.array([-5.1, -4.6, -4, -3, -1.5, .5, 2.5, 4.5, 6.2]) if fine else np.array([-5.1, -4, -1.5, 2, 6.2])
    if fine: z[0] = -4.72
    m.loft('body', [np.stack([*spine(a, t), np.full(len(t), a)], 1) for t in [np.linspace(0, math.pi, n(16) + 1)] for a in z], 'hull', closed=False)
    ring = np.stack([*spine(z[0], np.linspace(0, math.pi, n(16) + 1)), np.full(n(16) + 1, z[0])], 1)
    m.lid('body', np.concatenate([ring, ring[:1]]), (0, 0, -1), 'tub')

    for side in (-1, 1):
        # intake and engine: square lips in front, round nozzle behind
        z = np.array([-3.7, -3.3, -2.6, -1.4, 0, 2, 4, 6, 7.6, 8.5]) if fine else np.array([-3.7, -1.4, 3, 8.5])
        cx = curve(z, (-3.7, 1.50), (-1, 1.42), (3, 1.10), (8.5, .82))
        half = curve(z, (-3.7, .55), (-1, .64), (3, .74), (8.5, .69))
        top = curve(z, (-3.7, 3.02), (-1, 3.16), (3, 3.34), (6, 3.34), (8.5, 3.24))
        bottom = curve(z, (-3.7, 1.86), (-1, 1.76), (3, 1.80), (6, 1.86), (8.5, 1.96))
        square = curve(z, (-3.7, .20), (-1, .34), (3, .72), (6, 1), (8.5, 1))
        rings = []
        for i in range(len(z)):
            x, y = oval(n(28), half[i], top[i], bottom[i], (top[i] + bottom[i]) / 2, square[i], square[i])
            rake = np.interp(z[i], (-3.7, -1.4), (1, 0))
            rings.append(np.stack([side * (cx[i] + x), y, z[i] + rake * ((3.02 - y) * .62 + x * .35)], 1))
        m.loft('body', rings, 'hull')
        if fine:
            lip = np.array(rings[0])
            c = lip.mean(0)
            duct = [c + (lip - c) * (k, k, 1) + (0, 0, d) for k, d in ((1, 0), (.94, .06), (.90, .9), (.86, 2.2))]
            m.loft('body', duct[:2], 'lip', inside=True)
            m.loft('body', duct[1:], 'dark', inside=True)
            m.lid('body', np.concatenate([duct[3], duct[3][:1]]), (0, 0, -1), 'dark')
        else:
            m.lid('body', np.concatenate([rings[0], rings[0][:1]]), (0, 0, -1), 'dark')
        # nozzle: outside, rim, glowing inside
        k = n(24)
        t = np.arange(k) * 2 * math.pi / k
        ring = lambda r, zz: np.stack([side * .82 + r * np.cos(t), 2.60 + r * np.sin(t), np.full(k, zz)], 1)
        m.loft('body', [ring(*p) for p in ((.70, 8.2), (.70, 8.75), (.66, 9.25), (.585, 9.85))], 'pipe')
        m.loft('body', [ring(*p) for p in ((.585, 9.85), (.53, 9.83))], 'dark', towards=(0, 0, 1))
        m.loft('body', [ring(*p) for p in ((.53, 9.83), (.47, 9.2), (.54, 8.4))], 'inside', inside=True)
        m.lid('body', np.concatenate([ring(.54, 8.4), ring(.54, 8.4)[:1]]), (0, 0, 1), 'burner')

        # a smooth foot for the fin
        z = np.array([2.6, 3.2, 4.4, 6, 7.4, 8.3, 8.8]) if fine else np.array([2.6, 4.4, 7.4, 8.8])
        half, high = curve(z, (2.6, .05), (4.4, .30), (6, .33), (7.4, .29), (8.8, .03)), curve(z, (2.6, .02), (4.4, .22), (7.4, .22), (8.8, .02))
        m.loft('body', [np.stack([*(lambda x, y: (side * (1.52 + x), y))(*oval(n(12), half[i], 2.90 + high[i], 2.90 - high[i], 2.90)), np.full(n(12), z[i])], 1) for i in range(len(z))], 'hull', caps='ab')
        # wing and elevon
        c, h = airfoil(9 if fine else 4)
        xs = (.6, 1.45, 2.3, 3.3, 4.5, 5.8, 7.05, 7.35) if fine else (.6, 1.45, 3.3, 7.35)
        m.loft('body', [np.stack([np.full(len(c), side * x), wing_y(x) + h * wing_t(x), leading(x) + c * (hinge(x) + .12 - leading(x))], 1) for x in xs], 'hull', caps='b')
        xs = (1.75, 4, 7.0)
        flap = [np.stack([np.full(4, side * x), wing_y(x) + np.array([1, .1, -.1, -1]) * wing_t(x) * .42, np.array([hinge(x), trailing(x), trailing(x), hinge(x)])], 1) for x in xs]
        m.loft('elevon_' + ('L' if side < 0 else 'R'), flap, 'hull', caps='ab')

        # fin, leaning outwards
        a, root = math.radians(24), np.array([side * 1.62, 3.0, 0])
        up, out = np.array([side * math.sin(a), math.cos(a), 0]), np.array([side * math.cos(a), -math.sin(a), 0])
        rings = []
        for s in ((0, .5, 1.6, 2.6, 2.85) if fine else (0, 2.85)):
            z0, z1 = np.interp(s, (0, .5, 2.6, 2.85), (3.6, 4.55, 6.55, 7.0)), np.interp(s, (0, 2.85), (7.9, 8.55))
            rings.append(root + up * s + np.outer(h, out) * (.13 - .028 * s) + np.outer(z0 + c * (z1 - z0), (0, 0, 1)))
        m.loft('body', rings, ('fin', side, root, up, out), caps='b')
        if not fine: continue

        # keels under the engines, launch rails, tip lights
        rings = []
        for s in (0, .8):
            z0, z1 = 5.2 + .8 * s, 7.6 + .2 * s
            rings.append(np.array([side * 1.18, 2.12, 0]) + np.array([side * .42, -.9, 0]) * s + np.outer(h, (.9, side * .42, 0)) * .05 + np.outer(z0 + c * (z1 - z0), (0, 0, 1)))
        m.loft('body', rings, 'metal', caps='b')
        for x in (3.35, 4.95):
            y = wing_y(x) - wing_t(x)
            m.loft('body', [np.array([(side * x + a * .05 * k, y + b, zz) for a, b in ((-1, .1), (1, .1), (1, -.2), (-1, -.2))]) for zz, k in ((leading(x) + .5, .3), (leading(x) + .9, 1), (hinge(x) - .5, 1), (hinge(x) - .1, .3))], 'metal', caps='ab')
        m.tube('light_' + ('L' if side < 0 else 'R'), [(side * 7.36, wing_y(7.35), 5.35), (side * 7.36, wing_y(7.35), 5.65), (side * 7.36, wing_y(7.35), 5.85)], (.02, .05, .02), 6, 'red' if side < 0 else 'green')

        # main leg, folds forward into the engine housing
        g = 'gear_' + ('L' if side < 0 else 'R')
        m.tube(g, [(side * 1.45, 2.4, 1.6), (side * 1.72, .95, 1.6)], (.11, .10), 10, 'leg')
        m.tube(g, [(side * 1.72, 1.15, 1.6), (side * 1.80, .5, 1.6)], (.065, .065), 10, 'metal')
        m.tube(g, [(side * 1.45, 2.1, .95), (side * 1.72, 1.1, 1.55)], (.045, .045), 6, 'leg')
        wheel(m, g, side * 1.93, .5, 1.6, .5, .15)
        m.box(g, (side * 2.0, 1.75, 1.6), (.04, .95, 1.0), 'door')

    # flat tail between the nozzles
    m.loft('body', [[(x * a, 2.66 + b * t, zz) for a, b in ((-1, 0), (0, 1), (1, 0), (0, -1))] for zz, x, t in ((8, .32, .24), (9.4, .22, .14), (10.3, .10, .03))], 'metal', caps='b')
    m.tube('body', [(0, 2.585, -10.95), (0, 2.585, -12.0)], (.022, .012), 5, 'metal')
    m.tube('light_tail', [(0, 2.66, 10.28), (0, 2.66, 10.4)], (.05, .03), 6, 'white')
    if fine:
        roof(m)
        brake(m)
        marks(m)
        m.tube('gear_nose', [(0, 2.35, -6.2), (0, .95, -6.35)], (.085, .08), 10, 'leg')
        m.tube('gear_nose', [(0, 1.1, -6.33), (0, .38, -6.4)], (.05, .05), 8, 'metal')
        m.tube('gear_nose', [(0, 1.95, -5.4), (0, 1.05, -6.3)], (.04, .04), 6, 'leg')
        for x in (-.15, .15): wheel(m, 'gear_nose', x, .38, -6.4, .38, .08)
        m.box('gear_nose', (.32, 1.62, -6.3), (.03, .5, 1.3), 'door')
        m.box('gear_nose', (0, 1.28, -6.47), (.13, .13, .07), 'white')
    else:
        glass(m, 'body', 6, 'glass', np.linspace(-8.5, -4.6, 5))
    return m


def wheel(m, part, x, y, z, r, w):
    m.tube(part, [(x + w * a, y, z) for a in (-1, -.72, .72, 1)], (r * .86, r, r, r * .86), 16, 'tyre')
    m.tube(part, [(x + w * a, y, z) for a in (-1.06, 1.06)], (r * .52, r * .52), 10, 'metal')


def glass(m, part, n, island, z):
    t = np.linspace(0, math.pi, n + 1)
    m.loft(part, [np.stack([*canopy(a, t), np.full(n + 1, a)], 1) for a in z], island, closed=False)


def frame(m, part, z, t, thick=(.014, -.030)):
    """A strip of the frame of the canopy: outside, inside and its four edges."""
    z, t = np.asarray(z, float), np.asarray(t, float)
    out, into = (np.array([np.stack([*canopy(a, t, lift), np.full(len(t), a)], 1) for a in z]) for lift in thick)
    middle = np.array([0, 3.6, z.mean()])
    grid = lambda r: np.stack([r[:-1, :-1], r[1:, :-1], r[1:, 1:], r[:-1, 1:]], 2).reshape(-1, 4, 3)
    up = (out[len(z) // 2, len(t) // 2] - middle) * (1, 1, 0)
    if len(t) > 6: m.loft(part, out, 'frame', closed=False); m.loft(part, into, 'frame', closed=False, inside=True)
    else: m.add(part, grid(out), 'frame', towards=up); m.add(part, grid(into), 'frame', towards=-up)
    for i, d in ((0, -1), (-1, 1)): m.add(part, np.stack([out[i, :-1], out[i, 1:], into[i, 1:], into[i, :-1]], 1), 'frame', towards=(0, 0, d))
    for i in (0, -1):
        if len(t) < 7: m.add(part, np.stack([out[:-1, i], out[1:, i], into[1:, i], into[:-1, i]], 1), 'frame', towards=out[0, i] - out[0, -1 - i])


ARCH, HINGE = -6.92, -4.55


def roof(m):
    """The windscreen, and the part of the canopy that opens."""
    glass(m, 'glass', 14, 'glass', np.linspace(-8.5, ARCH, 9))
    glass(m, 'canopy_glass', 14, 'glass', np.linspace(ARCH + .01, HINGE, 11))
    round_ = np.linspace(0, math.pi, 21)
    # the bow in front of the pilot is as thin as it can be
    frame(m, 'body', (ARCH - .024, ARCH - .003), round_, (.012, -.017))
    frame(m, 'canopy', (ARCH + .003, ARCH + .030), round_, (.012, -.017))
    frame(m, 'canopy', (HINGE - .16, HINGE), round_)
    foot = np.array([0, .035, .075])
    for a in (foot, math.pi - foot):
        frame(m, 'body', np.linspace(-8.45, ARCH - .03, 9), a)
        frame(m, 'canopy', np.linspace(ARCH + .03, HINGE - .08, 9), a)
    # three mirrors under the arch
    for x, turn in ((0, 0), (-.27, .5), (.27, -.5)):
        a = math.pi / 2 - x * 1.95
        p = np.array([*(np.array(canopy(ARCH + .03, np.array([a]), -.046)).ravel()), ARCH + .03])
        m.box('canopy', p, (.116, .042, .022), 'frame')
        m.box('canopy', p + (0, 0, .012), (.108, .034, .006), 'mirror')


def brake(m):
    """The air brake on the back: hinged in front."""
    z, t = np.linspace(-3.45, -1.0, 7), np.linspace(math.pi * .27, math.pi * .73, 9)
    out, into = (np.array([np.stack([*spine(a, t, lift), np.full(len(t), a)], 1) for a in z]) for lift in (.016, -.02))
    grid = lambda r: np.stack([r[:-1, :-1], r[1:, :-1], r[1:, 1:], r[:-1, 1:]], 2).reshape(-1, 4, 3)
    m.add('brake', grid(out), 'hull', towards=(0, 1, 0))
    m.add('brake', grid(into), 'door', towards=(0, -1, 0))
    for i, d in ((0, -1), (-1, 1)): m.add('brake', np.stack([out[i, :-1], out[i, 1:], into[i, 1:], into[i, :-1]], 1), 'door', towards=(0, 0, d))
    for i, d in ((0, 1), (-1, -1)): m.add('brake', np.stack([out[:-1, i], out[1:, i], into[1:, i], into[:-1, i]], 1), 'door', towards=(d, 0, 0))
    m.tube('brake', [(0, 3.98, -2.2), (0, 4.02, -1.6)], (.03, .03), 6, 'metal')


def marks(m):
    """The number on the nose and the name on the fins, a hair above the paint. Every corner carries its place on the texture."""
    for side in (-1, 1):
        zz, yy = np.linspace(-9.0, -7.95, 7), np.linspace(2.46, 3.02, 6)
        p = np.array([[(side * (beside(z, y) + .007), y, z) for y in yy] for z in zz])
        # read from outside, the letters run backwards on the left and forwards on the right
        u, v = np.linspace(0, 1, 7) if side < 0 else np.linspace(1, 0, 7), np.linspace(1, 0, 6)
        at = np.array([[(NUMBER[0] + 2 + a * (NUMBER[2] - 4), NUMBER[1] + 2 + b * (NUMBER[3] - 4)) for b in v] for a in u])
        m.place('marks', p, at, (side, 0, 0))
        a, root = math.radians(24), np.array([side * 1.62, 3.0, 0])
        up, out = np.array([side * math.sin(a), math.cos(a), 0]), np.array([side * math.cos(a), -math.sin(a), 0])
        zz, ss = np.linspace(5.9, 7.25, 4), np.array([.30, .49])
        half = lambda z, s: (.13 - .028 * s) * np.interp((z - np.interp(s, (0, .5, 2.6, 2.85), (3.6, 4.55, 6.55, 7.0))) / (np.interp(s, (0, 2.85), (7.9, 8.55)) - np.interp(s, (0, .5, 2.6, 2.85), (3.6, 4.55, 6.55, 7.0))), CHORD, THICK)
        p = np.array([[root + up * s + out * (half(z, s) + .010) + (0, 0, z) for s in ss] for z in zz])
        u = np.linspace(0, 1, 4) if side < 0 else np.linspace(1, 0, 4)
        at = np.array([[(NAME[0] + 1 + a * (NAME[2] - 2), NAME[1] + 1 + b * (NAME[3] - 2)) for b in (1, 0)] for a in u])
        m.place('marks', p, at, out)


CHORD = (1 - np.cos(np.linspace(0, math.pi, 41))) / 2
THICK = 2.6 * np.sqrt(CHORD) * (1 - CHORD) ** 1.05 / 1.02


# ---- normals and places on the texture ------------------------------------------------------------------------------------

def shade(quads, limit=38):
    """Normals of the corners: smooth where the faces meet at a small angle."""
    n = np.cross(quads[:, 2] - quads[:, 0], quads[:, 3] - quads[:, 1])
    u = n / np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-9)
    near = {}
    keys = [[tuple(k) for k in q] for q in np.round(quads * 2000).astype(np.int64)]
    for i, q in enumerate(keys):
        for k in set(q): near.setdefault(k, []).append(i)
    out, limit = np.zeros_like(quads), math.cos(math.radians(limit))
    for i, q in enumerate(keys):
        for j, k in enumerate(q):
            f = near[k]
            out[i, j] = n[f][(u[f] @ u[i]) > limit].sum(0)
    return out / np.maximum(np.linalg.norm(out, axis=2, keepdims=True), 1e-9)


def place(q, island):
    """Pixels of the four corners."""
    if isinstance(island, tuple) and island[0] == 'at': return island[1]
    if isinstance(island, tuple):
        _, side, root, up, out = island
        n = np.cross(q[2] - q[0], q[3] - q[1])
        o = FIN[side, 1 if n @ out > 0 else -1]
        return np.stack([o[0] + 6 + (q[:, 2] - 3.6) * S * .98, o[1] + 6 + (2.95 - (q - root) @ up) * S], 1)
    if island == 'hull':
        n = np.cross(q[2] - q[0], q[3] - q[1])
        n /= np.linalg.norm(n) + 1e-9
        if abs(n[1]) > .52 or abs(n[1]) > abs(n[0]):
            o = TOP if n[1] > 0 else BOTTOM
            return np.stack([o[0] + (q[:, 2] - Z0) * S, o[1] + (q[:, 0] - X0) * S], 1)
        o = RIGHT if n[0] > 0 else LEFT
        return np.stack([o[0] + (q[:, 2] - Z0) * S, o[1] + (YT - q[:, 1]) * S], 1)
    if island in ('pipe', 'inside'):
        x, y, w, h = PIPE if island == 'pipe' else INSIDE
        c = q[:, 0].mean() > 0 and .82 or -.82
        t = np.arctan2(q[:, 1] - 2.60, q[:, 0] - c) / (2 * math.pi) % 1
        if t.max() - t.min() > .5: t = np.where(t < .5, t + 1, t)
        return np.stack([x + t / 1.05 * w, y + (np.clip((q[:, 2] - 8.3) / 1.55, 0, 1)) * (h - 1)], 1)
    if island == 'burner': return np.tile([(SWATCH['white'][0] + 20, SWATCH['white'][1] + 64)], (4, 1)) + (q[:, :2] - q[0, :2]) * 18
    o, d = SWATCH[island], np.abs(np.cross(q[2] - q[0], q[3] - q[1]))
    if island == 'mirror' and np.argmax(d) == 2: return np.array(o) + 2 + np.stack([(q[:, 0] - q[:, 0].min()) / np.ptp(q[:, 0]), (q[:, 1].max() - q[:, 1]) / np.ptp(q[:, 1])], 1) * 36
    keep = [a for a in range(3) if a != int(np.argmax(d))]
    return np.array(o) + 4 + np.clip((q[:, keep] - q[:, keep].min(0)) * 24, 0, 30)


def write(mesh, name):
    v, vt, vn, order, out = {}, {}, {}, ([], [], []), []
    def index(table, i, key, text):
        if key not in table: table[key] = len(table) + 1; order[i].append(text)
        return table[key]
    count = 0
    for part, chunks in mesh.parts.items():
        out.append('o ' + part)
        quads = np.concatenate([c[0] for c in chunks])
        normals = shade(quads)
        i = 0
        for chunk, island in chunks:
            for q in chunk:
                p, corners = place(q, island), []
                for k in range(4):
                    a, b, c = tuple(np.round(q[k], 4)), (round(p[k][0] / W, 5), round(1 - p[k][1] / H, 5)), tuple(np.round(normals[i, k], 3) + 0.)
                    corners.append('%d/%d/%d' % (index(v, 0, a, 'v %g %g %g' % a), index(vt, 1, b, 'vt %g %g' % b), index(vn, 2, c, 'vn %g %g %g' % c)))
                # the game wants four corners; a triangle repeats one of them
                short = [k for j, k in enumerate(corners) if k.split('/')[0] != corners[j - 1].split('/')[0]]
                if len(short) > 2: out.append('f ' + ' '.join(short)); count += 1
                i += 1
    with open(A + 'meshes/' + name, 'w') as f: f.write('\n'.join(sum(order, []) + out) + '\n')
    print(name, count, 'faces', len(v), 'points')


# ---- paint ------------------------------------------------------------------------------------------------------------------

LIGHT, MID, DARK, BELLY, RED = (.60, .655, .70), (.415, .475, .53), (.255, .305, .36), (.665, .70, .73), (.74, .10, .08)
# splinters of the camouflage, corners as (z, x)
SPLINTERS = [
    (MID, [(-11.6, -7.6), (-11.6, 7.6), (-8.4, 7.6), (-7.6, .3), (-9.0, -7.6)]), (DARK, [(-9.6, -7.6), (-6.9, -7.6), (-5.5, .2), (-6.6, 7.6), (-8.0, 7.6), (-7.6, .2)]),
    (MID, [(-5.0, -7.6), (-3.4, -7.6), (-1.2, -.6), (-3.2, 7.6), (-5.6, 7.6), (-3.8, .4)]), (DARK, [(-2.6, 7.6), (.6, 7.6), (1.7, 2.2), (.1, -.2), (-1.9, 1.6)]),
    (DARK, [(-1.4, -7.6), (2.4, -7.6), (1.3, -3.4), (2.5, -1.0), (.7, .3), (-.7, -1.7)]), (MID, [(1.0, 7.6), (4.2, 7.6), (3.4, 4.0), (5.3, 1.7), (3.3, .1), (1.9, 2.6)]),
    (MID, [(2.6, -7.6), (5.4, -7.6), (4.2, -4.4), (6.1, -2.1), (3.5, -.4), (2.3, -2.6)]), (DARK, [(4.7, 7.6), (6.9, 7.6), (6.2, 3.4), (7.7, .8), (5.6, .2), (5.3, 3.0)]),
    (DARK, [(5.7, -7.6), (8.6, -7.6), (6.9, -3.6), (8.3, -.5), (6.4, -.9), (5.1, -4.1)]), (MID, [(7.4, 7.6), (11, 7.6), (11, -7.6), (9.2, -7.6), (8.0, -2.0), (8.9, .4), (7.5, 2.2)])]


def poly(c, points, colour, alpha=1.):
    c.move_to(*points[0])
    for p in points[1:]: c.line_to(*p)
    c.close_path()
    c.set_source_rgba(*colour, alpha)
    c.fill()


def line(c, points, width=.022, colour=(.10, .13, .16), alpha=.62):
    c.move_to(*points[0])
    for p in points[1:]: c.line_to(*p)
    c.set_source_rgba(*colour, alpha)
    c.set_line_width(width)
    c.stroke()


def badge(c, z, x, size, turn=0.):
    """An invented mark: a red kite with a white edge and a bar."""
    c.save()
    c.translate(z, x)
    c.rotate(turn)
    for k, colour in ((1.25, (.93, .93, .91)), (1, RED)): poly(c, [(-.62 * size * k, 0), (0, -.42 * size * k), (.42 * size * k, 0), (0, .42 * size * k)], colour)
    poly(c, [(-.08 * size, -.34 * size), (.06 * size, -.34 * size), (.06 * size, .34 * size), (-.08 * size, .34 * size)], (.93, .93, .91))
    c.restore()


def plan(c, below):
    if below: c.set_source_rgb(*BELLY); c.paint()
    else: splinters(c)
    # nose cone, red ring, leading edges
    poly(c, [(-11.6, -1), (-9.72, -1), (-9.72, 1), (-11.6, 1)], (.20, .225, .25))
    poly(c, [(-9.72, -1), (-9.56, -1), (-9.56, 1), (-9.72, 1)], RED)
    for s in (-1, 1):
        xs = np.array([1.45, 3.3, 7.05, 7.35])
        edge = [(leading(x), s * x) for x in xs]
        poly(c, edge + [(z + .24, x) for z, x in reversed(edge)], (.36, .385, .41), .9)
        poly(c, [(leading(6.78), s * 6.78), (trailing(6.78), s * 6.78), (trailing(7.4), s * 7.4), (leading(7.4), s * 7.4)], RED, .92)
        # panels of the wing: hinge, spars, ribs, hatches
        line(c, [(hinge(x), s * x) for x in (1.75, 7.0)], .035)
        for k in (.22, .5, .78): line(c, [(leading(x) + k * (hinge(x) - leading(x)), s * x) for x in (1.9, 3.3, 7.0)])
        for x in (2.35, 3.3, 4.15, 5.0, 5.9): line(c, [(leading(x) + .24, s * x), (hinge(x), s * x)])
        for x in (4.0,): line(c, [(hinge(x), s * x), (trailing(x), s * x)], .03)
        for z, x, a, b in ((2.0, 2.8, .5, .3), (3.6, 3.7, .62, .34), (4.5, 5.4, .4, .3), (.6, 2.1, .7, .26)): c.rectangle(z, s * x - b / 2, a, b); c.set_source_rgba(.1, .13, .16, .5); c.set_line_width(.02); c.stroke()
        line(c, [(-3.0, s * 1.02), (7.6, s * .95)], .02, alpha=.45)
        badge(c, 4.35 if not below else 2.9, s * (4.6 if not below else 4.15), 1.15)
    for z in (-8.9, -7.95, -6.6, -4.4, -3.3, -2.0, -.7, .8, 2.3, 3.7, 5.1, 6.3, 7.3): line(c, [(z, -1.8 if z > -3.4 else -1.0), (z, 1.8 if z > -3.4 else 1.0)], .02, alpha=.5)
    # heat has coloured the metal in front of the nozzles
    for z, colour, a in ((6.9, (.30, .29, .28), .35), (7.6, (.34, .29, .24), .5), (8.15, (.22, .20, .22), .6)): poly(c, [(z, -1.6), (9.2, -1.6), (9.2, 1.6), (z, 1.6)], colour, a)
    if below:
        for s in (-1, 1): poly(c, [(.55, s * .95), (2.2, s * .95), (2.2, s * 1.9), (.55, s * 1.9)], (.58, .615, .645)); line(c, [(.55, s * .95), (2.2, s * .95), (2.2, s * 1.9), (.55, s * 1.9), (.55, s * .95)], .03)
        poly(c, [(-7.1, -.33), (-5.0, -.33), (-5.0, .33), (-7.1, .33)], (.58, .615, .645))
        line(c, [(-7.1, -.33), (-5.0, -.33), (-5.0, .33), (-7.1, .33), (-7.1, -.33)], .03)


def splinters(c):
    c.set_source_rgb(*LIGHT)
    c.paint()
    for colour, p in SPLINTERS: poly(c, p, colour)


def flank(c):
    """What the side view adds to the camouflage: z to the right, y down from YT."""
    poly(c, [(-11.6, 0), (-9.72, 0), (-9.72, 4), (-11.6, 4)], (.20, .225, .25))
    poly(c, [(-9.72, 0), (-9.56, 0), (-9.56, 4), (-9.72, 4)], RED)
    for z in (-8.9, -7.95, -6.6, -5.2, -4.4, -2.0, -.7, .8, 2.3, 3.7, 5.1, 6.3, 7.3): line(c, [(z, 0), (z, 3.2)], .02, alpha=.5)
    line(c, [(-9.5, 1.95), (7.6, 1.95)], .02, alpha=.4)
    poly(c, [(-3.9, .8), (-3.45, .8), (-2.6, 3.2), (-3.2, 3.2)], RED, .85)
    for z, colour, a in ((6.9, (.30, .29, .28), .35), (7.6, (.34, .29, .24), .5), (8.15, (.22, .20, .22), .6)): poly(c, [(z, 0), (11, 0), (11, 4), (z, 4)], colour, a)


def tail(c, side, outside):
    """A fin: z from its foot to the right, height down from the tip."""
    c.set_source_rgb(*MID)
    c.paint()
    poly(c, [(0, 0), (2.6, 0), (1.5, 1.4), (2.9, 3), (0, 3)], DARK)
    poly(c, [(3.4, 0), (5, 0), (5, 3), (4.0, 3), (3.0, 1.6)], LIGHT)
    poly(c, [(0, 0), (5.2, 0), (5.2, .62), (0, .62)], RED)
    poly(c, [(0, .62), (5.2, .62), (5.2, .72), (0, .72)], (.93, .93, .91))
    line(c, [(3.55, .75), (3.25, 2.9)], .035)
    for y in (1.2, 1.9, 2.5): line(c, [(.6, y), (4.8, y)], alpha=.45)
    if outside: badge(c, 2.55, 1.75, 1.05)


LETTERS = {'5': [[(1, 0), (0, 0), (0, .7), (.75, .7), (1, .95), (1, 1.35), (.75, 1.6), (.25, 1.6), (0, 1.4)]], '2': [[(0, .25), (.25, 0), (.75, 0), (1, .25), (1, .55), (0, 1.6), (1, 1.6)]],
           'Б': [[(.95, 0), (0, 0), (0, 1.6), (.7, 1.6), (1, 1.35), (1, .95), (.7, .7), (0, .7)]], 'К': [[(0, 0), (0, 1.6)], [(1, 0), (0, .88)], [(.32, .62), (1, 1.6)]], '-': [[(.1, .8), (.9, .8)]],
           '0': [[(0, .28), (.25, 0), (.75, 0), (1, .28), (1, 1.32), (.75, 1.6), (.25, 1.6), (0, 1.32), (0, .2)]], '7': [[(0, 0), (1, 0), (.38, 1.6)]], '1': [[(.12, .36), (.55, 0), (.55, 1.6)]],
           '3': [[(0, .2), (.25, 0), (.75, 0), (1, .25), (1, .55), (.78, .77), (.42, .77)], [(.78, .77), (1, 1.0), (1, 1.35), (.75, 1.6), (.25, 1.6), (0, 1.4)]]}


def write_on(text, w, h, strokes, gap=.62):
    """Slanted block letters on a clear ground. @param strokes: widths and colours, from the edge to the middle"""
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, w, h)
    c = cairo.Context(s)
    edge = strokes[0][0]
    k = min(h / (1.6 + edge), w / (len(text) * (1 + gap) - gap + .22 + edge))
    c.translate((w - k * (len(text) * (1 + gap) - gap - .22)) / 2, (h - 1.6 * k) / 2)
    c.transform(cairo.Matrix(k, 0, -.14 * k, k, 0, 0))
    c.set_line_join(cairo.LINE_JOIN_MITER)
    c.set_line_cap(cairo.LINE_CAP_SQUARE)
    for width, colour in strokes:
        c.set_source_rgb(*colour)
        c.set_line_width(width)
        for i, letter in enumerate(text):
            for p in LETTERS[letter]:
                c.move_to(p[0][0] + i * (1 + gap), p[0][1])
                for q in p[1:]: c.line_to(q[0] + i * (1 + gap), q[1])
                c.stroke()
    a = np.frombuffer(s.get_data(), np.uint8).reshape(h, w, 4).astype(float)
    # clear pixels take the colour of the edge, so that nothing dark is mixed in
    full = a[..., 3:] / 255
    return np.concatenate([a[..., 2::-1] + (1 - full) * np.array(strokes[0][1]) * 255, a[..., 3:]], -1).round().astype(np.uint8)


def pixels(s):
    return np.frombuffer(s.get_data(), np.uint8).reshape(H, W, 4)[..., 2::-1].astype(np.float32) / 255


def paint(points):
    """@param points: the point of the surface behind every pixel"""
    s = cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H)
    c = cairo.Context(s)
    c.scale(S, S)
    c.translate(-Z0, -X0)
    splinters(c)
    camouflage = pixels(s)
    z, x = ((points[..., 2] - Z0) * S).astype(int).clip(0, W - 1), ((points[..., 0] - X0) * S).astype(int).clip(0, H - 1)
    k = np.clip((2.95 - points[..., 1]) / .75, 0, 1)[..., None]
    sides = camouflage[x, z] * (1 - k) + np.array(BELLY, np.float32) * k
    s = cairo.ImageSurface.create_for_data(bytearray(np.concatenate([(sides[..., ::-1] * 255).astype(np.uint8), np.full((H, W, 1), 255, np.uint8)], -1).tobytes()), cairo.FORMAT_ARGB32, W, H)
    def island(o, w, h, draw, *arguments):
        c = cairo.Context(s)
        c.rectangle(o[0] - 6, o[1] - 6, w, h)
        c.clip()
        c.translate(*o)
        c.scale(S, S)
        draw(c, *arguments)
    def shift(draw, z, y):
        def f(c, *arguments):
            c.translate(-z, -y)
            draw(c, *arguments)
        return f
    island(TOP, 964, 682, shift(plan, Z0, X0), False)
    island(BOTTOM, 964, 682, shift(plan, Z0, X0), True)
    for o in (LEFT, RIGHT): island(o, 964, 152, flank)
    for (side, face), o in FIN.items(): island((o[0] + 6, o[1] + 6), 224, 142, tail, side, face > 0)
    c = cairo.Context(s)
    x, y, w, h = PIPE
    for k in range(20): c.rectangle(x + k * w / 20, y, w / 20 + 1, h); g = .27 + .05 * (k % 2); c.set_source_rgb(g * 1.06, g, g * .95); c.fill()
    for k in range(21): c.rectangle(x + k * w / 20 - .7, y, 1.4, h); c.set_source_rgb(.09, .085, .08); c.fill()
    c.rectangle(x, y, w, 10); c.set_source_rgb(.36, .35, .34); c.fill()
    x, y, w, h = INSIDE
    c.rectangle(x - 6, y - 4, w + 12, h + 8); c.set_source_rgb(.13, .115, .11); c.fill()
    for k in range(21): c.rectangle(x + k * w / 20 - .7, y, 1.4, h); c.set_source_rgb(.05, .045, .04); c.fill()
    colours = dict(dark=(.045, .05, .055), metal=(.40, .42, .44), tyre=(.065, .065, .07), leg=(.80, .81, .80), seat=(.10, .105, .11), suit=(.36, .41, .30), helmet=(.97, .97, .95), visor=(.05, .06, .09), tub=(.12, .13, .14), frame=(.21, .24, .27), glass=(.16, .22, .27),
                   red=(1, .12, .10), green=(.10, 1, .35), white=(.95, .95, .93), door=(.62, .655, .69), lip=(.30, .33, .36), mirror=(.62, .74, .84))
    for name, (x, y) in SWATCH.items(): c.rectangle(x, y, 40, 40); c.set_source_rgb(*colours[name]); c.fill()
    c.rectangle(SWATCH['white'][0], SWATCH['white'][1] + 44, 40, 40); c.set_source_rgb(.10, .08, .07); c.fill()
    return pixels(s)


def surface(mesh):
    """For every pixel of the texture the point and the normal of the surface that uses it."""
    points, normals, used = np.zeros((H, W, 3), np.float32), np.zeros((H, W, 3), np.float32), np.zeros((H, W), bool)
    for part, chunks in mesh.parts.items():
        if part.startswith(LOOSE): continue
        quads = np.concatenate([c[0] for c in chunks])
        n, i = shade(quads), 0
        for chunk, island in chunks:
            for q in chunk:
                p = place(q, island)
                for t in ((0, 1, 2), (0, 2, 3)):
                    a, b, c = p[list(t)]
                    d = (b[0] - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (b[1] - a[1])
                    if abs(d) < 1e-6: continue
                    x0, y0 = np.floor(np.minimum(np.minimum(a, b), c)).astype(int) - 1
                    x1, y1 = np.ceil(np.maximum(np.maximum(a, b), c)).astype(int) + 1
                    yy, xx = np.mgrid[max(0, y0):min(H, y1 + 1), max(0, x0):min(W, x1 + 1)]
                    u = ((xx + .5 - a[0]) * (c[1] - a[1]) - (c[0] - a[0]) * (yy + .5 - a[1])) / d
                    v = ((b[0] - a[0]) * (yy + .5 - a[1]) - (xx + .5 - a[0]) * (b[1] - a[1])) / d
                    ok = (u > -.03) & (v > -.03) & (u + v < 1.03)
                    k = np.stack([1 - u - v, u, v], -1)[ok]
                    points[yy[ok], xx[ok]] = k @ q[list(t)]
                    normals[yy[ok], xx[ok]] = k @ n[i][list(t)]
                    used[yy[ok], xx[ok]] = True
                i += 1
    # pixels beside an island take over their neighbour, because the game mixes them in at the edges
    near = distance_transform_edt(~used, return_distances=False, return_indices=True)
    return points[tuple(near)], normals, used, near


def shadow(mesh, points, normals, used, near, rays=48, reach=1.6):
    """How open the surface is, 0..1: crevices are darker."""
    from embreex import rtcore_scene as rs
    from embreex.mesh_construction import TriangleMesh
    solid = np.concatenate([c[0] for part, chunks in mesh.parts.items() if not part.startswith(LOOSE) for c in chunks])
    scene = rs.EmbreeScene()
    TriangleMesh(scene, np.concatenate([solid[:, [0, 1, 2]], solid[:, [0, 2, 3]]]).astype(np.float32))
    yy, xx = np.nonzero(used)
    keep = (yy % 2 == 0) & (xx % 2 == 0)
    yy, xx = yy[keep], xx[keep]
    n = normals[yy, xx]
    n /= np.maximum(np.linalg.norm(n, axis=1, keepdims=True), 1e-6)
    u = np.cross(np.where(np.abs(n[:, :1]) < .9, [[1., 0, 0]], [[0, 1., 0]]), n)
    u /= np.linalg.norm(u, axis=1, keepdims=True)
    v = np.cross(n, u)
    rng, open_ = np.random.default_rng(1), np.zeros(len(yy), np.float32)
    for i in range(rays):
        r, a = np.sqrt((i + rng.random(len(yy))) / rays), 2 * math.pi * ((i * .618 + rng.random(len(yy))) % 1)
        d = (r * np.cos(a))[:, None] * u + (r * np.sin(a))[:, None] * v + np.sqrt(1 - r * r)[:, None] * n
        hit = scene.run((points[yy, xx] + n * .012).astype(np.float32), d.astype(np.float32), query='DISTANCE')
        open_ += np.clip(hit / reach, 0, 1) ** .6 / rays
    small, weight = np.zeros((H // 2, W // 2), np.float32), np.zeros((H // 2, W // 2), np.float32)
    small[yy // 2, xx // 2], weight[yy // 2, xx // 2] = open_, 1
    small, weight = cv2.GaussianBlur(small, (0, 0), 1.3), cv2.GaussianBlur(weight, (0, 0), 1.3)
    return cv2.resize(np.where(weight > .02, small / np.maximum(weight, .02), 1), (W, H), interpolation=cv2.INTER_LINEAR)[tuple(near)]


def reflection(im, x, y, size):
    """What the mirrors show: sky, haze over the horizon and the dark back of the aircraft at the lower edge."""
    v = np.linspace(0, 1, size)
    c = np.stack([np.interp(v, (0, .55, .66, .72, .84, .88, 1), k) for k in ((.44, .70, .80, .52, .50, .30, .24), (.60, .80, .85, .56, .53, .33, .27), (.84, .92, .91, .52, .47, .35, .30))], 1)
    im[y:y + size, x:x + size, :3] = (c * 255).astype(np.uint8)[:, None]


def dressed(near, seen, number='52', second=None):
    """The whole picture with weather, shadows, number and name. @param second: another number beside the first, for the aircraft of a friend"""
    im, rng = paint(seen[0]), np.random.default_rng(5)
    # weather: soft stains, streaks along the airflow, fine grain
    noise = lambda w, h: cv2.resize(rng.normal(0, 1, (h, w)).astype(np.float32), (W, H), interpolation=cv2.INTER_CUBIC)
    im *= (1 + .035 * noise(64, 32) + .030 * noise(48, 512) + .018 * rng.normal(0, 1, (H, W)).astype(np.float32))[..., None]
    im *= (.42 + .58 * shadow(near, *seen))[..., None]
    im = np.clip(im * 255, 0, 255).astype(np.uint8)
    alpha = np.full((H, W, 1), 255, np.uint8)
    reflection(im, *SWATCH['mirror'], 40)
    x, y = SWATCH['glass']
    alpha[y:y + 42, x:x + 42] = 96
    im = np.concatenate([im, alpha], -1)
    x, y, w, h = NUMBER
    for k, text in enumerate((number, second)):
        if not text: continue
        im[y - 4:y + h + 4, x + k * SECOND - 4:x + k * SECOND + w + 4] = (238, 238, 232, 0)
        im[y:y + h, x + k * SECOND:x + k * SECOND + w] = write_on(text, w, h, ((.50, (.93, .93, .91)), (.30, RED)))
    x, y, w, h = NAME
    im[y - 4:y + h + 4, x - 4:x + w + 4] = (238, 238, 232, 0)
    im[y:y + h, x:x + w] = write_on('БК-52', w, h, ((.26, (.93, .93, .91)),))
    return im


def main():
    near, far = build(1), build(.45)
    write(near, 'fighter.obj')
    write(far, 'fighter_far.obj')
    im = dressed(near, surface(near))
    Image.fromarray(im).save(A + 'textures/entity/fighter.png')
    # its shadow on the ground, 20 blocks wide and 26 long
    m = np.zeros((512, 512), np.uint8)
    for chunk in (c[0] for part, chunks in near.parts.items() if not part.startswith(('gear', 'marks')) for c in chunks):
        for q in chunk: cv2.fillConvexPoly(m, np.round(np.stack([(q[:, 0] + 10) / 20 * 512, (q[:, 2] + 13) / 26 * 512], 1) * 16).astype(np.int32), 255, cv2.LINE_AA, 4)
    m = cv2.resize(cv2.GaussianBlur(m, (0, 0), 6), (256, 256), interpolation=cv2.INTER_AREA)
    Image.fromarray(np.dstack([m * 0, m * 0, m * 0, m])).save(A + 'textures/effect/shadow_fighter.png')
    # what shines by itself: the inside of the nozzles and the lights
    glow = np.zeros((H, W, 3), np.float32)
    x, y, w, h = INSIDE
    k = np.linspace(1, 0, h)[:, None, None] ** 1.5
    glow[y:y + h, x - 6:x + w + 6] = k * (1, .52, .20) + k ** 4 * (.0, .35, .65)
    x, y = SWATCH['white'][0], SWATCH['white'][1] + 44
    glow[y:y + 41, x:x + 41] = (1, .80, .55)
    for name, colour in (('red', (1, .14, .10)), ('green', (.12, 1, .35)), ('white', (1, 1, .95))): x, y = SWATCH[name]; glow[y:y + 41, x:x + 41] = colour
    Image.fromarray(np.concatenate([(glow.clip(0, 1) * 255).astype(np.uint8), np.full((H, W, 1), 255, np.uint8)], -1)).save(A + 'textures/entity/fighter_e.png')


if __name__ == '__main__': main()
