"""What the television in the canteen shows: four pictures of the evening news, side by side in one file. The views of the map and of the
airliner in tools/story/views were taken from the world of the story itself.
"""
import os, sys
import cv2, numpy as np
from PIL import Image, ImageDraw
HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
from make_people import Skin
OUT = os.path.join(HERE, '../../src/main/resources/assets/b2/textures/story/')
W, H = 456, 216
BLUE, ORANGE, WHITE = (34, 72, 124), (236, 128, 36), (238, 240, 242)


def view(name, dark=1.): return Image.fromarray(np.clip(np.asarray(Image.open(os.path.join(HERE, 'views', name)).convert('RGB').resize((W, H), Image.LANCZOS), float) * dark, 0, 255).astype(np.uint8))


def sun(d, x, y, r):
    d.ellipse((x - r, y - r, x + r, y + r), fill=WHITE); r *= .7; d.ellipse((x - r, y - r, x + r, y + r), fill=ORANGE)


def frame(im, band=True):
    d = ImageDraw.Draw(im)
    if band:
        d.rectangle((0, H - 42, W, H - 14), fill=BLUE); d.rectangle((0, H - 46, W, H - 43), fill=ORANGE); d.rectangle((0, H - 13, W, H), fill=(18, 30, 50))
        for x in range(8, W, 46): d.rectangle((x, H - 8, x + 30, H - 6), fill=(120, 140, 170))
    sun(d, W - 24, 22, 13)
    d.ellipse((14, 14, 22, 22), fill=(236, 60, 48)); d.rectangle((27, 15, 52, 21), fill=(230, 232, 236))
    return im


def flags(im, x):
    d = ImageDraw.Draw(im)
    for i, (field, disc) in enumerate((((40, 88, 150), None), ((178, 46, 30), 1))):
        a = x + i * 60; d.rectangle((a, 34, a + 3, 160), fill=(210, 212, 214))
        for k in range(48):
            y = 38 + 3 * np.sin(k * .16 + i); d.line((a + 4 + k, y, a + 4 + k, y + 32), fill=tuple(int(c * (.88 + .14 * np.sin(k * .16 + i + 1))) for c in field))
        if disc is None: sun(d, a + 28, 55, 10)
        else: d.ellipse((a + 18, 45, a + 38, 65), fill=(238, 222, 178)); d.ellipse((a + 24, 45, a + 42, 63), fill=(178, 46, 30))
    return im


def studio():
    im = Image.fromarray(cv2.GaussianBlur(np.asarray(view('town.jpg', .5)), (0, 0), 5)); d = ImageDraw.Draw(im)
    for x in range(0, W, 76): d.rectangle((x, 0, x + 2, H), fill=(44, 66, 100))
    d.rectangle((250, 26, 420, 116), fill=(20, 34, 58)); im.paste(view('harbour.jpg').resize((162, 82)), (254, 30))
    # the woman who reads the news
    s = Skin('news', True, '#ecc4a6', '#8a4a26', '#4a6a58'); s.nude(); s.face(brow=.8, lips='#b85a58', lashes=True)
    s.crown(parting=2); s.locks('f', [6, 3, 1, 1, 1, 2, 3, 6]); s.crown(True, 2); s.locks('f', [8, 3, 1, 0, 0, 1, 3, 8], True)
    for p in ('body', 'arm_r', 'arm_l'): s.cloth(p, '#24508c')
    for y in range(6): s.at('body', 'f', (3, 4), y, '#f2f0ea')
    s.at('body', 'f', 2, (0, 4), '#1a3c6c'); s.at('body', 'f', 5, (0, 4), '#1a3c6c'); s.at('body', 'f', 6, 3, '#ec8024')
    a = np.clip(s.a, 0, 255).astype(np.uint8); pic = Image.fromarray(a, 'RGBA'); k = 11
    part = lambda x, y, w, h, z=k: pic.crop((x, y, x + w, y + h)).resize((w * z, h * z), Image.NEAREST)
    cx, top = 128, 34
    im.paste(part(20, 20, 8, 12), (cx - 4 * k, top + 8 * k)); im.paste(part(44, 20, 3, 12), (cx - 7 * k, top + 8 * k)); im.paste(part(36, 52, 3, 12), (cx + 4 * k, top + 8 * k))
    im.paste(part(8, 8, 8, 8), (cx - 4 * k, top))
    hair = part(40, 8, 8, 8).resize((int(8 * k * 1.1), int(8 * k * 1.1)), Image.NEAREST); im.paste(hair, (cx - hair.width // 2, top - 4), hair)
    d.rectangle((0, H - 62, W, H), fill=(206, 210, 216)); d.rectangle((0, H - 62, W, H - 58), fill=(240, 242, 244))
    return frame(im)


def liner():
    a = np.asarray(Image.open(os.path.join(HERE, 'views', 'liner.png')).convert('RGB').resize((W, H), Image.NEAREST), float); clear = (a[..., 0] > 200) & (a[..., 1] < 60) & (a[..., 2] > 200)
    y = np.linspace(0, 1, H)[:, None, None]; sky = np.array((112, 158, 214.)) * (1 - y) + np.array((226, 204, 176.)) * y
    n = sum(cv2.resize(np.random.default_rng(k).normal(0, 1, (4 * k, 7 * k)), (W, H), interpolation=cv2.INTER_CUBIC) / k for k in (1, 2, 4)); c = np.clip(n - .5, 0, 1)[..., None] * .6
    sky = sky * (1 - c) + 246 * c + 0 * a
    a[clear] = sky[clear]
    return frame(flags(Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)), 300))


def main():
    os.makedirs(OUT, exist_ok=True)
    pics = [studio(), frame(view('harbour.jpg')), liner(), frame(view('town.jpg'))]
    sheet = Image.new('RGB', (2 * W, 2 * H))
    for i, p in enumerate(pics): sheet.paste(p, (i % 2 * W, i // 2 * H))
    a = np.asarray(sheet, float) * 1.02; a[::2] *= .93      # lines of the screen
    Image.fromarray(np.clip(a, 0, 255).astype(np.uint8)).save(OUT + 'tv.png', optimize=True)
    with open(OUT + 'tv.png.mcmeta', 'w') as o: o.write('{\n  "texture": {\n    "blur": true,\n    "clamp": true\n  }\n}\n')
    print(sheet.size, os.path.getsize(OUT + 'tv.png'))


if __name__ == '__main__': main()
