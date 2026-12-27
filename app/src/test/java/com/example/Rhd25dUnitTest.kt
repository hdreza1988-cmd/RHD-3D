package com.example

import com.example.game.GameEngine
import com.example.game.character.FacingDirection8
import com.example.game.character.LocomotionState
import com.example.game.projection.Projection25D
import com.example.game.projection.ScreenPoint
import com.example.game.projection.WorldPoint
import com.example.game.world.StructureEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.abs
import kotlin.math.hypot

class Rhd25dUnitTest {

    @Test
    fun projectionRoundTrip_accurateAcrossAngles() {
        val proj = Projection25D()
        val sp = ScreenPoint()
        val wp = WorldPoint()
        val angles = listOf(35f, 60f, 80f)
        val samples = listOf(
            0f to 0f,
            12.5f to -8.25f,
            -17.0f to 14.4f,
            3.3f to 22.1f,
        )

        for (angle in angles) {
            proj.configure(
                viewportWidth = 1080f,
                viewportHeight = 2340f,
                density = 2.75f,
                pitchDegrees = angle,
                zoom = 1.15f,
                cameraX = 2.5f,
                cameraY = -4.0f,
            )
            for ((wx, wy) in samples) {
                proj.project(wx, wy, 0f, sp)
                proj.screenToGround(sp.x, sp.y, wp)
                assertEquals("X mismatch at $angle deg", wx, wp.x, 0.001f)
                assertEquals("Y mismatch at $angle deg", wy, wp.y, 0.001f)
            }
        }
    }

    @Test
    fun projectionHeight_increasesAsAngleLowers() {
        val proj = Projection25D()
        proj.configure(1080f, 2340f, 2.75f, 60f, 1.0f, 0f, 0f)
        val height60 = proj.heightToPixels(4f)
        proj.configure(1080f, 2340f, 2.75f, 40f, 1.0f, 0f, 0f)
        val height40 = proj.heightToPixels(4f)
        assertTrue("Lower camera angle must show taller vertical sides", height40 > height60)
    }

    @Test
    fun joystickMapping_allEightDirectionsPreserveFacingAndUniformSpeed() {
        val cases = listOf(
            Triple(1f, 0f, FacingDirection8.E),
            Triple(0.707f, 0.707f, FacingDirection8.SE),
            Triple(0f, 1f, FacingDirection8.S),
            Triple(-0.707f, 0.707f, FacingDirection8.SW),
            Triple(-1f, 0f, FacingDirection8.W),
            Triple(-0.707f, -0.707f, FacingDirection8.NW),
            Triple(0f, -1f, FacingDirection8.N),
            Triple(0.707f, -0.707f, FacingDirection8.NE),
        )

        val proj = Projection25D()
        proj.configure(1080f, 2340f, 2.75f, 60f, 1.0f, 0f, 0f)
        val dir = WorldPoint()

        for ((jx, jy, expectedDir) in cases) {
            proj.mapJoystickToWorldDirection(jx, jy, dir)
            val mag = hypot(dir.x, dir.y)
            assertEquals("Normalized speed should stay uniform for $expectedDir", 1.0f, mag, 0.02f)

            val engine = GameEngine()
            engine.projection.configure(1080f, 2340f, 2.75f, 60f, 1.0f, 0f, 0f)
            engine.setJoystickInput(jx, jy)
            repeat(35) { engine.step(1f / 60f) }

            assertEquals("Expected facing $expectedDir", expectedDir, engine.currentPose.facing8)
            assertEquals("Expected RUNNING state at full stick", LocomotionState.RUN, engine.currentPose.locomotion)
        }
    }

    @Test
    fun depthSortingAndOcclusion_ordersNorthBeforeSouth() {
        val world = GameEngine().world
        val waystation = world.entities.filterIsInstance<StructureEntity>().first { it.id == "waystation_main" }
        val pergola = world.entities.filterIsInstance<StructureEntity>().first { it.id == "pergola_south" }
        val sorted = world.entities.sortedBy { it.sortY }

        assertTrue(
            "Waystation (north) must sort before Pergola (south)",
            sorted.indexOf(waystation) < sorted.indexOf(pergola),
        )
        assertTrue(
            "Red Spire landmark must sort north of Watchtower",
            world.landmark.sortY < world.entities.first { it.id == "watchtower_main" }.sortY,
        )
    }

    @Test
    fun collisionAndDiscovery_keepsPlayerOutOfStructuresAndTriggersCairn() {
        val engine = GameEngine()
        engine.projection.configure(1080f, 2340f, 2.75f, 60f, 1.0f, 0f, 0f)

        // Cannot interact with cairn from spawn
        assertFalse(engine.canInteractWithDiscovery)
        assertFalse(engine.triggerDiscovery())

        // Walk east along the sandy spur toward the Sun-Dial Survey Cairn (13.0, 1.8)
        engine.setJoystickInput(1f, -0.22f)
        repeat(180) {
            if (engine.canInteractWithDiscovery) return@repeat
            engine.step(1f / 60f)
        }

        assertTrue(
            "Player should reach interaction range of Survey Cairn (pos=${engine.playerX}, ${engine.playerY})",
            engine.canInteractWithDiscovery,
        )
        assertTrue(engine.triggerDiscovery())
        assertTrue(engine.isDiscoveryComplete)

        // Ensure player does not clip inside the cairn plinth collision radius
        val distToCairn = hypot(
            engine.playerX - engine.world.discoveryPoint.x,
            engine.playerY - engine.world.discoveryPoint.y,
        )
        assertTrue("Player must remain outside cairn plinth", distToCairn >= engine.world.discoveryPoint.collisionRadius + 0.35f)

        // Camera smoothly follows toward player position
        assertTrue(abs(engine.camera.x - engine.playerX) < 3.0f)
        assertTrue(abs(engine.camera.y - engine.playerY) < 3.5f)
    }

    @Test
    fun cosmeticPoseTransition_blendsSmoothlyAndPulsesBriefly() {
        val engine = GameEngine()
        engine.projection.configure(2400f, 1080f, 2.75f, 60f, 1.0f, 0f, 0f)

        // Starts in relaxed pose with no transition light effect
        assertEquals(0f, engine.currentPose.activePoseBlend, 0.001f)
        assertEquals(0f, engine.currentPose.transitionPulse, 0.001f)

        // Begin moving -> brief transition pulse fires and activePoseBlend ramps smoothly
        engine.setJoystickInput(0.75f, 0f)
        var peakActivatingPulse = 0f
        var sawIntermediateBlend = false
        repeat(40) {
            engine.step(1f / 60f)
            val p = engine.currentPose
            if (p.transitionPulse > peakActivatingPulse) peakActivatingPulse = p.transitionPulse
            if (p.activePoseBlend in 0.15f..0.85f) sawIntermediateBlend = true
        }
        assertTrue("Pose should blend smoothly through intermediate values", sawIntermediateBlend)
        assertTrue("Transition should emit a brief stylized light pulse", peakActivatingPulse > 0.45f)
        assertTrue("Pose should reach active stance while moving", engine.currentPose.activePoseBlend > 0.90f)
        assertEquals("Light pulse must settle cleanly to zero", 0f, engine.currentPose.transitionPulse, 0.02f)

        // Release input -> blends smoothly back to relaxed pose with gentler settle pulse
        engine.setJoystickInput(0f, 0f)
        var peakRelaxPulse = 0f
        repeat(60) {
            engine.step(1f / 60f)
            if (engine.currentPose.transitionPulse > peakRelaxPulse) {
                peakRelaxPulse = engine.currentPose.transitionPulse
            }
        }
        assertTrue("Return to relaxed pose should also pulse softly", peakRelaxPulse > 0.2f)
        assertTrue("Pose should return to relaxed stance at rest", engine.currentPose.activePoseBlend < 0.08f)
        assertEquals("Relax transition pulse must fade cleanly", 0f, engine.currentPose.transitionPulse, 0.02f)
    }

    @Test
    fun fire_manualOnly_spawnsBoltCooldownAndRecoil() {
        val engine = GameEngine()
        engine.projection.configure(2400f, 1080f, 2.75f, 60f, 1.0f, 0f, 0f)

        // Never auto-fires while idle or while moving without explicit fire() call
        repeat(60) { engine.step(1f / 60f) }
        assertEquals(0, engine.projectiles.activeBoltCount)
        engine.setJoystickInput(1f, 0f)
        repeat(40) { engine.step(1f / 60f) }
        assertEquals(0, engine.projectiles.activeBoltCount)
        assertEquals(0f, engine.currentPose.fireRecoil, 0.001f)

        // Manual fire succeeds immediately, updates count, triggers recoil, and enforces cooldown
        assertTrue(engine.fire())
        assertEquals(1, engine.projectiles.activeBoltCount)
        assertFalse("Immediate second shot should be blocked by cooldown", engine.fire())

        engine.step(1f / 60f)
        assertTrue("Fire recoil should kick sharply right after firing", engine.currentPose.fireRecoil > 0.7f)

        // After cooldown window passes, another manual shot is allowed and recoil settles
        repeat(18) { engine.step(1f / 60f) }
        assertTrue("Recoil should decay smoothly to zero", engine.currentPose.fireRecoil < 0.05f)
        assertTrue("Manual fire should work again after cooldown", engine.fire())
        assertEquals(2, engine.projectiles.activeBoltCount)
    }

    @Test
    fun fire_boltImpactsSolidStructure() {
        val engine = GameEngine()
        engine.projection.configure(2400f, 1080f, 2.75f, 60f, 1.0f, 0f, 0f)

        // Face north toward waystation_main directly north of spawn
        engine.setJoystickInput(0f, -1f)
        repeat(10) { engine.step(1f / 60f) }
        engine.setJoystickInput(0f, 0f)

        assertEquals(0, engine.projectiles.totalImpacts)
        assertTrue(engine.fire())

        repeat(90) { engine.step(1f / 60f) }
        assertTrue(
            "Fired bolt aimed toward the northern waystation should register an impact",
            engine.projectiles.totalImpacts > 0,
        )
    }

    @Test
    fun wildlife_wandersInsideBoundsAndFleesPlayer() {
        val engine = GameEngine()
        val wildlife = engine.wildlife
        assertTrue("Wildlife pool should contain critters", wildlife.count >= 8)

        val hasScorpion = wildlife.critters.any { it.kind == com.example.game.world.WildlifeKind.SCORPION }
        val hasLizard = wildlife.critters.any { it.kind == com.example.game.world.WildlifeKind.LIZARD }
        assertTrue("Wildlife should include scorpions", hasScorpion)
        assertTrue("Wildlife should include sand lizards", hasLizard)

        val initialXs = FloatArray(wildlife.count) { wildlife.critters[it].x }
        val initialYs = FloatArray(wildlife.count) { wildlife.critters[it].y }

        // Advance simulation so critters wander around their desert territories
        repeat(150) { engine.step(1f / 60f) }

        var anyMoved = false
        for (i in 0 until wildlife.count) {
            val c = wildlife.critters[i]
            assertTrue("Critter X stayed in world bounds", c.x in engine.world.minX..engine.world.maxX)
            assertTrue("Critter Y stayed in world bounds", c.y in engine.world.minY..engine.world.maxY)
            if (hypot(c.x - initialXs[i], c.y - initialYs[i]) > 0.25f) {
                anyMoved = true
            }
        }
        assertTrue("At least one wandering critter should move noticeably", anyMoved)

        // Place a critter right beside the player and verify it enters fleeing state & moves away
        val target = wildlife.critters[0]
        target.x = engine.playerX + 1.2f
        target.y = engine.playerY
        val startDist = hypot(target.x - engine.playerX, target.y - engine.playerY)
        repeat(30) { wildlife.update(1f / 60f, engine.world, engine.playerX, engine.playerY) }
        val afterDist = hypot(target.x - engine.playerX, target.y - engine.playerY)
        assertTrue("Critter close to player should flee further away", afterDist > startDist + 0.4f)
    }

    @Test
    fun weapon_ammoDepletionAndReload_worksAccurately() {
        val engine = GameEngine()
        engine.projection.configure(2400f, 1080f, 2.75f, 60f, 1.0f, 0f, 0f)

        assertEquals(12, engine.currentAmmo)
        assertEquals(12, engine.magazineCapacity)
        assertFalse("Reload should be ignored when magazine is already full", engine.reload())

        // Fire 2 rounds manually and perform a tactical mid-magazine reload
        assertTrue(engine.fire())
        assertEquals(11, engine.currentAmmo)
        repeat(15) { engine.step(1f / 60f) }
        assertTrue(engine.fire())
        assertEquals(10, engine.currentAmmo)

        assertTrue("Manual tactical reload should start when below capacity", engine.reload())
        assertTrue(engine.isReloading)
        assertFalse("Cannot fire while reloading", engine.fire())
        assertFalse("Cannot restart reload while already reloading", engine.reload())

        // Halfway through reload -> still reloading with positive progress
        repeat(40) { engine.step(1f / 60f) }
        assertTrue(engine.isReloading)
        assertTrue(engine.reloadProgress in 0.2f..0.85f)

        // Finish reload -> magazine returns cleanly to 12/12
        repeat(50) { engine.step(1f / 60f) }
        assertFalse(engine.isReloading)
        assertEquals(12, engine.currentAmmo)
        assertEquals(0f, engine.reloadProgress, 0.001f)

        // Drain full magazine to 0
        repeat(12) {
            assertTrue("Shot $it should succeed", engine.fire())
            repeat(15) { engine.step(1f / 60f) }
        }
        assertEquals(0, engine.currentAmmo)

        // Pulling trigger on empty magazine refuses to fire and initiates reload automatically
        assertFalse(engine.fire())
        assertTrue(engine.isReloading)
        repeat(90) { engine.step(1f / 60f) }
        assertFalse(engine.isReloading)
        assertEquals(12, engine.currentAmmo)
    }

    @Test
    fun graphicsSettings_allowsThreePresetsAndKeepsCameraLocked() {
        val defaultSettings = com.example.game.settings.GameSettings()
        assertEquals(35f, defaultSettings.cameraAngleDegrees, 0.001f)
        assertEquals(0.99f, defaultSettings.cameraZoom, 0.001f)
        assertEquals(com.example.game.settings.QualityPreset.HIGH, defaultSettings.qualityPreset)

        for (preset in com.example.game.settings.QualityPreset.entries) {
            val updated = defaultSettings.copy(qualityPreset = preset)
            assertEquals(preset, updated.qualityPreset)
            assertEquals(35f, updated.cameraAngleDegrees, 0.001f)
            assertEquals(0.99f, updated.cameraZoom, 0.001f)
        }
        assertEquals(3, com.example.game.settings.QualityPreset.entries.size)

        val engine = GameEngine()
        assertEquals(35f, engine.projection.pitchDegrees, 0.001f)
        assertEquals(0.99f, engine.projection.zoom, 0.001f)
    }
}

