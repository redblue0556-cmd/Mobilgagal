/* Fisika mobil arcade: gigi, RPM, nitro, drift, tabrakan raster, suspensi sederhana.
   Konvensi: depan = +Z saat yaw=0; yaw+ memutar ke +X (belok kiri). steer>0 = kanan. */
CR.CarPhysics = class {
  constructor(stats, meta, opts) {
    opts = opts || {};
    this.stats = stats; this.meta = meta; this.cfg = opts.cfg || {};
    const w = meta.wheels;
    this.wb = Math.abs(w.FL.pos[2] - w.RL.pos[2]); this.tr = Math.abs(w.FL.pos[0] - w.FR.pos[0]);
    this.hl = meta.length / 2; this.hw = meta.width / 2;
    this.gearRatio = [0.19, 0.33, 0.48, 0.65, 0.82, 1.0];             // fraksi kecepatan maks per gigi
    this.gearBoost = [2.0, 1.55, 1.2, 0.98, 0.82, 0.7];
    this.auto = opts.auto !== false;
    this.s = { x: 0, y: 0, z: 0, yaw: 0, vf: 0, vl: 0, yawRate: 0, vy: 0, lastVy: 0, air: false, steer: 0, gear: 1, rpm: 0, shiftT: 0,
      nitro: 0.5 * stats.nosCap, nitroOn: false, drifting: false, driftT: 0, driftScore: 0, pitch: 0, roll: 0, surf: 1, braking: false,
      limiter: false, impact: 0, hit: 0, landed: 0, dist: 0, cond: stats.cond, slip: 0, shifted: 0, reverse: false, throttle: 0 };
  }
  get speed() { return Math.abs(this.s.vf); }
  gearMax(g) { return this.stats.top * this.gearRatio[g - 1]; }
  place(x, z, yaw, world) {
    const s = this.s; s.x = x; s.z = z; s.yaw = yaw; s.vf = s.vl = s.yawRate = s.vy = 0; s.y = world ? world.heightAt(x, z) : 0; s.air = false; s.gear = 1;
  }
  step(dt, inp, world, env) {
    const s = this.s, P = this.stats, cfg = this.cfg; env = env || {};
    const wet = env.wet || 0;
    s.hit = 0; s.landed = 0; s.shifted = 0;
    // ---- permukaan
    const sc = world.clsAt(s.x, s.z); s.surf = sc;
    const offroad = sc !== 1; const offMul = offroad ? (cfg.offroad || 0.62) : 1;
    const surfGrip = (offroad ? 0.7 : 1 - 0.2 * wet) * (s.air ? 0.05 : 1);
    // ---- input -> steer halus
    const tgt = inp.steer; const rate = Math.abs(tgt) > Math.abs(s.steer) ? 5.5 : 9;
    s.steer += Math.max(-rate * dt, Math.min(rate * dt, tgt - s.steer));
    const v = s.vf, av = Math.abs(v);
    // ---- transmisi
    if (s.shiftT > 0) s.shiftT -= dt;
    if (s.gear < 1) s.gear = 1;
    if (this.auto) {
      if (av > this.gearMax(s.gear) * 0.94 && s.gear < 6 && s.shiftT <= 0 && inp.throttle > 0.2) { s.gear++; s.shiftT = 0.14; s.shifted = 1; }
      else if (s.gear > 1 && av < this.gearMax(s.gear - 1) * 0.62 && s.shiftT <= 0) { s.gear--; s.shifted = -1; }
    } else {
      if (inp.shiftUp && s.gear < 6 && s.shiftT <= 0) { s.gear++; s.shiftT = 0.14; s.shifted = 1; }
      if (inp.shiftDown && s.gear > 1) { s.gear--; s.shifted = -1; }
    }
    // ---- gaya memanjang
    const boost = inp.nitro && s.nitro > 0.01 && av > 2 && !s.air && inp.throttle > 0;
    s.nitroOn = boost;
    const nosMul = boost ? 1.28 : 1;
    let gm = this.gearMax(s.gear) * nosMul * (offroad ? offMul + 0.25 : 1);
    let a = 0;
    s.reverse = false;
    if (!s.air) {
      if (inp.throttle > 0 && s.shiftT <= 0) {
        if (v >= -0.5) {
          const r = Math.max(0, 1 - Math.pow(Math.max(v, 0) / gm, 2.2));
          a = P.acc * this.gearBoost[s.gear - 1] * inp.throttle * r * (boost ? 1.9 * P.nos : 1);
          s.limiter = v > gm * 0.995;
        } else a = 30;                                                   // dari mundur ke maju: rem kuat
      } else {
        s.limiter = false;
        if (inp.throttle <= 0) a = (v > 0 ? -1 : 1) * Math.min(av / dt, 1.8 + 0.0012 * v * v);       // engine brake
      }
      s.braking = false;
      if (inp.brake > 0) {
        if (v > 0.8) { a -= 34 * inp.brake; s.braking = true; }
        else if (inp.throttle <= 0) { a = -11 * inp.brake * (1 - Math.max(0, -v) / 15); s.reverse = true; s.gear = 1; if (v > -0.8 && v < 0.8) s.braking = false; }
        else if (v > 0 && v <= 0.8) { a -= 34 * inp.brake; }
      }
      if (inp.handbrake && av > 1) a -= 7 * Math.sign(v);
      a -= 0.0021 * v * av + (offroad ? 0.22 * v : 0);
    } else a = 0;
    if (boost) s.nitro = Math.max(0, s.nitro - dt * 0.2 / Math.max(0.6, P.nosCap)); // 1 tangki ~ 5 detik
    s.vf += a * dt;
    if (s.vf < -16) s.vf = -16;
    // ---- steering / yaw
    const k = Math.min(1, Math.max(0, (av - 4) / 56));
    const maxSteer = (0.62 * (1 - k) + 0.095 * k) * (0.82 + 0.28 * P.hnd) * (boost ? 0.9 : 1);
    let yrTarget = -(s.vf / this.wb) * Math.tan(maxSteer * s.steer);
    const hb = inp.handbrake && av > 9;
    if (hb) yrTarget *= 1.3;
    if (s.air) yrTarget *= 0.15;
    const yrResp = (hb ? 7 : 13) * (0.5 + 0.5 * surfGrip);
    s.yawRate += (yrTarget - s.yawRate) * Math.min(1, dt * yrResp);
    const dpsi = s.yawRate * dt; s.yaw += dpsi;
    // rotasi kerangka lokal
    const c = Math.cos(dpsi), sn = Math.sin(dpsi);
    const vf2 = s.vf * c + s.vl * sn, vl2 = -s.vf * sn + s.vl * c; s.vf = vf2; s.vl = vl2;
    // ---- cengkeraman samping
    let gripRate = 10.5 * P.grip * surfGrip;
    if (hb) gripRate *= 0.14;
    gripRate /= (1 + Math.pow(Math.abs(s.vl) / 11, 2));
    const vlBefore = s.vl; s.vl *= Math.exp(-gripRate * dt);
    const scrub = Math.abs(vlBefore - s.vl); s.vf -= Math.sign(s.vf) * Math.min(Math.abs(s.vf), scrub * 0.10);
    s.slip = av > 3 ? Math.min(1.5, Math.abs(s.vl) / Math.max(av, 8)) : 0;
    // ---- drift
    const drifting = av > 11 && Math.abs(s.vl) / av > 0.2 && !s.air;
    if (drifting) { s.driftT += dt; s.driftScore += dt * av * 0.9; s.nitro = Math.min(P.nosCap, s.nitro + dt * 0.09 * P.nosCap * Math.min(1.5, av / 40)); }
    else if (s.driftT > 0 && !drifting) { s.driftT = Math.max(0, s.driftT - dt * 3); }
    s.drifting = drifting;
    // ---- integrasi posisi
    const fx = Math.sin(s.yaw), fz = Math.cos(s.yaw), lx = Math.cos(s.yaw), lz = -Math.sin(s.yaw);
    const vx = fx * s.vf + lx * s.vl, vz = fz * s.vf + lz * s.vl;
    s.x += vx * dt; s.z += vz * dt; s.dist += Math.hypot(vx, vz) * dt;
    this.collide(world, dt);
    this.suspension(world, dt);
    // ---- RPM
    const ratio = Math.min(1.05, av / Math.max(1, this.gearMax(s.gear)));
    let rpmT = 0.16 + 0.84 * ratio;
    if (s.shiftT > 0) rpmT *= 0.72;
    if (av < 4) rpmT = Math.max(rpmT, 0.16 + inp.throttle * 0.55);
    if (s.limiter && inp.throttle > 0) rpmT = 0.98 + 0.03 * Math.sin(performance.now() * 0.08);
    s.rpm += (rpmT - s.rpm) * Math.min(1, dt * 12);
    s.throttle = inp.throttle;
  }
  collide(world, dt) {
    const s = this.s;
    const fx = Math.sin(s.yaw), fz = Math.cos(s.yaw), lx = Math.cos(s.yaw), lz = -Math.sin(s.yaw);
    const hl = this.hl * 0.92, hw = this.hw * 0.9;
    const pts = [[0, hl], [0, -hl], [hw, hl], [-hw, hl], [hw, -hl], [-hw, -hl], [hw, 0], [-hw, 0]];
    for (let it = 0; it < 4; it++) {
      let nx = 0, nz = 0, n = 0;
      for (const p of pts) {
        const wx = s.x + lx * p[0] + fx * p[1], wz = s.z + lz * p[0] + fz * p[1];
        if (world.blocked(wx, wz)) { const nn = world.normalAt(wx, wz); nx += nn[0]; nz += nn[1]; n++; }
      }
      if (!n) break;
      let l = Math.hypot(nx, nz);
      if (l < 1e-4) { nx = -fx * Math.sign(s.vf || 1); nz = -fz * Math.sign(s.vf || 1); l = 1; }
      nx /= l; nz /= l;
      s.x += nx * 0.35; s.z += nz * 0.35;
      // respon kecepatan (dunia)
      let vx = fx * s.vf + lx * s.vl, vz = fz * s.vf + lz * s.vl;
      const vn = vx * nx + vz * nz;
      if (vn < 0) {
        vx -= (1 + 0.18) * vn * nx; vz -= (1 + 0.18) * vn * nz;
        const tx = -nz, tz = nx, vt = vx * tx + vz * tz;                  // gesekan tangensial
        vx -= vt * tx * 0.06; vz -= vt * tz * 0.06;
        s.vf = vx * fx + vz * fz; s.vl = vx * lx + vz * lz;
        s.vf *= 0.93;
        const imp = -vn; s.hit = Math.max(s.hit, imp); s.impact = imp;
        if (imp > 5) { s.cond = Math.max(0, s.cond - imp * 0.2); }
        s.yawRate *= 0.6;
      }
    }
  }
  suspension(world, dt) {
    const s = this.s;
    const fx = Math.sin(s.yaw), fz = Math.cos(s.yaw), lx = Math.cos(s.yaw), lz = -Math.sin(s.yaw);
    const hb = this.wb / 2, ht = this.tr / 2;
    const h = (a, b) => world.heightAt(s.x + lx * a + fx * b, s.z + lz * a + fz * b);
    const hFL = h(ht, hb), hFR = h(-ht, hb), hRL = h(ht, -hb), hRR = h(-ht, -hb);
    const g = (hFL + hFR + hRL + hRR) / 4;
    const pitchT = -Math.atan2((hFL + hFR) / 2 - (hRL + hRR) / 2, this.wb), rollT = Math.atan2((hFL + hRL) / 2 - (hFR + hRR) / 2, this.tr);
    if (s.air) {
      s.vy -= 26 * dt; s.y += s.vy * dt;
      s.pitch += (-Math.atan2(s.vy, Math.max(8, Math.abs(s.vf))) - s.pitch) * Math.min(1, dt * 2.5);
      s.roll += (0 - s.roll) * Math.min(1, dt * 2);
      if (s.y <= g) { s.landed = -s.vy; s.y = g; s.vy = 0; s.air = false; if (s.landed > 9) s.cond = Math.max(0, s.cond - (s.landed - 9) * 0.5); }
    } else {
      const need = (g - s.y) / dt;
      if (need < -9 && Math.abs(s.vf) > 7) { s.air = true; s.vy = Math.max(0, s.lastVy); }
      else { s.lastVy = s.lastVy * 0.6 + need * 0.4; s.y = g; }
      s.pitch += (pitchT - s.pitch) * Math.min(1, dt * 9); s.roll += (rollT - s.roll) * Math.min(1, dt * 9);
    }
  }
  /* untuk AI / HUD */
  refillNitro(n) { this.s.nitro = Math.min(this.stats.nosCap, this.s.nitro + n); }
};
