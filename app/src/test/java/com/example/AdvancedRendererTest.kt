package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.game.GameEngine
import com.example.game.character.CharacterArtwork
import com.example.game.character.CharacterPose
import com.example.game.character.MechLoadout
import com.example.game.cosmetic.CosmeticSurfaceMaterial
import com.example.game.cosmetic.MechCosmeticCatalog
import com.example.game.projection.Projection25D
import com.example.game.render.AtmosphericPostFx
import com.example.game.render.DayNightCycle
import com.example.game.render.RenderCache
import com.example.game.render.WorldRenderer
import com.example.game.settings.QualityPreset
import com.example.game.weapon.MechWeaponCatalog
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36], qualifiers = "w1280dp-h720dp-land")
class AdvancedRendererTest {

    @Test
    fun atmosphericPostFx_disablesAgslGracefullyUnderRobolectric() {
        val fx = AtmosphericPostFx()
        assertFalse("AGSL RuntimeShader must be disabled under Robolectric", fx.isAgslSupported)

        val bmp = Bitmap.createBitmap(320, 180, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        fx.drawPostAtmosphericGlaze(
            canvas = canvas,
            paint = paint,
            viewportWidth = 320f,
            viewportHeight = 180f,
            sunNormX = 0.2f,
            sunNormY = 0.1f,
            nightFactor = 0.25f,
            intensity = 1f,
        )
        assertNull("Fallback path must not leave an active Paint shader", paint.shader)
        bmp.recycle()
    }

    @Test
    fun characterArtwork_rendersAllMaterialsAndWeaponFlashesCleanly() {
        val artwork = CharacterArtwork()
        val cache = RenderCache()
        val proj = Projection25D().apply {
            configure(1280f, 720f, 2f, 35f, 0.99f, 0f, 0f)
        }
        val bmp = Bitmap.createBitmap(640, 480, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val repDesignsByMaterial = CosmeticSurfaceMaterial.entries.map { mat ->
            MechCosmeticCatalog.all.first { it.material == mat }
        }
        val repWeapons = listOf(
            MechWeaponCatalog.all.first { it.archetype.name == "AUTOMATIC" },
            MechWeaponCatalog.all.first { it.archetype.name == "LASER" },
            MechWeaponCatalog.all.first { it.archetype.name == "SNIPER" },
            MechWeaponCatalog.all.first { it.archetype.name == "MAGAZINE" },
            MechWeaponCatalog.all.first { it.archetype.name == "SCATTER" },
        )

        for (design in repDesignsByMaterial) {
            for (weapon in repWeapons) {
                val activePose = CharacterPose(
                    facingAngleRad = 0.65f,
                    fireRecoil = 0.9f,
                    fireRecoilArchetype = weapon.archetype,
                    fireRecoilPhase = 0.14f,
                    fireRecoilKick = 0.85f,
                    fireFlashIntensity = 1.0f,
                    fireShotSeed = 1,
                    walkWeight = 0.8f,
                    stridePhase = 1.1f,
                )
                val loadout = MechLoadout(
                    cosmeticId = design.id,
                    weaponId = weapon.id,
                )
                artwork.drawShadow(
                    canvas = canvas,
                    proj = proj,
                    cache = cache,
                    worldX = 0f,
                    worldY = 0f,
                    pose = activePose,
                    drawCastShadow = true,
                    drawSoftLayer = true,
                    shadowAlphaScale = 1f,
                    loadout = loadout,
                )
                artwork.drawCharacter(
                    canvas = canvas,
                    proj = proj,
                    cache = cache,
                    worldX = 0f,
                    worldY = 0f,
                    pose = activePose,
                    silhouetteOnly = false,
                    sunDirX = -0.55f,
                    sunDirY = -0.23f,
                    sunDirZ = 0.79f,
                    lightTintColor = Color.rgb(255, 240, 210),
                    nightFactor = 0.6f,
                    loadout = loadout,
                )
            }
        }
        bmp.recycle()
    }

    @Test
    fun worldRenderer_rendersAllQualityPresetsAndDayPhases() {
        val engine = GameEngine()
        engine.projection.configure(1280f, 720f, 2f, 35f, 0.99f, engine.playerX, engine.playerY)
        engine.setJoystickInput(0.75f, 0f)
        repeat(20) { engine.step(1f / 60f) }
        engine.fire()
        repeat(4) { engine.step(1f / 60f) }

        val renderer = WorldRenderer()
        val bmp = Bitmap.createBitmap(1280, 720, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val dayNight = DayNightCycle()
        val timesOfDay = floatArrayOf(0.0f, 0.25f, 0.52f, 0.68f, 0.76f)

        for (preset in QualityPreset.entries) {
            for (t in timesOfDay) {
                dayNight.setTimeOfDay(t)
                engine.projection.shadowOffsetXPerMeter = dayNight.shadowOffsetXPerMeter
                engine.projection.shadowOffsetYPerMeter = dayNight.shadowOffsetYPerMeter
                val stats = renderer.render(
                    canvas = canvas,
                    world = engine.world,
                    proj = engine.projection,
                    particles = engine.particles,
                    projectiles = engine.projectiles,
                    wildlife = engine.wildlife,
                    playerX = engine.playerX,
                    playerY = engine.playerY,
                    playerPose = engine.currentPose,
                    isDiscovered = false,
                    canInteractWithDiscovery = false,
                    quality = preset,
                    timeSec = t * 100f,
                    dayNight = dayNight,
                    mechLoadout = engine.mechLoadout,
                )
                assertTrue("World should draw entities on $preset at t=$t", stats.drawnEntities > 0)
            }
        }
        bmp.recycle()
    }
}
