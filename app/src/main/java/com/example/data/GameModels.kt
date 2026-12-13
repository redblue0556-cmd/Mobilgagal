package com.example.data

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.float

@Serializable
data class CarUpgrades(
    val engine: Int = 0,
    val accel: Int = 0,
    val handling: Int = 0,
    val nitro: Int = 0
) {
    operator fun get(key: String): Int = when (key) {
        "engine" -> engine
        "accel" -> accel
        "handling" -> handling
        "nitro" -> nitro
        else -> 0
    }

    fun increment(key: String): CarUpgrades = when (key) {
        "engine" -> copy(engine = (engine + 1).coerceAtMost(GameConfig.MAX_UP))
        "accel" -> copy(accel = (accel + 1).coerceAtMost(GameConfig.MAX_UP))
        "handling" -> copy(handling = (handling + 1).coerceAtMost(GameConfig.MAX_UP))
        "nitro" -> copy(nitro = (nitro + 1).coerceAtMost(GameConfig.MAX_UP))
        else -> this
    }
}

@Serializable
data class CarLook(
    val paint: String = "#d3121c",
    val finish: String = "gloss",
    val rim: String = "#101114",
    val caliper: String = "#e01b24",
    val neon: String? = null
)

@Serializable
data class OwnedCar(
    val cond: Int = 100,
    val up: CarUpgrades = CarUpgrades(),
    val look: CarLook = CarLook()
)

@Serializable
data class PlayerStats(
    val races: Int = 0,
    val wins: Int = 0,
    val podiums: Int = 0,
    val distance: Double = 0.0,
    val topSpeed: Double = 0.0,
    val driftDist: Double = 0.0,
    val nitroUsed: Double = 0.0,
    val crashes: Int = 0,
    val playtime: Double = 0.0,
    val bestLaps: Map<String, Double> = emptyMap()
)

@Serializable
data class PlayerItems(
    val nitro: Int = 0
)

@Serializable
data class UnlockedCosmetics(
    val paint: Set<String> = emptySet(),
    val finish: Set<String> = emptySet(),
    val rim: Set<String> = emptySet(),
    val caliper: Set<String> = emptySet(),
    val neon: Set<String> = emptySet()
)

@Serializable
data class GameSettings(
    val master: Float = 0.8f,
    val engine: Float = 0.7f,
    val sfx: Float = 0.8f,
    val music: Float = 0.4f,
    val steering: String = "arrows", // arrows | wheel | tilt
    val transmission: String = "auto", // auto | manual
    val quality: String = "medium", // low | medium | high
    val weather: String = "auto",
    val laps: Int = 0,
    val rivals: Int = 3,
    val units: String = "kmh", // kmh | mph
    val tiltSens: Float = 1.0f,
    val controlsOpacity: Float = 0.85f,
    val touch: String = "auto" // auto | on | off
)

@Serializable
data class PlayerProfile(
    val v: Int = 1,
    val name: String = "ApexRacer",
    val xp: Int = 0,
    val coins: Int = 25000,
    val gems: Int = 2150,
    val fuel: Int = 10,
    val maxFuel: Int = 10,
    val created: Long = System.currentTimeMillis(),
    val selected: String = "hammerhead",
    val cars: Map<String, OwnedCar> = mapOf("hammerhead" to OwnedCar()),
    val stats: PlayerStats = PlayerStats(),
    val items: PlayerItems = PlayerItems(),
    val unlocked: UnlockedCosmetics = UnlockedCosmetics(),
    val settings: GameSettings = GameSettings()
)

data class LevelInfo(val level: Int, val into: Int, val need: Int)

data class EffectiveStats(
    val top: Float,
    val acc: Float,
    val hnd: Float,
    val grip: Float,
    val nos: Float,
    val nosCap: Float,
    val cond: Float
)

data class StatBars(
    val speed: Float,
    val accel: Float,
    val handling: Float,
    val nitro: Float,
    val topSpeedKmh: Int = 245,
    val accelZeroToHundredSec: Float = 4.2f,
    val handlingScore: Int = 78,
    val nitroScore: Int = 85
)

data class RaceSetup(
    val map: String = "mc",
    val laps: Int = 0,
    val rivals: Int = 3,
    val usePack: Boolean = false
)

data class RacerStanding(
    val name: String,
    val carId: String,
    val isPlayer: Boolean,
    val time: Double?,
    val best: Double?,
    val lapsDone: Int,
    val colorHex: String
)

data class RaceResult(
    val rank: Int,
    val total: Int,
    val time: Double?,
    val best: Double?,
    val coins: Int,
    val xp: Int,
    val drift: Int,
    val topSpeedMps: Float,
    val list: List<RacerStanding>,
    val mapId: String,
    val laps: Int
)

/* Asset JSON models */
@Serializable
data class WheelMeta(
    val pos: List<Float>,
    val radius: Float,
    val width: Float
)

@Serializable
data class CarMeta(
    val id: String,
    val name: String,
    val length: Float,
    val width: Float,
    val height: Float,
    val wheels: Map<String, WheelMeta>,
    val headlights: List<List<Float>> = emptyList(),
    val taillights: List<List<Float>> = emptyList(),
    val exhaust: List<List<Float>> = emptyList(),
    val tris: Int = 0
)

@Serializable
data class GridMeta(
    val x0: Float,
    val z0: Float,
    val res: Float,
    val w: Int,
    val h: Int,
    val hmin: Float,
    val hmax: Float
)

@Serializable
data class MinimapMeta(
    val scale: Float,
    val w: Int,
    val h: Int,
    val x0: Float,
    val z0: Float
)

@Serializable
data class RouteJson(
    val closed: Boolean = true,
    val length: Float,
    val step: Float,
    val points: List<List<Float>>,
    val halfWidth: JsonElement,
    val y: List<Float> = emptyList()
) {
    fun halfWidthArray(): FloatArray {
        return when (halfWidth) {
            is JsonArray -> FloatArray(halfWidth.size) { i -> (halfWidth[i] as JsonPrimitive).float }
            is JsonPrimitive -> floatArrayOf(halfWidth.float)
            else -> floatArrayOf(4f)
        }
    }
}
