"""Makes the stand-in car of Nyx from nothing but a few dimensions: no model to download, no licence to respect.
   python3 tools/car3d/generic.py assets/car
Writes car3d.bin and its three lighter copies (here the same mesh). See docs/modele-3d.md for the file format and for
how to use a real model instead. Metres; x = right, y = up, z = towards the back, 0 = middle of the car."""
import sys, struct, numpy as np

# ---- what to change for another car
WHEEL_R, AXLE_F, AXLE_R, TRACK = .316, -1.5058, 1.1802, .755     # Car3DView.WHEEL_Y, WHEEL_ZF and WHEEL_ZR say the same thing
FRONT, BACK = -2.235, 2.27
WIDTH = [(-2.235, .60), (-2.18, .72), (-2.0, .82), (-1.6, .862), (-.9, .868), (1.2, .866), (1.8, .845), (2.1, .80), (2.22, .74), (2.27, .66)]
BELT = [(-2.235, .52), (-2.17, .62), (-2.05, .70), (-1.6, .83), (-1.0, .905), (0, .925), (1.2, .955), (2.0, .975), (2.12, .90), (2.15, .74), (2.17, .60), (2.27, .52)]      # where the windows start
TOP = [(-2.235, .54), (-2.17, .665), (-2.05, .76), (-1.6, .90), (-1.02, .985), (-.30, 1.375), (.10, 1.43), (.9, 1.43), (1.6, 1.39), (1.80, 1.345), (2.06, .99), (2.12, .915), (2.15, .75), (2.17, .61), (2.27, .535)]
LOW = [(-2.235, .30), (-2.15, .21), (-1.9, .19), (1.8, .19), (2.15, .25), (2.27, .33)]
DOOR_F, DOOR_R = (-.86, .18), (.18, 1.06)
PILLARS = [(-.86, -.80), (.12, .24), (1.02, 1.12)]      # painted strips between the side windows
GLASS_F, GLASS_B = (-1.00, -.32), (1.82, 2.05)          # windscreen, rear window
BONNET, TAILGATE = (-2.10, -1.02), (1.80, 2.165)
HINGES = [(-.87, 0, DOOR_F[0], 0, 1, 0, -62), (.87, 0, DOOR_F[0], 0, 1, 0, 62), (-.84, 0, DOOR_R[0] + .01, 0, 1, 0, -66), (.84, 0, DOOR_R[0] + .01, 0, 1, 0, 66),
          (0, .945, -1.0, 1, 0, 0, 52), (0, 1.35, 1.78, 1, 0, 0, -78)]      # pivot, axis, degrees: 4 doors, bonnet, tailgate
PAINT, GLASS, BLACK, CHROME, RIM, TIRE, CLEAR, RED, ORANGE, MIRROR, INTERIOR, PLATE, BAY, LEATHER, LINER, TRIM = range(16)
ALLOY = 20

groups = {}
def add(mat, part, v, f):
    v, f = np.asarray(v, float), np.asarray(f, int).reshape(-1, 3)
    groups.setdefault((mat, part), []).append((v, f))

def quads(n, m, off=0):
    i, j = np.meshgrid(np.arange(n - 1), np.arange(m - 1), indexing='ij'); q = (i * m + j).ravel() + off
    return np.stack([q, q + m, q + m + 1, q + 1], 1)

def lerp(t, z): return np.interp(z, *zip(*t))

# ---- the body: one outline for each z, from the floor round to the middle of the roof
def smooth(t, z):      # a soft curve through the points
    return sum(lerp(t, z + d) * w for d, w in ((-.05, .15), (-.025, .2), (0, .3), (.025, .2), (.05, .15)))
marks = sorted({FRONT, BACK, *DOOR_F, *DOOR_R, *GLASS_F, *GLASS_B, *BONNET, *TAILGATE, *[p for q in PILLARS for p in q]})
zs = np.unique(np.concatenate([np.linspace(a, b, max(2, int(np.ceil((b - a) / .022)) + 1)) for a, b in zip(marks, marks[1:])]))
SIDE, WIN, ROOF = 16, 8, 14      # how finely each stretch is cut
def outline(z):
    w, belt, top, low = smooth(WIDTH, z), smooth(BELT, z), smooth(TOP, z), smooth(LOW, z)
    top = max(top, belt + .004); cab = np.clip((top - belt) / .45, 0, 1)
    p = [(w * .55, low), (w * .90, low), (w * .975, low + .05)]
    for y in np.linspace(low + .10, belt - .02, SIDE):
        u = (y - low) / (belt - low); p.append((w * (1 - .035 * (2 * u - 1) ** 2), y))      # a gentle curve from sill to belt
    edge = w * (.955 - .045 * cab); in_ = edge - .20 * cab - (1 - cab) * .10
    for u in np.linspace(0, 1, WIN): p.append((edge + (in_ - edge) * u ** 1.15, belt + (top - .045 * cab - belt) * u * (1 if cab > .05 else .6)))
    x0, y0 = p[-1]
    for u in np.linspace(0, 1, ROOF + 1)[1:]: p.append((x0 * (1 - u), y0 + (top - y0) * (1 - (1 - u) ** 3)))
    return p
A = np.array([outline(z) for z in zs]); n, m = A.shape[:2]
V = np.stack([A[..., 0], A[..., 1], np.repeat(zs[:, None], m, 1)], 2).reshape(-1, 3)
Q = quads(n, m); zone = np.tile(np.arange(m - 1), n - 1); zc = np.repeat((zs[1:] + zs[:-1]) / 2, m - 1)
c = V[Q].mean(1); s0, s1, s2 = 2, 3 + SIDE, 3 + SIDE + WIN - 1
side, window, roof = (zone >= s0) & (zone < s1), (zone >= s1) & (zone < s2), zone >= s2
mat = np.zeros(len(Q), int); part = np.zeros(len(Q), int)
inside = lambda r: (zc > r[0]) & (zc < r[1])
mat[zone < s0] = BLACK
post = np.zeros(len(Q), bool)
for r in PILLARS: post |= inside(r)
mat[window & (zc > -.86) & (zc < 1.70) & ~post & (zone < s2 - 1)] = GLASS
mat[roof & (inside(GLASS_F) | inside(GLASS_B)) & (c[:, 0] < .62)] = GLASS
mat[(zc < -1.99) & side & (zone >= s0 + 9)] = CLEAR          # headlamps, rear lamps
mat[(zc > 1.98) & (zc < 2.165) & side & (zone >= s0 + 7)] = RED
door_f, door_r = (side | window) & inside(DOOR_F) & (c[:, 1] > .29), (side | window) & inside(DOOR_R) & (c[:, 1] > .29)
part[door_f] = 1; part[door_r] = 3
part[roof & inside(BONNET)] = 5
part[roof & inside(TAILGATE)] = 6
# wheel arches: holes, whose edge is laid exactly on a circle
ARCH = .365
hole = np.zeros(len(Q), bool); V2 = V.copy()
for a in (AXLE_F, AXLE_R):
    r = np.hypot(c[:, 1] - WHEEL_R, c[:, 2] - a); hole |= (r < ARCH) & (zone < s1) & (zone >= 1)
    d = V[:, 1:] - (WHEEL_R, a); rr = np.hypot(*d.T); near = (np.abs(rr - ARCH) < .024) & (V[:, 0] > .5) & (V[:, 1] < .75)
    V2[near, 1:] = (WHEEL_R, a) + d[near] / rr[near, None] * ARCH
V = V2; Q, mat, part = Q[~hole], mat[~hole], part[~hole]
tri = lambda q: np.concatenate([q[:, [0, 1, 2]], q[:, [0, 2, 3]]])
for k in sorted({*zip(mat, part)}):
    f = tri(Q[(mat == k[0]) & (part == k[1])])
    for sx in (1, -1):
        p = k[1] + (1 if k[1] in (1, 3) and sx > 0 else 0)
        add(k[0], p, V * (sx, 1, 1), f)
# closing the two ends and the floor
for z, i in ((FRONT, 0), (BACK, n - 1)):
    ring = A[i]; r = np.array([(x, y, z) for x, y in ring] + [(-x, y, z) for x, y in ring[::-1]]); mid = r.mean(0)
    add(BLACK, 0, np.vstack([r, mid]), [(k, (k + 1) % len(r), len(r)) for k in range(len(r))])
fl = np.array([[(sx * smooth(WIDTH, z) * .56, smooth(LOW, z), z) for sx in (-1, 1)] for z in zs]).reshape(-1, 3); add(BLACK, 0, fl, tri(quads(n, 2)))

# ---- simple solids
def box(mat, c, h, part=0):
    v = np.array([(x, y, z) for x in (-1, 1) for y in (-1, 1) for z in (-1, 1)]) * h + c
    for f in ((0, 1, 3, 2), (4, 6, 7, 5), (0, 4, 5, 1), (2, 3, 7, 6), (0, 2, 6, 4), (1, 5, 7, 3)): add(mat, part, v[list(f)], [(0, 1, 2), (0, 2, 3)])
def turned(mat, prof, at, sx, part, k=48):      # a profile (distance along x, radius) turned about the axle
    a = np.linspace(0, 2 * np.pi, k + 1); v = np.array([[(at[0] + sx * x, at[1] + r * np.cos(t), at[2] + r * np.sin(t)) for t in a] for x, r in prof])
    add(mat, part, v.reshape(-1, 3), tri(quads(len(prof), k + 1)))
def ball(mat, c, r, part=0):
    a, b = np.meshgrid(np.linspace(0, np.pi, 13), np.linspace(0, 2 * np.pi, 21), indexing='ij')
    v = np.stack([np.cos(a), np.sin(a) * np.cos(b), np.sin(a) * np.sin(b)], 2) * r + c; add(mat, part, v.reshape(-1, 3), tri(quads(13, 21)))
R = WHEEL_R - .006
for a, p in ((AXLE_F, 7), (AXLE_R, 8)):
    for sx in (-1, 1):
        at = (sx * TRACK, WHEEL_R, a)
        turned(TIRE, [(-.10, .215), (-.10, R - .03), (-.085, R - .006), (-.06, R), (.06, R), (.085, R - .006), (.10, R - .03), (.10, .222)], at, sx, p)
        turned(ALLOY, [(-.09, .212), (.04, .19), (.09, .205), (.10, .222)], at, sx, p)
        turned(BLACK, [(.0, .0), (.0, .20)], at, sx, p)
        turned(ALLOY, [(.075, .0), (.07, .05), (.02, .055)], at, sx, p)
        for k in range(5):      # spokes
            t = 2 * np.pi * k / 5; u, w = np.array([0, np.cos(t), np.sin(t)]), np.array([0, -np.sin(t), np.cos(t)])
            v = [np.array(at) + (sx * x, 0, 0) + u * r + w * s for r, wd, x in ((.03, .03, .072), (.205, .024, .088)) for s, x in ((-wd - .008, x - .05), (-wd, x), (wd, x), (wd + .008, x - .05))]
            add(ALLOY, p, v, tri(quads(2, 4)))
        ang = np.linspace(-.25, np.pi + .25, 25); v = np.array([[(sx * x, WHEEL_R + ARCH * np.sin(t), a + ARCH * np.cos(t)) for t in ang] for x in (.50, .855)]); add(BLACK, 0, v.reshape(-1, 3), tri(quads(2, 25)))
for sx in (-1, 1):
    ball(PAINT, (sx * .945, .97, -.60), (.085, .065, .05), 1 if sx < 0 else 2); box(BLACK, (sx * .87, .945, -.60), (.03, .015, .03), 1 if sx < 0 else 2)
    box(BLACK, (sx * .56, 1.408, .75), (.014, .014, .85))                       # roof rails
    box(CHROME, (sx * .868, .80, -.02), (.012, .012, .07), 1 if sx < 0 else 2); box(CHROME, (sx * .866, .81, .86), (.012, .012, .07), 3 if sx < 0 else 4)
box(BLACK, (0, .585, -2.21), (.30, .07, .03)); [box(CHROME, (0, .55 + k * .035, -2.238), (.29, .005, .008)) for k in range(3)]
box(BLACK, (0, .30, -2.235), (.50, .05, .012)); box(BLACK, (0, .33, 2.27), (.55, .05, .012))
# ---- cabin and engine, seen when something is open
box(INTERIOR, (0, .33, .35), (.70, .02, 1.25)); box(INTERIOR, (0, .80, -.72), (.72, .12, .15)); box(TRIM, (0, .50, -.10), (.10, .12, .55)); box(INTERIOR, (0, .62, 1.75), (.60, .02, .38))
for x in (-.36, .36): box(LEATHER, (x, .50, .0), (.24, .08, .26)); box(LEATHER, (x, .82, .27), (.23, .30, .06)); box(LEATHER, (x, 1.19, .30), (.12, .07, .04))
box(LEATHER, (0, .52, .82), (.62, .09, .24)); box(LEATHER, (0, .84, 1.08), (.62, .28, .06))
box(BAY, (0, .60, -1.50), (.26, .14, .34), 9); box(BAY, (.47, .62, -1.25), (.13, .09, .09), 9); box(BAY, (0, .60, -1.95), (.36, .10, .02), 9); box(BLACK, (0, .40, -1.5), (.45, .02, .50), 9)
# steering wheel (part 13), about the axis Car3DView turns it on
C, axis = np.array([-.345, .8745, -.402]), np.array([0, .36966, .92915]); up = np.cross(axis, [1, 0, 0]); ex = np.array([1., 0, 0])
a, b = np.meshgrid(np.linspace(0, 2 * np.pi, 41), np.linspace(0, 2 * np.pi, 11), indexing='ij'); rad = np.cos(a)[..., None] * ex + np.sin(a)[..., None] * up
add(LEATHER, 13, (C + rad * (.185 + .014 * np.cos(b))[..., None] + axis * (.014 * np.sin(b))[..., None]).reshape(-1, 3), tri(quads(41, 11)))
for t in (0, np.pi, np.pi * 1.5): d = np.cos(t) * ex + np.sin(t) * up; w = np.cross(axis, d) * .022; add(TRIM, 13, [C - w, C + w, C + w + d * .185, C - w + d * .185], [(0, 1, 2), (0, 2, 3)])

# ---- normals, soft occlusion, file
def normals(v, f, deg=38):
    t = v[f]; fn = np.cross(t[:, 1] - t[:, 0], t[:, 2] - t[:, 0]); size = np.linalg.norm(fn, axis=1); f, fn = f[size > 1e-10], fn[size > 1e-10]; fu = fn / np.linalg.norm(fn, axis=1, keepdims=True)
    _, w = np.unique(np.round(v / 2e-4).astype(int), axis=0, return_inverse=True); w = w.ravel()[f]
    at = {}
    for i, q in enumerate(w):
        for x in q: at.setdefault(x, []).append(i)
    lim = np.cos(np.radians(deg)); N = np.zeros((len(f), 3, 3))
    for i, q in enumerate(w):
        for k, x in enumerate(q):
            g = np.array(at[x]); d = fu[g] @ fu[i]; g = g[d > lim]; s = fn[g].sum(0); N[i, k] = s / (np.linalg.norm(s) + 1e-20)
    p, nn = v[f].reshape(-1, 3), N.reshape(-1, 3)
    u, ix, inv = np.unique(np.round(np.hstack([p * 1e5, nn * 500])).astype(int), axis=0, return_index=True, return_inverse=True)
    return p[ix], nn[ix], inv.reshape(-1, 3)
def outward(v, n, f, mat, part):      # the body is a shell: its normals point away from the middle of the car
    if part in (7, 8, 13): return v, n, f
    mid = np.stack([np.zeros(len(v)), np.full(len(v), .62), np.clip(v[:, 2], -1.7, 1.7)], 1); s = np.where(((v - mid) * n).sum(1) < 0, -1, 1)[:, None]
    return v, n * s, f
out = []
for (mat_, part_), l in sorted(groups.items()):
    off = np.cumsum([0] + [len(v) for v, _ in l]); v = np.concatenate([v for v, _ in l]); f = np.concatenate([f + o for (_, f), o in zip(l, off)])
    v, nn, f = normals(v, f)
    if mat_ in (PAINT, GLASS, CLEAR, RED): v, nn, f = outward(v, nn, f, mat_, part_)
    ao = np.clip(.35 + .9 * v[:, 1] / .8, .35, 1) * np.where(nn[:, 1] < -.5, .6, 1) * (.6 if mat_ in (INTERIOR, LEATHER, TRIM, BAY) else 1)
    assert len(v) < 65536; out.append((mat_, part_, v, nn, ao, f))
def write(path):
    with open(path, 'wb') as o:
        o.write(struct.pack('<4sii', b'NCAR', 3, len(out)))
        for h in HINGES: o.write(struct.pack('<7f', *h))
        for m_, p_, v, nn, ao, f in out:
            o.write(struct.pack('<iiii', m_, p_, len(v), f.size)); b = np.zeros(len(v), dtype=[('p', '<f4', 3), ('n', '<i2', 4)])
            b['p'] = v; b['n'][:, :3] = np.round(nn * 32767); b['n'][:, 3] = np.round(ao * 32767)
            o.write(b.tobytes()); o.write(f.astype('<u2').tobytes()); o.write(b'\0\0' if f.size % 2 else b'')
for name in ('car3d', 'car3d-motion', 'car3d-mirror', 'car3d-far'): write('%s/%s.bin' % (sys.argv[1], name))
print(sum(len(g[5]) for g in out), 'triangles,', len(out), 'groups')
