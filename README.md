# City Rush Arcade (Android)

Native Android Kotlin + Jetpack Compose + OpenGL ES 3.0 arcade racing game, rewritten from the original web/Three.js project while preserving all core mechanics, 3D assets, and visual identity.

## Key Features
- **Native OpenGL ES 3.0 3D Engine**: Binary `.glb` parser & renderer for vehicles and city meshes, studio showroom turntable with touch orbit & pinch-zoom, and procedural 3D city builder fallback from raster height/collision grids when a track lacks a pre-baked `city.glb`.
- **5 Playable Vehicles**: `hammerhead`, `franknstein`, `corvette`, `monstertruck`, and hover-capable `spaceship` with independent wheel spin, steering, lean/dive suspension, and exhaust flames.
- **2 Circuits**: *San Francisco Downtown* (3.4 km, procedural 3D geometry from `grid.png` + `route.json`) and *Modern City Ring* (1.25 km, `city.glb`).
- **Arcade Physics & AI**: 6-speed auto/manual transmission, RPM limiter, nitro boost, drift scoring & nitro refill, 4-wheel suspension & jumps, 8-point boundary and car-to-car elliptical collisions, damage/condition, and 0–5 AI rivals with lookahead and rubber-banding.
- **Dynamic Weather & FX**: Sky dome shader, exponential fog, `Cerah`, `Senja`, `Hujan`, `Kabut`, and `Dinamis` cycling, 3D rain streaks, tire skid marks, drift smoke, collision sparks, and underglow/headlights.
- **Procedural PCM Audio**: `AudioTrack` synthesis for 5 engine profiles, tire skid, wind, rain, nitro, race SFX, and menu/race synth music.
- **Jetpack Compose Lobby & Race HUD**: 7 tabs (`Balap`, `Garasi`, `Shop`, `Bengkel`, `Perbaiki`, `Profil`, `Setelan`), speedometer/RPM/nitro Canvas gauge, rotating circular minimap, Arrows / Virtual Wheel / Tilt (`SensorManager`) / Keyboard controls, Pause & Results overlays, and persistent `SharedPreferences` JSON profile storage.

## Tech Stack
- Kotlin 2.2, Jetpack Compose (Material 3), OpenGL ES 3.0 (`GLSurfaceView`), `SensorManager`, `AudioTrack`, `kotlinx.serialization`, Gradle Kotlin DSL (SDK 36, minSdk 26).
