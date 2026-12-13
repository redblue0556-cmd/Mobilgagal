"""Bake kendaraan bonus (satu mesh) + properti golem."""
import sys, io, json
import numpy as np
from glbtools import *
SRC = '/home/claude/model/'
OUT = '/home/claude/city-rush/assets/cars/'
EXTRA = {
  'monstertruck': dict(file='x58mofys.glb', name='Titan Monster Truck', length=6.2, yaw=0, flip=False, wb=3.2, track=3.4, wr=1.2),
  'spaceship':    dict(file='dbsbt.glb', name='Nova Hover Craft', length=4.6, yaw=90, flip=False, wb=2.6, track=1.8, wr=0.35),
}
def bake(cid, cfg, outdir=OUT):
    j, b = read_glb(SRC + cfg['file']); W, _ = world_matrices(j)
    prims = []
    for i, n in enumerate(j['nodes']):
        if 'mesh' not in n or i not in W: continue
        for p in j['meshes'][n['mesh']]['primitives']:
            pos, nor, _ = prim_world(j, b, W, i, p)
            prims.append(dict(pos=pos, nor=nor, uv=prim_uv(j, b, p), idx=prim_indices(j, b, p, len(pos)), mi=p.get('material')))
    a = np.deg2rad(cfg['yaw']); c, s = np.cos(a), np.sin(a)
    R = np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])
    if cfg['flip']: R = R @ np.diag([-1, 1, -1])
    for p in prims:
        p['pos'] = p['pos'] @ R.T; p['nor'] = p['nor'] @ R.T if p['nor'] is not None else None
    allp = np.concatenate([p['pos'] for p in prims]); mn, mx = allp.min(0), allp.max(0)
    S = cfg['length'] / (mx[2] - mn[2]); cx, cz = (mn[0] + mx[0]) / 2, (mn[2] + mx[2]) / 2
    for p in prims:
        q = p['pos'].copy(); q[:, 0] -= cx; q[:, 1] -= mn[1]; q[:, 2] -= cz; p['pos'] = (q * S).astype('f4')
        p['nor'] = (p['nor'] / np.maximum(np.linalg.norm(p['nor'], axis=1, keepdims=True), 1e-9)).astype('f4')
    allp = np.concatenate([p['pos'] for p in prims]); mn, mx = allp.min(0), allp.max(0)
    w = GLBWriter(); matcache = {}; mprims = []
    for p in prims:
        m = j['materials'][p['mi']]; pb = m['pbrMetallicRoughness']
        out = {'name': str(m.get('name')), 'extras': {'kind': 'misc'}, 'doubleSided': bool(m.get('doubleSided', False)),
               'pbrMetallicRoughness': {'baseColorFactor': pb.get('baseColorFactor', [1, 1, 1, 1]), 'metallicFactor': 0.15, 'roughnessFactor': 0.55}}
        if 'baseColorTexture' in pb:
            im = Image.open(io.BytesIO(image_bytes(j, b, j['textures'][pb['baseColorTexture']['index']]['source'])))
            data, mime, al = encode_image(im, 1024, 84)
            out['pbrMetallicRoughness']['baseColorTexture'] = {'index': w.add_image(data, mime)}
            if m.get('alphaMode') in ('MASK', 'BLEND') and al: out['alphaMode'] = 'MASK'; out['alphaCutoff'] = 0.5
        mid = w.add_material(out)
        mprims.append(dict(pos=p['pos'], nor=p['nor'], uv=p['uv'] if p['uv'] is not None else np.zeros((len(p['pos']), 2), 'f4'), idx=p['idx'], material=mid))
    w.add_node('body', w.add_mesh(mprims))
    hh = float(mx[1]); hw = float((mx[0] - mn[0]) / 2); L = float(mx[2] - mn[2])
    wr = cfg['wr']; wb = cfg['wb']; tr = cfg['track']
    meta = dict(id=cid, name=cfg['name'], length=L, width=float(mx[0] - mn[0]), height=hh, rigid=True,
        wheels={'FL': dict(pos=[tr/2, wr, wb/2], radius=wr, width=0.4), 'FR': dict(pos=[-tr/2, wr, wb/2], radius=wr, width=0.4),
                'RL': dict(pos=[tr/2, wr, -wb/2], radius=wr, width=0.4), 'RR': dict(pos=[-tr/2, wr, -wb/2], radius=wr, width=0.4)},
        headlights=[[hw*0.6, hh*0.4, float(mx[2]) - 0.1], [-hw*0.6, hh*0.4, float(mx[2]) - 0.1]],
        taillights=[[hw*0.6, hh*0.4, float(mn[2]) + 0.1], [-hw*0.6, hh*0.4, float(mn[2]) + 0.1]],
        exhaust=[[hw*0.4, hh*0.3, float(mn[2]) + 0.05], [-hw*0.4, hh*0.3, float(mn[2]) + 0.05]],
        tris=int(sum(len(p['idx']) for p in prims)))
    size = w.save(outdir + cid + '.glb', extras=meta); json.dump(meta, open(outdir + cid + '.json', 'w'), default=float)
    print(cid, size // 1024, 'KB', 'size', np.round(mx - mn, 2))
if __name__ == '__main__':
    for k, v in EXTRA.items(): bake(k, v)
