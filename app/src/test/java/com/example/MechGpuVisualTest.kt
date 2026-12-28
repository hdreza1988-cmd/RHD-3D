package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.game.GameEngine
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.character.CharacterPose
import com.example.game.character.FacingDirection8
import com.example.game.character.LocomotionState
import com.example.game.character.MechLoadout
import com.example.game.cosmetic.CosmeticSurfaceMaterial
import com.example.game.cosmetic.MechCosmeticCatalog
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.EquipmentVisualCatalog
import com.example.game.equipment.EquippedEquipmentSnapshot
import com.example.game.gpu.IndexedBoneMesh
import com.example.game.gpu.MechBone
import com.example.game.gpu.MechGpuRenderer
import com.example.game.gpu.MechKinematics
import com.example.game.gpu.MechMeshBundle
import com.example.game.gpu.MechPartMeshes
import com.example.game.gpu.MechPbrLighting
import com.example.game.gpu.MechRenderBridge
import com.example.game.gpu.MechSkeletonState
import com.example.game.projection.Projection25D
import com.example.game.projection.ScreenPoint
import com.example.game.render.DayNightCycle
import com.example.game.render.WorldRenderer
import com.example.game.settings.QualityPreset
import com.example.game.weapon.MechWeaponCatalog
import com.example.game.weapon.WeaponArchetype
import com.example.game.world.StructureEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h720dp-land")
class MechGpuVisualTest {

    private fun setSnapshot(set: EquipmentSet): EquippedEquipmentSnapshot {
        fun item(slot: EquipmentSlot): EquipmentInstance {
            val v = EquipmentVisualCatalog.defaultVariantFor(slot, set)
            return EquipmentInstance("gpu_${set.name}_${slot.name}", slot, EquipmentRarity.LEGENDARY, 20, set, v.id)
        }
        return EquippedEquipmentSnapshot(
            helmet = item(EquipmentSlot.HELMET),
            core = item(EquipmentSlot.CORE),
            arms = item(EquipmentSlot.ARMS),
            legs = item(EquipmentSlot.LEGS),
            feet = item(EquipmentSlot.FEET),
        )
    }

    private fun validateBundleGeometry(label: String, bundle: MechMeshBundle) {
        assertEquals("Expected 17 bones for $label", MechBone.COUNT, bundle.bones.size)
        var nonEmptyBones = 0
        for (mesh in bundle.bones) {
            assertEquals(0, mesh.vertices.size % IndexedBoneMesh.VERTEX_FLOATS)
            assertEquals(0, mesh.indices.size % 3)
            assertTrue(
                "$label bone=${mesh.bone} exceeds GL_UNSIGNED_SHORT limit (${mesh.vertexCount})",
                mesh.vertexCount <= 65000,
            )
            if (mesh.triangleCount == 0) continue
            nonEmptyBones++

            val verts = mesh.vertices
            for (v in 0 until mesh.vertexCount) {
                val base = v * IndexedBoneMesh.VERTEX_FLOATS
                for (k in 0 until IndexedBoneMesh.VERTEX_FLOATS) {
                    val f = verts[base + k]
                    assertTrue("$label bone=${mesh.bone} NaN/Inf at attr $k", f.isFinite())
                }
                val nx = verts[base + 3]; val ny = verts[base + 4]; val nz = verts[base + 5]
                val nLen = sqrt(nx * nx + ny * ny + nz * nz)
                assertTrue("$label bone=${mesh.bone} non-unit normal $nLen", nLen in 0.96f..1.04f)
            }

            // Every triangle must have CCW outward winding matching vertex normals
            val inds = mesh.indices
            var t = 0
            while (t < inds.size) {
                val i0 = inds[t].toInt() and 0xFFFF
                val i1 = inds[t + 1].toInt() and 0xFFFF
                val i2 = inds[t + 2].toInt() and 0xFFFF
                t += 3
                val b0 = i0 * IndexedBoneMesh.VERTEX_FLOATS
                val b1 = i1 * IndexedBoneMesh.VERTEX_FLOATS
                val b2 = i2 * IndexedBoneMesh.VERTEX_FLOATS

                val ax = verts[b1] - verts[b0]; val ay = verts[b1 + 1] - verts[b0 + 1]; val az = verts[b1 + 2] - verts[b0 + 2]
                val bx = verts[b2] - verts[b0]; val by = verts[b2 + 1] - verts[b0 + 1]; val bz = verts[b2 + 2] - verts[b0 + 2]
                val cx = ay * bz - az * by
                val cy = az * bx - ax * bz
                val cz = ax * by - ay * bx
                val cLenSq = cx * cx + cy * cy + cz * cz
                if (cLenSq > 1e-10f) {
                    val nAvgX = verts[b0 + 3] + verts[b1 + 3] + verts[b2 + 3]
                    val nAvgY = verts[b0 + 4] + verts[b1 + 4] + verts[b2 + 4]
                    val nAvgZ = verts[b0 + 5] + verts[b1 + 5] + verts[b2 + 5]
                    val dot = cx * nAvgX + cy * nAvgY + cz * nAvgZ
                    assertTrue(
                        "$label bone=${mesh.bone} triangle winding inverted relative to normals (dot=$dot)",
                        dot > 0f,
                    )
                }
            }
        }
        assertEquals("All 17 bones should have 3D geometry for $label", MechBone.COUNT, nonEmptyBones)
    }

    @Test
    fun mechMeshBundle_allSetsVariantsCosmeticsAndWeaponsValidAndDistinct() {
        MechPartMeshes.clearCache()
        val defaultLoadout = MechLoadout()
        val bDefault = MechPartMeshes.getOrBuildBundle(defaultLoadout)
        val bCached = MechPartMeshes.getOrBuildBundle(defaultLoadout)
        assertSame("MechPartMeshes must return cached instance with zero rebuild", bDefault, bCached)
        validateBundleGeometry("Default", bDefault)

        val vanguard = MechPartMeshes.getOrBuildBundle(
            MechLoadout(equipment = setSnapshot(EquipmentSet.VANGUARD), armorPlating = ArmorPlating.REINFORCED_BULWARK),
        )
        val aegis = MechPartMeshes.getOrBuildBundle(
            MechLoadout(equipment = setSnapshot(EquipmentSet.AEGIS), armorPlating = ArmorPlating.JUGGERNAUT_SIEGE, armAttachment = ArmAttachment.HEAVY_SIEGE_GAUNTLET),
        )
        val phantom = MechPartMeshes.getOrBuildBundle(
            MechLoadout(equipment = setSnapshot(EquipmentSet.PHANTOM), armAttachment = ArmAttachment.TWIN_PLASMA_LANCE),
        )
        val sentinel = MechPartMeshes.getOrBuildBundle(
            MechLoadout(equipment = setSnapshot(EquipmentSet.SENTINEL)),
        )
        val bare = MechPartMeshes.getOrBuildBundle(
            MechLoadout(equipment = EquippedEquipmentSnapshot(null, null, null, null, null)),
        )

        listOf(
            "Vanguard" to vanguard,
            "Aegis" to aegis,
            "Phantom" to phantom,
            "Sentinel" to sentinel,
            "Bare" to bare,
        ).forEach { (name, bundle) -> validateBundleGeometry(name, bundle) }

        val counts = listOf(vanguard.totalTriangles, aegis.totalTriangles, phantom.totalTriangles, sentinel.totalTriangles, bare.totalTriangles)
        assertTrue(
            "Every equipment set & bare skeleton must yield distinct 3D mesh complexity: $counts",
            counts.toSet().size == 5,
        )

        // Validate cosmetic finishes & weapon archetypes build cleanly
        for (mat in CosmeticSurfaceMaterial.entries) {
            val cos = MechCosmeticCatalog.all.first { it.material == mat }
            val weap = MechWeaponCatalog.all.first { it.archetype == WeaponArchetype.entries[mat.ordinal % WeaponArchetype.entries.size] }
            validateBundleGeometry("Cos_${mat.name}_${weap.id}", MechPartMeshes.getOrBuildBundle(MechLoadout(cosmeticId = cos.id, weaponId = weap.id)))
        }
    }

    @Test
    fun mechKinematics_projectionMatrixMatchesProjection25DAndPerspectiveDepth() {
        val proj = Projection25D().apply {
            configure(1280f, 720f, 2.0f, pitchDegrees = 35f, zoom = 0.99f, cameraX = 4.2f, cameraY = -3.1f)
        }
        val vp = FloatArray(16)
        val worldRot = FloatArray(9)
        val outClip = FloatArray(4)
        val screenPt = ScreenPoint()

        val fboW = 300; val fboH = 330
        val anchorX = fboW * 0.5f; val anchorY = fboH * 0.74f

        for (i in 0 until 8) {
            val ang = (i * PI / 4.0).toFloat()
            MechKinematics.buildMechViewProjMatrix(
                facingAngleRad = ang,
                pitchDegrees = 35f,
                scalePxPerMeter = proj.scale,
                fboWidthPx = fboW,
                fboHeightPx = fboH,
                anchorPxX = anchorX,
                anchorPxY = anchorY,
                outMatrix = vp,
                outWorldRot3x3 = worldRot,
            )

            // Ground origin (0, 0, 0) must map identically to FBO anchor
            MechKinematics.multiplyMat4Vec4(vp, 0f, 0f, 0f, 1f, outClip)
            val px0 = (outClip[0] / outClip[3] * 0.5f + 0.5f) * fboW
            val py0 = (outClip[1] / outClip[3] * 0.5f + 0.5f) * fboH
            assertTrue("Origin X mismatch at angle $i: $px0 vs $anchorX", abs(px0 - anchorX) < 0.05f)
            assertTrue("Origin Y mismatch at angle $i: $py0 vs $anchorY", abs(py0 - anchorY) < 0.05f)

            // Elevated point (0, 0, 1.8m) must match Projection25D screen delta closely & have closer Z (smaller depth)
            MechKinematics.multiplyMat4Vec4(vp, 0f, 0f, 1.8f, 1f, outClip)
            val pxTop = (outClip[0] / outClip[3] * 0.5f + 0.5f) * fboW
            val pyTop = (outClip[1] / outClip[3] * 0.5f + 0.5f) * fboH
            proj.project(4.2f, -3.1f, 0f, screenPt)
            val sxBase = screenPt.x; val syBase = screenPt.y
            proj.project(4.2f, -3.1f, 1.8f, screenPt)
            val expectedDy = screenPt.y - syBase
            val actualDy = pyTop - py0
            assertTrue("Vertical projection delta diff: actual=$actualDy expected=$expectedDy", abs(actualDy - expectedDy) < 2.0f)
            assertTrue("Perspective w must shrink (<1) for higher parts closer to 35° camera: w=${outClip[3]}", outClip[3] < 1f)
            assertTrue("NDC Z must be closer (<0) for higher parts: ndcZ=${outClip[2] / outClip[3]}", outClip[2] / outClip[3] < 0f)
            @Suppress("UNUSED_VARIABLE") val _x = sxBase + pxTop
        }
    }

    @Test
    fun mechRenderBridge_safeFallbackAndWorldOcclusionWorkCleanly() {
        val engine = GameEngine()
        val renderer = WorldRenderer()

        // Find any building structure in the world that can occlude the player
        val tallBuilding = engine.world.entities.filterIsInstance<StructureEntity>().first { it.canOccludePlayer && it.height >= 2.2f }
        // Place player immediately north of the building (sortY < building.sortY) overlapping screen bounds
        val testPlayerX = (tallBuilding.bounds.minX + tallBuilding.bounds.maxX) * 0.5f
        val testPlayerY = tallBuilding.bounds.minY - 0.35f

        engine.projection.configure(1280f, 720f, 2f, 35f, 0.99f, testPlayerX, testPlayerY)
        val bmp = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val stats = renderer.render(
            canvas = canvas,
            world = engine.world,
            proj = engine.projection,
            particles = engine.particles,
            projectiles = engine.projectiles,
            wildlife = engine.wildlife,
            playerX = testPlayerX,
            playerY = testPlayerY,
            playerPose = CharacterPose(facingAngleRad = (PI * 0.5).toFloat()),
            isDiscovered = false,
            canInteractWithDiscovery = false,
            quality = QualityPreset.HIGH,
            timeSec = 1.0f,
            dayNight = engine.dayNight,
            mechLoadout = engine.mechLoadout,
        )
        assertTrue("Player standing north of building should be occluded by building", stats.playerOccluded)
        assertTrue("Occluded entity count should be >= 1", stats.occludedCount >= 1)

        // Verify MechRenderBridge triggers safe Canvas fallback cleanly in headless JVM without real GLES driver
        val mechCanvasBmp = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val mechCanvas = Canvas(mechCanvasBmp)
        val bridge = MechRenderBridge()
        bridge.drawMech(
            mechCanvas,
            engine.projection,
            renderer.cache,
            testPlayerX,
            testPlayerY,
            CharacterPose(facingAngleRad = 2.22f),
            silhouetteOnly = false,
            loadout = engine.mechLoadout,
        )
        assertTrue("Headless Robolectric without real GLES driver should trigger safe GPU fallback", bridge.isUsingGpuFallback)

        // Confirm MechGpuRenderer reports fallback telemetry cleanly without leaking MSAA state
        val directGpu = MechGpuRenderer()
        val gpuBmp = directGpu.renderMechToBitmap(
            loadout = engine.mechLoadout,
            pose = CharacterPose(facingAngleRad = 2.22f),
            pitchDegrees = 35f,
            scalePxPerMeter = engine.projection.scale,
            fboWidthPx = 256,
            fboHeightPx = 256,
            anchorPxX = 128f,
            anchorPxY = 200f,
            sunDirX = -0.58f,
            sunDirY = -0.32f,
            sunDirZ = 0.74f,
            lightTintArgb = Color.rgb(255, 240, 210),
            nightFactor = 0.04f,
            quality = QualityPreset.HIGH,
        )
        assertTrue("Headless GPU render should safely return null", gpuBmp == null)
        assertTrue("Direct GPU renderer should mark gpuInitFailed", directGpu.gpuInitFailed)
        assertEquals("GL version should remain 0 on fallback", 0, directGpu.activeGlVersion)
        assertEquals("Active MSAA samples should remain 0 on fallback", 0, directGpu.activeMsaaSamples)
        assertTrue("isMsaaActive must be false on fallback", !directGpu.isMsaaActive)
        directGpu.release()

        var nonZeroPixels = 0
        for (y in 200 until 520) {
            for (x in 520 until 760) {
                if (Color.alpha(mechCanvasBmp.getPixel(x, y)) > 20) nonZeroPixels++
            }
        }
        assertTrue("Fallback renderer must still draw visible mech pixels (got $nonZeroPixels)", nonZeroPixels > 150)

        bridge.drawMech(mechCanvas, engine.projection, renderer.cache, testPlayerX, testPlayerY, CharacterPose(), silhouetteOnly = true)

        renderer.release()
        bridge.release()
        mechCanvasBmp.recycle()
        bmp.recycle()
    }

    @Test
    fun captureGpu3dMeshComparisonSheets() {
        val dir = File("build/inspect").apply { mkdirs() }

        fun renderGpuCell(
            targetCanvas: Canvas,
            ox: Float, oy: Float, cellW: Float, cellH: Float,
            angleRad: Float,
            loadout: MechLoadout,
            sunX: Float, sunY: Float, sunZ: Float,
            tintColor: Int,
            nightFactor: Float,
            bgColor: Int,
            isGameplay1x: Boolean,
            label: String,
        ) {
            val bgPaint = Paint().apply { color = bgColor }
            targetCanvas.drawRect(ox, oy, ox + cellW, oy + cellH, bgPaint)

            val proj = Projection25D()
            val scale: Float
            if (isGameplay1x) {
                proj.configure(1280f, 720f, 2.0f, 35f, 0.99f, 0f, 0f)
                scale = proj.scale
            } else {
                proj.configure(cellW, cellH, 2.0f, 35f, 2.0f, 0f, 0f)
                val desiredH = cellH * 0.62f
                val curH = proj.heightToPixels(2.05f).coerceAtLeast(1f)
                scale = proj.scale * (desiredH / curH).coerceIn(0.6f, 3.0f)
            }

            val pose = CharacterPose(
                facingAngleRad = angleRad,
                facing8 = FacingDirection8.fromAngleRad(angleRad),
                locomotion = LocomotionState.IDLE,
                leftFootContact = 1f,
                rightFootContact = 1f,
            )
            val bundle = MechPartMeshes.getOrBuildBundle(loadout)
            val skel = MechSkeletonState()
            MechKinematics.solveSkeleton(pose, loadout, skel)

            val rW = cellW.toInt()
            val rH = cellH.toInt()
            val anchorY = if (isGameplay1x) cellH * 0.68f else cellH * 0.80f
            val vp = FloatArray(16)
            val wr = FloatArray(9)
            MechKinematics.buildMechViewProjMatrix(
                facingAngleRad = angleRad,
                pitchDegrees = 35f,
                scalePxPerMeter = scale,
                fboWidthPx = rW,
                fboHeightPx = rH,
                anchorPxX = cellW * 0.50f,
                anchorPxY = anchorY,
                outMatrix = vp,
                outWorldRot3x3 = wr,
            )
            val viewDir = MechKinematics.cameraViewDirWorld(35f)
            val bmp = MechPbrLighting.renderBundleToBitmap(
                bundle = bundle,
                skeleton = skel,
                viewProj = vp,
                worldRot3x3 = wr,
                viewDir = viewDir,
                sunDirX = sunX, sunDirY = sunY, sunDirZ = sunZ,
                lightTintArgb = tintColor,
                nightFactor = nightFactor,
                widthPx = rW,
                heightPx = rH,
                ssaaFactor = 2,
            )
            targetCanvas.drawBitmap(bmp, ox, oy, null)
            bmp.recycle()

            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (nightFactor < 0.35f) Color.WHITE else Color.rgb(220, 234, 255)
                textSize = 18f
            }
            targetCanvas.drawText(label, ox + 12f, oy + 24f, textPaint)
            val border = Paint().apply {
                style = Paint.Style.STROKE
                color = Color.argb(95, 255, 255, 255)
                strokeWidth = 2f
            }
            targetCanvas.drawRect(ox, oy, ox + cellW, oy + cellH, border)
        }

        val def = MechLoadout()
        val sheet1 = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val c1 = Canvas(sheet1)
        val w = 320f; val h = 360f
        val dayTint = Color.rgb(255, 238, 202)
        val dayNight = DayNightCycle().apply { setTimeOfDay(0.38f) }
        val golden = DayNightCycle().apply { setTimeOfDay(0.68f) }
        val night = DayNightCycle().apply { setTimeOfDay(0.0f) }

        // Row 1: GPU 3D Mesh Hangar views (Front, Diag, Side, Rear)
        renderGpuCell(c1, 0f, 0f, w, h, (PI * 0.5).toFloat(), def, -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(112, 90, 64), false, "GPU 3D Front (Day)")
        renderGpuCell(c1, w, 0f, w, h, 2.22f, def, -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(112, 90, 64), false, "GPU 3D Diag (Day)")
        renderGpuCell(c1, w * 2, 0f, w, h, 0f, def, -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(112, 90, 64), false, "GPU 3D Side (Day)")
        renderGpuCell(c1, w * 3, 0f, w, h, (-PI * 0.5).toFloat(), def, -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(112, 90, 64), false, "GPU 3D Rear (Day)")

        // Row 2: GPU 3D Hangar Night + Gameplay 1x Normal Mobile Scale (Day, Golden, Night)
        renderGpuCell(c1, 0f, h, w, h, 2.22f, def, 0.48f, -0.32f, 0.81f, Color.rgb(174, 198, 238), 0.88f, Color.rgb(26, 34, 54), false, "GPU 3D Hangar (Night)")
        renderGpuCell(c1, w, h, w, h, 2.22f, def, dayNight.sunDirX, dayNight.sunDirY, dayNight.sunDirZ, dayNight.characterSunTintColor, dayNight.nightFactor, Color.rgb(198, 158, 108), true, "Gameplay 1x Diag (Day)")
        renderGpuCell(c1, w * 2, h, w, h, (PI * 0.5).toFloat(), def, golden.sunDirX, golden.sunDirY, golden.sunDirZ, golden.characterSunTintColor, golden.nightFactor, Color.rgb(172, 118, 78), true, "Gameplay 1x Front (Golden)")
        renderGpuCell(c1, w * 3, h, w, h, 2.22f, def, night.sunDirX, night.sunDirY, night.sunDirZ, night.characterSunTintColor, night.nightFactor, Color.rgb(34, 42, 68), true, "Gameplay 1x Diag (Night)")

        val f1 = File(dir, "gpu_3d_angles_and_scale.png")
        FileOutputStream(f1).use { sheet1.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(f1.exists() && f1.length() > 5000)
        sheet1.recycle()

        val sheet2 = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val c2 = Canvas(sheet2)
        renderGpuCell(c2, 0f, 0f, w, h, 2.15f, MechLoadout(equipment = setSnapshot(EquipmentSet.VANGUARD), armorPlating = ArmorPlating.REINFORCED_BULWARK), -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(112, 90, 64), false, "GPU Vanguard Set")
        renderGpuCell(c2, w, 0f, w, h, 2.15f, MechLoadout(equipment = setSnapshot(EquipmentSet.AEGIS), armorPlating = ArmorPlating.JUGGERNAUT_SIEGE, armAttachment = ArmAttachment.HEAVY_SIEGE_GAUNTLET), -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(112, 90, 64), false, "GPU Aegis + Siege")
        renderGpuCell(c2, w * 2, 0f, w, h, 2.15f, MechLoadout(equipment = setSnapshot(EquipmentSet.PHANTOM), armAttachment = ArmAttachment.TWIN_PLASMA_LANCE), -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(112, 90, 64), false, "GPU Phantom + Plasma")
        renderGpuCell(c2, w * 3, 0f, w, h, 2.15f, MechLoadout(equipment = setSnapshot(EquipmentSet.SENTINEL)), -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(112, 90, 64), false, "GPU Sentinel Dome/Halo")

        val ti = MechCosmeticCatalog.all.first { it.material == CosmeticSurfaceMaterial.BRUSHED_TITANIUM }
        val mat = MechCosmeticCatalog.all.first { it.material == CosmeticSurfaceMaterial.MATTE_COMPOSITE }
        val ano = MechCosmeticCatalog.all.first { it.material == CosmeticSurfaceMaterial.ANODIZED_ALLOY }
        val bare = MechLoadout(equipment = EquippedEquipmentSnapshot(null, null, null, null, null))

        renderGpuCell(c2, 0f, h, w, h, 2.15f, MechLoadout(cosmeticId = ti.id), -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(88, 92, 98), false, "Mat: Brushed Titanium")
        renderGpuCell(c2, w, h, w, h, 2.15f, MechLoadout(cosmeticId = mat.id), -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(88, 92, 98), false, "Mat: Matte Composite")
        renderGpuCell(c2, w * 2, h, w, h, 2.15f, MechLoadout(cosmeticId = ano.id), -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(88, 92, 98), false, "Mat: Anodized Alloy")
        renderGpuCell(c2, w * 3, h, w, h, 2.15f, bare, -0.58f, -0.32f, 0.74f, dayTint, 0.04f, Color.rgb(88, 92, 98), false, "Bare Frame (No Gear)")

        val f2 = File(dir, "gpu_3d_variants_and_materials.png")
        FileOutputStream(f2).use { sheet2.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(f2.exists() && f2.length() > 5000)
        sheet2.recycle()

        // High-magnification close-up sheet inspecting rounded bevels, highlights & joints
        fun renderCloseupCell(
            targetCanvas: Canvas,
            ox: Float, oy: Float, cellW: Float, cellH: Float,
            angleRad: Float,
            loadout: MechLoadout,
            bgColor: Int,
            label: String,
            centerZ: Float = 1.36f,
            spanMeters: Float = 1.10f,
        ) {
            val bgPaint = Paint().apply { color = bgColor }
            targetCanvas.drawRect(ox, oy, ox + cellW, oy + cellH, bgPaint)

            val cosP = cos(Math.toRadians(35.0)).toFloat()
            val scale = (cellH * 0.78f) / (spanMeters * cosP)
            val anchorPxY = cellH * 0.56f + centerZ * cosP * scale
            val pose = CharacterPose(
                facingAngleRad = angleRad,
                facing8 = FacingDirection8.fromAngleRad(angleRad),
                locomotion = LocomotionState.IDLE,
                leftFootContact = 1f,
                rightFootContact = 1f,
            )
            val bundle = MechPartMeshes.getOrBuildBundle(loadout)
            val skel = MechSkeletonState()
            MechKinematics.solveSkeleton(pose, loadout, skel)
            val vp = FloatArray(16)
            val wr = FloatArray(9)
            MechKinematics.buildMechViewProjMatrix(
                facingAngleRad = angleRad,
                pitchDegrees = 35f,
                scalePxPerMeter = scale,
                fboWidthPx = cellW.toInt(),
                fboHeightPx = cellH.toInt(),
                anchorPxX = cellW * 0.50f,
                anchorPxY = anchorPxY,
                outMatrix = vp,
                outWorldRot3x3 = wr,
            )
            val bmp = MechPbrLighting.renderBundleToBitmap(
                bundle = bundle,
                skeleton = skel,
                viewProj = vp,
                worldRot3x3 = wr,
                viewDir = MechKinematics.cameraViewDirWorld(35f),
                sunDirX = -0.58f, sunDirY = -0.32f, sunDirZ = 0.74f,
                lightTintArgb = dayTint,
                nightFactor = 0.04f,
                widthPx = cellW.toInt(),
                heightPx = cellH.toInt(),
                ssaaFactor = 2,
            )
            targetCanvas.drawBitmap(bmp, ox, oy, null)
            bmp.recycle()
            val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 18f
            }
            targetCanvas.drawText(label, ox + 12f, oy + 24f, textPaint)
        }

        val sheet3 = Bitmap.createBitmap(1280, 460, Bitmap.Config.ARGB_8888)
        val c3 = Canvas(sheet3)
        renderCloseupCell(c3, 0f, 0f, 320f, 460f, (PI * 0.5).toFloat(), def, Color.rgb(90, 78, 64), "Close-Up Front (Bevels)", centerZ = 1.36f, spanMeters = 1.12f)
        renderCloseupCell(c3, 320f, 0f, 320f, 460f, 2.22f, def, Color.rgb(90, 78, 64), "Close-Up Diag (Bevels)", centerZ = 1.36f, spanMeters = 1.12f)
        renderCloseupCell(c3, 640f, 0f, 320f, 460f, 0f, def, Color.rgb(90, 78, 64), "Close-Up Side (Joints)", centerZ = 1.00f, spanMeters = 1.28f)
        renderCloseupCell(c3, 960f, 0f, 320f, 460f, 2.22f, MechLoadout(cosmeticId = ti.id), Color.rgb(74, 80, 88), "Close-Up Brushed Titanium", centerZ = 1.36f, spanMeters = 1.12f)
        val f3 = File(dir, "bevel_closeup_check.png")
        FileOutputStream(f3).use { sheet3.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(f3.exists() && f3.length() > 5000)
        sheet3.recycle()

        // Apples-to-apples neutral grey studio sheet matching concept art background & framing
        val studioBg = Color.rgb(184, 184, 186)
        val sheet4 = Bitmap.createBitmap(1280, 480, Bitmap.Config.ARGB_8888)
        val c4 = Canvas(sheet4)
        renderCloseupCell(c4, 0f, 0f, 320f, 480f, (PI * 0.5).toFloat(), def, studioBg, "Desert Front (Studio)", centerZ = 0.94f, spanMeters = 2.08f)
        renderCloseupCell(c4, 320f, 0f, 320f, 480f, 2.02f, def, studioBg, "Desert 3/4 (Concept Angle)", centerZ = 0.94f, spanMeters = 2.08f)
        renderCloseupCell(c4, 640f, 0f, 320f, 480f, 0.12f, def, studioBg, "Desert Side (Studio)", centerZ = 0.94f, spanMeters = 2.08f)
        renderCloseupCell(c4, 960f, 0f, 320f, 480f, 2.08f, def, studioBg, "Desert Head/Chest Close-Up", centerZ = 1.38f, spanMeters = 1.02f)
        val f4 = File(dir, "desert_concept_match.png")
        FileOutputStream(f4).use { sheet4.compress(Bitmap.CompressFormat.PNG, 100, it) }
        assertTrue(f4.exists() && f4.length() > 5000)
        sheet4.recycle()
    }
}
