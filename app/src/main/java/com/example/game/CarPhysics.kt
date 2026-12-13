package com.example.game

import com.example.data.CarMeta
import com.example.data.EffectiveStats
import com.example.data.GameConfig
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin
import kotlin.math.tan

data class CarInput(
    var steer: Float = 0f,
    var throttle: Float = 0f,
    var brake: Float = 0f,
    var nitro: Boolean = false,
    var handbrake: Boolean = false,
    var shiftUp: Boolean = false,
    var shiftDown: Boolean = false,
    var launchHold: Boolean = false
)

/**
 * Full dynamic chassis + 4-wheel kinematic & suspension state.
 * Wheel indices: 0 = FL, 1 = FR, 2 = RL, 3 = RR
 */
class CarState(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
    var yaw: Float = 0f,
    var vf: Float = 0f,
    var vl: Float = 0f,
    var yawRate: Float = 0f,
    var vy: Float = 0f,
    var lastVy: Float = 0f,
    var air: Boolean = false,
    var steer: Float = 0f,
    var gear: Int = 1,
    var rpm: Float = 0f,
    var shiftT: Float = 0f,
    var nitro: Float = 0.5f,
    var nitroOn: Boolean = false,
    var drifting: Boolean = false,
    var driftT: Float = 0f,
    var driftScore: Float = 0f,
    var pitch: Float = 0f,
    var roll: Float = 0f,
    var surf: Int = 1,
    var braking: Boolean = false,
    var handbrakeOn: Boolean = false,
    var limiter: Boolean = false,
    var impact: Float = 0f,
    var hit: Float = 0f,
    var landed: Float = 0f,
    var dist: Float = 0f,
    var cond: Float = 100f,
    var slip: Float = 0f,
    var shifted: Int = 0,
    var reverse: Boolean = false,
    var throttle: Float = 0f,
    // Wheel kinematics & dynamic suspension state
    val wheelSpin: FloatArray = FloatArray(4),
    val wheelGroundOffset: FloatArray = FloatArray(4),
    val wheelCompression: FloatArray = FloatArray(4),
    var wheelSteerLeft: Float = 0f,
    var wheelSteerRight: Float = 0f,
    var bodyPitchDyn: Float = 0f,
    var bodyRollDyn: Float = 0f,
    var bodyHeaveDyn: Float = 0f
)

class CarPhysics(
    val stats: EffectiveStats,
    val meta: CarMeta,
    var autoTransmission: Boolean = true,
    private val offroadMulCfg: Float = 0.62f
) {
    private val wFL = meta.wheels["FL"]!!
    private val wFR = meta.wheels["FR"]!!
    private val wRL = meta.wheels["RL"]!!
    private val wRR = meta.wheels["RR"]!!

    private val wheelRadii = floatArrayOf(
        wFL.radius.coerceAtLeast(0.18f),
        wFR.radius.coerceAtLeast(0.18f),
        wRL.radius.coerceAtLeast(0.18f),
        wRR.radius.coerceAtLeast(0.18f)
    )
    private val wheelLocalX = floatArrayOf(wFL.pos[0], wFR.pos[0], wRL.pos[0], wRR.pos[0])
    private val wheelLocalZ = floatArrayOf(wFL.pos[2], wFR.pos[2], wRL.pos[2], wRR.pos[2])

    val wb: Float = abs(wFL.pos[2] - wRL.pos[2]).coerceAtLeast(1.0f)
    val tr: Float = abs(wFL.pos[0] - wFR.pos[0]).coerceAtLeast(0.8f)
    val hl: Float = meta.length / 2f
    val hw: Float = meta.width / 2f

    private val gearRatio = floatArrayOf(0.19f, 0.33f, 0.48f, 0.65f, 0.82f, 1.0f)
    private val gearBoost = floatArrayOf(2.0f, 1.55f, 1.2f, 0.98f, 0.82f, 0.7f)

    // Smoothed suspension & acceleration internals
    private var prevVf = 0f
    private var longAccelSmooth = 0f
    private var latAccelSmooth = 0f
    private var heaveVel = 0f
    private var absPulseT = 0f
    private var stopDelayT = 0f

    val s = CarState(
        nitro = 0.5f * stats.nosCap,
        cond = stats.cond
    )

    val speed: Float get() = abs(s.vf)

    fun gearMax(g: Int): Float = stats.top * gearRatio[(g - 1).coerceIn(0, 5)]

    fun place(x: Float, z: Float, yaw: Float, grid: SurfaceGrid?) {
        s.x = x; s.z = z; s.yaw = yaw
        s.vf = 0f; s.vl = 0f; s.yawRate = 0f; s.vy = 0f; s.lastVy = 0f
        s.y = grid?.heightAt(x, z) ?: 0f
        s.air = false; s.gear = 1; s.pitch = 0f; s.roll = 0f
        s.reverse = false; s.braking = false; s.handbrakeOn = false
        s.bodyPitchDyn = 0f; s.bodyRollDyn = 0f; s.bodyHeaveDyn = 0f
        s.wheelSteerLeft = 0f; s.wheelSteerRight = 0f
        s.wheelGroundOffset.fill(0f)
        s.wheelCompression.fill(0f)
        prevVf = 0f
        longAccelSmooth = 0f
        latAccelSmooth = 0f
        heaveVel = 0f
        stopDelayT = 0f
    }

    fun step(dt: Float, inp: CarInput, grid: SurfaceGrid, wet: Float) {
        val safeDt = dt.coerceAtLeast(1e-4f)
        s.hit = 0f
        s.landed = 0f
        s.shifted = 0

        val sc = grid.clsAt(s.x, s.z)
        s.surf = sc
        val offroad = sc != 1
        val offMul = if (offroad) offroadMulCfg else 1f
        val surfGrip = (if (offroad) 0.7f else 1f - 0.2f * wet) * (if (s.air) 0.05f else 1f)

        val tgt = inp.steer.coerceIn(-1f, 1f)
        val rate = if (abs(tgt) > abs(s.steer)) 5.8f else 9.5f
        s.steer += (tgt - s.steer).coerceIn(-rate * dt, rate * dt)

        // Starting-grid launch hold during countdown: keep car locked in place (no rolling backwards!),
        // allow steering rack preview and engine revving with throttle.
        if (inp.launchHold) {
            s.vf = 0f
            s.vl = 0f
            s.yawRate = 0f
            s.reverse = false
            s.gear = 1
            s.nitroOn = false
            s.drifting = false
            s.braking = true
            s.handbrakeOn = true
            s.limiter = false
            s.slip = 0f
            stopDelayT = 0f

            suspension(grid, dt, inp)
            val maxSteerIdle = 0.58f * (0.84f + 0.26f * stats.hnd)
            updateWheelKinematics(dt, maxSteerIdle, inp)

            val rpmTarget = 0.16f + inp.throttle.coerceIn(0f, 1f) * 0.68f
            s.rpm += (rpmTarget - s.rpm) * min(1f, dt * 12f)
            s.throttle = inp.throttle
            return
        }

        val v = s.vf
        val av = abs(v)

        // Transmission
        if (s.shiftT > 0f) s.shiftT -= dt
        if (s.gear < 1) s.gear = 1
        if (autoTransmission) {
            if (av > gearMax(s.gear) * 0.94f && s.gear < 6 && s.shiftT <= 0f && inp.throttle > 0.2f) {
                s.gear++; s.shiftT = 0.14f; s.shifted = 1
            } else if (s.gear > 1 && av < gearMax(s.gear - 1) * 0.62f && s.shiftT <= 0f) {
                s.gear--; s.shifted = -1
            }
        } else {
            if (inp.shiftUp && s.gear < 6 && s.shiftT <= 0f) {
                s.gear++; s.shiftT = 0.14f; s.shifted = 1
            }
            if (inp.shiftDown && s.gear > 1) {
                s.gear--; s.shifted = -1
            }
        }

        // Longitudinal force
        val boost = inp.nitro && s.nitro > 0.01f && av > 2f && !s.air && inp.throttle > 0f
        s.nitroOn = boost
        val nosMul = if (boost) 1.28f else 1f
        val gm = gearMax(s.gear) * nosMul * (if (offroad) offMul + 0.25f else 1f)
        var a = 0f
        s.reverse = false

        if (v > 0.6f) {
            stopDelayT = 0.22f
        } else if (inp.brake <= 0f) {
            stopDelayT = 0f
        }

        if (!s.air) {
            if (inp.throttle > 0f && s.shiftT <= 0f) {
                if (v >= -0.5f) {
                    val r = max(0f, 1f - (max(v, 0f) / gm).pow(2.2f))
                    a = stats.acc * gearBoost[s.gear - 1] * inp.throttle * r * (if (boost) 1.9f * stats.nos else 1f)
                    s.limiter = v > gm * 0.995f
                } else {
                    a = 30f
                }
            } else {
                s.limiter = false
                if (inp.throttle <= 0f && inp.brake <= 0f) {
                    a = (if (v > 0f) -1f else 1f) * min(av / safeDt, 1.8f + 0.0012f * v * v)
                }
            }

            s.braking = false
            if (inp.brake > 0f) {
                if (v > 0.8f) {
                    a -= 34f * inp.brake
                    s.braking = true
                } else if (inp.throttle <= 0f) {
                    if (stopDelayT > 0f && v >= -0.1f) {
                        stopDelayT = max(0f, stopDelayT - dt)
                        a = -v / safeDt
                        s.braking = true
                    } else {
                        a = -11f * inp.brake * (1f - max(0f, -v) / 15f)
                        s.reverse = true
                        s.gear = 1
                        if (v > -0.8f && v < 0.8f) s.braking = false
                    }
                } else if (v > 0f && v <= 0.8f) {
                    a -= 34f * inp.brake
                }
            }
            s.handbrakeOn = inp.handbrake
            if (inp.handbrake && av > 1f) a -= 7f * sign(v)
            a -= 0.0021f * v * av + (if (offroad) 0.22f * v else 0f)
        } else {
            s.handbrakeOn = false
        }

        if (boost) {
            s.nitro = max(0f, s.nitro - dt * 0.2f / max(0.6f, stats.nosCap))
        }
        s.vf += a * dt
        if (abs(s.vf) < 0.04f && inp.throttle <= 0f && inp.brake <= 0f) s.vf = 0f
        if (inp.handbrake && abs(s.vf) < 0.4f && inp.throttle <= 0f) s.vf = 0f
        if (s.vf < -16f) s.vf = -16f

        // Dynamic speed-sensitive steering angle (sharp at low speed, stable at high speed)
        val spdNorm = ((av - 6f) / 58f).coerceIn(0f, 1f)
        val smoothSpd = spdNorm * spdNorm * (3f - 2f * spdNorm)
        val maxSteer = (0.58f * (1f - smoothSpd) + 0.105f * smoothSpd) * (0.84f + 0.26f * stats.hnd) * (if (boost) 0.9f else 1f)
        var yrTarget = -(s.vf / wb) * tan(maxSteer * s.steer)
        val hb = inp.handbrake && av > 9f
        if (hb) yrTarget *= 1.3f
        if (s.air) yrTarget *= 0.15f
        val yrResp = (if (hb) 7f else 13f) * (0.5f + 0.5f * surfGrip)
        s.yawRate += (yrTarget - s.yawRate) * min(1f, dt * yrResp)
        val dpsi = s.yawRate * dt
        s.yaw += dpsi

        val c = cos(dpsi)
        val sn = sin(dpsi)
        val vf2 = s.vf * c + s.vl * sn
        val vl2 = -s.vf * sn + s.vl * c
        s.vf = vf2
        s.vl = vl2

        // Lateral grip
        var gripRate = 10.5f * stats.grip * surfGrip
        if (hb) gripRate *= 0.14f
        gripRate /= (1f + (abs(s.vl) / 11f).pow(2f))
        val vlBefore = s.vl
        s.vl *= exp(-gripRate * dt)
        val scrub = abs(vlBefore - s.vl)
        s.vf -= sign(s.vf) * min(abs(s.vf), scrub * 0.10f)
        s.slip = if (av > 3f) min(1.5f, abs(s.vl) / max(av, 8f)) else 0f

        // Drift
        val drifting = av > 11f && abs(s.vl) / av > 0.2f && !s.air
        if (drifting) {
            s.driftT += dt
            s.driftScore += dt * av * 0.9f
            s.nitro = min(stats.nosCap, s.nitro + dt * 0.09f * stats.nosCap * min(1.5f, av / 40f))
        } else if (s.driftT > 0f) {
            s.driftT = max(0f, s.driftT - dt * 3f)
        }
        s.drifting = drifting

        // Integrate position
        val fx = sin(s.yaw); val fz = cos(s.yaw)
        val lx = cos(s.yaw); val lz = -sin(s.yaw)
        val vx = fx * s.vf + lx * s.vl
        val vz = fz * s.vf + lz * s.vl
        s.x += vx * dt
        s.z += vz * dt
        s.dist += hypot(vx, vz) * dt

        collide(grid)
        suspension(grid, dt, inp)

        // Wheel kinematics: visual steering rack (Ackermann + dynamic speed limit + drift counter-steer)
        updateWheelKinematics(dt, maxSteer, inp)

        // RPM
        val ratio = min(1.05f, av / max(1f, gearMax(s.gear)))
        var rpmT = 0.16f + 0.84f * ratio
        if (s.shiftT > 0f) rpmT *= 0.72f
        if (av < 4f) rpmT = max(rpmT, 0.16f + inp.throttle * 0.55f)
        if (s.limiter && inp.throttle > 0f) {
            rpmT = 0.98f + 0.03f * sin((System.nanoTime() / 1_000_000.0 * 0.08).toFloat())
        }
        s.rpm += (rpmT - s.rpm) * min(1f, dt * 12f)
        s.throttle = inp.throttle
    }

    private fun updateWheelKinematics(dt: Float, maxSteer: Float, inp: CarInput) {
        val av = abs(s.vf)

        // 1. Dynamic steering angle + drift counter-steer
        // Base rack angle from player steering input (reversed sign because +Y rotates +Z toward +X = Left)
        var rackCenterAngle = -s.steer * min(0.56f, maxSteer * 1.15f)
        // Velocity slip angle in local frame: +vl = sliding left (+X), so front wheels counter-steer toward +X (+yaw)
        if (av > 6f && abs(s.vl) > 1.2f && !s.air) {
            val slipBeta = atan2(s.vl, max(6f, av))
            val driftBlend = ((abs(s.vl) / max(8f, av) - 0.10f) / 0.25f).coerceIn(0f, 1f)
            val counterAngle = (slipBeta * 0.82f).coerceIn(-0.56f, 0.56f)
            rackCenterAngle = rackCenterAngle * (1f - driftBlend * 0.65f) + counterAngle * driftBlend
            rackCenterAngle = rackCenterAngle.coerceIn(-0.58f, 0.58f)
        }

        // Ackermann steering geometry: inside wheel turns sharper than outside wheel
        val ackermannBoost = 1.12f
        val ackermannReduce = 0.88f
        val targetLeft = if (rackCenterAngle > 0f) rackCenterAngle * ackermannBoost else rackCenterAngle * ackermannReduce
        val targetRight = if (rackCenterAngle < 0f) rackCenterAngle * ackermannBoost else rackCenterAngle * ackermannReduce
        val rackRate = min(1f, dt * 15f)
        s.wheelSteerLeft += (targetLeft - s.wheelSteerLeft) * rackRate
        s.wheelSteerRight += (targetRight - s.wheelSteerRight) * rackRate

        // 2. Per-wheel rolling spin: omega = linearSpeed / radius
        absPulseT += dt * 28f
        val yawTangential = s.yawRate * (tr * 0.5f)
        for (i in 0 until 4) {
            val isRear = i >= 2
            val isLeft = (i == 0 || i == 2)
            // Outer wheel travels slightly faster in corners than inner wheel
            val cornerDiff = if (isLeft) -yawTangential else yawTangential
            var wheelLinVel = s.vf + cornerDiff

            if (isRear && s.handbrakeOn && av > 2f && !s.air) {
                // Rear wheels lock under handbrake
                wheelLinVel = 0f
            } else if (s.braking && av > 3f && !s.air) {
                // Subtle ABS pulse while braking hard
                val absMod = 0.45f + 0.25f * sin(absPulseT + i)
                wheelLinVel *= absMod
            } else if (isRear && (s.nitroOn || (inp.throttle > 0.7f && av < 14f)) && !s.air) {
                // Realistic drive-wheel wheelspin under heavy torque/nitro
                wheelLinVel *= 1.18f
            }

            s.wheelSpin[i] = (s.wheelSpin[i] + (wheelLinVel / wheelRadii[i]) * dt) % (2.0 * Math.PI).toFloat()
        }
    }

    private fun collide(grid: SurfaceGrid) {
        val fx = sin(s.yaw); val fz = cos(s.yaw)
        val lx = cos(s.yaw); val lz = -sin(s.yaw)
        val pHL = hl * 0.92f
        val pHW = hw * 0.90f

        val ptsX = floatArrayOf(0f, 0f, pHW, -pHW, pHW, -pHW, pHW, -pHW)
        val ptsZ = floatArrayOf(pHL, -pHL, pHL, pHL, -pHL, -pHL, 0f, 0f)

        for (it in 0 until 4) {
            var nx = 0f
            var nz = 0f
            var n = 0
            for (i in 0 until 8) {
                val wx = s.x + lx * ptsX[i] + fx * ptsZ[i]
                val wz = s.z + lz * ptsX[i] + fz * ptsZ[i]
                if (grid.blocked(wx, wz)) {
                    val (nnx, nnz) = grid.normalAt(wx, wz)
                    nx += nnx; nz += nnz; n++
                }
            }
            if (n == 0) break
            var l = hypot(nx, nz)
            if (l < 1e-4f) {
                val sgn = if (s.vf == 0f) 1f else sign(s.vf)
                nx = -fx * sgn; nz = -fz * sgn; l = 1f
            }
            nx /= l; nz /= l
            s.x += nx * 0.35f
            s.z += nz * 0.35f

            var vx = fx * s.vf + lx * s.vl
            var vz = fz * s.vf + lz * s.vl
            val vn = vx * nx + vz * nz
            if (vn < 0f) {
                vx -= 1.18f * vn * nx
                vz -= 1.18f * vn * nz
                val tx = -nz; val tz = nx
                val vt = vx * tx + vz * tz
                vx -= vt * tx * 0.06f
                vz -= vt * tz * 0.06f
                s.vf = vx * fx + vz * fz
                s.vl = vx * lx + vz * lz
                s.vf *= 0.93f
                val imp = -vn
                s.hit = max(s.hit, imp)
                s.impact = imp
                if (imp > 5f) s.cond = max(0f, s.cond - imp * 0.2f)
                s.yawRate *= 0.6f
            }
        }
    }

    private fun suspension(grid: SurfaceGrid, dt: Float, inp: CarInput) {
        val safeDt = dt.coerceAtLeast(1e-4f)
        val fx = sin(s.yaw); val fz = cos(s.yaw)
        val lx = cos(s.yaw); val lz = -sin(s.yaw)

        val hW = FloatArray(4)
        for (i in 0 until 4) {
            val wx = s.x + lx * wheelLocalX[i] + fx * wheelLocalZ[i]
            val wz = s.z + lz * wheelLocalX[i] + fz * wheelLocalZ[i]
            hW[i] = grid.heightAt(wx, wz)
        }
        val hFL = hW[0]; val hFR = hW[1]; val hRL = hW[2]; val hRR = hW[3]
        val g = (hFL + hFR + hRL + hRR) * 0.25f

        val pitchT = -atan2((hFL + hFR) * 0.5f - (hRL + hRR) * 0.5f, wb)
        val rollT = atan2((hFL + hRL) * 0.5f - (hFR + hRR) * 0.5f, tr)

        // Longitudinal and lateral G forces for chassis nose-dive, squat, and body roll
        val instLongAccel = ((s.vf - prevVf) / safeDt).coerceIn(-45f, 45f)
        prevVf = s.vf
        longAccelSmooth += (instLongAccel - longAccelSmooth) * min(1f, dt * 8f)
        val instLatAccel = (s.vf * s.yawRate).coerceIn(-35f, 35f)
        latAccelSmooth += (instLatAccel - latAccelSmooth) * min(1f, dt * 8f)

        val isRigid = GameConfig.CARS[meta.id]?.rigid == true
        val suspMul = if (isRigid) 1.35f else 1.0f
        val targetDivePitch = (-longAccelSmooth * 0.0024f * suspMul).coerceIn(-0.055f, 0.055f)
        val targetBodyRoll = (latAccelSmooth * 0.0030f * suspMul).coerceIn(-0.075f, 0.075f)

        if (s.air) {
            s.vy -= 26f * dt
            s.y += s.vy * dt
            s.pitch += (-atan2(s.vy, max(8f, abs(s.vf))) - s.pitch) * min(1f, dt * 2.5f)
            s.roll += (0f - s.roll) * min(1f, dt * 2f)
            s.bodyPitchDyn += (0f - s.bodyPitchDyn) * min(1f, dt * 5f)
            s.bodyRollDyn += (0f - s.bodyRollDyn) * min(1f, dt * 5f)
            s.bodyHeaveDyn += (0.04f - s.bodyHeaveDyn) * min(1f, dt * 6f)
            for (i in 0 until 4) {
                s.wheelGroundOffset[i] += (-0.08f - s.wheelGroundOffset[i]) * min(1f, dt * 8f)
                s.wheelCompression[i] = 0f
            }
            if (s.y <= g) {
                s.landed = -s.vy
                s.y = g
                heaveVel = (s.vy * 0.12f).coerceIn(-1.2f, 0f)
                s.vy = 0f
                s.air = false
                if (s.landed > 9f) s.cond = max(0f, s.cond - (s.landed - 9f) * 0.5f)
            }
        } else {
            val need = (g - s.y) / safeDt
            if (need < -9f && abs(s.vf) > 7f) {
                s.air = true
                s.vy = max(0f, s.lastVy)
            } else {
                s.lastVy = s.lastVy * 0.6f + need * 0.4f
                s.y = g
            }
            s.pitch += (pitchT - s.pitch) * min(1f, dt * 10f)
            s.roll += (rollT - s.roll) * min(1f, dt * 10f)

            // Spring-damper vertical body heave (absorbs landing & speed bumps)
            val springF = -95f * s.bodyHeaveDyn - 14f * heaveVel
            heaveVel += springF * dt
            s.bodyHeaveDyn = (s.bodyHeaveDyn + heaveVel * dt).coerceIn(-0.14f, 0.12f)

            // Smooth dynamic chassis pitch (nose-dive / squat) & roll while tires stay on ground
            s.bodyPitchDyn += (targetDivePitch - s.bodyPitchDyn) * min(1f, dt * 10f)
            s.bodyRollDyn += (targetBodyRoll - s.bodyRollDyn) * min(1f, dt * 10f)

            // Per-wheel virtual raycast ground tracking relative to smoothed terrain plane at s.y
            for (i in 0 until 4) {
                val expectedY = s.y - sin(s.pitch) * wheelLocalZ[i] + sin(s.roll) * wheelLocalX[i]
                val deltaGround = (hW[i] - expectedY).coerceIn(-0.16f, 0.20f)
                s.wheelGroundOffset[i] += (deltaGround - s.wheelGroundOffset[i]) * min(1f, dt * 18f)

                // Compression metric for telemetry / subtle visual damping
                val bodyCornerY = s.bodyHeaveDyn - sin(s.bodyPitchDyn) * wheelLocalZ[i] + sin(s.bodyRollDyn) * wheelLocalX[i]
                val comp = ((s.wheelGroundOffset[i] - bodyCornerY) / 0.16f + 0.3f).coerceIn(0f, 1f)
                s.wheelCompression[i] = comp
            }
        }
    }
}
