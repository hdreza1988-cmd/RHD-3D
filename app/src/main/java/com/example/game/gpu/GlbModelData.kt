package com.example.game.gpu

import android.graphics.Bitmap
import kotlin.math.ceil

/**
 * Honest classification of an imported glTF 2.0 model's articulation capability.
 */
enum class GlbRigKind(val label: String) {
    /** Model includes glTF skinning joints/weights (`skins` + `JOINTS_0`/`WEIGHTS_0`). */
    SKINNED_SKELETON("Skinned skeleton"),

    /** Model is unskinned, but contains multiple distinct mesh nodes movable via local transforms. */
    MULTI_PART_RIGID("Multi-part rigid hierarchy"),

    /** Model is a single static unrigged mesh — limbs cannot be independently animated. */
    STATIC_SINGLE_MESH("Static unrigged mesh"),
}

enum class GlbAlphaMode(val glCode: Int) {
    OPAQUE(0),
    MASK(1),
    BLEND(2),
}

enum class GlbWrapMode(val glEnum: Int) {
    REPEAT(10497), // GL_REPEAT
    CLAMP_TO_EDGE(33071), // GL_CLAMP_TO_EDGE
    MIRRORED_REPEAT(33648), // GL_MIRRORED_REPEAT
}

class GlbTextureData(
    val index: Int,
    val name: String,
    val bitmap: Bitmap,
    val wrapS: GlbWrapMode = GlbWrapMode.REPEAT,
    val wrapT: GlbWrapMode = GlbWrapMode.REPEAT,
    val wasDownsampled: Boolean = false,
) {
    val width: Int get() = bitmap.width
    val height: Int get() = bitmap.height
    val byteCount: Int get() = bitmap.allocationByteCount.coerceAtLeast(bitmap.byteCount)

    fun recycle() {
        if (!bitmap.isRecycled) {
            bitmap.recycle()
        }
    }
}

data class GlbMaterial(
    val index: Int,
    val name: String,
    val baseColorR: Float = 1f,
    val baseColorG: Float = 1f,
    val baseColorB: Float = 1f,
    val baseColorA: Float = 1f,
    val baseColorTextureIndex: Int = -1,
    val metallicFactor: Float = 1f,
    val roughnessFactor: Float = 1f,
    val metallicRoughnessTextureIndex: Int = -1,
    val occlusionTextureIndex: Int = -1,
    val occlusionStrength: Float = 1f,
    val emissiveR: Float = 0f,
    val emissiveG: Float = 0f,
    val emissiveB: Float = 0f,
    val emissiveTextureIndex: Int = -1,
    val alphaMode: GlbAlphaMode = GlbAlphaMode.OPAQUE,
    val alphaCutoff: Float = 0.5f,
    val doubleSided: Boolean = false,
)

/**
 * Chunk of a GLB primitive guaranteed to fit within `GL_UNSIGNED_SHORT` indices (`<= 65,535` vertices)
 * for universal compatibility across both OpenGL ES 2.0 and ES 3.0 hardware without extensions.
 */
class GlbDrawChunk(
    val vertices: FloatArray,
    val indices: ShortArray,
) {
    val vertexCount: Int get() = vertices.size / GlbPrimitive.VERTEX_FLOATS
    val triangleCount: Int get() = indices.size / 3
}

/**
 * One glTF 2.0 mesh primitive baked into normalized RHD-3D mech-local coordinates
 * (`+X = right`, `+Y = forward`, `+Z = up`, feet grounded at `z = 0`).
 *
 * Interleaved vertex layout (11 floats = 44 bytes):
 *   [0..2]  position (px, py, pz)
 *   [3..5]  unit normal (nx, ny, nz)
 *   [6..7]  texcoord0 (u, v)
 *   [8..10] vertex color RGB (cr, cg, cb) — defaults to (1,1,1) if absent
 */
class GlbPrimitive(
    val name: String,
    val nodeIndex: Int,
    val nodeName: String,
    val materialIndex: Int,
    val vertices: FloatArray,
    val indices: IntArray,
    val pivotX: Float,
    val pivotY: Float,
    val pivotZ: Float,
    val isTranslucent: Boolean,
) {
    val vertexCount: Int get() = vertices.size / VERTEX_FLOATS
    val triangleCount: Int get() = indices.size / 3

    /** Lazily splits large meshes into ES 2.0-safe `<= 65,535` vertex indexed chunks. */
    val drawChunks: List<GlbDrawChunk> by lazy { splitIntoU16Chunks(vertices, indices) }

    companion object {
        const val VERTEX_FLOATS = 11
        const val STRIDE_BYTES = VERTEX_FLOATS * 4
        const val MAX_CHUNK_VERTICES = 65_000

        /**
         * Splits an indexed triangle mesh into one or more sub-meshes with at most
         * [MAX_CHUNK_VERTICES] vertices per chunk so `ShortArray` (`GL_UNSIGNED_SHORT`)
         * indices work on every OpenGL ES 2.0 and ES 3.0 GPU without extensions.
         */
        fun splitIntoU16Chunks(vertices: FloatArray, indices: IntArray): List<GlbDrawChunk> {
            val totalVerts = vertices.size / VERTEX_FLOATS
            if (totalVerts <= 0 || indices.size < 3) return emptyList()
            if (totalVerts <= MAX_CHUNK_VERTICES) {
                val s = ShortArray(indices.size) { indices[it].toShort() }
                return listOf(GlbDrawChunk(vertices, s))
            }

            val chunks = ArrayList<GlbDrawChunk>(ceil(totalVerts / MAX_CHUNK_VERTICES.toDouble()).toInt())
            val remap = HashMap<Int, Int>(MAX_CHUNK_VERTICES)
            val chunkVerts = ArrayList<Float>(MAX_CHUNK_VERTICES * VERTEX_FLOATS)
            val chunkInds = ArrayList<Short>(MAX_CHUNK_VERTICES * 3)

            fun flush() {
                if (chunkInds.isEmpty()) return
                val vArr = FloatArray(chunkVerts.size)
                for (i in chunkVerts.indices) vArr[i] = chunkVerts[i]
                val iArr = ShortArray(chunkInds.size)
                for (i in chunkInds.indices) iArr[i] = chunkInds[i]
                chunks.add(GlbDrawChunk(vArr, iArr))
                remap.clear()
                chunkVerts.clear()
                chunkInds.clear()
            }

            var t = 0
            while (t + 2 < indices.size) {
                val i0 = indices[t]
                val i1 = indices[t + 1]
                val i2 = indices[t + 2]
                t += 3
                val newCount = (if (i0 in remap) 0 else 1) +
                    (if (i1 in remap) 0 else 1) +
                    (if (i2 in remap) 0 else 1)
                if (remap.size + newCount > MAX_CHUNK_VERTICES) {
                    flush()
                }
                for (orig in intArrayOf(i0, i1, i2)) {
                    val mapped = remap[orig] ?: run {
                        val next = remap.size
                        remap[orig] = next
                        val base = orig * VERTEX_FLOATS
                        for (k in 0 until VERTEX_FLOATS) {
                            chunkVerts.add(vertices[base + k])
                        }
                        next
                    }
                    chunkInds.add(mapped.toShort())
                }
            }
            flush()
            return chunks
        }
    }
}

data class GlbNodeInfo(
    val index: Int,
    val name: String,
    val parentIndex: Int,
    val meshIndex: Int,
    val skinIndex: Int,
    val childIndices: List<Int>,
)

data class GlbBounds(
    val minX: Float,
    val minY: Float,
    val minZ: Float,
    val maxX: Float,
    val maxY: Float,
    val maxZ: Float,
) {
    val sizeX: Float get() = maxX - minX
    val sizeY: Float get() = maxY - minY
    val sizeZ: Float get() = maxZ - minZ
}

data class GlbInspectionReport(
    val sourcePath: String,
    val gltfVersion: String,
    val generator: String?,
    val rigKind: GlbRigKind,
    val nodeCount: Int,
    val meshNodeCount: Int,
    val skinCount: Int,
    val primitiveCount: Int,
    val vertexCount: Int,
    val triangleCount: Int,
    val materialCount: Int,
    val textureCount: Int,
    val totalTextureBytes: Long,
    val maxTextureDimension: Int,
    val hasAnimations: Boolean,
    val animationNames: List<String>,
    val appliedScale: Float,
    val rawBounds: GlbBounds,
    val normalizedBounds: GlbBounds,
    val warnings: List<String>,
    val equipmentNote: String,
)

class GlbModelAsset(
    val cacheKey: String,
    val sourcePath: String,
    val rigKind: GlbRigKind,
    val nodes: List<GlbNodeInfo>,
    val primitives: List<GlbPrimitive>,
    val materials: List<GlbMaterial>,
    val textures: List<GlbTextureData>,
    val report: GlbInspectionReport,
) {
    fun release() {
        textures.forEach { it.recycle() }
    }

    companion object {
        const val TARGET_MECH_HEIGHT_METERS = 1.92f
        const val MAX_HORIZONTAL_FOOTPRINT_METERS = 2.05f
        const val MAX_TEXTURE_DIMENSION = 2048
    }
}

sealed interface GlbLoadState {
    data object NotLoaded : GlbLoadState
    data class Missing(val searchedPaths: List<String>) : GlbLoadState
    data class Loaded(val asset: GlbModelAsset) : GlbLoadState
    data class Failed(val path: String, val reason: String) : GlbLoadState
}
