package com.example.game.cosmetic

import com.example.game.equipment.EquipmentRarity

/**
 * Distinct structural silhouette modifiers layered onto the procedural 3D mech rig
 * while preserving equipment slot shapes and gameplay hitboxes.
 */
enum class CosmeticSilhouette(val shortCode: String, val displayName: String) {
    LOADER_STANDARD("LDR", "Loader Rig"),
    BULL_BASTION("BST", "Bull Bastion"),
    VALKYRIE_SWEEP("VLK", "Valkyrie Sweep"),
    TITAN_CITADEL("TTN", "Titan Citadel"),
    STRIDER_RECON("STR", "Strider Recon"),
    ORBITAL_DOME("ORB", "Orbital Dome"),
    EXCAVATOR_RIG("EXC", "Excavator Rig"),
    ARTILLERY_FRAME("ART", "Artillery Frame"),
    SCARAB_SHELL("SCB", "Scarab Shell"),
    VANGUARD_CROWN("CRN", "Vanguard Crown"),
}

/**
 * Distinct secondary armor plating, louver, rib, and panel-seam layouts.
 */
enum class CosmeticPanelLayout(val shortCode: String, val displayName: String) {
    STANDARD_UTILITY("STD", "Utility Louver"),
    CHEVRON_REACTIVE("CHV", "Chevron Reactive"),
    SLATTED_HEAVY("SLT", "Slatted Heavy"),
    AERO_STREAMLINE("AER", "Aero Streamline"),
    HEX_MODULAR("HEX", "Hex Modular"),
    CAGED_EXPEDITION("CGE", "Caged Expedition"),
}

/**
 * Distinct surface material shading profiles modifying specular response, diffuse contrast,
 * ambient occlusion depth, and seam definition in [com.example.game.character.CharacterArtwork].
 */
enum class CosmeticSurfaceMaterial(
    val shortCode: String,
    val displayName: String,
    val diffuseContrast: Float,
    val specularBoost: Float,
    val coolShadeScale: Float,
    val metallicTint: Float,
    val edgeStrength: Float,
) {
    PAINTED_INDUSTRIAL("PNT", "Painted Enamel", 1.00f, 0.16f, 0.30f, 0.04f, 1.00f),
    MATTE_COMPOSITE("MAT", "Matte Composite", 0.88f, 0.05f, 0.24f, 0.00f, 0.82f),
    BRUSHED_TITANIUM("TIT", "Brushed Titanium", 1.08f, 0.32f, 0.36f, 0.20f, 1.12f),
    WEATHED_CERAMIC("CER", "Weathered Ceramic", 0.94f, 0.10f, 0.22f, 0.02f, 1.18f),
    ANODIZED_ALLOY("ANO", "Anodized Alloy", 1.12f, 0.28f, 0.34f, 0.16f, 1.08f),
    CARBON_FORGED("CRB", "Forged Carbon", 1.06f, 0.24f, 0.40f, 0.12f, 1.24f),
}

/**
 * Cohesive industrial color palette for one cosmetic mech finish.
 */
data class MechCosmeticPalette(
    val primary: Int,
    val highlight: Int,
    val chassis: Int,
    val panel: Int,
    val metal: Int,
    val accent: Int,
) {
    val chassisDark: Int get() = darken(chassis, 0.68f)
    val metalBright: Int get() = lighten(metal, 0.18f)
    val metalDark: Int get() = darken(metal, 0.66f)
    val primaryWear: Int get() = darken(primary, 0.78f)

    companion object {
        fun of(
            primary: String,
            highlight: String,
            chassis: String,
            panel: String,
            metal: String,
            accent: String,
        ): MechCosmeticPalette = MechCosmeticPalette(
            primary = parseHex(primary),
            highlight = parseHex(highlight),
            chassis = parseHex(chassis),
            panel = parseHex(panel),
            metal = parseHex(metal),
            accent = parseHex(accent),
        )

        /**
         * Pure-JVM safe `#RRGGBB` parser (avoids null/unmocked Android Color stubs in unit tests).
         */
        private fun parseHex(hex: String): Int {
            val clean = hex.removePrefix("#")
            val rgb = clean.toLong(16).toInt()
            return (0xFF shl 24) or rgb
        }

        private fun darken(color: Int, factor: Float): Int {
            val r = (((color ushr 16) and 0xFF) * factor).toInt().coerceIn(0, 255)
            val g = (((color ushr 8) and 0xFF) * factor).toInt().coerceIn(0, 255)
            val b = ((color and 0xFF) * factor).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
        }

        private fun lighten(color: Int, amount: Float): Int {
            val r = ((color ushr 16) and 0xFF)
            val g = ((color ushr 8) and 0xFF)
            val b = (color and 0xFF)
            val nr = (r + (255 - r) * amount).toInt().coerceIn(0, 255)
            val ng = (g + (255 - g) * amount).toInt().coerceIn(0, 255)
            val nb = (b + (255 - b) * amount).toInt().coerceIn(0, 255)
            return (0xFF shl 24) or (nr shl 16) or (ng shl 8) or nb
        }
    }
}

/**
 * One original cosmetic design entry in the RHD-3D customization gallery.
 * Every cosmetic is purely visual and 100% free to preview and equip.
 */
data class MechCosmeticDesign(
    val id: String,
    val index: Int,
    val code: String,
    val name: String,
    val rarity: EquipmentRarity,
    val silhouette: CosmeticSilhouette,
    val panelLayout: CosmeticPanelLayout,
    val material: CosmeticSurfaceMaterial,
    val palette: MechCosmeticPalette,
    val isDefault: Boolean = false,
)

/**
 * Authoritative catalog of 30 original industrial mech cosmetic designs.
 * Organized evenly across all 6 rarity tiers (5 designs per tier) with distinct silhouettes,
 * armor panel layouts, surface materials, and weathered Avatar/exo-loader inspired palettes.
 */
object MechCosmeticCatalog {
    const val DEFAULT_ID: String = "cos_01_desert_loader"

    val all: List<MechCosmeticDesign> = listOf(
        // ==================== COMMON (5) ====================
        MechCosmeticDesign(
            id = "cos_01_desert_loader",
            index = 1,
            code = "M-01",
            name = "Hazard Loader",
            rarity = EquipmentRarity.COMMON,
            silhouette = CosmeticSilhouette.LOADER_STANDARD,
            panelLayout = CosmeticPanelLayout.STANDARD_UTILITY,
            material = CosmeticSurfaceMaterial.PAINTED_INDUSTRIAL,
            palette = MechCosmeticPalette.of("#DF9E22", "#F0B83D", "#2B3037", "#3D444E", "#A8B2BC", "#FFA928"),
            isDefault = true,
        ),
        MechCosmeticDesign(
            id = "cos_02_dust_mule",
            index = 2,
            code = "M-02",
            name = "Dune Freighter",
            rarity = EquipmentRarity.COMMON,
            silhouette = CosmeticSilhouette.EXCAVATOR_RIG,
            panelLayout = CosmeticPanelLayout.CAGED_EXPEDITION,
            material = CosmeticSurfaceMaterial.WEATHED_CERAMIC,
            palette = MechCosmeticPalette.of("#B99B6B", "#D3B98E", "#332E29", "#51493F", "#9E9A90", "#E59D3C"),
        ),
        MechCosmeticDesign(
            id = "cos_03_depot_olive",
            index = 3,
            code = "M-03",
            name = "Depot Quartermaster",
            rarity = EquipmentRarity.COMMON,
            silhouette = CosmeticSilhouette.BULL_BASTION,
            panelLayout = CosmeticPanelLayout.SLATTED_HEAVY,
            material = CosmeticSurfaceMaterial.MATTE_COMPOSITE,
            palette = MechCosmeticPalette.of("#626E4B", "#7E8C62", "#282C26", "#3E4539", "#8E948C", "#D9A441"),
        ),
        MechCosmeticDesign(
            id = "cos_04_concrete_yard",
            index = 4,
            code = "M-04",
            name = "Yard Utility",
            rarity = EquipmentRarity.COMMON,
            silhouette = CosmeticSilhouette.ORBITAL_DOME,
            panelLayout = CosmeticPanelLayout.HEX_MODULAR,
            material = CosmeticSurfaceMaterial.WEATHED_CERAMIC,
            palette = MechCosmeticPalette.of("#8F9599", "#AEB5BA", "#2B3034", "#495057", "#BFC6CC", "#47C7BE"),
        ),
        MechCosmeticDesign(
            id = "cos_05_rust_foundry",
            index = 5,
            code = "M-05",
            name = "Foundry Hauler",
            rarity = EquipmentRarity.COMMON,
            silhouette = CosmeticSilhouette.SCARAB_SHELL,
            panelLayout = CosmeticPanelLayout.CHEVRON_REACTIVE,
            material = CosmeticSurfaceMaterial.PAINTED_INDUSTRIAL,
            palette = MechCosmeticPalette.of("#9F5936", "#C2754A", "#2C2523", "#4A3A34", "#9BA0A6", "#F2A63B"),
        ),

        // ==================== UNCOMMON (5) ====================
        MechCosmeticDesign(
            id = "cos_06_canyon_survey",
            index = 6,
            code = "M-06",
            name = "Canyon Surveyor",
            rarity = EquipmentRarity.UNCOMMON,
            silhouette = CosmeticSilhouette.EXCAVATOR_RIG,
            panelLayout = CosmeticPanelLayout.CHEVRON_REACTIVE,
            material = CosmeticSurfaceMaterial.PAINTED_INDUSTRIAL,
            palette = MechCosmeticPalette.of("#C96A2D", "#E38A4C", "#2A2B2E", "#4A4540", "#B0B6BC", "#5CD6C8"),
        ),
        MechCosmeticDesign(
            id = "cos_07_moss_ranger",
            index = 7,
            code = "M-07",
            name = "Timberline Ranger",
            rarity = EquipmentRarity.UNCOMMON,
            silhouette = CosmeticSilhouette.STRIDER_RECON,
            panelLayout = CosmeticPanelLayout.AERO_STREAMLINE,
            material = CosmeticSurfaceMaterial.MATTE_COMPOSITE,
            palette = MechCosmeticPalette.of("#4A6B53", "#678B70", "#222B26", "#35443B", "#98A49E", "#6EE7B7"),
        ),
        MechCosmeticDesign(
            id = "cos_08_tundra_cargo",
            index = 8,
            code = "M-08",
            name = "Tundra Lifter",
            rarity = EquipmentRarity.UNCOMMON,
            silhouette = CosmeticSilhouette.BULL_BASTION,
            panelLayout = CosmeticPanelLayout.CAGED_EXPEDITION,
            material = CosmeticSurfaceMaterial.WEATHED_CERAMIC,
            palette = MechCosmeticPalette.of("#C8CFD4", "#E2E7EB", "#2E3640", "#54606D", "#9AA8B5", "#E88A2E"),
        ),
        MechCosmeticDesign(
            id = "cos_09_slate_scout",
            index = 9,
            code = "M-09",
            name = "Basin Scout",
            rarity = EquipmentRarity.UNCOMMON,
            silhouette = CosmeticSilhouette.VALKYRIE_SWEEP,
            panelLayout = CosmeticPanelLayout.STANDARD_UTILITY,
            material = CosmeticSurfaceMaterial.MATTE_COMPOSITE,
            palette = MechCosmeticPalette.of("#526373", "#708599", "#222930", "#384654", "#A4B2BF", "#4FD1C5"),
        ),
        MechCosmeticDesign(
            id = "cos_10_khakis_pioneer",
            index = 10,
            code = "M-10",
            name = "Frontier Pioneer",
            rarity = EquipmentRarity.UNCOMMON,
            silhouette = CosmeticSilhouette.ARTILLERY_FRAME,
            panelLayout = CosmeticPanelLayout.SLATTED_HEAVY,
            material = CosmeticSurfaceMaterial.WEATHED_CERAMIC,
            palette = MechCosmeticPalette.of("#8F7C4D", "#B09B64", "#2B2822", "#474136", "#A6A39B", "#65D89B"),
        ),

        // ==================== RARE (5) ====================
        MechCosmeticDesign(
            id = "cos_11_rescue_beacon",
            index = 11,
            code = "M-11",
            name = "Rescue Beacon",
            rarity = EquipmentRarity.RARE,
            silhouette = CosmeticSilhouette.ORBITAL_DOME,
            panelLayout = CosmeticPanelLayout.CAGED_EXPEDITION,
            material = CosmeticSurfaceMaterial.PAINTED_INDUSTRIAL,
            palette = MechCosmeticPalette.of("#D64B28", "#EC6D4B", "#262B31", "#DCE1E6", "#AEB7BF", "#4CE4F2"),
        ),
        MechCosmeticDesign(
            id = "cos_12_cobalt_marine",
            index = 12,
            code = "M-12",
            name = "Harbor Enforcer",
            rarity = EquipmentRarity.RARE,
            silhouette = CosmeticSilhouette.TITAN_CITADEL,
            panelLayout = CosmeticPanelLayout.SLATTED_HEAVY,
            material = CosmeticSurfaceMaterial.ANODIZED_ALLOY,
            palette = MechCosmeticPalette.of("#2F5E8E", "#4A80B5", "#1E2630", "#334354", "#B6C2CE", "#55D9FF"),
        ),
        MechCosmeticDesign(
            id = "cos_13_teal_hydro",
            index = 13,
            code = "M-13",
            name = "Hydro Dredger",
            rarity = EquipmentRarity.RARE,
            silhouette = CosmeticSilhouette.SCARAB_SHELL,
            panelLayout = CosmeticPanelLayout.HEX_MODULAR,
            material = CosmeticSurfaceMaterial.BRUSHED_TITANIUM,
            palette = MechCosmeticPalette.of("#2D7A7E", "#4A9FA3", "#1F2A2D", "#344A4F", "#B8C4C8", "#F4B43A"),
        ),
        MechCosmeticDesign(
            id = "cos_14_glacier_ops",
            index = 14,
            code = "M-14",
            name = "Glacier Recon",
            rarity = EquipmentRarity.RARE,
            silhouette = CosmeticSilhouette.STRIDER_RECON,
            panelLayout = CosmeticPanelLayout.CHEVRON_REACTIVE,
            material = CosmeticSurfaceMaterial.WEATHED_CERAMIC,
            palette = MechCosmeticPalette.of("#D8E2EC", "#EEF3F8", "#2B3847", "#4D6278", "#9DB2C7", "#38BDF8"),
        ),
        MechCosmeticDesign(
            id = "cos_15_steel_hawk",
            index = 15,
            code = "M-15",
            name = "Raptor Interceptor",
            rarity = EquipmentRarity.RARE,
            silhouette = CosmeticSilhouette.VALKYRIE_SWEEP,
            panelLayout = CosmeticPanelLayout.AERO_STREAMLINE,
            material = CosmeticSurfaceMaterial.BRUSHED_TITANIUM,
            palette = MechCosmeticPalette.of("#788696", "#9AAAB8", "#22272E", "#3B4450", "#CBD5DF", "#38D9F5"),
        ),

        // ==================== EPIC (5) ====================
        MechCosmeticDesign(
            id = "cos_16_iron_copper",
            index = 16,
            code = "M-16",
            name = "Forge Copperhead",
            rarity = EquipmentRarity.EPIC,
            silhouette = CosmeticSilhouette.ARTILLERY_FRAME,
            panelLayout = CosmeticPanelLayout.HEX_MODULAR,
            material = CosmeticSurfaceMaterial.ANODIZED_ALLOY,
            palette = MechCosmeticPalette.of("#A86036", "#CA7D4E", "#242122", "#3E3839", "#C5B09D", "#58E0D6"),
        ),
        MechCosmeticDesign(
            id = "cos_17_night_ops",
            index = 17,
            code = "M-17",
            name = "Nightstalker Carbon",
            rarity = EquipmentRarity.EPIC,
            silhouette = CosmeticSilhouette.STRIDER_RECON,
            panelLayout = CosmeticPanelLayout.AERO_STREAMLINE,
            material = CosmeticSurfaceMaterial.CARBON_FORGED,
            palette = MechCosmeticPalette.of("#2E3440", "#454E5E", "#181C23", "#2A303B", "#8894A4", "#A855F7"),
        ),
        MechCosmeticDesign(
            id = "cos_18_hazard_bastion",
            index = 18,
            code = "M-18",
            name = "Quarantine Bastion",
            rarity = EquipmentRarity.EPIC,
            silhouette = CosmeticSilhouette.TITAN_CITADEL,
            panelLayout = CosmeticPanelLayout.CHEVRON_REACTIVE,
            material = CosmeticSurfaceMaterial.PAINTED_INDUSTRIAL,
            palette = MechCosmeticPalette.of("#E0A81E", "#F5C642", "#1E2024", "#2E333A", "#AEB6BE", "#C084FC"),
        ),
        MechCosmeticDesign(
            id = "cos_19_indigo_vanguard",
            index = 19,
            code = "M-19",
            name = "Aegis Indigo",
            rarity = EquipmentRarity.EPIC,
            silhouette = CosmeticSilhouette.VANGUARD_CROWN,
            panelLayout = CosmeticPanelLayout.SLATTED_HEAVY,
            material = CosmeticSurfaceMaterial.ANODIZED_ALLOY,
            palette = MechCosmeticPalette.of("#434B7E", "#626BA6", "#1F2230", "#323752", "#B4BED0", "#C084FC"),
        ),
        MechCosmeticDesign(
            id = "cos_20_driller_prime",
            index = 20,
            code = "M-20",
            name = "Deepbore Rig",
            rarity = EquipmentRarity.EPIC,
            silhouette = CosmeticSilhouette.EXCAVATOR_RIG,
            panelLayout = CosmeticPanelLayout.CAGED_EXPEDITION,
            material = CosmeticSurfaceMaterial.BRUSHED_TITANIUM,
            palette = MechCosmeticPalette.of("#5A4A63", "#7A6685", "#221E26", "#3B3442", "#C2C9D1", "#EAB308"),
        ),

        // ==================== LEGENDARY (5) ====================
        MechCosmeticDesign(
            id = "cos_21_sunforged_titan",
            index = 21,
            code = "M-21",
            name = "Solaris Warden",
            rarity = EquipmentRarity.LEGENDARY,
            silhouette = CosmeticSilhouette.VANGUARD_CROWN,
            panelLayout = CosmeticPanelLayout.CHEVRON_REACTIVE,
            material = CosmeticSurfaceMaterial.BRUSHED_TITANIUM,
            palette = MechCosmeticPalette.of("#D69E2E", "#F2C357", "#23262B", "#D8DEE6", "#CDD6DF", "#47E6DC"),
        ),
        MechCosmeticDesign(
            id = "cos_22_crimson_bulldog",
            index = 22,
            code = "M-22",
            name = "Ironclad Redline",
            rarity = EquipmentRarity.LEGENDARY,
            silhouette = CosmeticSilhouette.BULL_BASTION,
            panelLayout = CosmeticPanelLayout.SLATTED_HEAVY,
            material = CosmeticSurfaceMaterial.ANODIZED_ALLOY,
            palette = MechCosmeticPalette.of("#A82C2E", "#CC4749", "#212124", "#3B3536", "#C0C6CC", "#F5B82E"),
        ),
        MechCosmeticDesign(
            id = "cos_23_brass_colossus",
            index = 23,
            code = "M-23",
            name = "Brass Colossus",
            rarity = EquipmentRarity.LEGENDARY,
            silhouette = CosmeticSilhouette.TITAN_CITADEL,
            panelLayout = CosmeticPanelLayout.HEX_MODULAR,
            material = CosmeticSurfaceMaterial.BRUSHED_TITANIUM,
            palette = MechCosmeticPalette.of("#B88E46", "#D8B066", "#25221E", "#423B31", "#D4C6AA", "#44D4D9"),
        ),
        MechCosmeticDesign(
            id = "cos_24_storm_valkyrie",
            index = 24,
            code = "M-24",
            name = "Storm Valkyrie",
            rarity = EquipmentRarity.LEGENDARY,
            silhouette = CosmeticSilhouette.VALKYRIE_SWEEP,
            panelLayout = CosmeticPanelLayout.AERO_STREAMLINE,
            material = CosmeticSurfaceMaterial.ANODIZED_ALLOY,
            palette = MechCosmeticPalette.of("#274C5E", "#3E7087", "#182229", "#C9D3DC", "#BCC7D2", "#F5A623"),
        ),
        MechCosmeticDesign(
            id = "cos_25_desert_command",
            index = 25,
            code = "M-25",
            name = "Dune Marshal",
            rarity = EquipmentRarity.LEGENDARY,
            silhouette = CosmeticSilhouette.SCARAB_SHELL,
            panelLayout = CosmeticPanelLayout.CAGED_EXPEDITION,
            material = CosmeticSurfaceMaterial.WEATHED_CERAMIC,
            palette = MechCosmeticPalette.of("#D6BA82", "#EBCE9A", "#26231F", "#473E34", "#C8B899", "#F5A623"),
        ),

        // ==================== MYTHIC (5) ====================
        MechCosmeticDesign(
            id = "cos_26_obsidian_sovereign",
            index = 26,
            code = "M-26",
            name = "Obsidian Sovereign",
            rarity = EquipmentRarity.MYTHIC,
            silhouette = CosmeticSilhouette.VANGUARD_CROWN,
            panelLayout = CosmeticPanelLayout.AERO_STREAMLINE,
            material = CosmeticSurfaceMaterial.CARBON_FORGED,
            palette = MechCosmeticPalette.of("#252830", "#3D424F", "#14161B", "#2F262B", "#C8B28E", "#FB7185"),
        ),
        MechCosmeticDesign(
            id = "cos_27_orbital_seraph",
            index = 27,
            code = "M-27",
            name = "Orbital Seraph",
            rarity = EquipmentRarity.MYTHIC,
            silhouette = CosmeticSilhouette.ORBITAL_DOME,
            panelLayout = CosmeticPanelLayout.HEX_MODULAR,
            material = CosmeticSurfaceMaterial.BRUSHED_TITANIUM,
            palette = MechCosmeticPalette.of("#E1E6EC", "#F4F7FA", "#232A34", "#364454", "#D0DAE4", "#FB7185"),
        ),
        MechCosmeticDesign(
            id = "cos_28_apex_railgun",
            index = 28,
            code = "M-28",
            name = "Apex Artillery",
            rarity = EquipmentRarity.MYTHIC,
            silhouette = CosmeticSilhouette.ARTILLERY_FRAME,
            panelLayout = CosmeticPanelLayout.CHEVRON_REACTIVE,
            material = CosmeticSurfaceMaterial.CARBON_FORGED,
            palette = MechCosmeticPalette.of("#8E2F3E", "#B54658", "#1A181D", "#302A33", "#CDD2DA", "#FBBF24"),
        ),
        MechCosmeticDesign(
            id = "cos_29_emerald_reactor",
            index = 29,
            code = "M-29",
            name = "Verdant Core",
            rarity = EquipmentRarity.MYTHIC,
            silhouette = CosmeticSilhouette.SCARAB_SHELL,
            panelLayout = CosmeticPanelLayout.HEX_MODULAR,
            material = CosmeticSurfaceMaterial.ANODIZED_ALLOY,
            palette = MechCosmeticPalette.of("#1F594F", "#328072", "#172021", "#283B3B", "#C4D1CE", "#5CE1C6"),
        ),
        MechCosmeticDesign(
            id = "cos_30_prototype_zero",
            index = 30,
            code = "M-30",
            name = "Prototype Zero",
            rarity = EquipmentRarity.MYTHIC,
            silhouette = CosmeticSilhouette.VALKYRIE_SWEEP,
            panelLayout = CosmeticPanelLayout.CAGED_EXPEDITION,
            material = CosmeticSurfaceMaterial.BRUSHED_TITANIUM,
            palette = MechCosmeticPalette.of("#C7CED6", "#E6ECF2", "#1A1D24", "#D97F24", "#DCE3EB", "#38E8FF"),
        ),
    )

    private val byId: Map<String, MechCosmeticDesign> = all.associateBy { it.id }

    val defaultDesign: MechCosmeticDesign = byId.getValue(DEFAULT_ID)

    fun findById(id: String?): MechCosmeticDesign? = id?.let { byId[it] }

    fun findOrDefault(id: String?): MechCosmeticDesign = findById(id) ?: defaultDesign
}
