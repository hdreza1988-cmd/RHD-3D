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
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Renders an original stylized low-poly 2.5D human desert explorer directly in 3D character
 * space and projects every faceted surface through [Projection25D].
 *
 * Design principles:
 * - Readable heroic humanoid silhouette with coherent shoulder, elbow, hip, and knee volumes
 * - True 2-bone analytical IK keeps upper/lower limb lengths exact across walk, run, turn, and reload
 * - Cohesive four-family desert palette: warm sandstone, muted teal, dark olive, warm brown
 * - Consistent afternoon sun direction matching [Projection25D] cast shadows, paired with soft
 *   hemisphere ambient shading and warm sandstone ground bounce for crisp faceted readability
 * - Exact orthographic depth sorting (wy * cosPitch + wz * sinPitch) and back-face culling
 * - Zero per-frame heap allocations (pre-allocated face pool, scratch vectors, and index sort)
 */
class CharacterArtwork {

    // -------------------------------------------------------------------------
    // Cohesive Desert Explorer Palette (warm sandstone, muted teal, dark olive, warm brown)
    // -------------------------------------------------------------------------
    private val colSandstone = Color.parseColor("#DEC59B")       // Layered shoulder mantle
    private val colSandstoneTrim = Color.parseColor("#C7A775")   // Collar / seam binding
    private val colSandstoneFlap = Color.parseColor("#D5BA8F")   // Cap rear sun-flap & cuffs
    private val colSandstoneLight = Color.parseColor("#ECE0C6")  // Rolled sleeve cuff fold

    private val colTeal = Color.parseColor("#3B7B78")            // Explorer cowl, hatband, trim
    private val colTealLight = Color.parseColor("#549893")       // Goggle glass, canteen highlight
    private val colTealDeep = Color.parseColor("#285554")        // Sash knot & deep accent

    private val colOlive = Color.parseColor("#4B573D")           // Field tunic & cap crown
    private val colOliveMid = Color.parseColor("#5A6849")        // Trousers & rolled bedroll
    private val colOliveDark = Color.parseColor("#36402B")       // Split skirt shadow / pockets

    private val colBrown = Color.parseColor("#6E4B33")           // Leather backpack & boots
    private val colBrownLight = Color.parseColor("#886042")      // Straps, bracers, rifle stock
    private val colBrownDark = Color.parseColor("#482F1E")       // Boot soles, pouch undersides, belt
    private val colHair = Color.parseColor("#422D21")            // Cropped dark brown explorer hair

    private val colSkin = Color.parseColor("#D9A882")            // Warm sunlit human skin
    private val colBrass = Color.parseColor("#D4A44D")           // Restrained buckles & clasps
    private val colSlateEye = Color.parseColor("#262B2B")        // Minimal eye/brow planes

    private val colGunMetal = Color.parseColor("#3C4448")        // Matte receiver & barrel
    private val colGunMetalLight = Color.parseColor("#59646A")   // Upper rail & barrel band
    private val colGunMetalDark = Color.parseColor("#252B2E")    // Lower receiver & magazine

    private val colSilhouetteTint = Color.argb(128, 72, 198, 190)
    private val colEdgeSubtle = Color.argb(46, 38, 26, 18)       // Soft umber lip on layered edges
    private val colEdgeCrisp = Color.argb(82, 34, 22, 15)        // Slightly stronger trim on rim/sole

    // Dynamic light direction & tint (updated per draw from DayNightCycle; defaults match morning sunlight)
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

    private val maxFaces = 768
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

    // Reusable 3D joint vectors (f = forward, r = right, z = up)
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

    // Scratch vectors for ring/prism generation & IK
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

    // Cached edge flags
    private val edgeNone = 0
    private val edgeSubtle = 1
    private val edgeCrisp = 2

    // -------------------------------------------------------------------------
    // Soft Grounded Contact Shadow + Directional Cast Shadow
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
    ) {
        val fill = cache.fillPaint
        val fwdX = cos(pose.facingAngleRad)
        val fwdY = sin(pose.facingAngleRad)
        val rightX = -fwdY
        val rightY = fwdX

        proj.project(worldX, worldY, 0f, sShadowBase)
        val rx = proj.widthToPixels(0.46f)
        val ry = proj.depthToPixels(0.32f)

        // 1. Directional cast shadow stretching opposite the active sun/moon azimuth
        if (drawCastShadow) {
            val h = 1.94f + pose.bodyBobMeters
            val tipX = worldX + h * proj.shadowOffsetXPerMeter * 0.84f
            val tipY = worldY + h * proj.shadowOffsetYPerMeter * 0.84f
            proj.project(tipX, tipY, 0f, sShadowTip)

            val dx = sShadowTip.x - sShadowBase.x
            val dy = sShadowTip.y - sShadowBase.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val nx = -dy / len
            val ny = dx / len
            val wBase = rx * 0.72f
            val wTip = rx * 0.56f

            val path = cache.shadowPath
            path.reset()
            path.moveTo(sShadowBase.x + nx * wBase, sShadowBase.y + ny * wBase)
            path.lineTo(sShadowTip.x + nx * wTip, sShadowTip.y + ny * wTip)
            path.lineTo(sShadowTip.x - nx * wTip, sShadowTip.y - ny * wTip)
            path.lineTo(sShadowBase.x - nx * wBase, sShadowBase.y - ny * wBase)
            path.close()

            val castAlpha = ((if (drawSoftLayer) 50f else 66f) * shadowAlphaScale).toInt().coerceIn(14, 78)
            fill.color = Color.argb(castAlpha, 48, 28, 16)
            canvas.drawPath(path, fill)

            val capR = rx * 0.60f
            cache.rectA.set(
                sShadowTip.x - capR,
                sShadowTip.y - capR * proj.sinPitch,
                sShadowTip.x + capR,
                sShadowTip.y + capR * proj.sinPitch,
            )
            canvas.drawOval(cache.rectA, fill)
        }

        // 2. Soft grounded ambient occlusion pool under the whole character
        if (drawSoftLayer) {
            fill.color = Color.argb(38, 42, 24, 14)
            cache.rectA.set(
                sShadowBase.x - rx * 1.24f,
                sShadowBase.y - ry * 1.22f,
                sShadowBase.x + rx * 1.24f,
                sShadowBase.y + ry * 1.22f,
            )
            canvas.drawOval(cache.rectA, fill)
        }

        fill.color = Color.argb(72, 38, 22, 12)
        cache.rectA.set(
            sShadowBase.x - rx * 0.86f,
            sShadowBase.y - ry * 0.84f,
            sShadowBase.x + rx * 0.86f,
            sShadowBase.y + ry * 0.84f,
        )
        canvas.drawOval(cache.rectA, fill)

        // 3. Per-boot tight grounded contact shadows matching exact heel-strike / stance / swing foot placement
        val activeBlend = pose.activePoseBlend
        val legSpacing = 0.138f + activeBlend * 0.012f
        val lFootF = pose.leftFootF + 0.032f
        val rFootF = pose.rightFootF + 0.032f
        val lFootR = pose.pelvisShiftR * 0.35f - legSpacing
        val rFootR = pose.pelvisShiftR * 0.35f + legSpacing
        proj.project(worldX + fwdX * lFootF + rightX * lFootR, worldY + fwdY * lFootF + rightY * lFootR, 0f, sLeftFootShadow)
        proj.project(worldX + fwdX * rFootF + rightX * rFootR, worldY + fwdY * rFootF + rightY * rFootR, 0f, sRightFootShadow)

        val lSpread = 1f + (1f - pose.leftFootContact) * 0.24f
        val rSpread = 1f + (1f - pose.rightFootContact) * 0.24f
        val bootRx = proj.widthToPixels(0.168f)
        val bootRy = proj.depthToPixels(0.125f)
        val lAlpha = ((36f + 60f * pose.leftFootContact) * shadowAlphaScale.coerceIn(0.45f, 1.1f)).toInt().coerceIn(22, 102)
        val rAlpha = ((36f + 60f * pose.rightFootContact) * shadowAlphaScale.coerceIn(0.45f, 1.1f)).toInt().coerceIn(22, 102)

        fill.color = Color.argb(lAlpha, 32, 18, 10)
        canvas.drawOval(
            sLeftFootShadow.x - bootRx * lSpread,
            sLeftFootShadow.y - bootRy * lSpread,
            sLeftFootShadow.x + bootRx * lSpread,
            sLeftFootShadow.y + bootRy * lSpread,
            fill,
        )
        fill.color = Color.argb(rAlpha, 32, 18, 10)
        canvas.drawOval(
            sRightFootShadow.x - bootRx * rSpread,
            sRightFootShadow.y - bootRy * rSpread,
            sRightFootShadow.x + bootRx * rSpread,
            sRightFootShadow.y + bootRy * rSpread,
            fill,
        )
    }

    // -------------------------------------------------------------------------
    // Main Character Entry Point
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

        // Compute coherent 3D skeletal pose with exact 2-bone IK limbs
        solveSkeleton(bob, lean, twist, activeBlend, recoil, reload, reloadBell, pose)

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

        // 1. Emit complete low-poly explorer geometry into the depth-sorted face pool
        buildLegsAndBoots(pose)
        buildTorsoAndLayers(twist, lean, bob, activeBlend, pose)
        buildBackpack(twist, lean, bob, pose)
        buildArmsAndHands(reloadBell)
        buildHeadAndExplorerCap(lean, bob, activeBlend, pose)
        buildFieldCarbine(recoil, reload)

        // 2. Sort visible faces strictly back-to-front by exact orthographic camera depth
        sortFaces()

        // 3. Rasterize sorted faceted polygons with anti-crack seam strokes
        val path = cache.pathA
        val seamStrokeW = (0.011f * scale).coerceIn(0.65f, 1.05f)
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

            // Same-color thin stroke seals subpixel seams between adjacent low-poly facets
            stroke.color = f.fillColor
            stroke.strokeWidth = seamStrokeW
            canvas.drawPath(path, stroke)

            if (f.edgeWidth > 0f) {
                stroke.color = f.edgeColor
                stroke.strokeWidth = f.edgeWidth
                canvas.drawPath(path, stroke)
            }
        }

        // 4. Dynamic star-burst muzzle flash & reload progress arc (preserved gameplay feedback)
        drawWeaponEffects(canvas, proj, cache, fill, stroke, scale, recoil, reload)

        if (pulse > 0.01f) {
            drawTransitionRimHighlight(canvas, proj, cache, stroke, scale, pulse, pose.isActivatingTransition, activeBlend)
        }

        stroke.strokeCap = strokeCapBackup
        stroke.strokeJoin = strokeJoinBackup
    }

    // -------------------------------------------------------------------------
    // Skeletal Pose & Analytical 2-Bone IK Solver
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
    ) {
        val leanFwd = lean * 0.24f
        val pDrop = pose.pelvisDropMeters
        val pShiftR = pose.pelvisShiftR
        val bankR = pose.bodyRoll // centripetal lean into turns
        val pelvisYaw = pose.pelvisYaw

        val hipZ = 0.88f + bob - pDrop
        val waistZ = 1.07f + bob * 0.98f - pDrop * 0.94f
        val chestZ = 1.38f + bob - pDrop * 0.86f + activeBlend * 0.014f
        val neckZ = 1.49f + bob - pDrop * 0.84f + activeBlend * 0.012f
        val headZ = 1.69f + bob - pDrop * 0.82f + activeBlend * 0.010f

        jPelvis.set(0f, pShiftR, hipZ)
        jWaist.set(leanFwd * 0.35f, pShiftR * 0.85f + bankR * 0.18f, waistZ)
        jChest.set(leanFwd * 0.92f, pShiftR * 0.45f + bankR * 0.46f, chestZ)
        jNeckBase.set(leanFwd * 1.04f, pShiftR * 0.30f + bankR * 0.56f, neckZ)
        // Slight head counter-stabilization keeps explorer gaze level while turning
        jHead.set(leanFwd * 1.12f, pShiftR * 0.22f + bankR * 0.48f, headZ)

        // Pelvis yaw + gentle hip drop toward swinging leg
        val legSpacing = 0.136f + activeBlend * 0.012f
        val sinPY = sin(pelvisYaw)
        val cosPY = cos(pelvisYaw)
        val hipDropR = pose.pelvisRoll * legSpacing
        jLHip.set(sinPY * legSpacing, pShiftR - cosPY * legSpacing, hipZ - 0.032f - hipDropR)
        jRHip.set(-sinPY * legSpacing, pShiftR + cosPY * legSpacing, hipZ - 0.032f + hipDropR)

        // Exact stance/swing ankle positions computed by CharacterAnimator (ground-locked during stance!)
        val lAnkleF = pose.leftFootF
        val rAnkleF = pose.rightFootF
        val lAnkleZ = pose.leftFootZ
        val rAnkleZ = pose.rightFootZ
        jLAnkle.set(lAnkleF, -legSpacing, lAnkleZ)
        jRAnkle.set(rAnkleF, legSpacing, rAnkleZ)

        solveTwoBoneIK(
            jLHip.f, jLHip.r, jLHip.z,
            jLAnkle.f, jLAnkle.r, jLAnkle.z,
            1.0f, -0.06f, 0.12f,
            0.388f, 0.378f,
            jLKnee, jLAnkle,
        )
        solveTwoBoneIK(
            jRHip.f, jRHip.r, jRHip.z,
            jRAnkle.f, jRAnkle.r, jRAnkle.z,
            1.0f, 0.06f, 0.12f,
            0.388f, 0.378f,
            jRKnee, jRAnkle,
        )

        // Shoulders counter-rotated cleanly with torso twist & slight turn bank
        val shHalfW = 0.246f + activeBlend * 0.014f
        val sinT = sin(twist)
        val cosT = cos(twist)
        val shTiltZ = bankR * 0.14f
        jLShoulder.set(jChest.f - sinT * shHalfW, jChest.r - cosT * shHalfW, chestZ - 0.012f + shTiltZ)
        jRShoulder.set(jChest.f + sinT * shHalfW, jChest.r + cosT * shHalfW, chestZ - 0.012f - shTiltZ)

        // Right hand anchored to match ProjectileSystem.fireFromMuzzle with restrained natural carry float
        val rCarryF = pose.rightArmSwing * 0.022f
        val rCarryZ = abs(pose.rightArmSwing) * 0.014f
        val rHandF = 0.34f + activeBlend * 0.03f + rCarryF - recoil * 0.085f - reloadBell * 0.05f
        val rHandR = 0.24f + jChest.r * 0.25f - reloadBell * 0.055f
        val rHandZ = 1.13f + bob - pDrop * 0.78f + rCarryZ - activeBlend * 0.008f + recoil * 0.032f - reloadBell * 0.06f
        jRHand.set(rHandF, rHandR, rHandZ)

        // Natural opposite left arm swing with realistic elbow flexion peak on forward drive
        val lFwdDrive = max(0f, pose.leftArmSwing)
        val lIdleF = jLShoulder.f + pose.leftArmSwing * 0.24f + 0.048f + activeBlend * 0.045f
        val lIdleR = jLShoulder.r - (0.022f + activeBlend * 0.018f) + lFwdDrive * 0.018f
        val lIdleZ = 0.875f + bob - pDrop * 0.72f + lFwdDrive * 0.145f + max(0f, -pose.leftArmSwing) * 0.065f + activeBlend * 0.035f

        val magPull = sin((reload * 2f).coerceIn(0f, 1f) * PI.toFloat()) * 0.045f
        val magWellF = rHandF + 0.16f
        val magWellR = rHandR - 0.05f
        val magWellZ = rHandZ - 0.085f - magPull

        jLHand.set(
            lIdleF + (magWellF - lIdleF) * reloadBell,
            lIdleR + (magWellR - lIdleR) * reloadBell,
            lIdleZ + (magWellZ - lIdleZ) * reloadBell,
        )

        // Coherent elbow pole vectors (gentle rearward bend at idle, forward tuck on reload)
        solveTwoBoneIK(
            jLShoulder.f, jLShoulder.r, jLShoulder.z,
            jLHand.f, jLHand.r, jLHand.z,
            -0.82f + reloadBell * 0.60f, -0.34f + reloadBell * 0.12f, -0.15f,
            0.268f, 0.258f,
            jLElbow, jLHand,
        )
        solveTwoBoneIK(
            jRShoulder.f, jRShoulder.r, jRShoulder.z,
            jRHand.f, jRHand.r, jRHand.z,
            -0.78f, 0.48f, -0.22f,
            0.278f, 0.264f,
            jRElbow, jRHand,
        )

        // Field carbine anchored cleanly to right hand & braced toward right shoulder
        val gunPitch = recoil * 0.09f - reloadBell * 0.22f
        jGunStock.set(rHandF - 0.28f, rHandR - 0.010f, rHandZ + 0.068f - gunPitch * 0.05f)
        jGunRear.set(rHandF - 0.03f, rHandR, rHandZ + 0.052f)
        jGunFront.set(rHandF + 0.36f, rHandR, rHandZ + 0.056f + gunPitch * 0.14f)
        jGunMuzzle.set(rHandF + 0.62f, rHandR, rHandZ + 0.056f + gunPitch * 0.22f)
    }

    /**
     * Exact analytical 2-bone inverse kinematics solver keeping upper and lower segment
     * lengths constant across every stride phase, turn angle, and reload transition.
     */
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
        val minDist = abs(len1 - len2) + 0.012f
        val maxDist = (len1 + len2) * 0.992f
        val d = rawDist.coerceIn(minDist, maxDist)

        dx /= rawDist; dy /= rawDist; dz /= rawDist
        outEnd.set(ax + dx * d, ay + dy * d, az + dz * d)

        // Law of cosines for mid-joint projection along bone axis and perpendicular bend plane
        val along = ((len1 * len1 - len2 * len2 + d * d) / (2f * d)).coerceIn(-len1, len1)
        val perp = sqrt(max(0f, len1 * len1 - along * along))

        // Gram-Schmidt orthogonalize pole vector against bone direction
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
    // Geometry Builders (Connected Stylized Low-Poly Human Volumes)
    // -------------------------------------------------------------------------
    private fun buildLegsAndBoots(pose: CharacterPose) {
        buildLeg(jLHip, jLKnee, jLAnkle, sideSign = -1f, footPitch = pose.leftFootPitch)
        buildLeg(jRHip, jRKnee, jRAnkle, sideSign = 1f, footPitch = pose.rightFootPitch)
    }

    private fun buildLeg(
        hip: Vec3,
        knee: Vec3,
        ankle: Vec3,
        sideSign: Float,
        footPitch: Float,
    ) {
        // Tapered hexagonal upper trouser thigh (hip -> knee)
        emitTaperedPrism(
            hip.f, hip.r, hip.z + 0.03f,
            knee.f, knee.r, knee.z - 0.01f,
            0.106f, 0.102f,
            0.078f, 0.076f,
            6, colOliveMid, 0.94f, edgeNone, 0f, capStart = true, capEnd = true,
        )

        // Small lateral cargo pocket wedge on outer thigh (subtle layered detail)
        val pkF = hip.f + (knee.f - hip.f) * 0.42f
        val pkR = hip.r + (knee.r - hip.r) * 0.42f
        val pkZ = hip.z + (knee.z - hip.z) * 0.42f
        emitOrientedBoxLocal(
            pkF, pkR + sideSign * 0.088f, pkZ,
            0.052f, 0.018f, 0.068f,
            0.044f, 0.016f,
            colOliveDark, 0.95f, edgeSubtle, 0.004f,
        )

        // Lower trouser calf (knee -> boot collar)
        emitTaperedPrism(
            knee.f, knee.r, knee.z + 0.015f,
            ankle.f, ankle.r, ankle.z + 0.05f,
            0.076f, 0.074f,
            0.062f, 0.060f,
            6, colOlive, 0.90f, edgeNone, 0f, capStart = true, capEnd = true,
        )

        // Faceted warm-brown leather knee patch wrapping forward knee joint (zero gap when bent!)
        emitOrientedBoxLocal(
            knee.f + 0.042f, knee.r, knee.z - 0.005f,
            0.038f, 0.062f, 0.058f,
            0.034f, 0.056f,
            colBrown, 0.98f, edgeSubtle, 0.006f,
        )

        // Real ankle pitch (+ = toe-down plantarflexion push-off, - = toe-up dorsiflexion heel-strike)
        val clampedPitch = footPitch.coerceIn(-0.28f, 0.36f)
        val bootBaseZ = max(0f, ankle.z - 0.115f)
        val heelF = ankle.f - 0.082f
        val toeF = ankle.f + 0.155f
        val heelLift = max(0f, clampedPitch * 0.085f)
        val toeLift = max(0f, -clampedPitch * 0.155f)
        val heelSoleZ = bootBaseZ + heelLift
        val toeSlopeDelta = toeLift - heelLift

        // Boot leather ankle cuff collar tilted subtly with calf -> ankle alignment
        val calfF = ankle.f + (knee.f - ankle.f) * 0.14f
        emitTaperedPrism(
            calfF, ankle.r, ankle.z + 0.105f,
            ankle.f, ankle.r, ankle.z - 0.015f + heelLift * 0.4f,
            0.068f, 0.068f,
            0.074f, 0.071f,
            6, colBrownLight, 0.96f, edgeSubtle, 0.004f, capStart = true, capEnd = true,
        )

        // Thick espresso lug sole slab pitching smoothly from heel-strike to toe-off
        emitFrustumBox(
            heelF, toeF,
            ankle.r - 0.076f, ankle.r + 0.076f,
            heelSoleZ, heelSoleZ + 0.042f,
            heelF + 0.006f, toeF - 0.004f,
            ankle.r - 0.074f, ankle.r + 0.074f,
            colBrownDark, 0.84f, edgeCrisp, 0.003f,
            topExtraZ = toeSlopeDelta,
        )

        // Sculpted brown leather boot upper + angled toe wedge
        emitFrustumBox(
            heelF + 0.008f, toeF - 0.008f,
            ankle.r - 0.070f, ankle.r + 0.070f,
            heelSoleZ + 0.040f, ankle.z + 0.005f + heelLift * 0.35f,
            heelF + 0.020f, ankle.f + 0.078f,
            ankle.r - 0.056f, ankle.r + 0.056f,
            colBrown, 0.96f, edgeSubtle, 0.005f,
            topExtraZ = toeSlopeDelta * 0.65f,
        )
    }

    private fun buildTorsoAndLayers(
        twist: Float,
        lean: Float,
        bob: Float,
        activeBlend: Float,
        pose: CharacterPose,
    ) {
        val pelvisZ = jPelvis.z
        val pelvisR = jPelvis.r
        val pelvisYaw = pose.pelvisYaw
        val waistZ = jWaist.z
        val chestZ = jChest.z
        val chestR = jChest.r
        val clothLagF = pose.clothLagF
        val clothLagR = pose.clothLagR

        // 1. Pelvis / lower tunic base (connects shifted hips cleanly to waist)
        emitTwistedFrustum(
            0f, pelvisZ - 0.08f, 0.125f, 0.172f, pelvisYaw,
            jWaist.f, waistZ + 0.01f, 0.122f, 0.180f, twist * 0.45f,
            colOliveDark, 0.91f, edgeNone, 0f,
            centerR0 = pelvisR, centerR1 = jWaist.r,
        )

        // 2. Layered split desert tunic skirt / coattails (stride flare + delayed cloth lag)
        val flapFlareL = 0.012f + max(0f, -pose.leftLegSwing) * 0.040f
        val flapFlareR = 0.012f + max(0f, -pose.rightLegSwing) * 0.040f
        val flapFrontL = 0.015f + max(0f, pose.leftLegSwing) * 0.052f
        val flapFrontR = 0.015f + max(0f, pose.rightLegSwing) * 0.052f
        val hemZ = pelvisZ - 0.115f
        val hemTopZ = pelvisZ + 0.045f
        // Front left & right layered hem panels (dark olive with warm sandstone lower border)
        emitFabricFlap(
            0.126f, pelvisR - 0.02f, hemTopZ,
            0.126f, pelvisR - 0.174f, hemTopZ,
            0.130f + flapFrontL + clothLagF * 0.4f, pelvisR - 0.186f + clothLagR * 0.4f, hemZ,
            0.130f + flapFrontL * 0.7f + clothLagF * 0.4f, pelvisR - 0.024f + clothLagR * 0.4f, hemZ,
            colOlive, colSandstoneTrim, 0.95f,
        )
        emitFabricFlap(
            0.126f, pelvisR + 0.174f, hemTopZ,
            0.126f, pelvisR + 0.02f, hemTopZ,
            0.130f + flapFrontR * 0.7f + clothLagF * 0.4f, pelvisR + 0.024f + clothLagR * 0.4f, hemZ,
            0.130f + flapFrontR + clothLagF * 0.4f, pelvisR + 0.186f + clothLagR * 0.4f, hemZ,
            colOlive, colSandstoneTrim, 0.95f,
        )
        // Rear tailored coattail panel
        emitFabricFlap(
            -0.124f, pelvisR - 0.174f, hemTopZ,
            -0.124f, pelvisR + 0.174f, hemTopZ,
            -0.134f - max(flapFlareL, flapFlareR) + clothLagF * 0.55f, pelvisR + 0.186f + clothLagR * 0.55f, hemZ - 0.010f,
            -0.134f - max(flapFlareL, flapFlareR) + clothLagF * 0.55f, pelvisR - 0.186f + clothLagR * 0.55f, hemZ - 0.010f,
            colOliveDark, colSandstoneTrim, 0.88f,
        )

        // 3. Main athletic tapered torso (dark olive field tunic)
        val chestHalfR = 0.236f + activeBlend * 0.012f
        val chestHalfF = 0.146f
        emitTwistedFrustum(
            jWaist.f, waistZ - 0.01f, 0.122f, 0.184f, twist * 0.45f,
            jChest.f, chestZ + 0.09f, chestHalfF, chestHalfR, twist,
            colOlive, 0.98f, edgeNone, 0f,
            centerR0 = jWaist.r, centerR1 = chestR,
        )

        // 4. Warm brown utility belt + brass front buckle + hip satchel & muted teal cloth tab
        emitTwistedFrustum(
            jPelvis.f + 0.01f, pelvisZ + 0.035f, 0.138f, 0.196f, pelvisYaw * 0.65f,
            jPelvis.f + 0.018f, pelvisZ + 0.115f, 0.136f, 0.194f, pelvisYaw * 0.35f + twist * 0.25f,
            colBrownDark, 0.96f, edgeSubtle, 0.006f,
            centerR0 = pelvisR, centerR1 = pelvisR * 0.94f + jWaist.r * 0.06f,
        )
        // Small front brass buckle
        emitOrientedBoxLocal(
            jPelvis.f + 0.148f, pelvisR, pelvisZ + 0.075f,
            0.016f, 0.038f, 0.030f,
            0.015f, 0.034f,
            colBrass, 1.04f, edgeSubtle, 0.012f,
        )
        // Right-side leather hip satchel pouch
        emitOrientedBoxLocal(
            jPelvis.f - 0.01f, pelvisR + 0.212f, pelvisZ + 0.02f,
            0.068f, 0.042f, 0.076f,
            0.064f, 0.038f,
            colBrown, 0.97f, edgeSubtle, 0.009f,
        )
        emitOrientedBoxLocal(
            jPelvis.f - 0.01f, pelvisR + 0.255f, pelvisZ + 0.052f,
            0.022f, 0.008f, 0.016f,
            0.020f, 0.007f,
            colBrass, 1.05f, edgeNone, 0.014f,
        )
        // Left-side muted teal explorer sash-tab with subtle delayed cloth swing
        val tabSwing = pose.scarfFlutter * 0.24f + pose.leftLegSwing * 0.045f
        emitDoubleQuad(
            jPelvis.f + 0.05f, pelvisR - 0.205f, pelvisZ + 0.055f,
            jPelvis.f - 0.04f, pelvisR - 0.205f, pelvisZ + 0.055f,
            jPelvis.f - 0.055f - tabSwing + clothLagF * 0.65f, pelvisR - 0.228f + clothLagR * 0.65f, pelvisZ - 0.145f,
            jPelvis.f + 0.038f - tabSwing * 0.7f + clothLagF * 0.55f, pelvisR - 0.224f + clothLagR * 0.55f, pelvisZ - 0.135f,
            colTeal, 0.98f, edgeSubtle, 0.010f,
        )

        // 5. Layered warm sandstone desert shoulder mantle / short asymmetric poncho-shawl
        val mTopZ = chestZ + 0.105f
        val mMidZ = chestZ - 0.032f
        val mFrontTipZ = chestZ - 0.165f
        val sinT = sin(twist)
        val cosT = cos(twist)

        // Helper shifts point from un-twisted torso frame by twist & lateral chest shift
        fun rotF(f: Float, r: Float): Float = jChest.f + f * cosT + r * sinT
        fun rotR(f: Float, r: Float): Float = chestR - f * sinT + r * cosT

        // Mantle collar base wrap
        emitTwistedFrustum(
            jChest.f, chestZ + 0.03f, chestHalfF + 0.016f, chestHalfR + 0.018f, twist,
            jNeckBase.f, mTopZ + 0.01f, 0.120f, 0.148f, twist * 0.9f,
            colSandstone, 1.00f, edgeSubtle, 0.007f,
            centerR0 = chestR, centerR1 = jNeckBase.r,
        )

        // Sculpted symmetric V-pointed front mantle drape with muted-teal border trim
        emitFabricFlap(
            rotF(0.144f, -0.228f), rotR(0.144f, -0.228f), chestZ + 0.055f,
            rotF(0.156f, 0.0f), rotR(0.156f, 0.0f), chestZ + 0.055f,
            rotF(0.176f, 0.0f), rotR(0.176f, 0.0f), mFrontTipZ - 0.015f,
            rotF(0.168f, -0.236f), rotR(0.168f, -0.236f), mMidZ - 0.045f,
            colSandstone, colTeal, 0.99f,
        )
        emitFabricFlap(
            rotF(0.156f, 0.0f), rotR(0.156f, 0.0f), chestZ + 0.055f,
            rotF(0.144f, 0.228f), rotR(0.144f, 0.228f), chestZ + 0.055f,
            rotF(0.168f, 0.236f), rotR(0.168f, 0.236f), mMidZ - 0.045f,
            rotF(0.176f, 0.0f), rotR(0.176f, 0.0f), mFrontTipZ - 0.015f,
            colSandstone, colTeal, 0.99f,
        )

        // Rear shorter shoulder mantle (tucks cleanly above the leather backpack!)
        emitFabricFlap(
            rotF(-0.146f, -0.226f), rotR(-0.146f, -0.226f), chestZ + 0.058f,
            rotF(-0.146f, 0.226f), rotR(-0.146f, 0.226f), chestZ + 0.058f,
            rotF(-0.166f, 0.205f), rotR(-0.166f, 0.205f), chestZ - 0.042f,
            rotF(-0.166f, -0.205f), rotR(-0.166f, -0.205f), chestZ - 0.042f,
            colSandstone, colSandstoneTrim, 0.94f,
        )

        // Left & right draped shoulder mantle caps wrapping smoothly with subtle delayed cloth lag
        val lFlapSwing = pose.leftArmSwing * 0.028f + clothLagF * 0.45f
        val rFlapSwing = pose.rightArmSwing * 0.016f + clothLagF * 0.35f
        emitDoubleQuad(
            rotF(0.132f, -0.170f), rotR(0.132f, -0.170f), chestZ + 0.095f,
            rotF(-0.126f, -0.170f), rotR(-0.126f, -0.170f), chestZ + 0.095f,
            rotF(-0.122f + lFlapSwing, -0.296f), rotR(-0.122f + lFlapSwing, -0.296f) + clothLagR * 0.35f, chestZ - 0.036f,
            rotF(0.130f + lFlapSwing, -0.296f), rotR(0.130f + lFlapSwing, -0.296f) + clothLagR * 0.35f, chestZ - 0.036f,
            colSandstone, 1.00f, edgeSubtle, 0.008f,
        )
        emitDoubleQuad(
            rotF(-0.126f, 0.170f), rotR(-0.126f, 0.170f), chestZ + 0.095f,
            rotF(0.132f, 0.170f), rotR(0.132f, 0.170f), chestZ + 0.095f,
            rotF(0.130f + rFlapSwing, 0.296f), rotR(0.130f + rFlapSwing, 0.296f) + clothLagR * 0.35f, chestZ - 0.036f,
            rotF(-0.122f + rFlapSwing, 0.296f), rotR(-0.122f + rFlapSwing, 0.296f) + clothLagR * 0.35f, chestZ - 0.036f,
            colSandstone, 1.00f, edgeSubtle, 0.008f,
        )

        // 6. Warm brown leather backpack harness straps across chest + brass slider buckles
        for (side in -1..1 step 2) {
            val sr = side * 0.126f
            // Upper strap hugging over shoulder top toward pack (t along -fwd -> u=up, v=right)
            emitTaperedPrism(
                rotF(0.145f, sr), rotR(0.145f, sr), chestZ + 0.088f,
                rotF(-0.155f, sr * 0.96f), rotR(-0.155f, sr * 0.96f), chestZ + 0.082f,
                0.028f, 0.011f,
                0.028f, 0.011f,
                4, colBrownLight, 0.99f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
            )
            // Front descending strap over sandstone mantle down toward belt
            emitTaperedPrism(
                rotF(0.168f, sr), rotR(0.168f, sr), chestZ + 0.072f,
                rotF(0.148f, sr * 0.92f), rotR(0.148f, sr * 0.92f), pelvisZ + 0.10f,
                0.015f, 0.026f,
                0.015f, 0.026f,
                4, colBrown, 0.98f, edgeSubtle, 0.011f, capStart = false, capEnd = false,
            )
            // Small brass slider buckle on front strap
            emitOrientedBoxLocal(
                rotF(0.186f, sr), rotR(0.186f, sr), chestZ - 0.04f,
                0.010f, 0.028f, 0.022f,
                0.009f, 0.026f,
                colBrass, 1.05f, edgeNone, 0.015f,
            )
        }
        // Cross sternum cinch strap (thin warm brown leather)
        emitTaperedPrism(
            rotF(0.182f, -0.125f), rotR(0.182f, -0.125f), chestZ - 0.038f,
            rotF(0.182f, 0.125f), rotR(0.182f, 0.125f), chestZ - 0.038f,
            0.012f, 0.014f,
            0.012f, 0.014f,
            4, colBrownDark, 0.98f, edgeNone, 0.014f, capStart = false, capEnd = false,
        )

        // 7. Muted teal draped neck cowl / scarf + fluttering 2-segment cloth tail
        emitTwistedFrustum(
            jNeckBase.f, chestZ + 0.078f, 0.118f, 0.144f, twist * 0.8f,
            jNeckBase.f + 0.008f, jNeckBase.z + 0.056f, 0.104f, 0.126f, twist * 0.6f,
            colTeal, 1.02f, edgeSubtle, 0.010f,
            centerR0 = chestR, centerR1 = jNeckBase.r,
        )
        // Secondary sunlit front fold on scarf
        emitTwistedFrustum(
            jNeckBase.f + 0.016f, chestZ + 0.092f, 0.108f, 0.130f, twist * 0.7f,
            jNeckBase.f + 0.018f, jNeckBase.z + 0.030f, 0.104f, 0.122f, twist * 0.6f,
            colTealLight, 1.02f, edgeNone, 0.012f,
            centerR0 = chestR, centerR1 = jNeckBase.r,
        )

        // Dynamic scarf tail trailing behind collar using spring-damped scarfLag & traveling flutter
        val lagLocalF = pose.scarfLagX * fwdX + pose.scarfLagY * fwdY
        val lagLocalR = pose.scarfLagX * rightX + pose.scarfLagY * rightY
        val sF0 = rotF(-0.115f, -0.055f)
        val sR0 = rotR(-0.115f, -0.055f)
        val sZ0 = jNeckBase.z + 0.015f
        val sF1 = sF0 - 0.14f + lagLocalF * 0.36f
        val sR1 = sR0 - 0.03f + lagLocalR * 0.36f + pose.scarfFlutter * 0.28f
        val sZ1 = sZ0 - 0.12f + abs(pose.scarfFlutter) * 0.08f
        val sF2 = sF1 - 0.14f + lagLocalF * 0.38f
        val sR2 = sR1 - 0.02f + lagLocalR * 0.38f + pose.scarfFlutter * 0.56f
        val sZ2 = sZ1 - 0.14f + pose.scarfFlutter * 0.14f

        emitDoubleQuad(
            sF0, sR0 - 0.038f, sZ0,
            sF0, sR0 + 0.038f, sZ0,
            sF1, sR1 + 0.048f, sZ1,
            sF1, sR1 - 0.048f, sZ1,
            colTeal, 1.00f, edgeSubtle, 0.008f,
        )
        emitDoubleQuad(
            sF1, sR1 - 0.048f, sZ1,
            sF1, sR1 + 0.048f, sZ1,
            sF2, sR2 + 0.034f, sZ2,
            sF2, sR2 - 0.034f, sZ2,
            colTealDeep, 0.96f, edgeSubtle, 0.008f,
        )

        // Subtle neck skin column rising into sculpted head
        emitTaperedPrism(
            jNeckBase.f, jNeckBase.r, jNeckBase.z + 0.01f,
            jHead.f - 0.01f, jHead.r, jHead.z - 0.08f,
            0.068f, 0.066f,
            0.062f, 0.060f,
            6, colSkin, 0.88f, edgeNone, 0f, capStart = false, capEnd = true,
        )
    }

    private fun buildBackpack(twist: Float, lean: Float, bob: Float, pose: CharacterPose) {
        val bounce = pose.backpackBounce
        val pDrop = pose.pelvisDropMeters
        val leanFwd = lean * 0.24f
        val swayR = jChest.r + pose.backpackSwayR
        val swayTopR = swayR + pose.backpackRoll * 0.18f
        val baseF = -0.140f + leanFwd * 0.55f + pose.backpackLagF
        val packBackF = baseF - 0.195f
        val packBotZ = 0.990f + bob - pDrop * 0.88f + bounce * 0.85f
        val packTopZ = 1.400f + bob - pDrop * 0.84f + bounce

        // Main chamfered warm-brown leather expedition pack (connected tightly against upper back)
        emitFrustumBox(
            packBackF, baseF,
            swayR - 0.195f, swayR + 0.195f,
            packBotZ, packTopZ,
            packBackF + 0.022f, baseF,
            swayTopR - 0.178f, swayTopR + 0.178f,
            colBrown, 0.96f, edgeSubtle, 0.002f,
        )

        // Slightly overhanging angled leather top storm flap
        emitFrustumBox(
            packBackF - 0.016f, baseF + 0.010f,
            swayTopR - 0.204f, swayTopR + 0.204f,
            packTopZ - 0.115f, packTopZ + 0.018f,
            packBackF + 0.010f, baseF + 0.010f,
            swayTopR - 0.184f, swayTopR + 0.184f,
            colBrownLight, 1.00f, edgeSubtle, 0.005f,
        )

        // Lower rear leather utility pocket
        emitFrustumBox(
            packBackF - 0.056f, packBackF + 0.004f,
            swayR - 0.132f, swayR + 0.132f,
            packBotZ + 0.035f, packBotZ + 0.195f,
            packBackF - 0.046f, packBackF + 0.004f,
            swayR - 0.122f, swayR + 0.122f,
            colBrownLight, 0.97f, edgeSubtle, 0.006f,
        )

        // Twin vertical espresso leather cinch straps + brass buckles
        for (side in -1..1 step 2) {
            val sr = side * 0.105f
            emitFrustumBox(
                packBackF - 0.064f, packBackF - 0.010f,
                swayR + sr - 0.022f, swayR + sr + 0.022f,
                packBotZ + 0.025f, packTopZ + 0.012f,
                packBackF - 0.026f, packBackF + 0.008f,
                swayTopR + sr - 0.022f, swayTopR + sr + 0.022f,
                colBrownDark, 0.96f, edgeNone, 0.008f,
            )
            // Small brass cinch buckle
            emitOrientedBoxLocal(
                packBackF - 0.036f, swayTopR + sr, packTopZ - 0.112f,
                0.012f, 0.028f, 0.024f,
                0.010f, 0.025f,
                colBrass, 1.05f, edgeNone, 0.011f,
            )
        }

        // Compact dark-olive rolled bedroll strapped horizontally across top of pack
        val rollZ = packTopZ + 0.068f
        val rollF = packBackF + 0.095f
        emitTaperedPrism(
            rollF, swayTopR - 0.215f, rollZ,
            rollF, swayTopR + 0.215f, rollZ,
            0.072f, 0.068f,
            0.072f, 0.068f,
            8, colOliveMid, 0.98f, edgeSubtle, 0.005f, capStart = true, capEnd = true,
        )
        // Twin warm-brown tie bands securing the bedroll
        for (side in -1..1 step 2) {
            val rr = side * 0.125f
            emitTaperedPrism(
                rollF, swayTopR + rr - 0.016f, rollZ,
                rollF, swayTopR + rr + 0.016f, rollZ,
                0.077f, 0.073f,
                0.077f, 0.073f,
                8, colBrownDark, 0.96f, edgeNone, 0.008f, capStart = false, capEnd = false,
            )
        }

        // Muted-teal enamel field canteen strapped to the pack's right flank (asymmetric color accent!)
        val canR = swayR + 0.236f
        val canF = packBackF + 0.115f
        emitTaperedPrism(
            canF, canR, packBotZ + 0.07f,
            canF, canR, packBotZ + 0.245f,
            0.048f, 0.044f,
            0.048f, 0.044f,
            6, colTealLight, 1.00f, edgeSubtle, 0.006f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            canF, canR, packBotZ + 0.245f,
            canF, canR, packBotZ + 0.278f,
            0.022f, 0.022f,
            0.020f, 0.020f,
            6, colBrass, 1.04f, edgeNone, 0.009f, capStart = false, capEnd = true,
        )

        // Short brass-tipped explorer surveyor rod tucked on left flank (clean vertical silhouette accent)
        emitTaperedPrism(
            packBackF + 0.06f, swayR - 0.206f, packBotZ + 0.18f,
            packBackF + 0.01f, swayTopR - 0.214f, packTopZ + 0.34f,
            0.013f, 0.013f,
            0.009f, 0.009f,
            4, colBrownDark, 0.95f, edgeNone, 0.005f, capStart = true, capEnd = true,
        )
        emitOrientedBoxLocal(
            packBackF + 0.008f, swayTopR - 0.214f, packTopZ + 0.352f,
            0.016f, 0.016f, 0.022f,
            0.012f, 0.012f,
            colBrass, 1.06f, edgeNone, 0.008f,
        )
        @Suppress("UNUSED_EXPRESSION")
        twist
    }

    private fun buildArmsAndHands(reloadBell: Float) {
        buildArm(jLShoulder, jLElbow, jLHand, sideSign = -1f, isLeft = true, reloadBell = reloadBell)
        buildArm(jRShoulder, jRElbow, jRHand, sideSign = 1f, isLeft = false, reloadBell = reloadBell)
    }

    private fun buildArm(
        shoulder: Vec3,
        elbow: Vec3,
        hand: Vec3,
        sideSign: Float,
        isLeft: Boolean,
        reloadBell: Float,
    ) {
        // 1. Coherent faceted deltoid/shoulder socket cap bridging torso side directly to upper arm
        val dirF = elbow.f - shoulder.f
        val dirR = elbow.r - shoulder.r
        val dirZ = elbow.z - shoulder.z
        val dLen = sqrt(dirF * dirF + dirR * dirR + dirZ * dirZ).coerceAtLeast(1e-4f)
        val uf = dirF / dLen; val ur = dirR / dLen; val uz = dirZ / dLen

        emitTaperedPrism(
            shoulder.f - uf * 0.02f, shoulder.r - sideSign * 0.048f, shoulder.z + 0.032f,
            shoulder.f + uf * 0.075f, shoulder.r + ur * 0.075f, shoulder.z + uz * 0.075f,
            0.072f, 0.068f,
            0.076f, 0.072f,
            6, colOlive, 0.96f, edgeNone, 0f, capStart = true, capEnd = true,
        )

        // 2. Tapered dark-olive upper sleeve (shoulder -> elbow)
        emitTaperedPrism(
            shoulder.f, shoulder.r, shoulder.z,
            elbow.f, elbow.r, elbow.z,
            0.073f, 0.070f,
            0.060f, 0.058f,
            6, colOlive, 0.95f, edgeNone, 0f, capStart = true, capEnd = true,
        )

        // 3. Rolled sandstone sleeve cuff collar seamlessly covering the elbow hinge
        val fDirF = hand.f - elbow.f
        val fDirR = hand.r - elbow.r
        val fDirZ = hand.z - elbow.z
        val fLen = sqrt(fDirF * fDirF + fDirR * fDirR + fDirZ * fDirZ).coerceAtLeast(1e-4f)
        val ff = fDirF / fLen; val fr = fDirR / fLen; val fz = fDirZ / fLen

        val cuF = uf + ff; val cuR = ur + fr; val cuZ = uz + fz
        val cuLen = sqrt(cuF * cuF + cuR * cuR + cuZ * cuZ).coerceAtLeast(1e-4f)
        val cf = cuF / cuLen; val cr = cuR / cuLen; val cz = cuZ / cuLen
        emitTaperedPrism(
            elbow.f - cf * 0.030f, elbow.r - cr * 0.030f, elbow.z - cz * 0.030f,
            elbow.f + cf * 0.032f, elbow.r + cr * 0.032f, elbow.z + cz * 0.032f,
            0.064f, 0.062f,
            0.066f, 0.064f,
            6, colSandstoneLight, 0.99f, edgeSubtle, 0.004f, capStart = true, capEnd = true,
        )

        // 4. Tapered warm-skin forearm (rolled cuff -> leather wrist bracer)
        val bracerStartF = elbow.f + ff * (fLen * 0.60f)
        val bracerStartR = elbow.r + fr * (fLen * 0.60f)
        val bracerStartZ = elbow.z + fz * (fLen * 0.60f)
        emitTaperedPrism(
            elbow.f, elbow.r, elbow.z,
            bracerStartF, bracerStartR, bracerStartZ,
            0.054f, 0.052f,
            0.047f, 0.046f,
            6, colSkin, 0.98f, edgeNone, 0f, capStart = true, capEnd = true,
        )

        // 5. Warm brown leather wrist bracer / cuff guard + subtle muted-teal compass dial on left wrist
        emitTaperedPrism(
            bracerStartF, bracerStartR, bracerStartZ,
            hand.f - ff * 0.015f, hand.r - fr * 0.015f, hand.z - fz * 0.015f,
            0.051f, 0.049f,
            0.049f, 0.047f,
            6, colBrownLight, 0.98f, edgeSubtle, 0.004f, capStart = true, capEnd = true,
        )
        if (isLeft && reloadBell < 0.25f) {
            emitOrientedBoxLocal(
                bracerStartF + ff * 0.04f, bracerStartR + fr * 0.04f - 0.042f, bracerStartZ + fz * 0.04f + 0.024f,
                0.018f, 0.018f, 0.016f,
                0.016f, 0.016f,
                colTealLight, 1.04f, edgeNone, 0.010f,
            )
        }

        // 6. Sculpted faceted leather glove hand (palm + finger wedge, never a cartoon circle!)
        emitTaperedPrism(
            hand.f - ff * 0.015f, hand.r - fr * 0.015f, hand.z - fz * 0.015f,
            hand.f + ff * 0.072f, hand.r + fr * 0.072f, hand.z + fz * 0.072f,
            0.048f, 0.042f,
            0.042f, 0.032f,
            6, colBrownDark, 0.96f, edgeSubtle, 0.005f, capStart = true, capEnd = true,
        )
    }

    private fun buildHeadAndExplorerCap(
        lean: Float,
        bob: Float,
        activeBlend: Float,
        pose: CharacterPose,
    ) {
        val hf = jHead.f
        val hr = jHead.r
        val hz = jHead.z
        val leanTilt = lean * 0.04f

        // 1. Sculpted 8-sided low-poly human head (slightly enlarged ~8% for clear heroic readability)
        // Chin / jaw tier
        emitOctaRingFrustum(
            hf + 0.015f, hz - 0.150f, 0.096f, 0.088f,
            hf + 0.008f, hz - 0.042f, 0.135f, 0.128f,
            colSkin, 0.95f, capBottom = true, capTop = false,
            centerR = hr,
        )
        // Cheek / brow tier
        emitOctaRingFrustum(
            hf + 0.008f, hz - 0.042f, 0.135f, 0.128f,
            hf + leanTilt, hz + 0.094f, 0.138f, 0.134f,
            colSkin, 1.00f, capBottom = false, capTop = true,
            centerR = hr,
        )

        // Small low-poly nose wedge projecting forward along facing direction (reads superbly in 3/4 view!)
        emitFrustumBox(
            hf + 0.120f, hf + 0.166f,
            hr - 0.022f, hr + 0.022f,
            hz - 0.056f, hz + 0.012f,
            hf + 0.124f, hf + 0.148f,
            hr - 0.014f, hr + 0.014f,
            colSkin, 1.02f, edgeSubtle, 0.010f,
        )

        // Restrained brow shadow strip & tiny focused dark-slate eyes
        emitOrientedBoxLocal(
            hf + 0.132f, hr - 0.050f, hz + 0.016f,
            0.010f, 0.022f, 0.012f,
            0.010f, 0.020f,
            colSlateEye, 0.95f, edgeNone, 0.012f,
        )
        emitOrientedBoxLocal(
            hf + 0.132f, hr + 0.050f, hz + 0.016f,
            0.010f, 0.022f, 0.012f,
            0.010f, 0.020f,
            colSlateEye, 0.95f, edgeNone, 0.012f,
        )

        // Neat cropped dark-brown explorer hair wrapping back & temples (leaves warm jawline clear!)
        emitFrustumBox(
            hf - 0.146f, hf + 0.014f,
            hr - 0.140f, hr + 0.140f,
            hz - 0.048f, hz + 0.078f,
            hf - 0.142f, hf + 0.020f,
            hr - 0.142f, hr + 0.142f,
            colHair, 0.93f, edgeNone, 0.003f,
        )

        // 2. Original Stylized Desert Explorer Field Cap (olive crown + teal band + flush goggles + crisp short visor + sun-flap)
        val brimZ = hz + 0.080f
        // Muted teal cloth hatband wrapping cleanly around crown base
        emitOctaRingFrustum(
            hf + leanTilt - 0.006f, brimZ - 0.004f, 0.156f, 0.150f,
            hf + leanTilt - 0.004f, brimZ + 0.058f, 0.154f, 0.148f,
            colTeal, 1.01f, capBottom = true, capTop = false,
            centerR = hr,
        )
        // Lower dark-olive faceted crown tier
        emitOctaRingFrustum(
            hf + leanTilt - 0.004f, brimZ + 0.056f, 0.154f, 0.148f,
            hf + leanTilt - 0.008f, brimZ + 0.138f, 0.130f, 0.122f,
            colOlive, 1.00f, capBottom = false, capTop = false,
            centerR = hr,
        )
        // Upper gently creased cap crown peak
        emitOctaRingFrustum(
            hf + leanTilt - 0.008f, brimZ + 0.136f, 0.130f, 0.122f,
            hf + leanTilt - 0.012f, brimZ + 0.178f, 0.074f, 0.064f,
            colOliveMid, 1.03f, capBottom = false, capTop = true,
            centerR = hr,
        )

        // Short crisp front sun-visor brim (angled gently so eyes, nose & face stay clearly readable at 35° pitch)
        emitDoubleQuad(
            hf + leanTilt + 0.118f, hr - 0.142f, brimZ + 0.006f,
            hf + leanTilt + 0.118f, hr + 0.142f, brimZ + 0.006f,
            hf + leanTilt + 0.214f, hr + 0.102f, brimZ - 0.014f,
            hf + leanTilt + 0.214f, hr - 0.102f, brimZ - 0.014f,
            colOliveDark, 0.99f, edgeCrisp, 0.008f,
        )
        // Subtle warm-brown leather rim trim along front lip of brim
        emitDoubleQuad(
            hf + leanTilt + 0.202f, hr - 0.108f, brimZ - 0.011f,
            hf + leanTilt + 0.202f, hr + 0.108f, brimZ - 0.011f,
            hf + leanTilt + 0.222f, hr + 0.098f, brimZ - 0.017f,
            hf + leanTilt + 0.222f, hr - 0.098f, brimZ - 0.017f,
            colBrown, 0.99f, edgeNone, 0.010f,
        )

        // Short layered warm-sandstone rear desert sun-flap (drapes lightly with scarf flutter & cloth lag)
        val flapSway = pose.scarfFlutter * 0.12f + pose.clothLagR * 0.50f
        val flapBack = pose.clothLagF * 0.35f
        emitDoubleQuad(
            hf + leanTilt - 0.140f, hr - 0.132f, brimZ + 0.002f,
            hf + leanTilt - 0.140f, hr + 0.132f, brimZ + 0.002f,
            hf + leanTilt - 0.194f + flapBack, hr + 0.152f + flapSway, brimZ - 0.168f,
            hf + leanTilt - 0.194f + flapBack, hr - 0.152f + flapSway, brimZ - 0.168f,
            colSandstoneFlap, 0.96f, edgeSubtle, 0.004f,
        )

        // Flush warm-brown leather-rimmed explorer goggles seated snugly on the front hatband
        val gF = hf + leanTilt + 0.144f
        val gZ = brimZ + 0.034f
        for (side in -1..1 step 2) {
            val gr = hr + side * 0.056f
            emitOrientedBoxLocal(
                gF, gr, gZ,
                0.014f, 0.042f, 0.026f,
                0.012f, 0.038f,
                colBrown, 1.00f, edgeSubtle, 0.011f,
            )
            emitOrientedBoxLocal(
                gF + 0.012f, gr, gZ,
                0.006f, 0.032f, 0.018f,
                0.005f, 0.029f,
                colTealLight, 1.08f, edgeNone, 0.014f,
            )
        }
        // Brass nose bridge linking the goggle cups
        emitOrientedBoxLocal(
            gF + 0.008f, hr, gZ + 0.004f,
            0.008f, 0.018f, 0.008f,
            0.007f, 0.016f,
            colBrass, 1.05f, edgeNone, 0.013f,
        )
        // Unused param check
        @Suppress("UNUSED_EXPRESSION")
        bob; @Suppress("UNUSED_EXPRESSION")
        activeBlend
    }

    private fun buildFieldCarbine(recoil: Float, reloadProgress: Float) {
        // Cohesive desert-explorer field carbine: carved warm-brown wood stock/fore-end,
        // matte gunmetal-slate receiver & barrel, brass barrel bands, and muted-teal lens optic
        val magDrop = if (reloadProgress > 0f) sin(reloadProgress * PI.toFloat()) * 0.14f else 0f

        // 1. Carved warm-brown wood buttstock (t along +fwd -> u=up, v=right, so raR=vertical height, raF=width)
        emitTaperedPrism(
            jGunStock.f, jGunStock.r, jGunStock.z - 0.02f,
            jGunRear.f, jGunRear.r, jGunRear.z,
            0.024f, 0.050f,
            0.024f, 0.032f,
            4, colBrownLight, 0.99f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
        )
        // Buttpad cap
        emitOrientedBoxLocal(
            jGunStock.f - 0.01f, jGunStock.r, jGunStock.z - 0.02f,
            0.012f, 0.024f, 0.048f,
            0.010f, 0.022f,
            colBrownDark, 0.92f, edgeNone, 0.010f,
        )

        // 2. Pistol grip seated snugly inside right glove
        emitTaperedPrism(
            jGunRear.f + 0.02f, jGunRear.r, jGunRear.z - 0.02f,
            jRHand.f, jRHand.r, jRHand.z - 0.035f,
            0.026f, 0.020f,
            0.022f, 0.018f,
            4, colBrownDark, 0.96f, edgeNone, 0.008f, capStart = false, capEnd = true,
        )

        // 3. Matte slate main receiver
        val recMidF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.48f
        val recMidR = jGunRear.r + (jGunFront.r - jGunRear.r) * 0.48f
        val recMidZ = jGunRear.z + (jGunFront.z - jGunRear.z) * 0.48f
        emitTaperedPrism(
            jGunRear.f, jGunRear.r, jGunRear.z,
            recMidF, recMidR, recMidZ,
            0.026f, 0.040f,
            0.026f, 0.038f,
            4, colGunMetal, 1.00f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
        )

        // 4. Warm-brown wood fore-end handguard + brass barrel band
        emitTaperedPrism(
            recMidF, recMidR, recMidZ,
            jGunFront.f, jGunFront.r, jGunFront.z,
            0.024f, 0.033f,
            0.021f, 0.027f,
            4, colBrown, 0.99f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            jGunFront.f - 0.035f, jGunFront.r, jGunFront.z,
            jGunFront.f + 0.005f, jGunFront.r, jGunFront.z,
            0.025f, 0.033f,
            0.025f, 0.033f,
            4, colBrass, 1.04f, edgeNone, 0.013f, capStart = false, capEnd = true,
        )

        // 5. Detachable faceted magazine (drops cleanly during reload)
        val magBaseF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.42f
        val magBaseR = jGunRear.r
        val magBaseZ = jGunRear.z - 0.03f - magDrop
        emitTaperedPrism(
            magBaseF, magBaseR, magBaseZ,
            magBaseF + 0.025f, magBaseR, magBaseZ - 0.125f,
            0.028f, 0.018f,
            0.026f, 0.016f,
            4, colGunMetalDark, 0.96f, edgeSubtle, 0.009f, capStart = true, capEnd = true,
        )

        // 6. Compact brass/slate optic with muted teal lens glint
        val optF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.28f
        val optZ = jGunRear.z + 0.056f
        emitOrientedBoxLocal(
            optF, jGunRear.r, optZ,
            0.048f, 0.024f, 0.026f,
            0.042f, 0.022f,
            colGunMetalLight, 1.00f, edgeSubtle, 0.014f,
        )
        emitOrientedBoxLocal(
            optF + 0.044f, jGunRear.r, optZ,
            0.008f, 0.016f, 0.016f,
            0.007f, 0.014f,
            colTealLight, 1.10f, edgeNone, 0.016f,
        )

        // 7. Slender faceted barrel & muzzle brake
        emitTaperedPrism(
            jGunFront.f, jGunFront.r, jGunFront.z,
            jGunMuzzle.f, jGunMuzzle.r, jGunMuzzle.z,
            0.018f, 0.018f,
            0.016f, 0.016f,
            6, colGunMetalLight, 1.01f, edgeNone, 0.011f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            jGunMuzzle.f - 0.04f, jGunMuzzle.r, jGunMuzzle.z,
            jGunMuzzle.f + 0.01f, jGunMuzzle.r, jGunMuzzle.z,
            0.025f, 0.025f,
            0.025f, 0.025f,
            6, colGunMetalDark, 0.98f, edgeNone, 0.012f, capStart = true, capEnd = true,
        )
        @Suppress("UNUSED_EXPRESSION")
        recoil
    }

    // -------------------------------------------------------------------------
    // Occluded Silhouette, Muzzle Flash, Reload Arc & Transition Effects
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
        stroke.strokeWidth = 0.16f * scale
        canvas.drawLine(sSilL.x, sSilL.y, sSilR.x, sSilR.y, stroke)
        projJointScreen(jRHip, sSilL)
        projJointScreen(jRAnkle, sSilR)
        canvas.drawLine(sSilL.x, sSilL.y, sSilR.x, sSilR.y, stroke)

        projJointScreen(jPelvis, sHipCenter)
        projJointScreen(jChest, sShoulderCenter)
        stroke.strokeWidth = 0.44f * scale
        canvas.drawLine(sHipCenter.x, sHipCenter.y, sShoulderCenter.x, sShoulderCenter.y, stroke)

        projJointScreen(jHead, sHeadTop)
        cache.rectA.set(
            sHeadTop.x - 0.18f * scale,
            sHeadTop.y - 0.24f * scale,
            sHeadTop.x + 0.18f * scale,
            sHeadTop.y + 0.14f * scale,
        )
        canvas.drawRoundRect(cache.rectA, 0.09f * scale, 0.09f * scale, fill)
        // Small hint of explorer cap brim in silhouette
        proj.project(
            originX + fwdX * (jHead.f + 0.18f),
            originY + fwdY * (jHead.f + 0.18f),
            jHead.z + 0.06f,
            sSilR,
        )
        stroke.strokeWidth = 0.08f * scale
        canvas.drawLine(sHeadTop.x, sHeadTop.y - 0.08f * scale, sSilR.x, sSilR.y, stroke)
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
    ) {
        // Clean overhead reload progress ring
        if (reloadProgress > 0.01f) {
            projJointScreen(jHead, sHeadTop)
            val arcR = 0.16f * scale
            val arcY = sHeadTop.y - 0.42f * scale
            cache.rectA.set(sHeadTop.x - arcR, arcY - arcR, sHeadTop.x + arcR, arcY + arcR)
            stroke.color = Color.argb(138, 30, 26, 22)
            stroke.strokeWidth = (0.044f * scale).coerceAtLeast(2.0f)
            canvas.drawArc(cache.rectA, 0f, 360f, false, stroke)
            stroke.color = colTealLight
            stroke.strokeWidth = (0.032f * scale).coerceAtLeast(1.5f)
            canvas.drawArc(cache.rectA, -90f, reloadProgress * 360f, false, stroke)
        }

        // Stylized low-poly faceted muzzle flash on manual fire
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

            val mx = sGunMuzzleScr.x + dirX * (0.035f * scale)
            val my = sGunMuzzleScr.y + dirY * (0.035f * scale)
            val spikeFwd = (0.30f * f + 0.09f) * scale
            val spikeSide = (0.16f * f + 0.05f) * scale

            val path = cache.pathA
            path.reset()
            path.moveTo(mx + dirX * spikeFwd, my + dirY * spikeFwd)
            path.lineTo(mx + perpX * spikeSide * 0.42f, my + perpY * spikeSide * 0.42f)
            path.lineTo(mx + perpX * spikeSide, my + perpY * spikeSide)
            path.lineTo(mx - dirX * spikeSide * 0.32f, my - dirY * spikeSide * 0.32f)
            path.lineTo(mx - perpX * spikeSide, my - perpY * spikeSide)
            path.lineTo(mx - perpX * spikeSide * 0.42f, my - perpY * spikeSide * 0.42f)
            path.close()
            fill.color = Color.argb((f * 212f).toInt(), 246, 148, 62)
            canvas.drawPath(path, fill)

            fill.color = Color.argb((f * 246f).toInt(), 255, 246, 204)
            canvas.drawCircle(
                mx + dirX * spikeFwd * 0.22f,
                my + dirY * spikeFwd * 0.22f,
                (0.095f * f + 0.032f) * scale,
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
        val expand = 1f + (1f - pulse) * 0.40f
        val rx = proj.widthToPixels(0.54f * expand)
        val ry = proj.depthToPixels(0.36f * expand)
        val alpha = (pulse * if (isActivating) 158f else 112f).toInt().coerceIn(0, 210)
        stroke.color = if (isActivating) {
            Color.argb(alpha, 96, 204, 196)
        } else {
            Color.argb(alpha, 232, 198, 134)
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
        val alpha = (pulse * if (isActivating) 128f else 88f).toInt().coerceIn(0, 175)
        stroke.color = if (isActivating) {
            Color.argb(alpha, 240, 216, 162)
        } else {
            Color.argb(alpha, 118, 206, 198)
        }
        stroke.strokeWidth = (0.036f * scale).coerceAtLeast(1.6f)
        projJointScreen(jChest, sShoulderCenter)
        val shSpan = (0.28f + activeBlend * 0.018f) * scale
        cache.rectA.set(
            sShoulderCenter.x - shSpan,
            sShoulderCenter.y - 0.14f * scale,
            sShoulderCenter.x + shSpan,
            sShoulderCenter.y + 0.12f * scale,
        )
        canvas.drawArc(cache.rectA, 195f, 150f, false, stroke)

        projJointScreen(jHead, sHeadTop)
        val hatRx = 0.21f * scale
        val hatRy = 0.16f * scale
        cache.rectB.set(
            sHeadTop.x - hatRx,
            sHeadTop.y - 0.26f * scale,
            sHeadTop.x + hatRx,
            sHeadTop.y - 0.26f * scale + hatRy * 2f,
        )
        canvas.drawArc(cache.rectB, 200f, 140f, false, stroke)
        @Suppress("UNUSED_EXPRESSION")
        proj
    }

    // -------------------------------------------------------------------------
    // Low-Poly 3D Primitive Emitters & Consistent Faceted Shading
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
    ) {
        val ax = toWX(af, ar); val ay = toWY(af, ar)
        val bx = toWX(bf, br); val by = toWY(bf, br)
        val dx = bx - ax; val dy = by - ay; val dz = bz - az
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 1e-4f) return
        val tx = dx / len; val ty = dy / len; val tz = dz / len

        // Stable orthonormal basis around bone axis (uses character forward unless parallel)
        var refX = fwdX; var refY = fwdY; var refZ = 0f
        val dRef = abs(tx * refX + ty * refY + tz * refZ)
        if (dRef > 0.90f) {
            refX = rightX; refY = rightY; refZ = 0f
        }
        // u = cross(t, ref)
        var ux = ty * refZ - tz * refY
        var uy = tz * refX - tx * refZ
        var uz = tx * refY - ty * refX
        val uLen = sqrt(ux * ux + uy * uy + uz * uz).coerceAtLeast(1e-4f)
        ux /= uLen; uy /= uLen; uz /= uLen
        // v = cross(t, u)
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
                baseColor, ao, edgeStyle, depthBias, doubleSided = false,
            )
        }
        if (capStart) {
            emitFanCap(ax, ay, az, ringAx, ringAy, ringAz, sides, cx, cy, cz, baseColor, ao * 0.96f, edgeStyle, depthBias)
        }
        if (capEnd) {
            emitFanCap(bx, by, bz, ringBx, ringBy, ringBz, sides, cx, cy, cz, baseColor, ao * 0.96f, edgeStyle, depthBias)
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
        // 8-sided chamfered box profile produces softer, cleaner stylized low-poly torso planes than a flat brick
        val sides = 8
        val bCos = cos(botTwist); val bSin = sin(botTwist)
        val tCos = cos(topTwist); val tSin = sin(topTwist)

        for (i in 0 until sides) {
            val ang = (i * (2.0 * PI / sides) + PI / 8.0).toFloat()
            // Superellipse-like rounded chamfer (1.12 clamp keeps crisp flat front/back/side faces!)
            val cf = cos(ang).let { it * 1.12f }.coerceIn(-1f, 1f)
            val cr = sin(ang).let { it * 1.12f }.coerceIn(-1f, 1f)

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
                baseColor, ao, edgeStyle, depthBias, doubleSided = false,
            )
        }
        emitFanCap(toWX(topF, centerR1), toWY(topF, centerR1), topZ, ringBx, ringBy, ringBz, sides, cx, cy, cz, baseColor, ao * 1.02f, edgeStyle, depthBias)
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
                baseColor, ao, edgeNone, 0f, doubleSided = false,
            )
        }
        if (capBottom) {
            emitFanCap(toWX(botF, centerR), toWY(botF, centerR), botZ, ringAx, ringAy, ringAz, sides, cx, cy, cz, baseColor, ao * 0.88f, edgeNone, 0f)
        }
        if (capTop) {
            emitFanCap(toWX(topF, centerR), toWY(topF, centerR), topZ, ringBx, ringBy, ringBz, sides, cx, cy, cz, baseColor, ao * 1.03f, edgeNone, 0f)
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

        emitBoxQuadIdx(0, 1, 5, 4, cx, cy, cz, baseColor, ao, edgeStyle, depthBias)
        emitBoxQuadIdx(1, 2, 6, 5, cx, cy, cz, baseColor, ao, edgeStyle, depthBias)
        emitBoxQuadIdx(2, 3, 7, 6, cx, cy, cz, baseColor, ao, edgeStyle, depthBias)
        emitBoxQuadIdx(3, 0, 4, 7, cx, cy, cz, baseColor, ao, edgeStyle, depthBias)
        emitBoxQuadIdx(4, 5, 6, 7, cx, cy, cz, baseColor, ao * 1.03f, edgeStyle, depthBias)
        emitBoxQuadIdx(0, 3, 2, 1, cx, cy, cz, baseColor, ao * 0.85f, edgeStyle, depthBias)
    }

    private fun emitOrientedBoxLocal(
        cf: Float, cr: Float, cz: Float,
        bHalfF: Float, bHalfR: Float, halfZ: Float,
        tHalfF: Float, tHalfR: Float,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
    ) {
        emitFrustumBox(
            cf - bHalfF, cf + bHalfF, cr - bHalfR, cr + bHalfR, cz - halfZ, cz + halfZ,
            cf - tHalfF, cf + tHalfF, cr - tHalfR, cr + tHalfR,
            baseColor, ao, edgeStyle, depthBias,
        )
    }

    private fun emitBoxQuadIdx(
        i0: Int, i1: Int, i2: Int, i3: Int,
        cx: Float, cy: Float, cz: Float,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
    ) {
        emitQuadWorld(
            tmpBoxX[i0], tmpBoxY[i0], tmpBoxZ[i0],
            tmpBoxX[i1], tmpBoxY[i1], tmpBoxZ[i1],
            tmpBoxX[i2], tmpBoxY[i2], tmpBoxZ[i2],
            tmpBoxX[i3], tmpBoxY[i3], tmpBoxZ[i3],
            cx, cy, cz,
            baseColor, ao, edgeStyle, depthBias, doubleSided = false,
        )
    }

    private fun emitFabricFlap(
        f0: Float, r0: Float, z0: Float,
        f1: Float, r1: Float, z1: Float,
        f2: Float, r2: Float, z2: Float,
        f3: Float, r3: Float, z3: Float,
        bodyColor: Int,
        trimColor: Int,
        ao: Float,
    ) {
        // Upper main fabric section (~78% height) + clean contrasting hem border strip (~22%)
        val t = 0.78f
        val mf2 = f1 + (f2 - f1) * t; val mr2 = r1 + (r2 - r1) * t; val mz2 = z1 + (z2 - z1) * t
        val mf3 = f0 + (f3 - f0) * t; val mr3 = r0 + (r3 - r0) * t; val mz3 = z0 + (z3 - z0) * t

        emitDoubleQuad(f0, r0, z0, f1, r1, z1, mf2, mr2, mz2, mf3, mr3, mz3, bodyColor, ao, edgeNone, 0.004f)
        emitDoubleQuad(mf3, mr3, mz3, mf2, mr2, mz2, f2, r2, z2, f3, r3, z3, trimColor, ao * 0.98f, edgeSubtle, 0.006f)
    }

    private fun emitDoubleQuad(
        f0: Float, r0: Float, z0: Float,
        f1: Float, r1: Float, z1: Float,
        f2: Float, r2: Float, z2: Float,
        f3: Float, r3: Float, z3: Float,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
    ) {
        val x0 = toWX(f0, r0); val y0 = toWY(f0, r0)
        val x1 = toWX(f1, r1); val y1 = toWY(f1, r1)
        val x2 = toWX(f2, r2); val y2 = toWY(f2, r2)
        val x3 = toWX(f3, r3); val y3 = toWY(f3, r3)
        emitQuadWorld(
            x0, y0, z0, x1, y1, z1, x2, y2, z2, x3, y3, z3,
            (x0 + x1 + x2 + x3) * 0.25f, (y0 + y1 + y2 + y3) * 0.25f, (z0 + z1 + z2 + z3) * 0.25f,
            baseColor, ao, edgeStyle, depthBias, doubleSided = true,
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
    ) {
        for (i in 0 until sides) {
            val n = (i + 1) % sides
            emitTriWorld(
                cxCap, cyCap, czCap,
                rx[i], ry[i], rz[i],
                rx[n], ry[n], rz[n],
                volCx, volCy, volCz,
                baseColor, ao, edgeStyle, depthBias,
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
        face.fillColor = shadeFacet(baseColor, nx, ny, nz, ao)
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
        face.fillColor = shadeFacet(baseColor, nx, ny, nz, ao)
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
     * Soft stylized ambient + directional lighting shader inspired by readable low-poly desert art:
     * warm WNW afternoon sunlight on upper-left planes, cool-slate ambient shading on shadow faces,
     * and gentle warm sandstone bounce light under overhangs and downward facets.
     */
    private fun shadeFacet(baseColor: Int, nx: Float, ny: Float, nz: Float, ao: Float): Int {
        val ndotl = nx * sunX + ny * sunY + nz * sunZ
        val wrap = ((ndotl + 0.60f) / 1.60f).coerceIn(0f, 1f)
        val smoothDiff = wrap * wrap * (3f - 2f * wrap)
        val hemi = ((nz + 1f) * 0.5f).coerceIn(0f, 1f)

        val nightDim = 1f - activeNightFactor * 0.24f
        val litAmt = (0.48f + 0.60f * smoothDiff) * ao * nightDim
        val warmBoost = ((ndotl - 0.16f) / 0.84f).coerceIn(0f, 1f) * (0.15f - activeNightFactor * 0.04f)
        val coolShade = ((-ndotl + 0.12f) / 1.12f).coerceIn(0f, 1f) * (0.24f + activeNightFactor * 0.14f)
        val sandBounce = ((0.35f - nz) / 1.35f).coerceIn(0f, 1f) * 0.12f * (1f - hemi) * (1f - activeNightFactor * 0.72f)

        val br = Color.red(baseColor)
        val bg = Color.green(baseColor)
        val bb = Color.blue(baseColor)

        var r = br * litAmt + sunTintR * warmBoost + 224f * sandBounce
        var g = bg * litAmt + sunTintG * warmBoost + 184f * sandBounce
        var b = bb * litAmt + sunTintB * warmBoost + 132f * sandBounce

        if (coolShade > 0f) {
            val sr = 52f - activeNightFactor * 20f
            val sg = 64f - activeNightFactor * 20f
            val sb = 72f + activeNightFactor * 16f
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

    /**
     * Allocation-free Shell sort over active face indices (back-to-front by camera depth).
     */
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
