/* City Rush Arcade — konfigurasi data game (mobil, upgrade, peta, cuaca, harga) */
window.CR = window.CR || {};
CR.VERSION = '1.0.0';

/* top = kecepatan maks (m/s), acc = akselerasi dasar (m/s2), hnd = handling (1 = normal), grip, nos = daya nitro.
   Tampilan statistik di UI dihitung dari angka ini. */
CR.CARS = {
  hammerhead:  { name: 'Hammerhead Trans-Am', cls: 'A', price: 0,      top: 68, acc: 15.5, hnd: 0.92, grip: 1.00, nos: 1.00, sound: 'v8',    rim: false, desc: 'Muscle car 1973 versi balap. Kuat di lintasan lurus.' },
  franknstein: { name: 'Franknstein 2027',    cls: 'S', price: 60000,  top: 78, acc: 19.0, hnd: 1.00, grip: 1.08, nos: 1.10, sound: 'hyper', rim: false, desc: 'Hypercar rancangan Frank Stephenson. Seimbang dan lincah.' },
  corvette:    { name: 'Stingray TNR',        cls: 'S', price: 120000, top: 74, acc: 17.5, hnd: 1.08, grip: 1.12, nos: 1.00, sound: 'flat',  rim: true,  desc: 'Mesin tengah bergaya stiker-bomb. Handling terbaik.' },
  monstertruck:{ name: 'Titan Monster Truck', cls: 'B', price: 80000,  top: 56, acc: 12.5, hnd: 0.72, grip: 0.82, nos: 1.25, sound: 'diesel',rim: false, rigid: true, offroad: 0.9, desc: 'Berat dan kebal trotoar. Suka melompat.' },
  spaceship:   { name: 'Nova Hover Craft',    cls: 'S+',price: 250000, top: 88, acc: 22.0, hnd: 0.95, grip: 0.95, nos: 1.30, sound: 'turbine',rim: false, rigid: true, hover: true, desc: 'Kendaraan melayang eksperimental. Tercepat.' }
};
CR.CAR_ORDER = ['hammerhead', 'franknstein', 'corvette', 'monstertruck', 'spaceship'];

/* upgrade: 5 tingkat, efek per tingkat (kali lipat) dan harga dasar */
CR.UPGRADES = {
  engine:   { name: 'Mesin (Kecepatan)', icon: '🏁', per: 0.04, base: 6000,  key: 'top' },
  accel:    { name: 'Akselerasi',        icon: '⚡', per: 0.06, base: 5000,  key: 'acc' },
  handling: { name: 'Handling',          icon: '🎯', per: 0.05, base: 4500,  key: 'hnd' },
  nitro:    { name: 'Nitro',             icon: '🔥', per: 0.12, base: 5500,  key: 'nos' }
};
CR.MAX_UP = 5;
CR.upgradeCost = (id, lvl) => Math.round(CR.UPGRADES[id].base * Math.pow(lvl + 1, 1.55) / 100) * 100;
CR.repairCost = (carId, cond) => Math.round((100 - cond) * (40 + CR.CARS[carId].price / 4000) / 10) * 10;

CR.PAINTS = [
  ['Putih Mutiara', '#f1f4f8', 0], ['Hitam Obsidian', '#0c0d11', 0], ['Merah Racing', '#d3121c', 0], ['Biru Elektrik', '#1456ff', 0],
  ['Kuning Neon', '#ffd400', 1500], ['Oranye Api', '#ff6a00', 1500], ['Hijau Toxic', '#37e04f', 2000], ['Ungu Galaxy', '#7b2dff', 2500],
  ['Pink Sakura', '#ff5fa8', 2500], ['Cyan Laut', '#10d6e8', 2500], ['Abu Gunmetal', '#4b5360', 1000], ['Emas', '#d8a82a', 6000]
];
CR.FINISHES = [
  { id: 'gloss',    name: 'Glossy',    metal: 0.25, rough: 0.28, clear: 1.0, price: 0 },
  { id: 'metallic', name: 'Metalik',   metal: 0.85, rough: 0.30, clear: 1.0, price: 2500 },
  { id: 'matte',    name: 'Doff',      metal: 0.10, rough: 0.85, clear: 0.0, price: 3000 },
  { id: 'pearl',    name: 'Pearl',     metal: 0.55, rough: 0.18, clear: 1.0, price: 4000 },
  { id: 'chrome',   name: 'Chrome',    metal: 1.00, rough: 0.06, clear: 0.0, price: 9000 }
];
CR.RIM_COLORS = [['Hitam', '#101114', 0], ['Perak', '#c9ced6', 0], ['Emas', '#d8a82a', 1500], ['Merah', '#e01b24', 1500], ['Biru', '#1f6bff', 1500]];
CR.CALIPERS   = [['Merah', '#e01b24', 0], ['Kuning', '#ffd400', 500], ['Biru', '#1f6bff', 500], ['Hijau', '#2fe05a', 500], ['Putih', '#f2f2f2', 500]];
CR.NEON       = [['Mati', null, 0], ['Cyan', '#16e8ff', 2000], ['Pink', '#ff2fb0', 2000], ['Hijau', '#3dff6a', 2000], ['Ungu', '#9a4dff', 2000], ['Merah', '#ff2030', 2000]];

/* peta: file di assets/maps/<id>/ */
CR.MAPS = {
  sf: { name: 'San Francisco Downtown', desc: 'Avenue lebar, bukit, ramp dan tikungan cepat. Sirkuit 3,4 km.', laps: 2, fogMul: 1.0, reward: 1.0 },
  mc: { name: 'Modern City Ring',       desc: 'Distrik modern dengan jalan lingkar dan jembatan. Sirkuit 1,25 km.', laps: 3, fogMul: 0.85, reward: 0.8 }
};
CR.MAP_ORDER = ['sf', 'mc'];

CR.WEATHERS = {
  clear:  { name: 'Cerah',  icon: '☀️' }, sunset: { name: 'Senja', icon: '🌇' },
  rain:   { name: 'Hujan',  icon: '🌧️' }, fog:    { name: 'Kabut', icon: '🌫️' }, auto: { name: 'Dinamis', icon: '🔄' }
};

CR.DEFAULT_SETTINGS = {
  master: 0.8, engine: 0.7, sfx: 0.8, music: 0.4,
  steering: 'arrows',          // arrows | wheel | tilt
  transmission: 'auto',        // auto | manual
  quality: 'medium',           // low | medium | high
  weather: 'auto', laps: 0, rivals: 3, units: 'kmh', tiltSens: 1.0, controlsOpacity: 0.85
};

CR.RIVAL_NAMES = ['Kenji', 'Rafa', 'Mira', 'Dante', 'Sora', 'Bima', 'Luna', 'Vega'];
