"""The people of the story: a skin for each, 64 x 64, without eyes and mouth, because those move; and a file that says what their faces are like and what
stands out from the skin: hair, caps, headsets, pockets. The colours of all that lie in corners of the skin that no part of the body uses.

Usage: python3 tools/story/make_people.py [folder for a sheet that shows them all]
"""
import json, os, sys, zlib
import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '../../src/main/resources/assets/b2/textures/entity/person')
LOOKS = os.path.join(HERE, '../../src/main/resources/assets/b2/people')
# corners of a skin that are never seen: x, y, width, height; the first 8 x 8 pixels belong to the face
SPARE = [(24, 0, 8, 8), (32, 0, 8, 8), (56, 0, 8, 8), (56, 16, 8, 16), (56, 32, 8, 16), (36, 16, 4, 4), (40, 16, 4, 4), (52, 16, 4, 4), (12, 16, 4, 4), (0, 16, 4, 4), (36, 32, 4, 4), (40, 32, 4, 4), (52, 32, 4, 4), (12, 32, 4, 4), (0, 32, 4, 4), (12, 48, 4, 4), (0, 48, 4, 4), (28, 48, 4, 4), (44, 48, 4, 4), (60, 48, 4, 4)]

# corner of each side of a box in the picture; sides seen by somebody who looks at the front: r = his right, l = his left
def parts(slim):
    a = 3 if slim else 4
    return {
        'head': dict(top=(8, 0, 8, 8), bottom=(16, 0, 8, 8), r=(0, 8, 8, 8), f=(8, 8, 8, 8), l=(16, 8, 8, 8), b=(24, 8, 8, 8), over=(32, 0)),
        'body': dict(top=(20, 16, 8, 4), bottom=(28, 16, 8, 4), r=(16, 20, 4, 12), f=(20, 20, 8, 12), l=(28, 20, 4, 12), b=(32, 20, 8, 12), over=(0, 16)),
        'arm_r': dict(top=(44, 16, a, 4), bottom=(44 + a, 16, a, 4), r=(40, 20, 4, 12), f=(44, 20, a, 12), l=(44 + a, 20, 4, 12), b=(48 + a, 20, a, 12), over=(0, 16)),
        'arm_l': dict(top=(36, 48, a, 4), bottom=(36 + a, 48, a, 4), r=(32, 52, 4, 12), f=(36, 52, a, 12), l=(36 + a, 52, 4, 12), b=(40 + a, 52, a, 12), over=(16, 0)),
        'leg_r': dict(top=(4, 16, 4, 4), bottom=(8, 16, 4, 4), r=(0, 20, 4, 12), f=(4, 20, 4, 12), l=(8, 20, 4, 12), b=(12, 20, 4, 12), over=(0, 16)),
        'leg_l': dict(top=(20, 48, 4, 4), bottom=(24, 48, 4, 4), r=(16, 52, 4, 12), f=(20, 52, 4, 12), l=(24, 52, 4, 12), b=(28, 52, 4, 12), over=(-16, 0)),
    }


PILOTS = ('marek', 'oskar', 'nora', 'you', 'south')


def rgb(h): return np.array([int(h[i:i + 2], 16) for i in (1, 3, 5)], float)


class Skin:
    def __init__(self, name, slim, skin, hair, eye):
        self.p, self.slim, self.name = parts(slim), slim, name
        self.a = np.zeros((64, 64, 4))
        self.skin, self.hair, self.eye = rgb(skin), rgb(hair), rgb(eye)
        self.rng = np.random.default_rng(zlib.crc32(name.encode()))
        self.look, self.boxes, self.shelves, self.pilot, self.hurt = dict(slim=slim), [], [[x, y, w, h, 0, 0, 0] for x, y, w, h in SPARE], name in PILOTS, False
        self.used = {}

    def at(self, part, side, x, y, colour, over=False, k=1., alpha=255):
        """One pixel; x may be a range (from, to) and y as well, both including the end."""
        px, py, w, h = self.p[part][side]
        if over: px += self.p[part]['over'][0]; py += self.p[part]['over'][1]
        xs = range(x[0], x[1] + 1) if isinstance(x, tuple) else (x,)
        ys = range(y[0], y[1] + 1) if isinstance(y, tuple) else (y,)
        c = rgb(colour) if isinstance(colour, str) else np.asarray(colour, float)
        for j in ys:
            for i in xs:
                if 0 <= i < w and 0 <= j < h:
                    n = 1 + self.rng.normal(0, .022)
                    self.a[py + j, px + i] = [*np.clip(c * k * n, 0, 255), alpha]

    def cloth(self, part, colour, rows=None, over=False, sides='rflb', folds=.05, ends=True):
        """A piece of clothing around a part: darker towards the bottom and at the sides, with a few folds. rows: from, to."""
        rows = rows or (0, self.p[part]['f'][3] - 1)
        c = rgb(colour) if isinstance(colour, str) else np.asarray(colour, float)
        fold = self.rng.normal(0, folds, (4, 12, 8))
        for s, side in enumerate(sides):
            w = self.p[part][side][2]
            for y in range(rows[0], rows[1] + 1):
                for x in range(w):
                    edge = .93 if x in (0, w - 1) else 1.02
                    k = (1.06 - .012 * y) * edge * {'r': .95, 'l': .95, 'b': .93}.get(side, 1) * (1 + fold[s, y % 12, x % 8])
                    self.at(part, side, x, y, c, over, k)
        if ends and rows[0] == 0: self.at(part, 'top', (0, 7), (0, 7), c, over, 1.08)
        if ends and rows[1] >= self.p[part]['f'][3] - 1: self.at(part, 'bottom', (0, 7), (0, 7), c, over, .8)

    # ---- body --------------------------------------------------------------------------------------------------------------

    def nude(self):
        """Head, neck and hands."""
        for side in 'rflb':
            for y in range(8):
                for x in range(8):
                    self.at('head', side, x, y, self.skin, k=(1.03 - .008 * y) * (.94 if x in (0, 7) else 1) * {'b': .9, 'r': .96, 'l': .96}.get(side, 1))
        self.at('head', 'top', (0, 7), (0, 7), self.skin)
        self.at('head', 'bottom', (0, 7), (0, 7), self.skin, k=.8)
        for arm in ('arm_r', 'arm_l'): self.cloth(arm, self.skin, folds=.012)

    def face(self, brow=.75, lips=None, nose=.93, stubble=0., lashes=False, wide=False, **more):
        """Everything of a face that does not move, and the colours of what does."""
        f = lambda x, y, c, k=1.: self.at('head', 'f', x, y, c, k=k)
        for x in (1, 2, 5, 6): f(x, 3, self.skin, .955); f(x, 4, self.skin, .93); f(x, 5, self.skin, .99)
        f((3, 4), 4, self.skin, 1.03); f((3, 4), 5, self.skin, nose); f((2, 5), 7, self.skin, .96)
        if stubble:
            for y in (5, 6, 7):
                for x in range(8):
                    if (x, y) not in ((3, 5), (4, 5), (2, 5), (5, 5)): f(x, y, self.skin * (1 - stubble) + self.hair * stubble)
            for side in 'rl': self.at('head', side, (4, 7) if side == 'r' else (0, 3), (5, 7), self.skin * (1 - stubble) + self.hair * stubble)
        self.lips = rgb(lips) if isinstance(lips, str) else self.skin * np.array([.84, .64, .62])
        dots = [['#f4f2ee', self.eye, self.eye * .30, self.skin * .95, self.hair * .28 + 14, self.hair * brow, '#cfeeff'],
                ['#4a1518', '#f1ebdf', '#b5565a', self.lips * (1 - stubble * .3)]]
        for y, row in enumerate(dots):
            for x, c in enumerate(row): self.a[y, x] = [*np.clip(rgb(c) if isinstance(c, str) else c, 0, 255), 255]
        self.look['face'] = dict(dict(lashes=lashes, eye_h=1.62 if lashes else 1.42, eye_w=1.95 if lashes else 1.85, brow_h=.62 if wide else .40, brow_w=2.3 if wide else 2.1, mouth_w=2.2 if lashes else 2.5, lips=.15 if lashes else .10), **more)

    def box(self, on, at, size, colour, turn=None, sway=0, patch=(2, 2), noise=.05, over=None, when=None):
        """Something that stands out. on: the part it moves with, at: its middle when the person stands straight, x to his left, y up, z to the front."""
        w, h = patch
        key = (str(colour) if isinstance(colour, str) else tuple(np.round(np.asarray(colour, float), 1)), patch, noise, str(over))
        if key in self.used:
            u, v = self.used[key]
            return self.put(on, at, size, [u, v, w, h], turn, sway, when)
        for t in self.shelves:
            x, y, sw, sh, cx, cy, row = t
            if cx + w > sw: cx, cy, row = 0, cy + row, 0
            if cx + w <= sw and cy + h <= sh:
                t[4:] = [cx + w, cy, max(row, h)]; u, v = x + cx, y + cy
                break
        else: raise SystemExit(f'{self.name}: no room for another colour')
        c = rgb(colour) if isinstance(colour, str) else np.asarray(colour, float)
        for j in range(h):
            for i in range(w): self.a[v + j, u + i] = [*np.clip((rgb(over) if over and j == 0 else c) * (1.05 - .10 * j / max(1, h - 1) if h > 1 else 1) * (1 + self.rng.normal(0, noise)), 0, 255), 255]
        self.used[key] = (u, v)
        return self.put(on, at, size, [u, v, w, h], turn, sway, when)

    def put(self, on, at, size, uv, turn, sway, when):
        b = dict(on=on, at=[round(float(t), 3) for t in at], size=[round(float(t), 3) for t in size], uv=uv)
        if turn: b['turn'] = list(turn)
        if sway: b['sway'] = sway
        if when: b['when'] = when
        self.boxes.append(b)
        return b

    def pair(self, on, at, size, colour, turn=None, **more):
        """The same on both sides; on without the ending _r when it is a limb."""
        two = on in ('head', 'chest', 'hips')
        b = self.box(on if two else on + '_r', (-at[0], *at[1:]), size, colour, turn and (turn[0], turn[1], turn[2]), **more)
        self.boxes.append(dict(b, on=on if two else on + '_l', at=[round(at[0], 3), *b['at'][1:]], **({'turn': [turn[0], -turn[1], -turn[2]]} if turn else {})))

    def tuft(self, *locks, k=1., sway=0):
        """Locks of hair: x, y, z, width, height, depth, and how they are turned. Under a helmet there is no room for them."""
        for l in locks: self.box('head', l[:3], l[3:6], self.hair * (k + self.rng.normal(0, .05)), l[6:] or None, sway, (3, 3), .09, when='!FLY YOKE' if self.pilot and l[1] > 26.5 else None)

    def helmet(self, shell, trim, visor='#39424c', cushion='#2b2f33'):
        """On the head of somebody who flies: the visor is up, so that his face can be seen, and the mask hangs at one side."""
        on = dict(when='FLY YOKE', noise=.015)
        b = lambda at, size, c, turn=None, **k: self.box('head', at, size, c, turn, **dict(on, **k))
        b((0, 32.0, -.5), (10.2, 2.6, 10.0), shell, patch=(3, 2)); b((0, 33.5, -.7), (8.0, 1.0, 8.0), shell, patch=(3, 1)); b((0, 28.0, -4.9), (9.6, 7.0, 1.4), shell, patch=(3, 3))
        for x in (-4.85, 4.85): b((x, 28.6, -1.5), (1.3, 7.2, 7.4), shell, patch=(3, 3)); b((x, 26.4, 1.6), (1.1, 4.0, 2.0), shell, (12, 0, 0)); b((x * 1.12, 28.4, -.6), (.6, 2.7, 2.9), trim)
        b((0, 34.05, -.8), (1.9, .3, 8.2), trim); b((0, 31.6, 4.6), (9.9, 1.9, 1.5), visor, (-14, 0, 0), noise=.01); b((0, 32.9, 3.9), (10.0, .8, 1.9), shell, (-20, 0, 0)); b((0, 30.35, 4.55), (8.4, .5, .7), cushion)
        # chin strap, and the mask on its hose
        b((0, 23.55, 2.6), (7.6, .6, .9), cushion); b((-4.3, 24.6, 2.2), (.5, 2.6, .8), cushion, (20, 0, 0)); b((4.3, 24.6, 2.2), (.5, 2.6, .8), cushion, (20, 0, 0))
        b((5.3, 24.4, 4.0), (2.6, 2.9, 2.7), '#3a4046', (10, 32, -14)); b((5.6, 24.3, 5.3), (1.3, 1.5, .7), '#20242a', (10, 32, -14)); self.box('chest', (5.0, 21.2, 4.0), (.9, 4.6, .9), '#20242a', (-16, 0, -8), when='FLY YOKE', noise=.10, patch=(1, 4))

    def suffer(self, blood=1., soot=1., bandage=None, arm=None, bare=False):
        """After the bombs: dust and soot on everything, blood on some of it, and what the medics have put around head and arm. bare: the hat is gone."""
        r, a = self.rng, self.a
        if bare:
            self.boxes = [b for b in self.boxes if b['on'] != 'head' or b['at'][1] < 30.2 and abs(b['at'][2]) + b['size'][2] < 11 or b.get('when')]
            for side in ('top', 'f', 'r', 'l', 'b'):
                for y in range(8 if side == 'top' else 3):
                    for x in range(8): self.clear('head', side, x, y)
            self.crown(); self.locks('f', [2, 1, 1, 1, 1, 1, 1, 2]); self.tuft((0, 32.35, -.2, 8.6, 1.0, 8.4), (-2.2, 32.3, 3.5, 3.4, 1.5, 1.8, -16, 12, 10), (1.9, 32.4, 3.3, 3.8, 1.3, 1.8, -12, -14, -8), (.2, 32.9, -1.4, 4.2, 1.2, 3.8, 8, 26, 4))
        grey, red, dark = np.array([104, 98, 90.]), np.array([122, 16, 16.]), np.array([66, 8, 9.])
        skinny = lambda c: abs(c[:3] - self.skin).sum() < 70
        for y in range(64):
            for x in range(64):
                if a[y, x, 3] < 8 or (x < 8 and y < 8): continue
                k = soot * (.16 + .20 * r.random())
                a[y, x, :3] = a[y, x, :3] * (1 - k) + (grey if r.random() < .8 else np.array([30, 27, 25.])) * k
        # smears on the face
        for x, y in ((1, 4), (0, 4), (6, 5), (7, 6), (5, 3), (2, 6)): self.at('head', 'f', x, y, self.skin * .55 + np.array([10, 8, 6.]), k=.9 + .2 * r.random())
        def blot(part, side, x, y, size, over=True):
            # no two stains are alike: a dark middle, a ragged edge, and drops around it
            w, h = self.p[part][side][2:]
            for j in range(-size - 2, size + 3):
                for i in range(-size - 1, size + 2):
                    d = np.hypot(i * 1.15, j * .85) + r.normal(0, .55)
                    if d > size + .35 and not (d < size + 2 and r.random() < .13) or not (0 <= x + i < w and 0 <= y + j < h): continue
                    c = (dark if d < size * .55 else red) * (.85 + .3 * r.random())
                    if over: self.at(part, side, x + i, y + j, c, True)
                    self.at(part, side, x + i, y + j, c, False)
        if blood >= 1:
            blot('body', 'f', 2, 7, 2); blot('body', 'f', 5, 4, 1); blot('arm_r', 'f', 1, 8, 1); blot('leg_r', 'f', 1, 3, 1)
            for arm in ('arm_r', 'arm_l'):
                for side in 'rflb':
                    for x in range(4):
                        for y in (9, 10, 11):
                            if r.random() < (.25, .55, .8)[y - 9]: self.at(arm, side, x, y, (red if r.random() < .7 else dark) * (.8 + .4 * r.random())); self.at(arm, side, x, y, red * (.7 + .4 * r.random()), True) if y == 9 else None
                for x in range(4):
                    for y in range(4):
                        if r.random() < .8: self.at(arm, 'bottom', x, y, red * (.7 + .5 * r.random()))
        elif blood > 0: blot('body', 'f', 5, 6, 1); blot('arm_l', 'f', 1, 5, 1)
        if blood >= 2:
            blot('body', 'f', 3, 6, 3); blot('body', 'b', 3, 6, 3); blot('leg_l', 'f', 2, 2, 2)
            for x, y in ((3, 6), (3, 7), (4, 7)): self.at('head', 'f', x, y, red)
        # a cut that runs down from the hair
        if blood > 0:
            for x, y in ((1, 2), (1, 3), (1, 5)): self.at('head', 'f', x, y, red, k=.9 + .2 * r.random())
        if bandage:
            self.box('head', (0, 30.6, 0), (9.7, 1.9, 9.7), '#e6e0d0', (0, 0, 5), noise=.05, patch=(4, 2), when='!FLY YOKE COVERED'); self.box('head', (-2.3, 30.9, 4.75), (2.6, 1.7, .5), '#8a1a18', (0, 0, 5), noise=.12, when='!FLY YOKE COVERED')
        if arm:
            a_ = self.p['arm_r']['f'][2] / 2 + 4
            self.box('fore_' + arm, (a_ * (1 if arm == 'l' else -1), 15.2, 0), (self.p['arm_r']['f'][2] + .8, 2.8, 4.8), '#e6e0d0', noise=.05, patch=(3, 2)); self.box('fore_' + arm, (a_ * (1 if arm == 'l' else -1), 15.3, 2.2), (1.8, 1.5, .7), '#8a1a18', noise=.1)

    def tarpaulin(self, stain=True):
        """What lies over somebody who will not get up again; only his boots can be seen."""
        t = dict(when='COVERED', patch=(4, 3), noise=.07); c = '#59604c'
        self.box('head', (0, 28.2, 1.2), (11.2, 9.4, 8.4), c, (3, 0, 4), **t); self.box('chest', (0, 20.4, 1.2), (17.6, 9.6, 7.0), c, (0, 0, -2), **t); self.box('hips', (0, 12.6, .9), (15.4, 8.6, 6.0), c, (0, 0, 2), **t)
        self.box('hips', (0, 6.6, .5), (13.0, 7.6, 5.2), '#525944', (-2, 0, -1), **t); self.box('hips', (0, 19, -1.5), (19.4, 28.0, 1.0), '#4c5340', **t)
        for x, y, w, h, turn in ((-4.5, 24.0, 4.0, 1.1, 24), (3.6, 19.5, 6.0, 1.0, -18), (-2.0, 14.0, 7.0, .9, 9), (3.4, 9.5, 5.5, .9, -14)): self.box('chest' if y > 17 else 'hips', (x, y, 4.3 if y > 17 else 3.6), (w, h, .9), '#666e57', (0, 0, turn), when='COVERED', noise=.05)
        if stain: self.box('chest', (1.2, 21.0, 4.62), (5.4, 4.4, .25), '#4a1512', (0, 0, 20), when='COVERED', noise=.16, patch=(4, 4)); self.box('chest', (-1.6, 18.0, 4.60), (2.6, 2.4, .25), '#4a1512', (0, 0, -12), when='COVERED', noise=.16)

    def stretcher(self):
        """Two poles and a cloth under somebody who lies on his back."""
        for x in (-6.2, 6.2): self.box('hips', (x, 15, -3.2), (1.0, 42, 1.0), '#8a6a44', when='STRETCHER', noise=.06)
        self.box('hips', (0, 15, -2.9), (12.4, 34, .6), '#6c7358', when='STRETCHER', noise=.05, patch=(3, 4)); self.box('hips', (0, 9.5, 1.3), (11.2, 15, 4.6), '#8b8f84', when='STRETCHER', noise=.05, patch=(3, 3)); self.box('hips', (0, 16.2, 1.5), (11.6, 1.4, 4.9), '#d8d8cc', when='STRETCHER', noise=.03)

    def kit(self, trim, straps='#3b3f36', metal='#b9b4a2'):
        """What every pilot wears over his suit."""
        a = self.p['arm_r']['f'][2] / 2 + 4
        self.pair('chest', (2.55, 19.9, 2.42), (.95, 6.6, .32), straps); self.pair('chest', (2.55, 20.4, -2.42), (.95, 7.2, .32), straps)
        self.box('chest', (0, 18.4, 2.5), (5.6, .9, .36), straps); self.box('chest', (0, 18.4, 2.72), (1.5, 1.2, .3), metal)
        self.pair('chest', (2.55, 21.4, 2.66), (1.1, .7, .25), metal)
        self.box('chest', (0, 23.75, .1), (6.2, 1.1, 5.1), self.suit * .92); self.pair('chest', (1.5, 23.1, 2.55), (1.5, 1.5, .4), self.suit * 1.05, (0, 0, 24))
        # a radio on the shoulder
        self.box('chest', (3.35, 22.3, 2.75), (1.1, 1.9, .9), '#1d2126'); self.box('chest', (3.65, 23.9, 2.75), (.22, 1.7, .22), '#0f1114')
        self.pair('thigh', (4.3, 8.5, .5), (.55, 2.7, 2.7), self.suit * .94); self.pair('thigh', (4.45, 9.7, .5), (.5, .6, 2.9), self.suit * 1.06)
        self.pair('thigh', (2, 6.9, 2.35), (2.9, 1.5, .5), self.suit * .96)
        # the helmet that he carries under his left arm
        for c, at, size, turn in (('#dfe3e4', (a + 1.9, 13.6, 2.4), (5.4, 4.6, 6.4), (0, 0, 8)), ('#dfe3e4', (a + 2.2, 16.0, 2.2), (4.4, 1.2, 5.2), (0, 0, 8)), (trim, (a + 2.2, 16.7, 2.2), (1.3, .35, 5.0), (0, 0, 8)), ('#14181d', (a + 1.9, 14.2, 5.5), (4.7, 2.4, .8), (0, 0, 8)), ('#2a2f34', (a + 1.6, 11.9, 5.2), (2.4, 1.8, 1.6), (0, 0, 8))):
            self.box('chest', at, size, c, turn, when='HELMET', noise=.02)
        self.pair('shin', (2, .35, .25), (4.45, .7, 5.0), '#171513'); self.pair('fore', (a, 13.9, 0), (self.p['arm_r']['f'][2] + .75, .7, 4.75), self.suit * .86)

    def locks(self, side, rows, over=False, gaps=(), k=1.):
        """Hair on one side of the head down to a row, for each column; strands differ a little."""
        for x in range(8):
            n = rows[x] if isinstance(rows, (list, tuple)) else rows
            strand = 1 + self.rng.normal(0, .07)
            for y in range(n):
                if (x, y) in gaps: continue
                self.at('head', side, x, y, self.hair, over, k * strand * (1.10 - .025 * y))

    def crown(self, over=False, parting=None):
        for y in range(8):
            for x in range(8):
                self.at('head', 'top', x, y, self.hair, over, 1.12 + self.rng.normal(0, .05) - (.16 if parting is not None and x == parting else 0))

    # ---- clothes -----------------------------------------------------------------------------------------------------------

    def shoes(self, colour='#23211f', rows=2):
        for leg in ('leg_r', 'leg_l'): self.cloth(leg, colour, (12 - rows, 11), over=True, folds=.02)
        for leg in ('leg_r', 'leg_l'): self.cloth(leg, colour, (12 - rows, 11), folds=.02)

    def flight_suit(self, main, trim, patch, straps='#3b3f36'):
        self.suit = rgb(main)
        for part in ('body', 'arm_r', 'arm_l', 'leg_r', 'leg_l'):
            self.cloth(part, main, (0, 10) if part.startswith('arm') else None)
        for arm in ('arm_r', 'arm_l'):
            for side in 'rflb': self.at(arm, side, (0, 3), 11, self.skin, k=.97)
            self.at(arm, 'bottom', (0, 3), (0, 3), self.skin, k=.9)
            self.cloth(arm, main, (9, 9), over=True, ends=False)
        f = lambda x, y, c, k=1., over=False: self.at('body', 'f', x, y, c, over, k)
        # zip, collar, the harness and its buckles
        f((3, 4), (0, 11), main, .82); f(3, (1, 10), '#c9c6b8', .9)
        self.cloth('body', main, (0, 0), over=True, ends=False)
        f((2, 5), 0, self.skin, .9); self.at('body', 'f', (3, 4), 0, main, True, .7)
        for x in (1, 6): f(x, (0, 7), straps, over=True); self.at('body', 'b', x, (0, 7), straps, True)
        for side in 'rflb': self.at('body', side, (0, 7), 7, straps, True)
        f((3, 4), 7, '#b9b4a2', over=True); f(1, 3, '#b9b4a2', over=True); f(6, 3, '#b9b4a2', over=True)
        # name, badge of the squadron on the shoulder, bright edges
        f((4, 5), 2, '#e8e4d4', over=True); f(2, 2, trim, over=True); f(2, 3, patch, over=True)
        for arm, side in (('arm_r', 'r'), ('arm_l', 'l')):
            self.at(arm, side, (1, 2), 2, trim, True); self.at(arm, side, (1, 2), 3, patch, True)
        # pockets with straps on the thighs
        for leg in ('leg_r', 'leg_l'):
            self.at(leg, 'f', (0, 3), (3, 5), main, True, .9); self.at(leg, 'f', (1, 2), 3, '#d8d3c0', True, .9)
            for side in 'rflb': self.at(leg, side, (0, 3), 6, straps, True)
        self.shoes('#2a2622', 3)
        self.kit(trim, straps)

    def coat(self, colour, long=0, open_=True, under=None, over=True):
        """A jacket or a coat in the outer layer. long: rows on the legs."""
        self.cloth('body', colour, over=over)
        for arm in ('arm_r', 'arm_l'): self.cloth(arm, colour, (0, 9), over=over)
        if long:
            for leg in ('leg_r', 'leg_l'): self.cloth(leg, colour, (0, long - 1), over=over, ends=False)
        if open_:
            for y in range(12):
                w = 1 if y < 7 else 0
                for x in range(3 - w, 5 + w): self.clear('body', 'f', x, y, over)
            for x in (2, 5):
                self.at('body', 'f', x - (1 if x == 2 else -1) if False else x, (7, 11), colour, over, .86)

    def clear(self, part, side, x, y, over=True):
        px, py, w, h = self.p[part][side]
        if over: px += self.p[part]['over'][0]; py += self.p[part]['over'][1]
        self.a[py + y, px + x] = 0

    # ---- the files --------------------------------------------------------------------------------------------------------------

    def save(self, after=None):
        """@param after what the bombs do to him: then there is a second picture"""
        os.makedirs(OUT, exist_ok=True); os.makedirs(LOOKS, exist_ok=True)
        if after is not None:
            self.save()
            self.suffer(**after); self.name += '_hurt'
        Image.fromarray(np.clip(self.a, 0, 255).astype(np.uint8), 'RGBA').save(os.path.join(OUT, self.name + '.png'), optimize=True)
        json.dump(dict(self.look, boxes=self.boxes), open(os.path.join(LOOKS, self.name + '.json'), 'w'), separators=(',', ':'))


SUIT, ORANGE, BLUE = '#46566b', '#e8862e', '#2f5f9e'       # what pilots of Norvel wear, and the colours of their country


def marek():
    s = Skin('marek', False, '#efc09c', '#c2561f', '#4f8f5a'); s.nude(); s.face(wide=True)
    for x, y in ((1, 5), (2, 6), (6, 5), (5, 6), (0, 5), (7, 5)): s.at('head', 'f', x, y, s.skin * np.array([.90, .78, .70]))
    s.look['lively'] = 1.0
    s.crown(); s.locks('f', [3, 2, 1, 2, 1, 1, 2, 3]); s.locks('b', 6); s.locks('r', [6, 6, 5, 4, 3, 3, 3, 3]); s.locks('l', [3, 3, 3, 3, 4, 5, 6, 6])
    s.crown(True); s.locks('f', [2, 2, 1, 1, 2, 1, 1, 2], True); s.locks('b', [5, 5, 6, 5, 6, 5, 6, 5], True); s.locks('r', [5, 4, 4, 2, 2, 2, 2, 1], True); s.locks('l', [1, 2, 2, 3, 2, 4, 4, 5], True)
    for x, y in ((1, 1), (4, 2), (6, 5), (2, 6)): s.clear('head', 'top', x, y)
    s.flight_suit(SUIT, ORANGE, BLUE)
    s.at('body', 'f', (2, 5), 0, '#d8d2c4')        # a scarf, against every rule
    for x in (2, 3, 4, 5): s.at('body', 'f', x, 0, ORANGE, True)
    s.tuft((-1.9, 32.7, 3.1, 3.4, 1.7, 2.7, -16, 10, 8), (1.5, 32.9, 2.7, 3.6, 2.0, 2.9, -22, -12, -7), (-.3, 33.2, .2, 4.4, 1.6, 3.6, -10, 24, 4), (2.6, 32.6, -.8, 2.8, 1.3, 3.4, 6, 10, -12), (-2.7, 32.5, -1.2, 2.6, 1.3, 3.6, 8, -14, 10), (.3, 32.5, -3.1, 4.6, 1.4, 2.6, 18, 6, 0),
           (-3.0, 31.3, 4.5, 1.7, 1.9, .8, -8, 0, 14), (.2, 31.5, 4.7, 2.0, 1.7, .8, -12, 0, -10), (3.1, 31.5, 4.5, 1.6, 1.7, .8, -8, 0, -18), (-4.5, 29.4, .6, .8, 2.9, 2.6, 0, 0, 4), (4.5, 29.4, .6, .8, 2.9, 2.6, 0, 0, -4), (0, 26.4, -4.5, 6.6, 2.6, .9, 10, 0, 0))
    # the scarf goes round his neck, and one end has come loose
    s.box('chest', (0, 24.15, .35), (6.7, 1.7, 5.7), ORANGE, (5, 0, 0), patch=(4, 2)); s.box('chest', (1.5, 21.9, 3.0), (1.7, 3.9, .5), ORANGE, (-5, 0, -9), patch=(2, 4), noise=.08); s.box('chest', (.6, 22.9, 3.15), (1.9, 1.3, .8), '#d0761f', (0, 0, 12))
    s.helmet('#dfe3e4', ORANGE)
    s.save()


def vera():
    s = Skin('vera', True, '#f0cdb4', '#2a2430', '#5f7fa8'); s.nude(); s.face(brow=.9, lips='#b8606a', lashes=True)
    s.crown(parting=3); s.locks('f', [6, 3, 2, 1, 1, 2, 3, 6]); s.locks('b', 8); s.locks('r', 8); s.locks('l', 8)
    for y in range(3, 8): s.at('head', 'r', (5, 6), y, s.skin, k=.95) if y > 4 else None; s.at('head', 'l', (1, 2), y, s.skin, k=.95) if y > 4 else None
    s.crown(True, 3); s.locks('f', [7, 2, 1, 1, 0, 1, 2, 7], True); s.locks('b', 8, True, k=.97); s.locks('r', [8] * 5 + [7, 7, 7], True, k=.97); s.locks('l', [7, 7, 7] + [8] * 5, True, k=.97)
    # the headset
    for x in range(8): s.at('head', 'top', x, 3, '#23262b', True)
    s.at('head', 'r', (3, 4), (0, 2), '#23262b', True); s.at('head', 'l', (3, 4), (0, 2), '#23262b', True)
    s.at('head', 'r', (3, 5), (3, 5), '#30353c', True); s.at('head', 'l', (2, 4), (3, 5), '#30353c', True); s.at('head', 'r', 4, 4, '#4fb6e8', True); s.at('head', 'l', 3, 4, '#4fb6e8', True)
    s.at('head', 'r', (6, 7), 6, '#23262b', True); s.at('head', 'f', (0, 1), 6, '#23262b', True); s.at('head', 'f', 2, 6, '#111417', True)
    for p in ('body', 'arm_r', 'arm_l'): s.cloth(p, '#b9cde0', (0, 9) if p != 'body' else None)
    for arm in ('arm_r', 'arm_l'): s.cloth(arm, '#b9cde0', (0, 8), True)
    for leg in ('leg_r', 'leg_l'): s.cloth(leg, '#27324a')
    f = lambda x, y, c, over=False: s.at('body', 'f', x, y, c, over)
    f((2, 5), 0, s.skin); f((3, 4), (1, 6), '#27324a', True); f(2, 0, '#dbe6f0', True); f(5, 0, '#dbe6f0', True)
    f((5, 6), 3, '#e8e4d4', True); f(1, (2, 3), '#9fb4c9'); f(6, (4, 4), '#9fb4c9')
    for p, side in (('arm_r', 'top'), ('arm_l', 'top')): s.at(p, side, (0, 2), (1, 2), '#27324a', True)
    for side in 'rflb': s.at('body', side, (0, 7), 11, '#1d2638', True)
    f((3, 4), 11, '#c8b26a', True)
    s.shoes('#1b1d22'); s.look['lively'] = .42
    s.tuft((-4.25, 27.0, -.4, 1.2, 7.9, 7.3, 0, 0, -3), (4.25, 27.0, -.4, 1.2, 7.9, 7.3, 0, 0, 3), (0, 26.9, -4.5, 8.8, 8.3, 1.3, 2, 0, 0), (0, 32.4, -.3, 8.9, 1.0, 8.6), (-2.5, 31.0, 4.45, 3.5, 2.3, .8, -6, 0, 12), (1.2, 31.5, 4.5, 4.0, 1.4, .8, -6, 0, -8), (-4.15, 27.4, 3.5, 1.0, 5.6, 1.4, 0, 0, -4), (4.15, 27.4, 3.5, 1.0, 5.6, 1.4, 0, 0, 4))
    # the headset: a bow over the hair, two cups and a microphone
    s.box('head', (0, 33.15, .3), (10.2, .6, 1.5), '#2b3038'); s.pair('head', (5.1, 30.6, .3), (.55, 4.9, 1.5), '#2b3038'); s.pair('head', (5.2, 28.0, .3), (1.3, 3.1, 3.0), '#1c2026'); s.pair('head', (5.95, 28.0, .3), (.2, 1.5, 1.5), '#3fa9dc', noise=.02)
    s.box('head', (-4.5, 25.9, 2.7), (.24, .24, 4.6), '#1c2026', (17, -4, 0)); s.box('head', (-3.5, 25.0, 4.9), (1.5, .24, .24), '#1c2026'); s.box('head', (-2.5, 24.9, 5.0), (.7, .6, .6), '#0f1216')
    s.pair('chest', (1.35, 23.5, 2.6), (1.9, 1.1, .45), '#dfe9f2', (0, 0, 28)); s.box('chest', (0, 23.0, 2.7), (1.1, 1.0, .5), '#33415e'); s.box('chest', (0, 20.2, 2.6), (1.25, 4.7, .3), '#27324a', patch=(1, 3)); s.box('chest', (0, 20.6, 2.75), (1.5, .3, .2), '#c8b26a')
    s.pair('chest', (5.4, 24.2, 0), (3.0, .35, 2.3), '#27324a'); s.pair('chest', (6.0, 24.42, 0), (.5, .15, 1.7), '#c8b26a'); s.box('chest', (2.3, 21.3, 2.55), (1.9, .6, .2), '#e8e4d4'); s.box('hips', (0, 12.6, 0), (8.9, .8, 4.9), '#1d2638'); s.box('hips', (0, 12.6, 2.5), (1.4, 1.0, .25), '#c8b26a')
    s.save(dict(blood=.4, soot=1.0, arm='r'))


def ida():
    s = Skin('ida', True, '#efc7a8', '#6b3d22', '#4c7a8c'); s.nude(); s.face(brow=.8, lips='#c06a62', lashes=True)
    s.crown(parting=5); s.locks('f', [5, 2, 1, 1, 1, 2, 3, 6]); s.locks('b', 8); s.locks('r', [8, 8, 8, 8, 7, 6, 5, 5]); s.locks('l', [5, 5, 6, 7, 8, 8, 8, 8])
    s.crown(True, 5); s.locks('f', [6, 1, 1, 0, 0, 1, 3, 7], True); s.locks('b', 8, True); s.locks('r', 8, True); s.locks('l', 8, True)
    for y in range(5, 8): s.clear('head', 'r', 6, y); s.clear('head', 'l', 1, y)
    # long hair falls over the coat
    coat, scarf = '#cdb592', '#d99a2b'
    for p in ('body', 'arm_r', 'arm_l'): s.cloth(p, '#f1ede4')
    for leg in ('leg_r', 'leg_l'): s.cloth(leg, '#3a4052')
    s.coat(coat, long=6)
    for y in range(12): s.at('body', 'f', (3, 4), y, '#f1ede4', k=.98 - .01 * y)
    for x in (1, 6): s.at('body', 'f', x, (2, 6), coat, True, .84)
    for y in range(5):
        for x in range(8): s.at('body', 'b', x, y, s.hair, True, 1.02 - .03 * y + s.rng.normal(0, .05)) if not (y == 4 and x in (0, 3, 7)) else None
    for x in (0, 7):
        for y in range(4): s.at('body', 'f', x, y, s.hair, True, 1 - .03 * y)
    for side in 'rflb': s.at('body', side, (0, 7), 0, scarf, True)
    s.at('body', 'f', (2, 5), (0, 1), scarf, True); s.at('body', 'f', 2, (2, 5), scarf, True, .94); s.at('body', 'f', 2, 6, '#b87f1e', True)
    s.at('body', 'f', 5, (4, 5), '#f4f4f0', True); s.at('body', 'f', 5, 4, '#3b78c2', True)      # the badge of the delegation
    for arm in ('arm_r', 'arm_l'):
        for side in 'rflb': s.at(arm, side, (0, 3), 9, coat, True, .82)
    s.at('leg_r', 'f', 3, (0, 5), coat, True, .84); s.at('leg_l', 'f', 0, (0, 5), coat, True, .84)
    for arm in ('arm_r', 'arm_l'): s.cloth(arm, s.skin, (10, 11), folds=.012)
    s.shoes('#5a3a26', 4); s.look['lively'] = .9
    s.tuft((0, 32.4, -.2, 9.0, 1.1, 8.8), (1.6, 31.2, 4.5, 4.4, 2.4, .8, -6, 0, -15), (-2.9, 31.0, 4.5, 2.2, 2.9, .8, -6, 0, 16), (-4.4, 27.6, -.2, 1.1, 8.4, 7.9, 0, 0, -2), (4.4, 27.6, -.2, 1.1, 8.4, 7.9, 0, 0, 2), (0, 27.4, -4.6, 9.2, 9.0, 1.4))
    s.tuft((-4.35, 22.9, 2.6, 1.5, 7.4, 1.5, 0, 0, -4), (4.35, 22.9, 2.6, 1.5, 7.4, 1.5, 0, 0, 4), (-2.6, 20.6, -4.2, 3.4, 6.8, 1.5, 0, 0, -3), (.9, 20.0, -4.35, 3.8, 7.8, 1.5), (3.3, 21.0, -4.1, 2.4, 6.0, 1.4, 0, 0, 4), sway=.9)
    # scarf, lapels, a bag over the shoulder
    s.box('chest', (0, 24.2, .4), (7.4, 2.1, 6.0), scarf, (6, 0, 0), patch=(4, 2), noise=.07); s.box('chest', (-1.6, 21.2, 3.0), (1.9, 4.9, .55), scarf, (-4, 0, 7), patch=(2, 4), noise=.08); s.box('chest', (-1.3, 23.0, 3.3), (2.1, 1.5, .8), '#c98a22', (0, 0, -10))
    s.pair('chest', (2.3, 20.9, 2.6), (1.7, 5.0, .4), '#c2a985', (0, 0, 9), patch=(2, 3)); s.pair('fore', (5.5, 15.0, 0), (3.9, 1.0, 4.9), '#b79d78'); s.box('hips', (0, 15.2, 0), (8.8, 1.0, 4.9), '#b2966f'); s.box('hips', (.6, 15.2, 2.55), (1.3, 1.3, .3), '#5a4632')
    s.box('chest', (.2, 18.8, 2.75), (.75, 12.6, .25), '#6a4a2e', (0, 0, 40)); s.box('chest', (.2, 18.8, -2.75), (.75, 12.6, .25), '#6a4a2e', (0, 0, 40)); s.box('hips', (5.1, 12.0, .2), (1.7, 4.0, 5.0), '#7a5636', patch=(3, 3)); s.box('hips', (5.45, 13.1, .2), (1.3, 1.9, 5.2), '#6a4a2e', patch=(3, 2))
    s.pair('thigh', (2, 9.6, 2.4), (4.5, 5.4, .45), coat, (-3, 0, 0), patch=(3, 3)); s.pair('thigh', (2, 9.4, -2.45), (4.5, 5.9, .45), coat, (5, 0, 0), patch=(3, 3)); s.box('chest', (1.9, 20.6, 2.85), (1.2, .9, .2), '#3b78c2', over='#f4f4f0')
    s.save()


def yuna():
    s = Skin('yuna', True, '#e9b892', '#1e1b22', '#7a4a24'); s.nude(); s.face(brow=1, lips='#c47a6c', lashes=True)
    s.crown(); s.locks('f', [5, 3, 2, 1, 2, 1, 3, 5]); s.locks('b', [7, 8, 7, 8, 8, 7, 8, 7]); s.locks('r', [8, 7, 7, 6, 5, 4, 4, 4]); s.locks('l', [4, 4, 4, 5, 6, 7, 7, 8])
    s.crown(True); s.locks('f', [6, 2, 1, 1, 1, 0, 2, 5], True); s.locks('b', [6, 7, 8, 7, 8, 7, 7, 6], True); s.locks('r', [7, 7, 5, 5, 3, 3, 2, 3], True); s.locks('l', [3, 2, 3, 4, 4, 5, 6, 7], True)
    streak = '#2fb8b0'
    for x, y in ((6, 0), (6, 1), (7, 1), (7, 2), (7, 3)): s.at('head', 'f', x, y, streak, True)
    for y in range(1, 6): s.at('head', 'l', 0, y, streak, True) if y < 4 else None
    s.at('head', 'top', 6, (4, 7), streak, True)
    # goggles pushed up on the forehead
    for side in 'rlb': s.at('head', side, (0, 7), 1, '#4a3a2a', True)
    s.at('head', 'f', (0, 7), 1, '#4a3a2a', True)
    s.at('head', 'f', 6, 5, s.skin * .62); s.at('head', 'f', 1, 6, s.skin * .74)      # oil
    suit, shirt = '#d9772b', '#4d5560'
    for p in ('body', 'arm_r', 'arm_l'): s.cloth(p, shirt, (0, 9) if p != 'body' else None)
    for arm in ('arm_r', 'arm_l'):
        s.cloth(arm, shirt, (0, 5), True); s.cloth(arm, s.skin, (6, 11), folds=.012); s.cloth(arm, '#3a342e', (9, 11), True, folds=.03)
    s.cloth('body', suit, (4, 11), True); s.at('body', 'f', 1, (0, 4), suit, True, .95); s.at('body', 'f', 6, (0, 4), suit, True, .95); s.at('body', 'b', 1, (0, 4), suit, True, .9); s.at('body', 'b', 6, (0, 4), suit, True, .9)
    s.at('body', 'f', (2, 5), (3, 4), suit, True); s.at('body', 'f', 1, 3, '#d8d3c0', True); s.at('body', 'f', 6, 3, '#d8d3c0', True)
    s.at('body', 'f', (3, 4), (5, 6), '#b85f1f', True); s.at('body', 'f', 3, 5, '#c9ced6', True)      # a wrench in the pocket
    for leg in ('leg_r', 'leg_l'):
        s.cloth(leg, suit); s.at(leg, 'f', (0, 3), (5, 6), '#8a5a34', True, .9)
        for x, y in ((1, 2), (2, 8), (3, 3)): s.at(leg, 'f', x, y, '#5e3c22', k=.95)
    for x, y in ((2, 8), (5, 10), (4, 9)): s.at('body', 'f', x, y, '#6b4224', True)
    s.shoes('#2a2622', 3); s.look['lively'] = 1.0
    s.tuft((-2.2, 32.7, 1.6, 3.8, 1.5, 4.6, -12, 12, 8), (1.6, 32.8, .9, 4.0, 1.6, 4.8, -10, -16, -6), (-.4, 32.6, -2.7, 5.4, 1.4, 3.4, 14, 8, 0), (-3.5, 30.2, 4.4, 1.5, 3.3, .8, -4, 0, 8), (3.4, 30.3, 4.4, 1.3, 3.1, .8, -4, 0, -8), (-4.45, 28.5, .2, 1.0, 5.6, 5.0, 0, 0, -6), (4.45, 28.5, .2, 1.0, 5.6, 5.0, 0, 0, 6), (-1.9, 27.0, -4.6, 3.8, 6.4, 1.1, 6, 0, -6), (2.0, 27.0, -4.6, 3.8, 6.0, 1.1, 6, 0, 7))
    s.tuft((-3.9, 24.4, -4.0, 1.9, 4.2, 1.9, 8, 0, -14), (3.9, 24.4, -4.0, 1.9, 4.2, 1.9, 8, 0, 14), sway=1.3)
    s.pair('head', (3.6, 26.3, -3.9), (2.1, .8, 2.1), streak); s.box('head', (2.9, 29.9, 4.72), (.8, 3.6, .7), streak, (-4, 0, -6)); s.box('head', (3.0, 32.8, 2.6), (1.1, 1.3, 3.0), streak, (-14, -10, -6))
    # the goggles
    s.box('head', (0, 31.0, 0), (9.5, .9, 9.5), '#4a3a2a'); s.pair('head', (2.0, 31.3, 5.0), (2.9, 2.2, 1.1), '#b9822f', (-10, 0, 0)); s.pair('head', (2.0, 31.25, 5.6), (2.1, 1.4, .2), '#8fdcec', (-10, 0, 0), noise=.01); s.box('head', (0, 31.4, 5.0), (1.2, .5, .6), '#4a3a2a')
    # bib, belt and everything that hangs on it
    s.box('chest', (0, 20.0, 2.5), (5.3, 3.4, .5), suit, patch=(3, 3)); s.box('chest', (0, 19.6, 2.8), (3.2, 2.0, .35), '#b85f1f'); s.box('chest', (-.8, 20.9, 2.95), (.5, 2.0, .3), '#c9ced6'); s.box('chest', (.5, 20.7, 2.95), (.45, 1.6, .3), '#c8372d'); s.pair('chest', (2.1, 21.6, 2.75), (.8, .8, .3), '#d8d3c0')
    s.box('hips', (0, 12.9, 0), (9.1, 1.3, 5.1), '#4a3424'); s.pair('hips', (4.7, 11.7, .9), (1.2, 2.6, 2.4), '#5c4230'); s.box('hips', (4.9, 13.6, .5), (.5, 2.6, .5), '#c9ced6'); s.box('hips', (-4.9, 13.3, 1.4), (.5, 2.2, .5), '#e0b24a'); s.box('hips', (2.2, 10.3, -2.8), (2.0, 4.0, .4), streak, (5, 0, 4), .6, (2, 3), .10)
    s.pair('fore', (5.5, 14.9, 0), (3.9, 1.2, 4.9), '#4a423a'); s.pair('upper', (5.5, 18.9, 0), (3.6, .9, 4.7), '#434a54')
    s.save(dict(blood=1, soot=1.1))


def holt():
    s = Skin('holt', False, '#e2b494', '#9aa0a6', '#5a6b7a'); s.nude(); s.face(brow=.95, wide=True, nose=.88)
    s.at('head', 'f', 0, 5, s.skin, k=.84); s.at('head', 'f', 7, 5, s.skin, k=.84); s.at('head', 'f', 1, 5, s.skin, k=.90); s.at('head', 'f', 6, 5, s.skin, k=.90)
    s.crown(); s.locks('f', [2, 1, 1, 1, 1, 1, 1, 2]); s.locks('b', 5); s.locks('r', [5, 5, 4, 4, 4, 3, 2, 2]); s.locks('l', [2, 2, 3, 4, 4, 4, 5, 5])
    # the cap with its badge
    navy, dark = '#26344c', '#18202f'
    for y in range(8):
        for x in range(8): s.at('head', 'top', x, y, navy, True, 1.05)
    for side in 'rflb': s.at('head', side, (0, 7), 0, navy, True); s.at('head', side, (0, 7), 1, dark, True)
    for p in ('body', 'arm_r', 'arm_l'): s.cloth(p, '#dfe3e6')
    for leg in ('leg_r', 'leg_l'): s.cloth(leg, navy)
    s.coat('#2c3c57', long=2)
    s.at('body', 'f', (3, 4), (0, 7), '#dfe3e6'); s.at('body', 'f', (3, 4), (1, 6), '#1b2434'); s.at('body', 'f', (3, 4), (7, 11), '#2c3c57', True, .9)
    for y in (8, 10): s.at('body', 'f', 4, y, '#d8b45a', True)
    for i, c in enumerate(('#c94a3a', '#e0b24a', '#4f8fd0')): s.at('body', 'f', 5 + i % 2, 2 + i // 2, c, True)
    s.at('body', 'f', 6, 4, '#d8b45a', True)
    for arm in ('arm_r', 'arm_l'):
        s.at(arm, 'top', (0, 3), (1, 2), '#d8b45a', True)
        for side in 'rflb': s.at(arm, side, (0, 3), 8, '#d8b45a', True, .95)
        s.cloth(arm, s.skin, (10, 11), folds=.012)
    s.shoes('#121316'); s.look['lively'] = .28; s.look['face'].update(brow_h=.72, brow_w=2.5, brow_gap=.42, eye_h=1.3, mouth_y=25.05)
    # the cap: a wide top, a band, a badge and a peak
    s.box('head', (0, 33.5, -.1), (10.2, 1.5, 10.2), navy, (-5, 0, 0), patch=(3, 2)); s.box('head', (0, 32.3, 0), (9.5, 1.5, 9.5), navy, patch=(3, 1)); s.box('head', (0, 31.2, .1), (9.3, 1.2, 9.4), '#10161f'); s.box('head', (0, 30.55, 5.2), (8.6, .4, 3.0), '#0a0d12', (16, 0, 0)); s.box('head', (0, 31.1, 4.95), (7.0, .35, .25), '#d8b45a')
    s.box('head', (0, 32.9, 5.0), (1.9, 1.7, .4), '#e0b24a'); s.box('head', (0, 33.1, 5.2), (.9, .8, .2), ORANGE)
    s.box('head', (0, 26.25, 4.4), (3.9, .85, .75), s.hair, patch=(4, 1), noise=.08); s.pair('head', (2.2, 25.75, 4.3), (.9, 1.2, .6), s.hair, (0, 0, 14)); s.pair('head', (4.25, 27.9, -.6), (.6, 3.0, 4.0), s.hair, patch=(3, 3)); s.box('head', (0, 27.6, -4.25), (7.6, 3.4, .6), s.hair, patch=(3, 3))
    s.pair('chest', (5.9, 24.3, 0), (4.0, .45, 3.0), '#d8b45a'); s.pair('chest', (5.9, 24.55, 0), (.7, .15, .7), '#fff0c0'); s.pair('chest', (2.0, 21.6, 2.65), (1.8, 4.6, .4), '#24334c', (0, 0, 14), patch=(2, 3)); s.box('chest', (0, 23.0, 2.55), (1.1, 1.0, .5), '#1b2434')
    s.box('chest', (2.5, 20.9, 2.95), (2.1, .55, .2), '#c94a3a', patch=(4, 1), noise=.25); s.box('chest', (2.5, 20.25, 2.95), (2.1, .55, .2), '#4f8fd0', patch=(4, 1), noise=.25); s.box('chest', (2.6, 19.0, 2.95), (.9, .9, .25), '#e0b24a'); s.box('hips', (0, 14.9, 0), (8.9, .9, 4.9), '#10161f'); s.box('hips', (0, 14.9, 2.55), (1.5, 1.1, .3), '#d8b45a')
    for y in (18.2, 16.6, 13.2): s.box('chest' if y > 17 else 'hips', (.35, y, 2.62), (.5, .5, .2), '#d8b45a', patch=(1, 1))
    s.pair('thigh', (2, 10.3, 2.4), (4.4, 3.8, .4), '#2c3c57', (-3, 0, 0)); s.pair('thigh', (2, 10.2, -2.4), (4.4, 4.0, .4), '#2c3c57', (4, 0, 0)); s.pair('fore', (6, 15.7, 0), (4.75, .5, 4.75), '#d8b45a')
    s.save(dict(blood=.5, soot=.9, bandage=True, bare=True))


def oskar():
    s = Skin('oskar', False, '#f0c8aa', '#d8b878', '#5f88b8'); s.nude(); s.face(wide=True, stubble=.62)
    s.crown(); s.locks('f', [2, 1, 1, 1, 1, 1, 1, 2]); s.locks('b', 4); s.locks('r', [4, 4, 4, 3, 3, 2, 2, 2]); s.locks('l', [2, 2, 2, 3, 3, 4, 4, 4])
    s.crown(True)
    s.flight_suit(SUIT, ORANGE, BLUE); s.look['lively'] = .5; s.look['face'].update(mouth_y=25.45, mouth_w=2.3, brow_h=.62)
    s.tuft((0, 23.75, 3.4, 7.4, 2.2, 2.2, 8, 0, 0), (0, 22.9, 3.9, 4.8, 1.9, 1.5, 14, 0, 0), (-3.1, 25.0, 3.9, 1.5, 2.4, .9), (3.1, 25.0, 3.9, 1.5, 2.4, .9), (-4.1, 25.9, 1.6, .9, 4.2, 4.6), (4.1, 25.9, 1.6, .9, 4.2, 4.6), (0, 26.45, 4.3, 3.7, .7, .7), (-2.2, 25.9, 4.25, .9, 1.4, .6, 0, 0, -12), (2.2, 25.9, 4.25, .9, 1.4, .6, 0, 0, 12), (0, 32.3, -.6, 8.2, .9, 7.6), (-1.4, 32.4, 3.0, 3.6, 1.1, 2.0, -12, 8, 6), (0, 29.0, -4.3, 8.0, 4.6, .7), k=1.0)
    s.pair('head', (1.9, 31.1, 4.55), (2.6, 1.3, .5), '#20242a', (-14, 0, 0)); s.box('head', (0, 31.3, 4.6), (1.4, .25, .3), '#b9923a', (-14, 0, 0))      # dark glasses
    s.helmet('#dfe3e4', '#4f8a56')
    s.save(dict(blood=.5, soot=.8))


def nora():
    s = Skin('nora', True, '#c98f68', '#241a18', '#5a3a20'); s.nude(); s.face(brow=1, lips='#a8584e', lashes=True)
    s.crown(parting=4); s.locks('f', [3, 2, 1, 1, 1, 1, 2, 3]); s.locks('b', 7); s.locks('r', [7, 7, 6, 5, 4, 3, 3, 3]); s.locks('l', [3, 3, 3, 4, 5, 6, 7, 7])
    s.crown(True, 4); s.locks('b', [0, 0, 5, 8, 8, 5, 0, 0], True)
    s.flight_suit(SUIT, ORANGE, BLUE)
    for y in range(7): s.at('body', 'b', (3, 4), y, s.hair, True, 1.05 if y % 2 else .85)      # a braid
    s.at('body', 'b', (3, 4), 7, ORANGE, True); s.look['lively'] = .45
    s.tuft((0, 32.35, -.3, 8.7, .9, 8.3), (-2.4, 31.4, 4.4, 3.6, 1.5, .7, -8, 0, 12), (2.2, 31.5, 4.4, 3.8, 1.3, .7, -8, 0, -12), (-4.3, 28.9, -.9, .8, 5.6, 5.4), (4.3, 28.9, -.9, .8, 5.6, 5.4), (0, 28.2, -4.5, 7.8, 6.8, 1.0))
    s.tuft((0, 25.2, -5.1, 2.6, 2.2, 1.9), (0, 23.1, -5.2, 2.3, 2.2, 1.8), (0, 21.0, -5.1, 2.0, 2.2, 1.6), (0, 19.0, -5.0, 1.7, 2.1, 1.4), sway=1.1); s.box('head', (0, 17.8, -4.95), (1.5, .6, 1.3), ORANGE, sway=1.1)
    s.helmet('#dfe3e4', '#c0506a')
    s.stretcher()
    s.pair('head', (4.35, 26.1, .4), (.3, .6, .5), '#e0c878', patch=(1, 1)); s.save(dict(blood=1, soot=1.3, bandage=True, arm='l'))


def veil():
    s = Skin('veil', False, '#ecd0bc', '#c4c7cc', '#8a7ab0'); s.nude(); s.face(brow=.7)
    s.crown(parting=2); s.locks('f', [2, 1, 1, 1, 1, 1, 1, 2]); s.locks('b', 6); s.locks('r', [6, 6, 5, 5, 4, 3, 2, 2]); s.locks('l', [2, 2, 3, 4, 5, 5, 6, 6]); s.crown(True, 2)
    for p in ('body', 'arm_r', 'arm_l'): s.cloth(p, '#f3f3f5')
    for leg in ('leg_r', 'leg_l'): s.cloth(leg, '#17181d')
    s.coat('#1c1d23', long=2)
    s.at('body', 'f', (3, 4), (0, 11), '#f3f3f5'); s.at('body', 'f', (3, 4), (1, 8), '#5a4a86'); s.at('body', 'f', 5, 3, '#cfd3da', True)
    for arm in ('arm_r', 'arm_l'):
        for side in 'rflb': s.at(arm, side, (0, 3), 9, '#f3f3f5', True)
        s.cloth(arm, s.skin, (10, 11), folds=.012)
    s.shoes('#0f1013'); s.look['lively'] = .22
    s.tuft((.5, 32.6, -.2, 8.2, 1.3, 8.3, -3, 0, -2), (1.0, 32.5, 3.6, 6.4, 1.5, 1.6, -18, 0, -3), (-4.2, 29.6, -.8, .7, 4.6, 5.6), (4.2, 29.6, -.8, .7, 4.6, 5.6), (0, 28.6, -4.4, 8.0, 6.4, .8))
    # glasses without a rim below
    s.pair('head', (2.0, 28.45, 4.72), (2.7, .2, .2), '#20222a', patch=(1, 1)); s.box('head', (0, 28.1, 4.75), (1.3, .2, .2), '#20222a', patch=(1, 1)); s.pair('head', (4.15, 28.4, 2.2), (.2, .2, 5.0), '#20222a', patch=(1, 1))
    s.pair('chest', (1.95, 21.4, 2.65), (1.9, 5.2, .4), '#15161b', (0, 0, 13), patch=(2, 3)); s.pair('chest', (1.2, 23.6, 2.6), (1.7, 1.0, .5), '#fbfbfd', (0, 0, 26)); s.box('chest', (0, 22.9, 2.75), (1.2, 1.1, .5), '#6a589a'); s.box('chest', (0, 19.9, 2.62), (1.3, 5.2, .3), '#5a4a86', patch=(1, 3)); s.box('chest', (2.6, 20.9, 2.9), (1.4, .7, .2), '#f3f3f5')
    s.pair('thigh', (2, 10.2, 2.4), (4.4, 3.8, .4), '#1c1d23', (-3, 0, 0)); s.pair('thigh', (2, 10.0, -2.4), (4.4, 4.2, .4), '#1c1d23', (4, 0, 0))
    s.save()


def guard():
    s = Skin('guard', False, '#dcab86', '#3a2c22', '#5a4a30'); s.nude(); s.face(wide=True)
    s.crown(); s.locks('b', 4)
    camo = ('#5a6150', '#474e40', '#6f7562')
    for p in ('body', 'arm_r', 'arm_l', 'leg_r', 'leg_l'):
        s.cloth(p, camo[0], (0, 10) if p.startswith('arm') else None)
        for side in 'rflb':
            for _ in range(14): x, y = s.rng.integers(0, 8), s.rng.integers(0, 11); s.at(p, side, (int(x), int(x) + 1), int(y), camo[1 + int(s.rng.integers(0, 2))])
    for y in range(8):
        for x in range(8): s.at('head', 'top', x, y, camo[0], True, 1.05)
    for side in 'rflb': s.at('head', side, (0, 7), (0, 1), camo[0], True, .98); s.at('head', side, (0, 7), 2, camo[1], True)
    for side in 'rl': s.at('head', side, (3, 4), (3, 6), '#2c2f28', True)
    s.cloth('body', '#3c4236', (1, 8), True, folds=.03)
    for x in (1, 2, 5, 6): s.at('body', 'f', x, (5, 7), '#4a5142', True)
    s.at('arm_l', 'l', (0, 3), (2, 3), BLUE, True); s.at('arm_l', 'f', (0, 3), (2, 3), BLUE, True); s.at('arm_l', 'l', (1, 2), 2, ORANGE, True)
    s.shoes('#1d1c1a', 3)
    s.box('head', (0, 32.5, -.1), (8.6, 2.0, 8.9), camo[0], patch=(4, 2), noise=.09); s.box('head', (0, 31.2, 0), (9.9, 2.4, 10.2), camo[0], patch=(4, 3), noise=.09); s.box('head', (0, 30.1, .5), (10.3, .6, 10.8), camo[1]); s.box('head', (0, 31.2, 5.3), (1.8, 1.5, .5), '#2c2f28'); s.pair('head', (4.4, 27.3, 1.0), (.4, 5.2, .8), '#2c2f28')
    s.box('chest', (0, 20.6, .1), (8.9, 6.0, 5.2), '#3c4236', patch=(4, 3), noise=.07); s.box('chest', (0, 24.0, 0), (6.6, 1.2, 5.4), '#353b30')
    for x in (-2.6, 0, 2.6): s.box('chest', (x, 18.6, 3.0), (2.2, 2.9, 1.0), '#4a5142'); s.box('chest', (x, 19.9, 3.1), (2.3, .7, 1.1), '#3a4035')
    s.box('chest', (3.2, 22.4, 2.95), (1.1, 2.2, .9), '#1d2126'); s.box('hips', (0, 12.9, 0), (9.0, 1.2, 5.0), '#2c2f28'); s.pair('thigh', (4.35, 8.6, .3), (.7, 3.0, 2.9), camo[1]); s.pair('thigh', (2, 6.2, 2.5), (3.4, 2.4, .8), '#2c2f28')
    s.tarpaulin(); s.stretcher()
    s.save(dict(blood=2, soot=1.2, bare=True))


def cook():
    s = Skin('cook', True, '#f0c4a4', '#8a5a34', '#5a7a4a'); s.nude(); s.face(brow=.9, lips='#c4706a')
    s.crown(); s.locks('f', [3, 2, 1, 1, 1, 1, 2, 3]); s.locks('b', 6); s.locks('r', [6, 6, 5, 4, 3, 3, 3, 3]); s.locks('l', [3, 3, 3, 3, 4, 5, 6, 6])
    for y in range(8):
        for x in range(8): s.at('head', 'top', x, y, '#f4f4f2', True)
    for side in 'rflb': s.at('head', side, (0, 7), (0, 1), '#f4f4f2', True)
    s.at('head', 'f', (0, 7), 1, '#d8dce0', True)
    for p in ('body', 'arm_r', 'arm_l'): s.cloth(p, '#9fb6a4', (0, 6) if p != 'body' else None)
    for leg in ('leg_r', 'leg_l'): s.cloth(leg, '#4a4f58')
    for y in range(1, 12): s.at('body', 'f', (1, 6), y, '#f4f2ec', True, 1.02 - .008 * y)
    for leg in ('leg_r', 'leg_l'): s.at(leg, 'f', (0, 3), (0, 4), '#f4f2ec', True, .95)
    s.at('body', 'f', (2, 5), (7, 8), '#dcd8cc', True); s.at('body', 'f', 5, 4, '#c98f5a', True)
    s.shoes('#3a3f46'); s.look['lively'] = .9; s.look['face'].update(eye_h=1.45)
    s.box('head', (0, 32.2, 0), (9.2, 1.7, 9.2), '#eef0ee', patch=(3, 1), noise=.02); s.box('head', (-.3, 34.3, -.2), (10.4, 3.0, 10.4), '#f8f8f6', (-3, 0, 4), patch=(4, 2), noise=.02); s.box('head', (.5, 35.9, .2), (8.6, 1.4, 8.6), '#fbfbf9', (3, 20, -3), patch=(3, 1), noise=.02)
    s.tuft((-4.25, 28.6, -.6, .9, 4.8, 6.2), (4.25, 28.6, -.6, .9, 4.8, 6.2), (0, 27.8, -4.6, 7.6, 4.6, 1.3), (-3.0, 30.6, 4.4, 2.0, 1.4, .7, 0, 0, 14), (3.0, 30.6, 4.4, 2.0, 1.4, .7, 0, 0, -14), (0, 26.0, -5.2, 3.4, 3.2, 2.4))
    s.box('chest', (0, 20.2, 2.5), (5.6, 5.4, .45), '#f4f2ec', patch=(3, 3), noise=.03); s.box('hips', (0, 14.6, 2.55), (7.6, 5.4, .5), '#f4f2ec', patch=(3, 3), noise=.03); s.box('hips', (0, 16.4, 0), (8.9, .8, 5.0), '#dcd8cc'); s.box('hips', (0, 14.3, 2.9), (3.8, 2.2, .35), '#e4e0d4'); s.pair('thigh', (2, 9.6, 2.5), (3.9, 5.2, .45), '#f4f2ec', (-3, 0, 0), patch=(2, 3), noise=.03); s.pair('hips', (.9, 15.9, -2.9), (1.9, 1.2, .5), '#e8e4d8', (0, 0, 18))
    s.tarpaulin()
    s.pair('upper', (5.5, 17.6, 0), (3.8, 1.0, 4.8), '#8ba391'); s.save(dict(blood=1, soot=1.7, bare=True))


def tech():
    s = Skin('tech', False, '#d8a680', '#4a3a2a', '#4a5a6a'); s.nude(); s.face(stubble=.35)
    s.crown(); s.locks('b', 5); s.locks('r', [5, 5, 4, 3, 2, 2, 2, 2]); s.locks('l', [2, 2, 2, 2, 3, 4, 5, 5])
    cap = '#3f5f86'
    for y in range(8):
        for x in range(8): s.at('head', 'top', x, y, cap, True)
    for side in 'rflb': s.at('head', side, (0, 7), (0, 1), cap, True)
    s.at('head', 'f', (0, 7), 2, '#2c435f', True); s.at('head', 'f', (3, 4), 0, ORANGE, True)
    for p in ('body', 'arm_r', 'arm_l', 'leg_r', 'leg_l'): s.cloth(p, '#7c838a', (0, 9) if p.startswith('arm') else None)
    vest = '#e8862e'
    s.cloth('body', vest, (1, 9), True, folds=.03)
    for side in 'rflb': s.at('body', side, (0, 7), 5, '#e8ecd8', True); s.at('body', side, (0, 7), 8, '#e8ecd8', True)
    s.at('body', 'f', (3, 4), (1, 9), '#c96f22', True)
    for arm in ('arm_r', 'arm_l'): s.cloth(arm, '#4a4238', (9, 11), True, folds=.03); s.cloth(arm, '#4a4238', (10, 11))
    s.shoes('#2a2622', 3)
    s.box('head', (0, 32.3, -.2), (8.9, 1.8, 8.9), cap, patch=(3, 2)); s.box('head', (0, 31.3, 5.2), (7.0, .4, 3.2), '#2c435f', (9, 0, 0)); s.box('head', (0, 32.4, 4.35), (1.8, 1.3, .3), ORANGE); s.pair('head', (4.5, 27.9, .2), (1.3, 3.0, 2.8), '#e0b02f'); s.box('head', (0, 33.4, .2), (9.6, .4, 1.2), '#20242a')
    s.tuft((-4.2, 28.6, -1.4, .7, 3.4, 4.4), (4.2, 28.6, -1.4, .7, 3.4, 4.4), (0, 27.8, -4.3, 7.8, 4.2, .7))
    s.box('chest', (0, 20.5, 0), (8.9, 6.6, 4.9), vest, patch=(4, 4), noise=.04); s.box('chest', (0, 21.0, 0), (9.05, .8, 5.05), '#e9eedc'); s.box('chest', (0, 18.4, 0), (9.05, .8, 5.05), '#e9eedc'); s.box('chest', (2.4, 22.3, 2.6), (1.5, 1.7, .4), '#20242a'); s.pair('fore', (6, 14.9, 0), (4.8, 1.0, 4.9), '#3e3830'); s.box('hips', (0, 12.9, 0), (8.9, 1.1, 4.9), '#33291f')
    s.tarpaulin(); s.stretcher()
    s.save(dict(blood=.5, soot=1.5, bandage=True))


def flyer():
    s = Skin('flyer', False, '#c08a62', '#2a1e18', '#4a3624'); s.nude(); s.face(wide=True, stubble=.3)
    s.flight_suit('#a58a5e', '#b5402c', '#d8c79a', '#5a4a34')
    helmet, visor = '#d8d2c2', '#2a2420'
    for y in range(8):
        for x in range(8): s.at('head', 'top', x, y, helmet if x not in (3, 4) else '#b5402c', True)
    for side in 'rflb': s.at('head', side, (0, 7), (0, 2), helmet, True)
    s.at('head', 'b', (0, 7), (3, 6), helmet, True); s.at('head', 'b', (3, 4), (0, 6), '#b5402c', True)
    for side, xs in (('r', (0, 5)), ('l', (2, 7))): s.at('head', side, xs, (3, 6), helmet, True)
    s.at('head', 'f', (0, 7), 3, visor, True); s.at('head', 'f', (3, 4), 0, '#b5402c', True); s.at('head', 'f', 0, (4, 6), helmet, True); s.at('head', 'f', 7, (4, 6), helmet, True)
    s.box('head', (0, 31.6, -.4), (9.8, 2.9, 9.6), helmet, patch=(3, 2), noise=.02); s.box('head', (0, 28.2, -1.6), (9.7, 5.6, 6.0), helmet, patch=(3, 3), noise=.02); s.box('head', (0, 33.1, -.6), (2.2, .5, 9.0), '#b5402c'); s.box('head', (0, 31.0, 4.5), (9.3, 2.2, 1.7), visor, (-12, 0, 0), noise=.02)
    s.save()


def south():
    """A young pilot of Meridan."""
    s = Skin('south', False, '#b98258', '#1f1714', '#4a3220'); s.nude(); s.face(brow=1)
    s.crown(); s.locks('f', [2, 1, 1, 1, 1, 1, 1, 2]); s.locks('b', 5); s.locks('r', [5, 5, 4, 3, 2, 2, 2, 2]); s.locks('l', [2, 2, 2, 2, 3, 4, 5, 5]); s.crown(True)
    s.flight_suit('#a58a5e', '#b5402c', '#d8c79a', '#5a4a34'); s.look['lively'] = .5
    s.tuft((0, 32.4, -.2, 8.4, 1.1, 8.2), (-1.8, 32.4, 3.6, 3.6, 1.5, 1.6, -14, 10, 8), (1.8, 32.4, 3.4, 3.4, 1.3, 1.6, -14, -8, -6), (0, 28.9, -4.3, 7.9, 4.8, .7))
    s.helmet('#d8d2c2', '#b5402c', '#3a2c24'); s.save()


def teo():
    """He has written the treaty: an old man with a white moustache."""
    s = Skin('teo', False, '#d9a884', '#e8e6e0', '#5a4632'); s.nude(); s.face(brow=.92, wide=True, nose=.86)
    for x, y in ((0, 4), (7, 4), (1, 5), (6, 5), (1, 2), (6, 2), (3, 2), (4, 2)): s.at('head', 'f', x, y, s.skin, k=.88)
    s.locks('f', [2, 0, 0, 0, 0, 0, 0, 2]); s.locks('b', 6); s.locks('r', [6, 6, 5, 5, 4, 3, 1, 0]); s.locks('l', [0, 1, 3, 4, 5, 5, 6, 6])
    for p in ('body', 'arm_r', 'arm_l'): s.cloth(p, '#efe9dc')
    for leg in ('leg_r', 'leg_l'): s.cloth(leg, '#4a3b2e')
    s.coat('#5d4836', long=2); s.at('body', 'f', (2, 5), (3, 11), '#8a6f4e'); s.at('body', 'f', (3, 4), (0, 2), '#efe9dc')
    for y in (4, 6, 8): s.at('body', 'f', 3, y, '#d8b45a')
    for arm in ('arm_r', 'arm_l'): s.cloth(arm, s.skin, (10, 11), folds=.012)
    s.shoes('#2a1e16'); s.look['lively'] = .35; s.look['face'].update(eye_h=1.2, brow_h=.8, brow_w=2.6, mouth_y=25.0)
    s.tuft((-4.3, 28.4, -.9, .9, 4.6, 5.6), (4.3, 28.4, -.9, .9, 4.6, 5.6), (0, 27.8, -4.4, 8.2, 5.2, .9), (-1.3, 26.35, 4.5, 2.6, 1.0, .9, 0, 0, 10), (1.3, 26.35, 4.5, 2.6, 1.0, .9, 0, 0, -10), (-2.7, 26.0, 4.4, .9, 1.3, .8, 0, 0, 24), (2.7, 26.0, 4.4, .9, 1.3, .8, 0, 0, -24))
    s.pair('head', (2.0, 28.45, 4.75), (2.5, .22, .22), '#b9923a', patch=(1, 1)); s.pair('head', (2.0, 26.95, 4.75), (2.3, .22, .22), '#b9923a', patch=(1, 1)); s.box('head', (0, 27.9, 4.8), (1.5, .22, .22), '#b9923a', patch=(1, 1)); s.pair('head', (4.15, 28.1, 2.2), (.22, .22, 5.0), '#b9923a', patch=(1, 1))
    s.pair('chest', (1.5, 22.9, 2.75), (2.0, 1.5, .8), '#7a2f34', (0, 0, 12)); s.box('chest', (0, 22.9, 2.9), (.9, 1.0, .8), '#5d2226'); s.pair('chest', (2.2, 20.9, 2.65), (1.9, 5.6, .4), '#523f2f', (0, 0, 12), patch=(2, 3)); s.box('chest', (.9, 18.4, 2.75), (2.4, .22, .2), '#d8b45a', (0, 0, -18), patch=(1, 1)); s.box('chest', (2.9, 21.4, 2.95), (.8, .8, .2), '#3b78c2')
    s.pair('thigh', (2, 10.2, 2.4), (4.4, 3.8, .4), '#5d4836', (-3, 0, 0)); s.save()


def you():
    """Only what the player wears: head and hands are his own."""
    s = Skin('you', False, '#c69c7c', '#3a2a20', '#4a6a8a'); s.flight_suit(SUIT, ORANGE, BLUE)
    s.helmet('#dfe3e4', BLUE)
    s.box('chest', (-2.6, 21.0, 2.75), (1.9, .7, .2), '#e8e4d4'); s.pair('upper', (8.15, 21.4, 0), (.3, 2.0, 2.0), BLUE, over=ORANGE); s.save(dict(blood=.5, soot=1.1))


PEOPLE = (you, flyer, south, teo, marek, vera, ida, yuna, holt, oskar, nora, veil, guard, cook, tech)


def view(name, slim, back=False, face=''):
    """Somebody from the front, both layers."""
    im = np.asarray(Image.open(os.path.join(OUT, name + face + '.png')).convert('RGBA')).astype(float)
    p, a, out = parts(slim), 3 if slim else 4, np.zeros((34, 18, 4))
    def put(part, x, y):
        for over in (0, 1):
            px, py, w, h = p[part]['b' if back else 'f']
            if over: px += p[part]['over'][0]; py += p[part]['over'][1]
            t = im[py:py + h, px:px + w]; k = t[..., 3:] / 255
            d = out[y:y + h, x:x + w]; d[..., :3] = d[..., :3] * (1 - k) + t[..., :3] * k; d[..., 3] = np.maximum(d[..., 3], t[..., 3])
    put('head', 5, 1); put('body', 5, 9)
    r, l = ('arm_l', 'arm_r') if back else ('arm_r', 'arm_l')
    put(r, 5 - a, 9); put(l, 13, 9)
    r, l = ('leg_l', 'leg_r') if back else ('leg_r', 'leg_l')
    put(r, 5, 21); put(l, 9, 21)
    return out


if __name__ == '__main__':
    for p in PEOPLE: p()
    # nobody ever sees these, but every name needs a picture
    if len(sys.argv) > 1:
        k = 11; sheet = np.zeros((34 * k * 2, 18 * k * len(PEOPLE), 3)) + (96, 112, 128)
        for i, p in enumerate(PEOPLE):
            slim = Skin.__init__ and p.__name__ in ('vera', 'ida', 'yuna', 'nora', 'cook')
            for j, back in enumerate((False, True)):
                v = np.kron(view(p.__name__, slim, back), np.ones((k, k, 1))); a = v[..., 3:] / 255
                s = sheet[j * 34 * k:(j + 1) * 34 * k, i * 18 * k:(i + 1) * 18 * k]; s[:] = s * (1 - a) + v[..., :3] * a
        Image.fromarray(sheet.astype(np.uint8)).save(os.path.join(sys.argv[1], 'people.png'))
