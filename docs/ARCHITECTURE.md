# City Rush Arcade — Arsitektur Proyek

Game balap arcade 3D bergaya Asphalt, berjalan di browser (Three.js r128, tanpa build step).
Semua aset (mobil + kota) berasal dari file GLB milik Anda yang sudah di-*bake* menjadi aset siap-game.

## 1. Cara menjalankan
GLB dimuat lewat `fetch`, jadi **harus lewat server HTTP** (bukan klik dua kali `index.html`):

    cd city-rush
    python3 -m http.server 8000        # lalu buka http://localhost:8000

Untuk dibagikan: push folder ini ke GitHub dan aktifkan **GitHub Pages** (aset ±45 MB, masih di bawah batas repo).
Three.js dimuat dari CDN cdnjs (perlu internet saat pertama kali).

## 2. Struktur folder
    index.html            kerangka UI (lobi, HUD, jeda, hasil, loading)
    css/style.css         seluruh gaya (responsif landscape / portrait, kontrol sentuh)
    js/
      config.js           data game: mobil, upgrade, cat, peta, cuaca, setelan bawaan
      storage.js          profil pemain (localStorage), statistik efektif mobil
      assets.js           pemuat GLB mini (tanpa GLTFLoader), pembuat material (cat clearcoat, kaca, jalan, dll.)
      audio.js            WebAudio prosedural: mesin per RPM/gigi, ban, angin, hujan, nitro, tabrakan, musik
      input.js            keyboard, tombol sentuh, setir virtual, tilt/gyro, gamepad
      physics.js          model mobil arcade (gigi, RPM, nitro, drift, suspensi, tabrakan raster)
      world.js            Grid (raster permukaan+tinggi), Route (garis balap), World (adegan kota)
      weather.js          langit shader, kabut, matahari+bayangan, PMREM, hujan, jalan basah, siklus cuaca
      carview.js          model 3D mobil: cat/velg/kaliper, roda berputar/belok, lampu, api nitro, neon
      fx.js               bekas ban, asap drift, percikan
      camera.js           kamera kejar 4 mode, FOV dinamis, getar
      race.js             grid start, hitung mundur, AI lawan, lap/posisi, tabrakan antar mobil, hadiah
      hud.js              speedometer/RPM/nitro, posisi, lap, waktu, minimap, notifikasi
      garage.js           showroom 3D (meja putar, orbit, zoom, pencahayaan studio)
      ui.js               lobi: Balap, Garasi, Shop, Bengkel, Perbaiki/Upgrade, Profil, Setelan, Jeda, Hasil
      main.js             renderer, loop utama, alur lobi <-> balapan
    assets/
      cars/<id>.glb|json  mobil hasil bake (menghadap +Z, satuan meter, roda terpisah) + metadata
      maps/<id>/          city.glb, grid.png (+grid.json), route.json, minimap.png (+json)
    tools/bake/           pipeline Python untuk membuat aset di atas dari GLB mentah (numpy, PIL, scipy, skimage, networkx)
    docs/ARCHITECTURE.md  dokumen ini

Modul memakai namespace global `CR` (script klasik, urutan di `index.html` = urutan dependensi).

## 3. Pipeline aset (offline, Python)
| Skrip | Fungsi |
|---|---|
| `bake_cars.py` | menggabungkan mesh per material, memisah 4 roda (`wheel_FL/FR/RL/RR`), menormalkan skala/arah, menandai material (`paint/glass/light/tire/rim/caliper`), mengompres tekstur |
| `bake_extra.py` | monster truck & pesawat (kendaraan rigid) |
| `bake_district.py` | mengklasifikasi mesh kota (jalan/trotoar/bangunan/air/solid), membuat `city.glb` per tile 160 m, dan raster `grid.png` (R=kelas permukaan, G/B=tinggi 16-bit) |
| `bake_routes.py` | skeleton jaringan jalan → sirkuit tertutup, `route.json` (titik tiap 5 m + lebar jalan), `minimap.png` |

Peta: **San Francisco Downtown** (±700×1070 m, jalan lebar 25 m, bukit, ramp, sirkuit 3,4 km) dan **Modern City Ring** (sirkuit 1,25 km, jalan lingkar + jembatan).

## 4. Fisika mobil (physics.js)
- Kerangka lokal: kecepatan maju `vf` dan lateral `vl`. Yaw dari model sepeda (bicycle model) dengan batas steer menyempit pada kecepatan tinggi.
- 6 gigi: tiap gigi punya batas kecepatan & pengali torsi; **otomatis** (naik 94 % batas, turun di 62 %) atau **manual** (E/Q atau tombol layar). RPM = fungsi kecepatan/gigi dengan limiter dan jeda perpindahan gigi.
- Nitro: tangki (`nosCap`), dorongan ×1,9 daya + batas kecepatan +28 %, terisi dari drift.
- Drift: cengkeraman lateral turun saat rem tangan; drift lama = poin + isi nitro.
- Permukaan dari raster: aspal / off-road (lebih licin & lambat) / dinding. Hujan menurunkan grip.
- Tinggi tanah di 4 titik roda → pitch/roll, lompat di ramp, kerusakan saat mendarat keras.
- Tabrakan: 8 titik badan terhadap sel solid/void; dorongan sepanjang gradien, pantulan + gesekan, kerusakan ke kondisi mobil.

## 5. Visual, cahaya & cuaca
- Cat: `MeshPhysicalMaterial` + clearcoat; 5 finish (glossy, metalik, doff, pearl, chrome). Refleksi dari env-map PMREM yang dibangun dari langit prosedural, dibangun ulang saat cuaca berubah.
- ACES tone mapping, sRGB output, bayangan matahari mengikuti mobil (PCF soft), kabut eksponensial.
- Cuaca: **Cerah, Senja, Hujan, Kabut, Dinamis** (berputar otomatis tiap ±70 dtk, transisi halus). Hujan = garis shader di sekitar kamera; jalan basah = roughness turun + env reflection naik; senja/hujan menyalakan lampu mobil dan jendela bangunan.

## 6. Audio (audio.js)
Mesin = osilator (saw/sub/harmonik) → lowpass → waveshaper, frekuensi dari RPM, bukaan gas mengubah cutoff; 5 karakter (V8, hypercar, flat-six, diesel, turbin). Lapisan lain: derit ban (noise band-pass dari slip), rem, angin, hujan, nitro (sapuan filter), blow-off saat ganti gigi, tabrakan, musik sekuensial (lobi pelan, balapan cepat).

## 7. Lobi
Profil · Garasi (pilih mobil aktif, inspeksi 3D) · Shop (mobil, cat, velg/kaliper, neon, suku cadang) · Bengkel (cat, finish, velg, kaliper, neon, performa) · Perbaiki/Upgrade (kondisi + 4 upgrade × 5 tingkat) · Setelan (audio 4 slider, gaya kemudi: panah / setir virtual / tilt, transmisi, kualitas, satuan).

## 8. Implementasi bertahap (yang dikerjakan)
1. **Aset**: bake mobil & kota, raster, rute, minimap. ✔
2. **Inti**: pemuat GLB, dunia, fisika, kamera, input. ✔
3. **Balapan**: grid, countdown, AI, lap, tabrakan, hadiah. ✔
4. **Lobi**: showroom 3D + semua layar, ekonomi & penyimpanan. ✔
5. **Atmosfer**: cuaca, shader langit, hujan, audio prosedural, FX. ✔
6. **Berikutnya (belum)**: kota gabungan "Metro Expressway" (SF + Modern City disambung jalan tol), LOD mobil lawan, mode online, lebih banyak mobil.

## 9. Kontrol
Keyboard: ←→/A D belok · ↑/W gas · ↓/S rem & mundur · Shift nitro · Spasi drift · E/Q gigi (manual) · C kamera · R pulihkan posisi · Esc jeda.
Layar sentuh: tombol panah, setir virtual, atau tilt (tombol 📱 mengkalibrasi posisi netral).
