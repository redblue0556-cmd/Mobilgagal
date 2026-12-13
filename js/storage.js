/* Penyimpanan profil pemain (localStorage, aman jika diblokir) */
CR.Storage = (function () {
  const KEY = 'cityrush.profile.v1';
  let mem = null, lsOk = true;
  function fresh() {
    return {
      v: 1, name: 'Racer', xp: 0, coins: 25000, created: Date.now(),
      selected: 'hammerhead',
      cars: { hammerhead: CR.Storage.newCar('hammerhead') },
      stats: { races: 0, wins: 0, podiums: 0, distance: 0, topSpeed: 0, driftDist: 0, nitroUsed: 0, crashes: 0, playtime: 0, bestLaps: {} },
      settings: Object.assign({}, CR.DEFAULT_SETTINGS)
    };
  }
  function newCar(id) {
    return { cond: 100, up: { engine: 0, accel: 0, handling: 0, nitro: 0 },
      look: { paint: '#d3121c', finish: 'gloss', rim: '#101114', caliper: '#e01b24', neon: null } };
  }
  function load() {
    let p = null;
    try { const s = localStorage.getItem(KEY); if (s) p = JSON.parse(s); } catch (e) { lsOk = false; }
    if (!p || p.v !== 1) p = fresh();
    p.settings = Object.assign({}, CR.DEFAULT_SETTINGS, p.settings || {});
    for (const id of Object.keys(p.cars)) {
      const c = p.cars[id], d = newCar(id);
      c.up = Object.assign({}, d.up, c.up); c.look = Object.assign({}, d.look, c.look);
    }
    mem = p; return p;
  }
  function save() { try { localStorage.setItem(KEY, JSON.stringify(mem)); } catch (e) { lsOk = false; } }
  function reset() { mem = fresh(); save(); return mem; }
  return { newCar, fresh, load, save, reset, get p() { return mem || load(); }, get persistent() { return lsOk; } };
})();

/* Level pemain dari XP */
CR.levelFromXp = xp => { let l = 1, need = 400, x = xp; while (x >= need) { x -= need; l++; need = Math.round(need * 1.25); } return { level: l, into: x, need }; };

/* Statistik efektif mobil (dasar + upgrade + kondisi) */
CR.effectiveStats = function (carId, owned) {
  const base = CR.CARS[carId], oc = owned || CR.Storage.p.cars[carId] || CR.Storage.newCar(carId), up = oc.up;
  const m = k => { let f = 1; for (const u in CR.UPGRADES) if (CR.UPGRADES[u].key === k) f += CR.UPGRADES[u].per * (up[u] || 0); return f; };
  const wear = 0.82 + 0.18 * (oc.cond / 100);                // mobil rusak = lebih lemah
  return { top: base.top * m('top') * (0.9 + 0.1 * wear), acc: base.acc * m('acc') * wear, hnd: base.hnd * m('hnd') * (0.9 + 0.1 * wear),
           grip: base.grip, nos: base.nos * m('nos'), nosCap: 1 + 0.12 * (up.nitro || 0), cond: oc.cond };
};
CR.statBars = function (carId, owned) {            // 0..100 untuk tampilan
  const e = CR.effectiveStats(carId, owned);
  return { speed: Math.min(100, (e.top - 40) / 0.6), accel: Math.min(100, (e.acc - 8) / 0.2), handling: Math.min(100, (e.hnd - 0.5) * 100 + 10), nitro: Math.min(100, e.nos * 55 * (e.nosCap)) };
};
