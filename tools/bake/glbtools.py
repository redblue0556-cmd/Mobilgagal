"""Pembaca GLB generik untuk pipeline bake (numpy)."""
import struct, json, io
import numpy as np
from PIL import Image

CT = {5120:'i1',5121:'u1',5122:'i2',5123:'u2',5125:'u4',5126:'f4'}
NC = {'SCALAR':1,'VEC2':2,'VEC3':3,'VEC4':4,'MAT4':16}

def read_glb(path):
    d = open(path,'rb').read()
    jl = struct.unpack('<I', d[12:16])[0]
    j = json.loads(d[20:20+jl])
    off = 20+jl
    bl = struct.unpack('<I', d[off:off+4])[0]
    return j, d[off+8:off+8+bl]

def accessor(j, b, idx):
    a = j['accessors'][idx]
    bv = j['bufferViews'][a['bufferView']] if 'bufferView' in a else None
    n = NC[a['type']]; dt = np.dtype('<'+CT[a['componentType']])
    if bv is None:
        arr = np.zeros((a['count'], n), dt)
    else:
        off = bv.get('byteOffset',0)+a.get('byteOffset',0)
        stride = bv.get('byteStride') or n*dt.itemsize
        if stride == n*dt.itemsize:
            arr = np.frombuffer(b, dtype=dt, count=a['count']*n, offset=off).reshape(a['count'], n)
        else:
            raw = np.frombuffer(b, dtype=np.uint8, count=stride*(a['count']-1)+n*dt.itemsize, offset=off)
            arr = np.lib.stride_tricks.as_strided(raw, shape=(a['count'], n*dt.itemsize), strides=(stride,1)).copy().view(dt).reshape(a['count'], n)
    if a.get('normalized'):
        info = np.iinfo(dt)
        arr = np.maximum(arr.astype('f4')/info.max, -1.0) if info.min < 0 else arr.astype('f4')/info.max
    return arr

def local_matrix(n):
    if 'matrix' in n:
        return np.array(n['matrix'], dtype='f8').reshape(4,4).T
    T = np.eye(4); T[:3,3] = n.get('translation',[0,0,0])
    x,y,z,w = n.get('rotation',[0,0,0,1])
    R = np.array([[1-2*(y*y+z*z),2*(x*y-z*w),2*(x*z+y*w)],[2*(x*y+z*w),1-2*(x*x+z*z),2*(y*z-x*w)],[2*(x*z-y*w),2*(y*z+x*w),1-2*(x*x+y*y)]])
    Rm = np.eye(4); Rm[:3,:3] = R
    S = np.diag(list(n.get('scale',[1,1,1]))+[1])
    return T@Rm@S

def world_matrices(j):
    W = {}; parent = {}
    def walk(i, P):
        W[i] = P@local_matrix(j['nodes'][i])
        for c in j['nodes'][i].get('children',[]):
            parent[c] = i; walk(c, W[i])
    for s in j['scenes'][j.get('scene',0)]['nodes']: walk(s, np.eye(4))
    return W, parent

def prim_world(j, b, W, node_idx, prim):
    """posisi & normal dunia untuk primitive (skin bind-pose bila ada)."""
    n = j['nodes'][node_idx]
    pos = accessor(j,b,prim['attributes']['POSITION']).astype('f8')
    nor = accessor(j,b,prim['attributes']['NORMAL']).astype('f8') if 'NORMAL' in prim['attributes'] else None
    if 'skin' in n and 'JOINTS_0' in prim['attributes']:
        sk = j['skins'][n['skin']]
        ibm = accessor(j,b,sk['inverseBindMatrices']).astype('f8').reshape(-1,4,4).transpose(0,2,1) if 'inverseBindMatrices' in sk else None
        J = accessor(j,b,prim['attributes']['JOINTS_0']).astype(int)
        Wt = accessor(j,b,prim['attributes']['WEIGHTS_0']).astype('f8')
        jm = np.array([W[jn]@(ibm[k] if ibm is not None else np.eye(4)) for k,jn in enumerate(sk['joints'])])  # (nj,4,4)
        ph = np.concatenate([pos, np.ones((len(pos),1))],1)
        out = np.zeros((len(pos),3))
        for c in range(4):
            m = jm[J[:,c]]                       # (N,4,4)
            out += Wt[:,c:c+1]*np.einsum('nij,nj->ni', m, ph)[:,:3]
        wp = out
        if nor is not None:
            on = np.zeros((len(pos),3))
            for c in range(4):
                m = jm[J[:,c]][:,:3,:3]
                on += Wt[:,c:c+1]*np.einsum('nij,nj->ni', m, nor)
            nor = on
        return wp, nor, True
    M = W[node_idx]
    wp = (np.concatenate([pos,np.ones((len(pos),1))],1)@M.T)[:,:3]
    if nor is not None:
        nm = np.linalg.inv(M[:3,:3]).T
        nor = nor@nm.T
    return wp, nor, False

def image_bytes(j, b, i):
    im = j['images'][i]
    bv = j['bufferViews'][im['bufferView']]
    return b[bv.get('byteOffset',0):bv.get('byteOffset',0)+bv['byteLength']]


# ======================= PENULIS GLB (output bake) =======================
class GLBWriter:
    """Menulis GLB sederhana: node (name, translation, mesh), mesh -> primitives, material, tekstur."""
    def __init__(self):
        self.bin = bytearray(); self.bvs = []; self.accs = []
        self.images = []; self.textures = []; self.materials = []; self.meshes = []; self.nodes = []
        self._imgcache = {}

    def _bv(self, data, target=None):
        while len(self.bin) % 4: self.bin += b'\0'
        bv = {'buffer':0,'byteOffset':len(self.bin),'byteLength':len(data)}
        if target: bv['target'] = target
        self.bin += data; self.bvs.append(bv); return len(self.bvs)-1

    def _acc(self, arr, ctype, typ, target, minmax=False):
        bv = self._bv(arr.tobytes(), target)
        a = {'bufferView':bv,'componentType':ctype,'count':int(len(arr)),'type':typ}
        if minmax:
            a['min'] = arr.min(0).astype(float).tolist(); a['max'] = arr.max(0).astype(float).tolist()
        self.accs.append(a); return len(self.accs)-1

    def add_image(self, jpg_or_png_bytes, mime, key=None):
        if key is not None and key in self._imgcache: return self._imgcache[key]
        bv = self._bv(jpg_or_png_bytes)
        self.images.append({'bufferView':bv,'mimeType':mime})
        self.textures.append({'source':len(self.images)-1,'sampler':0})
        idx = len(self.textures)-1
        if key is not None: self._imgcache[key] = idx
        return idx

    def add_material(self, m):
        self.materials.append(m); return len(self.materials)-1

    def add_mesh(self, prims):
        """prims: list of dict(pos,nor,uv,idx,material)"""
        out = []
        for p in prims:
            pos = np.ascontiguousarray(p['pos'], dtype='<f4')
            attrs = {'POSITION': self._acc(pos, 5126, 'VEC3', 34962, True)}
            if p.get('nor') is not None: attrs['NORMAL'] = self._acc(np.ascontiguousarray(p['nor'],dtype='<f4'), 5126, 'VEC3', 34962)
            if p.get('uv') is not None: attrs['TEXCOORD_0'] = self._acc(np.ascontiguousarray(p['uv'],dtype='<f4'), 5126, 'VEC2', 34962)
            idx = np.ascontiguousarray(p['idx']).reshape(-1)
            if len(pos) < 65536: idx = idx.astype('<u2'); ct = 5123
            else: idx = idx.astype('<u4'); ct = 5125
            ia = self._acc(idx.reshape(-1,1), ct, 'SCALAR', 34963)
            out.append({'attributes':attrs,'indices':ia,'material':p['material'],'mode':4})
        self.meshes.append({'primitives':out}); return len(self.meshes)-1

    def add_node(self, name, mesh=None, translation=None, extras=None):
        n = {'name':name}
        if mesh is not None: n['mesh'] = mesh
        if translation is not None: n['translation'] = [float(x) for x in translation]
        if extras: n['extras'] = extras
        self.nodes.append(n); return len(self.nodes)-1

    def save(self, path, extras=None):
        while len(self.bin) % 4: self.bin += b'\0'
        j = {'asset':{'version':'2.0','generator':'city-rush-bake'},'scene':0,
             'scenes':[{'nodes':list(range(len(self.nodes)))}],'nodes':self.nodes,'meshes':self.meshes,
             'materials':self.materials,'accessors':self.accs,'bufferViews':self.bvs,
             'buffers':[{'byteLength':len(self.bin)}]}
        if self.images:
            j['images'] = self.images; j['textures'] = self.textures
            j['samplers'] = [{'magFilter':9729,'minFilter':9987,'wrapS':10497,'wrapT':10497}]
        if extras: j['extras'] = extras
        js = json.dumps(j, separators=(',',':'), default=lambda o: o.item() if hasattr(o,'item') else float(o)).encode()
        while len(js) % 4: js += b' '
        total = 12+8+len(js)+8+len(self.bin)
        with open(path,'wb') as f:
            f.write(struct.pack('<III',0x46546C67,2,total))
            f.write(struct.pack('<II',len(js),0x4E4F534A)); f.write(js)
            f.write(struct.pack('<II',len(self.bin),0x004E4942)); f.write(bytes(self.bin))
        return total

def encode_image(im, maxpx, quality=84, force_png=False):
    """PIL image -> (bytes, mime). PNG bila ada alpha bermakna."""
    if max(im.size) > maxpx:
        s = maxpx/max(im.size); im = im.resize((max(1,round(im.width*s)), max(1,round(im.height*s))), Image.LANCZOS)
    has_alpha = False
    if im.mode in ('RGBA','LA','P'):
        im = im.convert('RGBA')
        a = np.array(im.getchannel('A'))
        has_alpha = a.min() < 250
    buf = io.BytesIO()
    if has_alpha or force_png:
        im.save(buf,'PNG',optimize=True); return buf.getvalue(),'image/png',has_alpha
    im.convert('RGB').save(buf,'JPEG',quality=quality,optimize=True); return buf.getvalue(),'image/jpeg',False

def prim_uv(j, b, prim):
    if 'TEXCOORD_0' in prim['attributes']:
        return accessor(j,b,prim['attributes']['TEXCOORD_0']).astype('f4')
    return None

def prim_indices(j, b, prim, nverts):
    if 'indices' in prim: return accessor(j,b,prim['indices']).astype(np.int64).reshape(-1,3)
    return np.arange(nverts).reshape(-1,3)
