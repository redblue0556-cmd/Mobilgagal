package com.example.game

import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import java.util.concurrent.ConcurrentLinkedQueue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh
import kotlin.random.Random

/**
 * Real-time procedural PCM audio engine synthesizing:
 * - 5 car engine voices (v8, hyper, flat, diesel, turbine)
 * - Tire skid, braking squeal, wind rush, rain ambience, nitro roar
 * - One-shot SFX (shift, nitro start, impact, landing, countdown beep, UI clicks, lap, wrong way)
 * - Procedural synthwave menu & race sequencer music
 */
class AudioEngine {
    private data class EngineProfile(
        val f0Min: Float, val f0Max: Float,
        val lpMin: Float, val lpMax: Float,
        val saw: Float, val sub: Float, val harm: Float,
        val am: Float, val whine: Float, val noise: Float
    )

    private val profiles = mapOf(
        "v8" to EngineProfile(26f, 118f, 380f, 2600f, 0.55f, 0.7f, 0.25f, 0.35f, 0f, 0.05f),
        "hyper" to EngineProfile(46f, 255f, 700f, 5200f, 0.6f, 0.25f, 0.5f, 0.08f, 0.18f, 0.05f),
        "flat" to EngineProfile(38f, 200f, 600f, 4200f, 0.65f, 0.35f, 0.4f, 0.18f, 0.06f, 0.07f),
        "diesel" to EngineProfile(18f, 72f, 260f, 1500f, 0.5f, 0.9f, 0.15f, 0.6f, 0.03f, 0.1f),
        "turbine" to EngineProfile(70f, 380f, 900f, 6500f, 0.1f, 0f, 0f, 0f, 0.8f, 0.3f)
    )

    private class OneShot(
        val wave: Int, // 0=sine, 1=square, 2=saw, 3=triangle, 4=noise
        val fStart: Float,
        val fEnd: Float,
        val dur: Float,
        val gain: Float,
        var delay: Float = 0f,
        var age: Float = 0f,
        var phase: Float = 0f
    )

    private val sampleRate = 22050
    private val oneShots = ConcurrentLinkedQueue<OneShot>()

    @Volatile private var running = false
    @Volatile private var suspended = false
    private var thread: Thread? = null

    @Volatile var masterVol = 0.8f
    @Volatile var engineVol = 0.7f
    @Volatile var sfxVol = 0.8f
    @Volatile var musicVol = 0.4f

    @Volatile private var engineActive = false
    @Volatile private var engineType = "v8"
    @Volatile private var engRpm = 0.2f
    @Volatile private var engThrottle = 0.1f
    @Volatile private var engBoost = false

    @Volatile private var loopsActive = false
    @Volatile private var loopSlip = 0f
    @Volatile private var loopSpeed = 0f
    @Volatile private var loopBraking = false
    @Volatile private var loopSurf = 1
    @Volatile private var loopRain = 0f
    @Volatile private var loopNitro = false

    @Volatile private var musicMode: String? = null // null | "menu" | "race"

    private val scale = intArrayOf(0, 3, 5, 7, 10, 12, 15, 17)
    private val prog = intArrayOf(0, 0, 5, 3, 0, 0, 7, 5)

    fun start() {
        if (running) return
        running = true
        thread = Thread({ audioLoop() }, "CityRushAudio").apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun release() {
        running = false
        thread?.join(300)
        thread = null
    }

    fun setVolumes(master: Float, engine: Float, sfx: Float, music: Float) {
        masterVol = master.coerceIn(0f, 1f)
        engineVol = engine.coerceIn(0f, 1f)
        sfxVol = sfx.coerceIn(0f, 1f)
        musicVol = music.coerceIn(0f, 1f)
    }

    fun suspend() { suspended = true }
    fun resume() { suspended = false }

    fun startEngine(type: String) {
        engineType = type
        engineActive = true
    }

    fun stopEngine() {
        engineActive = false
    }

    fun updateEngine(rpm: Float, throttle: Float, boost: Boolean) {
        engRpm = rpm.coerceIn(0f, 1.1f)
        engThrottle = throttle.coerceIn(0f, 1f)
        engBoost = boost
    }

    fun startLoops() { loopsActive = true }
    fun stopLoops() {
        loopsActive = false
        loopSlip = 0f; loopSpeed = 0f; loopBraking = false; loopRain = 0f; loopNitro = false
    }

    fun updateLoops(slip: Float, speed: Float, braking: Boolean, surf: Int, rain: Float, nitro: Boolean) {
        loopSlip = slip
        loopSpeed = speed
        loopBraking = braking
        loopSurf = surf
        loopRain = rain
        loopNitro = nitro
    }

    fun startMusic(mode: String) { musicMode = mode }
    fun stopMusic() { musicMode = null }

    // SFX triggers
    fun sfxClick() { oneShots.add(OneShot(1, 880f, 880f, 0.05f, 0.14f)) }
    fun sfxOk() {
        oneShots.add(OneShot(3, 660f, 660f, 0.08f, 0.18f))
        oneShots.add(OneShot(3, 990f, 990f, 0.12f, 0.18f, delay = 0.07f))
    }
    fun sfxBuy() {
        oneShots.add(OneShot(3, 880f, 880f, 0.07f, 0.2f))
        oneShots.add(OneShot(3, 1320f, 1320f, 0.07f, 0.2f, delay = 0.06f))
        oneShots.add(OneShot(3, 1760f, 1760f, 0.18f, 0.2f, delay = 0.12f))
    }
    fun sfxErr() { oneShots.add(OneShot(2, 160f, 140f, 0.2f, 0.22f)) }
    fun sfxBeep(high: Boolean) {
        oneShots.add(OneShot(1, if (high) 1320f else 660f, if (high) 1320f else 660f, if (high) 0.42f else 0.18f, 0.26f))
    }
    fun sfxShift(turbo: Boolean, upshift: Boolean = true) {
        if (upshift) {
            oneShots.add(OneShot(1, 145f, 95f, 0.06f, 0.20f))
            oneShots.add(OneShot(4, 2600f, 950f, 0.14f, if (turbo) 0.30f else 0.14f))
        } else {
            oneShots.add(OneShot(2, 190f, 260f, 0.10f, 0.22f))
            oneShots.add(OneShot(4, 1500f, 650f, 0.11f, 0.15f))
        }
    }
    fun sfxNitroStart() {
        oneShots.add(OneShot(2, 120f, 380f, 0.40f, 0.22f))
        oneShots.add(OneShot(4, 900f, 2800f, 0.45f, 0.28f))
    }
    fun sfxHit(v: Float) {
        val k = min(1f, v / 14f)
        oneShots.add(OneShot(1, 90f, 40f, 0.20f, 0.35f * k))
        oneShots.add(OneShot(4, 300f, 100f, 0.25f, 0.3f + 0.45f * k))
    }
    fun sfxLand(v: Float) {
        val k = min(0.8f, v / 14f)
        oneShots.add(OneShot(0, 70f, 35f, 0.25f, 0.35f * k))
        oneShots.add(OneShot(4, 180f, 80f, 0.28f, 0.4f * k))
    }
    fun sfxLap() {
        oneShots.add(OneShot(3, 990f, 990f, 0.10f, 0.22f))
        oneShots.add(OneShot(3, 1480f, 1480f, 0.20f, 0.22f, delay = 0.10f))
    }
    fun sfxWrong() {
        oneShots.add(OneShot(1, 300f, 300f, 0.14f, 0.16f))
        oneShots.add(OneShot(1, 300f, 300f, 0.14f, 0.16f, delay = 0.22f))
    }

    private fun audioLoop() {
        val minBuf = AudioTrack.getMinBufferSize(
            sampleRate,
            AudioFormat.CHANNEL_OUT_MONO,
            AudioFormat.ENCODING_PCM_16BIT
        ).coerceAtLeast(1024)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            .setAudioFormat(
                AudioFormat.Builder()
                    .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                    .setSampleRate(sampleRate)
                    .setChannelMask(AudioFormat.CHANNEL_OUT_MONO)
                    .build()
            )
            .setBufferSizeInBytes(minBuf)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()

        track.play()

        val chunk = 512
        val pcm = ShortArray(chunk)
        val dt = 1f / sampleRate

        var pSaw = 0f; var pSub = 0f; var pHarm = 0f; var pLfo = 0f; var pWhine = 0f
        var lpState = 0f
        var pSkid = 0f
        var skidLp = 0f; var windLp = 0f; var rainLp = 0f; var nitroLp = 0f

        var mStepTime = 0f
        var mStepIdx = 0
        var mBassPhase = 0f; var mArpPhase = 0f; var mPadPhase = 0f; var mKickPhase = 0f
        var mBassEnv = 0f; var mArpEnv = 0f; var mKickEnv = 0f; var mHatEnv = 0f
        var mBassFreq = 55f; var mArpFreq = 220f; var mPadFreq = 110f

        val activeShots = ArrayList<OneShot>(16)

        while (running) {
            while (true) {
                val s = oneShots.poll() ?: break
                if (activeShots.size < 24) activeShots.add(s)
            }

            if (suspended || masterVol <= 0.005f) {
                pcm.fill(0)
                track.write(pcm, 0, chunk)
                continue
            }

            val prof = profiles[engineType] ?: profiles.getValue("v8")
            val rpm = engRpm
            val thr = engThrottle
            val f0 = prof.f0Min + (prof.f0Max - prof.f0Min) * rpm
            val lpCut = prof.lpMin + (prof.lpMax - prof.lpMin) * (0.25f + 0.75f * thr) * (0.4f + 0.6f * rpm)
            val lpAlpha = (2f * PI.toFloat() * lpCut * dt / (1f + 2f * PI.toFloat() * lpCut * dt)).coerceIn(0.02f, 0.95f)
            val engGain = if (engineActive) (0.24f + 0.45f * thr + 0.18f * rpm + (if (engBoost) 0.12f else 0f)) else 0f

            val mMode = musicMode
            val mFast = mMode == "race"
            val mStepDur = 60f / (if (mFast) 132f else 96f) / 4f

            for (i in 0 until chunk) {
                var mix = 0f

                // 1. Engine
                if (engGain > 0.001f) {
                    pSaw = (pSaw + f0 * dt) % 1f
                    pSub = (pSub + f0 * 0.5f * dt) % 1f
                    pHarm = (pHarm + f0 * 2.01f * dt) % 1f
                    pLfo = (pLfo + max(6f, f0 * 0.5f) * dt) % 1f
                    val whineF = f0 * (if (prof.whine > 0.5f) 6f else 14f) + (if (engBoost) 300f else 0f)
                    pWhine = (pWhine + whineF * dt) % 1f

                    val osc = (pSaw * 2f - 1f) * prof.saw +
                        (if (pSub < 0.5f) 1f else -1f) * (prof.sub * 0.5f) +
                        (pHarm * 2f - 1f) * (prof.harm * 0.5f)
                    lpState += lpAlpha * (osc - lpState)
                    val shaped = tanh(lpState * 2.2f)
                    val am = 1f - prof.am * 0.35f * (0.5f + 0.5f * sin(pLfo * 2f * PI.toFloat()))
                    val whine = sin(pWhine * 2f * PI.toFloat()) * prof.whine * (0.04f + 0.1f * thr * rpm + if (engBoost) 0.05f else 0f)
                    val nz = (Random.nextFloat() * 2f - 1f) * prof.noise * (0.2f + 0.8f * rpm * thr)
                    mix += (shaped * am * engGain + whine + nz) * engineVol * 0.55f
                }

                // 2. Loops (skid, wind, rain, nitro)
                if (loopsActive) {
                    val white = Random.nextFloat() * 2f - 1f
                    var loopMix = 0f

                    val skidGain = min(0.55f, loopSlip) * (if (loopSpeed > 6f) 1f else 0f) * (if (loopSurf == 1) 1f else 0.3f)
                    if (skidGain > 0.01f) {
                        skidLp += 0.28f * (white - skidLp)
                        loopMix += (white - skidLp) * skidGain * 0.4f
                    }
                    if (loopBraking && loopSpeed > 18f) {
                        pSkid = (pSkid + (900f + loopSpeed * 6f) * dt) % 1f
                        val tri = 1f - 4f * abs(pSkid - 0.5f)
                        loopMix += tri * 0.05f * min(1f, loopSpeed / 50f)
                    }
                    val windGain = min(0.42f, (loopSpeed / 90f) * (loopSpeed / 90f) * 0.55f)
                    if (windGain > 0.01f) {
                        windLp += 0.12f * (white - windLp)
                        loopMix += (white - windLp) * windGain * 0.35f
                    }
                    if (loopRain > 0.02f) {
                        rainLp += 0.45f * (white - rainLp)
                        loopMix += (white - rainLp) * loopRain * 0.12f
                    }
                    if (loopNitro) {
                        nitroLp += 0.22f * (white - nitroLp)
                        loopMix += nitroLp * 0.45f
                    }
                    mix += loopMix * sfxVol
                }

                // 3. One-shot SFX
                if (activeShots.isNotEmpty()) {
                    var sfxMix = 0f
                    val it = activeShots.iterator()
                    while (it.hasNext()) {
                        val s = it.next()
                        if (s.delay > 0f) {
                            s.delay -= dt
                            continue
                        }
                        s.age += dt
                        if (s.age >= s.dur) {
                            it.remove()
                            continue
                        }
                        val u = s.age / s.dur
                        val freq = s.fStart * (s.fEnd / s.fStart.coerceAtLeast(1f)).pow(u)
                        s.phase = (s.phase + freq * dt) % 1f
                        val raw = when (s.wave) {
                            0 -> sin(s.phase * 2f * PI.toFloat())
                            1 -> if (s.phase < 0.5f) 1f else -1f
                            2 -> s.phase * 2f - 1f
                            3 -> 1f - 4f * abs(s.phase - 0.5f)
                            else -> Random.nextFloat() * 2f - 1f
                        }
                        val env = (1f - u).pow(1.4f)
                        sfxMix += raw * env * s.gain
                    }
                    mix += sfxMix * sfxVol
                }

                // 4. Sequencer music
                if (mMode != null && musicVol > 0.01f) {
                    mStepTime += dt
                    if (mStepTime >= mStepDur) {
                        mStepTime -= mStepDur
                        val bar = (mStepIdx / 16) % prog.size
                        val step = mStepIdx % 16
                        val root = prog[bar]
                        fun hz(semi: Int) = 55f * 2f.pow(semi / 12f)

                        if (mFast) {
                            if (step % 4 == 0) mKickEnv = 1f
                            if (step % 2 == 1) mHatEnv = 0.25f
                            else if (step % 4 == 2) mHatEnv = 0.12f
                        } else if (step % 8 == 0) {
                            mKickEnv = 0.8f
                        }
                        if (step % 2 == 0 || mFast) {
                            mBassFreq = hz(root)
                            mBassEnv = if (mFast) 0.26f else 0.18f
                        }
                        val ar = scale[(step * 3 + bar) % scale.size]
                        if (step % (if (mFast) 1 else 2) == 0) {
                            mArpFreq = hz(root + ar + 24)
                            mArpEnv = if (mFast) 0.07f else 0.05f
                        }
                        if (step == 0) {
                            mPadFreq = hz(root + 12)
                        }
                        mStepIdx++
                    }

                    mBassPhase = (mBassPhase + mBassFreq * dt) % 1f
                    mArpPhase = (mArpPhase + mArpFreq * dt) % 1f
                    mPadPhase = (mPadPhase + mPadFreq * dt) % 1f
                    mKickPhase = (mKickPhase + (40f + 110f * mKickEnv) * dt) % 1f

                    val bass = (mBassPhase * 2f - 1f) * mBassEnv
                    val arp = (if (mArpPhase < 0.5f) 1f else -1f) * mArpEnv
                    val pad = (1f - 4f * abs(mPadPhase - 0.5f)) * 0.08f
                    val kick = sin(mKickPhase * 2f * PI.toFloat()) * mKickEnv * 0.55f
                    val hat = (Random.nextFloat() * 2f - 1f) * mHatEnv * 0.3f

                    mBassEnv *= 0.9992f
                    mArpEnv *= 0.9988f
                    mKickEnv *= 0.9965f
                    mHatEnv *= 0.992f

                    mix += (bass + arp + pad + kick + hat) * musicVol * 0.55f
                }

                val out = tanh(mix * masterVol)
                pcm[i] = (out * 32767f).toInt().coerceIn(-32767, 32767).toShort()
            }

            track.write(pcm, 0, chunk)
        }

        track.stop()
        track.release()
    }
}
