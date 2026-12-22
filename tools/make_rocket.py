"""The rocket of the air combat: a small invented shape and its texture."""
import math, os
import numpy as np
from PIL import Image, ImageFilter
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/b2/')
N = 12
# profile: distance from the middle along the nose (-z), radius, place on the texture 0..1
P = [(-1.75, .0, 0), (-1.62, .07, .05), (-1.38, .125, .13), (-1.1, .15, .2), (-.6, .15, .34), (.9, .15, .78), (1.35, .15, .9), (1.5, .11, .95), (1.42, .0, 1)]
v, vt, vn, f = [], [], [], []
for i, (z, r, u) in enumerate(P):
    a, b = P[max(i - 1, 0)], P[min(i + 1, len(P) - 1)]; dz, dr = b[0] - a[0], b[1] - a[1]; l = math.hypot(dz, dr) or 1
    for k in range(N + 1):
        t = 2 * math.pi * k / N; c, s = math.cos(t), math.sin(t)
        v.append((r * c, r * s, z)); vn.append((c * dz / l, s * dz / l, -dr / l)); vt.append((u, .5 * k / N + .5))
for i in range(len(P) - 1):
    for k in range(N): a = i * (N + 1) + k + 1; f.append((a, a + 1, a + N + 2, a + N + 1))
def fin(t, z0, z1, z2, z3, out):
    c, s = math.cos(t), math.sin(t); o = len(v)
    for r, z, uv in ((.14, z0, (0, 0)), (.14, z1, (1, 0)), (out, z3, (1, .45)), (out, z2, (.35, .45))): v.append((r * c, r * s, z)); vn.append((-s, c, 0)); vt.append(uv)
    f.append((o + 1, o + 2, o + 3, o + 4))
for k in range(4): fin(math.pi / 4 + k * math.pi / 2, .75, 1.45, 1.2, 1.55, .52); fin(math.pi / 4 + k * math.pi / 2, -.75, -.35, -.5, -.32, .33)
with open(A + 'meshes/rocket.obj', 'w') as o:
    o.write('o rocket\n')
    for n, l, d in (('v', v, 4), ('vt', vt, 4), ('vn', vn, 3)):
        for p in l: o.write(n + ' ' + ' '.join(f'{x:.{d}f}' for x in p) + '\n')
    for q in f: o.write('f ' + ' '.join(f'{i}/{i}/{i}' for i in q) + '\n')
# texture: the body in the upper half (u along the rocket), the fins in the lower one
W, H = 256, 128; g = np.random.default_rng(3).normal(0, 3, (H, W, 1)); im = np.full((H, W, 3), 226.) + g
u = np.arange(W) / W
im[:H // 2, u < .155] = (196, 44, 36); im[:H // 2, (u > .30) & (u < .325)] = (40, 42, 46); im[:H // 2, (u > .70) & (u < .74)] = (214, 150, 40); im[:H // 2, u > .93] = (34, 34, 36)
im[H // 2:, :] = np.full((H // 2, W, 3), 206.) + g[H // 2:]; im[H // 2:, :10] = im[H // 2:, -8:] = (120, 122, 126)
for x in (52, 116, 176, 212): im[:H // 2, x] -= 46
Image.fromarray(im.clip(0, 255).astype(np.uint8)).filter(ImageFilter.GaussianBlur(.6)).save(A + 'textures/entity/rocket.png')
print(len(v), 'vertices', len(f), 'faces')
