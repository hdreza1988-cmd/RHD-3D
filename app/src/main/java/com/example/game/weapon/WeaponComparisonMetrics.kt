package com.example.game.weapon

import kotlin.math.roundToInt

/**
 * Normalized `[0f, 1f]` combat comparison profile across the three core gun axes:
 * Damage, Fire Rate, and Range.
 */
data class WeaponCombatProfile(
    val damageNormalized: Float,
    val fireRateNormalized: Float,
    val rangeNormalized: Float,
    val damageScore: Int,
    val fireRateShotsPerSec: Float,
    val rangeMeters: Float,
)

/**
 * Aggregated Damage / Fire Rate / Range profile for one of the 5 [WeaponArchetype]s,
 * computed directly across its 6 models in [MechWeaponCatalog].
 */
data class ArchetypeCombatSummary(
    val archetype: WeaponArchetype,
    val profile: WeaponCombatProfile,
)

enum class GunChartMode(val shortLabel: String) {
    RADAR("RADAR"),
    BAR("BAR"),
}

/**
 * Pure-Kotlin metrics engine deriving normalized Damage, Fire Rate, and Range profiles
 * for individual [MechWeaponModel]s and all 5 [WeaponArchetype] averages.
 */
object WeaponComparisonMetrics {
    private const val MAX_SHOTS_PER_SEC = 12.5f // W-06 Omega Storm Minigun (1 / 0.08s)
    private const val MAX_RANGE_METERS = 95.0f // W-18 Horizon Zero Rail-Sniper (50m/s * 1.90s)
    private const val BASE_LASER_BEAM_RANGE_METERS = 34.0f

    fun profileFor(weapon: MechWeaponModel): WeaponCombatProfile {
        val shotsPerSec = 1f / weapon.fireCooldownSec.coerceAtLeast(0.05f)
        val fireRateNorm = (shotsPerSec / MAX_SHOTS_PER_SEC).coerceIn(0.08f, 1f)

        val rangeMeters = effectiveRangeMeters(weapon)
        val rangeNorm = (rangeMeters / MAX_RANGE_METERS).coerceIn(0.08f, 1f)

        val damageNorm = normalizedDamage(weapon)
        val damageScore = (damageNorm * 100f).roundToInt()

        return WeaponCombatProfile(
            damageNormalized = damageNorm,
            fireRateNormalized = fireRateNorm,
            rangeNormalized = rangeNorm,
            damageScore = damageScore,
            fireRateShotsPerSec = shotsPerSec,
            rangeMeters = rangeMeters,
        )
    }

    val archetypeSummaries: List<ArchetypeCombatSummary> by lazy {
        WeaponArchetype.entries.map { archetype ->
            val models = MechWeaponCatalog.all.filter { it.archetype == archetype }
            val profiles = models.map(::profileFor)
            val count = profiles.size.coerceAtLeast(1).toFloat()
            val avgDmg = (profiles.sumOf { it.damageNormalized.toDouble() } / count).toFloat().coerceIn(0f, 1f)
            val avgRof = (profiles.sumOf { it.fireRateNormalized.toDouble() } / count).toFloat().coerceIn(0f, 1f)
            val avgRng = (profiles.sumOf { it.rangeNormalized.toDouble() } / count).toFloat().coerceIn(0f, 1f)
            val avgRps = (profiles.sumOf { it.fireRateShotsPerSec.toDouble() } / count).toFloat()
            val avgMeters = (profiles.sumOf { it.rangeMeters.toDouble() } / count).toFloat()
            ArchetypeCombatSummary(
                archetype = archetype,
                profile = WeaponCombatProfile(
                    damageNormalized = avgDmg,
                    fireRateNormalized = avgRof,
                    rangeNormalized = avgRng,
                    damageScore = (avgDmg * 100f).roundToInt(),
                    fireRateShotsPerSec = avgRps,
                    rangeMeters = avgMeters,
                ),
            )
        }
    }

    fun summaryFor(archetype: WeaponArchetype): ArchetypeCombatSummary =
        archetypeSummaries.first { it.archetype == archetype }

    private fun effectiveRangeMeters(weapon: MechWeaponModel): Float {
        return if (weapon.archetype == WeaponArchetype.LASER) {
            val bonus = when (weapon.trait) {
                WeaponTrait.PIERCE_BEAM, WeaponTrait.PRISM_SPLIT -> 10f
                WeaponTrait.CRYO_LANCE -> 4f
                else -> 0f
            }
            BASE_LASER_BEAM_RANGE_METERS + bonus
        } else {
            weapon.projectileSpeedMps * weapon.boltLifetimeSec
        }
    }

    private fun normalizedDamage(weapon: MechWeaponModel): Float {
        val archetypeScale = when (weapon.archetype) {
            WeaponArchetype.SNIPER -> 1.00f
            WeaponArchetype.SCATTER -> (0.88f + weapon.pelletsPerShot * 0.024f).coerceAtMost(1.00f)
            WeaponArchetype.LASER -> 0.86f
            WeaponArchetype.MAGAZINE -> 0.82f
            WeaponArchetype.AUTOMATIC -> 0.68f
        }
        return (weapon.firepowerRating * archetypeScale).coerceIn(0.10f, 1.00f)
    }
}
