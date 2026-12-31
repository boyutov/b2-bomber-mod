"""Paints the effect sprites: a fireball from a small fluid simulation, smoke, flares, contrail, shock ring, ground shadow, and plain white."""
import numpy as np, os, sys
from PIL import Image
from scipy.ndimage import gaussian_filter, map_coordinates
A = os.path.join(os.path.dirname(__file__), '../src/main/resources/assets/b2/textures/')
rng = np.random.default_rng(7)

def save(path, rgba):
    os.makedirs(os.path.dirname(A + path), exist_ok=True)
    Image.fromarray((np.clip(rgba, 0, 1) * 255 + .5).astype(np.uint8), 'RGBA').save(A + path)

def fbm(n, base=4, octaves=5, seed=0, tile=False):
    r = np.random.default_rng(seed); out = np.zeros((n, n)); amp = 1
    yy, xx = np.mgrid[0:n, 0:n] / n
    for o in range(octaves):
        f = base * 2 ** o; g = r.random((f + 1, f + 1))
        if tile: g[-1] = g[0]; g[:, -1] = g[:, 0]
        x, y = xx * f, yy * f; i, j = x.astype(int), y.astype(int); u, v = x - i, y - j
        u = u * u * (3 - 2 * u); v = v * v * (3 - 2 * v)
        out += amp * ((g[j, i] * (1 - u) + g[j, i + 1] * u) * (1 - v) + (g[j + 1, i] * (1 - u) + g[j + 1, i + 1] * u) * v); amp *= .5
    out -= out.min(); return out / out.max()

# ---- fireball and smoke: a heap of lit billows, each with its own size, speed and temperature ------------------------------
def heap(m, puffs, noise, rough):
    """Height field of overlapping spheres; returns height, index of the visible puff and the edge softness."""
    yy, xx = np.mgrid[0:m, 0:m] / m - .5; H = np.full((m, m), -1.); I = np.full((m, m), -1); S = np.zeros((m, m))
    for i, (cx, cy, r, z, ox, oy) in enumerate(puffs):
        nx = map_coordinates(noise[0], [(yy * m * 1.3 + oy) % m, (xx * m * 1.3 + ox) % m], order=1, mode='wrap') - .5
        ny = map_coordinates(noise[1], [(yy * m * 1.3 + ox) % m, (xx * m * 1.3 + oy) % m], order=1, mode='wrap') - .5
        q = 1 - ((xx - cx + nx * r * rough) ** 2 + (yy - cy + ny * r * rough) ** 2) / (r * r)
        h = z + np.sqrt(np.clip(q, 0, 1)) * r; k = (q > 0) & (h > H); H[k] = h[k]; I[k] = i; S = np.maximum(S, np.clip(q * 2.4, 0, 1))
    return H, I, S, xx, yy

def down(im, size):
    q = im.shape[0] // size; pm = im.copy(); pm[..., :3] *= pm[..., 3:]; pm = pm.reshape(size, q, size, q, 4).mean((1, 3))
    return np.concatenate([pm[..., :3] / np.maximum(pm[..., 3:], 1e-3), pm[..., 3:]], -1)

def light(H, soft=1.4):
    g = gaussian_filter(np.maximum(H, -.15), soft); gy, gx = np.gradient(g * H.shape[0])
    n = 1 / np.sqrt(1 + gx * gx + gy * gy); return np.clip((-gx * -.35 + gy * .62 + .70) * n, 0, 1)

def ramp(h):
    stops = np.array([0, .16, .34, .56, .80, 1.05]); c = np.array([[.05, .012, .008], [.50, .065, .012], [.98, .27, .03], [1, .62, .12], [1, .90, .48], [1, 1, .93]])
    return np.stack([np.interp(h, stops, c[:, i]) for i in range(3)], -1)

def fireball(frames=32, size=192, m=576, seed=3):
    px = m / 288
    r = np.random.default_rng(seed); N = 54; noise = [fbm(m, 6, 5, 11, True), fbm(m, 6, 5, 12, True)]; fine = fbm(m, 10, 4, 13, True)
    an = r.random(N) * 6.283; di = r.random(N) ** .55; rad = .070 + .075 * r.random(N); zz = r.random(N) * .16; cool = .75 + .75 * r.random(N); o = r.random((N, 2)) * m; out = []
    for f in range(frames):
        t = (f + .6) / frames; e = 1 - np.exp(-5.2 * t); rise = .085 * t ** 1.3
        P = [(np.cos(an[i]) * di[i] * .285 * e, np.sin(an[i]) * di[i] * .265 * e - rise * (.4 + di[i] * .7), rad[i] * (.42 + 1.05 * (1 - np.exp(-3.4 * t))), zz[i] * e, o[i, 0] + 26 * t * px, o[i, 1] + 34 * t * px) for i in range(N)]
        H, I, S, xx, yy = heap(m, P, noise, 1.15)
        fn = map_coordinates(fine, [((yy * m - 60 * t * px) * 1.6) % m, (xx * m * 1.6) % m], order=1, mode='wrap')
        temp = np.where(I >= 0, 1.42 - 2.35 * t * cool[np.maximum(I, 0)], 0); temp = temp - .62 * (fn - .42) * (.35 + 1.3 * t) - .55 * t * np.clip(1 - (H + .05) / .22, 0, 1)
        L = light(H, 1.4 * px); smoke = np.array([.215, .195, .18]) * (.30 + 1.05 * L[..., None]) + np.array([.10, .045, .015]) * np.clip(1 - 2.0 * t, 0, 1)
        k = np.clip(temp * 3.0, 0, 1)[..., None]; c = smoke * (1 - k) + ramp(np.clip(temp, 0, 1.05)) * (.72 + .42 * L[..., None]) * k
        fade = np.clip((t - .56) / .44, 0, 1); al = S * np.clip(1.25 - 1.55 * fade - .9 * fade * (fn - .3), 0, 1) * np.clip((.5 - np.maximum(abs(xx), abs(yy))) / .05, 0, 1)
        out.append(down(np.concatenate([np.clip(c, 0, 1), gaussian_filter(al, px)[..., None]], -1), size))
    return out

def smoke(i, size=256, m=512):
    px = m / 256
    r = np.random.default_rng(40 + i); noise = [fbm(m, 4, 5, 60 + i, True), fbm(m, 4, 5, 80 + i, True)]; N = 13
    P = [(np.cos(a) * q, np.sin(a) * q, .15 + .11 * r.random(), .10 * r.random(), r.random() * m, r.random() * m) for a, q in zip(r.random(N) * 6.283, .19 * r.random(N) ** .6)]
    H, I, S, xx, yy = heap(m, P, noise, .95); L = gaussian_filter(light(H, 5.0 * px), 3.0 * px); v = .60 + .52 * L
    al = gaussian_filter(np.clip(S * 1.1, 0, 1), 9 * px) ** 1.25 * np.clip((.5 - np.hypot(xx, yy)) / .12, 0, 1) * (.80 + .35 * noise[0])
    return down(np.concatenate([np.repeat(np.clip(v, 0, 1)[..., None], 3, -1), np.clip(al, 0, 1)[..., None]], -1), size)

def radial(n, f):
    yy, xx = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1; r = np.hypot(xx, yy); return f(r, xx, yy)

if __name__ == '__main__':
    # one sheet for all puffs: 32 frames of fire, 8 kinds of smoke, 2 of vapour, a spark; Puff.Sheet knows the places
    sheet = np.zeros((1024, 2048, 4))
    def put(x, y, im): sheet[y:y + im.shape[0], x:x + im.shape[1]] = im
    for i, f in enumerate(fireball()): put(i % 8 * 192, i // 8 * 192, f)
    for i in range(8): put(i * 256, 768, smoke(i))
    white = lambda a: np.stack([np.ones_like(a)] * 3 + [np.clip(a, 0, 1)], -1)
    n = fbm(256, 4, 5, 9); put(1536, 0, white(radial(256, lambda r, x, y: np.clip(1 - r, 0, 1) ** 1.3 * (.55 + .7 * n))))
    n = fbm(256, 4, 5, 19); put(1792, 0, white(radial(256, lambda r, x, y: np.clip(1 - r, 0, 1) ** 1.2 * (.5 + .8 * n))))
    put(1536, 256, white(radial(64, lambda r, x, y: np.clip(1.15 - r, 0, 1) ** 1.6 * 1.4)))
    # transparent pixels keep the colour of their neighbours, so that filtering does not darken the edges
    a = sheet[..., 3:]; c = np.stack([gaussian_filter(sheet[..., i] * a[..., 0], 3) for i in range(3)], -1) / np.maximum(gaussian_filter(a[..., 0], 3), 1e-4)[..., None]
    sheet[..., :3] = np.where(a > .02, sheet[..., :3], np.clip(c, 0, 1)); save('effect/puffs.png', sheet)
    # white everywhere, only the alpha fades: the game mixes this layer, a darker rim would show against the sky
    halo = np.clip(radial(128, lambda r, x, y: .75 * np.exp(-(r * 5.2) ** 2) + .30 * np.clip(1 - r, 0, 1) ** 2.6 + .16 * np.clip(1 - r, 0, 1) * np.exp(-(y * 26) ** 2) + .10 * np.clip(1 - r, 0, 1) * np.exp(-(x * 30) ** 2)), 0, 1)
    save('effect/flare.png', np.stack([np.ones_like(halo)] * 3 + [halo], -1))
    save('effect/plain.png', np.ones((4, 4, 4)))
    ring = radial(256, lambda r, x, y: np.exp(-((r - .86) / .045) ** 2) * .9 + np.clip((r - .35) / .5, 0, 1) ** 2 * (r < .88) * .28)
    save('effect/shock.png', white(ring * (.75 + .4 * fbm(256, 8, 4, 31)) * (radial(256, lambda r, x, y: r) < .99)))
    # contrail: runs along the texture's X, tiles, soft at both edges
    t = fbm(256, 4, 5, 77, tile=True)[:64]; y = (np.arange(64) + .5) / 64 * 2 - 1
    trail = np.clip((1 - abs(y)[:, None] ** 1.6) * (.52 + .85 * t) - .10 * (1 - t), 0, 1) ** 1.1; save('effect/trail.png', white(trail))
    # planform shadow
    sys.path.insert(0, os.path.dirname(__file__)); import prepare_mesh as P
    v, vt, vn, parts = P.read(A + '../meshes/b2_lod1.obj'); W, H = 512, 256
    import cv2; m = np.zeros((H * 2, W * 2), np.uint8); sx, sz = W * 2 / 56., H * 2 / 28.
    for f in parts['lod1']:
        q = np.array([[(v[t[0]][0] + 28) * sx, (v[t[0]][2] + 13.6) * sz] for t in f], np.float32); cv2.fillPoly(m, [np.round(q).astype(np.int32)], 255)
    s = cv2.GaussianBlur(m, (0, 0), 7).astype(float) / 255; s = s.reshape(H, 2, W, 2).mean((1, 3)); save('effect/shadow.png', np.stack([np.zeros_like(s)] * 3 + [s], -1))
    fx = [f for f in os.listdir(A + 'effect') if f.endswith('.png')]
    for f in fx: open(A + 'effect/' + f + '.mcmeta', 'w').write('{"texture": {"blur": true, "clamp": %s}}' % ('false' if f == 'trail.png' else 'true'))
