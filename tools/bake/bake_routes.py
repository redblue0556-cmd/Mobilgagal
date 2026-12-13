"""Ekstrak rute balap (centerline) dari raster jalan + minimap."""
import sys, json, numpy as np, networkx as nx
from skimage.morphology import skeletonize
from scipy import ndimage as ndi
from PIL import Image, ImageDraw
W = '/tmp/claude-0/-home-claude/f003419d-ba4f-5a11-8575-8bc6fce250a3/scratchpad/work/'
OUT = '/home/claude/city-rush/assets/maps/'
S = '/tmp/claude-0/-home-claude/f003419d-ba4f-5a11-8575-8bc6fce250a3/scratchpad/insp/'

# anchor dalam piksel raster (kolom,baris)
ANCH = {
 'sf': [(340,1025),(655,1025),(655,775),(668,665),(600,420),(600,200),(555,105),(420,30),(340,140),(340,420),
        (270,500),(270,570),(340,665),(265,700),(190,780),(190,940)],
 'mc': 'ring',
}

def build(name):
    cls = np.load(W + name + '_cls.npy'); G = np.load(W + name + '_h.npy'); grid = json.load(open(OUT + name + '/grid.json'))
    res = grid['res']; x0 = grid['x0']; z0 = grid['z0']
    road = cls == 1
    dist = ndi.distance_transform_edt(road)
    sk = skeletonize(road)
    ys, xs = np.nonzero(sk)
    node = {(int(y), int(x)) for y, x in zip(ys, xs)}
    g = nx.Graph()
    for (y, x) in node:
        for dy in (-1, 0, 1):
            for dx in (-1, 0, 1):
                if (dy or dx) and (y + dy, x + dx) in node:
                    l = (dy * dy + dx * dx) ** 0.5
                    w = l * (1 + 6.0 / (1 + dist[y, x]))
                    g.add_edge((y, x), (y + dy, x + dx), weight=w)
    pts = np.array(list(node))
    def snap(c, r):
        d = (pts[:, 0] - r) ** 2 + (pts[:, 1] - c) ** 2; k = int(np.argmin(d)); return tuple(pts[k])
    if ANCH[name] == 'ring':
        cy, cx = ndi.center_of_mass(road)
        sel = []
        for a in np.linspace(0, 2 * np.pi, 10, endpoint=False):
            dyv, dxv = np.sin(a), np.cos(a)
            proj = (pts[:, 0] - cy) * dyv + (pts[:, 1] - cx) * dxv
            perp = np.abs(-(pts[:, 0] - cy) * dxv + (pts[:, 1] - cx) * dyv)
            ok = perp < 25; k = np.argmax(np.where(ok, proj, -1e9)); sel.append(tuple(pts[k]))
        anchors = sel
    else:
        anchors = [snap(c, r) for c, r in ANCH[name]]
    path = []
    for i in range(len(anchors)):
        a, b = anchors[i], anchors[(i + 1) % len(anchors)]
        seg = nx.shortest_path(g, a, b, weight='weight')
        path += seg[:-1]
    P = np.array(path, float)
    # buang titik beruntun duplikat & u-turn kecil
    # koordinat dunia
    X = x0 + (P[:, 1] + 0.5) * res; Z = z0 + (P[:, 0] + 0.5) * res
    pw = np.stack([X, Z], 1)
    # resample + smoothing sepanjang busur (tertutup)
    def resample(pw, step):
        seg = np.linalg.norm(np.diff(np.vstack([pw, pw[:1]]), axis=0), axis=1); s = np.concatenate([[0], np.cumsum(seg)])
        L = s[-1]; n = int(L / step); t = np.linspace(0, L, n, endpoint=False)
        full = np.vstack([pw, pw[:1]])
        return np.stack([np.interp(t, s, full[:, 0]), np.interp(t, s, full[:, 1])], 1), L
    r, L = resample(pw, 2.0)
    k = int(18 / 2.0)
    pad = np.vstack([r[-k:], r, r[:k]])
    ker = np.ones(2 * k + 1) / (2 * k + 1)
    sm = np.stack([np.convolve(pad[:, 0], ker, 'valid'), np.convolve(pad[:, 1], ker, 'valid')], 1)
    sm, L = resample(sm, 5.0)
    # lebar jalan & tinggi
    cc = np.clip(((sm[:, 0] - x0) / res).astype(int), 0, grid['w'] - 1); rr = np.clip(((sm[:, 1] - z0) / res).astype(int), 0, grid['h'] - 1)
    hw = dist[rr, cc] * res
    hw = np.convolve(np.pad(hw, 6, mode='wrap'), np.ones(13) / 13, 'valid')
    hy = G[rr, cc]
    route = dict(closed=True, length=float(L), step=5.0, points=[[round(float(x), 2), round(float(z), 2)] for x, z in sm],
                 halfWidth=[round(float(v), 2) for v in hw], y=[round(float(v), 2) for v in hy])
    json.dump(route, open(OUT + name + '/route.json', 'w'))
    print(name, 'route points', len(sm), 'length m', round(L), 'halfwidth min/mean', hw.min().round(1), hw.mean().round(1))
    # overlay debug
    col = np.array([[20, 20, 24], [90, 90, 98], [40, 90, 50], [60, 70, 110]], np.uint8)[cls]
    im = Image.fromarray(col); d = ImageDraw.Draw(im)
    pp = [((x - x0) / res, (z - z0) / res) for x, z in sm]
    d.line(pp + [pp[0]], fill=(255, 220, 0), width=3)
    for i, (r_, c_) in enumerate(anchors): d.ellipse([c_ - 6, r_ - 6, c_ + 6, r_ + 6], outline=(255, 0, 0), width=2); d.text((c_ + 8, r_ - 6), str(i), fill=(255, 255, 255))
    im.save(S + name + '_route.png')
    # start grid heading
    # minimap: 2 m/px
    scale = 2.0 / res; mw = int(grid['w'] / scale); mh = int(grid['h'] / scale)
    small = cv2_resize(cls, mw, mh)
    mm = np.zeros((mh, mw, 4), np.uint8)
    mm[small == 0] = (14, 18, 28, 255); mm[small == 3] = (38, 46, 70, 255); mm[small == 2] = (30, 70, 50, 255); mm[small == 1] = (190, 198, 214, 255)
    Image.fromarray(mm, 'RGBA').save(OUT + name + '/minimap.png', optimize=True)
    json.dump(dict(scale=2.0, w=mw, h=mh, x0=grid['x0'], z0=grid['z0']), open(OUT + name + '/minimap.json', 'w'))

def cv2_resize(a, w, h):
    import cv2
    return cv2.resize(a, (w, h), interpolation=cv2.INTER_NEAREST)

if __name__ == '__main__':
    for n in (sys.argv[1:] or ['sf', 'mc']): build(n)
