package com.example.game.character

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.roundToInt
import kotlin.math.sin

enum class LocomotionState {
    IDLE,
    WALK,
    RUN,
}

enum class FacingDirection8(val label: String) {
    E("E"),
    SE("SE"),
    S("S"),
    SW("SW"),
    W("W"),
    NW("NW"),
    N("N"),
    NE("NE");

    companion object {
        fun fromAngleRad(angleRad: Float): FacingDirection8 {
            val normalized = ((angleRad % (2f * PI.toFloat())) + 2f * PI.toFloat()) % (2f * PI.toFloat())
            val sector = ((normalized / (PI.toFloat() / 4f)).roundToInt()) and 7
            return entries[sector]
        }
    }
}

/**
 * Animated pose snapshot computed each simulation frame for CharacterArtwork.
 */
data class CharacterPose(
    val facingAngleRad: Float = (PI * 0.5).toFloat(), // Start facing South toward viewer slightly, then North? Let's face N-NE (-PI/2) or S? We start facing North toward Red Spire!
    val facing8: FacingDirection8 = FacingDirection8.N,
    val locomotion: LocomotionState = LocomotionState.IDLE,
    val speedRatio: Float = 0f,
    val turnRate: Float = 0f,
    val stridePhase: Float = 0f,
    val breathPhase: Float = 0f,
    val bodyBobMeters: Float = 0f,
    val torsoLean: Float = 0f,
    val torsoTwist: Float = 0f,
    val leftLegSwing: Float = 0f,
    val rightLegSwing: Float = 0f,
    val leftLegLift: Float = 0f,
    val rightLegLift: Float = 0f,
    val leftArmSwing: Float = 0f,
    val rightArmSwing: Float = 0f,
    val backpackBounce: Float = 0f,
    val scarfLagX: Float = 0f,
    val scarfLagY: Float = 0f,
    val scarfFlutter: Float = 0f,
    val activePoseBlend: Float = 0f,
    val transitionPulse: Float = 0f,
    val isActivatingTransition: Boolean = true,
    val fireRecoil: Float = 0f,
    val reloadProgress: Float = 0f,
)

/**
 * Drives smooth idle breathing, walk/run gait cycles, turning interpolation,
 * backpack bounce, scarf trail physics, and footstep dust timing.
 */
class CharacterAnimator {
    var facingAngleRad: Float = (-PI * 0.5).toFloat() // Facing North toward the Red Spire on spawn
        private set

    private var stridePhase: Float = 0f
    private var breathPhase: Float = 0f
    private var lastFootstepHalfCycle: Int = 0
    private var smoothSpeedRatio: Float = 0f
    private var smoothTurnRate: Float = 0f
    private var scarfLagX: Float = 0f
    private var scarfLagY: Float = 0f
    private var rawActiveBlend: Float = 0f
    private var wasActivePose: Boolean = false
    private var transitionTimer: Float = 0f
    private var transitionDuration: Float = 0.42f
    private var isActivatingTransition: Boolean = true
    private var fireRecoilTimer: Float = 0f
    private val fireRecoilDuration: Float = 0.20f

    var pose: CharacterPose = CharacterPose(
        facingAngleRad = facingAngleRad,
        facing8 = FacingDirection8.fromAngleRad(facingAngleRad),
    )
        private set

    fun reset(initialAngleRad: Float = (-PI * 0.5).toFloat()) {
        facingAngleRad = initialAngleRad
        stridePhase = 0f
        breathPhase = 0f
        lastFootstepHalfCycle = 0
        smoothSpeedRatio = 0f
        smoothTurnRate = 0f
        scarfLagX = 0f
        scarfLagY = 0f
        rawActiveBlend = 0f
        wasActivePose = false
        transitionTimer = 0f
        transitionDuration = 0.42f
        isActivatingTransition = true
        fireRecoilTimer = 0f
        pose = CharacterPose(
            facingAngleRad = facingAngleRad,
            facing8 = FacingDirection8.fromAngleRad(facingAngleRad),
        )
    }

    /**
     * Triggers brief weapon recoil & muzzle flash when the player manually fires.
     */
    fun triggerFireRecoil() {
        fireRecoilTimer = fireRecoilDuration
    }

    /**
     * Advances character animation and returns true when a footstep plants on the ground
     * (used to emit subtle desert dust puffs).
     */
    fun update(
        dt: Float,
        vx: Float,
        vy: Float,
        maxSpeed: Float,
        reloadProgress: Float = 0f,
    ): Boolean {
        val safeDt = dt.coerceIn(0f, 0.05f)
        val speed = hypot(vx, vy)
        val targetSpeedRatio = if (maxSpeed > 0.01f) (speed / maxSpeed).coerceIn(0f, 1.15f) else 0f

        smoothSpeedRatio += (targetSpeedRatio - smoothSpeedRatio) * (1f - kotlin.math.exp(-12f * safeDt))

        // Smooth turning toward velocity vector using shortest angular arc
        if (speed > 0.18f) {
            val targetAngle = atan2(vy, vx)
            val delta = wrapAnglePi(targetAngle - facingAngleRad)
            val turnSpeed = 13.5f
            val step = delta * (1f - kotlin.math.exp(-turnSpeed * safeDt))
            facingAngleRad = wrapAnglePi(facingAngleRad + step)
            val rawTurnRate = (delta / PI.toFloat()).coerceIn(-1f, 1f)
            smoothTurnRate += (rawTurnRate - smoothTurnRate) * (1f - kotlin.math.exp(-10f * safeDt))
        } else {
            smoothTurnRate *= (1f - (1f - kotlin.math.exp(-10f * safeDt))).coerceIn(0f, 1f)
            smoothTurnRate = if (abs(smoothTurnRate) < 0.005f) 0f else smoothTurnRate
        }

        val locomotion = when {
            smoothSpeedRatio < 0.08f -> LocomotionState.IDLE
            smoothSpeedRatio < 0.62f -> LocomotionState.WALK
            else -> LocomotionState.RUN
        }

        // Smooth cosmetic relaxed <-> active pose transition (does not alter speed or turning)
        val isActiveTarget = locomotion != LocomotionState.IDLE
        if (isActiveTarget != wasActivePose) {
            wasActivePose = isActiveTarget
            isActivatingTransition = isActiveTarget
            transitionDuration = if (isActiveTarget) 0.42f else 0.36f
            transitionTimer = transitionDuration
        }
        val targetActiveBlend = if (isActiveTarget) 1f else 0f
        val blendSpeed = if (isActiveTarget) 9.5f else 6.0f
        rawActiveBlend += (targetActiveBlend - rawActiveBlend) * (1f - kotlin.math.exp(-blendSpeed * safeDt))
        if (abs(targetActiveBlend - rawActiveBlend) < 0.002f) {
            rawActiveBlend = targetActiveBlend
        }
        // Smoothstep easing gives a natural, grounded settle at both ends of the transition
        val smoothActiveBlend = rawActiveBlend * rawActiveBlend * (3f - 2f * rawActiveBlend)

        var transitionPulse = 0f
        if (transitionTimer > 0f) {
            transitionTimer = (transitionTimer - safeDt).coerceAtLeast(0f)
            val normProgress = 1f - (transitionTimer / transitionDuration)
            // Brief crisp peak early in transition, then gentle decay
            transitionPulse = (sin(normProgress * PI.toFloat()) * (1f - normProgress * 0.35f)).coerceIn(0f, 1f)
            if (!isActivatingTransition) {
                transitionPulse *= 0.68f
            }
        }

        if (fireRecoilTimer > 0f) {
            fireRecoilTimer = (fireRecoilTimer - safeDt).coerceAtLeast(0f)
        }
        val fireRecoil = (fireRecoilTimer / fireRecoilDuration).coerceIn(0f, 1f)

        breathPhase += safeDt * 2.5f

        val cycleFreq = when (locomotion) {
            LocomotionState.IDLE -> 0f
            LocomotionState.WALK -> 7.6f + smoothSpeedRatio * 2.8f
            LocomotionState.RUN -> 11.2f + (smoothSpeedRatio - 0.6f) * 4.5f
        }

        var footstepTriggered = false
        if (locomotion != LocomotionState.IDLE) {
            stridePhase += safeDt * cycleFreq
            val halfCycle = (stridePhase / PI.toFloat()).toInt()
            if (halfCycle != lastFootstepHalfCycle) {
                lastFootstepHalfCycle = halfCycle
                footstepTriggered = true
            }
        } else {
            // Settle stride smoothly back to neutral stance
            val sinVal = sin(stridePhase)
            stridePhase -= sinVal * (safeDt * 6.5f)
        }

        val strideAmp = when (locomotion) {
            LocomotionState.IDLE -> smoothSpeedRatio * 0.1f
            LocomotionState.WALK -> 0.58f + smoothSpeedRatio * 0.3f
            LocomotionState.RUN -> 0.92f + (smoothSpeedRatio - 0.6f) * 0.35f
        }.coerceIn(0f, 1.15f)

        val legSin = sin(stridePhase)
        val legCos = cos(stridePhase)

        // Opposite limbs swing naturally; lift peaks mid-stride
        val leftLegSwing = legSin * strideAmp
        val rightLegSwing = -legSin * strideAmp
        val leftLegLift = maxOf(0f, legCos) * strideAmp * 0.24f
        val rightLegLift = maxOf(0f, -legCos) * strideAmp * 0.24f

        val leftArmSwing = -legSin * strideAmp * 0.85f
        val rightArmSwing = legSin * strideAmp * 0.85f

        val bodyBob = when (locomotion) {
            LocomotionState.IDLE -> sin(breathPhase) * 0.022f
            LocomotionState.WALK -> abs(legSin) * 0.055f + sin(breathPhase) * 0.01f
            LocomotionState.RUN -> abs(legSin) * 0.105f
        }

        val torsoLean = when (locomotion) {
            LocomotionState.IDLE -> 0.04f * smoothActiveBlend
            LocomotionState.WALK -> 0.10f * smoothSpeedRatio + 0.05f * smoothActiveBlend
            LocomotionState.RUN -> 0.26f * smoothSpeedRatio.coerceAtMost(1f) + 0.04f * smoothActiveBlend
        }

        val torsoTwist = -legSin * strideAmp * 0.14f + smoothActiveBlend * 0.03f
        val backpackBounce = abs(legSin) * strideAmp * 0.048f

        // Trailing scarf lag opposite movement vector
        val targetLagX = (-vx / maxSpeed.coerceAtLeast(1f)) * 0.42f
        val targetLagY = (-vy / maxSpeed.coerceAtLeast(1f)) * 0.42f
        val scarfAlpha = 1f - kotlin.math.exp(-9f * safeDt)
        scarfLagX += (targetLagX - scarfLagX) * scarfAlpha
        scarfLagY += (targetLagY - scarfLagY) * scarfAlpha
        val flutter = sin(breathPhase * 2.2f + stridePhase * 0.9f) * (0.04f + smoothSpeedRatio * 0.12f + transitionPulse * 0.06f)

        pose = CharacterPose(
            facingAngleRad = facingAngleRad,
            facing8 = FacingDirection8.fromAngleRad(facingAngleRad),
            locomotion = locomotion,
            speedRatio = smoothSpeedRatio,
            turnRate = smoothTurnRate,
            stridePhase = stridePhase,
            breathPhase = breathPhase,
            bodyBobMeters = bodyBob,
            torsoLean = torsoLean,
            torsoTwist = torsoTwist,
            leftLegSwing = leftLegSwing,
            rightLegSwing = rightLegSwing,
            leftLegLift = leftLegLift,
            rightLegLift = rightLegLift,
            leftArmSwing = leftArmSwing,
            rightArmSwing = rightArmSwing,
            backpackBounce = backpackBounce,
            scarfLagX = scarfLagX,
            scarfLagY = scarfLagY,
            scarfFlutter = flutter,
            activePoseBlend = smoothActiveBlend,
            transitionPulse = transitionPulse,
            isActivatingTransition = isActivatingTransition,
            fireRecoil = fireRecoil,
            reloadProgress = reloadProgress.coerceIn(0f, 1f),
        )
        return footstepTriggered
    }

    companion object {
        fun wrapAnglePi(angle: Float): Float {
            var a = angle
            val twoPi = (2.0 * PI).toFloat()
            while (a > PI.toFloat()) a -= twoPi
            while (a < -PI.toFloat()) a += twoPi
            return a
        }
    }
}
