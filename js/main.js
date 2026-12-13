/* Titik masuk: renderer, loop utama, alur lobi <-> balapan */
CR.Main = (function () {
  const M = { state: 'boot' }; let renderer, clock = 0, raceScene, raceCam, weather, hud, race = null, last = 0, loadingEl;
  const $ = s => document.querySelector(s);
  function loading(txt, f) { loadingEl.classList.remove('hidden'); $('#load-txt').textContent = txt; $('#load-bar').style.width = Math.round(100 * f) + '%'; }
  function loaded() { loadingEl.classList.add('hidden'); }
  M.fatal = function (err) {
    console.error(err); loadingEl.classList.remove('hidden'); $('#load-bar').style.width = '0%';
    const file = location.protocol === 'file:';
    $('#load-txt').innerHTML = '⚠ ' + (file ? 'Game harus dibuka lewat server HTTP (bukan file://).<br><code>python3 -m http.server 8000</code> lalu buka <b>http://localhost:8000</b>' : String(err && err.message || err));
  };
  M.applyQuality = function () {
    const q = CR.Storage.p.settings.quality, dpr = window.devicePixelRatio || 1;
    renderer.setPixelRatio(q === 'low' ? 1 : q === 'medium' ? Math.min(dpr, 1.5) : Math.min(dpr, 2)); M.resize(); weather.setQuality(q);
  };
  M.resize = function () { const w = window.innerWidth, h = window.innerHeight; renderer.setSize(w, h); raceCam.aspect = w / h; raceCam.updateProjectionMatrix(); M.showroom.resize(w, h); };
  M.rebuildTouch = function () {
    const S = CR.Storage.p.settings, coarse = window.matchMedia && matchMedia('(pointer:coarse)').matches, mode = S.touch || 'auto';
    CR.Input.destroyTouch(); if (M.state === 'race' && (mode === 'on' || (mode === 'auto' && coarse))) CR.Input.buildTouch($('#hud'), S);
  };
  M.startRace = async function (cfg) {
    if (M.state === 'loading' || M.state === 'race') return;
    const prev = M.state; M.state = 'loading'; CR.Audio.stopMusic();
    try {
      loading('Menyiapkan balapan…', 0);
      race = new CR.Race({ scene: raceScene, camera: raceCam, weather, hud, onFinish: res => M.onFinish(res), onPause: () => M.pause() });
      await race.load(cfg, (t, f) => loading(t, f));
      hud.setWorld(race.world); hud.clear(); $('#lobby').classList.add('hidden'); hud.show(true); loaded();
      M.state = 'race'; M.showroom.active = false; M.rebuildTouch(); CR.Audio.startMusic('race');
    } catch (e) { M.fatal(e); if (race) { race.dispose(); race = null; } M.state = 'lobby'; }
  };
  M.pause = function () { if (M.state !== 'race' || !race) return; race.paused = true; CR.Audio.suspend(); CR.UI.showPause(); };
  M.pauseSettings = function () { CR.UI.showPause(); M.rebuildTouch(); };
  M.resume = function () { if (!race) return; CR.UI.hidePause(); race.paused = false; CR.Audio.resume(); last = performance.now(); };
  M.onFinish = function (res) { race.commit(res); CR.UI.showResults(res); };
  M.restartRace = function () {
    if (!race) return; const cfg = race.cfg; CR.UI.hidePause(); CR.UI.hideResults(); race.abort(); race.dispose(); race = null; hud.show(false); CR.Input.destroyTouch(); CR.Audio.resume(); M.state = 'lobby'; M.startRace(cfg);
  };
  M.quitRace = function () {
    if (race) { race.abort(); race.dispose(); race = null; } CR.UI.hidePause(); CR.UI.hideResults(); hud.show(false); hud.clear(); CR.Input.destroyTouch(); CR.Audio.resume();
    $('#lobby').classList.remove('hidden'); M.state = 'lobby'; M.showroom.active = true; CR.UI.go('home'); CR.Audio.startMusic('menu');
  };
  function frame(now) {
    requestAnimationFrame(frame); const dt = Math.min(0.1, (now - last) / 1000 || 0.016); last = now;
    try {
      if (M.state === 'race' && race) { race.update(dt); renderer.render(raceScene, raceCam); }
      else if (M.state === 'lobby' || M.state === 'loading') { M.showroom.update(dt); M.showroom.render(); }
    } catch (e) { if (!M.errShown) { M.errShown = true; M.fatal(e); } }
  }
  M.init = async function () {
    loadingEl = $('#loading'); loading('Memulai…', 0.02);
    try {
      const prof = CR.Storage.load(); CR.Assets.init && CR.Assets.init();
      renderer = new THREE.WebGLRenderer({ antialias: true, powerPreference: 'high-performance' });
      renderer.outputEncoding = THREE.sRGBEncoding; renderer.toneMapping = THREE.ACESFilmicToneMapping; renderer.toneMappingExposure = 1.0;
      $('#stage').appendChild(renderer.domElement);
      raceScene = new THREE.Scene(); raceCam = new THREE.PerspectiveCamera(62, 1, 0.3, 1500);
      weather = new CR.Weather(renderer, raceScene, raceCam); M.weather = weather;
      M.showroom = new CR.Showroom(renderer); hud = new CR.HUD($('#hud')); M.hud = hud;
      CR.Input.init(prof.settings); CR.UI.init(M); M.applyQuality();
      window.addEventListener('resize', M.resize); window.addEventListener('orientationchange', () => setTimeout(M.resize, 200));
      document.addEventListener('visibilitychange', () => { if (document.hidden && M.state === 'race') M.pause(); });
      CR.Audio.setVolumes(prof.settings);
      const unlock = () => { if (CR.Audio.init() && !CR.Audio.musicMode && M.state === 'lobby') CR.Audio.startMusic('menu'); };
      window.addEventListener('pointerdown', unlock, { once: true }); window.addEventListener('keydown', unlock, { once: true });
      M.state = 'lobby'; M.showroom.active = true; CR.UI.go('home'); loading('Memuat showroom…', 0.6);
      await M.showroom.show(prof.selected, prof.cars[prof.selected].look); loaded();
      requestAnimationFrame(t => { last = t; frame(t); });
    } catch (e) { M.fatal(e); }
  };
  return M;
})();
window.addEventListener('DOMContentLoaded', () => CR.Main.init());
