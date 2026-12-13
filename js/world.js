/* Dunia: raster permukaan (kelas + tinggi), rute balap, pembangun adegan kota */
CR.Grid = class {
  constructor(meta, img) {
    this.w = meta.w; this.h = meta.h; this.res = meta.res; this.x0 = meta.x0; this.z0 = meta.z0; this.hmin = meta.hmin; this.hmax = meta.hmax;
    const n = this.w * this.h; this.cls = new Uint8Array(n); this.hgt = new Float32Array(n);
    const d = img.data, k = (this.hmax - this.hmin) / 65535;
    for (let i = 0; i < n; i++) { this.cls[i] = d[i * 4]; this.hgt[i] = this.hmin + ((d[i * 4 + 1] << 8) | d[i * 4 + 2]) * k; }
    this.env = { wet: 0 };
  }
  clsAt(x, z) {
    const ix = Math.floor((x - this.x0) / this.res), iz = Math.floor((z - this.z0) / this.res);
    if (ix < 0 || iz < 0 || ix >= this.w || iz >= this.h) return 0;
    return this.cls[iz * this.w + ix];
  }
  blocked(x, z) { const c = this.clsAt(x, z); return c === 0 || c === 3; }
  heightAt(x, z) {
    const fx = (x - this.x0) / this.res - 0.5, fz = (z - this.z0) / this.res - 0.5;
    let ix = Math.floor(fx), iz = Math.floor(fz); const tx = fx - ix, tz = fz - iz;
    const W = this.w, H = this.h, g = this.hgt;
    const cl = (v, m) => v < 0 ? 0 : v >= m ? m - 1 : v;
    const a = g[cl(iz, H) * W + cl(ix, W)], b = g[cl(iz, H) * W + cl(ix + 1, W)], c = g[cl(iz + 1, H) * W + cl(ix, W)], d = g[cl(iz + 1, H) * W + cl(ix + 1, W)];
    return (a * (1 - tx) + b * tx) * (1 - tz) + (c * (1 - tx) + d * tx) * tz;
  }
  /* normal dorong menjauhi sel terblokir (2D) */
  normalAt(x, z) {
    let nx = 0, nz = 0; const R = 3, r = this.res;
    for (let dz = -R; dz <= R; dz++) for (let dx = -R; dx <= R; dx++) {
      if (!dx && !dz) continue;
      if (this.blocked(x + dx * r, z + dz * r)) { const l = Math.hypot(dx, dz); nx -= dx / l / l; nz -= dz / l / l; }
    }
    const l = Math.hypot(nx, nz); return l < 1e-5 ? [0, 0] : [nx / l, nz / l];
  }
};

/* Rute tertutup: titik tiap 5 m */
CR.Route = class {
  constructor(r) {
    this.n = r.points.length; this.step = r.step; this.length = r.length; this.pts = r.points; this.hw = r.halfWidth; this.y = r.y;
    this.px = new Float32Array(this.n); this.pz = new Float32Array(this.n); this.tx = new Float32Array(this.n); this.tz = new Float32Array(this.n);
    this.curv = new Float32Array(this.n); this.vmax = new Float32Array(this.n);
    for (let i = 0; i < this.n; i++) { this.px[i] = r.points[i][0]; this.pz[i] = r.points[i][1]; }
    for (let i = 0; i < this.n; i++) {
      const a = (i + this.n - 1) % this.n, b = (i + 1) % this.n;
      let dx = this.px[b] - this.px[a], dz = this.pz[b] - this.pz[a]; const l = Math.hypot(dx, dz) || 1; this.tx[i] = dx / l; this.tz[i] = dz / l;
    }
    for (let i = 0; i < this.n; i++) {                                 // lengkung = perubahan sudut / jarak (rata-rata jendela)
      let sum = 0, cnt = 0;
      for (let k = -2; k <= 2; k++) { const a = (i + k + this.n) % this.n, b = (a + 1) % this.n; const c = this.tx[a] * this.tz[b] - this.tz[a] * this.tx[b]; sum += Math.abs(c); cnt++; }
      this.curv[i] = sum / cnt / this.step;
    }
    for (let i = 0; i < this.n; i++) {
      let m = 0; for (let k = -3; k <= 6; k++) m = Math.max(m, this.curv[(i + k + this.n) % this.n]);
      this.vmax[i] = Math.min(95, Math.sqrt(19 / Math.max(m, 0.0016)));
    }
  }
  /* indeks terdekat dalam jendela sekitar hint (atau cari menyeluruh bila hint < 0) */
  nearest(x, z, hint) {
    let lo, hi;
    if (hint == null || hint < 0) { lo = 0; hi = this.n - 1; } else { lo = hint - 12; hi = hint + 24; }
    let best = 1e18, bi = 0;
    for (let k = lo; k <= hi; k++) {
      const i = ((k % this.n) + this.n) % this.n; const dx = this.px[i] - x, dz = this.pz[i] - z, d = dx * dx + dz * dz;
      if (d < best) { best = d; bi = i; }
    }
    return bi;
  }
  at(i) { i = ((i % this.n) + this.n) % this.n; return [this.px[i], this.pz[i], this.tx[i], this.tz[i]]; }
};

/* Bangun adegan kota dari aset hasil bake */
CR.World = class {
  constructor(asset, scene) {
    this.asset = asset; this.scene = scene; this.id = asset.id;
    this.grid = new CR.Grid(Object.assign({}, asset.grid), asset.gridImg);
    this.route = new CR.Route(asset.route);
    this.group = new THREE.Group(); this.group.name = 'city';
    const inst = CR.Assets.instantiate(asset.city, null, { freeze: true });
    this.roadMats = []; this.buildMats = []; this.waterMats = [];
    inst.mats.forEach(m => {
      const k = m.userData.kind;
      if (k === 'road') this.roadMats.push(m); else if (k === 'building') this.buildMats.push(m); else if (k === 'water') this.waterMats.push(m);
      m.userData.baseEmissiveMap = m.map;
    });
    inst.root.traverse(o => { if (o.isMesh) { o.receiveShadow = true; } });
    this.group.add(inst.root);
    scene.add(this.group);
  }
  clsAt(x, z) { return this.grid.clsAt(x, z); }
  blocked(x, z) { return this.grid.blocked(x, z); }
  heightAt(x, z) { return this.grid.heightAt(x, z); }
  normalAt(x, z) { return this.grid.normalAt(x, z); }
  /* cuaca: basah => jalan mengilap; senja => jendela menyala */
  applyWeather(w) {
    for (const m of this.roadMats) { m.roughness = 0.88 - 0.66 * w.wet; m.envMapIntensity = 0.5 + 1.6 * w.wet; m.metalness = 0.0 + 0.18 * w.wet; m.color.setScalar(1 - 0.35 * w.wet); }
    for (const m of this.buildMats) { m.emissiveMap = m.map; m.emissive.setScalar(1); m.emissiveIntensity = (w.windowGlow || 0) * 0.3; }
  }
  dispose() { this.scene.remove(this.group); }
};
