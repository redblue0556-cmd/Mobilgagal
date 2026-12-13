package com.example.engine3d

import android.content.Context
import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLSurfaceView
import android.opengl.Matrix
import android.view.MotionEvent
import com.example.data.CarLook
import com.example.data.CarMeta
import com.example.data.GameConfig
import com.example.data.GameSettings
import com.example.data.PlayerProfile
import com.example.data.RaceResult
import com.example.data.RaceSetup
import com.example.game.AudioEngine
import com.example.game.CarState
import com.example.game.HudSnapshot
import com.example.game.HudToast
import com.example.game.InputController
import com.example.game.MapAssetReader
import com.example.game.RaceEngine
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.microedition.khronos.egl.EGLConfig
import javax.microedition.khronos.opengles.GL10
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

class GameGLSurfaceView(
    context: Context,
    private val audio: AudioEngine,
    private val input: InputController
) : GLSurfaceView(context) {

    interface Listener {
        fun onShowroomReady()
        fun onCarThumbnailsReady(thumbs: Map<String, Bitmap>)
        fun onLoadingProgress(text: String, progress: Float)
        fun onRaceStarted(engine: RaceEngine)
        fun onHudUpdate(snapshot: HudSnapshot, toasts: List<HudToast>)
        fun onRacePauseRequested()
        fun onRaceFinished(result: RaceResult)
        fun onFatalError(msg: String)
    }

    var listener: Listener? = null

    private val renderer = CoreRenderer(context.applicationContext)

    // Showroom touch orbit state
    private var prevX = 0f
    private var prevY = 0f
    private var prevPinch = 0f

    init {
        setEGLContextClientVersion(3)
        setRenderer(renderer)
        renderMode = RENDERMODE_CONTINUOUSLY
    }

    fun showShowroomCar(carId: String, look: CarLook) {
        queueEvent { renderer.loadShowroomCar(carId, look) }
    }

    fun updateShowroomLook(look: CarLook) {
        queueEvent {
            renderer.setShowroomLook(look)
            renderer.refreshSelectedThumbnail()
        }
    }

    fun generateMissingThumbnails(looks: Map<String, CarLook>) {
        queueEvent { renderer.generateCarThumbnails(looks) }
    }

    fun setShowroomActive(active: Boolean) {
        queueEvent { renderer.showroomActive = active }
    }

    fun resetShowroomCamera() {
        queueEvent { renderer.resetCameraHero() }
    }

    fun startRace(profile: PlayerProfile, setup: RaceSetup) {
        queueEvent { renderer.startRace(profile, setup) }
    }

    fun setRacePaused(paused: Boolean) {
        queueEvent { renderer.raceEngine?.paused = paused }
    }

    fun updateQuality(settings: GameSettings) {
        queueEvent { renderer.weather.setQuality(settings.quality) }
    }

    fun quitRaceToShowroom(carId: String, look: CarLook) {
        queueEvent { renderer.quitRace(carId, look) }
    }

    fun getCurrentRaceEngine(): RaceEngine? = renderer.raceEngine

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (!renderer.showroomActive || renderer.raceEngine != null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                prevX = event.x
                prevY = event.y
                renderer.stopShowroomAuto()
            }
            MotionEvent.ACTION_POINTER_DOWN -> {
                if (event.pointerCount >= 2) {
                    prevPinch = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
                }
            }
            MotionEvent.ACTION_MOVE -> {
                if (event.pointerCount >= 2) {
                    val d = hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1))
                    if (prevPinch > 0f) {
                        val delta = (d - prevPinch) * 0.018f
                        queueEvent { renderer.zoomShowroom(-delta) }
                    }
                    prevPinch = d
                } else {
                    val dx = event.x - prevX
                    val dy = event.y - prevY
                    prevX = event.x
                    prevY = event.y
                    queueEvent { renderer.orbitShowroom(dx * 0.0075f, dy * 0.0045f) }
                }
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                prevPinch = 0f
            }
        }
        return true
    }

    private inner class CoreRenderer(private val appContext: Context) : Renderer {
        private var pbrShader: PbrLitShader? = null
        private var skyShader: SkyShader? = null
        private var rainShader: RainShader? = null
        val weather = WeatherController()
        private val fx = FxRenderer()
        private val garage = GarageScene3D()

        private var width = 1
        private var height = 1
        private var lastNanos = System.nanoTime()

        // Showroom state
        @Volatile var showroomActive = true
        private var showCarView: CarView3D? = null
        private var showCarGpu: GpuGlbInstance? = null
        private var showCarId: String? = null
        private val showCarState = CarState()
        private val carThumbCache = mutableMapOf<String, Bitmap>()
        private var lastLooks: Map<String, CarLook> = emptyMap()

        // Hero three-quarter low-angle camera matching Race Max Pro reference
        private var theta = -0.62f
        private var phi = 1.38f
        private var dist = 6.2f
        private var tTheta = -0.62f
        private var tPhi = 1.38f
        private var tDist = 6.2f
        private var autoRotate = false
        private var idleTimer = 0f
        private var focusY = 0.52f

        // Race state
        @Volatile var raceEngine: RaceEngine? = null
        private val raceCarGpuMap = mutableMapOf<String, GpuGlbInstance>()
        private var hudEmitAccum = 0f

        private val projMatrix = FloatArray(16)
        private val viewMatrix = FloatArray(16)
        private val vpMatrix = FloatArray(16)
        private val showroomCamPos = FloatArray(3)
        private val showroomRootMatrix = FloatArray(16)
        private val showroomFlipRootMatrix = FloatArray(16)
        private val showroomFlipMatrix = FloatArray(16)
        private val cityNodeMatrix = FloatArray(16)
        private val cityMvpMatrix = FloatArray(16)
        private var raceRootMatrices = emptyArray<FloatArray>()

        override fun onSurfaceCreated(gl: GL10?, config: EGLConfig?) {
            GLES30.glEnable(GLES30.GL_DEPTH_TEST)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
            GLES30.glClearColor(0.025f, 0.032f, 0.048f, 1f)

            pbrShader = PbrLitShader()
            skyShader = SkyShader()
            rainShader = RainShader()
            weather.initGl("medium")
            fx.initGl()
            garage.initGl()

            lastNanos = System.nanoTime()
            post { listener?.onShowroomReady() }
        }

        override fun onSurfaceChanged(gl: GL10?, w: Int, h: Int) {
            width = max(1, w)
            height = max(1, h)
            GLES30.glViewport(0, 0, width, height)
        }

        override fun onDrawFrame(gl: GL10?) {
            val now = System.nanoTime()
            val dt = ((now - lastNanos) / 1_000_000_000.0).toFloat().coerceIn(0.001f, 0.08f)
            lastNanos = now

            val race = raceEngine
            if (race != null && !showroomActive) {
                renderRace(race, dt)
            } else {
                renderShowroom(dt)
            }
        }

        fun resetCameraHero() {
            tTheta = -0.62f
            tPhi = 1.38f
            autoRotate = false
            idleTimer = 0f
        }

        fun stopShowroomAuto() {
            autoRotate = false
            idleTimer = 0f
        }

        fun orbitShowroom(dTheta: Float, dPhi: Float) {
            autoRotate = false
            idleTimer = 0f
            tTheta -= dTheta
            tPhi = (tPhi - dPhi).coerceIn(0.62f, 1.45f)
        }

        fun zoomShowroom(delta: Float) {
            autoRotate = false
            idleTimer = 0f
            tDist = (tDist + delta).coerceIn(4.0f, 10.5f)
        }

        fun loadShowroomCar(carId: String, look: CarLook) {
            try {
                if (showCarId == carId && showCarView != null) {
                    showCarView?.setLook(look)
                    return
                }
                val loaded = GlbLoader.loadCar(appContext, carId)
                showCarGpu?.release()
                val gpu = GpuGlbInstance.upload(loaded.glb)
                showCarGpu = gpu
                showCarView = CarView3D(carId, gpu, loaded.meta, look)
                showCarId = carId
                tTheta = -0.62f
                tPhi = 1.38f
                tDist = max(5.4f, loaded.meta.length * 1.28f)
                dist = tDist
                focusY = max(0.48f, loaded.meta.height * 0.44f)
            } catch (e: Exception) {
                post { listener?.onFatalError("Gagal memuat mobil $carId: ${e.message}") }
            }
        }

        fun setShowroomLook(look: CarLook) {
            showCarView?.setLook(look)
        }

        fun refreshSelectedThumbnail() {
            val cid = showCarId ?: return
            val cv = showCarView ?: return
            renderSingleThumbnail(cid, cv.look)?.let { bmp ->
                carThumbCache[cid] = bmp
                val snap = carThumbCache.toMap()
                post { listener?.onCarThumbnailsReady(snap) }
            }
        }

        fun generateCarThumbnails(looks: Map<String, CarLook>) {
            lastLooks = looks
            for (cid in GameConfig.CAR_ORDER) {
                if (carThumbCache.containsKey(cid)) continue
                val look = looks[cid] ?: CarLook()
                renderSingleThumbnail(cid, look)?.let { bmp ->
                    carThumbCache[cid] = bmp
                }
            }
            if (carThumbCache.isNotEmpty()) {
                val snap = carThumbCache.toMap()
                post { listener?.onCarThumbnailsReady(snap) }
            }
        }

        private fun renderSingleThumbnail(carId: String, look: CarLook): Bitmap? {
            val pbr = pbrShader ?: return null
            val tw = 240
            val th = 120
            val fbo = IntArray(1)
            val tex = IntArray(1)
            val rbo = IntArray(1)

            return try {
                val loaded = GlbLoader.loadCar(appContext, carId)
                val gpu = GpuGlbInstance.upload(loaded.glb)
                val cv = CarView3D(carId, gpu, loaded.meta, look)
                val st = CarState()

                GLES30.glGenFramebuffers(1, fbo, 0)
                GLES30.glGenTextures(1, tex, 0)
                GLES30.glGenRenderbuffers(1, rbo, 0)

                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex[0])
                GLES30.glTexImage2D(GLES30.GL_TEXTURE_2D, 0, GLES30.GL_RGBA, tw, th, 0, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, null)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR)
                GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)

                GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, rbo[0])
                GLES30.glRenderbufferStorage(GLES30.GL_RENDERBUFFER, GLES30.GL_DEPTH_COMPONENT16, tw, th)

                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, fbo[0])
                GLES30.glFramebufferTexture2D(GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0, GLES30.GL_TEXTURE_2D, tex[0], 0)
                GLES30.glFramebufferRenderbuffer(GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT, GLES30.GL_RENDERBUFFER, rbo[0])

                GLES30.glViewport(0, 0, tw, th)
                GLES30.glClearColor(0.06f, 0.08f, 0.12f, 0f)
                GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

                val pM = FloatArray(16)
                val vM = FloatArray(16)
                val vpM = FloatArray(16)
                val d = max(4.6f, loaded.meta.length * 1.15f)
                val fy = loaded.meta.height * 0.42f
                val camX = -sin(0.88f) * d
                val camY = d * 0.25f + fy
                val camZ = cos(0.88f) * d
                Matrix.perspectiveM(pM, 0, 32f, tw.toFloat() / th.toFloat(), 0.1f, 60f)
                Matrix.setLookAtM(vM, 0, camX, camY, camZ, 0f, fy, 0f, 0f, 1f, 0f)
                Matrix.multiplyMM(vpM, 0, pM, 0, vM, 0)

                GLES30.glUseProgram(pbr.program)
                GLES30.glUniform3f(pbr.uCamPos, camX, camY, camZ)
                GLES30.glUniform3f(pbr.uSunDir, -0.35f, 0.85f, 0.55f)
                GLES30.glUniform3f(pbr.uSunColor, 1.45f, 1.42f, 1.38f)
                GLES30.glUniform3f(pbr.uHemiSky, 0.55f, 0.65f, 0.90f)
                GLES30.glUniform3f(pbr.uHemiGround, 0.12f, 0.14f, 0.18f)
                GLES30.glUniform3f(pbr.uSkyTop, 0.08f, 0.12f, 0.20f)
                GLES30.glUniform3f(pbr.uSkyHor, 0.18f, 0.24f, 0.36f)
                GLES30.glUniform3f(pbr.uFogColor, 0f, 0f, 0f)
                GLES30.glUniform1f(pbr.uFogDensity, 0f)
                GLES30.glUniform1f(pbr.uShowroom, 1f)
                GLES30.glUniform1f(pbr.uExposure, 1.15f)

                val rootM = FloatArray(16)
                cv.buildRootMatrix(st, rootM)
                cv.drawOpaque(pbr, vpM, rootM, st, 0.45f, false)

                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                GLES30.glDepthMask(false)
                cv.drawTransparent(pbr, vpM, rootM, st, 0.45f, false)
                GLES30.glDepthMask(true)
                GLES30.glDisable(GLES30.GL_BLEND)

                val buf = ByteBuffer.allocateDirect(tw * th * 4).order(ByteOrder.nativeOrder())
                GLES30.glReadPixels(0, 0, tw, th, GLES30.GL_RGBA, GLES30.GL_UNSIGNED_BYTE, buf)
                buf.rewind()
                val raw = IntArray(tw * th)
                buf.asIntBuffer().get(raw)
                // Convert RGBA little-endian & flip vertically for Android Bitmap ARGB_8888
                val flipped = IntArray(tw * th)
                for (y in 0 until th) {
                    val srcRow = y * tw
                    val dstRow = (th - 1 - y) * tw
                    for (x in 0 until tw) {
                        val px = raw[srcRow + x]
                        val r = px and 0xFF
                        val g = (px shr 8) and 0xFF
                        val b = (px shr 16) and 0xFF
                        val a = (px shr 24) and 0xFF
                        flipped[dstRow + x] = (a shl 24) or (r shl 16) or (g shl 8) or b
                    }
                }
                val bmp = Bitmap.createBitmap(tw, th, Bitmap.Config.ARGB_8888)
                bmp.setPixels(flipped, 0, tw, 0, 0, tw, th)

                gpu.release()
                bmp
            } catch (_: Exception) {
                null
            } finally {
                GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
                GLES30.glViewport(0, 0, width, height)
                GLES30.glDeleteFramebuffers(1, fbo, 0)
                GLES30.glDeleteTextures(1, tex, 0)
                GLES30.glDeleteRenderbuffers(1, rbo, 0)
                GLES30.glClearColor(0.025f, 0.032f, 0.048f, 1f)
            }
        }

        fun startRace(profile: PlayerProfile, setup: RaceSetup) {
            try {
                raceEngine?.dispose()
                raceCarGpuMap.values.forEach { it.release() }
                raceCarGpuMap.clear()

                val mapId = setup.map
                val mapSpec = GameConfig.MAPS[mapId] ?: GameConfig.MAPS.getValue("mc")
                val laps = if (setup.laps > 0) setup.laps else mapSpec.laps

                post { listener?.onLoadingProgress("Memuat kota…", 0.1f) }
                val mapMeta = MapAssetReader.loadMapMetadata(appContext, mapId)

                post { listener?.onLoadingProgress("Membangun dunia 3D…", 0.35f) }
                val cityPath = "maps/$mapId/city.glb"
                val cityGlb = if (MapAssetReader.assetExists(appContext, cityPath)) {
                    GlbLoader.loadGlb(appContext, cityPath)
                } else {
                    ProceduralCityBuilder.buildFromGridAndRoute(mapMeta.grid, mapMeta.route)
                }
                val cityGpu = GpuGlbInstance.upload(cityGlb)

                post { listener?.onLoadingProgress("Memuat mobil…", 0.65f) }
                val nR = setup.rivals.coerceIn(0, 5)
                val carAssets = mutableMapOf<String, Pair<GpuGlbInstance, CarMeta>>()
                for (cid in GameConfig.CAR_ORDER) {
                    if (cid == profile.selected || nR > 0) {
                        val loaded = GlbLoader.loadCar(appContext, cid)
                        val gpu = GpuGlbInstance.upload(loaded.glb)
                        raceCarGpuMap[cid] = gpu
                        carAssets[cid] = gpu to loaded.meta
                    }
                }

                post { listener?.onLoadingProgress("Menyiapkan grid…", 0.92f) }
                weather.setQuality(profile.settings.quality)
                val engine = RaceEngine(
                    mapSpec = mapSpec,
                    mapMeta = mapMeta,
                    cityGpu = cityGpu,
                    laps = laps,
                    playerCarId = profile.selected,
                    settings = profile.settings,
                    audio = audio,
                    input = input,
                    weather = weather,
                    fx = fx
                )
                engine.onPauseRequested = { post { listener?.onRacePauseRequested() } }
                engine.onFinished = { res -> post { listener?.onRaceFinished(res) } }
                engine.setupRacers(profile, nR, setup.usePack, carAssets)

                raceEngine = engine
                showroomActive = false
                audio.startMusic("race")

                post {
                    listener?.onLoadingProgress("Siap!", 1f)
                    listener?.onRaceStarted(engine)
                }
            } catch (e: Exception) {
                post { listener?.onFatalError("Gagal memulai balapan: ${e.message}") }
            }
        }

        fun quitRace(carId: String, look: CarLook) {
            raceEngine?.dispose()
            raceEngine = null
            raceCarGpuMap.values.forEach { it.release() }
            raceCarGpuMap.clear()
            showroomActive = true
            loadShowroomCar(carId, look)
            audio.startMusic("menu")
        }

        private fun renderShowroom(dt: Float) {
            idleTimer += dt
            if (!autoRotate && idleTimer > 8f) autoRotate = true
            if (autoRotate) tTheta += dt * 0.16f

            val k = min(1f, dt * 8f)
            theta += (tTheta - theta) * k
            phi += (tPhi - phi) * k
            dist += (tDist - dist) * k

            val aspect = width.toFloat() / height.toFloat()
            Matrix.perspectiveM(projMatrix, 0, 35f, aspect, 0.1f, 120f)

            val sp = sin(phi)
            var camX = sin(theta) * sp * dist
            val camY = (cos(phi) * dist + focusY).coerceAtLeast(0.45f)
            var camZ = cos(theta) * sp * dist
            // Frame the car nicely slightly above the bottom carousel in landscape
            val targetY = focusY * 0.85f
            val lookX = 0f
            val lookZ = 0f
            Matrix.setLookAtM(viewMatrix, 0, camX, camY, camZ, lookX, targetY, lookZ, 0f, 1f, 0f)
            Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

            GLES30.glClearColor(0.025f, 0.032f, 0.048f, 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

            showroomCamPos[0] = camX
            showroomCamPos[1] = camY
            showroomCamPos[2] = camZ
            val pbr = pbrShader ?: return
            GLES30.glUseProgram(pbr.program)
            GLES30.glUniform3fv(pbr.uCamPos, 1, showroomCamPos, 0)
            GLES30.glUniform3f(pbr.uSunDir, -0.35f, 0.85f, 0.45f)
            GLES30.glUniform3f(pbr.uSunColor, 1.38f, 1.34f, 1.28f)
            GLES30.glUniform3f(pbr.uHemiSky, 0.48f, 0.56f, 0.78f)
            GLES30.glUniform3f(pbr.uHemiGround, 0.10f, 0.11f, 0.14f)
            GLES30.glUniform3f(pbr.uSkyTop, 0.05f, 0.07f, 0.12f)
            GLES30.glUniform3f(pbr.uSkyHor, 0.14f, 0.18f, 0.28f)
            GLES30.glUniform3f(pbr.uFogColor, 0.025f, 0.032f, 0.048f)
            GLES30.glUniform1f(pbr.uFogDensity, 0.024f)
            GLES30.glUniform1f(pbr.uShowroom, 1f)
            GLES30.glUniform1f(pbr.uExposure, 1.10f)

            val cv = showCarView
            if (cv != null) {
                cv.updateAnimation(showCarState, dt)
                cv.buildRootMatrix(showCarState, showroomRootMatrix)
                Matrix.setIdentityM(showroomFlipMatrix, 0)
                Matrix.scaleM(showroomFlipMatrix, 0, 1f, -1f, 1f)
                Matrix.multiplyMM(showroomFlipRootMatrix, 0, showroomFlipMatrix, 0, showroomRootMatrix, 0)
            }

            // PASS 1: Planar reflection below y = 0 (mirrored garage lights & mirrored hero car)
            garage.drawWorkshopMirrored(pbr, vpMatrix)
            if (cv != null) {
                cv.drawOpaque(pbr, vpMatrix, showroomFlipRootMatrix, showCarState, 0.75f, false, mirrorFlipY = true)
            }

            // PASS 2: Semi-transparent wet polished concrete floor over the planar reflection
            GLES30.glDepthMask(false)
            garage.drawReflectiveConcreteFloor(pbr, vpMatrix)
            GLES30.glDepthMask(true)

            // PASS 3: Clear depth buffer cleanly and draw upright 3D industrial garage + upright hero car
            // (We clear only depth so the floor + reflection stay in color buffer and receive proper depth occlusion!)
            GLES30.glClear(GLES30.GL_DEPTH_BUFFER_BIT)
            // Re-write floor into depth buffer only (invisible color mask) so nothing below y=0 pops through
            GLES30.glColorMask(false, false, false, false)
            garage.drawReflectiveConcreteFloor(pbr, vpMatrix)
            GLES30.glColorMask(true, true, true, true)

            garage.drawWorkshop(pbr, vpMatrix)

            if (cv != null) {
                cv.drawOpaque(pbr, vpMatrix, showroomRootMatrix, showCarState, 0.78f, false, mirrorFlipY = false)

                GLES30.glEnable(GLES30.GL_BLEND)
                GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
                GLES30.glDepthMask(false)
                cv.drawTransparent(pbr, vpMatrix, showroomRootMatrix, showCarState, 0.78f, false, mirrorFlipY = false)
                GLES30.glDepthMask(true)
                GLES30.glDisable(GLES30.GL_BLEND)

                fx.drawCarExtras(vpMatrix, showroomRootMatrix, cv, cv.meta, 0.65f, false, false, showroomCamPos)
            }
        }

        private fun renderRace(race: RaceEngine, dt: Float) {
            race.step(dt)

            val aspect = width.toFloat() / height.toFloat()
            Matrix.perspectiveM(projMatrix, 0, race.cam.fov, aspect, 0.3f, 1500f)

            val eye = race.cam.eyePos
            val look = race.cam.lookPos
            Matrix.setLookAtM(viewMatrix, 0, eye[0], eye[1], eye[2], look[0], look[1], look[2], 0f, 1f, 0f)
            Matrix.multiplyMM(vpMatrix, 0, projMatrix, 0, viewMatrix, 0)

            val ws = weather.state
            GLES30.glClearColor(ws.fogColor[0], ws.fogColor[1], ws.fogColor[2], 1f)
            GLES30.glClear(GLES30.GL_COLOR_BUFFER_BIT or GLES30.GL_DEPTH_BUFFER_BIT)

            // 1. Sky
            skyShader?.let { weather.drawSky(it, vpMatrix, eye) }

            // 2. City & Cars (PBR Lit)
            val pbr = pbrShader ?: return
            GLES30.glUseProgram(pbr.program)
            GLES30.glUniform3fv(pbr.uCamPos, 1, eye, 0)
            GLES30.glUniform3fv(pbr.uSunDir, 1, ws.sunDir, 0)
            GLES30.glUniform3f(pbr.uSunColor, ws.sun[0] * ws.sunI, ws.sun[1] * ws.sunI, ws.sun[2] * ws.sunI)
            GLES30.glUniform3fv(pbr.uHemiSky, 1, ws.hemiSky, 0)
            GLES30.glUniform3fv(pbr.uHemiGround, 1, ws.hemiGround, 0)
            GLES30.glUniform3fv(pbr.uSkyTop, 1, ws.top, 0)
            GLES30.glUniform3fv(pbr.uSkyHor, 1, ws.hor, 0)
            GLES30.glUniform3fv(pbr.uFogColor, 1, ws.fogColor, 0)
            GLES30.glUniform1f(pbr.uFogDensity, ws.fogD)
            GLES30.glUniform1f(pbr.uShowroom, 0f)
            GLES30.glUniform1f(pbr.uExposure, ws.exp)

            drawCity(pbr, race)

            if (raceRootMatrices.size != race.racers.size) {
                raceRootMatrices = Array(race.racers.size) { FloatArray(16) }
            }
            for (i in race.racers.indices) {
                val r = race.racers[i]
                r.view.buildRootMatrix(r.phys.s, raceRootMatrices[i])
                r.view.drawOpaque(pbr, vpMatrix, raceRootMatrices[i], r.phys.s, ws.night, r.phys.s.braking)
            }

            // Glass / transparent car parts
            GLES30.glEnable(GLES30.GL_BLEND)
            GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
            GLES30.glDepthMask(false)
            for (i in race.racers.indices) {
                val r = race.racers[i]
                r.view.drawTransparent(pbr, vpMatrix, raceRootMatrices[i], r.phys.s, ws.night, r.phys.s.braking)
            }
            GLES30.glDepthMask(true)
            GLES30.glDisable(GLES30.GL_BLEND)

            // 3. Start/Finish Gantry
            val p0 = race.route.at(0)
            val y0 = race.grid.heightAt(p0[0], p0[1])
            val yaw0 = atan2(p0[2], p0[3])
            fx.drawGantry(vpMatrix, p0[0], y0, p0[1], yaw0, race.route.halfWidthAt(0))

            // 4. Skidmarks & Particles
            fx.drawSkidsAndParticles(vpMatrix, eye, look)

            // 5. Car lights, neon underglow, nitro flames
            for (i in race.racers.indices) {
                val r = race.racers[i]
                fx.drawCarExtras(vpMatrix, raceRootMatrices[i], r.view, r.meta, ws.night, r.phys.s.braking, r.phys.s.nitroOn, eye)
            }

            // 6. Rain streaks
            rainShader?.let { weather.drawRain(it, vpMatrix, eye) }

            // 7. Publish HUD snapshot ~30Hz
            hudEmitAccum += dt
            if (hudEmitAccum >= 0.03f) {
                hudEmitAccum = 0f
                val snap = race.buildHudSnapshot()
                val toasts = if (race.pendingToasts.isNotEmpty()) {
                    race.pendingToasts.toList().also { race.pendingToasts.clear() }
                } else emptyList()
                post { listener?.onHudUpdate(snap, toasts) }
            }
        }

        private fun drawCity(shader: PbrLitShader, race: RaceEngine) {
            val city = race.cityGpu
            val ws = weather.state

            for (node in city.asset.nodes) {
                val mIdx = node.meshIndex ?: continue
                val prims = city.meshPrimitives.getOrNull(mIdx) ?: continue
                Matrix.setIdentityM(cityNodeMatrix, 0)
                Matrix.translateM(cityNodeMatrix, 0, node.pos[0], node.pos[1], node.pos[2])
                Matrix.multiplyMM(cityMvpMatrix, 0, vpMatrix, 0, cityNodeMatrix, 0)
                GLES30.glUniformMatrix4fv(shader.uModel, 1, false, cityNodeMatrix, 0)
                GLES30.glUniformMatrix4fv(shader.uMvp, 1, false, cityMvpMatrix, 0)

                for (prim in prims) {
                    val mat = city.asset.materials.getOrNull(prim.materialIndex) ?: continue
                    if (mat.doubleSided) GLES30.glDisable(GLES30.GL_CULL_FACE) else GLES30.glEnable(GLES30.GL_CULL_FACE)

                    var r = mat.color[0]; var g = mat.color[1]; var b = mat.color[2]
                    val a = mat.color[3]
                    var metal = mat.metal
                    var rough = mat.rough
                    var envInt = 0.85f
                    var er = 0f; var eg = 0f; var eb = 0f

                    if (race.roadMats.contains(prim.materialIndex)) {
                        rough = 0.88f - 0.66f * ws.wet
                        envInt = 0.5f + 1.6f * ws.wet
                        metal = 0.18f * ws.wet
                        val dark = 1f - 0.35f * ws.wet
                        r *= dark; g *= dark; b *= dark
                    } else if (race.buildingMats.contains(prim.materialIndex)) {
                        rough = 0.82f
                        metal = 0.05f
                        envInt = 0.6f
                        val wg = ws.windowGlow * 0.35f
                        er = wg; eg = wg; eb = wg
                    } else if (mat.kind == "water") {
                        metal = 0.4f; rough = 0.15f; envInt = 1.5f
                    }

                    GLES30.glUniform4f(shader.uBaseColor, r, g, b, a)
                    GLES30.glUniform3f(shader.uMetalRoughClear, metal, rough, 0f)
                    GLES30.glUniform1f(shader.uEnvIntensity, envInt)
                    GLES30.glUniform3f(shader.uEmissive, er, eg, eb)
                    GLES30.glUniform1f(shader.uAlphaCutoff, if (mat.alphaMode == "MASK") mat.cutoff else 0f)

                    val texId = mat.mapIndex?.let { city.textures.getOrNull(it) } ?: 0
                    if (texId != 0) {
                        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
                        GLES30.glUniform1i(shader.uMap, 0)
                        GLES30.glUniform1i(shader.uHasMap, 1)
                    } else {
                        GLES30.glUniform1i(shader.uHasMap, 0)
                    }

                    val emTex = if (race.buildingMats.contains(prim.materialIndex)) texId else (mat.emissiveMapIndex?.let { city.textures.getOrNull(it) } ?: 0)
                    if (emTex != 0 && (er > 0.01f || mat.emissiveMapIndex != null)) {
                        GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, emTex)
                        GLES30.glUniform1i(shader.uEmissiveMap, 1)
                        GLES30.glUniform1i(shader.uHasEmissiveMap, 1)
                    } else {
                        GLES30.glUniform1i(shader.uHasEmissiveMap, 0)
                    }

                    GLES30.glBindVertexArray(prim.vao)
                    GLES30.glDrawElements(GLES30.GL_TRIANGLES, prim.indexCount, GLES30.GL_UNSIGNED_INT, 0)
                }
            }
            GLES30.glBindVertexArray(0)
            GLES30.glEnable(GLES30.GL_CULL_FACE)
        }
    }
}
