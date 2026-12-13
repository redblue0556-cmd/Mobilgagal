/* Pemuat aset: GLB hasil bake (statis, banyak mesh/material), JSON, raster. Tanpa library tambahan. */
CR.BASE = CR.BASE || './';
CR.url = p => CR.BASE + p;

CR.Assets = (function () {
  const cache = {};
  let renderer = null, maxAniso = 4;
  const TYPED = { 5126: Float32Array, 5125: Uint32Array, 5123: Uint16Array, 5121: Uint8Array };
  const NCOMP = { SCALAR: 1, VEC2: 2, VEC3: 3, VEC4: 4 };

  function init(r, quality) { renderer = r; maxAniso = Math.min(r.capabilities.getMaxAnisotropy(), quality === 'high' ? 8 : quality === 'low' ? 1 : 4); }

  async function fetchBuf(url, onBytes) {
    const res = await fetch(url);
    if (!res.ok) throw new Error('Gagal memuat ' + url + ' (HTTP ' + res.status + ')');
    if (!onBytes || !res.body || !res.body.getReader) return res.arrayBuffer();
    const reader = res.body.getReader(), chunks = []; let got = 0;
    for (;;) { const { done, value } = await reader.read(); if (done) break; chunks.push(value); got += value.length; onBytes(got); }
    const out = new Uint8Array(got); let o = 0; for (const c of chunks) { out.set(c, o); o += c.length; }
    return out.buffer;
  }
  async function fetchJSON(url) { const r = await fetch(url); if (!r.ok) throw new Error('Gagal memuat ' + url); return r.json(); }

  /* Parse GLB -> struktur ringan (geometri sudah dibuat, tekstur didekode) */
  async function parseGLB(buf) {
    const dv = new DataView(buf);
    if (dv.getUint32(0, true) !== 0x46546C67) throw new Error('Bukan berkas GLB');
    const jl = dv.getUint32(12, true);
    const json = JSON.parse(new TextDecoder().decode(new Uint8Array(buf, 20, jl)));
    const bin = 20 + jl + 8;
    const view = (idx) => {
      const a = json.accessors[idx], bv = json.bufferViews[a.bufferView], T = TYPED[a.componentType];
      return new T(buf, bin + (bv.byteOffset || 0) + (a.byteOffset || 0), a.count * NCOMP[a.type]);
    };
    const texP = (json.textures || []).map((t) => {
      const im = json.images[t.source], bv = json.bufferViews[im.bufferView];
      const blob = new Blob([new Uint8Array(buf, bin + (bv.byteOffset || 0), bv.byteLength)], { type: im.mimeType });
      return new Promise((res) => {
        const img = new Image();
        img.onload = () => { URL.revokeObjectURL(img.src); res(img); };
        img.onerror = () => res(null);
        img.src = URL.createObjectURL(blob);
      });
    });
    const imgs = await Promise.all(texP);
    const texCache = {};
    const getTex = (ref, srgb) => {
      if (!ref || imgs[ref.index] == null) return null;
      const k = ref.index + (srgb ? 's' : 'l');
      if (texCache[k]) return texCache[k];
      const t = new THREE.Texture(imgs[ref.index]);
      t.flipY = false; t.wrapS = t.wrapT = THREE.RepeatWrapping; t.anisotropy = maxAniso;
      if (srgb) t.encoding = THREE.sRGBEncoding;
      t.needsUpdate = true; texCache[k] = t; return t;
    };
    const meshes = json.meshes.map((m) => m.primitives.map((p) => {
      const g = new THREE.BufferGeometry();
      g.setAttribute('position', new THREE.BufferAttribute(view(p.attributes.POSITION), 3));
      if (p.attributes.NORMAL != null) g.setAttribute('normal', new THREE.BufferAttribute(view(p.attributes.NORMAL), 3));
      else g.computeVertexNormals();
      if (p.attributes.TEXCOORD_0 != null) g.setAttribute('uv', new THREE.BufferAttribute(view(p.attributes.TEXCOORD_0), 2));
      g.setIndex(new THREE.BufferAttribute(view(p.indices), 1));
      g.computeBoundingSphere();
      return { geometry: g, material: p.material };
    }));
    const materials = (json.materials || []).map((d) => {
      const pb = d.pbrMetallicRoughness || {};
      return { name: d.name, kind: (d.extras && d.extras.kind) || 'misc', color: pb.baseColorFactor || [1, 1, 1, 1],
        metal: pb.metallicFactor == null ? 0 : pb.metallicFactor, rough: pb.roughnessFactor == null ? 0.7 : pb.roughnessFactor,
        map: getTex(pb.baseColorTexture, true), normalMap: getTex(d.normalTexture, false), emissiveMap: getTex(d.emissiveTexture, true),
        emissive: d.emissiveFactor || null, alphaMode: d.alphaMode || 'OPAQUE', cutoff: d.alphaCutoff == null ? 0.5 : d.alphaCutoff, double: !!d.doubleSided };
    });
    const nodes = json.nodes.map((n) => ({ name: n.name, mesh: n.mesh, pos: n.translation || [0, 0, 0] }));
    return { nodes, meshes, materials, extras: json.extras || {} };
  }

  /* Bangun THREE.Material dari definisi. over = override { color, kind, finish } */
  function makeMaterial(d, over) {
    over = over || {};
    const kind = over.kind || d.kind;
    const p = { name: d.name, side: d.double ? THREE.DoubleSide : THREE.FrontSide };
    p.color = new THREE.Color(d.color[0], d.color[1], d.color[2]);
    if (d.map) p.map = d.map;
    if (d.normalMap) p.normalMap = d.normalMap;
    p.roughness = d.rough; p.metalness = d.metal;
    if (d.alphaMode === 'MASK') p.alphaTest = d.cutoff;
    if (d.alphaMode === 'BLEND') { p.transparent = true; p.opacity = d.color[3]; p.depthWrite = false; }
    let M = THREE.MeshStandardMaterial;
    switch (kind) {
      case 'paint': {
        M = THREE.MeshPhysicalMaterial; const f = over.finish || CR.FINISHES[0];
        p.metalness = f.metal; p.roughness = f.rough; p.clearcoat = f.clear; p.clearcoatRoughness = 0.06; p.envMapIntensity = 1.25;
        if (over.color) p.color = over.color.clone(); break; }
      case 'glass': M = THREE.MeshPhysicalMaterial; p.color = new THREE.Color(0.02, 0.03, 0.04); p.metalness = 0.9; p.roughness = 0.04; p.envMapIntensity = 2.2; p.transparent = true; p.opacity = 0.5; p.depthWrite = false; break;
      case 'lightglass': p.metalness = 0.2; p.roughness = 0.1; p.envMapIntensity = 1.5; break;
      case 'light': if (d.emissiveMap) p.emissiveMap = d.emissiveMap; p.emissive = new THREE.Color(0.9, 0.9, 0.9); p.emissiveIntensity = 0.5; break;
      case 'tire': p.metalness = 0.0; p.roughness = 0.92; break;
      case 'rim': p.metalness = 0.95; p.roughness = 0.22; if (over.color) p.color = over.color.clone(); p.envMapIntensity = 1.4; break;
      case 'caliper': p.metalness = 0.3; p.roughness = 0.4; if (over.color) p.color = over.color.clone(); break;
      case 'road': p.roughness = 0.88; p.envMapIntensity = 0.5; break;
      case 'water': p.metalness = 0.4; p.roughness = 0.15; p.envMapIntensity = 1.5; break;
      case 'building': p.roughness = 0.82; p.metalness = 0.05; p.envMapIntensity = 0.6; break;
      default: p.envMapIntensity = 0.9;
    }
    if (d.emissive && kind !== 'light') { p.emissive = new THREE.Color(d.emissive[0], d.emissive[1], d.emissive[2]); if (d.emissiveMap) p.emissiveMap = d.emissiveMap; }
    const m = new M(p); m.userData.kind = kind; m.userData.defKind = d.kind; return m;
  }

  /* Buat objek 3D dari GLB. Tiap node -> Group (posisi = translation). matOver(def) -> override opsional */
  function instantiate(glb, matOver, opts) {
    opts = opts || {};
    const root = new THREE.Group(), byName = {}, mats = [];
    const cacheMat = {};
    glb.nodes.forEach((n) => {
      const g = new THREE.Group(); g.name = n.name || ''; g.position.set(n.pos[0], n.pos[1], n.pos[2]);
      if (opts.freeze) { g.updateMatrix(); g.matrixAutoUpdate = false; }
      if (n.mesh != null) glb.meshes[n.mesh].forEach((pr) => {
        const d = glb.materials[pr.material];
        let m = cacheMat[pr.material];
        if (!m) { m = makeMaterial(d, matOver ? matOver(d) : null); cacheMat[pr.material] = m; mats.push(m); }
        const mesh = new THREE.Mesh(pr.geometry, m);
        if (opts.shadows) mesh.castShadow = d.alphaMode !== 'BLEND';
        if (opts.receive) mesh.receiveShadow = true;
        if (opts.freeze) { mesh.updateMatrix(); mesh.matrixAutoUpdate = false; }
        g.add(mesh);
      });
      byName[g.name] = g; root.add(g);
    });
    return { root, byName, mats };
  }

  async function loadGLB(url, onBytes) {
    if (cache[url]) return cache[url];
    const p = fetchBuf(CR.url(url), onBytes).then(parseGLB);
    cache[url] = p; p.catch(() => { delete cache[url]; }); return p;
  }
  async function loadCar(id, onBytes) {
    const [glb, meta] = await Promise.all([loadGLB('assets/cars/' + id + '.glb', onBytes), fetchJSON(CR.url('assets/cars/' + id + '.json'))]);
    return { glb, meta };
  }
  async function loadImageData(url) {
    const img = await new Promise((res, rej) => { const i = new Image(); i.onload = () => res(i); i.onerror = () => rej(new Error('Gagal memuat ' + url)); i.src = CR.url(url); });
    const c = document.createElement('canvas'); c.width = img.naturalWidth; c.height = img.naturalHeight;
    const ctx = c.getContext('2d', { willReadFrequently: true }); ctx.drawImage(img, 0, 0);
    return { w: c.width, h: c.height, data: ctx.getImageData(0, 0, c.width, c.height).data, img };
  }
  async function loadMap(id, onBytes) {
    const base = 'assets/maps/' + id + '/';
    const [city, grid, gridImg, route, mmJson, mmImg] = await Promise.all([
      loadGLB(base + 'city.glb', onBytes), fetchJSON(CR.url(base + 'grid.json')), loadImageData(base + 'grid.png'),
      fetchJSON(CR.url(base + 'route.json')), fetchJSON(CR.url(base + 'minimap.json')), loadImageData(base + 'minimap.png')]);
    return { id, city, grid, gridImg, route, mm: mmJson, mmImg: mmImg.img };
  }
  return { init, loadGLB, loadCar, loadMap, instantiate, makeMaterial, fetchJSON, parseGLB, cache };
})();
