"""Turns a triangulated OBJ into the mesh the mod loads: bombs become separate parts and
triangles are paired into quads (Minecraft draws entities as quads, so this halves the work)."""
import sys, collections, math

def read(path):
    v, vt, vn, parts, cur = [], [], [], collections.OrderedDict(), None
    for l in open(path):
        s = l.split()
        if not s: continue
        if s[0] == 'v': v.append(tuple(map(float, s[1:4])))
        elif s[0] == 'vt': vt.append(tuple(map(float, s[1:3])))
        elif s[0] == 'vn': vn.append(tuple(map(float, s[1:4])))
        elif s[0] == 'o': cur = parts.setdefault(s[1], [])
        elif s[0] == 'f': cur.append([tuple(int(i) - 1 for i in t.split('/')) for t in s[1:]])
    return v, vt, vn, parts

def split_stores(v, parts, pivots):
    out = collections.OrderedDict()
    for name, faces in parts.items():
        if not name.startswith('stores_'): out[name] = faces; continue
        side = name[-1]; px, py = pivots[side]
        root = {}
        def find(a):
            while root.setdefault(a, a) != a: root[a] = root[root[a]]; a = root[a]
            return a
        for f in faces:
            for t in f[1:]: root[find(t[0])] = find(f[0][0])
        groups = collections.defaultdict(list)
        for f in faces: groups[find(f[0][0])].append(f)
        buckets = collections.defaultdict(list)
        for g in groups.values():
            pts = [v[t[0]] for f in g for t in f]
            cx = sum(p[0] for p in pts) / len(pts) - px; cy = sum(p[1] for p in pts) / len(pts) - py
            buckets[round(math.degrees(math.atan2(cx, -cy)) / 45) % 8] += g
        for k in range(8): out[f'store_{side}_{k}'] = buckets[k]
        print(name, {k: len(b) for k, b in sorted(buckets.items())})
    return out

def pair(faces):
    tris = [f for f in faces if len(f) == 3]; out = [f for f in faces if len(f) == 4]
    edge = collections.defaultdict(list)
    for i, f in enumerate(tris):
        for k in range(3): edge[frozenset((f[k], f[(k + 1) % 3]))].append(i)
    nb = [[] for _ in tris]
    for e, l in edge.items():
        if len(l) == 2 and l[0] != l[1]: nb[l[0]].append((l[1], e)); nb[l[1]].append((l[0], e))
    used = [False] * len(tris); import heapq
    deg = [len(n) for n in nb]; q = [(d, i) for i, d in enumerate(deg)]; heapq.heapify(q)
    while q:
        d, i = heapq.heappop(q)
        if used[i] or d != deg[i]: continue
        c = [(deg[j], j, e) for j, e in nb[i] if not used[j]]
        used[i] = True
        if not c: out.append(tris[i]); continue
        _, j, e = min(c, key=lambda t: t[:2]); used[j] = True
        a = tris[i]
        while frozenset((a[0], a[2])) != e: a = a[1:] + a[:1]
        d4 = next(t for t in tris[j] if t not in e)
        out.append([a[0], a[1], a[2], d4])
        for t in (i, j):
            for n, _ in nb[t]:
                if not used[n]: deg[n] -= 1; heapq.heappush(q, (deg[n], n))
    return out

def write(path, v, vt, vn, parts, mtl=True):
    def s(x, n): return (f'{x:.{n}f}'.rstrip('0').rstrip('.')) or '0'
    with open(path, 'w') as o:
        if mtl: o.write('mtllib b2.mtl\n')
        for p in v: o.write('v ' + ' '.join(s(c, 4) for c in p) + '\n')
        for p in vt: o.write('vt ' + ' '.join(s(c, 5) for c in p) + '\n')
        for p in vn: o.write('vn ' + ' '.join(s(c, 3) for c in p) + '\n')
        for n, f in parts.items():
            o.write(f'o {n}\n' + ('usemtl b2_glass\n' if n == 'glass' else 'usemtl b2\n'))
            for q in f: o.write('f ' + ' '.join('/'.join(str(i + 1) for i in t) for t in q) + '\n')

if __name__ == '__main__':
    src, dst = sys.argv[1:3]
    v, vt, vn, parts = read(src)
    parts = split_stores(v, parts, {'R': (1.26, 2.89), 'L': (-1.26, 2.89)})
    before = sum(len(f) for f in parts.values())
    parts = {n: pair(f) for n, f in parts.items()}
    quads = sum(len(f) for f in parts.values())
    print(src, 'triangles', before, '-> quads', quads, f'({before / quads:.2f} per quad), single triangles', sum(len(q) == 3 for f in parts.values() for q in f))
    write(dst, v, vt, vn, parts)
