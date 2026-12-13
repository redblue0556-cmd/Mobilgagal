/* Tampilan 3D mobil: material cat/velg/kaliper, putaran & belok roda, lampu, api nitro, neon, kemiringan bodi */
CR.glowTex = function () {
  if (CR._glow) return CR._glow;
  const c = document.createElement('canvas'); c.width = c.height = 64; const x = c.getContext('2d');
  const g = x.createRadialGradient(32, 32, 0, 32, 32, 32); g.addColorStop(0, 'rgba(255,255,255,1)'); g.addColorStop(0.35, 'rgba(255,255,255,0.45)'); g.addColorStop(1, 'rgba(255,255,255,0)');
  x.fillStyle = g; x.fillRect(0, 0, 64, 64); return (CR._glow = new THREE.CanvasTexture(c));
};

CR.CarView = class {
  constructor(car, carId, look) {
    this.id = carId; this.meta = car.meta; this.look = Object.assign({}, look);
    const self = this; this.paintMats = []; this.rimMats = []; this.caliperMats = []; this.lightMats = [];
    const fin = f => CR.FINISHES.find(x => x.id === f) || CR.FINISHES[0];
    const inst = CR.Assets.instantiate(car.glb, d => {
      if (d.kind === 'paint') return { color: new THREE.Color(self.look.paint), finish: fin(self.look.finish) };
      if (d.kind === 'rim') return { color: new THREE.Color(self.look.rim) };
      if (d.kind === 'caliper') return { color: new THREE.Color(self.look.caliper) };
      return null;
    }, { shadows: true, receive: false });
    this.root = new THREE.Group(); this.root.rotation.order = 'YXZ';
    this.body = inst.root; this.root.add(this.body);
    inst.mats.forEach(m => { const k = m.userData.kind; if (k === 'paint') this.paintMats.push(m); else if (k === 'rim') this.rimMats.push(m); else if (k === 'caliper') this.caliperMats.push(m); else if (k === 'light') this.lightMats.push(m); });
    this.wheels = {}; this.spin = 0;
    ['FL', 'FR', 'RL', 'RR'].forEach(k => { const n = inst.byName['wheel_' + k]; if (n) { n.rotation.order = 'YXZ'; this.wheels[k] = n; } });
    this.hasWheels = Object.keys(this.wheels).length === 4;
    const m = this.meta, W = m.wheels;
    // sprite lampu
    this.sprites = { head: [], tail: [] };
    const mk = (pos, color, size, list) => { const s = new THREE.Sprite(new THREE.SpriteMaterial({ map: CR.glowTex(), color, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false, opacity: 0 })); s.position.set(pos[0], pos[1], pos[2]); s.scale.setScalar(size); this.root.add(s); list.push(s); };
    (m.headlights || []).forEach(p => mk(p, 0xfff2d0, 0.9, this.sprites.head));
    (m.taillights || []).forEach(p => mk(p, 0xff1a1a, 0.7, this.sprites.tail));
    // api nitro
    this.flames = [];
    (m.exhaust || []).forEach(p => {
      const g = new THREE.ConeGeometry(0.16, 1, 10, 1, true); g.translate(0, -0.5, 0); g.rotateX(-Math.PI / 2); g.rotateY(Math.PI);   // ujung kerucut menghadap belakang (-z)
      const mat = new THREE.MeshBasicMaterial({ color: 0x4aa8ff, blending: THREE.AdditiveBlending, transparent: true, opacity: 0.9, depthWrite: false, side: THREE.DoubleSide });
      const f = new THREE.Mesh(g, mat); f.position.set(p[0], p[1], p[2] - 0.05); f.visible = false; this.root.add(f); this.flames.push(f);
      const core = new THREE.Sprite(new THREE.SpriteMaterial({ map: CR.glowTex(), color: 0x9fd4ff, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false })); core.position.set(p[0], p[1], p[2] - 0.1); core.scale.setScalar(0.1); core.visible = false; this.root.add(core); f.userData.core = core;
    });
    // neon bawah mobil
    const ng = new THREE.PlaneGeometry(m.width * 1.5, m.length * 1.25); ng.rotateX(-Math.PI / 2);
    this.neon = new THREE.Mesh(ng, new THREE.MeshBasicMaterial({ map: CR.glowTex(), color: 0x000000, blending: THREE.AdditiveBlending, transparent: true, depthWrite: false })); this.neon.position.y = 0.06; this.neon.visible = false; this.neon.renderOrder = 3; this.root.add(this.neon);
    this.setLook(this.look);
    this.lastVf = 0; this.accel = 0; this.bob = 0; this.hover = !!(CR.CARS[carId] && CR.CARS[carId].hover);
    this.flameT = Math.random() * 10;
  }
  setLook(l) {
    Object.assign(this.look, l);
    const f = CR.FINISHES.find(x => x.id === this.look.finish) || CR.FINISHES[0];
    this.paintMats.forEach(m => { m.color.set(this.look.paint); m.metalness = f.metal; m.roughness = f.rough; m.clearcoat = f.clear; m.needsUpdate = true; });
    this.rimMats.forEach(m => m.color.set(this.look.rim)); this.caliperMats.forEach(m => m.color.set(this.look.caliper));
    if (this.look.neon) { this.neon.material.color.set(this.look.neon); this.neon.visible = true; } else this.neon.visible = false;
  }
  /* night 0..1 menyalakan lampu; s = state fisika; dt */
  sync(s, dt, night, brakeOn) {
    const r = this.root; r.position.set(s.x, s.y, s.z);
    this.accel += ((s.vf - this.lastVf) / Math.max(dt, 1e-3) - this.accel) * Math.min(1, dt * 6); this.lastVf = s.vf;
    const lean = Math.max(-0.07, Math.min(0.07, s.vf * s.yawRate * 0.0022));
    const dive = Math.max(-0.05, Math.min(0.05, -this.accel * 0.0028));
    r.rotation.set(s.pitch + dive, s.yaw, s.roll + lean);
    if (this.hover) { this.bob += dt * 3; r.position.y += 0.35 + Math.sin(this.bob) * 0.05; }
    // roda
    if (this.hasWheels) {
      const W = this.meta.wheels, steer = -s.steer * 0.42 * (1 - Math.min(0.75, Math.abs(s.vf) / 90));
      this.spin += s.vf * dt / W.FL.radius;
      for (const k in this.wheels) { const w = this.wheels[k]; w.rotation.x = this.spin; w.rotation.y = (k[0] === 'F') ? steer : 0; }
    }
    this.lights(night, brakeOn);
    this.nitro(s.nitroOn, dt);
  }
  lights(night, brake) {
    const h = Math.min(1, night * 1.6) * 0.95, t = brake ? 1 : Math.min(1, night * 1.2) * 0.45;
    this.sprites.head.forEach(sp => sp.material.opacity = h); this.sprites.tail.forEach(sp => { sp.material.opacity = t; sp.scale.setScalar(brake ? 1.0 : 0.65); });
    this.lightMats.forEach(m => { m.emissiveIntensity = 0.35 + night * 1.2 + (brake ? 0.6 : 0); });
  }
  nitro(on, dt) {
    this.flameT += dt * 40;
    this.flames.forEach((f, i) => {
      f.visible = on; const c = f.userData.core; c.visible = on;
      if (on) { const fl = 1 + 0.25 * Math.sin(this.flameT + i * 2) + 0.15 * Math.random(); f.scale.set(1, 1, 2.8 * fl); c.scale.setScalar(0.8 * fl); }
    });
  }
  dispose() { /* geometri dibagi lewat cache aset; hanya material yang dilepas */ this.root.traverse(o => { if (o.isMesh && o.material && o.material.dispose && !o.geometry.userData.shared) o.material.dispose(); }); }
};
