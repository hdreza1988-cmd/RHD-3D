package com.example.game.character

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
 * Preserves legacy fields for compatibility while exposing full biomechanical
 * gait, ankle/foot contact, pelvis weight transfer, turn lean, and spring-lag
 * secondary motion data.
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
    val reloadProgress: Float = 0f,
    // Enhanced locomotion biomechanics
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
 * Drives natural, delta-time-independent human locomotion for the low-poly explorer:
 * - Asymmetric contact/stance/swing gait with heel-strike, flat stance, and toe-off ankle roll
 * - Distance-synchronized stride phase eliminating treadmill skating and reducing foot sliding
 * - Continuous smooth blending across Idle, Walk, and Run with zero pose pops
 * - Pelvis lateral weight transfer, hip roll/yaw, counter-rotating torso twist, and turn banking
 * - Sub-stepped critically-damped springs for restrained backpack, mantle, sash, and scarf lag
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

    // Spring state (zero allocations, sub-stepped for frame-rate independence)
    private var scarfLagX: Float = 0f
    private var scarfVelX: Float = 0f
    private var scarfLagY: Float = 0f
    private var scarfVelY: Float = 0f

    private var packLagF: Float = 0f
    private var packVelF: Float = 0f
    private var packSwayR: Float = 0f
    private var packVelR: Float = 0f
    private var packBounceZ: Float = 0f
    private var packVelZ: Float = 0f

    private var clothLagF: Float = 0f
    private var clothVelF: Float = 0f
    private var clothLagR: Float = 0f
    private var clothVelR: Float = 0f

    private var fireRecoilTimer: Float = 0f
    private val fireRecoilDuration: Float = 0.20f

    // Scratch gait evaluation struct (zero allocations)
    private class LegSample {
        var footF = 0f
        var footZ = 0.115f
        var footPitch = 0f
        var contact = 1f
        var swingNorm = 0f
        var liftNorm = 0f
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
        scarfLagX = 0f; scarfVelX = 0f
        scarfLagY = 0f; scarfVelY = 0f
        packLagF = 0f; packVelF = 0f
        packSwayR = 0f; packVelR = 0f
        packBounceZ = 0f; packVelZ = 0f
        clothLagF = 0f; clothVelF = 0f
        clothLagR = 0f; clothVelR = 0f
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
     * Advances character locomotion animation and returns true on exact heel-strike
     * footstep contact (check [lastFootstepIsLeft] for which boot struck the sand).
     */
    fun update(
        dt: Float,
        vx: Float,
        vy: Float,
        maxSpeed: Float,
        reloadProgress: Float = 0f,
    ): Boolean {
        val safeDt = dt.coerceIn(0f, 0.05f)
        val safeMaxSpeed = maxSpeed.coerceAtLeast(0.5f)
        val speed = hypot(vx, vy)
        val targetSpeedRatio = (speed / safeMaxSpeed).coerceIn(0f, 1.15f)

        // Frame-rate-independent acceleration/deceleration smoothing (responsive start & grounded stop)
        val speedStiffness = if (targetSpeedRatio > smoothSpeedRatio) 14.0f else 13.5f
        smoothSpeedRatio += (targetSpeedRatio - smoothSpeedRatio) * expFactor(speedStiffness, safeDt)
        if (smoothSpeedRatio < 0.004f && targetSpeedRatio == 0f) {
            smoothSpeedRatio = 0f
        }

        // World-space linear acceleration for subtle inertial pitch, backpack & cloth lag
        val invDt = if (safeDt > 1e-4f) (1f / safeDt) else 0f
        val rawAx = if (invDt > 0f) ((vx - prevVx) * invDt).coerceIn(-42f, 42f) else 0f
        val rawAy = if (invDt > 0f) ((vy - prevVy) * invDt).coerceIn(-42f, 42f) else 0f
        prevVx = vx
        prevVy = vy

        // Smooth responsive shortest-arc turning
        var rawAngVel = 0f
        if (speed > 0.16f) {
            val targetAngle = atan2(vy, vx)
            val delta = wrapAnglePi(targetAngle - facingAngleRad)
            val turnStiffness = lerp(11.5f, 13.8f, smoothSpeedRatio.coerceIn(0f, 1f))
            val step = delta * expFactor(turnStiffness, safeDt)
            facingAngleRad = wrapAnglePi(facingAngleRad + step)
            if (invDt > 0f) {
                rawAngVel = (step * invDt).coerceIn(-7.5f, 7.5f)
            }
            val normTurn = (delta / PI.toFloat()).coerceIn(-1f, 1f)
            smoothTurnRate += (normTurn - smoothTurnRate) * expFactor(11f, safeDt)
        } else {
            smoothTurnRate *= (1f - expFactor(10f, safeDt))
            if (abs(smoothTurnRate) < 0.004f) smoothTurnRate = 0f
        }
        smoothAngVel += (rawAngVel - smoothAngVel) * expFactor(12f, safeDt)

        val fwdX = cos(facingAngleRad)
        val fwdY = sin(facingAngleRad)
        val rightX = -fwdY
        val rightY = fwdX

        // Local forward/right velocity and acceleration components
        val localVx = vx * fwdX + vy * fwdY
        val localAx = rawAx * fwdX + rawAy * fwdY
        val localAr = rawAx * rightX + rawAy * rightY

        // Subtle braking pitch-back when decelerating sharply vs slight drive forward on takeoff
        val targetStopPitch = (-localAx / 36f).coerceIn(-0.085f, 0.095f) * smoothSpeedRatio.coerceIn(0.25f, 1f)
        smoothStopPitch += (targetStopPitch - smoothStopPitch) * expFactor(9f, safeDt)

        // Subtle turn bank/roll leaning into curves without making standing turns wobble
        val turnBankScale = (0.35f + 0.65f * smoothSpeedRatio.coerceIn(0f, 1f))
        val targetBodyRoll = (smoothAngVel * 0.022f * turnBankScale).coerceIn(-0.105f, 0.105f)
        smoothBodyRoll += (targetBodyRoll - smoothBodyRoll) * expFactor(10f, safeDt)

        // Continuous Idle / Walk / Run blend weights (eliminates abrupt pops across speed thresholds)
        val targetWalk = smoothstep(0.03f, 0.22f, smoothSpeedRatio)
        val targetRun = smoothstep(0.48f, 0.86f, smoothSpeedRatio)
        walkBlend += (targetWalk - walkBlend) * expFactor(11.5f, safeDt)
        runBlend += (targetRun - runBlend) * expFactor(10.0f, safeDt)
        if (walkBlend < 0.002f && targetWalk == 0f) walkBlend = 0f
        if (runBlend < 0.002f && targetRun == 0f) runBlend = 0f

        val locomotion = when {
            smoothSpeedRatio < 0.06f -> LocomotionState.IDLE
            smoothSpeedRatio < 0.62f -> LocomotionState.WALK
            else -> LocomotionState.RUN
        }

        // Smooth cosmetic relaxed <-> active stance blend (preserved API)
        val isActiveTarget = locomotion != LocomotionState.IDLE
        if (isActiveTarget != wasActivePose) {
            wasActivePose = isActiveTarget
            isActivatingTransition = isActiveTarget
            transitionDuration = if (isActiveTarget) 0.40f else 0.34f
            transitionTimer = transitionDuration
        }
        val targetActiveBlend = if (isActiveTarget) 1f else 0f
        rawActiveBlend += (targetActiveBlend - rawActiveBlend) * expFactor(if (isActiveTarget) 9.5f else 6.2f, safeDt)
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

        breathPhase += safeDt * 2.35f

        // Light pivot stepping weight when turning briskly at near-zero speed
        val targetPivot = if (smoothSpeedRatio < 0.32f) {
            smoothstep(0.95f, 3.2f, abs(smoothAngVel)) * (1f - smoothSpeedRatio / 0.32f)
        } else {
            0f
        }
        pivotStepWeight += (targetPivot - pivotStepWeight) * expFactor(10f, safeDt)

        val moveActivity = max(walkBlend, pivotStepWeight * 0.55f).coerceIn(0f, 1f)
        strideEnable += (moveActivity - strideEnable) * expFactor(if (moveActivity > strideEnable) 11f else 8.5f, safeDt)
        if (strideEnable < 0.002f && moveActivity == 0f) strideEnable = 0f

        // Distance-synchronized stride phase so foot motion scales proportionally with actual speed
        val walkCycleMeters = 1.24f + smoothSpeedRatio.coerceIn(0f, 0.7f) * 0.85f
        val runCycleMeters = 2.68f + (smoothSpeedRatio - 0.6f).coerceAtLeast(0f) * 1.15f
        val cycleMeters = lerp(walkCycleMeters, runCycleMeters, runBlend)
        val effSpeed = max(speed, 0f)
        val pivotFreq = pivotStepWeight * 5.2f

        var footstepTriggered = false
        if (effSpeed > 0.08f || pivotStepWeight > 0.12f) {
            val phaseRate = if (effSpeed > 0.08f) {
                ((effSpeed / cycleMeters) * TWO_PI).coerceAtMost(14.8f)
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
            // Smoothly settle phase toward neutral quiet stance without popping feet
            val s = sin(stridePhase)
            stridePhase = wrapTwoPi(stridePhase - s * expFactor(6.5f, safeDt) * 0.6f)
            prevLeftU = wrap01(stridePhase / TWO_PI)
            prevRightU = wrap01(stridePhase / TWO_PI + 0.5f)
        }

        // Biomechanical stride envelope (kept strictly within 2-bone IK reach without straight-leg lock!)
        val walkHalfSpan = lerp(0.11f, 0.235f, smoothstep(0.05f, 0.58f, smoothSpeedRatio))
        val runHalfSpan = lerp(0.24f, 0.325f, smoothstep(0.50f, 1.02f, smoothSpeedRatio))
        val strideHalfSpan = lerp(walkHalfSpan, runHalfSpan, runBlend) * strideEnable

        val walkLift = lerp(0.055f, 0.125f, smoothstep(0.05f, 0.58f, smoothSpeedRatio))
        val runLift = lerp(0.145f, 0.225f, smoothstep(0.50f, 1.02f, smoothSpeedRatio))
        val liftHeight = (lerp(walkLift, runLift, runBlend) + pivotStepWeight * 0.045f) * strideEnable

        val stanceFraction = lerp(0.58f, 0.43f, runBlend)

        evalLegGait(stridePhase, strideHalfSpan, liftHeight, stanceFraction, strideEnable, leftSample)
        evalLegGait(stridePhase + PI.toFloat(), strideHalfSpan, liftHeight, stanceFraction, strideEnable, rightSample)

        // Subtle standing-turn lift blend when pivoting sharply on the spot
        if (pivotStepWeight > 0.02f && smoothSpeedRatio < 0.28f) {
            val lPivLift = max(0f, sin(stridePhase)) * pivotStepWeight * 0.068f
            val rPivLift = max(0f, -sin(stridePhase)) * pivotStepWeight * 0.068f
            leftSample.footZ = max(leftSample.footZ, BASE_ANKLE_Z + lPivLift)
            rightSample.footZ = max(rightSample.footZ, BASE_ANKLE_Z + rPivLift)
        }

        // Dynamic stance-safe pelvis drop prevents knee locking / straight-leg popping at full stride
        val maxReachFootF = max(abs(leftSample.footF), abs(rightSample.footF))
        val maxLegSafeDz = sqrt(max(0.25f, SAFE_LEG_REACH * SAFE_LEG_REACH - maxReachFootF * maxReachFootF))
        val requiredDrop = max(0f, STAND_HIP_SPAN_Z - maxLegSafeDz)

        // Subtle inverted-pendulum vertical bounce: LOW at double-support contact, HIGH at mid-stance
        val cycleBobWave = -cos(stridePhase * 2f) // -1 at contact (0, PI), +1 at passing (PI/2, 3PI/2)
        val walkBobAmp = 0.017f * walkBlend * (1f - runBlend * 0.3f)
        val runBobAmp = 0.031f * runBlend
        val breathBob = sin(breathPhase) * lerp(0.013f, 0.004f, walkBlend)
        val bodyBob = breathBob + cycleBobWave * (walkBobAmp + runBobAmp)

        // Slight natural pelvis drop on active crouch/run stance (restrained, grounded)
        val pelvisDrop = (requiredDrop + runBlend * 0.018f).coerceIn(0f, 0.088f)

        // Pelvis lateral weight transfer toward the planted support foot + gentle hip roll & yaw
        val contactDiff = (rightSample.contact - leftSample.contact) // +1 right supports, -1 left supports
        val shiftAmp = lerp(0.022f, 0.027f, runBlend) * strideEnable
        val pelvisShiftR = contactDiff * shiftAmp

        val hipRollAmp = lerp(0.032f, 0.044f, runBlend) * strideEnable
        val pelvisRoll = -contactDiff * hipRollAmp

        val strideSplit = (rightSample.footF - leftSample.footF) // + when right foot leads forward
        val pelvisYaw = (strideSplit * lerp(0.32f, 0.42f, runBlend)).coerceIn(-0.15f, 0.15f)

        // Torso counter-rotates against pelvis yaw + subtle shoulder lead into active turns
        val turnLead = (smoothAngVel * 0.028f).coerceIn(-0.14f, 0.14f)
        val torsoTwist = (-pelvisYaw * 1.18f + turnLead + smoothActiveBlend * 0.025f).coerceIn(-0.26f, 0.26f)

        // Continuous forward torso lean (gentle breathing posture -> slight walk lean -> athletic run lean)
        val baseLean = lerp(0.015f, 0.095f, walkBlend) + runBlend * 0.125f
        val torsoLean = (baseLean + smoothStopPitch).coerceIn(-0.04f, 0.27f)

        // Opposite arm swing with slight natural follow-through phase delay
        val armPhase = stridePhase - 0.26f
        val armAmp = lerp(0.24f * walkBlend, 1.02f, runBlend) * strideEnable
        val leftArmSwing = -sin(armPhase) * armAmp
        val rightArmSwing = sin(armPhase) * armAmp

        // Sub-stepped critically-damped springs for restrained backpack, mantle, cloth & scarf lag
        val subSteps = ((safeDt / MAX_SPRING_SUB_DT).toInt() + 1).coerceIn(1, 6)
        val subDt = safeDt / subSteps
        val targetPackLagF = (-localVx / safeMaxSpeed * 0.016f - localAx / 320f).coerceIn(-0.032f, 0.032f)
        val targetPackSwayR = (smoothAngVel * 0.008f - localAr / 360f - pelvisShiftR * 0.45f).coerceIn(-0.028f, 0.028f)
        val footImpactImpulse = if (footstepTriggered) (-0.16f - 0.14f * runBlend) else 0f
        if (footstepTriggered) packVelZ += footImpactImpulse

        val targetClothLagF = (-localVx / safeMaxSpeed * 0.038f - localAx / 240f).coerceIn(-0.058f, 0.058f)
        val targetClothLagR = (smoothAngVel * 0.012f - localAr / 260f).coerceIn(-0.048f, 0.048f)

        val targetScarfLagX = (-vx / safeMaxSpeed) * 0.40f
        val targetScarfLagY = (-vy / safeMaxSpeed) * 0.40f

        for (i in 0 until subSteps) {
            // Backpack spring (stiff & well-strapped, subtle organic bounce/sway)
            packVelF += ((targetPackLagF - packLagF) * 95f - packVelF * 15f) * subDt
            packLagF += packVelF * subDt
            packVelR += ((targetPackSwayR - packSwayR) * 85f - packVelR * 14f) * subDt
            packSwayR += packVelR * subDt
            val targetPackZ = -cycleBobWave * lerp(0.008f, 0.018f, runBlend) * strideEnable
            packVelZ += ((targetPackZ - packBounceZ) * 140f - packVelZ * 17f) * subDt
            packBounceZ += packVelZ * subDt

            // Tunic coattail / shoulder mantle secondary lag
            clothVelF += ((targetClothLagF - clothLagF) * 72f - clothVelF * 13f) * subDt
            clothLagF += clothVelF * subDt
            clothVelR += ((targetClothLagR - clothLagR) * 68f - clothVelR * 12.5f) * subDt
            clothLagR += clothVelR * subDt

            // World-space scarf tail inertia
            scarfVelX += ((targetScarfLagX - scarfLagX) * 64f - scarfVelX * 12f) * subDt
            scarfLagX += scarfVelX * subDt
            scarfVelY += ((targetScarfLagY - scarfLagY) * 64f - scarfVelY * 12f) * subDt
            scarfLagY += scarfVelY * subDt
        }

        packLagF = packLagF.coerceIn(-0.036f, 0.036f)
        packSwayR = packSwayR.coerceIn(-0.032f, 0.032f)
        packBounceZ = packBounceZ.coerceIn(-0.036f, 0.036f)
        val backpackRoll = (packSwayR * 1.85f - pelvisRoll * 0.45f).coerceIn(-0.085f, 0.085f)

        val flutter = sin(breathPhase * 2.1f + stridePhase * 0.85f) *
            (0.032f + smoothSpeedRatio * 0.095f + transitionPulse * 0.045f)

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
            scarfLagX = scarfLagX,
            scarfLagY = scarfLagY,
            scarfFlutter = flutter,
            activePoseBlend = smoothActiveBlend,
            transitionPulse = transitionPulse,
            isActivatingTransition = isActivatingTransition,
            fireRecoil = fireRecoil,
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
            clothLagF = clothLagF.coerceIn(-0.065f, 0.065f),
            clothLagR = clothLagR.coerceIn(-0.055f, 0.055f),
            isLeftFootStrike = lastFootstepIsLeft,
        )
        return footstepTriggered
    }

    /**
     * Evaluates one leg across normalized cycle u in [0, 1):
     * - [0, stanceFrac): linear rearward ground-locked stance (heel strike -> flat -> toe push-off)
     * - [stanceFrac, 1): smooth arched forward swing clearing the sand with ankle recovery
     */
    private fun evalLegGait(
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
            // Linear rearward sweep matching world travel during contact
            out.footF = lerp(halfSpan, -halfSpan, s)
            // Heel-strike -> flat planted -> subtle push-off heel lift
            val heelLift = if (s > 0.72f) smoothstep(0.72f, 1.0f, s) * 0.022f * enable else 0f
            out.footZ = BASE_ANKLE_Z + heelLift
            out.footPitch = when {
                s < 0.18f -> -0.22f * (1f - s / 0.18f) * enable       // Dorsiflex heel strike
                s > 0.66f -> 0.34f * smoothstep(0.66f, 1.0f, s) * enable // Plantarflex toe push-off
                else -> 0f
            }
            out.contact = if (s > 0.86f) lerp(1f, 0.55f, (s - 0.86f) / 0.14f) else 1f
            out.liftNorm = (heelLift / 0.22f).coerceIn(0f, 1f)
        } else {
            val s = ((u - stanceFrac) / swingFrac).coerceIn(0f, 1f)
            // Smooth forward drive with brisk mid-swing knee advancement
            val eased = s * s * (3f - 2f * s)
            out.footF = lerp(-halfSpan, halfSpan, eased)
            // Slightly early-biased lift arc clears sand cleanly then settles into heel-strike
            val arcPhase = s.pow(0.86f) * PI.toFloat()
            val lift = sin(arcPhase) * liftHeight
            out.footZ = BASE_ANKLE_Z + lift
            // Smoothly recover ankle from push-off toe-down -> relaxed clearance -> heel-strike dorsiflexion
            out.footPitch = when {
                s < 0.32f -> lerp(0.34f, -0.04f, s / 0.32f) * enable
                s < 0.78f -> lerp(-0.04f, -0.14f, (s - 0.32f) / 0.46f) * enable
                else -> lerp(-0.14f, -0.22f, (s - 0.78f) / 0.22f) * enable
            }
            out.contact = when {
                s < 0.08f -> lerp(0.55f, 0f, s / 0.08f)
                s > 0.90f -> lerp(0f, 0.65f, (s - 0.90f) / 0.10f)
                else -> 0f
            }
            out.liftNorm = (lift / 0.24f).coerceIn(0f, 1f)
        }

        // Normalized [-1, 1] swing signal kept for legacy callers / coattail flare
        out.swingNorm = if (halfSpan > 1e-4f) (out.footF / 0.30f).coerceIn(-1.15f, 1.15f) else 0f
    }

    private fun expFactor(stiffness: Float, dt: Float): Float =
        (1f - exp(-stiffness * dt)).coerceIn(0f, 1f)

    private fun smoothstep(edge0: Float, edge1: Float, x: Float): Float {
        val t = ((x - edge0) / (edge1 - edge0).coerceAtLeast(1e-5f)).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun lerp(a: Float, b: Float, t: Float): Float = a + (b - a) * t

    companion object {
        private const val TWO_PI = (2.0 * PI).toFloat()
        private const val MAX_SPRING_SUB_DT = 1f / 120f
        const val BASE_ANKLE_Z = 0.115f
        private const val STAND_HIP_SPAN_Z = 0.733f // 0.88 - 0.032 - 0.115
        private const val SAFE_LEG_REACH = 0.746f   // keeps knees softly flexed (< 0.766 * 0.992)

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
