package com.example.engine3d

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import com.example.data.CarMeta
import kotlinx.serialization.json.Json
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.sqrt

data class GlbMaterialDef(
    val name: String,
    val kind: String,
    val color: FloatArray, // r, g, b, a
    val metal: Float,
    val rough: Float,
    val mapIndex: Int?,
    val emissiveMapIndex: Int?,
    val emissive: FloatArray?,
    val alphaMode: String,
    val cutoff: Float,
    val doubleSided: Boolean
)

data class GlbPrimitive(
    val vertices: FloatArray, // interleaved: x, y, z, nx, ny, nz, u, v (8 floats/vertex)
    val indices: IntArray,
    val materialIndex: Int
)

data class GlbNode(
    val name: String,
    val meshIndex: Int?,
    val pos: FloatArray // x, y, z
)

data class GlbAsset(
    val nodes: List<GlbNode>,
    val meshes: List<List<GlbPrimitive>>,
    val materials: List<GlbMaterialDef>,
    val images: List<Bitmap?>
)

data class LoadedCarAsset(
    val glb: GlbAsset,
    val meta: CarMeta
)

object GlbLoader {
    private val json = Json { ignoreUnknownKeys = true }
    private val carCache = mutableMapOf<String, LoadedCarAsset>()
    private val glbCache = mutableMapOf<String, GlbAsset>()

    @Synchronized
    fun loadCar(context: Context, carId: String): LoadedCarAsset {
        carCache[carId]?.let { return it }
        val glb = loadGlb(context, "cars/$carId.glb")
        val metaStr = context.assets.open("cars/$carId.json").bufferedReader().use { it.readText() }
        val meta = json.decodeFromString<CarMeta>(metaStr)
        return LoadedCarAsset(glb, meta).also { carCache[carId] = it }
    }

    @Synchronized
    fun loadGlb(context: Context, assetPath: String): GlbAsset {
        glbCache[assetPath]?.let { return it }
        val bytes = context.assets.open(assetPath).use { it.readBytes() }
        return parseGlb(bytes).also { glbCache[assetPath] = it }
    }

    fun parseGlb(bytes: ByteArray): GlbAsset {
        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.getInt(0)
        require(magic == 0x46546C67) { "Invalid GLB header" }

        val jsonLen = buf.getInt(12)
        val jsonStr = String(bytes, 20, jsonLen, Charsets.UTF_8)
        val root = JSONObject(jsonStr)
        val binOffset = 20 + jsonLen + 8

        val bufferViews = root.optJSONArray("bufferViews") ?: JSONArray()
        val accessors = root.optJSONArray("accessors") ?: JSONArray()

        fun readFloats(accIdx: Int, expectedComp: Int): FloatArray {
            val acc = accessors.getJSONObject(accIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val byteOff = binOffset + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val stride = bv.optInt("byteStride", expectedComp * 4)
            val out = FloatArray(count * expectedComp)
            val compType = acc.getInt("componentType")
            if (compType == 5126) { // FLOAT
                if (stride == expectedComp * 4) {
                    val fb = buf.duplicate().order(ByteOrder.LITTLE_ENDIAN)
                    fb.position(byteOff)
                    fb.asFloatBuffer().get(out)
                } else {
                    for (i in 0 until count) {
                        val base = byteOff + i * stride
                        for (c in 0 until expectedComp) {
                            out[i * expectedComp + c] = buf.getFloat(base + c * 4)
                        }
                    }
                }
            }
            return out
        }

        fun readIndices(accIdx: Int): IntArray {
            val acc = accessors.getJSONObject(accIdx)
            val bv = bufferViews.getJSONObject(acc.getInt("bufferView"))
            val count = acc.getInt("count")
            val byteOff = binOffset + bv.optInt("byteOffset", 0) + acc.optInt("byteOffset", 0)
            val compType = acc.getInt("componentType")
            val out = IntArray(count)
            when (compType) {
                5123 -> { // UNSIGNED_SHORT
                    for (i in 0 until count) {
                        out[i] = buf.getShort(byteOff + i * 2).toInt() and 0xFFFF
                    }
                }
                5125 -> { // UNSIGNED_INT
                    for (i in 0 until count) {
                        out[i] = buf.getInt(byteOff + i * 4)
                    }
                }
                5121 -> { // UNSIGNED_BYTE
                    for (i in 0 until count) {
                        out[i] = buf.get(byteOff + i).toInt() and 0xFF
                    }
                }
            }
            return out
        }

        val imagesArr = root.optJSONArray("images") ?: JSONArray()
        val images = List(imagesArr.length()) { idx ->
            val im = imagesArr.getJSONObject(idx)
            val bvIdx = im.optInt("bufferView", -1)
            if (bvIdx >= 0) {
                val bv = bufferViews.getJSONObject(bvIdx)
                val off = binOffset + bv.optInt("byteOffset", 0)
                val len = bv.getInt("byteLength")
                BitmapFactory.decodeByteArray(bytes, off, len)
            } else {
                null
            }
        }

        val texturesArr = root.optJSONArray("textures") ?: JSONArray()
        fun textureSource(texObj: JSONObject?): Int? {
            if (texObj == null) return null
            val texIdx = texObj.optInt("index", -1)
            if (texIdx < 0 || texIdx >= texturesArr.length()) return null
            val src = texturesArr.getJSONObject(texIdx).optInt("source", -1)
            return if (src >= 0 && src < images.size) src else null
        }

        val meshesArr = root.optJSONArray("meshes") ?: JSONArray()
        val meshes = List(meshesArr.length()) { mIdx ->
            val primsArr = meshesArr.getJSONObject(mIdx).getJSONArray("primitives")
            List(primsArr.length()) { pIdx ->
                val p = primsArr.getJSONObject(pIdx)
                val attrs = p.getJSONObject("attributes")
                val pos = readFloats(attrs.getInt("POSITION"), 3)
                val vCount = pos.size / 3
                val idxArr = if (p.has("indices")) {
                    readIndices(p.getInt("indices"))
                } else {
                    IntArray(vCount) { it }
                }
                val nor = if (attrs.has("NORMAL")) {
                    readFloats(attrs.getInt("NORMAL"), 3)
                } else {
                    computeNormals(pos, idxArr)
                }
                val uv = if (attrs.has("TEXCOORD_0")) {
                    readFloats(attrs.getInt("TEXCOORD_0"), 2)
                } else {
                    FloatArray(vCount * 2)
                }
                val interleaved = FloatArray(vCount * 8)
                for (i in 0 until vCount) {
                    val o = i * 8
                    interleaved[o] = pos[i * 3]
                    interleaved[o + 1] = pos[i * 3 + 1]
                    interleaved[o + 2] = pos[i * 3 + 2]
                    interleaved[o + 3] = nor[i * 3]
                    interleaved[o + 4] = nor[i * 3 + 1]
                    interleaved[o + 5] = nor[i * 3 + 2]
                    interleaved[o + 6] = uv[i * 2]
                    interleaved[o + 7] = uv[i * 2 + 1]
                }
                GlbPrimitive(
                    vertices = interleaved,
                    indices = idxArr,
                    materialIndex = p.optInt("material", 0)
                )
            }
        }

        val matsArr = root.optJSONArray("materials") ?: JSONArray()
        val materials = List(matsArr.length()) { i ->
            val d = matsArr.getJSONObject(i)
            val pb = d.optJSONObject("pbrMetallicRoughness") ?: JSONObject()
            val colArr = pb.optJSONArray("baseColorFactor")
            val color = if (colArr != null) {
                floatArrayOf(
                    colArr.optDouble(0, 1.0).toFloat(),
                    colArr.optDouble(1, 1.0).toFloat(),
                    colArr.optDouble(2, 1.0).toFloat(),
                    colArr.optDouble(3, 1.0).toFloat()
                )
            } else {
                floatArrayOf(1f, 1f, 1f, 1f)
            }
            val emArr = d.optJSONArray("emissiveFactor")
            val emissive = if (emArr != null) {
                floatArrayOf(
                    emArr.optDouble(0, 0.0).toFloat(),
                    emArr.optDouble(1, 0.0).toFloat(),
                    emArr.optDouble(2, 0.0).toFloat()
                )
            } else null

            val extras = d.optJSONObject("extras")
            GlbMaterialDef(
                name = d.optString("name", "mat_$i"),
                kind = extras?.optString("kind", "misc") ?: "misc",
                color = color,
                metal = pb.optDouble("metallicFactor", 0.0).toFloat(),
                rough = pb.optDouble("roughnessFactor", 0.7).toFloat(),
                mapIndex = textureSource(pb.optJSONObject("baseColorTexture")),
                emissiveMapIndex = textureSource(d.optJSONObject("emissiveTexture")),
                emissive = emissive,
                alphaMode = d.optString("alphaMode", "OPAQUE"),
                cutoff = d.optDouble("alphaCutoff", 0.5).toFloat(),
                doubleSided = d.optBoolean("doubleSided", false)
            )
        }

        val nodesArr = root.optJSONArray("nodes") ?: JSONArray()
        val nodes = List(nodesArr.length()) { i ->
            val n = nodesArr.getJSONObject(i)
            val tr = n.optJSONArray("translation")
            val pos = if (tr != null) {
                floatArrayOf(
                    tr.optDouble(0, 0.0).toFloat(),
                    tr.optDouble(1, 0.0).toFloat(),
                    tr.optDouble(2, 0.0).toFloat()
                )
            } else floatArrayOf(0f, 0f, 0f)
            GlbNode(
                name = n.optString("name", ""),
                meshIndex = if (n.has("mesh")) n.getInt("mesh") else null,
                pos = pos
            )
        }

        return GlbAsset(
            nodes = nodes,
            meshes = meshes,
            materials = materials,
            images = images
        )
    }

    private fun computeNormals(pos: FloatArray, idx: IntArray): FloatArray {
        val nor = FloatArray(pos.size)
        var i = 0
        while (i + 2 < idx.size) {
            val ia = idx[i] * 3
            val ib = idx[i + 1] * 3
            val ic = idx[i + 2] * 3
            val ux = pos[ib] - pos[ia]
            val uy = pos[ib + 1] - pos[ia + 1]
            val uz = pos[ib + 2] - pos[ia + 2]
            val vx = pos[ic] - pos[ia]
            val vy = pos[ic + 1] - pos[ia + 1]
            val vz = pos[ic + 2] - pos[ia + 2]
            val nx = uy * vz - uz * vy
            val ny = uz * vx - ux * vz
            val nz = ux * vy - uy * vx
            nor[ia] += nx; nor[ia + 1] += ny; nor[ia + 2] += nz
            nor[ib] += nx; nor[ib + 1] += ny; nor[ib + 2] += nz
            nor[ic] += nx; nor[ic + 1] += ny; nor[ic + 2] += nz
            i += 3
        }
        var v = 0
        while (v < nor.size) {
            val l = sqrt(nor[v] * nor[v] + nor[v + 1] * nor[v + 1] + nor[v + 2] * nor[v + 2])
            if (l > 1e-6f) {
                nor[v] /= l
                nor[v + 1] /= l
                nor[v + 2] /= l
            } else {
                nor[v + 1] = 1f
            }
            v += 3
        }
        return nor
    }
}
