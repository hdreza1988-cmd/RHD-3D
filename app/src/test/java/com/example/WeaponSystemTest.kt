package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import com.example.game.GameEngine
import com.example.game.GameViewModel
import com.example.game.GarageTab
import com.example.game.character.ArmAttachment
import com.example.game.equipment.EquipmentPersistence
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.PersistedEquipmentState
import com.example.game.projection.Projection25D
import com.example.game.render.RenderCache
import com.example.game.settings.QualityPreset
import com.example.game.weapon.MechWeaponCatalog
import com.example.game.weapon.WeaponArchetype
import com.example.game.weapon.WeaponTrait
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class WeaponSystemTest {

    @Test
    fun catalog_has30UniqueWeaponsAcross5RequestedTypesShapesPalettesAndTraits() {
        val all = MechWeaponCatalog.all
        assertEquals(30, all.size)
        assertEquals(30, all.map { it.id }.toSet().size)
        assertEquals(30, all.map { it.code }.toSet().size)
        assertEquals(30, all.map { it.name }.toSet().size)
        assertEquals(30, all.map { it.index }.toSet().size)

        // Exactly 6 models for each of the 5 requested types
        assertEquals(
            setOf(
                WeaponArchetype.AUTOMATIC,
                WeaponArchetype.LASER,
                WeaponArchetype.SNIPER,
                WeaponArchetype.MAGAZINE,
                WeaponArchetype.SCATTER,
            ),
            WeaponArchetype.entries.toSet(),
        )
        for (archetype in WeaponArchetype.entries) {
            val count = all.count { it.archetype == archetype }
            assertEquals("Expected 6 models for $archetype", 6, count)
        }

        // Exactly 5 models per rarity tier
        for (rarity in EquipmentRarity.entries) {
            val count = all.count { it.rarity == rarity }
            assertEquals("Expected 5 models for $rarity", 5, count)
        }

        // Every single gun has a distinct physical shape (even checking discrete parts alone!)
        val shapeSignatures = all.map {
            listOf(
                it.shape.silhouette,
                it.shape.barrelCount,
                it.shape.stock,
                it.shape.feed,
                it.shape.optic,
                it.shape.muzzle,
            )
        }.toSet()
        assertEquals("Every gun must have a completely distinct physical shape", 30, shapeSignatures.size)

        // Every single gun has a unique color palette and unique primary color
        assertEquals("Every gun must have a unique palette", 30, all.map { it.palette }.toSet().size)
        assertEquals("Every gun must have a unique primary color", 30, all.map { it.palette.primary }.toSet().size)

        // Every single gun has its own unique WeaponTrait
        assertEquals(30, WeaponTrait.entries.size)
        assertEquals("Every gun must have its own unique characteristic", 30, all.map { it.trait }.toSet().size)

        // Default gun exists and matches expected default id
        assertEquals(MechWeaponCatalog.DEFAULT_ID, MechWeaponCatalog.defaultWeapon.id)
        assertTrue(MechWeaponCatalog.defaultWeapon.isDefault)
        assertEquals(1, all.count { it.isDefault })
    }

    @Test
    fun persistence_roundTripsConfirmedWeaponIdAndHandlesLegacyFallback() {
        val targetWeaponId = "gun_24_horizon_zero"
        val original = PersistedEquipmentState(
            inventory = emptyList(),
            equippedIds = EquipmentSlot.entries.associateWith { null },
            auxiliaryItems = emptyList(),
            confirmedWeaponId = targetWeaponId,
            armAttachment = ArmAttachment.TWIN_PLASMA_LANCE,
        )
        val encoded = EquipmentPersistence.encode(original)
        val decoded = EquipmentPersistence.decodeAndValidate(encoded)
        assertNotNull(decoded)
        assertEquals(targetWeaponId, decoded?.confirmedWeaponId)

        val legacyJson = """{"schemaVersion":1,"inventory":[],"equippedIds":{},"auxiliaryItems":[],"armAttachment":"ROTARY_AUTOCANNON","legacyArmorTier":"STANDARD_CHASSIS"}"""
        val legacyDecoded = EquipmentPersistence.decodeAndValidate(legacyJson)
        assertNotNull(legacyDecoded)
        assertEquals(MechWeaponCatalog.DEFAULT_ID, legacyDecoded?.confirmedWeaponId)

        val unknownJson = """{"schemaVersion":1,"confirmedWeaponId":"gun_99_missing","inventory":[],"equippedIds":{},"auxiliaryItems":[]}"""
        val unknownDecoded = EquipmentPersistence.decodeAndValidate(unknownJson)
        assertNotNull(unknownDecoded)
        assertEquals(MechWeaponCatalog.DEFAULT_ID, unknownDecoded?.confirmedWeaponId)
    }

    @Test
    fun viewModel_keepsWeaponPreviewSeparateFromConfirmedAndPersistsOnConfirm() {
        val tempFile = File.createTempFile("rhd3d_weapon_test_", ".json")
        tempFile.deleteOnExit()

        val vm = GameViewModel()
        vm.attachStorageFileForTesting(tempFile, reloadExisting = false)
        vm.openGarage(GarageTab.GUNS)

        assertEquals(MechWeaponCatalog.DEFAULT_ID, vm.uiState.value.confirmedWeaponId)
        assertNull(vm.uiState.value.previewWeaponId)

        vm.previewWeapon("gun_30_apex_shredder")
        assertEquals("gun_30_apex_shredder", vm.uiState.value.previewWeaponId)
        assertEquals("gun_30_apex_shredder", vm.uiState.value.previewLoadout.weaponId)
        assertEquals(MechWeaponCatalog.DEFAULT_ID, vm.uiState.value.confirmedWeaponId)
        assertEquals(MechWeaponCatalog.DEFAULT_ID, vm.engine.mechLoadout.weaponId)

        vm.deployToSandbox()
        assertNull(vm.uiState.value.previewWeaponId)
        assertEquals(MechWeaponCatalog.DEFAULT_ID, vm.engine.mechLoadout.weaponId)

        vm.openGarage(GarageTab.GUNS)
        vm.previewWeapon("gun_19_gauss_mark1")
        assertEquals("gun_19_gauss_mark1", vm.uiState.value.previewWeaponId)
        vm.returnToLobby()
        assertNull(vm.uiState.value.previewWeaponId)

        vm.openGarage(GarageTab.GUNS)
        vm.previewWeapon("gun_24_horizon_zero")
        vm.confirmWeaponSelection()
        assertNull(vm.uiState.value.previewWeaponId)
        assertEquals("gun_24_horizon_zero", vm.uiState.value.confirmedWeaponId)
        assertEquals("gun_24_horizon_zero", vm.engine.mechLoadout.weaponId)
        assertEquals(12, vm.engine.magazineCapacity)

        val reloadedVm = GameViewModel()
        reloadedVm.attachStorageFileForTesting(tempFile, reloadExisting = true)
        assertEquals("gun_24_horizon_zero", reloadedVm.uiState.value.confirmedWeaponId)
        assertEquals("gun_24_horizon_zero", reloadedVm.engine.mechLoadout.weaponId)
    }

    @Test
    fun gameEngine_executesUniqueTraitsAndBallistics() {
        val engine = GameEngine()

        // Default Automatic W-01: 1 bolt, mag 24
        assertEquals(24, engine.magazineCapacity)
        assertTrue(engine.fire())
        assertEquals(1, engine.projectiles.activeBoltCount)
        assertEquals(0, engine.projectiles.activeBeamCount)
        assertEquals(23, engine.currentAmmo)

        // Magazine-fed 3-Round Burst W-21: single trigger pull launches 3 rounds across steps
        engine.resetPlayerToSpawn()
        engine.equipWeaponModel("gun_21_cobalt_needle")
        assertEquals(18, engine.magazineCapacity)
        assertTrue(engine.fire())
        assertEquals(17, engine.currentAmmo)
        repeat(8) { engine.step(0.025f) } // 0.20s > 2 * 0.065s burst spacing
        assertEquals(15, engine.currentAmmo)
        assertTrue(engine.projectiles.activeBoltCount >= 3)

        // Quick-Strip W-23 reloads 50% faster when mag is at least half full
        engine.resetPlayerToSpawn()
        engine.equipWeaponModel("gun_23_valkyrie_lance")
        assertEquals(14, engine.magazineCapacity)
        assertTrue(engine.fire()) // 13/14 left (>= half full)
        assertTrue(engine.reload())
        repeat(15) { engine.step(0.035f) } // 0.525s > 0.90s * 0.50f (0.45s)
        assertFalse(engine.isReloading)
        assertEquals(14, engine.currentAmmo)

        // Tactical Reload W-19 reloads 30% faster mid-magazine (1.05s * 0.70 = 0.735s)
        engine.resetPlayerToSpawn()
        engine.equipWeaponModel("gun_19_gauss_mark1")
        assertTrue(engine.fire())
        assertTrue(engine.reload())
        repeat(20) { engine.step(0.04f) } // 0.80s > 0.735s, < 1.05s dry reload
        assertFalse("W-19 mid-mag tactical reload should finish by 0.80s", engine.isReloading)
        assertEquals(16, engine.currentAmmo)

        // Staggered Twin W-03 and Double-Tap W-17 emit 1st barrel immediately, 2nd after short step, 1 ammo total
        for (staggerId in listOf("gun_03_iron_jackal", "gun_17_colossus_salvo")) {
            engine.resetPlayerToSpawn()
            engine.equipWeaponModel(staggerId)
            val startAmmo = engine.currentAmmo
            assertTrue(engine.fire())
            assertEquals("$staggerId should fire 1st barrel immediately", 1, engine.projectiles.activeBoltCount)
            assertEquals(startAmmo - 1, engine.currentAmmo)
            repeat(3) { engine.step(0.025f) } // 0.075s > 0.055s
            assertEquals("$staggerId should fire 2nd barrel follow-up", 2, engine.projectiles.activeBoltCount)
            assertEquals("$staggerId 2nd barrel should not consume extra ammo", startAmmo - 1, engine.currentAmmo)
        }

        // Spin-Up W-02 & Overdrive W-06 speed up fire cadence across consecutive shots
        for (spinId in listOf("gun_02_dust_viper", "gun_06_omega_minigun")) {
            engine.resetPlayerToSpawn()
            engine.equipWeaponModel(spinId)
            val baseCd = MechWeaponCatalog.findById(spinId)!!.fireCooldownSec
            assertTrue(engine.fire())
            repeat(6) { engine.step(0.04f) } // 0.24s > baseCd
            assertTrue(engine.fire())
            repeat(6) { engine.step(0.04f) }
            assertTrue(engine.fire())
            repeat(6) { engine.step(0.04f) }
            assertTrue(engine.fire())
            repeat(6) { engine.step(0.04f) }
            // On 5th consecutive shot, cooldown is spun down below baseCd * 0.85
            assertTrue(engine.fire())
            repeat(3) { engine.step(baseCd * 0.29f) } // 0.87 * baseCd total
            assertTrue("$spinId should fire faster when spun up", engine.fire())
        }

        // 6-pellet Plasma Nova Shotgun W-30: 6 bolts in a single trigger pull, mag 12
        engine.resetPlayerToSpawn()
        engine.equipWeaponModel("gun_30_apex_shredder")
        assertEquals(12, engine.magazineCapacity)
        assertTrue(engine.fire())
        assertEquals(6, engine.projectiles.activeBoltCount)
        assertEquals(11, engine.currentAmmo)

        // Ricochet W-05 bounces at least once off world boundary
        engine.resetPlayerToSpawn()
        engine.equipWeaponModel("gun_05_brass_reaper")
        engine.projectiles.fireFromMuzzle(
            originX = engine.world.maxX - 1.2f,
            originY = engine.world.spawnY,
            facingAngleRad = 0f,
            speedMetersPerSec = 32f,
            bouncesLeft = 1,
        )
        repeat(10) { engine.projectiles.update(0.02f, engine.world) }
        assertTrue("Expected ricochet off east world boundary", engine.projectiles.totalRicochets >= 1)
    }

    @Test
    fun laserWeapons_emitRealContinuousBeamsPierceAndPrismSplit() {
        val engine = GameEngine()
        val laserWeapons = MechWeaponCatalog.all.filter { it.archetype == WeaponArchetype.LASER }
        assertEquals(6, laserWeapons.size)

        // Every single Laser gun fires real continuous LaserBeam(s), not detached bolts
        for (laser in laserWeapons) {
            engine.resetPlayerToSpawn()
            engine.equipWeaponModel(laser.id)
            assertTrue("Expected laser fire() success for ${laser.id}", engine.fire())
            when (laser.trait) {
                WeaponTrait.TWIN_WAVE_BEAM ->
                    assertEquals("Expected 2 active wave beams for ${laser.id}", 2, engine.projectiles.activeBeamCount)
                WeaponTrait.PRISM_SPLIT ->
                    assertTrue("Expected >=1 active beam for ${laser.id}", engine.projectiles.activeBeamCount >= 1)
                else ->
                    assertEquals("Expected 1 active beam for ${laser.id}", 1, engine.projectiles.activeBeamCount)
            }
            assertTrue(
                "Expected full laser beam ray length > 2m for ${laser.id}",
                engine.projectiles.firstActiveBeamLengthMeters() > 2.0f,
            )
        }

        // Non-piercing W-07 stops at waystation_main east wall (~x = -5.3)
        engine.resetPlayerToSpawn()
        engine.projectiles.fireFromMuzzle(
            originX = 0f,
            originY = -2.4f,
            facingAngleRad = Math.PI.toFloat(),
            style = com.example.game.render.ProjectileSystem.BoltStyle.LASER,
            world = engine.world,
            isBeam = true,
            pierceLeft = 0,
        )
        val nonPierceLen = engine.projectiles.firstActiveBeamLengthMeters()
        assertTrue("Non-piercing beam should stop at waystation wall ($nonPierceLen)", nonPierceLen in 2.5f..5.5f)

        // Piercing W-11 punches straight through waystation_main and extends far beyond
        engine.projectiles.clear()
        engine.projectiles.fireFromMuzzle(
            originX = 0f,
            originY = -2.4f,
            facingAngleRad = Math.PI.toFloat(),
            style = com.example.game.render.ProjectileSystem.BoltStyle.LASER,
            world = engine.world,
            isBeam = true,
            pierceLeft = 2,
        )
        assertTrue("Expected piercing laser to record obstacle pierce", engine.projectiles.totalPierces >= 1)
        assertTrue(
            "Piercing beam length (${engine.projectiles.firstActiveBeamLengthMeters()}) should pass through wall",
            engine.projectiles.firstActiveBeamLengthMeters() > 10f,
        )

        // Prism Split W-12 splits into 3 reflected beams on impact with waystation wall
        engine.projectiles.clear()
        engine.projectiles.fireFromMuzzle(
            originX = -3.6f,
            originY = -2.4f,
            facingAngleRad = Math.PI.toFloat(),
            style = com.example.game.render.ProjectileSystem.BoltStyle.LASER,
            world = engine.world,
            isBeam = true,
            splitOnImpact = true,
        )
        assertTrue("Expected prism split on laser wall impact", engine.projectiles.totalSplits >= 1)
        assertTrue("Expected primary + 3 reflected beams active", engine.projectiles.activeBeamCount >= 4)
    }

    @Test
    fun projectileSystem_rendersLaserBeamsAndSpecialEffectsWithoutErrors() {
        val engine = GameEngine()
        val bitmap = Bitmap.createBitmap(320, 240, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val proj = Projection25D().apply {
            configure(
                viewportWidth = 320f,
                viewportHeight = 240f,
                density = 1.5f,
                pitchDegrees = 35f,
                zoom = 0.99f,
                cameraX = engine.playerX,
                cameraY = engine.playerY,
            )
        }
        val cache = RenderCache()

        val testIds = listOf(
            "gun_04_cinder_gatling",   // ember trail
            "gun_07_arc_lance",        // continuous beam
            "gun_09_frost_emitter",    // cryo beam rings
            "gun_10_void_helix",       // twin sinusoidal wave beams
            "gun_11_helios_flare",     // pierce beam + nodes
            "gun_12_nova_prism",       // prism beam
            "gun_16_magma_breaker",    // contrail + electric arc
            "gun_18_titan_doomsday",   // Mach rings + contrail
            "gun_22_emp_arbalest",     // last-round overcharge
            "gun_29_crimson_flak",     // dragon breath embers
        )
        for (id in testIds) {
            engine.resetPlayerToSpawn()
            engine.equipWeaponModel(id)
            if (id == "gun_22_emp_arbalest") {
                repeat(10) {
                    engine.fire()
                    engine.step(0.30f)
                }
            }
            assertTrue("Expected fire() for $id", engine.fire())
            engine.step(0.04f)
            engine.projectiles.drawShadows(canvas, proj, cache, QualityPreset.HIGH)
            engine.projectiles.drawProjectiles(canvas, proj, cache)
        }
        bitmap.recycle()
    }

    @Test
    fun comparisonMetrics_coverAll30WeaponsAndDifferentiate5Archetypes() {
        val metrics = com.example.game.weapon.WeaponComparisonMetrics
        for (weapon in MechWeaponCatalog.all) {
            val profile = metrics.profileFor(weapon)
            assertTrue("${weapon.id} dmg out of bounds", profile.damageNormalized in 0.08f..1.0f)
            assertTrue("${weapon.id} rof out of bounds", profile.fireRateNormalized in 0.08f..1.0f)
            assertTrue("${weapon.id} rng out of bounds", profile.rangeNormalized in 0.08f..1.0f)
            assertTrue(profile.damageScore in 8..100)
            assertTrue(profile.fireRateShotsPerSec > 0f)
            assertTrue(profile.rangeMeters > 10f)
        }

        val summaries = metrics.archetypeSummaries.associateBy { it.archetype }
        assertEquals(5, summaries.size)

        val auto = summaries.getValue(WeaponArchetype.AUTOMATIC).profile
        val laser = summaries.getValue(WeaponArchetype.LASER).profile
        val sniper = summaries.getValue(WeaponArchetype.SNIPER).profile
        val magazine = summaries.getValue(WeaponArchetype.MAGAZINE).profile
        val scatter = summaries.getValue(WeaponArchetype.SCATTER).profile

        // Automatic leads in Fire Rate
        assertTrue(auto.fireRateNormalized > laser.fireRateNormalized)
        assertTrue(auto.fireRateNormalized > magazine.fireRateNormalized)
        assertTrue(auto.fireRateNormalized > sniper.fireRateNormalized)

        // Sniper leads in Range and single-shot Damage; Scatter has shortest Range
        assertTrue(sniper.rangeNormalized > magazine.rangeNormalized)
        assertTrue(sniper.rangeNormalized > laser.rangeNormalized)
        assertTrue(scatter.rangeNormalized < auto.rangeNormalized)
        assertTrue(scatter.damageNormalized > auto.damageNormalized)
    }
}
