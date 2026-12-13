package com.example.game

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.GridMeta
import com.example.data.MinimapMeta
import com.example.data.RouteJson
import kotlinx.serialization.json.Json
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

class SurfaceGrid(val meta: GridMeta, bitmap: Bitmap) {
    val w: Int = meta.w
    val h: Int = meta.h
    val res: Float = meta.res
    val x0: Float = meta.x0
    val z0: Float = meta.z0
    val hmin: Float = meta.hmin
    val hmax: Float = meta.hmax

    val cls: ByteArray
    val hgt: FloatArray

    init {
        val n = w * h
        cls = ByteArray(n)
        hgt = FloatArray(n)
        val pixels = IntArray(n)
        bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
        val k = (hmax - hmin) / 65535f
        for (i in 0 until n) {
            val px = pixels[i]
            val r = (px ushr 16) and 0xFF
            val g = (px ushr 8) and 0xFF
            val b = px and 0xFF
            cls[i] = r.toByte()
            hgt[i] = hmin + ((g shl 8) or b) * k
        }
    }

    fun clsAt(x: Float, z: Float): Int {
        val ix = floor((x - x0) / res).toInt()
        val iz = floor((z - z0) / res).toInt()
        if (ix < 0 || iz < 0 || ix >= w || iz >= h) return 0
        return cls[iz * w + ix].toInt() and 0xFF
    }

    fun blocked(x: Float, z: Float): Boolean {
        val c = clsAt(x, z)
        return c == 0 || c == 3
    }

    fun heightAt(x: Float, z: Float): Float {
        val fx = (x - x0) / res - 0.5f
        val fz = (z - z0) / res - 0.5f
        val ix = floor(fx).toInt()
        val iz = floor(fz).toInt()
        val tx = fx - ix
        val tz = fz - iz
        val cl: (Int, Int) -> Int = { v, m -> if (v < 0) 0 else if (v >= m) m - 1 else v }
        val ix0 = cl(ix, w)
        val ix1 = cl(ix + 1, w)
        val iz0 = cl(iz, h)
        val iz1 = cl(iz + 1, h)
        val a = hgt[iz0 * w + ix0]
        val b = hgt[iz0 * w + ix1]
        val c = hgt[iz1 * w + ix0]
        val d = hgt[iz1 * w + ix1]
        return (a * (1f - tx) + b * tx) * (1f - tz) + (c * (1f - tx) + d * tx) * tz
    }

    fun normalAt(x: Float, z: Float): Pair<Float, Float> {
        var nx = 0f
        var nz = 0f
        val r = res
        for (dz in -3..3) {
            for (dx in -3..3) {
                if (dx == 0 && dz == 0) continue
                if (blocked(x + dx * r, z + dz * r)) {
                    val l2 = (dx * dx + dz * dz).toFloat()
                    val l = sqrt(l2)
                    nx -= dx / l / l
                    nz -= dz / l / l
                }
            }
        }
        val l = hypot(nx, nz)
        return if (l < 1e-5f) 0f to 0f else (nx / l) to (nz / l)
    }
}

class RaceRoute(routeJson: RouteJson) {
    val n: Int = routeJson.points.size
    val step: Float = routeJson.step
    val length: Float = routeJson.length
    val hw: FloatArray = routeJson.halfWidthArray()
    val px = FloatArray(n)
    val pz = FloatArray(n)
    val tx = FloatArray(n)
    val tz = FloatArray(n)
    val curv = FloatArray(n)
    val vmax = FloatArray(n)

    init {
        for (i in 0 until n) {
            px[i] = routeJson.points[i][0]
            pz[i] = routeJson.points[i][1]
        }
        for (i in 0 until n) {
            val a = (i + n - 1) % n
            val b = (i + 1) % n
            val dx = px[b] - px[a]
            val dz = pz[b] - pz[a]
            val l = hypot(dx, dz).let { if (it > 1e-6f) it else 1f }
            tx[i] = dx / l
            tz[i] = dz / l
        }
        for (i in 0 until n) {
            var sum = 0f
            var cnt = 0
            for (k in -2..2) {
                val a = ((i + k) % n + n) % n
                val b = (a + 1) % n
                val c = tx[a] * tz[b] - tz[a] * tx[b]
                sum += abs(c)
                cnt++
            }
            curv[i] = sum / cnt / step
        }
        for (i in 0 until n) {
            var m = 0f
            for (k in -3..6) {
                val idx = ((i + k) % n + n) % n
                m = max(m, curv[idx])
            }
            vmax[i] = min(95f, sqrt(19f / max(m, 0.0016f)))
        }
    }

    fun halfWidthAt(i: Int): Float {
        if (hw.isEmpty()) return 4f
        val idx = ((i % hw.size) + hw.size) % hw.size
        return hw[idx]
    }

    fun nearest(x: Float, z: Float, hint: Int): Int {
        val lo: Int
        val hi: Int
        if (hint < 0) {
            lo = 0
            hi = n - 1
        } else {
            lo = hint - 12
            hi = hint + 24
        }
        var best = Float.MAX_VALUE
        var bi = 0
        for (k in lo..hi) {
            val i = ((k % n) + n) % n
            val dx = px[i] - x
            val dz = pz[i] - z
            val d = dx * dx + dz * dz
            if (d < best) {
                best = d
                bi = i
            }
        }
        return bi
    }

    fun at(i: Int): FloatArray {
        val idx = ((i % n) + n) % n
        return floatArrayOf(px[idx], pz[idx], tx[idx], tz[idx])
    }
}

data class MapMetadataBundle(
    val id: String,
    val grid: SurfaceGrid,
    val route: RaceRoute,
    val minimapMeta: MinimapMeta,
    val minimapBitmap: Bitmap
)

object MapAssetReader {
    private val json = Json { ignoreUnknownKeys = true }

    fun loadMapMetadata(context: Context, mapId: String): MapMetadataBundle {
        val base = "maps/$mapId/"
        val gridMetaStr = context.assets.open("${base}grid.json").bufferedReader().use { it.readText() }
        val gridMeta = json.decodeFromString<GridMeta>(gridMetaStr)

        val opts = BitmapFactory.Options().apply { inScaled = false }
        val gridBmp = context.assets.open("${base}grid.png").use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: error("Failed to decode ${base}grid.png")

        val routeStr = context.assets.open("${base}route.json").bufferedReader().use { it.readText() }
        val routeJson = json.decodeFromString<RouteJson>(routeStr)

        val mmStr = context.assets.open("${base}minimap.json").bufferedReader().use { it.readText() }
        val mmMeta = json.decodeFromString<MinimapMeta>(mmStr)

        val mmBmp = context.assets.open("${base}minimap.png").use {
            BitmapFactory.decodeStream(it, null, opts)
        } ?: error("Failed to decode ${base}minimap.png")

        val grid = SurfaceGrid(gridMeta, gridBmp)
        gridBmp.recycle()

        return MapMetadataBundle(
            id = mapId,
            grid = grid,
            route = RaceRoute(routeJson),
            minimapMeta = mmMeta,
            minimapBitmap = mmBmp
        )
    }

    fun assetExists(context: Context, path: String): Boolean {
        val dir = path.substringBeforeLast('/', "")
        val file = path.substringAfterLast('/')
        return try {
            context.assets.list(dir)?.contains(file) == true
        } catch (_: Exception) {
            false
        }
    }
}

fun wrapAngleRad(angle: Float): Float {
    var a = angle
    val twoPi = (2.0 * PI).toFloat()
    val pi = PI.toFloat()
    while (a > pi) a -= twoPi
    while (a < -pi) a += twoPi
    return a
}
