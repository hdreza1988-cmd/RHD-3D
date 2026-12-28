package com.example

import android.graphics.Bitmap
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.game.gpu.GlbAlphaMode
import com.example.game.gpu.GlbLoadState
import com.example.game.gpu.GlbModelLoader
import com.example.game.gpu.GlbModelRepository
import com.example.game.gpu.GlbPrimitive
import com.example.game.gpu.GlbRigKind
import com.example.game.gpu.MechRenderBridge
import com.example.game.projection.Projection25D
import com.example.game.render.RenderCache
import com.example.game.character.CharacterPose
import android.graphics.Canvas
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class GlbModelLoaderTest {

    private fun makeSolidPng(color: Int, size: Int = 8): ByteArray {
        val bmp = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        bmp.eraseColor(color)
        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    /** Builds a valid spec-compliant glTF 2.0 binary (.glb) payload in memory for testing. */
    private fun buildTestGlb(
        multiNode: Boolean,
        includeSkin: Boolean = false,
        includeAnimations: Boolean = false,
        offsetYCm: Float = 0f,
    ): ByteArray {
        // Simple quad facing +Z (glTF front) spanning X: [-50, 50], Y: [offsetYCm, offsetYCm + 200] (centimeters)
        val positions = floatArrayOf(
            -50f, offsetYCm, 10f,
            50f, offsetYCm, 10f,
            50f, offsetYCm + 200f, 10f,
            -50f, offsetYCm + 200f, 10f,
        )
        val normals = floatArrayOf(
            0f, 0f, 1f,
            0f, 0f, 1f,
            0f, 0f, 1f,
            0f, 0f, 1f,
        )
        val uvs = floatArrayOf(
            0f, 1f,
            1f, 1f,
            1f, 0f,
            0f, 0f,
        )
        val indices = shortArrayOf(0, 1, 2, 0, 2, 3)

        val baseColorPng = makeSolidPng(Color.rgb(220, 168, 60))
        val mrPng = makeSolidPng(Color.rgb(0, 128, 200)) // G=roughness(0.5), B=metallic(0.78)

        val binStream = ByteArrayOutputStream()
        fun align4() {
            while (binStream.size() % 4 != 0) binStream.write(0)
        }
        fun appendBytes(src: ByteArray): Pair<Int, Int> {
            align4()
            val off = binStream.size()
            binStream.write(src)
            return off to src.size
        }
        fun appendFloats(arr: FloatArray): Pair<Int, Int> {
            val bb = ByteBuffer.allocate(arr.size * 4).order(ByteOrder.LITTLE_ENDIAN)
            arr.forEach { bb.putFloat(it) }
            return appendBytes(bb.array())
        }
        fun appendShorts(arr: ShortArray): Pair<Int, Int> {
            val bb = ByteBuffer.allocate(arr.size * 2).order(ByteOrder.LITTLE_ENDIAN)
            arr.forEach { bb.putShort(it) }
            return appendBytes(bb.array())
        }

        val (posOff, posLen) = appendFloats(positions)
        val (normOff, normLen) = appendFloats(normals)
        val (uvOff, uvLen) = appendFloats(uvs)
        val (idxOff, idxLen) = appendShorts(indices)
        val (bcOff, bcLen) = appendBytes(baseColorPng)
        val (mrOff, mrLen) = appendBytes(mrPng)
        align4()
        val binBytes = binStream.toByteArray()

        val bufferViews = JSONArray()
            .put(JSONObject().put("buffer", 0).put("byteOffset", posOff).put("byteLength", posLen))
            .put(JSONObject().put("buffer", 0).put("byteOffset", normOff).put("byteLength", normLen))
            .put(JSONObject().put("buffer", 0).put("byteOffset", uvOff).put("byteLength", uvLen))
            .put(JSONObject().put("buffer", 0).put("byteOffset", idxOff).put("byteLength", idxLen))
            .put(JSONObject().put("buffer", 0).put("byteOffset", bcOff).put("byteLength", bcLen))
            .put(JSONObject().put("buffer", 0).put("byteOffset", mrOff).put("byteLength", mrLen))

        val accessors = JSONArray()
            .put(JSONObject().put("bufferView", 0).put("componentType", 5126).put("count", 4).put("type", "VEC3"))
            .put(JSONObject().put("bufferView", 1).put("componentType", 5126).put("count", 4).put("type", "VEC3"))
            .put(JSONObject().put("bufferView", 2).put("componentType", 5126).put("count", 4).put("type", "VEC2"))
            .put(JSONObject().put("bufferView", 3).put("componentType", 5123).put("count", 6).put("type", "SCALAR"))

        val images = JSONArray()
            .put(JSONObject().put("bufferView", 4).put("mimeType", "image/png").put("name", "albedo"))
            .put(JSONObject().put("bufferView", 5).put("mimeType", "image/png").put("name", "mr"))

        val textures = JSONArray()
            .put(JSONObject().put("source", 0).put("name", "base_tex"))
            .put(JSONObject().put("source", 1).put("name", "mr_tex"))

        val pbr = JSONObject()
            .put("baseColorFactor", JSONArray().put(0.95).put(0.9).put(0.85).put(1.0))
            .put("baseColorTexture", JSONObject().put("index", 0))
            .put("metallicFactor", 0.85)
            .put("roughnessFactor", 0.42)
            .put("metallicRoughnessTexture", JSONObject().put("index", 1))

        val materials = JSONArray().put(
            JSONObject()
                .put("name", "DesertArmor")
                .put("pbrMetallicRoughness", pbr)
                .put("emissiveFactor", JSONArray().put(0.2).put(0.1).put(0.0))
                .put("alphaMode", "MASK")
                .put("alphaCutoff", 0.35)
                .put("doubleSided", true),
        )

        val primAttrs = JSONObject()
            .put("POSITION", 0)
            .put("NORMAL", 1)
            .put("TEXCOORD_0", 2)
        if (includeSkin) {
            primAttrs.put("JOINTS_0", 0).put("WEIGHTS_0", 0)
        }

        val meshes = JSONArray().put(
            JSONObject().put("name", "MechHull").put(
                "primitives",
                JSONArray().put(
                    JSONObject()
                        .put("attributes", primAttrs)
                        .put("indices", 3)
                        .put("material", 0),
                ),
            ),
        )

        val nodes = JSONArray()
        val sceneNodes = JSONArray()
        if (multiNode) {
            nodes.put(JSONObject().put("name", "Torso").put("mesh", 0).put("children", JSONArray().put(1)))
            nodes.put(
                JSONObject()
                    .put("name", "HeadTurret")
                    .put("mesh", 0)
                    .put("translation", JSONArray().put(0.0).put(60.0).put(0.0))
                    .put("scale", JSONArray().put(0.4).put(0.3).put(0.4)),
            )
            sceneNodes.put(0)
        } else {
            nodes.put(JSONObject().put("name", "StaticBody").put("mesh", 0))
            sceneNodes.put(0)
        }

        val root = JSONObject()
            .put("asset", JSONObject().put("version", "2.0").put("generator", "RHD-Test"))
            .put("scene", 0)
            .put("scenes", JSONArray().put(JSONObject().put("nodes", sceneNodes)))
            .put("nodes", nodes)
            .put("meshes", meshes)
            .put("materials", materials)
            .put("textures", textures)
            .put("images", images)
            .put("accessors", accessors)
            .put("bufferViews", bufferViews)
            .put("buffers", JSONArray().put(JSONObject().put("byteLength", binBytes.size)))

        if (includeSkin) {
            root.put("skins", JSONArray().put(JSONObject().put("joints", JSONArray().put(0))))
        }
        if (includeAnimations) {
            root.put("animations", JSONArray().put(JSONObject().put("name", "WalkCycle")))
        }

        var jsonBytes = root.toString().toByteArray(Charsets.UTF_8)
        if (jsonBytes.size % 4 != 0) {
            val padded = ByteArray((jsonBytes.size + 3) and 3.inv()) { ' '.code.toByte() }
            System.arraycopy(jsonBytes, 0, padded, 0, jsonBytes.size)
            jsonBytes = padded
        }

        val totalLen = 12 + 8 + jsonBytes.size + 8 + binBytes.size
        val out = ByteBuffer.allocate(totalLen).order(ByteOrder.LITTLE_ENDIAN)
        out.putInt(0x46546C67) // "glTF"
        out.putInt(2)
        out.putInt(totalLen)
        out.putInt(jsonBytes.size)
        out.putInt(0x4E4F534A) // "JSON"
        out.put(jsonBytes)
        out.putInt(binBytes.size)
        out.putInt(0x004E4942) // "BIN\0"
        out.put(binBytes)
        return out.array()
    }

    @Test
    fun parseGlb_extractsMaterialsTexturesGroundAlignmentAndWinding() {
        val bytes = buildTestGlb(multiNode = false, offsetYCm = -45f)
        val asset = GlbModelLoader.parse(bytes, sourcePath = "models/test_static.glb")

        try {
            assertEquals(GlbRigKind.STATIC_SINGLE_MESH, asset.rigKind)
            assertFalse(asset.report.hasAnimations)
            assertEquals(1, asset.primitives.size)
            assertEquals(1, asset.materials.size)
            assertEquals(2, asset.textures.size)

            val mat = asset.materials[0]
            assertEquals(0, mat.baseColorTextureIndex)
            assertEquals(1, mat.metallicRoughnessTextureIndex)
            assertEquals(GlbAlphaMode.MASK, mat.alphaMode)
            assertEquals(0.35f, mat.alphaCutoff, 1e-4f)
            assertTrue(mat.doubleSided)
            assertEquals(0.85f, mat.metallicFactor, 1e-4f)
            assertEquals(0.42f, mat.roughnessFactor, 1e-4f)
            assertEquals(0.2f, mat.emissiveR, 1e-4f)

            // Feet must rest accurately at z = 0 and height must scale from 200cm -> 1.92m
            val nb = asset.report.normalizedBounds
            assertEquals(0f, nb.minZ, 1e-4f)
            assertEquals(1.92f, nb.maxZ, 1e-3f)
            assertTrue("X footprint should be centered", abs(nb.minX + nb.maxX) < 1e-3f)
            assertTrue("Y footprint should be centered", abs(nb.minY + nb.maxY) < 1e-3f)

            // Verify right-handed coordinate conversion preserved forward facing (+Y mech) & CCW outward winding
            val v = asset.primitives[0].vertices
            val idx = asset.primitives[0].indices
            assertEquals("glTF +Z normal must map to mech +Y forward", 1f, v[4], 1e-4f)
            assertTrue("glTF X/Z should be near zero", abs(v[3]) < 1e-4f && abs(v[5]) < 1e-4f)

            val b0 = idx[0] * GlbPrimitive.VERTEX_FLOATS
            val b1 = idx[1] * GlbPrimitive.VERTEX_FLOATS
            val b2 = idx[2] * GlbPrimitive.VERTEX_FLOATS
            val ax = v[b1] - v[b0]; val ay = v[b1 + 1] - v[b0 + 1]; val az = v[b1 + 2] - v[b0 + 2]
            val bx = v[b2] - v[b0]; val by = v[b2 + 1] - v[b0 + 1]; val bz = v[b2 + 2] - v[b0 + 2]
            val cy = az * bx - ax * bz
            assertTrue("Triangle cross product must point along +Y outward normal (cy=$cy)", cy > 0f)

            // Honest warnings must report static mesh & missing animations
            assertTrue(asset.report.warnings.any { it.contains("static unrigged", ignoreCase = true) })
            assertTrue(asset.report.warnings.any { it.contains("no embedded animation", ignoreCase = true) })
            assertTrue(asset.report.equipmentNote.contains("cannot visually swap", ignoreCase = true))
        } finally {
            asset.release()
        }
    }

    @Test
    fun parseGlb_classifiesMultiPartRigidAndSkinnedAccurately() {
        val rigid = GlbModelLoader.parse(buildTestGlb(multiNode = true), "models/rigid.glb")
        val skinned = GlbModelLoader.parse(
            buildTestGlb(multiNode = false, includeSkin = true, includeAnimations = true),
            "models/skinned.glb",
        )
        try {
            assertEquals(GlbRigKind.MULTI_PART_RIGID, rigid.rigKind)
            assertEquals(2, rigid.primitives.size)
            assertEquals(GlbRigKind.SKINNED_SKELETON, skinned.rigKind)
            assertTrue(skinned.report.hasAnimations)
            assertEquals(listOf("WalkCycle"), skinned.report.animationNames)
        } finally {
            rigid.release()
            skinned.release()
        }
    }

    @Test(expected = IllegalArgumentException::class)
    fun parseGlb_rejectsInvalidMagicHeader() {
        GlbModelLoader.parse(ByteArray(32) { 0x11 }, "models/broken.glb")
    }

    @Test
    fun splitIntoU16Chunks_splitsLargePrimitivesBelow65kLimit() {
        val vertCount = 70_000
        val verts = FloatArray(vertCount * GlbPrimitive.VERTEX_FLOATS)
        val inds = IntArray(vertCount / 3 * 3) { it }
        val chunks = GlbPrimitive.splitIntoU16Chunks(verts, inds)
        assertTrue("Large primitive must split into >= 2 chunks (got ${chunks.size})", chunks.size >= 2)
        for (c in chunks) {
            assertTrue(c.vertexCount <= GlbPrimitive.MAX_CHUNK_VERTICES)
            assertTrue(c.indices.isNotEmpty() && c.indices.size % 3 == 0)
        }
        assertEquals(inds.size, chunks.sumOf { it.indices.size })
    }

    @Test
    fun glbRepository_missingAssetFallsBackCleanlyInBridge() {
        GlbModelRepository.clearCache()
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        val state = GlbModelRepository.initialize(ctx)
        assertTrue("Expected Missing state when no GLB exists in assets/models/, got $state", state is GlbLoadState.Missing)
        assertNull(GlbModelRepository.loadedAsset)
        assertFalse(GlbModelRepository.isGlbActive)

        val bridge = MechRenderBridge()
        val proj = Projection25D().apply { configure(640f, 360f, 2f, 35f, 0.99f, 0f, 0f) }
        val bmp = Bitmap.createBitmap(640, 360, Bitmap.Config.ARGB_8888)
        bridge.drawMech(Canvas(bmp), proj, RenderCache(), 0f, 0f, CharacterPose())
        assertTrue(bridge.activeModelSource != MechRenderBridge.ModelSource.GLB)
        assertNotNull(bridge.activeModelSource)
        bmp.recycle()
        bridge.release()
    }
}
