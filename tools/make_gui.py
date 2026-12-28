"""Item icons, the mod icon and the dark edge of the targeting camera (drawn with cairo at high resolution); the instruments paint themselves."""
import cairocffi as C, math, numpy as np, os
from PIL import Image, ImageFilter
A = os.path.join(os.path.dirname(os.path.abspath(__file__)), '../src/main/resources/assets/b2/'); G = A + 'textures/gui/'; os.makedirs(G, exist_ok=True)
def save(s, path, mcmeta=True):
    w, h = s.get_width(), s.get_height(); a = np.frombuffer(s.get_data(), np.uint8).reshape(h, s.get_stride() // 4, 4)[:, :w].astype(float)
    al = a[..., 3:]; rgb = np.where(al > 0, a[..., 2::-1] * 255 / np.maximum(al, 1), 255); Image.fromarray(np.concatenate([rgb, al], -1).clip(0, 255).astype(np.uint8), 'RGBA').save(path)
    if mcmeta: open(path + '.mcmeta', 'w').write('{"texture": {"blur": true, "clamp": true}}')
def surf(w, h): s = C.ImageSurface(C.FORMAT_ARGB32, w, h); c = C.Context(s); c.set_line_cap(C.LINE_CAP_ROUND); c.set_line_join(C.LINE_JOIN_ROUND); c.set_source_rgba(1, 1, 1, 1); return s, c

n = 256; yy, xx = (np.mgrid[0:n, 0:n] + .5) / n * 2 - 1
# sight camera: vignette
v = np.clip((np.hypot(xx * 1.02, yy * 1.02) - .72) / .55, 0, 1) ** 1.6 * .82; Image.fromarray((np.stack([v * 0, v * 0, v * 0, v], -1) * 255).astype(np.uint8), 'RGBA').save(G + 'sight.png'); open(G + 'sight.png.mcmeta', 'w').write('{"texture": {"blur": true, "clamp": true}}')

def plane(c):
    p = [(0, -22), (27, 9), (21, 15), (13, 8), (8, 13), (0, 7), (-8, 13), (-13, 8), (-21, 15), (-27, 9)]; c.move_to(*p[0]); [c.line_to(*q) for q in p[1:]]; c.close_path(); c.stroke_preserve(); c.fill()

# items
I = os.path.join(os.path.dirname(os.path.abspath(__file__)), 'icons/')
def item(im, name, size=64):
    b = im.getbbox(); im = im.crop(b); k = max(im.size); q = Image.new('RGBA', (k, k)); q.paste(im, ((k - im.width) // 2, (k - im.height) // 2)); q = q.resize((size - 2, size - 2), Image.LANCZOS)
    o = Image.new('RGBA', (size, size)); sh = Image.new('RGBA', (size, size)); m = q.getchannel('A'); sh.paste((10, 12, 16, 255), (1, 1), m); al = np.array(sh.filter(ImageFilter.MaxFilter(3)))[..., 3]; a = np.zeros((size, size, 4), np.uint8); a[..., :3] = (18, 21, 26); a[..., 3] = (al > 90) * 235
    o = Image.alpha_composite(Image.fromarray(a, 'RGBA'), Image.composite(o, o, sh.getchannel('A'))); o.alpha_composite(q, (1, 1)); o.save(A + f'textures/item/{name}.png')
if os.path.exists(I + 'plane.png'):
    pl = Image.open(I + 'plane.png'); item(pl, 'b2')
    s, c = surf(256, 256); c.translate(128, 128); c.set_source_rgb(.92, .20, .14); c.set_line_width(15); c.arc(0, 0, 104, 0, 7); c.stroke(); [(c.move_to(104 * math.cos(a), 104 * math.sin(a)), c.line_to(72 * math.cos(a), 72 * math.sin(a)), c.stroke()) for a in (0, math.pi / 2, math.pi, math.pi * 1.5)]
    save(s, I + 'ring.png', False); ring = Image.open(I + 'ring.png').convert('RGBA'); os.remove(I + 'ring.png'); q = pl.convert('RGBA').crop(pl.getbbox()); k = 168 / max(q.size); q = q.resize((int(q.width * k), int(q.height * k)), Image.LANCZOS); ring.alpha_composite(q, ((256 - q.width) // 2, (256 - q.height) // 2)); item(ring, 'opponent')
    item(Image.open(I + 'bomb.png'), 'bomb')
for name in ('jet', 'su57'):
    if os.path.exists(I + name + '.png'): item(Image.open(I + name + '.png'), name)
s, c = surf(256, 256); q = [(74, 250), (182, 250), (140, 8), (116, 8)]; c.move_to(*q[0]); [c.line_to(*p) for p in q[1:]]; c.close_path(); c.set_source_rgb(.20, .21, .23); c.fill()
for k in range(6):
    y0, y1 = 250 - 242 * (1 - (1 - k / 6) ** 1.0), 250 - 242 * (1 - (1 - (k + .55) / 6)); w0, w1 = 6.5 * (1 - k / 7.5), 6.5 * (1 - (k + .55) / 7.5); c.move_to(128 - w0, y0); c.line_to(128 + w0, y0); c.line_to(128 + w1, y1); c.line_to(128 - w1, y1); c.close_path(); c.set_source_rgb(.95, .95, .92); c.fill()
for sx in (-1, 1):
    c.move_to(128 + sx * 54, 250); c.line_to(128 + sx * 12, 8); c.set_source_rgb(.95, .95, .92); c.set_line_width(5); c.stroke()
    for k in range(6): t = k / 5.4; x = 128 + sx * (66 - 46 * t); y = 240 - 226 * t; c.arc(x, y, 8.5 * (1 - t * .62), 0, 7); c.set_source_rgb(1, .80, .25) if k else c.set_source_rgb(.35, 1, .45); c.fill()
buf = I + 'runway.png'; save(s, buf, False); item(Image.open(buf), 'runway_kit'); os.remove(buf)
# the order: a sheet with lines, a small aircraft and a red stamp
s, c = surf(256, 256); c.translate(128, 128); c.rotate(-.14); c.translate(-128, -128); q = [(52, 18), (176, 18), (208, 50), (208, 240), (52, 240)]; c.move_to(*q[0]); [c.line_to(*p) for p in q[1:]]; c.close_path()
gr = C.LinearGradient(52, 18, 208, 240); gr.add_color_stop_rgb(0, .98, .95, .86); gr.add_color_stop_rgb(1, .87, .81, .67); c.set_source(gr); c.fill(); c.move_to(176, 18); c.line_to(176, 50); c.line_to(208, 50); c.close_path(); c.set_source_rgb(.74, .67, .52); c.fill()
c.set_source_rgb(.27, .25, .21); c.set_line_width(9)
for y, w in ((134, 122), (158, 122), (182, 74), (206, 58)): c.move_to(69, y); c.line_to(69 + w, y); c.stroke()
c.save(); c.translate(118, 78); c.scale(1.75, 1.75); c.set_line_width(3); plane(c); c.restore()
c.save(); c.translate(172, 196); c.rotate(-.3); c.set_source_rgb(.80, .16, .11); c.set_line_width(10); c.arc(0, 0, 32, 0, 7); c.stroke(); c.move_to(0, -19); c.line_to(13, 0); c.line_to(0, 19); c.line_to(-13, 0); c.close_path(); c.fill(); c.restore()
buf = I + 'order.png'; save(s, buf, False); item(Image.open(buf), 'order'); os.remove(buf)
if os.path.exists(I + 'plane.png'):
    bg = Image.new('RGBA', (256, 256)); yy = np.linspace(0, 1, 256)[:, None, None]; grad = (np.array([92, 142, 196]) * (1 - yy) + np.array([196, 218, 236]) * yy).repeat(256, 1); bg = Image.fromarray(np.concatenate([grad, np.full((256, 256, 1), 255)], -1).astype(np.uint8), 'RGBA'); p = pl.crop(pl.getbbox()); k = 236 / max(p.size); p = p.resize((int(p.width * k), int(p.height * k)), Image.LANCZOS); bg.alpha_composite(p, ((256 - p.width) // 2, (256 - p.height) // 2)); bg.convert('RGB').save(A + 'icon.png')
