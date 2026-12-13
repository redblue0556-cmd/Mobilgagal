/* Efek: bekas ban (skid), asap drift, percikan tabrakan */
CR.Skids = class {
  constructor(scene, max) {
    this.max = max || 600; this.i = 0; this.n = 0;
    const g = new THREE.BufferGeometry(); this.pos = new Float32Array(this.max * 12); this.alp = new Float32Array(this.max * 4);
    const idx = []; for (let k = 0; k < this.max; k++) { const b = k * 4; idx.push(b, b + 1, b + 2, b + 2, b + 1, b + 3); }
    g.setAttribute('position', new THREE.BufferAttribute(this.pos, 3)); g.setAttribute('a', new THREE.BufferAttribute(this.alp, 1)); g.setIndex(idx);
    this.mat = new THREE.ShaderMaterial({ transparent: true, depthWrite: false, polygonOffset: true, polygonOffsetFactor: -4, polygonOffsetUnits: -4,
      uniforms: { uWet: { value: 0 } }, vertexShader: 'attribute float a; varying float vA; void main(){ vA=a; gl_Position=projectionMatrix*modelViewMatrix*vec4(position,1.0);}',
      fragmentShader: 'varying float vA; void main(){ gl_FragColor=vec4(0.02,0.02,0.02,vA*0.62); }' });
    this.mesh = new THREE.Mesh(g, this.mat); this.mesh.frustumCulled = false; this.mesh.renderOrder = 2; scene.add(this.mesh);
    this.last = {};
  }
  /* tambah segmen untuk satu roda: key unik, titik dunia, lebar */
  add(key, x, y, z, dirx, dirz, w, a) {
    const l = this.last[key]; const px = -dirz * w, pz = dirx * w, y2 = y + 0.04;
    if (!l) { this.last[key] = { x, y: y2, z, px, pz }; return; }
    if ((x - l.x) ** 2 + (z - l.z) ** 2 < 0.25) return;
    const b = this.i * 12, p = this.pos; p[b] = l.x - l.px; p[b + 1] = l.y; p[b + 2] = l.z - l.pz; p[b + 3] = l.x + l.px; p[b + 4] = l.y; p[b + 5] = l.z + l.pz;
    p[b + 6] = x - px; p[b + 7] = y2; p[b + 8] = z - pz; p[b + 9] = x + px; p[b + 10] = y2; p[b + 11] = z + pz;
    const q = this.i * 4; this.alp[q] = this.alp[q + 1] = this.alp[q + 2] = this.alp[q + 3] = a;
    this.i = (this.i + 1) % this.max; this.n = Math.min(this.max, this.n + 1); this.last[key] = { x, y: y2, z, px, pz };
    const g = this.mesh.geometry; g.attributes.position.needsUpdate = true; g.attributes.a.needsUpdate = true;
  }
  stop(key) { delete this.last[key]; }
  clear() { this.pos.fill(0); this.alp.fill(0); this.last = {}; this.i = 0; this.n = 0; this.mesh.geometry.attributes.position.needsUpdate = true; this.mesh.geometry.attributes.a.needsUpdate = true; }
};

CR.Particles = class {
  constructor(scene, max, color, size) {
    this.max = max; this.i = 0; this.p = new Float32Array(max * 3); this.v = new Float32Array(max * 3); this.life = new Float32Array(max); this.age = new Float32Array(max);
    const g = new THREE.BufferGeometry(); g.setAttribute('position', new THREE.BufferAttribute(this.p, 3)); this.alp = new Float32Array(max); g.setAttribute('a', new THREE.BufferAttribute(this.alp, 1));
    this.mat = new THREE.ShaderMaterial({ transparent: true, depthWrite: false, blending: THREE.NormalBlending, uniforms: { uC: { value: new THREE.Color(color) }, uS: { value: size } },
      vertexShader: 'attribute float a; uniform float uS; varying float vA; void main(){ vA=a; vec4 mv=modelViewMatrix*vec4(position,1.0); gl_PointSize = uS*(1.0+(1.0-a)*1.5)*300.0/-mv.z; gl_Position=projectionMatrix*mv; }',
      fragmentShader: 'uniform vec3 uC; varying float vA; void main(){ vec2 c=gl_PointCoord-0.5; float d=length(c); if(d>0.5) discard; gl_FragColor=vec4(uC, vA*0.5*(1.0-d*2.0)); }' });
    this.pts = new THREE.Points(g, this.mat); this.pts.frustumCulled = false; scene.add(this.pts);
  }
  emit(x, y, z, vx, vy, vz, life) {
    const k = this.i; this.i = (this.i + 1) % this.max; this.p[k * 3] = x; this.p[k * 3 + 1] = y; this.p[k * 3 + 2] = z; this.v[k * 3] = vx; this.v[k * 3 + 1] = vy; this.v[k * 3 + 2] = vz; this.life[k] = life; this.age[k] = 0;
  }
  update(dt, grav) {
    for (let k = 0; k < this.max; k++) {
      if (this.life[k] <= 0) { this.alp[k] = 0; continue; }
      this.age[k] += dt; if (this.age[k] >= this.life[k]) { this.life[k] = 0; this.alp[k] = 0; continue; }
      this.v[k * 3 + 1] += (grav || 0) * dt; this.p[k * 3] += this.v[k * 3] * dt; this.p[k * 3 + 1] += this.v[k * 3 + 1] * dt; this.p[k * 3 + 2] += this.v[k * 3 + 2] * dt;
      this.alp[k] = 1 - this.age[k] / this.life[k];
    }
    const g = this.pts.geometry; g.attributes.position.needsUpdate = true; g.attributes.a.needsUpdate = true;
  }
};
