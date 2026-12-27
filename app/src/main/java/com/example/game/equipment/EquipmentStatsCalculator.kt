package com.example.game.equipment

import kotlin.math.roundToInt

/**
 * Deterministic effective attributes for the industrial mech computed from base chassis stats,
 * all five equipped equipment pieces (slot + rarity + level + set focus), and cumulative set bonuses.
 */
data class MechAttributes(
    val maxDurability: Float,
    val armor: Float,
    val damageMitigationPct: Float,
    val movementSpeedMps: Float,
    val mechanicalStability: Float,
    val recoveryRatePerSec: Float,
) {
    operator fun minus(other: MechAttributes): MechAttributes = MechAttributes(
        maxDurability = maxDurability - other.maxDurability,
        armor = armor - other.armor,
        damageMitigationPct = damageMitigationPct - other.damageMitigationPct,
        movementSpeedMps = movementSpeedMps - other.movementSpeedMps,
        mechanicalStability = mechanicalStability - other.mechanicalStability,
        recoveryRatePerSec = recoveryRatePerSec - other.recoveryRatePerSec,
    )
}

data class SetBonusTier(
    val requiredPieces: Int,
    val title: String,
    val summary: String,
    val durabilityBonus: Float = 0f,
    val armorBonus: Float = 0f,
    val mitigationPctBonus: Float = 0f,
    val speedBonusMps: Float = 0f,
    val stabilityBonus: Float = 0f,
    val recoveryPerSecBonus: Float = 0f,
)

data class SetBonusStatus(
    val set: EquipmentSet,
    val equippedCount: Int,
    val activeTiers: List<SetBonusTier>,
    val nextBonusTier: SetBonusTier?,
    val isCompleteSet: Boolean,
) {
    val activeBonusesSummary: String
        get() = if (activeTiers.isEmpty()) {
            "No active bonus (need 2 pieces)"
        } else {
            activeTiers.joinToString(" • ") { "${it.requiredPieces}pc: ${it.summary}" }
        }

    val nextBonusSummary: String
        get() = when {
            isCompleteSet -> "Complete 5/5 Set Mastered"
            nextBonusTier != null -> "Next ${nextBonusTier.requiredPieces}pc: ${nextBonusTier.summary}"
            else -> ""
        }
}

data class EquipmentEvaluation(
    val attributes: MechAttributes,
    val setStatuses: List<SetBonusStatus>,
    val activeSetStatuses: List<SetBonusStatus>,
)

data class EquipmentComparison(
    val current: MechAttributes,
    val candidate: MechAttributes,
    val delta: MechAttributes,
)

object EquipmentStatsCalculator {

    val baseAttributes = MechAttributes(
        maxDurability = 1000f,
        armor = 80f,
        damageMitigationPct = 8f,
        movementSpeedMps = 6.20f,
        mechanicalStability = 50f,
        recoveryRatePerSec = 6.0f,
    )

    private val setTierTable: Map<EquipmentSet, List<SetBonusTier>> = mapOf(
        EquipmentSet.VANGUARD to listOf(
            SetBonusTier(2, "Field Chassis Seal", "+120 Durability & +22 Armor", durabilityBonus = 120f, armorBonus = 22f),
            SetBonusTier(3, "Balanced Hydraulics", "+10 Stability & +0.20 m/s Speed", stabilityBonus = 10f, speedBonusMps = 0.20f),
            SetBonusTier(4, "Patrol Capacitor", "+2.5/s Recovery & +4% Mitigation", recoveryPerSecBonus = 2.5f, mitigationPctBonus = 4f),
            SetBonusTier(5, "Vanguard Prime Protocol", "+220 Durability, +35 Armor & +0.25 m/s", durabilityBonus = 220f, armorBonus = 35f, speedBonusMps = 0.25f),
        ),
        EquipmentSet.AEGIS to listOf(
            SetBonusTier(2, "Reactive Bulwark", "+180 Durability & +42 Armor", durabilityBonus = 180f, armorBonus = 42f),
            SetBonusTier(3, "Shock Brace Frame", "+18 Stability & +5% Mitigation", stabilityBonus = 18f, mitigationPctBonus = 5f),
            SetBonusTier(4, "Citadel Plating", "+260 Durability & +65 Armor", durabilityBonus = 260f, armorBonus = 65f),
            SetBonusTier(5, "Aegis Fortress Core", "+9% Mitigation & +22 Stability", mitigationPctBonus = 9f, stabilityBonus = 22f),
        ),
        EquipmentSet.PHANTOM to listOf(
            SetBonusTier(2, "Aero Servo Boost", "+0.40 m/s Speed & +6 Stability", speedBonusMps = 0.40f, stabilityBonus = 6f),
            SetBonusTier(3, "Lightweight Alloy", "+0.35 m/s Speed & +2.5/s Recovery", speedBonusMps = 0.35f, recoveryPerSecBonus = 2.5f),
            SetBonusTier(4, "Kinetic Thrusters", "+140 Durability & +4% Mitigation", durabilityBonus = 140f, mitigationPctBonus = 4f),
            SetBonusTier(5, "Phantom Overdrive", "+0.50 m/s Speed & +16 Stability", speedBonusMps = 0.50f, stabilityBonus = 16f),
        ),
        EquipmentSet.SENTINEL to listOf(
            SetBonusTier(2, "Self-Repair Lattice", "+4.5/s Recovery & +110 Durability", recoveryPerSecBonus = 4.5f, durabilityBonus = 110f),
            SetBonusTier(3, "Gyro Damper Array", "+16 Stability & +30 Armor", stabilityBonus = 16f, armorBonus = 30f),
            SetBonusTier(4, "Aux Reactor Loop", "+6.0/s Recovery & +5% Mitigation", recoveryPerSecBonus = 6.0f, mitigationPctBonus = 5f),
            SetBonusTier(5, "Sentinel Bastion Loop", "+200 Durability, +45 Armor & +7.0/s Recovery", durabilityBonus = 200f, armorBonus = 45f, recoveryPerSecBonus = 7.0f),
        ),
    )

    fun tiersForSet(set: EquipmentSet): List<SetBonusTier> = setTierTable.getValue(set)

    /**
     * Computes single-piece attribute contribution for an [EquipmentInstance].
     */
    fun computeItemContribution(item: EquipmentInstance): MechAttributes {
        val level = item.clampedLevel
        val rarityScale = item.rarity.statMultiplier
        val levelScale = 1f + (level - 1) * 0.065f
        val mult = rarityScale * levelScale

        // Slot-specific mechanical contribution weights
        var dur = when (item.slot) {
            EquipmentSlot.CORE -> 140f
            EquipmentSlot.LEGS -> 105f
            EquipmentSlot.HELMET -> 75f
            EquipmentSlot.ARMS -> 80f
            EquipmentSlot.FEET -> 70f
        } * mult

        var arm = when (item.slot) {
            EquipmentSlot.CORE -> 34f
            EquipmentSlot.LEGS -> 24f
            EquipmentSlot.ARMS -> 20f
            EquipmentSlot.HELMET -> 18f
            EquipmentSlot.FEET -> 18f
        } * mult

        var mit = when (item.slot) {
            EquipmentSlot.CORE -> 2.8f
            EquipmentSlot.LEGS -> 1.8f
            EquipmentSlot.HELMET -> 1.4f
            EquipmentSlot.ARMS -> 1.3f
            EquipmentSlot.FEET -> 1.2f
        } * (0.78f + item.rarity.visualTier * 0.16f + (level - 1) * 0.025f)

        var spd = when (item.slot) {
            EquipmentSlot.FEET -> 0.14f
            EquipmentSlot.LEGS -> 0.10f
            EquipmentSlot.CORE -> 0.03f
            EquipmentSlot.HELMET -> 0.02f
            EquipmentSlot.ARMS -> 0.01f
        } * (0.85f + item.rarity.visualTier * 0.08f + (level - 1) * 0.01f)

        var stab = when (item.slot) {
            EquipmentSlot.FEET -> 12f
            EquipmentSlot.LEGS -> 11f
            EquipmentSlot.ARMS -> 10f
            EquipmentSlot.HELMET -> 9f
            EquipmentSlot.CORE -> 8f
        } * mult * 0.68f

        var rec = when (item.slot) {
            EquipmentSlot.CORE -> 1.8f
            EquipmentSlot.HELMET -> 1.2f
            EquipmentSlot.ARMS -> 0.7f
            EquipmentSlot.LEGS -> 0.7f
            EquipmentSlot.FEET -> 0.5f
        } * mult

        // Set identity tuning per piece
        when (item.set) {
            EquipmentSet.VANGUARD -> {
                dur *= 1.06f
                arm *= 1.05f
                stab *= 1.05f
            }
            EquipmentSet.AEGIS -> {
                dur *= 1.22f
                arm *= 1.32f
                mit *= 1.25f
                spd *= 0.45f
                stab *= 1.15f
            }
            EquipmentSet.PHANTOM -> {
                dur *= 0.86f
                arm *= 0.82f
                spd *= 1.85f
                stab *= 1.08f
                rec *= 1.10f
            }
            EquipmentSet.SENTINEL -> {
                dur *= 1.04f
                arm *= 1.02f
                stab *= 1.18f
                rec *= 1.48f
            }
        }

        return MechAttributes(
            maxDurability = dur.roundToInt().toFloat(),
            armor = arm.roundToInt().toFloat(),
            damageMitigationPct = mit,
            movementSpeedMps = spd,
            mechanicalStability = stab.roundToInt().toFloat(),
            recoveryRatePerSec = rec,
        )
    }

    /**
     * Evaluates the active equipped pieces strictly from [equippedBySlot] (inventory items never count).
     */
    fun evaluate(equippedBySlot: Map<EquipmentSlot, EquipmentInstance?>): EquipmentEvaluation {
        var dur = baseAttributes.maxDurability
        var arm = baseAttributes.armor
        var mit = baseAttributes.damageMitigationPct
        var spd = baseAttributes.movementSpeedMps
        var stab = baseAttributes.mechanicalStability
        var rec = baseAttributes.recoveryRatePerSec

        val setCounts = mutableMapOf<EquipmentSet, Int>()
        for (slot in EquipmentSlot.entries) {
            val item = equippedBySlot[slot] ?: continue
            setCounts[item.set] = (setCounts[item.set] ?: 0) + 1
            val c = computeItemContribution(item)
            dur += c.maxDurability
            arm += c.armor
            mit += c.damageMitigationPct
            spd += c.movementSpeedMps
            stab += c.mechanicalStability
            rec += c.recoveryRatePerSec
        }

        val allStatuses = EquipmentSet.entries.map { set ->
            val count = setCounts[set] ?: 0
            val tiers = tiersForSet(set)
            // Cumulative activation at 2, 3, 4, 5 equipped pieces; evaluated once per set
            val active = tiers.filter { count >= it.requiredPieces }
            val next = tiers.firstOrNull { count < it.requiredPieces }
            SetBonusStatus(
                set = set,
                equippedCount = count,
                activeTiers = active,
                nextBonusTier = next,
                isCompleteSet = count >= 5,
            )
        }

        for (status in allStatuses) {
            for (tier in status.activeTiers) {
                dur += tier.durabilityBonus
                arm += tier.armorBonus
                mit += tier.mitigationPctBonus
                spd += tier.speedBonusMps
                stab += tier.stabilityBonus
                rec += tier.recoveryPerSecBonus
            }
        }

        val effective = MechAttributes(
            maxDurability = dur.roundToInt().toFloat(),
            armor = arm.roundToInt().toFloat(),
            damageMitigationPct = mit.coerceIn(0f, 68f),
            movementSpeedMps = spd.coerceIn(5.0f, 8.2f),
            mechanicalStability = stab.roundToInt().toFloat(),
            recoveryRatePerSec = rec,
        )

        return EquipmentEvaluation(
            attributes = effective,
            setStatuses = allStatuses,
            activeSetStatuses = allStatuses.filter { it.equippedCount > 0 },
        )
    }

    fun evaluate(snapshot: EquippedEquipmentSnapshot): EquipmentEvaluation =
        evaluate(snapshot.toSlotMap())

    fun compareCandidate(
        currentEquipped: Map<EquipmentSlot, EquipmentInstance?>,
        candidate: EquipmentInstance,
    ): EquipmentComparison {
        val curEval = evaluate(currentEquipped)
        val candMap = currentEquipped.toMutableMap().apply {
            this[candidate.slot] = candidate
        }
        val candEval = evaluate(candMap)
        return EquipmentComparison(
            current = curEval.attributes,
            candidate = candEval.attributes,
            delta = candEval.attributes - curEval.attributes,
        )
    }
}
