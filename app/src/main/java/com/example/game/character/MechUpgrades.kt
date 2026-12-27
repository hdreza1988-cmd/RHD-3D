package com.example.game.character

import androidx.annotation.StringRes
import com.example.R
import com.example.game.equipment.EquipmentStatsCalculator
import com.example.game.equipment.EquippedEquipmentSnapshot
import com.example.game.equipment.MechAttributes

/**
 * Specialized modular arm attachments equippable on the industrial humanoid mech.
 * Each attachment changes both the 3D articulated arm/weapon silhouettes and weapon ballistics.
 */
enum class ArmAttachment(
    @StringRes val titleRes: Int,
    @StringRes val shortLabelRes: Int,
    @StringRes val subtitleRes: Int,
    @StringRes val statsBadgeRes: Int,
    val magazineCapacity: Int,
    val fireCooldownSec: Float,
    val reloadDurationSec: Float,
    val projectileSpeedMetersPerSec: Float,
    val boltBurstCount: Int,
    val firepowerRating: Float,
) {
    ROTARY_AUTOCANNON(
        titleRes = R.string.upgrade_arm_autocannon_title,
        shortLabelRes = R.string.hud_module_arm_autocannon,
        subtitleRes = R.string.upgrade_arm_autocannon_desc,
        statsBadgeRes = R.string.upgrade_arm_autocannon_stats,
        magazineCapacity = 12,
        fireCooldownSec = 0.20f,
        reloadDurationSec = 1.35f,
        projectileSpeedMetersPerSec = 24.0f,
        boltBurstCount = 1,
        firepowerRating = 0.68f,
    ),
    TWIN_PLASMA_LANCE(
        titleRes = R.string.upgrade_arm_plasma_title,
        shortLabelRes = R.string.hud_module_arm_plasma,
        subtitleRes = R.string.upgrade_arm_plasma_desc,
        statsBadgeRes = R.string.upgrade_arm_plasma_stats,
        magazineCapacity = 10,
        fireCooldownSec = 0.16f,
        reloadDurationSec = 1.20f,
        projectileSpeedMetersPerSec = 30.0f,
        boltBurstCount = 1,
        firepowerRating = 0.84f,
    ),
    HEAVY_SIEGE_GAUNTLET(
        titleRes = R.string.upgrade_arm_siege_title,
        shortLabelRes = R.string.hud_module_arm_siege,
        subtitleRes = R.string.upgrade_arm_siege_desc,
        statsBadgeRes = R.string.upgrade_arm_siege_stats,
        magazineCapacity = 8,
        fireCooldownSec = 0.30f,
        reloadDurationSec = 1.55f,
        projectileSpeedMetersPerSec = 22.0f,
        boltBurstCount = 2,
        firepowerRating = 0.96f,
    ),
}

/**
 * Modular structural armor plating tiers equippable on the mech chassis, pauldrons,
 * legs, and dorsal power housing. Heavier tiers add prominent layered armor silhouettes
 * and subtly weight mechanical locomotion.
 */
enum class ArmorPlating(
    @StringRes val titleRes: Int,
    @StringRes val shortLabelRes: Int,
    @StringRes val subtitleRes: Int,
    @StringRes val statsBadgeRes: Int,
    val speedMultiplier: Float,
    val massFactor: Float,
    val tierLevel: Int,
    val protectionRating: Float,
) {
    STANDARD_CHASSIS(
        titleRes = R.string.upgrade_armor_standard_title,
        shortLabelRes = R.string.hud_module_armor_standard,
        subtitleRes = R.string.upgrade_armor_standard_desc,
        statsBadgeRes = R.string.upgrade_armor_standard_stats,
        speedMultiplier = 1.00f,
        massFactor = 0.0f,
        tierLevel = 1,
        protectionRating = 0.45f,
    ),
    REINFORCED_BULWARK(
        titleRes = R.string.upgrade_armor_bulwark_title,
        shortLabelRes = R.string.hud_module_armor_bulwark,
        subtitleRes = R.string.upgrade_armor_bulwark_desc,
        statsBadgeRes = R.string.upgrade_armor_bulwark_stats,
        speedMultiplier = 0.94f,
        massFactor = 0.55f,
        tierLevel = 2,
        protectionRating = 0.72f,
    ),
    JUGGERNAUT_SIEGE(
        titleRes = R.string.upgrade_armor_juggernaut_title,
        shortLabelRes = R.string.hud_module_armor_juggernaut,
        subtitleRes = R.string.upgrade_armor_juggernaut_desc,
        statsBadgeRes = R.string.upgrade_armor_juggernaut_stats,
        speedMultiplier = 0.88f,
        massFactor = 1.00f,
        tierLevel = 3,
        protectionRating = 0.96f,
    ),
}

/**
 * Combined active mech configuration pairing an arm weapon attachment, structural armor plating,
 * five-slot modular equipment snapshot, and computed mech attributes.
 */
data class MechLoadout(
    val armAttachment: ArmAttachment = ArmAttachment.ROTARY_AUTOCANNON,
    val armorPlating: ArmorPlating = ArmorPlating.STANDARD_CHASSIS,
    val equipment: EquippedEquipmentSnapshot = EquippedEquipmentSnapshot.defaultVanguard(),
    val attributes: MechAttributes = EquipmentStatsCalculator.evaluate(equipment).attributes,
    val cosmeticId: String = com.example.game.cosmetic.MechCosmeticCatalog.DEFAULT_ID,
    val weaponId: String = com.example.game.weapon.MechWeaponCatalog.DEFAULT_ID,
) {
    val cosmeticDesign: com.example.game.cosmetic.MechCosmeticDesign
        get() = com.example.game.cosmetic.MechCosmeticCatalog.findOrDefault(cosmeticId)

    val weaponModel: com.example.game.weapon.MechWeaponModel
        get() = com.example.game.weapon.MechWeaponCatalog.findOrDefault(weaponId)
}
