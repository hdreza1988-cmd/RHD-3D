package com.example.game.equipment

/**
 * Exactly five modular equipment slots matching the RHD-3D industrial mech skeleton.
 */
enum class EquipmentSlot(
    val displayName: String,
    val shortLabel: String,
    val anatomySummary: String,
) {
    HELMET(
        displayName = "Helmet",
        shortLabel = "HELM",
        anatomySummary = "Sensor housing, head silhouette, optical display & exterior panels",
    ),
    CORE(
        displayName = "Core",
        shortLabel = "CORE",
        anatomySummary = "Central chassis, chest plating, rear housing & panel structure",
    ),
    ARMS(
        displayName = "Arms",
        shortLabel = "ARMS",
        anatomySummary = "Shoulder covers, upper arm, forearm layout, joints & hands",
    ),
    LEGS(
        displayName = "Legs",
        shortLabel = "LEGS",
        anatomySummary = "Thigh structure, knee housings, lower leg & actuator joints",
    ),
    FEET(
        displayName = "Feet",
        shortLabel = "FEET",
        anatomySummary = "Foot shape, sole thickness, ground contact & tread pattern",
    ),
}

/**
 * Exact six-tier RHD rarity hierarchy with caps (10, 15, 20, 25, 30, 40),
 * consistent indicator colors, stat scaling, and visual refinement tier.
 */
enum class EquipmentRarity(
    val displayName: String,
    val shortCode: String,
    val maxLevel: Int,
    val statMultiplier: Float,
    val visualTier: Int,
    val colorHex: Long,
) {
    COMMON(
        displayName = "Common",
        shortCode = "CMN",
        maxLevel = 10,
        statMultiplier = 1.00f,
        visualTier = 1,
        colorHex = 0xFF9CA3AF,
    ),
    UNCOMMON(
        displayName = "Uncommon",
        shortCode = "UNC",
        maxLevel = 15,
        statMultiplier = 1.22f,
        visualTier = 2,
        colorHex = 0xFF34D399,
    ),
    RARE(
        displayName = "Rare",
        shortCode = "RAR",
        maxLevel = 20,
        statMultiplier = 1.48f,
        visualTier = 3,
        colorHex = 0xFF38BDF8,
    ),
    EPIC(
        displayName = "Epic",
        shortCode = "EPC",
        maxLevel = 25,
        statMultiplier = 1.80f,
        visualTier = 4,
        colorHex = 0xFFA855F7,
    ),
    LEGENDARY(
        displayName = "Legendary",
        shortCode = "LEG",
        maxLevel = 30,
        statMultiplier = 2.20f,
        visualTier = 5,
        colorHex = 0xFFF5A623,
    ),
    MYTHIC(
        displayName = "Mythic",
        shortCode = "MYT",
        maxLevel = 40,
        statMultiplier = 2.75f,
        visualTier = 6,
        colorHex = 0xFFFB7185,
    );

    fun nextRarityOrNull(): EquipmentRarity? = entries.getOrNull(ordinal + 1)
}

/**
 * The four RHD equipment set identities adapted to the industrial desert mech.
 */
enum class EquipmentSet(
    val displayName: String,
    val shortCode: String,
    val description: String,
    val primaryColorHex: Long,
    val accentColorHex: Long,
) {
    VANGUARD(
        displayName = "Vanguard",
        shortCode = "VGD",
        description = "Balanced industrial performance and durability",
        primaryColorHex = 0xFFDF9E22,
        accentColorHex = 0xFFF5A623,
    ),
    AEGIS(
        displayName = "Aegis",
        shortCode = "AGS",
        description = "Heavy protection and durability",
        primaryColorHex = 0xFF4C5460,
        accentColorHex = 0xFF94A3B8,
    ),
    PHANTOM(
        displayName = "Phantom",
        shortCode = "PHT",
        description = "Mobility and lightweight construction",
        primaryColorHex = 0xFF2B414D,
        accentColorHex = 0xFF38BDF8,
    ),
    SENTINEL(
        displayName = "Sentinel",
        shortCode = "SNT",
        description = "Balanced reliability and recovery",
        primaryColorHex = 0xFF6B7B4C,
        accentColorHex = 0xFF34D399,
    ),
}

/**
 * Procedural 3D visual geometry shape archetypes shared between Hangar preview and Sandbox rendering.
 * Visually independent from numerical stat formulas.
 */
enum class VisualShapeArchetype {
    VANGUARD_INDUSTRIAL,
    AEGIS_SIEGE,
    PHANTOM_RECON,
    SENTINEL_GYRO,
}

data class EquipmentVisualVariant(
    val id: String,
    val slot: EquipmentSlot,
    val archetype: VisualShapeArchetype,
    val recommendedSet: EquipmentSet,
    val displayName: String,
    val geometrySummary: String,
)

object EquipmentVisualCatalog {
    val allVariants: List<EquipmentVisualVariant> = listOf(
        // HELMET (4 distinct silhouettes & optics)
        EquipmentVisualVariant(
            id = "helm_vanguard_rollcage",
            slot = EquipmentSlot.HELMET,
            archetype = VisualShapeArchetype.VANGUARD_INDUSTRIAL,
            recommendedSet = EquipmentSet.VANGUARD,
            displayName = "MK-I Roll-Cage Turret",
            geometrySummary = "Sloped yellow sensor hood, steel roll-cage arch & comms mast",
        ),
        EquipmentVisualVariant(
            id = "helm_aegis_bulwark",
            slot = EquipmentSlot.HELMET,
            archetype = VisualShapeArchetype.AEGIS_SIEGE,
            recommendedSet = EquipmentSet.AEGIS,
            displayName = "Bulwark Siege Brow",
            geometrySummary = "Broad overhanging brow slab, cheek bolsters & tri-lens slit",
        ),
        EquipmentVisualVariant(
            id = "helm_phantom_recon",
            slot = EquipmentSlot.HELMET,
            archetype = VisualShapeArchetype.PHANTOM_RECON,
            recommendedSet = EquipmentSet.PHANTOM,
            displayName = "Phantom Recon Wedge",
            geometrySummary = "Swept wedge nose cowl, wraparound cyan optic & twin blades",
        ),
        EquipmentVisualVariant(
            id = "helm_sentinel_halo",
            slot = EquipmentSlot.HELMET,
            archetype = VisualShapeArchetype.SENTINEL_GYRO,
            recommendedSet = EquipmentSet.SENTINEL,
            displayName = "Sentinel Halo Dome",
            geometrySummary = "Raised octagonal dome crown, quad telemetry optics & halo bar",
        ),

        // CORE (4 distinct torso & rear power housing silhouettes)
        EquipmentVisualVariant(
            id = "core_vanguard_hull",
            slot = EquipmentSlot.CORE,
            archetype = VisualShapeArchetype.VANGUARD_INDUSTRIAL,
            recommendedSet = EquipmentSet.VANGUARD,
            displayName = "Vanguard Exo-Hull",
            geometrySummary = "Trapezoidal utility chest cowl, front slats & twin exhaust stacks",
        ),
        EquipmentVisualVariant(
            id = "core_aegis_citadel",
            slot = EquipmentSlot.CORE,
            archetype = VisualShapeArchetype.AEGIS_SIEGE,
            recommendedSet = EquipmentSet.AEGIS,
            displayName = "Aegis Citadel Prow",
            geometrySummary = "Thick V-prow bulkhead, vertical ram ribs, gorget & dorsal pods",
        ),
        EquipmentVisualVariant(
            id = "core_phantom_frame",
            slot = EquipmentSlot.CORE,
            archetype = VisualShapeArchetype.PHANTOM_RECON,
            recommendedSet = EquipmentSet.PHANTOM,
            displayName = "Phantom Aero-Chassis",
            geometrySummary = "Trimmed chevron hull, exposed hydraulic ribs & twin jet thrusters",
        ),
        EquipmentVisualVariant(
            id = "core_sentinel_reactor",
            slot = EquipmentSlot.CORE,
            archetype = VisualShapeArchetype.SENTINEL_GYRO,
            recommendedSet = EquipmentSet.SENTINEL,
            displayName = "Sentinel Gyro-Core",
            geometrySummary = "Hexagonal sternum plate, illuminated gyro cell & twin battery pack",
        ),

        // ARMS (4 distinct shoulder, bicep, forearm & hand silhouettes)
        EquipmentVisualVariant(
            id = "arms_vanguard_rig",
            slot = EquipmentSlot.ARMS,
            archetype = VisualShapeArchetype.VANGUARD_INDUSTRIAL,
            recommendedSet = EquipmentSet.VANGUARD,
            displayName = "Vanguard Utility Rig",
            geometrySummary = "Trapezoid shoulder cowls, standard guards & 3-finger manipulators",
        ),
        EquipmentVisualVariant(
            id = "arms_aegis_bastion",
            slot = EquipmentSlot.ARMS,
            archetype = VisualShapeArchetype.AEGIS_SIEGE,
            recommendedSet = EquipmentSet.AEGIS,
            displayName = "Aegis Bastion Pauldrons",
            geometrySummary = "Towering siege pauldrons, bumper pods & oversized forearm shields",
        ),
        EquipmentVisualVariant(
            id = "arms_phantom_strikers",
            slot = EquipmentSlot.ARMS,
            archetype = VisualShapeArchetype.PHANTOM_RECON,
            recommendedSet = EquipmentSet.PHANTOM,
            displayName = "Phantom Striker Arms",
            geometrySummary = "Swept blade shoulder fins, slim dual pistons & precision talons",
        ),
        EquipmentVisualVariant(
            id = "arms_sentinel_gyro",
            slot = EquipmentSlot.ARMS,
            archetype = VisualShapeArchetype.SENTINEL_GYRO,
            recommendedSet = EquipmentSet.SENTINEL,
            displayName = "Sentinel Stabilizer Arms",
            geometrySummary = "Domed shoulder caps, double-ringed elbows & diagnostic bracers",
        ),

        // LEGS (4 distinct thigh, knee & lower leg silhouettes)
        EquipmentVisualVariant(
            id = "legs_vanguard_strider",
            slot = EquipmentSlot.LEGS,
            archetype = VisualShapeArchetype.VANGUARD_INDUSTRIAL,
            recommendedSet = EquipmentSet.VANGUARD,
            displayName = "Vanguard Strider Greaves",
            geometrySummary = "Faceted thigh shields, rotary knee drums & front shin plates",
        ),
        EquipmentVisualVariant(
            id = "legs_aegis_pillars",
            slot = EquipmentSlot.LEGS,
            archetype = VisualShapeArchetype.AEGIS_SIEGE,
            recommendedSet = EquipmentSet.AEGIS,
            displayName = "Aegis Pillar Greaves",
            geometrySummary = "Wide-flanged thigh skirts, heavy wedge knee rams & side shin plates",
        ),
        EquipmentVisualVariant(
            id = "legs_phantom_actuators",
            slot = EquipmentSlot.LEGS,
            archetype = VisualShapeArchetype.PHANTOM_RECON,
            recommendedSet = EquipmentSet.PHANTOM,
            displayName = "Phantom Sprint Struts",
            geometrySummary = "Cutaway thighs exposing pistons, blade knee fins & slim calves",
        ),
        EquipmentVisualVariant(
            id = "legs_sentinel_gyro",
            slot = EquipmentSlot.LEGS,
            archetype = VisualShapeArchetype.SENTINEL_GYRO,
            recommendedSet = EquipmentSet.SENTINEL,
            displayName = "Sentinel Gyro Legs",
            geometrySummary = "Chevron thigh armor, ringed knee gimbals & twin rear shock struts",
        ),

        // FEET (4 distinct foot silhouettes, sole thickness & tread patterns)
        EquipmentVisualVariant(
            id = "feet_vanguard_stompers",
            slot = EquipmentSlot.FEET,
            archetype = VisualShapeArchetype.VANGUARD_INDUSTRIAL,
            recommendedSet = EquipmentSet.VANGUARD,
            displayName = "Vanguard Tread Stompers",
            geometrySummary = "Balanced armored foot, visible thick sole & dual toe claw guard",
        ),
        EquipmentVisualVariant(
            id = "feet_aegis_anchors",
            slot = EquipmentSlot.FEET,
            archetype = VisualShapeArchetype.AEGIS_SIEGE,
            recommendedSet = EquipmentSet.AEGIS,
            displayName = "Aegis Siege Anchors",
            geometrySummary = "Extra-wide flared dual sole, heavy dozer cleats & rear heel anchors",
        ),
        EquipmentVisualVariant(
            id = "feet_phantom_talons",
            slot = EquipmentSlot.FEET,
            archetype = VisualShapeArchetype.PHANTOM_RECON,
            recommendedSet = EquipmentSet.PHANTOM,
            displayName = "Phantom Talon Skids",
            geometrySummary = "Tapered agile profile, split dual toe talons & swept heel spur",
        ),
        EquipmentVisualVariant(
            id = "feet_sentinel_tripads",
            slot = EquipmentSlot.FEET,
            archetype = VisualShapeArchetype.SENTINEL_GYRO,
            recommendedSet = EquipmentSet.SENTINEL,
            displayName = "Sentinel Tri-Pad Feet",
            geometrySummary = "Wide tri-lobe contact pad with lateral outriggers & notched treads",
        ),
    )

    private val byId = allVariants.associateBy { it.id }

    fun variantsForSlot(slot: EquipmentSlot): List<EquipmentVisualVariant> =
        allVariants.filter { it.slot == slot }

    fun findById(id: String): EquipmentVisualVariant? = byId[id]

    fun defaultVariantFor(slot: EquipmentSlot, set: EquipmentSet = EquipmentSet.VANGUARD): EquipmentVisualVariant =
        allVariants.firstOrNull { it.slot == slot && it.recommendedSet == set }
            ?: variantsForSlot(slot).first()
}

/**
 * Concrete individual equipment instance stored in inventory and equippable into its slot.
 */
data class EquipmentInstance(
    val id: String,
    val slot: EquipmentSlot,
    val rarity: EquipmentRarity,
    val level: Int,
    val set: EquipmentSet,
    val visualVariantId: String,
    val isLocked: Boolean = false,
    val createdAtEpochMs: Long = 1_700_000_000_000L,
    val customName: String? = null,
) {
    val clampedLevel: Int
        get() = level.coerceIn(1, rarity.maxLevel)

    val isMaxLevel: Boolean
        get() = clampedLevel >= rarity.maxLevel

    val visualVariant: EquipmentVisualVariant
        get() = EquipmentVisualCatalog.findById(visualVariantId)
            ?.takeIf { it.slot == slot }
            ?: EquipmentVisualCatalog.defaultVariantFor(slot, set)

    val displayTitle: String
        get() = customName ?: "${set.displayName} ${visualVariant.displayName}"
}

/**
 * Non-equipment RHD inventory categories (accessible free of charge).
 */
enum class InventoryCategory(val displayName: String, val shortLabel: String) {
    EQUIPMENT("Equipment", "GEAR"),
    UPGRADE_MATERIALS("Upgrade Materials", "MATS"),
    RESOURCES("Resources", "RES"),
    CONSUMABLES("Consumables", "CONS"),
    COLLECTIBLES("Collectibles", "COLL"),
}

data class AuxiliaryInventoryItem(
    val id: String,
    val category: InventoryCategory,
    val name: String,
    val description: String,
    val rarity: EquipmentRarity,
    val quantity: Int,
)

enum class InventorySortOption(val displayName: String) {
    RARITY_DESC("Rarity"),
    LEVEL_DESC("Level"),
    NAME_ASC("Name"),
    NEWEST_DESC("Newest"),
}

data class InventoryFilter(
    val searchQuery: String = "",
    val slot: EquipmentSlot? = null,
    val rarity: EquipmentRarity? = null,
    val set: EquipmentSet? = null,
    val equippedOnly: Boolean = false,
    val lockedOnly: Boolean = false,
    val upgradeReadyOnly: Boolean = false,
)

/**
 * Active five-slot equipment snapshot passed cleanly to both Hangar Preview and Sandbox WorldRenderer.
 */
data class EquippedEquipmentSnapshot(
    val helmet: EquipmentInstance?,
    val core: EquipmentInstance?,
    val arms: EquipmentInstance?,
    val legs: EquipmentInstance?,
    val feet: EquipmentInstance?,
) {
    fun bySlot(slot: EquipmentSlot): EquipmentInstance? = when (slot) {
        EquipmentSlot.HELMET -> helmet
        EquipmentSlot.CORE -> core
        EquipmentSlot.ARMS -> arms
        EquipmentSlot.LEGS -> legs
        EquipmentSlot.FEET -> feet
    }

    fun toSlotMap(): Map<EquipmentSlot, EquipmentInstance?> = mapOf(
        EquipmentSlot.HELMET to helmet,
        EquipmentSlot.CORE to core,
        EquipmentSlot.ARMS to arms,
        EquipmentSlot.LEGS to legs,
        EquipmentSlot.FEET to feet,
    )

    fun withReplacedSlot(item: EquipmentInstance? , slot: EquipmentSlot = item?.slot ?: EquipmentSlot.HELMET): EquippedEquipmentSnapshot = when (slot) {
        EquipmentSlot.HELMET -> copy(helmet = item)
        EquipmentSlot.CORE -> copy(core = item)
        EquipmentSlot.ARMS -> copy(arms = item)
        EquipmentSlot.LEGS -> copy(legs = item)
        EquipmentSlot.FEET -> copy(feet = item)
    }

    val equippedCount: Int
        get() = listOfNotNull(helmet, core, arms, legs, feet).size


    companion object {
        fun defaultVanguard(): EquippedEquipmentSnapshot = EquippedEquipmentSnapshot(
            helmet = EquipmentInstance(
                id = "starter_helmet_vanguard",
                slot = EquipmentSlot.HELMET,
                rarity = EquipmentRarity.COMMON,
                level = 1,
                set = EquipmentSet.VANGUARD,
                visualVariantId = "helm_vanguard_rollcage",
                isLocked = false,
                createdAtEpochMs = 1_700_000_000_001L,
            ),
            core = EquipmentInstance(
                id = "starter_core_vanguard",
                slot = EquipmentSlot.CORE,
                rarity = EquipmentRarity.COMMON,
                level = 1,
                set = EquipmentSet.VANGUARD,
                visualVariantId = "core_vanguard_hull",
                isLocked = false,
                createdAtEpochMs = 1_700_000_000_002L,
            ),
            arms = EquipmentInstance(
                id = "starter_arms_vanguard",
                slot = EquipmentSlot.ARMS,
                rarity = EquipmentRarity.COMMON,
                level = 1,
                set = EquipmentSet.VANGUARD,
                visualVariantId = "arms_vanguard_rig",
                isLocked = false,
                createdAtEpochMs = 1_700_000_000_003L,
            ),
            legs = EquipmentInstance(
                id = "starter_legs_vanguard",
                slot = EquipmentSlot.LEGS,
                rarity = EquipmentRarity.COMMON,
                level = 1,
                set = EquipmentSet.VANGUARD,
                visualVariantId = "legs_vanguard_strider",
                isLocked = false,
                createdAtEpochMs = 1_700_000_000_004L,
            ),
            feet = EquipmentInstance(
                id = "starter_feet_vanguard",
                slot = EquipmentSlot.FEET,
                rarity = EquipmentRarity.COMMON,
                level = 1,
                set = EquipmentSet.VANGUARD,
                visualVariantId = "feet_vanguard_stompers",
                isLocked = false,
                createdAtEpochMs = 1_700_000_000_005L,
            ),
        )
    }
}
