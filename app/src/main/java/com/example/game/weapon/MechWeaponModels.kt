package com.example.game.weapon

import com.example.game.character.ArmAttachment
import com.example.game.equipment.EquipmentRarity

/**
 * The 5 weapon types organizing the 30-model RHD-3D armory (6 models per type):
 * Automatic (rapid-fire), Laser, Sniper, Magazine-fed (loading-mechanism), and Spread-fire (shotgun-style).
 */
enum class WeaponArchetype(
    val shortCode: String,
    val displayName: String,
    val legacyAttachment: ArmAttachment,
) {
    AUTOMATIC("AUTO", "Automatic", ArmAttachment.ROTARY_AUTOCANNON),
    LASER("LASR", "Laser", ArmAttachment.TWIN_PLASMA_LANCE),
    SNIPER("SNIP", "Sniper", ArmAttachment.TWIN_PLASMA_LANCE),
    MAGAZINE("MAG", "Magazine", ArmAttachment.HEAVY_SIEGE_GAUNTLET),
    SCATTER("SHOT", "Shotgun", ArmAttachment.HEAVY_SIEGE_GAUNTLET),
}

/**
 * 10 distinct base weapon silhouettes used by both the garage vector thumbnail renderer
 * and the live 3D [com.example.game.character.CharacterArtwork] weapon builder.
 */
enum class WeaponSilhouetteStyle {
    ROTARY_GATLING,
    BULLPUP_CARBINE,
    LONG_RIFLE,
    HEAVY_CANNON,
    TWIN_PARALLEL,
    PRISM_EMITTER,
    COIL_ACCELERATOR,
    TRENCH_BLASTER,
    DRUM_SWEEPER,
    PROTOTYPE_SPINE,
}

enum class WeaponStockStyle {
    SKELETON,
    HEAVY_PAD,
    FOLDED_COMPACT,
    FINNED_TAIL,
    COUNTERWEIGHT,
}

enum class WeaponFeedStyle {
    BOX_MAG,
    CURVED_MAG,
    DRUM_MAG,
    BELT_BOX,
    POWER_CELL,
    TOP_STRIP,
}

enum class WeaponOpticStyle {
    IRON_SIGHT,
    HOLO_DOT,
    LONG_SCOPE,
    THERMAL_BLOCK,
    DUAL_RANGE,
}

enum class WeaponMuzzleStyle {
    FLASH_HIDER,
    COMPENSATOR_FLAT,
    SUPPRESSOR_LONG,
    FLARED_CHOKE,
    FOCUS_LENS,
    FORKED_PRONG,
}

/**
 * Complete parametric physical shape signature ensuring every one of the 30 weapons
 * looks distinct both in the garage thumbnail and in the mech's hands during gameplay.
 */
data class WeaponShapeSpec(
    val silhouette: WeaponSilhouetteStyle,
    val barrelCount: Int,
    val stock: WeaponStockStyle,
    val feed: WeaponFeedStyle,
    val optic: WeaponOpticStyle,
    val muzzle: WeaponMuzzleStyle,
    val barrelLengthScale: Float,
    val chassisThicknessScale: Float,
)

/**
 * 30 unique weapon-specific characteristics—exactly one distinct trait assigned per gun model.
 * Traits are executed live inside [com.example.game.GameEngine] and [com.example.game.render.ProjectileSystem].
 */
enum class WeaponTrait(val shortLabel: String) {
    // AUTOMATIC (6)
    BALANCED_BURST("Steady"),
    SPIN_UP_RPM("Spin-Up"),
    TWIN_STAGGER("Alt-Twin"),
    INCENDIARY_SPARKS("Incendiary"),
    RICOCHET_ROUNDS("Ricochet"),
    OVERDRIVE_SWEEP("Helix RPM"),

    // LASER (6)
    CONTINUOUS_BEAM("Pure Beam"),
    FAST_RECYCLE("Quick Cap"),
    CRYO_LANCE("Cryo Beam"),
    TWIN_WAVE_BEAM("Dual Wave"),
    PIERCE_BEAM("Piercing"),
    PRISM_SPLIT("Prism Split"),

    // SNIPER (6)
    ZERO_SPREAD("Zero Spread"),
    SUPPRESSED_RECOIL("Silenced"),
    HEAVY_SLUG("Heavy AMR"),
    HYPER_VELOCITY("Mach-4"),
    DOUBLE_TAP("Double Tap"),
    SHOCK_CORRIDOR("Mach Rings"),

    // MAGAZINE-FED (6)
    TACTICAL_RELOAD("Crisp Mag"),
    HIGH_CAPACITY("Ext-Mag 24"),
    THREE_ROUND_BURST("3-Rd Burst"),
    LAST_ROUND_OVERCHARGE("Last-Rd+"),
    QUICK_STRIP("Speed Load"),
    FIRST_ROUND_CRIT("First-Rd+"),

    // SPREAD-FIRE / SHOTGUN (6)
    TRI_CHOKE("Tri-Choke"),
    WIDE_FAN("Wide Fan"),
    DUCKBILL_FLAT("Flat Fan"),
    RICOCHET_PELLET("Bounce Flak"),
    DRAGON_BREATH("Dragon Fire"),
    PLASMA_NOVA_FAN("Nova Arc"),
}

/**
 * Cohesive industrial palette covering the gun body, metal hardware, accents, and fired bolts.
 * Pure-JVM ARGB bit-packed ints avoid Android stub issues in unit tests.
 */
data class MechWeaponPalette(
    val primary: Int,
    val secondary: Int,
    val metal: Int,
    val accent: Int,
    val projectileCore: Int,
    val projectileGlow: Int,
) {
    companion object {
        fun of(
            primary: String,
            secondary: String,
            metal: String,
            accent: String,
            projectileCore: String,
            projectileGlow: String,
        ): MechWeaponPalette = MechWeaponPalette(
            primary = parseHex(primary),
            secondary = parseHex(secondary),
            metal = parseHex(metal),
            accent = parseHex(accent),
            projectileCore = parseHex(projectileCore),
            projectileGlow = parseHex(projectileGlow),
        )

        private fun parseHex(hex: String): Int {
            val rgb = hex.removePrefix("#").toLong(16).toInt()
            return (0xFF shl 24) or rgb
        }
    }
}

/**
 * Full definition of one of the 30 original gun models in the RHD-3D garage armory.
 * Every model has a unique physical [shape], unique [palette], unique [trait], and distinct ballistics.
 */
data class MechWeaponModel(
    val id: String,
    val index: Int,
    val code: String,
    val shortName: String,
    val name: String,
    val archetype: WeaponArchetype,
    val shape: WeaponShapeSpec,
    val rarity: EquipmentRarity,
    val trait: WeaponTrait,
    val featureTag: String,
    val palette: MechWeaponPalette,
    val magazineCapacity: Int,
    val fireCooldownSec: Float,
    val reloadDurationSec: Float,
    val projectileSpeedMps: Float,
    val pelletsPerShot: Int,
    val spreadDeg: Float,
    val boltLengthScale: Float,
    val boltThicknessScale: Float,
    val boltLifetimeSec: Float,
    val muzzleBlastScale: Float,
    val sparkCount: Int,
    val recoilKick: Float,
    val firepowerRating: Float,
    val isDefault: Boolean = false,
) {
    /** Convenience alias matching legacy code references. */
    val silhouette: WeaponSilhouetteStyle get() = shape.silhouette
}

/**
 * Authoritative armory of 30 unique gun models across 5 requested types (6 models each):
 * Automatic, Laser, Sniper, Magazine-fed, and Spread-fire (Shotgun).
 * All 30 guns are free to preview and equip with local persistence.
 */
object MechWeaponCatalog {
    const val DEFAULT_ID: String = "gun_01_loader_rotary"

    val all: List<MechWeaponModel> = listOf(
        // ==================== AUTOMATIC / RAPID-FIRE (6) ====================
        MechWeaponModel(
            id = "gun_01_loader_rotary", index = 1, code = "W-01",
            shortName = "Loader M1", name = "Loader Rotary M1",
            archetype = WeaponArchetype.AUTOMATIC,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.ROTARY_GATLING,
                barrelCount = 3,
                stock = WeaponStockStyle.HEAVY_PAD,
                feed = WeaponFeedStyle.BELT_BOX,
                optic = WeaponOpticStyle.IRON_SIGHT,
                muzzle = WeaponMuzzleStyle.COMPENSATOR_FLAT,
                barrelLengthScale = 1.00f, chassisThicknessScale = 1.00f,
            ),
            rarity = EquipmentRarity.COMMON, trait = WeaponTrait.BALANCED_BURST, featureTag = "STEADY",
            palette = MechWeaponPalette.of("#DF9E22", "#313740", "#A8B2BC", "#FFA928", "#FFF7D6", "#FFA928"),
            magazineCapacity = 24, fireCooldownSec = 0.16f, reloadDurationSec = 1.35f,
            projectileSpeedMps = 25f, pelletsPerShot = 1, spreadDeg = 0.8f,
            boltLengthScale = 1.00f, boltThicknessScale = 0.96f, boltLifetimeSec = 1.40f,
            muzzleBlastScale = 1.00f, sparkCount = 6, recoilKick = 0.95f, firepowerRating = 0.64f,
            isDefault = true,
        ),
        MechWeaponModel(
            id = "gun_02_dust_viper", index = 2, code = "W-02",
            shortName = "Dust Viper", name = "Dust Viper Chain",
            archetype = WeaponArchetype.AUTOMATIC,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.DRUM_SWEEPER,
                barrelCount = 1,
                stock = WeaponStockStyle.FOLDED_COMPACT,
                feed = WeaponFeedStyle.DRUM_MAG,
                optic = WeaponOpticStyle.HOLO_DOT,
                muzzle = WeaponMuzzleStyle.FLASH_HIDER,
                barrelLengthScale = 0.82f, chassisThicknessScale = 0.92f,
            ),
            rarity = EquipmentRarity.UNCOMMON, trait = WeaponTrait.SPIN_UP_RPM, featureTag = "SPIN-UP",
            palette = MechWeaponPalette.of("#B99B6B", "#3A3229", "#9EA3A8", "#F5B841", "#FFF3C4", "#F59E0B"),
            magazineCapacity = 30, fireCooldownSec = 0.15f, reloadDurationSec = 1.45f,
            projectileSpeedMps = 26f, pelletsPerShot = 1, spreadDeg = 2.2f,
            boltLengthScale = 0.92f, boltThicknessScale = 0.86f, boltLifetimeSec = 1.28f,
            muzzleBlastScale = 0.88f, sparkCount = 5, recoilKick = 0.72f, firepowerRating = 0.71f,
        ),
        MechWeaponModel(
            id = "gun_03_iron_jackal", index = 3, code = "W-03",
            shortName = "Iron Jackal", name = "Iron Jackal Twin",
            archetype = WeaponArchetype.AUTOMATIC,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.TWIN_PARALLEL,
                barrelCount = 2,
                stock = WeaponStockStyle.SKELETON,
                feed = WeaponFeedStyle.CURVED_MAG,
                optic = WeaponOpticStyle.DUAL_RANGE,
                muzzle = WeaponMuzzleStyle.FORKED_PRONG,
                barrelLengthScale = 1.06f, chassisThicknessScale = 0.98f,
            ),
            rarity = EquipmentRarity.RARE, trait = WeaponTrait.TWIN_STAGGER, featureTag = "ALT-TWIN",
            palette = MechWeaponPalette.of("#526373", "#232B33", "#B8C4CF", "#60D5FF", "#E6F9FF", "#38BDF8"),
            magazineCapacity = 28, fireCooldownSec = 0.14f, reloadDurationSec = 1.50f,
            projectileSpeedMps = 27f, pelletsPerShot = 2, spreadDeg = 2.6f,
            boltLengthScale = 1.06f, boltThicknessScale = 0.90f, boltLifetimeSec = 1.38f,
            muzzleBlastScale = 1.12f, sparkCount = 7, recoilKick = 0.98f, firepowerRating = 0.78f,
        ),
        MechWeaponModel(
            id = "gun_04_cinder_gatling", index = 4, code = "W-04",
            shortName = "Cinder Gun", name = "Cinder Tri-Gatling",
            archetype = WeaponArchetype.AUTOMATIC,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.ROTARY_GATLING,
                barrelCount = 4,
                stock = WeaponStockStyle.COUNTERWEIGHT,
                feed = WeaponFeedStyle.BELT_BOX,
                optic = WeaponOpticStyle.THERMAL_BLOCK,
                muzzle = WeaponMuzzleStyle.FLARED_CHOKE,
                barrelLengthScale = 1.12f, chassisThicknessScale = 1.16f,
            ),
            rarity = EquipmentRarity.EPIC, trait = WeaponTrait.INCENDIARY_SPARKS, featureTag = "BURN",
            palette = MechWeaponPalette.of("#C9512A", "#2B2220", "#B0A8A0", "#FF7B29", "#FFEBD1", "#FF4D1A"),
            magazineCapacity = 32, fireCooldownSec = 0.11f, reloadDurationSec = 1.65f,
            projectileSpeedMps = 24f, pelletsPerShot = 1, spreadDeg = 2.9f,
            boltLengthScale = 1.22f, boltThicknessScale = 1.14f, boltLifetimeSec = 1.35f,
            muzzleBlastScale = 1.28f, sparkCount = 12, recoilKick = 0.92f, firepowerRating = 0.85f,
        ),
        MechWeaponModel(
            id = "gun_05_brass_reaper", index = 5, code = "W-05",
            shortName = "Brass Reaper", name = "Brass Reaper Heavy",
            archetype = WeaponArchetype.AUTOMATIC,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.HEAVY_CANNON,
                barrelCount = 2,
                stock = WeaponStockStyle.FINNED_TAIL,
                feed = WeaponFeedStyle.BOX_MAG,
                optic = WeaponOpticStyle.HOLO_DOT,
                muzzle = WeaponMuzzleStyle.COMPENSATOR_FLAT,
                barrelLengthScale = 1.18f, chassisThicknessScale = 1.22f,
            ),
            rarity = EquipmentRarity.LEGENDARY, trait = WeaponTrait.RICOCHET_ROUNDS, featureTag = "RICOCHET",
            palette = MechWeaponPalette.of("#B88E46", "#231F1A", "#D8C9AA", "#FACC15", "#FFFCE0", "#EAB308"),
            magazineCapacity = 26, fireCooldownSec = 0.13f, reloadDurationSec = 1.40f,
            projectileSpeedMps = 31f, pelletsPerShot = 1, spreadDeg = 1.0f,
            boltLengthScale = 1.34f, boltThicknessScale = 1.04f, boltLifetimeSec = 1.75f,
            muzzleBlastScale = 1.18f, sparkCount = 10, recoilKick = 1.08f, firepowerRating = 0.91f,
        ),
        MechWeaponModel(
            id = "gun_06_omega_minigun", index = 6, code = "W-06",
            shortName = "Omega Spin", name = "Omega Storm Minigun",
            archetype = WeaponArchetype.AUTOMATIC,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.PROTOTYPE_SPINE,
                barrelCount = 6,
                stock = WeaponStockStyle.COUNTERWEIGHT,
                feed = WeaponFeedStyle.DRUM_MAG,
                optic = WeaponOpticStyle.DUAL_RANGE,
                muzzle = WeaponMuzzleStyle.FOCUS_LENS,
                barrelLengthScale = 1.20f, chassisThicknessScale = 1.24f,
            ),
            rarity = EquipmentRarity.MYTHIC, trait = WeaponTrait.OVERDRIVE_SWEEP, featureTag = "HELIX RPM",
            palette = MechWeaponPalette.of("#252932", "#14161D", "#CDD5DE", "#FB7185", "#FFE4E9", "#F43F5E"),
            magazineCapacity = 42, fireCooldownSec = 0.08f, reloadDurationSec = 1.60f,
            projectileSpeedMps = 30f, pelletsPerShot = 2, spreadDeg = 3.8f,
            boltLengthScale = 1.26f, boltThicknessScale = 1.00f, boltLifetimeSec = 1.50f,
            muzzleBlastScale = 1.35f, sparkCount = 12, recoilKick = 0.94f, firepowerRating = 0.98f,
        ),

        // ==================== LASER GUNS (6) ====================
        MechWeaponModel(
            id = "gun_07_arc_lance", index = 7, code = "W-07",
            shortName = "Helio Beam", name = "Helio Laser Lance",
            archetype = WeaponArchetype.LASER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.PRISM_EMITTER,
                barrelCount = 1,
                stock = WeaponStockStyle.SKELETON,
                feed = WeaponFeedStyle.POWER_CELL,
                optic = WeaponOpticStyle.HOLO_DOT,
                muzzle = WeaponMuzzleStyle.FOCUS_LENS,
                barrelLengthScale = 1.08f, chassisThicknessScale = 0.88f,
            ),
            rarity = EquipmentRarity.COMMON, trait = WeaponTrait.CONTINUOUS_BEAM, featureTag = "PURE BEAM",
            palette = MechWeaponPalette.of("#2B7A8C", "#1E2933", "#A4BAC7", "#4FD1F5", "#E8FCFF", "#22D3EE"),
            magazineCapacity = 14, fireCooldownSec = 0.16f, reloadDurationSec = 1.15f,
            projectileSpeedMps = 34f, pelletsPerShot = 1, spreadDeg = 0f,
            boltLengthScale = 1.48f, boltThicknessScale = 0.96f, boltLifetimeSec = 1.45f,
            muzzleBlastScale = 1.04f, sparkCount = 7, recoilKick = 0.65f, firepowerRating = 0.72f,
        ),
        MechWeaponModel(
            id = "gun_08_verdant_pulse", index = 8, code = "W-08",
            shortName = "Jade Pulse", name = "Jade Laser Carbine",
            archetype = WeaponArchetype.LASER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.BULLPUP_CARBINE,
                barrelCount = 1,
                stock = WeaponStockStyle.FOLDED_COMPACT,
                feed = WeaponFeedStyle.POWER_CELL,
                optic = WeaponOpticStyle.IRON_SIGHT,
                muzzle = WeaponMuzzleStyle.FLASH_HIDER,
                barrelLengthScale = 0.88f, chassisThicknessScale = 0.84f,
            ),
            rarity = EquipmentRarity.UNCOMMON, trait = WeaponTrait.FAST_RECYCLE, featureTag = "QUICK CAP",
            palette = MechWeaponPalette.of("#3E7358", "#1F2B25", "#A8BDB2", "#34D399", "#E6FFF4", "#10B981"),
            magazineCapacity = 18, fireCooldownSec = 0.14f, reloadDurationSec = 0.82f,
            projectileSpeedMps = 33f, pelletsPerShot = 1, spreadDeg = 0.5f,
            boltLengthScale = 1.38f, boltThicknessScale = 0.98f, boltLifetimeSec = 1.40f,
            muzzleBlastScale = 0.96f, sparkCount = 8, recoilKick = 0.56f, firepowerRating = 0.75f,
        ),
        MechWeaponModel(
            id = "gun_09_frost_emitter", index = 9, code = "W-09",
            shortName = "Frost Ray", name = "Glacier Cryo Laser",
            archetype = WeaponArchetype.LASER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.LONG_RIFLE,
                barrelCount = 1,
                stock = WeaponStockStyle.FINNED_TAIL,
                feed = WeaponFeedStyle.POWER_CELL,
                optic = WeaponOpticStyle.THERMAL_BLOCK,
                muzzle = WeaponMuzzleStyle.FORKED_PRONG,
                barrelLengthScale = 1.24f, chassisThicknessScale = 0.90f,
            ),
            rarity = EquipmentRarity.RARE, trait = WeaponTrait.CRYO_LANCE, featureTag = "CRYO RAY",
            palette = MechWeaponPalette.of("#C7D9E8", "#2B3A4A", "#9CB4C9", "#7DD3FC", "#FFFFFF", "#38BDF8"),
            magazineCapacity = 14, fireCooldownSec = 0.19f, reloadDurationSec = 1.12f,
            projectileSpeedMps = 37f, pelletsPerShot = 1, spreadDeg = 0f,
            boltLengthScale = 1.62f, boltThicknessScale = 1.05f, boltLifetimeSec = 1.55f,
            muzzleBlastScale = 1.08f, sparkCount = 11, recoilKick = 0.62f, firepowerRating = 0.81f,
        ),
        MechWeaponModel(
            id = "gun_10_void_helix", index = 10, code = "W-10",
            shortName = "Void Helix", name = "Void Helix Laser",
            archetype = WeaponArchetype.LASER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.TWIN_PARALLEL,
                barrelCount = 2,
                stock = WeaponStockStyle.COUNTERWEIGHT,
                feed = WeaponFeedStyle.POWER_CELL,
                optic = WeaponOpticStyle.DUAL_RANGE,
                muzzle = WeaponMuzzleStyle.FOCUS_LENS,
                barrelLengthScale = 1.12f, chassisThicknessScale = 1.02f,
            ),
            rarity = EquipmentRarity.EPIC, trait = WeaponTrait.TWIN_WAVE_BEAM, featureTag = "DUAL WAVE",
            palette = MechWeaponPalette.of("#4A3F7A", "#1C1829", "#B4B0D1", "#C084FC", "#F5EAFF", "#A855F7"),
            magazineCapacity = 12, fireCooldownSec = 0.21f, reloadDurationSec = 1.25f,
            projectileSpeedMps = 35f, pelletsPerShot = 2, spreadDeg = 1.8f,
            boltLengthScale = 1.52f, boltThicknessScale = 1.08f, boltLifetimeSec = 1.60f,
            muzzleBlastScale = 1.26f, sparkCount = 10, recoilKick = 0.78f, firepowerRating = 0.88f,
        ),
        MechWeaponModel(
            id = "gun_11_helios_flare", index = 11, code = "W-11",
            shortName = "Solar Flare", name = "Solar Pierce Laser",
            archetype = WeaponArchetype.LASER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.COIL_ACCELERATOR,
                barrelCount = 2,
                stock = WeaponStockStyle.HEAVY_PAD,
                feed = WeaponFeedStyle.TOP_STRIP,
                optic = WeaponOpticStyle.LONG_SCOPE,
                muzzle = WeaponMuzzleStyle.FOCUS_LENS,
                barrelLengthScale = 1.28f, chassisThicknessScale = 1.04f,
            ),
            rarity = EquipmentRarity.LEGENDARY, trait = WeaponTrait.PIERCE_BEAM, featureTag = "PIERCING",
            palette = MechWeaponPalette.of("#D48F2A", "#2A241E", "#D9DFE5", "#FFE066", "#FFFDF0", "#F59E0B"),
            magazineCapacity = 12, fireCooldownSec = 0.17f, reloadDurationSec = 1.10f,
            projectileSpeedMps = 40f, pelletsPerShot = 1, spreadDeg = 0f,
            boltLengthScale = 1.82f, boltThicknessScale = 1.12f, boltLifetimeSec = 1.68f,
            muzzleBlastScale = 1.32f, sparkCount = 11, recoilKick = 0.80f, firepowerRating = 0.93f,
        ),
        MechWeaponModel(
            id = "gun_12_nova_prism", index = 12, code = "W-12",
            shortName = "Nova Prism", name = "Nova Prism Laser",
            archetype = WeaponArchetype.LASER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.PROTOTYPE_SPINE,
                barrelCount = 3,
                stock = WeaponStockStyle.FINNED_TAIL,
                feed = WeaponFeedStyle.POWER_CELL,
                optic = WeaponOpticStyle.THERMAL_BLOCK,
                muzzle = WeaponMuzzleStyle.FORKED_PRONG,
                barrelLengthScale = 1.16f, chassisThicknessScale = 1.12f,
            ),
            rarity = EquipmentRarity.MYTHIC, trait = WeaponTrait.PRISM_SPLIT, featureTag = "SPLIT RAY",
            palette = MechWeaponPalette.of("#DCE3EB", "#1F2633", "#B9C9DC", "#38E8FF", "#FFFFFF", "#00E5FF"),
            magazineCapacity = 15, fireCooldownSec = 0.18f, reloadDurationSec = 1.05f,
            projectileSpeedMps = 39f, pelletsPerShot = 1, spreadDeg = 0f,
            boltLengthScale = 1.72f, boltThicknessScale = 1.18f, boltLifetimeSec = 1.65f,
            muzzleBlastScale = 1.44f, sparkCount = 13, recoilKick = 0.84f, firepowerRating = 0.99f,
        ),

        // ==================== SNIPER RIFLES (6) ====================
        MechWeaponModel(
            id = "gun_13_bastion_twin", index = 13, code = "W-13",
            shortName = "Hawk Mk1", name = "Hawk Precision Sniper",
            archetype = WeaponArchetype.SNIPER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.LONG_RIFLE,
                barrelCount = 1,
                stock = WeaponStockStyle.SKELETON,
                feed = WeaponFeedStyle.BOX_MAG,
                optic = WeaponOpticStyle.LONG_SCOPE,
                muzzle = WeaponMuzzleStyle.FLASH_HIDER,
                barrelLengthScale = 1.32f, chassisThicknessScale = 0.82f,
            ),
            rarity = EquipmentRarity.COMMON, trait = WeaponTrait.ZERO_SPREAD, featureTag = "PINPOINT",
            palette = MechWeaponPalette.of("#788694", "#242A32", "#C5D0DA", "#38BDF8", "#FFFFFF", "#0EA5E9"),
            magazineCapacity = 6, fireCooldownSec = 0.36f, reloadDurationSec = 1.40f,
            projectileSpeedMps = 40f, pelletsPerShot = 1, spreadDeg = 0f,
            boltLengthScale = 1.95f, boltThicknessScale = 0.78f, boltLifetimeSec = 1.70f,
            muzzleBlastScale = 1.05f, sparkCount = 8, recoilKick = 1.22f, firepowerRating = 0.78f,
        ),
        MechWeaponModel(
            id = "gun_14_mortar_mule", index = 14, code = "W-14",
            shortName = "Dune Stalker", name = "Dune Silenced Sniper",
            archetype = WeaponArchetype.SNIPER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.BULLPUP_CARBINE,
                barrelCount = 1,
                stock = WeaponStockStyle.HEAVY_PAD,
                feed = WeaponFeedStyle.BOX_MAG,
                optic = WeaponOpticStyle.LONG_SCOPE,
                muzzle = WeaponMuzzleStyle.SUPPRESSOR_LONG,
                barrelLengthScale = 1.36f, chassisThicknessScale = 0.88f,
            ),
            rarity = EquipmentRarity.UNCOMMON, trait = WeaponTrait.SUPPRESSED_RECOIL, featureTag = "SILENCED",
            palette = MechWeaponPalette.of("#6E734E", "#262820", "#9EA39A", "#FBBF24", "#FFF5CC", "#D97706"),
            magazineCapacity = 8, fireCooldownSec = 0.32f, reloadDurationSec = 1.32f,
            projectileSpeedMps = 42f, pelletsPerShot = 1, spreadDeg = 0f,
            boltLengthScale = 2.00f, boltThicknessScale = 0.72f, boltLifetimeSec = 1.75f,
            muzzleBlastScale = 0.72f, sparkCount = 7, recoilKick = 0.70f, firepowerRating = 0.82f,
        ),
        MechWeaponModel(
            id = "gun_15_anvil_howitzer", index = 15, code = "W-15",
            shortName = "Anvil AMR", name = "Anvil Anti-Materiel",
            archetype = WeaponArchetype.SNIPER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.HEAVY_CANNON,
                barrelCount = 1,
                stock = WeaponStockStyle.COUNTERWEIGHT,
                feed = WeaponFeedStyle.BOX_MAG,
                optic = WeaponOpticStyle.THERMAL_BLOCK,
                muzzle = WeaponMuzzleStyle.COMPENSATOR_FLAT,
                barrelLengthScale = 1.42f, chassisThicknessScale = 1.18f,
            ),
            rarity = EquipmentRarity.RARE, trait = WeaponTrait.HEAVY_SLUG, featureTag = "HEAVY AMR",
            palette = MechWeaponPalette.of("#5A626A", "#22262C", "#BCC4CC", "#FB923C", "#FFF2DB", "#EA580C"),
            magazineCapacity = 5, fireCooldownSec = 0.42f, reloadDurationSec = 1.58f,
            projectileSpeedMps = 41f, pelletsPerShot = 1, spreadDeg = 0f,
            boltLengthScale = 2.10f, boltThicknessScale = 1.24f, boltLifetimeSec = 1.80f,
            muzzleBlastScale = 1.52f, sparkCount = 15, recoilKick = 1.54f, firepowerRating = 0.88f,
        ),
        MechWeaponModel(
            id = "gun_16_magma_breaker", index = 16, code = "W-16",
            shortName = "Volt Needle", name = "Volt Coil Sniper",
            archetype = WeaponArchetype.SNIPER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.COIL_ACCELERATOR,
                barrelCount = 2,
                stock = WeaponStockStyle.FINNED_TAIL,
                feed = WeaponFeedStyle.POWER_CELL,
                optic = WeaponOpticStyle.DUAL_RANGE,
                muzzle = WeaponMuzzleStyle.FORKED_PRONG,
                barrelLengthScale = 1.40f, chassisThicknessScale = 0.90f,
            ),
            rarity = EquipmentRarity.EPIC, trait = WeaponTrait.HYPER_VELOCITY, featureTag = "MACH-4",
            palette = MechWeaponPalette.of("#8E2C2C", "#1F1919", "#C0BAB6", "#F87171", "#FFEBEB", "#EF4444"),
            magazineCapacity = 6, fireCooldownSec = 0.30f, reloadDurationSec = 1.38f,
            projectileSpeedMps = 48f, pelletsPerShot = 1, spreadDeg = 0f,
            boltLengthScale = 2.35f, boltThicknessScale = 0.82f, boltLifetimeSec = 1.80f,
            muzzleBlastScale = 1.28f, sparkCount = 12, recoilKick = 1.28f, firepowerRating = 0.92f,
        ),
        MechWeaponModel(
            id = "gun_17_colossus_salvo", index = 17, code = "W-17",
            shortName = "Night Owl", name = "Night Owl Twin Sniper",
            archetype = WeaponArchetype.SNIPER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.TWIN_PARALLEL,
                barrelCount = 2,
                stock = WeaponStockStyle.HEAVY_PAD,
                feed = WeaponFeedStyle.CURVED_MAG,
                optic = WeaponOpticStyle.LONG_SCOPE,
                muzzle = WeaponMuzzleStyle.SUPPRESSOR_LONG,
                barrelLengthScale = 1.34f, chassisThicknessScale = 0.96f,
            ),
            rarity = EquipmentRarity.LEGENDARY, trait = WeaponTrait.DOUBLE_TAP, featureTag = "2-TAP",
            palette = MechWeaponPalette.of("#304F6B", "#1A222B", "#CBD3DC", "#47E6DC", "#F0FFFF", "#14B8A6"),
            magazineCapacity = 10, fireCooldownSec = 0.28f, reloadDurationSec = 1.28f,
            projectileSpeedMps = 45f, pelletsPerShot = 2, spreadDeg = 0.45f,
            boltLengthScale = 2.18f, boltThicknessScale = 0.86f, boltLifetimeSec = 1.82f,
            muzzleBlastScale = 1.18f, sparkCount = 13, recoilKick = 1.24f, firepowerRating = 0.96f,
        ),
        MechWeaponModel(
            id = "gun_18_titan_doomsday", index = 18, code = "W-18",
            shortName = "Horizon 0", name = "Horizon Zero Rail-Sniper",
            archetype = WeaponArchetype.SNIPER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.PROTOTYPE_SPINE,
                barrelCount = 2,
                stock = WeaponStockStyle.SKELETON,
                feed = WeaponFeedStyle.POWER_CELL,
                optic = WeaponOpticStyle.LONG_SCOPE,
                muzzle = WeaponMuzzleStyle.FOCUS_LENS,
                barrelLengthScale = 1.48f, chassisThicknessScale = 0.94f,
            ),
            rarity = EquipmentRarity.MYTHIC, trait = WeaponTrait.SHOCK_CORRIDOR, featureTag = "MACH RINGS",
            palette = MechWeaponPalette.of("#E3E8EE", "#1B2028", "#D8DEE6", "#F97316", "#FFFFFF", "#FB923C"),
            magazineCapacity = 8, fireCooldownSec = 0.26f, reloadDurationSec = 1.20f,
            projectileSpeedMps = 50f, pelletsPerShot = 1, spreadDeg = 0f,
            boltLengthScale = 2.50f, boltThicknessScale = 0.94f, boltLifetimeSec = 1.90f,
            muzzleBlastScale = 1.48f, sparkCount = 16, recoilKick = 1.38f, firepowerRating = 1.00f,
        ),

        // ==================== MAGAZINE-FED / LOADING MECHANISM (6) ====================
        MechWeaponModel(
            id = "gun_19_gauss_mark1", index = 19, code = "W-19",
            shortName = "Bolt Carbine", name = "Bolt Mag Carbine",
            archetype = WeaponArchetype.MAGAZINE,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.BULLPUP_CARBINE,
                barrelCount = 1,
                stock = WeaponStockStyle.HEAVY_PAD,
                feed = WeaponFeedStyle.CURVED_MAG,
                optic = WeaponOpticStyle.HOLO_DOT,
                muzzle = WeaponMuzzleStyle.FLASH_HIDER,
                barrelLengthScale = 0.94f, chassisThicknessScale = 0.96f,
            ),
            rarity = EquipmentRarity.COMMON, trait = WeaponTrait.TACTICAL_RELOAD, featureTag = "CRISP MAG",
            palette = MechWeaponPalette.of("#4E6B84", "#1F262E", "#B6C1CC", "#60A5FA", "#EAF3FF", "#3B82F6"),
            magazineCapacity = 16, fireCooldownSec = 0.22f, reloadDurationSec = 1.05f,
            projectileSpeedMps = 28f, pelletsPerShot = 1, spreadDeg = 0.8f,
            boltLengthScale = 1.18f, boltThicknessScale = 1.08f, boltLifetimeSec = 1.48f,
            muzzleBlastScale = 1.06f, sparkCount = 8, recoilKick = 1.04f, firepowerRating = 0.72f,
        ),
        MechWeaponModel(
            id = "gun_20_vector_spike", index = 20, code = "W-20",
            shortName = "Vector Mag", name = "Vector Ext-Mag Rifle",
            archetype = WeaponArchetype.MAGAZINE,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.LONG_RIFLE,
                barrelCount = 1,
                stock = WeaponStockStyle.FOLDED_COMPACT,
                feed = WeaponFeedStyle.CURVED_MAG,
                optic = WeaponOpticStyle.IRON_SIGHT,
                muzzle = WeaponMuzzleStyle.COMPENSATOR_FLAT,
                barrelLengthScale = 1.04f, chassisThicknessScale = 0.94f,
            ),
            rarity = EquipmentRarity.UNCOMMON, trait = WeaponTrait.HIGH_CAPACITY, featureTag = "EXT-MAG 24",
            palette = MechWeaponPalette.of("#4A6B53", "#1F2923", "#B8C7BD", "#6EE7B7", "#F0FFF9", "#10B981"),
            magazineCapacity = 24, fireCooldownSec = 0.19f, reloadDurationSec = 1.24f,
            projectileSpeedMps = 29f, pelletsPerShot = 1, spreadDeg = 1.0f,
            boltLengthScale = 1.22f, boltThicknessScale = 1.02f, boltLifetimeSec = 1.50f,
            muzzleBlastScale = 1.02f, sparkCount = 9, recoilKick = 0.92f, firepowerRating = 0.78f,
        ),
        MechWeaponModel(
            id = "gun_21_cobalt_needle", index = 21, code = "W-21",
            shortName = "Cobalt Burst", name = "Cobalt Burst Bullpup",
            archetype = WeaponArchetype.MAGAZINE,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.BULLPUP_CARBINE,
                barrelCount = 1,
                stock = WeaponStockStyle.COUNTERWEIGHT,
                feed = WeaponFeedStyle.BOX_MAG,
                optic = WeaponOpticStyle.DUAL_RANGE,
                muzzle = WeaponMuzzleStyle.SUPPRESSOR_LONG,
                barrelLengthScale = 1.00f, chassisThicknessScale = 1.06f,
            ),
            rarity = EquipmentRarity.RARE, trait = WeaponTrait.THREE_ROUND_BURST, featureTag = "3-RD BURST",
            palette = MechWeaponPalette.of("#2F5E8E", "#1B2633", "#CBD6E2", "#60D5FF", "#E8FCFF", "#38BDF8"),
            magazineCapacity = 18, fireCooldownSec = 0.34f, reloadDurationSec = 1.18f,
            projectileSpeedMps = 31f, pelletsPerShot = 1, spreadDeg = 1.1f,
            boltLengthScale = 1.28f, boltThicknessScale = 1.06f, boltLifetimeSec = 1.55f,
            muzzleBlastScale = 1.10f, sparkCount = 9, recoilKick = 0.88f, firepowerRating = 0.84f,
        ),
        MechWeaponModel(
            id = "gun_22_emp_arbalest", index = 22, code = "W-22",
            shortName = "EMP Strip", name = "Arbalest Strip-Mag",
            archetype = WeaponArchetype.MAGAZINE,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.PRISM_EMITTER,
                barrelCount = 2,
                stock = WeaponStockStyle.FOLDED_COMPACT,
                feed = WeaponFeedStyle.TOP_STRIP,
                optic = WeaponOpticStyle.THERMAL_BLOCK,
                muzzle = WeaponMuzzleStyle.FORKED_PRONG,
                barrelLengthScale = 1.08f, chassisThicknessScale = 1.08f,
            ),
            rarity = EquipmentRarity.EPIC, trait = WeaponTrait.LAST_ROUND_OVERCHARGE, featureTag = "LAST-RD+",
            palette = MechWeaponPalette.of("#434B7E", "#1D2030", "#BFC8DC", "#C084FC", "#FAF0FF", "#8B5CF6"),
            magazineCapacity = 12, fireCooldownSec = 0.23f, reloadDurationSec = 1.12f,
            projectileSpeedMps = 32f, pelletsPerShot = 1, spreadDeg = 0.6f,
            boltLengthScale = 1.38f, boltThicknessScale = 1.14f, boltLifetimeSec = 1.60f,
            muzzleBlastScale = 1.24f, sparkCount = 12, recoilKick = 1.14f, firepowerRating = 0.89f,
        ),
        MechWeaponModel(
            id = "gun_23_valkyrie_lance", index = 23, code = "W-23",
            shortName = "Valkyrie Mag", name = "Valkyrie Speed-Strip",
            archetype = WeaponArchetype.MAGAZINE,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.HEAVY_CANNON,
                barrelCount = 1,
                stock = WeaponStockStyle.FINNED_TAIL,
                feed = WeaponFeedStyle.TOP_STRIP,
                optic = WeaponOpticStyle.HOLO_DOT,
                muzzle = WeaponMuzzleStyle.FLARED_CHOKE,
                barrelLengthScale = 1.10f, chassisThicknessScale = 1.12f,
            ),
            rarity = EquipmentRarity.LEGENDARY, trait = WeaponTrait.QUICK_STRIP, featureTag = "SPEED LOAD",
            palette = MechWeaponPalette.of("#D69E2E", "#22262D", "#DCE3EB", "#47E6DC", "#F0FFFF", "#14B8A6"),
            magazineCapacity = 14, fireCooldownSec = 0.21f, reloadDurationSec = 0.90f,
            projectileSpeedMps = 34f, pelletsPerShot = 1, spreadDeg = 0.5f,
            boltLengthScale = 1.44f, boltThicknessScale = 1.18f, boltLifetimeSec = 1.65f,
            muzzleBlastScale = 1.28f, sparkCount = 13, recoilKick = 1.18f, firepowerRating = 0.94f,
        ),
        MechWeaponModel(
            id = "gun_24_horizon_zero", index = 24, code = "W-24",
            shortName = "Aegis Mag", name = "Aegis Repeater",
            archetype = WeaponArchetype.MAGAZINE,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.COIL_ACCELERATOR,
                barrelCount = 1,
                stock = WeaponStockStyle.COUNTERWEIGHT,
                feed = WeaponFeedStyle.DRUM_MAG,
                optic = WeaponOpticStyle.LONG_SCOPE,
                muzzle = WeaponMuzzleStyle.COMPENSATOR_FLAT,
                barrelLengthScale = 1.22f, chassisThicknessScale = 1.16f,
            ),
            rarity = EquipmentRarity.MYTHIC, trait = WeaponTrait.FIRST_ROUND_CRIT, featureTag = "FIRST-RD+",
            palette = MechWeaponPalette.of("#2A2438", "#15121C", "#D6C5A5", "#F472B6", "#FFF0F7", "#EC4899"),
            magazineCapacity = 12, fireCooldownSec = 0.20f, reloadDurationSec = 1.00f,
            projectileSpeedMps = 36f, pelletsPerShot = 1, spreadDeg = 0.3f,
            boltLengthScale = 1.56f, boltThicknessScale = 1.24f, boltLifetimeSec = 1.72f,
            muzzleBlastScale = 1.40f, sparkCount = 14, recoilKick = 1.26f, firepowerRating = 0.98f,
        ),

        // ==================== SPREAD-FIRE / SHOTGUN-STYLE (6) ====================
        MechWeaponModel(
            id = "gun_25_riot_flak", index = 25, code = "W-25",
            shortName = "Riot Flak", name = "Riot Flak Shotgun",
            archetype = WeaponArchetype.SCATTER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.TRENCH_BLASTER,
                barrelCount = 1,
                stock = WeaponStockStyle.HEAVY_PAD,
                feed = WeaponFeedStyle.BOX_MAG,
                optic = WeaponOpticStyle.IRON_SIGHT,
                muzzle = WeaponMuzzleStyle.FLARED_CHOKE,
                barrelLengthScale = 0.80f, chassisThicknessScale = 1.14f,
            ),
            rarity = EquipmentRarity.COMMON, trait = WeaponTrait.TRI_CHOKE, featureTag = "TRI-CHOKE",
            palette = MechWeaponPalette.of("#9F5936", "#2C2523", "#A4ABB2", "#F2A63B", "#FFF4D9", "#F59E0B"),
            magazineCapacity = 8, fireCooldownSec = 0.34f, reloadDurationSec = 1.38f,
            projectileSpeedMps = 22f, pelletsPerShot = 3, spreadDeg = 14f,
            boltLengthScale = 0.80f, boltThicknessScale = 1.16f, boltLifetimeSec = 0.88f,
            muzzleBlastScale = 1.32f, sparkCount = 9, recoilKick = 1.30f, firepowerRating = 0.72f,
        ),
        MechWeaponModel(
            id = "gun_26_sand_blaster", index = 26, code = "W-26",
            shortName = "Sand Sweeper", name = "Sand Sweeper Scatter",
            archetype = WeaponArchetype.SCATTER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.DRUM_SWEEPER,
                barrelCount = 2,
                stock = WeaponStockStyle.SKELETON,
                feed = WeaponFeedStyle.DRUM_MAG,
                optic = WeaponOpticStyle.IRON_SIGHT,
                muzzle = WeaponMuzzleStyle.FLARED_CHOKE,
                barrelLengthScale = 0.74f, chassisThicknessScale = 1.24f,
            ),
            rarity = EquipmentRarity.UNCOMMON, trait = WeaponTrait.WIDE_FAN, featureTag = "WIDE FAN",
            palette = MechWeaponPalette.of("#C8CFD4", "#2E3640", "#9EAAB5", "#E88A2E", "#FFF2DB", "#EA580C"),
            magazineCapacity = 7, fireCooldownSec = 0.36f, reloadDurationSec = 1.32f,
            projectileSpeedMps = 21f, pelletsPerShot = 5, spreadDeg = 22f,
            boltLengthScale = 0.74f, boltThicknessScale = 1.08f, boltLifetimeSec = 0.78f,
            muzzleBlastScale = 1.42f, sparkCount = 10, recoilKick = 1.38f, firepowerRating = 0.77f,
        ),
        MechWeaponModel(
            id = "gun_27_ripper_choke", index = 27, code = "W-27",
            shortName = "Ripper X4", name = "Ripper Flat-Choke",
            archetype = WeaponArchetype.SCATTER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.TWIN_PARALLEL,
                barrelCount = 2,
                stock = WeaponStockStyle.FOLDED_COMPACT,
                feed = WeaponFeedStyle.CURVED_MAG,
                optic = WeaponOpticStyle.HOLO_DOT,
                muzzle = WeaponMuzzleStyle.COMPENSATOR_FLAT,
                barrelLengthScale = 0.86f, chassisThicknessScale = 1.18f,
            ),
            rarity = EquipmentRarity.RARE, trait = WeaponTrait.DUCKBILL_FLAT, featureTag = "FLAT FAN",
            palette = MechWeaponPalette.of("#2D7A7E", "#1F2A2D", "#B8C4C8", "#4CE4F2", "#E8FDFF", "#06B6D4"),
            magazineCapacity = 9, fireCooldownSec = 0.30f, reloadDurationSec = 1.34f,
            projectileSpeedMps = 24f, pelletsPerShot = 4, spreadDeg = 17f,
            boltLengthScale = 0.88f, boltThicknessScale = 1.12f, boltLifetimeSec = 0.90f,
            muzzleBlastScale = 1.36f, sparkCount = 11, recoilKick = 1.28f, firepowerRating = 0.82f,
        ),
        MechWeaponModel(
            id = "gun_28_shrapnel_king", index = 28, code = "W-28",
            shortName = "Shrapnel V", name = "Shrapnel Bounce Flak",
            archetype = WeaponArchetype.SCATTER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.HEAVY_CANNON,
                barrelCount = 3,
                stock = WeaponStockStyle.COUNTERWEIGHT,
                feed = WeaponFeedStyle.BELT_BOX,
                optic = WeaponOpticStyle.THERMAL_BLOCK,
                muzzle = WeaponMuzzleStyle.FORKED_PRONG,
                barrelLengthScale = 0.90f, chassisThicknessScale = 1.30f,
            ),
            rarity = EquipmentRarity.EPIC, trait = WeaponTrait.RICOCHET_PELLET, featureTag = "BOUNCE X5",
            palette = MechWeaponPalette.of("#5A4A63", "#221E26", "#C2C9D1", "#EAB308", "#FFF9D6", "#FACC15"),
            magazineCapacity = 8, fireCooldownSec = 0.32f, reloadDurationSec = 1.48f,
            projectileSpeedMps = 23f, pelletsPerShot = 5, spreadDeg = 19f,
            boltLengthScale = 0.82f, boltThicknessScale = 1.18f, boltLifetimeSec = 1.05f,
            muzzleBlastScale = 1.48f, sparkCount = 13, recoilKick = 1.44f, firepowerRating = 0.90f,
        ),
        MechWeaponModel(
            id = "gun_29_crimson_flak", index = 29, code = "W-29",
            shortName = "Crimson Fire", name = "Crimson Dragon Flak",
            archetype = WeaponArchetype.SCATTER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.TRENCH_BLASTER,
                barrelCount = 2,
                stock = WeaponStockStyle.FINNED_TAIL,
                feed = WeaponFeedStyle.DRUM_MAG,
                optic = WeaponOpticStyle.DUAL_RANGE,
                muzzle = WeaponMuzzleStyle.FLARED_CHOKE,
                barrelLengthScale = 0.96f, chassisThicknessScale = 1.28f,
            ),
            rarity = EquipmentRarity.LEGENDARY, trait = WeaponTrait.DRAGON_BREATH, featureTag = "DRAGON",
            palette = MechWeaponPalette.of("#A82C2E", "#212124", "#C0C6CC", "#F5B82E", "#FFF5CC", "#DC2626"),
            magazineCapacity = 10, fireCooldownSec = 0.27f, reloadDurationSec = 1.28f,
            projectileSpeedMps = 27f, pelletsPerShot = 4, spreadDeg = 12f,
            boltLengthScale = 0.98f, boltThicknessScale = 1.26f, boltLifetimeSec = 1.08f,
            muzzleBlastScale = 1.54f, sparkCount = 17, recoilKick = 1.40f, firepowerRating = 0.95f,
        ),
        MechWeaponModel(
            id = "gun_30_apex_shredder", index = 30, code = "W-30",
            shortName = "Apex Shred", name = "Apex Nova Shredder",
            archetype = WeaponArchetype.SCATTER,
            shape = WeaponShapeSpec(
                silhouette = WeaponSilhouetteStyle.PRISM_EMITTER,
                barrelCount = 3,
                stock = WeaponStockStyle.FINNED_TAIL,
                feed = WeaponFeedStyle.POWER_CELL,
                optic = WeaponOpticStyle.DUAL_RANGE,
                muzzle = WeaponMuzzleStyle.FOCUS_LENS,
                barrelLengthScale = 0.98f, chassisThicknessScale = 1.32f,
            ),
            rarity = EquipmentRarity.MYTHIC, trait = WeaponTrait.PLASMA_NOVA_FAN, featureTag = "NOVA X6",
            palette = MechWeaponPalette.of("#1F594F", "#152021", "#C4D1CE", "#5CE1C6", "#E8FFF9", "#2DD4BF"),
            magazineCapacity = 12, fireCooldownSec = 0.25f, reloadDurationSec = 1.20f,
            projectileSpeedMps = 29f, pelletsPerShot = 6, spreadDeg = 18f,
            boltLengthScale = 1.06f, boltThicknessScale = 1.28f, boltLifetimeSec = 1.12f,
            muzzleBlastScale = 1.62f, sparkCount = 16, recoilKick = 1.34f, firepowerRating = 1.00f,
        ),
    )

    private val byId: Map<String, MechWeaponModel> = all.associateBy { it.id }

    val defaultWeapon: MechWeaponModel = byId.getValue(DEFAULT_ID)

    fun findById(id: String?): MechWeaponModel? = id?.let { byId[it] }

    fun findOrDefault(id: String?): MechWeaponModel = findById(id) ?: defaultWeapon

    fun defaultForLegacyAttachment(attachment: ArmAttachment): MechWeaponModel = when (attachment) {
        ArmAttachment.ROTARY_AUTOCANNON -> byId.getValue("gun_01_loader_rotary")
        ArmAttachment.TWIN_PLASMA_LANCE -> byId.getValue("gun_07_arc_lance")
        ArmAttachment.HEAVY_SIEGE_GAUNTLET -> byId.getValue("gun_25_riot_flak")
    }
}
