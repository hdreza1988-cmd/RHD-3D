package com.example.game.character

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.game.projection.Projection25D
import com.example.game.projection.ScreenPoint
import com.example.game.render.RenderCache
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Renders an original stylized 2.5D industrial humanoid mech directly in 3D character
 * space and projects every faceted surface through [Projection25D].
 *
 * Design principles:
 * - Heavy industrial utility-walker proportions inspired by classic exo-loader / AMP aesthetics
 *   while maintaining a distinct original chassis, roll-cage sensor turret, and angular cowling
 * - Palette: industrial hazard yellow, deep charcoal gray, and brushed metallic silver with
 *   chipped/scuffed edge wear, panel seam lines, and restrained amber/cyan indicator lights
 * - True 2-bone analytical IK keeps heavy hydraulic legs & arms coherently connected across
 *   idle, weight-transferred mechanical walking, turning, firing recoil, and reloading
 * - Exact orthographic depth sorting (wy * cosPitch + wz * sinPitch) and back-face culling
 * - Zero per-frame heap allocations (pre-allocated face pool, scratch vectors, and index sort)
 */
class CharacterArtwork {

    // -------------------------------------------------------------------------
    // Industrial Mech Palette (Hazard Yellow, Charcoal Gray, Metallic Silver, Restrained Lights)
    // -------------------------------------------------------------------------
    private val colMechYellow = Color.parseColor("#DF9E22")       // Main industrial yellow cowling
    private val colMechYellowHi = Color.parseColor("#F0B83D")     // Upper angled hood & shoulder bevel
    private val colMechYellowWear = Color.parseColor("#B87E17")   // Scuffed lower edge & weathered plate

    private val colCharcoal = Color.parseColor("#2B3037")         // Heavy structural chassis & housings
    private val colCharcoalDark = Color.parseColor("#1C1F24")     // Deep recessed joints, vents & soles
    private val colCharcoalPanel = Color.parseColor("#3D444E")    // Layered charcoal armor & autocannon

    private val colSteel = Color.parseColor("#A8B2BC")            // Brushed metallic silver pistons/trim
    private val colSteelBright = Color.parseColor("#C8D1DA")      // Machined collar & scratched edge wear
    private val colSteelDark = Color.parseColor("#6B747E")        // Hinges, exhaust stacks & finger knuckles

    private val colOpticAmber = Color.parseColor("#FFA928")       // Restrained sensor visor optics & rear vent
    private val colStatusCyan = Color.parseColor("#47C7BE")       // Subtle chest & rear power status slit
    private val colPlasmaCyan = Color.parseColor("#3BE8F5")       // Plasma lance coils & muzzle glow
    private val colPlasmaCore = Color.parseColor("#BDFBFF")       // High-intensity plasma filament
    private val colPlasmaHousing = Color.parseColor("#2A3D49")    // Insulated slate plasma shroud
    private val colSiegeHazard = Color.parseColor("#E36D24")      // Heavy siege caution accent
    private val colJuggernautPlate = Color.parseColor("#4C5460") // Heavy composite gunmetal plating

    private val colSilhouetteTint = Color.argb(136, 232, 168, 52)
    private val colEdgeSubtle = Color.argb(88, 22, 24, 28)        // Crisp industrial panel seam lines
    private val colEdgeCrisp = Color.argb(132, 16, 18, 22)        // Heavy tread sole & armored rim borders

    // Dynamic light direction & tint (updated per draw from DayNightCycle)
    private var sunX = -0.555f
    private var sunY = -0.230f
    private var sunZ = 0.799f
    private var sunTintR = 255f
    private var sunTintG = 240f
    private var sunTintB = 210f
    private var activeNightFactor = 0f

    // -------------------------------------------------------------------------
    // Pre-allocated Face Pool (zero allocation inside drawCharacter)
    // -------------------------------------------------------------------------
    private class PolyFace {
        var x0 = 0f; var y0 = 0f
        var x1 = 0f; var y1 = 0f
        var x2 = 0f; var y2 = 0f
        var x3 = 0f; var y3 = 0f
        var isQuad = true
        var depth = 0f
        var fillColor = 0
        var edgeColor = 0
        var edgeWidth = 0f
    }

    private val maxFaces = 1800
    private val faces = Array(maxFaces) { PolyFace() }
    private val faceOrder = IntArray(maxFaces)
    private var faceCount = 0

    // Active transform state for current drawCharacter call
    private var originX = 0f
    private var originY = 0f
    private var fwdX = 0f
    private var fwdY = -1f
    private var rightX = 1f
    private var rightY = 0f
    private var viewY = 0.819f
    private var viewZ = 0.574f
    private var activeProj: Projection25D? = null

    private class Vec3(var f: Float = 0f, var r: Float = 0f, var z: Float = 0f) {
        fun set(nf: Float, nr: Float, nz: Float): Vec3 {
            f = nf; r = nr; z = nz; return this
        }
    }

    private val jPelvis = Vec3()
    private val jWaist = Vec3()
    private val jChest = Vec3()
    private val jNeckBase = Vec3()
    private val jHead = Vec3()
    private val jLHip = Vec3()
    private val jRHip = Vec3()
    private val jLKnee = Vec3()
    private val jRKnee = Vec3()
    private val jLAnkle = Vec3()
    private val jRAnkle = Vec3()
    private val jLShoulder = Vec3()
    private val jRShoulder = Vec3()
    private val jLElbow = Vec3()
    private val jRElbow = Vec3()
    private val jLHand = Vec3()
    private val jRHand = Vec3()
    private val jGunStock = Vec3()
    private val jGunRear = Vec3()
    private val jGunFront = Vec3()
    private val jGunMuzzle = Vec3()

    private val ringAx = FloatArray(10)
    private val ringAy = FloatArray(10)
    private val ringAz = FloatArray(10)
    private val ringBx = FloatArray(10)
    private val ringBy = FloatArray(10)
    private val ringBz = FloatArray(10)
    private val tmpBoxX = FloatArray(8)
    private val tmpBoxY = FloatArray(8)
    private val tmpBoxZ = FloatArray(8)

    private val sShadowBase = ScreenPoint()
    private val sShadowTip = ScreenPoint()
    private val sLeftFootShadow = ScreenPoint()
    private val sRightFootShadow = ScreenPoint()
    private val sProj0 = ScreenPoint()
    private val sProj1 = ScreenPoint()
    private val sProj2 = ScreenPoint()
    private val sProj3 = ScreenPoint()
    private val sHeadTop = ScreenPoint()
    private val sShoulderCenter = ScreenPoint()
    private val sHipCenter = ScreenPoint()
    private val sGunFrontScr = ScreenPoint()
    private val sGunRearScr = ScreenPoint()
    private val sGunMuzzleScr = ScreenPoint()
    private val sSilL = ScreenPoint()
    private val sSilR = ScreenPoint()

    private val edgeNone = 0
    private val edgeSubtle = 1
    private val edgeCrisp = 2

    // -------------------------------------------------------------------------
    // Heavy Grounded Contact Shadow + Directional Cast Shadow
    // -------------------------------------------------------------------------
    fun drawShadow(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        worldX: Float,
        worldY: Float,
        pose: CharacterPose,
        drawCastShadow: Boolean,
        drawSoftLayer: Boolean,
        shadowAlphaScale: Float = 1f,
        loadout: MechLoadout = MechLoadout(),
    ) {
        val fill = cache.fillPaint
        val fwdX = cos(pose.facingAngleRad)
        val fwdY = sin(pose.facingAngleRad)
        val rightX = -fwdY
        val rightY = fwdX

        val armorBroadScale = when (loadout.armorPlating) {
            ArmorPlating.STANDARD_CHASSIS -> 1.00f
            ArmorPlating.REINFORCED_BULWARK -> 1.09f
            ArmorPlating.JUGGERNAUT_SIEGE -> 1.18f
        }
        proj.project(worldX, worldY, 0f, sShadowBase)
        val rx = proj.widthToPixels(0.55f * armorBroadScale)
        val ry = proj.depthToPixels(0.38f * armorBroadScale)

        // 1. Directional cast shadow reflecting broader industrial mech mass
        if (drawCastShadow) {
            val h = 1.98f + loadout.armorPlating.massFactor * 0.14f + pose.bodyBobMeters
            val tipX = worldX + h * proj.shadowOffsetXPerMeter * 0.86f
            val tipY = worldY + h * proj.shadowOffsetYPerMeter * 0.86f
            proj.project(tipX, tipY, 0f, sShadowTip)

            val dx = sShadowTip.x - sShadowBase.x
            val dy = sShadowTip.y - sShadowBase.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val nx = -dy / len
            val ny = dx / len
            val wBase = rx * 0.78f
            val wTip = rx * 0.64f

            val path = cache.shadowPath
            path.reset()
            path.moveTo(sShadowBase.x + nx * wBase, sShadowBase.y + ny * wBase)
            path.lineTo(sShadowTip.x + nx * wTip, sShadowTip.y + ny * wTip)
            path.lineTo(sShadowTip.x - nx * wTip, sShadowTip.y - ny * wTip)
            path.lineTo(sShadowBase.x - nx * wBase, sShadowBase.y - ny * wBase)
            path.close()

            val castAlpha = ((if (drawSoftLayer) 54f else 72f) * shadowAlphaScale).toInt().coerceIn(16, 84)
            fill.color = Color.argb(castAlpha, 44, 26, 15)
            canvas.drawPath(path, fill)

            val capR = rx * 0.66f
            cache.rectA.set(
                sShadowTip.x - capR,
                sShadowTip.y - capR * proj.sinPitch,
                sShadowTip.x + capR,
                sShadowTip.y + capR * proj.sinPitch,
            )
            canvas.drawOval(cache.rectA, fill)
        }

        // 2. Soft grounded ambient occlusion pool under the heavy chassis
        if (drawSoftLayer) {
            fill.color = Color.argb(42, 38, 22, 14)
            cache.rectA.set(
                sShadowBase.x - rx * 1.24f,
                sShadowBase.y - ry * 1.22f,
                sShadowBase.x + rx * 1.24f,
                sShadowBase.y + ry * 1.22f,
            )
            canvas.drawOval(cache.rectA, fill)
        }

        fill.color = Color.argb(80, 34, 20, 12)
        cache.rectA.set(
            sShadowBase.x - rx * 0.88f,
            sShadowBase.y - ry * 0.86f,
            sShadowBase.x + rx * 0.88f,
            sShadowBase.y + ry * 0.86f,
        )
        canvas.drawOval(cache.rectA, fill)

        // 3. Per-foot heavy grounded contact shadows matching exact stride placement
        val activeBlend = pose.activePoseBlend
        val legSpacing = 0.168f + activeBlend * 0.010f
        val lFootF = pose.leftFootF + 0.036f
        val rFootF = pose.rightFootF + 0.036f
        val lFootR = pose.pelvisShiftR * 0.25f - legSpacing
        val rFootR = pose.pelvisShiftR * 0.25f + legSpacing
        proj.project(worldX + fwdX * lFootF + rightX * lFootR, worldY + fwdY * lFootF + rightY * lFootR, 0f, sLeftFootShadow)
        proj.project(worldX + fwdX * rFootF + rightX * rFootR, worldY + fwdY * rFootF + rightY * rFootR, 0f, sRightFootShadow)

        val lSpread = 1f + (1f - pose.leftFootContact) * 0.22f
        val rSpread = 1f + (1f - pose.rightFootContact) * 0.22f
        val footArmorScale = 1f + loadout.armorPlating.massFactor * 0.12f
        val bootRx = proj.widthToPixels(0.194f * footArmorScale)
        val bootRy = proj.depthToPixels(0.144f * footArmorScale)
        val lAlpha = ((40f + 68f * pose.leftFootContact) * shadowAlphaScale.coerceIn(0.45f, 1.1f)).toInt().coerceIn(24, 112)
        val rAlpha = ((40f + 68f * pose.rightFootContact) * shadowAlphaScale.coerceIn(0.45f, 1.1f)).toInt().coerceIn(24, 112)

        fill.color = Color.argb(lAlpha, 28, 16, 10)
        canvas.drawOval(
            sLeftFootShadow.x - bootRx * lSpread,
            sLeftFootShadow.y - bootRy * lSpread,
            sLeftFootShadow.x + bootRx * lSpread,
            sLeftFootShadow.y + bootRy * lSpread,
            fill,
        )
        fill.color = Color.argb(rAlpha, 28, 16, 10)
        canvas.drawOval(
            sRightFootShadow.x - bootRx * rSpread,
            sRightFootShadow.y - bootRy * rSpread,
            sRightFootShadow.x + bootRx * rSpread,
            sRightFootShadow.y + bootRy * rSpread,
            fill,
        )
    }

    // -------------------------------------------------------------------------
    // Main Mech Entry Point
    // -------------------------------------------------------------------------
    fun drawCharacter(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        worldX: Float,
        worldY: Float,
        pose: CharacterPose,
        silhouetteOnly: Boolean = false,
        sunDirX: Float = -0.555f,
        sunDirY: Float = -0.230f,
        sunDirZ: Float = 0.799f,
        lightTintColor: Int = Color.rgb(255, 240, 210),
        nightFactor: Float = 0f,
        loadout: MechLoadout = MechLoadout(),
    ) {
        this.sunX = sunDirX
        this.sunY = sunDirY
        this.sunZ = sunDirZ
        this.sunTintR = Color.red(lightTintColor).toFloat()
        this.sunTintG = Color.green(lightTintColor).toFloat()
        this.sunTintB = Color.blue(lightTintColor).toFloat()
        this.activeNightFactor = nightFactor.coerceIn(0f, 1f)
        this.originX = worldX
        this.originY = worldY
        this.fwdX = cos(pose.facingAngleRad)
        this.fwdY = sin(pose.facingAngleRad)
        this.rightX = -this.fwdY
        this.rightY = this.fwdX
        this.viewY = proj.cosPitch
        this.viewZ = proj.sinPitch
        this.activeProj = proj
        this.faceCount = 0

        val scale = proj.scale
        val bob = pose.bodyBobMeters
        val lean = pose.torsoLean
        val twist = pose.torsoTwist
        val activeBlend = pose.activePoseBlend
        val recoil = pose.fireRecoil
        val reload = pose.reloadProgress
        val reloadBell = if (reload > 0f) sin(reload * PI.toFloat()) else 0f

        solveSkeleton(bob, lean, twist, activeBlend, recoil, reload, reloadBell, pose, loadout)

        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val strokeCapBackup = stroke.strokeCap
        val strokeJoinBackup = stroke.strokeJoin
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND

        if (silhouetteOnly) {
            drawOccludedSilhouette(canvas, proj, cache, fill, stroke, scale)
            stroke.strokeCap = strokeCapBackup
            stroke.strokeJoin = strokeJoinBackup
            return
        }

        val pulse = pose.transitionPulse
        if (pulse > 0.01f) {
            drawTransitionGroundRing(canvas, proj, cache, stroke, worldX, worldY, pulse, pose.isActivatingTransition)
        }

        // 1. Emit complete layered industrial mech geometry with modular armor & weapon attachments
        buildMechLegsAndFeet(pose, loadout.armorPlating)
        buildMechTorsoAndShoulders(twist, lean, bob, activeBlend, pose, loadout.armorPlating)
        buildRearPowerHousing(twist, lean, bob, pose, loadout.armorPlating)
        buildMechArmsAndAttachments(reloadBell, reload, loadout.armAttachment)
        buildSensorHeadAndRollCage(lean, bob, activeBlend, pose, loadout.armorPlating)
        buildEquippedRightWeapon(recoil, reload, loadout.armAttachment)

        // 2. Sort visible faces strictly back-to-front by exact orthographic camera depth
        sortFaces()

        // 3. Rasterize sorted armored facets with crisp panel seams & anti-crack fill strokes
        val path = cache.pathA
        val seamStrokeW = (0.010f * scale).coerceIn(0.60f, 1.00f)
        for (idx in 0 until faceCount) {
            val f = faces[faceOrder[idx]]
            path.reset()
            path.moveTo(f.x0, f.y0)
            path.lineTo(f.x1, f.y1)
            path.lineTo(f.x2, f.y2)
            if (f.isQuad) {
                path.lineTo(f.x3, f.y3)
            }
            path.close()

            fill.color = f.fillColor
            canvas.drawPath(path, fill)

            stroke.color = f.fillColor
            stroke.strokeWidth = seamStrokeW
            canvas.drawPath(path, stroke)

            if (f.edgeWidth > 0f) {
                stroke.color = f.edgeColor
                stroke.strokeWidth = f.edgeWidth
                canvas.drawPath(path, stroke)
            }
        }

        // 4. Weapon-specific muzzle blast & overhead reload progress arc
        drawWeaponEffects(canvas, proj, cache, fill, stroke, scale, recoil, reload, loadout.armAttachment)

        if (pulse > 0.01f) {
            drawTransitionRimHighlight(canvas, proj, cache, stroke, scale, pulse, pose.isActivatingTransition, activeBlend)
        }

        stroke.strokeCap = strokeCapBackup
        stroke.strokeJoin = strokeJoinBackup
    }

    // -------------------------------------------------------------------------
    // Heavy Mech Skeletal Pose & Analytical 2-Bone IK Solver
    // -------------------------------------------------------------------------
    private fun solveSkeleton(
        bob: Float,
        lean: Float,
        twist: Float,
        activeBlend: Float,
        recoil: Float,
        reload: Float,
        reloadBell: Float,
        pose: CharacterPose,
        loadout: MechLoadout,
    ) {
        val leanFwd = lean * 0.25f
        val pDrop = pose.pelvisDropMeters
        val pShiftR = pose.pelvisShiftR
        val bankR = pose.bodyRoll // weight transfer + turn lean over supporting leg
        val pelvisYaw = pose.pelvisYaw

        // Substantial industrial proportions: broad shoulders, high chest, compact low-slung sensor pod
        val hipZ = 0.92f + bob - pDrop
        val waistZ = 1.11f + bob * 0.98f - pDrop * 0.94f
        val chestZ = 1.44f + bob - pDrop * 0.88f + activeBlend * 0.012f
        val neckZ = 1.56f + bob - pDrop * 0.86f + activeBlend * 0.010f
        val headZ = 1.71f + bob - pDrop * 0.84f + activeBlend * 0.008f

        jPelvis.set(0f, pShiftR, hipZ)
        jWaist.set(leanFwd * 0.35f, pShiftR * 0.92f + bankR * 0.24f, waistZ)
        jChest.set(leanFwd * 0.90f, pShiftR * 0.72f + bankR * 0.56f, chestZ)
        jNeckBase.set(leanFwd * 1.02f, pShiftR * 0.62f + bankR * 0.64f, neckZ)
        jHead.set(leanFwd * 1.10f, pShiftR * 0.58f + bankR * 0.60f, headZ)

        // Wide grounded hip stance (0.168m half-width)
        val legSpacing = 0.168f + activeBlend * 0.010f
        val sinPY = sin(pelvisYaw)
        val cosPY = cos(pelvisYaw)
        val hipDropR = pose.pelvisRoll * legSpacing
        jLHip.set(sinPY * legSpacing, pShiftR - cosPY * legSpacing, hipZ - 0.030f - hipDropR)
        jRHip.set(-sinPY * legSpacing, pShiftR + cosPY * legSpacing, hipZ - 0.030f + hipDropR)

        jLAnkle.set(pose.leftFootF, -legSpacing, pose.leftFootZ)
        jRAnkle.set(pose.rightFootF, legSpacing, pose.rightFootZ)

        solveTwoBoneIK(
            jLHip.f, jLHip.r, jLHip.z,
            jLAnkle.f, jLAnkle.r, jLAnkle.z,
            1.0f, -0.07f, 0.14f,
            0.420f, 0.415f,
            jLKnee, jLAnkle,
        )
        solveTwoBoneIK(
            jRHip.f, jRHip.r, jRHip.z,
            jRAnkle.f, jRAnkle.r, jRAnkle.z,
            1.0f, 0.07f, 0.14f,
            0.420f, 0.415f,
            jRKnee, jRAnkle,
        )

        // Broad angular industrial shoulders (expand outward smoothly under heavy armor plating)
        val shExtra = loadout.armorPlating.massFactor * 0.022f
        val shHalfW = 0.302f + activeBlend * 0.014f + shExtra
        val sinT = sin(twist)
        val cosT = cos(twist)
        val shTiltZ = bankR * 0.16f
        jLShoulder.set(jChest.f - sinT * shHalfW, jChest.r - cosT * shHalfW, chestZ - 0.010f + shTiltZ)
        jRShoulder.set(jChest.f + sinT * shHalfW, jChest.r + cosT * shHalfW, chestZ - 0.010f - shTiltZ)

        // Right manipulator braced inward toward weapon muzzle line matching ProjectileSystem
        val recoilBoost = if (loadout.armAttachment == ArmAttachment.HEAVY_SIEGE_GAUNTLET) 1.32f else 1.0f
        val rCarryF = pose.rightArmSwing * 0.020f
        val rCarryZ = abs(pose.rightArmSwing) * 0.012f
        val rHandF = 0.35f + activeBlend * 0.025f + rCarryF - recoil * 0.088f * recoilBoost - reloadBell * 0.045f
        val rHandR = 0.255f + jChest.r * 0.20f + shExtra * 0.45f - reloadBell * 0.055f
        val rHandZ = 1.13f + bob - pDrop * 0.78f + rCarryZ - activeBlend * 0.008f + recoil * 0.030f * recoilBoost - reloadBell * 0.055f
        jRHand.set(rHandF, rHandR, rHandZ)

        // Left arm adapts posture naturally when equipping twin plasma emitter or heavy bunker shield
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
        val lIdleF = jLShoulder.f + pose.leftArmSwing * 0.22f + 0.065f + activeBlend * 0.040f + lBraceShiftF
        val lIdleR = jLShoulder.r - (0.018f + activeBlend * 0.014f) + lFwdDrive * 0.015f
        val lIdleZ = 0.915f + bob - pDrop * 0.72f + lFwdDrive * 0.135f + max(0f, -pose.leftArmSwing) * 0.055f + activeBlend * 0.030f + lBraceLiftZ

        val magPull = sin((reload * 2f).coerceIn(0f, 1f) * PI.toFloat()) * 0.048f
        val magWellF = rHandF + 0.16f
        val magWellR = rHandR - 0.05f
        val magWellZ = rHandZ - 0.085f - magPull

        jLHand.set(
            lIdleF + (magWellF - lIdleF) * reloadBell,
            lIdleR + (magWellR - lIdleR) * reloadBell,
            lIdleZ + (magWellZ - lIdleZ) * reloadBell,
        )

        solveTwoBoneIK(
            jLShoulder.f, jLShoulder.r, jLShoulder.z,
            jLHand.f, jLHand.r, jLHand.z,
            -0.80f + reloadBell * 0.58f, -0.44f + reloadBell * 0.14f, -0.18f,
            0.295f, 0.275f,
            jLElbow, jLHand,
        )
        solveTwoBoneIK(
            jRShoulder.f, jRShoulder.r, jRShoulder.z,
            jRHand.f, jRHand.r, jRHand.z,
            -0.76f, 0.52f, -0.22f,
            0.300f, 0.278f,
            jRElbow, jRHand,
        )

        val muzzleExtraLen = when (loadout.armAttachment) {
            ArmAttachment.ROTARY_AUTOCANNON -> 0f
            ArmAttachment.TWIN_PLASMA_LANCE -> 0.09f
            ArmAttachment.HEAVY_SIEGE_GAUNTLET -> 0.03f
        }
        val gunPitch = recoil * 0.095f * recoilBoost - reloadBell * 0.20f
        jGunStock.set(rHandF - 0.27f, rHandR - 0.012f, rHandZ + 0.068f - gunPitch * 0.05f)
        jGunRear.set(rHandF - 0.03f, rHandR, rHandZ + 0.052f)
        jGunFront.set(rHandF + 0.36f, rHandR, rHandZ + 0.056f + gunPitch * 0.14f)
        jGunMuzzle.set(rHandF + 0.61f + muzzleExtraLen, rHandR, rHandZ + 0.056f + gunPitch * 0.22f)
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

    // -------------------------------------------------------------------------
    // Geometry Builders (Industrial Humanoid Mech)
    // -------------------------------------------------------------------------
    private fun buildMechLegsAndFeet(pose: CharacterPose, armor: ArmorPlating) {
        buildMechLeg(jLHip, jLKnee, jLAnkle, sideSign = -1f, footPitch = pose.leftFootPitch, armor = armor)
        buildMechLeg(jRHip, jRKnee, jRAnkle, sideSign = 1f, footPitch = pose.rightFootPitch, armor = armor)
    }

    private fun buildMechLeg(
        hip: Vec3,
        knee: Vec3,
        ankle: Vec3,
        sideSign: Float,
        footPitch: Float,
        armor: ArmorPlating,
    ) {
        // 1. Heavy charcoal rotary hip actuator drum
        emitTaperedPrism(
            hip.f, hip.r - sideSign * 0.055f, hip.z,
            hip.f, hip.r + sideSign * 0.068f, hip.z,
            0.078f, 0.078f,
            0.072f, 0.072f,
            6, colCharcoal, 0.92f, edgeSubtle, 0.002f, capStart = true, capEnd = true,
        )

        // 2. Inner brushed-silver hydraulic femur strut + rear actuator rod
        emitTaperedPrism(
            hip.f, hip.r, hip.z - 0.01f,
            knee.f, knee.r, knee.z + 0.01f,
            0.064f, 0.062f,
            0.056f, 0.054f,
            6, colCharcoalDark, 0.90f, edgeNone, 0f, capStart = false, capEnd = false,
        )
        emitTaperedPrism(
            hip.f - 0.048f, hip.r + sideSign * 0.036f, hip.z - 0.03f,
            knee.f - 0.045f, knee.r + sideSign * 0.032f, knee.z + 0.03f,
            0.020f, 0.020f,
            0.016f, 0.016f,
            4, colSteel, 1.02f, edgeNone, 0.002f, capStart = true, capEnd = true,
        )

        // 3. Layered angular industrial-yellow thigh armor shield + modular heavy plating bolsters
        val thMidAF = hip.f + (knee.f - hip.f) * 0.14f
        val thMidAR = hip.r + (knee.r - hip.r) * 0.14f
        val thMidAZ = hip.z + (knee.z - hip.z) * 0.14f
        val thMidBF = hip.f + (knee.f - hip.f) * 0.80f
        val thMidBR = hip.r + (knee.r - hip.r) * 0.80f
        val thMidBZ = hip.z + (knee.z - hip.z) * 0.80f
        val thPrimaryColor = if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colJuggernautPlate else colMechYellow
        val thScale = 1f + armor.massFactor * 0.18f
        emitTaperedPrism(
            thMidAF, thMidAR, thMidAZ,
            thMidBF, thMidBR, thMidBZ,
            0.116f * thScale, 0.106f * thScale,
            0.094f * thScale, 0.088f * thScale,
            4, thPrimaryColor, 0.99f, edgeSubtle, 0.003f, capStart = true, capEnd = true,
        )
        // Outer charcoal & silver thigh wear/seam brace (expanded side skirts for heavy armor)
        val thMidF = (thMidAF + thMidBF) * 0.5f
        val thMidR = (thMidAR + thMidBR) * 0.5f
        val thMidZ = (thMidAZ + thMidBZ) * 0.5f
        emitOrientedBoxLocal(
            thMidF, thMidR + sideSign * (0.096f + armor.massFactor * 0.022f), thMidZ,
            0.056f + armor.massFactor * 0.018f, 0.018f + armor.massFactor * 0.012f, 0.072f + armor.massFactor * 0.022f,
            0.050f + armor.massFactor * 0.016f, 0.016f + armor.massFactor * 0.010f,
            if (armor == ArmorPlating.REINFORCED_BULWARK) colMechYellowHi else colCharcoalPanel,
            0.97f, edgeCrisp, 0.006f,
        )
        if (armor == ArmorPlating.JUGGERNAUT_SIEGE) {
            emitOrientedBoxLocal(
                thMidF + 0.015f, thMidR + sideSign * 0.132f, thMidZ + 0.018f,
                0.058f, 0.014f, 0.084f,
                0.050f, 0.010f,
                colMechYellow, 1.02f, edgeCrisp, 0.009f,
            )
        }
        // Subtle metallic edge scratch strip along thigh shield
        emitOrientedBoxLocal(
            thMidF + 0.052f, thMidR + sideSign * 0.068f, thMidZ - 0.052f,
            0.022f, 0.016f, 0.014f,
            0.020f, 0.014f,
            colSteelBright, 1.05f, edgeNone, 0.008f,
        )

        // 4. Clearly articulated mechanical knee: charcoal housing, silver axle pins & angled knee guard
        emitTaperedPrism(
            knee.f, knee.r - sideSign * 0.082f, knee.z,
            knee.f, knee.r + sideSign * 0.082f, knee.z,
            0.070f, 0.070f,
            0.070f, 0.070f,
            6, colCharcoal, 0.94f, edgeCrisp, 0.004f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            knee.f, knee.r - sideSign * 0.090f, knee.z,
            knee.f, knee.r + sideSign * 0.090f, knee.z,
            0.036f, 0.036f,
            0.036f, 0.036f,
            6, colSteelBright, 1.04f, edgeSubtle, 0.006f, capStart = true, capEnd = true,
        )
        val kneeGuardDepth = 0.034f + armor.massFactor * 0.016f
        val kneeGuardWidth = 0.068f + armor.massFactor * 0.020f
        val kneeGuardColor = when (armor) {
            ArmorPlating.STANDARD_CHASSIS -> colMechYellowHi
            ArmorPlating.REINFORCED_BULWARK -> colMechYellow
            ArmorPlating.JUGGERNAUT_SIEGE -> colSteel
        }
        emitOrientedBoxLocal(
            knee.f + 0.062f + armor.massFactor * 0.018f, knee.r, knee.z + 0.008f,
            kneeGuardDepth, kneeGuardWidth, 0.064f + armor.massFactor * 0.018f,
            kneeGuardDepth * 0.78f, kneeGuardWidth * 0.85f,
            kneeGuardColor, 1.03f, edgeCrisp, 0.008f,
        )
        // Weathered dark bumper lip at knee top
        emitOrientedBoxLocal(
            knee.f + 0.072f + armor.massFactor * 0.018f, knee.r, knee.z + 0.064f,
            0.020f, 0.052f, 0.012f,
            0.016f, 0.046f,
            if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colMechYellow else colSteel, 1.04f, edgeNone, 0.010f,
        )

        // 5. Armored mechanical shin / greave + visible silver lower hydraulic damper
        emitTaperedPrism(
            knee.f, knee.r, knee.z - 0.01f,
            ankle.f, ankle.r, ankle.z + 0.02f,
            0.056f, 0.054f,
            0.048f, 0.046f,
            6, colCharcoalDark, 0.90f, edgeNone, 0f, capStart = false, capEnd = false,
        )
        // Rear silver calf hydraulic piston rod
        emitTaperedPrism(
            knee.f - 0.058f, knee.r, knee.z - 0.03f,
            ankle.f - 0.052f, ankle.r, ankle.z + 0.04f,
            0.020f, 0.020f,
            0.018f, 0.018f,
            4, colSteel, 1.02f, edgeNone, 0.003f, capStart = true, capEnd = true,
        )
        // Heavy yellow & charcoal lower shin plate (+ armored bulwark greaves when upgraded)
        val grAF = knee.f + (ankle.f - knee.f) * 0.18f
        val grAZ = knee.z + (ankle.z - knee.z) * 0.18f
        val grBF = knee.f + (ankle.f - knee.f) * 0.84f
        val grBZ = knee.z + (ankle.z - knee.z) * 0.84f
        val shinRadiusScale = 1f + armor.massFactor * 0.22f
        emitTaperedPrism(
            grAF, knee.r, grAZ,
            grBF, ankle.r, grBZ,
            0.088f * shinRadiusScale, 0.084f * shinRadiusScale,
            0.072f * shinRadiusScale, 0.068f * shinRadiusScale,
            4, if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colJuggernautPlate else colCharcoalPanel,
            0.97f, edgeCrisp, 0.003f, capStart = true, capEnd = true,
        )
        emitOrientedBoxLocal(
            (grAF + grBF) * 0.5f + 0.050f + armor.massFactor * 0.018f, ankle.r, (grAZ + grBZ) * 0.5f + 0.01f,
            0.024f + armor.massFactor * 0.012f, 0.056f + armor.massFactor * 0.022f, 0.092f + armor.massFactor * 0.018f,
            0.022f + armor.massFactor * 0.010f, 0.048f + armor.massFactor * 0.018f,
            if (armor == ArmorPlating.REINFORCED_BULWARK) colMechYellowHi else colMechYellowWear,
            0.99f, edgeSubtle, 0.006f,
        )
        if (armor == ArmorPlating.JUGGERNAUT_SIEGE) {
            emitOrientedBoxLocal(
                (grAF + grBF) * 0.5f, ankle.r + sideSign * 0.096f, (grAZ + grBZ) * 0.5f + 0.01f,
                0.054f, 0.016f, 0.094f,
                0.046f, 0.012f,
                colCharcoal, 0.96f, edgeCrisp, 0.008f,
            )
        }

        // 6. Clearly articulated ankle cylinder + Heavy Grounded Industrial Feet with Visible Soles!
        val clampedPitch = footPitch.coerceIn(-0.26f, 0.32f)
        val bootBaseZ = max(0f, ankle.z - 0.115f)
        val heelF = ankle.f - 0.105f
        val toeF = ankle.f + 0.180f
        val heelLift = max(0f, clampedPitch * 0.085f)
        val toeLift = max(0f, -clampedPitch * 0.155f)
        val heelSoleZ = bootBaseZ + heelLift
        val toeSlopeDelta = toeLift - heelLift

        // Metallic silver rotary ankle joint drum
        emitTaperedPrism(
            ankle.f, ankle.r - sideSign * 0.076f, ankle.z + 0.015f,
            ankle.f, ankle.r + sideSign * 0.076f, ankle.z + 0.015f,
            0.044f, 0.044f,
            0.044f, 0.044f,
            6, colSteel, 1.03f, edgeSubtle, 0.006f, capStart = true, capEnd = true,
        )

        // Thick visible heavy rubber/steel treaded sole slab (tall enough to read cleanly at gameplay zoom!)
        emitFrustumBox(
            heelF, toeF,
            ankle.r - 0.096f, ankle.r + 0.096f,
            heelSoleZ, heelSoleZ + 0.054f,
            heelF + 0.006f, toeF - 0.004f,
            ankle.r - 0.092f, ankle.r + 0.092f,
            colCharcoalDark, 0.88f, edgeCrisp, 0.004f,
            topExtraZ = toeSlopeDelta,
        )
        // Brushed steel mid-sole wear trim band right above the dark tread sole
        emitFrustumBox(
            heelF + 0.008f, toeF - 0.008f,
            ankle.r - 0.088f, ankle.r + 0.088f,
            heelSoleZ + 0.052f, heelSoleZ + 0.070f,
            heelF + 0.010f, toeF - 0.010f,
            ankle.r - 0.084f, ankle.r + 0.084f,
            colSteelDark, 0.96f, edgeSubtle, 0.005f,
            topExtraZ = toeSlopeDelta * 0.90f,
        )

        // Heavy yellow & charcoal armored foot bridge + reinforced toe claw guard
        emitFrustumBox(
            heelF + 0.012f, toeF - 0.045f,
            ankle.r - 0.078f, ankle.r + 0.078f,
            heelSoleZ + 0.068f, ankle.z + 0.022f + heelLift * 0.35f,
            heelF + 0.022f, ankle.f + 0.078f,
            ankle.r - 0.066f, ankle.r + 0.066f,
            colMechYellow, 0.99f, edgeSubtle, 0.006f,
            topExtraZ = toeSlopeDelta * 0.60f,
        )
        // Heavy dual-plate charcoal toe claw block
        emitFrustumBox(
            toeF - 0.058f, toeF + 0.014f,
            ankle.r - 0.082f, ankle.r + 0.082f,
            heelSoleZ + 0.054f + toeSlopeDelta * 0.72f, heelSoleZ + 0.112f + toeSlopeDelta * 0.80f,
            toeF - 0.050f, toeF - 0.008f,
            ankle.r - 0.068f, ankle.r + 0.068f,
            colCharcoal, 0.96f, edgeCrisp, 0.007f,
            topExtraZ = toeSlopeDelta * 0.25f,
        )
        // Rear metallic heel stabilizer claw
        emitFrustumBox(
            heelF - 0.022f, heelF + 0.032f,
            ankle.r - 0.068f, ankle.r + 0.068f,
            heelSoleZ + 0.024f, heelSoleZ + 0.092f,
            heelF - 0.012f, heelF + 0.032f,
            ankle.r - 0.058f, ankle.r + 0.058f,
            colCharcoalPanel, 0.94f, edgeSubtle, 0.005f,
        )
    }

    private fun buildMechTorsoAndShoulders(
        twist: Float,
        lean: Float,
        bob: Float,
        activeBlend: Float,
        pose: CharacterPose,
        armor: ArmorPlating,
    ) {
        val pelvisZ = jPelvis.z
        val pelvisR = jPelvis.r
        val pelvisYaw = pose.pelvisYaw
        val waistZ = jWaist.z
        val chestZ = jChest.z
        val chestR = jChest.r
        val sinT = sin(twist)
        val cosT = cos(twist)

        fun rotF(f: Float, r: Float): Float = jChest.f + f * cosT + r * sinT
        fun rotR(f: Float, r: Float): Float = chestR - f * sinT + r * cosT

        // 1. Armored Charcoal Pelvis Block & Hydraulic Waist Turret Ring
        emitTwistedFrustum(
            0f, pelvisZ - 0.075f, 0.145f, 0.205f, pelvisYaw,
            jWaist.f, waistZ + 0.02f, 0.125f, 0.180f, twist * 0.45f,
            colCharcoal, 0.92f, edgeCrisp, 0f,
            centerR0 = pelvisR, centerR1 = jWaist.r,
        )
        // Armored yellow codpiece / front pelvic stabilizer plate
        emitOrientedBoxLocal(
            0.142f, pelvisR, pelvisZ - 0.015f,
            0.032f, 0.088f, 0.086f,
            0.028f, 0.096f,
            colMechYellowWear, 0.97f, edgeSubtle, 0.006f,
        )
        // Metallic silver rotary waist bearing collar
        emitTwistedFrustum(
            jWaist.f * 0.72f, waistZ - 0.022f, 0.132f, 0.188f, twist * 0.4f,
            jWaist.f * 0.90f, waistZ + 0.028f, 0.136f, 0.194f, twist * 0.55f,
            colSteelDark, 0.98f, edgeSubtle, 0.004f,
            centerR0 = jWaist.r, centerR1 = jWaist.r,
        )
        // Front silver waist latch + subtle industrial waist pouches/ammo canisters
        emitOrientedBoxLocal(
            jWaist.f + 0.146f, jWaist.r, waistZ + 0.005f,
            0.020f, 0.058f, 0.034f,
            0.018f, 0.050f,
            colSteelBright, 1.03f, edgeSubtle, 0.009f,
        )
        for (side in -1..1 step 2) {
            val sideOff = 0.218f + armor.massFactor * 0.030f
            emitOrientedBoxLocal(
                jPelvis.f - 0.01f, pelvisR + side * sideOff, pelvisZ + 0.042f,
                0.072f + armor.massFactor * 0.022f, 0.038f + armor.massFactor * 0.016f, 0.068f + armor.massFactor * 0.018f,
                0.068f + armor.massFactor * 0.018f, 0.034f + armor.massFactor * 0.014f,
                if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colJuggernautPlate else colCharcoalPanel,
                0.96f, edgeCrisp, 0.007f,
            )
            emitOrientedBoxLocal(
                jPelvis.f - 0.01f, pelvisR + side * (sideOff + 0.040f + armor.massFactor * 0.012f), pelvisZ + 0.062f,
                0.044f + armor.massFactor * 0.014f, 0.008f, 0.018f + armor.massFactor * 0.010f,
                0.040f + armor.massFactor * 0.012f, 0.006f,
                colMechYellow, 1.01f, edgeNone, 0.009f,
            )
        }

        // 2. Substantial Armored Torso Core (thick charcoal frame + layered hull cowl + heavy armor tiers)
        val armorWid = armor.massFactor * 0.034f
        val armorFwd = armor.massFactor * 0.028f
        val chestHalfR = 0.268f + activeBlend * 0.010f + armorWid
        val chestHalfF = 0.192f + armorFwd
        emitTwistedFrustum(
            jWaist.f, waistZ + 0.015f, 0.142f + armorFwd * 0.6f, 0.192f + armorWid * 0.6f, twist * 0.45f,
            jChest.f, chestZ + 0.110f, chestHalfF, chestHalfR, twist,
            colCharcoal, 0.96f, edgeCrisp, 0.002f,
            centerR0 = jWaist.r, centerR1 = chestR,
        )

        // Heavy layered front chestplate cowl (yellow for standard/bulwark, composite gunmetal for Juggernaut)
        val hullMainColor = if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colJuggernautPlate else colMechYellow
        val hullTopColor = if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colMechYellow else colMechYellowHi
        emitTwistedFrustum(
            jChest.f + 0.025f, waistZ + 0.065f, 0.144f + armorFwd * 0.7f, 0.212f + armorWid * 0.7f, twist * 0.65f,
            jChest.f + 0.022f, chestZ + 0.098f, chestHalfF + 0.012f, chestHalfR + 0.008f, twist,
            hullMainColor, 1.01f, edgeCrisp, 0.005f,
            centerR0 = chestR, centerR1 = chestR,
        )

        // Sloped top armored collar deck
        emitTwistedFrustum(
            jChest.f + 0.012f, chestZ + 0.072f, chestHalfF, chestHalfR, twist,
            jNeckBase.f, chestZ + 0.148f + armor.massFactor * 0.018f, 0.146f + armorFwd * 0.5f, 0.205f + armorWid * 0.5f, twist * 0.95f,
            hullTopColor, 1.03f, edgeSubtle, 0.007f,
            centerR0 = chestR, centerR1 = jNeckBase.r,
        )

        // Modular Heavy Chest Reactive / Composite Prow Armor!
        when (armor) {
            ArmorPlating.STANDARD_CHASSIS -> Unit
            ArmorPlating.REINFORCED_BULWARK -> {
                // Bold layered reactive yellow prow slab + raised silver-rimmed front collar shield
                emitOrientedBoxLocal(
                    rotF(0.214f, 0f), rotR(0.214f, 0f), chestZ + 0.015f,
                    0.028f, 0.168f, 0.092f,
                    0.022f, 0.148f,
                    colMechYellowHi, 1.05f, edgeCrisp, 0.012f,
                )
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        rotF(0.236f, side * 0.104f), rotR(0.236f, side * 0.104f), chestZ + 0.030f,
                        0.012f, 0.056f, 0.068f,
                        0.010f, 0.050f,
                        colSteelBright, 1.04f, edgeCrisp, 0.014f,
                    )
                }
                // Front armored neck shield gorget
                emitOrientedBoxLocal(
                    rotF(0.172f, 0f), rotR(0.172f, 0f), chestZ + 0.152f,
                    0.026f, 0.138f, 0.042f,
                    0.020f, 0.122f,
                    colCharcoalPanel, 0.98f, edgeCrisp, 0.012f,
                )
            }
            ArmorPlating.JUGGERNAUT_SIEGE -> {
                // Thick multi-tier gunmetal & steel Juggernaut prow bulkhead + vertical steel ram ribs + hazard collar
                emitOrientedBoxLocal(
                    rotF(0.226f, 0f), rotR(0.226f, 0f), chestZ - 0.015f,
                    0.038f, 0.215f, 0.122f,
                    0.030f, 0.188f,
                    colCharcoal, 0.96f, edgeCrisp, 0.011f,
                )
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        rotF(0.246f, side * 0.115f), rotR(0.246f, side * 0.115f), chestZ + 0.010f,
                        0.022f, 0.044f, 0.106f,
                        0.018f, 0.038f,
                        colSteel, 1.04f, edgeCrisp, 0.014f,
                    )
                }
                // Heavy armored yellow collar bulkhead framing the lower visor
                emitOrientedBoxLocal(
                    rotF(0.178f, 0f), rotR(0.178f, 0f), chestZ + 0.158f,
                    0.030f, 0.156f, 0.046f,
                    0.024f, 0.142f,
                    colMechYellow, 1.03f, edgeCrisp, 0.013f,
                )
            }
        }

        // Front Sternum Industrial Vent Grille, Scuff Wear Bar & Restrained Diagnostic LED
        val frontOff = 0.202f + armorFwd
        val frontF = rotF(frontOff, 0f)
        val frontR = rotR(frontOff, 0f)
        emitOrientedBoxLocal(
            frontF, frontR, chestZ + 0.005f,
            0.022f, 0.118f, 0.104f,
            0.018f, 0.106f,
            colCharcoalDark, 0.94f, edgeCrisp, 0.015f,
        )
        for (slat in -1..1) {
            emitOrientedBoxLocal(
                rotF(frontOff + 0.018f, 0f), rotR(frontOff + 0.018f, 0f), chestZ + 0.005f + slat * 0.032f,
                0.008f, 0.092f, 0.010f,
                0.006f, 0.088f,
                colSteel, 1.02f, edgeNone, 0.016f,
            )
        }
        emitOrientedBoxLocal(
            rotF(0.186f + armorFwd, -0.105f), rotR(0.186f + armorFwd, -0.105f), chestZ - 0.110f,
            0.014f, 0.056f, 0.014f,
            0.012f, 0.052f,
            colSteelBright, 1.04f, edgeNone, 0.015f,
        )
        emitOrientedBoxLocal(
            rotF(0.214f + armorFwd, 0.072f), rotR(0.214f + armorFwd, 0.072f), chestZ + 0.068f,
            0.008f, 0.020f, 0.010f,
            0.006f, 0.018f,
            colStatusCyan, 1.08f, edgeNone, 0.017f, emissive = true,
        )

        // 3. Broad Angular Shoulders (scales dramatically across Standard -> Bulwark -> Juggernaut Siege!)
        val lFlapSwing = pose.leftArmSwing * 0.018f + pose.clothLagF * 0.25f
        val rFlapSwing = pose.rightArmSwing * 0.014f + pose.clothLagF * 0.20f
        for (side in -1..1 step 2) {
            val swingAdj = if (side < 0) lFlapSwing else rFlapSwing
            val shBaseF = rotF(0f, side * (0.235f + armorWid * 0.6f))
            val shBaseR = rotR(0f, side * (0.235f + armorWid * 0.6f))
            val shSpanR = 0.392f + armor.massFactor * 0.088f
            val shOuterF = rotF(swingAdj * 0.45f, side * shSpanR)
            val shOuterR = rotR(swingAdj * 0.45f, side * shSpanR) + pose.clothLagR * 0.14f

            // Inner heavy charcoal shoulder bulkhead
            emitTaperedPrism(
                shBaseF, shBaseR, chestZ + 0.075f,
                shOuterF, shOuterR - side * 0.032f, chestZ - 0.005f,
                0.132f + armor.massFactor * 0.032f, 0.104f + armor.massFactor * 0.024f,
                0.106f + armor.massFactor * 0.028f, 0.086f + armor.massFactor * 0.022f,
                4, colCharcoal, 0.96f, edgeCrisp, 0.005f, capStart = true, capEnd = true,
            )

            // Broad angular outer shoulder cowl (sloped trapezoidal silhouette)
            val cowlOuterR = 0.415f + armor.massFactor * 0.095f
            val cowlTopZ = chestZ + 0.148f + armor.massFactor * 0.068f
            val cowlColor = when (armor) {
                ArmorPlating.STANDARD_CHASSIS -> colMechYellow
                ArmorPlating.REINFORCED_BULWARK -> colMechYellowHi
                ArmorPlating.JUGGERNAUT_SIEGE -> colJuggernautPlate
            }
            emitTaperedPrism(
                rotF(0.006f, side * (0.215f + armorWid * 0.4f)), rotR(0.006f, side * (0.215f + armorWid * 0.4f)), cowlTopZ,
                rotF(swingAdj * 0.45f, side * cowlOuterR), rotR(swingAdj * 0.45f, side * cowlOuterR) + pose.clothLagR * 0.14f, chestZ + 0.005f - armor.massFactor * 0.018f,
                0.144f + armor.massFactor * 0.044f, 0.072f + armor.massFactor * 0.026f,
                0.122f + armor.massFactor * 0.038f, 0.062f + armor.massFactor * 0.020f,
                4, cowlColor, 1.02f, edgeCrisp, 0.008f, capStart = true, capEnd = true,
            )

            // Heavy armor crest shield & side bolster on Reinforced Bulwark / Juggernaut Siege
            if (armor != ArmorPlating.STANDARD_CHASSIS) {
                val finColor = if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colMechYellow else colSteelBright
                emitOrientedBoxLocal(
                    rotF(0.006f, side * (0.315f + armor.massFactor * 0.062f)),
                    rotR(0.006f, side * (0.315f + armor.massFactor * 0.062f)),
                    chestZ + 0.172f + armor.massFactor * 0.048f,
                    0.124f + armor.massFactor * 0.026f, 0.056f + armor.massFactor * 0.018f, 0.036f + armor.massFactor * 0.014f,
                    0.104f + armor.massFactor * 0.020f, 0.044f + armor.massFactor * 0.014f,
                    finColor, 1.03f, edgeCrisp, 0.011f,
                )
            }
            if (armor == ArmorPlating.JUGGERNAUT_SIEGE) {
                // Heavy steel vertical side bumper pod flanking outer arm joint
                emitOrientedBoxLocal(
                    shOuterF, shOuterR + side * 0.022f, chestZ - 0.008f,
                    0.088f, 0.024f, 0.096f,
                    0.074f, 0.018f,
                    colSteel, 1.01f, edgeCrisp, 0.011f,
                )
            }

            // Layered top metallic grab-rail / lift handle & worn silver corner scuff block
            emitTaperedPrism(
                rotF(0.055f, side * 0.235f), rotR(0.055f, side * 0.235f), chestZ + 0.184f + armor.massFactor * 0.056f,
                rotF(-0.055f, side * 0.235f), rotR(-0.055f, side * 0.235f), chestZ + 0.184f + armor.massFactor * 0.056f,
                0.014f, 0.014f,
                0.014f, 0.014f,
                4, colSteel, 1.05f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
            )
            emitOrientedBoxLocal(
                rotF(0.092f + armorFwd * 0.4f, side * (0.345f + armor.massFactor * 0.07f)),
                rotR(0.092f + armorFwd * 0.4f, side * (0.345f + armor.massFactor * 0.07f)),
                chestZ + 0.025f,
                0.024f, 0.014f, 0.038f,
                0.020f, 0.012f,
                colCharcoalDark, 0.94f, edgeNone, 0.012f,
            )
            // Tiny restrained amber hazard strobe notch on outer shoulder rim
            emitOrientedBoxLocal(
                shOuterF, shOuterR + side * (0.008f + armor.massFactor * 0.024f), chestZ + 0.032f,
                0.022f, 0.008f, 0.014f,
                0.018f, 0.007f,
                colOpticAmber, 1.08f, edgeNone, 0.013f, emissive = true,
            )
        }
        @Suppress("UNUSED_EXPRESSION")
        lean; @Suppress("UNUSED_EXPRESSION")
        bob
    }

    private fun buildRearPowerHousing(twist: Float, lean: Float, bob: Float, pose: CharacterPose, armor: ArmorPlating) {
        val bounce = pose.backpackBounce
        val pDrop = pose.pelvisDropMeters
        val leanFwd = lean * 0.25f
        val swayR = jChest.r + pose.backpackSwayR
        val swayTopR = swayR + pose.backpackRoll * 0.12f
        val baseF = -0.175f + leanFwd * 0.55f + pose.backpackLagF
        val packBackF = baseF - 0.215f
        val packBotZ = 1.060f + bob - pDrop * 0.88f + bounce * 0.85f
        val packTopZ = 1.545f + bob - pDrop * 0.86f + bounce

        // 1. Main Charcoal Heavy Industrial Power Housing
        emitFrustumBox(
            packBackF, baseF,
            swayR - 0.205f, swayR + 0.205f,
            packBotZ, packTopZ,
            packBackF + 0.032f, baseF,
            swayTopR - 0.188f, swayTopR + 0.188f,
            colCharcoal, 0.96f, edgeCrisp, 0.002f,
        )

        // Sloped industrial yellow top turbine hatch cover
        emitFrustumBox(
            packBackF + 0.006f, baseF + 0.010f,
            swayTopR - 0.194f, swayTopR + 0.194f,
            packTopZ - 0.105f, packTopZ + 0.038f,
            packBackF + 0.044f, baseF + 0.010f,
            swayTopR - 0.158f, swayTopR + 0.158f,
            colMechYellow, 1.02f, edgeSubtle, 0.006f,
        )

        // Lower central radiator exhaust grille box + metallic wear trim
        emitFrustumBox(
            packBackF - 0.032f, packBackF + 0.010f,
            swayR - 0.128f, swayR + 0.128f,
            packBotZ + 0.035f, packBotZ + 0.195f,
            packBackF - 0.022f, packBackF + 0.010f,
            swayR - 0.114f, swayR + 0.114f,
            colCharcoalDark, 0.92f, edgeCrisp, 0.006f,
        )
        for (row in 0..2) {
            emitOrientedBoxLocal(
                packBackF - 0.032f, swayR, packBotZ + 0.068f + row * 0.042f,
                0.008f, 0.098f, 0.010f,
                0.006f, 0.094f,
                colSteelDark, 0.98f, edgeNone, 0.009f,
            )
        }

        // 2. Twin Brushed Metallic Silver Vertical Exhaust / Coolant Stacks!
        for (side in -1..1 step 2) {
            val sr = swayR + side * 0.148f
            val sTopR = swayTopR + side * 0.140f
            val sf = packBackF + 0.055f
            emitTaperedPrism(
                sf, sr, packBotZ + 0.12f,
                sf + 0.016f, sTopR, packTopZ + 0.115f,
                0.036f, 0.036f,
                0.032f, 0.032f,
                6, colSteel, 1.01f, edgeSubtle, 0.007f, capStart = true, capEnd = true,
            )
            // Exhaust muzzle cap ring
            emitTaperedPrism(
                sf + 0.016f, sTopR, packTopZ + 0.105f,
                sf + 0.018f, sTopR, packTopZ + 0.145f,
                0.038f, 0.038f,
                0.036f, 0.036f,
                6, colCharcoalDark, 0.92f, edgeCrisp, 0.009f, capStart = false, capEnd = true,
            )
        }

        // 3. Restrained Rear Power Status Light Bar + Diagonal Silver Reinforcement Struts
        for (side in -1..1 step 2) {
            emitOrientedBoxLocal(
                packBackF - 0.004f, swayR + side * 0.175f, (packBotZ + packTopZ) * 0.48f,
                0.012f, 0.018f, 0.125f,
                0.010f, 0.016f,
                colSteelDark, 0.99f, edgeSubtle, 0.008f,
            )
        }
        emitOrientedBoxLocal(
            packBackF - 0.014f, swayTopR, packTopZ - 0.165f,
            0.012f, 0.082f, 0.020f,
            0.010f, 0.074f,
            colOpticAmber, 1.09f, edgeSubtle, 0.010f, emissive = true,
        )
        emitOrientedBoxLocal(
            packBackF - 0.012f, swayR, packTopZ - 0.215f,
            0.010f, 0.036f, 0.012f,
            0.008f, 0.032f,
            colStatusCyan, 1.06f, edgeNone, 0.010f, emissive = true,
        )

        // Heavy armor rear cowling & dorsal cooling spine for Class II / III plating
        if (armor != ArmorPlating.STANDARD_CHASSIS) {
            emitFrustumBox(
                packBackF - 0.055f, baseF,
                swayTopR - (0.215f + armor.massFactor * 0.040f), swayTopR + (0.215f + armor.massFactor * 0.040f),
                packTopZ - 0.04f, packTopZ + 0.082f + armor.massFactor * 0.038f,
                packBackF + 0.018f, baseF,
                swayTopR - (0.172f + armor.massFactor * 0.030f), swayTopR + (0.172f + armor.massFactor * 0.030f),
                if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colJuggernautPlate else colMechYellowHi,
                1.01f, edgeCrisp, 0.008f,
            )
        }
        if (armor == ArmorPlating.JUGGERNAUT_SIEGE) {
            for (side in -1..1 step 2) {
                emitOrientedBoxLocal(
                    packBackF - 0.025f, swayR + side * 0.238f, (packBotZ + packTopZ) * 0.50f,
                    0.072f, 0.038f, 0.165f,
                    0.062f, 0.030f,
                    colMechYellow, 1.01f, edgeCrisp, 0.010f,
                )
            }
        }
        @Suppress("UNUSED_EXPRESSION")
        twist
    }

    private fun buildMechArmsAndAttachments(
        reloadBell: Float,
        reloadProgress: Float,
        armAttachment: ArmAttachment,
    ) {
        buildMechArm(jLShoulder, jLElbow, jLHand, sideSign = -1f, isLeft = true, reloadBell = reloadBell, armAttachment = armAttachment)
        buildMechArm(jRShoulder, jRElbow, jRHand, sideSign = 1f, isLeft = false, reloadBell = reloadBell, armAttachment = armAttachment)
        if (armAttachment == ArmAttachment.TWIN_PLASMA_LANCE) {
            buildLeftPlasmaPod(reloadProgress)
        } else if (armAttachment == ArmAttachment.HEAVY_SIEGE_GAUNTLET) {
            buildLeftSiegeBunkerShield()
        }
    }

    private fun buildMechArm(
        shoulder: Vec3,
        elbow: Vec3,
        hand: Vec3,
        sideSign: Float,
        isLeft: Boolean,
        reloadBell: Float,
        armAttachment: ArmAttachment,
    ) {
        val dirF = elbow.f - shoulder.f
        val dirR = elbow.r - shoulder.r
        val dirZ = elbow.z - shoulder.z
        val dLen = sqrt(dirF * dirF + dirR * dirR + dirZ * dirZ).coerceAtLeast(1e-4f)
        val uf = dirF / dLen; val ur = dirR / dLen; val uz = dirZ / dLen

        // 1. Heavy Charcoal & Steel Shoulder Ball Joint
        emitOctaRingFrustum(
            shoulder.f, shoulder.z - 0.066f, 0.072f, 0.072f,
            shoulder.f, shoulder.z + 0.056f, 0.072f, 0.072f,
            colCharcoal, 0.92f, capBottom = true, capTop = true,
            centerR = shoulder.r,
        )

        // 2. Mechanical Upper Arm: charcoal housing + exposed silver hydraulic piston + bicep armor sleeve
        emitTaperedPrism(
            shoulder.f, shoulder.r, shoulder.z,
            elbow.f, elbow.r, elbow.z,
            0.056f, 0.054f,
            0.048f, 0.046f,
            6, colCharcoalDark, 0.92f, edgeNone, 0f, capStart = false, capEnd = false,
        )
        emitTaperedPrism(
            shoulder.f - 0.036f, shoulder.r + sideSign * 0.046f, shoulder.z,
            elbow.f - 0.036f, elbow.r + sideSign * 0.042f, elbow.z + 0.02f,
            0.018f, 0.018f,
            0.016f, 0.016f,
            4, colSteel, 1.03f, edgeNone, 0.002f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            shoulder.f + uf * 0.065f, shoulder.r + ur * 0.065f, shoulder.z + uz * 0.065f,
            elbow.f - uf * 0.042f, elbow.r - ur * 0.042f, elbow.z - uz * 0.042f,
            0.076f, 0.072f,
            0.066f, 0.062f,
            4, colCharcoalPanel, 0.98f, edgeSubtle, 0.003f, capStart = true, capEnd = true,
        )

        // 3. Articulated Mechanical Elbow Hinge Drum (charcoal core + protruding metallic silver axle)
        val fDirF = hand.f - elbow.f
        val fDirR = hand.r - elbow.r
        val fDirZ = hand.z - elbow.z
        val fLen = sqrt(fDirF * fDirF + fDirR * fDirR + fDirZ * fDirZ).coerceAtLeast(1e-4f)
        val ff = fDirF / fLen; val fr = fDirR / fLen; val fz = fDirZ / fLen

        emitTaperedPrism(
            elbow.f, elbow.r - sideSign * 0.068f, elbow.z,
            elbow.f, elbow.r + sideSign * 0.068f, elbow.z,
            0.062f, 0.062f,
            0.062f, 0.062f,
            6, colCharcoal, 0.94f, edgeCrisp, 0.004f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            elbow.f, elbow.r - sideSign * 0.076f, elbow.z,
            elbow.f, elbow.r + sideSign * 0.076f, elbow.z,
            0.032f, 0.032f,
            0.032f, 0.032f,
            6, colSteelBright, 1.04f, edgeNone, 0.006f, capStart = true, capEnd = true,
        )

        // 4. Bulky Layered Yellow & Charcoal Industrial Forearm Guard
        val bracerStartF = elbow.f + ff * (fLen * 0.20f)
        val bracerStartR = elbow.r + fr * (fLen * 0.20f)
        val bracerStartZ = elbow.z + fz * (fLen * 0.20f)
        emitTaperedPrism(
            elbow.f, elbow.r, elbow.z,
            bracerStartF, bracerStartR, bracerStartZ,
            0.050f, 0.048f,
            0.050f, 0.048f,
            6, colSteelDark, 0.95f, edgeNone, 0f, capStart = true, capEnd = true,
        )
        val bracerColor = when (armAttachment) {
            ArmAttachment.ROTARY_AUTOCANNON -> colMechYellow
            ArmAttachment.TWIN_PLASMA_LANCE -> colPlasmaHousing
            ArmAttachment.HEAVY_SIEGE_GAUNTLET -> if (isLeft) colCharcoalPanel else colSiegeHazard
        }
        emitTaperedPrism(
            bracerStartF, bracerStartR, bracerStartZ,
            hand.f - ff * 0.025f, hand.r - fr * 0.025f, hand.z - fz * 0.025f,
            0.074f, 0.072f,
            0.062f, 0.058f,
            4, bracerColor, 1.00f, edgeCrisp, 0.005f, capStart = true, capEnd = true,
        )
        // Metallic silver wrist rotary ring & scuff strip
        emitTaperedPrism(
            hand.f - ff * 0.042f, hand.r - fr * 0.042f, hand.z - fz * 0.042f,
            hand.f - ff * 0.012f, hand.r - fr * 0.012f, hand.z - fz * 0.012f,
            0.056f, 0.054f,
            0.056f, 0.054f,
            6, colSteel, 1.03f, edgeSubtle, 0.007f, capStart = false, capEnd = true,
        )
        // Subtle status slit on left forearm armor panel
        if (isLeft && reloadBell < 0.25f) {
            emitOrientedBoxLocal(
                bracerStartF + ff * 0.09f, bracerStartR + fr * 0.09f - 0.058f, bracerStartZ + fz * 0.09f + 0.022f,
                0.024f, 0.010f, 0.016f,
                0.020f, 0.008f,
                if (armAttachment == ArmAttachment.TWIN_PLASMA_LANCE) colPlasmaCyan else colStatusCyan,
                1.08f, edgeNone, 0.011f, emissive = true,
            )
        }

        // 5. Mechanical Hand with Segmented Fingers & Opposing Thumb!
        // Heavy steel-knuckled palm chassis
        emitTaperedPrism(
            hand.f - ff * 0.014f, hand.r - fr * 0.014f, hand.z - fz * 0.014f,
            hand.f + ff * 0.044f, hand.r + fr * 0.044f, hand.z + fz * 0.044f,
            0.052f, 0.046f,
            0.054f, 0.044f,
            4, colCharcoalPanel, 0.97f, edgeCrisp, 0.007f, capStart = true, capEnd = true,
        )
        // Metallic silver knuckle hinge bar across palm front
        emitOrientedBoxLocal(
            hand.f + ff * 0.044f, hand.r + fr * 0.044f, hand.z + fz * 0.044f,
            0.014f, 0.046f, 0.020f,
            0.012f, 0.044f,
            colSteelBright, 1.04f, edgeSubtle, 0.010f,
        )
        // Three distinct articulated segmented mechanical fingers (spread slightly for readable silhouette!)
        for (fIdx in -1..1) {
            val fingerLat = fIdx * 0.028f
            val baseF = hand.f + ff * 0.050f + (-fr * fingerLat * 0.45f)
            val baseR = hand.r + fr * 0.050f + (ff * fingerLat * 0.45f + (1f - abs(ff)) * fingerLat * 0.55f)
            val baseZ = hand.z + fz * 0.050f - 0.016f
            // Proximal finger phalanx
            emitTaperedPrism(
                baseF, baseR, baseZ,
                baseF + ff * 0.036f, baseR + fr * 0.036f, baseZ + fz * 0.028f - 0.018f,
                0.011f, 0.011f,
                0.010f, 0.010f,
                4, colCharcoalDark, 0.94f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
            )
            // Distal curled steel finger tip
            emitTaperedPrism(
                baseF + ff * 0.036f, baseR + fr * 0.036f, baseZ + fz * 0.028f - 0.018f,
                baseF + ff * 0.046f, baseR + fr * 0.046f - sideSign * 0.014f, baseZ + fz * 0.024f - 0.044f,
                0.009f, 0.009f,
                0.008f, 0.008f,
                4, colSteel, 1.00f, edgeNone, 0.012f, capStart = true, capEnd = true,
            )
        }
        // Articulated opposing mechanical thumb clamp
        emitTaperedPrism(
            hand.f + ff * 0.018f, hand.r + fr * 0.018f - sideSign * 0.044f, hand.z + fz * 0.018f + 0.016f,
            hand.f + ff * 0.052f, hand.r + fr * 0.052f - sideSign * 0.058f, hand.z + fz * 0.052f - 0.006f,
            0.012f, 0.012f,
            0.009f, 0.009f,
            4, colSteelDark, 0.98f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
        )
    }

    private fun buildLeftPlasmaPod(reloadProgress: Float) {
        val dirF = jLHand.f - jLElbow.f
        val dirR = jLHand.r - jLElbow.r
        val dirZ = jLHand.z - jLElbow.z
        val dLen = sqrt(dirF * dirF + dirR * dirR + dirZ * dirZ).coerceAtLeast(1e-4f)
        val ff = dirF / dLen
        val fr = dirR / dLen
        val fz = dirZ / dLen

        val podBaseF = jLElbow.f + ff * 0.05f
        val podBaseR = jLElbow.r + fr * 0.05f - 0.068f
        val podBaseZ = jLElbow.z + fz * 0.05f + 0.028f
        val podTipF = jLHand.f + ff * 0.21f
        val podTipR = jLHand.r + fr * 0.21f - 0.068f
        val podTipZ = jLHand.z + fz * 0.21f + 0.022f

        // Sleek twin-rail secondary plasma emitter bolted along left forearm
        emitTaperedPrism(
            podBaseF, podBaseR, podBaseZ,
            podTipF, podTipR, podTipZ,
            0.058f, 0.048f,
            0.048f, 0.038f,
            4, colPlasmaHousing, 1.00f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
        )
        // Glowing electric-cyan plasma capacitor coils & tip
        val coreDrop = if (reloadProgress > 0f) sin(reloadProgress * PI.toFloat()) * 0.04f else 0f
        emitTaperedPrism(
            podBaseF + ff * 0.04f, podBaseR - 0.030f, podBaseZ - coreDrop + 0.008f,
            podTipF - ff * 0.02f, podTipR - 0.030f, podTipZ - coreDrop + 0.008f,
            0.020f, 0.020f,
            0.018f, 0.018f,
            4, colPlasmaCyan, 1.12f, edgeNone, 0.014f, capStart = true, capEnd = true, emissive = true,
        )
        emitTaperedPrism(
            podTipF, podTipR, podTipZ,
            podTipF + ff * 0.115f, podTipR + fr * 0.05f, podTipZ + fz * 0.115f,
            0.024f, 0.024f,
            0.016f, 0.016f,
            6, colSteelBright, 1.04f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
        )
    }

    private fun buildLeftSiegeBunkerShield() {
        val dirF = jLHand.f - jLElbow.f
        val dirR = jLHand.r - jLElbow.r
        val dirZ = jLHand.z - jLElbow.z
        val dLen = sqrt(dirF * dirF + dirR * dirR + dirZ * dirZ).coerceAtLeast(1e-4f)
        val ff = dirF / dLen
        val fr = dirR / dLen
        val fz = dirZ / dLen

        val cx = (jLElbow.f + jLHand.f) * 0.5f + ff * 0.05f
        val cy = (jLElbow.r + jLHand.r) * 0.5f - 0.108f
        val cz = (jLElbow.z + jLHand.z) * 0.5f + 0.032f

        // Heavy angled charcoal steel backing frame
        emitOrientedBoxLocal(
            cx, cy + 0.014f, cz,
            0.165f, 0.028f, 0.215f,
            0.145f, 0.022f,
            colCharcoal, 0.96f, edgeCrisp, 0.011f,
        )
        // Broad hazard-yellow armored bunker shield outer slab
        emitOrientedBoxLocal(
            cx + 0.014f, cy - 0.014f, cz,
            0.146f, 0.020f, 0.192f,
            0.122f, 0.016f,
            colMechYellowHi, 1.03f, edgeCrisp, 0.013f,
        )
        // Siege caution orange stripe & silver ram nose
        emitOrientedBoxLocal(
            cx + 0.020f, cy - 0.032f, cz - 0.088f,
            0.122f, 0.010f, 0.034f,
            0.112f, 0.008f,
            colSiegeHazard, 1.04f, edgeCrisp, 0.015f,
        )
        emitOrientedBoxLocal(
            cx + 0.020f, cy - 0.032f, cz + 0.088f,
            0.106f, 0.010f, 0.026f,
            0.096f, 0.008f,
            colSteelBright, 1.04f, edgeSubtle, 0.015f,
        )
        // Twin heavy brushed-silver hydraulic pile-bunker ram spikes jutting boldly forward
        for (zOff in -1..1 step 2) {
            emitTaperedPrism(
                cx + 0.09f, cy - 0.020f, cz + zOff * 0.064f,
                jLHand.f + ff * 0.24f, jLHand.r - 0.105f, jLHand.z + fz * 0.12f + zOff * 0.056f,
                0.028f, 0.024f,
                0.012f, 0.012f,
                4, colSteelBright, 1.05f, edgeCrisp, 0.014f, capStart = true, capEnd = true,
            )
        }
    }

    private fun buildSensorHeadAndRollCage(
        lean: Float,
        bob: Float,
        activeBlend: Float,
        pose: CharacterPose,
        armor: ArmorPlating,
    ) {
        val hf = jHead.f
        val hr = jHead.r
        val hz = jHead.z
        val leanTilt = lean * 0.04f

        // 1. Thick Charcoal Neck Gimbal Mount seated low between broad sloped shoulders
        emitTaperedPrism(
            jNeckBase.f, jNeckBase.r, jNeckBase.z - 0.01f,
            hf - 0.01f, hr, hz - 0.07f,
            0.078f, 0.076f,
            0.072f, 0.070f,
            6, colCharcoalDark, 0.91f, edgeSubtle, 0.002f, capStart = false, capEnd = true,
        )

        // 2. Compact Faceted Industrial Sensor Head Module (augmented with Juggernaut steel brow shroud)
        val headWid = 0.118f + armor.massFactor * 0.018f
        emitFrustumBox(
            hf - 0.118f, hf + 0.128f,
            hr - headWid, hr + headWid,
            hz - 0.088f, hz + 0.042f,
            hf - 0.110f, hf + 0.116f,
            hr - (headWid - 0.010f), hr + (headWid - 0.010f),
            colCharcoal, 0.96f, edgeCrisp, 0.005f,
        )
        // Compact sloped upper sensor hood
        val hoodColor = if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colJuggernautPlate else colMechYellow
        emitFrustumBox(
            hf - 0.114f + leanTilt, hf + 0.118f + leanTilt + armor.massFactor * 0.022f,
            hr - (headWid - 0.004f), hr + (headWid - 0.004f),
            hz + 0.036f, hz + 0.098f + armor.massFactor * 0.020f,
            hf - 0.096f + leanTilt, hf + 0.090f + leanTilt,
            hr - 0.088f, hr + 0.088f,
            hoodColor, 1.02f, edgeCrisp, 0.008f,
        )
        if (armor == ArmorPlating.JUGGERNAUT_SIEGE) {
            // Heavy armored steel visor brow shield + side cheek bolsters
            emitOrientedBoxLocal(
                hf + 0.124f + leanTilt, hr, hz + 0.056f,
                0.022f, 0.112f, 0.022f,
                0.018f, 0.098f,
                colMechYellow, 1.04f, edgeCrisp, 0.011f,
            )
        }

        // 3. Recessed Dark Visor Slit + Subtle Illuminated Amber Optical Sensors
        emitFrustumBox(
            hf + 0.096f, hf + 0.136f,
            hr - 0.096f, hr + 0.096f,
            hz - 0.024f, hz + 0.030f,
            hf + 0.096f, hf + 0.132f,
            hr - 0.090f, hr + 0.090f,
            colCharcoalDark, 0.90f, edgeCrisp, 0.009f,
        )
        emitOrientedBoxLocal(
            hf + 0.134f, hr - 0.022f, hz + 0.002f,
            0.008f, 0.048f, 0.014f,
            0.006f, 0.042f,
            colOpticAmber, 1.08f, edgeNone, 0.014f, emissive = true,
        )
        emitOrientedBoxLocal(
            hf + 0.134f, hr + 0.056f, hz + 0.002f,
            0.007f, 0.014f, 0.012f,
            0.005f, 0.012f,
            colStatusCyan, 1.06f, edgeNone, 0.014f, emissive = true,
        )

        // 4. Metallic Silver Protective Roll-Cage Arch & Asymmetrical Comms Mast!
        val cageSpan = 0.146f + armor.massFactor * 0.022f
        val cageTopZ = hz + 0.146f + armor.massFactor * 0.022f
        for (side in -1..1 step 2) {
            val sr = hr + side * cageSpan
            emitTaperedPrism(
                hf - 0.02f, sr, jNeckBase.z - 0.01f,
                hf + 0.01f, sr, hz + 0.105f + armor.massFactor * 0.016f,
                0.016f, 0.016f,
                0.015f, 0.015f,
                4, colSteel, 1.02f, edgeSubtle, 0.008f, capStart = false, capEnd = true,
            )
            emitTaperedPrism(
                hf + 0.01f, sr, hz + 0.105f + armor.massFactor * 0.016f,
                hf - 0.03f, hr + side * 0.068f, cageTopZ,
                0.015f, 0.015f,
                0.015f, 0.015f,
                4, colSteelBright, 1.04f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
            )
        }
        emitTaperedPrism(
            hf - 0.03f, hr - 0.072f, cageTopZ,
            hf - 0.03f, hr + 0.072f, cageTopZ,
            0.015f, 0.015f,
            0.015f, 0.015f,
            4, colSteel, 1.04f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
        )

        val antBaseF = jChest.f - 0.11f
        val antBaseR = jChest.r - (0.20f + armor.massFactor * 0.035f)
        val antTopZ = hz + 0.235f + armor.massFactor * 0.030f
        emitTaperedPrism(
            antBaseF, antBaseR, jChest.z + 0.10f,
            antBaseF - 0.025f + pose.scarfFlutter * 0.25f, antBaseR - 0.012f, antTopZ,
            0.012f, 0.012f,
            0.006f, 0.006f,
            4, colSteelDark, 1.00f, edgeNone, 0.009f, capStart = true, capEnd = true,
        )
        emitOrientedBoxLocal(
            antBaseF - 0.025f + pose.scarfFlutter * 0.25f, antBaseR - 0.012f, antTopZ + 0.010f,
            0.008f, 0.008f, 0.010f,
            0.007f, 0.007f,
            colOpticAmber, 1.06f, edgeNone, 0.012f, emissive = true,
        )

        @Suppress("UNUSED_EXPRESSION")
        bob; @Suppress("UNUSED_EXPRESSION")
        activeBlend
    }

    private fun buildEquippedRightWeapon(recoil: Float, reloadProgress: Float, attachment: ArmAttachment) {
        when (attachment) {
            ArmAttachment.ROTARY_AUTOCANNON -> buildMechAutocannon(recoil, reloadProgress)
            ArmAttachment.TWIN_PLASMA_LANCE -> buildPlasmaLanceWeapon(recoil, reloadProgress)
            ArmAttachment.HEAVY_SIEGE_GAUNTLET -> buildHeavySiegeCannon(recoil, reloadProgress)
        }
    }

    private fun buildPlasmaLanceWeapon(recoil: Float, reloadProgress: Float) {
        val cellDrop = if (reloadProgress > 0f) sin(reloadProgress * PI.toFloat()) * 0.14f else 0f
        val recMidF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.56f
        val recMidR = jGunRear.r + (jGunFront.r - jGunRear.r) * 0.56f
        val recMidZ = jGunRear.z + (jGunFront.z - jGunRear.z) * 0.56f

        // Rear battery pack & grip
        emitTaperedPrism(
            jGunStock.f, jGunStock.r, jGunStock.z - 0.008f,
            jGunRear.f, jGunRear.r, jGunRear.z,
            0.032f, 0.048f,
            0.036f, 0.044f,
            4, colPlasmaHousing, 0.98f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            jGunRear.f + 0.02f, jGunRear.r, jGunRear.z - 0.02f,
            jRHand.f, jRHand.r, jRHand.z - 0.038f,
            0.026f, 0.020f,
            0.022f, 0.018f,
            4, colCharcoalDark, 0.93f, edgeNone, 0.008f, capStart = false, capEnd = true,
        )

        // Sleek dark-slate plasma receiver + bright glowing electric-cyan accelerator core channel
        emitTaperedPrism(
            jGunRear.f, jGunRear.r, jGunRear.z,
            recMidF, recMidR, recMidZ,
            0.038f, 0.050f,
            0.038f, 0.048f,
            4, colPlasmaHousing, 1.00f, edgeCrisp, 0.011f, capStart = true, capEnd = true,
        )
        // Twin upper/lower silver magnetic accelerator rails
        for (zSign in -1..1 step 2) {
            emitTaperedPrism(
                jGunRear.f + 0.06f, jGunRear.r, jGunRear.z + zSign * 0.032f,
                jGunMuzzle.f - 0.02f, jGunMuzzle.r, jGunMuzzle.z + zSign * 0.026f,
                0.014f, 0.026f,
                0.012f, 0.022f,
                4, colSteelBright, 1.04f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
            )
        }
        // Exposed glowing cyan energy core running between rails
        emitTaperedPrism(
            jGunRear.f + 0.08f, jGunRear.r, jGunRear.z,
            jGunMuzzle.f - 0.04f, jGunMuzzle.r, jGunMuzzle.z,
            0.014f, 0.018f,
            0.012f, 0.016f,
            6, colPlasmaCyan, 1.12f, edgeNone, 0.013f, capStart = true, capEnd = true, emissive = true,
        )

        // Detachable glowing cyan plasma cell canister
        val cellF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.42f
        emitTaperedPrism(
            cellF - 0.042f, jGunRear.r, jGunRear.z - 0.068f - cellDrop,
            cellF + 0.042f, jGunRear.r, jGunRear.z - 0.068f - cellDrop,
            0.034f, 0.034f,
            0.034f, 0.034f,
            6, colPlasmaCore, 1.10f, edgeSubtle, 0.012f, capStart = true, capEnd = true, emissive = true,
        )
        @Suppress("UNUSED_EXPRESSION")
        recoil
    }

    private fun buildHeavySiegeCannon(recoil: Float, reloadProgress: Float) {
        val magDrop = if (reloadProgress > 0f) sin(reloadProgress * PI.toFloat()) * 0.16f else 0f
        val recMidF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.56f
        val recMidR = jGunRear.r + (jGunFront.r - jGunRear.r) * 0.56f
        val recMidZ = jGunRear.z + (jGunFront.z - jGunRear.z) * 0.56f

        // Heavy armored counterweight stock & grip
        emitTaperedPrism(
            jGunStock.f, jGunStock.r, jGunStock.z - 0.012f,
            jGunRear.f, jGunRear.r, jGunRear.z,
            0.036f, 0.068f,
            0.040f, 0.058f,
            4, colCharcoal, 0.96f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            jGunRear.f + 0.02f, jGunRear.r, jGunRear.z - 0.02f,
            jRHand.f, jRHand.r, jRHand.z - 0.038f,
            0.028f, 0.022f,
            0.024f, 0.020f,
            4, colCharcoalDark, 0.93f, edgeNone, 0.008f, capStart = false, capEnd = true,
        )

        // Wide heavy siege receiver hull + caution-orange armor cowl
        emitTaperedPrism(
            jGunRear.f, jGunRear.r, jGunRear.z,
            recMidF, recMidR, recMidZ,
            0.044f, 0.072f,
            0.042f, 0.068f,
            4, colCharcoalPanel, 0.99f, edgeCrisp, 0.011f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            jGunRear.f + 0.03f, jGunRear.r, jGunRear.z + 0.016f,
            jGunFront.f - 0.02f, jGunFront.r, jGunFront.z + 0.014f,
            0.044f, 0.048f,
            0.038f, 0.042f,
            4, colSiegeHazard, 1.02f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
        )

        // Twin wide side-by-side ammo drum magazines
        val magF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.44f
        for (drumSide in -1..1 step 2) {
            val drR = jGunRear.r + drumSide * 0.048f
            val drZ = jGunRear.z - 0.088f - magDrop
            emitTaperedPrism(
                magF - 0.042f, drR, drZ,
                magF + 0.042f, drR, drZ,
                0.038f, 0.038f,
                0.038f, 0.038f,
                6, colCharcoalDark, 0.95f, edgeCrisp, 0.011f, capStart = true, capEnd = true,
            )
        }

        // Twin heavy parallel brushed-silver barrels & dual slotted muzzle brakes!
        for (bSide in -1..1 step 2) {
            val brR = jGunFront.r + bSide * 0.044f
            emitTaperedPrism(
                jGunFront.f - 0.04f, brR, jGunFront.z,
                jGunMuzzle.f, brR, jGunMuzzle.z,
                0.024f, 0.024f,
                0.022f, 0.022f,
                6, colSteel, 1.03f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
            )
            emitTaperedPrism(
                jGunMuzzle.f - 0.054f, brR, jGunMuzzle.z,
                jGunMuzzle.f + 0.022f, brR, jGunMuzzle.z,
                0.034f, 0.034f,
                0.032f, 0.032f,
                6, colCharcoalDark, 0.95f, edgeCrisp, 0.013f, capStart = true, capEnd = true,
            )
        }
        @Suppress("UNUSED_EXPRESSION")
        recoil
    }

    private fun buildMechAutocannon(recoil: Float, reloadProgress: Float) {
        // Heavy Industrial Mech Autocannon: charcoal structural receiver, yellow cowling plates,
        // brushed silver perforated barrel shroud, detachable drum ammo canister, and box optic
        val magDrop = if (reloadProgress > 0f) sin(reloadProgress * PI.toFloat()) * 0.15f else 0f

        // 1. Rear counterweight buffer block
        emitTaperedPrism(
            jGunStock.f, jGunStock.r, jGunStock.z - 0.012f,
            jGunRear.f, jGunRear.r, jGunRear.z,
            0.028f, 0.054f,
            0.032f, 0.044f,
            4, colCharcoal, 0.96f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
        )

        // 2. Heavy pistol grip seated inside mechanical hand
        emitTaperedPrism(
            jGunRear.f + 0.02f, jGunRear.r, jGunRear.z - 0.02f,
            jRHand.f, jRHand.r, jRHand.z - 0.038f,
            0.026f, 0.020f,
            0.022f, 0.018f,
            4, colCharcoalDark, 0.93f, edgeNone, 0.008f, capStart = false, capEnd = true,
        )

        // 3. Substantial Charcoal & Industrial-Yellow Receiver Hull
        val recMidF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.54f
        val recMidR = jGunRear.r + (jGunFront.r - jGunRear.r) * 0.54f
        val recMidZ = jGunRear.z + (jGunFront.z - jGunRear.z) * 0.54f
        emitTaperedPrism(
            jGunRear.f, jGunRear.r, jGunRear.z,
            recMidF, recMidR, recMidZ,
            0.036f, 0.054f,
            0.036f, 0.050f,
            4, colCharcoalPanel, 0.99f, edgeCrisp, 0.011f, capStart = true, capEnd = true,
        )
        // Yellow armored side cowling shroud
        emitTaperedPrism(
            jGunRear.f + 0.03f, jGunRear.r, jGunRear.z + 0.010f,
            jGunFront.f - 0.02f, jGunFront.r, jGunFront.z + 0.008f,
            0.039f, 0.032f,
            0.034f, 0.028f,
            4, colMechYellow, 1.01f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
        )

        // 4. Brushed metallic silver barrel collar & heavy handguard frame
        emitTaperedPrism(
            recMidF, recMidR, recMidZ,
            jGunFront.f, jGunFront.r, jGunFront.z,
            0.030f, 0.040f,
            0.028f, 0.036f,
            4, colSteelDark, 0.99f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
        )

        // 5. Detachable Cylindrical Ammo Drum Canister (drops cleanly during reload!)
        val magBaseF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.44f
        val magBaseR = jGunRear.r
        val magBaseZ = jGunRear.z - 0.040f - magDrop
        emitTaperedPrism(
            magBaseF - 0.045f, magBaseR, magBaseZ - 0.045f,
            magBaseF + 0.045f, magBaseR, magBaseZ - 0.045f,
            0.046f, 0.046f,
            0.046f, 0.046f,
            6, colCharcoalDark, 0.95f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
        )
        // Yellow hazard band on ammo drum
        emitTaperedPrism(
            magBaseF - 0.012f, magBaseR, magBaseZ - 0.045f,
            magBaseF + 0.014f, magBaseR, magBaseZ - 0.045f,
            0.048f, 0.048f,
            0.048f, 0.048f,
            6, colMechYellowWear, 1.00f, edgeNone, 0.012f, capStart = false, capEnd = false,
        )

        // 6. Compact Industrial Box Sight with Amber Lens Glint
        val optF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.28f
        val optZ = jGunRear.z + 0.068f
        emitOrientedBoxLocal(
            optF, jGunRear.r, optZ,
            0.052f, 0.026f, 0.024f,
            0.048f, 0.024f,
            colCharcoal, 0.98f, edgeSubtle, 0.014f,
        )
        emitOrientedBoxLocal(
            optF + 0.048f, jGunRear.r, optZ,
            0.008f, 0.016f, 0.014f,
            0.007f, 0.014f,
            colOpticAmber, 1.08f, edgeNone, 0.016f, emissive = true,
        )

        // 7. Heavy Brushed Silver Barrel & Slotted Muzzle Brake
        emitTaperedPrism(
            jGunFront.f, jGunFront.r, jGunFront.z,
            jGunMuzzle.f, jGunMuzzle.r, jGunMuzzle.z,
            0.022f, 0.022f,
            0.020f, 0.020f,
            6, colSteel, 1.02f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            jGunMuzzle.f - 0.055f, jGunMuzzle.r, jGunMuzzle.z,
            jGunMuzzle.f + 0.012f, jGunMuzzle.r, jGunMuzzle.z,
            0.032f, 0.032f,
            0.030f, 0.030f,
            6, colCharcoalDark, 0.95f, edgeCrisp, 0.013f, capStart = true, capEnd = true,
        )
        @Suppress("UNUSED_EXPRESSION")
        recoil
    }

    // -------------------------------------------------------------------------
    // Occluded Silhouette, Ballistic Muzzle Flash, Reload Arc & Transition Effects
    // -------------------------------------------------------------------------
    private fun drawOccludedSilhouette(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        fill: Paint,
        stroke: Paint,
        scale: Float,
    ) {
        fill.color = colSilhouetteTint
        stroke.color = colSilhouetteTint
        projJointScreen(jLHip, sSilL)
        projJointScreen(jLAnkle, sSilR)
        stroke.strokeWidth = 0.21f * scale
        canvas.drawLine(sSilL.x, sSilL.y, sSilR.x, sSilR.y, stroke)
        projJointScreen(jRHip, sSilL)
        projJointScreen(jRAnkle, sSilR)
        canvas.drawLine(sSilL.x, sSilL.y, sSilR.x, sSilR.y, stroke)

        projJointScreen(jPelvis, sHipCenter)
        projJointScreen(jChest, sShoulderCenter)
        stroke.strokeWidth = 0.56f * scale
        canvas.drawLine(sHipCenter.x, sHipCenter.y, sShoulderCenter.x, sShoulderCenter.y, stroke)

        projJointScreen(jHead, sHeadTop)
        cache.rectA.set(
            sHeadTop.x - 0.16f * scale,
            sHeadTop.y - 0.16f * scale,
            sHeadTop.x + 0.16f * scale,
            sHeadTop.y + 0.12f * scale,
        )
        canvas.drawRoundRect(cache.rectA, 0.06f * scale, 0.06f * scale, fill)
        @Suppress("UNUSED_EXPRESSION")
        proj
    }

    private fun drawWeaponEffects(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        fill: Paint,
        stroke: Paint,
        scale: Float,
        recoil: Float,
        reloadProgress: Float,
        armAttachment: ArmAttachment,
    ) {
        val accentColor = when (armAttachment) {
            ArmAttachment.ROTARY_AUTOCANNON -> colOpticAmber
            ArmAttachment.TWIN_PLASMA_LANCE -> colPlasmaCyan
            ArmAttachment.HEAVY_SIEGE_GAUNTLET -> colSiegeHazard
        }

        // Overhead mechanical reload progress gauge arc
        if (reloadProgress > 0.01f) {
            projJointScreen(jHead, sHeadTop)
            val arcR = 0.16f * scale
            val arcY = sHeadTop.y - 0.44f * scale
            cache.rectA.set(sHeadTop.x - arcR, arcY - arcR, sHeadTop.x + arcR, arcY + arcR)
            stroke.color = Color.argb(156, 20, 22, 26)
            stroke.strokeWidth = (0.044f * scale).coerceAtLeast(2.0f)
            canvas.drawArc(cache.rectA, 0f, 360f, false, stroke)
            stroke.color = accentColor
            stroke.strokeWidth = (0.032f * scale).coerceAtLeast(1.5f)
            canvas.drawArc(cache.rectA, -90f, reloadProgress * 360f, false, stroke)
        }

        // Weapon-specific muzzle flash on manual fire
        if (recoil > 0.25f) {
            val f = ((recoil - 0.25f) / 0.75f).coerceIn(0f, 1f)
            projJointScreen(jGunFront, sGunFrontScr)
            projJointScreen(jGunMuzzle, sGunMuzzleScr)
            val dx = sGunMuzzleScr.x - sGunFrontScr.x
            val dy = sGunMuzzleScr.y - sGunFrontScr.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val dirX = dx / len
            val dirY = dy / len
            val perpX = -dirY
            val perpY = dirX

            val mx = sGunMuzzleScr.x + dirX * (0.040f * scale)
            val my = sGunMuzzleScr.y + dirY * (0.040f * scale)
            val sizeBoost = if (armAttachment == ArmAttachment.HEAVY_SIEGE_GAUNTLET) 1.24f else 1.0f
            val spikeFwd = (0.35f * f + 0.11f) * scale * sizeBoost
            val spikeSide = (0.19f * f + 0.055f) * scale * sizeBoost

            val path = cache.pathA
            path.reset()
            path.moveTo(mx + dirX * spikeFwd, my + dirY * spikeFwd)
            path.lineTo(mx + perpX * spikeSide * 0.40f + dirX * spikeFwd * 0.20f, my + perpY * spikeSide * 0.40f + dirY * spikeFwd * 0.20f)
            path.lineTo(mx + perpX * spikeSide, my + perpY * spikeSide)
            path.lineTo(mx - dirX * spikeSide * 0.30f, my - dirY * spikeSide * 0.30f)
            path.lineTo(mx - perpX * spikeSide, my - perpY * spikeSide)
            path.lineTo(mx - perpX * spikeSide * 0.40f + dirX * spikeFwd * 0.20f, my - perpY * spikeSide * 0.40f + dirY * spikeFwd * 0.20f)
            path.close()
            fill.color = when (armAttachment) {
                ArmAttachment.TWIN_PLASMA_LANCE -> Color.argb((f * 224f).toInt(), 42, 224, 245)
                ArmAttachment.HEAVY_SIEGE_GAUNTLET -> Color.argb((f * 232f).toInt(), 245, 118, 42)
                ArmAttachment.ROTARY_AUTOCANNON -> Color.argb((f * 220f).toInt(), 255, 164, 52)
            }
            canvas.drawPath(path, fill)

            fill.color = when (armAttachment) {
                ArmAttachment.TWIN_PLASMA_LANCE -> Color.argb((f * 248f).toInt(), 224, 255, 255)
                else -> Color.argb((f * 246f).toInt(), 255, 248, 212)
            }
            canvas.drawCircle(
                mx + dirX * spikeFwd * 0.24f,
                my + dirY * spikeFwd * 0.24f,
                (0.095f * f + 0.030f) * scale * sizeBoost,
                fill,
            )
            @Suppress("UNUSED_EXPRESSION")
            proj; @Suppress("UNUSED_EXPRESSION")
            sGunRearScr
        }
    }

    private fun drawTransitionGroundRing(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        stroke: Paint,
        worldX: Float,
        worldY: Float,
        pulse: Float,
        isActivating: Boolean,
    ) {
        proj.project(worldX, worldY, 0f, sShadowBase)
        val expand = 1f + (1f - pulse) * 0.38f
        val rx = proj.widthToPixels(0.58f * expand)
        val ry = proj.depthToPixels(0.39f * expand)
        val alpha = (pulse * if (isActivating) 152f else 108f).toInt().coerceIn(0, 200)
        stroke.color = if (isActivating) {
            Color.argb(alpha, 240, 178, 56)
        } else {
            Color.argb(alpha, 168, 178, 188)
        }
        stroke.strokeWidth = (2.6f + pulse * 2.0f) * proj.zoom
        cache.rectA.set(sShadowBase.x - rx, sShadowBase.y - ry, sShadowBase.x + rx, sShadowBase.y + ry)
        canvas.drawOval(cache.rectA, stroke)
    }

    private fun drawTransitionRimHighlight(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        stroke: Paint,
        scale: Float,
        pulse: Float,
        isActivating: Boolean,
        activeBlend: Float,
    ) {
        val alpha = (pulse * if (isActivating) 124f else 84f).toInt().coerceIn(0, 170)
        stroke.color = if (isActivating) {
            Color.argb(alpha, 245, 192, 74)
        } else {
            Color.argb(alpha, 186, 196, 206)
        }
        stroke.strokeWidth = (0.036f * scale).coerceAtLeast(1.6f)
        projJointScreen(jChest, sShoulderCenter)
        val shSpan = (0.37f + activeBlend * 0.018f) * scale
        cache.rectA.set(
            sShoulderCenter.x - shSpan,
            sShoulderCenter.y - 0.15f * scale,
            sShoulderCenter.x + shSpan,
            sShoulderCenter.y + 0.13f * scale,
        )
        canvas.drawArc(cache.rectA, 195f, 150f, false, stroke)
        @Suppress("UNUSED_EXPRESSION")
        proj
    }

    // -------------------------------------------------------------------------
    // Low-Poly 3D Primitive Emitters & Directional Industrial Shading
    // -------------------------------------------------------------------------
    private fun projJointScreen(j: Vec3, out: ScreenPoint) {
        val proj = activeProj ?: return
        proj.project(originX + fwdX * j.f + rightX * j.r, originY + fwdY * j.f + rightY * j.r, j.z, out)
    }

    private fun toWX(f: Float, r: Float): Float = originX + fwdX * f + rightX * r
    private fun toWY(f: Float, r: Float): Float = originY + fwdY * f + rightY * r

    private fun emitTaperedPrism(
        af: Float, ar: Float, az: Float,
        bf: Float, br: Float, bz: Float,
        raF: Float, raR: Float,
        rbF: Float, rbR: Float,
        sides: Int,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
        capStart: Boolean,
        capEnd: Boolean,
        emissive: Boolean = false,
    ) {
        val ax = toWX(af, ar); val ay = toWY(af, ar)
        val bx = toWX(bf, br); val by = toWY(bf, br)
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 1e-4f) return
        val tx = dx / len; val ty = dy / len; val tz = dz / len

        var refX = fwdX; var refY = fwdY; var refZ = 0f
        val dRef = abs(tx * refX + ty * refY + tz * refZ)
        if (dRef > 0.90f) {
            refX = rightX; refY = rightY; refZ = 0f
        }
        var ux = ty * refZ - tz * refY
        var uy = tz * refX - tx * refZ
        var uz = tx * refY - ty * refX
        val uLen = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-4f)
        ux /= uLen; uy /= uLen; uz /= uLen
        val vx = ty * uz - tz * uy
        val vy = tz * ux - tx * uz
        val vz = tx * uy - ty * ux

        val cx = (ax + bx) * 0.5f
        val cy = (ay + by) * 0.5f
        val cz = (az + bz) * 0.5f

        val phase = if (sides == 4) (PI / 4.0).toFloat() else 0f
        val step = (2.0 * PI / sides).toFloat()
        for (i in 0 until sides) {
            val ang = phase + i * step
            val c = cos(ang)
            val s = sin(ang)
            ringAx[i] = ax + ux * (c * raR) + vx * (s * raF)
            ringAy[i] = ay + uy * (c * raR) + vy * (s * raF)
            ringAz[i] = az + uz * (c * raR) + vz * (s * raF)
            ringBx[i] = bx + ux * (c * rbR) + vx * (s * rbF)
            ringBy[i] = by + uy * (c * rbR) + vy * (s * rbF)
            ringBz[i] = bz + uz * (c * rbR) + vz * (s * rbF)
        }

        for (i in 0 until sides) {
            val n = (i + 1) % sides
            emitQuadWorld(
                ringAx[i], ringAy[i], ringAz[i],
                ringAx[n], ringAy[n], ringAz[n],
                ringBx[n], ringBy[n], ringBz[n],
                ringBx[i], ringBy[i], ringBz[i],
                cx, cy, cz,
                baseColor, ao, edgeStyle, depthBias, doubleSided = false, emissive = emissive,
            )
        }
        if (capStart) {
            emitFanCap(ax, ay, az, ringAx, ringAy, ringAz, sides, cx, cy, cz, baseColor, ao * 0.96f, edgeStyle, depthBias, emissive = emissive)
        }
        if (capEnd) {
            emitFanCap(bx, by, bz, ringBx, ringBy, ringBz, sides, cx, cy, cz, baseColor, ao * 0.96f, edgeStyle, depthBias, emissive = emissive)
        }
    }

    private fun emitTwistedFrustum(
        botF: Float, botZ: Float, botHalfF: Float, botHalfR: Float, botTwist: Float,
        topF: Float, topZ: Float, topHalfF: Float, topHalfR: Float, topTwist: Float,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
        centerR0: Float = 0f,
        centerR1: Float = 0f,
    ) {
        val sides = 8
        val bCos = cos(botTwist); val bSin = sin(botTwist)
        val tCos = cos(topTwist); val tSin = sin(topTwist)

        for (i in 0 until sides) {
            val ang = (i * (2.0 * PI / sides) + PI / 8.0).toFloat()
            val cf = cos(ang).let { it * 1.14f }.coerceIn(-1f, 1f)
            val cr = sin(ang).let { it * 1.14f }.coerceIn(-1f, 1f)

            val bf = botF + cf * botHalfF * bCos + cr * botHalfR * bSin
            val br = centerR0 - cf * botHalfF * bSin + cr * botHalfR * bCos
            ringAx[i] = toWX(bf, br); ringAy[i] = toWY(bf, br); ringAz[i] = botZ

            val tf = topF + cf * topHalfF * tCos + cr * topHalfR * tSin
            val tr = centerR1 - cf * topHalfF * tSin + cr * topHalfR * tCos
            ringBx[i] = toWX(tf, tr); ringBy[i] = toWY(tf, tr); ringBz[i] = topZ
        }

        val midR = (centerR0 + centerR1) * 0.5f
        val cx = toWX((botF + topF) * 0.5f, midR)
        val cy = toWY((botF + topF) * 0.5f, midR)
        val cz = (botZ + topZ) * 0.5f

        for (i in 0 until sides) {
            val n = (i + 1) % sides
            emitQuadWorld(
                ringAx[i], ringAy[i], ringAz[i],
                ringAx[n], ringAy[n], ringAz[n],
                ringBx[n], ringBy[n], ringBz[n],
                ringBx[i], ringBy[i], ringBz[i],
                cx, cy, cz,
                baseColor, ao, edgeStyle, depthBias, doubleSided = false, emissive = false,
            )
        }
        emitFanCap(toWX(topF, centerR1), toWY(topF, centerR1), topZ, ringBx, ringBy, ringBz, sides, cx, cy, cz, baseColor, ao * 1.02f, edgeStyle, depthBias, emissive = false)
    }

    private fun emitOctaRingFrustum(
        botF: Float, botZ: Float, botHalfF: Float, botHalfR: Float,
        topF: Float, topZ: Float, topHalfF: Float, topHalfR: Float,
        baseColor: Int,
        ao: Float,
        capBottom: Boolean,
        capTop: Boolean,
        centerR: Float = 0f,
    ) {
        val sides = 8
        for (i in 0 until sides) {
            val ang = (i * (2.0 * PI / sides) + PI / 8.0).toFloat()
            val cf = cos(ang); val cr = sin(ang)
            val bf = botF + cf * botHalfF; val br = centerR + cr * botHalfR
            ringAx[i] = toWX(bf, br); ringAy[i] = toWY(bf, br); ringAz[i] = botZ
            val tf = topF + cf * topHalfF; val tr = centerR + cr * topHalfR
            ringBx[i] = toWX(tf, tr); ringBy[i] = toWY(tf, tr); ringBz[i] = topZ
        }
        val cx = toWX((botF + topF) * 0.5f, centerR)
        val cy = toWY((botF + topF) * 0.5f, centerR)
        val cz = (botZ + topZ) * 0.5f

        for (i in 0 until sides) {
            val n = (i + 1) % sides
            emitQuadWorld(
                ringAx[i], ringAy[i], ringAz[i],
                ringAx[n], ringAy[n], ringAz[n],
                ringBx[n], ringBy[n], ringBz[n],
                ringBx[i], ringBy[i], ringBz[i],
                cx, cy, cz,
                baseColor, ao, edgeNone, 0f, doubleSided = false, emissive = false,
            )
        }
        if (capBottom) {
            emitFanCap(toWX(botF, centerR), toWY(botF, centerR), botZ, ringAx, ringAy, ringAz, sides, cx, cy, cz, baseColor, ao * 0.88f, edgeNone, 0f, emissive = false)
        }
        if (capTop) {
            emitFanCap(toWX(topF, centerR), toWY(topF, centerR), topZ, ringBx, ringBy, ringBz, sides, cx, cy, cz, baseColor, ao * 1.03f, edgeNone, 0f, emissive = false)
        }
    }

    private fun emitFrustumBox(
        bMinF: Float, bMaxF: Float, bMinR: Float, bMaxR: Float, botZ: Float, topZ: Float,
        tMinF: Float, tMaxF: Float, tMinR: Float, tMaxR: Float,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
        topExtraZ: Float = 0f,
        emissive: Boolean = false,
    ) {
        tmpBoxX[0] = toWX(bMinF, bMinR); tmpBoxY[0] = toWY(bMinF, bMinR); tmpBoxZ[0] = botZ
        tmpBoxX[1] = toWX(bMaxF, bMinR); tmpBoxY[1] = toWY(bMaxF, bMinR); tmpBoxZ[1] = botZ + topExtraZ * 0.65f
        tmpBoxX[2] = toWX(bMaxF, bMaxR); tmpBoxY[2] = toWY(bMaxF, bMaxR); tmpBoxZ[2] = botZ + topExtraZ * 0.65f
        tmpBoxX[3] = toWX(bMinF, bMaxR); tmpBoxY[3] = toWY(bMinF, bMaxR); tmpBoxZ[3] = botZ

        tmpBoxX[4] = toWX(tMinF, tMinR); tmpBoxY[4] = toWY(tMinF, tMinR); tmpBoxZ[4] = topZ
        tmpBoxX[5] = toWX(tMaxF, tMinR); tmpBoxY[5] = toWY(tMaxF, tMinR); tmpBoxZ[5] = topZ + topExtraZ
        tmpBoxX[6] = toWX(tMaxF, tMaxR); tmpBoxY[6] = toWY(tMaxF, tMaxR); tmpBoxZ[6] = topZ + topExtraZ
        tmpBoxX[7] = toWX(tMinF, tMaxR); tmpBoxY[7] = toWY(tMinF, tMaxR); tmpBoxZ[7] = topZ

        var cx = 0f; var cy = 0f; var cz = 0f
        for (i in 0 until 8) { cx += tmpBoxX[i]; cy += tmpBoxY[i]; cz += tmpBoxZ[i] }
        cx *= 0.125f; cy *= 0.125f; cz *= 0.125f

        emitBoxQuadIdx(0, 1, 5, 4, cx, cy, cz, baseColor, ao, edgeStyle, depthBias, emissive)
        emitBoxQuadIdx(1, 2, 6, 5, cx, cy, cz, baseColor, ao, edgeStyle, depthBias, emissive)
        emitBoxQuadIdx(2, 3, 7, 6, cx, cy, cz, baseColor, ao, edgeStyle, depthBias, emissive)
        emitBoxQuadIdx(3, 0, 4, 7, cx, cy, cz, baseColor, ao, edgeStyle, depthBias, emissive)
        emitBoxQuadIdx(4, 5, 6, 7, cx, cy, cz, baseColor, ao * 1.03f, edgeStyle, depthBias, emissive)
        emitBoxQuadIdx(0, 3, 2, 1, cx, cy, cz, baseColor, ao * 0.85f, edgeStyle, depthBias, emissive)
    }

    private fun emitOrientedBoxLocal(
        cf: Float, cr: Float, cz: Float,
        bHalfF: Float, bHalfR: Float, halfZ: Float,
        tHalfF: Float, tHalfR: Float,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
        emissive: Boolean = false,
    ) {
        emitFrustumBox(
            cf - bHalfF, cf + bHalfF, cr - bHalfR, cr + bHalfR, cz - halfZ, cz + halfZ,
            cf - tHalfF, cf + tHalfF, cr - tHalfR, cr + tHalfR,
            baseColor, ao, edgeStyle, depthBias, topExtraZ = 0f, emissive = emissive,
        )
    }

    private fun emitBoxQuadIdx(
        i0: Int, i1: Int, i2: Int, i3: Int,
        cx: Float, cy: Float, cz: Float,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
        emissive: Boolean = false,
    ) {
        emitQuadWorld(
            tmpBoxX[i0], tmpBoxY[i0], tmpBoxZ[i0],
            tmpBoxX[i1], tmpBoxY[i1], tmpBoxZ[i1],
            tmpBoxX[i2], tmpBoxY[i2], tmpBoxZ[i2],
            tmpBoxX[i3], tmpBoxY[i3], tmpBoxZ[i3],
            cx, cy, cz,
            baseColor, ao, edgeStyle, depthBias, doubleSided = false, emissive = emissive,
        )
    }

    private fun emitFanCap(
        cxCap: Float, cyCap: Float, czCap: Float,
        rx: FloatArray, ry: FloatArray, rz: FloatArray,
        sides: Int,
        volCx: Float, volCy: Float, volCz: Float,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
        emissive: Boolean = false,
    ) {
        for (i in 0 until sides) {
            val n = (i + 1) % sides
            emitTriWorld(
                cxCap, cyCap, czCap,
                rx[i], ry[i], rz[i],
                rx[n], ry[n], rz[n],
                volCx, volCy, volCz,
                baseColor, ao, edgeStyle, depthBias, emissive = emissive,
            )
        }
    }

    private fun emitQuadWorld(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        refX: Float, refY: Float, refZ: Float,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
        doubleSided: Boolean,
        emissive: Boolean = false,
    ) {
        if (faceCount >= maxFaces) return
        val proj = activeProj ?: return

        val ux = x1 - x0; val uy = y1 - y0; val uz = z1 - z0
        val vx = x2 - x0; val vy = y2 - y0; val vz = z2 - z0
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val nLen = sqrt(nx * nx + ny * ny + nz * nz)
        if (nLen < 1e-6f) return
        nx /= nLen; ny /= nLen; nz /= nLen

        val cx = (x0 + x1 + x2 + x3) * 0.25f
        val cy = (y0 + y1 + y2 + y3) * 0.25f
        val cz = (z0 + z1 + z2 + z3) * 0.25f

        if (!doubleSided) {
            if (nx * (cx - refX) + ny * (cy - refY) + nz * (cz - refZ) < 0f) {
                nx = -nx; ny = -ny; nz = -nz
            }
            if (ny * viewY + nz * viewZ <= 0.001f) return
        } else {
            if (ny * viewY + nz * viewZ < 0f) {
                nx = -nx; ny = -ny; nz = -nz
            }
        }

        proj.project(x0, y0, z0, sProj0)
        proj.project(x1, y1, z1, sProj1)
        proj.project(x2, y2, z2, sProj2)
        proj.project(x3, y3, z3, sProj3)

        val face = faces[faceCount]
        face.x0 = sProj0.x; face.y0 = sProj0.y
        face.x1 = sProj1.x; face.y1 = sProj1.y
        face.x2 = sProj2.x; face.y2 = sProj2.y
        face.x3 = sProj3.x; face.y3 = sProj3.y
        face.isQuad = true
        face.depth = cy * viewY + cz * viewZ + depthBias
        face.fillColor = shadeFacet(baseColor, nx, ny, nz, ao, emissive)
        when (edgeStyle) {
            edgeCrisp -> {
                face.edgeColor = colEdgeCrisp
                face.edgeWidth = (0.015f * proj.scale).coerceIn(0.85f, 1.45f)
            }
            edgeSubtle -> {
                face.edgeColor = colEdgeSubtle
                face.edgeWidth = (0.011f * proj.scale).coerceIn(0.65f, 1.15f)
            }
            else -> face.edgeWidth = 0f
        }
        faceOrder[faceCount] = faceCount
        faceCount++
    }

    private fun emitTriWorld(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        refX: Float, refY: Float, refZ: Float,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
        emissive: Boolean = false,
    ) {
        if (faceCount >= maxFaces) return
        val proj = activeProj ?: return

        val ux = x1 - x0; val uy = y1 - y0; val uz = z1 - z0
        val vx = x2 - x0; val vy = y2 - y0; val vz = z2 - z0
        var nx = uy * vz - uz * vy
        var ny = uz * vx - ux * vz
        var nz = ux * vy - uy * vx
        val nLen = sqrt(nx * nx + ny * ny + nz * nz)
        if (nLen < 1e-6f) return
        nx /= nLen; ny /= nLen; nz /= nLen

        val cx = (x0 + x1 + x2) / 3f
        val cy = (y0 + y1 + y2) / 3f
        val cz = (z0 + z1 + z2) / 3f

        if (nx * (cx - refX) + ny * (cy - refY) + nz * (cz - refZ) < 0f) {
            nx = -nx; ny = -ny; nz = -nz
        }
        if (ny * viewY + nz * viewZ <= 0.001f) return

        proj.project(x0, y0, z0, sProj0)
        proj.project(x1, y1, z1, sProj1)
        proj.project(x2, y2, z2, sProj2)

        val face = faces[faceCount]
        face.x0 = sProj0.x; face.y0 = sProj0.y
        face.x1 = sProj1.x; face.y1 = sProj1.y
        face.x2 = sProj2.x; face.y2 = sProj2.y
        face.isQuad = false
        face.depth = cy * viewY + cz * viewZ + depthBias
        face.fillColor = shadeFacet(baseColor, nx, ny, nz, ao, emissive)
        when (edgeStyle) {
            edgeCrisp -> {
                face.edgeColor = colEdgeCrisp
                face.edgeWidth = (0.015f * proj.scale).coerceIn(0.85f, 1.45f)
            }
            edgeSubtle -> {
                face.edgeColor = colEdgeSubtle
                face.edgeWidth = (0.011f * proj.scale).coerceIn(0.65f, 1.15f)
            }
            else -> face.edgeWidth = 0f
        }
        faceOrder[faceCount] = faceCount
        faceCount++
    }

    /**
     * Directional industrial shading with warm sunlight highlights on upper/top armor decks,
     * crisp shadowed side planes, subtle desert ground bounce under the chassis, and restrained
     * self-lit sensor/indicator accents.
     */
    private fun shadeFacet(
        baseColor: Int,
        nx: Float,
        ny: Float,
        nz: Float,
        ao: Float,
        emissive: Boolean = false,
    ): Int {
        val br = Color.red(baseColor)
        val bg = Color.green(baseColor)
        val bb = Color.blue(baseColor)

        if (emissive) {
            val glowDiff = ((nx * sunX + ny * sunY + nz * sunZ + 1f) * 0.5f).coerceIn(0f, 1f)
            val pulseScale = (0.86f + 0.16f * glowDiff) * ao.coerceIn(0.95f, 1.12f)
            return Color.rgb(
                (br * pulseScale).toInt().coerceIn(0, 255),
                (bg * pulseScale).toInt().coerceIn(0, 255),
                (bb * pulseScale).toInt().coerceIn(0, 255),
            )
        }

        val ndotl = nx * sunX + ny * sunY + nz * sunZ
        val wrap = ((ndotl + 0.56f) / 1.56f).coerceIn(0f, 1f)
        val smoothDiff = wrap * wrap * (3f - 2f * wrap)
        val hemi = ((nz + 1f) * 0.5f).coerceIn(0f, 1f)

        val nightDim = 1f - activeNightFactor * 0.24f
        val litAmt = (0.45f + 0.64f * smoothDiff) * ao * nightDim
        val warmBoost = ((ndotl - 0.18f) / 0.82f).coerceIn(0f, 1f) * (0.16f - activeNightFactor * 0.04f)
        val coolShade = ((-ndotl + 0.12f) / 1.12f).coerceIn(0f, 1f) * (0.26f + activeNightFactor * 0.14f)
        val sandBounce = ((0.35f - nz) / 1.35f).coerceIn(0f, 1f) * 0.11f * (1f - hemi) * (1f - activeNightFactor * 0.72f)

        var r = br * litAmt + sunTintR * warmBoost + 220f * sandBounce
        var g = bg * litAmt + sunTintG * warmBoost + 180f * sandBounce
        var b = bb * litAmt + sunTintB * warmBoost + 128f * sandBounce

        if (coolShade > 0f) {
            val sr = 46f - activeNightFactor * 18f
            val sg = 54f - activeNightFactor * 18f
            val sb = 64f + activeNightFactor * 16f
            r = r * (1f - coolShade * 0.30f) + sr * (coolShade * 0.30f)
            g = g * (1f - coolShade * 0.22f) + sg * (coolShade * 0.22f)
            b = b * (1f - coolShade * 0.16f) + sb * (coolShade * 0.16f)
        }

        return Color.rgb(
            r.toInt().coerceIn(0, 255),
            g.toInt().coerceIn(0, 255),
            b.toInt().coerceIn(0, 255),
        )
    }

    private fun sortFaces() {
        var gap = faceCount shr 1
        while (gap > 0) {
            for (i in gap until faceCount) {
                val keyIdx = faceOrder[i]
                val keyDepth = faces[keyIdx].depth
                var j = i
                while (j >= gap && faces[faceOrder[j - gap]].depth > keyDepth) {
                    faceOrder[j] = faceOrder[j - gap]
                    j -= gap
                }
                faceOrder[j] = keyIdx
            }
            gap = gap shr 1
        }
    }
}
