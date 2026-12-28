"""The Su-57: the mesh with its moving parts, a simple version for the distance, the texture and its light-emitting pixels.

Drawn from the published size (20.1 m long, 14.1 m wide, 4.6 m high) and from photographs. Axes and tools as in make_fighter.py.
"""
import math
import cairocffi as cairo, cv2, numpy as np
from PIL import Image
import make_fighter as f
from make_fighter import Mesh, airfoil, curve, line, poly

A = f.A
W, H, S = 2048, 2048, 70           # texture size, pixels per block
Z0, X0, YT = -11.6, -7.15, 3.75     # corner of the plan views, top of the side views
TOP, BOTTOM = (8, 8), (8, 1022)
LEFT, RIGHT = (1430, 8), (1622, 8)     # the side views stand upright: the nose at the top
FIN = {(-1, 1): (1812, 8), (-1, -1): (1812, 238), (1, 1): (1812, 468), (1, -1): (1812, 698)}      # (side, outer or inner face)
TUBE, PIPE, INSIDE = (1812, 936, 220, 240), (1812, 1190, 220, 90), (1812, 1296, 220, 90)
BAY = (1430, 1446, 340, 150)
NUMBER, NAME = (1430, 1610, 230, 124), (1430, 1750, 230, 40)
NAMES = ('dark', 'metal', 'tyre', 'leg', 'frame', 'glass', 'red', 'green', 'white', 'door', 'lip', 'mirror', 'primer', 'duct', 'eye', 'burner', 'hood')
SWATCH = {n: (1690 + i % 7 * 48, 1620 + i // 7 * 48) for i, n in enumerate(NAMES)}
CANT, FIN_ROOT, FIN_SPAN = math.radians(26), (2.44, 2.72), 2.07       # the fins lean outwards: angle, foot, length
ENGINE = (1.444, 2.267)            # middle of the engines
ARCH, REAR, GLASS_END = -7.50, -5.70, -6.12          # frames of the canopy
OPEN = (-8.62, -6.06)              # hole for the cockpit, under the glass
BAYS = ((-3.70, .62), (.86, 5.18))     # the two weapon bays, one behind the other
DOOR = .47                         # half width of a bay


def mix(a, b, k): return a + (b - a) * k
def smooth(a, b, x): k = np.clip((np.asarray(x, float) - a) / (b - a), 0, 1); return k * k * (3 - 2 * k)
def most(a, b, k=.07): return (a + b + np.sqrt((a - b) ** 2 + k * k)) / 2      # the larger one, with a soft transition
def least(a, b, k=.07): return (a + b - np.sqrt((a - b) ** 2 + k * k)) / 2


# ---- the outline from above --------------------------------------------------------------------------------------------------

A_, B_, C_, D_, ROOT = (.974, -5.457), (2.509, -3.694), (2.662, -3.113), (1.163, -3.996), (3.14, -1.379)      # corners of the leading-edge extension (x, z)


def side_of(z):
    """Half width of the body: the edge of the nose, the hinge of the movable root extension, the root of the wing, the tail booms."""
    nose = curve(z, (-11.5, .012), (-11.2, .155), (-10.52, .412), (-9.9, .555), (-9.04, .686), (-8, .775), (-7, .855), (A_[1], .974), (-4, 1.1))
    return np.where(np.asarray(z) < A_[1], nose, np.interp(z, (A_[1], D_[1], C_[1], ROOT[1], 4.07, 4.5, 6.15), (.974, 1.163, 2.662, 3.12, 3.12, 2.76, 2.56)))


def leading(x):
    """Leading edge of root extension and wing."""
    return np.interp(x, (.974, B_[0], ROOT[0], 7.05), (A_[1], B_[1], ROOT[1], 3.127))


def trailing(x): return np.interp(x, (2.985, 3.797, 6.37, 7.05), (4.065, 5.017, 4.548, 4.065))
def hinge(x): return np.interp(x, (3.14, 4.961, 6.37), (4.237, 3.909, 4.137))


# ---- the body: height of its upper and lower side ------------------------------------------------------------------------------

def edge_y(z): return curve(z, (-11.5, 2.13), (-10.5, 2.17), (-9, 2.23), (-5.4, 2.35), (-4, 2.38), (-2.5, 2.33), (6.2, 2.32))
def spine_y(z): return curve(z, (-11.5, 2.142), (-10.52, 2.43), (-9.213, 2.80), (-8.75, 2.93), (-8.3, 2.99), (-7.4, 3.03), (-6.6, 3.09), (-6.05, 3.21), (-5.7, 3.385), (-5.2, 3.35), (-3, 3.13), (-1, 2.93), (.4, 2.80), (2, 2.74), (4, 2.71), (6.2, 2.66))
def belly_y(z): return curve(z, (-11.5, 2.118), (-10.9, 1.97), (-10.136, 1.834), (-9.04, 1.685), (-7.5, 1.66), (-5.5, 1.69), (-3.7, 1.73), (0, 1.75), (3, 1.79), (5.2, 1.85), (6.2, 1.90))


def upper(z, x):
    z, x = np.broadcast_arrays(np.asarray(z, float), np.asarray(x, float))
    wide = np.minimum(side_of(z), np.interp(z, (-5.5, -5.4, -3, 0, 6.2), (9, .985, 1.12, 1.10, .9)))
    rim, top = edge_y(z), spine_y(z)
    round_ = rim + (top - rim) * np.sqrt(np.clip(1 - np.clip(x / wide, 0, 1) ** 2.0, 0, 1))
    # the plate between body and wing gets thicker behind the leading edge
    behind = np.clip((z - leading(x)) / 2.4, 0, 1) ** .5
    plate = np.where(x > .9, rim, rim) + (2.745 - .158 * np.clip(x - 1.1, 0, None) - rim) * behind
    y = np.where(z < A_[1], round_, most(round_, plate, .10 * smooth(A_[1], -4.4, z) + .002))
    # humps over the engines, as far as the bare metal begins
    crest = curve(z, (-3, 2.40), (-1.6, 2.58), (-.6, 2.70), (1, 2.82), (3.2, 2.945), (6.2, 2.90))
    r = crest - 2.27
    hump = 2.27 + np.sqrt(np.clip(r * r - (x - ENGINE[0] + .04) ** 2, 0, None))
    y = np.where(z > -3, most(y, hump, .06), y)
    y = np.where((z > 3.46) & (np.abs(x - ENGINE[0]) < .62), np.minimum(y, 2.62), y)
    # behind the wing the plate gets thin towards the booms
    return mix(y, rim + .012, smooth(.90, 1, x / side_of(z)) * np.where(z > 4.2, .8, 0))


def lower(z, x):
    z, x = np.broadcast_arrays(np.asarray(z, float), np.asarray(x, float))
    rim, low = edge_y(z), belly_y(z)
    wide, p = np.minimum(side_of(z), np.interp(z, (-6.6, -6.5, -4.6, -3.7, 6.2), (9, .90, .84, .80, .78))), curve(z, (-11.5, 2), (-8, 2.1), (-5, 3), (-3.7, 5), (6.2, 5))
    round_ = rim - (rim - low) * np.clip(1 - np.clip(x / wide, 0, 1) ** p, 0, 1) ** (1 / p)
    behind = np.clip((z - leading(x)) / 1.6, 0, 1) ** .5
    y = np.where(z < A_[1], round_, least(round_, rim - .13 * behind, .05 * smooth(A_[1], -4.4, z) + .002))
    return mix(y, rim - .012, smooth(.90, 1, x / side_of(z)) * np.where(z > 4.2, .8, 0))


def on_top(z, x): return upper(z, np.abs(x))


# ---- canopy --------------------------------------------------------------------------------------------------------------------------

def canopy(z, t, lift=0.):
    """The glass: x and y at the angles t from the right to the left. It stands on the fuselage."""
    half = curve(z, (-8.86, .03), (-8.7, .17), (-8.45, .29), (-8.1, .405), (-7.5, .500), (-7, .535), (-6.4, .53), (-5.95, .49), (REAR, .44))
    top = curve(z, (-8.86, 2.915), (-8.7, 3.005), (-8.45, 3.115), (-8.1, 3.265), (-7.5, 3.505), (-7.1, 3.612), (-6.8, 3.622), (-6.3, 3.565), (REAR, 3.405))
    foot = on_top(z, half) - .02
    c, s = np.cos(t), np.clip(np.sin(t), 0, 1)
    return (half + lift) * np.sign(c) * np.abs(c) ** .94, foot + (top + lift - foot) * s


def ring(z, t, lift=0.): return np.stack([*canopy(z, t, lift), np.full(len(t), z)], 1)


def strip(m, part, z, t, island='frame', thick=(.012, -.028)):
    """A piece of the frame: outside, inside and its edges."""
    z, t = np.asarray(z, float), np.asarray(t, float)
    out, into = (np.array([ring(a, t, lift) for a in z]) for lift in thick)
    grid = lambda r: np.stack([r[:-1, :-1], r[1:, :-1], r[1:, 1:], r[:-1, 1:]], 2).reshape(-1, 4, 3)
    up = (out[len(z) // 2, len(t) // 2] - (0, 2.95, z.mean())) * (1, 1, 0)
    if len(t) > 6: m.loft(part, out, island, closed=False); m.loft(part, into, 'frame', closed=False, inside=True)
    else: m.add(part, grid(out), island, towards=up); m.add(part, grid(into), 'frame', towards=-up)
    for i, d in ((0, -1), (-1, 1)): m.add(part, np.stack([out[i, :-1], out[i, 1:], into[i, 1:], into[i, :-1]], 1), 'frame', towards=(0, 0, d))
    if len(t) < 7:
        for i in (0, -1): m.add(part, np.stack([out[:-1, i], out[1:, i], into[1:, i], into[:-1, i]], 1), 'frame', towards=out[0, i] - out[0, -1 - i])


def roof(m):
    """The windscreen, and the part of the canopy that slides back."""
    round_ = np.linspace(0, math.pi, 21)
    m.loft('glass', [ring(a, np.linspace(0, math.pi, 15)) for a in np.linspace(-8.86, ARCH, 9)], 'glass', closed=False)
    m.loft('canopy_glass', [ring(a, np.linspace(0, math.pi, 15)) for a in np.linspace(ARCH + .01, GLASS_END, 9)], 'glass', closed=False)
    # the bow in front of the pilot is as thin as it can be
    strip(m, 'body', (ARCH - .024, ARCH - .003), round_, thick=(.012, -.016))
    strip(m, 'canopy', (ARCH + .003, ARCH + .030), round_, thick=(.012, -.016))
    strip(m, 'canopy', np.linspace(GLASS_END - .03, REAR, 5), round_, 'hull')
    foot = np.array([0, .03, .065])
    for a in (foot, math.pi - foot):
        strip(m, 'body', np.linspace(-8.80, ARCH - .03, 9), a)
        strip(m, 'canopy', np.linspace(ARCH + .03, GLASS_END, 8), a)
    for x, turn in ((-.24, .5), (.24, -.5)):
        a = math.pi / 2 - x * 2.1
        p = np.array([*(np.array(canopy(ARCH + .03, np.array([a]), -.046)).ravel()), ARCH + .03])
        m.box('canopy', p, (.116, .042, .022), 'frame')
        m.box('canopy', p + (0, 0, .012), (.108, .034, .006), 'mirror')


def border(m, part, out, into, island='frame'):
    """The four narrow sides of a plate between two grids of points."""
    middle = (out.mean((0, 1)) + into.mean((0, 1))) / 2
    for a, b in ((out[0], into[0]), (out[-1], into[-1]), (out[:, 0], into[:, 0]), (out[:, -1], into[:, -1])):
        m.add(part, np.stack([a[:-1], a[1:], b[1:], b[:-1]], 1), island, towards=a.mean(0) - middle)


# ---- the parts -----------------------------------------------------------------------------------------------------------------------------

def wing_t(x): return np.interp(x, (2.9, 3.14, 7.05), (.125, .115, .030))
WING = 2.302


def panel(m, part, corners, thick, y, island, n=6, caps='', slope=0.):
    """A thin wing between two chords. @param corners: (x, leading z, trailing z) from the inside to the outside"""
    c, h = airfoil(n)
    m.loft(part, [np.stack([np.full(len(c), x), y + slope * abs(x) + h * t, a + c * (b - a)], 1) for (x, a, b), t in zip(corners, thick)], island, caps=caps)


def wedge(m, part, corners, island, y=WING, share=.42):
    """A control surface: thick at the hinge, sharp behind. @param corners: (x, hinge z, trailing z)"""
    m.loft(part, [np.stack([np.full(4, x), y + np.array([1, .08, -.08, -1]) * wing_t(abs(x)) * share, np.array([a, b, b, a])], 1) for x, a, b in corners], island, caps='ab')


def build(detail):
    m = Mesh()
    fine = detail > .7
    n = lambda k: max(6, int(round(k * detail / 2)) * 2)

    # ---- body: an upper and a lower sheet that meet at the edge
    z = np.unique(np.concatenate([[-11.5, -11.35, -11.05, -10.6, -10.1, -9.6, -9.2, -8.9, -8.62, -8.4, -8.15, -7.85, -7.5, -7.1, -6.7, -6.35, -6.06, -5.85, -5.7, -5.457, -5.1, -4.6, -4.25, -3.996, -3.85, -3.70, -3.5, -3.3, -3.113, -2.7, -2.1, -1.379, -.6, .1, .62, .86, 1.6, 2.4, 3.1, 3.42, 3.48, 3.9, 4.25, 4.65, 5.18, 5.7, 6.15]])) if fine \
        else np.array([-11.5, -10.6, -9.2, -7.4, -5.7, -4.9, -3.996, -3.113, -1.379, .5, 2.4, 3.42, 3.48, 4.4, 6.15])
    u = np.array([0, .10, .20, .30, .40, .50, .60, .70, .80, .90, .96, 1]) if fine else np.array([0, .25, .5, .75, 1])
    out = side_of(z)
    # below, two lines keep their distance from the middle: the edges of the weapon bays
    inner, near = np.array([0, DOOR * .5, DOOR, .60, .72]), smooth(-6.2, -4.6, z)[:, None]
    if not fine: inner = np.array([0, DOOR, .72])
    rest = np.array([.36, .50, .64, .78, .90, .96, 1]) if fine else np.array([.5, .75, 1])
    even = np.concatenate([np.linspace(0, .30, len(inner)), .30 + (rest - .30) * 1])
    fixed = np.concatenate([np.broadcast_to(inner, (len(z), len(inner))), .72 + (out[:, None] - .72) * (rest - .30) / .70], 1)
    below = out[:, None] * even * (1 - near) + fixed * near
    above = out[:, None] * u
    if fine:
        # one line above follows the foot of the canopy
        k, line_ = 5, np.interp(z, (-9.6, -8.62, -5.7, -5.1), (0, 1, 1, 0))
        foot = mix(out * u[k], canopy_half(np.clip(z, -8.75, REAR)) - .02, line_)[:, None]
        above = np.concatenate([foot * u[:k] / u[k], foot + (out[:, None] - foot) * (u[k:] - u[k]) / (1 - u[k])], 1)
    for side in (-1, 1):
        for x, height, up in ((above, upper, 1), (below, lower, -1)):
            p = np.stack([side * x, height(z[:, None], x), np.broadcast_to(z[:, None], x.shape)], -1)
            q = np.stack([p[:-1, :-1], p[1:, :-1], p[1:, 1:], p[:-1, 1:]], 2)
            keep = np.ones(q.shape[:2], bool)
            if fine and up > 0:
                # the hole for the cockpit lies under the canopy
                keep[(z[:-1] > OPEN[0] - .01) & (z[1:] < OPEN[1] + .01), :k] = False
            if fine and up < 0:
                for a, b in BAYS: keep[(z[:-1] > a - .01) & (z[1:] < b + .01), :2] = False
            m.add('body', q[keep], 'hull', towards=(0, up, 0))
        # the sharp edge itself
        e = [np.stack([side * out, height(z, out), z], 1) for height in (upper, lower)]
        q = np.stack([e[0][:-1], e[0][1:], e[1][1:], e[1][:-1]], 1)
        m.add('body', q[(q[:, 0, 1] - q[:, 3, 1] > .004) | (q[:, 1, 1] - q[:, 2, 1] > .004)], 'hull', towards=(side, 0, 0))
        # the end of the plate behind
        xs = np.union1d(above[-1], below[-1])
        a, b = (np.stack([side * xs, np.interp(xs, x[-1], height(z[-1], x[-1])), np.full(len(xs), z[-1])], 1) for x, height in ((above, upper), (below, lower)))
        m.add('body', np.stack([a[:-1], a[1:], b[1:], b[:-1]], 1), 'frame', towards=(0, 0, 1))

    # tail between the engines
    zz = np.array([6.08, 6.3, 6.9, 7.5, 8.0, 8.35, 8.6]) if fine else np.array([6.08, 7.5, 8.6])
    half, top, low = curve(zz, (6, .69), (6.3, .687), (7.0, .57), (7.7, .37), (8.3, .13), (8.6, .012)), curve(zz, (6, 2.655), (6.3, 2.645), (7.2, 2.585), (8.1, 2.465), (8.6, 2.372)), curve(zz, (6, 1.886), (6.3, 1.905), (7.2, 2.06), (8.1, 2.27), (8.6, 2.36))
    m.loft('body', [np.stack([*f.oval(n(20), half[i], top[i], low[i], mix(top[i], low[i], .5), .85, .85), np.full(n(20), zz[i])], 1) for i in range(len(zz))], 'hull', caps='b')
    m.tube('light_tail', [(0, 2.372, 8.60), (0, 2.372, 8.68)], (.035, .02), 6, 'white')

    for side in (-1, 1):
        S_ = 'L' if side < 0 else 'R'
        nacelle(m, side, fine, n)
        # wing with its two control surfaces
        c, h = airfoil(9 if fine else 4)
        xs = (3.09, 3.14, 3.8, 4.961, 6.37, 6.62, 7.05) if fine else (3.09, 3.14, 6.37, 7.05)
        end = lambda x: np.where(x < 3.14, 4.28, np.where(x <= 6.37, hinge(x) + .10, trailing(x)))
        m.loft('body', [np.stack([np.full(len(c), side * x), WING + h * wing_t(x), leading(x) + c * (end(x) - leading(x))], 1) for x in xs], 'hull', caps='b')
        wedge(m, 'flap_' + S_, [(side * 3.16, 4.235, 4.29), (side * 3.797, float(hinge(3.797)), 5.017), (side * 4.955, 3.911, 4.804)], 'hull')
        wedge(m, 'aileron_' + S_, [(side * 4.967, 3.911, 4.80), (side * 6.36, 4.134, 4.55)], 'hull')
        # the movable root extension
        rows = np.linspace(0, 1, 5 if fine else 2)
        a, b = np.array(A_) * 1., np.array(B_) * 1.
        c1, d1 = np.array(C_) + (0, .010), np.array(D_) + (0, .010)
        sheet = []
        for v in rows:
            front, back = mix(a, b, v), mix(d1, c1, v)
            back_top, back_low, front_y = float(upper(back[1] + .012, back[0] * .985)), float(lower(back[1] + .012, back[0] * .985)), float(mix(2.40, 2.33, v))
            front[0] -= .004
            back[0] -= .004 * (1 - v)
            k = np.array([0, .12, .45, 1, 1, .45, .12])
            t = np.array([0, .34, .74, 1, -1, -.74, -.34])
            y = np.where(t >= 0, front_y + (back_top - front_y) * t, front_y - (front_y - back_low) * -t)
            sheet.append(np.stack([side * mix(front[0], back[0], k), y, mix(front[1], back[1], k)], 1))
        m.loft('levcon_' + S_, sheet, 'hull', caps='ab')
        # boom that carries fin and tailplane
        zz = np.array([2.42, 2.75, 3.3, 4.3, 5.3, 6.3, 7.1, 7.81]) if fine else np.array([2.42, 4.3, 6.3, 7.81])
        cx, half = curve(zz, (2.42, 2.36), (3.3, 2.42), (5.3, 2.42), (6.3, 2.44), (7.81, 2.494)), curve(zz, (2.42, .09), (2.75, .19), (3.3, .26), (4.3, .29), (5.3, .27), (6.3, .19), (7.1, .10), (7.81, .012))
        top, low = curve(zz, (2.42, 2.57), (2.75, 2.66), (3.3, 2.735), (4.3, 2.80), (5.3, 2.79), (6.3, 2.66), (7.1, 2.47), (7.81, 2.30)), curve(zz, (2.42, 2.45), (3.3, 2.24), (4.3, 2.10), (5.3, 2.07), (6.3, 2.12), (7.1, 2.19), (7.81, 2.27))
        m.loft('body', [np.stack([*(lambda x, y: (side * (cx[i] + x), y))(*f.oval(n(12), half[i], top[i], low[i], mix(top[i], low[i], .55), .9, .9)), np.full(n(12), zz[i])], 1) for i in range(len(zz))], 'hull', caps='ab')
        # all-moving tailplane and fin
        panel(m, 'stab_' + S_, [(side * x, a, b) for x, a, b in ((2.52, 7.72, 7.80), (2.66, 5.90, 7.775), (2.80, 4.15, 7.75), (3.10, 4.25, 7.695), (4.0, 5.305, 7.535), (4.807, 6.257, 7.391), (5.045, 6.538, 6.95))], (.012, .070, .075, .072, .052, .034, .012), 2.285, 'hull', 7 if fine else 3, 'ab')
        fin(m, side, fine)
        # fairing of the bay for the short missile, under the root of the wing
        zz = np.array([-3.15, -2.5, -1.4, -.2, 1.0, 1.95]) if fine else np.array([-3.15, -1, 1.95])
        deep, half = curve(zz, (-3.15, .02), (-2.5, .13), (-1.4, .22), (-.2, .235), (1.0, .16), (1.95, .02)), curve(zz, (-3.15, .04), (-2.5, .20), (-1.4, .33), (-.2, .35), (1.0, .27), (1.95, .04))
        mid, edge = curve(zz, (-3.15, 2.45), (-1.4, 2.66), (1.95, 2.72)), np.interp(zz, (-3.15, -2.5, -1.4), (.075, .04, 0))
        outer = np.array([[(side * (mid[i] + half[i] * a), 2.29 + edge[i] * (1 - b) - (deep[i] + .075) * b, zz[i]) for a, b in ((1.02, 0), (.55, .55), (.12, 1))] for i in range(len(zz))])
        inner_ = np.array([[(side * (mid[i] + half[i] * a), 2.29 + edge[i] * (1 - b) - (deep[i] + .075) * b, zz[i]) for a, b in ((.12, 1), (-.5, .62), (-1.05, 0))] for i in range(len(zz))])
        grid = lambda r: np.stack([r[:-1, :-1], r[1:, :-1], r[1:, 1:], r[:-1, 1:]], 2).reshape(-1, 4, 3)
        m.add('side_' + S_ if fine else 'body', grid(outer), 'hull', towards=(side, -1, 0))
        if fine:
            # the insides; both sheets of a plate are folded along the same diagonal, so that they never cross
            within = lambda r, x, y: r + np.stack([side * np.clip(half * .05 * np.sign(x), -abs(x), abs(x)), np.full(len(zz), y), 0 * zz], 1)[:, None]
            liner, wall = within(outer, -.012, .012), within(inner_, .006, .010)
            m.add('side_' + S_, np.roll(grid(liner), -1, 1), 'primer', towards=(-side, 1, 0))
            border(m, 'side_' + S_, outer, liner)
            m.add('body', np.roll(grid(wall), -1, 1), 'primer', towards=(side, 1, 0))
            border(m, 'body', inner_, wall)
        m.add('body', grid(inner_), 'hull', towards=(-side, -1, 0))
        for i, d in ((0, -1), (-1, 1)): m.lid('body', np.concatenate([outer[i], inner_[i][1:], outer[i][:1]]), (0, 0, d), 'hull')
        m.tube('light_' + S_, [(side * 7.045, WING, 3.30), (side * 7.07, WING, 3.55), (side * 7.05, WING, 3.85)], (.015, .035, .015), 6, 'red' if side < 0 else 'green')
        if fine: leg(m, side, S_)
    if fine:
        a = np.linspace(-1, 1, 9) * (float(canopy_half(OPEN[1])) - .02)
        m.lid('body', np.stack([np.r_[a, a[-1], a[0], a[0]], np.r_[upper(OPEN[1], np.abs(a)), 2.4, 2.4, upper(OPEN[1], abs(a[0]))], np.full(12, OPEN[1] - .001)], 1), (0, 0, -1), 'frame')
        roof(m)
        bays(m)
        details(m)
    else:
        m.loft('body', [ring(a, np.linspace(0, math.pi, 7)) for a in (-8.86, -8.2, -7.4, -6.6, -5.7)], 'glass', closed=False)
    return m


def canopy_half(z): return curve(z, (-11.5, 0), (-8.86, .03), (-8.7, .17), (-8.45, .29), (-8.1, .405), (-7.5, .500), (-7, .535), (-6.4, .53), (-5.95, .49), (REAR, .44), (6.2, 0))


def nacelle(m, side, fine, n):
    """Intake with a slanted mouth, the housing of the engine, its bare metal end and the nozzle."""
    z = np.array([-3.60, -3.2, -2.6, -1.8, -.8, .4, 1.8, 3.0, 3.44]) if fine else np.array([-3.60, -1.8, 1.0, 3.44])
    # corners: inside below, outside below, outside above, inside above; the last two are hidden in the body
    p = lambda *v: curve(z, *zip((-3.6, -1.8, .4, 3.44), v))
    corner = [(p(.74, .74, .76, .86), p(1.36, 1.30, 1.36, 1.56)), (p(1.70, 1.70, 1.76, 1.96), p(1.36, 1.29, 1.35, 1.58)), (p(2.13, 2.15, 2.15, 2.12), p(2.30, 2.30, 2.32, 2.34)), (p(.70, .70, .72, .82), p(2.32, 2.32, 2.32, 2.34))]
    k = np.array([.0, .10, .24, .5, .76, .90]) if fine else np.array([.0, .24, .76])
    rings = []
    for i in range(len(z)):
        q = np.array([(a[i], b[i]) for a, b in corner])
        r = []
        for j in range(4):
            a, b, c = q[j - 1], q[j], q[(j + 1) % 4]
            soft = (.10, .17, .06, .06)[j] * (1 + .9 * smooth(1, 3.44, z[i]))
            d0, d1 = (a - b) / np.linalg.norm(a - b), (c - b) / np.linalg.norm(c - b)
            for t in (np.linspace(0, 1, 5) if fine else (0, 1)): r.append((1 - t) ** 2 * (b + d0 * soft) + 2 * t * (1 - t) * b + t * t * (b + d1 * soft))
            r.append((b + c) / 2)
        r = np.array(r)
        rake = float(np.interp(z[i], (-3.6, -1.8), (1, 0)))
        # the mouth leans back from its upper inner corner
        back = (2.2 - r[:, 1]) * 1.42 + np.clip(r[:, 0] - 1.0, 0, None) * .28 + np.clip(1.5 - r[:, 1], 0, None) * 1.2
        rings.append(np.stack([side * r[:, 0], r[:, 1], z[i] + rake * back], 1))
    # the roof of the housing is hidden in the body
    q = np.asarray(rings)
    q = np.concatenate([q, q[:, :1]], 1)
    q = np.stack([q[:-1, :-1], q[1:, :-1], q[1:, 1:], q[:-1, 1:]], 2).reshape(-1, 4, 3)
    up = np.cross(q[:, 2] - q[:, 0], q[:, 3] - q[:, 1])
    middle = np.array([side * 1.42, 1.8, 0])
    up *= np.sign((up * (q.mean(1) - middle) * (1, 1, 0)).sum(1, keepdims=True))
    hidden = (up[:, 1] > .5 * np.linalg.norm(up, axis=1)) & (q[..., 1].mean(1) > 2.0)
    m.add('body', q[~hidden], 'hull')
    if fine:
        lip = np.array(rings[0])
        c = lip.mean(0)
        duct = [c + (lip - c) * (g, g, 1) + (0, 0, d) for g, d in ((1, 0), (.955, .05), (.90, 1.1), (.80, 2.6))]
        m.loft('body', duct[:2], 'lip', inside=True)
        m.loft('body', duct[1:3], 'duct', inside=True)
        m.loft('body', duct[2:], 'dark', inside=True)
        m.lid('body', np.concatenate([duct[3], duct[3][:1]]), (0, 0, -1), 'dark')
    else: m.lid('body', np.concatenate([rings[0], rings[0][:1]]), (0, 0, -1), 'dark')
    m.lid('body', np.concatenate([rings[-1], rings[-1][:1]]), (0, 0, 1), 'frame')
    # bare metal around the engine
    k = n(28)
    t = np.arange(k) * 2 * math.pi / k
    circle = lambda r, zz, dy=0.: np.stack([side * ENGINE[0] + r * np.cos(t), ENGINE[1] + dy + r * np.sin(t), np.full(k, zz)], 1)
    m.loft('body', [circle(*q) for q in ((.665, 3.30), (.665, 4.6), (.645, 5.6), (.625, 6.24))], 'tube')
    name = 'nozzle_' + ('L' if side < 0 else 'R')
    m.loft('body', [circle(*q) for q in ((.625, 6.24), (.50, 6.24))], 'dark', towards=(0, 0, 1))
    m.loft(name, [circle(*q) for q in ((.600, 6.16), (.605, 6.32), (.560, 6.70), (.405, 7.24))], 'pipe')
    m.loft(name, [circle(*q) for q in ((.405, 7.24), (.365, 7.22))], 'dark', towards=(0, 0, 1))
    m.loft(name, [circle(*q) for q in ((.365, 7.22), (.40, 6.75), (.47, 6.2))], 'inside', inside=True)
    m.lid(name, np.concatenate([circle(.47, 6.2), circle(.47, 6.2)[:1]]), (0, 0, 1), 'burner')


def fin(m, side, fine):
    root = np.array([side * FIN_ROOT[0], FIN_ROOT[1], 0])
    up, out = np.array([side * math.sin(CANT), math.cos(CANT), 0]), np.array([side * math.cos(CANT), -math.sin(CANT), 0])
    c, h = airfoil(8 if fine else 3)
    rings = []
    for s in ((0, .06, .7, 1.4, FIN_SPAN - .03, FIN_SPAN) if fine else (0, FIN_SPAN)):
        z0, z1 = fin_z(s)
        rings.append(root + up * s + np.outer(h, out) * fin_t(s) + np.outer(z0 + c * (z1 - z0), (0, 0, 1)))
    m.loft('fin_' + ('L' if side < 0 else 'R'), rings, ('fin', side, root, up, out), caps='ab')


def fin_z(s): return mix(3.30, 5.07, s / FIN_SPAN), mix(6.30, 5.716, s / FIN_SPAN)
def fin_t(s): return np.interp(s, (0, FIN_SPAN - .03, FIN_SPAN), (.085, .028, .012))


def leg(m, side, S_):
    """Main leg with one large wheel, folds forward; and the door of its well."""
    g = 'gear_' + S_
    m.tube(g, [(side * 2.22, 2.12, .62), (side * 2.42, 1.05, .70)], (.095, .085), 10, 'leg')
    m.tube(g, [(side * 2.40, 1.2, .69), (side * 2.47, .50, .70)], (.058, .058), 10, 'metal')
    m.tube(g, [(side * 2.10, 2.05, -.35), (side * 2.40, 1.12, .62)], (.045, .045), 6, 'leg')
    m.tube(g, [(side * 2.47, .52, .70), (side * 2.60, .52, .70)], (.075, .075), 8, 'metal')
    f.wheel(m, g, side * 2.66, .52, .70, .52, .165)
    m.box(g, (side * 2.53, 1.62, .72), (.035, .82, .62), 'door')
    # large door, hinged under the wing
    d = np.array([(0, -1.05), (0, 1.62), (-.52, 1.30), (-.62, .75), (-.55, -.45)])
    q = np.array([(side * 2.86, 2.16 + a, z) for a, z in d])
    q = np.concatenate([q, q[:1]])
    for t, island in ((.012, 'hull'), (-.012, 'primer')): m.lid('well_' + S_, q + (side * t, 0, 0), (side * t, 0, 0), island)
    m.add('well_' + S_, np.stack([q[:-1] - (.012, 0, 0), q[1:] - (.012, 0, 0), q[1:] + (.012, 0, 0), q[:-1] + (.012, 0, 0)], 1), 'frame')


def bays(m):
    """The insides of the two weapon bays and their doors."""
    for i, (a, b) in enumerate(BAYS):
        zz = np.linspace(a, b, 7)
        low, roof_ = lower(zz, DOOR) + .003, 2.60
        for side in (-1, 1):
            wall = np.array([[(side * DOOR, y, z) for y in (l, mix(l, roof_, .5), roof_)] for z, l in zip(zz, low)])
            at = np.array([[(BAY[0] + (z - a) / (b - a) * BAY[2], BAY[1] + 4 + k * 40) for k in (1, .5, 0)] for z in zz])
            m.place('body', wall, at, (-side, 0, 0))
            # the doors follow the belly
            xs, long = np.array([.0005, DOOR * .5, DOOR + .012]), np.linspace(a - .010, b + .010, 7)
            skin = np.array([[(side * x, float(lower(z, x)) - .004, z) for x in xs] for z in long])
            cells = lambda r: np.stack([r[:-1, :-1], r[1:, :-1], r[1:, 1:], r[:-1, 1:]], 2).reshape(-1, 4, 3)
            m.add('bay%d_%s' % (i, 'L' if side < 0 else 'R'), cells(skin), 'hull', towards=(0, -1, 0))
            at = np.array([[(BAY[0] + (z - a) / (b - a) * BAY[2], BAY[1] + 96 + x / DOOR * 48) for x in xs] for z in zz])
            m.place('bay%d_%s' % (i, 'L' if side < 0 else 'R'), skin + (0, .022, 0), at, (0, 1, 0))
            border(m, 'bay%d_%s' % (i, 'L' if side < 0 else 'R'), skin, skin + (0, .022, 0))
        top = np.array([[(x, roof_, z) for x in (-DOOR, 0, DOOR)] for z in zz])
        at = np.array([[(BAY[0] + (z - a) / (b - a) * BAY[2], BAY[1] + 46 + k * 44) for k in (0, .5, 1)] for z in zz])
        m.place('body', top, at, (0, -1, 0))
        for z, d in ((a, 1), (b, -1)): m.add('body', [[(x, lower(z, abs(x)) + .003, z), (x + DOOR, lower(z, abs(x + DOOR)) + .003, z), (x + DOOR, roof_, z), (x, roof_, z)] for x in (-DOOR, 0)], 'primer', towards=(0, 0, d))


def ball(m, part, centre, r, island, n=10, flat=1.):
    a, b = np.linspace(0, math.pi, n // 2 + 2), np.arange(n) * 2 * math.pi / n
    m.loft(part, [np.array(centre) + r * np.stack([np.sin(k) * np.cos(b), np.sin(k) * np.sin(b), np.full(n, flat * math.cos(k))], 1) for k in a], island)


def details(m):
    # the eye in front of the windscreen, on the right side, with its fairing
    ball(m, 'body', (.165, 3.015, -9.02), .125, 'eye', 18)
    m.tube('body', [(.165, 2.985, -9.06), (.165, 3.01, -8.92), (.165, 3.045, -8.62)], (.10, .125, .05), 16, 'hood')
    # sensors along the edge of the nose
    for side in (-1, 1):
        for z, h in ((-9.75, .10), (-9.28, .16)):
            x, y = side * float(side_of(z)) * .93, float(upper(z, side_of(z) * .93))
            m.tube('body', [(x, y, z), (x + side * h, y + .02, z - .03)], (.018, .010), 5, 'metal')
            m.tube('body', [(x + side * h, y + .02, z + .03), (x + side * h, y + .02, z - .14)], (.011, .006), 5, 'metal')
        # small scoops at the front of the booms
        m.box('body', (side * 2.36, 2.515, 2.40), (.13, .075, .03), 'dark')
        for z in (4.3, 4.62): m.tube('body', [(side * 3.35 + side * (z - 4.3) * 2.2, WING, float(trailing(3.4 + (z - 4.3) * 2.2)) - .01), (side * 3.35 + side * (z - 4.3) * 2.2, WING, float(trailing(3.4 + (z - 4.3) * 2.2)) + .02)], (.004, .003), 4, 'metal')
    # round window of the sensor behind the cockpit
    m.tube('body', [(.0, 3.30, -4.95), (.0, 3.372, -4.95), (.0, 3.392, -4.95)], (.125, .125, .085), 14, 'eye')
    # nose leg: two wheels behind a mudguard, folds back
    g = 'gear_nose'
    m.tube(g, [(0, 1.95, -5.16), (0, .82, -5.24)], (.078, .072), 10, 'leg')
    m.tube(g, [(0, .95, -5.23), (0, .30, -5.25)], (.046, .046), 8, 'metal')
    m.tube(g, [(0, 1.75, -4.45), (0, .98, -5.18)], (.036, .036), 6, 'leg')
    for x in (-.155, .155): f.wheel(m, g, x, .31, -5.25, .31, .085)
    m.box(g, (0, .40, -4.88), (.50, .22, .02), 'door')
    for x in (-.07, .07): m.box(g, (x, 1.12, -5.34), (.10, .10, .06), 'white')
    # its well, and the two doors under it
    zz, cells = np.linspace(-5.56, -3.84, 6), lambda r: np.stack([r[:-1, :-1], r[1:, :-1], r[1:, 1:], r[:-1, 1:]], 2).reshape(-1, 4, 3)
    under = lambda xs, deep: np.array([[(x, float(lower(z, abs(x))) - deep, z) for x in xs] for z in zz])
    m.add('pit', cells(under((-.27, 0, .27), .004)), 'dark', towards=(0, -1, 0))
    for side in (-1, 1):
        skin = under((side * .0005, side * .14, side * .284), .008)
        name = 'hatch_' + ('L' if side < 0 else 'R')
        m.add(name, cells(skin), 'hull', towards=(0, -1, 0))
        m.add(name, cells(skin + (0, .022, 0)), 'primer', towards=(0, 1, 0))
        border(m, name, skin, skin + (0, .022, 0))
    marks(m)


def marks(m):
    """The number on the nose and the name on the fins, a hair above the paint."""
    for side in (-1, 1):
        zz, k = np.linspace(-5.35, -4.20, 7), np.linspace(.30, .74, 6)
        p = np.array([[(side * side_wide(z, a), 0, z) for a in k] for z in zz])
        p[..., 1] = [[float(upper(z, side_wide(z, a))) + .010 for a in k] for z in zz]
        p[..., 0] += side * .006
        u, v = np.linspace(0, 1, 7) if side < 0 else np.linspace(1, 0, 7), np.linspace(0, 1, 6)
        at = np.array([[(NUMBER[0] + 2 + a * (NUMBER[2] - 4), NUMBER[1] + 2 + b * (NUMBER[3] - 4)) for b in v] for a in u])
        m.place('marks', p, at, (side, .8, 0))
        root = np.array([side * FIN_ROOT[0], FIN_ROOT[1], 0])
        up, out = np.array([side * math.sin(CANT), math.cos(CANT), 0]), np.array([side * math.cos(CANT), -math.sin(CANT), 0])
        zz, ss = np.linspace(4.65, 5.75, 4), np.array([.24, .43])
        half = lambda z, s: fin_t(s) * np.interp((z - fin_z(s)[0]) / (fin_z(s)[1] - fin_z(s)[0]), f.CHORD, f.THICK)
        p = np.array([[root + up * s + out * (half(z, s) + .010) + (0, 0, z) for s in ss] for z in zz])
        u = np.linspace(0, 1, 4) if side < 0 else np.linspace(1, 0, 4)
        at = np.array([[(NAME[0] + 1 + a * (NAME[2] - 2), NAME[1] + 1 + b * (NAME[3] - 2)) for b in (1, 0)] for a in u])
        m.place('marks', p, at, out)


def side_wide(z, a): return float(np.interp(a, (0, 1), (.30, 1.04)))


# ---- places on the texture ---------------------------------------------------------------------------------------------------------------

def place(q, island):
    """Pixels of the four corners."""
    if isinstance(island, tuple) and island[0] == 'at': return island[1]
    n = np.cross(q[2] - q[0], q[3] - q[1])
    if isinstance(island, tuple):
        _, side, root, up, out = island
        o = FIN[side, 1 if n @ out > 0 else -1]
        return np.stack([o[0] + 8 + (q[:, 2] - 3.28) * S, o[1] + 8 + (FIN_SPAN + .03 - (q - root) @ up) * S], 1)
    if island == 'hull':
        n /= np.linalg.norm(n) + 1e-9
        if abs(n[1]) > .50 or abs(n[1]) > abs(n[0]):
            o = TOP if n[1] > 0 else BOTTOM
            return np.stack([o[0] + (q[:, 2] - Z0) * S, o[1] + (q[:, 0] - X0) * S], 1)
        o = RIGHT if n[0] > 0 else LEFT
        return np.stack([o[0] + (YT - q[:, 1]) * S, o[1] + (q[:, 2] - Z0) * S], 1)
    if island in ('tube', 'pipe', 'inside'):
        x, y, w, h = dict(tube=TUBE, pipe=PIPE, inside=INSIDE)[island]
        c = math.copysign(ENGINE[0], q[:, 0].mean())
        t = np.arctan2(q[:, 1] - ENGINE[1], q[:, 0] - c) / (2 * math.pi) % 1
        if t.max() - t.min() > .5: t = np.where(t < .5, t + 1, t)
        a, b = dict(tube=(3.30, 6.24), pipe=(6.16, 7.24), inside=(6.2, 7.22))[island]
        return np.stack([x + t / 1.05 * w, y + np.clip((q[:, 2] - a) / (b - a), 0, 1) * (h - 1)], 1)
    if island == 'burner': return np.array(SWATCH['burner']) + 20 + (q[:, :2] - (math.copysign(ENGINE[0], q[:, 0].mean()), ENGINE[1])) * 36
    o, d = SWATCH[island], np.abs(n)
    if island == 'mirror' and np.argmax(d) == 2: return np.array(o) + 2 + np.stack([(q[:, 0] - q[:, 0].min()) / np.ptp(q[:, 0]), (q[:, 1].max() - q[:, 1]) / np.ptp(q[:, 1])], 1) * 41
    keep = [a for a in range(3) if a != int(np.argmax(d))]
    return np.array(o) + 5 + np.clip((q[:, keep] - q[:, keep].min(0)) * 24, 0, 30)


# ---- paint -------------------------------------------------------------------------------------------------------------------------------------

LIGHT, DARK, BELLY, SHADE = (.835, .82, .765), (.268, .338, .366), (.70, .695, .67), (.335, .352, .398)
CONE, GREY, TIP = (.79, .79, .745), (.555, .578, .575), (.70, .715, .70)


def cells(a, b, seed, long=.31, wide=.148):
    """Middle of the rectangle in which a point lies, and two random numbers for it. The rows are shifted against each other. @param a: along the aircraft"""
    rng = np.random.default_rng(seed)
    row = np.floor(b / wide).astype(int)
    shift = rng.random(512)[row % 512]
    col = np.floor(a / long + shift).astype(int)
    one = rng.normal(0, 1, (512, 512))
    return (col + .5 - shift) * long, (row + .5) * wide, one[row % 512, col % 512], one[row // 2 % 512, (col // 2 + 71) % 512]


def dark_above(z, x):
    """Metres inside the dark part of the camouflage, seen from above."""
    x = np.abs(x)
    c = np.interp(z, (-9.75, -9.5, -9, -8, -6.5, -5, -4, -3, -2, -1, 0, 1, 2, 3, 3.6, 4.4, 4.7, 5.4, 6.4, 7.1, 7.6), (-2, -.1, .30, .50, .66, .82, 1.0, 1.3, 1.7, 2.2, 2.9, 3.8, 4.7, 5.5, 5.9, 5.9, 3.3, 3.1, 2.7, 1.2, -1))
    return c - x


def dark_below(z, x):
    x = np.abs(x)
    c = np.interp(z, (-9.5, -9.1, -7, -5, -4, -3.3, -2.4, -1.5, -.5, .5, 1.5, 2.5, 3.4, 4.2, 4.6, 6.2, 7.0, 7.5), (-1, .10, .36, .52, .72, .85, 1.3, 1.9, 2.5, 3.2, 3.9, 4.7, 5.3, 5.4, 3.4, 2.9, 1.4, -1))
    return c - x


def beside(z, y):
    """The same for the flanks: nose, intakes and tail."""
    front = np.where(y > 2.3, (y - np.interp(z, (-9.6, -8.5, -7, -5, -4), (2.75, 2.70, 2.74, 2.60, 2.50))) * 1.5, 1.86 - y)
    front = np.where(z < -9.5, -1, front)
    housing = np.interp(z, (-3.4, -2.2, -1.2, 0), (-1.0, -.35, .15, 1.0))
    return np.where(z < -3.6, front, np.where(z < 7.4, housing, 7.4 - z))


def on_fin(z, s): return .82 - np.hypot((z - mix(4.95, 5.35, s / 2)) * .95, (s - .86) * 1.0)


def camouflage(points):
    """Colours for all pixels of the hull and the fins."""
    out = np.zeros((H, W, 3), np.float32)
    def area(x0, y0, x1, y1): return slice(y0, y1), slice(x0, x1)
    def put(where, field, a, b, seed, light, dark, rough=.34):
        za, xb, r1, r2 = cells(a, b, seed)
        out[where] = np.where((field(za, xb) + rough * (.62 * r1 + .55 * r2) > 0)[..., None], np.array(dark, np.float32), np.array(light, np.float32))
    w = area(0, 0, 1428, 1016); p = points[w]; put(w, dark_above, p[..., 2], p[..., 0], 11, LIGHT, DARK)
    w = area(0, 1016, 1428, H); p = points[w]; put(w, dark_below, p[..., 2], p[..., 0], 12, BELLY, SHADE)
    for k, x in ((13, 1428), (14, 1616)):
        w = area(x, 0, x + (188 if k == 13 else 192), 1440); p = points[w]
        put(w, beside, p[..., 2], p[..., 1], k, LIGHT, DARK, .24)
        low = p[..., 1] < 2.3
        under = np.zeros_like(p); za, yb, r1, r2 = cells(p[..., 2], p[..., 1], k)
        under[:] = np.where((beside(za, yb) + .24 * (.62 * r1 + .55 * r2) > 0)[..., None], np.array(SHADE), np.array(BELLY))
        out[w] = np.where(low[..., None], under, out[w])
    for (side, face), o in FIN.items():
        w = area(o[0], o[1], W, o[1] + 228); yy, xx = np.mgrid[0:228, 0:W - o[0]]
        put(w, on_fin, (xx - 8) / S + 3.28, FIN_SPAN + .03 - (yy - 8) / S, 20 + side + 3 * face, LIGHT, DARK, .40)
    return out


def above(c, below):
    """What is drawn over the camouflage in the plan views: along the aircraft and to the right, in metres."""
    grey, tip = (GREY, TIP) if not below else (tuple(v * .94 for v in GREY), tuple(v * .96 for v in TIP))
    poly(c, [(-11.7, -1), (-9.72, -1), (-9.72, 1), (-11.7, 1)], CONE)
    line(c, [(-9.72, -1), (-9.72, 1)], .02, alpha=.55)
    poly(c, [(8.7, -1), (7.62, -1), (7.62, 1), (8.7, 1)], CONE)
    for s in (-1, 1):
        # root extension, leading edges, wing tips
        poly(c, [(A_[1] - .02, s * A_[0]), (B_[1] - .02, s * (B_[0] + .01)), (C_[1], s * (C_[0] + .01)), (D_[1], s * D_[0])], grey)
        poly(c, [(leading(3.12) - .02, s * 3.12), (2.32, s * 6.35), (2.95, s * 6.35), (-.755, s * 3.12)], grey)
        poly(c, [(2.60, s * 6.62), (3.05, s * 7.2), (4.2, s * 7.2), (4.45, s * 6.62)], tip)
        for a in ([(A_[1], s * A_[0]), (B_[1], s * B_[0]), (C_[1], s * C_[0]), (D_[1], s * D_[0]), (A_[1], s * A_[0])], [(-.755, s * 3.14), (2.95, s * 6.35), (2.32, s * 6.35)], [(2.62, s * 6.62), (4.4, s * 6.62)]): line(c, a, .025)
        line(c, [(-1.379, s * 3.14), (4.05, s * 3.14)], .024)
        line(c, [(4.237, s * 3.14), (3.909, s * 4.961), (4.137, s * 6.364)], .03)
        # panels and hatches of the wing
        for k in (.35, .62, .84): line(c, [(mix(-.755, 4.237, k), s * 3.2), (mix(2.0, 3.92, k), s * 4.96), (mix(2.95, 4.13, k), s * 6.3)], .014, alpha=.38)
        for x in (3.9, 4.75, 5.6): line(c, [(leading(x) + .66, s * x), (hinge(x), s * x)], .014, alpha=.38)
        for z, x, a, b in ((.9, 3.55, .42, .22), (2.3, 4.3, .36, .20), (3.0, 5.2, .30, .18), (1.9, 3.5, .5, .24), (3.3, 5.95, .26, .16)): c.rectangle(z, s * x - b / 2, a, b); c.set_source_rgba(.10, .13, .16, .42); c.set_line_width(.014); c.stroke()
        # tailplane
        line(c, [(4.6, s * 3.0), (6.62, s * 4.75)], .014, alpha=.4); line(c, [(7.28, s * 3.0), (6.98, s * 4.7)], .014, alpha=.4); line(c, [(5.5, s * 3.0), (7.55, s * 3.0)], .014, alpha=.35)
    for z in (-8.9, -5.62, -4.5, -3.05, -1.55, -.2, 1.15, 2.5, 3.44):
        w = float(min(side_of(z), 3.0 if z > -2.8 else 2.4))
        line(c, [(z, -w), (z, -.3 if z == -5.62 else w * -.0)], .016, alpha=.42); line(c, [(z, w * .0), (z, w)], .016, alpha=.42)
    if not below:
        for s in (-1, 1):
            line(c, [(-5.6, s * .62), (-3.0, s * .72), (3.4, s * .74)], .016, alpha=.45)
            line(c, [(-3.0, s * 2.1), (3.4, s * 2.05)], .016, alpha=.40)
            # openings for the auxiliary air and the heat exchangers
            for z, x, a, b in ((-2.35, 1.15, .34, .26), (-1.05, 1.55, .26, .16), (2.55, 1.18, .30, .14)): c.rectangle(z, s * x - b / 2, a, b); c.set_source_rgba(.10, .095, .085, .72); c.fill()
            for i in range(5): line(c, [(-2.32 + i * .07, s * 1.15 - .12), (-2.32 + i * .07, s * 1.15 + .12)], .018, (.42, .40, .36), .8)
        for z, a in ((-3.9, .5), (-1.2, .62), (.9, .55)): c.rectangle(z, -.24, a, .48); c.set_source_rgba(.10, .13, .16, .40); c.set_line_width(.014); c.stroke()
        c.arc(-4.95, 0, .19, 0, 7); c.set_source_rgb(.80, .81, .78); c.fill()
        # door of the brake parachute
        c.rectangle(6.62, -.21, .82, .42); c.set_source_rgba(.10, .13, .16, .55); c.set_line_width(.018); c.stroke()
    else:
        for a, b in BAYS:
            line(c, [(a, -DOOR), (b, -DOOR), (b, DOOR), (a, DOOR), (a, -DOOR)], .026, alpha=.75); line(c, [(a, 0), (b, 0)], .022, alpha=.75)
            for z in np.linspace(a, b, 6)[1:-1]: line(c, [(z, -DOOR), (z, DOOR)], .012, alpha=.32)
        line(c, [(-5.55, -.28), (-3.85, -.28), (-3.85, .28), (-5.55, .28), (-5.55, -.28)], .022, alpha=.7); line(c, [(-5.55, 0), (-3.85, 0)], .016, alpha=.6)
        for s in (-1, 1):
            # warning marks beside the intakes, grilles, doors of the main wheels
            for i in range(9): c.rectangle(-1.62 + i * .062, s * (1.05 + i * .072) - .03, .055, .06); c.set_source_rgba(*((.78, .12, .08) if i % 2 else (.88, .62, .10)), .92); c.fill()
            for i in range(4):
                for j in range(3): c.rectangle(-.72 + i * .11, s * (1.28 + j * .12) - .045, .085, .09); c.set_source_rgba(.13, .14, .15, .72); c.fill()
            line(c, [(-1.08, s * 2.86), (-.42, s * 2.12), (.75, s * 2.06), (1.62, s * 2.86), (-1.08, s * 2.86)], .024, alpha=.65)
            line(c, [(-3.1, s * 2.68), (1.9, s * 2.72)], .016, alpha=.5)
            for z in (-.5, 1.5, 3.0): line(c, [(z, s * .85), (z, s * 1.95)], .014, alpha=.4)
    # traces of heat in front of the bare metal
    for s in (-1, 1): poly(c, [(3.1, s * 1.444 - .60), (3.46, s * 1.444 - .60), (3.46, s * 1.444 + .60), (3.1, s * 1.444 + .60)], (.22, .20, .18), .30)
    for s in (-1, 1): poly(c, [(3.46, s * .74), (6.3, s * .74), (6.3, s * 2.14), (3.46, s * 2.14)], (.30, .27, .235), .55)


def flank(c):
    """The side views: height below YT to the right, along the aircraft downwards."""
    poly(c, [(0, -11.7), (3, -11.7), (3, -9.72), (0, -9.72)], CONE)
    line(c, [(0, -9.72), (3, -9.72)], .02, alpha=.55)
    poly(c, [(0, 7.62), (3, 7.62), (3, 8.7), (0, 8.7)], CONE)
    for z in (-8.9, -7.55, -6.4, -5.62, -4.5, -3.05, -1.55, -.2, 1.15, 2.5, 3.44): line(c, [(.4, z), (2.6, z)], .016, alpha=.42)
    line(c, [(1.62, -9.6), (1.52, -5.6)], .014, alpha=.4)
    for z, y, a, b in ((-8.6, 1.10, .34, .30), (-7.9, 1.22, .5, .26), (-6.9, 1.16, .30, .26), (-6.2, 1.25, .42, .30), (-8.2, 1.72, .45, .26), (-6.6, 1.78, .55, .28)): c.rectangle(y, z, b, a); c.set_source_rgba(.10, .13, .16, .42); c.set_line_width(.014); c.stroke()
    # main wheel door
    line(c, [(1.75, -1.05), (2.32, -.45), (2.36, .75), (1.95, 1.62)], .022, alpha=.6)
    for i in range(7): c.rectangle(1.62 + i * .07, -2.85 + i * .16, .062, .10); c.set_source_rgba(*((.78, .12, .08) if i % 2 else (.88, .62, .10)), .9); c.fill()


def tail(c, outside):
    """A fin: along the aircraft to the right from z = 3.28, height downwards from the tip."""
    top = lambda s: FIN_SPAN + .03 - s
    poly(c, [(1.6, 0), (2.8, 0), (2.8, .30), (1.4, .30)], TIP)
    line(c, [(1.42, .30), (2.72, .30)], .02, alpha=.55)
    poly(c, [(fin_z(0)[0] - 3.34, top(0)), (fin_z(FIN_SPAN)[0] - 3.34, top(FIN_SPAN)), (fin_z(FIN_SPAN)[0] - 3.17, top(FIN_SPAN)), (fin_z(0)[0] - 3.12, top(0))], GREY)
    for k in (.38, .72): line(c, [(mix(*fin_z(0), k) - 3.28, top(.04)), (mix(*fin_z(1.75), k) - 3.28, top(1.75))], .014, alpha=.4)
    for s in (.62, 1.2): line(c, [(fin_z(s)[0] - 3.1, top(s)), (fin_z(s)[1] - 3.28, top(s))], .014, alpha=.4)


COLOURS = dict(dark=(.045, .05, .055), metal=(.40, .42, .44), tyre=(.065, .065, .07), leg=(.80, .81, .80), frame=(.20, .23, .25), glass=(.30, .255, .135), red=(1, .12, .10), green=(.10, 1, .35), white=(.95, .95, .93), door=(.66, .67, .65), lip=(.60, .60, .58), mirror=(.62, .74, .84),
               primer=(.70, .71, .68), duct=(.36, .37, .36), eye=(.60, .63, .60), burner=(.10, .08, .07), hood=(.46, .49, .49))


STROKES = {'5': f.LETTERS['5'], '7': [[(0, 0), (1, 0), (.38, 1.6)]], 'С': [[(1, .25), (.75, 0), (.25, 0), (0, .25), (0, 1.35), (.25, 1.6), (.75, 1.6), (1, 1.35)]], 'у': [[(.05, .55), (.5, 1.25)], [(.95, .55), (.40, 1.75), (.15, 1.75)]], '-': f.LETTERS['-']}


def paint(points):
    base = camouflage(points)
    s = cairo.ImageSurface.create_for_data(bytearray(np.concatenate([(base[..., ::-1] * 255).astype(np.uint8), np.full((H, W, 1), 255, np.uint8)], -1).tobytes()), cairo.FORMAT_ARGB32, W, H)
    def island(o, w, h, move, draw, *arguments):
        c = cairo.Context(s)
        c.rectangle(o[0] - 6, o[1] - 6, w, h)
        c.clip()
        c.translate(*o)
        c.scale(S, S)
        c.translate(*move)
        draw(c, *arguments)
    island(TOP, 1426, 1012, (-Z0, -X0), above, False)
    island(BOTTOM, 1426, 1012, (-Z0, -X0), above, True)
    for o in (LEFT, RIGHT): island(o, 186, 1436, (0, -Z0), flank)
    for (side, face), o in FIN.items(): island(o, 236, 228, (8 / S, 8 / S), tail, face > 0)
    c = cairo.Context(s)
    rng = np.random.default_rng(9)
    # bare titanium around the engines: a corrugated front, smooth plates behind, browned and blued by the heat
    x, y, w, h = TUBE
    for j in range(h):
        k = j / h
        warm = np.array([np.interp(k, (0, .3, .5, .56, .62, .8, 1), v) for v in ((.50, .46, .41, .33, .43, .36, .30), (.42, .385, .34, .325, .37, .31, .265), (.325, .30, .265, .36, .30, .26, .23))])
        if k < .5: warm = warm * (1 + .20 * math.sin(j * 2 * math.pi / 8))
        c.rectangle(x - 6, y + j, w + 12, 1.02); c.set_source_rgb(*warm); c.fill()
    for i in range(9): c.rectangle(x + i * w / 8 - w / 16 + rng.random() * 8, y, w / 11 * (.5 + rng.random()), h); c.set_source_rgba(*((.10, .08, .06) if i % 2 else (.80, .72, .60)), .10); c.fill()
    for j in (.50, .57, .74, .90): c.rectangle(x - 6, y + j * h - .8, w + 12, 1.6); c.set_source_rgba(.09, .075, .06, .75); c.fill()
    for i in range(14): c.rectangle(x + i * w / 14, y + h * .5, 1, h * .5); c.set_source_rgba(.10, .085, .07, .45); c.fill()
    for i in (1, 5, 9, 12): c.arc(x + (i + .5) * w / 14, y + h * .655, 6, 0, 7); c.set_source_rgb(.60, .57, .52); c.fill_preserve(); c.set_source_rgb(.14, .12, .10); c.set_line_width(1.2); c.stroke()
    x, y, w, h = PIPE
    for i in range(24):
        for j in range(3):
            g = (.86 + .24 * rng.random()) * (1.05 - .14 * j)
            c.rectangle(x + i * w / 24, y + (0, 14, 48)[j], w / 24 + 1, (14, 34, h - 48)[j]); c.set_source_rgb(.36 * g, .325 * g, .29 * g); c.fill()
    for i in range(25): c.rectangle(x + i * w / 24 - .8, y, 1.6, h); c.set_source_rgb(.10, .09, .08); c.fill()
    for j in (14, 48): c.rectangle(x - 6, y + j - 1, w + 12, 2); c.set_source_rgb(.11, .10, .09); c.fill()
    x, y, w, h = INSIDE
    c.rectangle(x - 6, y - 4, w + 12, h + 8); c.set_source_rgb(.55, .52, .47); c.fill()
    for i in range(25): c.rectangle(x + i * w / 24 - .7, y, 1.4, h); c.set_source_rgb(.26, .24, .21); c.fill()
    # weapon bays: white paint, frames, pipes and cables; below it the inside of the doors
    x, y, w, h = BAY
    c.rectangle(x - 6, y - 6, w + 12, h + 12); c.set_source_rgb(.80, .81, .78); c.fill()
    for i in range(13): c.rectangle(x + i * w / 12 - 2, y - 4, 4, h + 8); c.set_source_rgb(.62, .63, .61); c.fill(); c.rectangle(x + i * w / 12 + 2, y - 4, 1.4, h + 8); c.set_source_rgb(.34, .35, .35); c.fill()
    for yy, colour, t in ((12, (.25, .26, .27), 3), (22, (.72, .34, .12), 2), (30, (.20, .21, .22), 2), (54, (.30, .31, .32), 3), (66, (.55, .56, .56), 5), (78, (.72, .34, .12), 2)): c.rectangle(x - 6, y + yy, w + 12, t); c.set_source_rgb(*colour); c.fill()
    for i in range(16): c.rectangle(x + 8 + rng.random() * (w - 40), y + 6 + rng.random() * 70, 10 + 14 * rng.random(), 7 + 6 * rng.random()); c.set_source_rgb(*(np.array((.34, .35, .36)) * (.8 + .5 * rng.random()))); c.fill()
    for i in range(3): c.rectangle(x + 40 + i * 110, y + 108, 34, 20); c.set_source_rgb(.72, .10, .08); c.fill()
    return f.pixels(s)


def main():
    f.W, f.H, f.S, f.place = W, H, S, place
    f.LOOSE = ('gear', 'glass', 'canopy', 'marks', 'well', 'side', 'bay', 'pit', 'hatch')
    f.LETTERS = STROKES
    near, far = build(1), build(.45)
    f.write(near, 'su57.obj')
    f.write(far, 'su57_far.obj')
    seen = f.surface(near)
    im, rng = paint(seen[0]), np.random.default_rng(5)
    noise = lambda w, h: cv2.resize(rng.normal(0, 1, (h, w)).astype(np.float32), (W, H), interpolation=cv2.INTER_CUBIC)
    im *= (1 + .022 * noise(64, 64) + .020 * noise(96, 900) + .012 * rng.normal(0, 1, (H, W)).astype(np.float32))[..., None]
    im *= (.44 + .56 * f.shadow(near, *seen))[..., None]
    for name, (x, y) in SWATCH.items(): im[y:y + 45, x:x + 45] = np.array(COLOURS[name]) * (1 + .02 * rng.normal(0, 1, (45, 45, 1)))
    im = np.clip(im * 255, 0, 255).astype(np.uint8)
    alpha = np.full((H, W, 1), 255, np.uint8)
    f.reflection(im, *SWATCH['mirror'], 45)
    x, y = SWATCH['glass']
    alpha[y:y + 45, x:x + 45] = 118
    im = np.concatenate([im, alpha], -1)
    x, y, w, h = NUMBER
    im[y - 4:y + h + 4, x - 4:x + w + 4] = (225, 226, 220, 0)
    im[y:y + h, x:x + w] = f.write_on('57', w, h, ((.34, (.90, .90, .87)), (.20, (.25, .32, .35))))
    x, y, w, h = NAME
    im[y - 4:y + h + 4, x - 4:x + w + 4] = (225, 226, 220, 0)
    im[y:y + h, x:x + w] = f.write_on('Су-57', w, h, ((.22, (.90, .90, .87)),))
    Image.fromarray(im).save(A + 'textures/entity/su57.png')
    # its shadow on the ground, 20 blocks wide and 26 long
    m = np.zeros((512, 512), np.uint8)
    for chunk in (c[0] for part, chunks in near.parts.items() if not part.startswith(('gear', 'marks', 'well', 'bay', 'side', 'pit', 'hatch')) for c in chunks):
        for q in chunk: cv2.fillConvexPoly(m, np.round(np.stack([(q[:, 0] + 10) / 20 * 512, (q[:, 2] + 13) / 26 * 512], 1) * 16).astype(np.int32), 255, cv2.LINE_AA, 4)
    m = cv2.resize(cv2.GaussianBlur(m, (0, 0), 6), (256, 256), interpolation=cv2.INTER_AREA)
    Image.fromarray(np.dstack([m * 0, m * 0, m * 0, m])).save(A + 'textures/effect/shadow_su57.png')
    # what shines by itself: the inside of the nozzles and the lights
    glow = np.zeros((H, W, 3), np.float32)
    x, y, w, h = INSIDE
    k = np.linspace(1, 0, h)[:, None, None] ** 1.5
    glow[y:y + h, x - 6:x + w + 6] = k * (1, .52, .20) + k ** 4 * (.0, .35, .65)
    x, y = SWATCH['burner']
    glow[y:y + 45, x:x + 45] = (1, .80, .55)
    for name, colour in (('red', (1, .14, .10)), ('green', (.12, 1, .35)), ('white', (1, 1, .95))): x, y = SWATCH[name]; glow[y:y + 45, x:x + 45] = colour
    Image.fromarray(np.concatenate([(glow.clip(0, 1) * 255).astype(np.uint8), alpha * 0 + 255], -1)).save(A + 'textures/entity/su57_e.png')


if __name__ == '__main__': main()
