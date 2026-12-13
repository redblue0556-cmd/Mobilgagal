/* HUD balapan: kecepatan/RPM/gigi (kanvas), nitro, posisi, lap, waktu, notifikasi, peta mini */
CR.Minimap = class {
  constructor(canvas) { this.c = canvas; this.x = canvas.getContext('2d'); this.img = null; this.mm = null; this.route = null; this.zoom = 0.6; }
  set(world) {
    this.img = world.asset.mmImg; this.mm = world.asset.mm; const R = world.route, pts = []; for (let i = 0; i < R.n; i += 1) pts.push([R.px[i], R.pz[i]]); this.pts = pts;
    // gambar rute ke kanvas offscreen sebesar gambar minimap
    const c = document.createElement('canvas'); c.width = this.mm.w; c.height = this.mm.h; const x = c.getContext('2d'); x.drawImage(this.img, 0, 0);
    x.strokeStyle = 'rgba(40,220,255,0.9)'; x.lineWidth = 2.2; x.lineJoin = 'round'; x.beginPath();
    pts.forEach((p, i) => { const u = (p[0] - this.mm.x0) / this.mm.scale, v = (p[1] - this.mm.z0) / this.mm.scale; i ? x.lineTo(u, v) : x.moveTo(u, v); }); x.closePath(); x.stroke();
    this.base = c;
  }
  draw(race) {
    if (!this.base) return; const g = this.x, W = this.c.width, H = this.c.height, mm = this.mm, p = race.player.phys.s;
    g.clearRect(0, 0, W, H); g.save(); g.beginPath(); g.arc(W / 2, H / 2, W / 2 - 2, 0, 7); g.clip(); g.fillStyle = '#0b0f17'; g.fillRect(0, 0, W, H);
    const u = (p.x - mm.x0) / mm.scale, v = (p.z - mm.z0) / mm.scale, z = this.zoom * 4.5;     // piksel kanvas per piksel gambar (minimap 2 m/px)
    g.translate(W / 2, H * 0.62); g.rotate(-Math.PI / 2 - Math.atan2(Math.cos(p.yaw), Math.sin(p.yaw))); g.scale(z, z); g.translate(-u, -v);
    g.drawImage(this.base, 0, 0);
    race.racers.forEach(r => { if (r.isPlayer) return; const s = r.phys.s, a = (s.x - mm.x0) / mm.scale, b = (s.z - mm.z0) / mm.scale; g.fillStyle = r.color || '#fff'; g.strokeStyle = '#000'; g.lineWidth = 1 / z * 1.2; g.beginPath(); g.arc(a, b, 5 / z, 0, 7); g.fill(); g.stroke(); });
    g.restore();
    // penanda pemain (tetap di tengah, menghadap atas)
    g.save(); g.translate(W / 2, H * 0.62); g.fillStyle = '#ffffff'; g.strokeStyle = '#e01b24'; g.lineWidth = 2; g.beginPath(); g.moveTo(0, -9); g.lineTo(6.5, 7); g.lineTo(0, 3.5); g.lineTo(-6.5, 7); g.closePath(); g.fill(); g.stroke(); g.restore();
    g.strokeStyle = 'rgba(255,255,255,0.35)'; g.lineWidth = 3; g.beginPath(); g.arc(W / 2, H / 2, W / 2 - 2, 0, 7); g.stroke();
  }
};

CR.HUD = class {
  constructor(root) {
    this.root = root; const q = s => root.querySelector(s);
    this.el = { pos: q('#h-pos'), lap: q('#h-lap'), time: q('#h-time'), best: q('#h-best'), speed: q('#h-speed'), unit: q('#h-unit'), gear: q('#h-gear'), nos: q('#h-nos'), cond: q('#h-cond'), toasts: q('#toasts'), big: q('#bigmsg'), gauge: q('#h-gauge'), mini: q('#minimap'), turn: q('#h-turn'), cam: q('#h-trans'), board: q('#h-board') };
    this.g = this.el.gauge.getContext('2d'); this.mini = new CR.Minimap(this.el.mini); this.cache = {}; this.shown = false;
  }
  show(v) { this.root.classList.toggle('hidden', !v); this.shown = v; }
  setWorld(w) { this.mini.set(w); }
  set(k, v) { if (this.cache[k] !== v) { this.cache[k] = v; this.el[k].textContent = v; } }
  toast(txt, cls, dur) {
    const d = document.createElement('div'); d.className = 'toast ' + (cls || ''); d.textContent = txt; this.el.toasts.appendChild(d);
    while (this.el.toasts.children.length > 4) this.el.toasts.removeChild(this.el.toasts.firstChild);
    setTimeout(() => { d.classList.add('out'); setTimeout(() => d.remove(), 400); }, dur || 1600);
  }
  big(txt) { const b = this.el.big; b.textContent = txt; b.classList.remove('pop'); void b.offsetWidth; b.classList.add('pop'); }
  clear() { this.el.toasts.innerHTML = ''; this.el.big.textContent = ''; }
  gauge(race) {
    const s = race.player.phys.s, g = this.g, W = 240, c = W / 2; g.clearRect(0, 0, W, W);
    const a0 = Math.PI * 0.75, a1 = Math.PI * 2.25, rpm = Math.min(1, s.rpm);
    g.lineCap = 'round'; g.lineWidth = 14; g.strokeStyle = 'rgba(255,255,255,0.12)'; g.beginPath(); g.arc(c, c, 100, a0, a1); g.stroke();
    const grd = g.createLinearGradient(0, W, W, 0); grd.addColorStop(0, '#22d3ff'); grd.addColorStop(0.7, '#ffd23a'); grd.addColorStop(1, '#ff2a3a');
    g.strokeStyle = grd; g.beginPath(); g.arc(c, c, 100, a0, a0 + (a1 - a0) * rpm); g.stroke();
    g.strokeStyle = 'rgba(255,60,70,0.9)'; g.lineWidth = 14; g.beginPath(); g.arc(c, c, 100, a0 + (a1 - a0) * 0.88, a1); g.globalAlpha = 0.35; g.stroke(); g.globalAlpha = 1;
    // nitro (busur dalam)
    const n = Math.max(0, Math.min(1, s.nitro / race.player.phys.stats.nosCap));
    g.lineWidth = 7; g.strokeStyle = 'rgba(255,255,255,0.12)'; g.beginPath(); g.arc(c, c, 82, a0, a1); g.stroke();
    g.strokeStyle = s.nitroOn ? '#9fe2ff' : '#2b8bff'; g.beginPath(); g.arc(c, c, 82, a0, a0 + (a1 - a0) * n); g.stroke();
  }
  update(race, dt) {
    const e = this.el, p = race.player, s = p.phys.s, S = race.settings, mph = S.units === 'mph';
    const sp = Math.abs(s.vf) * (mph ? 2.23694 : 3.6); this.set('speed', String(Math.round(sp))); this.set('unit', mph ? 'MPH' : 'KM/H');
    this.set('gear', s.reverse && s.vf < -0.5 ? 'R' : (Math.abs(s.vf) < 0.4 && !s.throttle ? 'N' : String(s.gear)));
    this.set('pos', p.rank + '/' + race.racers.length); this.set('lap', 'LAP ' + Math.min(race.laps, p.lapsDone + 1) + '/' + race.laps);
    this.set('time', race.state === 'countdown' ? '0:00.0' : CR.fmtTime(race.time)); this.set('best', 'Terbaik ' + CR.fmtTime(p.best));
    this.set('cond', 'Kondisi ' + Math.round(s.cond) + '%'); this.set('cam', S.transmission === 'manual' ? 'MANUAL' : 'AUTO');
    this.gauge(race); this.mini.draw(race);
    // petunjuk tikungan di depan
    const R = race.world.route; let ahead = 0, dir = 0, dd = 0;
    for (let k = 4; k < 40; k++) { const i = (p.idx + k) % R.n, j = (i + 1) % R.n, cr = R.tx[i] * R.tz[j] - R.tz[i] * R.tx[j]; if (Math.abs(cr) > 0.07) { ahead = 1; dir = cr; dd = k * R.step; break; } }
    const t = ahead && Math.abs(s.vf) > 18 ? ((dir > 0 ? '◀ ' : '▶ ') + Math.round(dd / 10) * 10 + ' m') : ''; this.set('turn', t);
    // papan peringkat
    if (race.state !== 'countdown') { const rk = race.ranks().slice(0, 4).map(r => '<div class="' + (r.isPlayer ? 'me' : '') + '"><b>' + r.rank + '</b> ' + r.name + '</div>').join(''); if (this.cache.board !== rk) { this.cache.board = rk; e.board.innerHTML = rk; } }
    e.nos.classList.toggle('on', s.nitroOn);
  }
};
