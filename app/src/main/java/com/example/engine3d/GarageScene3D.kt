package com.example.engine3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import android.opengl.GLES30
import android.opengl.Matrix
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * 3D Modern Racing Garage / Workshop Interior (Race Max Pro reference):
 * - Polished dark wet concrete floor with real planar car & workshop reflections
 * - Structural concrete pillars with glowing vertical orange & cyan LED tubes
 * - Blue 2-post hydraulic car lift, red rolling tool chest, workbench, tool pegboard
 * - Wall-mounted racing tire rack, industrial oil barrels
 * - Twin corrugated rolling garage doors & upper industrial twilight windows
 * - Overhead steel trusses & hanging industrial spotlights + workshop neon signs
 */
class GarageScene3D {
    private var boxVao = 0
    private var cylVao = 0
    private var cylVertCount = 0
    private var floorVao = 0

    private var concreteWetTex = 0
    private var rollingDoorTex = 0
    private var windowNightTex = 0
    private var neonSignTex1 = 0
    private var neonSignTex2 = 0
    private var toolBoardTex = 0
    private var hazardTex = 0

    private val modelM = FloatArray(16)
    private val mvpM = FloatArray(16)

    fun initGl() {
        boxVao = buildUnitBoxVao()
        val (cVao, cCount) = buildCylinderVao(16)
        cylVao = cVao
        cylVertCount = cCount
        floorVao = buildFloorVao()

        concreteWetTex = GlUtils.uploadTexture(createWetConcreteBitmap(), repeat = true)
        rollingDoorTex = GlUtils.uploadTexture(createRollingDoorBitmap(), repeat = true)
        windowNightTex = GlUtils.uploadTexture(createIndustrialWindowBitmap(), repeat = false)
        neonSignTex1 = GlUtils.uploadTexture(createNeonSignBitmap("APEX", "#FF5428", "#FFB35C"), repeat = false)
        neonSignTex2 = GlUtils.uploadTexture(createNeonSignBitmap("TURBO", "#28D4FF", "#9EEFFF"), repeat = false)
        toolBoardTex = GlUtils.uploadTexture(createToolPegboardBitmap(), repeat = false)
        hazardTex = GlUtils.uploadTexture(createHazardStripeBitmap(), repeat = true)
    }

    /**
     * Draw mirrored workshop architecture & emissive lights below y = 0 for planar floor reflection.
     */
    fun drawWorkshopMirrored(shader: PbrLitShader, vpMatrix: FloatArray) {
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glFrontFace(GLES30.GL_CW)
        drawWorkshopProps(shader, vpMatrix, mirrorFlipY = true)
        GLES30.glFrontFace(GLES30.GL_CCW)
    }

    /**
     * Draw upright 3D industrial workshop interior around the hero car.
     */
    fun drawWorkshop(shader: PbrLitShader, vpMatrix: FloatArray) {
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glFrontFace(GLES30.GL_CCW)
        drawWorkshopProps(shader, vpMatrix, mirrorFlipY = false)
    }

    /**
     * Draw the dark wet concrete floor with alpha blending over the planar reflection pass.
     */
    fun drawReflectiveConcreteFloor(shader: PbrLitShader, vpMatrix: FloatArray) {
        GLES30.glEnable(GLES30.GL_BLEND)
        GLES30.glBlendFunc(GLES30.GL_SRC_ALPHA, GLES30.GL_ONE_MINUS_SRC_ALPHA)
        GLES30.glDisable(GLES30.GL_CULL_FACE)

        // Enable wet concrete floor shading branch (uShowroom = 2.0)
        GLES30.glUniform1f(shader.uShowroom, 2.0f)

        Matrix.setIdentityM(modelM, 0)
        Matrix.multiplyMM(mvpM, 0, vpMatrix, 0, modelM, 0)
        GLES30.glUniformMatrix4fv(shader.uModel, 1, false, modelM, 0)
        GLES30.glUniformMatrix4fv(shader.uMvp, 1, false, mvpM, 0)
        GLES30.glUniform4f(shader.uBaseColor, 1f, 1f, 1f, 1f)
        GLES30.glUniform3f(shader.uMetalRoughClear, 0.28f, 0.22f, 0.35f)
        GLES30.glUniform1f(shader.uEnvIntensity, 1.15f)
        GLES30.glUniform3f(shader.uEmissive, 0f, 0f, 0f)
        GLES30.glUniform1f(shader.uAlphaCutoff, 0f)

        GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, concreteWetTex)
        GLES30.glUniform1i(shader.uMap, 0)
        GLES30.glUniform1i(shader.uHasMap, 1)
        GLES30.glUniform1i(shader.uHasEmissiveMap, 0)

        GLES30.glBindVertexArray(floorVao)
        GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 6)
        GLES30.glBindVertexArray(0)

        // Restore standard showroom shader mode
        GLES30.glUniform1f(shader.uShowroom, 1.0f)
        GLES30.glEnable(GLES30.GL_CULL_FACE)
        GLES30.glDisable(GLES30.GL_BLEND)
    }

    private fun drawWorkshopProps(shader: PbrLitShader, vpMatrix: FloatArray, mirrorFlipY: Boolean) {
        val reflectScale = if (mirrorFlipY) 0.52f else 1.0f

        fun drawBox(
            tx: Float, ty: Float, tz: Float,
            sx: Float, sy: Float, sz: Float,
            r: Float, g: Float, b: Float,
            metal: Float = 0.2f, rough: Float = 0.65f,
            er: Float = 0f, eg: Float = 0f, eb: Float = 0f,
            texId: Int = 0, emTexId: Int = 0
        ) {
            Matrix.setIdentityM(modelM, 0)
            if (mirrorFlipY) Matrix.scaleM(modelM, 0, 1f, -1f, 1f)
            Matrix.translateM(modelM, 0, tx, ty, tz)
            Matrix.scaleM(modelM, 0, sx, sy, sz)
            Matrix.multiplyMM(mvpM, 0, vpMatrix, 0, modelM, 0)

            GLES30.glUniformMatrix4fv(shader.uModel, 1, false, modelM, 0)
            GLES30.glUniformMatrix4fv(shader.uMvp, 1, false, mvpM, 0)
            GLES30.glUniform4f(shader.uBaseColor, r * reflectScale, g * reflectScale, b * reflectScale, 1f)
            GLES30.glUniform3f(shader.uMetalRoughClear, metal, rough, 0f)
            GLES30.glUniform1f(shader.uEnvIntensity, 0.85f)
            GLES30.glUniform3f(shader.uEmissive, er * reflectScale, eg * reflectScale, eb * reflectScale)
            GLES30.glUniform1f(shader.uAlphaCutoff, 0f)

            if (texId != 0) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE0)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, texId)
                GLES30.glUniform1i(shader.uMap, 0)
                GLES30.glUniform1i(shader.uHasMap, 1)
            } else {
                GLES30.glUniform1i(shader.uHasMap, 0)
            }

            if (emTexId != 0) {
                GLES30.glActiveTexture(GLES30.GL_TEXTURE1)
                GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, emTexId)
                GLES30.glUniform1i(shader.uEmissiveMap, 1)
                GLES30.glUniform1i(shader.uHasEmissiveMap, 1)
            } else {
                GLES30.glUniform1i(shader.uHasEmissiveMap, 0)
            }

            GLES30.glBindVertexArray(boxVao)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, 36)
        }

        fun drawCyl(
            tx: Float, ty: Float, tz: Float,
            rx: Float, h: Float, rz: Float,
            rotX: Float, rotZ: Float,
            r: Float, g: Float, b: Float,
            metal: Float = 0.1f, rough: Float = 0.85f,
            er: Float = 0f, eg: Float = 0f, eb: Float = 0f
        ) {
            Matrix.setIdentityM(modelM, 0)
            if (mirrorFlipY) Matrix.scaleM(modelM, 0, 1f, -1f, 1f)
            Matrix.translateM(modelM, 0, tx, ty, tz)
            if (rotX != 0f) Matrix.rotateM(modelM, 0, rotX, 1f, 0f, 0f)
            if (rotZ != 0f) Matrix.rotateM(modelM, 0, rotZ, 0f, 0f, 1f)
            Matrix.scaleM(modelM, 0, rx, h, rz)
            Matrix.multiplyMM(mvpM, 0, vpMatrix, 0, modelM, 0)

            GLES30.glUniformMatrix4fv(shader.uModel, 1, false, modelM, 0)
            GLES30.glUniformMatrix4fv(shader.uMvp, 1, false, mvpM, 0)
            GLES30.glUniform4f(shader.uBaseColor, r * reflectScale, g * reflectScale, b * reflectScale, 1f)
            GLES30.glUniform3f(shader.uMetalRoughClear, metal, rough, 0f)
            GLES30.glUniform1f(shader.uEnvIntensity, 0.8f)
            GLES30.glUniform3f(shader.uEmissive, er * reflectScale, eg * reflectScale, eb * reflectScale)
            GLES30.glUniform1f(shader.uAlphaCutoff, 0f)
            GLES30.glUniform1i(shader.uHasMap, 0)
            GLES30.glUniform1i(shader.uHasEmissiveMap, 0)

            GLES30.glBindVertexArray(cylVao)
            GLES30.glDrawArrays(GLES30.GL_TRIANGLES, 0, cylVertCount)
        }

        // --- 1. Main Workshop Walls & Ceiling Structure ---
        if (!mirrorFlipY) {
            // Back concrete wall (z = -7.6)
            drawBox(0f, 3.6f, -7.8f, 26f, 7.6f, 0.4f, 0.12f, 0.14f, 0.17f, metal = 0.05f, rough = 0.90f)
            // Left concrete wall (x = -11.5)
            drawBox(-11.5f, 3.6f, 0f, 0.4f, 7.6f, 22f, 0.11f, 0.13f, 0.16f, metal = 0.05f, rough = 0.90f)
            // Right concrete wall (x = +11.5)
            drawBox(11.5f, 3.6f, 0f, 0.4f, 7.6f, 22f, 0.11f, 0.13f, 0.16f, metal = 0.05f, rough = 0.90f)
            // Ceiling steel deck (y = 7.2)
            drawBox(0f, 7.3f, 0f, 26f, 0.3f, 22f, 0.06f, 0.07f, 0.09f, metal = 0.45f, rough = 0.65f)

            // Overhead steel I-beam trusses
            for (zPos in floatArrayOf(-5.2f, -1.6f, 2.0f, 5.6f)) {
                drawBox(0f, 6.75f, zPos, 23f, 0.32f, 0.28f, 0.10f, 0.12f, 0.15f, metal = 0.7f, rough = 0.45f)
            }
            for (xPos in floatArrayOf(-6.8f, 0f, 6.8f)) {
                drawBox(xPos, 6.9f, -1f, 0.25f, 0.25f, 18f, 0.09f, 0.11f, 0.14f, metal = 0.7f, rough = 0.45f)
            }
        }

        // --- 2. Concrete Pillars with Hazard Bases & Glowing Vertical LED Bars (both upright & reflected!) ---
        val pillarCols = listOf(
            -5.6f to -6.7f,
            0.2f to -6.9f,
            -10.6f to -2.2f,
            10.6f to -2.2f
        )
        pillarCols.forEachIndexed { idx, (px, pz) ->
            drawBox(px, 3.5f, pz, 0.75f, 7.0f, 0.75f, 0.14f, 0.16f, 0.19f, metal = 0.1f, rough = 0.85f)
            // Yellow-black hazard bumper at bottom
            drawBox(px, 0.55f, pz, 0.80f, 1.1f, 0.80f, 0.9f, 0.85f, 0.3f, metal = 0.1f, rough = 0.6f, texId = hazardTex)
            // Glowing vertical tube on front face of pillar (alternating warm orange & cyan like reference)
            val isWarm = idx % 2 == 0
            val lr = if (isWarm) 1.0f else 0.18f
            val lg = if (isWarm) 0.48f else 0.78f
            val lb = if (isWarm) 0.15f else 1.0f
            val tubeZ = if (pz < -5f) pz + 0.40f else pz
            val tubeX = if (pz < -5f) px else if (px < 0f) px + 0.40f else px - 0.40f
            drawBox(tubeX, 2.75f, tubeZ, 0.08f, 3.4f, 0.08f, lr, lg, lb, metal = 0f, rough = 0.2f, er = lr * 1.9f, eg = lg * 1.9f, eb = lb * 1.9f)
        }

        // --- 3. Overhead Industrial Pendant Spotlights ---
        val lampPos = listOf(-3.4f to -1.8f, 0f to 0f, 3.6f to -1.8f, -3.6f to 2.8f, 3.6f to 2.8f)
        for ((lx, lz) in lampPos) {
            if (!mirrorFlipY) {
                drawCyl(lx, 6.2f, lz, 0.04f, 1.1f, 0.04f, 0f, 0f, 0.08f, 0.09f, 0.11f, metal = 0.8f, rough = 0.4f)
                drawCyl(lx, 5.55f, lz, 0.42f, 0.28f, 0.42f, 0f, 0f, 0.12f, 0.14f, 0.18f, metal = 0.75f, rough = 0.35f)
            }
            // Bright emissive bulb inside pendant (reflected on wet floor!)
            drawCyl(lx, 5.42f, lz, 0.24f, 0.08f, 0.24f, 0f, 0f, 1f, 0.96f, 0.88f, er = 2.1f, eg = 1.95f, eb = 1.75f)
        }

        // --- 4. Right-Rear Bay: Twin Rolling Garage Doors & Upper Industrial Windows ---
        drawBox(4.3f, 2.0f, -7.45f, 4.4f, 4.0f, 0.15f, 0.42f, 0.45f, 0.50f, metal = 0.65f, rough = 0.48f, texId = rollingDoorTex)
        drawBox(8.9f, 2.0f, -7.45f, 3.8f, 4.0f, 0.15f, 0.42f, 0.45f, 0.50f, metal = 0.65f, rough = 0.48f, texId = rollingDoorTex)
        // Upper twilight glass windows above rolling doors
        drawBox(4.3f, 5.35f, -7.42f, 4.3f, 1.65f, 0.12f, 0.3f, 0.4f, 0.6f, er = 0.38f, eg = 0.50f, eb = 0.78f, texId = windowNightTex, emTexId = windowNightTex)
        drawBox(8.9f, 5.35f, -7.42f, 3.7f, 1.65f, 0.12f, 0.3f, 0.4f, 0.6f, er = 0.38f, eg = 0.50f, eb = 0.78f, texId = windowNightTex, emTexId = windowNightTex)

        // --- 5. Left-Rear Bay: Blue 2-Post Hydraulic Car Lift ---
        // Left & right lift posts
        drawBox(-4.35f, 2.2f, -5.0f, 0.28f, 4.4f, 0.32f, 0.12f, 0.42f, 0.88f, metal = 0.55f, rough = 0.38f)
        drawBox(-2.05f, 2.2f, -5.4f, 0.28f, 4.4f, 0.32f, 0.12f, 0.42f, 0.88f, metal = 0.55f, rough = 0.38f)
        // Top crossbeam
        drawBox(-3.2f, 4.3f, -5.2f, 2.6f, 0.22f, 0.28f, 0.10f, 0.36f, 0.78f, metal = 0.55f, rough = 0.40f)
        // Hydraulic lift arms with yellow rubber pads
        drawBox(-3.8f, 0.45f, -4.65f, 0.9f, 0.10f, 0.14f, 0.14f, 0.46f, 0.90f, metal = 0.5f, rough = 0.4f)
        drawBox(-2.55f, 0.45f, -4.95f, 0.9f, 0.10f, 0.14f, 0.14f, 0.46f, 0.90f, metal = 0.5f, rough = 0.4f)

        // --- 6. Left Wall: Workbench, Red Tool Chest & Tool Pegboard ---
        drawBox(-8.6f, 0.55f, -6.95f, 3.6f, 1.1f, 0.95f, 0.15f, 0.17f, 0.21f, metal = 0.5f, rough = 0.5f)
        drawBox(-8.6f, 1.14f, -6.95f, 3.7f, 0.08f, 1.02f, 0.45f, 0.48f, 0.52f, metal = 0.75f, rough = 0.35f)
        // Red rolling tool cabinet next to workbench
        drawBox(-6.3f, 0.70f, -6.9f, 1.3f, 1.4f, 0.85f, 0.78f, 0.12f, 0.14f, metal = 0.45f, rough = 0.35f)
        // Pegboard tool rack on back-left wall
        drawBox(-8.4f, 2.35f, -7.45f, 3.4f, 1.65f, 0.10f, 0.25f, 0.28f, 0.32f, metal = 0.4f, rough = 0.55f, texId = toolBoardTex)
        // Warm under-cabinet workshop light strip
        drawBox(-8.4f, 3.30f, -7.35f, 3.2f, 0.07f, 0.09f, 1f, 0.9f, 0.75f, er = 1.6f, eg = 1.35f, eb = 1.0f)

        // --- 7. Center-Rear: Neon Workshop Signs & Tire Rack ---
        drawBox(-2.1f, 3.65f, -7.45f, 2.2f, 0.95f, 0.08f, 0.2f, 0.2f, 0.2f, er = 1.35f, eg = 0.65f, eb = 0.45f, texId = neonSignTex1, emTexId = neonSignTex1)
        drawBox(0.95f, 3.65f, -7.45f, 2.2f, 0.95f, 0.08f, 0.2f, 0.2f, 0.2f, er = 0.45f, eg = 1.15f, eb = 1.45f, texId = neonSignTex2, emTexId = neonSignTex2)

        // Wall-mounted tire rack & stacked rubber racing tires
        drawBox(-0.6f, 2.05f, -7.20f, 3.0f, 0.08f, 0.85f, 0.22f, 0.24f, 0.28f, metal = 0.65f, rough = 0.45f)
        for (i in 0 until 6) {
            val tx = -1.75f + i * 0.46f
            drawCyl(tx, 2.48f, -7.12f, 0.36f, 0.34f, 0.36f, 0f, 90f, 0.05f, 0.055f, 0.06f, metal = 0.04f, rough = 0.88f)
        }

        // Oil drums on left-mid & right-rear
        drawCyl(-6.9f, 0.55f, -5.5f, 0.34f, 1.1f, 0.34f, 0f, 0f, 0.14f, 0.18f, 0.22f, metal = 0.5f, rough = 0.5f)
        drawCyl(9.8f, 0.55f, -5.6f, 0.34f, 1.1f, 0.34f, 0f, 0f, 0.68f, 0.16f, 0.14f, metal = 0.45f, rough = 0.45f)
    }

    private fun buildFloorVao(): Int {
        val s = 16f
        val uvScale = 6f
        val data = floatArrayOf(
            -s, 0f, -s, 0f, 1f, 0f, 0f, 0f,
            -s, 0f, s, 0f, 1f, 0f, 0f, uvScale,
            s, 0f, s, 0f, 1f, 0f, uvScale, uvScale,
            -s, 0f, -s, 0f, 1f, 0f, 0f, 0f,
            s, 0f, s, 0f, 1f, 0f, uvScale, uvScale,
            s, 0f, -s, 0f, 1f, 0f, uvScale, 0f
        )
        return uploadPosNorUv(data)
    }

    private fun buildUnitBoxVao(): Int {
        val v = floatArrayOf(
            // +Z
            -0.5f,-0.5f, 0.5f, 0f,0f,1f, 0f,1f,  0.5f,-0.5f, 0.5f, 0f,0f,1f, 1f,1f,  0.5f, 0.5f, 0.5f, 0f,0f,1f, 1f,0f,
            -0.5f,-0.5f, 0.5f, 0f,0f,1f, 0f,1f,  0.5f, 0.5f, 0.5f, 0f,0f,1f, 1f,0f, -0.5f, 0.5f, 0.5f, 0f,0f,1f, 0f,0f,
            // -Z
             0.5f,-0.5f,-0.5f, 0f,0f,-1f, 0f,1f, -0.5f,-0.5f,-0.5f, 0f,0f,-1f, 1f,1f, -0.5f, 0.5f,-0.5f, 0f,0f,-1f, 1f,0f,
             0.5f,-0.5f,-0.5f, 0f,0f,-1f, 0f,1f, -0.5f, 0.5f,-0.5f, 0f,0f,-1f, 1f,0f,  0.5f, 0.5f,-0.5f, 0f,0f,-1f, 0f,0f,
            // -X
            -0.5f,-0.5f,-0.5f, -1f,0f,0f, 0f,1f, -0.5f,-0.5f, 0.5f, -1f,0f,0f, 1f,1f, -0.5f, 0.5f, 0.5f, -1f,0f,0f, 1f,0f,
            -0.5f,-0.5f,-0.5f, -1f,0f,0f, 0f,1f, -0.5f, 0.5f, 0.5f, -1f,0f,0f, 1f,0f, -0.5f, 0.5f,-0.5f, -1f,0f,0f, 0f,0f,
            // +X
             0.5f,-0.5f, 0.5f, 1f,0f,0f, 0f,1f,  0.5f,-0.5f,-0.5f, 1f,0f,0f, 1f,1f,  0.5f, 0.5f,-0.5f, 1f,0f,0f, 1f,0f,
             0.5f,-0.5f, 0.5f, 1f,0f,0f, 0f,1f,  0.5f, 0.5f,-0.5f, 1f,0f,0f, 1f,0f,  0.5f, 0.5f, 0.5f, 1f,0f,0f, 0f,0f,
            // +Y
            -0.5f, 0.5f, 0.5f, 0f,1f,0f, 0f,1f,  0.5f, 0.5f, 0.5f, 0f,1f,0f, 1f,1f,  0.5f, 0.5f,-0.5f, 0f,1f,0f, 1f,0f,
            -0.5f, 0.5f, 0.5f, 0f,1f,0f, 0f,1f,  0.5f, 0.5f,-0.5f, 0f,1f,0f, 1f,0f, -0.5f, 0.5f,-0.5f, 0f,1f,0f, 0f,0f,
            // -Y
            -0.5f,-0.5f,-0.5f, 0f,-1f,0f, 0f,1f,  0.5f,-0.5f,-0.5f, 0f,-1f,0f, 1f,1f,  0.5f,-0.5f, 0.5f, 0f,-1f,0f, 1f,0f,
            -0.5f,-0.5f,-0.5f, 0f,-1f,0f, 0f,1f,  0.5f,-0.5f, 0.5f, 0f,-1f,0f, 1f,0f, -0.5f,-0.5f, 0.5f, 0f,-1f,0f, 0f,0f
        )
        return uploadPosNorUv(v)
    }

    private fun buildCylinderVao(segs: Int): Pair<Int, Int> {
        val list = ArrayList<Float>(segs * 12 * 8)
        fun v(x: Float, y: Float, z: Float, nx: Float, ny: Float, nz: Float, u: Float, w: Float) {
            list.add(x); list.add(y); list.add(z)
            list.add(nx); list.add(ny); list.add(nz)
            list.add(u); list.add(w)
        }
        for (i in 0 until segs) {
            val a0 = (2.0 * PI * i / segs).toFloat()
            val a1 = (2.0 * PI * (i + 1) / segs).toFloat()
            val c0 = cos(a0); val s0 = sin(a0)
            val c1 = cos(a1); val s1 = sin(a1)
            // Side wall
            v(c0, -0.5f, s0, c0, 0f, s0, i.toFloat() / segs, 1f)
            v(c1, -0.5f, s1, c1, 0f, s1, (i + 1).toFloat() / segs, 1f)
            v(c1, 0.5f, s1, c1, 0f, s1, (i + 1).toFloat() / segs, 0f)
            v(c0, -0.5f, s0, c0, 0f, s0, i.toFloat() / segs, 1f)
            v(c1, 0.5f, s1, c1, 0f, s1, (i + 1).toFloat() / segs, 0f)
            v(c0, 0.5f, s0, c0, 0f, s0, i.toFloat() / segs, 0f)
            // Top cap
            v(0f, 0.5f, 0f, 0f, 1f, 0f, 0.5f, 0.5f)
            v(c0, 0.5f, s0, 0f, 1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
            v(c1, 0.5f, s1, 0f, 1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
            // Bottom cap
            v(0f, -0.5f, 0f, 0f, -1f, 0f, 0.5f, 0.5f)
            v(c1, -0.5f, s1, 0f, -1f, 0f, 0.5f + c1 * 0.5f, 0.5f + s1 * 0.5f)
            v(c0, -0.5f, s0, 0f, -1f, 0f, 0.5f + c0 * 0.5f, 0.5f + s0 * 0.5f)
        }
        return uploadPosNorUv(list.toFloatArray()) to (list.size / 8)
    }

    private fun uploadPosNorUv(data: FloatArray): Int {
        val vaos = IntArray(1)
        val vbos = IntArray(1)
        GLES30.glGenVertexArrays(1, vaos, 0)
        GLES30.glGenBuffers(1, vbos, 0)
        GLES30.glBindVertexArray(vaos[0])
        GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
        GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, data.size * 4, GlUtils.createFloatBuffer(data), GLES30.GL_STATIC_DRAW)
        GLES30.glEnableVertexAttribArray(0)
        GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, 32, 0)
        GLES30.glEnableVertexAttribArray(1)
        GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, 32, 12)
        GLES30.glEnableVertexAttribArray(2)
        GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, 32, 24)
        GLES30.glBindVertexArray(0)
        return vaos[0]
    }

    /**
     * Dark concrete texture with alpha encoding puddle wetness:
     * Lower alpha = glossier wet puddle allowing sharper planar reflections.
     */
    private fun createWetConcreteBitmap(): Bitmap {
        val sz = 256
        val bmp = Bitmap.createBitmap(sz, sz, Bitmap.Config.ARGB_8888)
        val rng = Random(42)
        val pixels = IntArray(sz * sz)
        for (y in 0 until sz) {
            for (x in 0 until sz) {
                val nx = x / sz.toFloat() * 2f * PI.toFloat()
                val ny = y / sz.toFloat() * 2f * PI.toFloat()
                val puddle = (sin(nx * 2f + 0.4f) * cos(ny * 2f - 0.8f) + sin(nx * 3f - ny * 2f) * 0.5f) * 0.5f + 0.5f
                val wet = ((puddle - 0.35f) / 0.45f).coerceIn(0f, 1f)
                val grain = (rng.nextFloat() - 0.5f) * 14f
                val seam = if (x % 128 < 2 || y % 128 < 2) -10f else 0f
                val base = (30f - wet * 10f + grain + seam).toInt().coerceIn(10, 56)
                // Alpha encodes dryness: wet puddle = low alpha (more reflection), dry = higher alpha
                val alpha = (230 - wet * 115).toInt().coerceIn(105, 238)
                pixels[y * sz + x] = Color.argb(alpha, base, base + 2, base + 5)
            }
        }
        bmp.setPixels(pixels, 0, sz, 0, 0, sz, sz)
        return bmp
    }

    private fun createRollingDoorBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(128, 256, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(68, 72, 80))
        val p = Paint()
        for (y in 0 until 256 step 12) {
            p.color = Color.rgb(44, 48, 54)
            c.drawRect(0f, y.toFloat(), 128f, (y + 3).toFloat(), p)
            p.color = Color.rgb(92, 97, 108)
            c.drawRect(0f, (y + 3).toFloat(), 128f, (y + 5).toFloat(), p)
        }
        return bmp
    }

    private fun createIndustrialWindowBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(256, 128, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        val bgPaint = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, 128f, Color.rgb(34, 48, 82), Color.rgb(72, 92, 134), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, 256f, 128f, bgPaint)
        // Subtle distant skyline silhouettes
        val skyPaint = Paint().apply { color = Color.rgb(18, 24, 38) }
        c.drawRect(18f, 70f, 52f, 128f, skyPaint)
        c.drawRect(60f, 48f, 94f, 128f, skyPaint)
        c.drawRect(120f, 60f, 165f, 128f, skyPaint)
        c.drawRect(180f, 52f, 224f, 128f, skyPaint)
        // Steel window mullion grid
        val frame = Paint().apply { color = Color.rgb(22, 26, 32); strokeWidth = 8f }
        c.drawRect(0f, 0f, 256f, 8f, frame)
        c.drawRect(0f, 120f, 256f, 128f, frame)
        c.drawLine(0f, 64f, 256f, 64f, frame)
        for (x in 0..256 step 64) c.drawLine(x.toFloat(), 0f, x.toFloat(), 128f, frame)
        return bmp
    }

    private fun createNeonSignBitmap(text: String, hexMain: String, hexCore: String): Bitmap {
        val bmp = Bitmap.createBitmap(256, 96, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(18, 20, 26))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = 54f
            isFakeBoldText = true
            color = Color.parseColor(hexMain)
            setShadowLayer(12f, 0f, 0f, Color.parseColor(hexMain))
        }
        c.drawText(text, 128f, 66f, p)
        p.color = Color.parseColor(hexCore)
        p.setShadowLayer(0f, 0f, 0f, Color.TRANSPARENT)
        p.textSize = 52f
        c.drawText(text, 128f, 65f, p)
        return bmp
    }

    private fun createToolPegboardBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(256, 128, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(42, 46, 54))
        val hole = Paint().apply { color = Color.rgb(24, 26, 30) }
        for (y in 8 until 124 step 14) {
            for (x in 8 until 250 step 14) {
                c.drawCircle(x.toFloat(), y.toFloat(), 1.6f, hole)
            }
        }
        val tool = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(175, 185, 198); strokeWidth = 6f; strokeCap = Paint.Cap.ROUND }
        for (i in 0 until 7) {
            val x = 26f + i * 32f
            c.drawLine(x, 20f, x, 54f + (i % 3) * 14f, tool)
        }
        val handle = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(220, 44, 48); strokeWidth = 8f; strokeCap = Paint.Cap.ROUND }
        for (i in 0 until 5) {
            val x = 40f + i * 42f
            c.drawLine(x, 82f, x, 108f, handle)
        }
        return bmp
    }

    private fun createHazardStripeBitmap(): Bitmap {
        val bmp = Bitmap.createBitmap(128, 64, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(215, 165, 24))
        val p = Paint().apply { color = Color.rgb(22, 24, 28); strokeWidth = 20f }
        for (x in -64..192 step 44) {
            c.drawLine(x.toFloat(), 0f, (x + 64).toFloat(), 64f, p)
        }
        return bmp
    }
}
