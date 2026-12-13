package com.example.engine3d

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.game.RaceRoute
import com.example.game.SurfaceGrid
import kotlin.math.abs

/**
 * Generates a full 3D city & track GlbAsset from grid.png + route.json when a map's city.glb
 * is not bundled (e.g., San Francisco Downtown).
 */
object ProceduralCityBuilder {

    fun buildFromGridAndRoute(grid: SurfaceGrid, route: RaceRoute): GlbAsset {
        val roadTex = createRoadTexture()
        val groundTex = createGroundTexture()
        val buildingTex = createBuildingTexture()

        val mats = listOf(
            GlbMaterialDef(
                name = "proc_ground", kind = "misc",
                color = floatArrayOf(0.55f, 0.58f, 0.54f, 1f),
                metal = 0.0f, rough = 0.92f,
                mapIndex = 1, emissiveMapIndex = null, emissive = null,
                alphaMode = "OPAQUE", cutoff = 0.5f, doubleSided = false
            ),
            GlbMaterialDef(
                name = "proc_road", kind = "road",
                color = floatArrayOf(0.85f, 0.87f, 0.90f, 1f),
                metal = 0.05f, rough = 0.85f,
                mapIndex = 0, emissiveMapIndex = null, emissive = null,
                alphaMode = "OPAQUE", cutoff = 0.5f, doubleSided = false
            ),
            GlbMaterialDef(
                name = "proc_building", kind = "building",
                color = floatArrayOf(0.75f, 0.78f, 0.84f, 1f),
                metal = 0.1f, rough = 0.78f,
                mapIndex = 2, emissiveMapIndex = 2, emissive = floatArrayOf(1f, 0.95f, 0.82f),
                alphaMode = "OPAQUE", cutoff = 0.5f, doubleSided = false
            )
        )

        val groundPrim = buildTerrainMesh(grid)
        val roadPrim = buildRoadRibbon(grid, route)
        val buildingPrim = buildCityBlocks(grid)

        return GlbAsset(
            nodes = listOf(GlbNode("procedural_city", 0, floatArrayOf(0f, 0f, 0f))),
            meshes = listOf(listOf(groundPrim, roadPrim, buildingPrim)),
            materials = mats,
            images = listOf(roadTex, groundTex, buildingTex)
        )
    }

    private fun buildTerrainMesh(grid: SurfaceGrid): GlbPrimitive {
        val cellStep = 6
        val cols = (grid.w / cellStep).coerceAtLeast(2)
        val rows = (grid.h / cellStep).coerceAtLeast(2)
        val verts = FloatArray((cols + 1) * (rows + 1) * 8)
        val indices = IntArray(cols * rows * 6)

        for (rz in 0..rows) {
            val z = grid.z0 + (rz * cellStep).coerceAtMost(grid.h - 1) * grid.res
            for (cx in 0..cols) {
                val x = grid.x0 + (cx * cellStep).coerceAtMost(grid.w - 1) * grid.res
                val y = grid.heightAt(x, z) - 0.04f
                val hL = grid.heightAt(x - 2f, z)
                val hR = grid.heightAt(x + 2f, z)
                val hD = grid.heightAt(x, z - 2f)
                val hU = grid.heightAt(x, z + 2f)
                var nx = hL - hR
                var ny = 4f
                var nz = hD - hU
                val len = kotlin.math.sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-4f)
                nx /= len; ny /= len; nz /= len

                val idx = (rz * (cols + 1) + cx) * 8
                verts[idx] = x
                verts[idx + 1] = y
                verts[idx + 2] = z
                verts[idx + 3] = nx
                verts[idx + 4] = ny
                verts[idx + 5] = nz
                verts[idx + 6] = x * 0.08f
                verts[idx + 7] = z * 0.08f
            }
        }

        var k = 0
        for (rz in 0 until rows) {
            for (cx in 0 until cols) {
                val a = rz * (cols + 1) + cx
                val b = a + 1
                val c = (rz + 1) * (cols + 1) + cx
                val d = c + 1
                indices[k++] = a; indices[k++] = c; indices[k++] = b
                indices[k++] = b; indices[k++] = c; indices[k++] = d
            }
        }
        return GlbPrimitive(verts, indices, 0)
    }

    private fun buildRoadRibbon(grid: SurfaceGrid, route: RaceRoute): GlbPrimitive {
        val n = route.n
        val verts = FloatArray((n + 1) * 2 * 8)
        val indices = IntArray(n * 6)

        for (i in 0..n) {
            val ri = i % n
            val px = route.px[ri]
            val pz = route.pz[ri]
            val tx = route.tx[ri]
            val tz = route.tz[ri]
            val nx = tz
            val nz = -tx
            val hw = route.halfWidthAt(ri).coerceIn(5f, 16f)

            val lx = px - nx * hw
            val lz = pz - nz * hw
            val rx = px + nx * hw
            val rz = pz + nz * hw
            val ly = grid.heightAt(lx, lz) + 0.03f
            val ry = grid.heightAt(rx, rz) + 0.03f

            val v = i * route.step * 0.12f
            val oL = (i * 2) * 8
            verts[oL] = lx; verts[oL + 1] = ly; verts[oL + 2] = lz
            verts[oL + 3] = 0f; verts[oL + 4] = 1f; verts[oL + 5] = 0f
            verts[oL + 6] = 0f; verts[oL + 7] = v

            val oR = (i * 2 + 1) * 8
            verts[oR] = rx; verts[oR + 1] = ry; verts[oR + 2] = rz
            verts[oR + 3] = 0f; verts[oR + 4] = 1f; verts[oR + 5] = 0f
            verts[oR + 6] = 1f; verts[oR + 7] = v
        }

        var k = 0
        for (i in 0 until n) {
            val a = i * 2
            val b = a + 1
            val c = a + 2
            val d = a + 3
            indices[k++] = a; indices[k++] = c; indices[k++] = b
            indices[k++] = b; indices[k++] = c; indices[k++] = d
        }
        return GlbPrimitive(verts, indices, 1)
    }

    private fun buildCityBlocks(grid: SurfaceGrid): GlbPrimitive {
        val block = 16
        val vList = ArrayList<Float>(16000)
        val iList = ArrayList<Int>(24000)

        fun addBox(cx: Float, cz: Float, halfW: Float, halfD: Float, baseY: Float, height: Float) {
            val y0 = baseY - 0.5f
            val y1 = baseY + height
            val x0 = cx - halfW
            val x1 = cx + halfW
            val z0 = cz - halfD
            val z1 = cz + halfD

            fun face(
                ax: Float, ay: Float, az: Float,
                bx: Float, by: Float, bz: Float,
                cx2: Float, cy2: Float, cz2: Float,
                dx: Float, dy: Float, dz: Float,
                nx: Float, ny: Float, nz: Float,
                uMax: Float, vMax: Float
            ) {
                val base = vList.size / 8
                fun v(x: Float, y: Float, z: Float, u: Float, vv: Float) {
                    vList.add(x); vList.add(y); vList.add(z)
                    vList.add(nx); vList.add(ny); vList.add(nz)
                    vList.add(u); vList.add(vv)
                }
                v(ax, ay, az, 0f, vMax)
                v(bx, by, bz, uMax, vMax)
                v(cx2, cy2, cz2, uMax, 0f)
                v(dx, dy, dz, 0f, 0f)
                iList.add(base); iList.add(base + 1); iList.add(base + 2)
                iList.add(base); iList.add(base + 2); iList.add(base + 3)
            }

            val vRep = (height / 14f).coerceAtLeast(1f)
            face(x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1, 0f, 0f, 1f, 1f, vRep)
            face(x1, y0, z0, x0, y0, z0, x0, y1, z0, x1, y1, z0, 0f, 0f, -1f, 1f, vRep)
            face(x1, y0, z1, x1, y0, z0, x1, y1, z0, x1, y1, z1, 1f, 0f, 0f, 1f, vRep)
            face(x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0, -1f, 0f, 0f, 1f, vRep)
            face(x0, y1, z1, x1, y1, z1, x1, y1, z0, x0, y1, z0, 0f, 1f, 0f, 0.2f, 0.2f)
        }

        var gx = 8
        while (gx < grid.w - 8) {
            var gz = 8
            while (gz < grid.h - 8) {
                val wx = grid.x0 + gx * grid.res
                val wz = grid.z0 + gz * grid.res
                if (grid.clsAt(wx, wz) == 3) {
                    val h = grid.heightAt(wx, wz)
                    val hash = abs((gx * 73856093) xor (gz * 19349663))
                    val bh = 16f + (hash % 46).toFloat()
                    addBox(wx, wz, block * grid.res * 0.44f, block * grid.res * 0.44f, h, bh)
                }
                gz += block
            }
            gx += block
        }

        return GlbPrimitive(vList.toFloatArray(), iList.toIntArray(), 2)
    }

    private fun createRoadTexture(): Bitmap {
        val bmp = Bitmap.createBitmap(256, 256, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(34, 38, 46))
        val p = Paint()
        // Subtle asphalt grain
        p.color = Color.rgb(44, 48, 56)
        for (y in 0 until 256 step 8) {
            c.drawRect(0f, y.toFloat(), 256f, y + 2f, p)
        }
        // Edge white lines
        p.color = Color.rgb(220, 224, 230)
        c.drawRect(6f, 0f, 12f, 256f, p)
        c.drawRect(244f, 0f, 250f, 256f, p)
        // Center yellow dashed line
        p.color = Color.rgb(245, 195, 55)
        c.drawRect(125f, 16f, 131f, 112f, p)
        c.drawRect(125f, 144f, 131f, 240f, p)
        return bmp
    }

    private fun createGroundTexture(): Bitmap {
        val bmp = Bitmap.createBitmap(128, 128, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(52, 60, 56))
        val p = Paint().apply { color = Color.rgb(62, 72, 64) }
        for (i in 0 until 128 step 16) {
            c.drawRect(i.toFloat(), 0f, i + 2f, 128f, p)
            c.drawRect(0f, i.toFloat(), 128f, i + 2f, p)
        }
        return bmp
    }

    private fun createBuildingTexture(): Bitmap {
        val bmp = Bitmap.createBitmap(128, 256, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(Color.rgb(44, 52, 68))
        val winLit = Paint().apply { color = Color.rgb(255, 214, 135) }
        val winDim = Paint().apply { color = Color.rgb(70, 86, 112) }
        for (row in 0 until 16) {
            for (col in 0 until 8) {
                val lit = ((row * 13 + col * 7) % 5) == 0
                val x = col * 16f + 3f
                val y = row * 16f + 4f
                c.drawRect(x, y, x + 10f, y + 9f, if (lit) winLit else winDim)
            }
        }
        return bmp
    }
}
