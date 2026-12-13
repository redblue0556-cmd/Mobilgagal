package com.example.engine3d

import android.graphics.Color
import android.opengl.GLES30
import android.opengl.Matrix
import com.example.data.CarLook
import com.example.data.CarMeta
import com.example.data.GameConfig
import com.example.game.CarState
import kotlin.math.PI
import kotlin.math.sin

class CarView3D(
    val carId: String,
    val gpu: GpuGlbInstance,
    val meta: CarMeta,
    initialLook: CarLook
) {
    var look: CarLook = initialLook
        private set
    var bob: Float = 0f
    val hover: Boolean = GameConfig.CARS[carId]?.hover == true
    var flameT: Float = kotlin.random.Random.nextFloat() * 10f

    private var paintRgb = hexToRgb(look.paint)
    private var rimRgb = hexToRgb(look.rim)
    private var caliperRgb = hexToRgb(look.caliper)
    private var neonRgb = look.neon?.let { hexToRgb(it) }
    private var finishSpec = GameConfig.FINISHES.find { it.id == look.finish } ?: GameConfig.FINISHES[0]

    fun setLook(newLook: CarLook) {
        look = newLook
        paintRgb = hexToRgb(look.paint)
        rimRgb = hexToRgb(look.rim)
        caliperRgb = hexToRgb(look.caliper)
        neonRgb = look.neon?.let { hexToRgb(it) }
        finishSpec = GameConfig.FINISHES.find { it.id == look.finish } ?: GameConfig.FINISHES[0]
    }

    fun updateAnimation(s: CarState, dt: Float) {
        if (hover) bob += dt * 3f
        flameT += dt * 42f
    }

    /**
     * Chassis matrix: includes terrain pitch/roll PLUS dynamic suspension heave, nose-dive/squat, and body roll.
     */
    fun buildRootMatrix(s: CarState, outMatrix: FloatArray) {
        val hoverOff = if (hover) 0.35f + sin(bob) * 0.05f else 0f
        Matrix.setIdentityM(outMatrix, 0)
        Matrix.translateM(outMatrix, 0, s.x, s.y + s.bodyHeaveDyn + hoverOff, s.z)
        val radToDeg = (180.0 / PI).toFloat()
        Matrix.rotateM(outMatrix, 0, s.yaw * radToDeg, 0f, 1f, 0f)
        Matrix.rotateM(outMatrix, 0, (s.pitch + s.bodyPitchDyn) * radToDeg, 1f, 0f, 0f)
        Matrix.rotateM(outMatrix, 0, (s.roll + s.bodyRollDyn) * radToDeg, 0f, 0f, 1f)
    }

    /**
     * Terrain-only base matrix for wheels so tires stay firmly planted on the road surface
     * while the chassis dives, squats, and rolls above them on its suspension springs.
     */
    private fun buildWheelBaseMatrix(s: CarState, outMatrix: FloatArray) {
        val hoverOff = if (hover) 0.35f + sin(bob) * 0.05f else 0f
        Matrix.setIdentityM(outMatrix, 0)
        Matrix.translateM(outMatrix, 0, s.x, s.y + hoverOff, s.z)
        val radToDeg = (180.0 / PI).toFloat()
        Matrix.rotateM(outMatrix, 0, s.yaw * radToDeg, 0f, 1f, 0f)
        Matrix.rotateM(outMatrix, 0, s.pitch * radToDeg, 1f, 0f, 0f)
        Matrix.rotateM(outMatrix, 0, s.roll * radToDeg, 0f, 0f, 1f)
    }

    fun drawOpaque(
        shader: PbrLitShader,
        vpMatrix: FloatArray,
        rootMatrix: FloatArray,
        carState: CarState,
        night: Float,
        brakeOn: Boolean,
        mirrorFlipY: Boolean = false
    ) {
        drawPass(shader, vpMatrix, rootMatrix, carState, night, brakeOn, blendPass = false, mirrorFlipY = mirrorFlipY)
    }

    fun drawTransparent(
        shader: PbrLitShader,
        vpMatrix: FloatArray,
        rootMatrix: FloatArray,
        carState: CarState,
        night: Float,
        brakeOn: Boolean,
        mirrorFlipY: Boolean = false
    ) {
        drawPass(shader, vpMatrix, rootMatrix, carState, night, brakeOn, blendPass = true, mirrorFlipY = mirrorFlipY)
    }

    private fun drawPass(
        shader: PbrLitShader,
        vpMatrix: FloatArray,
        rootMatrix: FloatArray,
        carState: CarState,
        night: Float,
        brakeOn: Boolean,
        blendPass: Boolean,
        mirrorFlipY: Boolean
    ) {
        val nodeMat = FloatArray(16)
        val wheelBaseRaw = FloatArray(16)
        val wheelBase = FloatArray(16)
        val fullModel = FloatArray(16)
        val mvp = FloatArray(16)
        val radToDeg = (180.0 / PI).toFloat()

        buildWheelBaseMatrix(carState, wheelBaseRaw)
        if (mirrorFlipY) {
            val flipM = FloatArray(16)
            Matrix.setIdentityM(flipM, 0)
            Matrix.scaleM(flipM, 0, 1f, -1f, 1f)
            Matrix.multiplyMM(wheelBase, 0, flipM, 0, wheelBaseRaw, 0)
        } else {
            System.arraycopy(wheelBaseRaw, 0, wheelBase, 0, 16)
        }

        for (node in gpu.asset.nodes) {
            val mIdx = node.meshIndex ?: continue
            val prims = gpu.meshPrimitives.getOrNull(mIdx) ?: continue

            val wheelIdx = when (node.name) {
                "wheel_FL" -> 0
                "wheel_FR" -> 1
                "wheel_RL" -> 2
                "wheel_RR" -> 3
                else -> -1
            }

            Matrix.setIdentityM(nodeMat, 0)
            if (wheelIdx >= 0) {
                // Plant wheel vertically onto local road contour while keeping suspension travel realistic
                val groundYOff = carState.wheelGroundOffset[wheelIdx]
                Matrix.translateM(nodeMat, 0, node.pos[0], node.pos[1] + groundYOff, node.pos[2])

                // Steering around +Y for front wheels (Ackermann + dynamic speed + drift counter-steer)
                if (wheelIdx == 0) {
                    Matrix.rotateM(nodeMat, 0, carState.wheelSteerLeft * radToDeg, 0f, 1f, 0f)
                } else if (wheelIdx == 1) {
                    Matrix.rotateM(nodeMat, 0, carState.wheelSteerRight * radToDeg, 0f, 1f, 0f)
                }

                // Rolling wheel spin around +X synchronized with road speed & wheel radius
                Matrix.rotateM(nodeMat, 0, carState.wheelSpin[wheelIdx] * radToDeg, 1f, 0f, 0f)
                Matrix.multiplyMM(fullModel, 0, wheelBase, 0, nodeMat, 0)
            } else {
                Matrix.translateM(nodeMat, 0, node.pos[0], node.pos[1], node.pos[2])
                Matrix.multiplyMM(fullModel, 0, rootMatrix, 0, nodeMat, 0)
            }

            Matrix.multiplyMM(mvp, 0, vpMatrix, 0, fullModel, 0)

            for (prim in prims) {
                val mat = gpu.asset.materials.getOrNull(prim.materialIndex) ?: continue
                val isGlass = mat.kind == "glass" || mat.alphaMode == "BLEND"
                if (isGlass != blendPass) continue

                if (mat.doubleSided) {
                    GLES30.glDisable(GLES30.GL_CULL_FACE)
                } else {
                    GLES30.glEnable(GLES30.GL_CULL_FACE)
                    GLES30.glFrontFace(if (mirrorFlipY) GLES30.GL_CW else GLES30.GL_CCW)
                }

                GLES30.glUniformMatrix4fv(shader.uModel, 1, false, fullModel, 0)
                GLES30.glUniformMatrix4fv(shader.uMvp, 1, false, mvp, 0)

                applyMaterialUniforms(shader, mat, night, brakeOn, mirrorFlipY)

                GLES30.glBindVertexArray(prim.vao)
                GLES30.glDrawElements(GLES30.GL_TRIANGLES, prim.indexCount, GLES30.GL_UNSIGNED_INT, 0)
            }
        }
        GLES30.glBindVertexArray(0)
        GLES30.glFrontFace(GLES30.GL_CCW)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
    }

    private fun applyMaterialUniforms(
        shader: PbrLitShader,
        mat: GlbMaterialDef,
        night: Float,
        brakeOn: Boolean,
        mirrorFlipY: Boolean
    ) {
        var r = mat.color[0]
        var g = mat.color[1]
        var b = mat.color[2]
        var a = mat.color[3]
        var metal = mat.metal
        var rough = mat.rough
        var clear = 0f
        var envInt = 0.9f
        var er = 0f
        var eg = 0f
        var eb = 0f

        when (mat.kind) {
            "paint" -> {
                r = paintRgb[0]; g = paintRgb[1]; b = paintRgb[2]
                metal = finishSpec.metal
                rough = finishSpec.rough
                clear = finishSpec.clear
                envInt = 1.35f
            }
            "glass" -> {
                r = 0.02f; g = 0.03f; b = 0.04f; a = 0.54f
                metal = 0.9f; rough = 0.04f; envInt = 2.0f
            }
            "lightglass" -> {
                metal = 0.2f; rough = 0.1f; envInt = 1.4f
            }
            "light" -> {
                val emInt = 0.45f + night * 1.3f + (if (brakeOn) 0.65f else 0f)
                er = 0.92f * emInt; eg = 0.95f * emInt; eb = 1.0f * emInt
            }
            "tire" -> {
                metal = 0f; rough = 0.90f
            }
            "rim" -> {
                r = rimRgb[0]; g = rimRgb[1]; b = rimRgb[2]
                metal = 0.95f; rough = 0.20f; envInt = 1.45f
            }
            "caliper" -> {
                r = caliperRgb[0]; g = caliperRgb[1]; b = caliperRgb[2]
                metal = 0.35f; rough = 0.38f
            }
        }

        if (mat.emissive != null && mat.kind != "light") {
            er = mat.emissive[0]; eg = mat.emissive[1]; eb = mat.emissive[2]
        }

        if (mirrorFlipY) {
            // Subtle reflection attenuation
            r *= 0.72f; g *= 0.72f; b *= 0.72f
            er *= 0.75f; eg *= 0.75f; eb *= 0.75f
        }

        GLES30.glUniform4f(shader.uBaseColor, r, g, b, a)
        GLES30.glUniform3f(shader.uMetalRoughClear, metal, rough, clear)
        GLES30.glUniform1f(shader.uEnvIntensity, envInt)
        GLES30.glUniform3f(shader.uEmissive, er, eg, eb)
        GLES30.glUniform1f(shader.uAlphaCutoff, if (mat.alphaMode == "MASK") mat.cutoff else 0f)

        val texId = mat.mapIndex?.let { gpu.textures.getOrNull(it) } ?: 0
        if (texId != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
            GLES30.glUniform1i(shader.uMap, 0)
            GLES30.glUniform1i(shader.uHasMap, 1)
        } else {
            GLES30.glUniform1i(shader.uHasMap, 0)
        }

        val emTexId = mat.emissiveMapIndex?.let { gpu.textures.getOrNull(it) } ?: 0
        if (emTexId != 0) {
            GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
            GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, emTexId)
            GLES30.glUniform1i(shader.uEmissiveMap, 1)
            GLES30.glUniform1i(shader.uHasEmissiveMap, 1)
        } else {
            GLES30.glUniform1i(shader.uHasEmissiveMap, 0)
        }
    }

    fun getNeonRgb(): FloatArray? = neonRgb

    companion object {
        fun hexToRgb(hex: String): FloatArray {
            return try {
                val c = Color.parseColor(hex)
                floatArrayOf(Color.red(c) / 255f, Color.green(c) / 255f, Color.blue(c) / 255f)
            } catch (_: Exception) {
                floatArrayOf(0.83f, 0.07f, 0.11f)
            }
        }
    }
}
