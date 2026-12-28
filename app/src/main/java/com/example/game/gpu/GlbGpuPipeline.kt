package com.example.game.gpu

import android.opengl.GLES20
import android.opengl.GLUtils
import android.util.Log
import com.example.game.character.CharacterPose
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.sin

/**
 * Dedicated OpenGL ES 2.0/3.0 resource & draw pipeline for imported glTF 2.0 `.glb` assets.
 *
 * Lives strictly on the [MechGpuRenderer] GL worker thread. Uploads vertex/index chunks
 * (`<= 65,000` verts each for universal ES 2.0 support) and embedded textures once per
 * [GlbModelAsset.cacheKey], avoiding any per-frame texture or mesh allocations.
 */
internal class GlbGpuPipeline {

    private class GpuChunk(
        val vboId: Int,
        val iboId: Int,
        val indexCount: Int,
    )

    private class GpuPrimitiveEntry(
        val primitive: GlbPrimitive,
        val chunks: List<GpuChunk>,
    )

    private class GpuGlbBundle(
        val key: String,
        val entries: List<GpuPrimitiveEntry>,
        val textureIds: IntArray,
        val materials: List<GlbMaterial>,
    )

    private var programId = 0
    private var initAttempted = false
    private var initFailed = false

    private var attrPos = -1
    private var attrNormal = -1
    private var attrTexCoord = -1
    private var attrColor = -1

    private var unifViewProj = -1
    private var unifModel = -1
    private var unifWorldRot = -1
    private var unifLightDir = -1
    private var unifViewDir = -1
    private var unifLightTint = -1
    private var unifNightFactor = -1

    private var unifBaseColorFactor = -1
    private var unifMetallicFactor = -1
    private var unifRoughnessFactor = -1
    private var unifOcclusionStrength = -1
    private var unifEmissiveFactor = -1
    private var unifAlphaMode = -1
    private var unifAlphaCutoff = -1
    private var unifDoubleSided = -1

    private var unifHasBaseColorTex = -1
    private var unifBaseColorTex = -1
    private var unifHasMrTex = -1
    private var unifMrTex = -1
    private var unifHasOccTex = -1
    private var unifOccTex = -1
    private var unifHasEmissiveTex = -1
    private var unifEmissiveTex = -1

    private val bundleCache = HashMap<String, GpuGlbBundle>()
    private val modelMat = FloatArray(16)
    private val tmpClip = FloatArray(4)
    private val defaultMaterial = GlbMaterial(index = -1, name = "default")

    fun ensureInitialized(compileShader: (Int, String) -> Int): Boolean {
        if (programId != 0) return true
        if (initAttempted && initFailed) return false
        initAttempted = true

        val vs = compileShader(GLES20.GL_VERTEX_SHADER, MechShaders.GLB_VERTEX_SHADER)
        val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, MechShaders.GLB_FRAGMENT_SHADER)
        if (vs == 0 || fs == 0) {
            if (vs != 0) GLES20.glDeleteShader(vs)
            if (fs != 0) GLES20.glDeleteShader(fs)
            initFailed = true
            return false
        }

        val prog = GLES20.glCreateProgram()
        GLES20.glAttachShader(prog, vs)
        GLES20.glAttachShader(prog, fs)
        GLES20.glLinkProgram(prog)
        val linked = IntArray(1)
        GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linked, 0)
        GLES20.glDeleteShader(vs)
        GLES20.glDeleteShader(fs)
        if (linked[0] == 0) {
            Log.w(TAG, "GLB shader link failed: ${GLES20.glGetProgramInfoLog(prog)}")
            GLES20.glDeleteProgram(prog)
            initFailed = true
            return false
        }

        attrPos = GLES20.glGetAttribLocation(prog, "aPosition")
        attrNormal = GLES20.glGetAttribLocation(prog, "aNormal")
        attrTexCoord = GLES20.glGetAttribLocation(prog, "aTexCoord")
        attrColor = GLES20.glGetAttribLocation(prog, "aColor")

        unifViewProj = GLES20.glGetUniformLocation(prog, "uViewProj")
        unifModel = GLES20.glGetUniformLocation(prog, "uModel")
        unifWorldRot = GLES20.glGetUniformLocation(prog, "uWorldRot")
        unifLightDir = GLES20.glGetUniformLocation(prog, "uLightDir")
        unifViewDir = GLES20.glGetUniformLocation(prog, "uViewDir")
        unifLightTint = GLES20.glGetUniformLocation(prog, "uLightTint")
        unifNightFactor = GLES20.glGetUniformLocation(prog, "uNightFactor")

        unifBaseColorFactor = GLES20.glGetUniformLocation(prog, "uBaseColorFactor")
        unifMetallicFactor = GLES20.glGetUniformLocation(prog, "uMetallicFactor")
        unifRoughnessFactor = GLES20.glGetUniformLocation(prog, "uRoughnessFactor")
        unifOcclusionStrength = GLES20.glGetUniformLocation(prog, "uOcclusionStrength")
        unifEmissiveFactor = GLES20.glGetUniformLocation(prog, "uEmissiveFactor")
        unifAlphaMode = GLES20.glGetUniformLocation(prog, "uAlphaMode")
        unifAlphaCutoff = GLES20.glGetUniformLocation(prog, "uAlphaCutoff")
        unifDoubleSided = GLES20.glGetUniformLocation(prog, "uDoubleSided")

        unifHasBaseColorTex = GLES20.glGetUniformLocation(prog, "uHasBaseColorTex")
        unifBaseColorTex = GLES20.glGetUniformLocation(prog, "uBaseColorTex")
        unifHasMrTex = GLES20.glGetUniformLocation(prog, "uHasMrTex")
        unifMrTex = GLES20.glGetUniformLocation(prog, "uMetallicRoughnessTex")
        unifHasOccTex = GLES20.glGetUniformLocation(prog, "uHasOcclusionTex")
        unifOccTex = GLES20.glGetUniformLocation(prog, "uOcclusionTex")
        unifHasEmissiveTex = GLES20.glGetUniformLocation(prog, "uHasEmissiveTex")
        unifEmissiveTex = GLES20.glGetUniformLocation(prog, "uEmissiveTex")

        val attrsOk = attrPos >= 0 && attrNormal >= 0 && attrTexCoord >= 0 && attrColor >= 0
        if (!attrsOk || unifViewProj < 0 || unifModel < 0 || unifWorldRot < 0) {
            Log.w(TAG, "GLB shader missing required bindings")
            GLES20.glDeleteProgram(prog)
            initFailed = true
            return false
        }

        programId = prog
        return true
    }

    fun drawAsset(
        asset: GlbModelAsset,
        pose: CharacterPose,
        viewProjMatrix: FloatArray,
        worldRotMatrix: FloatArray,
        viewDir: FloatArray,
        sunDirX: Float,
        sunDirY: Float,
        sunDirZ: Float,
        lightTintArgb: Int,
        nightFactor: Float,
    ) {
        val gpuBundle = bundleCache[asset.cacheKey] ?: uploadAsset(asset).also {
            bundleCache[asset.cacheKey] = it
        }

        GLES20.glUseProgram(programId)
        GLES20.glUniformMatrix4fv(unifViewProj, 1, false, viewProjMatrix, 0)
        GLES20.glUniformMatrix3fv(unifWorldRot, 1, false, worldRotMatrix, 0)
        GLES20.glUniform3f(unifLightDir, sunDirX, sunDirY, sunDirZ)
        GLES20.glUniform3f(unifViewDir, viewDir[0], viewDir[1], viewDir[2])
        val tr = ((lightTintArgb ushr 16) and 0xFF) / 255f
        val tg = ((lightTintArgb ushr 8) and 0xFF) / 255f
        val tb = (lightTintArgb and 0xFF) / 255f
        GLES20.glUniform3f(unifLightTint, tr, tg, tb)
        GLES20.glUniform1f(unifNightFactor, nightFactor.coerceIn(0f, 1f))

        GLES20.glUniform1i(unifBaseColorTex, 0)
        GLES20.glUniform1i(unifMrTex, 1)
        GLES20.glUniform1i(unifOccTex, 2)
        GLES20.glUniform1i(unifEmissiveTex, 3)

        GLES20.glEnableVertexAttribArray(attrPos)
        GLES20.glEnableVertexAttribArray(attrNormal)
        GLES20.glEnableVertexAttribArray(attrTexCoord)
        GLES20.glEnableVertexAttribArray(attrColor)

        val opaqueEntries = ArrayList<GpuPrimitiveEntry>()
        val blendEntries = ArrayList<GpuPrimitiveEntry>()
        for (entry in gpuBundle.entries) {
            if (entry.primitive.isTranslucent) blendEntries.add(entry) else opaqueEntries.add(entry)
        }

        // Pass 1: OPAQUE + MASK with depth write & no blending
        GLES20.glDisable(GLES20.GL_BLEND)
        GLES20.glDepthMask(true)
        for (entry in opaqueEntries) {
            drawEntry(entry, gpuBundle, asset.rigKind, pose, viewProjMatrix)
        }

        // Pass 2: BLEND sorted back-to-front by pivot depth
        if (blendEntries.isNotEmpty()) {
            blendEntries.sortByDescending { e ->
                MechKinematics.multiplyMat4Vec4(
                    viewProjMatrix,
                    e.primitive.pivotX,
                    e.primitive.pivotY,
                    e.primitive.pivotZ,
                    1f,
                    tmpClip,
                )
                tmpClip[2] / tmpClip[3].coerceAtLeast(1e-4f)
            }
            GLES20.glEnable(GLES20.GL_BLEND)
            GLES20.glBlendFunc(GLES20.GL_SRC_ALPHA, GLES20.GL_ONE_MINUS_SRC_ALPHA)
            GLES20.glDepthMask(false)
            for (entry in blendEntries) {
                drawEntry(entry, gpuBundle, asset.rigKind, pose, viewProjMatrix)
            }
            GLES20.glDepthMask(true)
            GLES20.glDisable(GLES20.GL_BLEND)
        }

        GLES20.glDisableVertexAttribArray(attrPos)
        GLES20.glDisableVertexAttribArray(attrNormal)
        GLES20.glDisableVertexAttribArray(attrTexCoord)
        GLES20.glDisableVertexAttribArray(attrColor)
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
    }

    private fun drawEntry(
        entry: GpuPrimitiveEntry,
        bundle: GpuGlbBundle,
        rigKind: GlbRigKind,
        pose: CharacterPose,
        @Suppress("UNUSED_PARAMETER") viewProjMatrix: FloatArray,
    ) {
        val prim = entry.primitive
        val mat = bundle.materials.getOrNull(prim.materialIndex) ?: defaultMaterial

        buildPrimitiveModelMatrix(prim, rigKind, pose, modelMat)
        GLES20.glUniformMatrix4fv(unifModel, 1, false, modelMat, 0)

        if (mat.doubleSided) {
            GLES20.glDisable(GLES20.GL_CULL_FACE)
        } else {
            GLES20.glEnable(GLES20.GL_CULL_FACE)
            GLES20.glCullFace(GLES20.GL_BACK)
            GLES20.glFrontFace(GLES20.GL_CW)
        }

        GLES20.glUniform4f(unifBaseColorFactor, mat.baseColorR, mat.baseColorG, mat.baseColorB, mat.baseColorA)
        GLES20.glUniform1f(unifMetallicFactor, mat.metallicFactor)
        GLES20.glUniform1f(unifRoughnessFactor, mat.roughnessFactor)
        GLES20.glUniform1f(unifOcclusionStrength, mat.occlusionStrength)
        GLES20.glUniform3f(unifEmissiveFactor, mat.emissiveR, mat.emissiveG, mat.emissiveB)
        GLES20.glUniform1f(unifAlphaMode, mat.alphaMode.glCode.toFloat())
        GLES20.glUniform1f(unifAlphaCutoff, mat.alphaCutoff)
        GLES20.glUniform1f(unifDoubleSided, if (mat.doubleSided) 1f else 0f)

        bindOptionalTexture(0, mat.baseColorTextureIndex, bundle.textureIds, unifHasBaseColorTex)
        bindOptionalTexture(1, mat.metallicRoughnessTextureIndex, bundle.textureIds, unifHasMrTex)
        bindOptionalTexture(2, mat.occlusionTextureIndex, bundle.textureIds, unifHasOccTex)
        bindOptionalTexture(3, mat.emissiveTextureIndex, bundle.textureIds, unifHasEmissiveTex)

        val stride = GlbPrimitive.STRIDE_BYTES
        for (chunk in entry.chunks) {
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, chunk.vboId)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, chunk.iboId)

            GLES20.glVertexAttribPointer(attrPos, 3, GLES20.GL_FLOAT, false, stride, 0)
            GLES20.glVertexAttribPointer(attrNormal, 3, GLES20.GL_FLOAT, false, stride, 3 * 4)
            GLES20.glVertexAttribPointer(attrTexCoord, 2, GLES20.GL_FLOAT, false, stride, 6 * 4)
            GLES20.glVertexAttribPointer(attrColor, 3, GLES20.GL_FLOAT, false, stride, 8 * 4)

            GLES20.glDrawElements(GLES20.GL_TRIANGLES, chunk.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        }
    }

    private fun bindOptionalTexture(unit: Int, texIndex: Int, texIds: IntArray, hasUniformLoc: Int) {
        GLES20.glActiveTexture(GLES20.GL_TEXTURE0 + unit)
        val id = if (texIndex in texIds.indices) texIds[texIndex] else 0
        if (id != 0) {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id)
            GLES20.glUniform1f(hasUniformLoc, 1f)
        } else {
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)
            GLES20.glUniform1f(hasUniformLoc, 0f)
        }
    }

    /**
     * Keeps feet grounded at `z = 0` for static models (subtle root breathing scale +
     * walk sway without claiming limb rigging). For multi-part rigid hierarchies,
     * applies restrained local pivot rotation only to recognizable head/turret nodes.
     */
    private fun buildPrimitiveModelMatrix(
        prim: GlbPrimitive,
        rigKind: GlbRigKind,
        pose: CharacterPose,
        out: FloatArray,
    ) {
        // Subtle grounded motion: tiny vertical scale keeps feet anchored at z=0
        val breatheScaleZ = 1f + sin(pose.breathPhase) * 0.008f
        val leanPitch = pose.torsoLean * 0.16f
        val rollBank = pose.bodyRoll * 0.18f

        var localYaw = 0f
        if (rigKind == GlbRigKind.MULTI_PART_RIGID) {
            val lower = prim.nodeName.lowercase()
            if ("head" in lower || "visor" in lower || "turret" in lower || "cockpit" in lower) {
                localYaw = pose.torsoTwist * 0.65f
            } else if ("torso" in lower || "chest" in lower || "upper" in lower) {
                localYaw = pose.torsoTwist * 0.35f
            }
        }

        val cx = cos(leanPitch); val sx = sin(leanPitch)
        val cy = cos(rollBank); val sy = sin(rollBank)
        val cz = cos(localYaw); val sz = sin(localYaw)

        // Combined Rz(localYaw) * Rx(leanPitch) * Ry(rollBank) * ScaleZ
        val m00 = cz * cy - sz * sx * sy
        val m10 = sz * cy + cz * sx * sy
        val m20 = -cx * sy

        val m01 = -sz * cx
        val m11 = cz * cx
        val m21 = sx

        val m02 = (cz * sy + sz * sx * cy) * breatheScaleZ
        val m12 = (sz * sy - cz * sx * cy) * breatheScaleZ
        val m22 = (cx * cy) * breatheScaleZ

        // Rotate rigid sub-part around its own pivot if yawing independently; otherwise root (0,0,0)
        val px = if (localYaw != 0f) prim.pivotX else 0f
        val py = if (localYaw != 0f) prim.pivotY else 0f
        val pz = if (localYaw != 0f) prim.pivotZ else 0f

        out[0] = m00; out[1] = m10; out[2] = m20; out[3] = 0f
        out[4] = m01; out[5] = m11; out[6] = m21; out[7] = 0f
        out[8] = m02; out[9] = m12; out[10] = m22; out[11] = 0f

        out[12] = px - (m00 * px + m01 * py + m02 * pz)
        out[13] = py - (m10 * px + m11 * py + m12 * pz)
        out[14] = pz * breatheScaleZ - (m20 * px + m21 * py + m22 * pz)
        out[15] = 1f
    }

    private fun uploadAsset(asset: GlbModelAsset): GpuGlbBundle {
        val texIds = IntArray(asset.textures.size)
        for (i in asset.textures.indices) {
            val td = asset.textures[i]
            if (td.bitmap.isRecycled) continue
            val gen = IntArray(1)
            GLES20.glGenTextures(1, gen, 0)
            val tid = gen[0]
            GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, tid)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, td.wrapS.glEnum)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, td.wrapT.glEnum)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR_MIPMAP_LINEAR)
            GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLUtils.texImage2D(GLES20.GL_TEXTURE_2D, 0, td.bitmap, 0)
            GLES20.glGenerateMipmap(GLES20.GL_TEXTURE_2D)
            texIds[i] = tid
        }
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, 0)

        val entries = ArrayList<GpuPrimitiveEntry>(asset.primitives.size)
        val genIds = IntArray(2)
        for (prim in asset.primitives) {
            val gpuChunks = ArrayList<GpuChunk>(prim.drawChunks.size)
            for (chunk in prim.drawChunks) {
                GLES20.glGenBuffers(2, genIds, 0)
                val vbo = genIds[0]
                val ibo = genIds[1]

                val vBuf = ByteBuffer.allocateDirect(chunk.vertices.size * 4)
                    .order(ByteOrder.nativeOrder())
                    .asFloatBuffer()
                    .put(chunk.vertices)
                vBuf.position(0)
                GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
                GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, chunk.vertices.size * 4, vBuf, GLES20.GL_STATIC_DRAW)

                val iBuf = ByteBuffer.allocateDirect(chunk.indices.size * 2)
                    .order(ByteOrder.nativeOrder())
                    .asShortBuffer()
                    .put(chunk.indices)
                iBuf.position(0)
                GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
                GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, chunk.indices.size * 2, iBuf, GLES20.GL_STATIC_DRAW)

                gpuChunks.add(GpuChunk(vbo, ibo, chunk.indices.size))
            }
            entries.add(GpuPrimitiveEntry(prim, gpuChunks))
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)

        return GpuGlbBundle(
            key = asset.cacheKey,
            entries = entries,
            textureIds = texIds,
            materials = asset.materials,
        )
    }

    fun release() {
        val ids = IntArray(2)
        for (bundle in bundleCache.values) {
            for (entry in bundle.entries) {
                for (chunk in entry.chunks) {
                    ids[0] = chunk.vboId
                    ids[1] = chunk.iboId
                    GLES20.glDeleteBuffers(2, ids, 0)
                }
            }
            if (bundle.textureIds.isNotEmpty()) {
                GLES20.glDeleteTextures(bundle.textureIds.size, bundle.textureIds, 0)
            }
        }
        bundleCache.clear()
        if (programId != 0) {
            GLES20.glDeleteProgram(programId)
            programId = 0
        }
        initAttempted = false
        initFailed = false
    }

    companion object {
        private const val TAG = "GlbGpuPipeline"
    }
}
