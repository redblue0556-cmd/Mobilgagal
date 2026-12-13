package com.example.game

import android.graphics.Bitmap
import com.example.data.CarLook
import com.example.data.CarMeta
import com.example.data.GameConfig
import com.example.data.GameSettings
import com.example.data.MapSpec
import com.example.data.MinimapMeta
import com.example.data.OwnedCar
import com.example.data.PlayerProfile
import com.example.data.ProfileRepository
import com.example.data.RaceResult
import com.example.data.RacerStanding
import com.example.engine3d.CarView3D
import com.example.engine3d.ChaseCam
import com.example.engine3d.FxRenderer
import com.example.engine3d.GlbAsset
import com.example.engine3d.GpuGlbInstance
import com.example.engine3d.WeatherController
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class HudToast(
    val id: Long,
    val text: String,
    val kind: String // "" | "lap" | "drift" | "warn" | "big"
)

data class MinimapRacerDot(
    val x: Float,
    val z: Float,
    val colorHex: String,
    val isPlayer: Boolean
)

data class HudBoardEntry(
    val rank: Int,
    val name: String,
    val isPlayer: Boolean
)

data class HudSnapshot(
    val speedMps: Float = 0f,
    val rpm: Float = 0f,
    val nitroFrac: Float = 0.5f,
    val nitroOn: Boolean = false,
    val gearLabel: String = "N",
    val rank: Int = 1,
    val totalRacers: Int = 1,
    val currentLap: Int = 1,
    val totalLaps: Int = 2,
    val raceTime: Double = 0.0,
    val bestLap: Double? = null,
    val condition: Int = 100,
    val isManual: Boolean = false,
    val turnHint: String = "",
    val board: List<HudBoardEntry> = emptyList(),
    val bigMsg: String = "",
    val bigMsgSeq: Long = 0L,
    val playerX: Float = 0f,
    val playerZ: Float = 0f,
    val playerYaw: Float = 0f,
    val dots: List<MinimapRacerDot> = emptyList(),
    val isCountdown: Boolean = true
)

class RacerEntity(
    val id: String,
    val name: String,
    val isPlayer: Boolean,
    val view: CarView3D,
    val phys: CarPhysics,
    val meta: CarMeta,
    val colorHex: String
) {
    var gridSlot = 0
    var idx = 0
    var last = 0
    var total = 0
    var frac = 0f
    var prog = 0f
    var lapsDone = 0
    var lapStart = 0.0
    val lapTimes = mutableListOf<Double>()
    var best: Double? = null
    var newBest = false
    var finish: Double? = null
    var skill = 1f
    var lane = 0f
    var wob = 0f
    var stuckT = 0f
    var nitroHold = 0f
    var rank = 1
    var wrong = false
    var lastHitTime = -9.0
    var crashes = 0
    val aiOut = CarInput()
}

class RaceEngine(
    val mapSpec: MapSpec,
    val mapMeta: MapMetadataBundle,
    val cityGpu: GpuGlbInstance,
    val laps: Int,
    val playerCarId: String,
    val settings: GameSettings,
    val audio: AudioEngine,
    val input: InputController,
    val weather: WeatherController,
    val fx: FxRenderer
) {
    val grid: SurfaceGrid = mapMeta.grid
    val route: RaceRoute = mapMeta.route
    val minimapMeta: MinimapMeta = mapMeta.minimapMeta
    val minimapBitmap: Bitmap = mapMeta.minimapBitmap

    val racers = mutableListOf<RacerEntity>()
    lateinit var player: RacerEntity
    val cam = ChaseCam()

    val roadMats = mutableSetOf<Int>()
    val buildingMats = mutableSetOf<Int>()

    var state: String = "countdown" // countdown | racing | finished | idle
    var paused: Boolean = false
    var time: Double = 0.0
    private var cd: Float = 3.99f
    private var lastCdN: Int = 4
    private var nitroPrev: Boolean = false
    private var autopilot: Boolean = false
    private var finishAt: Double = 0.0
    private var resultsShown: Boolean = false
    private var committed: Boolean = false

    private var topSpeedMps: Float = 0f
    private var driftTotal: Float = 0f
    private var driftRun: Float = 0f
    private var driftDist: Double = 0.0
    private var nitroUsed: Double = 0.0
    private var wrongShown: Boolean = false
    private var nitroWas: Boolean = false

    private var bigMsgText: String = ""
    private var bigMsgSeq: Long = 0L
    private var toastSeq: Long = 0L
    val pendingToasts = mutableListOf<HudToast>()

    var onPauseRequested: (() -> Unit)? = null
    var onFinished: ((RaceResult) -> Unit)? = null

    init {
        cityGpu.asset.materials.forEachIndexed { i, m ->
            when (m.kind) {
                "road" -> roadMats.add(i)
                "building" -> buildingMats.add(i)
            }
        }
        weather.fogMul = mapSpec.fogMul
        weather.set(settings.weather, instant = true)
    }

    fun setupRacers(
        playerProfile: PlayerProfile,
        rivalsCount: Int,
        usePack: Boolean,
        carAssets: Map<String, Pair<GpuGlbInstance, CarMeta>>
    ) {
        val owned = playerProfile.cars[playerCarId] ?: OwnedCar()
        val pStats = ProfileRepository.effectiveStats(playerCarId, owned)
        val (pGpu, pMeta) = carAssets.getValue(playerCarId)
        val pView = CarView3D(playerCarId, pGpu, pMeta, owned.look)
        val pCfg = GameConfig.CARS.getValue(playerCarId)
        val pPhys = CarPhysics(
            pStats, pMeta,
            autoTransmission = settings.transmission != "manual",
            offroadMulCfg = if (pCfg.offroad > 0.7f) 0.85f else 0.62f
        )
        player = RacerEntity(playerCarId, playerProfile.name.ifBlank { "Kamu" }, true, pView, pPhys, pMeta, owned.look.paint)
        racers.add(player)

        val nR = rivalsCount.coerceIn(0, 5)
        val names = GameConfig.RIVAL_NAMES.shuffled()
        for (i in 0 until nR) {
            val id = GameConfig.CAR_ORDER[(i * 2 + Random.nextInt(3)) % GameConfig.CAR_ORDER.size]
            val (rGpu, rMeta) = carAssets.getValue(id)
            val fakeUp = com.example.data.CarUpgrades(
                engine = 1 + (i % 3),
                accel = 1 + ((i + 1) % 3),
                handling = 1 + (i % 2),
                nitro = 1
            )
            val fakeOwned = OwnedCar(cond = 100, up = fakeUp)
            val pal = GameConfig.PAINTS[Random.nextInt(GameConfig.PAINTS.size)]
            val rLook = CarLook(
                paint = pal.hex,
                finish = "gloss",
                rim = "#c9ced6",
                caliper = "#e01b24",
                neon = if (Random.nextFloat() < 0.25f) "#16e8ff" else null
            )
            val rView = CarView3D(id, rGpu, rMeta, rLook)
            val rCfg = GameConfig.CARS.getValue(id)
            val rPhys = CarPhysics(
                ProfileRepository.effectiveStats(id, fakeOwned), rMeta,
                autoTransmission = true,
                offroadMulCfg = if (rCfg.offroad > 0.7f) 0.85f else 0.62f
            )
            val r = RacerEntity(id, names[i % names.size], false, rView, rPhys, rMeta, pal.hex)
            r.skill = 0.90f + Random.nextFloat() * 0.08f + 0.3f * 0.04f
            r.lane = (Random.nextFloat() * 2f - 1f) * 0.8f
            r.wob = Random.nextFloat() * 6f
            racers.add(r)
        }

        placeGrid()
        if (usePack) {
            player.phys.s.nitro = player.phys.stats.nosCap
        }
        fx.clearRaceFx()
        audio.startEngine(GameConfig.CARS.getValue(playerCarId).sound)
        audio.startLoops()
        cam.mode = 0
        cam.reset(player.phys.s)
        cam.update(0.016f, player.phys.s, grid, player.meta)
    }

    private fun routePoint(fi: Float): FloatArray {
        val i0 = floor(fi).toInt()
        val f = fi - i0
        val a = route.at(i0)
        val b = route.at(i0 + 1)
        return floatArrayOf(
            a[0] + (b[0] - a[0]) * f,
            a[1] + (b[1] - a[1]) * f,
            a[2] + (b[2] - a[2]) * f,
            a[3] + (b[3] - a[3]) * f
        )
    }

    private fun placeGrid() {
        val order = racers.filter { !it.isPlayer }.shuffled().toMutableList()
        val slot = (2 + Random.nextInt(2)).coerceIn(0, order.size)
        order.add(slot, player)
        order.forEachIndexed { k, r ->
            val row = k shr 1
            val col = k and 1
            val back = (6f + row * 7.5f + col * 2.5f) / route.step
            val p = routePoint(-back)
            val nx = p[3]
            val nz = -p[2]
            val off = (if (col != 0) 1f else -1f) * min(2.4f, route.halfWidthAt(0) * 0.4f)
            val x = p[0] + nx * off
            val z = p[1] + nz * off
            val yaw = atan2(p[2], p[3])
            r.phys.place(x, z, yaw, grid)
            r.gridSlot = k
            r.last = route.nearest(x, z, -1)
            r.idx = r.last
            r.total = if (r.last > route.n / 2) r.last - route.n else r.last
            r.prog = r.total.toFloat()
        }
    }

    private fun toast(text: String, kind: String = "") {
        pendingToasts.add(HudToast(++toastSeq, text, kind))
    }

    private fun big(text: String) {
        bigMsgText = text
        bigMsgSeq++
    }

    fun step(rawDt: Float) {
        if (state == "idle" || paused) return
        val dt = min(rawDt, 0.05f)

        val poll = input.poll(settings.steering)
        if (poll.pausePressed) {
            onPauseRequested?.invoke()
            return
        }
        if (poll.cameraSwitch) {
            val camName = cam.next()
            toast("Kamera: $camName")
        }

        val racing = state == "racing" || state == "finished"

        if (state == "countdown") {
            cd -= dt
            val n = ceil(cd).toInt()
            if (n != lastCdN && n >= 0) {
                lastCdN = n
                if (n > 0) {
                    big(n.toString())
                    audio.sfxBeep(false)
                } else {
                    big("GO!")
                    audio.sfxBeep(true)
                }
            }
            if (cd <= 0f) {
                state = "racing"
                time = 0.0
                racers.forEach { it.lapStart = 0.0 }
            }
        }

        val aiCountdownHold = CarInput(launchHold = true)
        val wet = weather.state.wet

        if (racing || state == "countdown") {
            if (racing) time += dt
            val sub = if (dt > 1f / 45f) 2 else 1
            val h = dt / sub

            for (r in racers) {
                val rInput = when {
                    state == "countdown" -> {
                        if (r.isPlayer && !autopilot) {
                            poll.carInput.copy(brake = 0f, nitro = false, handbrake = true, launchHold = true)
                        } else {
                            aiCountdownHold
                        }
                    }
                    r.isPlayer && !autopilot -> poll.carInput
                    else -> {
                        val bf = if (r.isPlayer) 1f else rubber(r)
                        aiInput(r, dt, bf).also { if (r.isPlayer) it.nitro = false }
                    }
                }
                if (r.isPlayer && racing && poll.resetCar && !autopilot) {
                    resetPlayer()
                }
                for (k in 0 until sub) {
                    r.phys.step(h, rInput, grid, wet)
                }
                val s = r.phys.s
                if (r.isPlayer) {
                    if (rInput.nitro && s.nitroOn && !nitroPrev) audio.sfxNitroStart()
                    nitroPrev = s.nitroOn
                    if (s.shifted != 0) {
                        val snd = GameConfig.CARS[r.id]?.sound
                        audio.sfxShift(snd == "hyper" || snd == "flat", upshift = s.shifted > 0)
                    }
                    if (s.landed > 2f) audio.sfxLand(s.landed)
                }
                if (s.hit > 1.5f) hitFx(r, s.hit)
                trackProgress(r)

                // Stuck recovery
                val maybeStuck = racing && abs(s.vf) < 1.2f && (!r.isPlayer || (!rInput.brake.let { it > 0f } && rInput.throttle > 0f))
                if (maybeStuck) r.stuckT += dt else r.stuckT = 0f
                if (r.stuckT > (if (r.isPlayer) 5f else 3f)) {
                    r.stuckT = 0f
                    if (r.isPlayer) {
                        if (!autopilot) resetPlayer()
                    } else {
                        resetAI(r)
                    }
                }
            }

            if (racing) carCollisions()
            ranks()
            if (racing) {
                recordStats(dt)
                if (state == "finished" && time - finishAt > 3.2 && !resultsShown) {
                    resultsShown = true
                    onFinished?.invoke(buildResult())
                }
            }
        }

        emitFx(dt)
        for (r in racers) {
            r.view.updateAnimation(r.phys.s, dt)
        }
        cam.update(dt, player.phys.s, grid, player.meta)
        weather.update(dt)

        val ps = player.phys.s
        audio.updateEngine(ps.rpm, max(ps.throttle, 0.05f), ps.nitroOn)
        audio.updateLoops(
            slip = ps.slip * (if (ps.drifting || ps.braking) 1.4f else 0.9f),
            speed = abs(ps.vf),
            braking = ps.braking && ps.surf == 1,
            surf = ps.surf,
            rain = weather.state.rain,
            nitro = ps.nitroOn
        )
    }

    private fun aiInput(r: RacerEntity, dt: Float, boostFactor: Float): CarInput {
        val s = r.phys.s
        val v = abs(s.vf)
        val i = r.idx
        val inp = r.aiOut
        val ld = 6f + v * 0.34f
        val ti = i + (ld / route.step).roundToInt()
        val tp = route.at(ti)
        val hw = route.halfWidthAt(ti)
        val room = max(0.3f, hw - r.meta.width / 2f - 1.6f)
        val lane = (r.lane * room * 0.7f + sin(time.toFloat() * 0.4f + r.wob) * room * 0.25f).coerceIn(-room, room)
        val nx = tp[3]
        val nz = -tp[2]
        val gx = tp[0] + nx * lane
        val gz = tp[1] + nz * lane
        val err = wrapAngleRad(atan2(gx - s.x, gz - s.z) - s.yaw)
        inp.steer = (-err * 2.4f).coerceIn(-1f, 1f)

        var tv = 999f
        val look = min(40, 4 + ceil(v * 1.5f / route.step).toInt())
        for (k in 0..look) {
            tv = min(tv, route.vmax[(i + k) % route.n] + k * 0.4f)
        }
        tv *= r.skill * boostFactor
        tv = min(tv, r.phys.stats.top * 0.97f)

        val dx = s.x - route.px[i]
        val dz = s.z - route.pz[i]
        val off = hypot(dx, dz)
        if (off > max(1.5f, room * 1.3f)) tv = min(tv, 18f)

        inp.throttle = if (v < tv) 1f else 0f
        inp.brake = if (v > tv * 1.07f) min(1f, (v - tv * 1.07f) / 8f + 0.3f) else 0f
        if (v < 3f && tv > 8f) {
            inp.brake = 0f
            inp.throttle = 1f
        }
        inp.handbrake = false
        inp.shiftUp = false
        inp.shiftDown = false

        if (r.nitroHold > 0f) {
            r.nitroHold -= dt
            inp.nitro = s.nitro > 0.02f
        } else {
            inp.nitro = false
            if (abs(err) < 0.05f && tv > 50f && v > 25f && s.nitro > 0.45f * r.phys.stats.nosCap && Random.nextFloat() < dt * 0.35f) {
                r.nitroHold = 2f + Random.nextFloat() * 2f
            }
        }
        return inp
    }

    private fun trackProgress(r: RacerEntity) {
        val s = r.phys.s
        var idx = route.nearest(s.x, s.z, r.idx)
        val d2 = (route.px[idx] - s.x) * (route.px[idx] - s.x) + (route.pz[idx] - s.z) * (route.pz[idx] - s.z)
        if (d2 > 900f) {
            val g = route.nearest(s.x, s.z, -1)
            val gd2 = (route.px[g] - s.x) * (route.px[g] - s.x) + (route.pz[g] - s.z) * (route.pz[g] - s.z)
            if (gd2 < d2) idx = g
        }
        var d = idx - r.last
        if (d > route.n / 2) d -= route.n
        if (d < -route.n / 2) d += route.n
        if (abs(d) > 40) d = 0

        r.total += d
        r.last = idx
        r.idx = idx
        r.frac = (route.tx[idx] * (s.x - route.px[idx]) + route.tz[idx] * (s.z - route.pz[idx])) / route.step
        r.prog = r.total + r.frac

        val fwd = sin(s.yaw) * route.tx[idx] + cos(s.yaw) * route.tz[idx]
        r.wrong = fwd < -0.35f && abs(s.vf) > 6f

        val done = max(0, floor(r.prog / route.n).toInt())
        if (done > r.lapsDone && r.finish == null) {
            r.lapsDone = done
            val lt = time - r.lapStart
            r.lapStart = time
            r.lapTimes.add(lt)
            if (r.best == null || lt < r.best!!) {
                r.best = lt
                r.newBest = true
            }
            if (done >= laps) {
                r.finish = time
                if (r.isPlayer) {
                    autopilot = true
                    toast("FINISH!", "big")
                    audio.sfxBeep(true)
                    finishAt = time
                    state = "finished"
                }
            } else if (r.isPlayer) {
                val star = if (r.newBest && done > 0) "  ★" else ""
                toast("LAP ${done + 1} / $laps  ·  ${ProfileRepository.fmtTime(lt)}$star", "lap")
                audio.sfxLap()
            }
        } else if (done > r.lapsDone) {
            r.lapsDone = done
        }
    }

    private fun ranks(): List<RacerEntity> {
        val sorted = racers.sortedWith { a, b ->
            when {
                a.finish != null && b.finish != null -> a.finish!!.compareTo(b.finish!!)
                a.finish != null -> -1
                b.finish != null -> 1
                else -> b.prog.compareTo(a.prog)
            }
        }
        sorted.forEachIndexed { idx, r -> r.rank = idx + 1 }
        return sorted
    }

    private fun rubber(r: RacerEntity): Float {
        val d = player.prog - r.prog
        return when {
            d > 10f -> 1f + min(0.07f, (d - 10f) * 0.002f)
            d < -16f -> 1f - min(0.08f, (-d - 16f) * 0.002f)
            else -> 1f
        }
    }

    fun resetPlayer() {
        val s = player.phys.s
        val i = route.nearest(s.x, s.z, -1)
        val p = route.at(i)
        player.phys.place(p[0], p[1], atan2(p[2], p[3]), grid)
        player.idx = i
        player.last = i
        cam.reset(s)
        toast("Posisi dipulihkan")
        val base = floor(player.prog / route.n).toInt() * route.n
        player.total = base + i
        player.phys.s.nitro = max(0f, player.phys.s.nitro - 0.1f)
    }

    private fun resetAI(r: RacerEntity) {
        val s = r.phys.s
        val i = route.nearest(s.x, s.z, -1)
        val p = route.at(i)
        r.phys.place(p[0], p[1], atan2(p[2], p[3]), grid)
        val base = floor(r.prog / route.n).toInt() * route.n
        r.last = i; r.idx = i; r.total = base + i
        r.phys.s.vf = 8f
    }

    private fun carCollisions() {
        val n = racers.size
        for (i in 0 until n) {
            for (j in i + 1 until n) {
                val A = racers[i].phys.s
                val B = racers[j].phys.s
                val dx = B.x - A.x
                val dz = B.z - A.z
                val d2 = dx * dx + dz * dz
                if (d2 > 28f || abs(A.y - B.y) > 2.5f) continue
                val d = sqrt(d2).let { if (it > 0.01f) it else 0.01f }
                if (d < 2.9f) {
                    val nx = dx / d
                    val nz = dz / d
                    val af = sin(A.yaw) * nx + cos(A.yaw) * nz
                    val bf = sin(B.yaw) * nx + cos(B.yaw) * nz
                    val ra = hypot(racers[i].meta.length / 2f * af, racers[i].meta.width / 2f * sqrt(max(0f, 1f - af * af))) * 0.95f
                    val rb = hypot(racers[j].meta.length / 2f * bf, racers[j].meta.width / 2f * sqrt(max(0f, 1f - bf * bf))) * 0.95f
                    val pen = ra + rb - d
                    if (pen <= 0f) continue
                    val k = pen * 0.5f
                    A.x -= nx * k; A.z -= nz * k
                    B.x += nx * k; B.z += nz * k
                    val rel = (sin(B.yaw) * B.vf - sin(A.yaw) * A.vf) * nx + (cos(B.yaw) * B.vf - cos(A.yaw) * A.vf) * nz
                    if (rel < -1f) {
                        val imp = -rel
                        A.vf *= 0.95f
                        B.vf *= 0.95f
                        val hit = min(14f, imp)
                        listOf(racers[i], racers[j]).forEach { r ->
                            r.phys.s.hit = max(r.phys.s.hit, hit)
                            if (imp > 4f) r.phys.s.cond = max(0f, r.phys.s.cond - imp * 0.12f)
                        }
                        if (racers[i].isPlayer || racers[j].isPlayer) {
                            hitFx(if (racers[i].isPlayer) racers[i] else racers[j], hit)
                        }
                    }
                }
            }
        }
    }

    private fun hitFx(r: RacerEntity, v: Float) {
        val s = r.phys.s
        if (time - r.lastHitTime < 0.15) return
        r.lastHitTime = time
        if (r.isPlayer) {
            audio.sfxHit(v)
            cam.shake = min(1.2f, cam.shake + v * 0.06f)
            if (v > 6f) player.crashes++
        }
        val n = min(14, (v * 1.4f).toInt())
        for (i in 0 until n) {
            fx.emitSpark(
                s.x + (Random.nextFloat() - 0.5f),
                s.y + 0.5f,
                s.z + (Random.nextFloat() - 0.5f),
                (Random.nextFloat() - 0.5f) * 8f,
                2f + Random.nextFloat() * 4f,
                (Random.nextFloat() - 0.5f) * 8f,
                0.35f + Random.nextFloat() * 0.3f
            )
        }
    }

    private fun emitFx(dt: Float) {
        for (r in racers) {
            val s = r.phys.s
            val w = r.meta.wheels["RL"] ?: continue
            val fxDir = sin(s.yaw); val fzDir = cos(s.yaw)
            val lx = cos(s.yaw); val lz = -sin(s.yaw)
            val skidding = !s.air && ((s.slip > 0.22f && abs(s.vf) > 9f) || (s.braking && abs(s.vf) > 28f) || (s.nitroOn && s.slip > 0.1f)) && s.surf == 1
            val key = if (r.isPlayer) "p" else "r${r.gridSlot}"
            for (side in 0..1) {
                val sgn = if (side == 0) 1f else -1f
                val a = sgn * abs(w.pos[0])
                val b = w.pos[2]
                val x = s.x + lx * a + fxDir * b
                val z = s.z + lz * a + fzDir * b
                if (skidding) {
                    fx.addSkid("${key}_$side", x, s.y, z, fxDir, fzDir, 0.15f, min(1f, 0.5f + s.slip))
                    if (Random.nextFloat() < dt * 36f) {
                        fx.emitSmoke(
                            x, s.y + 0.2f, z,
                            (Random.nextFloat() - 0.5f) * 1.2f - fxDir * s.vf * 0.05f,
                            0.8f + Random.nextFloat() * 0.8f,
                            (Random.nextFloat() - 0.5f) * 1.2f - fzDir * s.vf * 0.05f,
                            0.9f + Random.nextFloat() * 0.6f
                        )
                    }
                } else {
                    fx.stopSkid("${key}_$side")
                }
            }

            // High-speed cinematic exhaust vapor / nitro mist trails behind tailpipes
            if (!s.air && (s.nitroOn || abs(s.vf) > 54f) && Random.nextFloat() < dt * (if (s.nitroOn) 38f else 18f)) {
                for (ex in r.meta.exhaust) {
                    val exX = s.x + lx * ex[0] + fxDir * (ex[2] - 0.35f)
                    val exZ = s.z + lz * ex[0] + fzDir * (ex[2] - 0.35f)
                    fx.emitSmoke(
                        exX, s.y + ex[1], exZ,
                        -fxDir * (4f + abs(s.vf) * 0.12f) + (Random.nextFloat() - 0.5f) * 1.1f,
                        0.35f + Random.nextFloat() * 0.45f,
                        -fzDir * (4f + abs(s.vf) * 0.12f) + (Random.nextFloat() - 0.5f) * 1.1f,
                        0.45f + Random.nextFloat() * 0.25f
                    )
                }
            }
        }
        fx.updateParticles(dt)
    }

    private fun recordStats(dt: Float) {
        val s = player.phys.s
        topSpeedMps = max(topSpeedMps, abs(s.vf))
        if (s.nitroOn) nitroUsed += dt

        if (s.drifting) {
            driftRun += dt * abs(s.vf) * 0.9f
            driftDist += abs(s.vf) * dt
        } else if (driftRun > 0f) {
            if (driftRun > 120f) {
                val pts = (driftRun / 10f).roundToInt() * 10
                driftTotal += pts
                toast("DRIFT +$pts", "drift")
            }
            driftRun = 0f
        }

        if (player.wrong && !autopilot) {
            if (!wrongShown) {
                toast("⚠ ARAH SALAH", "warn")
                audio.sfxWrong()
                wrongShown = true
            }
        } else {
            wrongShown = false
        }

        if (s.nitro < 0.02f && nitroWas) {
            toast("NITRO HABIS", "warn")
        }
        nitroWas = s.nitro > 0.2f
    }

    fun buildResult(): RaceResult {
        val sorted = ranks()
        val list = sorted.map { r ->
            RacerStanding(r.name, r.id, r.isPlayer, r.finish, r.best, r.lapsDone, r.colorHex)
        }
        val rank = player.rank
        val mult = listOf(1.0f, 0.7f, 0.5f, 0.35f, 0.25f, 0.2f).getOrElse(rank - 1) { 0.15f }
        val m = mapSpec.reward
        val coins = ((2400f * laps * 0.5f + 1200f) * m * mult / 10f).roundToInt() * 10 +
            min(4000, ((driftTotal * 0.4f) / 10f).roundToInt() * 10)
        val xp = ((120f + 260f * mult * m + driftTotal * 0.05f) / 5f).roundToInt() * 5
        return RaceResult(
            rank = rank,
            total = racers.size,
            time = player.finish,
            best = player.best,
            coins = coins,
            xp = xp,
            drift = driftTotal.roundToInt(),
            topSpeedMps = topSpeedMps,
            list = list,
            mapId = mapSpec.id,
            laps = laps
        )
    }

    fun buildCommitData(): Triple<Int, Double, Double> {
        // Returns (finalCondition, distanceKm, driftDistKm) and also nitroUsed & crashes via getters
        return Triple(player.phys.s.cond.roundToInt().coerceIn(0, 100), player.phys.s.dist / 1000.0, driftDist / 1000.0)
    }

    fun getExtraStats(): Triple<Double, Int, Double> = Triple(nitroUsed, player.crashes, time)

    fun markCommitted() { committed = true }
    fun isCommitted(): Boolean = committed

    fun buildHudSnapshot(): HudSnapshot {
        val s = player.phys.s
        val gearLabel = when {
            s.reverse && s.vf < -0.5f -> "R"
            abs(s.vf) < 0.4f && s.throttle <= 0f -> "N"
            else -> s.gear.toString()
        }
        var ahead = false
        var dir = 0f
        var dd = 0f
        for (k in 4 until 40) {
            val i = (player.idx + k) % route.n
            val j = (i + 1) % route.n
            val cr = route.tx[i] * route.tz[j] - route.tz[i] * route.tx[j]
            if (abs(cr) > 0.07f) {
                ahead = true; dir = cr; dd = k * route.step; break
            }
        }
        val turnHint = if (ahead && abs(s.vf) > 18f) {
            val arrow = if (dir > 0f) "◀ " else "▶ "
            "$arrow${(dd / 10f).roundToInt() * 10} m"
        } else ""

        val sorted = if (state != "countdown") racers.sortedBy { it.rank }.take(4) else emptyList()

        return HudSnapshot(
            speedMps = abs(s.vf),
            rpm = s.rpm.coerceIn(0f, 1.05f),
            nitroFrac = (s.nitro / player.phys.stats.nosCap).coerceIn(0f, 1f),
            nitroOn = s.nitroOn,
            gearLabel = gearLabel,
            rank = player.rank,
            totalRacers = racers.size,
            currentLap = min(laps, player.lapsDone + 1),
            totalLaps = laps,
            raceTime = if (state == "countdown") 0.0 else time,
            bestLap = player.best,
            condition = s.cond.roundToInt().coerceIn(0, 100),
            isManual = settings.transmission == "manual",
            turnHint = turnHint,
            board = sorted.map { HudBoardEntry(it.rank, it.name, it.isPlayer) },
            bigMsg = bigMsgText,
            bigMsgSeq = bigMsgSeq,
            playerX = s.x,
            playerZ = s.z,
            playerYaw = s.yaw,
            dots = racers.map { MinimapRacerDot(it.phys.s.x, it.phys.s.z, it.colorHex, it.isPlayer) },
            isCountdown = state == "countdown"
        )
    }

    fun dispose() {
        state = "idle"
        audio.stopEngine()
        audio.stopLoops()
        cityGpu.release()
    }
}
