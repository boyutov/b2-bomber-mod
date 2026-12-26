"""The interceptor of the missions, an invented aircraft: the mesh with its moving parts, a simple version for the distance, the texture and its light-emitting pixels.

Axes as in the game: +x right wing, +y up, -z nose, the wheels stand on y = 0. Needs numpy, scipy, Pillow, opencv, cairocffi and embreex.
"""
import math, os
import cairocffi as cairo, cv2, numpy as np
from PIL import Image
from scipy.interpolate import PchipInterpolator
from scipy.ndimage import distance_transform_edt

A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/b2/')
W, H, S = 2048, 1024, 44          # texture size, pixels per block
Z0, X0, YT = -11.6, -7.6, 4.75     # corner of the plan views, top of the side views
TOP, BOTTOM, LEFT, RIGHT = (8, 8), (980, 8), (8, 690), (980, 690)
FIN = {(-1, 1): (8, 850), (-1, -1): (234, 850), (1, 1): (460, 850), (1, -1): (686, 850)}   # (side, outer or inner face)
PIPE, INSIDE = (920, 850, 200, 74), (920, 932, 200, 84)
SWATCH = {n: (1150 + i % 8 * 44, 850 + i // 8 * 44) for i, n in enumerate(('dark', 'metal', 'tyre', 'leg', 'seat', 'suit', 'helmet', 'visor', 'tub', 'frame', 'glass', 'red', 'green', 'white', 'door', 'lip'))}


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

    # fuselage, with a soft edge along the nose
    z = np.array([-11, -10.75, -10.3, -9.6, -8.8, -7.9, -7, -6, -5, -4, -3, -1.6, 0, 1.8, 3.6, 5.2, 6.8, 8.2, 9.2]) if fine else np.array([-11, -10.3, -9, -7, -5, -2, 2, 5.2, 9.2])
    half = curve(z, (-11, .015), (-10.3, .26), (-9, .56), (-7.5, .80), (-6, .93), (-4, 1.02), (0, 1.05), (3.6, .95), (5.6, .72), (7.4, .40), (9.2, .15))
    top = curve(z, (-11, 2.60), (-10.3, 2.80), (-9, 3.10), (-7.5, 3.36), (-6, 3.50), (-4, 3.60), (0, 3.66), (4, 3.50), (7, 3.18), (9.2, 2.86))
    bottom = curve(z, (-11, 2.57), (-10.3, 2.38), (-9, 2.14), (-7.5, 1.99), (-6, 1.91), (-4, 1.88), (0, 1.88), (4, 1.96), (7, 2.14), (9.2, 2.44))
    middle = curve(z, (-11, 2.585), (-9, 2.63), (-6, 2.72), (-3, 2.82), (4, 2.80), (9.2, 2.66))
    sharp = curve(z, (-11, .8), (-7, .78), (-3, .9), (0, 1), (9.2, 1))
    m.loft('body', [np.stack([*oval(n(32), half[i], top[i], bottom[i], middle[i], sharp[i], 1 / sharp[i]), np.full(n(32), z[i])], 1) for i in range(len(z))], 'hull', caps='ab')
    # spine behind the canopy
    z = np.array([-5.1, -4.6, -4, -3, -1.5, .5, 2.5, 4.5, 6.2]) if fine else np.array([-5.1, -4, -1.5, 2, 6.2])
    half = curve(z, (-5.1, .47), (-4, .47), (-1.5, .40), (2.5, .30), (6.2, .10))
    top = curve(z, (-5.1, 4.16), (-4.6, 4.17), (-3, 4.10), (0, 3.94), (3, 3.72), (6.2, 3.32))
    m.loft('body', [np.stack([half[i] * np.cos(t) * (1.2 - .2 * np.sin(t)), 3.15 + (top[i] - 3.15) * np.sin(t) ** .8, np.full(len(t), z[i])], 1) for t in [np.linspace(0, math.pi, n(16) + 1)] for i in range(len(z))], 'hull', closed=False, caps='a')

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
        cockpit(m)
        m.tube('gear_nose', [(0, 2.35, -6.2), (0, .95, -6.35)], (.085, .08), 10, 'leg')
        m.tube('gear_nose', [(0, 1.1, -6.33), (0, .38, -6.4)], (.05, .05), 8, 'metal')
        m.tube('gear_nose', [(0, 1.95, -5.4), (0, 1.05, -6.3)], (.04, .04), 6, 'leg')
        for x in (-.15, .15): wheel(m, 'gear_nose', x, .38, -6.4, .38, .08)
        m.box('gear_nose', (.32, 1.62, -6.3), (.03, .5, 1.3), 'door')
        m.box('gear_nose', (0, 1.28, -6.47), (.13, .13, .07), 'white')
    else:
        glass(m, 'body', 6, 'glass')
    return m


def wheel(m, part, x, y, z, r, w):
    m.tube(part, [(x + w * a, y, z) for a in (-1, -.72, .72, 1)], (r * .86, r, r, r * .86), 16, 'tyre')
    m.tube(part, [(x + w * a, y, z) for a in (-1.06, 1.06)], (r * .52, r * .52), 10, 'metal')


def glass(m, part, n, island, lift=0., span=None, inside=False):
    z = np.linspace(-8.45, -4.55, 14 if n > 8 else 5) if span is None else np.array(span)
    half = curve(z, (-8.45, .10), (-7.9, .38), (-7, .52), (-6, .55), (-5, .51), (-4.55, .47)) + lift
    top = curve(z, (-8.45, 3.24), (-7.7, 3.72), (-6.8, 4.18), (-6, 4.32), (-5.2, 4.28), (-4.55, 4.17)) + lift
    sill = curve(z, (-8.45, 3.18), (-7, 3.30), (-5, 3.42), (-4.55, 3.44)) - .03
    t = np.linspace(0, math.pi, n + 1)
    m.loft(part, [np.stack([half[i] * np.sign(np.cos(t)) * np.abs(np.cos(t)) ** .8, sill[i] + (top[i] - sill[i]) * np.sin(t) ** .85, np.full(n + 1, z[i])], 1) for i in range(len(z))], island, closed=False, inside=inside)


def cockpit(m):
    glass(m, 'glass', 14, 'glass')
    for span in ((-7.22, -7.13), (-4.72, -4.55), (-8.42, -8.3)):
        for inside in (False, True): glass(m, 'body', 14, 'frame', .014, span, inside)
    # a dark tub with a seat and its pilot
    floor = [[(-x, y, z), (x, y, z)] for z, x, y in ((-8.2, .10, 3.36), (-7.8, .28, 3.44), (-7, .42, 3.46), (-6, .46, 3.47), (-4.6, .40, 3.50))]
    m.add('body', [[a[0], b[0], b[1], a[1]] for a, b in zip(floor, floor[1:])], 'tub')
    m.box('body', (0, 3.56, -7.3), (.44, .24, .36), 'tub')
    m.box('body', (0, 3.68, -7.1), (.36, .18, .10), 'visor')
    m.box('body', (0, 3.82, -5.28), (.5, .86, .2), 'seat')
    m.box('body', (0, 4.06, -5.34), (.34, .24, .2), 'seat')
    m.box('body', (0, 3.72, -5.52), (.44, .5, .26), 'suit')
    for x in (-.27, .27): m.box('body', (x, 3.68, -5.72), (.12, .13, .52), 'suit')
    a, b = np.linspace(0, math.pi, 7), np.arange(10) * math.pi / 5
    m.loft('body', [np.stack([.135 * math.sin(k) * np.cos(b), 4.05 + .15 * math.cos(k) * np.ones(10), -5.56 + .15 * math.sin(k) * np.sin(b)], 1) for k in a], 'helmet')
    m.loft('body', [np.stack([.143 * math.sin(k) * np.cos(b), 4.05 + .155 * math.cos(k) * np.ones(len(b)), -5.565 + .158 * math.sin(k) * np.sin(b)], 1) for k in np.linspace(1.15, 1.9, 4) for b in [np.linspace(-2.5, -.64, 7)]], 'visor', closed=False)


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
                   red=(1, .12, .10), green=(.10, 1, .35), white=(.95, .95, .93), door=(.62, .655, .69), lip=(.30, .33, .36))
    for name, (x, y) in SWATCH.items(): c.rectangle(x, y, 40, 40); c.set_source_rgb(*colours[name]); c.fill()
    c.rectangle(SWATCH['white'][0], SWATCH['white'][1] + 44, 40, 40); c.set_source_rgb(.10, .08, .07); c.fill()
    return pixels(s)


def surface(mesh):
    """For every pixel of the texture the point and the normal of the surface that uses it."""
    points, normals, used = np.zeros((H, W, 3), np.float32), np.zeros((H, W, 3), np.float32), np.zeros((H, W), bool)
    for part, chunks in mesh.parts.items():
        if part.startswith(('gear', 'glass')): continue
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
    solid = np.concatenate([c[0] for part, chunks in mesh.parts.items() if not part.startswith(('gear', 'glass')) for c in chunks])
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


def main():
    near, far = build(1), build(.45)
    write(near, 'fighter.obj')
    write(far, 'fighter_far.obj')
    seen = surface(near)
    im, rng = paint(seen[0]), np.random.default_rng(5)
    # weather: soft stains, streaks along the airflow, fine grain
    noise = lambda w, h: cv2.resize(rng.normal(0, 1, (h, w)).astype(np.float32), (W, H), interpolation=cv2.INTER_CUBIC)
    im *= (1 + .035 * noise(64, 32) + .030 * noise(48, 512) + .018 * rng.normal(0, 1, (H, W)).astype(np.float32))[..., None]
    im *= (.42 + .58 * shadow(near, *seen))[..., None]
    im = np.clip(im * 255, 0, 255).astype(np.uint8)
    alpha = np.full((H, W, 1), 255, np.uint8)
    x, y = SWATCH['glass']
    alpha[y:y + 42, x:x + 42] = 96
    Image.fromarray(np.concatenate([im, alpha], -1)).save(A + 'textures/entity/fighter.png')
    # its shadow on the ground, 20 blocks wide and 26 long
    m = np.zeros((512, 512), np.uint8)
    for chunk in (c[0] for part, chunks in near.parts.items() if not part.startswith('gear') for c in chunks):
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
    Image.fromarray(np.concatenate([(glow.clip(0, 1) * 255).astype(np.uint8), alpha * 0 + 255], -1)).save(A + 'textures/entity/fighter_e.png')


if __name__ == '__main__': main()
