/* Cuaca dinamis: langit (shader), kabut, cahaya matahari + bayangan, env-map PMREM, hujan, jalan basah */
CR.Weather = (function () {
  const P = {
    clear:  { top: '#2f7de0', hor: '#bfe0ff', sun: '#fff1d6', sunI: 3.0, sunDir: [0.5, 0.78, 0.35], hemiS: '#cfe6ff', hemiG: '#7a766c', hemiI: 0.55, fog: '#bcd9f2', fogD: 0.0016, wet: 0, rain: 0, glow: 0, exp: 1.0, night: 0 },
    sunset: { top: '#3a2b6b', hor: '#ff8a4a', sun: '#ffb070', sunI: 2.6, sunDir: [-0.8, 0.2, 0.55], hemiS: '#9c8fd0', hemiG: '#5a4038', hemiI: 0.5, fog: '#e69a78', fogD: 0.0022, wet: 0.15, rain: 0, glow: 0.9, exp: 0.95, night: 0.35 },
    rain:   { top: '#3d4654', hor: '#7d8a99', sun: '#c8d4e4', sunI: 0.7, sunDir: [0.3, 0.8, 0.2], hemiS: '#8ea0b4', hemiG: '#4a4f55', hemiI: 0.7, fog: '#808c98', fogD: 0.0042, wet: 1, rain: 1, glow: 0.45, exp: 0.9, night: 0.55 },
    fog:    { top: '#8d99a6', hor: '#cfd6dc', sun: '#f0f2f4', sunI: 0.9, sunDir: [0.2, 0.7, 0.4], hemiS: '#c0c8d0', hemiG: '#7b7e80', hemiI: 0.75, fog: '#c7ced4', fogD: 0.0105, wet: 0.35, rain: 0, glow: 0.25, exp: 0.95, night: 0.3 }
  };
  const col = h => new THREE.Color(h);
  const SKY_VS = 'varying vec3 vD; void main(){ vD = normalize(position); gl_Position = projectionMatrix * modelViewMatrix * vec4(position,1.0); }';
  const SKY_FS = 'uniform vec3 uTop; uniform vec3 uHor; uniform vec3 uSun; uniform vec3 uSunDir; uniform float uSunK; varying vec3 vD;' +
    'void main(){ float h = clamp(vD.y,-0.2,1.0); vec3 c = mix(uHor, uTop, pow(max(h,0.0),0.55)); c = mix(c, uHor*0.55, smoothstep(0.0,-0.2,vD.y));' +
    'float s = max(dot(normalize(vD), uSunDir),0.0); c += uSun * (pow(s,900.0)*3.0 + pow(s,12.0)*0.35*uSunK + pow(s,3.0)*0.12*uSunK); gl_FragColor = vec4(c,1.0); }';
  const RAIN_VS = 'uniform float uT; uniform vec3 uCam; uniform vec3 uBox; attribute float aEnd; attribute vec3 aSeed; varying float vA;' +
    'void main(){ vec3 p = aSeed * uBox; p.y -= uT * 28.0; p.x += uT * 2.0; vec3 q = mod(p - uCam + uBox*0.5, uBox) - uBox*0.5; vec3 w = q + uCam; w.y += aEnd * 0.9; w.x += aEnd * 0.07;' +
    'vA = 1.0 - clamp(length(q)/(uBox.x*0.5),0.0,1.0); gl_Position = projectionMatrix * viewMatrix * vec4(w,1.0); }';
  const RAIN_FS = 'uniform float uI; varying float vA; void main(){ gl_FragColor = vec4(0.82,0.88,0.96, 0.42 * vA * uI); }';

  class Weather {
    constructor(renderer, scene, camera) {
      this.r = renderer; this.scene = scene; this.cam = camera;
      this.cur = null; this.target = null; this.kind = 'clear'; this.t = 0; this.auto = false; this.autoT = 0; this.autoSeq = ['clear', 'sunset', 'rain', 'fog']; this.autoI = 0;
      this.hemi = new THREE.HemisphereLight(0xffffff, 0x888888, 0.6); scene.add(this.hemi);
      this.sun = new THREE.DirectionalLight(0xffffff, 2); scene.add(this.sun); scene.add(this.sun.target);
      this.shadowsOn = false; this.shadowR = 70; this.sunDir = new THREE.Vector3(0.5, 0.8, 0.3).normalize();
      scene.fog = new THREE.FogExp2(0xbcd9f2, 0.002);
      this.skyMat = new THREE.ShaderMaterial({ side: THREE.BackSide, depthWrite: false, fog: false,
        uniforms: { uTop: { value: col('#3377dd') }, uHor: { value: col('#bbddff') }, uSun: { value: col('#fff') }, uSunDir: { value: new THREE.Vector3(0, 1, 0) }, uSunK: { value: 1 } },
        vertexShader: SKY_VS, fragmentShader: SKY_FS });
      this.sky = new THREE.Mesh(new THREE.SphereGeometry(1, 32, 16), this.skyMat); this.sky.scale.setScalar(900); this.sky.frustumCulled = false; this.sky.renderOrder = -10; scene.add(this.sky);
      this.pmrem = new THREE.PMREMGenerator(renderer);
      this.rainMat = new THREE.ShaderMaterial({ transparent: true, depthWrite: false, uniforms: { uT: { value: 0 }, uCam: { value: new THREE.Vector3() }, uBox: { value: new THREE.Vector3(60, 36, 60) }, uI: { value: 0 } }, vertexShader: RAIN_VS, fragmentShader: RAIN_FS });
      this.rain = null; this.env = null; this.world = null; this.state = { wet: 0, rain: 0, glow: 0, night: 0, fogD: 0.002 };
      this.setQuality('medium');
    }
    setQuality(q) {
      this.quality = q; this.shadowsOn = q !== 'low';
      this.r.shadowMap.enabled = this.shadowsOn; this.r.shadowMap.type = THREE.PCFSoftShadowMap;
      this.sun.castShadow = this.shadowsOn;
      const size = q === 'high' ? 2048 : 1024; this.sun.shadow.mapSize.set(size, size);
      const c = this.sun.shadow.camera; c.left = -this.shadowR; c.right = this.shadowR; c.top = this.shadowR; c.bottom = -this.shadowR; c.near = 1; c.far = 260; c.updateProjectionMatrix();
      this.sun.shadow.bias = -0.0004; this.sun.shadow.normalBias = 0.05;
      if (this.sun.shadow.map) { this.sun.shadow.map.dispose(); this.sun.shadow.map = null; }
      this.buildRain(q === 'low' ? 1200 : q === 'high' ? 5000 : 3000);
    }
    buildRain(n) {
      if (this.rain) { this.scene.remove(this.rain); this.rain.geometry.dispose(); }
      const pos = new Float32Array(n * 6), end = new Float32Array(n * 2), seed = new Float32Array(n * 6);
      for (let i = 0; i < n; i++) { const x = Math.random(), y = Math.random(), z = Math.random();
        for (let k = 0; k < 2; k++) { seed.set([x, y, z], (i * 2 + k) * 3); end[i * 2 + k] = k; } }
      const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.BufferAttribute(pos, 3)); g.setAttribute('aEnd', new THREE.BufferAttribute(end, 1)); g.setAttribute('aSeed', new THREE.BufferAttribute(seed, 3));
      this.rain = new THREE.LineSegments(g, this.rainMat); this.rain.frustumCulled = false; this.rain.visible = false; this.rain.renderOrder = 20; this.scene.add(this.rain);
    }
    attachWorld(w) { this.world = w; if (w) w.applyWeather(this.state); }
    /* 'auto' berputar antar cuaca selama balapan */
    set(kind, instant) {
      if (kind === 'auto') { this.auto = true; this.autoI = Math.floor(Math.random() * 4); kind = this.autoSeq[this.autoI]; this.autoT = 0; }
      else this.auto = false;
      const d = P[kind] || P.clear; this.kind = kind;
      this.target = { top: col(d.top), hor: col(d.hor), sun: col(d.sun), sunI: d.sunI, sunDir: new THREE.Vector3().fromArray(d.sunDir).normalize(), hemiS: col(d.hemiS), hemiG: col(d.hemiG), hemiI: d.hemiI, fog: col(d.fog), fogD: d.fogD * (this.fogMul || 1), wet: d.wet, rain: d.rain, glow: d.glow, exp: d.exp, night: d.night };
      if (!this.cur || instant) { this.cur = { top: this.target.top.clone(), hor: this.target.hor.clone(), sun: this.target.sun.clone(), sunI: this.target.sunI, sunDir: this.target.sunDir.clone(), hemiS: this.target.hemiS.clone(), hemiG: this.target.hemiG.clone(), hemiI: this.target.hemiI, fog: this.target.fog.clone(), fogD: this.target.fogD, wet: this.target.wet, rain: this.target.rain, glow: this.target.glow, exp: this.target.exp, night: this.target.night }; this.apply(); this.rebuildEnv(); }
      else this.envPending = true;
    }
    rebuildEnv() {
      const c = this.cur, s = new THREE.Scene();
      const m = this.skyMat.clone(); m.uniforms = THREE.UniformsUtils.clone(this.skyMat.uniforms);
      m.uniforms.uTop.value.copy(c.top); m.uniforms.uHor.value.copy(c.hor); m.uniforms.uSun.value.copy(c.sun); m.uniforms.uSunDir.value.copy(c.sunDir);
      const ms = new THREE.Mesh(new THREE.SphereGeometry(1, 32, 16), m); ms.scale.setScalar(50); s.add(ms);
      const rt = this.pmrem.fromScene(s, 0.02); if (this.env) this.env.dispose(); this.env = rt;
      this.scene.environment = rt.texture;
      m.dispose(); ms.geometry.dispose();
    }
    apply() {
      const c = this.cur, u = this.skyMat.uniforms;
      u.uTop.value.copy(c.top); u.uHor.value.copy(c.hor); u.uSun.value.copy(c.sun); u.uSunDir.value.copy(c.sunDir); u.uSunK.value = 1 - c.rain * 0.8;
      this.hemi.color.copy(c.hemiS); this.hemi.groundColor.copy(c.hemiG); this.hemi.intensity = c.hemiI;
      this.sun.color.copy(c.sun); this.sun.intensity = c.sunI; this.sunDir.copy(c.sunDir);
      this.scene.fog.color.copy(c.fog); this.scene.fog.density = c.fogD;
      this.r.toneMappingExposure = c.exp; this.rainMat.uniforms.uI.value = c.rain; this.rain.visible = c.rain > 0.02;
      const s = this.state; s.wet = c.wet; s.rain = c.rain; s.glow = c.glow; s.night = c.night; s.fogD = c.fogD; s.windowGlow = c.glow * 0.9;
      if (this.world) this.world.applyWeather(s);
    }
    update(dt, focus) {
      const c = this.cur, t = this.target; if (!c) return;
      const k = Math.min(1, dt * 0.7);
      c.top.lerp(t.top, k); c.hor.lerp(t.hor, k); c.sun.lerp(t.sun, k); c.sunDir.lerp(t.sunDir, k).normalize(); c.hemiS.lerp(t.hemiS, k); c.hemiG.lerp(t.hemiG, k); c.fog.lerp(t.fog, k);
      for (const key of ['sunI', 'hemiI', 'fogD', 'wet', 'rain', 'glow', 'exp', 'night']) c[key] += (t[key] - c[key]) * k;
      const settled = Math.abs(c.wet - t.wet) + Math.abs(c.rain - t.rain) + Math.abs(c.fogD - t.fogD) * 100 < 0.01;
      this.apply();
      if (this.envPending && settled) { this.envPending = false; this.rebuildEnv(); }
      if (this.auto) { this.autoT += dt; if (this.autoT > 70) { this.autoT = 0; this.autoI = (this.autoI + 1) % this.autoSeq.length; const keep = true; this.set(this.autoSeq[this.autoI]); this.auto = true; } }
      // posisi langit/cahaya mengikuti kamera/fokus
      const cp = this.cam.position; this.sky.position.copy(cp);
      this.rainMat.uniforms.uCam.value.copy(cp); this.rainMat.uniforms.uT.value += dt;
      if (focus) {
        const f = this.sunDir; this.sun.target.position.set(focus.x, focus.y, focus.z);
        this.sun.position.set(focus.x + f.x * 120, focus.y + f.y * 120, focus.z + f.z * 120);
        this.sun.target.updateMatrixWorld();
      }
    }
    get isNight() { return this.state.night; }
    dispose() { if (this.env) this.env.dispose(); }
  }
  Weather.PRESETS = P;
  return Weather;
})();
