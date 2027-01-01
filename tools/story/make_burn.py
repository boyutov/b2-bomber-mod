"""What fire does to a photo: an edge that is eaten away, a brown border, blisters and a crack. Laid over the picture; the burnt parts have the colour of the ashes around it."""
import os
import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../../src/main/resources/assets/b2/textures/story/burn.png')
W, H = 480, 320
r = np.random.default_rng(12)


def cloud(scale, seed):
    """Smooth noise, 0 to 1."""
    q = np.random.default_rng(seed); w, h = W // scale + 3, H // scale + 3
    im = Image.fromarray((q.random((h, w)) * 255).astype(np.uint8)).resize((w * scale, h * scale), Image.BICUBIC)
    return np.asarray(im, float)[:H, :W] / 255


n = .55 * cloud(70, 1) + .28 * cloud(26, 2) + .17 * cloud(9, 3)
y, x = np.mgrid[0:H, 0:W]
# how far it is to the edge; the fire came from the lower right corner
edge = np.minimum(np.minimum(x, W - 1 - x), np.minimum(y, H - 1 - y)).astype(float)
corner = np.hypot((W - x) / W, (H - y) / H * .8)
d = np.minimum(edge / 62 - .15, (corner - .42) * 3.1) - (n - .5) * 2.1
im = np.zeros((H, W, 4))
gone = np.clip(-d / .10, 0, 1); char = np.clip(1 - d / .42, 0, 1); brown = np.clip(1 - d / 1.25, 0, 1)
im[..., :3] = np.array([92, 52, 22.]) * (1 - char[..., None]) + np.array([20, 11, 6.]) * char[..., None]
im[..., 3] = np.clip(brown ** 1.6 * 150 + char * 110, 0, 255)
glow = np.exp(-((d - .03) / .035) ** 2)
im[..., :3] += glow[..., None] * np.array([190, 70, 14.])
im[..., :3] = im[..., :3] * (1 - gone[..., None]) + np.array([10, 7, 6.]) * gone[..., None]
im[..., 3] = np.maximum(im[..., 3], np.maximum(gone, glow) * 255)
# blisters, soot, and a fold
for _ in range(26):
    cx, cy, s = r.integers(W), r.integers(H), r.uniform(2, 9); k = np.clip(1.2 - np.hypot(x - cx, (y - cy) * 1.2) / s, 0, 1)
    im[..., 3] = np.maximum(im[..., 3], k * 120)
fold = np.abs((y - H * .40) - (x - W / 2) * .16 - 5 * np.sin(x / 31)); k = np.exp(-(fold / 1.1) ** 2)
im[..., :3] = im[..., :3] * (1 - k[..., None]) + 225 * k[..., None]; im[..., 3] = np.maximum(im[..., 3], k * 150)
os.makedirs(os.path.dirname(OUT), exist_ok=True)
Image.fromarray(np.clip(im, 0, 255).astype(np.uint8), 'RGBA').save(OUT, optimize=True)
