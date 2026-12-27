package com.example.game.render

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Coarse human-readable phase of the desert basin's procedural day/night cycle.
 */
enum class DayPhase {
    NIGHT,
    DAWN,
    MORNING,
    DAY,
    GOLDEN_HOUR,
    DUSK,
}

/**
 * Pure Kotlin procedural day/night lighting controller for the 2.5D desert world.
 *
 * Normalized [timeOfDay] spans [0, 1):
 * - 0.00 = Midnight
 * - 0.25 = Dawn (sunrise in East)
 * - 0.50 = Solar Noon (high overhead)
 * - 0.75 = Dusk (sunset in West)
 *
 * Starts in bright golden mid-morning (~0.38) so the basin opens in crisp daylight
 * and cycles smoothly through golden hour, twilight, moonlit desert night, and dawn.
 * Zero heap allocations occur inside [update] or [recompute].
 */
class DayNightCycle(
    initialTimeOfDay: Float = DEFAULT_START_TIME,
    val cycleDurationSec: Float = DEFAULT_CYCLE_DURATION_SEC,
) {
    var timeOfDay: Float = wrapUnit(initialTimeOfDay)
        private set

    var phase: DayPhase = DayPhase.MORNING
        private set

    // 0f = bright daylight, 1f = deepest moonlit desert night
    var nightFactor: Float = 0f
        private set

    // Intensity for cozy warm lantern / beacon light pools (0f in day, 1f at dusk/night)
    var warmLightIntensity: Float = 0f
        private set

    // 3D unit vector pointing toward the active primary light source (sun or moon)
    var sunDirX: Float = -0.555f
        private set
    var sunDirY: Float = -0.230f
        private set
    var sunDirZ: Float = 0.799f
        private set

    // Dynamic ground cast-shadow offsets per vertical meter (wired to Projection25D)
    var shadowOffsetXPerMeter: Float = 0.82f
        private set
    var shadowOffsetYPerMeter: Float = 0.52f
        private set

    // Multiplier softening cast shadows during twilight/night
    var shadowAlphaScale: Float = 1f
        private set

    // Dynamic ARGB lighting colors (recomputed in place, zero allocation)
    var ambientTintColor: Int = 0
        private set
    var horizonHazeColor: Int = packArgb(66, 240, 194, 148)
        private set
    var directionalGlazeColor: Int = packArgb(34, 255, 232, 178)
        private set
    var characterSunTintColor: Int = packRgb(255, 240, 210)
        private set
    var dustBaseColor: Int = packRgb(234, 206, 162)
        private set
    var starVisibility: Float = 0f
        private set
    var glazeFromLeft: Boolean = true
        private set

    // Internal keyframe table (8 keyframes around 0..1)
    private class Keyframe(
        val t: Float,
        val ambA: Int, val ambR: Int, val ambG: Int, val ambB: Int,
        val hazeA: Int, val hazeR: Int, val hazeG: Int, val hazeB: Int,
        val glazeA: Int, val glazeR: Int, val glazeG: Int, val glazeB: Int,
        val charR: Int, val charG: Int, val charB: Int,
        val dustR: Int, val dustG: Int, val dustB: Int,
        val night: Float,
        val shadowScale: Float,
        val stars: Float,
    )

    private val keyframes = arrayOf(
        // Midnight — crisp readable desert indigo moonlight (never crushed pitch black)
        Keyframe(
            0.00f,
            116, 22, 34, 62,
            118, 18, 28, 56,
            34, 140, 172, 230,
            174, 198, 238,
            112, 126, 152,
            1.00f, 0.36f, 1.00f,
        ),
        // Pre-dawn cool slate twilight
        Keyframe(
            0.19f,
            102, 32, 38, 70,
            112, 54, 48, 86,
            30, 156, 154, 212,
            188, 188, 222,
            132, 134, 156,
            0.84f, 0.42f, 0.72f,
        ),
        // Dawn — warm coral-apricot sunrise glow
        Keyframe(
            0.26f,
            42, 238, 146, 98,
            96, 248, 168, 114,
            44, 255, 196, 134,
            255, 206, 162,
            236, 186, 142,
            0.22f, 0.80f, 0.14f,
        ),
        // Bright Morning — matches classic desert basin warmth
        Keyframe(
            0.38f,
            8, 255, 234, 196,
            66, 240, 194, 148,
            34, 255, 232, 178,
            255, 240, 210,
            234, 206, 162,
            0.00f, 1.00f, 0.00f,
        ),
        // High Noon — crisp clear golden daylight
        Keyframe(
            0.52f,
            10, 255, 248, 226,
            56, 244, 214, 172,
            28, 255, 246, 208,
            255, 246, 224,
            242, 218, 178,
            0.00f, 0.96f, 0.00f,
        ),
        // Golden Hour — rich late-afternoon amber
        Keyframe(
            0.68f,
            34, 242, 170, 96,
            86, 244, 168, 102,
            48, 255, 200, 124,
            255, 210, 152,
            240, 188, 134,
            0.08f, 1.06f, 0.04f,
        ),
        // Dusk — dusty terracotta-violet sunset
        Keyframe(
            0.76f,
            64, 132, 66, 84,
            108, 196, 106, 98,
            40, 240, 134, 108,
            232, 168, 160,
            178, 142, 132,
            0.48f, 0.64f, 0.38f,
        ),
        // Deep Evening Indigo
        Keyframe(
            0.86f,
            108, 26, 36, 66,
            116, 24, 34, 62,
            34, 142, 170, 226,
            178, 198, 236,
            118, 130, 154,
            0.94f, 0.38f, 0.92f,
        ),
    )

    init {
        recompute()
    }

    fun update(dt: Float) {
        val safeDt = dt.coerceIn(0f, 0.05f)
        if (cycleDurationSec > 0.01f) {
            timeOfDay = wrapUnit(timeOfDay + safeDt / cycleDurationSec)
        }
        recompute()
    }

    fun setTimeOfDay(normalizedTime: Float) {
        timeOfDay = wrapUnit(normalizedTime)
        recompute()
    }

    private fun recompute() {
        val t = timeOfDay

        // 1. Find bracketing keyframes with wrap-around from last -> first
        var prevIdx = keyframes.size - 1
        var nextIdx = 0
        for (i in keyframes.indices) {
            if (keyframes[i].t <= t) {
                prevIdx = i
                nextIdx = (i + 1) % keyframes.size
            }
        }
        val a = keyframes[prevIdx]
        val b = keyframes[nextIdx]
        val span = if (b.t > a.t) (b.t - a.t) else (1f - a.t + b.t)
        val raw = if (span > 1e-4f) {
            val delta = if (t >= a.t) (t - a.t) else (1f - a.t + t)
            (delta / span).coerceIn(0f, 1f)
        } else {
            0f
        }
        // Smoothstep easing prevents harsh linear slope changes at dawn/dusk
        val u = raw * raw * (3f - 2f * raw)

        ambientTintColor = lerpArgb(a.ambA, a.ambR, a.ambG, a.ambB, b.ambA, b.ambR, b.ambG, b.ambB, u)
        horizonHazeColor = lerpArgb(a.hazeA, a.hazeR, a.hazeG, a.hazeB, b.hazeA, b.hazeR, b.hazeG, b.hazeB, u)
        directionalGlazeColor = lerpArgb(a.glazeA, a.glazeR, a.glazeG, a.glazeB, b.glazeA, b.glazeR, b.glazeG, b.glazeB, u)
        characterSunTintColor = lerpRgb(a.charR, a.charG, a.charB, b.charR, b.charG, b.charB, u)
        dustBaseColor = lerpRgb(a.dustR, a.dustG, a.dustB, b.dustR, b.dustG, b.dustB, u)

        nightFactor = a.night + (b.night - a.night) * u
        warmLightIntensity = ((nightFactor - 0.16f) / 0.62f).coerceIn(0f, 1f)
        shadowAlphaScale = a.shadowScale + (b.shadowScale - a.shadowScale) * u
        starVisibility = a.stars + (b.stars - a.stars) * u

        phase = when {
            t < 0.20f || t >= 0.84f -> DayPhase.NIGHT
            t < 0.30f -> DayPhase.DAWN
            t < 0.44f -> DayPhase.MORNING
            t < 0.62f -> DayPhase.DAY
            t < 0.72f -> DayPhase.GOLDEN_HOUR
            else -> DayPhase.DUSK
        }

        // 2. Smooth orbital sun arc (day: 0.22..0.78) transitioning cleanly to moon arc (night)
        val isDayArc = t in 0.22f..0.78f
        val arcProgress = if (isDayArc) {
            (t - 0.22f) / 0.56f // 0 = East sunrise, 0.5 = South-overhead noon, 1 = West sunset
        } else {
            val nt = if (t > 0.78f) (t - 0.78f) else (t + 0.22f)
            (nt / 0.44f).coerceIn(0f, 1f)
        }

        // Azimuth swings smoothly across the sky (West-to-East shadow sweep during day)
        val elevAngle = (0.28f + 0.96f * sin(arcProgress * PI.toFloat())) // stays comfortably elevated
        val horizCos = cos(arcProgress * PI.toFloat()) // +1 east morning -> 0 noon -> -1 west evening
        val rawX = if (isDayArc) -horizCos * 0.86f else horizCos * 0.52f
        val rawY = -0.30f - 0.12f * sin(arcProgress * PI.toFloat())
        val rawZ = sin(elevAngle).coerceIn(0.45f, 0.95f)

        val len = sqrt(rawX * rawX + rawY * rawY + rawZ * rawZ).coerceAtLeast(1e-4f)
        sunDirX = rawX / len
        sunDirY = rawY / len
        sunDirZ = rawZ / len
        glazeFromLeft = sunDirX <= 0f

        // Ground shadow offset extends strictly opposite the primary light's horizontal direction
        val invZ = (0.82f / sunDirZ.coerceAtLeast(0.55f)).coerceIn(0.75f, 1.32f)
        shadowOffsetXPerMeter = (-sunDirX * invZ * 1.15f).coerceIn(-1.15f, 1.15f)
        shadowOffsetYPerMeter = (abs(sunDirY) * invZ * 1.05f).coerceIn(0.28f, 0.78f)
    }

    private fun lerpArgb(
        a0: Int, r0: Int, g0: Int, b0: Int,
        a1: Int, r1: Int, g1: Int, b1: Int,
        u: Float,
    ): Int {
        val inv = 1f - u
        return packArgb(
            (a0 * inv + a1 * u).toInt().coerceIn(0, 255),
            (r0 * inv + r1 * u).toInt().coerceIn(0, 255),
            (g0 * inv + g1 * u).toInt().coerceIn(0, 255),
            (b0 * inv + b1 * u).toInt().coerceIn(0, 255),
        )
    }

    private fun lerpRgb(
        r0: Int, g0: Int, b0: Int,
        r1: Int, g1: Int, b1: Int,
        u: Float,
    ): Int {
        val inv = 1f - u
        return packRgb(
            (r0 * inv + r1 * u).toInt().coerceIn(0, 255),
            (g0 * inv + g1 * u).toInt().coerceIn(0, 255),
            (b0 * inv + b1 * u).toInt().coerceIn(0, 255),
        )
    }

    companion object {
        const val DEFAULT_START_TIME = 0.38f        // Crisp sunlit morning start
        const val DEFAULT_CYCLE_DURATION_SEC = 180f // Full 24h cycle in 3 minutes

        fun wrapUnit(v: Float): Float {
            val r = v % 1f
            return if (r < 0f) r + 1f else r
        }

        private fun packArgb(a: Int, r: Int, g: Int, b: Int): Int =
            ((a and 0xFF) shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)

        private fun packRgb(r: Int, g: Int, b: Int): Int =
            (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
    }
}
