package com.example.game.gpu

import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.character.CharacterPose
import com.example.game.character.MechLoadout
import com.example.game.equipment.VisualShapeArchetype
import com.example.game.projection.Projection25D
import com.example.game.weapon.WeaponArchetype
import com.example.game.weapon.WeaponMuzzleStyle
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 16 rigid articulated transform nodes driving the cached static 3D mech meshes
 * without rebuilding vertex buffers per frame.
 *
 * Local coordinate convention for all mesh parts & bones:
 *   +X = right (starboard), +Y = forward, +Z = up (right-handed, in meters).
 */
enum class MechBone(val index: Int) {
    PELVIS(0),
    TORSO(1),
    BACKPACK(2),
    HEAD(3),
    L_THIGH(4),
    L_SHIN(5),
    L_FOOT(6),
    R_THIGH(7),
    R_SHIN(8),
    R_FOOT(9),
    L_SHOULDER(10),
    L_UPPER_ARM(11),
    L_FOREARM(12),
    R_SHOULDER(13),
    R_UPPER_ARM(14),
    R_FOREARM(15),
    WEAPON(16),
    ;

    companion object {
        const val COUNT = 17
    }
}

data class Vec3(
    var x: Float = 0f,
    var y: Float = 0f,
    var z: Float = 0f,
) {
    fun set(nx: Float, ny: Float, nz: Float) {
        x = nx; y = ny; z = nz
    }
}

/**
 * Pre-allocated per-frame kinematic output (zero heap allocations in the render loop).
 */
class MechSkeletonState {
    val boneMatrices: Array<FloatArray> = Array(MechBone.COUNT) { FloatArray(16) }
    val gunMuzzleLocal = Vec3()
    val gunFrontLocal = Vec3()
    val gunRearLocal = Vec3()
    val leftFootLocal = Vec3()
    val rightFootLocal = Vec3()
    val headTopLocal = Vec3()

    // Reusable joint positions in mech-local space (x=Right, y=Forward, z=Up)
    val jPelvis = Vec3()
    val jWaist = Vec3()
    val jChest = Vec3()
    val jNeckBase = Vec3()
    val jHead = Vec3()
    val jLHip = Vec3()
    val jRHip = Vec3()
    val jLKnee = Vec3()
    val jRKnee = Vec3()
    val jLAnkle = Vec3()
    val jRAnkle = Vec3()
    val jLShoulder = Vec3()
    val jRShoulder = Vec3()
    val jLElbow = Vec3()
    val jRElbow = Vec3()
    val jLHand = Vec3()
    val jRHand = Vec3()
    val jGunRear = Vec3()
    val jGunFront = Vec3()
    val jGunMuzzle = Vec3()

    // Length scaling along limb bones so variant proportions fit 2-bone IK exactly
    var thighLen: Float = 0.420f
    var shinLen: Float = 0.415f
    var upperArmLen: Float = 0.298f
    var forearmLen: Float = 0.276f
}

/**
 * Shared 2-bone IK solver and 4x4 matrix math binding [CharacterPose] + [MechLoadout]
 * identically to both GPU OpenGL ES mesh rendering and [Projection25D] screen alignment.
 */
object MechKinematics {

    fun solveSkeleton(
        pose: CharacterPose,
        loadout: MechLoadout,
        out: MechSkeletonState,
    ) {
        val bob = pose.bodyBobMeters
        val lean = pose.torsoLean
        val twist = pose.torsoTwist
        val activeBlend = pose.activePoseBlend
        val recoil = pose.fireRecoil.coerceIn(0f, 1f)
        val effKick = if (pose.fireRecoilKick > 0f) pose.fireRecoilKick else recoil
        val reload = pose.reloadProgress.coerceIn(0f, 1f)
        val reloadBell = if (reload > 0.001f) sin(reload * PI.toFloat()) else 0f

        val leanFwd = lean * 0.25f
        val pDrop = pose.pelvisDropMeters
        val pShiftR = pose.pelvisShiftR
        val bankR = pose.bodyRoll
        val pelvisYaw = pose.pelvisYaw

        val hipZ = 0.92f + bob - pDrop
        val waistZ = 1.11f + bob * 0.98f - pDrop * 0.94f
        val chestZ = 1.44f + bob - pDrop * 0.88f + activeBlend * 0.012f
        val neckZ = 1.56f + bob - pDrop * 0.86f + activeBlend * 0.010f
        val headZ = 1.71f + bob - pDrop * 0.84f + activeBlend * 0.008f

        out.jPelvis.set(pShiftR, 0f, hipZ)
        out.jWaist.set(pShiftR * 0.92f + bankR * 0.24f, leanFwd * 0.35f, waistZ)
        out.jChest.set(pShiftR * 0.72f + bankR * 0.56f, leanFwd * 0.90f, chestZ)
        out.jNeckBase.set(pShiftR * 0.62f + bankR * 0.64f, leanFwd * 1.02f, neckZ)
        out.jHead.set(pShiftR * 0.58f + bankR * 0.60f, leanFwd * 1.10f, headZ)
        out.headTopLocal.set(out.jHead.x, out.jHead.y, headZ + 0.16f)

        val legSpacing = 0.168f + activeBlend * 0.010f
        val sinPY = sin(pelvisYaw)
        val cosPY = cos(pelvisYaw)
        val hipDropR = pose.pelvisRoll * legSpacing
        out.jLHip.set(pShiftR - cosPY * legSpacing, sinPY * legSpacing, hipZ - 0.030f - hipDropR)
        out.jRHip.set(pShiftR + cosPY * legSpacing, -sinPY * legSpacing, hipZ - 0.030f + hipDropR)

        out.jLAnkle.set(-legSpacing, pose.leftFootF, pose.leftFootZ)
        out.jRAnkle.set(legSpacing, pose.rightFootF, pose.rightFootZ)
        out.leftFootLocal.set(out.jLAnkle.x, out.jLAnkle.y, 0f)
        out.rightFootLocal.set(out.jRAnkle.x, out.jRAnkle.y, 0f)

        solveTwoBoneIK(
            out.jLHip.x, out.jLHip.y, out.jLHip.z,
            out.jLAnkle.x, out.jLAnkle.y, out.jLAnkle.z,
            poleX = -0.07f, poleY = 1.0f, poleZ = 0.14f,
            len1 = 0.420f, len2 = 0.415f,
            outMid = out.jLKnee, outEnd = out.jLAnkle,
        )
        solveTwoBoneIK(
            out.jRHip.x, out.jRHip.y, out.jRHip.z,
            out.jRAnkle.x, out.jRAnkle.y, out.jRAnkle.z,
            poleX = 0.07f, poleY = 1.0f, poleZ = 0.14f,
            len1 = 0.420f, len2 = 0.415f,
            outMid = out.jRKnee, outEnd = out.jRAnkle,
        )

        val armsArchBonus = when (loadout.equipment.arms?.visualVariant?.archetype) {
            null -> -0.024f
            VisualShapeArchetype.AEGIS_SIEGE -> 0.032f
            VisualShapeArchetype.PHANTOM_RECON -> -0.012f
            VisualShapeArchetype.SENTINEL_GYRO -> 0.010f
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> 0f
        }
        val shExtra = loadout.armorPlating.massFactor * 0.022f + armsArchBonus
        val shHalfW = 0.302f + activeBlend * 0.014f + shExtra
        val sinT = sin(twist)
        val cosT = cos(twist)
        val shTiltZ = bankR * 0.16f
        out.jLShoulder.set(out.jChest.x - cosT * shHalfW, out.jChest.y - sinT * shHalfW, chestZ - 0.010f + shTiltZ)
        out.jRShoulder.set(out.jChest.x + cosT * shHalfW, out.jChest.y + sinT * shHalfW, chestZ - 0.010f - shTiltZ)

        val weapon = loadout.weaponModel
        val recoilBoost = weapon.recoilKick.coerceIn(0.55f, 1.58f)
        val arch = if (pose.fireRecoilKick > 0f) pose.fireRecoilArchetype else weapon.archetype
        val backKickScale = when (arch) {
            WeaponArchetype.AUTOMATIC -> 0.88f
            WeaponArchetype.LASER -> 0.52f
            WeaponArchetype.SNIPER -> 1.32f
            WeaponArchetype.MAGAZINE -> 0.96f
            WeaponArchetype.SCATTER -> 1.24f
        }
        val climbScale = when (arch) {
            WeaponArchetype.AUTOMATIC -> 0.58f
            WeaponArchetype.LASER -> 0.28f
            WeaponArchetype.SNIPER -> 0.34f
            WeaponArchetype.MAGAZINE -> 0.72f
            WeaponArchetype.SCATTER -> 1.65f
        }
        val sideTorqueScale = when (arch) {
            WeaponArchetype.AUTOMATIC -> 0.14f
            WeaponArchetype.LASER -> 0.08f
            WeaponArchetype.SNIPER -> 0.44f
            WeaponArchetype.MAGAZINE -> 0.24f
            WeaponArchetype.SCATTER -> 0.52f
        }
        val braceKickScale = when (arch) {
            WeaponArchetype.AUTOMATIC -> 0.06f
            WeaponArchetype.LASER -> 0.02f
            WeaponArchetype.SNIPER -> 0.26f
            WeaponArchetype.MAGAZINE -> 0.14f
            WeaponArchetype.SCATTER -> 0.34f
        }
        val rotaryJitter = if (arch == WeaponArchetype.AUTOMATIC) {
            (if ((pose.fireShotSeed and 1) == 0) 1f else -1f) * 0.009f * recoil
        } else {
            0f
        }

        val rCarryF = pose.rightArmSwing * 0.020f
        val rCarryZ = abs(pose.rightArmSwing) * 0.012f
        val effRecoil = effKick * recoilBoost
        val rHandF = 0.35f + activeBlend * 0.025f + rCarryF - effRecoil * 0.088f * backKickScale - reloadBell * 0.045f
        val rHandR = 0.255f + out.jChest.x * 0.20f + shExtra * 0.45f + effRecoil * 0.030f * sideTorqueScale + rotaryJitter - reloadBell * 0.055f
        val rHandZ = 1.13f + bob - pDrop * 0.78f + rCarryZ - activeBlend * 0.008f + effRecoil * 0.026f * climbScale - reloadBell * 0.055f
        out.jRHand.set(rHandR, rHandF, rHandZ)

        val lBraceShiftF = when (loadout.armAttachment) {
            ArmAttachment.ROTARY_AUTOCANNON -> 0f
            ArmAttachment.TWIN_PLASMA_LANCE -> 0.09f
            ArmAttachment.HEAVY_SIEGE_GAUNTLET -> 0.14f
        }
        val lBraceLiftZ = when (loadout.armAttachment) {
            ArmAttachment.ROTARY_AUTOCANNON -> 0f
            ArmAttachment.TWIN_PLASMA_LANCE -> 0.07f
            ArmAttachment.HEAVY_SIEGE_GAUNTLET -> 0.12f
        }
        val lFwdDrive = max(0f, pose.leftArmSwing)
        val lIdleF = out.jLShoulder.y + pose.leftArmSwing * 0.22f + 0.065f + activeBlend * 0.040f + lBraceShiftF - effRecoil * 0.045f * braceKickScale
        val lIdleR = out.jLShoulder.x - (0.018f + activeBlend * 0.014f) + lFwdDrive * 0.015f - effRecoil * 0.022f * braceKickScale
        val lIdleZ = 0.915f + bob - pDrop * 0.72f + lFwdDrive * 0.135f + max(0f, -pose.leftArmSwing) * 0.055f + activeBlend * 0.030f + lBraceLiftZ + effRecoil * 0.038f * braceKickScale

        val magPull = sin((reload * 2f).coerceIn(0f, 1f) * PI.toFloat()) * 0.048f
        val magWellF = rHandF + 0.16f
        val magWellR = rHandR - 0.05f
        val magWellZ = rHandZ - 0.085f - magPull

        out.jLHand.set(
            lIdleR + (magWellR - lIdleR) * reloadBell,
            lIdleF + (magWellF - lIdleF) * reloadBell,
            lIdleZ + (magWellZ - lIdleZ) * reloadBell,
        )

        solveTwoBoneIK(
            out.jLShoulder.x, out.jLShoulder.y, out.jLShoulder.z,
            out.jLHand.x, out.jLHand.y, out.jLHand.z,
            poleX = -0.44f + reloadBell * 0.14f, poleY = -0.80f + reloadBell * 0.58f, poleZ = -0.18f,
            len1 = 0.295f, len2 = 0.275f,
            outMid = out.jLElbow, outEnd = out.jLHand,
        )
        solveTwoBoneIK(
            out.jRShoulder.x, out.jRShoulder.y, out.jRShoulder.z,
            out.jRHand.x, out.jRHand.y, out.jRHand.z,
            poleX = 0.52f, poleY = -0.76f, poleZ = -0.22f,
            len1 = 0.300f, len2 = 0.278f,
            outMid = out.jRElbow, outEnd = out.jRHand,
        )

        val muzzleExtraLen = if (weapon.isDefault) {
            0f
        } else {
            ((weapon.shape.barrelLengthScale - 1.0f) * 0.58f).coerceIn(-0.14f, 0.30f) +
                if (weapon.shape.muzzle == WeaponMuzzleStyle.SUPPRESSOR_LONG) 0.06f else 0f
        }
        val gunPitch = effRecoil * 0.095f * climbScale - reloadBell * 0.20f
        out.jGunRear.set(rHandR, rHandF - 0.03f, rHandZ + 0.052f)
        out.jGunFront.set(rHandR, rHandF + 0.36f, rHandZ + 0.056f + gunPitch * 0.14f)
        out.jGunMuzzle.set(rHandR, rHandF + 0.61f + muzzleExtraLen, rHandZ + 0.056f + gunPitch * 0.22f)
        out.gunRearLocal.set(out.jGunRear.x, out.jGunRear.y, out.jGunRear.z)
        out.gunFrontLocal.set(out.jGunFront.x, out.jGunFront.y, out.jGunFront.z)
        out.gunMuzzleLocal.set(out.jGunMuzzle.x, out.jGunMuzzle.y, out.jGunMuzzle.z)

        // Populate 16 column-major OpenGL 4x4 bone transforms (origin-to-world mech local space)
        setEulerBoneMatrix(
            out.boneMatrices[MechBone.PELVIS.index],
            out.jPelvis.x, out.jPelvis.y, out.jPelvis.z,
            pitch = lean * 0.12f,
            roll = pose.pelvisRoll,
            yaw = pelvisYaw,
        )

        setEulerBoneMatrix(
            out.boneMatrices[MechBone.TORSO.index],
            out.jChest.x, out.jChest.y, out.jChest.z,
            pitch = lean * 0.32f,
            roll = bankR * 0.68f,
            yaw = twist,
        )

        val packTopZ = out.jChest.z + 0.16f + pose.backpackBounce
        val packBaseY = out.jChest.y - 0.165f + pose.backpackLagF
        val packBaseX = out.jChest.x + pose.backpackSwayR
        setEulerBoneMatrix(
            out.boneMatrices[MechBone.BACKPACK.index],
            packBaseX, packBaseY, packTopZ - 0.18f,
            pitch = lean * 0.28f - effKick * 0.04f,
            roll = pose.backpackRoll + bankR * 0.50f,
            yaw = twist * 0.90f,
        )

        setEulerBoneMatrix(
            out.boneMatrices[MechBone.HEAD.index],
            out.jHead.x, out.jHead.y, out.jHead.z,
            pitch = lean * 0.22f - effKick * 0.03f,
            roll = bankR * 0.42f,
            yaw = twist * 0.45f,
        )

        // Limbs aligned along their local Z axis from start joint (z=0) to end joint (z=-length)
        setLimbBoneMatrix(
            out.boneMatrices[MechBone.L_THIGH.index],
            out.jLHip, out.jLKnee,
            refFwdX = sinPY * 0.2f, refFwdY = cosPY, refFwdZ = 0f,
        )
        setLimbBoneMatrix(
            out.boneMatrices[MechBone.L_SHIN.index],
            out.jLKnee, out.jLAnkle,
            refFwdX = sinPY * 0.2f, refFwdY = cosPY, refFwdZ = 0f,
        )
        setEulerBoneMatrix(
            out.boneMatrices[MechBone.L_FOOT.index],
            out.jLAnkle.x, out.jLAnkle.y, out.jLAnkle.z,
            pitch = -pose.leftFootPitch,
            roll = pose.pelvisRoll * 0.18f,
            yaw = pelvisYaw * 0.35f,
        )

        setLimbBoneMatrix(
            out.boneMatrices[MechBone.R_THIGH.index],
            out.jRHip, out.jRKnee,
            refFwdX = sinPY * 0.2f, refFwdY = cosPY, refFwdZ = 0f,
        )
        setLimbBoneMatrix(
            out.boneMatrices[MechBone.R_SHIN.index],
            out.jRKnee, out.jRAnkle,
            refFwdX = sinPY * 0.2f, refFwdY = cosPY, refFwdZ = 0f,
        )
        setEulerBoneMatrix(
            out.boneMatrices[MechBone.R_FOOT.index],
            out.jRAnkle.x, out.jRAnkle.y, out.jRAnkle.z,
            pitch = -pose.rightFootPitch,
            roll = pose.pelvisRoll * 0.18f,
            yaw = pelvisYaw * 0.35f,
        )

        setEulerBoneMatrix(
            out.boneMatrices[MechBone.L_SHOULDER.index],
            out.jLShoulder.x, out.jLShoulder.y, out.jLShoulder.z,
            pitch = lean * 0.22f + pose.leftArmSwing * 0.22f,
            roll = bankR * 0.55f,
            yaw = twist,
        )
        setLimbBoneMatrix(
            out.boneMatrices[MechBone.L_UPPER_ARM.index],
            out.jLShoulder, out.jLElbow,
            refFwdX = -sinT, refFwdY = cosT, refFwdZ = 0f,
        )
        setLimbBoneMatrix(
            out.boneMatrices[MechBone.L_FOREARM.index],
            out.jLElbow, out.jLHand,
            refFwdX = -sinT, refFwdY = cosT, refFwdZ = 0f,
        )

        setEulerBoneMatrix(
            out.boneMatrices[MechBone.R_SHOULDER.index],
            out.jRShoulder.x, out.jRShoulder.y, out.jRShoulder.z,
            pitch = lean * 0.22f - effRecoil * 0.08f,
            roll = bankR * 0.55f,
            yaw = twist,
        )
        setLimbBoneMatrix(
            out.boneMatrices[MechBone.R_UPPER_ARM.index],
            out.jRShoulder, out.jRElbow,
            refFwdX = -sinT, refFwdY = cosT, refFwdZ = 0f,
        )
        setLimbBoneMatrix(
            out.boneMatrices[MechBone.R_FOREARM.index],
            out.jRElbow, out.jRHand,
            refFwdX = -sinT, refFwdY = cosT, refFwdZ = 0f,
        )
        // Equipped weapon anchored cleanly at right hand aligned forward along mech aim + gunPitch
        setEulerBoneMatrix(
            out.boneMatrices[MechBone.WEAPON.index],
            out.jRHand.x, out.jRHand.y, out.jRHand.z,
            pitch = gunPitch,
            roll = sideTorqueScale * effRecoil * 0.05f,
            yaw = twist * 0.22f,
        )
    }

    /**
     * Builds the exact OpenGL Clip-Space Matrix mapping Mech-Local Right-Handed (X=Right, Y=Fwd, Z=Up)
     * directly into [Projection25D]-registered framebuffer coordinates where Bitmap row 0 = top of screen,
     * with real 3D Z-buffer depth and gentle telephoto perspective w (`1 + depth * 0.032`) for true
     * perspective-correct surface interpolation while staying pixel-locked to ground shadows and buildings.
     */
    fun buildMechViewProjMatrix(
        facingAngleRad: Float,
        pitchDegrees: Float,
        scalePxPerMeter: Float,
        fboWidthPx: Int,
        fboHeightPx: Int,
        anchorPxX: Float,
        anchorPxY: Float,
        outMatrix: FloatArray,
        outWorldRot3x3: FloatArray? = null,
    ) {
        val pitchRad = Math.toRadians(pitchDegrees.toDouble())
        val sinP = sin(pitchRad).toFloat()
        val cosP = cos(pitchRad).toFloat()

        // Facing in world (wx East+, wy South+) -> convert to right-handed (East+, North+, Up+)
        // fwd_East = cos(a), fwd_North = -sin(a)
        // right_East = sin(a), right_North = cos(a)? Wait:
        // In Canvas (wx=East, wy=South): fwd=(cos a, sin a), right=(-sin a, cos a).
        // Therefore in (East+, North+): right_East = -sin(a), right_North = -cos(a)!
        // Check: fwd_East*right_North - fwd_North*right_East = cos*(-cos) - (-sin)*(-sin) = -1?
        // Wait: right of North (+90° South-is-negative -> a = -PI/2):
        //   fwd = (cos(-PI/2), sin(-PI/2)) = (0, -1) in East/South -> (0, +1) in East/North (North!).
        //   right of someone facing North = EAST (+1, 0)!
        //   Check formula: (-sin(-PI/2), -cos(-PI/2)) = (+1, 0) = EAST!
        //   And right x fwd = (+1, 0, 0) x (0, +1, 0) = (0, 0, +1) = +UP! Pure +1 determinant right-handed!
        val cA = cos(facingAngleRad)
        val sA = sin(facingAngleRad)

        val rEast = -sA
        val rNorth = -cA
        val fEast = cA
        val fNorth = -sA

        if (outWorldRot3x3 != null && outWorldRot3x3.size >= 9) {
            // Column-major 3x3 world-space lighting basis (East+, South+, Up+) matching DayNightCycle
            outWorldRot3x3[0] = rEast; outWorldRot3x3[1] = -rNorth; outWorldRot3x3[2] = 0f
            outWorldRot3x3[3] = fEast; outWorldRot3x3[4] = -fNorth; outWorldRot3x3[5] = 0f
            outWorldRot3x3[6] = 0f; outWorldRot3x3[7] = 0f; outWorldRot3x3[8] = 1f
        }

        // Convert mech-local (X=Right, Y=Fwd, Z=Up) -> screen pixels relative to FBO center
        // From Projection25D:
        //   screenX = anchorX + (wx_d) * scale
        //   screenY = anchorY + (wy_south_d * sinP - wz_d * cosP) * scale
        // Note wy_south_d = -wy_north_d
        val halfW = (fboWidthPx.coerceAtLeast(1) * 0.5f)
        val halfH = (fboHeightPx.coerceAtLeast(1) * 0.5f)
        val offsetX = anchorPxX - halfW
        val offsetY = anchorPxY - halfH

        // Column-major 4x4 projection * rotation matrix:
        // ndcX = (offsetX + (rEast*x + fEast*y)*scale) / halfW
        // ndcY = (offsetY + ((-rNorth*x - fNorth*y)*sinP - z*cosP)*scale) / halfH   (+ndcY = downward to match Bitmap row 0)
        // depthMeters (away from elevated South-Up camera = +North*cosP - Up*sinP):
        //   depth = (rNorth*cosP)*x + (fNorth*cosP)*y + (-sinP)*z
        // ndcZ = depth / 3.5f (maps [-3.5m..+3.5m] comfortably inside [-1..+1])
        // clipW = 1.0 + depth * 0.028f (gentle telephoto perspective for real 1/w hardware interpolation)
        val s = scalePxPerMeter
        val invW = 1f / halfW
        val invH = 1f / halfH
        val invDepthRange = 1f / 3.5f
        val perspK = 0.028f

        // Column 0 (X = Mech Right)
        val dX = rNorth * cosP
        outMatrix[0] = (rEast * s) * invW
        outMatrix[1] = (-rNorth * sinP * s) * invH
        outMatrix[2] = dX * invDepthRange
        outMatrix[3] = dX * perspK

        // Column 1 (Y = Mech Forward)
        val dY = fNorth * cosP
        outMatrix[4] = (fEast * s) * invW
        outMatrix[5] = (-fNorth * sinP * s) * invH
        outMatrix[6] = dY * invDepthRange
        outMatrix[7] = dY * perspK

        // Column 2 (Z = Mech Up)
        val dZ = -sinP
        outMatrix[8] = 0f
        outMatrix[9] = (-cosP * s) * invH
        outMatrix[10] = dZ * invDepthRange
        outMatrix[11] = dZ * perspK

        // Column 3 (Translation relative to FBO center)
        outMatrix[12] = offsetX * invW
        outMatrix[13] = offsetY * invH
        outMatrix[14] = 0f
        outMatrix[15] = 1f
    }

    /**
     * World-space eye view vector in (East+, South+, Up+) matching [DayNightCycle] sun vector convention.
     */
    fun cameraViewDirWorld(pitchDegrees: Float): FloatArray {
        val rad = Math.toRadians(pitchDegrees.toDouble())
        // Eye looks from South-Up toward North-Down; vector TOWARD eye is (+South*cosP, +Up*sinP) -> WAIT:
        // Wait: Looking DOWN along F_world = (0, -cosP_north=North*cosP, -sinP_up): actually camera is at South (+wy_south) looking North (-wy_south) and Down (-wz).
        // So vector from surface TOWARD camera = (East=0, South=+cosP, Up=+sinP)? Wait let's check dot(Up, View):
        // At pitch=35°, elevated slightly above horizon -> camera is 35° above ground -> +wz_up = sin(35°), +wy_south = cos(35°)!
        return floatArrayOf(0f, cos(rad).toFloat(), sin(rad).toFloat())
    }

    private fun setEulerBoneMatrix(
        m: FloatArray,
        tx: Float,
        ty: Float,
        tz: Float,
        pitch: Float,
        roll: Float,
        yaw: Float,
    ) {
        val cx = cos(pitch); val sx = sin(pitch)
        val cy = cos(roll); val sy = sin(roll)
        val cz = cos(yaw); val sz = sin(yaw)

        // Combined Rz(yaw) * Rx(pitch) * Ry(roll) column-major
        m[0] = cz * cy - sz * sx * sy
        m[1] = sz * cy + cz * sx * sy
        m[2] = -cx * sy
        m[3] = 0f

        m[4] = -sz * cx
        m[5] = cz * cx
        m[6] = sx
        m[7] = 0f

        m[8] = cz * sy + sz * sx * cy
        m[9] = sz * sy - cz * sx * cy
        m[10] = cx * cy
        m[11] = 0f

        m[12] = tx
        m[13] = ty
        m[14] = tz
        m[15] = 1f
    }

    /**
     * Orients a limb bone so local origin (0,0,0) sits at [start],
     * local `-Z` axis points along (end - start) toward [end],
     * and local `+Y` aligns with [refFwdX, refFwdY, refFwdZ] orthogonalized cleanly.
     */
    private fun setLimbBoneMatrix(
        m: FloatArray,
        start: Vec3,
        end: Vec3,
        refFwdX: Float,
        refFwdY: Float,
        refFwdZ: Float,
    ) {
        var dx = end.x - start.x
        var dy = end.y - start.y
        var dz = end.z - start.z
        val len = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
        // Local +Z points back toward start (upward along bone), so local -Z points toward end!
        val zx = -dx / len
        val zy = -dy / len
        val zz = -dz / len

        // Local X = refFwd × Z
        var xx = refFwdY * zz - refFwdZ * zy
        var xy = refFwdZ * zx - refFwdX * zz
        var xz = refFwdX * zy - refFwdY * zx
        var xLen = sqrt(xx * xx + xy * xy + xz * xz)
        if (xLen < 1e-4f) {
            xx = 1f; xy = 0f; xz = 0f
        } else {
            xx /= xLen; xy /= xLen; xz /= xLen
        }

        // Local Y = Z × X
        val yx = zy * xz - zz * xy
        val yy = zz * xx - zx * xz
        val yz = zx * xy - zy * xx

        m[0] = xx; m[1] = xy; m[2] = xz; m[3] = 0f
        m[4] = yx; m[5] = yy; m[6] = yz; m[7] = 0f
        m[8] = zx; m[9] = zy; m[10] = zz; m[11] = 0f
        m[12] = start.x; m[13] = start.y; m[14] = start.z; m[15] = 1f
    }

    private fun solveTwoBoneIK(
        ax: Float, ay: Float, az: Float,
        tx: Float, ty: Float, tz: Float,
        poleX: Float, poleY: Float, poleZ: Float,
        len1: Float, len2: Float,
        outMid: Vec3,
        outEnd: Vec3,
    ) {
        var dx = tx - ax
        var dy = ty - ay
        var dz = tz - az
        val rawDist = sqrt(dx * dx + dy * dy + dz * dz).coerceAtLeast(1e-4f)
        val minDist = abs(len1 - len2) + 0.014f
        val maxDist = (len1 + len2) * 0.992f
        val d = rawDist.coerceIn(minDist, maxDist)

        dx /= rawDist; dy /= rawDist; dz /= rawDist
        outEnd.set(ax + dx * d, ay + dy * d, az + dz * d)

        val along = ((len1 * len1 - len2 * len2 + d * d) / (2f * d)).coerceIn(-len1, len1)
        val perp = sqrt(max(0f, len1 * len1 - along * along))

        val pDot = poleX * dx + poleY * dy + poleZ * dz
        var px = poleX - pDot * dx
        var py = poleY - pDot * dy
        var pz = poleZ - pDot * dz
        val pLen = sqrt(px * px + py * py + pz * pz)
        if (pLen < 1e-4f) {
            px = 0f; py = 1f; pz = 0f
        } else {
            px /= pLen; py /= pLen; pz /= pLen
        }

        outMid.set(
            ax + dx * along + px * perp,
            ay + dy * along + py * perp,
            az + dz * along + pz * perp,
        )
    }

    fun multiplyMat4Vec4(
        m: FloatArray,
        x: Float,
        y: Float,
        z: Float,
        w: Float = 1f,
        out: FloatArray,
    ) {
        out[0] = m[0] * x + m[4] * y + m[8] * z + m[12] * w
        out[1] = m[1] * x + m[5] * y + m[9] * z + m[13] * w
        out[2] = m[2] * x + m[6] * y + m[10] * z + m[14] * w
        out[3] = m[3] * x + m[7] * y + m[11] * z + m[15] * w
    }
}
