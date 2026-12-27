package com.example

import com.example.game.GameViewModel
import com.example.game.GarageTab
import com.example.game.cosmetic.CosmeticPanelLayout
import com.example.game.cosmetic.CosmeticSilhouette
import com.example.game.cosmetic.CosmeticSurfaceMaterial
import com.example.game.cosmetic.MechCosmeticCatalog
import com.example.game.equipment.EquipmentPersistence
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentRepository
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.PersistedEquipmentState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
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
class CosmeticSystemTest {

    @Test
    fun catalogHas30UniqueDistinctIndustrialDesigns() {
        val all = MechCosmeticCatalog.all
        assertEquals("Expected exactly 30 cosmetic designs", 30, all.size)

        assertEquals(30, all.map { it.id }.toSet().size)
        assertEquals(30, all.map { it.code }.toSet().size)
        assertEquals(30, all.map { it.name }.toSet().size)
        assertEquals((1..30).toList(), all.map { it.index })

        // Exactly 5 designs per rarity tier across all 6 tiers
        EquipmentRarity.entries.forEach { rarity ->
            assertEquals(
                "Expected 5 designs for $rarity",
                5,
                all.count { it.rarity == rarity },
            )
        }

        // All silhouettes, panel layouts, and surface materials are represented
        assertEquals(CosmeticSilhouette.entries.toSet(), all.map { it.silhouette }.toSet())
        assertEquals(CosmeticPanelLayout.entries.toSet(), all.map { it.panelLayout }.toSet())
        assertEquals(CosmeticSurfaceMaterial.entries.toSet(), all.map { it.material }.toSet())

        // Every design has a unique (silhouette, panelLayout, material, palette) tuple
        val signatures = all.map {
            "${it.silhouette}|${it.panelLayout}|${it.material}|${it.palette}"
        }.toSet()
        assertEquals(30, signatures.size)

        // Exactly one default design matching DEFAULT_ID
        assertEquals(1, all.count { it.isDefault })
        assertEquals(MechCosmeticCatalog.DEFAULT_ID, MechCosmeticCatalog.defaultDesign.id)
    }

    @Test
    fun persistenceRoundTripsConfirmedCosmeticAndHandlesLegacyJson() {
        val targetId = "cos_26_obsidian_sovereign"
        val initial = PersistedEquipmentState(
            inventory = emptyList(),
            equippedIds = EquipmentSlot.entries.associateWith { null },
            auxiliaryItems = emptyList(),
            confirmedCosmeticId = targetId,
        )
        val encoded = EquipmentPersistence.encode(initial)
        val decoded = EquipmentPersistence.decodeAndValidate(encoded)
        assertNotNull(decoded)
        assertEquals(targetId, decoded?.confirmedCosmeticId)

        // Legacy JSON lacking confirmedCosmeticId defaults cleanly
        val legacyJson = """{"schemaVersion":1,"inventory":[],"equippedIds":{},"auxiliaryItems":[]}"""
        val legacyDecoded = EquipmentPersistence.decodeAndValidate(legacyJson)
        assertNotNull(legacyDecoded)
        assertEquals(MechCosmeticCatalog.DEFAULT_ID, legacyDecoded?.confirmedCosmeticId)

        // Invalid cosmetic ID falls back safely to DEFAULT_ID
        val invalidJson = """{"schemaVersion":1,"confirmedCosmeticId":"missing_id","inventory":[],"equippedIds":{},"auxiliaryItems":[]}"""
        val invalidDecoded = EquipmentPersistence.decodeAndValidate(invalidJson)
        assertNotNull(invalidDecoded)
        assertEquals(MechCosmeticCatalog.DEFAULT_ID, invalidDecoded?.confirmedCosmeticId)
    }

    @Test
    fun repositoryPersistsAndReloadsConfirmedCosmeticFromDisk() {
        val tempFile = File.createTempFile("rhd_cosmetic_test_", ".json")
        try {
            val repo1 = EquipmentRepository(storageFile = tempFile)
            assertEquals(MechCosmeticCatalog.DEFAULT_ID, repo1.state.confirmedCosmeticId)

            val result = repo1.updateConfirmedCosmetic("cos_18_hazard_bastion")
            assertTrue(result is com.example.game.equipment.OperationResult.Success)
            assertEquals("cos_18_hazard_bastion", repo1.state.confirmedCosmeticId)

            // Reload from the exact same JSON file
            val repo2 = EquipmentRepository(storageFile = tempFile)
            assertEquals("cos_18_hazard_bastion", repo2.state.confirmedCosmeticId)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun previewSelectionIsStrictlySeparateFromConfirmedAndGameplayStatsStayUnchanged() {
        val tempFile = File.createTempFile("rhd_vm_cosmetic_", ".json")
        try {
            val vm = GameViewModel()
            vm.equipmentRepository.attachStorageFile(tempFile)
            vm.openGarage(GarageTab.COSMETICS)

            val initialEquipped = vm.uiState.value.equippedIdsBySlot
            val initialEquipment = vm.uiState.value.mechLoadout.equipment
            val initialSetStatuses = vm.uiState.value.activeSetStatuses
            val initialArm = vm.engine.mechLoadout.armAttachment
            val initialArmor = vm.engine.mechLoadout.armorPlating
            val initialAmmo = vm.uiState.value.currentAmmo
            val initialMag = vm.uiState.value.magazineCapacity

            // Previewing a design changes ONLY previewLoadout / previewCosmeticId
            val candidateId = "cos_24_storm_valkyrie"
            vm.previewCosmetic(candidateId)
            assertEquals(candidateId, vm.uiState.value.previewCosmeticId)
            assertEquals(candidateId, vm.uiState.value.previewLoadout.cosmeticId)
            assertEquals(MechCosmeticCatalog.DEFAULT_ID, vm.uiState.value.confirmedCosmeticId)
            assertEquals(MechCosmeticCatalog.DEFAULT_ID, vm.uiState.value.mechLoadout.cosmeticId)
            assertEquals(MechCosmeticCatalog.DEFAULT_ID, vm.engine.mechLoadout.cosmeticId)

            // Clear preview reverts cleanly
            vm.clearCosmeticPreview()
            assertNull(vm.uiState.value.previewCosmeticId)
            assertEquals(MechCosmeticCatalog.DEFAULT_ID, vm.uiState.value.previewLoadout.cosmeticId)

            // Unconfirmed preview does NOT leak into gameplay when deploying
            vm.previewCosmetic("cos_30_prototype_zero")
            vm.deployToSandbox(false)
            assertNull(vm.uiState.value.previewCosmeticId)
            assertEquals(MechCosmeticCatalog.DEFAULT_ID, vm.engine.mechLoadout.cosmeticId)

            // Confirming applies to mechLoadout, engine, and local persistence without altering stats or slots
            vm.openGarage(GarageTab.COSMETICS)
            vm.previewCosmetic(candidateId)
            vm.confirmCosmeticSelection()
            assertNull(vm.uiState.value.previewCosmeticId)
            assertEquals(candidateId, vm.uiState.value.confirmedCosmeticId)
            assertEquals(candidateId, vm.uiState.value.mechLoadout.cosmeticId)
            assertEquals(candidateId, vm.uiState.value.previewLoadout.cosmeticId)
            assertEquals(candidateId, vm.engine.mechLoadout.cosmeticId)

            // Gameplay mechanics & 5 equipment slots are completely unchanged
            assertEquals(initialEquipped, vm.uiState.value.equippedIdsBySlot)
            assertEquals(initialEquipment, vm.uiState.value.mechLoadout.equipment)
            assertEquals(initialSetStatuses, vm.uiState.value.activeSetStatuses)
            assertEquals(initialArm, vm.engine.mechLoadout.armAttachment)
            assertEquals(initialArmor, vm.engine.mechLoadout.armorPlating)
            assertEquals(initialAmmo, vm.uiState.value.currentAmmo)
            assertEquals(initialMag, vm.uiState.value.magazineCapacity)

            // Deploy carries confirmed cosmetic directly into gameplay
            vm.deployToSandbox(false)
            assertEquals(candidateId, vm.engine.mechLoadout.cosmeticId)
            assertNotEquals(MechCosmeticCatalog.DEFAULT_ID, vm.engine.mechLoadout.cosmeticId)

            // Reloading persisted file confirms local save succeeded
            val reloaded = EquipmentRepository(storageFile = tempFile)
            assertEquals(candidateId, reloaded.state.confirmedCosmeticId)
        } finally {
            tempFile.delete()
        }
    }

    @Test
    fun returningToLobbyDiscardsUnconfirmedCosmeticPreview() {
        val vm = GameViewModel()
        vm.openGarage(GarageTab.COSMETICS)
        vm.previewCosmetic("cos_11_rescue_beacon")
        assertFalse(vm.uiState.value.previewCosmeticId == null)

        vm.returnToLobby()
        assertNull(vm.uiState.value.previewCosmeticId)
        assertEquals(MechCosmeticCatalog.DEFAULT_ID, vm.engine.mechLoadout.cosmeticId)
        assertEquals(MechCosmeticCatalog.DEFAULT_ID, vm.uiState.value.mechLoadout.cosmeticId)
    }
}
