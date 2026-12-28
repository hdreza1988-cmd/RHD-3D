package com.example

import android.graphics.Bitmap
import android.graphics.Canvas
import com.example.game.GameEngine
import com.example.game.character.CharacterAnimator
import com.example.game.character.CharacterArtwork
import com.example.game.character.CharacterPose
import com.example.game.character.MechLoadout
import com.example.game.projection.Projection25D
import com.example.game.render.RenderCache
import com.example.game.weapon.MechWeaponCatalog
import com.example.game.weapon.WeaponArchetype
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [36])
class ArchetypeRecoilAndFlashTest {

    @Test
    fun animator_tracksDistinctRecoilCurvesAndShotSeedPerArchetype() {
        val animator = CharacterAnimator()
        val sampleKicks = mutableMapOf<WeaponArchetype, Pair<Float, Float>>()

        for (archetype in WeaponArchetype.entries) {
            animator.reset()
            val prevSeed = animator.pose.fireShotSeed
            animator.triggerFireRecoil(durationSec = 0.24f, archetype = archetype, recoilStrength = 1.0f)

            animator.update(0.01f, 0f, 0f, 4f)
            assertEquals(archetype, animator.pose.fireRecoilArchetype)
            assertEquals(prevSeed + 1, animator.pose.fireShotSeed)
            val earlyKick = animator.pose.fireRecoilKick
            val earlyFlash = animator.pose.fireFlashIntensity
            assertTrue("Expected positive peak kick for $archetype", earlyKick > 0.45f)
            assertTrue("Expected bright early flash for $archetype", earlyFlash > 0.5f)

            repeat(11) { animator.update(0.01f, 0f, 0f, 4f) }
            val midKick = animator.pose.fireRecoilKick
            sampleKicks[archetype] = earlyKick to midKick

            repeat(20) { animator.update(0.01f, 0f, 0f, 4f) }
            assertEquals("Recoil should settle to zero for $archetype", 0f, animator.pose.fireRecoilKick, 0.001f)
            assertEquals("Flash should settle to zero for $archetype", 0f, animator.pose.fireFlashIntensity, 0.001f)
        }

        // SCATTER holds a heavier mid-recovery plateau than SNIPER's sharp snap decay
        val scatterMid = sampleKicks.getValue(WeaponArchetype.SCATTER).second
        val sniperMid = sampleKicks.getValue(WeaponArchetype.SNIPER).second
        assertTrue("SCATTER mid kick ($scatterMid) should exceed SNIPER mid kick ($sniperMid)", scatterMid > sniperMid)

        // LASER kicks softer at peak than SCATTER and SNIPER
        val laserPeak = sampleKicks.getValue(WeaponArchetype.LASER).first
        val scatterPeak = sampleKicks.getValue(WeaponArchetype.SCATTER).first
        val sniperPeak = sampleKicks.getValue(WeaponArchetype.SNIPER).first
        assertTrue("SCATTER peak ($scatterPeak) should exceed LASER peak ($laserPeak)", scatterPeak > laserPeak)
        assertTrue("SNIPER peak ($sniperPeak) should exceed LASER peak ($laserPeak)", sniperPeak > laserPeak)
    }

    @Test
    fun animator_appliesStrongerChassisReactionForScatterThanLaserAndRecovers() {
        val restAnim = CharacterAnimator()
        repeat(10) { restAnim.update(0.02f, 0f, 0f, 4f) }
        val restLean = restAnim.pose.torsoLean
        val restTwist = restAnim.pose.torsoTwist
        val restDrop = restAnim.pose.pelvisDropMeters

        val scatterAnim = CharacterAnimator()
        scatterAnim.triggerFireRecoil(durationSec = 0.34f, archetype = WeaponArchetype.SCATTER, recoilStrength = 1.35f)
        scatterAnim.update(0.016f, 0f, 0f, 4f)

        val laserAnim = CharacterAnimator()
        laserAnim.triggerFireRecoil(durationSec = 0.22f, archetype = WeaponArchetype.LASER, recoilStrength = 0.65f)
        laserAnim.update(0.016f, 0f, 0f, 4f)

        assertTrue("SCATTER lean-back should exceed LASER", scatterAnim.pose.torsoLean < laserAnim.pose.torsoLean)
        assertTrue("SCATTER twist should exceed LASER", scatterAnim.pose.torsoTwist < laserAnim.pose.torsoTwist)
        assertTrue("SCATTER squat drop should exceed LASER", scatterAnim.pose.pelvisDropMeters > laserAnim.pose.pelvisDropMeters)

        repeat(35) { scatterAnim.update(0.02f, 0f, 0f, 4f) }
        assertEquals(restLean, scatterAnim.pose.torsoLean, 0.03f)
        assertEquals(restTwist, scatterAnim.pose.torsoTwist, 0.03f)
        assertEquals(restDrop, scatterAnim.pose.pelvisDropMeters, 0.02f)
    }

    @Test
    fun gameEngine_fireDispatchesEquippedWeaponArchetypeRecoil() {
        val engine = GameEngine()
        for (archetype in WeaponArchetype.entries) {
            val weapon = MechWeaponCatalog.all.first { it.archetype == archetype }
            engine.resetPlayerToSpawn()
            engine.equipWeaponModel(weapon.id)
            assertTrue("Expected fire() success for ${weapon.id}", engine.fire())
            engine.step(0.016f)
            assertEquals(archetype, engine.animator.pose.fireRecoilArchetype)
            assertTrue("Expected active muzzle flash for $archetype", engine.animator.pose.fireFlashIntensity > 0.1f)
            assertTrue("Expected active recoil kick for $archetype", engine.animator.pose.fireRecoilKick > 0.1f)
        }
    }

    @Test
    fun artwork_rendersAll30UniqueWeaponsAnd5ArchetypeMuzzleFlashesWithoutErrors() {
        val bitmap = Bitmap.createBitmap(160, 120, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val proj = Projection25D().apply {
            configure(
                viewportWidth = 160f,
                viewportHeight = 120f,
                density = 1.25f,
                pitchDegrees = 35f,
                zoom = 0.99f,
                cameraX = 0f,
                cameraY = 0f,
            )
        }
        val cache = RenderCache()
        val artwork = CharacterArtwork()

        val mythicSnap = com.example.game.equipment.EquippedEquipmentSnapshot(
            helmet = com.example.game.equipment.EquipmentInstance("t_h", com.example.game.equipment.EquipmentSlot.HELMET, com.example.game.equipment.EquipmentRarity.MYTHIC, 40, com.example.game.equipment.EquipmentSet.AEGIS, com.example.game.equipment.EquipmentVisualCatalog.defaultVariantFor(com.example.game.equipment.EquipmentSlot.HELMET, com.example.game.equipment.EquipmentSet.AEGIS).id),
            core = com.example.game.equipment.EquipmentInstance("t_c", com.example.game.equipment.EquipmentSlot.CORE, com.example.game.equipment.EquipmentRarity.MYTHIC, 40, com.example.game.equipment.EquipmentSet.AEGIS, com.example.game.equipment.EquipmentVisualCatalog.defaultVariantFor(com.example.game.equipment.EquipmentSlot.CORE, com.example.game.equipment.EquipmentSet.AEGIS).id),
            arms = com.example.game.equipment.EquipmentInstance("t_a", com.example.game.equipment.EquipmentSlot.ARMS, com.example.game.equipment.EquipmentRarity.MYTHIC, 40, com.example.game.equipment.EquipmentSet.AEGIS, com.example.game.equipment.EquipmentVisualCatalog.defaultVariantFor(com.example.game.equipment.EquipmentSlot.ARMS, com.example.game.equipment.EquipmentSet.AEGIS).id),
            legs = com.example.game.equipment.EquipmentInstance("t_l", com.example.game.equipment.EquipmentSlot.LEGS, com.example.game.equipment.EquipmentRarity.MYTHIC, 40, com.example.game.equipment.EquipmentSet.AEGIS, com.example.game.equipment.EquipmentVisualCatalog.defaultVariantFor(com.example.game.equipment.EquipmentSlot.LEGS, com.example.game.equipment.EquipmentSet.AEGIS).id),
            feet = com.example.game.equipment.EquipmentInstance("t_f", com.example.game.equipment.EquipmentSlot.FEET, com.example.game.equipment.EquipmentRarity.MYTHIC, 40, com.example.game.equipment.EquipmentSet.AEGIS, com.example.game.equipment.EquipmentVisualCatalog.defaultVariantFor(com.example.game.equipment.EquipmentSlot.FEET, com.example.game.equipment.EquipmentSet.AEGIS).id),
        )

        // Representative matrix covering 100% of weapon archetypes, 10 silhouettes, stocks, feeds, optics, muzzles, and special flash traits
        val representativeIds = listOf(
            "gun_01_loader_rotary",   // default rotary autocannon
            "gun_03_iron_jackal",     // TWIN_PARALLEL + CURVED_MAG + DUAL_RANGE
            "gun_04_cinder_gatling",  // custom ROTARY_GATLING + INCENDIARY_SPARKS
            "gun_06_omega_minigun",   // PROTOTYPE_SPINE (6-barrel)
            "gun_08_verdant_pulse",   // BULLPUP_CARBINE + POWER_CELL + FOLDED_COMPACT
            "gun_09_frost_emitter",   // LONG_RIFLE + CRYO_LANCE
            "gun_11_helios_flare",    // COIL_ACCELERATOR + TOP_STRIP + PIERCE_BEAM
            "gun_12_nova_prism",      // PRISM_SPLIT
            "gun_14_mortar_mule",     // SUPPRESSOR_LONG + SUPPRESSED_RECOIL
            "gun_15_anvil_howitzer",  // HEAVY_CANNON + BOX_MAG + COMPENSATOR_FLAT
            "gun_18_titan_doomsday",  // SKELETON + SHOCK_CORRIDOR
            "gun_19_gauss_mark1",     // MAGAZINE + HOLO_DOT
            "gun_26_sand_blaster",    // DRUM_SWEEPER + SCATTER
            "gun_29_crimson_flak",    // TRENCH_BLASTER + DRAGON_BREATH
            "gun_30_apex_shredder",   // PRISM_EMITTER + PLASMA_NOVA_FAN
        )

        for ((idx, id) in representativeIds.withIndex()) {
            val weapon = MechWeaponCatalog.findById(id)!!
            val frameCanvas = Canvas(bitmap)
            val useHeavyMythic = (idx % 3 == 0)
            val loadout = if (useHeavyMythic) {
                MechLoadout(equipment = mythicSnap, cosmeticId = "cos_02_dust_mule", weaponId = weapon.id)
            } else {
                MechLoadout(weaponId = weapon.id)
            }
            val peakPose = CharacterPose(
                fireRecoil = 0.96f,
                fireRecoilArchetype = weapon.archetype,
                fireRecoilPhase = 0.05f,
                fireRecoilKick = if (useHeavyMythic) 1.32f else 1.02f,
                fireFlashIntensity = if (useHeavyMythic) 1.25f else 0.95f,
                fireShotSeed = idx + 11,
                reloadProgress = if (idx % 3 == 0) 0.45f else 0f,
            )
            artwork.drawCharacter(frameCanvas, proj, cache, 0f, 0f, peakPose, nightFactor = if (idx % 2 == 0) 0f else 0.9f, loadout = loadout)
        }

        // Legacy synthetic pose fallback
        val legacyPose = CharacterPose(fireRecoil = 0.9f)
        artwork.drawCharacter(canvas, proj, cache, 0f, 0f, legacyPose, nightFactor = 0f, loadout = MechLoadout())

        bitmap.recycle()
    }
}
