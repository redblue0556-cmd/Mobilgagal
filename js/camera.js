/* Kamera kejar: 4 mode, FOV dinamis, getar nitro/tabrakan */
CR.ChaseCam = class {
  constructor(cam) { this.cam = cam; this.mode = 0; this.yaw = 0; this.pos = new THREE.Vector3(); this.look = new THREE.Vector3(); this.fov = 62; this.shake = 0; this.init = false; this.names = ['Kejar', 'Jauh', 'Kap', 'Bumper']; }
  next() { this.mode = (this.mode + 1) % 4; return this.names[this.mode]; }
  reset(s) { this.init = false; this.yaw = s.yaw; }
  update(dt, s, world, meta) {
    const sp = Math.abs(s.vf), a = Math.min(1, dt * (s.drifting ? 2.2 : 4.5));
    // arah kamera: antara hadap mobil & arah gerak (drift lebih longgar)
    let ty = s.yaw; let d = ty - this.yaw; while (d > Math.PI) d -= 2 * Math.PI; while (d < -Math.PI) d += 2 * Math.PI; this.yaw += d * a;
    const fx = Math.sin(this.yaw), fz = Math.cos(this.yaw);
    const cfg = [[6.4, 2.35, 4], [9.6, 3.5, 5], [0.0, 1.22, 0], [0.0, 0.62, 0]][this.mode];
    let px, py, pz, lx, ly, lz;
    if (this.mode >= 2) {
      const cy = s.yaw, sx = Math.sin(cy), sz = Math.cos(cy); const fwd = this.mode === 2 ? 0.15 : (meta.length / 2 - 0.2);
      px = s.x + sx * fwd; pz = s.z + sz * fwd; py = s.y + cfg[1]; lx = px + sx * 30; ly = py + Math.tan(-s.pitch) * 30 * 0.5; lz = pz + sz * 30;
      this.cam.position.set(px, py, pz); this.cam.lookAt(lx, ly, lz); this.init = false;
    } else {
      const dist = cfg[0] + sp * 0.025, h = cfg[1] + sp * 0.004;
      px = s.x - fx * dist; pz = s.z - fz * dist; py = s.y + h;
      const g = world.heightAt(px, pz) + 0.9; if (py < g) py = g;
      if (!this.init) { this.pos.set(px, py, pz); this.init = true; }
      this.pos.x += (px - this.pos.x) * Math.min(1, dt * 12); this.pos.z += (pz - this.pos.z) * Math.min(1, dt * 12); this.pos.y += (py - this.pos.y) * Math.min(1, dt * 7);
      this.cam.position.copy(this.pos);
      const la = 6 + sp * 0.12; this.look.set(s.x + fx * la, s.y + 1.0 + (this.mode === 1 ? 0.6 : 0.3), s.z + fz * la); this.cam.lookAt(this.look);
    }
    this.shake = Math.max(this.shake - dt * 3, 0) + (s.nitroOn ? 0.25 * dt * 6 : 0) * 0.5; if (s.hit > 2) this.shake = Math.min(1.2, this.shake + s.hit * 0.08);
    if (this.shake > 0.01) { const k = this.shake * 0.05; this.cam.position.x += (Math.random() - 0.5) * k; this.cam.position.y += (Math.random() - 0.5) * k; }
    const tf = 62 + Math.min(1, sp / 70) * 14 + (s.nitroOn ? 12 : 0) + (this.mode >= 2 ? 6 : 0); this.fov += (tf - this.fov) * Math.min(1, dt * 4);
    if (Math.abs(this.cam.fov - this.fov) > 0.05) { this.cam.fov = this.fov; this.cam.updateProjectionMatrix(); }
  }
};
