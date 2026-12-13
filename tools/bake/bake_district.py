"""Bake distrik kota: GLB mentah -> potongan render (GLB) + raster permukaan (PNG+JSON)."""
import sys, os, json, io, collections, re
import numpy as np, cv2
from scipy import ndimage as ndi
from glbtools import *

SRC = '/home/claude/model/'
OUT = '/home/claude/city-rush/assets/maps/'

def base(n): return (n or '').split('.')[0]

# ---- klasifikasi: (aksi, tag). aksi: drop | road | walk | solid | deco | water | terrain
def classify_sf(mat, node):
    b = base(mat); nl = (node or '').lower()
    if b.startswith(('Mat_', 'Mini', 'Flash')) or b.endswith('_LOD') or '_LOD' in (mat or '') or 'LOD' in nl: return 'drop', ''
    if b in ('Streets_01_Atlas', 'Rampas', 'Concrete_01'): return 'road', 'road'
    if b in ('Pavement_01', 'Pavement_02', 'Pavement_03', 'Pavement_04', 'Grass_01', 'NY_Grass_01'): return 'walk', 'walk'
    if b == 'Water_01': return 'water', 'water'
    if b in ('Terrain_01', 'Island_01'): return 'terrain', 'terrain'
    if b in ('Hedge_01', 'Wall_11', 'Border_01', 'NY_Border_01', 'Trees_Trunk_01'): return 'solid_always', 'prop'
    if b in ('Trees_Atlas_01', 'City_01_Props_01', 'SF_Workshop_Sign', 'Trials_Atlas_01', 'Default_Material'): return 'deco', 'prop'
    if b == 'City_01_Bridge_01': return 'deco', 'prop'
    return 'solid', 'building'

def classify_mc(mat, node):
    n = (node or '').lower()
    if n.startswith('roads'): return 'road', 'road'
    if n.startswith('bridge'): return 'road', 'road'
    if n.startswith(('markup', 'dec')): return 'deco', 'marking'
    if n.startswith('terrain_5'): return 'walk', 'walk'
    if n.startswith('terrain'): return 'terrain', 'terrain'   # sungai / tebing: tidak bisa dikendarai
    if n.startswith('pillars'): return 'deco', 'prop'
    if n.startswith(('borders', 'fences')): return 'solid_always', 'prop'
    if n.startswith('plane.061'): return 'drop', ''
    return 'solid', 'building'

DISTRICTS = {
  'sf': dict(src='car_driving_simulator_sf_-_san_francisco.glb', scale=1.0, classify=classify_sf,
             clip=(-290, 410, -540, 530), yref=42.0, res=1.0, tex_max=1024),
  'mc': dict(src='modern_city_block.glb', scale=0.01, classify=classify_mc,
             clip=(-322, 122, -58, 375), yref=None, res=0.75, tex_max=1024),
}

def tri_raster_height(tri_px, tri_y, H, A, x0=0):
    """Isi array tinggi A (maks) pada segitiga; tri_px: (3,2) koordinat sel; tri_y: (3,)"""
    (x1, y1), (x2, y2), (x3, y3) = tri_px
    minx = max(int(np.floor(min(x1, x2, x3))), 0); maxx = min(int(np.ceil(max(x1, x2, x3))), A.shape[1] - 1)
    miny = max(int(np.floor(min(y1, y2, y3))), 0); maxy = min(int(np.ceil(max(y1, y2, y3))), A.shape[0] - 1)
    if maxx < minx or maxy < miny: return
    den = (y2 - y3) * (x1 - x3) + (x3 - x2) * (y1 - y3)
    if abs(den) < 1e-9: return
    xs = np.arange(minx, maxx + 1) + 0.5; ys = np.arange(miny, maxy + 1) + 0.5
    X, Y = np.meshgrid(xs, ys)
    l1 = ((y2 - y3) * (X - x3) + (x3 - x2) * (Y - y3)) / den
    l2 = ((y3 - y1) * (X - x3) + (x1 - x3) * (Y - y3)) / den
    l3 = 1 - l1 - l2
    eps = -0.02
    m = (l1 >= eps) & (l2 >= eps) & (l3 >= eps)
    if not m.any(): return
    yv = l1 * tri_y[0] + l2 * tri_y[1] + l3 * tri_y[2]
    sub = A[miny:maxy + 1, minx:maxx + 1]
    sub[m] = np.maximum(sub[m], yv[m])

def bake(name):
    cfg = DISTRICTS[name]
    j, b = read_glb(SRC + cfg['src']); W, _ = world_matrices(j)
    S = cfg['scale']
    prims = []
    for i, n in enumerate(j['nodes']):
        if 'mesh' not in n or i not in W: continue
        for p in j['meshes'][n['mesh']]['primitives']:
            mi = p.get('material'); m = j['materials'][mi] if mi is not None else {}
            mname = m.get('name')
            act, tag = cfg['classify'](mname, n.get('name'))
            if act == 'drop': continue
            pos, nor, _ = prim_world(j, b, W, i, p); pos = pos * S
            idx = prim_indices(j, b, p, len(pos))
            prims.append(dict(pos=pos.astype('f4'), nor=(nor.astype('f4') if nor is not None else None), uv=prim_uv(j, b, p), idx=idx,
                              mi=mi, m=m, act=act, tag=tag, mname=mname))
    # tinggi referensi & pusat
    x0c, x1c, z0c, z1c = cfg['clip']
    roads = [p for p in prims if p['act'] == 'road']
    ry = np.concatenate([p['pos'][:, 1] for p in roads])
    yref = cfg['yref'] if cfg['yref'] is not None else float(np.percentile(ry, 5))
    cx, cz = (x0c + x1c) / 2, (z0c + z1c) / 2
    for p in prims:
        p['pos'][:, 0] -= cx; p['pos'][:, 2] -= cz; p['pos'][:, 1] -= yref
    x0, x1, z0, z1 = x0c - cx, x1c - cx, z0c - cz, z1c - cz
    res = cfg['res']; Wc = int(np.ceil((x1 - x0) / res)); Hc = int(np.ceil((z1 - z0) / res))
    print(name, 'prims', len(prims), 'grid', Wc, Hc, 'yref', yref, 'center', cx, cz)
    to_px = lambda pts: np.stack([(pts[:, 0] - x0) / res, (pts[:, 2] - z0) / res], 1)
    # --- tinggi tanah drivable
    G = np.full((Hc, Wc), -1e9, 'f4'); cls = np.zeros((Hc, Wc), np.uint8)
    for want, cval in (('walk', 2), ('road', 1)):
        for p in prims:
            if p['act'] != want: continue
            P = to_px(p['pos']); Y = p['pos'][:, 1]
            for t in p['idx']:
                tri = P[t]
                if tri[:, 0].max() < 0 or tri[:, 1].max() < 0 or tri[:, 0].min() > Wc or tri[:, 1].min() > Hc: continue
                tri_raster_height(tri, Y[t], None, G)
        # kelas: sel yang terisi oleh tipe ini
    # kelas dari mask tiap tipe (road menimpa walk)
    for want, cval in (('walk', 2), ('road', 1)):
        mk = np.zeros((Hc, Wc), np.uint8)
        for p in prims:
            if p['act'] != want: continue
            P = to_px(p['pos'])
            for t in p['idx']:
                cv2.fillConvexPoly(mk, np.round(P[t] * 1).astype(np.int32), 1)
        cls[mk > 0] = cval
    drivable = cls > 0
    # isi lubang tinggi dari tetangga terdekat
    valid = G > -1e8
    if valid.any():
        idxs = ndi.distance_transform_edt(~valid, return_distances=False, return_indices=True)
        G = G[idxs[0], idxs[1]]
    # --- solid
    solid = np.zeros((Hc, Wc), np.uint8)
    for p in prims:
        if p['act'] not in ('solid', 'solid_always'): continue
        P = to_px(p['pos']); Y = p['pos'][:, 1]
        for t in p['idx']:
            if p['act'] == 'solid':
                cxp, czp = P[t].mean(0)
                gx, gz = int(np.clip(cxp, 0, Wc - 1)), int(np.clip(czp, 0, Hc - 1))
                if Y[t].max() - G[gz, gx] < 2.5: continue          # objek rendah/rata tidak menghalangi
            cv2.fillConvexPoly(solid, np.round(P[t]).astype(np.int32), 1)
    # solid menimpa hanya di luar jalan inti: jalan tetap jalan (kecuali jelas solid_always)
    cls_final = cls.copy()
    road_core = ndi.binary_erosion(cls == 1, iterations=1)
    cls_final[(solid > 0) & ~road_core] = 3
    # di luar area drivable & bukan solid => void(0), sudah 0
    print(' road cells', int((cls_final == 1).sum()), 'walk', int((cls_final == 2).sum()), 'solid', int((cls_final == 3).sum()))
    # --- simpan raster
    gmin = float(np.percentile(G[drivable], 0.1)) - 1 if drivable.any() else 0.0
    gmax = float(np.percentile(G[drivable], 99.9)) + 1 if drivable.any() else 1.0
    q = np.clip((G - gmin) / (gmax - gmin) * 65535, 0, 65535).astype(np.uint16)
    rgba = np.zeros((Hc, Wc, 4), np.uint8)
    rgba[..., 0] = cls_final; rgba[..., 1] = (q >> 8); rgba[..., 2] = (q & 255); rgba[..., 3] = 255
    os.makedirs(OUT + name, exist_ok=True)
    Image.fromarray(rgba, 'RGBA').save(OUT + name + '/grid.png', optimize=True)
    grid = dict(x0=x0, z0=z0, res=res, w=Wc, h=Hc, hmin=gmin, hmax=gmax)
    json.dump(grid, open(OUT + name + '/grid.json', 'w'))
    np.save('/tmp/claude-0/-home-claude/f003419d-ba4f-5a11-8575-8bc6fce250a3/scratchpad/work/%s_cls.npy' % name, cls_final)
    np.save('/tmp/claude-0/-home-claude/f003419d-ba4f-5a11-8575-8bc6fce250a3/scratchpad/work/%s_h.npy' % name, G)
    # --- potongan render
    TILE = 160.0
    w = GLBWriter(); tex_cache = {}
    def tex(ti):
        k = ti
        if k in tex_cache: return tex_cache[k]
        im = Image.open(io.BytesIO(image_bytes(j, b, j['textures'][ti]['source'])))
        data, mime, alpha = encode_image(im, cfg['tex_max'], 80)
        idx = w.add_image(data, mime); tex_cache[k] = (idx, alpha); return tex_cache[k]
    mat_cache = {}
    def get_mat(p):
        key = (p['mi'], p['tag'])
        if key in mat_cache: return mat_cache[key]
        m = p['m']; pb = m.get('pbrMetallicRoughness', {})
        out = {'name': str(p['mname']), 'extras': {'kind': p['tag']}, 'doubleSided': True,
               'pbrMetallicRoughness': {'baseColorFactor': [round(x, 4) for x in pb.get('baseColorFactor', [1, 1, 1, 1])],
                                        'metallicFactor': 0.0, 'roughnessFactor': 0.9 if p['tag'] != 'road' else 0.85}}
        am = m.get('alphaMode', 'OPAQUE')
        if 'baseColorTexture' in pb:
            ti, alpha = tex(pb['baseColorTexture']['index'])
            out['pbrMetallicRoughness']['baseColorTexture'] = {'index': ti}
            if am == 'BLEND' and not alpha: am = 'OPAQUE'
            elif am == 'BLEND': am = 'MASK'
        if p['tag'] == 'water': am = 'OPAQUE'
        if am == 'MASK': out['alphaMode'] = 'MASK'; out['alphaCutoff'] = 0.5
        mat_cache[key] = w.add_material(out); return mat_cache[key]
    buckets = collections.defaultdict(list)   # (tx,tz,mat) -> list of (pos,nor,uv,idx)
    for p in prims:
        tri = p['pos'][p['idx']]
        cen = tri.mean(1)
        tx = np.floor((cen[:, 0] - x0) / TILE).astype(int); tz = np.floor((cen[:, 2] - z0) / TILE).astype(int)
        if p['act'] in ('water', 'terrain'): tx[:] = -999; tz[:] = -999   # satu node besar
        key = tx * 100000 + tz
        mid = get_mat(p)
        for k in np.unique(key):
            sel = key == k
            ti = p['idx'][sel]
            u, inv = np.unique(ti.reshape(-1), return_inverse=True)
            nor = p['nor'][u] if p['nor'] is not None else np.zeros((len(u), 3), 'f4')
            uv = p['uv'][u] if p['uv'] is not None else np.zeros((len(u), 2), 'f4')
            buckets[(int(tx[sel][0]), int(tz[sel][0]), mid)].append((p['pos'][u], nor, uv, inv.reshape(-1, 3)))
    bytile = collections.defaultdict(list)
    for (tx, tz, mid), lst in buckets.items(): bytile[(tx, tz)].append((mid, lst))
    ntri = 0; nprim = 0
    for (tx, tz), items in sorted(bytile.items()):
        allpos = np.concatenate([a[0] for mid, lst in items for a in lst])
        origin = ((allpos.min(0) + allpos.max(0)) / 2).astype('f4')
        mprims = []
        for mid, lst in items:
            pos = []; nor = []; uv = []; idx = []; off = 0
            for (pp, nn, uu, ii) in lst:
                pos.append(pp - origin); nor.append(nn); uv.append(uu); idx.append(ii + off); off += len(pp)
            pos = np.concatenate(pos); nor = np.concatenate(nor); uv = np.concatenate(uv); idx = np.concatenate(idx)
            mprims.append(dict(pos=pos, nor=nor, uv=uv, idx=idx, material=mid)); ntri += len(idx); nprim += 1
        mesh = w.add_mesh(mprims)
        w.add_node('t_%d_%d' % (tx, tz) if tx != -999 else 'ground_big', mesh, origin)
    meta = dict(name=name, grid=grid, tris=int(ntri), prims=nprim)
    size = w.save(OUT + name + '/city.glb', extras=meta)
    print(' city.glb', size // 1024, 'KB; tris', ntri, 'prims', nprim, 'tiles', len(bytile))
    return cls_final, G, grid

if __name__ == '__main__':
    for n in (sys.argv[1:] or DISTRICTS): bake(n)
