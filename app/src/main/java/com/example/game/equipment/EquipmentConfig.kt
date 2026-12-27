package com.example.game.equipment

/**
 * Centralized economy and access-control configuration for the RHD-3D Mech Equipment System.
 *
 * In the current development phase [isFreeDevelopmentMode] is true so all five slots,
 * all visual variants, all six rarity tiers, all four equipment sets, full inventory categories,
 * free upgrades, and free forge operations are immediately accessible with zero currency or level gates.
 *
 * Future economy/progression rules can toggle or replace this policy in one place without
 * altering equipment stat, combining, or rendering logic.
 */
data class EquipmentAccessPolicy(
    val isFreeDevelopmentMode: Boolean = true,
    val allSlotsUnlocked: Boolean = true,
    val allVariantsUnlocked: Boolean = true,
    val allRaritiesUnlocked: Boolean = true,
    val allSetsUnlocked: Boolean = true,
    val equipCostCredits: Int = 0,
    val upgradeCostCredits: Int = 0,
    val combineCostCredits: Int = 0,
    val requiresUpgradeMaterials: Boolean = false,
    val requiresPlayerLevelGate: Boolean = false,
    val requiresMissionGate: Boolean = false,
    val inventoryBrowseFree: Boolean = true,
    val previewFree: Boolean = true,
    val forgeAccessFree: Boolean = true,
) {
    val hasAnyCurrencyGate: Boolean
        get() = !isFreeDevelopmentMode && (equipCostCredits > 0 || upgradeCostCredits > 0 || combineCostCredits > 0)
}

object EquipmentConfig {
    val activePolicy: EquipmentAccessPolicy = EquipmentAccessPolicy()

    val isFreeDevelopmentMode: Boolean
        get() = activePolicy.isFreeDevelopmentMode

    val devModeLabel: String = "FREE DEVELOPMENT MODE"
    val devModeShortLabel: String = "FREE DEV"
}
