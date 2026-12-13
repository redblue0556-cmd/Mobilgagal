package com.example.engine3d

import android.graphics.Color
import android.opengl.GLES30
import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.random.Random

data class WeatherPreset(
    val top: FloatArray,
    val hor: FloatArray,
    val sun: FloatArray,
    val sunI: Float,
    val sunDir: FloatArray,
    val hemiSky: FloatArray,
    val hemiGround: FloatArray,
    val hemiI: Float,
    val fog: FloatArray,
    val fogD: Float,
    val wet: Float,
    val rain: Float,
    val glow: Float,
    val exp: Float,
    val night: Float
)

data class WeatherState(
    var wet: Float = 0f,
    var rain: Float = 0f,
    var glow: Float = 0f,
    var night: Float = 0f,
    var fogD: Float = 0.002f,
    var windowGlow: Float = 0f,
    val top: FloatArray = floatArrayOf(0.18f, 0.49f, 0.88f),
    val hor: FloatArray = floatArrayOf(0.75f, 0.88f, 1.0f),
    val sun: FloatArray = floatArrayOf(1.0f, 0.95f, 0.84f),
    val sunDir: FloatArray = floatArrayOf(0.5f, 0.78f, 0.35f),
    val hemiSky: FloatArray = floatArrayOf(0.81f, 0.90f, 1.0f),
    val hemiGround: FloatArray = floatArrayOf(0.48f, 0.46f, 0.42f),
    val fogColor: FloatArray = floatArrayOf(0.74f, 0.85f, 0.95f),
    var exp: Float = 1.0f,
    var sunI: Float = 1.4f
)

class WeatherController {
    var fogMul: Float = 1f
    val state = WeatherState()

    private var auto = false
    private var autoT = 0f
    private val autoSeq = listOf("clear", "sunset", "rain", "fog")
    private var autoI = 0
    private var target: WeatherPreset? = null

    private var skyVao = 0
    private var skyIdxCount = 0
    private var rainVao = 0
    private var rainCount = 0
    private var rainTime = 0f

    companion object {
        private fun hex(s: String): FloatArray {
            val c = Color.parseColor(s)
            return floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
        }

        private fun norm3(x: Float, y: Float, z: Float): FloatArray {
            val l = sqrt(x * x + y * y + z * z).coerceAtLeast(1e-5f)
            return floatArrayOf(x / l, y / l, z / l)
        }

        val PRESETS: Map<String, WeatherPreset> = mapOf(
            "clear" to WeatherPreset(
                top = hex("#2f7de0"), hor = hex("#bfe0ff"), sun = hex("#fff1d6"), sunI = 1.65f,
                sunDir = norm3(0.5f, 0.78f, 0.35f), hemiSky = hex("#cfe6ff"), hemiGround = hex("#7a766c"),
                hemiI = 0.55f, fog = hex("#bcd9f2"), fogD = 0.0016f, wet = 0f, rain = 0f, glow = 0f, exp = 1.0f, night = 0f
            ),
            "sunset" to WeatherPreset(
                top = hex("#3a2b6b"), hor = hex("#ff8a4a"), sun = hex("#ffb070"), sunI = 1.45f,
                sunDir = norm3(-0.8f, 0.2f, 0.55f), hemiSky = hex("#9c8fd0"), hemiGround = hex("#5a4038"),
                hemiI = 0.50f, fog = hex("#e69a78"), fogD = 0.0022f, wet = 0.15f, rain = 0f, glow = 0.9f, exp = 0.95f, night = 0.35f
            ),
            "rain" to WeatherPreset(
                top = hex("#3d4654"), hor = hex("#7d8a99"), sun = hex("#c8d4e4"), sunI = 0.65f,
                sunDir = norm3(0.3f, 0.8f, 0.2f), hemiSky = hex("#8ea0b4"), hemiGround = hex("#4a4f55"),
                hemiI = 0.70f, fog = hex("#808c98"), fogD = 0.0042f, wet = 1.0f, rain = 1.0f, glow = 0.45f, exp = 0.90f, night = 0.55f
            ),
            "fog" to WeatherPreset(
                top = hex("#8d99a6"), hor = hex("#cfd6dc"), sun = hex("#f0f2f4"), sunI = 0.75f,
                sunDir = norm3(0.2f, 0.7f, 0.4f), hemiSky = hex("#c0c8d0"), hemiGround = hex("#7b7e80"),
                hemiI = 0.75f, fog = hex("#c7ced4"), fogD = 0.0105f, wet = 0.35f, rain = 0f, glow = 0.25f, exp = 0.95f, night = 0.30f
            )
        )
    }

    fun initGl(quality: String) {
        buildSkyDome()
        setQuality(quality)
    }

    fun setQuality(quality: String) {
        val count = when (quality) {
            "low" -> 900
            "high" -> 3200
            else -> 1800
        }
        buildRain(count)
    }

    fun set(kindInput: String, instant: Boolean = false) {
        val kind: String
        if (kindInput == "auto") {
            auto = true
            autoI = Random.nextInt(autoSeq.size)
            kind = autoSeq[autoI]
            autoT = 0f
        } else {
            auto = false
            kind = kindInput
        }
        val p = PRESETS[kind] ?: PRESETS.getValue("clear")
        target = p.copy(fogD = p.fogD * fogMul)
        if (instant) {
            val t = target!!
            System.arraycopy(t.top, 0, state.top, 0, 3)
            System.arraycopy(t.hor, 0, state.hor, 0, 3)
            System.arraycopy(t.sun, 0, state.sun, 0, 3)
            System.arraycopy(t.sunDir, 0, state.sunDir, 0, 3)
            for (i in 0..2) {
                state.hemiSky[i] = t.hemiSky[i] * t.hemiI
                state.hemiGround[i] = t.hemiGround[i] * t.hemiI
            }
            System.arraycopy(t.fog, 0, state.fogColor, 0, 3)
            state.fogD = t.fogD
            state.wet = t.wet
            state.rain = t.rain
            state.glow = t.glow
            state.windowGlow = t.glow * 0.9f
            state.exp = t.exp
            state.night = t.night
            state.sunI = t.sunI
        }
    }

    fun update(dt: Float) {
        val t = target ?: return
        val k = min(1f, dt * 0.7f)
        for (i in 0..2) {
            state.top[i] += (t.top[i] - state.top[i]) * k
            state.hor[i] += (t.hor[i] - state.hor[i]) * k
            state.sun[i] += (t.sun[i] - state.sun[i]) * k
            state.sunDir[i] += (t.sunDir[i] - state.sunDir[i]) * k
            state.hemiSky[i] += (t.hemiSky[i] * t.hemiI - state.hemiSky[i]) * k
            state.hemiGround[i] += (t.hemiGround[i] * t.hemiI - state.hemiGround[i]) * k
            state.fogColor[i] += (t.fog[i] - state.fogColor[i]) * k
        }
        val dl = sqrt(state.sunDir[0] * state.sunDir[0] + state.sunDir[1] * state.sunDir[1] + state.sunDir[2] * state.sunDir[2]).coerceAtLeast(1e-4f)
        state.sunDir[0] /= dl; state.sunDir[1] /= dl; state.sunDir[2] /= dl

        state.fogD += (t.fogD - state.fogD) * k
        state.wet += (t.wet - state.wet) * k
        state.rain += (t.rain - state.rain) * k
        state.glow += (t.glow - state.glow) * k
        state.windowGlow = state.glow * 0.9f
        state.exp += (t.exp - state.exp) * k
        state.night += (t.night - state.night) * k
        state.sunI += (t.sunI - state.sunI) * k

        if (auto) {
            autoT += dt
            if (autoT > 70f) {
                autoT = 0f
                autoI = (autoI + 1) % autoSeq.size
                val nextKind = autoSeq[autoI]
                val p = PRESETS[nextKind] ?: PRESETS.getValue("clear")
                target = p.copy(fogD = p.fogD * fogMul)
            }
        }
        rainTime += dt
    }

    fun drawSky(skyShader: SkyShader, vpMatrix: FloatArray, camPos: FloatArray) {
        if (skyVao == 0) return
        val model = FloatArray(16)
        val mvp = FloatArray(16)
        Matrix.setIdentityM(model, 0)
        Matrix.translateM(model, 0, camPos[0], camPos[1], camPos[2])
        Matrix.scaleM(model, 0, 900f, 900f, 900f)
        Matrix.multiplyMM(mvp, 0, vpMatrix, 0, model, 0)

        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)
        GLES30.glUseProgram(skyShader.program)
        GLES30.glUniformMatrix4fv(skyShader.uMvp, 1, false, mvp, 0)
        GLES30.glUniform3fv(skyShader.uTop, 1, state.top, 0)
        GLES30.glUniform3fv(skyShader.uHor, 1, state.hor, 0)
        GLES30.glUniform3fv(skyShader.uSun, 1, state.sun, 0)
        GLES30.glUniform3fv(skyShader.uSunDir, 1, state.sunDir, 0)
        GLES30.glUniform1f(skyShader.uSunK, 1f - state.rain * 0.8f)

        GLES30.glBindVertexArray(skyVao)
        GLES30.glDrawElements(GLES30.GL_TRIANGLES, skyIdxCount, GLES30.GL_UNSIGNED_INT, 0)
        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    fun drawRain(rainShader: RainShader, vpMatrix: FloatArray, camPos: FloatArray) {
        if (rainVao == 0 || state.rain <= 0.02f) return
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)

        GLES30.glUseProgram(rainShader.program)
        GLES30.glUniformMatrix4fv(rainShader.uVp, 1, false, vpMatrix, 0)
        GLES30.glUniform1f(rainShader.uT, rainTime)
        GLES30.glUniform3fv(rainShader.uCam, 1, camPos, 0)
        GLES30.glUniform3f(rainShader.uBox, 60f, 36f, 60f)
        GLES30.glUniform1f(rainShader.uI, state.rain)

        GLES30.glBindVertexArray(rainVao)
        GLES30.glDrawArrays(GLES30.GL_LINES, 0, rainCount * 2)
        GLES30.glBindVertexArray(0)

        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun buildSkyDome() {
        val rings = 14
        val segs = 28
        val verts = FloatArray((rings + 1) * (segs + 1) * 3)
        val idx = IntArray(rings * segs * 6)
        var vi = 0
        for (r in 0..rings) {
            val phi = PI * r / rings
            val y = cos(phi).toFloat()
            val sinP = sin(phi).toFloat()
            for (s in 0..segs) {
                val theta = 2.0 * PI * s / segs
                verts[vi++] = (sinP * cos(theta)).toFloat()
                verts[vi++] = y
                verts[vi++] = (sinP * sin(theta)).toFloat()
            }
        }
        var ii = 0
        for (r in 0 until rings) {
            for (s in 0 until segs) {
                val a = r * (segs + 1) + s
                val b = a + 1
                val c = (r + 1) * (segs + 1) + s
                val d = c + 1
                idx[ii++] = a; idx[ii++] = c; idx[ii++] = b
                idx[ii++] = b; idx[ii++] = c; idx[ii++] = d
            }
        }
        skyIdxCount = idx.size
        val vaos = IntArray(1)
        val bufs = IntArray(2)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(2, bufs, 0)
        skyVao = vaos[0]
        GLES30.glBindVertexArray(skyVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, bufs[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, verts.size * 4, GlUtils.createFloatBuffer(verts), GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 12, 0)
        GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, bufs[1])
        GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, idx.size * 4, GlUtils.createIntBuffer(idx), GLES30.GL_STATIC_DRAW)
        GLES30.glBindVertexArray(0)
    }

    private fun buildRain(n: Int) {
        if (rainVao != 0) {
            GLES30.glDeleteVertexArrays(1, intArrayOf(rainVao), 0)
            rainVao = 0
        }
        rainCount = n
        val data = FloatArray(n * 2 * 4) // seed.xyz, end
        for (i in 0 until n) {
            val sx = Random.nextFloat()
            val sy = Random.nextFloat()
            val sz = Random.nextFloat()
            for (k in 0..1) {
                val o = (i * 2 + k) * 4
                data[o] = sx; data[o + 1] = sy; data[o + 2] = sz; data[o + 3] = k.toFloat()
            }
        }
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        rainVao = vaos[0]
        GLES30.glBindVertexArray(rainVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, GlUtils.createFloatBuffer(data), GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 16, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 1, GLES30.GL_FLOAT, false, 16, 12)
        GLES30.glBindVertexArray(0)
    }
}
