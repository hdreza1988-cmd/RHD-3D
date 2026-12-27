package com.example.game.character

import com.example.game.weapon.WeaponArchetype
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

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
 * Animated pose snapshot computed each simulation frame for [CharacterArtwork].
 * Encodes heavy weight-aware industrial mech locomotion: ground-locked alternating stance/swing
 * phases, torso weight transfer over the supporting leg, hydraulic impact dip, counter-rotating
 * upper hull twist, turn banking, and shock-mounted rear power pack reaction.
 */
data class CharacterPose(
    val facingAngleRad: Float = (-PI * 0.5).toFloat(),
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
    val fireRecoilArchetype: WeaponArchetype = WeaponArchetype.AUTOMATIC,
    val fireRecoilPhase: Float = 0f,
    val fireRecoilKick: Float = 0f,
    val fireFlashIntensity: Float = 0f,
    val fireShotSeed: Int = 0,
    val reloadProgress: Float = 0f,
    // Weight-aware mechanical gait & center-of-mass transfer
    val walkWeight: Float = 0f,
    val runWeight: Float = 0f,
    val bodyRoll: Float = 0f,
    val pelvisDropMeters: Float = 0f,
    val pelvisShiftR: Float = 0f,
    val pelvisRoll: Float = 0f,
    val pelvisYaw: Float = 0f,
    val leftFootF: Float = 0f,
    val rightFootF: Float = 0f,
    val leftFootZ: Float = 0.115f,
    val rightFootZ: Float = 0.115f,
    val leftFootPitch: Float = 0f,
    val rightFootPitch: Float = 0f,
    val leftFootContact: Float = 1f,
    val rightFootContact: Float = 1f,
    val backpackLagF: Float = 0f,
    val backpackSwayR: Float = 0f,
    val backpackRoll: Float = 0f,
    val clothLagF: Float = 0f,
    val clothLagR: Float = 0f,
    val isLeftFootStrike: Boolean = true,
)

/**
 * Drives delta-time-independent, weight-aware mechanical walking for the industrial humanoid mech:
 * - Long-duty planted stance & decisive hydraulic swing phase synchronized with ground speed
 * - Zero foot sliding: linear stance sweep matched to speed + firm flat-sole plant between heel/toe roll
 * - Pronounced lateral torso & pelvis weight transfer over the supporting leg on every stride
 * - Hydraulic impact settle dip on footfall instead of bouncy human jogging
 * - Responsive turning with mechanical bank lean & pivot stepping when rotating in place
 */
class CharacterAnimator {
    var facingAngleRad: Float = (-PI * 0.5).toFloat() // Face North toward the Red Spire on spawn
        private set

    var lastFootstepIsLeft: Boolean = true
        private set

    private var stridePhase: Float = 0f
    private var prevLeftU: Float = 0f
    private var prevRightU: Float = 0.5f
    private var breathPhase: Float = 0f
    private var smoothSpeedRatio: Float = 0f
    private var smoothTurnRate: Float = 0f
    private var smoothAngVel: Float = 0f
    private var smoothBodyRoll: Float = 0f
    private var smoothStopPitch: Float = 0f
    private var smoothSupportShiftR: Float = 0f
    private var prevVx: Float = 0f
    private var prevVy: Float = 0f

    // Continuous gait blend & posture settle state
    private var walkBlend: Float = 0f
    private var runBlend: Float = 0f
    private var rawActiveBlend: Float = 0f
    private var wasActivePose: Boolean = false
    private var transitionTimer: Float = 0f
    private var transitionDuration: Float = 0.42f
    private var isActivatingTransition: Boolean = true
    private var strideEnable: Float = 0f
    private var pivotStepWeight: Float = 0f

    // Stiff industrial shock-mount / cable spring state (sub-stepped, zero allocations)
    private var cableLagX: Float = 0f
    private var cableVelX: Float = 0f
    private var cableLagY: Float = 0f
    private var cableVelY: Float = 0f

    private var packLagF: Float = 0f
    private var packVelF: Float = 0f
    private var packSwayR: Float = 0f
    private var packVelR: Float = 0f
    private var packBounceZ: Float = 0f
    private var packVelZ: Float = 0f

    private var plateLagF: Float = 0f
    private var plateVelF: Float = 0f
    private var plateLagR: Float = 0f
    private var plateVelR: Float = 0f

    private var fireRecoilTimer: Float = 0f
    private var fireRecoilDuration: Float = 0.20f
    private var fireRecoilArchetype: WeaponArchetype = WeaponArchetype.AUTOMATIC
    private var fireRecoilStrength: Float = 1.0f
    private var fireShotSeed: Int = 0
    private var fireImpulsePending: Boolean = false

    private class LegSample {
        var footF = 0f
        var footZ = 0.115f
        var footPitch = 0f
        var contact = 1f
        var swingNorm = 0f
        var liftNorm = 0f
        var impactDip = 0f
    }

    private val leftSample = LegSample()
    private val rightSample = LegSample()

    var pose: CharacterPose = CharacterPose(
        facingAngleRad = facingAngleRad,
        facing8 = FacingDirection8.fromAngleRad(facingAngleRad),
    )
        private set

    fun reset(initialAngleRad: Float = (-PI * 0.5).toFloat()) {
        facingAngleRad = initialAngleRad
        lastFootstepIsLeft = true
        stridePhase = 0f
        prevLeftU = 0f
        prevRightU = 0.5f
        breathPhase = 0f
        smoothSpeedRatio = 0f
        smoothTurnRate = 0f
        smoothAngVel = 0f
        smoothBodyRoll = 0f
        smoothStopPitch = 0f
        smoothSupportShiftR = 0f
        prevVx = 0f
        prevVy = 0f
        walkBlend = 0f
        runBlend = 0f
        rawActiveBlend = 0f
        wasActivePose = false
        transitionTimer = 0f
        transitionDuration = 0.42f
        isActivatingTransition = true
        strideEnable = 0f
        pivotStepWeight = 0f
        cableLagX = 0f; cableVelX = 0f
        cableLagY = 0f; cableVelY = 0f
        packLagF = 0f; packVelF = 0f
        packSwayR = 0f; packVelR = 0f
        packBounceZ = 0f; packVelZ = 0f
        plateLagF = 0f; plateVelF = 0f
        plateLagR = 0f; plateVelR = 0f
        fireRecoilTimer = 0f
        fireRecoilArchetype = WeaponArchetype.AUTOMATIC
        fireRecoilStrength = 1.0f
        fireShotSeed = 0
        fireImpulsePending = false
        pose = CharacterPose(
            facingAngleRad = facingAngleRad,
            facing8 = FacingDirection8.fromAngleRad(facingAngleRad),
        )
    }

    /**
     * Triggers archetype-specific recoil & muzzle flash when the player manually fires.
     */
    fun triggerFireRecoil(
        durationSec: Float = 0.20f,
        archetype: WeaponArchetype = WeaponArchetype.AUTOMATIC,
        recoilStrength: Float = 1.0f,
    ) {
        fireRecoilDuration = durationSec.coerceAtLeast(0.10f)
        fireRecoilTimer = fireRecoilDuration
        fireRecoilArchetype = archetype
        fireRecoilStrength = recoilStrength.coerceIn(0.55f, 1.85f)
        fireShotSeed++
        fireImpulsePending = true
    }

    /**
     * Advances heavy industrial mech locomotion and returns true at exact heel-strike footfall
     * (check [lastFootstepIsLeft] for which stomper foot impacted the desert sand).
     */
    fun update(
        dt: Float,
        vx: Float,
        vy: Float,
        maxSpeed: Float,
        reloadProgress: Float = 0f,
        heavyArmorMassFactor: Float = 0f,
    ): Boolean {
        val safeMass = heavyArmorMassFactor.coerceIn(0f, 1.2f)
        val safeDt = dt.coerceIn(0f, 0.05f)
        val safeMaxSpeed = maxSpeed.coerceAtLeast(0.5f)
        val speed = hypot(vx, vy)
        val targetSpeedRatio = (speed / safeMaxSpeed).coerceIn(0f, 1.15f)

        // Responsive yet weighted servo start & firm planted brake
        val speedStiffness = if (targetSpeedRatio > smoothSpeedRatio) 13.0f else 14.5f
        smoothSpeedRatio += (targetSpeedRatio - smoothSpeedRatio) * expFactor(speedStiffness, safeDt)
        if (smoothSpeedRatio < 0.004f && targetSpeedRatio == 0f) {
            smoothSpeedRatio = 0f
        }

        val invDt = if (safeDt > 1e-4f) (1f / safeDt) else 0f
        val rawAx = if (invDt > 0f) ((vx - prevVx) * invDt).coerceIn(-42f, 42f) else 0f
        val rawAy = if (invDt > 0f) ((vy - prevVy) * invDt).coerceIn(-42f, 42f) else 0f
        prevVx = vx
        prevVy = vy

        // Smooth shortest-arc hydraulic torso/hip turn without jerky snapping
        var rawAngVel = 0f
        if (speed > 0.16f) {
            val targetAngle = atan2(vy, vx)
            val delta = wrapAnglePi(targetAngle - facingAngleRad)
            val turnStiffness = lerp(10.8f, 13.2f, smoothSpeedRatio.coerceIn(0f, 1f))
            val step = delta * expFactor(turnStiffness, safeDt)
            facingAngleRad = wrapAnglePi(facingAngleRad + step)
            if (invDt > 0f) {
                rawAngVel = (step * invDt).coerceIn(-7.5f, 7.5f)
            }
            val normTurn = (delta / PI.toFloat()).coerceIn(-1f, 1f)
            smoothTurnRate += (normTurn - smoothTurnRate) * expFactor(10.5f, safeDt)
        } else {
            smoothTurnRate *= (1f - expFactor(10f, safeDt))
            if (abs(smoothTurnRate) < 0.004f) smoothTurnRate = 0f
        }
        smoothAngVel += (rawAngVel - smoothAngVel) * expFactor(11.5f, safeDt)

        val fwdX = cos(facingAngleRad)
        val fwdY = sin(facingAngleRad)
        val rightX = -fwdY
        val rightY = fwdX

        val localVx = vx * fwdX + vy * fwdY
        val localAx = rawAx * fwdX + rawAy * fwdY
        val localAr = rawAx * rightX + rawAy * rightY

        // Heavy braking mass inertia pitches chassis back slightly on sudden halt & braces forward on drive
        val targetStopPitch = (-localAx / 34f).coerceIn(-0.08f, 0.095f) * smoothSpeedRatio.coerceIn(0.25f, 1f)
        smoothStopPitch += (targetStopPitch - smoothStopPitch) * expFactor(8.5f, safeDt)

        // Continuous Idle -> Heavy Walk -> Brisk Stride blend weights
        val targetWalk = smoothstep(0.03f, 0.22f, smoothSpeedRatio)
        val targetRun = smoothstep(0.48f, 0.86f, smoothSpeedRatio)
        walkBlend += (targetWalk - walkBlend) * expFactor(11.0f, safeDt)
        runBlend += (targetRun - runBlend) * expFactor(9.5f, safeDt)
        if (walkBlend < 0.002f && targetWalk == 0f) walkBlend = 0f
        if (runBlend < 0.002f && targetRun == 0f) runBlend = 0f

        val locomotion = when {
            smoothSpeedRatio < 0.06f -> LocomotionState.IDLE
            smoothSpeedRatio < 0.62f -> LocomotionState.WALK
            else -> LocomotionState.RUN
        }

        // Smooth stance activation & settle pulse
        val isActiveTarget = locomotion != LocomotionState.IDLE
        if (isActiveTarget != wasActivePose) {
            wasActivePose = isActiveTarget
            isActivatingTransition = isActiveTarget
            transitionDuration = if (isActiveTarget) 0.40f else 0.34f
            transitionTimer = transitionDuration
        }
        val targetActiveBlend = if (isActiveTarget) 1f else 0f
        rawActiveBlend += (targetActiveBlend - rawActiveBlend) * expFactor(if (isActiveTarget) 9.0f else 6.0f, safeDt)
        if (abs(targetActiveBlend - rawActiveBlend) < 0.002f) rawActiveBlend = targetActiveBlend
        val smoothActiveBlend = rawActiveBlend * rawActiveBlend * (3f - 2f * rawActiveBlend)

        var transitionPulse = 0f
        if (transitionTimer > 0f) {
            transitionTimer = (transitionTimer - safeDt).coerceAtLeast(0f)
            val normProgress = 1f - (transitionTimer / transitionDuration)
            transitionPulse = (sin(normProgress * PI.toFloat()) * (1f - normProgress * 0.35f)).coerceIn(0f, 1f)
            if (!isActivatingTransition) transitionPulse *= 0.68f
        }

        if (fireRecoilTimer > 0f) {
            fireRecoilTimer = (fireRecoilTimer - safeDt).coerceAtLeast(0f)
        }
        val fireRecoil = (fireRecoilTimer / fireRecoilDuration).coerceIn(0f, 1f)
        val fireRecoilPhase = if (fireRecoil > 0f) (1f - fireRecoil).coerceIn(0f, 1f) else 1f
        val fireRecoilKick = if (fireRecoil > 0f) {
            computeRecoilKick(fireRecoilArchetype, fireRecoilPhase, fireRecoilStrength)
        } else {
            0f
        }
        val fireFlashIntensity = if (fireRecoil > 0f) {
            computeFlashIntensity(fireRecoilArchetype, fireRecoilPhase)
        } else {
            0f
        }

        // Subtle mechanical reactor idle hum cycle
        breathPhase += safeDt * 1.95f

        // Heavy mech pivot-stepping when rotating rapidly at near-zero speed
        val targetPivot = if (smoothSpeedRatio < 0.32f) {
            smoothstep(0.90f, 3.1f, abs(smoothAngVel)) * (1f - smoothSpeedRatio / 0.32f)
        } else {
            0f
        }
        pivotStepWeight += (targetPivot - pivotStepWeight) * expFactor(9.5f, safeDt)

        val moveActivity = max(walkBlend, pivotStepWeight * 0.55f).coerceIn(0f, 1f)
        strideEnable += (moveActivity - strideEnable) * expFactor(if (moveActivity > strideEnable) 10.5f else 8.0f, safeDt)
        if (strideEnable < 0.002f && moveActivity == 0f) strideEnable = 0f

        // Distance-synchronized heavy mech stride cadence: deliberate steps that track exact speed
        val walkCycleMeters = 1.36f + smoothSpeedRatio.coerceIn(0f, 0.7f) * 0.65f
        val runCycleMeters = 2.38f + (smoothSpeedRatio - 0.6f).coerceAtLeast(0f) * 0.95f
        val cycleMeters = lerp(walkCycleMeters, runCycleMeters, runBlend)
        val effSpeed = max(speed, 0f)
        val pivotFreq = pivotStepWeight * 4.6f

        var footstepTriggered = false
        if (effSpeed > 0.08f || pivotStepWeight > 0.12f) {
            val phaseRate = if (effSpeed > 0.08f) {
                ((effSpeed / cycleMeters) * TWO_PI).coerceAtMost(13.6f)
            } else {
                pivotFreq
            }
            stridePhase = wrapTwoPi(stridePhase + max(phaseRate, pivotFreq) * safeDt)

            val curLeftU = wrap01(stridePhase / TWO_PI)
            val curRightU = wrap01(stridePhase / TWO_PI + 0.5f)
            if (strideEnable > 0.18f && effSpeed > 0.25f) {
                if (curLeftU < prevLeftU) {
                    footstepTriggered = true
                    lastFootstepIsLeft = true
                } else if (curRightU < prevRightU) {
                    footstepTriggered = true
                    lastFootstepIsLeft = false
                }
            }
            prevLeftU = curLeftU
            prevRightU = curRightU
        } else {
            val s = sin(stridePhase)
            stridePhase = wrapTwoPi(stridePhase - s * expFactor(7.2f, safeDt) * 0.62f)
            prevLeftU = wrap01(stridePhase / TWO_PI)
            prevRightU = wrap01(stridePhase / TWO_PI + 0.5f)
        }

        // Heavy mech stride envelope (longer grounded duty cycle than human, crisp stomp lift)
        val walkHalfSpan = lerp(0.115f, 0.245f, smoothstep(0.05f, 0.58f, smoothSpeedRatio))
        val runHalfSpan = lerp(0.245f, 0.315f, smoothstep(0.50f, 1.02f, smoothSpeedRatio))
        val strideHalfSpan = lerp(walkHalfSpan, runHalfSpan, runBlend) * strideEnable

        val walkLift = lerp(0.058f, 0.118f, smoothstep(0.05f, 0.58f, smoothSpeedRatio))
        val runLift = lerp(0.132f, 0.190f, smoothstep(0.50f, 1.02f, smoothSpeedRatio))
        val liftHeight = (lerp(walkLift, runLift, runBlend) + pivotStepWeight * 0.042f) * strideEnable

        // Longer planted duty cycle: always grounded single/double support, never springy jogging
        val stanceFraction = lerp(0.64f, 0.52f, runBlend)

        evalMechLegGait(stridePhase, strideHalfSpan, liftHeight, stanceFraction, strideEnable, leftSample)
        evalMechLegGait(stridePhase + PI.toFloat(), strideHalfSpan, liftHeight, stanceFraction, strideEnable, rightSample)

        if (pivotStepWeight > 0.02f && smoothSpeedRatio < 0.28f) {
            val lPivLift = max(0f, sin(stridePhase)) * pivotStepWeight * 0.062f
            val rPivLift = max(0f, -sin(stridePhase)) * pivotStepWeight * 0.062f
            leftSample.footZ = max(leftSample.footZ, BASE_ANKLE_Z + lPivLift)
            rightSample.footZ = max(rightSample.footZ, BASE_ANKLE_Z + rPivLift)
        }

        // Keep legs well within 2-bone IK envelope so joints never pop straight
        val maxReachFootF = max(abs(leftSample.footF), abs(rightSample.footF))
        val maxLegSafeDz = sqrt(max(0.28f, SAFE_LEG_REACH * SAFE_LEG_REACH - maxReachFootF * maxReachFootF))
        val requiredDrop = max(0f, STAND_HIP_SPAN_Z - maxLegSafeDz)

        // Hydraulic impact-absorb settle dip on footfall + heavy mid-stance lift (grounded mass!)
        val impactWave = max(leftSample.impactDip, rightSample.impactDip)
        val stanceRise = -cos(stridePhase * 2f) * lerp(0.011f, 0.019f, runBlend) * strideEnable
        val idleHum = sin(breathPhase) * lerp(0.006f, 0.002f, walkBlend)
        val massDipScale = 1f + safeMass * 0.24f
        // Archetype-tuned chassis reaction: lean-back, shoulder twist, hydraulic dip & power-pack impulse
        val recoilLeanBack = when (fireRecoilArchetype) {
            WeaponArchetype.AUTOMATIC -> fireRecoilKick * 0.032f
            WeaponArchetype.LASER -> fireRecoilKick * 0.015f
            WeaponArchetype.SNIPER -> fireRecoilKick * 0.088f
            WeaponArchetype.MAGAZINE -> fireRecoilKick * 0.048f
            WeaponArchetype.SCATTER -> fireRecoilKick * 0.082f
        }
        val recoilShoulderTwist = when (fireRecoilArchetype) {
            WeaponArchetype.AUTOMATIC -> fireRecoilKick * 0.038f
            WeaponArchetype.LASER -> fireRecoilKick * 0.018f
            WeaponArchetype.SNIPER -> fireRecoilKick * 0.106f
            WeaponArchetype.MAGAZINE -> fireRecoilKick * 0.056f
            WeaponArchetype.SCATTER -> fireRecoilKick * 0.098f
        }
        val recoilSquat = when (fireRecoilArchetype) {
            WeaponArchetype.AUTOMATIC -> fireRecoilKick * 0.005f
            WeaponArchetype.LASER -> fireRecoilKick * 0.002f
            WeaponArchetype.SNIPER -> fireRecoilKick * 0.022f
            WeaponArchetype.MAGAZINE -> fireRecoilKick * 0.011f
            WeaponArchetype.SCATTER -> fireRecoilKick * 0.028f
        }

        val bodyBob = (idleHum + stanceRise - impactWave * lerp(0.018f, 0.026f, runBlend) * massDipScale - recoilSquat * 0.45f)
            .coerceIn(-0.068f, 0.048f)

        val pelvisDrop = (requiredDrop + smoothActiveBlend * 0.016f + runBlend * 0.016f + safeMass * 0.010f + recoilSquat)
            .coerceIn(0f, 0.125f)

        // Pronounced mechanical weight transfer shifting pelvis & torso over the planted support leg
        val contactDiff = (rightSample.contact - leftSample.contact) // +1 right leg carries mass, -1 left carries mass
        val targetShiftR = contactDiff * lerp(0.044f, 0.058f, runBlend) * (1f + safeMass * 0.14f) * strideEnable
        smoothSupportShiftR += (targetShiftR - smoothSupportShiftR) * expFactor(13.5f, safeDt)
        val pelvisShiftR = smoothSupportShiftR

        // Pelvis tilts slightly down on swinging side while upper torso leans subtly into support leg + turn bank
        val hipRollAmp = lerp(0.040f, 0.054f, runBlend) * strideEnable
        val pelvisRoll = -contactDiff * hipRollAmp

        val turnBankScale = (0.35f + 0.65f * smoothSpeedRatio.coerceIn(0f, 1f))
        val turnRoll = (smoothAngVel * 0.024f * turnBankScale).coerceIn(-0.11f, 0.11f)
        val weightBank = (smoothSupportShiftR * 0.58f) // torso shifts smoothly over support leg
        val targetBodyRoll = (turnRoll + weightBank).coerceIn(-0.135f, 0.135f)
        smoothBodyRoll += (targetBodyRoll - smoothBodyRoll) * expFactor(11.5f, safeDt)

        val strideSplit = (rightSample.footF - leftSample.footF)
        val pelvisYaw = (strideSplit * lerp(0.30f, 0.38f, runBlend)).coerceIn(-0.15f, 0.15f)

        // Heavy upper chassis counter-rotates cleanly against pelvis yaw & recoils right shoulder away on fire
        val turnLead = (smoothAngVel * 0.026f).coerceIn(-0.14f, 0.14f)
        val torsoTwist = (-pelvisYaw * 0.92f + turnLead + smoothActiveBlend * 0.020f - recoilShoulderTwist).coerceIn(-0.30f, 0.24f)

        val baseLean = lerp(0.022f, 0.105f, walkBlend) + runBlend * 0.125f
        val torsoLean = (baseLean + smoothStopPitch - recoilLeanBack).coerceIn(-0.14f, 0.28f)

        // Weighted hydraulic stabilizer arm swing (restrained mass compared to sprint arms)
        val armPhase = stridePhase - 0.18f
        val armAmp = lerp(0.20f * walkBlend, 0.62f, runBlend) * strideEnable
        val leftArmSwing = -sin(armPhase) * armAmp
        val rightArmSwing = sin(armPhase) * armAmp

        // Stiff shock-mounted rear power pack reaction to heavy footfalls, braking & weapon recoil kick
        val subSteps = ((safeDt / MAX_SPRING_SUB_DT).toInt() + 1).coerceIn(1, 6)
        val subDt = safeDt / subSteps
        val targetPackLagF = (-localVx / safeMaxSpeed * 0.010f - localAx / 420f).coerceIn(-0.022f, 0.022f)
        val targetPackSwayR = (smoothAngVel * 0.006f - localAr / 440f - pelvisShiftR * 0.25f).coerceIn(-0.020f, 0.020f)
        if (footstepTriggered) packVelZ += (-0.18f - 0.16f * runBlend)
        if (fireImpulsePending) {
            fireImpulsePending = false
            val kickImpulse = when (fireRecoilArchetype) {
                WeaponArchetype.AUTOMATIC -> 0.18f
                WeaponArchetype.LASER -> 0.08f
                WeaponArchetype.SNIPER -> 0.50f
                WeaponArchetype.MAGAZINE -> 0.28f
                WeaponArchetype.SCATTER -> 0.52f
            } * fireRecoilStrength
            packVelF -= kickImpulse
            packVelZ -= kickImpulse * 0.36f
            plateVelF -= kickImpulse * 0.72f
        }

        val targetPlateLagF = (-localVx / safeMaxSpeed * 0.018f - localAx / 380f).coerceIn(-0.032f, 0.032f)
        val targetPlateLagR = (smoothAngVel * 0.008f - localAr / 380f).coerceIn(-0.028f, 0.028f)
        val targetCableLagX = (-vx / safeMaxSpeed) * 0.16f
        val targetCableLagY = (-vy / safeMaxSpeed) * 0.16f

        for (i in 0 until subSteps) {
            packVelF += ((targetPackLagF - packLagF) * 165f - packVelF * 22f) * subDt
            packLagF += packVelF * subDt
            packVelR += ((targetPackSwayR - packSwayR) * 155f - packVelR * 21f) * subDt
            packSwayR += packVelR * subDt
            val targetPackZ = -impactWave * 0.012f
            packVelZ += ((targetPackZ - packBounceZ) * 200f - packVelZ * 24f) * subDt
            packBounceZ += packVelZ * subDt

            plateVelF += ((targetPlateLagF - plateLagF) * 130f - plateVelF * 19f) * subDt
            plateLagF += plateVelF * subDt
            plateVelR += ((targetPlateLagR - plateLagR) * 125f - plateVelR * 18f) * subDt
            plateLagR += plateVelR * subDt

            cableVelX += ((targetCableLagX - cableLagX) * 140f - cableVelX * 20f) * subDt
            cableLagX += cableVelX * subDt
            cableVelY += ((targetCableLagY - cableLagY) * 140f - cableVelY * 20f) * subDt
            cableLagY += cableVelY * subDt
        }

        packLagF = packLagF.coerceIn(-0.024f, 0.024f)
        packSwayR = packSwayR.coerceIn(-0.022f, 0.022f)
        packBounceZ = packBounceZ.coerceIn(-0.028f, 0.028f)
        val backpackRoll = (packSwayR * 1.4f - pelvisRoll * 0.35f).coerceIn(-0.065f, 0.065f)
        val flutter = sin(breathPhase * 1.8f + stridePhase * 0.5f) * (0.010f + smoothSpeedRatio * 0.022f)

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
            leftLegSwing = leftSample.swingNorm,
            rightLegSwing = rightSample.swingNorm,
            leftLegLift = leftSample.liftNorm,
            rightLegLift = rightSample.liftNorm,
            leftArmSwing = leftArmSwing,
            rightArmSwing = rightArmSwing,
            backpackBounce = packBounceZ,
            scarfLagX = cableLagX,
            scarfLagY = cableLagY,
            scarfFlutter = flutter,
            activePoseBlend = smoothActiveBlend,
            transitionPulse = transitionPulse,
            isActivatingTransition = isActivatingTransition,
            fireRecoil = fireRecoil,
            fireRecoilArchetype = fireRecoilArchetype,
            fireRecoilPhase = fireRecoilPhase,
            fireRecoilKick = fireRecoilKick,
            fireFlashIntensity = fireFlashIntensity,
            fireShotSeed = fireShotSeed,
            reloadProgress = reloadProgress.coerceIn(0f, 1f),
            walkWeight = walkBlend,
            runWeight = runBlend,
            bodyRoll = smoothBodyRoll,
            pelvisDropMeters = pelvisDrop,
            pelvisShiftR = pelvisShiftR,
            pelvisRoll = pelvisRoll,
            pelvisYaw = pelvisYaw,
            leftFootF = leftSample.footF,
            rightFootF = rightSample.footF,
            leftFootZ = leftSample.footZ,
            rightFootZ = rightSample.footZ,
            leftFootPitch = leftSample.footPitch,
            rightFootPitch = rightSample.footPitch,
            leftFootContact = leftSample.contact,
            rightFootContact = rightSample.contact,
            backpackLagF = packLagF,
            backpackSwayR = packSwayR,
            backpackRoll = backpackRoll,
            clothLagF = plateLagF.coerceIn(-0.036f, 0.036f),
            clothLagR = plateLagR.coerceIn(-0.032f, 0.032f),
            isLeftFootStrike = lastFootstepIsLeft,
        )
        return footstepTriggered
    }

    /**
     * Evaluates one mechanical leg across normalized cycle u in [0, 1):
     * - [0, stanceFrac): heavy planted hydraulic stance locked linearly to ground velocity
     *   (firm heel-strike -> flat-sole support bearing mass -> crisp toe push-off)
     * - [stanceFrac, 1): deliberate mechanical leg lift, forward swing, and damped plant
     */
    private fun evalMechLegGait(
        phaseRad: Float,
        halfSpan: Float,
        liftHeight: Float,
        stanceFrac: Float,
        enable: Float,
        out: LegSample,
    ) {
        val u = wrap01(phaseRad / TWO_PI)
        val swingFrac = (1f - stanceFrac).coerceAtLeast(0.15f)

        if (u < stanceFrac) {
            val s = (u / stanceFrac).coerceIn(0f, 1f)
            // Ground-locked linear rearward travel matching movement speed -> zero foot sliding
            out.footF = lerp(halfSpan, -halfSpan, s)
            val heelLift = if (s > 0.76f) smoothstep(0.76f, 1.0f, s) * 0.020f * enable else 0f
            out.footZ = BASE_ANKLE_Z + heelLift
            out.footPitch = when {
                s < 0.14f -> -0.18f * (1f - s / 0.14f) * enable       // Heavy heel strike
                s > 0.72f -> 0.28f * smoothstep(0.72f, 1.0f, s) * enable // Heavy toe-claw push-off
                else -> 0f                                               // Firm flat heavy sole planted
            }
            out.contact = if (s > 0.88f) lerp(1f, 0.60f, (s - 0.88f) / 0.12f) else 1f
            out.liftNorm = (heelLift / 0.20f).coerceIn(0f, 1f)
            // Hydraulic suspension compression right after heavy heel impact
            out.impactDip = if (s < 0.24f) sin((s / 0.24f) * PI.toFloat()) * enable else 0f
        } else {
            val s = ((u - stanceFrac) / swingFrac).coerceIn(0f, 1f)
            // Servo S-curve swing with slight deceleration into firm foot plant
            val eased = s * s * (3f - 2f * s)
            out.footF = lerp(-halfSpan, halfSpan, eased)
            // Heavy early hydraulic lift clears sand cleanly then lowers deliberately onto heel
            val arcPhase = s.pow(0.78f) * PI.toFloat()
            val lift = sin(arcPhase) * liftHeight
            out.footZ = BASE_ANKLE_Z + lift
            out.footPitch = when {
                s < 0.28f -> lerp(0.28f, -0.02f, s / 0.28f) * enable
                s < 0.78f -> lerp(-0.02f, -0.11f, (s - 0.28f) / 0.50f) * enable
                else -> lerp(-0.11f, -0.18f, (s - 0.78f) / 0.22f) * enable
            }
            out.contact = when {
                s < 0.08f -> lerp(0.60f, 0f, s / 0.08f)
                s > 0.90f -> lerp(0f, 0.70f, (s - 0.90f) / 0.10f)
                else -> 0f
            }
            out.liftNorm = (lift / 0.22f).coerceIn(0f, 1f)
            out.impactDip = 0f
        }

        out.swingNorm = if (halfSpan > 1e-4f) (out.footF / 0.30f).coerceIn(-1.15f, 1.15f) else 0f
    }

    private fun expFactor(stiffness: Float, dt: Float): Float =
        (1f - exp(-stiffness * dt)).coerceIn(0f, 1f)

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    private fun computeRecoilKick(archetype: WeaponArchetype, phase: Float, strength: Float): Float {
        val rem = (1f - phase).coerceIn(0f, 1f)
        val raw = when (archetype) {
            WeaponArchetype.AUTOMATIC -> {
                // Crisp rhythmic chug with a subtle secondary harmonic thump
                val main = rem.pow(1.55f)
                val pulse = if (phase < 0.38f) sin((phase / 0.38f) * PI.toFloat()) * 0.16f else 0f
                (main + pulse).coerceIn(0f, 1.1f)
            }
            WeaponArchetype.LASER -> {
                // Clean collimated photon kick: minimal soft push and steady decay
                val attack = smoothstep(0f, 0.12f, phase)
                val tail = rem.pow(1.30f)
                (attack * tail * 0.65f + (1f - attack) * 0.50f).coerceIn(0f, 0.78f)
            }
            WeaponArchetype.SNIPER -> {
                // Sharp high-caliber bolt-slam impulse with crisp damped recovery
                rem.pow(2.65f) * 1.18f
            }
            WeaponArchetype.MAGAZINE -> {
                // Solid tactical rifle kick with distinct bolt-carrier mid-snap
                val main = rem.pow(1.45f)
                val carrier = if (phase < 0.42f) sin((phase / 0.42f) * PI.toFloat()) * 0.22f else 0f
                (main * 0.88f + carrier).coerceIn(0f, 1.05f)
            }
            WeaponArchetype.SCATTER -> {
                // Heavy shotgun buck with brief plateau and chunky hydraulic settle
                if (phase < 0.14f) 1.08f else ((1f - (phase - 0.14f) / 0.86f).coerceIn(0f, 1f)).pow(1.52f)
            }
        }
        return (raw * strength).coerceIn(0f, 1.85f)
    }

    private fun computeFlashIntensity(archetype: WeaponArchetype, phase: Float): Float = when (archetype) {
        WeaponArchetype.AUTOMATIC -> ((1f - phase / 0.68f).coerceIn(0f, 1f)).pow(1.35f)
        WeaponArchetype.LASER -> ((1f - phase / 0.80f).coerceIn(0f, 1f)).pow(1.10f)
        WeaponArchetype.SNIPER -> ((1f - phase / 0.64f).coerceIn(0f, 1f)).pow(1.75f)
        WeaponArchetype.MAGAZINE -> ((1f - phase / 0.72f).coerceIn(0f, 1f)).pow(1.30f)
        WeaponArchetype.SCATTER -> ((1f - phase / 0.82f).coerceIn(0f, 1f)).pow(1.08f)
    }

    companion object {
        private const val TWO_PI = (2.0 * PI).toFloat()
        private const val MAX_SPRING_SUB_DT = 1f / 120f
        const val BASE_ANKLE_Z = 0.115f
        private const val STAND_HIP_SPAN_Z = 0.775f // 0.92 - 0.030 - 0.115 (mech stance)
        private const val SAFE_LEG_REACH = 0.822f   // keeps heavy knees cleanly bent (< 0.835 * 0.992)

        fun wrapAnglePi(angle: Float): Float {
            var a = angle
            while (a > PI.toFloat()) a -= TWO_PI
            while (a < -PI.toFloat()) a += TWO_PI
            return a
        }

        private fun wrapTwoPi(angle: Float): Float {
            var a = angle % TWO_PI
            if (a < 0f) a += TWO_PI
            return a
        }

        private fun wrap01(v: Float): Float {
            val r = v % 1f
            return if (r < 0f) r + 1f else r
        }
    }
}
