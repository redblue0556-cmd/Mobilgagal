/* Lobby & menu: Balap, Garasi, Shop, Bengkel, Perbaiki/Tingkatkan, Profil, Pengaturan, Jeda, Hasil */
CR.UI = (function () {
  let M = null, screen = 'home', shopTab = 'cars', modTab = 'paint', setup = null, $ = s => document.querySelector(s);
  const fmt = n => Math.round(n).toLocaleString('id-ID');
  const esc = s => String(s).replace(/[&<>"]/g, c => ({ '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;' }[c]));
  const P = () => CR.Storage.p, save = () => CR.Storage.save();
  const NAV = [['home', '🏁', 'Balap'], ['garage', '🚗', 'Garasi'], ['shop', '🛒', 'Shop'], ['mod', '🎨', 'Bengkel'], ['upgrade', '🔧', 'Perbaiki'], ['profile', '👤', 'Profil'], ['settings', '⚙️', 'Setelan']];

  function init(main) {
    M = main; setup = { map: 'sf', laps: 0, rivals: 3 };
    $('#nav').innerHTML = NAV.map(n => '<button data-go="' + n[0] + '"><span>' + n[1] + '</span><em>' + n[2] + '</em></button>').join('');
    document.addEventListener('click', e => {
      const t = e.target.closest('[data-go],[data-act]'); if (!t) return;
      if (t.dataset.go) { CR.Audio.sfx.click(); go(t.dataset.go); }
      else if (t.dataset.act && ACT[t.dataset.act]) { CR.Audio.init(); ACT[t.dataset.act](t.dataset, t); }
    });
    document.addEventListener('input', e => { const t = e.target; if (t.dataset && t.dataset.set) onSet(t); });
    document.addEventListener('change', e => { const t = e.target; if (t.dataset && t.dataset.set) onSet(t); });
    topbar();
  }
  function topbar() {
    const p = P(), lv = CR.levelFromXp(p.xp);
    $('#tb-name').textContent = p.name; $('#tb-lv').textContent = 'LV ' + lv.level; $('#tb-xp').style.width = (100 * lv.into / lv.need) + '%'; $('#tb-coins').textContent = fmt(p.coins);
    const c = p.cars[p.selected]; $('#tb-car').textContent = CR.CARS[p.selected].name;
  }
  function go(s) {
    screen = s; $('#nav').querySelectorAll('button').forEach(b => b.classList.toggle('on', b.dataset.go === s));
    topbar(); render(); const p = P(); M.showroom.show(p.selected, p.cars[p.selected].look).catch(err => M.fatal(err));
  }
  function render() { const R = SCREENS[screen]; const el = $('#panel'); el.innerHTML = R(); el.scrollTop = 0; el.className = 'panel s-' + screen; }
  const bars = (id, owned) => { const b = CR.statBars(id, owned); return [['Kecepatan', b.speed], ['Akselerasi', b.accel], ['Handling', b.handling], ['Nitro', b.nitro]].map(x => '<div class="bar"><label>' + x[0] + '</label><i><b style="width:' + Math.max(4, Math.min(100, x[1])) + '%"></b></i></div>').join(''); };
  const price = n => n ? '<span class="price">🪙 ' + fmt(n) + '</span>' : '<span class="price free">Gratis</span>';
  function toast(msg, bad) { const d = document.createElement('div'); d.className = 'ltoast' + (bad ? ' bad' : ''); d.textContent = msg; document.body.appendChild(d); setTimeout(() => d.classList.add('out'), 1800); setTimeout(() => d.remove(), 2300); }
  function pay(n) { const p = P(); if (p.coins < n) { toast('Koin tidak cukup (kurang ' + fmt(n - p.coins) + ')', true); CR.Audio.sfx.err(); return false; } p.coins -= n; save(); topbar(); CR.Audio.sfx.buy(); return true; }
  const unl = () => { const p = P(); p.unlocked = p.unlocked || { paint: {}, finish: {}, rim: {}, caliper: {}, neon: {} }; return p.unlocked; };
  const isUnl = (kind, key, pr) => pr === 0 || !!(unl()[kind] && unl()[kind][key]);

  /* ---------- layar ---------- */
  const SCREENS = {
    home() {
      const p = P(), c = CR.CARS[p.selected], o = p.cars[p.selected], S = p.settings;
      const maps = CR.MAP_ORDER.map(id => { const m = CR.MAPS[id], bl = p.stats.bestLaps[id]; return '<div class="card map ' + (setup.map === id ? 'on' : '') + '" data-act="map" data-id="' + id + '"><img src="' + CR.url('assets/maps/' + id + '/minimap.png') + '" alt=""><div><h4>' + m.name + '</h4><p>' + m.desc + '</p><small>Lap terbaik: ' + CR.fmtTime(bl) + '</small></div></div>'; }).join('');
      const seg = (k, vals, cur) => '<div class="seg">' + vals.map(v => '<button class="' + (String(cur) === String(v[0]) ? 'on' : '') + '" data-act="seg" data-k="' + k + '" data-v="' + v[0] + '">' + v[1] + '</button>').join('') + '</div>';
      return '<h2>Pilih Balapan</h2><div class="maps">' + maps + '</div>' +
        '<div class="row"><label>Jumlah lap</label>' + seg('laps', [[0, 'Default'], [1, '1'], [2, '2'], [3, '3'], [5, '5']], setup.laps) + '</div>' +
        '<div class="row"><label>Lawan</label>' + seg('rivals', [[0, '0'], [1, '1'], [2, '2'], [3, '3'], [4, '4'], [5, '5']], setup.rivals) + '</div>' +
        '<div class="row"><label>Cuaca</label>' + seg('weather', Object.keys(CR.WEATHERS).map(k => [k, CR.WEATHERS[k].icon + ' ' + CR.WEATHERS[k].name]), S.weather) + '</div>' +
        '<div class="row"><label>Transmisi</label>' + seg('transmission', [['auto', 'Otomatis'], ['manual', 'Manual']], S.transmission) + '</div>' +
        '<div class="row"><label>Kontrol</label>' + seg('steering', [['arrows', 'Tombol Panah'], ['wheel', 'Setir'], ['tilt', 'Tilt']], S.steering) + '</div>' +
        ((p.items && p.items.nitro) ? '<div class="row"><label>Paket Nitro (' + p.items.nitro + ')</label><div class="seg"><button class="' + (setup.usePack ? 'on' : '') + '" data-act="pack">Mulai dengan nitro penuh</button></div></div>' : '') +
        '<div class="carbox"><div><h3>' + c.name + ' <em class="cls">' + c.cls + '</em></h3><div class="bars">' + bars(p.selected, o) + '</div><small>Kondisi ' + Math.round(o.cond) + '%' + (o.cond < 50 ? ' — sebaiknya diperbaiki' : '') + '</small></div></div>' +
        '<button class="cta" data-act="start">MULAI BALAP ▶</button>';
    },
    garage() {
      const p = P();
      return '<h2>Garasi</h2><p class="hint">Geser untuk memutar mobil, scroll / cubit untuk zoom.</p><div class="list">' + CR.CAR_ORDER.map(id => {
        const c = CR.CARS[id], own = p.cars[id], sel = p.selected === id;
        return '<div class="card car ' + (sel ? 'on' : '') + (own ? '' : ' locked') + '"><div class="ci"><h4>' + c.name + ' <em class="cls">' + c.cls + '</em></h4><p>' + c.desc + '</p><div class="bars">' + bars(id, own) + '</div></div><div class="ca">' +
          (own ? (sel ? '<span class="tag">Dipakai</span>' : '<button data-act="select" data-id="' + id + '">Pakai</button>') + '<button class="ghost" data-act="inspect" data-id="' + id + '">Lihat 3D</button>' : '<button data-act="goshop">🔒 ' + fmt(c.price) + '</button><button class="ghost" data-act="inspect" data-id="' + id + '">Pratinjau 3D</button>') + '</div></div>';
      }).join('') + '</div><div class="row"><button data-go="mod">🎨 Bengkel</button><button data-go="upgrade">🔧 Perbaiki / Upgrade</button></div>';
    },
    shop() {
      const p = P(), tabs = [['cars', 'Mobil'], ['paint', 'Cat'], ['wheel', 'Velg & Kaliper'], ['neon', 'Neon'], ['parts', 'Suku Cadang']];
      let body = '';
      if (shopTab === 'cars') body = '<div class="list">' + CR.CAR_ORDER.map(id => { const c = CR.CARS[id], own = p.cars[id]; return '<div class="card car' + (own ? ' on' : '') + '"><div class="ci"><h4>' + c.name + ' <em class="cls">' + c.cls + '</em></h4><p>' + c.desc + '</p><div class="bars">' + bars(id, own) + '</div></div><div class="ca">' + (own ? '<span class="tag">Dimiliki</span>' : '<button data-act="buycar" data-id="' + id + '">Beli ' + price(c.price) + '</button>') + '<button class="ghost" data-act="inspect" data-id="' + id + '">Lihat 3D</button></div></div>'; }).join('') + '</div>';
      else if (shopTab === 'parts') body = '<div class="list">' +
        '<div class="card car"><div class="ci"><h4>🔥 Paket Nitro</h4><p>Mulai balapan berikutnya dengan tangki nitro penuh. Dimiliki: ' + ((p.items && p.items.nitro) || 0) + '</p></div><div class="ca"><button data-act="buyitem" data-id="nitro">Beli ' + price(1500) + '</button></div></div>' +
        '<div class="card car"><div class="ci"><h4>🧰 Repair Kit</h4><p>Memulihkan 40% kondisi mobil yang dipakai.</p></div><div class="ca"><button data-act="buyitem" data-id="repair">Beli ' + price(1200) + '</button></div></div>' +
        '<div class="card car"><div class="ci"><h4>🏁 Upgrade Performa</h4><p>Mesin, akselerasi, handling dan nitro ada di menu Perbaiki.</p></div><div class="ca"><button data-go="upgrade">Buka</button></div></div></div>';
      else body = cosGrid(shopTab === 'wheel' ? 'wheel' : shopTab, 'shop');
      return '<h2>Shop</h2><div class="tabs">' + tabs.map(t => '<button class="' + (shopTab === t[0] ? 'on' : '') + '" data-act="shoptab" data-id="' + t[0] + '">' + t[1] + '</button>').join('') + '</div>' + body;
    },
    mod() {
      const tabs = [['paint', 'Cat'], ['finish', 'Finish'], ['wheel', 'Velg'], ['caliper', 'Kaliper'], ['neon', 'Neon'], ['perf', 'Performa']];
      return '<h2>Bengkel · ' + CR.CARS[P().selected].name + '</h2><div class="tabs">' + tabs.map(t => '<button class="' + (modTab === t[0] ? 'on' : '') + '" data-act="modtab" data-id="' + t[0] + '">' + t[1] + '</button>').join('') + '</div>' +
        (modTab === 'perf' ? upgradeBody() : cosGrid(modTab, 'mod'));
    },
    upgrade() { return '<h2>Perbaiki & Tingkatkan</h2>' + upgradeBody(); },
    profile() {
      const p = P(), lv = CR.levelFromXp(p.xp), st = p.stats, own = Object.keys(p.cars).length;
      const cell = (a, b) => '<div class="stat"><b>' + a + '</b><span>' + b + '</span></div>';
      return '<h2>Profil</h2><div class="prof"><div class="avatar">' + esc(p.name.slice(0, 1).toUpperCase()) + '</div><div><input id="pname" value="' + esc(p.name) + '" maxlength="14" data-set="name"><div class="xpbar"><i style="width:' + (100 * lv.into / lv.need) + '%"></i></div><small>Level ' + lv.level + ' · ' + fmt(lv.into) + ' / ' + fmt(lv.need) + ' XP</small></div></div>' +
        '<div class="stats">' + cell(st.races, 'Balapan') + cell(st.wins, 'Menang') + cell(st.podiums, 'Podium') + cell(st.distance.toFixed(1) + ' km', 'Jarak') + cell(Math.round(st.topSpeed) + ' km/h', 'Kecepatan tertinggi') + cell(st.driftDist.toFixed(1) + ' km', 'Drift') + cell(Math.round(st.nitroUsed) + ' dtk', 'Nitro dipakai') + cell(st.crashes, 'Tabrakan') + '</div>' +
        '<h3>Koleksi mobil (' + own + '/' + CR.CAR_ORDER.length + ')</h3><div class="coll">' + CR.CAR_ORDER.map(id => '<div class="chip ' + (P().cars[id] ? 'on' : '') + '">' + (P().cars[id] ? '✔ ' : '🔒 ') + CR.CARS[id].name + '</div>').join('') + '</div>' +
        '<h3>Lap terbaik</h3>' + CR.MAP_ORDER.map(id => '<div class="row"><label>' + CR.MAPS[id].name + '</label><b>' + CR.fmtTime(st.bestLaps[id]) + '</b></div>').join('') +
        '<div class="row"><button class="danger" data-act="reset">Reset progres</button>' + (CR.Storage.persistent ? '' : '<small>⚠ Penyimpanan browser diblokir — progres tidak tersimpan.</small>') + '</div>';
    },
    settings() { return '<h2>Setelan</h2>' + settingsBody(); }
  };

  function cosGrid(kind, mode) {
    const p = P(), look = p.cars[p.selected].look; let items = [], cur;
    if (kind === 'paint') { items = CR.PAINTS.map(x => ({ key: x[1], label: x[0], price: x[2], sw: x[1] })); cur = look.paint; }
    else if (kind === 'finish') { items = CR.FINISHES.map(x => ({ key: x.id, label: x.name, price: x.price, sw: '#8a93a3' })); cur = look.finish; }
    else if (kind === 'wheel') { items = CR.RIM_COLORS.map(x => ({ key: x[1], label: 'Velg ' + x[0], price: x[2], sw: x[1], k2: 'rim' })); cur = look.rim; }
    else if (kind === 'caliper') { items = CR.CALIPERS.map(x => ({ key: x[1], label: 'Kaliper ' + x[0], price: x[2], sw: x[1], k2: 'caliper' })); cur = look.caliper; }
    else if (kind === 'neon') { items = CR.NEON.map(x => ({ key: x[1] || 'off', label: 'Neon ' + x[0], price: x[2], sw: x[1] || '#222', k2: 'neon' })); cur = look.neon || 'off'; }
    let extra = '';
    if (kind === 'wheel' && mode === 'shop') extra = '<h3>Kaliper</h3>' + cosGrid('caliper', mode);
    return '<div class="sw">' + items.map(it => { const k = it.k2 || kind, ul = isUnl(k, it.key, it.price), on = cur === it.key;
      return '<button class="swb ' + (on ? 'on' : '') + (ul ? '' : ' lock') + '" data-act="cos" data-kind="' + k + '" data-key="' + it.key + '" data-price="' + it.price + '" data-mode="' + mode + '"><i style="background:' + it.sw + '"></i><span>' + it.label + '</span><small>' + (ul ? (on ? 'Terpasang' : 'Dimiliki') : '🪙 ' + fmt(it.price)) + '</small></button>'; }).join('') + '</div>' + extra;
  }
  function upgradeBody() {
    const p = P(), id = p.selected, o = p.cars[id], c = CR.CARS[id], cost = CR.repairCost(id, o.cond);
    let h = '<div class="card"><h4>' + c.name + '</h4><div class="bar big"><label>Kondisi ' + Math.round(o.cond) + '%</label><i class="' + (o.cond < 40 ? 'bad' : '') + '"><b style="width:' + o.cond + '%"></b></i></div>' + (o.cond >= 100 ? '<small>Mobil dalam kondisi prima.</small>' : '<button data-act="repair">Perbaiki penuh ' + price(cost) + '</button>') + '</div>';
    h += '<div class="bars big">' + bars(id, o) + '</div>';
    h += Object.keys(CR.UPGRADES).map(u => { const d = CR.UPGRADES[u], lv = o.up[u] || 0, maxed = lv >= CR.MAX_UP; let pips = ''; for (let i = 0; i < CR.MAX_UP; i++) pips += '<u class="' + (i < lv ? 'on' : '') + '"></u>';
      return '<div class="card up"><div class="ci"><h4>' + d.icon + ' ' + d.name + '</h4><div class="pips">' + pips + '</div><small>+' + Math.round(d.per * 100) + '% per tingkat</small></div><div class="ca">' + (maxed ? '<span class="tag">MAKS</span>' : '<button data-act="upgrade" data-id="' + u + '">Upgrade ' + price(CR.upgradeCost(u, lv)) + '</button>') + '</div></div>'; }).join('');
    return h;
  }
  function settingsBody(quick) {
    const S = P().settings, sl = (k, l) => '<div class="row"><label>' + l + '</label><input type="range" min="0" max="1" step="0.01" value="' + S[k] + '" data-set="' + k + '"><span class="val">' + Math.round(S[k] * 100) + '</span></div>';
    const seg = (k, vals) => '<div class="seg">' + vals.map(v => '<button class="' + (String(S[k]) === String(v[0]) ? 'on' : '') + '" data-act="seg" data-k="' + k + '" data-v="' + v[0] + '" data-q="' + (quick ? 1 : 0) + '">' + v[1] + '</button>').join('') + '</div>';
    return '<h3>Audio</h3>' + sl('master', 'Volume utama') + sl('engine', 'Mesin') + sl('sfx', 'Efek suara') + sl('music', 'Musik') +
      '<h3>Kontrol</h3><div class="row"><label>Gaya kemudi</label>' + seg('steering', [['arrows', '◀ ▶ Tombol'], ['wheel', '🎡 Setir'], ['tilt', '📱 Tilt']]) + '</div>' +
      '<div class="row"><label>Sensitivitas tilt</label><input type="range" min="0.5" max="2" step="0.05" value="' + S.tiltSens + '" data-set="tiltSens"><span class="val">' + S.tiltSens.toFixed(2) + '</span></div>' +
      '<div class="row"><label>Transparansi tombol</label><input type="range" min="0.3" max="1" step="0.05" value="' + S.controlsOpacity + '" data-set="controlsOpacity"><span class="val">' + S.controlsOpacity + '</span></div>' +
      '<div class="row"><label>Transmisi</label>' + seg('transmission', [['auto', 'Otomatis'], ['manual', 'Manual (E/Q)']]) + '</div>' +
      '<div class="row"><label>Tombol layar</label>' + seg('touch', [['auto', 'Otomatis'], ['on', 'Selalu'], ['off', 'Sembunyi']]) + '</div>' +
      '<h3>Tampilan</h3><div class="row"><label>Kualitas grafis</label>' + seg('quality', [['low', 'Rendah'], ['medium', 'Sedang'], ['high', 'Tinggi']]) + '</div>' +
      '<div class="row"><label>Satuan</label>' + seg('units', [['kmh', 'km/jam'], ['mph', 'mph']]) + '</div>' +
      '<p class="hint">Kontrol keyboard: ←→ / A D belok · ↑ / W gas · ↓ / S rem &amp; mundur · Shift nitro · Spasi drift/rem tangan · E/Q ganti gigi (manual) · C kamera · R pulihkan posisi · Esc jeda.</p>';
  }
  function onSet(t) {
    const S = P().settings, k = t.dataset.set;
    if (k === 'name') { P().name = t.value.trim().slice(0, 14) || 'Racer'; save(); topbar(); return; }
    const v = parseFloat(t.value); S[k] = v; const sp = t.parentNode.querySelector('.val'); if (sp) sp.textContent = (k === 'tiltSens') ? v.toFixed(2) : (k === 'controlsOpacity' ? v : Math.round(v * 100));
    CR.Audio.setVolumes({ master: S.master, engine: S.engine, sfx: S.sfx, music: S.music }); save();
    if (k === 'controlsOpacity') M.rebuildTouch();
  }

  const ACT = {
    map(d) { setup.map = d.id; render(); },
    seg(d) {
      const S = P().settings, k = d.k; let v = d.v; if (k === 'laps' || k === 'rivals') { setup[k] = parseInt(v); render(); return; }
      if (!isNaN(parseFloat(v)) && k !== 'weather' && k !== 'touch') v = parseFloat(v); S[k] = v; save();
      if (k === 'steering' && v === 'tilt') CR.Input.enableTilt();
      if (k === 'quality') M.applyQuality(); M.rebuildTouch();
      if (d.q === '1') { M.pauseSettings(); } else render();
    },
    pack() { setup.usePack = !setup.usePack; render(); },
    select(d) { P().selected = d.id; save(); go(screen); CR.Audio.sfx.ok(); },
    inspect(d) { const o = P().cars[d.id]; M.showroom.show(d.id, o ? o.look : CR.Storage.newCar(d.id).look); },
    goshop() { shopTab = 'cars'; go('shop'); },
    shoptab(d) { shopTab = d.id; render(); },
    modtab(d) { modTab = d.id; render(); },
    buycar(d) { const c = CR.CARS[d.id]; if (P().cars[d.id]) return; if (pay(c.price)) { P().cars[d.id] = CR.Storage.newCar(d.id); P().selected = d.id; save(); toast(c.name + ' dibeli!'); go('shop'); } },
    buyitem(d) { const p = P(); p.items = p.items || { nitro: 0 }; if (d.id === 'nitro') { if (pay(1500)) { p.items.nitro++; save(); toast('Paket nitro +1'); render(); } } else { const o = p.cars[p.selected]; if (o.cond >= 100) return toast('Mobil sudah prima'); if (pay(1200)) { o.cond = Math.min(100, o.cond + 40); save(); toast('Kondisi +40%'); render(); } } },
    cos(d) {
      const p = P(), o = p.cars[p.selected], kind = d.kind, key = d.key, pr = parseInt(d.price);
      if (!isUnl(kind, key, pr)) { if (!pay(pr)) return; unl()[kind][key] = 1; save(); toast('Item terbuka!'); }
      if (d.mode === 'shop') { render(); return; }
      const val = (kind === 'neon' && key === 'off') ? null : key; const patch = {}; patch[kind === 'wheel' ? 'rim' : kind] = val; Object.assign(o.look, patch); save(); M.showroom.setLook(o.look); CR.Audio.sfx.ok(); render();
    },
    repair() { const p = P(), o = p.cars[p.selected], c = CR.repairCost(p.selected, o.cond); if (o.cond >= 100) return; if (pay(c)) { o.cond = 100; save(); toast('Mobil diperbaiki'); render(); } },
    upgrade(d) { const p = P(), o = p.cars[p.selected], lv = o.up[d.id] || 0; if (lv >= CR.MAX_UP) return; if (pay(CR.upgradeCost(d.id, lv))) { o.up[d.id] = lv + 1; save(); toast(CR.UPGRADES[d.id].name + ' naik ke ' + (lv + 1)); render(); } },
    reset() { if (confirm('Hapus semua progres dan mulai dari awal?')) { CR.Storage.reset(); go('home'); } },
    start() {
      CR.Audio.init(); const p = P(), S = p.settings; if (S.steering === 'tilt') CR.Input.enableTilt();
      M.startRace({ map: setup.map, car: p.selected, laps: setup.laps || 0, rivals: setup.rivals, weather: S.weather, usePack: !!setup.usePack, difficulty: 0.3 });
    },
    resume() { M.resume(); }, restart() { M.restartRace(); }, quit() { M.quitRace(); }, again() { M.restartRace(); }, lobby() { M.quitRace(); }
  };

  function showPause() { $('#pause-body').innerHTML = settingsBody(true); $('#pause').classList.remove('hidden'); }
  function hidePause() { $('#pause').classList.add('hidden'); }
  function showResults(res, rew) {
    const n = ['', '🥇 JUARA 1', '🥈 Juara 2', '🥉 Juara 3'][res.rank] || ('Posisi ' + res.rank);
    $('#res-body').innerHTML = '<h2>' + n + '</h2><div class="rtable">' + res.list.map((r, i) => '<div class="' + (r.isPlayer ? 'me' : '') + '"><b>' + (i + 1) + '</b><span>' + esc(r.name) + '</span><em>' + (r.time != null ? CR.fmtTime(r.time) : 'DNF') + '</em></div>').join('') + '</div>' +
      '<div class="stats"><div class="stat"><b>🪙 ' + fmt(res.coins) + '</b><span>Hadiah</span></div><div class="stat"><b>' + fmt(res.xp) + ' XP</b><span>Pengalaman</span></div><div class="stat"><b>' + CR.fmtTime(res.best) + '</b><span>Lap terbaik</span></div><div class="stat"><b>' + Math.round(res.topSpeed * 3.6) + '</b><span>Kec. maks km/h</span></div><div class="stat"><b>' + fmt(res.drift) + '</b><span>Poin drift</span></div></div>' +
      '<div class="row"><button class="cta" data-act="again">Balap lagi</button><button data-act="lobby">Ke lobi</button></div>';
    $('#results').classList.remove('hidden');
  }
  function hideResults() { $('#results').classList.add('hidden'); }
  return { init, go, topbar, showPause, hidePause, showResults, hideResults, toast, get screen() { return screen; } };
})();
