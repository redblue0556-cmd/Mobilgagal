/* Audio prosedural (WebAudio): mesin per RPM/gigi, ban berdecit, angin, nitro, tabrakan, hujan, musik */
CR.Audio = (function () {
  let ac = null, master, gEngine, gSfx, gMusic, noiseBuf, vol = { master: 0.8, engine: 0.7, sfx: 0.8, music: 0.4 };
  let eng = null, skid = null, wind = null, rainN = null, nitroN = null, musicOn = null, musicTimer = null;
  const TYPES = {
    v8:     { f0: [26, 118], lp: [380, 2600], saw: 0.55, sub: 0.7, harm: 0.25, am: 0.35, whine: 0, noise: 0.05 },
    hyper:  { f0: [46, 255], lp: [700, 5200], saw: 0.6, sub: 0.25, harm: 0.5, am: 0.08, whine: 0.18, noise: 0.05 },
    flat:   { f0: [38, 200], lp: [600, 4200], saw: 0.65, sub: 0.35, harm: 0.4, am: 0.18, whine: 0.06, noise: 0.07 },
    diesel: { f0: [18, 72],  lp: [260, 1500], saw: 0.5,  sub: 0.9, harm: 0.15, am: 0.6, whine: 0.03, noise: 0.1 },
    turbine:{ f0: [70, 380], lp: [900, 6500], saw: 0.1, sub: 0.0, harm: 0.0, am: 0.0, whine: 0.8, noise: 0.3 }
  };
  function init() {
    if (ac) { if (ac.state === 'suspended') ac.resume(); return true; }
    const A = window.AudioContext || window.webkitAudioContext; if (!A) return false;
    ac = new A(); master = ac.createGain(); master.connect(ac.destination);
    gEngine = ac.createGain(); gSfx = ac.createGain(); gMusic = ac.createGain();
    [gEngine, gSfx, gMusic].forEach(g => g.connect(master));
    const comp = ac.createDynamicsCompressor(); master.disconnect(); master.connect(comp); comp.connect(ac.destination);
    noiseBuf = ac.createBuffer(1, ac.sampleRate * 2, ac.sampleRate); const d = noiseBuf.getChannelData(0); for (let i = 0; i < d.length; i++) d[i] = Math.random() * 2 - 1;
    setVolumes(vol); return true;
  }
  function setVolumes(v) { Object.assign(vol, v); if (!ac) return; const t = ac.currentTime; master.gain.setTargetAtTime(vol.master, t, 0.05); gEngine.gain.setTargetAtTime(vol.engine * 0.5, t, 0.05); gSfx.gain.setTargetAtTime(vol.sfx, t, 0.05); gMusic.gain.setTargetAtTime(vol.music * 0.5, t, 0.05); }
  function noise(loop) { const s = ac.createBufferSource(); s.buffer = noiseBuf; s.loop = !!loop; return s; }
  function curve(k) { const n = 256, c = new Float32Array(n); for (let i = 0; i < n; i++) { const x = i * 2 / n - 1; c[i] = (1 + k) * x / (1 + k * Math.abs(x)); } return c; }

  /* ---- mesin ---- */
  function startEngine(type) {
    if (!ac) return; stopEngine(); const T = TYPES[type] || TYPES.v8; const o = { T };
    o.out = ac.createGain(); o.out.gain.value = 0; o.lp = ac.createBiquadFilter(); o.lp.type = 'lowpass'; o.lp.Q.value = 1.2;
    o.sh = ac.createWaveShaper(); o.sh.curve = curve(3); o.lp.connect(o.sh); o.sh.connect(o.out); o.out.connect(gEngine);
    const mkO = (t, mix) => { const x = ac.createOscillator(), g = ac.createGain(); x.type = t; g.gain.value = mix; x.connect(g); g.connect(o.lp); x.start(); return { x, g }; };
    o.saw = mkO('sawtooth', T.saw); o.sub = mkO('square', T.sub * 0.5); o.harm = mkO('sawtooth', T.harm * 0.5);
    o.am = ac.createGain(); o.am.gain.value = 1; o.out.disconnect(); o.out.connect(o.am); o.am.connect(gEngine);
    o.lfo = ac.createOscillator(); o.lfoG = ac.createGain(); o.lfoG.gain.value = T.am * 0.5; o.lfo.frequency.value = 20; o.lfo.connect(o.lfoG); o.lfoG.connect(o.am.gain); o.lfo.start();
    o.whine = ac.createOscillator(); o.whine.type = 'sine'; o.whineG = ac.createGain(); o.whineG.gain.value = 0; o.whine.connect(o.whineG); o.whineG.connect(gEngine); o.whine.start();
    o.nz = noise(true); o.nzF = ac.createBiquadFilter(); o.nzF.type = 'bandpass'; o.nzF.frequency.value = 800; o.nzG = ac.createGain(); o.nzG.gain.value = 0; o.nz.connect(o.nzF); o.nzF.connect(o.nzG); o.nzG.connect(gEngine); o.nz.start();
    eng = o;
  }
  function stopEngine() { if (!eng) return; const o = eng; eng = null; try { o.out.gain.setTargetAtTime(0, ac.currentTime, 0.05); setTimeout(() => { [o.saw.x, o.sub.x, o.harm.x, o.lfo, o.whine, o.nz].forEach(n => { try { n.stop(); } catch (e) { } }); }, 300); } catch (e) { } }
  /* rpm 0..1, throttle 0..1, speed m/s */
  function updateEngine(rpm, throttle, speed, boost) {
    if (!ac || !eng) return; const o = eng, T = o.T, t = ac.currentTime, f0 = T.f0[0] + (T.f0[1] - T.f0[0]) * rpm;
    o.saw.x.frequency.setTargetAtTime(f0, t, 0.03); o.sub.x.frequency.setTargetAtTime(f0 * 0.5, t, 0.03); o.harm.x.frequency.setTargetAtTime(f0 * 2.01, t, 0.03);
    o.lp.frequency.setTargetAtTime(T.lp[0] + (T.lp[1] - T.lp[0]) * (0.25 + 0.75 * throttle) * (0.4 + 0.6 * rpm), t, 0.04);
    o.out.gain.setTargetAtTime(0.28 + 0.5 * throttle + 0.2 * rpm + (boost ? 0.15 : 0), t, 0.05);
    o.lfo.frequency.setTargetAtTime(Math.max(6, f0 * 0.5), t, 0.05);
    o.whine.frequency.setTargetAtTime(f0 * (T.whine > 0.5 ? 6 : 14) + (boost ? 300 : 0), t, 0.05); o.whineG.gain.setTargetAtTime(T.whine * (0.03 + 0.1 * throttle * rpm) + (boost ? 0.04 : 0), t, 0.08);
    o.nzF.frequency.setTargetAtTime(500 + rpm * 2500, t, 0.05); o.nzG.gain.setTargetAtTime(T.noise * (0.2 + 0.8 * rpm * throttle), t, 0.05);
  }
  /* ---- ban / angin / hujan ---- */
  function startLoops() {
    if (!ac) return; stopLoops();
    const mk = (type, f, q) => { const n = noise(true), b = ac.createBiquadFilter(), g = ac.createGain(); b.type = type; b.frequency.value = f; b.Q.value = q || 1; g.gain.value = 0; n.connect(b); b.connect(g); g.connect(gSfx); n.start(); return { n, b, g }; };
    skid = mk('bandpass', 1900, 3); wind = mk('highpass', 500, 0.5); rainN = mk('highpass', 2600, 0.4); nitroN = mk('bandpass', 1200, 0.8);
    skid.osc = ac.createOscillator(); skid.osc.type = 'triangle'; skid.og = ac.createGain(); skid.og.gain.value = 0; skid.osc.connect(skid.og); skid.og.connect(gSfx); skid.osc.start();
  }
  function stopLoops() { [skid, wind, rainN, nitroN].forEach(l => { if (l) { try { l.n.stop(); } catch (e) { } if (l.osc) try { l.osc.stop(); } catch (e) { } } }); skid = wind = rainN = nitroN = null; }
  function updateLoops(o) {
    if (!ac || !skid) return; const t = ac.currentTime;
    skid.g.gain.setTargetAtTime(Math.min(0.55, o.slip) * (o.speed > 6 ? 1 : 0) * (o.surf === 1 ? 1 : 0.3), t, 0.04); skid.b.frequency.setTargetAtTime(1400 + o.speed * 12, t, 0.1);
    skid.og.gain.setTargetAtTime(o.braking && o.speed > 18 ? 0.035 * Math.min(1, o.speed / 50) : 0, t, 0.05); skid.osc.frequency.setTargetAtTime(900 + o.speed * 6, t, 0.1);
    wind.g.gain.setTargetAtTime(Math.min(0.45, (o.speed / 90) * (o.speed / 90) * 0.6), t, 0.1); wind.b.frequency.setTargetAtTime(300 + o.speed * 8, t, 0.1);
    rainN.g.gain.setTargetAtTime(o.rain * 0.12, t, 0.5);
    nitroN.g.gain.setTargetAtTime(o.nitro ? 0.5 : 0, t, o.nitro ? 0.03 : 0.2); nitroN.b.frequency.setTargetAtTime(o.nitro ? 1800 : 600, t, 0.2);
  }
  /* ---- efek sesaat ---- */
  function burst(freq, q, dur, gain, type, sweepTo) {
    if (!ac) return; const t = ac.currentTime, n = noise(false), b = ac.createBiquadFilter(), g = ac.createGain();
    b.type = type || 'bandpass'; b.frequency.setValueAtTime(freq, t); if (sweepTo) b.frequency.exponentialRampToValueAtTime(sweepTo, t + dur); b.Q.value = q;
    g.gain.setValueAtTime(gain, t); g.gain.exponentialRampToValueAtTime(0.001, t + dur); n.connect(b); b.connect(g); g.connect(gSfx); n.start(t); n.stop(t + dur + 0.05);
  }
  function tone(f, dur, gain, type, f2) {
    if (!ac) return; const t = ac.currentTime, o = ac.createOscillator(), g = ac.createGain(); o.type = type || 'sine'; o.frequency.setValueAtTime(f, t); if (f2) o.frequency.exponentialRampToValueAtTime(f2, t + dur);
    g.gain.setValueAtTime(gain, t); g.gain.exponentialRampToValueAtTime(0.001, t + dur); o.connect(g); g.connect(gSfx); o.start(t); o.stop(t + dur + 0.02);
  }
  const sfx = {
    shift: (turbo) => { burst(2600, 1, 0.14, turbo ? 0.25 : 0.08, 'highpass'); },
    nitroStart: () => { burst(700, 0.7, 0.55, 0.5, 'bandpass', 3500); tone(120, 0.4, 0.15, 'sawtooth', 380); },
    hit: (v) => { const k = Math.min(1, v / 14); burst(260, 0.6, 0.25, 0.3 + 0.6 * k, 'lowpass'); burst(1800, 2, 0.12, 0.15 * k, 'bandpass'); tone(90, 0.2, 0.3 * k, 'square', 40); },
    land: (v) => { burst(180, 0.7, 0.3, Math.min(0.8, v / 14), 'lowpass'); tone(70, 0.25, 0.3, 'sine', 35); },
    beep: (hi) => tone(hi ? 1320 : 660, hi ? 0.45 : 0.18, 0.25, 'square'),
    click: () => tone(880, 0.05, 0.08, 'square'), ok: () => { tone(660, 0.08, 0.1, 'triangle'); setTimeout(() => tone(990, 0.12, 0.1, 'triangle'), 70); },
    buy: () => { tone(880, 0.07, 0.12, 'triangle'); setTimeout(() => tone(1320, 0.07, 0.12, 'triangle'), 60); setTimeout(() => tone(1760, 0.18, 0.12, 'triangle'), 120); },
    err: () => tone(160, 0.2, 0.15, 'sawtooth'), lap: () => { tone(990, 0.1, 0.12, 'triangle'); setTimeout(() => tone(1480, 0.2, 0.12, 'triangle'), 100); },
    wrong: () => { tone(300, 0.15, 0.1, 'square'); setTimeout(() => tone(300, 0.15, 0.1, 'square'), 220); }
  };
  /* ---- musik: sekuensor sederhana (bass + arp + kick + hat) ---- */
  const SCALE = [0, 3, 5, 7, 10, 12, 15, 17], PROG = [0, 0, 5, 3, 0, 0, 7, 5];
  function startMusic(mode) {
    if (!ac) return; stopMusic(); const fast = mode === 'race', bpm = fast ? 132 : 96, step = 60 / bpm / 4; let i = 0, next = ac.currentTime + 0.1; musicOn = mode;
    const note = (f, t, d, type, g, lp) => { const o = ac.createOscillator(), gg = ac.createGain(), fl = ac.createBiquadFilter(); o.type = type; o.frequency.value = f; fl.type = 'lowpass'; fl.frequency.value = lp; gg.gain.setValueAtTime(g, t); gg.gain.exponentialRampToValueAtTime(0.001, t + d); o.connect(fl); fl.connect(gg); gg.connect(gMusic); o.start(t); o.stop(t + d + 0.02); };
    const kick = t => { const o = ac.createOscillator(), g = ac.createGain(); o.frequency.setValueAtTime(150, t); o.frequency.exponentialRampToValueAtTime(40, t + 0.12); g.gain.setValueAtTime(0.9, t); g.gain.exponentialRampToValueAtTime(0.001, t + 0.18); o.connect(g); g.connect(gMusic); o.start(t); o.stop(t + 0.2); };
    const hat = (t, v) => { const n = noise(false), b = ac.createBiquadFilter(), g = ac.createGain(); b.type = 'highpass'; b.frequency.value = 7000; g.gain.setValueAtTime(v, t); g.gain.exponentialRampToValueAtTime(0.001, t + 0.05); n.connect(b); b.connect(g); g.connect(gMusic); n.start(t); n.stop(t + 0.06); };
    const hz = s => 55 * Math.pow(2, s / 12);
    function sched() {
      while (next < ac.currentTime + 0.25) {
        const bar = Math.floor(i / 16) % PROG.length, s = i % 16, root = PROG[bar];
        if (fast) { if (s % 4 === 0) kick(next); if (s % 2 === 1) hat(next, 0.25); if (s % 4 === 2) hat(next, 0.12); }
        else if (s % 8 === 0) kick(next);
        if (s % 2 === 0 || fast) note(hz(root), next, step * 1.8, 'sawtooth', fast ? 0.32 : 0.22, fast ? 500 : 300);
        const ar = SCALE[(s * 3 + bar) % SCALE.length]; if (s % (fast ? 1 : 2) === 0) note(hz(root + ar + 24), next, step * 1.5, 'square', fast ? 0.07 : 0.05, 2200);
        if (s === 0) note(hz(root + 12), next, step * 14, 'triangle', 0.12, 900);
        next += step; i++;
      }
    }
    musicTimer = setInterval(sched, 60); sched();
  }
  function stopMusic() { if (musicTimer) clearInterval(musicTimer); musicTimer = null; musicOn = null; }
  function suspend() { if (ac && ac.state === 'running') ac.suspend(); } function resume() { if (ac && ac.state === 'suspended') ac.resume(); }
  return { init, setVolumes, startEngine, stopEngine, updateEngine, startLoops, stopLoops, updateLoops, sfx, startMusic, stopMusic, suspend, resume, get ready() { return !!ac; }, get musicMode() { return musicOn; } };
})();
