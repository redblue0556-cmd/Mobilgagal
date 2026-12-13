package com.example.engine3d

import com.example.data.CarMeta
import com.example.game.CarState
import com.example.game.SurfaceGrid
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.tan
import kotlin.random.Random

class ChaseCam {
    var mode: Int = 0
    val names = listOf("Kejar", "Jauh", "Kap", "Bumper")

    private var yaw: Float = 0f
    private var posX: Float = 0f
    private var posY: Float = 2f
    private var posZ: Float = 0f
    private var lookX: Float = 0f
    private var lookY: Float = 1f
    private var lookZ: Float = 0f
    var fov: Float = 62f
        private set
    var shake: Float = 0f
    private var initialized = false

    val eyePos: FloatArray get() = floatArrayOf(posX, posY, posZ)
    val lookPos: FloatArray get() = floatArrayOf(lookX, lookY, lookZ)

    fun next(): String {
        mode = (mode + 1) % 4
        return names[mode]
    }

    fun reset(s: CarState) {
        initialized = false
        yaw = s.yaw
    }

    fun update(dt: Float, s: CarState, grid: SurfaceGrid, meta: CarMeta) {
        val sp = abs(s.vf)
        val a = min(1f, dt * (if (s.drifting) 2.2f else 4.5f))
        var d = s.yaw - yaw
        val twoPi = (2.0 * PI).toFloat()
        val pi = PI.toFloat()
        while (d > pi) d -= twoPi
        while (d < -pi) d += twoPi
        yaw += d * a

        val fx = sin(yaw)
        val fz = cos(yaw)

        val distBase: Float
        val hBase: Float
        when (mode) {
            1 -> { distBase = 9.6f; hBase = 3.5f }
            2 -> { distBase = 0f; hBase = 1.22f }
            3 -> { distBase = 0f; hBase = 0.62f }
            else -> { distBase = 6.4f; hBase = 2.35f }
        }

        if (mode >= 2) {
            val sx = sin(s.yaw)
            val sz = cos(s.yaw)
            val fwd = if (mode == 2) 0.15f else (meta.length / 2f - 0.2f)
            posX = s.x + sx * fwd
            posZ = s.z + sz * fwd
            posY = s.y + hBase
            lookX = posX + sx * 30f
            lookY = posY + tan(-s.pitch) * 30f * 0.5f
            lookZ = posZ + sz * 30f
            initialized = false
        } else {
            val dist = distBase + sp * 0.025f
            val h = hBase + sp * 0.004f
            val px = s.x - fx * dist
            val pz = s.z - fz * dist
            var py = s.y + h
            val g = grid.heightAt(px, pz) + 0.9f
            if (py < g) py = g

            if (!initialized) {
                posX = px; posY = py; posZ = pz
                initialized = true
            }
            val kXZ = min(1f, dt * 12f)
            val kY = min(1f, dt * 7f)
            posX += (px - posX) * kXZ
            posZ += (pz - posZ) * kXZ
            posY += (py - posY) * kY

            val la = 6f + sp * 0.12f
            lookX = s.x + fx * la
            lookY = s.y + 1.0f + if (mode == 1) 0.6f else 0.3f
            lookZ = s.z + fz * la
        }

        shake = max(shake - dt * 3f, 0f) + (if (s.nitroOn) 0.25f * dt * 6f else 0f) * 0.5f
        if (s.hit > 2f) shake = min(1.2f, shake + s.hit * 0.08f)
        if (shake > 0.01f) {
            val k = shake * 0.05f
            posX += (Random.nextFloat() - 0.5f) * k
            posY += (Random.nextFloat() - 0.5f) * k
        }

        val tf = 62f + min(1f, sp / 70f) * 14f + (if (s.nitroOn) 12f else 0f) + (if (mode >= 2) 6f else 0f)
        fov += (tf - fov) * min(1f, dt * 4f)
    }
}
