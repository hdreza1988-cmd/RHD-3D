package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.character.CharacterArtwork
import com.example.game.character.CharacterPose
import com.example.game.character.FacingDirection8
import com.example.game.character.LocomotionState
import com.example.game.character.MechLoadout
import com.example.game.cosmetic.MechCosmeticCatalog
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.EquipmentVisualCatalog
import com.example.game.equipment.EquippedEquipmentSnapshot
import com.example.game.projection.Projection25D
import com.example.game.render.DayNightCycle
import com.example.game.render.RenderCache
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import kotlin.math.PI

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h720dp-land")
class MechVisualInspectionTest {

    private fun savePng(bitmap: Bitmap, fileName: String): File {
        val dir = File("build/inspect").apply { mkdirs() }
        val file = File(dir, fileName)
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    private fun renderHangarCell(
        canvas: Canvas,
        ox: Float,
        oy: Float,
        cellW: Float,
        cellH: Float,
        angleRad: Float,
        loadout: MechLoadout,
        daylight: Boolean,
        label: String,
    ) {
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        bgPaint.color = if (daylight) Color.rgb(122, 98, 68) else Color.rgb(28, 36, 56)
        canvas.drawRect(ox, oy, ox + cellW, oy + cellH, bgPaint)

        val artwork = CharacterArtwork()
        val cache = RenderCache()
        val proj = Projection25D()

        val pitCx = ox + cellW * 0.50f
        val pitGroundY = oy + cellH * 0.80f
        proj.configure(
            viewportWidth = cellW,
            viewportHeight = cellH,
            density = 2.0f,
            pitchDegrees = 35f,
            zoom = 2.0f,
            cameraX = 0f,
            cameraY = 0f,
        )
        val baseScale = proj.scale * proj.sinPitch
        val worldOffsetX = -((cellW * 0.50f) - proj.centerX) / proj.scale
        val worldOffsetY = -((cellH * 0.80f) - proj.centerY) / baseScale
        proj.configure(
            viewportWidth = cellW,
            viewportHeight = cellH,
            density = 2.0f,
            pitchDegrees = 35f,
            zoom = 2.0f,
            cameraX = worldOffsetX,
            cameraY = worldOffsetY,
        )
        proj.shadowOffsetXPerMeter = 0.72f
        proj.shadowOffsetYPerMeter = 0.44f

        val desiredHeight = cellH * 0.58f
        val currentHeight = proj.heightToPixels(2.05f).coerceAtLeast(1f)
        val bayScale = (desiredHeight / currentHeight).coerceIn(0.6f, 3.0f)

        val pose = CharacterPose(
            facingAngleRad = angleRad,
            facing8 = FacingDirection8.fromAngleRad(angleRad),
            locomotion = LocomotionState.IDLE,
            leftFootContact = 1f,
            rightFootContact = 1f,
        )

        canvas.save()
        canvas.clipRect(ox, oy, ox + cellW, oy + cellH)
        canvas.translate(ox, oy)
        val localPitCx = cellW * 0.50f
        val localPitY = cellH * 0.80f
        canvas.scale(bayScale, bayScale, localPitCx, localPitY)
        artwork.drawShadow(
            canvas = canvas,
            proj = proj,
            cache = cache,
            worldX = 0f,
            worldY = 0f,
            pose = pose,
            drawCastShadow = true,
            drawSoftLayer = true,
            shadowAlphaScale = if (daylight) 0.92f else 0.45f,
            loadout = loadout,
        )
        artwork.drawCharacter(
            canvas = canvas,
            proj = proj,
            cache = cache,
            worldX = 0f,
            worldY = 0f,
            pose = pose,
            silhouetteOnly = false,
            sunDirX = if (daylight) -0.58f else 0.48f,
            sunDirY = -0.32f,
            sunDirZ = if (daylight) 0.74f else 0.81f,
            lightTintColor = if (daylight) Color.rgb(255, 236, 198) else Color.rgb(174, 198, 238),
            nightFactor = if (daylight) 0.04f else 0.88f,
            loadout = loadout,
        )
        canvas.restore()

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
        }
        canvas.drawText(label, ox + 12f, oy + 24f, textPaint)
        val border = Paint().apply {
            style = Paint.Style.STROKE
            color = Color.argb(90, 255, 255, 255)
            strokeWidth = 2f
        }
        canvas.drawRect(ox, oy, ox + cellW, oy + cellH, border)
    }

    private fun renderGameplayCell(
        canvas: Canvas,
        ox: Float,
        oy: Float,
        cellW: Float,
        cellH: Float,
        angleRad: Float,
        loadout: MechLoadout,
        dayTime: Float,
        label: String,
    ) {
        val dayNight = DayNightCycle().apply { setTimeOfDay(dayTime) }
        val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
        bgPaint.color = if (dayNight.nightFactor < 0.3f) Color.rgb(218, 177, 121) else Color.rgb(42, 52, 82)
        canvas.drawRect(ox, oy, ox + cellW, oy + cellH, bgPaint)

        val artwork = CharacterArtwork()
        val cache = RenderCache()
        val proj = Projection25D().apply {
            configure(
                viewportWidth = 1280f,
                viewportHeight = 720f,
                density = 2.0f,
                pitchDegrees = 35f,
                zoom = 0.99f,
                cameraX = 0f,
                cameraY = 0f,
            )
            shadowOffsetXPerMeter = dayNight.shadowOffsetXPerMeter
            shadowOffsetYPerMeter = dayNight.shadowOffsetYPerMeter
        }
        val pose = CharacterPose(
            facingAngleRad = angleRad,
            facing8 = FacingDirection8.fromAngleRad(angleRad),
            locomotion = LocomotionState.IDLE,
            leftFootContact = 1f,
            rightFootContact = 1f,
        )

        canvas.save()
        canvas.clipRect(ox, oy, ox + cellW, oy + cellH)
        // Center the 1280x720 mobile camera projection inside the inspection tile at 1:1 pixel scale (normal mobile scale!)
        canvas.translate(ox + cellW * 0.5f - proj.centerX, oy + cellH * 0.68f - proj.centerY)
        artwork.drawShadow(
            canvas = canvas,
            proj = proj,
            cache = cache,
            worldX = 0f,
            worldY = 0f,
            pose = pose,
            drawCastShadow = true,
            drawSoftLayer = true,
            shadowAlphaScale = dayNight.shadowAlphaScale,
            loadout = loadout,
        )
        artwork.drawCharacter(
            canvas = canvas,
            proj = proj,
            cache = cache,
            worldX = 0f,
            worldY = 0f,
            pose = pose,
            silhouetteOnly = false,
            sunDirX = dayNight.sunDirX,
            sunDirY = dayNight.sunDirY,
            sunDirZ = dayNight.sunDirZ,
            lightTintColor = dayNight.characterSunTintColor,
            nightFactor = dayNight.nightFactor,
            loadout = loadout,
        )
        canvas.restore()

        val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = if (dayNight.nightFactor < 0.3f) Color.BLACK else Color.WHITE
            textSize = 18f
        }
        canvas.drawText(label, ox + 12f, oy + 24f, textPaint)
        val border = Paint().apply {
            style = Paint.Style.STROKE
            color = Color.argb(90, 255, 255, 255)
            strokeWidth = 2f
        }
        canvas.drawRect(ox, oy, ox + cellW, oy + cellH, border)
    }

    private fun setSnapshot(set: EquipmentSet): EquippedEquipmentSnapshot {
        fun item(slot: EquipmentSlot): EquipmentInstance {
            val v = EquipmentVisualCatalog.defaultVariantFor(slot, set)
            return EquipmentInstance("insp_${set.name}_${slot.name}", slot, EquipmentRarity.LEGENDARY, 20, set, v.id)
        }
        return EquippedEquipmentSnapshot(
            helmet = item(EquipmentSlot.HELMET),
            core = item(EquipmentSlot.CORE),
            arms = item(EquipmentSlot.ARMS),
            legs = item(EquipmentSlot.LEGS),
            feet = item(EquipmentSlot.FEET),
        )
    }

    @Test
    fun captureMechInspectionSheets() {
        val defaultLoadout = MechLoadout()
        val sheet1 = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val c1 = Canvas(sheet1)
        val w = 320f
        val h = 360f
        // Top row: Hangar angles (Front=PI/2, Diagonal=2.25, Side=0, Rear=-PI/2)
        renderHangarCell(c1, 0f, 0f, w, h, (PI * 0.5).toFloat(), defaultLoadout, true, "Hangar Front (Day)")
        renderHangarCell(c1, w, 0f, w, h, 2.22f, defaultLoadout, true, "Hangar Diag (Day)")
        renderHangarCell(c1, w * 2, 0f, w, h, 0f, defaultLoadout, true, "Hangar Side (Day)")
        renderHangarCell(c1, w * 3, 0f, w, h, (-PI * 0.5).toFloat(), defaultLoadout, true, "Hangar Rear (Day)")
        // Bottom row: Hangar Night + Gameplay normal mobile scale (Day & Night)
        renderHangarCell(c1, 0f, h, w, h, 2.22f, defaultLoadout, false, "Hangar Diag (Night)")
        renderGameplayCell(c1, w, h, w, h, 2.22f, defaultLoadout, 0.38f, "Gameplay 1x Diag (Day)")
        renderGameplayCell(c1, w * 2, h, w, h, (PI * 0.5).toFloat(), defaultLoadout, 0.68f, "Gameplay 1x Front (Golden)")
        renderGameplayCell(c1, w * 3, h, w, h, 2.22f, defaultLoadout, 0.00f, "Gameplay 1x Diag (Night)")
        val f1 = savePng(sheet1, "mech_angles_and_lighting.png")
        assertTrue(f1.exists() && f1.length() > 1000)
        sheet1.recycle()

        val sheet2 = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val c2 = Canvas(sheet2)
        // Top row: 4 equipment sets at hangar scale (Front-Diagonal)
        renderHangarCell(c2, 0f, 0f, w, h, 2.15f, MechLoadout(equipment = setSnapshot(EquipmentSet.VANGUARD), armorPlating = ArmorPlating.REINFORCED_BULWARK), true, "Vanguard Set")
        renderHangarCell(c2, w, 0f, w, h, 2.15f, MechLoadout(equipment = setSnapshot(EquipmentSet.AEGIS), armorPlating = ArmorPlating.JUGGERNAUT_SIEGE, armAttachment = ArmAttachment.HEAVY_SIEGE_GAUNTLET), true, "Aegis + Siege")
        renderHangarCell(c2, w * 2, 0f, w, h, 2.15f, MechLoadout(equipment = setSnapshot(EquipmentSet.PHANTOM), armAttachment = ArmAttachment.TWIN_PLASMA_LANCE), true, "Phantom + Plasma")
        renderHangarCell(c2, w * 3, 0f, w, h, 2.15f, MechLoadout(equipment = setSnapshot(EquipmentSet.SENTINEL)), true, "Sentinel Set")
        // Bottom row: Materials + Unequipped frame
        val titanium = MechCosmeticCatalog.all.first { it.material.name == "BRUSHED_TITANIUM" }
        val matte = MechCosmeticCatalog.all.first { it.material.name == "MATTE_COMPOSITE" }
        val ceramic = MechCosmeticCatalog.all.first { it.material.name == "WEATHED_CERAMIC" }
        val unequipped = MechLoadout(
            equipment = EquippedEquipmentSnapshot(
                helmet = null,
                core = null,
                arms = null,
                legs = null,
                feet = null,
            ),
        )
        renderHangarCell(c2, 0f, h, w, h, 2.15f, MechLoadout(cosmeticId = titanium.id), true, "Mat: Brushed Titanium")
        renderHangarCell(c2, w, h, w, h, 2.15f, MechLoadout(cosmeticId = matte.id), true, "Mat: Matte Composite")
        renderHangarCell(c2, w * 2, h, w, h, 2.15f, MechLoadout(cosmeticId = ceramic.id), true, "Mat: Weathered Ceramic")
        renderHangarCell(c2, w * 3, h, w, h, 2.15f, unequipped, true, "Bare Skeleton (No Gear)")
        val f2 = savePng(sheet2, "mech_variants_and_materials.png")
        assertTrue(f2.exists() && f2.length() > 1000)
        sheet2.recycle()
    }
}
