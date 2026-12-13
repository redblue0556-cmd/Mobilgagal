"""Bake mobil: GLB mentah -> GLB game-ready (statis, meter, +Z depan, roda terpisah, tekstur kecil)."""
import sys, os, re, json, io, collections
import numpy as np
from glbtools import *

SRC = '/home/claude/model/'
OUT = sys.argv[1] if len(sys.argv) > 1 else '/home/claude/city-rush/assets/cars/'
os.makedirs(OUT, exist_ok=True)

CARS = {
 'corvette': dict(file='harlows_chevrolet_corvette_stingray_nfs_unbound.glb', name='Stingray TNR', length=4.65,
    spin=['TireBlur','BrakeDisc','rimFL_1SG1','rimFL_1SG3','rimFL_1SG7'], tire=['TireBlur'], rim=['rimFL_1SG1','rimFL_1SG3','rimFL_1SG7'],
    paint=['Main_Decal','wing_paint'], caliper=['caliper_color'], drop=['material'], front_hint=('grilla_c', +1)),
 'hammerhead': dict(file='2023_hammerhead_-_horizon_motorsport_trans-am.glb', name='Hammerhead Trans-Am', length=4.9,
    spin=['Wheel1A_3D'], tire=['Wheel1A_3D'], rim=[], paint=['PaintA'], caliper=['Caliper_color'], drop=[], front_hint=('GrilleAlpha1A', +1)),
 'franknstein': dict(file='2027_frank_stephenson_design_franknstein.glb', name='Franknstein 2027', length=4.7,
    spin=['Wheel1A'], tire=['Wheel1A'], rim=[], paint=['Paint'], caliper=['CaliperAZone'], drop=[], front_hint=None),
}

def mat_kind(name, m, cfg):
    n = name or ''
    if n in cfg['paint'] or any(x in n for x in cfg['paint'] if len(x) > 5): return 'paint'
    if any(x in n for x in cfg['caliper']): return 'caliper'
    if any(x in n for x in cfg['rim']): return 'rim'
    if any(x in n for x in cfg['tire']): return 'tire'
    ext = m.get('extensions', {})
    nl = n.lower()
    if ('glass' in nl or 'glas' in nl or 'window' in nl or 'transmission' in ' '.join(ext.keys()).lower()) and 'surr' not in nl:
        if 'red' in nl or 'orange' in nl or 'light' in nl: return 'lightglass'
        return 'glass'
    if nl.startswith('light') or 'lighta' in nl: return 'light'
    return 'misc'

def bake(cid, cfg):
    j, b = read_glb(SRC + cfg['file']); W, _ = world_matrices(j)
    prims = []
    for i, n in enumerate(j['nodes']):
        if 'mesh' not in n or i not in W: continue
        for p in j['meshes'][n['mesh']]['primitives']:
            mi = p.get('material'); m = j['materials'][mi] if mi is not None else {}
            name = m.get('name') or 'mat'
            if name in cfg['drop']: continue
            pos, nor, _ = prim_world(j, b, W, i, p)
            idx = prim_indices(j, b, p, len(pos))
            prims.append(dict(pos=pos, nor=nor, uv=prim_uv(j, b, p), idx=idx, mi=mi, m=m, name=name, node=n.get('name')))
    allp = np.concatenate([p['pos'] for p in prims])
    mn, mx = allp.min(0), allp.max(0)
    # --- arah depan
    flip = False
    if cfg['front_hint']:
        key, sgn = cfg['front_hint']
        zs = [p['pos'][:, 2].mean() - (mn[2]+mx[2])/2 for p in prims if key in p['name']]
        if zs and np.mean(zs) * sgn < 0: flip = True
        print(' front hint z', np.round(zs[:3], 4), 'flip', flip)
    # skala: panjang (z) -> target
    S = cfg['length'] / (mx[2]-mn[2])
    cx, cz = (mn[0]+mx[0])/2, (mn[2]+mx[2])/2
    def xf(pos, nor):
        q = pos.copy(); q[:, 0] -= cx; q[:, 1] -= mn[1]; q[:, 2] -= cz
        q *= S
        nn = None if nor is None else nor / np.maximum(np.linalg.norm(nor, axis=1, keepdims=True), 1e-9)
        if flip:
            q[:, 0] *= -1; q[:, 2] *= -1
            if nn is not None: nn[:, 0] *= -1; nn[:, 2] *= -1
        return q.astype('f4'), (None if nn is None else nn.astype('f4'))
    for p in prims: p['pos'], p['nor'] = xf(p['pos'], p['nor'])
    allp = np.concatenate([p['pos'] for p in prims]); mn, mx = allp.min(0), allp.max(0)
    print(' size', np.round(mx-mn, 3), 'prims', len(prims))
    # --- roda
    for p in prims:
        p['kind'] = mat_kind(p['name'], p['m'], cfg)
        p['spin'] = any(s in p['name'] for s in cfg['spin'])
        c = (p['pos'].min(0) + p['pos'].max(0)) / 2
        p['q'] = ('F' if c[2] > 0 else 'R') + ('L' if c[0] > 0 else 'R')
    wheels = {}
    for q in ('FL', 'FR', 'RL', 'RR'):
        ws = [p for p in prims if p['spin'] and p['q'] == q]
        pts = np.concatenate([p['pos'] for p in ws])
        lo, hi = pts.min(0), pts.max(0)
        wheels[q] = dict(center=((lo+hi)/2).astype(float), radius=float((hi[1]-lo[1])/2), width=float(hi[0]-lo[0]))
    print(' wheels', {k: (np.round(v['center'], 2).tolist(), round(v['radius'], 3)) for k, v in wheels.items()})
    # --- material & tekstur
    w = GLBWriter(); matmap = {}
    def texture(ti, maxpx, key, force=False):
        if ti is None: return None, False
        src = j['textures'][ti]['source']
        k = (src, maxpx)
        if k in w._imgcache: return w._imgcache[k], w._imgcache.get(('a', k), False)
        im = Image.open(io.BytesIO(image_bytes(j, b, src)))
        data, mime, alpha = encode_image(im, maxpx, 84)
        idx = w.add_image(data, mime, key=k); w._imgcache[('a', k)] = alpha
        return idx, alpha
    def get_mat(mi, m, kind, name):
        if (mi, kind) in matmap: return matmap[(mi, kind)]
        pb = m.get('pbrMetallicRoughness', {})
        col = list(pb.get('baseColorFactor', [1, 1, 1, 1]))
        out = {'name': name, 'extras': {'kind': kind}, 'doubleSided': bool(m.get('doubleSided', False)),
               'pbrMetallicRoughness': {'baseColorFactor': [round(x, 4) for x in col],
                                        'metallicFactor': round(float(pb.get('metallicFactor', 0.0)), 3),
                                        'roughnessFactor': round(float(pb.get('roughnessFactor', 0.6)), 3)}}
        alphamode = m.get('alphaMode', 'OPAQUE')
        if 'baseColorTexture' in pb:
            ti, has_alpha = texture(pb['baseColorTexture']['index'], 1024, 'c')
            out['pbrMetallicRoughness']['baseColorTexture'] = {'index': ti}
            if alphamode == 'BLEND' and not has_alpha: alphamode = 'OPAQUE'
            elif alphamode == 'BLEND' and kind not in ('glass', 'lightglass'): alphamode = 'MASK'
        if kind in ('glass', 'lightglass'):
            alphamode = 'BLEND'
            a = col[3] if col[3] < 0.99 else 0.3
            out['pbrMetallicRoughness']['baseColorFactor'][3] = round(float(min(a, 0.45)), 3) if kind == 'glass' else round(float(max(a, 0.5)), 3)
        if alphamode == 'MASK': out['alphaMode'] = 'MASK'; out['alphaCutoff'] = 0.5
        elif alphamode == 'BLEND': out['alphaMode'] = 'BLEND'
        if 'normalTexture' in m and kind not in ('glass', 'lightglass'):
            ti, _ = texture(m['normalTexture']['index'], 512, 'n')
            out['normalTexture'] = {'index': ti}
        ef = m.get('emissiveFactor')
        es = m.get('extensions', {}).get('KHR_materials_emissive_strength', {}).get('emissiveStrength', 1.0)
        if kind == 'light':
            out['emissiveFactor'] = [0.6, 0.6, 0.6]
            if 'emissiveTexture' in m:
                ti, _ = texture(m['emissiveTexture']['index'], 512, 'e'); out['emissiveTexture'] = {'index': ti}
        elif ef and kind in ('lightglass',):
            out['emissiveFactor'] = [round(min(1, x), 3) for x in ef]
        idx = w.add_material(out); matmap[(mi, kind)] = idx; return idx
    # --- gabungkan per (grup, material)
    groups = collections.defaultdict(list)
    for p in prims:
        g = ('wheel_' + p['q']) if p['spin'] else 'body'
        groups[g].append(p)
    for g in ['body', 'wheel_FL', 'wheel_FR', 'wheel_RL', 'wheel_RR']:
        origin = np.zeros(3, 'f4') if g == 'body' else wheels[g[-2:]]['center'].astype('f4')
        bymat = collections.OrderedDict()
        for p in groups[g]:
            bymat.setdefault(get_mat(p['mi'], p['m'], p['kind'], p['name']), []).append(p)
        mprims = []
        for mi2, ps in bymat.items():
            pos = []; nor = []; uv = []; idx = []; off = 0
            for p in ps:
                pos.append(p['pos'] - origin); nor.append(p['nor'] if p['nor'] is not None else np.zeros_like(p['pos']))
                uv.append(p['uv'] if p['uv'] is not None else np.zeros((len(p['pos']), 2), 'f4'))
                idx.append(p['idx'] + off); off += len(p['pos'])
            pos = np.concatenate(pos); nor = np.concatenate(nor); uv = np.concatenate(uv); idx = np.concatenate(idx)
            # pecah jika > 65535 vertex: biarkan (writer pakai uint32)
            mprims.append(dict(pos=pos, nor=nor, uv=uv, idx=idx, material=mi2))
        mesh = w.add_mesh(mprims)
        w.add_node(g, mesh, None if g == 'body' else origin)
    # lampu (heuristik)
    hw = (mx[0]-mn[0]) / 2; hh = mx[1]
    meta = dict(id=cid, name=cfg['name'], length=float(mx[2]-mn[2]), width=float(mx[0]-mn[0]), height=float(mx[1]),
        wheels={k: dict(pos=v['center'].round(4).tolist(), radius=round(v['radius'], 4), width=round(v['width'], 3)) for k, v in wheels.items()},
        headlights=[[round(hw*0.62, 3), round(hh*0.5, 3), round(mx[2]-0.15, 3)], [round(-hw*0.62, 3), round(hh*0.5, 3), round(mx[2]-0.15, 3)]],
        taillights=[[round(hw*0.6, 3), round(hh*0.55, 3), round(mn[2]+0.1, 3)], [round(-hw*0.6, 3), round(hh*0.55, 3), round(mn[2]+0.1, 3)]],
        exhaust=[[round(hw*0.4, 3), round(hh*0.28, 3), round(mn[2]+0.05, 3)], [round(-hw*0.4, 3), round(hh*0.28, 3), round(mn[2]+0.05, 3)]],
        tris=int(sum(len(p['idx']) for p in prims)))
    size = w.save(OUT + cid + '.glb', extras=meta)
    json.dump(meta, open(OUT + cid + '.json', 'w'), default=lambda o: float(o))
    print(' ->', cid, size // 1024, 'KB', 'tris', meta['tris'])
    return meta

if __name__ == '__main__':
    only = sys.argv[2:] or list(CARS)
    for cid in only:
        print('==', cid); bake(cid, CARS[cid])
