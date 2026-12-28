package com.example.game.gpu

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Pure Kotlin + Android SDK glTF 2.0 Binary (`.glb`) importer.
 *
 * Capabilities:
 * - Strict header (`glTF` magic, version 2) and chunk (`JSON`, `BIN`) bounds validation.
 * - Full node hierarchy (`matrix` or `T/R/S` quaternion composition) & recursive scene traversal.
 * - Mesh primitives with `POSITION`, `NORMAL` (auto-computed if omitted), `TEXCOORD_0`,
 *   optional `COLOR_0`, and `SCALAR` indices (`UNSIGNED_BYTE`, `UNSIGNED_SHORT`, `UNSIGNED_INT`).
 * - Embedded `pbrMetallicRoughness` materials (`baseColor`, `metallicRoughness`, `occlusion`,
 *   `emissive`, `alphaMode`, `alphaCutoff`, `doubleSided`) + embedded PNG/JPEG/WebP textures
 *   with safe max-dimension downsampling (`<= 2048px`).
 * - Right-handed coordinate conversion from glTF (`+Y up, +Z forward, +X left`) to RHD-3D
 *   mech-local space (`+Z up, +Y forward, +X right`, det = +1 preserving CCW winding).
 * - Automatic height scaling & ground alignment so feet sit accurately at `z = 0.0m`.
 * - Honest inspection of skins/joints/animations so static meshes are never misrepresented as rigged.
 */
object GlbModelLoader {

    private const val GLB_MAGIC = 0x46546C67 // "glTF" little-endian
    private const val CHUNK_TYPE_JSON = 0x4E4F534A // "JSON"
    private const val CHUNK_TYPE_BIN = 0x004E4942 // "BIN\0"

    private const val COMP_BYTE = 5120
    private const val COMP_UBYTE = 5121
    private const val COMP_SHORT = 5122
    private const val COMP_USHORT = 5123
    private const val COMP_UINT = 5125
    private const val COMP_FLOAT = 5126

    private const val MODE_TRIANGLES = 4

    fun parse(
        bytes: ByteArray,
        sourcePath: String,
        targetHeightMeters: Float = GlbModelAsset.TARGET_MECH_HEIGHT_METERS,
        maxFootprintMeters: Float = GlbModelAsset.MAX_HORIZONTAL_FOOTPRINT_METERS,
        maxTextureDimension: Int = GlbModelAsset.MAX_TEXTURE_DIMENSION,
    ): GlbModelAsset {
        require(bytes.size >= 20) { "GLB file too small (${bytes.size} bytes)" }

        val buf = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val magic = buf.int
        require(magic == GLB_MAGIC) { "Invalid GLB magic header: 0x${Integer.toHexString(magic)}" }

        val version = buf.int
        require(version == 2) { "Unsupported glTF binary version: $version (expected 2)" }

        val declaredLength = buf.int
        require(declaredLength in 12..bytes.size) {
            "Invalid GLB declared length $declaredLength (buffer has ${bytes.size} bytes)"
        }

        var jsonBytes: ByteArray? = null
        var binOffset = 0
        var binLength = 0

        var offset = 12
        while (offset + 8 <= declaredLength) {
            buf.position(offset)
            val chunkLen = buf.int
            val chunkType = buf.int
            val dataStart = offset + 8
            val dataEnd = dataStart + chunkLen
            require(chunkLen >= 0 && dataEnd <= declaredLength) {
                "GLB chunk out of bounds at offset $offset (len=$chunkLen)"
            }
            when (chunkType) {
                CHUNK_TYPE_JSON -> {
                    if (jsonBytes == null) {
                        jsonBytes = bytes.copyOfRange(dataStart, dataEnd)
                    }
                }
                CHUNK_TYPE_BIN -> {
                    if (binLength == 0) {
                        binOffset = dataStart
                        binLength = chunkLen
                    }
                }
            }
            offset = dataEnd
        }

        val rawJson = jsonBytes ?: error("GLB missing required JSON chunk")
        val root = JSONObject(String(rawJson, Charsets.UTF_8).trimEnd('\u0000', ' '))

        val assetObj = root.optJSONObject("asset")
        val gltfVersion = assetObj?.optString("version", "2.0") ?: "2.0"
        val generator = assetObj?.optString("generator")?.takeIf { it.isNotBlank() }

        val warnings = ArrayList<String>()
        val binSlice = if (binLength > 0) bytes.copyOfRange(binOffset, binOffset + binLength) else ByteArray(0)

        val bufferViews = parseBufferViews(root.optJSONArray("bufferViews"))
        val accessors = parseAccessors(root.optJSONArray("accessors"))
        val samplers = parseSamplers(root.optJSONArray("samplers"))
        val textures = decodeTextures(
            root = root,
            binSlice = binSlice,
            bufferViews = bufferViews,
            samplers = samplers,
            maxDimension = maxTextureDimension,
            warnings = warnings,
        )
        val materials = parseMaterials(root.optJSONArray("materials"), textures.size)

        val nodesJson = root.optJSONArray("nodes") ?: JSONArray()
        val nodeCount = nodesJson.length()
        val nodeParents = IntArray(nodeCount) { -1 }
        val nodeChildren = Array(nodeCount) { ArrayList<Int>() }
        val nodeLocalMats = Array(nodeCount) { FloatArray(16) }
        val nodeMesh = IntArray(nodeCount) { -1 }
        val nodeSkin = IntArray(nodeCount) { -1 }
        val nodeNames = Array(nodeCount) { "" }

        for (i in 0 until nodeCount) {
            val n = nodesJson.getJSONObject(i)
            nodeNames[i] = n.optString("name", "node_$i")
            nodeMesh[i] = n.optInt("mesh", -1)
            nodeSkin[i] = n.optInt("skin", -1)
            nodeLocalMats[i] = parseNodeLocalMatrix(n)
            val ch = n.optJSONArray("children")
            if (ch != null) {
                for (c in 0 until ch.length()) {
                    val ci = ch.getInt(c)
                    if (ci in 0 until nodeCount) {
                        nodeChildren[i].add(ci)
                        nodeParents[ci] = i
                    }
                }
            }
        }

        val nodeWorldMats = Array(nodeCount) { FloatArray(16) }
        val visited = BooleanArray(nodeCount)

        fun computeWorld(nodeIdx: Int, parentMat: FloatArray?) {
            if (nodeIdx !in 0 until nodeCount || visited[nodeIdx]) return
            visited[nodeIdx] = true
            val out = nodeWorldMats[nodeIdx]
            if (parentMat == null) {
                System.arraycopy(nodeLocalMats[nodeIdx], 0, out, 0, 16)
            } else {
                mulMat4(parentMat, nodeLocalMats[nodeIdx], out)
            }
            for (ci in nodeChildren[nodeIdx]) {
                computeWorld(ci, out)
            }
        }

        val rootNodes = collectRootNodes(root, nodeCount, nodeParents)
        for (ri in rootNodes) {
            computeWorld(ri, null)
        }
        for (i in 0 until nodeCount) {
            if (!visited[i]) computeWorld(i, null)
        }

        val skinsJson = root.optJSONArray("skins")
        val skinCount = skinsJson?.length() ?: 0
        val animationsJson = root.optJSONArray("animations")
        val animationNames = ArrayList<String>()
        if (animationsJson != null) {
            for (i in 0 until animationsJson.length()) {
                val a = animationsJson.optJSONObject(i)
                animationNames.add(a?.optString("name")?.takeIf { it.isNotBlank() } ?: "anim_$i")
            }
        }

        val meshesJson = root.optJSONArray("meshes") ?: JSONArray()
        class RawPrim(
            val name: String,
            val nodeIndex: Int,
            val nodeName: String,
            val materialIndex: Int,
            val vertices: FloatArray,
            val indices: IntArray,
            val isTranslucent: Boolean,
        )

        val rawPrimitives = ArrayList<RawPrim>()
        var hasSkinWeights = false
        var meshNodeCount = 0

        for (nIdx in rootNodes.flatMap { collectSubtreeOrder(it, nodeChildren) }.distinct()) {
            val meshIdx = nodeMesh[nIdx]
            if (meshIdx !in 0 until meshesJson.length()) continue
            meshNodeCount++
            val meshObj = meshesJson.getJSONObject(meshIdx)
            val meshName = meshObj.optString("name", nodeNames[nIdx])
            val primsJson = meshObj.optJSONArray("primitives") ?: continue
            val worldMat = nodeWorldMats[nIdx]
            val normalMat = computeUpper3x3InverseTranspose(worldMat)

            for (pIdx in 0 until primsJson.length()) {
                val prim = primsJson.getJSONObject(pIdx)
                val mode = prim.optInt("mode", MODE_TRIANGLES)
                if (mode != MODE_TRIANGLES) {
                    warnings.add("Skipped non-triangle primitive '$meshName[$pIdx]' (mode=$mode)")
                    continue
                }
                val attrs = prim.optJSONObject("attributes") ?: continue
                val posAccIdx = attrs.optInt("POSITION", -1)
                if (posAccIdx !in accessors.indices) continue
                if (attrs.has("JOINTS_0") && attrs.has("WEIGHTS_0")) {
                    hasSkinWeights = true
                }

                val positions = readAccessorFloats(accessors[posAccIdx], bufferViews, binSlice, expectedComps = 3)
                val vertCount = positions.size / 3
                if (vertCount < 3) continue

                val indices = if (prim.has("indices")) {
                    val iAccIdx = prim.getInt("indices")
                    if (iAccIdx in accessors.indices) {
                        readAccessorIndices(accessors[iAccIdx], bufferViews, binSlice, vertCount)
                    } else {
                        IntArray(vertCount) { it }
                    }
                } else {
                    IntArray(vertCount) { it }
                }
                if (indices.size < 3) continue

                val normAccIdx = attrs.optInt("NORMAL", -1)
                val rawNormals = if (normAccIdx in accessors.indices) {
                    readAccessorFloats(accessors[normAccIdx], bufferViews, binSlice, expectedComps = 3)
                } else {
                    null
                }

                val uvAccIdx = attrs.optInt("TEXCOORD_0", -1)
                val uvs = if (uvAccIdx in accessors.indices) {
                    readAccessorFloats(accessors[uvAccIdx], bufferViews, binSlice, expectedComps = 2)
                } else {
                    null
                }

                val colAccIdx = attrs.optInt("COLOR_0", -1)
                val rawCols = if (colAccIdx in accessors.indices) {
                    val acc = accessors[colAccIdx]
                    readAccessorFloats(acc, bufferViews, binSlice, expectedComps = acc.numComponents)
                } else {
                    null
                }
                val colComps = if (colAccIdx in accessors.indices) accessors[colAccIdx].numComponents else 3

                // Convert node-transformed glTF coordinates (+Y up, +Z fwd, +X left)
                // -> RHD-3D mech-local (+X right = -gx, +Y fwd = +gz, +Z up = +gy). Determinant = +1.
                val outVerts = FloatArray(vertCount * GlbPrimitive.VERTEX_FLOATS)
                for (v in 0 until vertCount) {
                    val px = positions[v * 3]
                    val py = positions[v * 3 + 1]
                    val pz = positions[v * 3 + 2]

                    val gx = worldMat[0] * px + worldMat[4] * py + worldMat[8] * pz + worldMat[12]
                    val gy = worldMat[1] * px + worldMat[5] * py + worldMat[9] * pz + worldMat[13]
                    val gz = worldMat[2] * px + worldMat[6] * py + worldMat[10] * pz + worldMat[14]

                    val mx = -gx
                    val my = gz
                    val mz = gy

                    val base = v * GlbPrimitive.VERTEX_FLOATS
                    outVerts[base] = mx
                    outVerts[base + 1] = my
                    outVerts[base + 2] = mz

                    if (rawNormals != null && v * 3 + 2 < rawNormals.size) {
                        val nx = rawNormals[v * 3]
                        val ny = rawNormals[v * 3 + 1]
                        val nz = rawNormals[v * 3 + 2]
                        val wnx = normalMat[0] * nx + normalMat[3] * ny + normalMat[6] * nz
                        val wny = normalMat[1] * nx + normalMat[4] * ny + normalMat[7] * nz
                        val wnz = normalMat[2] * nx + normalMat[5] * ny + normalMat[8] * nz
                        var mnx = -wnx
                        var mny = wnz
                        var mnz = wny
                        val nLen = sqrt(mnx * mnx + mny * mny + mnz * mnz)
                        if (nLen > 1e-6f) {
                            mnx /= nLen; mny /= nLen; mnz /= nLen
                        } else {
                            mnx = 0f; mny = 0f; mnz = 1f
                        }
                        outVerts[base + 3] = mnx
                        outVerts[base + 4] = mny
                        outVerts[base + 5] = mnz
                    }

                    if (uvs != null && v * 2 + 1 < uvs.size) {
                        outVerts[base + 6] = uvs[v * 2]
                        outVerts[base + 7] = uvs[v * 2 + 1]
                    }

                    if (rawCols != null && v * colComps + 2 < rawCols.size) {
                        outVerts[base + 8] = rawCols[v * colComps].coerceIn(0f, 1f)
                        outVerts[base + 9] = rawCols[v * colComps + 1].coerceIn(0f, 1f)
                        outVerts[base + 10] = rawCols[v * colComps + 2].coerceIn(0f, 1f)
                    } else {
                        outVerts[base + 8] = 1f
                        outVerts[base + 9] = 1f
                        outVerts[base + 10] = 1f
                    }
                }

                if (rawNormals == null) {
                    computeSmoothNormals(outVerts, indices)
                }

                val matIdx = prim.optInt("material", -1).let { if (it in materials.indices) it else -1 }
                val translucent = if (matIdx >= 0) materials[matIdx].alphaMode == GlbAlphaMode.BLEND else false
                rawPrimitives.add(
                    RawPrim(
                        name = "$meshName#$pIdx",
                        nodeIndex = nIdx,
                        nodeName = nodeNames[nIdx],
                        materialIndex = matIdx,
                        vertices = outVerts,
                        indices = indices,
                        isTranslucent = translucent,
                    ),
                )
            }
        }

        require(rawPrimitives.isNotEmpty()) { "GLB contained no valid triangle primitives" }

        // Compute raw bounds across all transformed primitives in mech-local space
        var minX = Float.POSITIVE_INFINITY
        var minY = Float.POSITIVE_INFINITY
        var minZ = Float.POSITIVE_INFINITY
        var maxX = Float.NEGATIVE_INFINITY
        var maxY = Float.NEGATIVE_INFINITY
        var maxZ = Float.NEGATIVE_INFINITY
        for (p in rawPrimitives) {
            val v = p.vertices
            var i = 0
            while (i < v.size) {
                val x = v[i]; val y = v[i + 1]; val z = v[i + 2]
                if (x < minX) minX = x; if (x > maxX) maxX = x
                if (y < minY) minY = y; if (y > maxY) maxY = y
                if (z < minZ) minZ = z; if (z > maxZ) maxZ = z
                i += GlbPrimitive.VERTEX_FLOATS
            }
        }
        val rawBounds = GlbBounds(minX, minY, minZ, maxX, maxY, maxZ)
        val rawHeight = rawBounds.sizeZ.coerceAtLeast(1e-4f)
        val rawHoriz = max(rawBounds.sizeX, rawBounds.sizeY).coerceAtLeast(1e-4f)
        val scale = min(targetHeightMeters / rawHeight, maxFootprintMeters / rawHoriz)
        val centerX = (minX + maxX) * 0.5f
        val centerY = (minY + maxY) * 0.5f

        var totalVerts = 0
        var totalTris = 0
        val finalPrimitives = ArrayList<GlbPrimitive>(rawPrimitives.size)
        for (rp in rawPrimitives) {
            val v = rp.vertices
            var pMinX = Float.POSITIVE_INFINITY; var pMaxX = Float.NEGATIVE_INFINITY
            var pMinY = Float.POSITIVE_INFINITY; var pMaxY = Float.NEGATIVE_INFINITY
            var pMinZ = Float.POSITIVE_INFINITY; var pMaxZ = Float.NEGATIVE_INFINITY
            var i = 0
            while (i < v.size) {
                val nx = (v[i] - centerX) * scale
                val ny = (v[i + 1] - centerY) * scale
                val nz = (v[i + 2] - minZ) * scale
                v[i] = nx
                v[i + 1] = ny
                v[i + 2] = nz
                if (nx < pMinX) pMinX = nx; if (nx > pMaxX) pMaxX = nx
                if (ny < pMinY) pMinY = ny; if (ny > pMaxY) pMaxY = ny
                if (nz < pMinZ) pMinZ = nz; if (nz > pMaxZ) pMaxZ = nz
                i += GlbPrimitive.VERTEX_FLOATS
            }
            totalVerts += v.size / GlbPrimitive.VERTEX_FLOATS
            totalTris += rp.indices.size / 3
            finalPrimitives.add(
                GlbPrimitive(
                    name = rp.name,
                    nodeIndex = rp.nodeIndex,
                    nodeName = rp.nodeName,
                    materialIndex = rp.materialIndex,
                    vertices = v,
                    indices = rp.indices,
                    pivotX = (pMinX + pMaxX) * 0.5f,
                    pivotY = (pMinY + pMaxY) * 0.5f,
                    pivotZ = (pMinZ + pMaxZ) * 0.5f,
                    isTranslucent = rp.isTranslucent,
                ),
            )
        }

        val normBounds = GlbBounds(
            minX = (minX - centerX) * scale,
            minY = (minY - centerY) * scale,
            minZ = 0f,
            maxX = (maxX - centerX) * scale,
            maxY = (maxY - centerY) * scale,
            maxZ = (maxZ - minZ) * scale,
        )

        val rigKind = when {
            skinCount > 0 && hasSkinWeights -> GlbRigKind.SKINNED_SKELETON
            meshNodeCount >= 2 -> GlbRigKind.MULTI_PART_RIGID
            else -> GlbRigKind.STATIC_SINGLE_MESH
        }

        if (rigKind == GlbRigKind.STATIC_SINGLE_MESH) {
            warnings.add("Model is a single static unrigged mesh; limb articulation is not available.")
        } else if (rigKind == GlbRigKind.SKINNED_SKELETON) {
            warnings.add("Skinned joints detected ($skinCount skins); vertex skinning shader pass is not yet mapped to MechKinematics, rendering rest pose.")
        }
        if (totalTris > 65_000) {
            warnings.add("High polygon count ($totalTris triangles) may impact mobile GPU frame time.")
        }
        if (animationNames.isEmpty()) {
            warnings.add("GLB contains no embedded animation clips.")
        }

        val totalTexBytes = textures.sumOf { it.byteCount.toLong() }
        val maxTexDim = textures.maxOfOrNull { max(it.width, it.height) } ?: 0

        val nodesInfo = (0 until nodeCount).map { idx ->
            GlbNodeInfo(
                index = idx,
                name = nodeNames[idx],
                parentIndex = nodeParents[idx],
                meshIndex = nodeMesh[idx],
                skinIndex = nodeSkin[idx],
                childIndices = nodeChildren[idx].toList(),
            )
        }

        val equipmentNote =
            "Modular 5-slot equipment meshes (helmet, core, arms, legs, feet), cosmetics, and weapon attachments are preserved in inventory/stats/saves but cannot visually swap onto an imported GLB mesh yet."

        val report = GlbInspectionReport(
            sourcePath = sourcePath,
            gltfVersion = gltfVersion,
            generator = generator,
            rigKind = rigKind,
            nodeCount = nodeCount,
            meshNodeCount = meshNodeCount,
            skinCount = skinCount,
            primitiveCount = finalPrimitives.size,
            vertexCount = totalVerts,
            triangleCount = totalTris,
            materialCount = materials.size,
            textureCount = textures.size,
            totalTextureBytes = totalTexBytes,
            maxTextureDimension = maxTexDim,
            hasAnimations = animationNames.isNotEmpty(),
            animationNames = animationNames,
            appliedScale = scale,
            rawBounds = rawBounds,
            normalizedBounds = normBounds,
            warnings = warnings,
            equipmentNote = equipmentNote,
        )

        val cacheKey = "${sourcePath}_${bytes.size}_${bytes.contentHashCode().toUInt()}"
        return GlbModelAsset(
            cacheKey = cacheKey,
            sourcePath = sourcePath,
            rigKind = rigKind,
            nodes = nodesInfo,
            primitives = finalPrimitives,
            materials = materials,
            textures = textures,
            report = report,
        )
    }

    private data class BufferViewInfo(
        val byteOffset: Int,
        val byteLength: Int,
        val byteStride: Int,
    )

    private data class AccessorInfo(
        val bufferView: Int,
        val byteOffset: Int,
        val componentType: Int,
        val count: Int,
        val type: String,
        val normalized: Boolean,
    ) {
        val numComponents: Int
            get() = when (type) {
                "SCALAR" -> 1
                "VEC2" -> 2
                "VEC3" -> 3
                "VEC4" -> 4
                "MAT2" -> 4
                "MAT3" -> 9
                "MAT4" -> 16
                else -> 1
            }

        val componentBytes: Int
            get() = when (componentType) {
                COMP_BYTE, COMP_UBYTE -> 1
                COMP_SHORT, COMP_USHORT -> 2
                COMP_UINT, COMP_FLOAT -> 4
                else -> 4
            }
    }

    private data class SamplerInfo(
        val wrapS: GlbWrapMode,
        val wrapT: GlbWrapMode,
    )

    private fun parseBufferViews(arr: JSONArray?): List<BufferViewInfo> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val bv = arr.getJSONObject(i)
            BufferViewInfo(
                byteOffset = bv.optInt("byteOffset", 0),
                byteLength = bv.getInt("byteLength"),
                byteStride = bv.optInt("byteStride", 0),
            )
        }
    }

    private fun parseAccessors(arr: JSONArray?): List<AccessorInfo> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val a = arr.getJSONObject(i)
            AccessorInfo(
                bufferView = a.optInt("bufferView", -1),
                byteOffset = a.optInt("byteOffset", 0),
                componentType = a.getInt("componentType"),
                count = a.getInt("count"),
                type = a.getString("type"),
                normalized = a.optBoolean("normalized", false),
            )
        }
    }

    private fun parseSamplers(arr: JSONArray?): List<SamplerInfo> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val s = arr.getJSONObject(i)
            SamplerInfo(
                wrapS = mapWrap(s.optInt("wrapS", 10497)),
                wrapT = mapWrap(s.optInt("wrapT", 10497)),
            )
        }
    }

    private fun mapWrap(glWrap: Int): GlbWrapMode = when (glWrap) {
        33071 -> GlbWrapMode.CLAMP_TO_EDGE
        33648 -> GlbWrapMode.MIRRORED_REPEAT
        else -> GlbWrapMode.REPEAT
    }

    private fun decodeTextures(
        root: JSONObject,
        binSlice: ByteArray,
        bufferViews: List<BufferViewInfo>,
        samplers: List<SamplerInfo>,
        maxDimension: Int,
        warnings: MutableList<String>,
    ): List<GlbTextureData> {
        val texturesJson = root.optJSONArray("textures") ?: return emptyList()
        val imagesJson = root.optJSONArray("images") ?: return emptyList()
        val out = ArrayList<GlbTextureData>(texturesJson.length())

        for (i in 0 until texturesJson.length()) {
            val texObj = texturesJson.optJSONObject(i) ?: continue
            val srcIdx = texObj.optInt("source", -1)
            if (srcIdx !in 0 until imagesJson.length()) continue
            val imgObj = imagesJson.getJSONObject(srcIdx)
            val name = texObj.optString("name").ifBlank { imgObj.optString("name", "tex_$i") }
            val samplerIdx = texObj.optInt("sampler", -1)
            val sampler = samplers.getOrNull(samplerIdx) ?: SamplerInfo(GlbWrapMode.REPEAT, GlbWrapMode.REPEAT)

            val imgBytes = extractImageBytes(imgObj, binSlice, bufferViews)
            if (imgBytes == null || imgBytes.isEmpty()) {
                warnings.add("Texture '$name' has no embedded image data; skipping.")
                continue
            }

            val boundsOpts = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size, boundsOpts)
            if (boundsOpts.outWidth <= 0 || boundsOpts.outHeight <= 0) {
                warnings.add("Texture '$name' failed header decode; skipping.")
                continue
            }
            var sampleSize = 1
            while (boundsOpts.outWidth / sampleSize > maxDimension || boundsOpts.outHeight / sampleSize > maxDimension) {
                sampleSize *= 2
            }
            val decodeOpts = BitmapFactory.Options().apply {
                inSampleSize = sampleSize
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bmp = BitmapFactory.decodeByteArray(imgBytes, 0, imgBytes.size, decodeOpts)
            if (bmp == null) {
                warnings.add("Texture '$name' failed bitmap decode; skipping.")
                continue
            }
            if (sampleSize > 1) {
                warnings.add("Texture '$name' downsampled ${sampleSize}x (${boundsOpts.outWidth}x${boundsOpts.outHeight} -> ${bmp.width}x${bmp.height}).")
            }
            out.add(
                GlbTextureData(
                    index = i,
                    name = name,
                    bitmap = bmp,
                    wrapS = sampler.wrapS,
                    wrapT = sampler.wrapT,
                    wasDownsampled = sampleSize > 1,
                ),
            )
        }
        return out
    }

    private fun extractImageBytes(
        imgObj: JSONObject,
        binSlice: ByteArray,
        bufferViews: List<BufferViewInfo>,
    ): ByteArray? {
        val bvIdx = imgObj.optInt("bufferView", -1)
        if (bvIdx in bufferViews.indices) {
            val bv = bufferViews[bvIdx]
            val end = bv.byteOffset + bv.byteLength
            if (bv.byteOffset >= 0 && end <= binSlice.size) {
                return binSlice.copyOfRange(bv.byteOffset, end)
            }
        }
        val uri = imgObj.optString("uri", "")
        if (uri.startsWith("data:") && uri.contains(";base64,")) {
            val payload = uri.substringAfter(";base64,")
            return runCatching { Base64.decode(payload, Base64.DEFAULT) }.getOrNull()
        }
        return null
    }

    private fun parseMaterials(arr: JSONArray?, loadedTextureCount: Int): List<GlbMaterial> {
        if (arr == null) return emptyList()
        return (0 until arr.length()).map { i ->
            val m = arr.getJSONObject(i)
            val pbr = m.optJSONObject("pbrMetallicRoughness")
            val bcf = pbr?.optJSONArray("baseColorFactor")
            val em = m.optJSONArray("emissiveFactor")
            val alphaStr = m.optString("alphaMode", "OPAQUE")
            val alphaMode = when (alphaStr) {
                "MASK" -> GlbAlphaMode.MASK
                "BLEND" -> GlbAlphaMode.BLEND
                else -> GlbAlphaMode.OPAQUE
            }

            fun texIndex(obj: JSONObject?, key: String): Int {
                val idx = obj?.optJSONObject(key)?.optInt("index", -1) ?: -1
                return if (idx in 0 until loadedTextureCount) idx else -1
            }

            val occObj = m.optJSONObject("occlusionTexture")
            GlbMaterial(
                index = i,
                name = m.optString("name", "mat_$i"),
                baseColorR = bcf?.optDouble(0, 1.0)?.toFloat() ?: 1f,
                baseColorG = bcf?.optDouble(1, 1.0)?.toFloat() ?: 1f,
                baseColorB = bcf?.optDouble(2, 1.0)?.toFloat() ?: 1f,
                baseColorA = bcf?.optDouble(3, 1.0)?.toFloat() ?: 1f,
                baseColorTextureIndex = texIndex(pbr, "baseColorTexture"),
                metallicFactor = pbr?.optDouble("metallicFactor", 1.0)?.toFloat() ?: 1f,
                roughnessFactor = pbr?.optDouble("roughnessFactor", 1.0)?.toFloat() ?: 1f,
                metallicRoughnessTextureIndex = texIndex(pbr, "metallicRoughnessTexture"),
                occlusionTextureIndex = texIndex(m, "occlusionTexture"),
                occlusionStrength = occObj?.optDouble("strength", 1.0)?.toFloat() ?: 1f,
                emissiveR = em?.optDouble(0, 0.0)?.toFloat() ?: 0f,
                emissiveG = em?.optDouble(1, 0.0)?.toFloat() ?: 0f,
                emissiveB = em?.optDouble(2, 0.0)?.toFloat() ?: 0f,
                emissiveTextureIndex = texIndex(m, "emissiveTexture"),
                alphaMode = alphaMode,
                alphaCutoff = m.optDouble("alphaCutoff", 0.5).toFloat(),
                doubleSided = m.optBoolean("doubleSided", false),
            )
        }
    }

    private fun parseNodeLocalMatrix(n: JSONObject): FloatArray {
        val mat = FloatArray(16)
        val mArr = n.optJSONArray("matrix")
        if (mArr != null && mArr.length() == 16) {
            for (i in 0 until 16) mat[i] = mArr.getDouble(i).toFloat()
            return mat
        }
        val tArr = n.optJSONArray("translation")
        val rArr = n.optJSONArray("rotation")
        val sArr = n.optJSONArray("scale")

        val tx = tArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
        val ty = tArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
        val tz = tArr?.optDouble(2, 0.0)?.toFloat() ?: 0f

        val qx = rArr?.optDouble(0, 0.0)?.toFloat() ?: 0f
        val qy = rArr?.optDouble(1, 0.0)?.toFloat() ?: 0f
        val qz = rArr?.optDouble(2, 0.0)?.toFloat() ?: 0f
        val qw = rArr?.optDouble(3, 1.0)?.toFloat() ?: 1f

        val sx = sArr?.optDouble(0, 1.0)?.toFloat() ?: 1f
        val sy = sArr?.optDouble(1, 1.0)?.toFloat() ?: 1f
        val sz = sArr?.optDouble(2, 1.0)?.toFloat() ?: 1f

        val xx = qx * qx; val yy = qy * qy; val zz = qz * qz
        val xy = qx * qy; val xz = qx * qz; val yz = qy * qz
        val wx = qw * qx; val wy = qw * qy; val wz = qw * qz

        mat[0] = (1f - 2f * (yy + zz)) * sx
        mat[1] = (2f * (xy + wz)) * sx
        mat[2] = (2f * (xz - wy)) * sx
        mat[3] = 0f

        mat[4] = (2f * (xy - wz)) * sy
        mat[5] = (1f - 2f * (xx + zz)) * sy
        mat[6] = (2f * (yz + wx)) * sy
        mat[7] = 0f

        mat[8] = (2f * (xz + wy)) * sz
        mat[9] = (2f * (yz - wx)) * sz
        mat[10] = (1f - 2f * (xx + yy)) * sz
        mat[11] = 0f

        mat[12] = tx
        mat[13] = ty
        mat[14] = tz
        mat[15] = 1f
        return mat
    }

    private fun collectRootNodes(root: JSONObject, nodeCount: Int, parents: IntArray): List<Int> {
        val scenes = root.optJSONArray("scenes")
        val sceneIdx = root.optInt("scene", 0)
        if (scenes != null && sceneIdx in 0 until scenes.length()) {
            val sNodes = scenes.getJSONObject(sceneIdx).optJSONArray("nodes")
            if (sNodes != null && sNodes.length() > 0) {
                return (0 until sNodes.length()).map { sNodes.getInt(it) }.filter { it in 0 until nodeCount }
            }
        }
        return (0 until nodeCount).filter { parents[it] == -1 }
    }

    private fun collectSubtreeOrder(rootIdx: Int, children: Array<ArrayList<Int>>): List<Int> {
        val out = ArrayList<Int>()
        val stack = ArrayDeque<Int>()
        stack.addLast(rootIdx)
        while (stack.isNotEmpty()) {
            val cur = stack.removeLast()
            out.add(cur)
            for (c in children[cur].asReversed()) {
                stack.addLast(c)
            }
        }
        return out
    }

    private fun readAccessorFloats(
        acc: AccessorInfo,
        bufferViews: List<BufferViewInfo>,
        binSlice: ByteArray,
        expectedComps: Int,
    ): FloatArray {
        val out = FloatArray(acc.count * expectedComps)
        if (acc.bufferView !in bufferViews.indices) return out
        val bv = bufferViews[acc.bufferView]
        val elemBytes = acc.numComponents * acc.componentBytes
        val stride = if (bv.byteStride > 0) bv.byteStride else elemBytes
        val startOffset = bv.byteOffset + acc.byteOffset
        val bb = ByteBuffer.wrap(binSlice).order(ByteOrder.LITTLE_ENDIAN)
        val compsToRead = min(acc.numComponents, expectedComps)

        for (i in 0 until acc.count) {
            val rowOff = startOffset + i * stride
            if (rowOff + compsToRead * acc.componentBytes > binSlice.size) break
            for (c in 0 until compsToRead) {
                val pos = rowOff + c * acc.componentBytes
                val v = when (acc.componentType) {
                    COMP_FLOAT -> bb.getFloat(pos)
                    COMP_UBYTE -> {
                        val u = (bb.get(pos).toInt() and 0xFF).toFloat()
                        if (acc.normalized) u / 255f else u
                    }
                    COMP_USHORT -> {
                        val u = (bb.getShort(pos).toInt() and 0xFFFF).toFloat()
                        if (acc.normalized) u / 65535f else u
                    }
                    COMP_BYTE -> {
                        val s = bb.get(pos).toFloat()
                        if (acc.normalized) max(-1f, s / 127f) else s
                    }
                    COMP_SHORT -> {
                        val s = bb.getShort(pos).toFloat()
                        if (acc.normalized) max(-1f, s / 32767f) else s
                    }
                    COMP_UINT -> (bb.getInt(pos).toLong() and 0xFFFFFFFFL).toFloat()
                    else -> 0f
                }
                out[i * expectedComps + c] = if (v.isFinite()) v else 0f
            }
        }
        return out
    }

    private fun readAccessorIndices(
        acc: AccessorInfo,
        bufferViews: List<BufferViewInfo>,
        binSlice: ByteArray,
        maxVertexCount: Int,
    ): IntArray {
        val out = IntArray(acc.count)
        if (acc.bufferView !in bufferViews.indices) return out
        val bv = bufferViews[acc.bufferView]
        val stride = if (bv.byteStride > 0) bv.byteStride else acc.componentBytes
        val startOffset = bv.byteOffset + acc.byteOffset
        val bb = ByteBuffer.wrap(binSlice).order(ByteOrder.LITTLE_ENDIAN)

        for (i in 0 until acc.count) {
            val pos = startOffset + i * stride
            if (pos + acc.componentBytes > binSlice.size) break
            val idx = when (acc.componentType) {
                COMP_UBYTE -> bb.get(pos).toInt() and 0xFF
                COMP_USHORT -> bb.getShort(pos).toInt() and 0xFFFF
                COMP_UINT -> bb.getInt(pos)
                else -> bb.getShort(pos).toInt() and 0xFFFF
            }
            out[i] = idx.coerceIn(0, (maxVertexCount - 1).coerceAtLeast(0))
        }
        return out
    }

    private fun computeSmoothNormals(verts: FloatArray, indices: IntArray) {
        val stride = GlbPrimitive.VERTEX_FLOATS
        val vertCount = verts.size / stride
        var t = 0
        while (t + 2 < indices.size) {
            val b0 = indices[t] * stride
            val b1 = indices[t + 1] * stride
            val b2 = indices[t + 2] * stride
            t += 3

            val ax = verts[b1] - verts[b0]; val ay = verts[b1 + 1] - verts[b0 + 1]; val az = verts[b1 + 2] - verts[b0 + 2]
            val bx = verts[b2] - verts[b0]; val by = verts[b2 + 1] - verts[b0 + 1]; val bz = verts[b2 + 2] - verts[b0 + 2]
            val cx = ay * bz - az * by
            val cy = az * bx - ax * bz
            val cz = ax * by - ay * bx

            verts[b0 + 3] += cx; verts[b0 + 4] += cy; verts[b0 + 5] += cz
            verts[b1 + 3] += cx; verts[b1 + 4] += cy; verts[b1 + 5] += cz
            verts[b2 + 3] += cx; verts[b2 + 4] += cy; verts[b2 + 5] += cz
        }
        for (v in 0 until vertCount) {
            val b = v * stride
            val nx = verts[b + 3]; val ny = verts[b + 4]; val nz = verts[b + 5]
            val len = sqrt(nx * nx + ny * ny + nz * nz)
            if (len > 1e-6f) {
                verts[b + 3] = nx / len; verts[b + 4] = ny / len; verts[b + 5] = nz / len
            } else {
                verts[b + 3] = 0f; verts[b + 4] = 0f; verts[b + 5] = 1f
            }
        }
    }

    private fun mulMat4(a: FloatArray, b: FloatArray, out: FloatArray) {
        for (col in 0 until 4) {
            val c = col * 4
            val b0 = b[c]; val b1 = b[c + 1]; val b2 = b[c + 2]; val b3 = b[c + 3]
            out[c] = a[0] * b0 + a[4] * b1 + a[8] * b2 + a[12] * b3
            out[c + 1] = a[1] * b0 + a[5] * b1 + a[9] * b2 + a[13] * b3
            out[c + 2] = a[2] * b0 + a[6] * b1 + a[10] * b2 + a[14] * b3
            out[c + 3] = a[3] * b0 + a[7] * b1 + a[11] * b2 + a[15] * b3
        }
    }

    private fun computeUpper3x3InverseTranspose(m: FloatArray): FloatArray {
        val a00 = m[0]; val a01 = m[4]; val a02 = m[8]
        val a10 = m[1]; val a11 = m[5]; val a12 = m[9]
        val a20 = m[2]; val a21 = m[6]; val a22 = m[10]

        val c00 = a11 * a22 - a12 * a21
        val c01 = -(a10 * a22 - a12 * a20)
        val c02 = a10 * a21 - a11 * a20
        val det = a00 * c00 + a01 * c01 + a02 * c02
        if (abs(det) < 1e-8f) {
            return floatArrayOf(1f, 0f, 0f, 0f, 1f, 0f, 0f, 0f, 1f)
        }
        val invDet = 1f / det
        val c10 = -(a01 * a22 - a02 * a21)
        val c11 = a00 * a22 - a02 * a20
        val c12 = -(a00 * a21 - a01 * a20)
        val c20 = a01 * a12 - a02 * a11
        val c21 = -(a00 * a12 - a02 * a10)
        val c22 = a00 * a11 - a01 * a10

        // Column-major inverse-transpose = cofactor / det placed as columns
        return floatArrayOf(
            c00 * invDet, c10 * invDet, c20 * invDet,
            c01 * invDet, c11 * invDet, c21 * invDet,
            c02 * invDet, c12 * invDet, c22 * invDet,
        )
    }
}
