"""The cockpits of the fighters: tub, instrument panel, seat, stick, throttle, head-up display and a pilot for the aircraft of the enemy.

Axes and tools as in make_fighter.py. Every point of the mesh carries how open its place is, so that corners and the floor are darker without a texture of their own.
"""
import math, os
import cairocffi as cairo, numpy as np
from PIL import Image
import make_fighter as f, make_su57 as su

A = f.A
W, H = 1024, 1024
PANEL, PX = (8, 8), 1000                       # the instrument panel on the texture, pixels per metre
LEFT, RIGHT, CX = (8, 744), (8, 860), 390      # the side consoles, lying on their side
BALL = (926, 744, 90, 270)                     # sky and ground for the artificial horizon
SWATCH = {n: (704 + i % 5 * 44, 744 + i // 5 * 44) for i, n in enumerate(('wall', 'floor', 'black', 'cowl', 'metal', 'cushion', 'strap', 'red', 'knob', 'grey', 'suit', 'helmet', 'visor', 'glove', 'mask', 'hud', 'rim', 'yellow', 'boot', 'dial'))}
FLOOR, TOP, ZTOP, ZLOW, LOW = 2.72, 3.76, -7.17, -6.985, 3.06      # heights and places of floor and panel


class Fighter:
    """Where the cockpit is built in: the rim of the opening, the hull around it, and the place of the finished parts."""
    look = dict(wall=(.23, .36, .36), panel=(.205, .335, .335), grey=(.27, .30, .31))
    radar, short, medium = 'НАВ', 'Р-73', ''
    outline = [(0, -11), (.6, -8.6), (.95, -6), (1.05, -4.6), (1.5, -4), (3.3, .5), (7.2, 5), (7.35, 6.3), (3.1, 6.9), (3.0, 8.6), (1.6, 9.1), (.5, 9.6), (0, 10)]
    rockets, bombs = ((7.4, 3.4), (4.95, 2.8), (3.35, 1.6)), ((0, -2.6), (0, 2), (1.5, -1.6), (-1.5, -1.6))

    def edge(self, z):
        """Distance from the middle and height."""
        x, y = f.skin(z, np.array([(f.OPEN[2] + .5) * 2 * math.pi / 32]))
        return float(x[0]), float(y[0])

    def on_top(self, z, x): return f.on_top(z, x)
    def hood(self, z, top): return top
    def moved(self, p): return p


class Sukhoi(Fighter):
    """Built like the other one, then moved forward and down, closer together, and narrower in front."""
    look = dict(wall=(.205, .220, .230), panel=(.150, .158, .168), grey=(.265, .275, .290))
    radar, short, medium = 'РЛС', 'Р-74', 'Р-77'
    outline = [(0, -11.5), (.41, -10.5), (.69, -9), (.97, -5.5), (2.5, -3.7), (3.14, -1.4), (7.05, 3.1), (7.05, 4.1), (6.37, 4.55), (3.8, 5.0), (3.1, 4.3), (5.05, 6.5), (4.8, 7.4), (2.5, 7.8), (2.1, 6.3), (1.85, 7.2), (1.05, 7.2), (.7, 6.3), (0, 8.6)]
    rockets, bombs = ((.24, 3.0), (.62, 3.0), (2.72, -.6)), ((.26, -2.6), (-.26, -2.6), (.26, -.5), (-.26, -.5))
    OLD, NEW, DOWN = (-8.3, -7.45, -7.17, -6.985, -6.2, -4.8), (-8.72, -8.42, -8.17, -7.985, -7.46, -6.06), .78

    def z(self, z): return np.interp(z, self.OLD, self.NEW)
    def narrow(self, z): return np.interp(z, (-6.95, -6.3), (.85, 1))

    def edge(self, z):
        x = float(su.canopy_half(self.z(z))) - .02
        return x / float(self.narrow(z)), float(su.upper(self.z(z), x)) + self.DOWN

    def on_top(self, z, x): return su.on_top(self.z(z), x * self.narrow(z)) + self.DOWN
    def hood(self, z, top): return np.maximum(top, self.on_top(z, np.zeros(np.shape(z))) + .014)
    def moved(self, p): return np.stack([p[..., 0] * self.narrow(p[..., 2]), p[..., 1] - self.DOWN, self.z(p[..., 2]) + np.where(p[..., 2] > -4.8, p[..., 2] + 4.8, 0)], -1)


body = Fighter()


def edge(z): return body.edge(z)


def cowl(z, x):
    """Height of the hood over the instruments."""
    half = np.interp(z, (-8.3, -8.0, -7.7, -7.4, -7.17, -6.99), (.20, .33, .41, .455, .468, .468))
    top = np.interp(z, (-8.3, -8.0, -7.7, -7.4, -7.17, -6.99), (3.31, 3.47, 3.62, 3.735, 3.775, 3.768))
    top = body.hood(z, top)
    foot = body.on_top(z, half) - .06
    return foot + (top - foot) * np.sqrt(np.sqrt(np.clip(1 - np.clip(np.abs(x) / half, 0, 1) ** 4, 0, 1))), half


class Mesh(f.Mesh):
    def grid(self, part, points, at, towards):
        self.place(part, points, at, towards)

    def pad(self, part, centre, size, island, axis=2, soft=.03, n=12, power=.32):
        """A box with soft edges."""
        c, h = np.array(centre, float), np.array(size, float) / 2
        t = (np.arange(n) + .5) * 2 * math.pi / n
        a, b = [k for k in range(3) if k != axis]
        rings = []
        d = min(soft / h[axis], .5)
        for s, inset in ((-1, soft), (-1 + d, 0), (1 - d, 0), (1, soft)):
            p = np.zeros((n, 3))
            p[:, a] = (h[a] - inset) * np.sign(np.cos(t)) * np.abs(np.cos(t)) ** power
            p[:, b] = (h[b] - inset) * np.sign(np.sin(t)) * np.abs(np.sin(t)) ** power
            p[:, axis] = s * h[axis]
            rings.append(c + p)
        self.loft(part, rings, island, caps='ab')


def quad_grid(a, b, c, d, n, k):
    """Points between four corners: a to b along n, a to d along k."""
    a, b, c, d = (np.array(p, float) for p in (a, b, c, d))
    u, v = np.linspace(0, 1, n + 1)[:, None, None], np.linspace(0, 1, k + 1)[None, :, None]
    return (a * (1 - u) + b * u) * (1 - v) + (d * (1 - u) + c * u) * v


def cells(p):
    return np.stack([p[:-1, :-1], p[1:, :-1], p[1:, 1:], p[:-1, 1:]], 2).reshape(-1, 4, 3)


def panel_point(x, v):
    """A place on the instrument panel: v metres below its upper line."""
    k = (LOW - TOP), (ZLOW - ZTOP)
    l = math.hypot(*k)
    return np.stack([np.asarray(x, float), TOP + np.asarray(v) * k[0] / l, ZTOP + np.asarray(v) * k[1] / l], -1)


DEEP = math.hypot(LOW - TOP, ZLOW - ZTOP)


def build():
    m = Mesh()
    z = np.linspace(f.OPEN[0], f.OPEN[1], 13)
    rim = np.array([edge(a) for a in z])
    levels = np.array([0, .12, .3, .5, .75, 1])
    for side in (-1, 1):
        # the walls hang from the rim
        p = np.array([[(side * (rim[i, 0] - .004), rim[i, 1] + .004 + (FLOOR - rim[i, 1]) * k, z[i]) for k in levels] for i in range(len(z))])
        m.add('tub', cells(p), 'wall', towards=(-side, 0, 0))
        # a rounded sill
        p = np.array([[(side * (rim[i, 0] + dx), rim[i, 1] + dy, z[i]) for dx, dy in ((.05, .022), (.012, .026), (-.022, .010), (-.030, -.02), (-.012, -.045))] for i in range(len(z))])
        m.add('tub', cells(p), 'black', towards=(-side, 1.2, 0))
        # console: the top carries the picture
        o = LEFT if side < 0 else RIGHT
        za, zb, xa = -7.0, -5.22, .275
        zz = np.linspace(za, zb, 13)
        wall = np.array([edge(a)[0] for a in zz])
        top = np.array([[(side * (xa + (w - xa) * k), 3.13 + .05 * k, a) for k in (0, .5, 1)] for a, w in zip(zz, wall)])
        at = np.array([[(o[0] + (a - za) * CX, o[1] + 2 + k * 98) for k in (0, .5, 1)] for a in zz])
        m.place('tub', top, at, (0, 1, 0))
        m.add('tub', cells(np.array([[(side * xa, y, a) for y in (3.13, 3.05, 2.9, FLOOR)] for a in zz])), 'grey', towards=(-side, 0, 0))
        m.add('tub', cells(quad_grid((side * xa, FLOOR, zb), (side * .53, FLOOR, zb), (side * .53, 3.18, zb), (side * xa, 3.13, zb), 3, 4)), 'grey', towards=(0, 0, 1))
        m.pad('tub', (side * .14, 2.93, -6.86), (.13, .17, .035), 'metal')
        for k, a in enumerate((-6.62, -6.5, -6.38)): m.tube('tub', [(side * .33, 3.135, a), (side * .33, 3.165, a)], (.016, .013), 8, 'knob')
        for k, a in enumerate((-5.75, -5.62)): m.tube('tub', [(side * .345, 3.135, a), (side * .345, 3.17, a)], (.024, .02), 10, 'knob')
    m.add('tub', cells(quad_grid((-.55, FLOOR, -7.45), (.55, FLOOR, -7.45), (.55, FLOOR, -4.8), (-.55, FLOOR, -4.8), 8, 14)), 'floor', towards=(0, 1, 0))
    # behind the seat: a bulkhead and a shelf under the glass
    m.add('tub', cells(quad_grid((-.56, FLOOR, -4.81), (.56, FLOOR, -4.81), (.56, 3.50, -4.81), (-.56, 3.50, -4.81), 6, 6)), 'grey', towards=(0, 0, -1))
    m.pad('tub', (0, 3.50, -4.93), (.84, .10, .26), 'black')
    m.add('tub', cells(quad_grid((-.47, FLOOR, -7.44), (.47, FLOOR, -7.44), (.47, 3.3, -7.44), (-.47, 3.3, -7.44), 4, 4)), 'black', towards=(0, 0, 1))

    # ---- instrument panel under its hood
    xs = np.linspace(-.462, .462, 23)
    rows = np.linspace(0, 1, 13)
    points, at = [], []
    for x in xs:
        upper = (TOP - (cowl(-7.15, x)[0] - .022)) * DEEP / (TOP - LOW)
        v = upper + (DEEP - upper) * rows
        points.append(panel_point(np.full(len(v), x), v))
        at.append(np.stack([PANEL[0] + (x + .47) * PX, PANEL[1] + v * PX], -1) if False else np.stack([np.full(len(v), PANEL[0] + (x + .47) * PX), PANEL[1] + v * PX], -1))
    m.place('panel', np.array(points), np.array(at), (0, .3, 1))
    zz = np.array([-8.3, -8.0, -7.7, -7.4, -7.17, -6.99])
    t = np.linspace(-1, 1, 25)
    t = np.sign(t) * np.abs(t) ** .8
    hood = np.array([[(x, float(cowl(a, x)[0]), a) for x in t * cowl(a, 0)[1] * .9995] for a in zz])
    m.add('tub', cells(hood), 'cowl', towards=(0, 1, 0))
    into = np.array([[(x * .955, y - .022, a) for x, y, _ in hood[-1]] for a in (-6.99, -7.16)])
    m.add('tub', cells(np.array([hood[-1], into[0]])), 'cowl', towards=(0, 0, 1))
    m.add('tub', cells(into), 'cowl', towards=(0, -1, 0))
    # knees of the panel
    m.add('tub', cells(quad_grid((-.275, LOW, ZLOW), (.275, LOW, ZLOW), (.275, LOW - .02, -7.3), (-.275, LOW - .02, -7.3), 4, 2)), 'black', towards=(0, -1, 0))
    # handle of the landing gear: a small wheel on a lever
    p = panel_point(-.40, .56)
    m.tube('tub', [p, p + (0, .015, .075)], (.007, .007), 6, 'metal')
    m.tube('tub', [p + (-.018, .015, .078), p + (.018, .015, .078)], (.021, .021), 12, 'knob')
    for x in (-.43, -.37): p = panel_point(x, .475); m.tube('tub', [p, p + (0, .004, .014)], (.011, .009), 8, 'dial')
    # round knobs below the screens
    for x, v in ((-.31, .457), (-.16, .457), (.16, .457), (.31, .457)): p = panel_point(x, v); m.tube('tub', [p, p + (0, .006, .022)], (.013, .011), 10, 'knob')

    # ---- head-up display: a box on the hood, two posts and the glass
    m.pad('tub', (0, 3.80, -7.10), (.21, .085, .20), 'black', axis=0)
    m.tube('tub', [(0, 3.845, -7.10), (0, 3.852, -7.10)], (.062, .058), 16, 'visor')
    for x in (-.118, .118): m.box('tub', (x, 3.925, -7.035), (.008, .20, .045), 'black')
    glass = quad_grid((-.114, 3.845, -7.10), (.114, 3.845, -7.10), (.114, 4.035, -6.985), (-.114, 4.035, -6.985), 1, 1)
    # one side is enough: it is drawn for both, and two in the same place would flicker
    m.add('hud', cells(glass), 'hud', towards=(0, 0, 1))
    m.box('tub', (0, 4.038, -6.983), (.236, .006, .008), 'black')

    # ---- seat
    m.pad('tub', (0, 2.88, -5.56), (.44, .22, .60), 'grey')
    m.pad('tub', (0, 2.995, -5.56), (.40, .07, .54), 'cushion')
    m.pad('tub', (0, 3.45, -5.19), (.40, .92, .10), 'cushion', axis=1)
    m.pad('tub', (0, 3.45, -5.10), (.46, 1.02, .10), 'grey', axis=1)
    m.pad('tub', (0, 4.13, -5.13), (.33, .30, .11), 'black')
    m.pad('tub', (0, 4.13, -5.19), (.25, .20, .05), 'cushion')
    for side in (-1, 1):
        m.box('tub', (side * .175, 3.70, -5.035), (.035, 1.06, .05), 'metal')
        m.pad('tub', (side * .235, 3.10, -5.56), (.035, .16, .50), 'grey')
        # straps, and the red handle between the knees
        m.box('tub', (side * .10, 3.50, -5.136), (.045, .74, .012), 'strap')
        m.tube('tub', [(side * .035, 3.02, -5.80), (side * .030, 3.11, -5.83)], (.010, .010), 6, 'red')
    m.tube('tub', [(-.036, 3.11, -5.83), (.036, 3.11, -5.83)], (.011, .011), 6, 'yellow')

    # ---- what moves with the hands
    m.tube('stick', [(0, FLOOR, -6.06), (0, 2.80, -6.06)], (.075, .045), 12, 'black')
    m.tube('stick', [(0, 2.78, -6.06), (0, 3.20, -6.10)], (.016, .014), 8, 'metal')
    m.pad('stick', (0, 3.27, -6.10), (.045, .17, .055), 'black', axis=1, soft=.012, n=10)
    m.pad('stick', (0, 3.365, -6.105), (.062, .05, .065), 'black', axis=1, soft=.012, n=10)
    m.tube('stick', [(-.012, 3.385, -6.10), (-.012, 3.40, -6.10)], (.010, .008), 6, 'red')
    m.tube('stick', [(0, 3.33, -6.13), (0, 3.31, -6.15)], (.009, .007), 6, 'red')
    m.box('throttle', (-.385, 3.20, -6.12), (.022, .10, .03), 'metal')
    m.pad('throttle', (-.385, 3.27, -6.12), (.10, .055, .075), 'black', axis=0, soft=.012, n=10)
    m.tube('throttle', [(-.33, 3.28, -6.12), (-.325, 3.28, -6.12)], (.012, .010), 6, 'red')
    # the ball of the artificial horizon: a disc whose place on the texture is worked out by the game
    c, d = panel_point(0, .555), .0735
    ring = np.linspace(0, 2 * math.pi, 25)
    down = (panel_point(0, 1) - panel_point(0, 0))
    for a, b in zip(ring, ring[1:]):
        q = np.array([c + (0, .001, .004)] * 4)
        q[1] += (math.cos(a) * d, 0, 0) - down * math.sin(a) * d
        q[2] += (math.cos(b) * d, 0, 0) - down * math.sin(b) * d
        q[3] = q[2]
        t = np.array([(0, 0), (math.cos(a), math.sin(a)), (math.cos(b), math.sin(b)), (math.cos(b), math.sin(b))])
        m.parts.setdefault('ball', []).append((q[None], ('at', np.stack([BALL[0] + BALL[2] / 2 + t[:, 0] * BALL[2] * .47, BALL[1] + BALL[3] / 2 - t[:, 1] * BALL[2] * .47], 1))))
    if type(body) is Fighter: pilot(m)
    for part, chunks in m.parts.items(): m.parts[part] = [(body.moved(q), island) for q, island in chunks]
    return m


def limb(m, points, radii, island):
    m.tube('pilot', points, radii, 10, island)


def pilot(m):
    """Somebody at the controls of the enemy's fighter."""
    m.pad('pilot', (0, 3.46, -5.40), (.42, .74, .26), 'suit', axis=1, soft=.05, n=14, power=.6)
    m.pad('pilot', (0, 3.52, -5.50), (.30, .36, .12), 'boot', soft=.03)
    a, b = np.linspace(0, math.pi, 10), np.arange(14) * 2 * math.pi / 14
    ball = lambda r, y, z, aa, bb: [np.stack([r * math.sin(k) * np.cos(bb), y + r * 1.06 * math.cos(k) * np.ones(len(bb)), z + r * 1.1 * math.sin(k) * np.sin(bb)], 1) for k in aa]
    m.loft('pilot', ball(.150, 4.06, -5.42, a, b), 'helmet')
    m.loft('pilot', ball(.158, 4.06, -5.425, np.linspace(1.10, 1.78, 5), np.linspace(-2.55, -.59, 9)), 'visor', closed=False)
    m.pad('pilot', (0, 3.965, -5.575), (.11, .11, .09), 'mask', soft=.025)
    limb(m, [(0, 3.93, -5.60), (.05, 3.70, -5.62), (.12, 3.52, -5.55)], (.02, .02, .02), 'mask')
    for s, hand in ((-1, (-.36, 3.29, -6.06)), (1, (.02, 3.28, -6.04))):
        limb(m, [(s * .22, 3.76, -5.40), (s * .30, 3.46, -5.50)], (.075, .062), 'suit')
        limb(m, [(s * .30, 3.46, -5.50), hand], (.060, .042), 'suit')
        m.pad('pilot', hand, (.075, .075, .10), 'glove', soft=.02, n=8)
        limb(m, [(s * .11, 3.12, -5.46), (s * .16, 3.20, -6.02)], (.095, .080), 'suit')
        limb(m, [(s * .16, 3.20, -6.02), (s * .15, 2.86, -6.42)], (.075, .055), 'suit')
        m.pad('pilot', (s * .15, 2.80, -6.52), (.10, .10, .26), 'boot', soft=.025, n=8)


# ---- how open every corner is ---------------------------------------------------------------------------------------------------

def openness(mesh, hull, rays=96, reach=.75):
    """@param hull: quads of the airframe that also keep the light away"""
    from embreex import rtcore_scene as rs
    from embreex.mesh_construction import TriangleMesh
    fixed = np.concatenate([c[0] for part, chunks in mesh.parts.items() if part not in ('hud', 'pilot') for c in chunks] + [hull])
    scene = rs.EmbreeScene()
    TriangleMesh(scene, np.concatenate([fixed[:, [0, 1, 2]], fixed[:, [0, 2, 3]]]).astype(np.float32))
    out, rng = {}, np.random.default_rng(3)
    for part, chunks in mesh.parts.items():
        q = np.concatenate([c[0] for c in chunks])
        n = f.shade(q)
        # looks from a little way inside the face, so that neighbours at the same edge do not count
        p = q + (q.mean(1, keepdims=True) - q) * .06
        p, n = p.reshape(-1, 3), n.reshape(-1, 3)
        u = np.cross(np.where(np.abs(n[:, :1]) < .9, [[1., 0, 0]], [[0, 1., 0]]), n)
        u /= np.maximum(np.linalg.norm(u, axis=1, keepdims=True), 1e-6)
        v, sky = np.cross(n, u), np.zeros(len(p))
        for i in range(rays):
            r, a = np.sqrt((i + rng.random(len(p))) / rays), 2 * math.pi * ((i * .618 + rng.random(len(p))) % 1)
            d = (r * np.cos(a))[:, None] * u + (r * np.sin(a))[:, None] * v + np.sqrt(1 - r * r)[:, None] * n
            hit = scene.run((p + n * .004).astype(np.float32), d.astype(np.float32), query='DISTANCE')
            sky += np.clip(hit / reach, 0, 1) ** .7 / rays
        out[part] = (.22 + .78 * sky ** .85).reshape(-1, 4)
    # corners that meet smoothly share one value
    return out


def write(mesh, light, name):
    v, vt, vn, order, out, count = {}, {}, {}, ([], [], []), [], 0
    def index(table, i, key, text):
        if key not in table: table[key] = len(table) + 1; order[i].append(text)
        return table[key]
    for part, chunks in mesh.parts.items():
        out.append('o ' + part)
        quads = np.concatenate([c[0] for c in chunks])
        normals, sky = f.shade(quads), light[part]
        same = {}
        for i in range(len(quads)):
            for k in range(4): same.setdefault((tuple(np.round(quads[i, k], 3)), tuple(np.round(normals[i, k], 1))), []).append(sky[i, k])
        i = 0
        for chunk, island in chunks:
            for q in chunk:
                p, corners = place(q, island), []
                for k in range(4):
                    s = round(float(np.mean(same[tuple(np.round(q[k], 3)), tuple(np.round(normals[i, k], 1))])), 2)
                    a, b, c = (*np.round(q[k], 4), s), (round(p[k][0] / W, 5), round(1 - p[k][1] / H, 5)), tuple(np.round(normals[i, k], 3) + 0.)
                    corners.append('%d/%d/%d' % (index(v, 0, a, 'v %g %g %g %g' % a), index(vt, 1, b, 'vt %g %g' % b), index(vn, 2, c, 'vn %g %g %g' % c)))
                short = [k for j, k in enumerate(corners) if k.split('/')[0] != corners[j - 1].split('/')[0]]
                if len(short) > 2: out.append('f ' + ' '.join(short)); count += 1
                i += 1
    with open(A + 'meshes/' + name, 'w') as file: file.write('\n'.join(sum(order, []) + out) + '\n')
    print(name, count, 'faces', len(v), 'points')


def place(q, island):
    if isinstance(island, tuple): return island[1]
    o, d = SWATCH[island], np.abs(np.cross(q[2] - q[0], q[3] - q[1]))
    keep = [a for a in range(3) if a != int(np.argmax(d))]
    return np.array(o) + 5 + np.clip((q[:, keep] - q[:, keep].min(0)) * 60, 0, 30)


# ---- paint --------------------------------------------------------------------------------------------------------------------------

COLOURS = dict(floor=(.115, .125, .13), black=(.055, .058, .062), cowl=(.050, .050, .052), metal=(.40, .42, .43), cushion=(.20, .215, .19), strap=(.55, .53, .46), red=(.72, .08, .06), knob=(.10, .105, .11), suit=(.30, .35, .25), helmet=(.93, .93, .90),
               visor=(.035, .04, .06), glove=(.13, .13, .12), mask=(.09, .10, .105), hud=(.36, .60, .50), rim=(.18, .19, .20), yellow=(.90, .68, .10), boot=(.09, .09, .085), dial=(.16, .55, .22))
INK, GREEN, CYAN, AMBER, MAGENTA = (.86, .90, .88), (.30, 1, .48), (.35, .85, 1), (1, .72, .22), (1, .40, .95)


class Sheet:
    """Two pictures at once: what is painted, and what shines."""
    def __init__(self):
        self.s = [cairo.ImageSurface(cairo.FORMAT_ARGB32, W, H) for _ in range(2)]
        self.c = [cairo.Context(s) for s in self.s]
        for c in self.c:
            c.set_line_cap(cairo.LINE_CAP_ROUND)
            c.set_line_join(cairo.LINE_JOIN_ROUND)
        self.c[0].set_source_rgb(.1, .1, .1); self.c[0].paint()
        self.c[1].set_source_rgb(0, 0, 0); self.c[1].paint()

    def box(self, x, y, w, h, colour, r=0., layer=0, line=0.):
        c = self.c[layer]
        c.new_path()
        if r:
            for a, (cx, cy) in enumerate(((x + w - r, y + r), (x + w - r, y + h - r), (x + r, y + h - r), (x + r, y + r))): c.arc(cx, cy, r, (a - 1) * math.pi / 2, a * math.pi / 2)
            c.close_path()
        else: c.rectangle(x, y, w, h)
        c.set_source_rgb(*colour)
        if line: c.set_line_width(line); c.stroke()
        else: c.fill()

    def line(self, points, colour, width=1.6, layer=1):
        c = self.c[layer]
        c.new_path()
        for i, p in enumerate(points): (c.move_to if i == 0 else c.line_to)(*p)
        c.set_source_rgb(*colour)
        c.set_line_width(width)
        c.stroke()

    def ring(self, x, y, r, colour, width=1.6, layer=1, a=0, b=2 * math.pi):
        c = self.c[layer]
        c.new_path()
        c.arc(x, y, r, a, b)
        c.set_source_rgb(*colour)
        if width: c.set_line_width(width); c.stroke()
        else: c.fill()

    def text(self, x, y, text, size, colour, layer=1, align=.5):
        c = self.c[layer]
        c.select_font_face('DejaVu Sans', cairo.FONT_SLANT_NORMAL, cairo.FONT_WEIGHT_BOLD)
        c.set_font_size(size)
        w = c.text_extents(text)[4]
        c.move_to(x - w * align, y + size * .36)
        c.set_source_rgb(*colour)
        c.show_text(text)

    def pixels(self, layer):
        return np.frombuffer(self.s[layer].get_data(), np.uint8).reshape(H, W, 4)[..., 2::-1].copy()


def dim(colour, k): return tuple(v * k for v in colour)


def screen(p, x, y, w, h, labels):
    """A display with its frame and buttons all around; returns nothing, the picture comes afterwards."""
    b = 34
    p.box(x - b, y - b, w + 2 * b, h + 2 * b, (.040, .042, .045), 10)
    p.box(x - b + 2, y - b + 2, w + 2 * b - 4, h + 2 * b - 4, (.13, .135, .14), 9, line=2)
    p.box(x - 5, y - 5, w + 10, h + 10, (.012, .014, .016), 4)
    p.box(x, y, w, h, (.020, .030, .034), 2)
    p.box(x, y, w, h, (.010, .026, .034), 2, layer=1)
    for i in range(5):
        for bx, by in ((x + (i + .5) * w / 5, y - 19), (x + (i + .5) * w / 5, y + h + 19), (x - 19, y + (i + .5) * h / 5), (x + w + 19, y + (i + .5) * h / 5)):
            p.box(bx - 9, by - 9, 18, 18, (.15, .155, .16), 3)
            p.box(bx - 9, by - 9, 18, 18, (.055, .055, .06), 3, line=1.6)
            p.line([(bx - 4, by), (bx + 4, by)], (.55, .60, .58), 2, 0)
            p.line([(bx - 4, by), (bx + 4, by)], dim(GREEN, .34), 2)
    for i, label in enumerate(labels):
        if label: p.text(x + (i % 5 + .5) * w / 5, y + 11 if i < 5 else y + h - 11, label, 12, dim(CYAN, .85))


def gauge(p, x, y, r, big, label, angle, numbers):
    p.ring(x, y, r + 7, (.045, .047, .05), 0, 0)
    p.ring(x, y, r + 4, (.17, .175, .18), 2, 0)
    p.ring(x, y, r, (.018, .020, .021), 0, 0)
    for i in range(big * 5 + 1):
        a = math.radians(-220 + 260 * i / (big * 5))
        k = .80 if i % 5 == 0 else .89
        q = [(x + r * .96 * math.cos(a), y + r * .96 * math.sin(a)), (x + r * k * math.cos(a), y + r * k * math.sin(a))]
        p.line(q, INK, 2.2 if i % 5 == 0 else 1.1, 0); p.line(q, dim(GREEN, .42), 2.2 if i % 5 == 0 else 1.1)
        if i % 5 == 0 and i // 5 < len(numbers):
            for layer, c in ((0, INK), (1, dim(GREEN, .42))): p.text(x + r * .62 * math.cos(a), y + r * .62 * math.sin(a), numbers[i // 5], 11, c, layer)
    for layer, c in ((0, INK), (1, dim(GREEN, .42))): p.text(x, y + r * .42, label, 9, c, layer)
    a = math.radians(angle)
    p.line([(x - r * .16 * math.cos(a), y - r * .16 * math.sin(a)), (x + r * .80 * math.cos(a), y + r * .80 * math.sin(a))], (.95, .93, .85), 4, 0)
    p.line([(x, y), (x + r * .80 * math.cos(a), y + r * .80 * math.sin(a))], dim((1, .9, .6), .5), 3)
    p.ring(x, y, 6, (.12, .12, .12), 0, 0)


def map_page(p, x, y, w, h):
    """The left display: compass rose, route, own aircraft."""
    cx, cy, r = x + w / 2, y + h * .56, h * .36
    screen(p, x, y, w, h, (body.radar, 'КАРТА', 'РСБН', 'ДОМ', 'М 10', '', '', '', '', ''))
    for k, a in ((1, .8), (.5, .4)): p.ring(cx, cy, r * k, dim(GREEN, a), 1.8)
    for d in range(0, 360, 10):
        a = math.radians(d - 90)
        k = .90 if d % 30 else .84
        p.line([(cx + r * math.cos(a), cy + r * math.sin(a)), (cx + r * k * math.cos(a), cy + r * k * math.sin(a))], dim(GREEN, .8), 1.4 if d % 30 else 2.4)
        if d % 90 == 0: p.text(cx + r * .74 * math.cos(a), cy + r * .74 * math.sin(a), 'СВЮЗ'[d // 90], 15, dim((1, 1, 1), .9))
    # land below, in quiet colours
    c = p.c[1]
    c.save(); c.arc(cx, cy, r * .99, 0, 7); c.clip(); c.set_operator(cairo.OPERATOR_ADD)
    rng = np.random.default_rng(8)
    for _ in range(26):
        a, b, s = cx + rng.uniform(-r, r), cy + rng.uniform(-r, r), rng.uniform(.10, .30) * r
        q = [(a + s * rng.uniform(.5, 1) * math.cos(t), b + s * rng.uniform(.5, 1) * math.sin(t)) for t in np.arange(9) * 2 * math.pi / 9]
        c.move_to(*q[0]); [c.line_to(*v) for v in q[1:]]; c.close_path(); g = rng.uniform(.02, .06); c.set_source_rgb(g * .5, g, g * .35); c.fill()
    c.restore()
    route = [(cx, cy), (cx + r * .24, cy - r * .42), (cx - r * .18, cy - r * .80), (cx - r * .62, cy - r * 1.02)]
    p.line(route, MAGENTA, 2.6)
    for q in route[1:3]: p.ring(*q, 6, MAGENTA, 2.4)
    p.line([(cx, cy - 15), (cx + 10, cy + 11), (cx, cy + 5), (cx - 10, cy + 11), (cx, cy - 15)], (1, 1, 1), 2.6)
    p.line([(cx, cy - r - 13), (cx - 7, cy - r - 2), (cx + 7, cy - r - 2), (cx, cy - r - 13)], AMBER, 2)


def arms_page(p, x, y, w, h):
    """The right display: the aircraft from above with everything it carries, and the engines."""
    screen(p, x, y, w, h, ('ОРУЖ', 'ВОЗД', 'ЗЕМЛЯ', 'ПУШКА', 'ПОМЕХИ', '', '', '', '', ''))
    k, cx, cy = h * .030, x + w * .5, y + h * .50
    q = [(cx + a * k, cy + b * k) for a, b in body.outline]
    p.line(q + [(2 * cx - a, b) for a, b in reversed(q)], dim(CYAN, .85), 2)
    for a, b in body.rockets:
        for s in (-1, 1): p.line([(cx + s * a * k, cy + (b - 3.2) * k), (cx + s * a * k, cy + (b + 1.4) * k)], GREEN, 4)
    for a, b in body.bombs: p.ring(cx + a * k, cy + b * k, 4.4, AMBER, 0)
    for s, label in ((-1, 'ЛЕВ'), (1, 'ПРАВ')):
        ex, ey = cx + s * w * .37, y + h * .74
        p.ring(ex, ey, 21, dim(GREEN, .45), 3, a=math.radians(140), b=math.radians(400))
        p.ring(ex, ey, 21, GREEN, 4, a=math.radians(140), b=math.radians(330))
        p.text(ex, ey + 1, label, 10, dim((1, 1, 1), .9))
    p.text(x + w * .13, y + h * .24, body.short, 12, GREEN); p.text(x + w * .13, y + h * .33, body.medium or 'ГОТОВ', *((12, GREEN) if body.medium else (11, dim(GREEN, .8))))
    if body.medium: p.text(x + w * .13, y + h * .42, 'ГОТОВ', 11, dim(GREEN, .8))
    p.text(x + w * .87, y + h * .24, '30 ММ', 12, GREEN); p.text(x + w * .87, y + h * .33, 'ГОТОВ', 11, dim(GREEN, .8))


def panel(p):
    ox, oy = PANEL
    X, Y = lambda x: ox + (x + .47) * PX, lambda v: oy + v * PX
    BACK = body.look['panel']
    p.box(ox - 6, oy - 6, .94 * PX + 12, DEEP * PX + 12, BACK)
    # seams and screws
    for x in (-.462, .462): p.line([(X(x), Y(0)), (X(x), Y(DEEP))], dim(BACK, .55), 2, 0)
    for v in (.435, .66): p.line([(X(-.46), Y(v)), (X(.46), Y(v))], dim(BACK, .55), 2.4, 0)
    for x in (-.452, -.235, .235, .452):
        for v in (.425, .447, .648, .672, .715): p.ring(X(x), Y(v), 3.4, dim(BACK, .45), 0, 0); p.ring(X(x) - .6, Y(v) - .6, 2.2, dim(BACK, 1.35), 0, 0)
    map_page(p, X(-.395), Y(.113), 320, 288)
    arms_page(p, X(.075), Y(.113), 320, 288)
    # lamps between the displays
    for i, (label, colour) in enumerate((('ПОЖАР', (.9, .12, .08)), ('МАСЛО', (.9, .55, .1)), ('ГИДР', (.9, .55, .1)), ('ТОПЛ', (.9, .55, .1)), ('ШАССИ', (.2, .75, .3)), ('ТОРМ', (.2, .75, .3)), ('ФОРС', (.2, .75, .3)))):
        y = Y(.085 + i * .046)
        p.box(X(-.024), y, 48, 36, (.035, .036, .038), 4)
        p.box(X(-.020), y + 4, 40, 28, dim(colour, .30), 3)
        p.text(X(0), y + 18, label, 9, (.80, .82, .80), 0)
        if i in (4,): p.box(X(-.020), y + 4, 40, 28, dim(colour, .8), 3, layer=1)
    # below: gauges on both sides of the horizon
    p.ring(X(0), Y(.555), 88, (.042, .044, .047), 0, 0); p.ring(X(0), Y(.555), 83, (.16, .165, .17), 2.4, 0); p.ring(X(0), Y(.555), 75, (.02, .02, .02), 0, 0)
    gauge(p, X(-.175), Y(.555), 62, 6, 'КМ/Ч', -170, ('0', '1', '2', '3', '4', '5', '6'))
    gauge(p, X(.175), Y(.555), 62, 5, 'ВЫСОТА', -60, ('0', '1', '2', '3', '4', '5'))
    gauge(p, X(.325), Y(.555), 50, 5, 'ПЕРЕГР', -150, ('-2', '0', '2', '4', '6', '8'))
    # the place for the gear handle: a yellow and black frame
    x, y = X(-.435), Y(.455)
    p.box(x - 6, y - 4, 82, 176, (.045, .047, .05), 6)
    for i in range(11): p.line([(x - 4 + i * 8, y + 166), (x + 2 + i * 8, y + 158)], (.85, .65, .10), 3.4, 0)
    p.text(x + 35, y + 146, 'ШАССИ', 11, INK, 0); p.text(x + 35, y + 146, 'ШАССИ', 11, dim(GREEN, .42))
    # a row of switches along the lower edge
    for i in range(13):
        x, y = X(-.42 + i * .07), Y(.692)
        p.ring(x, y, 9, (.05, .052, .055), 0, 0); p.ring(x, y, 6, (.42, .44, .45), 0, 0); p.line([(x, y), (x, y - 12)], (.75, .77, .77), 5, 0)
        p.line([(x - 12, y + 15), (x + 12, y + 15)], (.80, .84, .82), 2.6, 0); p.line([(x - 12, y + 15), (x + 12, y + 15)], dim(GREEN, .30), 2.6)
    # the strip under the hood
    for i in range(8):
        x = X(-.36 + i * .103)
        p.box(x - 36, Y(.022), 72, 26, (.04, .042, .045), 4); p.box(x - 33, Y(.025), 66, 20, (.12, .085, .03) if i % 3 else (.14, .03, .025), 3)


def consoles(p):
    rng = np.random.default_rng(4)
    for o in (LEFT, RIGHT):
        w = 1.78 * CX
        p.box(o[0] - 4, o[1] - 4, w + 8, 108, (.075, .078, .082))
        x = o[0] + 4
        while x < o[0] + w - 40:
            n = min(int(rng.integers(62, 128)), int(o[0] + w - 4 - x))
            p.box(x, o[1] + 4, n - 5, 92, (.095, .10, .105), 3); p.box(x, o[1] + 4, n - 5, 92, (.16, .165, .17), 3, line=1.3)
            for q in ((x + 5, o[1] + 9), (x + n - 10, o[1] + 9), (x + 5, o[1] + 91), (x + n - 10, o[1] + 91)): p.ring(*q, 2, (.30, .31, .32), 0, 0)
            kind = int(rng.integers(0, 3))
            for i in range(max(1, (n - 24) // 18)):
                for j in range(3):
                    a, b = x + 18 + i * 18, o[1] + 24 + j * 24
                    if kind == 0: p.ring(a, b, 5.4, (.33, .34, .35), 0, 0); p.line([(a, b), (a + 6, b - 3)], (.68, .70, .70), 3, 0)
                    elif kind == 1: p.box(a - 6, b - 6, 12, 12, (.19, .195, .20), 2); p.line([(a - 3, b), (a + 3, b)], (.75, .78, .76), 1.6, 0); p.line([(a - 3, b), (a + 3, b)], dim(GREEN, .28), 1.6)
                    else: p.ring(a, b, 6.4, (.045, .046, .05), 0, 0); p.line([(a, b), (a, b - 6)], (.88, .90, .88), 1.8, 0)
                    p.line([(a - 5, b + 9.5), (a + 4, b + 9.5)], (.62, .66, .64), 1.2, 0); p.line([(a - 5, b + 9.5), (a + 4, b + 9.5)], dim(GREEN, .20), 1.2)
            x += n


def ball(p):
    x, y, w, h = BALL
    for layer, k in ((0, 1), (1, .30)):
        p.box(x - 3, y - 3, w + 6, h / 2 + 3, dim((.22, .50, .80), k), layer=layer)
        p.box(x - 3, y + h / 2, w + 6, h / 2 + 3, dim((.42, .27, .13), k), layer=layer)
        p.line([(x - 3, y + h / 2), (x + w + 3, y + h / 2)], dim((1, 1, 1), min(1, k * 1.6)), 2.6, layer)
        for i in range(-11, 12):
            if i == 0: continue
            l = 13 if i % 2 == 0 else 7
            p.line([(x + w / 2 - l, y + h / 2 + i * 11.2), (x + w / 2 + l, y + h / 2 + i * 11.2)], dim((1, 1, 1), min(1, k * 1.5)), 1.5, layer)


def make(place, near, name):
    """@param near: the mesh of the aircraft around it"""
    global body
    body = place
    m = build()
    hull = np.concatenate([c[0] for part, chunks in near.parts.items() if part in ('body', 'canopy') for c in chunks])
    write(m, openness(m, hull), name + '_cockpit.obj')
    p = Sheet()
    panel(p); consoles(p); ball(p)
    for n, (x, y) in SWATCH.items(): p.box(x, y, 40, 40, body.look.get(n, COLOURS.get(n)))
    x, y = SWATCH['dial']; p.box(x, y, 41, 41, (.10, .75, .25), layer=1)
    im = p.pixels(0).astype(float)
    rng = np.random.default_rng(5)
    im *= 1 + .035 * rng.normal(0, 1, (H, W, 1))
    alpha = np.full((H, W, 1), 255, np.uint8)
    x, y = SWATCH['hud']; alpha[y:y + 42, x:x + 42] = 30
    Image.fromarray(np.concatenate([im.clip(0, 255).astype(np.uint8), alpha], -1)).save(A + 'textures/entity/%s_cockpit.png' % name)
    Image.fromarray(np.concatenate([p.pixels(1), alpha * 0 + 255], -1)).save(A + 'textures/entity/%s_cockpit_e.png' % name)


def main():
    a, b = f.build(1), su.build(1)
    f.W, f.H = W, H
    make(Fighter(), a, 'fighter')
    make(Sukhoi(), b, 'su57')


if __name__ == '__main__': main()
