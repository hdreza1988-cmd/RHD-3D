package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.character.MechLoadout
import com.example.game.equipment.EquipmentConfig
import com.example.game.equipment.EquipmentForgeRules
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentPersistence
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentRepository
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.EquipmentStatsCalculator
import com.example.game.equipment.EquipmentVisualCatalog
import com.example.game.equipment.PersistedEquipmentState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class EquipmentSystemTest {

    private lateinit var context: Context
    private lateinit var tempFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        tempFile = File(context.filesDir, "test_equipment_state.json")
        if (tempFile.exists()) tempFile.delete()
    }

    @Test
    fun testFreeDevelopmentModeDefaults() {
        assertTrue(EquipmentConfig.isFreeDevelopmentMode)
        assertTrue(EquipmentConfig.activePolicy.allSlotsUnlocked)
        assertTrue(EquipmentConfig.activePolicy.allVariantsUnlocked)
        assertTrue(EquipmentConfig.activePolicy.allRaritiesUnlocked)
        assertTrue(EquipmentConfig.activePolicy.allSetsUnlocked)
    }

    @Test
    fun testFiveSlotsAndRarityCaps() {
        assertEquals(5, EquipmentSlot.entries.size)
        assertEquals(10, EquipmentRarity.COMMON.maxLevel)
        assertEquals(15, EquipmentRarity.UNCOMMON.maxLevel)
        assertEquals(20, EquipmentRarity.RARE.maxLevel)
        assertEquals(25, EquipmentRarity.EPIC.maxLevel)
        assertEquals(30, EquipmentRarity.LEGENDARY.maxLevel)
        assertEquals(40, EquipmentRarity.MYTHIC.maxLevel)
    }

    @Test
    fun testEquipmentRepositoryStarterAndEquip() {
        val repo = EquipmentRepository(tempFile)
        val state = repo.state
        assertEquals(5, state.equippedIds.size)
        assertNotNull(state.equippedBySlot[EquipmentSlot.HELMET])

        // Craft and equip a Mythic Phantom helmet
        val variant = EquipmentVisualCatalog.defaultVariantFor(EquipmentSlot.HELMET, EquipmentSet.PHANTOM)
        val grantRes = repo.grantFreeEquipment(
            slot = EquipmentSlot.HELMET,
            rarity = EquipmentRarity.MYTHIC,
            set = EquipmentSet.PHANTOM,
            visualVariantId = variant.id,
            level = 40,
            equipImmediately = true,
        )
        assertTrue(grantRes is com.example.game.equipment.OperationResult.Success)
        val helmet = (grantRes as com.example.game.equipment.OperationResult.Success).value
        assertEquals(40, helmet.clampedLevel)
        assertEquals(EquipmentRarity.MYTHIC, helmet.rarity)
        assertEquals(EquipmentSet.PHANTOM, helmet.set)
        assertEquals(helmet.id, repo.state.equippedIds[EquipmentSlot.HELMET])
    }

    @Test
    fun testSetBonusesCumulativeActivation() {
        val repo = EquipmentRepository(tempFile)
        // Equip 3 Aegis pieces
        val aegisHelmet = EquipmentInstance("h1", EquipmentSlot.HELMET, EquipmentRarity.RARE, 10, EquipmentSet.AEGIS, "helm_aegis_bulwark")
        val aegisCore = EquipmentInstance("c1", EquipmentSlot.CORE, EquipmentRarity.RARE, 10, EquipmentSet.AEGIS, "core_aegis_citadel")
        val aegisArms = EquipmentInstance("a1", EquipmentSlot.ARMS, EquipmentRarity.RARE, 10, EquipmentSet.AEGIS, "arms_aegis_bastion")

        val equippedMap = mapOf(
            EquipmentSlot.HELMET to aegisHelmet,
            EquipmentSlot.CORE to aegisCore,
            EquipmentSlot.ARMS to aegisArms,
            EquipmentSlot.LEGS to null,
            EquipmentSlot.FEET to null,
        )

        val eval = EquipmentStatsCalculator.evaluate(equippedMap)
        val aegisStatus = eval.setStatuses.first { it.set == EquipmentSet.AEGIS }
        assertEquals(3, aegisStatus.equippedCount)
        assertEquals(2, aegisStatus.activeTiers.size) // 2pc and 3pc tiers active
        assertFalse(aegisStatus.isCompleteSet)
    }

    @Test
    fun testFreeUpgradeRules() {
        val item = EquipmentInstance("u1", EquipmentSlot.CORE, EquipmentRarity.COMMON, 5, EquipmentSet.VANGUARD, "core_vanguard_hull")
        val preview = EquipmentForgeRules.previewUpgrade(item)
        assertTrue(preview.canUpgrade)
        assertEquals(6, preview.nextLevel)
        assertEquals(0, preview.creditCost)
    }

    @Test
    fun testCombineValidationRules() {
        val i1 = EquipmentInstance("c1", EquipmentSlot.HELMET, EquipmentRarity.COMMON, 5, EquipmentSet.VANGUARD, "helm_vanguard_rollcage")
        val i2 = EquipmentInstance("c2", EquipmentSlot.HELMET, EquipmentRarity.COMMON, 6, EquipmentSet.VANGUARD, "helm_vanguard_rollcage")
        val i3 = EquipmentInstance("c3", EquipmentSlot.HELMET, EquipmentRarity.COMMON, 7, EquipmentSet.AEGIS, "helm_aegis_bulwark")

        val validation = EquipmentForgeRules.validateAndPreviewCombine(
            selectedItems = listOf(i1, i2, i3),
            equippedIds = emptySet(),
        )
        assertTrue(validation.isValid)
        assertNotNull(validation.previewResult)
        assertEquals(EquipmentRarity.UNCOMMON, validation.previewResult?.rarity)
    }

    @Test
    fun testPersistenceSaveAndReload() {
        val repo = EquipmentRepository(tempFile)
        repo.upgradeItemFree(repo.state.inventory.first().id)
        val persistedState = PersistedEquipmentState(
            inventory = repo.state.inventory,
            equippedIds = repo.state.equippedIds,
            auxiliaryItems = repo.state.auxiliaryItems,
        )
        val saved = EquipmentPersistence(tempFile).save(persistedState)
        assertTrue(saved)

        val reloaded = EquipmentPersistence(tempFile).loadOrNull()
        assertNotNull(reloaded)
        assertEquals(persistedState.inventory.size, reloaded?.inventory?.size)
    }
}
