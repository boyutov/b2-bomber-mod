"""The BK-52 in the colours of the two countries of the story: the air force of Norvel in the blue of the sea with the orange sun, that of
Meridan in sand with the crescent. The same drawing as in make_fighter.py with other colours and other marks.
"""
import math, os, sys
import numpy as np
from PIL import Image
sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), '..'))
import make_fighter as f

WHITE = (.94, .94, .92)


def disc(c, x, y, r, colour):
    c.arc(x, y, r, 0, 2 * math.pi); c.set_source_rgb(*colour); c.fill()


def sun(c, z, x, size, turn=0.):
    """The orange sun of the north on a white ground, with rays."""
    c.save(); c.translate(z, x); c.rotate(turn)
    disc(c, 0, 0, .56 * size, WHITE)
    for k in range(12):
        a, b = k * math.pi / 6, .085
        f.poly(c, [(.36 * size * math.cos(a - b), .36 * size * math.sin(a - b)), (.50 * size * math.cos(a), .50 * size * math.sin(a)), (.36 * size * math.cos(a + b), .36 * size * math.sin(a + b))], f.RED)
    disc(c, 0, 0, .31 * size, f.RED)
    c.restore()


def crescent(c, z, x, size, turn=0.):
    """The pale crescent of the south on a red ground."""
    c.save(); c.translate(z, x); c.rotate(turn)
    disc(c, 0, 0, .56 * size, (.93, .87, .70)); disc(c, 0, 0, .49 * size, f.RED); disc(c, 0, 0, .35 * size, (.93, .87, .70)); disc(c, .13 * size, 0, .29 * size, f.RED)
    c.restore()


LIVERIES = dict(
    north=dict(LIGHT=(.71, .775, .83), MID=(.36, .49, .645), DARK=(.165, .285, .455), BELLY=(.78, .82, .85), RED=(.93, .47, .09), badge=sun),
    south=dict(LIGHT=(.77, .665, .475), MID=(.595, .465, .305), DARK=(.41, .315, .205), BELLY=(.70, .745, .765), RED=(.70, .165, .105), badge=crescent))


def main():
    near = f.build(1); seen = f.surface(near)
    for name, look in LIVERIES.items():
        light, mid, dark = f.LIGHT, f.MID, f.DARK
        for k, v in look.items(): setattr(f, k, v)
        f.SPLINTERS = [({mid: look['MID'], dark: look['DARK'], light: look['LIGHT']}[colour], p) for colour, p in f.SPLINTERS]
        im = Image.fromarray(f.dressed(near, seen, '07', '31'))
        # those of the south are only seen from afar
        if name == 'south': im = im.resize((f.W // 2, f.H // 2), Image.LANCZOS)
        im.save(f.A + f'textures/entity/fighter_{name}.png', optimize=True)
        with open(f.A + f'textures/entity/fighter_{name}.png.mcmeta', 'w') as o: o.write('{\n  "texture": {\n    "blur": true,\n    "clamp": true\n  }\n}\n')
        print(name, im.size)


if __name__ == '__main__': main()
