package com.example.data

import kotlin.math.pow
import kotlin.math.roundToInt

data class CarSpec(
    val id: String,
    val name: String,
    val cls: String,
    val price: Int,
    val top: Float,
    val acc: Float,
    val hnd: Float,
    val grip: Float,
    val nos: Float,
    val sound: String,
    val rim: Boolean,
    val rigid: Boolean = false,
    val offroad: Float = 0.62f,
    val hover: Boolean = false,
    val desc: String
)

data class UpgradeSpec(
    val id: String,
    val name: String,
    val icon: String,
    val per: Float,
    val base: Int,
    val statKey: String
)

data class PaintSwatch(val name: String, val hex: String, val price: Int)
data class FinishSpec(val id: String, val name: String, val metal: Float, val rough: Float, val clear: Float, val price: Int)
data class ColorOption(val name: String, val hex: String?, val price: Int)

data class MapSpec(
    val id: String,
    val name: String,
    val desc: String,
    val laps: Int,
    val fogMul: Float,
    val reward: Float
)

data class WeatherSpec(val id: String, val name: String, val icon: String)

object GameConfig {
    const val VERSION = "1.0.0"
    const val MAX_UP = 5

    val CARS: Map<String, CarSpec> = linkedMapOf(
        "hammerhead" to CarSpec(
            id = "hammerhead", name = "Hammerhead Trans-Am", cls = "A", price = 0,
            top = 68f, acc = 15.5f, hnd = 0.92f, grip = 1.00f, nos = 1.00f,
            sound = "v8", rim = false,
            desc = "Muscle car 1973 versi balap. Kuat di lintasan lurus."
        ),
        "franknstein" to CarSpec(
            id = "franknstein", name = "Franknstein 2027", cls = "S", price = 60000,
            top = 78f, acc = 19.0f, hnd = 1.00f, grip = 1.08f, nos = 1.10f,
            sound = "hyper", rim = false,
            desc = "Hypercar rancangan Frank Stephenson. Seimbang dan lincah."
        ),
        "corvette" to CarSpec(
            id = "corvette", name = "Stingray TNR", cls = "S", price = 120000,
            top = 74f, acc = 17.5f, hnd = 1.08f, grip = 1.12f, nos = 1.00f,
            sound = "flat", rim = true,
            desc = "Mesin tengah bergaya stiker-bomb. Handling terbaik."
        ),
        "monstertruck" to CarSpec(
            id = "monstertruck", name = "Titan Monster Truck", cls = "B", price = 80000,
            top = 56f, acc = 12.5f, hnd = 0.72f, grip = 0.82f, nos = 1.25f,
            sound = "diesel", rim = false, rigid = true, offroad = 0.9f,
            desc = "Berat dan kebal trotoar. Suka melompat."
        ),
        "spaceship" to CarSpec(
            id = "spaceship", name = "Nova Hover Craft", cls = "S+", price = 250000,
            top = 88f, acc = 22.0f, hnd = 0.95f, grip = 0.95f, nos = 1.30f,
            sound = "turbine", rim = false, rigid = true, hover = true,
            desc = "Kendaraan melayang eksperimental. Tercepat."
        )
    )

    val CAR_ORDER = listOf("hammerhead", "franknstein", "corvette", "monstertruck", "spaceship")

    val UPGRADES: Map<String, UpgradeSpec> = linkedMapOf(
        "engine" to UpgradeSpec("engine", "Mesin (Kecepatan)", "🏁", 0.04f, 6000, "top"),
        "accel" to UpgradeSpec("accel", "Akselerasi", "⚡", 0.06f, 5000, "acc"),
        "handling" to UpgradeSpec("handling", "Handling", "🎯", 0.05f, 4500, "hnd"),
        "nitro" to UpgradeSpec("nitro", "Nitro", "🔥", 0.12f, 5500, "nos")
    )

    fun upgradeCost(id: String, lvl: Int): Int {
        val base = UPGRADES[id]?.base ?: 5000
        return ((base * (lvl + 1).toDouble().pow(1.55)) / 100.0).roundToInt() * 100
    }

    fun repairCost(carId: String, cond: Float): Int {
        val carPrice = CARS[carId]?.price ?: 0
        return (((100f - cond) * (40f + carPrice / 4000f)) / 10f).roundToInt() * 10
    }

    val PAINTS = listOf(
        PaintSwatch("Putih Mutiara", "#f1f4f8", 0),
        PaintSwatch("Hitam Obsidian", "#0c0d11", 0),
        PaintSwatch("Merah Racing", "#d3121c", 0),
        PaintSwatch("Biru Elektrik", "#1456ff", 0),
        PaintSwatch("Kuning Neon", "#ffd400", 1500),
        PaintSwatch("Oranye Api", "#ff6a00", 1500),
        PaintSwatch("Hijau Toxic", "#37e04f", 2000),
        PaintSwatch("Ungu Galaxy", "#7b2dff", 2500),
        PaintSwatch("Pink Sakura", "#ff5fa8", 2500),
        PaintSwatch("Cyan Laut", "#10d6e8", 2500),
        PaintSwatch("Abu Gunmetal", "#4b5360", 1000),
        PaintSwatch("Emas", "#d8a82a", 6000)
    )

    val FINISHES = listOf(
        FinishSpec("gloss", "Glossy", 0.25f, 0.28f, 1.0f, 0),
        FinishSpec("metallic", "Metalik", 0.85f, 0.30f, 1.0f, 2500),
        FinishSpec("matte", "Doff", 0.10f, 0.85f, 0.0f, 3000),
        FinishSpec("pearl", "Pearl", 0.55f, 0.18f, 1.0f, 4000),
        FinishSpec("chrome", "Chrome", 1.00f, 0.06f, 0.0f, 9000)
    )

    val RIM_COLORS = listOf(
        ColorOption("Hitam", "#101114", 0),
        ColorOption("Perak", "#c9ced6", 0),
        ColorOption("Emas", "#d8a82a", 1500),
        ColorOption("Merah", "#e01b24", 1500),
        ColorOption("Biru", "#1f6bff", 1500)
    )

    val CALIPERS = listOf(
        ColorOption("Merah", "#e01b24", 0),
        ColorOption("Kuning", "#ffd400", 500),
        ColorOption("Biru", "#1f6bff", 500),
        ColorOption("Hijau", "#2fe05a", 500),
        ColorOption("Putih", "#f2f2f2", 500)
    )

    val NEON = listOf(
        ColorOption("Mati", null, 0),
        ColorOption("Cyan", "#16e8ff", 2000),
        ColorOption("Pink", "#ff2fb0", 2000),
        ColorOption("Hijau", "#3dff6a", 2000),
        ColorOption("Ungu", "#9a4dff", 2000),
        ColorOption("Merah", "#ff2030", 2000)
    )

    val MAPS: Map<String, MapSpec> = linkedMapOf(
        "sf" to MapSpec(
            id = "sf",
            name = "San Francisco Downtown",
            desc = "Avenue lebar, bukit, ramp dan tikungan cepat. Sirkuit 3,4 km.",
            laps = 2,
            fogMul = 1.0f,
            reward = 1.0f
        ),
        "mc" to MapSpec(
            id = "mc",
            name = "Modern City Ring",
            desc = "Distrik modern dengan jalan lingkar dan jembatan. Sirkuit 1,25 km.",
            laps = 3,
            fogMul = 0.85f,
            reward = 0.8f
        )
    )

    val MAP_ORDER = listOf("sf", "mc")

    val WEATHERS = listOf(
        WeatherSpec("clear", "Cerah", "☀️"),
        WeatherSpec("sunset", "Senja", "🌇"),
        WeatherSpec("rain", "Hujan", "🌧️"),
        WeatherSpec("fog", "Kabut", "🌫️"),
        WeatherSpec("auto", "Dinamis", "🔄")
    )

    val RIVAL_NAMES = listOf("Kenji", "Rafa", "Mira", "Dante", "Sora", "Bima", "Luna", "Vega")
}
