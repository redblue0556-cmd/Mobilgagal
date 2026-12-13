/* Showroom 3D: meja putar, orbit (drag), zoom, pencahayaan studio, pratinjau cat/velg/neon langsung */
CR.Showroom = class {
  constructor(renderer) {
    this.r = renderer; this.scene = new THREE.Scene(); this.scene.background = new THREE.Color(0x07090e); this.scene.fog = new THREE.Fog(0x07090e, 14, 40);
    this.cam = new THREE.PerspectiveCamera(36, 1, 0.1, 120);
    this.theta = 0.6; this.phi = 1.32; this.dist = 8.2; this.tTheta = this.theta; this.tPhi = this.phi; this.tDist = this.dist; this.auto = true; this.idle = 0; this.focusY = 0.55; this.focusX = 1.1;
    this.view = null; this.carId = null; this.token = 0; this.active = false;
    // lantai & cincin neon
    const fl = new THREE.Mesh(new THREE.CircleGeometry(14, 64), new THREE.MeshStandardMaterial({ color: 0x0c0f16, roughness: 0.32, metalness: 0.75 })); fl.rotation.x = -Math.PI / 2; fl.receiveShadow = true; this.scene.add(fl);
    const ring = new THREE.Mesh(new THREE.RingGeometry(3.6, 3.7, 96), new THREE.MeshBasicMaterial({ color: 0xff2b3a, side: THREE.DoubleSide })); ring.rotation.x = -Math.PI / 2; ring.position.y = 0.01; this.scene.add(ring); this.ring = ring;
    const ring2 = new THREE.Mesh(new THREE.RingGeometry(5.4, 5.45, 96), new THREE.MeshBasicMaterial({ color: 0x2b7bff, side: THREE.DoubleSide, transparent: true, opacity: 0.6 })); ring2.rotation.x = -Math.PI / 2; ring2.position.y = 0.01; this.scene.add(ring2);
    this.turn = new THREE.Group(); this.scene.add(this.turn);
    // lampu
    this.scene.add(new THREE.HemisphereLight(0x8aa4ff, 0x10121a, 0.5));
    const key = new THREE.SpotLight(0xffffff, 6, 40, 0.5, 0.6, 1); key.position.set(-6, 9, 6); key.target.position.set(0, 0.5, 0); key.castShadow = true; key.shadow.mapSize.set(1024, 1024); key.shadow.bias = -0.0004; this.scene.add(key, key.target);
    const rimA = new THREE.SpotLight(0xff3040, 8, 30, 0.7, 0.7, 1); rimA.position.set(7, 3, -6); rimA.target.position.set(0, 0.6, 0); this.scene.add(rimA, rimA.target);
    const rimB = new THREE.SpotLight(0x3070ff, 8, 30, 0.7, 0.7, 1); rimB.position.set(-7, 3, -6); rimB.target.position.set(0, 0.6, 0); this.scene.add(rimB, rimB.target);
    this.buildEnv(); this.bind();
  }
  buildEnv() {
    const pm = new THREE.PMREMGenerator(this.r), s = new THREE.Scene(); s.background = new THREE.Color(0x05060a);
    const box = (w, h, x, y, z, c, k) => { const m = new THREE.Mesh(new THREE.PlaneGeometry(w, h), new THREE.MeshBasicMaterial({ color: new THREE.Color(c).multiplyScalar(k), side: THREE.DoubleSide })); m.position.set(x, y, z); m.lookAt(0, 0, 0); s.add(m); };
    box(14, 5, 0, 14, 0, 0xffffff, 3.2); box(5, 12, -12, 5, 4, 0xfff3e0, 4); box(5, 12, 12, 5, -4, 0xbcd4ff, 3.2); box(14, 3, 0, 4, -14, 0xff4050, 2.5); box(14, 3, 0, 4, 14, 0x4080ff, 2); box(30, 30, 0, -10, 0, 0x151820, 0.6);
    this.envRT = pm.fromScene(s, 0.03); this.scene.environment = this.envRT.texture; pm.dispose();
  }
  bind() {
    const el = this.r.domElement; let down = null;
    el.addEventListener('pointerdown', e => { if (!this.active) return; down = { x: e.clientX, y: e.clientY, id: e.pointerId }; this.auto = false; this.idle = 0; this.pts = this.pts || {}; this.pts[e.pointerId] = [e.clientX, e.clientY]; });
    window.addEventListener('pointermove', e => {
      if (!this.active || !down || !this.pts || !this.pts[e.pointerId]) return; const keys = Object.keys(this.pts);
      if (keys.length >= 2) { const a = this.pts[keys[0]], b = this.pts[keys[1]]; const d0 = Math.hypot(a[0] - b[0], a[1] - b[1]); this.pts[e.pointerId] = [e.clientX, e.clientY]; const a2 = this.pts[keys[0]], b2 = this.pts[keys[1]]; const d1 = Math.hypot(a2[0] - b2[0], a2[1] - b2[1]); this.tDist = Math.max(4.2, Math.min(13, this.tDist - (d1 - d0) * 0.02)); return; }
      const p = this.pts[e.pointerId], dx = e.clientX - p[0], dy = e.clientY - p[1]; this.pts[e.pointerId] = [e.clientX, e.clientY];
      this.tTheta -= dx * 0.008; this.tPhi = Math.max(0.35, Math.min(1.52, this.tPhi - dy * 0.006)); this.idle = 0;
    });
    const up = e => { if (this.pts) delete this.pts[e.pointerId]; if (!this.pts || !Object.keys(this.pts).length) down = null; };
    window.addEventListener('pointerup', up); window.addEventListener('pointercancel', up);
    el.addEventListener('wheel', e => { if (!this.active) return; this.tDist = Math.max(4.2, Math.min(13, this.tDist + e.deltaY * 0.005)); this.idle = 0; this.auto = false; }, { passive: true });
  }
  async show(carId, look) {
    const tok = ++this.token;
    if (this.carId === carId && this.view) { this.view.setLook(look); return; }
    const car = await CR.Assets.loadCar(carId); if (tok !== this.token) return;
    if (this.view) { this.turn.remove(this.view.root); this.view.dispose(); this.view = null; }
    this.view = new CR.CarView(car, carId, look); this.carId = carId; this.turn.add(this.view.root);
    this.view.root.traverse(o => { if (o.isMesh) o.receiveShadow = false; });
    this.view.lights(0.4, false); this.view.root.rotation.y = 0;
    const L = car.meta.length; this.tDist = this.dist = Math.max(7, L * 1.65); this.focusY = car.meta.height * 0.45;
  }
  setLook(l) { if (this.view) this.view.setLook(l); }
  resize(w, h) { this.cam.aspect = w / h; this.cam.updateProjectionMatrix(); this.wide = w / h; }
  setLayout(offset) { this.focusX = offset; }
  update(dt) {
    if (this.view) { this.view.lastVf = 0; this.view.hover && (this.view.bob += dt * 3); }
    this.idle += dt; if (!this.auto && this.idle > 4) this.auto = true; if (this.auto) this.tTheta += dt * 0.25;
    const k = Math.min(1, dt * 7); this.theta += (this.tTheta - this.theta) * k; this.phi += (this.tPhi - this.phi) * k; this.dist += (this.tDist - this.dist) * k;
    const r = this.dist, sp = Math.sin(this.phi);
    this.cam.position.set(Math.sin(this.theta) * sp * r, Math.cos(this.phi) * r + this.focusY, Math.cos(this.theta) * sp * r);
    if (this.focusX && this.wide > 1.2) { const sh = r * 0.2, cx = Math.cos(this.theta) * sh, cz = -Math.sin(this.theta) * sh; this.cam.position.x += cx; this.cam.position.z += cz; this.cam.lookAt(cx, this.focusY, cz); }
    else this.cam.lookAt(0, this.focusY, 0);
    this.ring.material.color.setHSL((performance.now() * 0.00005) % 1, 0.85, 0.55);
  }
  render() { this.r.render(this.scene, this.cam); }
};
