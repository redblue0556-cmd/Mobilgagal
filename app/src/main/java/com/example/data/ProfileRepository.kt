package com.example.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.serialization.json.Json
import java.util.Locale
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

class ProfileRepository(context: Context) {
    private val prefs: SharedPreferences =
        context.getSharedPreferences("cityrush_profile_v1", Context.MODE_PRIVATE)
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun load(): PlayerProfile {
        val raw = prefs.getString(KEY, null)
        if (raw.isNullOrBlank()) return fresh().also { save(it) }
        return try {
            val decoded = json.decodeFromString<PlayerProfile>(raw)
            if (decoded.v != 1) fresh() else decoded
        } catch (_: Exception) {
            fresh()
        }
    }

    fun save(profile: PlayerProfile) {
        try {
            prefs.edit().putString(KEY, json.encodeToString(profile)).apply()
        } catch (_: Exception) {
        }
    }

    fun reset(): PlayerProfile {
        val p = fresh()
        save(p)
        return p
    }

    fun fresh(): PlayerProfile = PlayerProfile()

    companion object {
        private const val KEY = "profile"

        fun levelFromXp(xp: Int): LevelInfo {
            var l = 1
            var need = 400
            var x = xp.coerceAtLeast(0)
            while (x >= need) {
                x -= need
                l++
                need = (need * 1.25).roundToInt()
            }
            return LevelInfo(l, x, need)
        }

        fun effectiveStats(carId: String, owned: OwnedCar?): EffectiveStats {
            val base = GameConfig.CARS[carId] ?: GameConfig.CARS.getValue("hammerhead")
            val oc = owned ?: OwnedCar()
            val up = oc.up
            fun mul(key: String): Float {
                var f = 1f
                for (u in GameConfig.UPGRADES.values) {
                    if (u.statKey == key) {
                        f += u.per * up[u.id]
                    }
                }
                return f
            }
            val wear = 0.82f + 0.18f * (oc.cond / 100f)
            return EffectiveStats(
                top = base.top * mul("top") * (0.9f + 0.1f * wear),
                acc = base.acc * mul("acc") * wear,
                hnd = base.hnd * mul("hnd") * (0.9f + 0.1f * wear),
                grip = base.grip,
                nos = base.nos * mul("nos"),
                nosCap = 1f + 0.12f * up.nitro,
                cond = oc.cond.toFloat()
            )
        }

        fun statBars(carId: String, owned: OwnedCar?): StatBars {
            val e = effectiveStats(carId, owned)
            val spdBar = min(100f, (e.top - 40f) / 0.6f).coerceIn(4f, 100f)
            val accBar = min(100f, (e.acc - 8f) / 0.2f).coerceIn(4f, 100f)
            val hndBar = min(100f, (e.hnd - 0.5f) * 100f + 10f).coerceIn(4f, 100f)
            val nosBar = min(100f, e.nos * 55f * e.nosCap).coerceIn(4f, 100f)
            val kmh = (e.top * 3.6f).roundToInt()
            // Approximate 0-100 km/h (27.78 m/s) sprint accounting for 1st-gear torque multiplier
            val zeroTo100 = (27.78f / (e.acc * 0.42f)).coerceIn(1.8f, 9.5f)
            return StatBars(
                speed = spdBar,
                accel = accBar,
                handling = hndBar,
                nitro = nosBar,
                topSpeedKmh = kmh,
                accelZeroToHundredSec = zeroTo100,
                handlingScore = hndBar.roundToInt(),
                nitroScore = nosBar.roundToInt()
            )
        }

        fun fmtTime(t: Double?): String {
            if (t == null || !t.isFinite()) return "--:--.-"
            val m = floor(t / 60.0).toInt()
            val s = t - m * 60.0
            return String.format(Locale.US, "%d:%04.1f", m, s)
        }

        fun fmtInt(n: Number): String {
            return String.format(Locale("id", "ID"), "%,d", n.toLong())
        }
    }
}
