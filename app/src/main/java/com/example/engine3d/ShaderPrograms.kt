package com.example.engine3d

import android.graphics.Bitmap
import android.opengl.GLES30
import android.opengl.GLUtils
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.nio.IntBuffer

object GlUtils {
    fun compileShader(type: Int, src: String): Int {
        val shader = GLES30.glCreateShader(type)
        GLES30.glShaderSource(shader, src)
        GLES30.glCompileShader(shader)
        val status = IntArray(1)
        GLES30.glGetShaderiv(shader, GLES30.GL_COMPILE_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetShaderInfoLog(shader)
            GLES30.glDeleteShader(shader)
            throw RuntimeException("Shader compile error: $log")
        }
        return shader
    }

    fun linkProgram(vsSrc: String, fsSrc: String): Int {
        val vs = compileShader(GLES30.GL_VERTEX_SHADER, vsSrc)
        val fs = compileShader(GLES30.GL_FRAGMENT_SHADER, fsSrc)
        val prog = GLES30.glCreateProgram()
        GLES30.glAttachShader(prog, vs)
        GLES30.glAttachShader(prog, fs)
        GLES30.glLinkProgram(prog)
        val status = IntArray(1)
        GLES30.glGetProgramiv(prog, GLES30.GL_LINK_STATUS, status, 0)
        if (status[0] == 0) {
            val log = GLES30.glGetProgramInfoLog(prog)
            GLES30.glDeleteProgram(prog)
            throw RuntimeException("Program link error: $log")
        }
        GLES30.glDeleteShader(vs)
        GLES30.glDeleteShader(fs)
        return prog
    }

    fun uploadTexture(bitmap: Bitmap?, repeat: Boolean = true): Int {
        if (bitmap == null) return 0
        val ids = IntArray(1)
        GLES30.glGenTextures(1, ids, 0)
        val id = ids[0]
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, id)
        val wrap = if (repeat) GLES30.GL_REPEAT else GLES30.GL_CLAMP_TO_EDGE
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_S, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_WRAP_T, wrap)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MIN_FILTER, GLES30.GL_LINEAR_MIPMAP_LINEAR)
        GLES30.glTexParameteri(GLES30.GL_TEXTURE_2D, GLES30.GL_TEXTURE_MAG_FILTER, GLES30.GL_LINEAR)
        GLUtils.texImage2D(GLES30.GL_TEXTURE_2D, 0, bitmap, 0)
        GLES30.glGenerateMipmap(GLES30.GL_TEXTURE_2D)
        GLES30.glBindTexture(GLES30.GL_TEXTURE_2D, 0)
        return id
    }

    fun createFloatBuffer(data: FloatArray): FloatBuffer =
        ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
            put(data)
            position(0)
        }

    fun createIntBuffer(data: IntArray): IntBuffer =
        ByteBuffer.allocateDirect(data.size * 4).order(ByteOrder.nativeOrder()).asIntBuffer().apply {
            put(data)
            position(0)
        }
}

class GpuPrimitive(
    val vao: Int,
    val vbo: Int,
    val ibo: Int,
    val indexCount: Int,
    val materialIndex: Int
)

class GpuGlbInstance(
    val asset: GlbAsset,
    val textures: IntArray,
    val meshPrimitives: List<List<GpuPrimitive>>
) {
    companion object {
        fun upload(asset: GlbAsset): GpuGlbInstance {
            val textures = IntArray(asset.images.size) { i ->
                GlUtils.uploadTexture(asset.images[i], repeat = true)
            }
            val meshPrimitives = asset.meshes.map { primList ->
                primList.map { prim ->
                    val vaos = IntArray(1)
                    val vbos = IntArray(2)
                    GLES30.glGenVertexArrays(1, vaos, 0)
                    GLES30.glGenBuffers(2, vbos, 0)

                    GLES30.glBindVertexArray(vaos[0])
                    GLES30.glBindBuffer(GLES30.GL_ARRAY_BUFFER, vbos[0])
                    val vb = GlUtils.createFloatBuffer(prim.vertices)
                    GLES30.glBufferData(GLES30.GL_ARRAY_BUFFER, prim.vertices.size * 4, vb, GLES30.GL_STATIC_DRAW)

                    val stride = 8 * 4
                    GLES30.glEnableVertexAttribArray(0)
                    GLES30.glVertexAttribPointer(0, 3, GLES30.GL_FLOAT, false, stride, 0)
                    GLES30.glEnableVertexAttribArray(1)
                    GLES30.glVertexAttribPointer(1, 3, GLES30.GL_FLOAT, false, stride, 3 * 4)
                    GLES30.glEnableVertexAttribArray(2)
                    GLES30.glVertexAttribPointer(2, 2, GLES30.GL_FLOAT, false, stride, 6 * 4)

                    GLES30.glBindBuffer(GLES30.GL_ELEMENT_ARRAY_BUFFER, vbos[1])
                    val ib = GlUtils.createIntBuffer(prim.indices)
                    GLES30.glBufferData(GLES30.GL_ELEMENT_ARRAY_BUFFER, prim.indices.size * 4, ib, GLES30.GL_STATIC_DRAW)

                    GLES30.glBindVertexArray(0)
                    GpuPrimitive(vaos[0], vbos[0], vbos[1], prim.indices.size, prim.materialIndex)
                }
            }
            return GpuGlbInstance(asset, textures, meshPrimitives)
        }
    }

    fun release() {
        textures.forEach { if (it != 0) GLES30.glDeleteTextures(1, intArrayOf(it), 0) }
        meshPrimitives.flatten().forEach {
            GLES30.glDeleteVertexArrays(1, intArrayOf(it.vao), 0)
            GLES30.glDeleteBuffers(2, intArrayOf(it.vbo, it.ibo), 0)
        }
    }
}

class PbrLitShader {
    val program: Int = GlUtils.linkProgram(VS, FS)

    val uMvp = GLES30.glGetUniformLocation(program, "uMvp")
    val uModel = GLES30.glGetUniformLocation(program, "uModel")
    val uCamPos = GLES30.glGetUniformLocation(program, "uCamPos")
    val uBaseColor = GLES30.glGetUniformLocation(program, "uBaseColor")
    val uMetalRoughClear = GLES30.glGetUniformLocation(program, "uMetalRoughClear")
    val uEnvIntensity = GLES30.glGetUniformLocation(program, "uEnvIntensity")
    val uHasMap = GLES30.glGetUniformLocation(program, "uHasMap")
    val uMap = GLES30.glGetUniformLocation(program, "uMap")
    val uHasEmissiveMap = GLES30.glGetUniformLocation(program, "uHasEmissiveMap")
    val uEmissiveMap = GLES30.glGetUniformLocation(program, "uEmissiveMap")
    val uEmissive = GLES30.glGetUniformLocation(program, "uEmissive")
    val uAlphaCutoff = GLES30.glGetUniformLocation(program, "uAlphaCutoff")

    val uSunDir = GLES30.glGetUniformLocation(program, "uSunDir")
    val uSunColor = GLES30.glGetUniformLocation(program, "uSunColor")
    val uHemiSky = GLES30.glGetUniformLocation(program, "uHemiSky")
    val uHemiGround = GLES30.glGetUniformLocation(program, "uHemiGround")
    val uSkyTop = GLES30.glGetUniformLocation(program, "uSkyTop")
    val uSkyHor = GLES30.glGetUniformLocation(program, "uSkyHor")
    val uFogColor = GLES30.glGetUniformLocation(program, "uFogColor")
    val uFogDensity = GLES30.glGetUniformLocation(program, "uFogDensity")
    val uShowroom = GLES30.glGetUniformLocation(program, "uShowroom")
    val uExposure = GLES30.glGetUniformLocation(program, "uExposure")

    companion object {
        private const val VS = """#version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec3 aNor;
            layout(location = 2) in vec2 aUv;
            uniform mat4 uMvp;
            uniform mat4 uModel;
            out vec3 vWorldPos;
            out vec3 vNormal;
            out vec2 vUv;
            void main() {
                vec4 wp = uModel * vec4(aPos, 1.0);
                vWorldPos = wp.xyz;
                vNormal = mat3(uModel) * aNor;
                vUv = aUv;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val FS = """#version 300 es
            precision highp float;
            in vec3 vWorldPos;
            in vec3 vNormal;
            in vec2 vUv;

            uniform vec3 uCamPos;
            uniform vec4 uBaseColor;
            uniform vec3 uMetalRoughClear;
            uniform float uEnvIntensity;
            uniform int uHasMap;
            uniform sampler2D uMap;
            uniform int uHasEmissiveMap;
            uniform sampler2D uEmissiveMap;
            uniform vec3 uEmissive;
            uniform float uAlphaCutoff;

            uniform vec3 uSunDir;
            uniform vec3 uSunColor;
            uniform vec3 uHemiSky;
            uniform vec3 uHemiGround;
            uniform vec3 uSkyTop;
            uniform vec3 uSkyHor;
            uniform vec3 uFogColor;
            uniform float uFogDensity;
            uniform float uShowroom;
            uniform float uExposure;

            out vec4 fragColor;

            vec3 sampleEnv(vec3 R, float rough) {
                float h = clamp(R.y, -0.3, 1.0);
                vec3 sky = mix(uSkyHor, uSkyTop, pow(max(h, 0.0), 0.55));
                sky = mix(sky, uSkyHor * 0.35, smoothstep(0.0, -0.3, R.y));
                if (uShowroom > 0.5) {
                    // Dramatic workshop overhead softboxes + warm/cyan industrial tubes
                    float topBox = smoothstep(0.62, 0.96, R.y);
                    float strip1 = pow(max(dot(R, normalize(vec3(0.0, 0.92, 0.38))), 0.0), 18.0);
                    float sideWarm = pow(max(dot(R, normalize(vec3(-0.82, 0.24, -0.52))), 0.0), 10.0);
                    float sideCyan = pow(max(dot(R, normalize(vec3(0.82, 0.28, -0.50))), 0.0), 10.0);
                    float frontKey = pow(max(dot(R, normalize(vec3(0.35, 0.42, 0.84))), 0.0), 14.0);
                    sky = mix(vec3(0.04, 0.06, 0.09), vec3(0.96, 0.98, 1.0), topBox * 0.92)
                        + vec3(1.0, 0.96, 0.88) * strip1 * 0.9
                        + vec3(0.85, 0.92, 1.0) * frontKey * 0.55
                        + vec3(1.0, 0.42, 0.14) * sideWarm * 1.15
                        + vec3(0.18, 0.68, 1.0) * sideCyan * 1.15;
                } else {
                    float s = max(dot(R, normalize(uSunDir)), 0.0);
                    sky += uSunColor * pow(s, mix(140.0, 8.0, rough)) * (1.0 - rough * 0.7);
                }
                return sky;
            }

            void main() {
                vec4 albedo = uBaseColor;
                if (uHasMap == 1) {
                    vec4 tex = texture(uMap, vUv);
                    albedo *= tex;
                }
                if (uAlphaCutoff > 0.0 && albedo.a < uAlphaCutoff) discard;

                vec3 N = normalize(vNormal);
                if (!gl_FrontFacing) N = -N;
                vec3 V = normalize(uCamPos - vWorldPos);
                vec3 L = normalize(uSunDir);
                vec3 H = normalize(L + V);

                float metal = clamp(uMetalRoughClear.x, 0.0, 1.0);
                float rough = clamp(uMetalRoughClear.y, 0.04, 1.0);
                float clear = clamp(uMetalRoughClear.z, 0.0, 1.0);

                // Wet garage floor mode (uShowroom > 1.5): concrete albedo + puddle wetness mask in tex.a
                float wetMask = 0.0;
                if (uShowroom > 1.5) {
                    wetMask = clamp(1.0 - albedo.a, 0.0, 1.0);
                    rough = mix(0.68, 0.08, wetMask);
                }

                float ndotl = max(dot(N, L), 0.0);
                float ndotv = max(dot(N, V), 0.001);
                float ndoth = max(dot(N, H), 0.0);

                vec3 hemi = mix(uHemiGround, uHemiSky, N.y * 0.5 + 0.5);
                vec3 diffColor = albedo.rgb * (1.0 - metal);
                vec3 directDiff = diffColor * uSunColor * ndotl * 0.65;
                vec3 ambientDiff = diffColor * hemi;

                float specPow = mix(220.0, 8.0, rough * rough);
                float spec = pow(ndoth, specPow) * mix(0.9, 0.08, rough);
                vec3 F0 = mix(vec3(0.04), albedo.rgb, metal);
                float fresnel = pow(1.0 - ndotv, 4.0);
                vec3 F = F0 + (1.0 - F0) * fresnel;

                vec3 R = reflect(-V, N);
                vec3 env = sampleEnv(R, rough) * uEnvIntensity;
                vec3 specTerm = F * env * (0.45 + 0.55 * (1.0 - rough)) + F * uSunColor * spec;

                // Clearcoat layer for glossy/metallic/pearl car paints
                if (clear > 0.01) {
                    float ccSpec = pow(ndoth, 280.0) * 1.45;
                    float ccFres = 0.04 + 0.96 * pow(1.0 - ndotv, 5.0);
                    specTerm += clear * ccFres * sampleEnv(R, 0.06) * 0.95 + clear * uSunColor * ccSpec * 0.50;
                }

                // Subtle rim light + overhead bay spot pool in workshop showroom
                vec3 rim = vec3(0.0);
                if (uShowroom > 0.5) {
                    float r1 = pow(max(dot(N, normalize(vec3(0.75, 0.3, -0.55))), 0.0), 2.0);
                    float r2 = pow(max(dot(N, normalize(vec3(-0.75, 0.3, -0.55))), 0.0), 2.0);
                    rim = vec3(0.2, 0.65, 1.0) * r1 * 0.38 + vec3(1.0, 0.42, 0.16) * r2 * 0.38;
                }

                vec3 emissive = uEmissive;
                if (uHasEmissiveMap == 1) {
                    emissive *= texture(uEmissiveMap, vUv).rgb;
                }

                vec3 color = ambientDiff + directDiff + specTerm + rim + emissive;

                // Overhead warm spotlight pool on concrete floor
                float outAlpha = albedo.a;
                if (uShowroom > 1.5) {
                    float rDist = length(vWorldPos.xz);
                    float spotPool = exp(-rDist * rDist * 0.065);
                    color += vec3(0.16, 0.17, 0.20) * spotPool;
                    float puddleRefl = mix(0.76, 0.46, wetMask) * (1.0 - fresnel * 0.35);
                    outAlpha = clamp(puddleRefl, 0.38, 0.86);
                }

                // ACES-like filmic tone mapping
                color *= uExposure;
                color = (color * (2.51 * color + 0.03)) / (color * (2.43 * color + 0.59) + 0.14);
                color = clamp(color, 0.0, 1.0);

                // Exponential squared fog (matches Three.js FogExp2)
                if (uFogDensity > 0.0) {
                    float dist = length(uCamPos - vWorldPos);
                    float fogF = 1.0 - exp(-uFogDensity * uFogDensity * dist * dist);
                    color = mix(color, uFogColor, clamp(fogF, 0.0, 1.0));
                }

                fragColor = vec4(color, outAlpha);
            }
        """
    }
}

class SkyShader {
    val program: Int = GlUtils.linkProgram(VS, FS)
    val uMvp = GLES30.glGetUniformLocation(program, "uMvp")
    val uTop = GLES30.glGetUniformLocation(program, "uTop")
    val uHor = GLES30.glGetUniformLocation(program, "uHor")
    val uSun = GLES30.glGetUniformLocation(program, "uSun")
    val uSunDir = GLES30.glGetUniformLocation(program, "uSunDir")
    val uSunK = GLES30.glGetUniformLocation(program, "uSunK")

    companion object {
        private const val VS = """#version 300 es
            layout(location = 0) in vec3 aPos;
            uniform mat4 uMvp;
            out vec3 vD;
            void main() {
                vD = normalize(aPos);
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val FS = """#version 300 es
            precision highp float;
            uniform vec3 uTop;
            uniform vec3 uHor;
            uniform vec3 uSun;
            uniform vec3 uSunDir;
            uniform float uSunK;
            in vec3 vD;
            out vec4 fragColor;
            void main() {
                vec3 d = normalize(vD);
                float h = clamp(d.y, -0.2, 1.0);
                vec3 c = mix(uHor, uTop, pow(max(h, 0.0), 0.55));
                c = mix(c, uHor * 0.55, smoothstep(0.0, -0.2, d.y));
                float s = max(dot(d, normalize(uSunDir)), 0.0);
                c += uSun * (pow(s, 700.0) * 2.5 + pow(s, 12.0) * 0.35 * uSunK + pow(s, 3.0) * 0.12 * uSunK);
                fragColor = vec4(clamp(c, 0.0, 1.0), 1.0);
            }
        """
    }
}

class RainShader {
    val program: Int = GlUtils.linkProgram(VS, FS)
    val uVp = GLES30.glGetUniformLocation(program, "uVp")
    val uT = GLES30.glGetUniformLocation(program, "uT")
    val uCam = GLES30.glGetUniformLocation(program, "uCam")
    val uBox = GLES30.glGetUniformLocation(program, "uBox")
    val uI = GLES30.glGetUniformLocation(program, "uI")

    companion object {
        private const val VS = """#version 300 es
            layout(location = 0) in vec3 aSeed;
            layout(location = 1) in float aEnd;
            uniform mat4 uVp;
            uniform float uT;
            uniform vec3 uCam;
            uniform vec3 uBox;
            out float vA;
            void main() {
                vec3 p = aSeed * uBox;
                p.y -= uT * 28.0;
                p.x += uT * 2.0;
                vec3 q = mod(p - uCam + uBox * 0.5, uBox) - uBox * 0.5;
                vec3 w = q + uCam;
                w.y += aEnd * 0.9;
                w.x += aEnd * 0.07;
                vA = 1.0 - clamp(length(q) / (uBox.x * 0.5), 0.0, 1.0);
                gl_Position = uVp * vec4(w, 1.0);
            }
        """

        private const val FS = """#version 300 es
            precision mediump float;
            uniform float uI;
            in float vA;
            out vec4 fragColor;
            void main() {
                fragColor = vec4(0.82, 0.88, 0.96, 0.42 * vA * uI);
            }
        """
    }
}

class FxShader {
    val program: Int = GlUtils.linkProgram(VS, FS)
    val uMvp = GLES30.glGetUniformLocation(program, "uMvp")
    val uColor = GLES30.glGetUniformLocation(program, "uColor")
    val uHasMap = GLES30.glGetUniformLocation(program, "uHasMap")
    val uMap = GLES30.glGetUniformLocation(program, "uMap")
    val uRadialGlow = GLES30.glGetUniformLocation(program, "uRadialGlow")

    companion object {
        private const val VS = """#version 300 es
            layout(location = 0) in vec3 aPos;
            layout(location = 1) in vec2 aUv;
            layout(location = 2) in float aAlpha;
            uniform mat4 uMvp;
            out vec2 vUv;
            out float vAlpha;
            void main() {
                vUv = aUv;
                vAlpha = aAlpha;
                gl_Position = uMvp * vec4(aPos, 1.0);
            }
        """

        private const val FS = """#version 300 es
            precision mediump float;
            uniform vec4 uColor;
            uniform int uHasMap;
            uniform sampler2D uMap;
            uniform int uRadialGlow;
            in vec2 vUv;
            in float vAlpha;
            out vec4 fragColor;
            void main() {
                vec4 c = uColor;
                c.a *= vAlpha;
                if (uHasMap == 1) {
                    c *= texture(uMap, vUv);
                } else if (uRadialGlow == 1) {
                    float d = length(vUv - vec2(0.5)) * 2.0;
                    float g = clamp(1.0 - d, 0.0, 1.0);
                    c.a *= g * g;
                }
                if (c.a <= 0.005) discard;
                fragColor = c;
            }
        """
    }
}
