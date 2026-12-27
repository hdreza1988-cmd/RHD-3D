package com.example.game.equipment

import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.cosmetic.MechCosmeticCatalog
import com.example.game.weapon.MechWeaponCatalog
import java.io.File
import java.util.concurrent.atomic.AtomicLong

data class EquipmentRepositoryState(
    val inventory: List<EquipmentInstance>,
    val equippedIds: Map<EquipmentSlot, String?>,
    val auxiliaryItems: List<AuxiliaryInventoryItem>,
    val armAttachment: ArmAttachment,
    val legacyArmorTier: ArmorPlating,
    val hasDiscoveredCairn: Boolean,
    val currencies: Map<String, Int>,
    val confirmedCosmeticId: String = MechCosmeticCatalog.DEFAULT_ID,
    val confirmedWeaponId: String = MechWeaponCatalog.DEFAULT_ID,
) {
    val equippedBySlot: Map<EquipmentSlot, EquipmentInstance?>
        get() {
            val byId = inventory.associateBy { it.id }
            return EquipmentSlot.entries.associateWith { slot ->
                equippedIds[slot]?.let { id -> byId[id] }
            }
        }

    val equippedIdSet: Set<String>
        get() = equippedIds.values.filterNotNull().toSet()

    fun resolveVisualSnapshot(): EquippedEquipmentSnapshot {
        val eq = equippedBySlot
        return EquippedEquipmentSnapshot(
            helmet = eq[EquipmentSlot.HELMET],
            core = eq[EquipmentSlot.CORE],
            arms = eq[EquipmentSlot.ARMS],
            legs = eq[EquipmentSlot.LEGS],
            feet = eq[EquipmentSlot.FEET],
        )
    }
}

sealed class OperationResult<out T> {
    data class Success<T>(val value: T, val message: String = "") : OperationResult<T>()
    data class Failure(val reason: String) : OperationResult<Nothing>()
}

/**
 * Stateful Equipment, Inventory, and Forge repository backing both Hangar/Garage UI
 * and live Sandbox simulation, with automatic atomic local persistence.
 */
class EquipmentRepository(
    storageFile: File? = null,
) {
    private var persistence = EquipmentPersistence(storageFile)
    private val idCounter = AtomicLong(1000L)

    var state: EquipmentRepositoryState = loadInitialState()
        private set

    private fun loadInitialState(): EquipmentRepositoryState {
        val loaded = persistence.loadOrNull()
        if (loaded != null && loaded.inventory.isNotEmpty()) {
            return EquipmentRepositoryState(
                inventory = loaded.inventory,
                equippedIds = loaded.equippedIds,
                auxiliaryItems = loaded.auxiliaryItems,
                armAttachment = loaded.armAttachment,
                legacyArmorTier = loaded.legacyArmorTier,
                hasDiscoveredCairn = loaded.hasDiscoveredCairn,
                currencies = loaded.currencies,
                confirmedCosmeticId = MechCosmeticCatalog.findOrDefault(loaded.confirmedCosmeticId).id,
                confirmedWeaponId = MechWeaponCatalog.findOrDefault(loaded.confirmedWeaponId).id,
            )
        }
        val starter = createFreeDevelopmentStarterState()
        persistence.save(toPersisted(starter))
        return starter
    }

    fun attachStorageFile(file: File, reloadExisting: Boolean = true) {
        persistence = EquipmentPersistence(file)
        if (reloadExisting) {
            val loaded = persistence.loadOrNull()
            if (loaded != null && loaded.inventory.isNotEmpty()) {
                state = EquipmentRepositoryState(
                    inventory = loaded.inventory,
                    equippedIds = loaded.equippedIds,
                    auxiliaryItems = loaded.auxiliaryItems,
                    armAttachment = loaded.armAttachment,
                    legacyArmorTier = loaded.legacyArmorTier,
                    hasDiscoveredCairn = loaded.hasDiscoveredCairn,
                    currencies = loaded.currencies,
                    confirmedCosmeticId = MechCosmeticCatalog.findOrDefault(loaded.confirmedCosmeticId).id,
                    confirmedWeaponId = MechWeaponCatalog.findOrDefault(loaded.confirmedWeaponId).id,
                )
                return
            }
        }
        persistCurrent()
    }

    fun evaluate(): EquipmentEvaluation = EquipmentStatsCalculator.evaluate(state.equippedBySlot)

    fun compareCandidate(candidate: EquipmentInstance): EquipmentComparison =
        EquipmentStatsCalculator.compareCandidate(state.equippedBySlot, candidate)

    fun equipItem(itemId: String): OperationResult<EquipmentInstance> {
        val item = state.inventory.firstOrNull { it.id == itemId }
            ?: return OperationResult.Failure("Equipment instance not found")
        val nextEquipped = state.equippedIds.toMutableMap()
        nextEquipped[item.slot] = item.id
        state = state.copy(equippedIds = nextEquipped)
        persistCurrent()
        return OperationResult.Success(item, "Equipped ${item.displayTitle}")
    }

    fun unequipSlot(slot: EquipmentSlot): OperationResult<EquipmentSlot> {
        val nextEquipped = state.equippedIds.toMutableMap()
        nextEquipped[slot] = null
        state = state.copy(equippedIds = nextEquipped)
        persistCurrent()
        return OperationResult.Success(slot, "Unequipped ${slot.displayName}")
    }

    /**
     * Free Development Mode helper: immediately fabricate and optionally equip any exact
     * (Slot, Rarity, Set, VisualVariant, Level) combination at zero cost.
     */
    fun grantFreeEquipment(
        slot: EquipmentSlot,
        rarity: EquipmentRarity,
        set: EquipmentSet,
        visualVariantId: String,
        level: Int = 1,
        equipImmediately: Boolean = true,
    ): OperationResult<EquipmentInstance> {
        if (!EquipmentConfig.isFreeDevelopmentMode && !EquipmentConfig.activePolicy.allVariantsUnlocked) {
            return OperationResult.Failure("Free equipment fabrication is disabled outside Free Development Mode")
        }
        val safeVariant = EquipmentVisualCatalog.findById(visualVariantId)
            ?.takeIf { it.slot == slot }?.id
            ?: EquipmentVisualCatalog.defaultVariantFor(slot, set).id
        val created = EquipmentInstance(
            id = nextUniqueId(slot, set),
            slot = slot,
            rarity = rarity,
            level = level.coerceIn(1, rarity.maxLevel),
            set = set,
            visualVariantId = safeVariant,
            isLocked = false,
            createdAtEpochMs = System.currentTimeMillis() + idCounter.get(),
        )
        val nextInv = listOf(created) + state.inventory
        val nextEquipped = if (equipImmediately) {
            state.equippedIds.toMutableMap().apply { put(slot, created.id) }
        } else {
            state.equippedIds
        }
        state = state.copy(inventory = nextInv, equippedIds = nextEquipped)
        persistCurrent()
        return OperationResult.Success(created, "Crafted ${created.displayTitle}")
    }

    /**
     * Equips a full 5-piece set matching [set] & [rarity] (reusing existing item or fabricating
     * missing slots cleanly in Free Development Mode).
     */
    fun equipSetPresetFree(set: EquipmentSet, rarity: EquipmentRarity): OperationResult<EquipmentSet> {
        if (!EquipmentConfig.isFreeDevelopmentMode) {
            return OperationResult.Failure("Set presets require Free Development Mode")
        }
        val nextInv = state.inventory.toMutableList()
        val nextEquipped = state.equippedIds.toMutableMap()
        for (slot in EquipmentSlot.entries) {
            val variant = EquipmentVisualCatalog.defaultVariantFor(slot, set)
            val existing = nextInv.firstOrNull {
                it.slot == slot && it.set == set && it.rarity == rarity && it.visualVariantId == variant.id
            }
            val target = if (existing != null) {
                existing
            } else {
                val created = EquipmentInstance(
                    id = nextUniqueId(slot, set),
                    slot = slot,
                    rarity = rarity,
                    level = 1,
                    set = set,
                    visualVariantId = variant.id,
                    isLocked = false,
                    createdAtEpochMs = System.currentTimeMillis() + idCounter.get(),
                )
                nextInv.add(0, created)
                created
            }
            nextEquipped[slot] = target.id
        }
        state = state.copy(inventory = nextInv, equippedIds = nextEquipped)
        persistCurrent()
        return OperationResult.Success(set, "Equipped full ${rarity.displayName} ${set.displayName} set")
    }

    fun upgradeItemFree(itemId: String): OperationResult<EquipmentInstance> {
        if (!EquipmentConfig.isFreeDevelopmentMode && EquipmentConfig.activePolicy.upgradeCostCredits > 0) {
            return OperationResult.Failure("Upgrade blocked by economy policy")
        }
        val idx = state.inventory.indexOfFirst { it.id == itemId }
        if (idx < 0) return OperationResult.Failure("Item not found")
        val item = state.inventory[idx]
        if (item.clampedLevel >= item.rarity.maxLevel) {
            return OperationResult.Failure("${item.displayTitle} is already at max level (${item.rarity.maxLevel})")
        }
        val upgraded = item.copy(level = item.clampedLevel + 1)
        val nextInv = state.inventory.toMutableList().apply { set(idx, upgraded) }
        state = state.copy(inventory = nextInv)
        persistCurrent()
        return OperationResult.Success(upgraded, "Upgraded to Lv.${upgraded.level}")
    }

    fun setItemLevelFree(itemId: String, level: Int): OperationResult<EquipmentInstance> {
        if (!EquipmentConfig.isFreeDevelopmentMode) {
            return OperationResult.Failure("Direct level tuning requires Free Development Mode")
        }
        val idx = state.inventory.indexOfFirst { it.id == itemId }
        if (idx < 0) return OperationResult.Failure("Item not found")
        val item = state.inventory[idx]
        val updated = item.copy(level = level.coerceIn(1, item.rarity.maxLevel))
        val nextInv = state.inventory.toMutableList().apply { set(idx, updated) }
        state = state.copy(inventory = nextInv)
        persistCurrent()
        return OperationResult.Success(updated, "Level set to ${updated.level}")
    }

    fun toggleLock(itemId: String): OperationResult<EquipmentInstance> {
        val idx = state.inventory.indexOfFirst { it.id == itemId }
        if (idx < 0) return OperationResult.Failure("Item not found")
        val item = state.inventory[idx]
        val updated = item.copy(isLocked = !item.isLocked)
        val nextInv = state.inventory.toMutableList().apply { set(idx, updated) }
        state = state.copy(inventory = nextInv)
        persistCurrent()
        return OperationResult.Success(updated, if (updated.isLocked) "Locked" else "Unlocked")
    }

    fun salvageItem(itemId: String): OperationResult<SalvagePreview> {
        val item = state.inventory.firstOrNull { it.id == itemId }
            ?: return OperationResult.Failure("Item not found")
        val preview = EquipmentForgeRules.previewSalvage(item, state.equippedIdSet)
        if (!preview.canSalvage) {
            return OperationResult.Failure(preview.blockedReason ?: "Cannot salvage item")
        }
        val nextInv = state.inventory.filterNot { it.id == itemId }
        val nextAux = state.auxiliaryItems.map { aux ->
            when (aux.id) {
                "mat_titanium_plate" -> aux.copy(quantity = aux.quantity + preview.materialYieldCount)
                "res_salvage_scrap" -> aux.copy(quantity = aux.quantity + preview.resourceYieldCount)
                else -> aux
            }
        }
        state = state.copy(inventory = nextInv, auxiliaryItems = nextAux)
        persistCurrent()
        return OperationResult.Success(preview, "Salvaged ${item.displayTitle}")
    }

    fun combineItemsFree(itemIds: List<String>): OperationResult<EquipmentInstance> {
        val byId = state.inventory.associateBy { it.id }
        val selected = itemIds.mapNotNull { byId[it] }
        if (selected.size != itemIds.size) {
            return OperationResult.Failure("One or more selected items no longer exist")
        }
        val baseSlot = selected.firstOrNull()?.slot ?: EquipmentSlot.CORE
        val baseSet = selected.firstOrNull()?.set ?: EquipmentSet.VANGUARD
        val resultId = nextUniqueId(baseSlot, baseSet)
        val validation = EquipmentForgeRules.validateAndPreviewCombine(
            selectedItems = selected,
            equippedIds = state.equippedIdSet,
            resultId = resultId,
        )
        if (!validation.isValid || validation.previewResult == null) {
            return OperationResult.Failure(validation.message)
        }

        val consumedSet = selected.map { it.id }.toSet()
        val forged = validation.previewResult
        // Atomic update: remove 3 inputs, insert forged item, preserve equipped references intact
        val nextInv = listOf(forged) + state.inventory.filterNot { it.id in consumedSet }
        state = state.copy(inventory = nextInv)
        persistCurrent()
        return OperationResult.Success(forged, "Forged ${forged.displayTitle}")
    }

    fun queryInventory(
        filter: InventoryFilter,
        sort: InventorySortOption,
    ): List<EquipmentInstance> {
        val eqSet = state.equippedIdSet
        val q = filter.searchQuery.trim().lowercase()
        val filtered = state.inventory.filter { item ->
            if (filter.slot != null && item.slot != filter.slot) return@filter false
            if (filter.rarity != null && item.rarity != filter.rarity) return@filter false
            if (filter.set != null && item.set != filter.set) return@filter false
            if (filter.equippedOnly && item.id !in eqSet) return@filter false
            if (filter.lockedOnly && !item.isLocked) return@filter false
            if (filter.upgradeReadyOnly && item.isMaxLevel) return@filter false
            if (q.isNotEmpty()) {
                val hay = "${item.displayTitle} ${item.set.displayName} ${item.rarity.displayName} ${item.slot.displayName}".lowercase()
                if (!hay.contains(q)) return@filter false
            }
            true
        }
        val comparator = when (sort) {
            InventorySortOption.RARITY_DESC -> compareByDescending<EquipmentInstance> { it.rarity.ordinal }
                .thenByDescending { it.clampedLevel }
                .thenBy { it.slot.ordinal }
            InventorySortOption.LEVEL_DESC -> compareByDescending<EquipmentInstance> { it.clampedLevel }
                .thenByDescending { it.rarity.ordinal }
                .thenBy { it.slot.ordinal }
            InventorySortOption.NAME_ASC -> compareBy<EquipmentInstance> { it.displayTitle }
                .thenByDescending { it.rarity.ordinal }
            InventorySortOption.NEWEST_DESC -> compareByDescending<EquipmentInstance> { it.createdAtEpochMs }
                .thenByDescending { it.rarity.ordinal }
        }
        return filtered.sortedWith(comparator)
    }

    fun updateConfirmedCosmetic(cosmeticId: String): OperationResult<String> {
        val valid = MechCosmeticCatalog.findById(cosmeticId)
            ?: return OperationResult.Failure("Cosmetic design not found")
        if (state.confirmedCosmeticId != valid.id) {
            state = state.copy(confirmedCosmeticId = valid.id)
            persistCurrent()
        }
        return OperationResult.Success(valid.id, "Applied ${valid.code}")
    }

    fun updateConfirmedWeapon(weaponId: String): OperationResult<String> {
        val valid = MechWeaponCatalog.findById(weaponId)
            ?: return OperationResult.Failure("Weapon model not found")
        if (state.confirmedWeaponId != valid.id || state.armAttachment != valid.archetype.legacyAttachment) {
            state = state.copy(
                confirmedWeaponId = valid.id,
                armAttachment = valid.archetype.legacyAttachment,
            )
            persistCurrent()
        }
        return OperationResult.Success(valid.id, "Equipped ${valid.code} ${valid.shortName}")
    }

    fun updateWeaponAndProgression(
        armAttachment: ArmAttachment = state.armAttachment,
        legacyArmorTier: ArmorPlating = state.legacyArmorTier,
        hasDiscoveredCairn: Boolean = state.hasDiscoveredCairn,
    ) {
        if (armAttachment == state.armAttachment &&
            legacyArmorTier == state.legacyArmorTier &&
            hasDiscoveredCairn == state.hasDiscoveredCairn
        ) return
        state = state.copy(
            armAttachment = armAttachment,
            legacyArmorTier = legacyArmorTier,
            hasDiscoveredCairn = hasDiscoveredCairn,
        )
        persistCurrent()
    }

    private fun nextUniqueId(slot: EquipmentSlot, set: EquipmentSet): String {
        val seq = idCounter.incrementAndGet()
        return "eq_${slot.name.lowercase()}_${set.name.lowercase()}_$seq"
    }

    private fun persistCurrent() {
        persistence.save(toPersisted(state))
    }

    private fun toPersisted(s: EquipmentRepositoryState): PersistedEquipmentState =
        PersistedEquipmentState(
            schemaVersion = 1,
            inventory = s.inventory,
            equippedIds = s.equippedIds,
            auxiliaryItems = s.auxiliaryItems,
            armAttachment = s.armAttachment,
            legacyArmorTier = s.legacyArmorTier,
            hasDiscoveredCairn = s.hasDiscoveredCairn,
            currencies = s.currencies,
            confirmedCosmeticId = MechCosmeticCatalog.findOrDefault(s.confirmedCosmeticId).id,
            confirmedWeaponId = MechWeaponCatalog.findOrDefault(s.confirmedWeaponId).id,
        )

    companion object {
        /**
         * Seeds Free Development Mode starter inventory with all 4 sets across all 5 slots,
         * all 6 rarity tiers, all 20 procedural visual variants, and ready combine candidates.
         */
        fun createFreeDevelopmentStarterState(): EquipmentRepositoryState {
            val baseTime = 1_700_000_000_000L
            val items = mutableListOf<EquipmentInstance>()
            var seq = 1L

            // 1. Complete 5-slot Vanguard starter set (Common Lv.1, equipped by default)
            val equipped = mutableMapOf<EquipmentSlot, String?>()
            for (slot in EquipmentSlot.entries) {
                val id = "starter_${slot.name.lowercase()}_vanguard"
                items += EquipmentInstance(
                    id = id,
                    slot = slot,
                    rarity = EquipmentRarity.COMMON,
                    level = 1,
                    set = EquipmentSet.VANGUARD,
                    visualVariantId = EquipmentVisualCatalog.defaultVariantFor(slot, EquipmentSet.VANGUARD).id,
                    isLocked = false,
                    createdAtEpochMs = baseTime + (seq++),
                )
                equipped[slot] = id
            }

            // 2. Complete Aegis set (Epic/Legendary mix, heavy armored silhouettes)
            for (slot in EquipmentSlot.entries) {
                val rarity = if (slot == EquipmentSlot.CORE || slot == EquipmentSlot.ARMS) EquipmentRarity.LEGENDARY else EquipmentRarity.EPIC
                items += EquipmentInstance(
                    id = "free_aegis_${slot.name.lowercase()}",
                    slot = slot,
                    rarity = rarity,
                    level = if (rarity == EquipmentRarity.LEGENDARY) 12 else 8,
                    set = EquipmentSet.AEGIS,
                    visualVariantId = EquipmentVisualCatalog.defaultVariantFor(slot, EquipmentSet.AEGIS).id,
                    isLocked = false,
                    createdAtEpochMs = baseTime + (seq++),
                )
            }

            // 3. Complete Phantom set (Rare/Mythic showcase, agile stealth silhouettes)
            for (slot in EquipmentSlot.entries) {
                val rarity = if (slot == EquipmentSlot.HELMET || slot == EquipmentSlot.FEET) EquipmentRarity.MYTHIC else EquipmentRarity.RARE
                items += EquipmentInstance(
                    id = "free_phantom_${slot.name.lowercase()}",
                    slot = slot,
                    rarity = rarity,
                    level = if (rarity == EquipmentRarity.MYTHIC) 20 else 6,
                    set = EquipmentSet.PHANTOM,
                    visualVariantId = EquipmentVisualCatalog.defaultVariantFor(slot, EquipmentSet.PHANTOM).id,
                    isLocked = false,
                    createdAtEpochMs = baseTime + (seq++),
                )
            }

            // 4. Complete Sentinel set (Uncommon/Legendary mix, gyro-recovery silhouettes)
            for (slot in EquipmentSlot.entries) {
                val rarity = if (slot == EquipmentSlot.CORE) EquipmentRarity.MYTHIC else EquipmentRarity.UNCOMMON
                items += EquipmentInstance(
                    id = "free_sentinel_${slot.name.lowercase()}",
                    slot = slot,
                    rarity = rarity,
                    level = if (rarity == EquipmentRarity.MYTHIC) 18 else 5,
                    set = EquipmentSet.SENTINEL,
                    visualVariantId = EquipmentVisualCatalog.defaultVariantFor(slot, EquipmentSet.SENTINEL).id,
                    isLocked = false,
                    createdAtEpochMs = baseTime + (seq++),
                )
            }

            // 5. Three extra unequipped Common Helmet pieces ready immediately for testing 3->1 Forge Combining
            for (idx in 1..3) {
                val set = if (idx <= 2) EquipmentSet.AEGIS else EquipmentSet.PHANTOM
                items += EquipmentInstance(
                    id = "combine_fodder_helmet_$idx",
                    slot = EquipmentSlot.HELMET,
                    rarity = EquipmentRarity.COMMON,
                    level = 4 + idx * 2,
                    set = set,
                    visualVariantId = EquipmentVisualCatalog.defaultVariantFor(EquipmentSlot.HELMET, set).id,
                    isLocked = false,
                    createdAtEpochMs = baseTime + (seq++),
                )
            }

            return EquipmentRepositoryState(
                inventory = items,
                equippedIds = equipped,
                auxiliaryItems = EquipmentPersistence.defaultAuxiliaryInventory(),
                armAttachment = ArmAttachment.ROTARY_AUTOCANNON,
                legacyArmorTier = ArmorPlating.STANDARD_CHASSIS,
                hasDiscoveredCairn = false,
                currencies = mapOf("credits" to 0, "gems" to 0),
            )
        }
    }
}
