"""Packs the pictures of the mod tighter.

    pip install pyoxipng pillow numpy
    python3 tools/pack_textures.py

The grain in the paint of the aircraft is what takes the room. Its shades are rounded to steps of four out of 255, at most
two beside the old value, which nobody can see and which halves the files. Everything else keeps every pixel. Run it after
the textures have been drawn again; a second run changes nothing.
"""
import glob, os
from concurrent.futures import ProcessPoolExecutor

import numpy as np
import oxipng
from PIL import Image

HERE = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources')
# not the cockpits and the black drone: in the dark such a step would be seen
PAINT = {n: 4 for n in ('b2', 'su57', 'fighter', 'fighter_north', 'fighter_south', 'liner', 'raider')} | {'b2_n': 2, 'b2_s': 2}


def pack(path):
    before, name = os.path.getsize(path), os.path.splitext(os.path.basename(path))[0]
    if name in PAINT and os.path.basename(os.path.dirname(path)) == 'entity':
        im = Image.open(path)
        a = np.asarray(im.convert('RGBA')).astype(int)
        step, paint = PAINT[name], a[..., :3]
        a[..., :3] = np.minimum((paint + step // 2) // step * step, 255 // step * step)
        a = a.astype(np.uint8)
        Image.fromarray(a[..., :3] if (a[..., 3] == 255).all() else a).save(path)
    oxipng.optimize(path, level=5)
    return path, before, os.path.getsize(path)


if __name__ == '__main__':
    files = [f for f in glob.glob(os.path.join(HERE, '**/*.png'), recursive=True) if os.path.getsize(f) > 20000]
    with ProcessPoolExecutor() as pool: done = list(pool.map(pack, sorted(files, key=os.path.getsize, reverse=True)))
    for path, before, after in done: print(f'{os.path.basename(path):24} {before // 1024:6} -> {after // 1024:5} KB')
    print(f'{len(done)} pictures, {sum(d[1] for d in done) / 1e6:.1f} -> {sum(d[2] for d in done) / 1e6:.1f} MB')
