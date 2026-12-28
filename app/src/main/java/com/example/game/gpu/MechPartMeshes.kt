package com.example.game.gpu

import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.character.MechLoadout
import com.example.game.cosmetic.CosmeticSilhouette
import com.example.game.cosmetic.MechCosmeticDesign
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.VisualShapeArchetype
import com.example.game.weapon.MechWeaponModel
import com.example.game.weapon.WeaponFeedStyle
import com.example.game.weapon.WeaponMuzzleStyle
import com.example.game.weapon.WeaponOpticStyle
import com.example.game.weapon.WeaponSilhouetteStyle
import com.example.game.weapon.WeaponStockStyle
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Generates cached, immutable indexed 3D triangle meshes across all 17 articulated [MechBone]s
 * for any [MechLoadout] (5 equipment slots + bare frame, 3 armor tiers, 3 arm attachments,
 * 30 weapons, and 30 cosmetic designs/materials).
 */
object MechPartMeshes {

    private val lock = Any()
    private val bundleCache = object : LinkedHashMap<String, MechMeshBundle>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MechMeshBundle>?): Boolean =
            size > 12
    }

    fun cacheKeyFor(loadout: MechLoadout): String {
        val eq = loadout.equipment
        fun slotKey(item: EquipmentInstance?): String = if (item == null) {
            "none"
        } else {
            "${item.visualVariantId}_${item.set.name}_${item.rarity.visualTier}"
        }
        return "${loadout.armorPlating.name}|${loadout.armAttachment.name}|${loadout.cosmeticId}|${loadout.weaponId}|" +
            "${slotKey(eq.helmet)}|${slotKey(eq.core)}|${slotKey(eq.arms)}|${slotKey(eq.legs)}|${slotKey(eq.feet)}"
    }

    fun getOrBuildBundle(loadout: MechLoadout): MechMeshBundle {
        val key = cacheKeyFor(loadout)
        synchronized(lock) {
            bundleCache[key]?.let { return it }
            val built = buildBundle(key, loadout)
            bundleCache[key] = built
            return built
        }
    }

    fun clearCache() {
        synchronized(lock) { bundleCache.clear() }
    }

    private fun buildBundle(key: String, loadout: MechLoadout): MechMeshBundle {
        val cosmetic = loadout.cosmeticDesign
        val palette = resolvePalette(cosmetic, loadout.weaponModel)
        val builders = Array(MechBone.COUNT) { idx ->
            BoneMeshBuilder(MechBone.entries[idx], palette)
        }
        val eq = loadout.equipment
        val armor = loadout.armorPlating

        buildPelvis(builders[MechBone.PELVIS.index], palette, armor, eq.core)
        buildTorso(builders[MechBone.TORSO.index], palette, armor, eq.core, cosmetic)
        buildBackpack(builders[MechBone.BACKPACK.index], palette, armor, eq.core, cosmetic)
        buildHelmet(builders[MechBone.HEAD.index], palette, armor, eq.helmet, cosmetic)

        buildThigh(builders[MechBone.L_THIGH.index], palette, armor, eq.legs, sideSign = -1f, cosmetic = cosmetic)
        buildThigh(builders[MechBone.R_THIGH.index], palette, armor, eq.legs, sideSign = 1f, cosmetic = cosmetic)
        buildShin(builders[MechBone.L_SHIN.index], palette, armor, eq.legs, sideSign = -1f, cosmetic = cosmetic)
        buildShin(builders[MechBone.R_SHIN.index], palette, armor, eq.legs, sideSign = 1f, cosmetic = cosmetic)
        buildFoot(builders[MechBone.L_FOOT.index], palette, armor, eq.feet, sideSign = -1f, cosmetic = cosmetic)
        buildFoot(builders[MechBone.R_FOOT.index], palette, armor, eq.feet, sideSign = 1f, cosmetic = cosmetic)

        buildShoulder(builders[MechBone.L_SHOULDER.index], palette, armor, eq.arms, sideSign = -1f, cosmetic = cosmetic)
        buildShoulder(builders[MechBone.R_SHOULDER.index], palette, armor, eq.arms, sideSign = 1f, cosmetic = cosmetic)
        buildUpperArm(builders[MechBone.L_UPPER_ARM.index], palette, armor, eq.arms, sideSign = -1f, cosmetic = cosmetic)
        buildUpperArm(builders[MechBone.R_UPPER_ARM.index], palette, armor, eq.arms, sideSign = 1f, cosmetic = cosmetic)
        buildLeftForearm(builders[MechBone.L_FOREARM.index], palette, armor, eq.arms, loadout.armAttachment, cosmetic = cosmetic)
        buildRightForearm(builders[MechBone.R_FOREARM.index], palette, armor, eq.arms, cosmetic = cosmetic)
        buildWeapon(builders[MechBone.WEAPON.index], palette, loadout.armAttachment, loadout.weaponModel)

        val meshes = Array(MechBone.COUNT) { idx -> builders[idx].build() }
        return MechMeshBundle(key = key, bones = meshes)
    }

    // -------------------------------------------------------------------------
    // Palette & Set Resolution
    // -------------------------------------------------------------------------
    private fun rgb(r: Int, g: Int, b: Int): Int =
        (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

    private fun resolvePalette(cosmetic: MechCosmeticDesign, weapon: MechWeaponModel): MechMaterialPalette {
        val wp = weapon.palette
        if (cosmetic.isDefault) {
            return MechMaterialPalette(
                primaryColor = rgb(166, 142, 108),      // Desaturated weathered olive-khaki desert tan
                highlightColor = rgb(188, 166, 130),    // Sun-worn upper bevel olive-tan
                accentColor = rgb(48, 224, 248),        // Crisp electric cyan micro-optics & vents
                chassisColor = rgb(56, 54, 49),         // Cooler dark charcoal-olive gunmetal armor
                chassisDarkColor = rgb(30, 30, 29),     // Deep joint frame / recessed vent housing
                panelColor = rgb(84, 80, 73),           // Tactical slate-gunmetal inset panels
                steelColor = rgb(124, 122, 114),        // Machined drum & axle steel
                steelBrightColor = rgb(168, 168, 160),  // Highlighted piston rods & rim flanges
                steelDarkColor = rgb(72, 70, 64),       // Aged dark gunmetal bearings
                rarityTrimColor = rgb(124, 122, 114),
                cosmeticSurface = cosmetic.material,
                weaponPrimary = wp.primary,
                weaponSecondary = wp.secondary,
                weaponMetal = wp.metal,
                weaponAccent = wp.accent,
                weaponGlow = wp.projectileGlow,
            )
        } else {
            val p = cosmetic.palette
            return MechMaterialPalette(
                primaryColor = p.primary,
                highlightColor = p.highlight,
                accentColor = p.accent,
                chassisColor = p.chassis,
                chassisDarkColor = p.chassisDark,
                panelColor = p.panel,
                steelColor = p.metal,
                steelBrightColor = p.metalBright,
                steelDarkColor = p.metalDark,
                rarityTrimColor = p.accent,
                cosmeticSurface = cosmetic.material,
                weaponPrimary = wp.primary,
                weaponSecondary = wp.secondary,
                weaponMetal = wp.metal,
                weaponAccent = wp.accent,
                weaponGlow = wp.projectileGlow,
            )
        }
    }

    private fun setPri(item: EquipmentInstance?, p: MechMaterialPalette, armor: ArmorPlating, cosmetic: MechCosmeticDesign): Int {
        if (item == null) return p.chassisDarkColor
        if (!cosmetic.isDefault) return p.primaryColor
        return when (item.set) {
            EquipmentSet.VANGUARD -> if (armor == ArmorPlating.JUGGERNAUT_SIEGE) rgb(162, 138, 106) else p.primaryColor
            EquipmentSet.AEGIS -> rgb(76, 84, 96)
            EquipmentSet.PHANTOM -> rgb(34, 48, 58)
            EquipmentSet.SENTINEL -> rgb(98, 118, 72)
        }
    }

    private fun setHi(item: EquipmentInstance?, p: MechMaterialPalette, cosmetic: MechCosmeticDesign): Int {
        if (item == null) return p.steelDarkColor
        if (!cosmetic.isDefault) return p.highlightColor
        return when (item.set) {
            EquipmentSet.VANGUARD -> p.highlightColor
            EquipmentSet.AEGIS -> rgb(148, 163, 184)
            EquipmentSet.PHANTOM -> rgb(52, 74, 88)
            EquipmentSet.SENTINEL -> rgb(126, 148, 92)
        }
    }

    private fun setAcc(item: EquipmentInstance?, p: MechMaterialPalette, cosmetic: MechCosmeticDesign): Int {
        if (item == null) return p.steelDarkColor
        if (!cosmetic.isDefault) return p.accentColor
        return when (item.set) {
            EquipmentSet.VANGUARD -> rgb(48, 224, 248)
            EquipmentSet.AEGIS -> rgb(232, 112, 36)
            EquipmentSet.PHANTOM -> rgb(56, 206, 248)
            EquipmentSet.SENTINEL -> rgb(52, 211, 153)
        }
    }

    private fun rarityTrim(item: EquipmentInstance?, p: MechMaterialPalette): Int {
        if (item == null) return p.steelDarkColor
        return when (item.rarity) {
            EquipmentRarity.COMMON -> p.steelDarkColor
            EquipmentRarity.UNCOMMON -> rgb(52, 211, 153)
            EquipmentRarity.RARE -> rgb(56, 189, 248)
            EquipmentRarity.EPIC -> rgb(168, 85, 247)
            EquipmentRarity.LEGENDARY -> rgb(245, 166, 35)
            EquipmentRarity.MYTHIC -> rgb(251, 113, 133)
        }
    }

    // -------------------------------------------------------------------------
    // PELVIS & WAIST GIMBAL (MechBone.PELVIS, origin at hip center)
    // -------------------------------------------------------------------------
    private fun buildPelvis(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        coreItem: EquipmentInstance?,
    ) {
        val coreArch = coreItem?.visualVariant?.archetype
        val wide = if (coreArch == VisualShapeArchetype.AEGIS_SIEGE) 1.12f else 1.0f

        // Twin heavy machined horizontal hip axle + exposed concentric bearing rings
        b.addSmoothCylinder(
            -0.215f, 0f, -0.028f,
            0.215f, 0f, -0.028f,
            0.056f, 0.056f,
            p.chassisDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 22, ao = 0.88f,
        )
        for (s in -1..1 step 2) {
            b.addSmoothCylinder(
                s * 0.118f, 0f, -0.028f,
                s * 0.148f, 0f, -0.028f,
                0.072f, 0.072f,
                p.steelColor, MechPbrMaterial.EXPOSED_STEEL, segments = 22, ao = 0.96f,
            )
            b.addSmoothCylinder(
                s * 0.146f, 0f, -0.028f,
                s * 0.168f, 0f, -0.028f,
                0.052f, 0.052f,
                p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 20, ao = 0.88f,
            )
        }

        // Core armored tactical pelvis block (dark gunmetal, tapering downward cleanly)
        b.addChamferedPrism(
            0f, 0f, 0.024f,
            0.118f * wide, 0.112f * wide,
            0.152f * wide, 0.128f * wide,
            0.162f,
            p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.90f,
            chamferFrac = 0.30f, bevelSegs = 4, cornerSegs = 4,
        )
        if (coreArch != null) {
            // Sculpted central vertical codpiece prow with stepped steel trim ribs
            b.withLocalTransform(tx = 0f, ty = 0.114f * wide, tz = -0.008f, pitchDeg = -10f) {
                b.addChamferedPrism(
                    0f, 0f, 0f,
                    0.048f, 0.036f, 0.068f, 0.042f, 0.172f,
                    p.panelColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.98f,
                    chamferFrac = 0.34f, bevelSegs = 4, cornerSegs = 3,
                )
                b.addChamferedPrism(
                    0f, 0.034f, 0.012f,
                    0.024f, 0.012f, 0.038f, 0.014f, 0.118f,
                    p.steelColor, MechPbrMaterial.EXPOSED_STEEL, ao = 1.02f,
                    chamferFrac = 0.30f,
                )
                b.addChamferedPrism(
                    0f, 0.042f, -0.038f,
                    0.018f, 0.008f, 0.022f, 0.008f, 0.028f,
                    p.chassisDarkColor, MechPbrMaterial.RUBBER_GASKET, ao = 0.72f,
                )
            }
            // Angled tan-accented upper waist belt girdle flanking the codpiece
            for (s in -1..1 step 2) {
                b.withLocalTransform(
                    tx = s * 0.128f * wide, ty = 0.025f, tz = 0.088f,
                    pitchDeg = -8f, rollDeg = s * 14f, yawDeg = -s * 12f,
                ) {
                    b.addChamferedPrism(
                        0f, 0f, 0f,
                        0.056f, 0.112f, 0.048f, 0.102f, 0.058f,
                        p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.98f,
                        chamferFrac = 0.32f, bevelSegs = 3, cornerSegs = 3,
                    )
                    b.addChamferedPrism(
                        s * 0.018f, 0.025f, 0.024f,
                        0.034f, 0.078f, 0.028f, 0.068f, 0.016f,
                        p.panelColor, MechPbrMaterial.EXPOSED_STEEL, ao = 1.01f,
                    )
                }
            }
            // Rear sculpted gunmetal buttock armor fairing
            b.addChamferedPrism(
                0f, -0.108f * wide, 0.022f,
                0.092f * wide, 0.038f, 0.118f * wide, 0.044f, 0.126f,
                p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.90f,
                chamferFrac = 0.32f,
            )
        }
        // Tapered mechanical gunmetal waist core + flexible rubber bellows connecting Pelvis -> Torso
        b.addCorrugatedBellows(
            0f, 0f, 0.092f,
            0f, 0f, 0.270f,
            radius = 0.118f + armor.massFactor * 0.010f,
            ribs = 3, ao = 0.80f, segments = 24,
        )
        // Sturdy sculpted waist armor belt collar with prominent diagonal hydraulic struts
        b.addChamferedPrism(
            0f, 0.010f, 0.148f,
            0.142f, 0.112f, 0.136f, 0.106f, 0.056f,
            p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.94f,
            chamferFrac = 0.34f, bevelSegs = 3, cornerSegs = 3,
        )
        for (s in -1..1 step 2) {
            b.addSmoothCylinder(
                s * 0.112f, 0.056f, 0.088f,
                s * 0.132f, 0.044f, 0.268f,
                0.020f, 0.017f,
                p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 16, ao = 0.98f,
            )
        }
    }

    // -------------------------------------------------------------------------
    // TORSO / CORE CHASSIS (MechBone.TORSO, origin at chest center)
    // -------------------------------------------------------------------------
    private fun buildTorso(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        coreItem: EquipmentInstance?,
        cosmetic: MechCosmeticDesign,
    ) {
        val arch = coreItem?.visualVariant?.archetype
        val pri = setPri(coreItem, p, armor, cosmetic)
        val hi = setHi(coreItem, p, cosmetic)
        val acc = setAcc(coreItem, p, cosmetic)
        val tier = coreItem?.rarity?.visualTier ?: 0
        val rareCol = rarityTrim(coreItem, p)
        val massW = armor.massFactor * 0.032f

        // Lower waist-dock composite ring so waist bellows embed cleanly regardless of lean
        b.addSmoothCylinder(
            0f, 0f, -0.24f,
            0f, 0f, -0.11f,
            0.136f + massW * 0.5f, 0.175f + massW,
            p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 22, ao = 0.88f,
        )

        // Internal shoulder crossbar axle connecting left & right shoulder sockets
        val shHalfW = 0.302f + massW * 0.7f + when (arch) {
            null -> -0.024f
            VisualShapeArchetype.AEGIS_SIEGE -> 0.032f
            VisualShapeArchetype.PHANTOM_RECON -> -0.012f
            VisualShapeArchetype.SENTINEL_GYRO -> 0.010f
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> 0f
        }
        b.addSmoothCylinder(
            -shHalfW, 0f, -0.010f,
            shHalfW, 0f, -0.010f,
            0.052f, 0.052f,
            p.steelColor, MechPbrMaterial.EXPOSED_STEEL, segments = 20, ao = 0.94f,
        )

        // Variant-specific 3D sculptural core hull
        when (arch) {
            null -> {
                // Exposed spine column + dual hydraulic pistons + bare central reactor frame
                b.addSmoothCylinder(
                    0f, -0.025f, -0.18f,
                    0f, -0.015f, 0.13f,
                    0.072f, 0.068f,
                    p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 20, ao = 0.90f,
                )
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.095f, 0.035f, -0.15f,
                        s * 0.115f, 0.025f, 0.11f,
                        0.022f, 0.018f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 16, ao = 1.0f,
                    )
                }
                b.addChamferedPrism(
                    0f, 0.045f, 0.02f,
                    0.125f, 0.072f, 0.115f, 0.066f, 0.175f,
                    p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.94f,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                val hw = 0.276f + massW
                val hd = 0.162f + massW * 0.45f
                // Broad muscular V-tapered dark gunmetal ribcage & inner chassis tub
                b.addChamferedPrism(
                    0f, -0.012f, -0.012f,
                    0.172f + massW * 0.6f, 0.128f, hw * 0.96f, hd * 0.92f, 0.318f,
                    p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.88f,
                    chamferFrac = 0.24f, bevelSegs = 4, cornerSegs = 4,
                )
                // Layered V-chevron armored gunmetal abdomen plates bridging chest -> belt solidly
                for (rIdx in 0..3) {
                    val rz = -0.192f + rIdx * 0.042f
                    val rw = 0.144f + rIdx * 0.020f
                    val rd = 0.122f + rIdx * 0.013f
                    b.addChamferedPrism(
                        0f, 0.030f + rIdx * 0.012f, rz,
                        rw * 0.90f, rd * 0.90f, rw, rd, 0.038f,
                        if (rIdx % 2 == 0) p.panelColor else p.chassisColor,
                        MechPbrMaterial.EXPOSED_STEEL, ao = 0.86f + rIdx * 0.04f,
                        chamferFrac = 0.24f, topSlopeDzPerY = -0.14f,
                    )
                }
                // Exposed chunky twin diagonal hydraulic abdominal struts
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.132f, 0.062f, -0.215f,
                        s * 0.194f, 0.076f, -0.034f,
                        0.024f, 0.020f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 16, ao = 0.98f,
                    )
                    // Lower angled dark gunmetal flank ribs bridging sternum -> side torso
                    b.withLocalTransform(tx = s * 0.142f, ty = 0.088f, tz = -0.088f, rollDeg = -s * 24f, yawDeg = -s * 22f) {
                        b.addChamferedPrism(
                            0f, 0f, 0f,
                            0.048f, 0.042f, 0.062f, 0.048f, 0.122f,
                            p.panelColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.90f,
                            chamferFrac = 0.24f,
                        )
                    }
                }

                // Unified sculpted olive-tan central sternum armor shield (sharp faceted industrial beak)
                b.withLocalTransform(tx = 0f, ty = 0.124f, tz = 0.038f, pitchDeg = -13f) {
                    b.addChamferedPrism(
                        0f, 0f, 0f,
                        0.062f, 0.048f, 0.128f + massW * 0.35f, 0.070f, 0.244f,
                        pri, MechPbrMaterial.PAINTED_METAL, ao = 1.03f,
                        chamferFrac = 0.22f, topSlopeDzPerY = -0.28f,
                        bevelSegs = 4, cornerSegs = 4,
                    )
                    // Sharp sun-lit upper bevel breastplate crown plane
                    b.addChamferedPrism(
                        0f, 0.022f, 0.074f,
                        0.094f, 0.032f, 0.112f, 0.026f, 0.086f,
                        hi, MechPbrMaterial.PAINTED_METAL, ao = 1.05f,
                        chamferFrac = 0.22f, bevelSegs = 3, cornerSegs = 3,
                    )
                    // Subtle dark recessed sternum scoop frame + razor-thin cyan micro-slit
                    b.addChamferedPrism(
                        0f, 0.056f, -0.022f,
                        0.042f, 0.015f, 0.050f, 0.018f, 0.094f,
                        p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.58f,
                        chamferFrac = 0.20f,
                    )
                    b.addChamferedPrism(
                        0f, 0.074f, -0.002f,
                        0.026f, 0.007f, 0.028f, 0.007f, 0.005f,
                        acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.08f,
                    )
                    // Machined dark steel vent grille louver below cyan slit
                    b.addChamferedPrism(
                        0f, 0.070f, -0.040f,
                        0.024f, 0.009f, 0.028f, 0.008f, 0.042f,
                        p.panelColor, MechPbrMaterial.EXPOSED_STEEL, ao = 0.94f,
                    )
                }

                // Tight swept faceted pectoral armor plates + razor-sharp deeply recessed cyan intakes!
                for (s in -1..1 step 2) {
                    b.withLocalTransform(
                        tx = s * 0.174f, ty = 0.098f, tz = 0.046f,
                        pitchDeg = -10f, rollDeg = s * 10f, yawDeg = -s * 19f,
                    ) {
                        // Upper sloped olive-tan pectoral plate (crisp faceted bevels, zero puffy cushion look)
                        b.addChamferedPrism(
                            0f, 0.004f, 0.058f,
                            0.092f, 0.044f, 0.080f, 0.036f, 0.082f,
                            pri, MechPbrMaterial.PAINTED_METAL, ao = 1.02f,
                            chamferFrac = 0.22f, bevelSegs = 4, cornerSegs = 3,
                        )
                        // Recessed dark gunmetal intake duct housing
                        b.addChamferedPrism(
                            0f, 0.022f, -0.012f,
                            0.084f, 0.020f, 0.086f, 0.022f, 0.056f,
                            p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.56f,
                            chamferFrac = 0.18f,
                        )
                        // Signature razor-thin horizontal cyan cooling micro-slits
                        b.addChamferedPrism(
                            0f, 0.046f, 0.002f,
                            0.058f, 0.006f, 0.056f, 0.006f, 0.004f,
                            acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.06f,
                        )
                        b.addChamferedPrism(
                            0f, 0.046f, -0.022f,
                            0.042f, 0.006f, 0.040f, 0.006f, 0.0035f,
                            acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.05f,
                        )
                        // Lower gunmetal rib armor under intake
                        b.addChamferedPrism(
                            0f, 0.010f, -0.068f,
                            0.072f, 0.032f, 0.084f, 0.038f, 0.058f,
                            p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.90f,
                            chamferFrac = 0.24f,
                        )
                    }
                    // Heavy dark gunmetal collarbone yoke rails + machined steel top vents
                    b.withLocalTransform(
                        tx = s * 0.136f, ty = 0.018f, tz = 0.148f,
                        pitchDeg = -6f, rollDeg = s * 10f,
                    ) {
                        b.addChamferedPrism(
                            0f, 0f, 0f,
                            0.046f, 0.106f, 0.038f, 0.092f, 0.046f,
                            p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.90f,
                            chamferFrac = 0.22f, bevelSegs = 3, cornerSegs = 3,
                        )
                        b.addChamferedPrism(
                            0f, 0.042f, 0.022f,
                            0.024f, 0.038f, 0.020f, 0.032f, 0.012f,
                            p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, ao = 1.03f,
                        )
                    }
                    // Outer tan shoulder trap fairing curving down toward neck collar
                    b.withLocalTransform(tx = s * 0.194f, ty = -0.006f, tz = 0.132f, rollDeg = -s * 18f) {
                        b.addChamferedPrism(
                            0f, 0f, 0f,
                            0.058f, 0.092f, 0.044f, 0.074f, 0.058f,
                            pri, MechPbrMaterial.PAINTED_METAL, ao = 1.02f,
                            chamferFrac = 0.24f, topSlopeDzPerY = -0.18f, bevelSegs = 3, cornerSegs = 3,
                        )
                    }
                    // Lateral oblique rib armor wraps
                    b.withLocalTransform(tx = s * 0.198f, ty = -0.012f, tz = -0.070f, rollDeg = -s * 22f) {
                        b.addChamferedPrism(
                            0f, 0f, 0f,
                            0.034f, 0.094f, 0.042f, 0.104f, 0.122f,
                            p.panelColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.86f,
                            chamferFrac = 0.24f,
                        )
                    }
                }
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                val hw = 0.305f + massW * 1.15f
                val hd = 0.205f + massW * 0.6f
                b.addChamferedPrism(
                    0f, 0.01f, -0.02f,
                    0.235f + massW, 0.165f, hw, hd, 0.325f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.0f,
                    bevelSegs = 4, cornerSegs = 4,
                )
                // Broad beveled V-prow fortress bulkhead
                b.addChamferedPrism(
                    0f, hd * 0.85f, 0.01f,
                    0.185f, 0.068f, 0.155f, 0.048f, 0.245f,
                    hi, MechPbrMaterial.PAINTED_METAL, ao = 1.03f,
                    chamferFrac = 0.36f, topSlopeDzPerY = -0.14f,
                    bevelSegs = 4, cornerSegs = 4,
                )
                // Thick armored gorget collar shielding the neck
                b.addChamferedPrism(
                    0f, 0.088f, 0.158f,
                    0.185f, 0.082f, 0.165f, 0.068f, 0.072f,
                    hi, MechPbrMaterial.PAINTED_METAL, ao = 1.04f,
                    bevelSegs = 4, cornerSegs = 4,
                )
                // Twin heavy vertical steel bumper ram ribs
                for (s in -1..1 step 2) {
                    b.addChamferedPrism(
                        s * 0.142f, hd + 0.032f, 0.01f,
                        0.028f, 0.032f, 0.024f, 0.026f, 0.215f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, ao = 1.04f,
                    )
                    // Lateral composite reactive armor cheeks
                    b.addSteppedPlate(
                        s * (hw * 0.94f), 0.02f, 0.02f,
                        0.024f, 0.115f, 0.105f,
                        plateColor = acc, depthDirX = s.toFloat(), ao = 1.02f,
                    )
                }
                b.addChamferedPrism(
                    0f, hd + 0.045f, 0.082f,
                    0.078f, 0.010f, 0.072f, 0.009f, 0.018f,
                    acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.06f,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                val hw = 0.228f + massW * 0.7f
                val hd = 0.148f + massW * 0.4f
                // Sleek tapered angular stealth torso
                b.addChamferedPrism(
                    0f, 0.01f, -0.02f,
                    0.155f, 0.112f, hw, hd, 0.295f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.01f,
                    chamferFrac = 0.34f, topSlopeDzPerY = -0.20f,
                    bevelSegs = 4, cornerSegs = 4,
                )
                // Forward chisel stealth prow
                b.addChamferedPrism(
                    0f, hd * 0.88f, 0.03f,
                    0.102f, 0.052f, 0.075f, 0.036f, 0.175f,
                    hi, MechPbrMaterial.PAINTED_METAL, ao = 1.04f, chamferFrac = 0.36f,
                    bevelSegs = 4, cornerSegs = 4,
                )
                // Deep composite lateral air intake ducts + glowing cyan interior core line
                for (s in -1..1 step 2) {
                    b.addChamferedPrism(
                        s * 0.145f, 0.095f, 0.045f,
                        0.042f, 0.048f, 0.036f, 0.042f, 0.088f,
                        p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.72f,
                    )
                    b.addChamferedPrism(
                        s * 0.145f, 0.132f, 0.045f,
                        0.022f, 0.010f, 0.018f, 0.008f, 0.046f,
                        acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.08f,
                    )
                }
                b.addChamferedPrism(
                    0f, hd + 0.042f, 0.072f,
                    0.062f, 0.009f, 0.055f, 0.008f, 0.012f,
                    acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.08f,
                )
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                val hw = 0.252f + massW * 0.9f
                val hd = 0.168f + massW * 0.5f
                b.addChamferedPrism(
                    0f, 0.005f, -0.02f,
                    0.192f, 0.132f, hw, hd, 0.305f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.01f, chamferFrac = 0.34f,
                    bevelSegs = 4, cornerSegs = 4,
                )
                // Upper chest collar ridge
                b.addChamferedPrism(
                    0f, 0.065f, 0.118f,
                    0.175f, 0.088f, 0.155f, 0.075f, 0.058f,
                    hi, MechPbrMaterial.PAINTED_METAL, ao = 1.03f,
                    bevelSegs = 4, cornerSegs = 4,
                )
                // Recessed circular composite housing + machined steel torus bezel + domed glowing reactor cell!
                val rCenterY = hd + 0.008f
                val rCenterZ = 0.018f
                b.addSmoothCylinder(
                    0f, rCenterY - 0.024f, rCenterZ,
                    0f, rCenterY + 0.014f, rCenterZ,
                    0.076f, 0.074f,
                    p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 24, ao = 0.78f,
                )
                b.addToroidalArc(
                    0f, rCenterY + 0.014f, rCenterZ,
                    majorRadius = 0.062f, tubeRadius = 0.014f,
                    axisNormalX = 0f, axisNormalY = 1f, axisNormalZ = 0f,
                    startDeg = 0f, sweepDeg = 360f,
                    colorInt = p.steelBrightColor, mat = MechPbrMaterial.EXPOSED_STEEL,
                    majorSteps = 24, minorSteps = 10, ao = 1.03f,
                )
                b.addEllipsoidOrDome(
                    0f, rCenterY + 0.012f, rCenterZ,
                    rx = 0.048f, ry = 0.028f, rz = 0.048f,
                    colorInt = acc, mat = MechPbrMaterial.EMISSIVE_CORE,
                    slices = 22, stacks = 8, ao = 1.08f,
                )
            }
        }

        // Steel neck collar socket + rubber neck bellows connecting Torso -> Head
        b.addSmoothCylinder(
            0f, 0f, 0.105f,
            0f, 0f, 0.145f,
            0.095f, 0.088f,
            p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 20, ao = 0.94f,
        )
        b.addCorrugatedBellows(
            0f, 0.005f, 0.135f,
            0f, 0.015f, 0.255f,
            radius = 0.068f, ribs = 2, ao = 0.86f,
        )

        // Heavy armor shoulder reinforcement pads & rarity emblem on chest
        if (armor != ArmorPlating.STANDARD_CHASSIS && arch != null) {
            b.addSteppedPlate(
                0f, 0.195f, -0.008f,
                0.145f + massW * 0.6f, 0.024f, 0.056f,
                plateColor = hi, depthDirY = 1f, ao = 1.04f,
            )
        }
        if (tier >= 4 && arch != null) {
            b.addChamferedPrism(
                0f, 0.215f, 0.095f,
                0.048f, 0.010f, 0.042f, 0.008f, 0.022f,
                rareCol, if (tier >= 5) MechPbrMaterial.EMISSIVE_CORE else MechPbrMaterial.EXPOSED_STEEL, ao = 1.06f,
            )
        }

        // Optional cosmetic hull add-ons mounted directly on TORSO
        when (cosmetic.silhouette) {
            CosmeticSilhouette.ARTILLERY_FRAME -> {
                // Shoulder-mounted smooth 20-sided steel artillery barrel + armored housing
                b.addChamferedPrism(
                    -0.255f, -0.03f, 0.21f,
                    0.056f, 0.088f, 0.048f, 0.078f, 0.112f,
                    p.panelColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.98f,
                )
                b.addSmoothCylinder(
                    -0.255f, -0.15f, 0.23f,
                    -0.255f, 0.36f, 0.265f,
                    0.026f, 0.020f,
                    p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 20, ao = 1.04f,
                )
                b.addSmoothCylinder(
                    -0.255f, 0.35f, 0.265f,
                    -0.255f, 0.40f, 0.268f,
                    0.024f, 0.018f,
                    p.accentColor, MechPbrMaterial.EMISSIVE_CORE, segments = 16, ao = 1.08f,
                )
            }
            CosmeticSilhouette.EXCAVATOR_RIG -> {
                b.addSmoothCylinder(
                    -0.22f, -0.08f, 0.12f,
                    -0.24f, 0.11f, 0.36f,
                    0.018f, 0.016f,
                    p.steelColor, MechPbrMaterial.EXPOSED_STEEL, segments = 14, ao = 1.0f,
                )
                b.addChamferedPrism(
                    -0.24f, 0.12f, 0.36f,
                    0.058f, 0.026f, 0.050f, 0.022f, 0.052f,
                    p.accentColor, MechPbrMaterial.EMISSIVE_CORE, ao = 1.08f,
                )
            }
            else -> {}
        }
    }

    // -------------------------------------------------------------------------
    // REAR POWER PACK (MechBone.BACKPACK, origin near rear spine center)
    // -------------------------------------------------------------------------
    private fun buildBackpack(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        coreItem: EquipmentInstance?,
        cosmetic: MechCosmeticDesign,
    ) {
        val arch = coreItem?.visualVariant?.archetype
        val pri = setPri(coreItem, p, armor, cosmetic)
        val hi = setHi(coreItem, p, cosmetic)
        val acc = setAcc(coreItem, p, cosmetic)
        val massW = armor.massFactor * 0.025f

        // Steel spine bridge reaching forward into TORSO so backpack never floats!
        b.addChamferedPrism(
            0f, 0.075f, 0f,
            0.098f, 0.085f, 0.088f, 0.078f, 0.255f,
            p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, ao = 0.88f,
        )

        when (arch) {
            null -> {
                b.addChamferedPrism(
                    0f, -0.045f, 0f,
                    0.105f, 0.068f, 0.092f, 0.058f, 0.215f,
                    p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.90f,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                // Compact armored tactical reactor pack hugging the V-tapered upper back
                b.addChamferedPrism(
                    0f, -0.068f, 0.022f,
                    0.155f + massW, 0.098f, 0.192f + massW, 0.105f, 0.285f,
                    p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.92f,
                    chamferFrac = 0.34f, bevelSegs = 4, cornerSegs = 4,
                )
                // Central dorsal tan spine cowling plate
                b.addChamferedPrism(
                    0f, -0.152f, 0.048f,
                    0.092f, 0.034f, 0.118f, 0.038f, 0.215f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.02f,
                    chamferFrac = 0.34f, topSlopeDzPerY = 0.18f, bevelSegs = 4, cornerSegs = 3,
                )
                // Twin armored shoulder thruster/heat-sink pods with recessed cyan micro-vents
                for (s in -1..1 step 2) {
                    b.withLocalTransform(tx = s * 0.152f, ty = -0.102f, tz = 0.088f, yawDeg = s * 14f, pitchDeg = 10f) {
                        b.addChamferedPrism(
                            0f, 0f, 0f,
                            0.056f, 0.072f, 0.048f, 0.062f, 0.165f,
                            p.panelColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.96f,
                            chamferFrac = 0.32f, bevelSegs = 3, cornerSegs = 3,
                        )
                        b.addChamferedPrism(
                            0f, -0.015f, 0.086f,
                            0.042f, 0.052f, 0.036f, 0.044f, 0.028f,
                            hi, MechPbrMaterial.PAINTED_METAL, ao = 1.04f,
                        )
                        b.addChamferedPrism(
                            0f, -0.072f, -0.025f,
                            0.034f, 0.010f, 0.030f, 0.008f, 0.010f,
                            acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.10f,
                        )
                        // Angled thruster nozzle rim
                        b.addSmoothCylinder(
                            0f, -0.035f, -0.082f,
                            0f, -0.065f, -0.132f,
                            0.032f, 0.026f,
                            p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 18, ao = 0.88f,
                        )
                    }
                }
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                b.addChamferedPrism(
                    0f, -0.095f, 0.02f,
                    0.228f + massW, 0.128f, 0.198f + massW, 0.105f, 0.365f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 0.99f,
                )
                for (s in -1..1 step 2) {
                    b.addSteppedPlate(
                        s * (0.245f + massW), -0.095f, 0.02f,
                        0.034f, 0.088f, 0.155f,
                        plateColor = hi, depthDirX = s.toFloat(), ao = 1.02f,
                    )
                }
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                b.addChamferedPrism(
                    0f, -0.065f, 0.01f,
                    0.145f, 0.088f, 0.125f, 0.072f, 0.285f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 0.99f,
                )
                for (s in -1..1 step 2) {
                    // Swept aerodynamic stealth aero-fins
                    b.addChamferedPrism(
                        s * 0.225f, -0.145f, 0.165f,
                        0.024f, 0.115f, 0.014f, 0.075f, 0.235f,
                        hi, MechPbrMaterial.PAINTED_METAL, ao = 1.02f, topShiftY = -0.095f,
                    )
                    // Twin angled steel jet nozzles + glowing cyan afterburner cones
                    b.addSmoothCylinder(
                        s * 0.135f, -0.085f, -0.04f,
                        s * 0.155f, -0.175f, -0.12f,
                        0.036f, 0.028f,
                        p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 18, ao = 0.98f,
                    )
                    b.addEllipsoidOrDome(
                        s * 0.156f, -0.178f, -0.122f,
                        0.022f, 0.022f, 0.022f,
                        acc, MechPbrMaterial.EMISSIVE_CORE, slices = 14, stacks = 6, ao = 1.08f,
                    )
                }
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                b.addChamferedPrism(
                    0f, -0.065f, 0f,
                    0.125f, 0.082f, 0.115f, 0.072f, 0.295f,
                    p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.96f,
                )
                // Twin tall 24-segment vertical gyro battery canisters with smooth emerald domes!
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.162f, -0.082f, -0.16f,
                        s * 0.162f, -0.082f, 0.22f,
                        0.062f, 0.058f,
                        pri, MechPbrMaterial.PAINTED_METAL, segments = 24, ao = 1.01f,
                    )
                    b.addSmoothCylinder(
                        s * 0.162f, -0.082f, 0.20f,
                        s * 0.162f, -0.082f, 0.24f,
                        0.066f, 0.062f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 24, ao = 1.03f,
                    )
                    b.addEllipsoidOrDome(
                        s * 0.162f, -0.082f, 0.238f,
                        rx = 0.052f, ry = 0.052f, rz = 0.042f,
                        colorInt = acc, mat = MechPbrMaterial.EMISSIVE_CORE,
                        slices = 20, stacks = 8, phiStartRad = 0f, phiEndRad = (PI * 0.5).toFloat(), ao = 1.08f,
                    )
                }
            }
        }

        if (coreItem != null) {
            b.addChamferedPrism(
                0f, -0.188f, -0.04f,
                0.078f, 0.012f, 0.068f, 0.010f, 0.018f,
                acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.06f,
            )
        }

        // Cosmetic backpack silhouettes
        when (cosmetic.silhouette) {
            CosmeticSilhouette.SCARAB_SHELL -> {
                b.addEllipsoidOrDome(
                    0f, -0.07f, 0.03f,
                    rx = 0.24f, ry = 0.15f, rz = 0.27f,
                    colorInt = p.primaryColor, mat = MechPbrMaterial.PAINTED_METAL,
                    slices = 22, stacks = 10, phiStartRad = 0f, phiEndRad = (PI * 0.65).toFloat(), ao = 1.02f,
                )
            }
            CosmeticSilhouette.ORBITAL_DOME -> {
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.20f, -0.06f, -0.10f,
                        s * 0.20f, -0.06f, 0.28f,
                        0.056f, 0.052f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 22, ao = 1.04f,
                    )
                    b.addEllipsoidOrDome(
                        s * 0.20f, -0.06f, 0.28f,
                        0.050f, 0.050f, 0.044f,
                        p.accentColor, MechPbrMaterial.EMISSIVE_CORE,
                        slices = 20, stacks = 8, phiStartRad = 0f, phiEndRad = (PI * 0.5).toFloat(), ao = 1.08f,
                    )
                }
            }
            CosmeticSilhouette.STRIDER_RECON -> {
                b.addChamferedPrism(
                    0f, -0.16f, 0.21f,
                    0.020f, 0.135f, 0.012f, 0.095f, 0.22f,
                    p.highlightColor, MechPbrMaterial.PAINTED_METAL, ao = 1.04f, topShiftY = -0.06f,
                )
            }
            else -> {}
        }
    }

    // -------------------------------------------------------------------------
    // HELMET / SENSOR HEAD (MechBone.HEAD, origin at head center)
    // -------------------------------------------------------------------------
    private fun buildHelmet(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        helmetItem: EquipmentInstance?,
        cosmetic: MechCosmeticDesign,
    ) {
        val arch = helmetItem?.visualVariant?.archetype
        val pri = setPri(helmetItem, p, armor, cosmetic)
        val hi = setHi(helmetItem, p, cosmetic)
        val acc = setAcc(helmetItem, p, cosmetic)
        val tier = helmetItem?.rarity?.visualTier ?: 0
        val rareCol = rarityTrim(helmetItem, p)

        // Machined steel neck trunnion flange connecting cleanly to torso neck bellows
        b.addSmoothCylinder(
            0f, 0f, -0.115f,
            0f, 0f, -0.065f,
            0.072f, 0.078f,
            p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 20, ao = 0.92f,
        )

        when (arch) {
            null -> {
                // Compact bare cylindrical/chamfered gimbal camera pod
                b.addChamferedPrism(
                    0f, 0f, -0.015f,
                    0.075f, 0.080f, 0.068f, 0.074f, 0.105f,
                    p.steelDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.95f,
                )
                b.addSmoothCylinder(
                    0f, 0.045f, -0.005f,
                    0f, 0.092f, -0.005f,
                    0.032f, 0.028f,
                    p.chassisDarkColor, MechPbrMaterial.OPTIC_GLASS, segments = 20, ao = 0.90f,
                )
                b.addEllipsoidOrDome(
                    0f, 0.088f, -0.005f,
                    0.020f, 0.014f, 0.018f,
                    p.accentColor, MechPbrMaterial.EMISSIVE_CORE, slices = 16, stacks = 6, ao = 1.06f,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                val hw = 0.092f + armor.massFactor * 0.008f
                // Compact dark gunmetal inner tactical cranium nestled deeper into collar
                b.addChamferedPrism(
                    0f, -0.008f, -0.018f,
                    hw * 0.88f, 0.108f, hw * 0.96f, 0.112f, 0.156f,
                    p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.88f,
                    chamferFrac = 0.28f, bevelSegs = 4, cornerSegs = 4,
                )
                // Sleek low-profile sloped olive-tan crown dome cowl tapering over knightly visor
                b.withLocalTransform(tx = 0f, ty = 0.008f, tz = 0.056f, pitchDeg = -18f) {
                    b.addChamferedPrism(
                        0f, 0f, 0f,
                        hw * 0.84f, 0.112f, 0.052f, 0.080f, 0.056f,
                        pri, MechPbrMaterial.PAINTED_METAL, ao = 1.04f,
                        chamferFrac = 0.28f, topSlopeDzPerY = -0.22f,
                        bevelSegs = 4, cornerSegs = 4,
                    )
                    // Raised central crown ridge highlight strip
                    b.addChamferedPrism(
                        0f, 0.014f, 0.028f,
                        0.026f, 0.072f, 0.020f, 0.056f, 0.012f,
                        hi, MechPbrMaterial.PAINTED_METAL, ao = 1.06f,
                        chamferFrac = 0.24f,
                    )
                }
                // Narrow forward-sloped knightly faceplate & razor electric cyan optic slits
                b.withLocalTransform(tx = 0f, ty = 0.094f, tz = -0.004f, pitchDeg = -16f) {
                    b.addChamferedPrism(
                        0f, 0f, 0f,
                        0.050f, 0.024f, 0.064f, 0.026f, 0.114f,
                        p.chassisDarkColor, MechPbrMaterial.OPTIC_GLASS, ao = 0.64f,
                        chamferFrac = 0.24f, bevelSegs = 3, cornerSegs = 3,
                    )
                    // Signature narrow tapering olive-tan nose fairing
                    b.addChamferedPrism(
                        0f, 0.021f, 0.004f,
                        0.024f, 0.012f, 0.042f, 0.014f, 0.104f,
                        pri, MechPbrMaterial.PAINTED_METAL, ao = 1.04f,
                        chamferFrac = 0.24f, bevelSegs = 3, cornerSegs = 3,
                    )
                    // Razor-thin vertical electric cyan center optic slit
                    b.addChamferedPrism(
                        0f, 0.039f, -0.006f,
                        0.0048f, 0.005f, 0.0048f, 0.005f, 0.054f,
                        acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.08f,
                    )
                    // Crisp subtle angled side-eye cyan sensor slits
                    for (s in -1..1 step 2) {
                        b.withLocalTransform(tx = s * 0.042f, ty = 0.030f, tz = 0.012f, rollDeg = s * 22f, yawDeg = -s * 24f) {
                            b.addChamferedPrism(
                                0f, 0f, 0f,
                                0.012f, 0.005f, 0.010f, 0.005f, 0.0055f,
                                acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.06f,
                            )
                        }
                        // Sleek angled tan cheek armor guards hugging the visor tight
                        b.withLocalTransform(tx = s * 0.064f, ty = -0.014f, tz = -0.006f, rollDeg = -s * 10f, yawDeg = -s * 30f) {
                            b.addChamferedPrism(
                                0f, 0f, 0f,
                                0.020f, 0.042f, 0.016f, 0.036f, 0.096f,
                                pri, MechPbrMaterial.PAINTED_METAL, ao = 1.01f,
                                chamferFrac = 0.24f,
                            )
                        }
                    }
                }
                // Compact symmetrical ear turret bearing drums + Twin sturdy upright blade antennae!
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.082f, -0.012f, 0.002f,
                        s * 0.130f, -0.012f, 0.002f,
                        0.036f, 0.034f,
                        p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 20, ao = 0.92f,
                    )
                    b.addSmoothCylinder(
                        s * 0.128f, -0.012f, 0.002f,
                        s * 0.152f, -0.012f, 0.002f,
                        0.024f, 0.022f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 18, ao = 1.02f,
                    )
                    b.addChamferedPrism(
                        s * 0.150f, -0.014f, 0.022f,
                        0.018f, 0.026f, 0.015f, 0.022f, 0.060f,
                        p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.88f,
                        chamferFrac = 0.22f,
                    )
                    b.addChamferedPrism(
                        s * 0.152f, -0.018f, 0.132f,
                        0.012f, 0.019f, 0.006f, 0.010f, 0.172f,
                        p.chassisColor, MechPbrMaterial.EXPOSED_STEEL, ao = 0.98f,
                        chamferFrac = 0.20f, topShiftY = -0.008f, bevelSegs = 2, cornerSegs = 2,
                    )
                }
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                val hw = 0.150f
                b.addChamferedPrism(
                    0f, 0.006f, -0.022f,
                    hw, 0.138f, hw - 0.012f, 0.128f, 0.136f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 0.99f,
                    bevelSegs = 4, cornerSegs = 4,
                )
                // Towering overhanging armored siege brow
                b.addChamferedPrism(
                    0f, 0.025f, 0.082f,
                    hw + 0.018f, 0.150f, 0.122f, 0.125f, 0.088f,
                    hi, MechPbrMaterial.PAINTED_METAL, ao = 1.03f, topSlopeDzPerY = -0.10f,
                    bevelSegs = 4, cornerSegs = 4,
                )
                // Stepped cheek armor bolsters
                for (s in -1..1 step 2) {
                    b.addSteppedPlate(
                        s * (hw + 0.012f), 0.042f, -0.012f,
                        0.024f, 0.088f, 0.054f,
                        plateColor = p.chassisColor, plateMat = MechPbrMaterial.COMPOSITE_STRUCTURAL,
                        depthDirX = s.toFloat(), ao = 0.95f,
                    )
                }
                // Deep armored optical slit + 3 tri-lens sensors
                b.addChamferedPrism(
                    0f, 0.138f, 0.006f,
                    0.112f, 0.014f, 0.104f, 0.012f, 0.028f,
                    p.chassisDarkColor, MechPbrMaterial.OPTIC_GLASS, ao = 0.85f,
                )
                for (oIdx in -1..1) {
                    b.addEllipsoidOrDome(
                        oIdx * 0.042f, 0.148f, 0.006f,
                        0.016f, 0.009f, 0.012f,
                        acc, MechPbrMaterial.EMISSIVE_CORE, slices = 14, stacks = 6, ao = 1.06f,
                    )
                }
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Aerodynamic swept stealth wedge snout
                b.addChamferedPrism(
                    0f, 0.032f, -0.020f,
                    0.102f, 0.162f, 0.076f, 0.125f, 0.098f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.01f, chamferFrac = 0.38f, topShiftY = -0.018f,
                )
                b.addChamferedPrism(
                    0f, 0.016f, 0.056f,
                    0.086f, 0.136f, 0.046f, 0.096f, 0.062f,
                    hi, MechPbrMaterial.PAINTED_METAL, ao = 1.03f, topShiftY = -0.035f,
                )
                b.addChamferedPrism(
                    0f, 0.155f, -0.008f,
                    0.084f, 0.022f, 0.076f, 0.018f, 0.024f,
                    acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.08f,
                )
                // Twin swept rearward blade sensor fins
                for (s in -1..1 step 2) {
                    b.addChamferedPrism(
                        s * 0.096f, -0.055f, 0.082f,
                        0.012f, 0.075f, 0.008f, 0.045f, 0.135f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, ao = 1.03f, topShiftY = -0.065f,
                    )
                }
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                // Smooth 24-slice x 10-stack rounded sensor dome turret + cupola dome!
                b.addEllipsoidOrDome(
                    0f, 0f, -0.055f,
                    rx = 0.126f, ry = 0.126f, rz = 0.175f,
                    colorInt = pri, mat = MechPbrMaterial.PAINTED_METAL,
                    slices = 24, stacks = 10, phiStartRad = 0f, phiEndRad = (PI * 0.54).toFloat(),
                    ao = 1.01f, capFlatBottom = true,
                )
                b.addEllipsoidOrDome(
                    0f, 0f, 0.085f,
                    rx = 0.076f, ry = 0.076f, rz = 0.072f,
                    colorInt = hi, mat = MechPbrMaterial.PAINTED_METAL,
                    slices = 24, stacks = 8, phiStartRad = 0f, phiEndRad = (PI * 0.50).toFloat(),
                    ao = 1.04f, capFlatBottom = true,
                )
                // Smooth toroidal steel halo arc around the dome + 3 emerald optic nodes
                val haloR = 0.140f
                b.addToroidalArc(
                    cx = 0f, cy = -0.025f, cz = 0.096f,
                    majorRadius = haloR, tubeRadius = 0.012f,
                    axisNormalX = 0f, axisNormalY = 1f, axisNormalZ = 0f,
                    startDeg = 0f, sweepDeg = 180f,
                    colorInt = p.steelBrightColor, mat = MechPbrMaterial.EXPOSED_STEEL,
                    majorSteps = 22, minorSteps = 10, ao = 1.04f,
                )
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.112f, -0.025f, 0.025f,
                        s * haloR, -0.025f, 0.098f,
                        0.013f, 0.012f,
                        p.steelColor, MechPbrMaterial.EXPOSED_STEEL, segments = 12, ao = 1.02f,
                    )
                }
                for (side in -1..1) {
                    val ang = when (side) {
                        -1 -> 0.25f
                        1 -> PI.toFloat() - 0.25f
                        else -> (PI * 0.5).toFloat()
                    }
                    b.addEllipsoidOrDome(
                        -cos(ang) * haloR, -0.025f, 0.096f + sin(ang) * haloR,
                        0.018f, 0.016f, 0.018f,
                        acc, MechPbrMaterial.EMISSIVE_CORE, slices = 14, stacks = 6, ao = 1.08f,
                    )
                }
                // Front quad telemetry lenses
                for (oIdx in -1..1) {
                    b.addEllipsoidOrDome(
                        oIdx * 0.036f, 0.118f, 0.012f,
                        0.014f, 0.010f, 0.018f,
                        acc, MechPbrMaterial.EMISSIVE_CORE, slices = 14, stacks = 6, ao = 1.06f,
                    )
                }
            }
        }

        // Tall shoulder/head comms whip antenna on left rear (omitted on VANGUARD which uses twin blade antennae)
        if (arch != VisualShapeArchetype.VANGUARD_INDUSTRIAL) {
            b.addSmoothCylinder(
                -0.145f, -0.075f, -0.06f,
                -0.155f, -0.095f, 0.25f,
                0.011f, 0.006f,
                p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 10, ao = 1.0f,
            )
            b.addEllipsoidOrDome(
                -0.155f, -0.095f, 0.258f,
                0.012f, 0.012f, 0.012f,
                acc, MechPbrMaterial.EMISSIVE_CORE, slices = 12, stacks = 6, ao = 1.08f,
            )
        }

        if (tier >= 4 && arch != null) {
            b.addChamferedPrism(
                0f, 0.02f, 0.116f,
                0.068f, 0.042f, 0.056f, 0.034f, 0.016f,
                rareCol, MechPbrMaterial.EMISSIVE_CORE, ao = 1.08f,
            )
        }

        if (cosmetic.silhouette == CosmeticSilhouette.ORBITAL_DOME) {
            b.addEllipsoidOrDome(
                0f, 0f, 0.085f,
                0.125f, 0.125f, 0.105f,
                p.highlightColor, MechPbrMaterial.PAINTED_METAL,
                slices = 22, stacks = 8, phiStartRad = 0f, phiEndRad = (PI * 0.5).toFloat(), ao = 1.04f,
            )
        }
    }

    // -------------------------------------------------------------------------
    // LEGS & FEET (L/R THIGH: 0..-0.420f, L/R SHIN: 0..-0.415f, L/R FOOT: ankle=0, ground=-0.115f)
    // -------------------------------------------------------------------------
    private fun buildThigh(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        legsItem: EquipmentInstance?,
        sideSign: Float,
        cosmetic: MechCosmeticDesign,
    ) {
        val arch = legsItem?.visualVariant?.archetype
        val pri = setPri(legsItem, p, armor, cosmetic)
        val hi = setHi(legsItem, p, cosmetic)

        // Machined steel hip ball joint + corrugated rubber hip gaiter at origin (z=0)
        b.addEllipsoidOrDome(
            0f, 0f, 0f,
            0.068f, 0.068f, 0.068f,
            p.steelColor, MechPbrMaterial.EXPOSED_STEEL, slices = 24, stacks = 12, ao = 0.94f,
        )
        b.addCorrugatedBellows(
            0f, 0f, -0.02f,
            0f, 0f, -0.11f,
            radius = 0.072f, ribs = 2, ao = 0.86f, segments = 22,
        )

        // Core structural thigh femur cylinder connecting hip cleanly into knee drum (-0.420f)
        b.addSmoothCylinder(
            0f, 0f, -0.04f,
            0f, 0f, -0.420f,
            0.056f, 0.050f,
            p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 22, ao = 0.90f,
        )

        val scaleW = 1.0f + armor.massFactor * 0.14f
        when (arch) {
            null -> {
                // Exposed dual steel hydraulic rods
                for (yOff in -1..1 step 2) {
                    b.addSmoothCylinder(
                        sideSign * 0.02f, yOff * 0.038f, -0.05f,
                        sideSign * 0.02f, yOff * 0.034f, -0.39f,
                        0.020f, 0.018f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 14, ao = 1.0f,
                    )
                }
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                // Dark gunmetal inner mechanical thigh core tucked cleanly inside outer femur shell
                b.addChamferedPrism(
                    -sideSign * 0.012f, -0.018f, -0.220f,
                    0.068f * scaleW, 0.076f * scaleW,
                    0.074f * scaleW, 0.082f * scaleW,
                    0.268f, p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.86f,
                    chamferFrac = 0.24f, bevelSegs = 4, cornerSegs = 3,
                )
                // Flared sculpted olive-tan outer femur armor shell with crisp seam groove
                b.withLocalTransform(
                    tx = sideSign * 0.044f * scaleW, ty = 0.024f, tz = -0.186f,
                    pitchDeg = 5f, rollDeg = -sideSign * 11f, yawDeg = sideSign * 10f,
                ) {
                    b.addChamferedPrism(
                        0f, 0f, 0f,
                        0.068f * scaleW, 0.098f * scaleW,
                        0.106f * scaleW, 0.124f * scaleW,
                        0.312f, pri, MechPbrMaterial.PAINTED_METAL, ao = 1.03f,
                        chamferFrac = 0.24f, topSlopeDzPerY = -0.20f,
                        bevelSegs = 4, cornerSegs = 4,
                    )
                    // Raised sun-lit front bevel ridge plate + recessed dark panel seam groove
                    b.addChamferedPrism(
                        sideSign * 0.010f, 0.098f * scaleW, 0.012f,
                        0.044f * scaleW, 0.018f,
                        0.068f * scaleW, 0.022f,
                        0.235f, hi, MechPbrMaterial.PAINTED_METAL, ao = 1.05f,
                        chamferFrac = 0.22f,
                    )
                    b.addChamferedPrism(
                        sideSign * 0.010f, 0.114f * scaleW, -0.025f,
                        0.040f * scaleW, 0.005f,
                        0.052f * scaleW, 0.005f,
                        0.010f, p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.62f,
                    )
                }
                // Dark gunmetal lateral hip guard cuff + exposed steel piston damper
                b.addChamferedPrism(
                    sideSign * (0.098f * scaleW), -0.012f, -0.092f,
                    0.026f, 0.072f, 0.022f, 0.064f, 0.118f,
                    p.panelColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.92f,
                    chamferFrac = 0.24f,
                )
                b.addSmoothCylinder(
                    -sideSign * 0.068f, 0.025f, -0.072f,
                    -sideSign * 0.062f, 0.022f, -0.355f,
                    0.017f, 0.015f,
                    p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 14, ao = 0.98f,
                )
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                b.addChamferedPrism(
                    sideSign * 0.012f, 0.012f, -0.210f,
                    0.125f * scaleW, 0.122f * scaleW,
                    0.138f * scaleW, 0.132f * scaleW,
                    0.285f, pri, MechPbrMaterial.PAINTED_METAL, ao = 1.00f,
                )
                b.addSteppedPlate(
                    sideSign * (0.128f * scaleW), 0.01f, -0.210f,
                    0.024f, 0.096f, 0.112f,
                    plateColor = hi, depthDirX = sideSign, ao = 1.03f,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Cutaway sleek thigh exposing steel actuator cylinders
                b.addChamferedPrism(
                    0f, 0.016f, -0.205f,
                    0.072f, 0.076f, 0.086f, 0.090f, 0.235f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.01f, chamferFrac = 0.36f,
                )
                b.addSmoothCylinder(
                    sideSign * 0.062f, -0.028f, -0.08f,
                    sideSign * 0.056f, -0.022f, -0.37f,
                    0.020f, 0.016f,
                    p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 14, ao = 1.03f,
                )
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                // Rounded sculpted cylindrical/chevron gyro thigh shell
                b.addSmoothCylinder(
                    0f, 0f, -0.34f,
                    0f, 0f, -0.08f,
                    0.094f * scaleW, 0.106f * scaleW,
                    pri, MechPbrMaterial.PAINTED_METAL, segments = 22, ao = 1.01f,
                )
                b.addChamferedPrism(
                    0f, 0.098f * scaleW, -0.205f,
                    0.064f, 0.022f, 0.054f, 0.018f, 0.175f,
                    hi, MechPbrMaterial.PAINTED_METAL, ao = 1.03f,
                )
            }
        }
    }

    private fun buildShin(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        legsItem: EquipmentInstance?,
        sideSign: Float,
        cosmetic: MechCosmeticDesign,
    ) {
        val arch = legsItem?.visualVariant?.archetype
        val pri = setPri(legsItem, p, armor, cosmetic)
        val hi = setHi(legsItem, p, cosmetic)
        val acc = setAcc(legsItem, p, cosmetic)

        // Heavy exposed 24-sided steel knee drum + rounded lip bevels & hinge pin right at knee origin (z=0)!
        b.addSmoothCylinder(
            -0.082f, 0f, 0f,
            0.082f, 0f, 0f,
            0.062f, 0.062f,
            p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 26, ao = 0.94f,
        )
        b.addSmoothCylinder(
            -0.096f, 0f, 0f,
            0.096f, 0f, 0f,
            0.028f, 0.028f,
            p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 20, ao = 1.04f,
        )
        // Corrugated rubber knee gaiter + structural tibia core reaching down to ankle (-0.415f)
        b.addCorrugatedBellows(
            0f, 0f, -0.02f,
            0f, 0f, -0.10f,
            radius = 0.068f, ribs = 2, ao = 0.85f, segments = 22,
        )
        b.addSmoothCylinder(
            0f, 0f, -0.04f,
            0f, 0f, -0.415f,
            0.054f, 0.048f,
            p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 22, ao = 0.88f,
        )
        // Corrugated ankle rubber gaiter right above foot joint (-0.415f)
        b.addCorrugatedBellows(
            0f, 0f, -0.34f,
            0f, 0f, -0.415f,
            radius = 0.062f, ribs = 2, ao = 0.84f, segments = 22,
        )

        when (arch) {
            null -> {
                for (yOff in -1..1 step 2) {
                    b.addSmoothCylinder(
                        0f, yOff * 0.032f, -0.06f,
                        0f, yOff * 0.028f, -0.37f,
                        0.018f, 0.016f,
                        p.steelColor, MechPbrMaterial.EXPOSED_STEEL, segments = 12, ao = 0.98f,
                    )
                }
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                // Inner dark gunmetal calf & front mechanical track
                b.addChamferedPrism(
                    0f, -0.004f, -0.205f,
                    0.076f, 0.088f, 0.092f, 0.100f, 0.285f,
                    p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.92f,
                    chamferFrac = 0.34f, bevelSegs = 4, cornerSegs = 3,
                )
                // Signature concentric machined knee drum outer rim caps
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.076f, 0f, 0f,
                        s * 0.098f, 0f, 0f,
                        0.066f, 0.066f,
                        p.panelColor, MechPbrMaterial.EXPOSED_STEEL, segments = 26, ao = 0.98f,
                    )
                }
                // Angled sharp desert-tan kneecap armor prow with recessed cyan vent tucked underneath
                b.withLocalTransform(tx = 0f, ty = 0.082f, tz = 0.002f, pitchDeg = -10f) {
                    b.addChamferedPrism(
                        0f, 0f, 0f,
                        0.056f, 0.032f, 0.074f, 0.036f, 0.132f,
                        pri, MechPbrMaterial.PAINTED_METAL, ao = 1.04f,
                        chamferFrac = 0.34f, topSlopeDzPerY = -0.20f,
                        bevelSegs = 4, cornerSegs = 3,
                    )
                    b.addChamferedPrism(
                        0f, 0.026f, -0.012f,
                        0.036f, 0.012f, 0.044f, 0.012f, 0.074f,
                        p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.90f,
                    )
                }
                // Subtle razor cyan micro-vent tucked right beneath the knee hinge
                b.addChamferedPrism(
                    0f, 0.088f, -0.092f,
                    0.024f, 0.006f, 0.024f, 0.006f, 0.006f,
                    acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.06f,
                )
                // Bold wrapped olive-tan front/lateral shin greave shells framing dark center recess
                b.withLocalTransform(tx = 0f, ty = 0.028f, tz = -0.215f, pitchDeg = 3f) {
                    b.addChamferedPrism(
                        0f, 0f, 0f,
                        0.088f, 0.094f, 0.106f, 0.108f, 0.228f,
                        pri, MechPbrMaterial.PAINTED_METAL, ao = 1.03f,
                        chamferFrac = 0.24f, topSlopeDzPerY = -0.14f,
                        bevelSegs = 4, cornerSegs = 4,
                    )
                    // Recessed vertical dark gunmetal front armor track + razor cyan micro-slit
                    b.addChamferedPrism(
                        0f, 0.094f, -0.010f,
                        0.038f, 0.018f, 0.044f, 0.018f, 0.178f,
                        p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.60f,
                        chamferFrac = 0.20f,
                    )
                    b.addChamferedPrism(
                        0f, 0.109f, 0.032f,
                        0.019f, 0.006f, 0.019f, 0.006f, 0.005f,
                        acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.06f,
                    )
                }
                // Prominent circular lateral calf pod with subtle vertical cyan vent slit
                b.addSmoothCylinder(
                    sideSign * 0.068f, -0.006f, -0.185f,
                    sideSign * 0.118f, -0.006f, -0.185f,
                    0.064f, 0.058f,
                    p.panelColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 22, ao = 0.94f,
                )
                b.addChamferedPrism(
                    sideSign * 0.119f, 0.018f, -0.205f,
                    0.005f, 0.006f, 0.005f, 0.006f, 0.032f,
                    acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.05f,
                )
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                b.addChamferedPrism(
                    0f, 0.012f, -0.215f,
                    0.122f, 0.122f, 0.112f, 0.114f, 0.285f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.00f,
                )
                // Massive armored knee wedge ram
                b.addSteppedPlate(
                    0f, 0.128f, 0.015f,
                    0.092f, 0.032f, 0.082f,
                    plateColor = acc, depthDirY = 1f, ao = 1.04f,
                )
                b.addSteppedPlate(
                    sideSign * 0.118f, 0.012f, -0.215f,
                    0.024f, 0.092f, 0.122f,
                    plateColor = hi, depthDirX = sideSign, ao = 1.03f,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                b.addChamferedPrism(
                    0f, 0.015f, -0.205f,
                    0.056f, 0.068f, 0.074f, 0.084f, 0.245f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.00f, chamferFrac = 0.36f,
                )
                // Swept forward razor knee blade fin + cyan strip
                b.addChamferedPrism(
                    0f, 0.092f, 0.012f,
                    0.042f, 0.032f, 0.024f, 0.018f, 0.135f,
                    hi, MechPbrMaterial.PAINTED_METAL, ao = 1.04f, topShiftY = 0.038f,
                )
                b.addChamferedPrism(
                    sideSign * 0.058f, 0.022f, -0.195f,
                    0.008f, 0.014f, 0.007f, 0.012f, 0.105f,
                    acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.08f,
                )
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                b.addSmoothCylinder(
                    0f, 0.008f, -0.34f,
                    0f, 0.012f, -0.08f,
                    0.078f, 0.092f,
                    pri, MechPbrMaterial.PAINTED_METAL, segments = 22, ao = 1.01f,
                )
                // Smooth spherical domed knee cap
                b.addEllipsoidOrDome(
                    0f, 0.088f, 0.005f,
                    0.066f, 0.048f, 0.066f,
                    hi, MechPbrMaterial.PAINTED_METAL, slices = 20, stacks = 8, ao = 1.04f,
                )
                // Twin rear shock-absorber steel cylinders
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.054f, -0.078f, -0.04f,
                        s * 0.052f, -0.082f, -0.35f,
                        0.020f, 0.018f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 14, ao = 1.02f,
                    )
                }
            }
        }
    }

    private fun buildFoot(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        feetItem: EquipmentInstance?,
        sideSign: Float,
        cosmetic: MechCosmeticDesign,
    ) {
        val arch = feetItem?.visualVariant?.archetype
        val pri = setPri(feetItem, p, armor, cosmetic)
        val hi = setHi(feetItem, p, cosmetic)
        val acc = setAcc(feetItem, p, cosmetic)
        val mass = armor.massFactor * 0.016f
        val soleZ = -0.115f

        // Ankle hinge ball connecting shin -> foot cleanly
        b.addEllipsoidOrDome(
            0f, 0f, 0f,
            0.058f, 0.058f, 0.058f,
            p.steelColor, MechPbrMaterial.EXPOSED_STEEL, slices = 22, stacks = 10, ao = 0.94f,
        )

        when (arch) {
            null -> {
                b.addChamferedPrism(
                    0f, 0.028f, soleZ + 0.036f,
                    0.072f, 0.115f, 0.064f, 0.098f, 0.072f,
                    p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, ao = 0.94f,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                // Signature twin large circular machined rotary ankle drums flanking the ankle!
                b.addSmoothCylinder(
                    -0.108f, -0.012f, 0.012f,
                    0.108f, -0.012f, 0.012f,
                    0.072f, 0.072f,
                    p.chassisColor, MechPbrMaterial.EXPOSED_STEEL, segments = 26, ao = 0.94f,
                )
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.098f, -0.012f, 0.012f,
                        s * 0.122f, -0.012f, 0.012f,
                        0.056f, 0.054f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 22, ao = 1.02f,
                    )
                    b.addSmoothCylinder(
                        s * 0.118f, -0.012f, 0.012f,
                        s * 0.128f, -0.012f, 0.012f,
                        0.032f, 0.032f,
                        p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 18, ao = 0.80f,
                    )
                }
                // Sloped desert-tan ankle cuff shield bridging drum -> instep
                b.withLocalTransform(tx = 0f, ty = 0.042f, tz = 0.012f, pitchDeg = -18f) {
                    b.addChamferedPrism(
                        0f, 0f, 0f,
                        0.088f + mass, 0.084f, 0.078f + mass, 0.074f, 0.072f,
                        pri, MechPbrMaterial.PAINTED_METAL, ao = 1.03f,
                        chamferFrac = 0.30f, bevelSegs = 4, cornerSegs = 3,
                    )
                }
                // Chunky multi-block armored dark gunmetal sole flush with z = -0.115f
                b.addChamferedPrism(
                    0f, 0.025f, soleZ + 0.026f,
                    0.112f + mass, 0.172f + mass,
                    0.106f + mass, 0.162f + mass, 0.052f,
                    p.chassisDarkColor, MechPbrMaterial.RUBBER_GASKET, ao = 0.82f,
                    chamferFrac = 0.28f,
                )
                // Twin separated front gunmetal armored toe bumpers + rear heel anchor pad
                for (s in -1..1 step 2) {
                    b.addChamferedPrism(
                        s * 0.074f, 0.145f + mass, soleZ + 0.036f,
                        0.046f, 0.068f, 0.040f, 0.058f, 0.068f,
                        p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.94f,
                        topSlopeDzPerY = -0.22f, bevelSegs = 3, cornerSegs = 3,
                    )
                }
                b.addChamferedPrism(
                    0f, 0.162f + mass, soleZ + 0.032f,
                    0.042f, 0.058f, 0.038f, 0.048f, 0.058f,
                    p.panelColor, MechPbrMaterial.EXPOSED_STEEL, ao = 0.98f,
                    topSlopeDzPerY = -0.20f,
                )
                b.addChamferedPrism(
                    0f, -0.132f - mass, soleZ + 0.036f,
                    0.088f, 0.056f, 0.078f, 0.048f, 0.066f,
                    p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.92f,
                )
                // Sloped olive-tan armored instep shield sweeping forward over crisp razor cyan toe slit
                b.withLocalTransform(tx = 0f, ty = 0.092f + mass, tz = soleZ + 0.074f, pitchDeg = -22f) {
                    b.addChamferedPrism(
                        0f, 0f, 0f,
                        0.072f + mass, 0.076f, 0.062f + mass, 0.064f, 0.048f,
                        hi, MechPbrMaterial.PAINTED_METAL, ao = 1.04f,
                        chamferFrac = 0.24f, bevelSegs = 3, cornerSegs = 3,
                    )
                }
                b.addChamferedPrism(
                    0f, 0.148f + mass, soleZ + 0.068f,
                    0.042f, 0.007f, 0.040f, 0.006f, 0.0055f,
                    acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.06f,
                )
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                // Massive flared siege anchor tank sole
                b.addChamferedPrism(
                    0f, 0.035f, soleZ + 0.028f,
                    0.145f + mass, 0.215f + mass,
                    0.132f + mass, 0.195f + mass, 0.056f,
                    p.chassisDarkColor, MechPbrMaterial.RUBBER_GASKET, ao = 0.84f,
                )
                b.addChamferedPrism(
                    0f, 0.028f, soleZ + 0.086f,
                    0.128f + mass, 0.185f + mass,
                    0.108f + mass, 0.145f + mass, 0.068f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.01f, topSlopeDzPerY = -0.15f,
                )
                // Twin front dozer cleats + rear heel anchor block
                for (s in -1..1 step 2) {
                    b.addChamferedPrism(
                        s * 0.062f, 0.195f + mass, soleZ + 0.048f,
                        0.042f, 0.032f, 0.036f, 0.026f, 0.042f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, ao = 1.04f,
                    )
                }
                b.addChamferedPrism(
                    0f, -0.165f, soleZ + 0.052f,
                    0.095f, 0.034f, 0.082f, 0.028f, 0.048f,
                    acc, MechPbrMaterial.PAINTED_METAL, ao = 1.02f,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Slim tapered core + split twin articulated toe talons
                b.addChamferedPrism(
                    0f, -0.015f, soleZ + 0.038f,
                    0.072f, 0.105f, 0.062f, 0.090f, 0.072f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.01f,
                )
                for (s in -1..1 step 2) {
                    b.addChamferedPrism(
                        s * 0.046f, 0.125f, soleZ + 0.028f,
                        0.026f, 0.096f, 0.016f, 0.072f, 0.052f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, ao = 1.04f,
                        chamferFrac = 0.36f, topSlopeDzPerY = -0.22f,
                    )
                }
                b.addChamferedPrism(
                    0f, -0.135f, soleZ + 0.048f,
                    0.032f, 0.055f, 0.022f, 0.035f, 0.042f,
                    acc, MechPbrMaterial.PAINTED_METAL, ao = 1.03f,
                )
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                b.addChamferedPrism(
                    0f, 0.035f, soleZ + 0.024f,
                    0.086f, 0.165f, 0.078f, 0.152f, 0.048f,
                    p.chassisDarkColor, MechPbrMaterial.RUBBER_GASKET, ao = 0.85f,
                )
                b.addChamferedPrism(
                    0f, 0.020f, soleZ + 0.076f,
                    0.074f, 0.135f, 0.064f, 0.102f, 0.058f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.02f, topSlopeDzPerY = -0.16f,
                )
                // Twin lateral tri-pad stabilizer outriggers + front glowing emerald balance bar
                for (s in -1..1 step 2) {
                    b.addChamferedPrism(
                        s * 0.104f, 0.015f, soleZ + 0.032f,
                        0.032f, 0.078f, 0.026f, 0.066f, 0.062f,
                        hi, MechPbrMaterial.PAINTED_METAL, ao = 1.02f,
                    )
                }
                b.addChamferedPrism(
                    0f, 0.125f, soleZ + 0.072f,
                    0.046f, 0.014f, 0.040f, 0.012f, 0.014f,
                    acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.08f,
                )
            }
        }
        @Suppress("UNUSED_EXPRESSION") sideSign
    }

    // -------------------------------------------------------------------------
    // ARMS & PAULDRONS (Shoulder origin=0, UpperArm 0..-0.295, Forearm 0..-0.275)
    // -------------------------------------------------------------------------
    private fun buildShoulder(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        armsItem: EquipmentInstance?,
        sideSign: Float,
        cosmetic: MechCosmeticDesign,
    ) {
        val arch = armsItem?.visualVariant?.archetype
        val pri = setPri(armsItem, p, armor, cosmetic)
        val hi = setHi(armsItem, p, cosmetic)
        val acc = setAcc(armsItem, p, cosmetic)
        val sScale = 1.0f + armor.massFactor * 0.14f

        // Heavy machined steel shoulder ball joint & horizontal mounting collar
        b.addEllipsoidOrDome(
            0f, 0f, 0f,
            0.068f, 0.068f, 0.068f,
            p.steelColor, MechPbrMaterial.EXPOSED_STEEL, slices = 24, stacks = 12, ao = 0.96f,
        )

        when (arch) {
            null -> {
                b.addSmoothCylinder(
                    -sideSign * 0.055f, 0f, 0f,
                    sideSign * 0.035f, 0f, 0.025f,
                    0.072f, 0.062f,
                    p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 22, ao = 0.96f,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                // Compact downward-sloped tank-block armored pauldron hugging torso traps closely
                b.addChamferedPrism(
                    -sideSign * 0.016f, 0f, 0.036f,
                    0.084f * sScale, 0.112f * sScale,
                    0.072f * sScale, 0.100f * sScale,
                    0.110f, p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.88f,
                    chamferFrac = 0.24f, bevelSegs = 3, cornerSegs = 3,
                )
                b.withLocalTransform(
                    tx = sideSign * (0.052f * sScale), ty = 0f, tz = 0.042f,
                    rollDeg = -sideSign * 26f,
                ) {
                    // Main outer olive-tan angled shoulder dome cap (sharp industrial bevels)
                    b.addChamferedPrism(
                        0f, 0f, 0f,
                        0.092f * sScale, 0.128f * sScale,
                        0.068f * sScale, 0.102f * sScale,
                        0.128f, pri, MechPbrMaterial.PAINTED_METAL, ao = 1.03f,
                        chamferFrac = 0.24f, topSlopeDzPerY = -0.14f,
                        bevelSegs = 4, cornerSegs = 4,
                    )
                    // Raised upper bevel crest + subtle thin cyan marker slit
                    b.addChamferedPrism(
                        -sideSign * 0.012f, 0.008f, 0.068f,
                        0.052f * sScale, 0.084f * sScale,
                        0.042f * sScale, 0.070f * sScale,
                        0.022f, hi, MechPbrMaterial.PAINTED_METAL, ao = 1.05f,
                        chamferFrac = 0.22f,
                    )
                    b.addChamferedPrism(
                        sideSign * 0.014f, 0.064f * sScale, 0.076f,
                        0.026f, 0.007f, 0.024f, 0.006f, 0.005f,
                        acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.06f,
                    )
                    // Recessed lateral dark gunmetal vent pocket with thin vertical cyan gill slits
                    b.addChamferedPrism(
                        sideSign * (0.084f * sScale), 0f, -0.008f,
                        0.018f, 0.076f * sScale, 0.016f, 0.068f * sScale, 0.076f,
                        p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.56f,
                        chamferFrac = 0.18f,
                    )
                    for (g in -1..1) {
                        b.addChamferedPrism(
                            sideSign * (0.100f * sScale), g * 0.022f, -0.008f,
                            0.005f, 0.0045f, 0.005f, 0.0045f, 0.040f,
                            acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.06f,
                        )
                    }
                    // Lower dark gunmetal corner cuff framing upper arm
                    b.addChamferedPrism(
                        sideSign * (0.018f * sScale), 0f, -0.070f,
                        0.090f * sScale, 0.118f * sScale,
                        0.082f * sScale, 0.108f * sScale, 0.036f,
                        p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.88f,
                        chamferFrac = 0.24f,
                    )
                }
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                b.addChamferedPrism(
                    sideSign * (0.068f * sScale), 0f, 0.075f,
                    0.155f * sScale, 0.168f * sScale,
                    0.125f * sScale, 0.138f * sScale,
                    0.165f, pri, MechPbrMaterial.PAINTED_METAL, ao = 1.02f,
                    bevelSegs = 4, cornerSegs = 4,
                )
                b.addSteppedPlate(
                    sideSign * (0.198f * sScale), 0f, 0.058f,
                    0.028f, 0.118f, 0.062f,
                    plateColor = acc, depthDirX = sideSign, ao = 1.04f,
                    bevelSegs = 3, cornerSegs = 3,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Swept angular blade pauldron wing
                b.addChamferedPrism(
                    sideSign * 0.055f, -0.015f, 0.055f,
                    0.118f, 0.125f, 0.072f, 0.088f, 0.082f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.02f, chamferFrac = 0.36f, topShiftY = -0.022f,
                )
                b.addChamferedPrism(
                    sideSign * 0.138f, -0.045f, 0.105f,
                    0.068f, 0.048f, 0.048f, 0.028f, 0.052f,
                    acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.06f,
                )
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                // Smooth 24-segment domed spherical shoulder cap
                b.addEllipsoidOrDome(
                    sideSign * (0.048f * sScale), 0f, 0.018f,
                    rx = 0.128f * sScale, ry = 0.128f * sScale, rz = 0.135f * sScale,
                    colorInt = pri, mat = MechPbrMaterial.PAINTED_METAL,
                    slices = 24, stacks = 9, phiStartRad = 0f, phiEndRad = (PI * 0.56).toFloat(),
                    ao = 1.02f, capFlatBottom = true,
                )
                b.addEllipsoidOrDome(
                    sideSign * (0.148f * sScale), 0.02f, 0.032f,
                    0.026f, 0.028f, 0.026f,
                    acc, MechPbrMaterial.EMISSIVE_CORE, slices = 14, stacks = 6, ao = 1.08f,
                )
            }
        }
    }

    private fun buildUpperArm(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        armsItem: EquipmentInstance?,
        sideSign: Float,
        cosmetic: MechCosmeticDesign,
    ) {
        val arch = armsItem?.visualVariant?.archetype
        val pri = setPri(armsItem, p, armor, cosmetic)
        val len = if (sideSign < 0) 0.295f else 0.300f

        // Corrugated shoulder rubber bellows + core steel bicep cylinder
        b.addCorrugatedBellows(
            0f, 0f, -0.02f,
            0f, 0f, -0.105f,
            radius = 0.062f, ribs = 2, ao = 0.85f,
        )
        b.addSmoothCylinder(
            0f, 0f, -0.03f,
            0f, 0f, -len,
            0.048f, 0.044f,
            p.steelColor, MechPbrMaterial.EXPOSED_STEEL, segments = 18, ao = 0.96f,
        )
        // Armor sleeve per variant
        when (arch) {
            null -> {
                b.addSmoothCylinder(
                    sideSign * 0.038f, 0f, -0.07f,
                    sideSign * 0.035f, 0f, -len + 0.05f,
                    0.018f, 0.016f,
                    p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 12, ao = 1.0f,
                )
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                b.addChamferedPrism(
                    sideSign * 0.012f, 0f, -len * 0.50f,
                    0.088f, 0.088f, 0.082f, 0.082f, len * 0.65f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.01f,
                )
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                b.addSmoothCylinder(
                    0f, 0f, -len * 0.82f,
                    0f, 0f, -0.07f,
                    0.068f, 0.072f,
                    pri, MechPbrMaterial.PAINTED_METAL, segments = 20, ao = 1.01f,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                val hi = setHi(armsItem, p, cosmetic)
                // Exposed steel hydraulic actuator on inner face
                b.addSmoothCylinder(
                    -sideSign * 0.050f, 0.014f, -0.048f,
                    -sideSign * 0.046f, 0.012f, -len + 0.042f,
                    0.014f, 0.012f,
                    p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 14, ao = 0.98f,
                )
                // Sculpted angled khaki-tan outer bicep armor shell + tucked gunmetal core (same tilt, zero clipping)
                b.withLocalTransform(tx = sideSign * 0.020f, ty = 0.006f, tz = -len * 0.48f, rollDeg = -sideSign * 6f) {
                    b.addChamferedPrism(
                        -sideSign * 0.014f, -0.008f, -0.008f,
                        0.044f, 0.048f, 0.048f, 0.052f, len * 0.56f,
                        p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.90f,
                        chamferFrac = 0.34f, bevelSegs = 3, cornerSegs = 3,
                    )
                    b.addChamferedPrism(
                        0f, 0f, 0f,
                        0.056f, 0.066f, 0.068f, 0.074f, len * 0.62f,
                        pri, MechPbrMaterial.PAINTED_METAL, ao = 1.03f,
                        chamferFrac = 0.32f, topSlopeDzPerY = -0.14f,
                        bevelSegs = 4, cornerSegs = 3,
                    )
                    b.addChamferedPrism(
                        sideSign * 0.054f, 0.006f, 0.004f,
                        0.014f, 0.042f, 0.020f, 0.048f, len * 0.42f,
                        hi, MechPbrMaterial.PAINTED_METAL, ao = 1.05f,
                        chamferFrac = 0.30f,
                    )
                }
                // Dark gunmetal elbow guard collar rim wrapping elbow drum
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.058f, 0f, -len,
                        s * 0.076f, 0f, -len,
                        0.058f, 0.058f,
                        p.panelColor, MechPbrMaterial.EXPOSED_STEEL, segments = 24, ao = 0.96f,
                    )
                }
            }
            else -> {
                b.addChamferedPrism(
                    0f, 0f, -len * 0.52f,
                    0.068f, 0.068f, 0.064f, 0.064f, len * 0.60f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.01f,
                )
            }
        }
        // Horizontal exposed steel elbow rotary drum + protruding hinge pin at z = -len!
        b.addSmoothCylinder(
            -0.066f, 0f, -len,
            0.066f, 0f, -len,
            0.054f, 0.054f,
            p.steelDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 26, ao = 0.94f,
        )
        b.addSmoothCylinder(
            -0.082f, 0f, -len,
            0.082f, 0f, -len,
            0.024f, 0.024f,
            p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 20, ao = 1.04f,
        )
    }

    private fun buildLeftForearm(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        armsItem: EquipmentInstance?,
        armAttachment: ArmAttachment,
        cosmetic: MechCosmeticDesign,
    ) {
        buildForearmCore(b, p, armor, armsItem, sideSign = -1f, len = 0.275f, cosmetic = cosmetic)
        val hi = setHi(armsItem, p, cosmetic)
        val acc = setAcc(armsItem, p, cosmetic)

        // Left arm attachments mounted cleanly in forearm local coordinates
        when (armAttachment) {
            ArmAttachment.TWIN_PLASMA_LANCE -> {
                b.addChamferedPrism(
                    -0.078f, 0f, -0.145f,
                    0.036f, 0.062f, 0.032f, 0.054f, 0.245f,
                    p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.96f,
                )
                for (yOff in -1..1 step 2) {
                    b.addSmoothCylinder(
                        -0.105f, yOff * 0.028f, -0.02f,
                        -0.105f, yOff * 0.028f, -0.34f,
                        0.016f, 0.014f,
                        rgb(56, 206, 248), MechPbrMaterial.EMISSIVE_CORE, segments = 16, ao = 1.08f,
                    )
                }
            }
            ArmAttachment.HEAVY_SIEGE_GAUNTLET -> {
                // Twin steel mounting struts anchoring Siege Bunker Shield clear of forearm buckler!
                for (zOff in listOf(-0.075f, -0.205f)) {
                    b.addSmoothCylinder(
                        -0.042f, 0f, zOff,
                        -0.142f, 0f, zOff,
                        0.018f, 0.016f,
                        p.steelColor, MechPbrMaterial.EXPOSED_STEEL, segments = 12, ao = 0.96f,
                    )
                }
                b.addSteppedPlate(
                    -0.155f, 0.01f, -0.145f,
                    0.024f, 0.148f, 0.195f,
                    plateColor = hi, depthDirX = -1f, ao = 1.03f,
                )
                b.addChamferedPrism(
                    -0.182f, 0.01f, -0.235f,
                    0.010f, 0.115f, 0.008f, 0.105f, 0.032f,
                    acc, MechPbrMaterial.PAINTED_METAL, ao = 1.04f,
                )
                b.addChamferedPrism(
                    -0.182f, 0.01f, -0.055f,
                    0.010f, 0.102f, 0.008f, 0.094f, 0.026f,
                    p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, ao = 1.04f,
                )
                for (zOff in -1..1 step 2) {
                    b.addSmoothCylinder(
                        -0.168f, 0.06f, -0.145f + zOff * 0.058f,
                        -0.168f, 0.06f, -0.365f + zOff * 0.022f,
                        0.024f, 0.014f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 14, ao = 1.04f,
                    )
                }
            }
            ArmAttachment.ROTARY_AUTOCANNON -> {}
        }
    }

    private fun buildRightForearm(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        armsItem: EquipmentInstance?,
        cosmetic: MechCosmeticDesign,
    ) {
        buildForearmCore(b, p, armor, armsItem, sideSign = 1f, len = 0.278f, cosmetic = cosmetic)
    }

    private fun buildForearmCore(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armor: ArmorPlating,
        armsItem: EquipmentInstance?,
        sideSign: Float,
        len: Float,
        cosmetic: MechCosmeticDesign,
    ) {
        val arch = armsItem?.visualVariant?.archetype
        val pri = setPri(armsItem, p, armor, cosmetic)
        val hi = setHi(armsItem, p, cosmetic)
        val acc = setAcc(armsItem, p, cosmetic)

        // Elbow rubber bellows coupling + gunmetal structural radius/ulna core
        b.addCorrugatedBellows(
            0f, 0f, -0.02f,
            0f, 0f, -0.085f,
            radius = 0.050f, ribs = 2, ao = 0.82f,
        )
        b.addSmoothCylinder(
            0f, 0f, -0.02f,
            0f, 0f, -len,
            0.042f, 0.036f,
            p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 18, ao = 0.90f,
        )

        when (arch) {
            null -> {
                b.addSmoothCylinder(
                    sideSign * 0.032f, 0f, -0.06f,
                    sideSign * 0.028f, 0f, -len + 0.03f,
                    0.015f, 0.013f,
                    p.steelColor, MechPbrMaterial.EXPOSED_STEEL, segments = 12, ao = 0.98f,
                )
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                b.addChamferedPrism(
                    sideSign * 0.012f, 0f, -len * 0.48f,
                    0.092f, 0.094f, 0.084f, 0.086f, len * 0.68f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.01f,
                )
                b.addSteppedPlate(
                    sideSign * 0.098f, 0f, -len * 0.48f,
                    0.022f, 0.072f, len * 0.34f,
                    plateColor = hi, depthDirX = sideSign, ao = 1.04f,
                )
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                b.addSmoothCylinder(
                    0f, 0f, -len * 0.84f,
                    0f, 0f, -0.07f,
                    0.068f, 0.074f,
                    pri, MechPbrMaterial.PAINTED_METAL, segments = 20, ao = 1.01f,
                )
            }
            else -> {
                // Sleek tapered angular desert-tan armored vambrace wrapping outer forearm
                b.addChamferedPrism(
                    sideSign * 0.014f, 0.004f, -len * 0.48f,
                    0.058f, 0.062f, 0.078f, 0.076f, len * 0.68f,
                    pri, MechPbrMaterial.PAINTED_METAL, ao = 1.03f,
                    chamferFrac = 0.34f, bevelSegs = 4, cornerSegs = 3,
                )
                // Raised outer highlight bevel plate matching the vambrace taper cleanly
                b.addChamferedPrism(
                    sideSign * 0.068f, 0.008f, -len * 0.48f,
                    0.014f, 0.040f, 0.024f, 0.048f, len * 0.50f,
                    hi, MechPbrMaterial.PAINTED_METAL, ao = 1.05f,
                    chamferFrac = 0.32f,
                )
                // Dark gunmetal inner wrist cuff + crisp cyan wrist-vent micro-slit
                b.addChamferedPrism(
                    sideSign * 0.022f, 0.006f, -len * 0.84f,
                    0.052f, 0.056f, 0.056f, 0.058f, 0.044f,
                    p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.82f,
                )
                b.addChamferedPrism(
                    sideSign * 0.066f, 0.012f, -len * 0.84f,
                    0.007f, 0.022f, 0.007f, 0.022f, 0.012f,
                    acc, MechPbrMaterial.EMISSIVE_CORE, ao = 1.12f,
                )
            }
        }

        // Steel wrist collar + gunmetal armored gauntlet palm + curved 3D articulated fingers!
        b.addSmoothCylinder(
            0f, 0f, -len + 0.032f,
            0f, 0f, -len - 0.010f,
            0.042f, 0.038f,
            p.steelColor, MechPbrMaterial.EXPOSED_STEEL, segments = 18, ao = 0.96f,
        )
        b.addChamferedPrism(
            0f, 0.006f, -len - 0.034f,
            0.036f, 0.042f, 0.034f, 0.040f, 0.048f,
            p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.90f,
            chamferFrac = 0.34f,
        )
        // 4 curved segmented metallic fingers curling gently inward toward the palm
        val inwardSign = -sideSign
        for (fIdx in 0 until 4) {
            val fy = 0.030f - fIdx * 0.020f
            val fLen = when (fIdx) {
                0 -> 0.036f; 1 -> 0.040f; 2 -> 0.037f; else -> 0.030f
            }
            b.withLocalTransform(tx = -inwardSign * 0.010f, ty = fy, tz = -len - 0.056f, rollDeg = inwardSign * 22f) {
                b.addChamferedPrism(
                    0f, 0f, -fLen * 0.45f,
                    0.008f, 0.007f, 0.009f, 0.008f, fLen * 0.9f,
                    p.steelColor, MechPbrMaterial.EXPOSED_STEEL, ao = 0.98f,
                    bevelSegs = 2, cornerSegs = 2,
                )
                b.withLocalTransform(tx = 0f, ty = 0f, tz = -fLen * 0.88f, rollDeg = inwardSign * 34f) {
                    b.addChamferedPrism(
                        0f, 0f, -fLen * 0.36f,
                        0.006f, 0.006f, 0.007f, 0.006f, fLen * 0.72f,
                        p.chassisDarkColor, MechPbrMaterial.EXPOSED_STEEL, ao = 0.94f,
                        bevelSegs = 2, cornerSegs = 2,
                    )
                }
            }
        }
        // Opposable articulated metallic thumb
        b.withLocalTransform(tx = inwardSign * 0.028f, ty = 0.038f, tz = -len - 0.038f, pitchDeg = -28f, rollDeg = inwardSign * 32f) {
            b.addChamferedPrism(
                0f, 0f, -0.022f,
                0.008f, 0.009f, 0.010f, 0.010f, 0.044f,
                p.steelColor, MechPbrMaterial.EXPOSED_STEEL, ao = 0.98f,
                bevelSegs = 2, cornerSegs = 2,
            )
        }
    }

    // -------------------------------------------------------------------------
    // EQUIPPED 3D RIGHT-HAND WEAPON (MechBone.WEAPON, origin = hand grip, +Y = forward)
    // -------------------------------------------------------------------------
    private fun buildWeapon(
        b: BoneMeshBuilder,
        p: MechMaterialPalette,
        armAttachment: ArmAttachment,
        weapon: MechWeaponModel,
    ) {
        if (weapon.isDefault) {
            if (armAttachment == ArmAttachment.TWIN_PLASMA_LANCE) {
                // Plasma Lance emitter rifle
                b.addChamferedPrism(
                    0f, -0.02f, 0.052f,
                    0.054f, 0.21f, 0.048f, 0.19f, 0.095f,
                    p.chassisColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.96f,
                )
                b.addChamferedPrism(
                    0f, 0.22f, 0.052f,
                    0.046f, 0.18f, 0.040f, 0.16f, 0.078f,
                    p.primaryColor, MechPbrMaterial.PAINTED_METAL, ao = 1.02f,
                )
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.024f, 0.26f, 0.062f,
                        s * 0.024f, 0.62f, 0.062f,
                        0.014f, 0.013f,
                        p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 16, ao = 1.04f,
                    )
                    b.addEllipsoidOrDome(
                        s * 0.024f, 0.625f, 0.062f,
                        0.016f, 0.018f, 0.016f,
                        rgb(56, 206, 248), MechPbrMaterial.EMISSIVE_CORE, slices = 12, stacks = 6, ao = 1.08f,
                    )
                }
            } else {
                // Default industrial autocannon / heavy cannon
                val isSiege = armAttachment == ArmAttachment.HEAVY_SIEGE_GAUNTLET
                val rW = if (isSiege) 0.062f else 0.048f
                b.addChamferedPrism(
                    0f, 0.05f, 0.056f,
                    rW, 0.26f, rW * 0.9f, 0.24f, if (isSiege) 0.115f else 0.095f,
                    p.primaryColor, MechPbrMaterial.PAINTED_METAL, ao = 1.02f,
                )
                b.addChamferedPrism(
                    0f, -0.02f, 0.024f,
                    0.028f, 0.088f, 0.026f, 0.080f, 0.065f,
                    p.chassisDarkColor, MechPbrMaterial.RUBBER_GASKET, ao = 0.88f,
                )
                b.addSmoothCylinder(
                    0f, 0.28f, 0.058f,
                    0f, if (isSiege) 0.62f else 0.60f, 0.058f,
                    if (isSiege) 0.032f else 0.022f, if (isSiege) 0.028f else 0.020f,
                    p.steelBrightColor, MechPbrMaterial.EXPOSED_STEEL, segments = 20, ao = 1.04f,
                )
                b.addSmoothCylinder(
                    0f, if (isSiege) 0.56f else 0.54f, 0.058f,
                    0f, if (isSiege) 0.64f else 0.62f, 0.058f,
                    if (isSiege) 0.042f else 0.030f, if (isSiege) 0.038f else 0.026f,
                    p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 20, ao = 0.94f,
                )
            }
            return
        }

        // Custom 30 Armory Guns — genuine 3D sculpted hardware per silhouette, feed, optic, muzzle & stock
        val sh = weapon.shape
        val len = sh.barrelLengthScale.coerceIn(0.70f, 1.65f)
        val wid = sh.chassisThicknessScale.coerceIn(0.78f, 1.45f)
        val recHalfY = (0.19f * len).coerceIn(0.14f, 0.28f)
        val recCenterY = 0.06f
        val recZ = 0.056f

        // Ergonomic rubberized pistol grip inside hand
        b.addChamferedPrism(
            0f, -0.02f, 0.015f,
            0.024f, 0.038f, 0.022f, 0.034f, 0.068f,
            p.chassisDarkColor, MechPbrMaterial.RUBBER_GASKET, ao = 0.88f,
        )
        // Main composite receiver block + painted upper shroud
        b.addChamferedPrism(
            0f, recCenterY, recZ - 0.012f,
            0.046f * wid, recHalfY, 0.044f * wid, recHalfY * 0.94f, 0.062f,
            p.weaponSecondary, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.96f,
        )
        b.addChamferedPrism(
            0f, recCenterY + 0.02f, recZ + 0.030f,
            0.042f * wid, recHalfY * 0.86f, 0.036f * wid, recHalfY * 0.78f, 0.044f,
            p.weaponPrimary, MechPbrMaterial.PAINTED_METAL, ao = 1.02f,
        )

        // Stock style
        when (sh.stock) {
            WeaponStockStyle.COUNTERWEIGHT -> {
                b.addChamferedPrism(
                    0f, recCenterY - recHalfY - 0.03f, recZ,
                    0.040f * wid, 0.038f, 0.036f * wid, 0.032f, 0.068f,
                    p.weaponMetal, MechPbrMaterial.EXPOSED_STEEL, ao = 0.98f,
                )
            }
            WeaponStockStyle.HEAVY_PAD, WeaponStockStyle.FOLDED_COMPACT -> {
                b.addChamferedPrism(
                    0f, recCenterY - recHalfY - 0.065f, recZ - 0.005f,
                    0.036f * wid, 0.078f, 0.032f * wid, 0.070f, 0.078f,
                    p.weaponPrimary, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.95f,
                )
            }
            WeaponStockStyle.FINNED_TAIL -> {
                b.addChamferedPrism(
                    0f, recCenterY - recHalfY - 0.075f, recZ + 0.015f,
                    0.018f * wid, 0.088f, 0.012f * wid, 0.068f, 0.084f,
                    p.weaponAccent, MechPbrMaterial.PAINTED_METAL, ao = 1.02f, topShiftY = -0.025f,
                )
            }
            WeaponStockStyle.SKELETON -> {
                b.addSmoothCylinder(
                    0f, recCenterY - recHalfY, recZ + 0.015f,
                    0f, recCenterY - recHalfY - 0.14f, recZ + 0.010f,
                    0.016f, 0.014f,
                    p.weaponMetal, MechPbrMaterial.EXPOSED_STEEL, segments = 12, ao = 1.0f,
                )
                b.addChamferedPrism(
                    0f, recCenterY - recHalfY - 0.145f, recZ - 0.01f,
                    0.024f, 0.018f, 0.020f, 0.016f, 0.068f,
                    p.chassisDarkColor, MechPbrMaterial.RUBBER_GASKET, ao = 0.90f,
                )
            }
        }

        // Barrel silhouette geometry
        val barStartY = recCenterY + recHalfY - 0.02f
        val barEndY = 0.56f + ((len - 1.0f) * 0.44f).coerceIn(-0.14f, 0.34f)
        val barR = (0.020f * wid).coerceIn(0.014f, 0.034f)
        when (sh.silhouette) {
            WeaponSilhouetteStyle.LONG_RIFLE, WeaponSilhouetteStyle.HEAVY_CANNON -> {
                b.addSmoothCylinder(
                    0f, barStartY, recZ + 0.012f,
                    0f, barEndY, recZ + 0.012f,
                    barR, barR * 0.88f,
                    p.weaponMetal, MechPbrMaterial.EXPOSED_STEEL, segments = 18, ao = 1.03f,
                )
            }
            WeaponSilhouetteStyle.TWIN_PARALLEL -> {
                for (s in -1..1 step 2) {
                    b.addSmoothCylinder(
                        s * 0.024f, barStartY, recZ + 0.012f,
                        s * 0.024f, barEndY, recZ + 0.012f,
                        barR * 0.72f, barR * 0.66f,
                        p.weaponMetal, MechPbrMaterial.EXPOSED_STEEL, segments = 14, ao = 1.03f,
                    )
                }
            }
            WeaponSilhouetteStyle.ROTARY_GATLING -> {
                val count = sh.barrelCount.coerceIn(3, 6)
                for (i in 0 until count) {
                    val ang = (i.toFloat() / count) * (2.0 * PI).toFloat()
                    val bx = cos(ang) * 0.026f * wid
                    val bz = sin(ang) * 0.026f * wid + recZ + 0.010f
                    b.addSmoothCylinder(
                        bx, barStartY, bz,
                        bx, barEndY, bz,
                        0.009f, 0.008f,
                        p.weaponMetal, MechPbrMaterial.EXPOSED_STEEL, segments = 10, ao = 1.02f,
                    )
                }
                b.addSmoothCylinder(
                    0f, (barStartY + barEndY) * 0.55f, recZ + 0.010f,
                    0f, (barStartY + barEndY) * 0.55f + 0.032f, recZ + 0.010f,
                    0.042f * wid, 0.042f * wid,
                    p.weaponPrimary, MechPbrMaterial.PAINTED_METAL, segments = 18, ao = 1.0f,
                )
            }
            WeaponSilhouetteStyle.PRISM_EMITTER, WeaponSilhouetteStyle.COIL_ACCELERATOR, WeaponSilhouetteStyle.PROTOTYPE_SPINE -> {
                for (s in -1..1 step 2) {
                    b.addChamferedPrism(
                        s * 0.028f * wid, (barStartY + barEndY) * 0.5f, recZ + 0.010f,
                        0.014f, (barEndY - barStartY) * 0.5f,
                        0.012f, (barEndY - barStartY) * 0.48f, 0.026f,
                        p.weaponPrimary, MechPbrMaterial.PAINTED_METAL, ao = 1.02f,
                    )
                }
                b.addSmoothCylinder(
                    0f, barStartY, recZ + 0.010f,
                    0f, barEndY - 0.02f, recZ + 0.010f,
                    0.014f, 0.012f,
                    p.weaponAccent, MechPbrMaterial.EMISSIVE_CORE, segments = 14, ao = 1.08f,
                )
            }
            WeaponSilhouetteStyle.BULLPUP_CARBINE, WeaponSilhouetteStyle.TRENCH_BLASTER, WeaponSilhouetteStyle.DRUM_SWEEPER -> {
                b.addChamferedPrism(
                    0f, (barStartY + barEndY) * 0.48f, recZ + 0.008f,
                    0.036f * wid, (barEndY - barStartY) * 0.46f,
                    0.032f * wid, (barEndY - barStartY) * 0.44f, 0.068f,
                    p.weaponPrimary, MechPbrMaterial.PAINTED_METAL, ao = 1.02f,
                )
                b.addSmoothCylinder(
                    0f, barEndY - 0.04f, recZ + 0.008f,
                    0f, barEndY + 0.035f, recZ + 0.008f,
                    barR, barR * 0.9f,
                    p.weaponMetal, MechPbrMaterial.EXPOSED_STEEL, segments = 16, ao = 1.04f,
                )
            }
        }

        // Muzzle hardware
        when (sh.muzzle) {
            WeaponMuzzleStyle.SUPPRESSOR_LONG -> {
                b.addSmoothCylinder(
                    0f, barEndY - 0.02f, recZ + 0.012f,
                    0f, barEndY + 0.135f, recZ + 0.012f,
                    barR * 1.45f, barR * 1.40f,
                    p.chassisDarkColor, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 20, ao = 0.94f,
                )
            }
            WeaponMuzzleStyle.FOCUS_LENS -> {
                b.addChamferedPrism(
                    0f, barEndY + 0.018f, recZ + 0.010f,
                    0.034f * wid, 0.026f, 0.028f * wid, 0.022f, 0.042f,
                    p.weaponGlow, MechPbrMaterial.EMISSIVE_CORE, ao = 1.08f,
                )
            }
            WeaponMuzzleStyle.FLARED_CHOKE, WeaponMuzzleStyle.COMPENSATOR_FLAT -> {
                b.addChamferedPrism(
                    0f, barEndY + 0.016f, recZ + 0.012f,
                    barR * 1.85f, 0.034f, barR * 1.65f, 0.030f, barR * 2.1f,
                    p.weaponMetal, MechPbrMaterial.EXPOSED_STEEL, ao = 1.02f,
                )
            }
            WeaponMuzzleStyle.FORKED_PRONG, WeaponMuzzleStyle.FLASH_HIDER -> {
                b.addSmoothCylinder(
                    0f, barEndY - 0.02f, recZ + 0.012f,
                    0f, barEndY + 0.036f, recZ + 0.012f,
                    barR * 1.38f, barR * 1.30f,
                    p.chassisDarkColor, MechPbrMaterial.EXPOSED_STEEL, segments = 16, ao = 0.98f,
                )
            }
        }

        // Feed / Magazine geometry
        when (sh.feed) {
            WeaponFeedStyle.BOX_MAG, WeaponFeedStyle.CURVED_MAG -> {
                b.addChamferedPrism(
                    0f, recCenterY + 0.06f, recZ - 0.088f,
                    0.022f, 0.038f, 0.020f, 0.034f, 0.105f,
                    p.weaponSecondary, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.92f,
                    topShiftY = if (sh.feed == WeaponFeedStyle.CURVED_MAG) -0.024f else 0f,
                )
            }
            WeaponFeedStyle.DRUM_MAG -> {
                b.addSmoothCylinder(
                    0f, recCenterY + 0.04f, recZ - 0.068f,
                    0f, recCenterY + 0.11f, recZ - 0.068f,
                    0.062f, 0.062f,
                    p.weaponSecondary, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 20, ao = 0.94f,
                )
            }
            WeaponFeedStyle.POWER_CELL -> {
                b.addChamferedPrism(
                    0f, recCenterY + 0.07f, recZ - 0.042f,
                    0.026f, 0.062f, 0.022f, 0.056f, 0.036f,
                    p.weaponAccent, MechPbrMaterial.EMISSIVE_CORE, ao = 1.06f,
                )
            }
            WeaponFeedStyle.BELT_BOX, WeaponFeedStyle.TOP_STRIP -> {
                b.addChamferedPrism(
                    0.058f * wid, recCenterY + 0.03f, recZ - 0.015f,
                    0.034f, 0.064f, 0.030f, 0.058f, 0.068f,
                    p.weaponPrimary, MechPbrMaterial.PAINTED_METAL, ao = 0.98f,
                )
            }
        }

        // Optic accessory
        when (sh.optic) {
            WeaponOpticStyle.IRON_SIGHT -> {}
            WeaponOpticStyle.LONG_SCOPE, WeaponOpticStyle.DUAL_RANGE -> {
                b.addSmoothCylinder(
                    0f, recCenterY - 0.05f, recZ + 0.068f,
                    0f, recCenterY + 0.12f, recZ + 0.068f,
                    0.020f, 0.018f,
                    p.weaponSecondary, MechPbrMaterial.COMPOSITE_STRUCTURAL, segments = 16, ao = 0.98f,
                )
                b.addEllipsoidOrDome(
                    0f, recCenterY + 0.122f, recZ + 0.068f,
                    0.016f, 0.009f, 0.016f,
                    p.weaponGlow, MechPbrMaterial.EMISSIVE_CORE, slices = 12, stacks = 6, ao = 1.08f,
                )
            }
            WeaponOpticStyle.HOLO_DOT, WeaponOpticStyle.THERMAL_BLOCK -> {
                b.addChamferedPrism(
                    0f, recCenterY + 0.02f, recZ + 0.058f,
                    0.020f, 0.042f, 0.018f, 0.038f, 0.028f,
                    p.weaponSecondary, MechPbrMaterial.COMPOSITE_STRUCTURAL, ao = 0.98f,
                )
                b.addEllipsoidOrDome(
                    0f, recCenterY + 0.058f, recZ + 0.058f,
                    0.012f, 0.008f, 0.012f,
                    p.weaponAccent, MechPbrMaterial.EMISSIVE_CORE, slices = 10, stacks = 5, ao = 1.08f,
                )
            }
        }
    }
}
