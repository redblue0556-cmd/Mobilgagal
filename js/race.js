/* Balapan: grid start, hitung mundur, AI, lap/posisi, tabrakan antar mobil, hadiah */
CR.wrapAngle = a => { while (a > Math.PI) a -= 2 * Math.PI; while (a < -Math.PI) a += 2 * Math.PI; return a; };
CR.fmtTime = t => { if (t == null || !isFinite(t)) return '--:--.-'; const m = Math.floor(t / 60), s = t - m * 60; return m + ':' + (s < 10 ? '0' : '') + s.toFixed(1); };

CR.Race = class {
  constructor(env) { this.env = env; this.scene = env.scene; this.objs = []; this.state = 'idle'; this.paused = false; }
  hwAt(i) { const h = this.world.route.hw; return Array.isArray(h) ? h[((i % h.length) + h.length) % h.length] : h; }
  async load(cfg, onProgress) {
    const P = CR.Storage.p, S = P.settings; this.cfg = cfg; this.settings = S;
    const mapDef = CR.MAPS[cfg.map]; this.mapDef = mapDef; this.laps = cfg.laps || mapDef.laps;
    onProgress && onProgress('Memuat kota…', 0.05);
    const asset = await CR.Assets.loadMap(cfg.map, (a, b) => onProgress && onProgress('Memuat kota…', 0.05 + 0.4 * (a / Math.max(1, b))));
    onProgress && onProgress('Membangun dunia…', 0.5);
    this.world = new CR.World(asset, this.scene); this.objs.push(this.world.group);
    this.env.weather.fogMul = mapDef.fogMul || 1; this.env.weather.attachWorld(this.world); this.env.weather.set(cfg.weather || S.weather || 'auto', true);
    // mobil pemain
    onProgress && onProgress('Memuat mobil…', 0.6);
    const owned = P.cars[cfg.car]; const pc = await CR.Assets.loadCar(cfg.car);
    const grid = [];
    this.racers = [];
    const stats = CR.effectiveStats(cfg.car, owned);
    const player = this.makeRacer(pc, cfg.car, owned.look, stats, true, P.name || 'Kamu'); this.player = player; this.racers.push(player);
    // rival
    const nR = Math.max(0, Math.min(5, cfg.rivals == null ? 3 : cfg.rivals)), names = CR.RIVAL_NAMES.slice().sort(() => Math.random() - 0.5);
    const rivalIds = []; for (let i = 0; i < nR; i++) rivalIds.push(CR.CAR_ORDER[(i * 2 + Math.floor(Math.random() * 3)) % CR.CAR_ORDER.length]);
    for (let i = 0; i < nR; i++) {
      onProgress && onProgress('Memuat lawan ' + (i + 1) + '/' + nR + '…', 0.65 + 0.3 * i / Math.max(1, nR));
      const id = rivalIds[i], rc = await CR.Assets.loadCar(id);
      const fake = CR.Storage.newCar(id); fake.up = { engine: 1 + (i % 3), accel: 1 + ((i + 1) % 3), handling: 1 + (i % 2), nitro: 1 };
      const pal = CR.PAINTS[Math.floor(Math.random() * CR.PAINTS.length)];
      const r = this.makeRacer(rc, id, { paint: pal[1], finish: 'gloss', rim: '#c9ced6', caliper: '#e01b24', neon: Math.random() < 0.25 ? '#16e8ff' : null }, CR.effectiveStats(id, fake), false, names[i % names.length]);
      r.skill = 0.9 + Math.random() * 0.08 + (cfg.difficulty || 0) * 0.04; r.lane = (Math.random() * 2 - 1) * 0.8; r.wob = Math.random() * 6; this.racers.push(r);
    }
    onProgress && onProgress('Menyiapkan grid…', 0.96);
    this.makeGantry(); this.skids = new CR.Skids(this.scene, 700); this.objs.push(this.skids.mesh);
    this.smoke = new CR.Particles(this.scene, 160, 0xdddddd, 0.55); this.sparks = new CR.Particles(this.scene, 80, 0xffb040, 0.12); this.objs.push(this.smoke.pts, this.sparks.pts);
    this.cam = new CR.ChaseCam(this.env.camera); this.cam.mode = 0;
    this.placeGrid(); this.time = 0; this.cd = 3.99; this.state = 'countdown'; this.lastCdN = 4; this.msgs = [];
    if (cfg.usePack && P.items && P.items.nitro > 0) { player.phys.s.nitro = player.phys.stats.nosCap; P.items.nitro--; CR.Storage.save(); }
    this.nitroPrev = false; this.autopilot = false; this.camT = 0;
    CR.Audio.startEngine(CR.CARS[cfg.car].sound); CR.Audio.startLoops();
    this.cam.reset(player.phys.s); this.updateCamera(0);
    onProgress && onProgress('Siap!', 1);
  }
  makeRacer(carAsset, id, look, stats, isPlayer, name) {
    const view = new CR.CarView(carAsset, id, look), cfg = CR.CARS[id];
    const phys = new CR.CarPhysics(stats, carAsset.meta, { auto: isPlayer ? this.settings.transmission !== 'manual' : true, cfg: { offroad: cfg.offroad ? 0.85 : 0.62 } });
    this.scene.add(view.root); this.objs.push(view.root);
    return { id, name, isPlayer, view, phys, meta: carAsset.meta, idx: 0, last: 0, total: 0, lapsDone: 0, lapStart: 0, lapTimes: [], best: null, finish: null, skill: 1, lane: 0, wob: 0, stuckT: 0, nitroHold: 0, rank: 1, color: look.paint, wrong: false, out: {} };
  }
  routePoint(fi) {            // titik interpolasi di rute (indeks pecahan)
    const R = this.world.route, n = R.n, i0 = Math.floor(fi), f = fi - i0, a = R.at(i0), b = R.at(i0 + 1);
    return [a[0] + (b[0] - a[0]) * f, a[1] + (b[1] - a[1]) * f, a[2] + (b[2] - a[2]) * f, a[3] + (b[3] - a[3]) * f];
  }
  placeGrid() {
    const R = this.world.route, order = this.racers.slice(), pi = order.indexOf(this.player); order.splice(pi, 1);
    order.sort(() => Math.random() - 0.5); const slot = Math.min(order.length, Math.max(0, 2 + Math.floor(Math.random() * 2))); order.splice(slot, 0, this.player);
    order.forEach((r, k) => {
      const row = k >> 1, col = k & 1, back = (6 + row * 7.5 + col * 2.5) / R.step, p = this.routePoint(-back);
      const nx = p[3], nz = -p[2]; const off = (col ? 1 : -1) * Math.min(2.4, this.hwAt(0) * 0.4);
      const x = p[0] + nx * off, z = p[1] + nz * off, yaw = Math.atan2(p[2], p[3]);
      r.phys.place(x, z, yaw, this.world); r.grid = k;
      r.last = R.nearest(x, z, -1); r.idx = r.last; r.total = r.last > R.n / 2 ? r.last - R.n : r.last;
    });
  }
  makeGantry() {
    const R = this.world.route, p = R.at(0), hw = Math.min(this.hwAt(0), 12) + 0.8, g = new THREE.Group();
    const y = this.world.heightAt(p[0], p[1]), yaw = Math.atan2(p[2], p[3]);
    const c = document.createElement('canvas'); c.width = 512; c.height = 64; const x = c.getContext('2d');
    x.fillStyle = '#111'; x.fillRect(0, 0, 512, 64); for (let i = 0; i < 32; i++) for (let j = 0; j < 4; j++) { x.fillStyle = (i + j) % 2 ? '#fff' : '#111'; if (i < 4 || i > 27) x.fillRect(i * 16, j * 16, 16, 16); }
    x.fillStyle = '#fff'; x.font = 'bold 34px sans-serif'; x.textAlign = 'center'; x.fillText('START / FINISH', 256, 44);
    const tex = new THREE.CanvasTexture(c); tex.encoding = THREE.sRGBEncoding;
    const beam = new THREE.Mesh(new THREE.BoxGeometry(hw * 2 + 1.2, 1.4, 0.5), new THREE.MeshStandardMaterial({ map: tex, emissive: 0xffffff, emissiveMap: tex, emissiveIntensity: 0.5, roughness: 0.6 })); beam.position.y = 6.3; beam.castShadow = true;
    const postM = new THREE.MeshStandardMaterial({ color: 0x20242c, roughness: 0.5, metalness: 0.6 });
    [-1, 1].forEach(sgn => { const pst = new THREE.Mesh(new THREE.BoxGeometry(0.6, 7, 0.6), postM); pst.position.set(sgn * (hw + 0.3), 3.5, 0); pst.castShadow = true; g.add(pst); });
    g.add(beam);
    const lc = document.createElement('canvas'); lc.width = 64; lc.height = 16; const lx = lc.getContext('2d'); for (let i = 0; i < 16; i++) for (let j = 0; j < 4; j++) { lx.fillStyle = (i + j) % 2 ? '#fff' : '#111'; lx.fillRect(i * 4, j * 4, 4, 4); }
    const lt = new THREE.CanvasTexture(lc); lt.magFilter = THREE.NearestFilter; lt.wrapS = lt.wrapT = THREE.RepeatWrapping; lt.repeat.set(Math.round(hw), 1);
    const line = new THREE.Mesh(new THREE.PlaneGeometry(hw * 2, 1.6), new THREE.MeshBasicMaterial({ map: lt, transparent: true, opacity: 0.85, polygonOffset: true, polygonOffsetFactor: -3, polygonOffsetUnits: -3 }));
    line.rotation.x = -Math.PI / 2; line.position.y = 0.06; g.add(line);
    g.position.set(p[0], y, p[1]); g.rotation.y = yaw; this.scene.add(g); this.objs.push(g);
  }
  toast(txt, cls, dur) { this.env.hud && this.env.hud.toast(txt, cls, dur); }
  /* ---------------- AI ---------------- */
  aiInput(r, dt, boostFactor) {
    const R = this.world.route, s = r.phys.s, v = Math.abs(s.vf), i = r.idx, inp = r.out;
    const Ld = 6 + v * 0.34, ti = i + Math.round(Ld / R.step), tp = R.at(ti);
    const hw = this.hwAt(ti), room = Math.max(0.3, hw - r.meta.width / 2 - 1.6), lane = Math.max(-room, Math.min(room, r.lane * room * 0.7 + Math.sin(this.time * 0.4 + r.wob) * room * 0.25));
    const nx = tp[3], nz = -tp[2];                                                   // normal kanan-kiri
    const gx = tp[0] + nx * lane, gz = tp[1] + nz * lane;
    const err = CR.wrapAngle(Math.atan2(gx - s.x, gz - s.z) - s.yaw);
    inp.steer = Math.max(-1, Math.min(1, -err * 2.4));
    let tv = 999; const look = Math.min(40, 4 + Math.ceil(v * 1.5 / R.step)); for (let k = 0; k <= look; k++) tv = Math.min(tv, R.vmax[(i + k) % R.n] + k * 0.4);
    tv *= r.skill * boostFactor; tv = Math.min(tv, r.phys.stats.top * 0.97);
    // anti-keluar jalur: jauh dari tengah -> pelan
    const dx = s.x - R.px[i], dz = s.z - R.pz[i], off = Math.hypot(dx, dz); if (off > Math.max(1.5, room * 1.3)) tv = Math.min(tv, 18);
    inp.throttle = v < tv ? 1 : 0; inp.brake = v > tv * 1.07 ? Math.min(1, (v - tv * 1.07) / 8 + 0.3) : 0; if (v < 3 && tv > 8) { inp.brake = 0; inp.throttle = 1; }
    inp.handbrake = false; inp.shiftUp = inp.shiftDown = false;
    if (r.nitroHold > 0) { r.nitroHold -= dt; inp.nitro = s.nitro > 0.02; } else { inp.nitro = false; if (Math.abs(err) < 0.05 && tv > 50 && v > 25 && s.nitro > 0.45 * r.phys.stats.nosCap && Math.random() < dt * 0.35) r.nitroHold = 2 + Math.random() * 2; }
    return inp;
  }
  trackProgress(r, dt) {
    const R = this.world.route, s = r.phys.s;
    let idx = R.nearest(s.x, s.z, r.idx), d2 = (R.px[idx] - s.x) ** 2 + (R.pz[idx] - s.z) ** 2;
    if (d2 > 900) { const g = R.nearest(s.x, s.z, -1); if ((R.px[g] - s.x) ** 2 + (R.pz[g] - s.z) ** 2 < d2) idx = g; }
    let d = idx - r.last; if (d > R.n / 2) d -= R.n; if (d < -R.n / 2) d += R.n; if (Math.abs(d) > 40) d = 0;
    r.total += d; r.last = idx; r.idx = idx;
    r.frac = (R.tx[idx] * (s.x - R.px[idx]) + R.tz[idx] * (s.z - R.pz[idx])) / R.step;   // posisi pecahan di sepanjang segmen
    r.prog = r.total + r.frac;
    const fwd = Math.sin(s.yaw) * R.tx[idx] + Math.cos(s.yaw) * R.tz[idx]; r.wrong = fwd < -0.35 && Math.abs(s.vf) > 6;
    const done = Math.max(0, Math.floor(r.prog / R.n));
    if (done > r.lapsDone && r.finish == null) {
      r.lapsDone = done; const lt = this.time - r.lapStart; r.lapStart = this.time; r.lapTimes.push(lt);
      if (r.best == null || lt < r.best) { r.best = lt; r.newBest = true; }
      if (done >= this.laps) { r.finish = this.time; this.onFinishRacer(r); }
      else if (r.isPlayer) { this.toast('LAP ' + (done + 1) + ' / ' + this.laps + '  ·  ' + CR.fmtTime(lt) + (r.newBest && done > 0 ? '  ★' : ''), 'lap', 2200); CR.Audio.sfx.lap(); }
    } else if (done > r.lapsDone) r.lapsDone = done;
  }
  onFinishRacer(r) {
    if (!r.isPlayer) return;
    this.autopilot = true; this.toast('FINISH!', 'big', 2500); CR.Audio.sfx.beep(true);
    this.finishAt = this.time; this.state = 'finished';
  }
  ranks() {
    const arr = this.racers.slice().sort((a, b) => (a.finish != null && b.finish != null) ? a.finish - b.finish : a.finish != null ? -1 : b.finish != null ? 1 : b.prog - a.prog);
    arr.forEach((r, i) => r.rank = i + 1); return arr;
  }
  resetPlayer() {
    const r = this.player, R = this.world.route, s = r.phys.s, i = R.nearest(s.x, s.z, -1), p = R.at(i);
    r.phys.place(p[0], p[1], Math.atan2(p[2], p[3]), this.world); r.idx = r.last = i; r.view.root.visible = true; this.cam.reset(s); this.toast('Posisi dipulihkan', '', 1200);
    const base = Math.floor(r.prog / R.n) * R.n; r.total = base + i; r.phys.s.nitro = Math.max(0, r.phys.s.nitro - 0.1);
  }
  /* ---------------- update ---------------- */
  update(dt) {
    if (this.state === 'idle' || this.paused) return;
    dt = Math.min(dt, 0.05);
    const inp = CR.Input.poll(), p = this.player, ps = p.phys.s, S = this.settings;
    if (inp.pause) { this.env.onPause && this.env.onPause(); return; }
    if (inp.camera) this.toast('Kamera: ' + this.cam.names[(this.cam.next() , this.cam.mode)], '', 900);
    const racing = this.state === 'racing' || this.state === 'finished';
    // hitung mundur
    if (this.state === 'countdown') {
      this.cd -= dt; const n = Math.ceil(this.cd);
      if (n !== this.lastCdN && n >= 0) { this.lastCdN = n; if (n > 0) { this.env.hud.big(String(n)); CR.Audio.sfx.beep(false); } else { this.env.hud.big('GO!'); CR.Audio.sfx.beep(true); } }
      if (this.cd <= 0) { this.state = 'racing'; this.time = 0; this.racers.forEach(r => r.lapStart = 0); }
    }
    const neutral = { steer: 0, throttle: 0, brake: 1, nitro: false, handbrake: false, shiftUp: false, shiftDown: false };
    const env = { wet: this.env.weather.state.wet };
    if (racing || this.state === 'countdown') {
      if (racing) this.time += dt;
      const sub = dt > 1 / 45 ? 2 : 1, h = dt / sub;
      for (const r of this.racers) {
        let input;
        if (this.state === 'countdown') { input = neutral; if (r.isPlayer) {} }
        else if (r.isPlayer && !this.autopilot) input = inp;
        else { const bf = r.isPlayer ? 1 : this.rubber(r); input = this.aiInput(r, dt, bf); if (r.isPlayer) input.nitro = false; }
        if (r.isPlayer && racing) { if (inp.reset && !this.autopilot) this.resetPlayer(); }
        for (let k = 0; k < sub; k++) r.phys.step(h, input, this.world, env);
        const s = r.phys.s;
        if (r.isPlayer && inp.nitro && s.nitroOn && !this.nitroPrev) CR.Audio.sfx.nitroStart(); if (r.isPlayer) this.nitroPrev = s.nitroOn;
        if (s.shifted && r.isPlayer) CR.Audio.sfx.shift(CR.CARS[r.id].sound === 'hyper' || CR.CARS[r.id].sound === 'flat');
        if (s.hit > 1.5) { this.hitFx(r, s.hit); }
        if (s.landed > 2) { if (r.isPlayer) CR.Audio.sfx.land(s.landed); }
        this.trackProgress(r, dt);
        // macet -> pulihkan
        if (racing && Math.abs(s.vf) < 1.2 && (r.isPlayer ? !inp.brake && inp.throttle > 0 : true)) r.stuckT += dt; else r.stuckT = 0;
        if (r.stuckT > (r.isPlayer ? 5 : 3)) { r.stuckT = 0; if (r.isPlayer) { if (!this.autopilot) this.resetPlayer(); } else this.resetAI(r); }
      }
      if (racing) this.carCollisions();
      if (!p.out) p.out = {};
      this.ranks();
      if (racing) {
        this.stats(dt, inp);
        if (this.state === 'finished' && this.time - this.finishAt > 3.2 && !this.resultsShown) { this.resultsShown = true; this.env.onFinish && this.env.onFinish(this.buildResult()); }
      }
    }
    this.fx(dt);
    this.racers.forEach(r => r.view.sync(r.phys.s, dt, this.env.weather.state.night, r.phys.s.braking));
    this.updateCamera(dt);
    this.env.weather.update(dt, { x: ps.x, y: ps.y, z: ps.z });
    this.audio(dt);
    this.env.hud.update(this, dt);
  }
  rubber(r) {
    const d = this.player.prog - r.prog; const R = this.world.route.step;  // selisih dalam langkah (5 m)
    let f = 1; if (d > 10) f = 1 + Math.min(0.07, (d - 10) * 0.002); else if (d < -16) f = 1 - Math.min(0.08, (-d - 16) * 0.002);
    return f;
  }
  resetAI(r) {
    const R = this.world.route, s = r.phys.s, i = R.nearest(s.x, s.z, -1), p = R.at(i);
    r.phys.place(p[0], p[1], Math.atan2(p[2], p[3]), this.world); const base = Math.floor(r.prog / R.n) * R.n; r.last = r.idx = i; r.total = base + i; r.phys.s.vf = 8;
  }
  carCollisions() {
    const a = this.racers;
    for (let i = 0; i < a.length; i++) for (let j = i + 1; j < a.length; j++) {
      const A = a[i].phys.s, B = a[j].phys.s, dx = B.x - A.x, dz = B.z - A.z, d2 = dx * dx + dz * dz;
      if (d2 > 28 || Math.abs(A.y - B.y) > 2.5) continue;
      const d = Math.sqrt(d2) || 0.01, min = 2.0;
      if (d < min + 0.9) {
        // ellips: perhitungkan arah memanjang
        const nx = dx / d, nz = dz / d, af = Math.sin(A.yaw) * nx + Math.cos(A.yaw) * nz, bf = Math.sin(B.yaw) * nx + Math.cos(B.yaw) * nz;
        const ra = Math.hypot(a[i].meta.length / 2 * af, a[i].meta.width / 2 * Math.sqrt(1 - af * af)) * 0.95, rb = Math.hypot(a[j].meta.length / 2 * bf, a[j].meta.width / 2 * Math.sqrt(1 - bf * bf)) * 0.95;
        const pen = ra + rb - d; if (pen <= 0) continue;
        const k = pen * 0.5; A.x -= nx * k; A.z -= nz * k; B.x += nx * k; B.z += nz * k;
        const rel = (Math.sin(B.yaw) * B.vf - Math.sin(A.yaw) * A.vf) * nx + (Math.cos(B.yaw) * B.vf - Math.cos(A.yaw) * A.vf) * nz;
        if (rel < -1) { const imp = -rel; A.vf *= 0.95; B.vf *= 0.95; const hit = Math.min(14, imp); [a[i], a[j]].forEach(r => { r.phys.s.hit = Math.max(r.phys.s.hit, hit); if (imp > 4) r.phys.s.cond = Math.max(0, r.phys.s.cond - imp * 0.12); }); if (a[i].isPlayer || a[j].isPlayer) this.hitFx(a[i].isPlayer ? a[i] : a[j], hit); }
      }
    }
  }
  hitFx(r, v) {
    const s = r.phys.s; if (this.time - (r.lastHit || -9) < 0.15) return; r.lastHit = this.time;
    if (r.isPlayer) { CR.Audio.sfx.hit(v); this.cam.shake = Math.min(1.2, this.cam.shake + v * 0.06); this.player.crashes = (this.player.crashes || 0) + (v > 6 ? 1 : 0); }
    const n = Math.min(14, Math.floor(v * 1.4));
    for (let i = 0; i < n; i++) this.sparks.emit(s.x + (Math.random() - 0.5), s.y + 0.5, s.z + (Math.random() - 0.5), (Math.random() - 0.5) * 8, 2 + Math.random() * 4, (Math.random() - 0.5) * 8, 0.35 + Math.random() * 0.3);
  }
  fx(dt) {
    const wetK = this.env.weather.state.wet;
    for (const r of this.racers) {
      const s = r.phys.s, m = r.meta, w = m.wheels.RL, fx = Math.sin(s.yaw), fz = Math.cos(s.yaw), lx = Math.cos(s.yaw), lz = -Math.sin(s.yaw);
      const skidding = !s.air && ((s.slip > 0.22 && Math.abs(s.vf) > 9) || (s.braking && Math.abs(s.vf) > 28) || (s.nitroOn && s.slip > 0.1)) && s.surf === 1;
      const key = r.isPlayer ? 'p' : 'r' + r.grid;
      ['L', 'R'].forEach(side => {
        const a = (side === 'L' ? 1 : -1) * Math.abs(w.pos[0]), b = w.pos[2], x = s.x + lx * a + fx * b, z = s.z + lz * a + fz * b;
        if (skidding) this.skids.add(key + side, x, s.y, z, Math.sin(s.yaw), Math.cos(s.yaw), 0.15, Math.min(1, 0.5 + s.slip));
        else this.skids.stop(key + side);
        if (skidding && Math.random() < dt * 40) this.smoke.emit(x, s.y + 0.2, z, (Math.random() - 0.5) * 1.2 - fx * s.vf * 0.05, 0.8 + Math.random() * 0.8, (Math.random() - 0.5) * 1.2 - fz * s.vf * 0.05, 0.9 + Math.random() * 0.6);
      });
    }
    this.smoke.update(dt, 0.2); this.sparks.update(dt, -14);
  }
  stats(dt, inp) {
    const s = this.player.phys.s, P = CR.Storage.p.stats;
    this.topSpeed = Math.max(this.topSpeed || 0, Math.abs(s.vf)); this.driftTotal = this.driftTotal || 0; this.nitroUsed = (this.nitroUsed || 0) + (s.nitroOn ? dt : 0);
    if (s.drifting) { this.driftRun = (this.driftRun || 0) + dt * Math.abs(s.vf) * 0.9; this.driftDist = (this.driftDist || 0) + Math.abs(s.vf) * dt; }
    else if (this.driftRun) { if (this.driftRun > 120) { const pts = Math.round(this.driftRun / 10) * 10; this.driftTotal += pts; this.toast('DRIFT +' + pts, 'drift', 1200); } this.driftRun = 0; }
    if (this.player.wrong && !this.autopilot) { if (!this.wrongShown) { this.toast('⚠ ARAH SALAH', 'warn', 1500); CR.Audio.sfx.wrong(); this.wrongShown = true; } } else this.wrongShown = false;
    if (s.nitro < 0.02 && this.nitroWas) this.toast('NITRO HABIS', 'warn', 900); this.nitroWas = s.nitro > 0.2;
  }
  updateCamera(dt) { const p = this.player; this.cam.update(dt, p.phys.s, this.world, p.meta); p.view.root.visible = true; }
  audio(dt) {
    const s = this.player.phys.s, A = CR.Audio;
    A.updateEngine(s.rpm, Math.max(s.throttle, 0.05), Math.abs(s.vf), s.nitroOn);
    A.updateLoops({ slip: s.slip * (s.drifting || s.braking ? 1.4 : 0.9), speed: Math.abs(s.vf), braking: s.braking && s.surf === 1, surf: s.surf, rain: this.env.weather.state.rain, nitro: s.nitroOn });
  }
  buildResult() {
    const list = this.ranks().map(r => ({ name: r.name, car: r.id, isPlayer: r.isPlayer, time: r.finish, best: r.best, laps: r.lapsDone, color: r.color }));
    const rank = this.player.rank, n = this.racers.length, M = this.mapDef.reward, mult = [1, 0.7, 0.5, 0.35, 0.25, 0.2][rank - 1] || 0.15;
    const coins = Math.round((2400 * this.laps * 0.5 + 1200) * M * mult / 10) * 10 + Math.min(4000, Math.round((this.driftTotal || 0) * 0.4 / 10) * 10);
    const xp = Math.round((120 + 260 * mult * M + (this.driftTotal || 0) * 0.05) / 5) * 5;
    return { rank, total: n, time: this.player.finish, best: this.player.best, coins, xp, drift: this.driftTotal || 0, topSpeed: this.topSpeed || 0, list, map: this.cfg.map, laps: this.laps };
  }
  /* simpan hasil ke profil */
  commit(res) {
    if (this.committed) return; this.committed = true; const P = CR.Storage.p, st = P.stats, car = P.cars[this.cfg.car];
    P.coins += res.coins; P.xp += res.xp; st.races++; if (res.rank === 1) st.wins++; if (res.rank <= 3) st.podiums++;
    st.distance += (this.player.phys.s.dist || 0) / 1000; st.topSpeed = Math.max(st.topSpeed, res.topSpeed * 3.6); st.driftDist += (this.driftDist || 0) / 1000; st.nitroUsed += this.nitroUsed || 0; st.crashes += this.player.crashes || 0;
    st.playtime += this.time || 0; const key = this.cfg.map; if (res.best && (!st.bestLaps[key] || res.best < st.bestLaps[key])) st.bestLaps[key] = res.best;
    car.cond = Math.max(0, Math.round(this.player.phys.s.cond)); CR.Storage.save();
  }
  /* batal di tengah balapan: simpan kondisi mobil saja */
  abort() { if (!this.committed && this.player) { const car = CR.Storage.p.cars[this.cfg.car]; car.cond = Math.max(0, Math.round(this.player.phys.s.cond)); CR.Storage.save(); } }
  dispose() {
    this.state = 'idle'; CR.Audio.stopEngine(); CR.Audio.stopLoops();
    (this.objs || []).forEach(o => { this.scene.remove(o); });
    if (this.world) { this.env.weather.attachWorld(null); }
    this.objs = []; this.racers = [];
  }
};
