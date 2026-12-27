package com.example.game.equipment

import kotlin.math.roundToInt

data class UpgradePreview(
    val item: EquipmentInstance,
    val nextLevel: Int,
    val canUpgrade: Boolean,
    val isMaxLevel: Boolean,
    val creditCost: Int,
    val beforeStats: MechAttributes,
    val afterStats: MechAttributes,
    val deltaStats: MechAttributes,
)

enum class CombineInvalidReason {
    WRONG_COUNT,
    DUPLICATE_ITEMS,
    CONTAINS_LOCKED_ITEM,
    CONTAINS_EQUIPPED_ITEM,
    MISMATCHED_SLOT,
    MISMATCHED_RARITY,
    MYTHIC_CANNOT_COMBINE,
}

data class CombineValidation(
    val isValid: Boolean,
    val invalidReason: CombineInvalidReason? = null,
    val message: String = "",
    val nextRarity: EquipmentRarity? = null,
    val consumedItems: List<EquipmentInstance> = emptyList(),
    val previewResult: EquipmentInstance? = null,
)

data class SalvagePreview(
    val item: EquipmentInstance,
    val canSalvage: Boolean,
    val blockedReason: String? = null,
    val materialYieldCount: Int = 0,
    val resourceYieldCount: Int = 0,
)

/**
 * Pure deterministic rules for Free Upgrading, 3-into-1 Optional Combining, and Protected Salvaging.
 */
object EquipmentForgeRules {

    fun previewUpgrade(item: EquipmentInstance): UpgradePreview {
        val currentLv = item.clampedLevel
        val atMax = currentLv >= item.rarity.maxLevel
        val nextLv = if (atMax) currentLv else currentLv + 1
        val upgradedItem = item.copy(level = nextLv)
        val before = EquipmentStatsCalculator.computeItemContribution(item)
        val after = EquipmentStatsCalculator.computeItemContribution(upgradedItem)
        return UpgradePreview(
            item = item,
            nextLevel = nextLv,
            canUpgrade = !atMax,
            isMaxLevel = atMax,
            creditCost = if (EquipmentConfig.isFreeDevelopmentMode) 0 else EquipmentConfig.activePolicy.upgradeCostCredits,
            beforeStats = before,
            afterStats = after,
            deltaStats = after - before,
        )
    }

    fun validateAndPreviewCombine(
        selectedItems: List<EquipmentInstance>,
        equippedIds: Set<String>,
        resultId: String = "forge_preview_result",
        nowEpochMs: Long = System.currentTimeMillis(),
    ): CombineValidation {
        if (selectedItems.size != 3) {
            return CombineValidation(
                isValid = false,
                invalidReason = CombineInvalidReason.WRONG_COUNT,
                message = "Select exactly 3 items to combine (${selectedItems.size}/3 selected)",
                consumedItems = selectedItems,
            )
        }

        if (selectedItems.map { it.id }.toSet().size != 3) {
            return CombineValidation(
                isValid = false,
                invalidReason = CombineInvalidReason.DUPLICATE_ITEMS,
                message = "All 3 selected items must be distinct instances",
                consumedItems = selectedItems,
            )
        }

        if (selectedItems.any { it.isLocked }) {
            return CombineValidation(
                isValid = false,
                invalidReason = CombineInvalidReason.CONTAINS_LOCKED_ITEM,
                message = "Locked items cannot be consumed in combining",
                consumedItems = selectedItems,
            )
        }

        if (selectedItems.any { it.id in equippedIds }) {
            return CombineValidation(
                isValid = false,
                invalidReason = CombineInvalidReason.CONTAINS_EQUIPPED_ITEM,
                message = "Equipped items are protected and cannot be combined",
                consumedItems = selectedItems,
            )
        }

        val baseSlot = selectedItems.first().slot
        if (selectedItems.any { it.slot != baseSlot }) {
            return CombineValidation(
                isValid = false,
                invalidReason = CombineInvalidReason.MISMATCHED_SLOT,
                message = "All 3 items must share the same equipment slot",
                consumedItems = selectedItems,
            )
        }

        val baseRarity = selectedItems.first().rarity
        if (selectedItems.any { it.rarity != baseRarity }) {
            return CombineValidation(
                isValid = false,
                invalidReason = CombineInvalidReason.MISMATCHED_RARITY,
                message = "All 3 items must share the same rarity tier",
                consumedItems = selectedItems,
            )
        }

        val nextRarity = baseRarity.nextRarityOrNull()
            ?: return CombineValidation(
                isValid = false,
                invalidReason = CombineInvalidReason.MYTHIC_CANNOT_COMBINE,
                message = "Mythic items are at the highest tier and cannot be combined further",
                consumedItems = selectedItems,
            )

        // Preserve a fair level blend of the three input items, capped at nextRarity.maxLevel
        val avgLv = selectedItems.map { it.clampedLevel }.average()
        val maxLv = selectedItems.maxOf { it.clampedLevel }
        val inheritedLevel = ((avgLv * 0.70 + maxLv * 0.30).roundToInt()).coerceIn(1, nextRarity.maxLevel)

        // Majority set wins; if all 3 are different sets, inherit the highest-level item's set
        val countsBySet = selectedItems.groupingBy { it.set }.eachCount()
        val majorityEntry = countsBySet.entries.firstOrNull { it.value >= 2 }
        val winningSet = majorityEntry?.key
            ?: selectedItems.maxWith(
                compareBy<EquipmentInstance> { it.clampedLevel }
                    .thenBy { it.createdAtEpochMs },
            ).set

        // Inherit highest-level matching variant or canonical variant for the winning set
        val inheritedVariant = selectedItems
            .filter { it.set == winningSet }
            .maxByOrNull { it.clampedLevel }
            ?.visualVariantId
            ?: EquipmentVisualCatalog.defaultVariantFor(baseSlot, winningSet).id

        val result = EquipmentInstance(
            id = resultId,
            slot = baseSlot,
            rarity = nextRarity,
            level = inheritedLevel,
            set = winningSet,
            visualVariantId = inheritedVariant,
            isLocked = false,
            createdAtEpochMs = nowEpochMs,
        )

        return CombineValidation(
            isValid = true,
            invalidReason = null,
            message = "Ready to forge ${nextRarity.displayName} ${baseSlot.displayName} (Free)",
            nextRarity = nextRarity,
            consumedItems = selectedItems,
            previewResult = result,
        )
    }

    fun previewSalvage(
        item: EquipmentInstance,
        equippedIds: Set<String>,
    ): SalvagePreview {
        if (item.id in equippedIds) {
            return SalvagePreview(
                item = item,
                canSalvage = false,
                blockedReason = "Unequip item before salvaging",
            )
        }
        if (item.isLocked) {
            return SalvagePreview(
                item = item,
                canSalvage = false,
                blockedReason = "Unlock item before salvaging",
            )
        }
        val mats = (item.rarity.visualTier * 2) + (item.clampedLevel / 3)
        val res = (item.rarity.visualTier * 3) + (item.clampedLevel / 2)
        return SalvagePreview(
            item = item,
            canSalvage = true,
            materialYieldCount = mats,
            resourceYieldCount = res,
        )
    }
}
