package com.example.engine3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.opengl.GLES30
import android.opengl.Matrix
import com.example.data.CarMeta
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Renders skid marks, drift smoke particles, collision sparks, underglow neon,
 * headlight/taillight glow sprites, nitro exhaust flames, and the start/finish gantry.
 */
class FxRenderer {
    private var fxShader: FxShader? = null
    private var quadVao = 0
    private var flameVao = 0
    private var flameVertCount = 0

    // Dynamic VBO for skids & particles
    private val maxSkids = 600
    private val skidData = FloatArray(maxSkids * 6 * 6) // 2 tris = 6 verts * (xyz + uv + alpha)
    private var skidIdx = 0
    private var skidCount = 0
    private val skidBuffer = allocateFloatBuffer(skidData.size)
    private val lastSkid = mutableMapOf<String, SkidPoint>()
    private var skidVao = 0
    private var skidVbo = 0

    private class SkidPoint(val x: Float, val y: Float, val z: Float, val px: Float, val pz: Float)

    private val maxSmoke = 140
    private val smokePos = FloatArray(maxSmoke * 3)
    private val smokeVel = FloatArray(maxSmoke * 3)
    private val smokeLife = FloatArray(maxSmoke)
    private val smokeAge = FloatArray(maxSmoke)
    private var smokeIdx = 0

    private val maxSparks = 80
    private val sparkPos = FloatArray(maxSparks * 3)
    private val sparkVel = FloatArray(maxSparks * 3)
    private val sparkLife = FloatArray(maxSparks)
    private val sparkAge = FloatArray(maxSparks)
    private var sparkIdx = 0

    private var batchVao = 0
    private var batchVbo = 0
    private val batchData = FloatArray((maxSmoke + maxSparks) * 6 * 6)
    private val batchBuffer = allocateFloatBuffer(batchData.size)

    // Gantry resources
    private var gantryTex = 0
    private var checkerTex = 0
    private var boxVao = 0

    fun initGl() {
        fxShader = FxShader()
        buildQuad()
        buildFlameCone()
        buildBox()
        buildDynamicBuffers()
        gantryTex = GlUtils.uploadTexture(createGantryBannerBitmap(), repeat = false)
        checkerTex = GlUtils.uploadTexture(createCheckerBitmap(), repeat = true)
    }

    fun clearRaceFx() {
        skidData.fill(0f)
        lastSkid.clear()
        skidIdx = 0
        skidCount = 0
        smokeLife.fill(0f)
        sparkLife.fill(0f)
    }

    fun addSkid(key: String, x: Float, y: Float, z: Float, dirX: Float, dirZ: Float, w: Float, alpha: Float) {
        val px = -dirZ * w
        val pz = dirX * w
        val y2 = y + 0.04f
        val l = lastSkid[key]
        if (l == null) {
            lastSkid[key] = SkidPoint(x, y2, z, px, pz)
            return
        }
        val dx = x - l.x
        val dz = z - l.z
        if (dx * dx + dz * dz < 0.25f) return

        val base = skidIdx * 36
        fun putV(off: Int, vx: Float, vy: Float, vz: Float) {
            skidData[base + off] = vx
            skidData[base + off + 1] = vy
            skidData[base + off + 2] = vz
            skidData[base + off + 3] = 0.5f
            skidData[base + off + 4] = 0.5f
            skidData[base + off + 5] = alpha
        }
        putV(0, l.x - l.px, l.y, l.z - l.pz)
        putV(6, l.x + l.px, l.y, l.z + l.pz)
        putV(12, x - px, y2, z - pz)

        putV(18, x - px, y2, z - pz)
        putV(24, l.x + l.px, l.y, l.z + l.pz)
        putV(30, x + px, y2, z + pz)

        skidIdx = (skidIdx + 1) % maxSkids
        skidCount = min(maxSkids, skidCount + 1)
        lastSkid[key] = SkidPoint(x, y2, z, px, pz)
    }

    fun stopSkid(key: String) {
        lastSkid.remove(key)
    }

    fun emitSmoke(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float) {
        val k = smokeIdx
        smokeIdx = (smokeIdx + 1) % maxSmoke
        smokePos[k * 3] = x; smokePos[k * 3 + 1] = y; smokePos[k * 3 + 2] = z
        smokeVel[k * 3] = vx; smokeVel[k * 3 + 1] = vy; smokeVel[k * 3 + 2] = vz
        smokeLife[k] = life; smokeAge[k] = 0f
    }

    fun emitSpark(x: Float, y: Float, z: Float, vx: Float, vy: Float, vz: Float, life: Float) {
        val k = sparkIdx
        sparkIdx = (sparkIdx + 1) % maxSparks
        sparkPos[k * 3] = x; sparkPos[k * 3 + 1] = y; sparkPos[k * 3 + 2] = z
        sparkVel[k * 3] = vx; sparkVel[k * 3 + 1] = vy; sparkVel[k * 3 + 2] = vz
        sparkLife[k] = life; sparkAge[k] = 0f
    }

    fun updateParticles(dt: Float) {
        for (k in 0 until maxSmoke) {
            if (smokeLife[k] <= 0f) continue
            smokeAge[k] += dt
            if (smokeAge[k] >= smokeLife[k]) {
                smokeLife[k] = 0f
                continue
            }
            smokeVel[k * 3 + 1] += 0.2f * dt
            smokePos[k * 3] += smokeVel[k * 3] * dt
            smokePos[k * 3 + 1] += smokeVel[k * 3 + 1] * dt
            smokePos[k * 3 + 2] += smokeVel[k * 3 + 2] * dt
        }
        for (k in 0 until maxSparks) {
            if (sparkLife[k] <= 0f) continue
            sparkAge[k] += dt
            if (sparkAge[k] >= sparkLife[k]) {
                sparkLife[k] = 0f
                continue
            }
            sparkVel[k * 3 + 1] -= 14f * dt
            sparkPos[k * 3] += sparkVel[k * 3] * dt
            sparkPos[k * 3 + 1] += sparkVel[k * 3 + 1] * dt
            sparkPos[k * 3 + 2] += sparkVel[k * 3 + 2] * dt
        }
    }

    fun drawGantry(vpMatrix: FloatArray, x: Float, y: Float, z: Float, yaw: Float, halfWidth: Float) {
        val sh = fxShader ?: return
        val hw = halfWidth.coerceAtMost(12f) + 0.8f
        val radToDeg = (180.0 / Math.PI).toFloat()
        val baseM = FloatArray(16)
        Matrix.setIdentityM(baseM, 0)
        Matrix.translateM(baseM, 0, x, y, z)
        Matrix.rotateM(baseM, 0, yaw * radToDeg, 0f, 1f, 0f)

        GLES30.glUseProgram(sh.program)
        GLES30.glEnable(GLES30.GL_CULL_FACE)

        fun drawBox(tx: Float, ty: Float, tz: Float, sx: Float, sy: Float, sz: Float, r: Float, g: Float, b: Float, tex: Int) {
            val m = FloatArray(16)
            val mvp = FloatArray(16)
            System.arraycopy(baseM, 0, m, 0, 16)
            Matrix.translateM(m, 0, tx, ty, tz)
            Matrix.scaleM(m, 0, sx, sy, sz)
            Matrix.multiplyMM(mvp, 0, vpMatrix, 0, m, 0)
            GLES30.glUniformMatrix4fv(sh.uMvp, 1, false, mvp, 0)
            GLES30.glUniform4f(sh.uColor, r, g, b, 1f)
            GLES30.glUniform1i(sh.uRadialGlow, 0)
            if (tex != 0) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, tex)
                GLES30.glUniform1i(sh.uMap, 0)
                GLES30.glUniform1i(sh.uHasMap, 1)
            } else {
                GLES30.glUniform1i(sh.uHasMap, 0)
            }
            GLES30.glBindVertexArray(boxVao)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 36)
        }

        // Left & right posts
        drawBox(-(hw + 0.3f), 3.5f, 0f, 0.6f, 7.0f, 0.6f, 0.14f, 0.16f, 0.2f, 0)
        drawBox(hw + 0.3f, 3.5f, 0f, 0.6f, 7.0f, 0.6f, 0.14f, 0.16f, 0.2f, 0)
        // Banner beam
        drawBox(0f, 6.3f, 0f, hw * 2f + 1.2f, 1.4f, 0.5f, 1f, 1f, 1f, gantryTex)

        // Finish line strip on road
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        val lineM = FloatArray(16)
        val lineMvp = FloatArray(16)
        System.arraycopy(baseM, 0, lineM, 0, 16)
        Matrix.translateM(lineM, 0, 0f, 0.06f, 0f)
        Matrix.rotateM(lineM, 0, -90f, 1f, 0f, 0f)
        Matrix.scaleM(lineM, 0, hw * 2f, 1.6f, 1f)
        Matrix.multiplyMM(lineMvp, 0, vpMatrix, 0, lineM, 0)
        GLES30.glUniformMatrix4fv(sh.uMvp, 1, false, lineMvp, 0)
        GLES30.glUniform4f(sh.uColor, 1f, 1f, 1f, 0.85f)
        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, checkerTex)
        GLES30.glUniform1i(sh.uMap, 0)
        GLES30.glUniform1i(sh.uHasMap, 1)
        GLES30.glUniform1i(sh.uRadialGlow, 0)
        GLES30.glBindVertexArray(quadVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    fun drawSkidsAndParticles(vpMatrix: FloatArray, camPos: FloatArray, lookPos: FloatArray) {
        val sh = fxShader ?: return
        GLES30.glUseProgram(sh.program)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        // 1. Skidmarks
        GLES30.glUniformMatrix4fv(sh.uMvp, 1, false, vpMatrix, 0)
        GLES30.glUniform4f(sh.uColor, 0.02f, 0.02f, 0.02f, 0.62f)
        GLES30.glUniform1i(sh.uHasMap, 0)
        GLES30.glUniform1i(sh.uRadialGlow, 0)
        GLES30.glBindVertexArray(skidVao)
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, skidVbo)
        if (skidCount > 0) {
            val skidFloatCount = skidCount * 36
            skidBuffer.clear()
            skidBuffer.put(skidData, 0, skidFloatCount)
            skidBuffer.flip()
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, skidFloatCount * 4, skidBuffer)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, skidCount * 6)
        }

        // Billboard vectors toward camera
        var fx = camPos[0] - lookPos[0]
        var fy = camPos[1] - lookPos[1]
        var fz = camPos[2] - lookPos[2]
        val fl = kotlin.math.sqrt(fx * fx + fy * fy + fz * fz).coerceAtLeast(1e-4f)
        fx /= fl; fy /= fl; fz /= fl
        // right = up(0,1,0) x forward
        var rx = fz
        var rz = -fx
        val rl = kotlin.math.sqrt(rx * rx + rz * rz).coerceAtLeast(1e-4f)
        rx /= rl; rz /= rl
        // up = forward x right
        val ux = fy * rz
        val uy = fz * rx - fx * rz
        val uz = -fy * rx

        fun drawParticleBatch(posArr: FloatArray, lifeArr: FloatArray, ageArr: FloatArray, max: Int, sizeBase: Float, r: Float, g: Float, b: Float) {
            var vertCount = 0
            for (k in 0 until max) {
                val life = lifeArr[k]
                if (life <= 0f) continue
                val a = (1f - ageArr[k] / life).coerceIn(0f, 1f)
                val sz = sizeBase * (0.5f + (1f - a) * 0.9f)
                val px = posArr[k * 3]
                val py = posArr[k * 3 + 1]
                val pz = posArr[k * 3 + 2]

                val rxs = rx * sz; val rzs = rz * sz
                val uxs = ux * sz; val uys = uy * sz; val uzs = uz * sz

                fun put(vx: Float, vy: Float, vz: Float, u: Float, v: Float) {
                    val o = vertCount * 6
                    batchData[o] = vx; batchData[o + 1] = vy; batchData[o + 2] = vz
                    batchData[o + 3] = u; batchData[o + 4] = v; batchData[o + 5] = a * 0.55f
                    vertCount++
                }
                val ax = px - rxs - uxs; val ay = py - uys; val az = pz - rzs - uzs
                val bx = px + rxs - uxs; val by = py - uys; val bz = pz + rzs - uzs
                val cx = px + rxs + uxs; val cy = py + uys; val cz = pz + rzs + uzs
                val dx = px - rxs + uxs; val dy = py + uys; val dz = pz - rzs + uzs
                put(ax, ay, az, 0f, 0f); put(bx, by, bz, 1f, 0f); put(cx, cy, cz, 1f, 1f)
                put(ax, ay, az, 0f, 0f); put(cx, cy, cz, 1f, 1f); put(dx, dy, dz, 0f, 1f)
            }
            if (vertCount == 0) return
            GLES30.glUniform4f(sh.uColor, r, g, b, 1f)
            GLES30.glUniform1i(sh.uRadialGlow, 1)
            GLES30.glBindVertexArray(batchVao)
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, batchVbo)
            val floatCount = vertCount * 6
            batchBuffer.clear()
            batchBuffer.put(batchData, 0, floatCount)
            batchBuffer.flip()
            GLES30.glBufferSubData(GLES30.GL_ARRAY_BUFFER, 0, floatCount * 4, batchBuffer)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, vertCount)
        }

        drawParticleBatch(smokePos, smokeLife, smokeAge, maxSmoke, 0.85f, 0.86f, 0.86f, 0.86f)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        drawParticleBatch(sparkPos, sparkLife, sparkAge, maxSparks, 0.24f, 1.0f, 0.72f, 0.28f)

        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    fun drawCarExtras(
        vpMatrix: FloatArray,
        rootMatrix: FloatArray,
        carView: CarView3D,
        meta: CarMeta,
        night: Float,
        brakeOn: Boolean,
        nitroOn: Boolean,
        camPos: FloatArray
    ) {
        val sh = fxShader ?: return
        GLES30.glUseProgram(sh.program)
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE)
        GLES30.glDepthMask(false)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        // 1. Underglow neon
        carView.getNeonRgb()?.let { rgb ->
            val m = FloatArray(16)
            val mvp = FloatArray(16)
            System.arraycopy(rootMatrix, 0, m, 0, 16)
            Matrix.translateM(m, 0, 0f, 0.06f, 0f)
            Matrix.rotateM(m, 0, -90f, 1f, 0f, 0f)
            Matrix.scaleM(m, 0, meta.width * 1.5f, meta.length * 1.25f, 1f)
            Matrix.multiplyMM(mvp, 0, vpMatrix, 0, m, 0)

            GLES30.glUniformMatrix4fv(sh.uMvp, 1, false, mvp, 0)
            GLES30.glUniform4f(sh.uColor, rgb[0], rgb[1], rgb[2], 0.85f)
            GLES30.glUniform1i(sh.uHasMap, 0)
            GLES30.glUniform1i(sh.uRadialGlow, 1)
            GLES30.glBindVertexArray(quadVao)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        }

        // 2. Nitro exhaust flames (dual-layer volumetric jet plume)
        if (nitroOn) {
            meta.exhaust.forEachIndexed { idx, p ->
                val flicker = 1f + 0.28f * sin(carView.flameT + idx * 2.1f) + 0.16f * Random.nextFloat()
                // Outer electric blue plasma plume
                val mOuter = FloatArray(16)
                val mvpOuter = FloatArray(16)
                System.arraycopy(rootMatrix, 0, mOuter, 0, 16)
                Matrix.translateM(mOuter, 0, p[0], p[1], p[2] - 0.04f)
                Matrix.scaleM(mOuter, 0, 1.15f, 1.15f, 3.1f * flicker)
                Matrix.multiplyMM(mvpOuter, 0, vpMatrix, 0, mOuter, 0)

                GLES30.glUniformMatrix4fv(sh.uMvp, 1, false, mvpOuter, 0)
                GLES30.glUniform4f(sh.uColor, 0.22f, 0.58f, 1.0f, 0.85f)
                GLES30.glUniform1i(sh.uHasMap, 0)
                GLES30.glUniform1i(sh.uRadialGlow, 0)
                GLES30.glBindVertexArray(flameVao)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, flameVertCount)

                // Inner white-cyan core jet
                val mCore = FloatArray(16)
                val mvpCore = FloatArray(16)
                System.arraycopy(rootMatrix, 0, mCore, 0, 16)
                Matrix.translateM(mCore, 0, p[0], p[1], p[2] - 0.02f)
                Matrix.scaleM(mCore, 0, 0.58f, 0.58f, 1.75f * flicker)
                Matrix.multiplyMM(mvpCore, 0, vpMatrix, 0, mCore, 0)

                GLES30.glUniformMatrix4fv(sh.uMvp, 1, false, mvpCore, 0)
                GLES30.glUniform4f(sh.uColor, 0.85f, 0.96f, 1.0f, 0.96f)
                GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, flameVertCount)
            }
        }

        // 3. Headlights & Taillights glow sprites
        val headAlpha = min(1f, night * 1.6f) * 0.9f
        val tailAlpha = if (brakeOn) 0.95f else min(1f, night * 1.2f) * 0.45f
        val tailScale = if (brakeOn) 1.0f else 0.65f

        fun drawLightBillboard(localPos: List<Float>, scale: Float, r: Float, g: Float, b: Float, alpha: Float) {
            if (alpha <= 0.02f) return
            val wp = FloatArray(4)
            Matrix.multiplyMV(wp, 0, rootMatrix, 0, floatArrayOf(localPos[0], localPos[1], localPos[2], 1f), 0)
            // Face camera
            val dx = camPos[0] - wp[0]
            val dz = camPos[2] - wp[2]
            val yaw = Math.toDegrees(kotlin.math.atan2(dx.toDouble(), dz.toDouble())).toFloat()
            val m = FloatArray(16)
            val mvp = FloatArray(16)
            Matrix.setIdentityM(m, 0)
            Matrix.translateM(m, 0, wp[0], wp[1], wp[2])
            Matrix.rotateM(m, 0, yaw, 0f, 1f, 0f)
            Matrix.scaleM(m, 0, scale, scale, 1f)
            Matrix.multiplyMM(mvp, 0, vpMatrix, 0, m, 0)

            GLES30.glUniformMatrix4fv(sh.uMvp, 1, false, mvp, 0)
            GLES30.glUniform4f(sh.uColor, r, g, b, alpha)
            GLES30.glUniform1i(sh.uHasMap, 0)
            GLES30.glUniform1i(sh.uRadialGlow, 1)
            GLES30.glBindVertexArray(quadVao)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        }

        if (headAlpha > 0.02f) {
            for (hl in meta.headlights) {
                drawLightBillboard(hl, 0.9f, 1.0f, 0.95f, 0.82f, headAlpha)
            }
        }
        if (tailAlpha > 0.02f) {
            for (tl in meta.taillights) {
                drawLightBillboard(tl, 0.7f * tailScale, 1.0f, 0.1f, 0.1f, tailAlpha)
            }
        }

        GLES30.glBindVertexArray(0)
        GLES30.glDepthMask(true)
        GLES30.glDisable(GLES30.GL_BLEND)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun buildQuad() {
        val v = floatArrayOf(
            -0.5f, -0.5f, 0f, 0f, 0f, 1f,
            0.5f, -0.5f, 0f, 1f, 0f, 1f,
            0.5f, 0.5f, 0f, 1f, 1f, 1f,
            -0.5f, -0.5f, 0f, 0f, 0f, 1f,
            0.5f, 0.5f, 0f, 1f, 1f, 1f,
            -0.5f, 0.5f, 0f, 0f, 1f, 1f
        )
        quadVao = uploadFxArray(v)
    }

    private fun buildFlameCone() {
        val segs = 10
        val r = 0.16f
        val list = ArrayList<Float>(segs * 3 * 6)
        for (i in 0 until segs) {
            val a0 = (2.0 * Math.PI * i / segs).toFloat()
            val a1 = (2.0 * Math.PI * (i + 1) / segs).toFloat()
            list.add(cos(a0) * r); list.add(sin(a0) * r); list.add(0f); list.add(0.5f); list.add(0f); list.add(0.95f)
            list.add(cos(a1) * r); list.add(sin(a1) * r); list.add(0f); list.add(0.5f); list.add(0f); list.add(0.95f)
            list.add(0f); list.add(0f); list.add(-1.0f); list.add(0.5f); list.add(1f); list.add(0.05f)
        }
        flameVertCount = segs * 3
        flameVao = uploadFxArray(list.toFloatArray())
    }

    private fun buildBox() {
        val v = floatArrayOf(
            // front +Z
            -0.5f, -0.5f, 0.5f, 0f, 1f, 1f, 0.5f, -0.5f, 0.5f, 1f, 1f, 1f, 0.5f, 0.5f, 0.5f, 1f, 0f, 1f,
            -0.5f, -0.5f, 0.5f, 0f, 1f, 1f, 0.5f, 0.5f, 0.5f, 1f, 0f, 1f, -0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            // back -Z
            0.5f, -0.5f, -0.5f, 0f, 1f, 1f, -0.5f, -0.5f, -0.5f, 1f, 1f, 1f, -0.5f, 0.5f, -0.5f, 1f, 0f, 1f,
            0.5f, -0.5f, -0.5f, 0f, 1f, 1f, -0.5f, 0.5f, -0.5f, 1f, 0f, 1f, 0.5f, 0.5f, -0.5f, 0f, 0f, 1f,
            // left -X
            -0.5f, -0.5f, -0.5f, 0f, 1f, 1f, -0.5f, -0.5f, 0.5f, 1f, 1f, 1f, -0.5f, 0.5f, 0.5f, 1f, 0f, 1f,
            -0.5f, -0.5f, -0.5f, 0f, 1f, 1f, -0.5f, 0.5f, 0.5f, 1f, 0f, 1f, -0.5f, 0.5f, -0.5f, 0f, 0f, 1f,
            // right +X
            0.5f, -0.5f, 0.5f, 0f, 1f, 1f, 0.5f, -0.5f, -0.5f, 1f, 1f, 1f, 0.5f, 0.5f, -0.5f, 1f, 0f, 1f,
            0.5f, -0.5f, 0.5f, 0f, 1f, 1f, 0.5f, 0.5f, -0.5f, 1f, 0f, 1f, 0.5f, 0.5f, 0.5f, 0f, 0f, 1f,
            // top +Y
            -0.5f, 0.5f, 0.5f, 0f, 1f, 1f, 0.5f, 0.5f, 0.5f, 1f, 1f, 1f, 0.5f, 0.5f, -0.5f, 1f, 0f, 1f,
            -0.5f, 0.5f, 0.5f, 0f, 1f, 1f, 0.5f, 0.5f, -0.5f, 1f, 0f, 1f, -0.5f, 0.5f, -0.5f, 0f, 0f, 1f,
            // bottom -Y
            -0.5f, -0.5f, -0.5f, 0f, 1f, 1f, 0.5f, -0.5f, -0.5f, 1f, 1f, 1f, 0.5f, -0.5f, 0.5f, 1f, 0f, 1f,
            -0.5f, -0.5f, -0.5f, 0f, 1f, 1f, 0.5f, -0.5f, 0.5f, 1f, 0f, 1f, -0.5f, -0.5f, 0.5f, 0f, 0f, 1f
        )
        boxVao = uploadFxArray(v)
    }

    private fun uploadFxArray(data: FloatArray): Int {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        GLES30.glBindVertexArray(vaos[0])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, GlUtils.createFloatBuffer(data), GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 24, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, 24, 20)
        GLES30.glBindVertexArray(0)
        return vaos[0]
    }

    private fun buildDynamicBuffers() {
        fun setup(sizeFloats: Int): Pair<Int, Int> {
            val vaos = IntArray(1)
            val vbos = IntArray(1)
            GLES30.glGenVertexArrays(1, vaos, 0)
            GLES30.glGenBuffers(1, vbos, 0)
            GLES30.glBindVertexArray(vaos[0])
            GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
            GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, sizeFloats * 4, null, GLES30.GL_DYNAMIC_DRAW)
            GLES30.glEnableVertexAttribArray(0)
            GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 24, 0)
            GLES30.glEnableVertexAttribArray(1)
            GLES30.glVertexAttribPointer(1, 2, GLES30.GL_FLOAT, false, 24, 12)
            GLES30.glEnableVertexAttribArray(2)
            GLES30.glVertexAttribPointer(2, 1, GLES30.GL_FLOAT, false, 24, 20)
            GLES30.glBindVertexArray(0)
            return vaos[0] to vbos[0]
        }
        val (sv, sb) = setup(skidData.size)
        skidVao = sv; skidVbo = sb
        val (bv, bb) = setup(batchData.size)
        batchVao = bv; batchVbo = bb
    }

    private fun allocateFloatBuffer(size: Int): FloatBuffer =
        ByteBuffer.allocateDirect(size * Float.SIZE_BYTES)
            .order(ByteOrder.nativeOrder())
            .asFloatBuffer()

    private fun createGantryBannerBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(512, 64, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(18, 20, 26))
        val p = Paint()
        for (i in 0 until 32) {
            for (j in 0 until 4) {
                if (i < 4 || i > 27) {
                    p.color = if ((i + j) % 2 == 1) Color.WHITE else Color.rgb(18, 20, 26)
                    c.drawRect(i * 16f, j * 16f, (i + 1) * 16f, (j + 1) * 16f, p)
                }
            }
        }
        p.color = Color.WHITE
        p.textSize = 32f
        p.isFakeBoldText = true
        p.textAlign = Paint.Align.CENTER
        p.isAntiAlias = true
        c.drawText("START / FINISH", 256f, 43f, p)
        return bmp
    }

    private fun createCheckerBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(64, 16, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val p = Paint()
        for (i in 0 until 16) {
            for (j in 0 until 4) {
                p.color = if ((i + j) % 2 == 1) Color.WHITE else Color.rgb(18, 20, 26)
                c.drawRect(i * 4f, j * 4f, (i + 1) * 4f, (j + 1) * 4f, p)
            }
        }
        return bmp
    }
}
