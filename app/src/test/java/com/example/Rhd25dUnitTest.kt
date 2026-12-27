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

        assertEquals(24, engine.currentAmmo)
        assertEquals(24, engine.magazineCapacity)
        assertFalse("Reload should be ignored when magazine is already full", engine.reload())

        // Fire 2 rounds manually and perform a tactical mid-magazine reload
        assertTrue(engine.fire())
        assertEquals(23, engine.currentAmmo)
        repeat(15) { engine.step(1f / 60f) }
        assertTrue(engine.fire())
        assertEquals(22, engine.currentAmmo)

        assertTrue("Manual tactical reload should start when below capacity", engine.reload())
        assertTrue(engine.isReloading)
        assertFalse("Cannot fire while reloading", engine.fire())
        assertFalse("Cannot restart reload while already reloading", engine.reload())

        // Halfway through reload -> still reloading with positive progress
        repeat(40) { engine.step(1f / 60f) }
        assertTrue(engine.isReloading)
        assertTrue(engine.reloadProgress in 0.2f..0.85f)

        // Finish reload -> magazine returns cleanly to 24/24
        repeat(50) { engine.step(1f / 60f) }
        assertFalse(engine.isReloading)
        assertEquals(24, engine.currentAmmo)
        assertEquals(0f, engine.reloadProgress, 0.001f)

        // Drain full magazine to 0
        repeat(24) {
            assertTrue("Shot $it should succeed", engine.fire())
            repeat(15) { engine.step(1f / 60f) }
        }
        assertEquals(0, engine.currentAmmo)

        // Pulling trigger on empty magazine refuses to fire and initiates reload automatically
        assertFalse(engine.fire())
        assertTrue(engine.isReloading)
        repeat(90) { engine.step(1f / 60f) }
        assertFalse(engine.isReloading)
        assertEquals(24, engine.currentAmmo)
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

    @Test
    fun dayNightCycle_progressesAcrossPhasesRotatesShadowsAndStaysReadable() {
        val cycle = com.example.game.render.DayNightCycle()
        assertEquals(com.example.game.render.DayPhase.MORNING, cycle.phase)
        assertTrue("Morning should be daylight", cycle.nightFactor < 0.05f)

        cycle.setTimeOfDay(0.25f)
        assertEquals(com.example.game.render.DayPhase.DAWN, cycle.phase)
        assertTrue("Dawn sun should illuminate with warm light", cycle.shadowAlphaScale > 0.5f)

        cycle.setTimeOfDay(0.32f)
        val morningShadowX = cycle.shadowOffsetXPerMeter

        cycle.setTimeOfDay(0.52f)
        assertEquals(com.example.game.render.DayPhase.DAY, cycle.phase)
        assertEquals(0f, cycle.nightFactor, 0.01f)

        cycle.setTimeOfDay(0.68f)
        assertEquals(com.example.game.render.DayPhase.GOLDEN_HOUR, cycle.phase)
        val eveningShadowX = cycle.shadowOffsetXPerMeter
        assertTrue(
            "Shadow X offset should sweep from East to West across the day ($morningShadowX vs $eveningShadowX)",
            morningShadowX * eveningShadowX < 0f,
        )

        cycle.setTimeOfDay(0.76f)
        assertEquals(com.example.game.render.DayPhase.DUSK, cycle.phase)
        assertTrue("Dusk should trigger warm local glows", cycle.warmLightIntensity > 0.25f)

        cycle.setTimeOfDay(0.00f)
        assertEquals(com.example.game.render.DayPhase.NIGHT, cycle.phase)
        assertTrue("Midnight should reach full nightFactor", cycle.nightFactor > 0.9f)
        assertTrue("Midnight should show subtle horizon stars", cycle.starVisibility > 0.8f)
        val nightAlpha = (cycle.ambientTintColor ushr 24) and 0xFF
        assertTrue("Night ambient veil must keep world readable (alpha=$nightAlpha)", nightAlpha in 60..135)

        // Wrap-around progression via update(dt)
        cycle.setTimeOfDay(0.999f)
        repeat(60) { cycle.update(0.05f) }
        assertTrue("timeOfDay must wrap smoothly into [0, 1)", cycle.timeOfDay in 0f..1f)
        assertTrue("Wrapped time should advance past midnight", cycle.timeOfDay < 0.05f)
    }

    @Test
    fun bootDustParticles_emitOnMovementSyncLightingAndClearOnReset() {
        val engine = GameEngine()
        val initialTime = engine.dayNight.timeOfDay
        assertEquals(0, engine.particles.activePuffCount)

        // Running right should trigger alternating boot-heel dust wisps & kicked sand grains
        engine.setJoystickInput(1f, 0f)
        repeat(45) { engine.step(1f / 60f) }
        assertTrue("Day/night clock should advance during gameplay", engine.dayNight.timeOfDay != initialTime)
        assertEquals(engine.dayNight.shadowOffsetXPerMeter, engine.projection.shadowOffsetXPerMeter, 0.001f)
        assertEquals(engine.dayNight.shadowOffsetYPerMeter, engine.projection.shadowOffsetYPerMeter, 0.001f)
        assertTrue("Running on sand should emit active dust puffs", engine.particles.activePuffCount > 0)

        // Reset clears active footstep dust immediately
        engine.resetPlayerToSpawn()
        assertEquals(0, engine.particles.activePuffCount)

        // Standing still should eventually fade all emitted puffs back to zero
        engine.particles.emitFootstep(0f, 0f, facingAngleRad = 0f, isLeftFoot = true, isRunning = false)
        assertTrue(engine.particles.activePuffCount > 0)
        repeat(40) { engine.step(1f / 60f) }
        assertEquals("Idle dust puffs should fade out completely", 0, engine.particles.activePuffCount)
    }

    @Test
    fun locomotion_blendsSmoothlyAndStaysGroundedAcrossWalkRunAndStop() {
        val anim = com.example.game.character.CharacterAnimator()
        val maxSpeed = 6.2f

        // 1. Idle -> slow walk -> full run ramp
        var prevBob = anim.pose.bodyBobMeters
        var prevWalkW = anim.pose.walkWeight
        var prevRunW = anim.pose.runWeight
        var walkSteps = 0
        var runSteps = 0
        var sawHeelStrike = false
        var sawToeOff = false
        var maxAbsBob = 0f
        var maxLateralWeightShift = 0f

        // Slow walk (0.32x maxSpeed) for 1.5s
        repeat(90) {
            if (anim.update(1f / 60f, maxSpeed * 0.32f, 0f, maxSpeed)) walkSteps++
            val p = anim.pose
            assertTrue("No abrupt bob pop during walk", abs(p.bodyBobMeters - prevBob) < 0.025f)
            assertTrue("walkWeight must change smoothly", abs(p.walkWeight - prevWalkW) < 0.25f)
            if (p.leftFootPitch < -0.05f || p.rightFootPitch < -0.05f) sawHeelStrike = true
            if (p.leftFootPitch > 0.08f || p.rightFootPitch > 0.08f) sawToeOff = true
            maxAbsBob = maxOf(maxAbsBob, abs(p.bodyBobMeters))
            maxLateralWeightShift = maxOf(maxLateralWeightShift, abs(p.pelvisShiftR))
            prevBob = p.bodyBobMeters
            prevWalkW = p.walkWeight
            prevRunW = p.runWeight
        }
        assertEquals(LocomotionState.WALK, anim.pose.locomotion)
        assertTrue("Slow walk should show heel-strike dorsiflexion", sawHeelStrike)
        assertTrue("Slow walk should show toe-off plantarflexion", sawToeOff)
        assertTrue("Mech should transfer chassis weight over supporting leg (max=$maxLateralWeightShift)", maxLateralWeightShift > 0.025f)
        assertTrue("Walk footsteps should fire naturally (got $walkSteps)", walkSteps in 2..6)

        // Ramp into full run (1.0x maxSpeed) for 1.5s
        repeat(90) {
            if (anim.update(1f / 60f, maxSpeed, 0f, maxSpeed)) runSteps++
            val p = anim.pose
            assertTrue("No abrupt bob pop during walk->run", abs(p.bodyBobMeters - prevBob) < 0.03f)
            assertTrue("runWeight must blend smoothly", abs(p.runWeight - prevRunW) < 0.22f)
            assertTrue("At least one foot stays low near ground during stance", minOf(p.leftFootZ, p.rightFootZ) <= 0.19f)
            maxAbsBob = maxOf(maxAbsBob, abs(p.bodyBobMeters))
            prevBob = p.bodyBobMeters
            prevRunW = p.runWeight
        }
        assertEquals(LocomotionState.RUN, anim.pose.locomotion)
        assertTrue("Run cadence ($runSteps) should be faster than slow walk ($walkSteps)", runSteps > walkSteps)
        assertTrue("Vertical bounce must stay restrained (max=$maxAbsBob)", maxAbsBob < 0.065f)

        // Stop smoothly -> feet return to neutral stance cleanly
        repeat(90) { anim.update(1f / 60f, 0f, 0f, maxSpeed) }
        assertEquals(LocomotionState.IDLE, anim.pose.locomotion)
        assertTrue("Walk weight settles to ~0", anim.pose.walkWeight < 0.05f)
        assertTrue("Run weight settles to ~0", anim.pose.runWeight < 0.05f)
        assertTrue("Left foot settles near rest", abs(anim.pose.leftFootF) < 0.04f)
        assertTrue("Right foot settles near rest", abs(anim.pose.rightFootF) < 0.04f)
    }

    @Test
    fun locomotion_handlesAllEightDirectionsRapidTurnsAndFrameRates() {
        val maxSpeed = 6.2f

        // 1. Verify all 8 directions settle cleanly with zero NaN values
        for (i in 0 until 8) {
            val anim = com.example.game.character.CharacterAnimator()
            val angle = (i * Math.PI / 4.0).toFloat()
            val vx = kotlin.math.cos(angle) * maxSpeed * 0.75f
            val vy = kotlin.math.sin(angle) * maxSpeed * 0.75f
            repeat(60) { anim.update(1f / 60f, vx, vy, maxSpeed) }
            val p = anim.pose
            assertFalse(p.bodyRoll.isNaN())
            assertFalse(p.leftFootF.isNaN())
            assertFalse(p.pelvisShiftR.isNaN())
            assertFalse(p.backpackSwayR.isNaN())
            assertEquals(FacingDirection8.fromAngleRad(angle), p.facing8)
        }

        // 2. Rapid direction reversal produces smooth bank lean instead of instant snap
        val turnAnim = com.example.game.character.CharacterAnimator()
        repeat(30) { turnAnim.update(1f / 60f, maxSpeed, 0f, maxSpeed) }
        val angleBefore = turnAnim.facingAngleRad
        turnAnim.update(1f / 60f, -maxSpeed, 0.25f, maxSpeed)
        val singleFrameDelta = abs(com.example.game.character.CharacterAnimator.wrapAnglePi(turnAnim.facingAngleRad - angleBefore))
        assertTrue("Turn must not snap 180 deg in a single frame (got $singleFrameDelta)", singleFrameDelta < 1.0f)
        repeat(6) { turnAnim.update(1f / 60f, -maxSpeed, 0.25f, maxSpeed) }
        assertTrue("Sharp turning should induce subtle bodyRoll lean", abs(turnAnim.pose.bodyRoll) > 0.015f)

        // 3. Delta-time consistency across 30fps, 60fps, and 120fps over 1.0s
        fun simulate(fps: Int): Pair<Int, Float> {
            val a = com.example.game.character.CharacterAnimator()
            var steps = 0
            val dt = 1f / fps
            repeat(fps) {
                if (a.update(dt, maxSpeed * 0.85f, 0f, maxSpeed)) steps++
            }
            return steps to a.pose.stridePhase
        }

        val (steps30, phase30) = simulate(30)
        val (steps60, phase60) = simulate(60)
        val (steps120, phase120) = simulate(120)
        assertTrue("Footstep counts should stay consistent (30:$steps30 60:$steps60 120:$steps120)", abs(steps30 - steps120) <= 1)
        assertTrue("60fps vs 120fps stride phase should match closely ($phase60 vs $phase120)", abs(com.example.game.character.CharacterAnimator.wrapAnglePi(phase60 - phase120)) < 0.35f)
        assertTrue("30fps vs 60fps stride phase should match closely ($phase30 vs $phase60)", abs(com.example.game.character.CharacterAnimator.wrapAnglePi(phase30 - phase60)) < 0.55f)
    }

    @Test
    fun modularMechUpgrades_modifyWeaponsVolleysAndArmorMass() {
        val engine = GameEngine()
        engine.projection.configure(2400f, 1080f, 2.75f, 35f, 0.99f, 0f, 0f)

        // Default loadout preserves standard autocannon (24 rounds) & chassis speed
        assertEquals(com.example.game.character.ArmAttachment.ROTARY_AUTOCANNON, engine.mechLoadout.armAttachment)
        assertEquals(com.example.game.character.ArmorPlating.STANDARD_CHASSIS, engine.mechLoadout.armorPlating)
        assertEquals(24, engine.magazineCapacity)
        val baseSpeed = engine.effectiveMaxSpeedMetersPerSec

        // Equip Twin Plasma Lance (Helio Laser Lance) -> 14-round mag, refilled on swap
        engine.equipArmAttachment(com.example.game.character.ArmAttachment.TWIN_PLASMA_LANCE)
        assertEquals(14, engine.magazineCapacity)
        assertEquals(14, engine.currentAmmo)
        assertTrue(engine.fire())
        assertEquals(1, engine.projectiles.activeBoltCount)
        assertEquals(13, engine.currentAmmo)

        // Equip Heavy Siege Gauntlet (Riot Flak Shotgun) -> 8-round mag, fires 3-pellet Tri-Choke fan per trigger pull
        engine.projectiles.clear()
        engine.equipArmAttachment(com.example.game.character.ArmAttachment.HEAVY_SIEGE_GAUNTLET)
        assertEquals(8, engine.magazineCapacity)
        assertEquals(8, engine.currentAmmo)
        assertTrue(engine.fire())
        assertEquals("Tri-Choke shotgun should fire 3 bolts per shot", 3, engine.projectiles.activeBoltCount)
        assertEquals(7, engine.currentAmmo)

        // Equip Reinforced Bulwark & Juggernaut Siege -> progressively heavier stride & speed scaling
        engine.equipArmorPlating(com.example.game.character.ArmorPlating.REINFORCED_BULWARK)
        val bulwarkSpeed = engine.effectiveMaxSpeedMetersPerSec
        assertTrue(bulwarkSpeed < baseSpeed)

        engine.equipArmorPlating(com.example.game.character.ArmorPlating.JUGGERNAUT_SIEGE)
        val juggernautSpeed = engine.effectiveMaxSpeedMetersPerSec
        assertTrue(juggernautSpeed < bulwarkSpeed)

        // Walking with Juggernaut armor remains smooth & grounded across 60 frames
        engine.setJoystickInput(1f, 0f)
        repeat(60) {
            engine.step(1f / 60f)
            assertFalse(engine.currentPose.bodyBobMeters.isNaN())
            assertFalse(engine.currentPose.pelvisShiftR.isNaN())
        }
        assertEquals(35f, engine.projection.pitchDegrees, 0.001f)
        assertEquals(0.99f, engine.projection.zoom, 0.001f)
    }
}


