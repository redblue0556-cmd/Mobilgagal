/* Input: keyboard, tombol layar sentuh (panah / setir virtual / tilt), gamepad dasar */
CR.Input = (function () {
  const st = { steer: 0, throttle: 0, brake: 0, nitro: false, handbrake: false, shiftUp: false, shiftDown: false, camera: false, reset: false, pause: false };
  const keys = {}, touch = { left: 0, right: 0, gas: 0, brake: 0, nitro: 0, hand: 0, wheel: 0 };
  let tiltV = 0, tiltZero = null, tiltOn = false, root = null, settings = null, wheelEl = null, wheelAng = 0;
  const pend = { up: false, down: false, cam: false, reset: false, pause: false };
  const MAP = { ArrowLeft: 'L', KeyA: 'L', ArrowRight: 'R', KeyD: 'R', ArrowUp: 'U', KeyW: 'U', ArrowDown: 'D', KeyS: 'D', Space: 'H', ShiftLeft: 'N', ShiftRight: 'N', KeyN: 'N' };
  function kd(e) {
    if (MAP[e.code]) { keys[MAP[e.code]] = true; e.preventDefault(); }
    if (e.repeat) return;
    if (e.code === 'KeyE') pend.up = true; if (e.code === 'KeyQ') pend.down = true; if (e.code === 'KeyC') pend.cam = true; if (e.code === 'KeyR') pend.reset = true;
    if (e.code === 'Escape' || e.code === 'KeyP') pend.pause = true;
  }
  function ku(e) { if (MAP[e.code]) keys[MAP[e.code]] = false; }
  function init(s) { settings = s; window.addEventListener('keydown', kd); window.addEventListener('keyup', ku); window.addEventListener('blur', () => { for (const k in keys) keys[k] = false; }); }
  function onTilt(e) {
    const ang = (screen.orientation && screen.orientation.angle) || window.orientation || 0; let t;
    if (ang === 90) t = e.beta; else if (ang === 270 || ang === -90) t = -e.beta; else t = e.gamma;
    if (t == null) return; if (tiltZero == null) tiltZero = t;
    const sens = (settings && settings.tiltSens) || 1; tiltV = Math.max(-1, Math.min(1, (t - tiltZero) / (28 / sens)));
  }
  async function enableTilt() {
    try {
      if (typeof DeviceOrientationEvent !== 'undefined' && typeof DeviceOrientationEvent.requestPermission === 'function') { const r = await DeviceOrientationEvent.requestPermission(); if (r !== 'granted') return false; }
      if (!tiltOn) { window.addEventListener('deviceorientation', onTilt); tiltOn = true; } tiltZero = null; return true;
    } catch (e) { return false; }
  }
  function calibrate() { tiltZero = null; }
  /* tombol layar sentuh */
  function btn(el, key) {
    const on = e => { touch[key] = 1; el.classList.add('on'); e.preventDefault(); if (el.setPointerCapture) try { el.setPointerCapture(e.pointerId); } catch (x) { } };
    const off = e => { touch[key] = 0; el.classList.remove('on'); e.preventDefault(); };
    el.addEventListener('pointerdown', on); el.addEventListener('pointerup', off); el.addEventListener('pointercancel', off); el.addEventListener('lostpointercapture', off);
  }
  function tap(el, fn) { el.addEventListener('pointerdown', e => { fn(); el.classList.add('on'); e.preventDefault(); }); el.addEventListener('pointerup', () => el.classList.remove('on')); el.addEventListener('pointercancel', () => el.classList.remove('on')); }
  function buildTouch(container, s) {
    settings = s; destroyTouch(); root = document.createElement('div'); root.className = 'touch'; root.style.opacity = s.controlsOpacity;
    const mk = (cls, txt) => { const d = document.createElement('div'); d.className = 'tb ' + cls; d.innerHTML = txt; root.appendChild(d); return d; };
    if (s.steering === 'arrows') { btn(mk('t-left', '◀'), 'left'); btn(mk('t-right', '▶'), 'right'); }
    else if (s.steering === 'wheel') {
      wheelEl = document.createElement('div'); wheelEl.className = 'tb t-wheel'; wheelEl.innerHTML = '<svg viewBox="0 0 100 100"><circle cx="50" cy="50" r="44" fill="none" stroke="currentColor" stroke-width="8"/><circle cx="50" cy="50" r="10" fill="currentColor"/><path d="M50 50 L10 50 M50 50 L90 50 M50 50 L50 92" stroke="currentColor" stroke-width="7" stroke-linecap="round"/><rect x="46" y="4" width="8" height="14" fill="#e01b24"/></svg>';
      root.appendChild(wheelEl); let act = null;
      const ang = e => { const r = wheelEl.getBoundingClientRect(); return Math.atan2(e.clientY - (r.top + r.height / 2), e.clientX - (r.left + r.width / 2)); };
      wheelEl.addEventListener('pointerdown', e => { act = { id: e.pointerId, a0: ang(e), w0: wheelAng }; wheelEl.setPointerCapture(e.pointerId); e.preventDefault(); });
      wheelEl.addEventListener('pointermove', e => { if (!act || e.pointerId !== act.id) return; let d = ang(e) - act.a0; while (d > Math.PI) d -= 2 * Math.PI; while (d < -Math.PI) d += 2 * Math.PI; wheelAng = Math.max(-1.6, Math.min(1.6, act.w0 + d)); touch.wheel = wheelAng / 1.2; wheelEl.style.transform = 'rotate(' + wheelAng + 'rad)'; });
      const rel = () => { act = null; };
      wheelEl.addEventListener('pointerup', rel); wheelEl.addEventListener('pointercancel', rel);
    } else { const t = mk('t-tilt', '📱 TILT'); tap(t, calibrate); enableTilt(); }
    btn(mk('t-gas', 'GAS'), 'gas'); btn(mk('t-brake', 'REM'), 'brake'); btn(mk('t-nitro', 'NOS'), 'nitro'); btn(mk('t-hand', 'DRIFT'), 'hand');
    if (s.transmission === 'manual') { tap(mk('t-up', '▲ GIGI'), () => pend.up = true); tap(mk('t-dn', '▼ GIGI'), () => pend.down = true); }
    tap(mk('t-cam', '🎥'), () => pend.cam = true); tap(mk('t-pause', '⏸'), () => pend.pause = true);
    container.appendChild(root);
  }
  function destroyTouch() { if (root && root.parentNode) root.parentNode.removeChild(root); root = null; wheelEl = null; wheelAng = 0; touch.left = touch.right = touch.wheel = 0; }
  function gamepad() {
    const gp = (navigator.getGamepads && navigator.getGamepads()[0]); if (!gp) return null;
    return { steer: Math.abs(gp.axes[0]) > 0.08 ? gp.axes[0] : 0, gas: gp.buttons[7] ? gp.buttons[7].value : 0, brake: gp.buttons[6] ? gp.buttons[6].value : 0, nitro: gp.buttons[0] && gp.buttons[0].pressed, hand: gp.buttons[2] && gp.buttons[2].pressed };
  }
  function poll() {
    const s = settings || CR.Storage.p.settings; const gp = gamepad();
    let steer = (keys.R ? 1 : 0) - (keys.L ? 1 : 0);
    steer += touch.right - touch.left + touch.wheel; if (s.steering === 'tilt') steer += tiltV; if (gp) steer += gp.steer;
    st.steer = Math.max(-1, Math.min(1, steer));
    st.throttle = Math.max(keys.U ? 1 : 0, touch.gas, gp ? gp.gas : 0);
    st.brake = Math.max(keys.D ? 1 : 0, touch.brake, gp ? gp.brake : 0);
    st.nitro = !!(keys.N || touch.nitro || (gp && gp.nitro)); st.handbrake = !!(keys.H || touch.hand || (gp && gp.hand));
    st.shiftUp = pend.up; st.shiftDown = pend.down; st.camera = pend.cam; st.reset = pend.reset; st.pause = pend.pause;
    pend.up = pend.down = pend.cam = pend.reset = pend.pause = false;
    return st;
  }
  function setWheelNeutral() { wheelAng = 0; touch.wheel = 0; if (wheelEl) wheelEl.style.transform = ''; }
  return { init, poll, buildTouch, destroyTouch, enableTilt, calibrate, setWheelNeutral, state: st, press: k => { pend[k] = true; } };
})();
