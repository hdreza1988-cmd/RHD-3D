package com.example.game.character

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.example.game.projection.Projection25D
import com.example.game.projection.ScreenPoint
import com.example.game.render.RenderCache
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin

/**
 * Procedurally renders a polished, stylized 2.5D desert military operative in true rotated
 * 3D body space projected through the active camera pitch angle.
 *
 * Crafted for sharp close-up readability (1.45x default zoom) against sunlit desert sand:
 * - Sculpted tapered BDU limbs (no sausage lines) with directional sunlit/shaded planes
 * - Two-tone heavy combat boots with lug sole & ankle cuff + strapped hard-shell knee pads
 * - Layered slate ballistic plate carrier with shoulder armor, MOLLE rows, shadowed mag
 *   pouches, side cummerbund, rank insignia, radio mic & glowing comms status LED
 * - Detailed desert assault rucksack with 3D side facets, top flap buckles, rolled tarp,
 *   side pouch, carabiner glint, and coiled whip radio antenna
 * - Rolled olive sleeves, tactical shoulder flag patch, wrist GPS watch & armored gloves
 * - Desert neck gaiter / half-face mask with compact dynamic shemagh tail
 * - Contoured FAST ballistic helmet with rear nape guard, ear-pro headset & boom mic,
 *   ARC rails, 3-screw NVG shroud, smoked tactical goggles with glass reflection slashes
 * - Sculpted tactical carbine with collapsible stock, curved ribbed magazine, vented olive
 *   handguard, holographic optic with glass glint, fluted barrel, slotted muzzle brake,
 *   and star-burst directional muzzle flash on manual fire
 */
class CharacterArtwork {

    // Rich, high-contrast desert tactical palette tuned for sunlit ochre ground
    private val colUniformMain = Color.parseColor("#4E6243")     // Olive drab BDU
    private val colUniformLight = Color.parseColor("#6B835B")    // Sunlit olive highlight
    private val colUniformShade = Color.parseColor("#313F2B")    // Shaded olive fold
    private val colUniformRim = Color.argb(115, 206, 224, 178)   // Warm sunlit rim on cloth

    private val colVestMain = Color.parseColor("#2F363A")        // Slate ballistic carrier
    private val colVestLight = Color.parseColor("#4A555B")       // Beveled sunlit armor plane
    private val colVestShade = Color.parseColor("#1D2225")       // Deep slate shadow plane
    private val colMolle = Color.parseColor("#22272A")           // Webbing stripe accent

    private val colCoyote = Color.parseColor("#9E8058")          // Coyote tan pouches/straps
    private val colCoyoteLight = Color.parseColor("#C2A274")     // Pouch top flap highlight
    private val colCoyoteShade = Color.parseColor("#685236")     // Pouch underside shadow

    private val colShemagh = Color.parseColor("#D4C09B")         // Desert tan shemagh / gaiter
    private val colShemaghLight = Color.parseColor("#EAD9B8")
    private val colShemaghShade = Color.parseColor("#968464")

    private val colPants = Color.parseColor("#3E4436")           // Charcoal-olive BDU trousers
    private val colPantsLight = Color.parseColor("#555D4A")
    private val colPantsShade = Color.parseColor("#282C23")

    private val colBoot = Color.parseColor("#3B332C")            // Leather combat boot
    private val colBootLight = Color.parseColor("#564A40")       // Toe highlight
    private val colBootSole = Color.parseColor("#1B1714")        // Thick lug sole

    private val colGlove = Color.parseColor("#2B2E2B")           // Armored tactical glove
    private val colGloveLight = Color.parseColor("#454A45")
    private val colGloveShade = Color.parseColor("#1A1C1A")

    private val colSkin = Color.parseColor("#E1AF87")            // Warm sunlit skin
    private val colSkinLight = Color.parseColor("#F1C9A6")
    private val colSkinShade = Color.parseColor("#B47D58")

    private val colPackMain = Color.parseColor("#4A573E")        // Assault rucksack
    private val colPackLight = Color.parseColor("#677758")       // Top flap sunlit face
    private val colPackShade = Color.parseColor("#2D3626")       // Right shadow facet
    private val colPackSide = Color.parseColor("#3B4631")        // 3D depth side wall
    private val colTarpRoll = Color.parseColor("#867E64")        // Rolled field tarp
    private val colTarpLight = Color.parseColor("#A59C80")

    private val colHelmet = Color.parseColor("#45563B")          // FAST ballistic helmet
    private val colHelmetLight = Color.parseColor("#627754")     // Sunlit crown
    private val colHelmetShade = Color.parseColor("#2A3524")     // Rear/lower shadow
    private val colHelmetRim = Color.parseColor("#232928")       // ARC rail & edge trim
    private val colHeadset = Color.parseColor("#2E332E")         // Tactical ear-pro

    private val colGoggleFrame = Color.parseColor("#202527")
    private val colGoggleLens = Color.parseColor("#38B7AE")      // Smoked cyan-teal visor
    private val colGoggleSpec = Color.argb(185, 224, 255, 250)   // Diagonal glass glint
    private val colBrass = Color.parseColor("#E5BC60")           // Rank insignia / hardware
    private val colFlagAccent = Color.parseColor("#C7633B")      // Subtle desert patch accent

    private val colGunMetal = Color.parseColor("#2B3238")        // Receiver & buffer tube
    private val colGunMetalLight = Color.parseColor("#576570")   // Machined rail highlights
    private val colGunMetalDark = Color.parseColor("#1A1F23")    // Lower receiver / mag
    private val colGunStock = Color.parseColor("#414A3B")        // Olive polymer furniture
    private val colGunStockLight = Color.parseColor("#5B6652")
    private val colGunOptic = Color.parseColor("#56DCD0")        // Holo sight lens

    private val colOutline = Color.argb(185, 20, 16, 13)
    private val colSilhouetteTint = Color.argb(128, 72, 206, 196)
    private val colWarmRim = Color.argb(88, 255, 232, 184)

    // Pre-allocated scratch points to keep draw loop allocation-free
    private val sHip = ScreenPoint()
    private val sShoulderCenter = ScreenPoint()
    private val sNeck = ScreenPoint()
    private val sHead = ScreenPoint()
    private val sLeftHip = ScreenPoint()
    private val sRightHip = ScreenPoint()
    private val sLeftKnee = ScreenPoint()
    private val sRightKnee = ScreenPoint()
    private val sLeftFoot = ScreenPoint()
    private val sRightFoot = ScreenPoint()
    private val sLeftShoulder = ScreenPoint()
    private val sRightShoulder = ScreenPoint()
    private val sLeftElbow = ScreenPoint()
    private val sRightElbow = ScreenPoint()
    private val sLeftHand = ScreenPoint()
    private val sRightHand = ScreenPoint()
    private val sPackCenter = ScreenPoint()
    private val sPackTop = ScreenPoint()
    private val sAntennaBase = ScreenPoint()
    private val sAntennaTip = ScreenPoint()
    private val sScarfMid = ScreenPoint()
    private val sScarfEnd = ScreenPoint()
    private val sVisor = ScreenPoint()
    private val sEyeL = ScreenPoint()
    private val sEyeR = ScreenPoint()
    private val sShadowBase = ScreenPoint()
    private val sShadowTip = ScreenPoint()
    private val sGunStock = ScreenPoint()
    private val sGunGrip = ScreenPoint()
    private val sGunBodyRear = ScreenPoint()
    private val sGunBodyFront = ScreenPoint()
    private val sGunMuzzle = ScreenPoint()

    // Reusable depth-sortable body layer tags (includes gun)
    private val partOrder = IntArray(9)
    private val partDepth = FloatArray(9)
    private val pouchXs = FloatArray(3)

    fun drawShadow(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        worldX: Float,
        worldY: Float,
        pose: CharacterPose,
        drawCastShadow: Boolean,
        drawSoftLayer: Boolean,
    ) {
        val fill = cache.fillPaint
        // 1. Grounded contact shadow directly beneath soldier's boots
        proj.project(worldX, worldY, 0f, sShadowBase)
        val rx = proj.widthToPixels(0.48f)
        val ry = proj.depthToPixels(0.33f)

        if (drawSoftLayer) {
            fill.color = Color.argb(42, 42, 24, 14)
            cache.rectA.set(
                sShadowBase.x - rx * 1.32f,
                sShadowBase.y - ry * 1.30f,
                sShadowBase.x + rx * 1.32f,
                sShadowBase.y + ry * 1.30f,
            )
            canvas.drawOval(cache.rectA, fill)
        }

        fill.color = Color.argb(112, 34, 18, 10)
        cache.rectA.set(sShadowBase.x - rx, sShadowBase.y - ry, sShadowBase.x + rx, sShadowBase.y + ry)
        canvas.drawOval(cache.rectA, fill)

        // 2. Directional cast shadow stretching East-Southeast from the soldier's height
        if (drawCastShadow) {
            val h = 1.96f + pose.bodyBobMeters
            val tipX = worldX + h * proj.shadowOffsetXPerMeter * 0.85f
            val tipY = worldY + h * proj.shadowOffsetYPerMeter * 0.85f
            proj.project(tipX, tipY, 0f, sShadowTip)

            val dx = sShadowTip.x - sShadowBase.x
            val dy = sShadowTip.y - sShadowBase.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val nx = -dy / len
            val ny = dx / len
            val wBase = rx * 0.74f
            val wTip = rx * 0.50f

            val path = cache.shadowPath
            path.reset()
            path.moveTo(sShadowBase.x + nx * wBase, sShadowBase.y + ny * wBase)
            path.lineTo(sShadowTip.x + nx * wTip, sShadowTip.y + ny * wTip)
            path.lineTo(sShadowTip.x - nx * wTip, sShadowTip.y - ny * wTip)
            path.lineTo(sShadowBase.x - nx * wBase, sShadowBase.y - ny * wBase)
            path.close()

            fill.color = Color.argb(if (drawSoftLayer) 58 else 74, 44, 24, 14)
            canvas.drawPath(path, fill)

            val capR = rx * 0.58f
            cache.rectA.set(
                sShadowTip.x - capR,
                sShadowTip.y - capR * proj.sinPitch,
                sShadowTip.x + capR,
                sShadowTip.y + capR * proj.sinPitch,
            )
            canvas.drawOval(cache.rectA, fill)
        }
    }

    /**
     * Draws the full stylized military operative at world ground position (worldX, worldY).
     * When [silhouetteOnly] is true, draws a subtle translucent teal rim so the player
     * remains readable while occluded behind tall foreground structures.
     */
    fun drawCharacter(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        worldX: Float,
        worldY: Float,
        pose: CharacterPose,
        silhouetteOnly: Boolean = false,
    ) {
        val fwdX = cos(pose.facingAngleRad)
        val fwdY = sin(pose.facingAngleRad)
        // Right vector perpendicular to forward in XY ground plane (screen +Y is South)
        val rightX = -fwdY
        val rightY = fwdX

        val bob = pose.bodyBobMeters
        val lean = pose.torsoLean
        val scale = proj.scale

        fun projJoint(f: Float, r: Float, z: Float, out: ScreenPoint) {
            val wx = worldX + fwdX * f + rightX * r
            val wy = worldY + fwdY * f + rightY * r
            proj.project(wx, wy, z, out)
        }

        fun depthOf(f: Float, r: Float): Float = worldY + fwdY * f + rightY * r

        // Heroic stylized proportions (~2.02m tall, broad shoulders, grounded stance)
        val activeBlend = pose.activePoseBlend
        val hipZ = 0.87f + bob - activeBlend * 0.022f
        val shoulderZ = 1.46f + bob + activeBlend * 0.028f
        val neckZ = 1.56f + bob + activeBlend * 0.022f
        val headZ = 1.80f + bob + activeBlend * 0.018f

        val leanFwd = lean * 0.28f
        val twist = pose.torsoTwist

        projJoint(0f, 0f, hipZ, sHip)
        projJoint(leanFwd, 0f, shoulderZ, sShoulderCenter)
        projJoint(leanFwd * 1.15f, 0f, neckZ, sNeck)
        projJoint(leanFwd * 1.25f, 0f, headZ, sHead)

        // Hip & leg joints
        val legSpacing = 0.165f + activeBlend * 0.016f
        val lFootF = pose.leftLegSwing * 0.34f
        val rFootF = pose.rightLegSwing * 0.34f
        val lKneeF = lFootF * 0.55f + max(0f, pose.leftLegSwing) * 0.08f
        val rKneeF = rFootF * 0.55f + max(0f, pose.rightLegSwing) * 0.08f

        projJoint(0f, -legSpacing, hipZ - 0.04f, sLeftHip)
        projJoint(0f, legSpacing, hipZ - 0.04f, sRightHip)
        projJoint(lKneeF, -legSpacing, 0.45f + pose.leftLegLift * 0.65f, sLeftKnee)
        projJoint(rKneeF, legSpacing, 0.45f + pose.rightLegLift * 0.65f, sRightKnee)
        projJoint(lFootF, -legSpacing, 0.06f + pose.leftLegLift, sLeftFoot)
        projJoint(rFootF, legSpacing, 0.06f + pose.rightLegLift, sRightFoot)

        // Shoulder & arm joints (connected shoulder -> elbow -> hand)
        val shHalfW = 0.325f + activeBlend * 0.026f
        val lShF = leanFwd - sin(twist) * shHalfW
        val rShF = leanFwd + sin(twist) * shHalfW
        val lShR = -shHalfW * cos(twist)
        val rShR = shHalfW * cos(twist)

        val lArmF = lShF + pose.leftArmSwing * 0.28f
        val rArmF = rShF + pose.rightArmSwing * 0.28f
        val recoil = pose.fireRecoil
        val reload = pose.reloadProgress
        // Smooth bell curve peaking mid-reload (0 -> 1 -> 0) for arm & weapon tilt
        val reloadBell = if (reload > 0f) sin(reload * Math.PI.toFloat()) else 0f
        val armOut = 0.055f + activeBlend * 0.045f
        val elbowZ = 1.15f + bob + activeBlend * 0.055f
        val handFwdBias = 0.045f + activeBlend * 0.11f
        val handZ = 0.90f + bob + activeBlend * 0.095f

        val lElbowF = (lShF + lArmF) * 0.5f - (0.03f + activeBlend * 0.035f) + reloadBell * 0.18f
        val rElbowF = (rShF + rArmF * 0.25f) * 0.5f + 0.08f - recoil * 0.07f - reloadBell * 0.04f
        // Keep right-hand & muzzle anchors matched exactly with ProjectileSystem.fireFromMuzzle when idle/firing
        val rHandF = 0.34f + activeBlend * 0.05f - recoil * 0.10f - reloadBell * 0.06f
        val rHandR = 0.24f - reloadBell * 0.06f
        val rHandZ = 1.16f + bob - activeBlend * 0.01f + recoil * 0.04f - reloadBell * 0.07f

        // Smoothly bring left hand toward the rifle magazine well during reload
        val lHandIdleF = lArmF + handFwdBias
        val lHandIdleR = lShR - (armOut * 0.85f)
        val lHandIdleZ = handZ + abs(pose.leftArmSwing) * 0.14f
        val magWellF = rHandF + 0.14f
        val magWellR = rHandR - 0.03f
        val magWellZ = rHandZ - 0.08f - (sin((reload * 2f).coerceIn(0f, 1f) * Math.PI.toFloat()) * 0.05f)
        val lHandF = lHandIdleF + (magWellF - lHandIdleF) * reloadBell
        val lHandR = lHandIdleR + (magWellR - lHandIdleR) * reloadBell
        val lHandZ = lHandIdleZ + (magWellZ - lHandIdleZ) * reloadBell

        projJoint(lShF, lShR, shoulderZ - 0.03f, sLeftShoulder)
        projJoint(rShF, rShR, shoulderZ - 0.03f, sRightShoulder)
        projJoint(lElbowF, lShR - armOut + reloadBell * 0.14f, elbowZ + abs(pose.leftArmSwing) * 0.05f + reloadBell * 0.04f, sLeftElbow)
        projJoint(rElbowF, rShR + 0.04f, elbowZ + 0.06f - reloadBell * 0.05f, sRightElbow)
        projJoint(lHandF, lHandR, lHandZ, sLeftHand)
        projJoint(rHandF, rHandR, rHandZ, sRightHand)

        // Carbine anchored rigidly to right hand along operative facing direction
        val gunPitch = recoil * 0.10f - reloadBell * 0.24f
        projJoint(rHandF - 0.27f, rHandR + 0.02f, rHandZ + 0.02f - gunPitch * 0.05f, sGunStock)
        projJoint(rHandF - 0.02f, rHandR, rHandZ - 0.02f, sGunGrip)
        projJoint(rHandF - 0.04f, rHandR, rHandZ + 0.05f, sGunBodyRear)
        projJoint(rHandF + 0.36f, rHandR, rHandZ + 0.06f + gunPitch * 0.14f, sGunBodyFront)
        projJoint(rHandF + 0.62f, rHandR, rHandZ + 0.06f + gunPitch * 0.22f, sGunMuzzle)

        // Assault rucksack & comms antenna positioned behind torso
        val packBack = -0.26f + leanFwd * 0.5f
        projJoint(packBack, 0f, 1.24f + bob + pose.backpackBounce, sPackCenter)
        projJoint(packBack - 0.03f, 0f, 1.50f + bob + pose.backpackBounce, sPackTop)
        projJoint(packBack - 0.04f, -0.15f, 1.48f + bob + pose.backpackBounce, sAntennaBase)
        projJoint(packBack - 0.11f, -0.19f, 2.12f + bob + pose.backpackBounce * 1.45f, sAntennaTip)

        // Compact desert shemagh tail trailing slightly behind collar
        val scBaseX = worldX + fwdX * (leanFwd - 0.13f)
        val scBaseY = worldY + fwdY * (leanFwd - 0.13f)
        proj.project(
            scBaseX + pose.scarfLagX * 0.38f - fwdX * 0.11f + rightX * pose.scarfFlutter * 0.32f,
            scBaseY + pose.scarfLagY * 0.38f - fwdY * 0.11f + rightY * pose.scarfFlutter * 0.32f,
            1.40f + bob,
            sScarfMid,
        )
        proj.project(
            scBaseX + pose.scarfLagX * 0.72f - fwdX * 0.21f + rightX * pose.scarfFlutter * 0.58f,
            scBaseY + pose.scarfLagY * 0.72f - fwdY * 0.21f + rightY * pose.scarfFlutter * 0.58f,
            1.26f + bob + pose.scarfFlutter * 0.16f,
            sScarfEnd,
        )

        // Head front details (helmet brow glint & focused eyes)
        projJoint(leanFwd * 1.25f + 0.28f, 0f, headZ + 0.07f, sVisor)
        projJoint(leanFwd * 1.25f + 0.24f, -0.095f, headZ + 0.005f, sEyeL)
        projJoint(leanFwd * 1.25f + 0.24f, 0.095f, headZ + 0.005f, sEyeR)

        // Depth-sorted draw order: 0=LLeg, 1=RLeg, 2=LArm, 3=RArm, 4=Torso, 5=Pack, 6=Shemagh, 7=Head, 8=Gun
        partOrder[0] = 0; partDepth[0] = depthOf(lFootF * 0.7f, -legSpacing)
        partOrder[1] = 1; partDepth[1] = depthOf(rFootF * 0.7f, legSpacing)
        partOrder[2] = 2; partDepth[2] = depthOf(lArmF, lShR - 0.08f)
        partOrder[3] = 3; partDepth[3] = depthOf(rHandF * 0.7f, rHandR)
        partOrder[4] = 4; partDepth[4] = depthOf(0f, 0f)
        partOrder[5] = 5; partDepth[5] = depthOf(packBack - 0.14f, 0f)
        partOrder[6] = 6; partDepth[6] = depthOf(-0.22f, 0f) - 0.03f
        partOrder[7] = 7; partDepth[7] = depthOf(0.05f, 0f) + 0.06f
        partOrder[8] = 8; partDepth[8] = depthOf(rHandF + 0.25f, rHandR) + 0.04f

        for (i in 1 until 9) {
            val keyPart = partOrder[i]
            val keyDepth = partDepth[i]
            var j = i - 1
            while (j >= 0 && partDepth[j] > keyDepth) {
                partOrder[j + 1] = partOrder[j]
                partDepth[j + 1] = partDepth[j]
                j--
            }
            partOrder[j + 1] = keyPart
            partDepth[j + 1] = keyDepth
        }

        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val strokeCapBackup = stroke.strokeCap
        val strokeJoinBackup = stroke.strokeJoin
        stroke.strokeJoin = Paint.Join.ROUND

        if (silhouetteOnly) {
            fill.color = colSilhouetteTint
            stroke.color = colSilhouetteTint
            stroke.strokeCap = Paint.Cap.ROUND
            stroke.strokeWidth = 0.24f * scale
            canvas.drawLine(sLeftHip.x, sLeftHip.y, sLeftFoot.x, sLeftFoot.y, stroke)
            canvas.drawLine(sRightHip.x, sRightHip.y, sRightFoot.x, sRightFoot.y, stroke)
            stroke.strokeWidth = 0.52f * scale
            canvas.drawLine(sHip.x, sHip.y, sShoulderCenter.x, sShoulderCenter.y, stroke)
            canvas.drawCircle(sHead.x, sHead.y, 0.25f * scale, fill)
            stroke.strokeCap = strokeCapBackup
            stroke.strokeJoin = strokeJoinBackup
            return
        }

        val outlineW = (0.025f * scale).coerceAtLeast(1.1f)
        val facingFront = fwdY > 0.12f
        val pulse = pose.transitionPulse

        if (pulse > 0.01f) {
            drawTransitionGroundRing(canvas, proj, cache, stroke, worldX, worldY, pulse, pose.isActivatingTransition)
        }

        for (i in 0 until 9) {
            when (partOrder[i]) {
                0 -> drawLeg(canvas, cache, fill, stroke, sLeftHip, sLeftKnee, sLeftFoot, scale, outlineW, fwdX < -0.15f, fwdX, fwdY)
                1 -> drawLeg(canvas, cache, fill, stroke, sRightHip, sRightKnee, sRightFoot, scale, outlineW, fwdX > 0.15f, fwdX, fwdY)
                2 -> drawArm(canvas, cache, fill, stroke, sLeftShoulder, sLeftElbow, sLeftHand, scale, outlineW, isSunlit = rightX < 0f, isLeftArm = true, fwdX = fwdX)
                3 -> drawArm(canvas, cache, fill, stroke, sRightShoulder, sRightElbow, sRightHand, scale, outlineW, isSunlit = rightX > 0f, isLeftArm = false, fwdX = fwdX)
                4 -> drawTorso(canvas, cache, fill, stroke, scale, outlineW, facingFront, fwdX, fwdY, rightX, activeBlend)
                5 -> drawBackpack(canvas, cache, fill, stroke, scale, outlineW, fwdX, fwdY)
                6 -> drawShemagh(canvas, cache, fill, stroke, scale, outlineW)
                7 -> drawHeadAndHelmet(canvas, cache, fill, stroke, scale, outlineW, facingFront, fwdX, fwdY)
                8 -> drawGun(canvas, cache, fill, stroke, scale, outlineW, pose.fireRecoil, pose.reloadProgress)
            }
        }

        if (pulse > 0.01f) {
            drawTransitionRimHighlight(canvas, cache, stroke, scale, pulse, pose.isActivatingTransition, rightX, activeBlend)
        }

        stroke.strokeCap = strokeCapBackup
        stroke.strokeJoin = strokeJoinBackup
    }

    /**
     * Populates [outPath] with a clean sculpted tapered quad between two joints,
     * eliminating blocky uniform capsule-line limbs at close zoom.
     */
    private fun buildTaperedQuad(
        ax: Float, ay: Float, halfWA: Float,
        bx: Float, by: Float, halfWB: Float,
        outPath: Path,
        shadePath: Path? = null,
    ) {
        val dx = bx - ax
        val dy = by - ay
        val len = hypot(dx, dy).coerceAtLeast(0.001f)
        val nx = -dy / len
        val ny = dx / len
        // Subtle end-cap extension so joints overlap seamlessly with zero gaps
        val ex = (dx / len) * (halfWA * 0.28f)
        val ey = (dy / len) * (halfWB * 0.28f)

        val axL = ax - nx * halfWA - ex
        val ayL = ay - ny * halfWA - ey
        val axR = ax + nx * halfWA - ex
        val ayR = ay + ny * halfWA - ey
        val bxR = bx + nx * halfWB + ex
        val byR = by + ny * halfWB + ey
        val bxL = bx - nx * halfWB + ex
        val byL = by - ny * halfWB + ey

        outPath.reset()
        outPath.moveTo(axL, ayL)
        outPath.lineTo(axR, ayR)
        outPath.lineTo(bxR, byR)
        outPath.lineTo(bxL, byL)
        outPath.close()

        if (shadePath != null) {
            val midAx = (axL + axR) * 0.5f + nx * (halfWA * 0.08f)
            val midAy = (ayL + ayR) * 0.5f + ny * (halfWA * 0.08f)
            val midBx = (bxL + bxR) * 0.5f + nx * (halfWB * 0.08f)
            val midBy = (byL + byR) * 0.5f + ny * (halfWB * 0.08f)
            shadePath.reset()
            shadePath.moveTo(midAx, midAy)
            shadePath.lineTo(axR, ayR)
            shadePath.lineTo(bxR, byR)
            shadePath.lineTo(midBx, midBy)
            shadePath.close()
        }
    }

    private fun drawLeg(
        canvas: Canvas,
        cache: RenderCache,
        fill: Paint,
        stroke: Paint,
        hip: ScreenPoint,
        knee: ScreenPoint,
        foot: ScreenPoint,
        scale: Float,
        outlineW: Float,
        isShaded: Boolean,
        fwdX: Float,
        fwdY: Float,
    ) {
        val mainColor = if (isShaded) colPantsShade else colPants
        val shadeColor = if (isShaded) colBootSole else colPantsShade

        // Upper thigh (tapered wide hip -> snug knee)
        buildTaperedQuad(hip.x, hip.y, 0.128f * scale, knee.x, knee.y, 0.102f * scale, cache.pathA, cache.pathB)
        fill.color = mainColor
        canvas.drawPath(cache.pathA, fill)
        fill.color = shadeColor
        canvas.drawPath(cache.pathB, fill)
        // Cargo pocket crease on thigh
        if (!isShaded) {
            fill.color = colPantsLight
            val pkX = hip.x + (knee.x - hip.x) * 0.45f
            val pkY = hip.y + (knee.y - hip.y) * 0.45f
            canvas.drawRoundRect(
                pkX - 0.055f * scale, pkY - 0.05f * scale,
                pkX + 0.055f * scale, pkY + 0.055f * scale,
                0.02f * scale, 0.02f * scale, fill,
            )
        }
        stroke.color = colOutline
        stroke.strokeWidth = outlineW
        canvas.drawPath(cache.pathA, stroke)

        // Lower calf/shin (tapered knee -> boot collar)
        buildTaperedQuad(knee.x, knee.y, 0.102f * scale, foot.x, foot.y - 0.03f * scale, 0.088f * scale, cache.pathA, cache.pathB)
        fill.color = mainColor
        canvas.drawPath(cache.pathA, fill)
        fill.color = shadeColor
        canvas.drawPath(cache.pathB, fill)
        stroke.color = colOutline
        stroke.strokeWidth = outlineW
        canvas.drawPath(cache.pathA, stroke)

        // Strapped hard-shell tactical knee pad
        val padRx = 0.098f * scale
        val padRy = 0.072f * scale
        stroke.color = colCoyoteShade
        stroke.strokeWidth = 0.028f * scale
        canvas.drawLine(knee.x - padRx * 1.05f, knee.y, knee.x + padRx * 1.05f, knee.y, stroke)

        cache.rectA.set(knee.x - padRx, knee.y - padRy, knee.x + padRx, knee.y + padRy)
        fill.color = if (isShaded) colVestShade else colVestMain
        canvas.drawRoundRect(cache.rectA, 0.045f * scale, 0.045f * scale, fill)
        // Beveled sunlit top cap on knee pad
        fill.color = if (isShaded) colVestMain else colVestLight
        canvas.drawRoundRect(
            knee.x - padRx * 0.78f, knee.y - padRy * 0.80f,
            knee.x + padRx * 0.45f, knee.y - padRy * 0.10f,
            0.03f * scale, 0.03f * scale, fill,
        )
        stroke.color = colOutline
        stroke.strokeWidth = outlineW * 0.85f
        canvas.drawRoundRect(cache.rectA, 0.045f * scale, 0.045f * scale, stroke)

        // Articulated heavy combat boot (lug sole, ankle collar, toe cap oriented with facing)
        val bootRx = 0.135f * scale
        val bootRy = 0.085f * scale
        val toeX = fwdX * 0.055f * scale
        val toeY = fwdY * 0.028f * scale

        // Ankle cuff
        fill.color = colBoot
        canvas.drawRoundRect(
            foot.x - 0.095f * scale, foot.y - 0.115f * scale,
            foot.x + 0.095f * scale, foot.y + 0.02f * scale,
            0.03f * scale, 0.03f * scale, fill,
        )
        // Thick rubber lug sole
        fill.color = colBootSole
        cache.rectA.set(
            foot.x - bootRx + toeX * 0.6f,
            foot.y - bootRy * 0.30f + toeY,
            foot.x + bootRx + toeX * 0.6f,
            foot.y + bootRy * 1.12f + toeY,
        )
        canvas.drawOval(cache.rectA, fill)
        // Leather boot upper
        cache.rectB.set(
            foot.x - bootRx * 0.94f + toeX * 0.65f,
            foot.y - bootRy * 0.95f + toeY,
            foot.x + bootRx * 0.94f + toeX * 0.65f,
            foot.y + bootRy * 0.68f + toeY,
        )
        fill.color = colBoot
        canvas.drawOval(cache.rectB, fill)
        // Crisp sunlit toe cap specular
        fill.color = colBootLight
        canvas.drawOval(
            foot.x - bootRx * 0.56f + toeX * 0.8f,
            foot.y - bootRy * 0.72f + toeY,
            foot.x + bootRx * 0.32f + toeX * 0.8f,
            foot.y + bootRy * 0.10f + toeY,
            fill,
        )
        // Crisp lace ticks when visible from front
        if (fwdY > 0.2f) {
            stroke.color = colCoyoteShade
            stroke.strokeWidth = (0.016f * scale).coerceAtLeast(0.9f)
            canvas.drawLine(foot.x - 0.04f * scale, foot.y - 0.06f * scale, foot.x + 0.04f * scale, foot.y - 0.06f * scale, stroke)
        }
        stroke.color = colOutline
        stroke.strokeWidth = outlineW * 0.9f
        canvas.drawOval(cache.rectB, stroke)
    }

    private fun drawArm(
        canvas: Canvas,
        cache: RenderCache,
        fill: Paint,
        stroke: Paint,
        shoulder: ScreenPoint,
        elbow: ScreenPoint,
        hand: ScreenPoint,
        scale: Float,
        outlineW: Float,
        isSunlit: Boolean,
        isLeftArm: Boolean,
        fwdX: Float,
    ) {
        // Tapered upper olive BDU sleeve (shoulder -> elbow cuff)
        buildTaperedQuad(shoulder.x, shoulder.y, 0.112f * scale, elbow.x, elbow.y, 0.092f * scale, cache.pathA, cache.pathB)
        fill.color = if (isSunlit) colUniformLight else colUniformMain
        canvas.drawPath(cache.pathA, fill)
        fill.color = if (isSunlit) colUniformMain else colUniformShade
        canvas.drawPath(cache.pathB, fill)
        stroke.color = colOutline
        stroke.strokeWidth = outlineW
        canvas.drawPath(cache.pathA, stroke)

        // Rolled sleeve cuff fold band at elbow
        val cuffR = 0.095f * scale
        fill.color = if (isSunlit) colUniformMain else colUniformShade
        canvas.drawOval(elbow.x - cuffR, elbow.y - cuffR * 0.56f, elbow.x + cuffR, elbow.y + cuffR * 0.56f, fill)
        stroke.color = colOutline
        stroke.strokeWidth = outlineW * 0.7f
        canvas.drawOval(elbow.x - cuffR, elbow.y - cuffR * 0.56f, elbow.x + cuffR, elbow.y + cuffR * 0.56f, stroke)

        // Velcro shoulder unit flag patch on upper sleeve
        val px = shoulder.x + (elbow.x - shoulder.x) * 0.34f + (if (isLeftArm) -0.02f else 0.02f) * scale * (1f - abs(fwdX) * 0.4f)
        val py = shoulder.y + (elbow.y - shoulder.y) * 0.34f
        fill.color = colCoyoteShade
        canvas.drawRoundRect(px - 0.048f * scale, py - 0.032f * scale, px + 0.048f * scale, py + 0.032f * scale, 0.014f * scale, 0.014f * scale, fill)
        fill.color = if (isLeftArm) colBrass else colFlagAccent
        canvas.drawRect(px - 0.036f * scale, py - 0.020f * scale, px + 0.012f * scale, py - 0.002f * scale, fill)

        // Tapered forearm (rolled sleeve skin)
        buildTaperedQuad(elbow.x, elbow.y, 0.076f * scale, hand.x, hand.y, 0.064f * scale, cache.pathA, cache.pathB)
        fill.color = if (isSunlit) colSkin else colSkinShade
        canvas.drawPath(cache.pathA, fill)
        fill.color = colSkinShade
        canvas.drawPath(cache.pathB, fill)
        stroke.color = colOutline
        stroke.strokeWidth = outlineW * 0.85f
        canvas.drawPath(cache.pathA, stroke)

        // Tactical GPS wrist watch on left forearm
        if (isLeftArm) {
            val wx = elbow.x + (hand.x - elbow.x) * 0.72f
            val wy = elbow.y + (hand.y - elbow.y) * 0.72f
            fill.color = colVestShade
            canvas.drawCircle(wx, wy, 0.056f * scale, fill)
            fill.color = colGoggleLens
            canvas.drawCircle(wx, wy, 0.026f * scale, fill)
        }

        // Armored combat glove hand
        val hr = 0.092f * scale
        fill.color = colOutline
        canvas.drawCircle(hand.x, hand.y, hr + outlineW * 0.55f, fill)
        fill.color = if (isSunlit) colGlove else colGloveShade
        canvas.drawCircle(hand.x, hand.y, hr, fill)
        // Carbon knuckle guard highlight
        fill.color = if (isSunlit) colCoyote else colCoyoteShade
        canvas.drawRoundRect(
            hand.x - hr * 0.62f, hand.y - hr * 0.36f,
            hand.x + hr * 0.62f, hand.y + hr * 0.14f,
            0.025f * scale, 0.025f * scale, fill,
        )
    }

    private fun drawTorso(
        canvas: Canvas,
        cache: RenderCache,
        fill: Paint,
        stroke: Paint,
        scale: Float,
        outlineW: Float,
        facingFront: Boolean,
        fwdX: Float,
        fwdY: Float,
        rightX: Float,
        activeBlend: Float,
    ) {
        val topHalfW = (0.325f + activeBlend * 0.026f + abs(rightX) * 0.04f) * scale
        val botHalfW = 0.245f * scale
        val hipBotY = sHip.y + 0.06f * scale

        // 1. Base contoured olive drab combat blouse
        val bodyPath = cache.pathA
        bodyPath.reset()
        bodyPath.moveTo(sShoulderCenter.x - topHalfW, sShoulderCenter.y + 0.02f * scale)
        bodyPath.quadTo(sShoulderCenter.x, sShoulderCenter.y - 0.12f * scale, sShoulderCenter.x + topHalfW, sShoulderCenter.y + 0.02f * scale)
        bodyPath.lineTo(sHip.x + botHalfW, hipBotY)
        bodyPath.lineTo(sHip.x - botHalfW, hipBotY)
        bodyPath.close()

        fill.color = colUniformMain
        canvas.drawPath(bodyPath, fill)

        // Directional sunlit/shaded split across blouse
        val shadePath = cache.pathB
        shadePath.reset()
        val midTopX = sShoulderCenter.x - fwdX * 0.05f * scale
        val midBotX = sHip.x - fwdX * 0.04f * scale
        shadePath.moveTo(midTopX, sShoulderCenter.y - 0.06f * scale)
        shadePath.lineTo(sShoulderCenter.x + topHalfW, sShoulderCenter.y + 0.02f * scale)
        shadePath.lineTo(sHip.x + botHalfW, hipBotY)
        shadePath.lineTo(midBotX, hipBotY)
        shadePath.close()
        fill.color = colUniformShade
        canvas.drawPath(shadePath, fill)

        // 2. Sculpted ballistic plate carrier (angled hex chest armor silhouette)
        val vTopW = topHalfW * 0.78f
        val vMidW = topHalfW * 0.86f
        val vBotW = botHalfW * 0.90f
        val vTopY = sShoulderCenter.y + 0.02f * scale
        val vMidY = sShoulderCenter.y + (sHip.y - sShoulderCenter.y) * 0.42f
        val vBotY = sHip.y - 0.07f * scale

        val vestPath = cache.pathC
        vestPath.reset()
        vestPath.moveTo(sShoulderCenter.x - vTopW * 0.72f, vTopY - 0.04f * scale)
        vestPath.lineTo(sShoulderCenter.x + vTopW * 0.72f, vTopY - 0.04f * scale)
        vestPath.lineTo(sShoulderCenter.x + vMidW, vMidY)
        vestPath.lineTo(sHip.x + vBotW, vBotY)
        vestPath.lineTo(sHip.x - vBotW, vBotY)
        vestPath.lineTo(sShoulderCenter.x - vMidW, vMidY)
        vestPath.close()

        fill.color = colVestMain
        canvas.drawPath(vestPath, fill)

        // Beveled sunlit top-left armor facet
        fill.color = colVestLight
        cache.pathB.reset()
        cache.pathB.moveTo(sShoulderCenter.x - vTopW * 0.72f, vTopY - 0.04f * scale)
        cache.pathB.lineTo(sShoulderCenter.x + vTopW * 0.20f, vTopY - 0.04f * scale)
        cache.pathB.lineTo(sShoulderCenter.x - vMidW * 0.15f, vMidY)
        cache.pathB.lineTo(sShoulderCenter.x - vMidW, vMidY)
        cache.pathB.close()
        canvas.drawPath(cache.pathB, fill)

        // Right-side shadow facet
        fill.color = colVestShade
        cache.pathB.reset()
        cache.pathB.moveTo(sShoulderCenter.x + vTopW * 0.18f, vTopY - 0.04f * scale)
        cache.pathB.lineTo(sShoulderCenter.x + vTopW * 0.72f, vTopY - 0.04f * scale)
        cache.pathB.lineTo(sShoulderCenter.x + vMidW, vMidY)
        cache.pathB.lineTo(sHip.x + vBotW, vBotY)
        cache.pathB.lineTo(sHip.x + vBotW * 0.08f, vBotY)
        cache.pathB.close()
        canvas.drawPath(cache.pathB, fill)

        // Crisp shoulder strap pads linking front/back plates
        fill.color = colCoyoteShade
        val strapW = 0.095f * scale
        canvas.drawRoundRect(
            sShoulderCenter.x - vTopW * 0.78f, sShoulderCenter.y - 0.08f * scale,
            sShoulderCenter.x - vTopW * 0.78f + strapW, vTopY + 0.10f * scale,
            0.03f * scale, 0.03f * scale, fill,
        )
        canvas.drawRoundRect(
            sShoulderCenter.x + vTopW * 0.78f - strapW, sShoulderCenter.y - 0.08f * scale,
            sShoulderCenter.x + vTopW * 0.78f, vTopY + 0.10f * scale,
            0.03f * scale, 0.03f * scale, fill,
        )

        // Horizontal MOLLE webbing rows across plate carrier
        stroke.color = colMolle
        stroke.strokeWidth = (0.022f * scale).coerceAtLeast(1.0f)
        val molle1Y = vTopY + (vBotY - vTopY) * 0.34f
        val molle2Y = vTopY + (vBotY - vTopY) * 0.50f
        canvas.drawLine(sShoulderCenter.x - vMidW * 0.80f, molle1Y, sShoulderCenter.x + vMidW * 0.80f, molle1Y, stroke)
        canvas.drawLine(sShoulderCenter.x - vMidW * 0.84f, molle2Y, sShoulderCenter.x + vMidW * 0.84f, molle2Y, stroke)

        // Front chest details (mag pouches, flaps, rank chevron, radio PTT LED)
        if (facingFront) {
            val pY = vTopY + (vBotY - vTopY) * 0.52f
            val pH = (vBotY - vTopY) * 0.44f
            val pW = vBotW * 0.52f
            pouchXs[0] = sHip.x - vBotW * 0.84f
            pouchXs[1] = sHip.x - pW * 0.5f
            pouchXs[2] = sHip.x + vBotW * 0.84f - pW
            for (i in 0 until 3) {
                val px = pouchXs[i]
                // Deep shadow base
                fill.color = colVestShade
                canvas.drawRoundRect(px, pY + 0.02f * scale, px + pW, pY + pH + 0.015f * scale, 0.025f * scale, 0.025f * scale, fill)
                // Main coyote mag pouch body
                fill.color = colCoyote
                canvas.drawRoundRect(px, pY, px + pW, pY + pH, 0.025f * scale, 0.025f * scale, fill)
                // Sunlit top flap
                fill.color = colCoyoteLight
                canvas.drawRoundRect(px, pY, px + pW, pY + pH * 0.38f, 0.02f * scale, 0.02f * scale, fill)
                // Small dark Velcro pull-tab
                fill.color = colVestShade
                canvas.drawCircle(px + pW * 0.5f, pY + pH * 0.44f, 0.016f * scale, fill)
            }

            // Gold rank insignia patch centered on upper chest
            val rX = sShoulderCenter.x
            val rY = vTopY + 0.08f * scale
            fill.color = colCoyoteShade
            canvas.drawRoundRect(rX - 0.072f * scale, rY - 0.042f * scale, rX + 0.072f * scale, rY + 0.042f * scale, 0.016f * scale, 0.016f * scale, fill)
            fill.color = colBrass
            stroke.color = colBrass
            stroke.strokeWidth = (0.022f * scale).coerceAtLeast(1.1f)
            canvas.drawLine(rX - 0.04f * scale, rY + 0.012f * scale, rX, rY - 0.018f * scale, stroke)
            canvas.drawLine(rX, rY - 0.018f * scale, rX + 0.04f * scale, rY + 0.012f * scale, stroke)

            // Shoulder PTT radio clip + active teal LED
            val radX = sShoulderCenter.x - vTopW * 0.54f
            val radY = vTopY + 0.09f * scale
            fill.color = colVestShade
            canvas.drawRoundRect(radX - 0.036f * scale, radY - 0.05f * scale, radX + 0.036f * scale, radY + 0.05f * scale, 0.015f * scale, 0.015f * scale, fill)
            fill.color = colGoggleLens
            canvas.drawCircle(radX, radY - 0.022f * scale, 0.018f * scale, fill)
        } else if (abs(fwdX) > 0.5f && fwdY <= 0.12f) {
            // Side cummerbund detail when viewed in 3/4 or profile
            fill.color = colCoyoteShade
            canvas.drawRect(
                sHip.x - vBotW * 0.72f, vMidY + 0.04f * scale,
                sHip.x + vBotW * 0.72f, vBotY - 0.03f * scale, fill,
            )
        }

        // Crisp tactical sling crossing diagonally toward rifle shoulder
        stroke.color = colOutline
        stroke.strokeWidth = 0.088f * scale
        stroke.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(sShoulderCenter.x - topHalfW * 0.54f, sShoulderCenter.y + 0.02f * scale, sHip.x + botHalfW * 0.62f, sHip.y - 0.05f * scale, stroke)
        stroke.color = colCoyote
        stroke.strokeWidth = 0.064f * scale
        canvas.drawLine(sShoulderCenter.x - topHalfW * 0.54f, sShoulderCenter.y + 0.02f * scale, sHip.x + botHalfW * 0.62f, sHip.y - 0.05f * scale, stroke)

        // Heavy tactical duty belt with side pouches & metallic buckle
        val beltH = 0.112f * scale
        cache.rectA.set(sHip.x - botHalfW * 1.07f, sHip.y - beltH * 0.65f, sHip.x + botHalfW * 1.07f, sHip.y + beltH * 0.48f)
        fill.color = colVestShade
        canvas.drawRoundRect(cache.rectA, beltH * 0.34f, beltH * 0.34f, fill)
        stroke.color = colOutline
        stroke.strokeWidth = outlineW * 0.85f
        canvas.drawRoundRect(cache.rectA, beltH * 0.34f, beltH * 0.34f, stroke)

        // Hip utility pouch & brass tactical buckle
        fill.color = colCoyoteShade
        canvas.drawRoundRect(sHip.x - botHalfW * 1.12f, sHip.y - beltH * 0.5f, sHip.x - botHalfW * 0.70f, sHip.y + beltH * 0.70f, 0.03f * scale, 0.03f * scale, fill)
        fill.color = colVestMain
        canvas.drawRoundRect(sHip.x + botHalfW * 0.68f, sHip.y - beltH * 0.42f, sHip.x + botHalfW * 1.10f, sHip.y + beltH * 0.82f, 0.03f * scale, 0.03f * scale, fill)
        if (facingFront) {
            fill.color = colBrass
            canvas.drawRoundRect(sHip.x - 0.072f * scale, sHip.y - beltH * 0.52f, sHip.x + 0.072f * scale, sHip.y + beltH * 0.36f, 0.018f * scale, 0.018f * scale, fill)
            fill.color = colVestShade
            canvas.drawRect(sHip.x - 0.03f * scale, sHip.y - beltH * 0.25f, sHip.x + 0.03f * scale, sHip.y + beltH * 0.08f, fill)
        }

        // Crisp outer rim stroke on vest & sunlit shoulder rim
        stroke.color = colOutline
        stroke.strokeWidth = outlineW
        canvas.drawPath(bodyPath, stroke)
        canvas.drawPath(vestPath, stroke)
        stroke.color = colWarmRim
        stroke.strokeWidth = (0.018f * scale).coerceAtLeast(0.9f)
        canvas.drawLine(
            sShoulderCenter.x - topHalfW * 0.85f, sShoulderCenter.y - 0.03f * scale,
            sShoulderCenter.x + topHalfW * 0.15f, sShoulderCenter.y - 0.075f * scale, stroke,
        )
    }

    private fun drawBackpack(
        canvas: Canvas,
        cache: RenderCache,
        fill: Paint,
        stroke: Paint,
        scale: Float,
        outlineW: Float,
        fwdX: Float,
        fwdY: Float,
    ) {
        // Coiled tactical whip antenna extending above the soldier's left shoulder
        stroke.color = colOutline
        stroke.strokeWidth = (0.044f * scale).coerceAtLeast(1.8f)
        stroke.strokeCap = Paint.Cap.ROUND
        canvas.drawLine(sAntennaBase.x, sAntennaBase.y, sAntennaTip.x, sAntennaTip.y, stroke)
        stroke.color = colGunMetalLight
        stroke.strokeWidth = (0.024f * scale).coerceAtLeast(1.0f)
        canvas.drawLine(sAntennaBase.x, sAntennaBase.y, sAntennaTip.x, sAntennaTip.y, stroke)
        // Base spring collar & glowing beacon tip
        fill.color = colVestShade
        canvas.drawCircle(sAntennaBase.x, sAntennaBase.y, 0.045f * scale, fill)
        fill.color = colBrass
        canvas.drawCircle(sAntennaTip.x, sAntennaTip.y, 0.028f * scale, fill)

        val packW = (0.41f + abs(fwdX) * 0.06f) * scale
        val packH = 0.46f * scale
        val left = sPackCenter.x - packW * 0.5f
        val top = sPackCenter.y - packH * 0.52f
        val right = sPackCenter.x + packW * 0.5f
        val bottom = sPackCenter.y + packH * 0.48f
        val r = 0.068f * scale

        // 3D protruding side wall visible when facing East/West
        if (abs(fwdX) > 0.25f) {
            val sideDepth = (0.085f * scale) * if (fwdX > 0f) -1f else 1f
            val sx = if (fwdX > 0f) left else right
            cache.rectB.set(minOf(sx, sx + sideDepth), top + 0.03f * scale, maxOf(sx, sx + sideDepth), bottom - 0.02f * scale)
            fill.color = colPackSide
            canvas.drawRoundRect(cache.rectB, r * 0.6f, r * 0.6f, fill)
            stroke.color = colOutline
            stroke.strokeWidth = outlineW * 0.8f
            canvas.drawRoundRect(cache.rectB, r * 0.6f, r * 0.6f, stroke)
        }

        // Main olive tactical assault pack
        cache.rectA.set(left, top, right, bottom)
        fill.color = colPackMain
        canvas.drawRoundRect(cache.rectA, r, r, fill)

        // Right-side shadow facet
        cache.rectB.set(sPackCenter.x + packW * 0.06f, top, right, bottom)
        fill.color = colPackShade
        canvas.drawRoundRect(cache.rectB, r * 0.7f, r * 0.7f, fill)

        // Top sunlit storm flap with stitched shadow lip
        cache.rectB.set(left - 0.015f * scale, top - 0.02f * scale, right + 0.015f * scale, top + packH * 0.34f)
        fill.color = colPackLight
        canvas.drawRoundRect(cache.rectB, r, r, fill)
        fill.color = Color.argb(68, 22, 26, 18)
        canvas.drawRect(left + 0.02f * scale, top + packH * 0.32f, right - 0.02f * scale, top + packH * 0.37f, fill)

        // Horizontal MOLLE webbing bars
        stroke.color = colMolle
        stroke.strokeWidth = (0.024f * scale).coerceAtLeast(1.0f)
        canvas.drawLine(left + 0.04f * scale, top + packH * 0.54f, right - 0.04f * scale, top + packH * 0.54f, stroke)
        canvas.drawLine(left + 0.04f * scale, top + packH * 0.72f, right - 0.04f * scale, top + packH * 0.72f, stroke)

        // Rear morale patch when viewed from behind
        if (fwdY < -0.15f) {
            fill.color = colCoyoteShade
            canvas.drawRoundRect(
                sPackCenter.x - 0.075f * scale, top + packH * 0.12f,
                sPackCenter.x + 0.075f * scale, top + packH * 0.25f,
                0.015f * scale, 0.015f * scale, fill,
            )
            fill.color = colBrass
            canvas.drawCircle(sPackCenter.x, top + packH * 0.185f, 0.022f * scale, fill)
        }

        // Dual coyote vertical compression straps & side-release buckles
        fill.color = colCoyote
        val strapW = 0.052f * scale
        val s1X = left + packW * 0.27f
        val s2X = right - packW * 0.27f
        canvas.drawRect(s1X - strapW * 0.5f, top + 0.02f * scale, s1X + strapW * 0.5f, bottom - 0.03f * scale, fill)
        canvas.drawRect(s2X - strapW * 0.5f, top + 0.02f * scale, s2X + strapW * 0.5f, bottom - 0.03f * scale, fill)
        fill.color = colVestShade
        canvas.drawRoundRect(s1X - 0.034f * scale, top + packH * 0.30f, s1X + 0.034f * scale, top + packH * 0.42f, 0.012f * scale, 0.012f * scale, fill)
        canvas.drawRoundRect(s2X - 0.034f * scale, top + packH * 0.30f, s2X + 0.034f * scale, top + packH * 0.42f, 0.012f * scale, 0.012f * scale, fill)

        // Small brass carabiner clip on left strap
        stroke.color = colBrass
        stroke.strokeWidth = (0.018f * scale).coerceAtLeast(0.9f)
        canvas.drawCircle(s1X - 0.055f * scale, top + packH * 0.58f, 0.026f * scale, stroke)

        // Rolled tactical tarp strapped across top with sunlit crest
        val rollH = 0.14f * scale
        cache.rectB.set(sPackTop.x - packW * 0.55f, sPackTop.y - rollH * 0.5f, sPackTop.x + packW * 0.55f, sPackTop.y + rollH * 0.5f)
        fill.color = colTarpRoll
        canvas.drawRoundRect(cache.rectB, rollH * 0.5f, rollH * 0.5f, fill)
        fill.color = colTarpLight
        canvas.drawRoundRect(
            sPackTop.x - packW * 0.46f, sPackTop.y - rollH * 0.42f,
            sPackTop.x + packW * 0.36f, sPackTop.y - rollH * 0.06f,
            rollH * 0.25f, rollH * 0.25f, fill,
        )
        stroke.color = colOutline
        stroke.strokeWidth = outlineW * 0.9f
        canvas.drawRoundRect(cache.rectB, rollH * 0.5f, rollH * 0.5f, stroke)

        // Outline
        stroke.color = colOutline
        stroke.strokeWidth = outlineW
        canvas.drawRoundRect(cache.rectA, r, r, stroke)
    }

    private fun drawShemagh(
        canvas: Canvas,
        cache: RenderCache,
        fill: Paint,
        stroke: Paint,
        scale: Float,
        outlineW: Float,
    ) {
        // Textured desert shemagh / tactical neck wrap
        cache.rectA.set(sNeck.x - 0.25f * scale, sNeck.y - 0.07f * scale, sNeck.x + 0.25f * scale, sNeck.y + 0.12f * scale)
        fill.color = colShemaghShade
        canvas.drawOval(cache.rectA, fill)

        cache.rectB.set(sNeck.x - 0.23f * scale, sNeck.y - 0.09f * scale, sNeck.x + 0.23f * scale, sNeck.y + 0.075f * scale)
        fill.color = colShemagh
        canvas.drawOval(cache.rectB, fill)

        // Sunlit rim highlight fold
        fill.color = colShemaghLight
        canvas.drawOval(sNeck.x - 0.17f * scale, sNeck.y - 0.075f * scale, sNeck.x + 0.08f * scale, sNeck.y + 0.005f * scale, fill)

        stroke.color = colOutline
        stroke.strokeWidth = outlineW * 0.72f
        canvas.drawOval(cache.rectB, stroke)

        // Compact dynamic tail trailing behind neck collar
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.color = colShemaghShade
        stroke.strokeWidth = 0.105f * scale
        canvas.drawLine(sNeck.x, sNeck.y + 0.03f * scale, sScarfMid.x, sScarfMid.y, stroke)
        stroke.color = colShemagh
        stroke.strokeWidth = 0.080f * scale
        canvas.drawLine(sNeck.x, sNeck.y + 0.015f * scale, sScarfEnd.x, sScarfEnd.y, stroke)
    }

    private fun drawHeadAndHelmet(
        canvas: Canvas,
        cache: RenderCache,
        fill: Paint,
        stroke: Paint,
        scale: Float,
        outlineW: Float,
        facingFront: Boolean,
        fwdX: Float,
        fwdY: Float,
    ) {
        val headR = 0.235f * scale

        // Neck connector
        fill.color = colSkinShade
        canvas.drawRect(
            sNeck.x - 0.09f * scale,
            sHead.y + headR * 0.42f,
            sNeck.x + 0.09f * scale,
            sNeck.y + 0.04f * scale,
            fill,
        )

        // Sculpted head shape (rounded crown tapering to firm jawline)
        val facePath = cache.pathA
        facePath.reset()
        facePath.moveTo(sHead.x - headR * 0.92f, sHead.y - headR * 0.15f)
        facePath.quadTo(sHead.x - headR * 0.95f, sHead.y - headR * 1.02f, sHead.x, sHead.y - headR * 1.02f)
        facePath.quadTo(sHead.x + headR * 0.95f, sHead.y - headR * 1.02f, sHead.x + headR * 0.92f, sHead.y - headR * 0.15f)
        facePath.quadTo(sHead.x + headR * 0.85f, sHead.y + headR * 0.78f, sHead.x, sHead.y + headR * 1.00f)
        facePath.quadTo(sHead.x - headR * 0.85f, sHead.y + headR * 0.78f, sHead.x - headR * 0.92f, sHead.y - headR * 0.15f)
        facePath.close()

        fill.color = colSkin
        canvas.drawPath(facePath, fill)

        // Sunlit left cheek highlight
        fill.color = colSkinLight
        canvas.drawCircle(sHead.x - headR * 0.34f, sHead.y - headR * 0.06f, headR * 0.28f, fill)

        // Lower tactical face gaiter (covers chin & mouth when facing front/side — super sharp tactical look!)
        if (fwdY > -0.45f) {
            cache.pathB.reset()
            cache.pathB.moveTo(sHead.x - headR * 0.88f, sHead.y + headR * 0.18f)
            cache.pathB.quadTo(sHead.x, sHead.y + headR * 0.06f, sHead.x + headR * 0.88f, sHead.y + headR * 0.18f)
            cache.pathB.quadTo(sHead.x + headR * 0.76f, sHead.y + headR * 0.82f, sHead.x, sHead.y + headR * 1.02f)
            cache.pathB.quadTo(sHead.x - headR * 0.76f, sHead.y + headR * 0.82f, sHead.x - headR * 0.88f, sHead.y + headR * 0.18f)
            cache.pathB.close()
            fill.color = colShemagh
            canvas.drawPath(cache.pathB, fill)
            stroke.color = colShemaghShade
            stroke.strokeWidth = (0.018f * scale).coerceAtLeast(0.9f)
            canvas.drawLine(sHead.x - headR * 0.62f, sHead.y + headR * 0.45f, sHead.x + headR * 0.62f, sHead.y + headR * 0.45f, stroke)
        }

        // Focused eyes + subtle brow line peeking between helmet & face gaiter
        if (facingFront || abs(fwdX) > 0.42f) {
            val eyeR = 0.028f * scale
            if (facingFront) {
                fill.color = colOutline
                canvas.drawCircle(sEyeL.x, sEyeL.y, eyeR, fill)
                canvas.drawCircle(sEyeR.x, sEyeR.y, eyeR, fill)
                // Crisp brow strokes for resolute expression
                stroke.color = colVestShade
                stroke.strokeWidth = (0.022f * scale).coerceAtLeast(1.1f)
                canvas.drawLine(sEyeL.x - 0.042f * scale, sEyeL.y - 0.038f * scale, sEyeL.x + 0.035f * scale, sEyeL.y - 0.026f * scale, stroke)
                canvas.drawLine(sEyeR.x - 0.035f * scale, sEyeR.y - 0.026f * scale, sEyeR.x + 0.042f * scale, sEyeR.y - 0.038f * scale, stroke)
            } else {
                val sideX = sHead.x + fwdX * headR * 0.56f
                fill.color = colOutline
                canvas.drawCircle(sideX, sHead.y + 0.005f * scale, eyeR, fill)
            }
        }

        stroke.color = colOutline
        stroke.strokeWidth = outlineW * 0.9f
        canvas.drawPath(facePath, stroke)

        // Contoured FAST ballistic combat helmet (flared rear nape guard & clean ear-cut)
        val helmetRx = 0.285f * scale
        val helmetTopH = 0.295f * scale
        val hatY = sHead.y - headR * 0.20f
        val rimShiftX = fwdX * 0.028f * scale
        val rimShiftY = fwdY * 0.018f * scale

        // Brow shadow cast underneath helmet lip
        fill.color = Color.argb(95, 22, 18, 14)
        cache.rectA.set(
            sHead.x - helmetRx * 0.92f + rimShiftX,
            hatY - 0.05f * scale + rimShiftY,
            sHead.x + helmetRx * 0.92f + rimShiftX,
            hatY + 0.09f * scale + rimShiftY,
        )
        canvas.drawOval(cache.rectA, fill)

        val hPath = cache.pathC
        hPath.reset()
        val rearDip = if (fwdY < -0.15f) 0.14f * scale else 0.045f * scale
        hPath.moveTo(sHead.x - helmetRx, hatY + rearDip)
        hPath.quadTo(sHead.x - helmetRx * 1.06f, hatY - helmetTopH * 0.92f, sHead.x, hatY - helmetTopH)
        hPath.quadTo(sHead.x + helmetRx * 1.06f, hatY - helmetTopH * 0.92f, sHead.x + helmetRx, hatY + rearDip)
        hPath.quadTo(sHead.x, hatY + 0.09f * scale + rearDip * 0.35f, sHead.x - helmetRx, hatY + rearDip)
        hPath.close()

        fill.color = colHelmet
        canvas.drawPath(hPath, fill)

        // Right-side shadow plane across helmet shell
        fill.color = colHelmetShade
        cache.rectA.set(sHead.x + helmetRx * 0.10f, hatY - helmetTopH * 0.96f, sHead.x + helmetRx * 0.98f, hatY + 0.06f * scale)
        canvas.drawArc(cache.rectA, -65f, 175f, false, fill)

        // Sunlit top-left dome highlight for believable 2.5D volume
        fill.color = colHelmetLight
        cache.rectA.set(sHead.x - helmetRx * 0.72f, hatY - helmetTopH * 0.92f, sHead.x + helmetRx * 0.32f, hatY - 0.06f * scale)
        canvas.drawOval(cache.rectA, fill)

        // Crisp dark rubberized rim & side ARC rail band
        fill.color = colHelmetRim
        canvas.drawRoundRect(
            sHead.x - helmetRx * 1.02f, hatY - 0.042f * scale,
            sHead.x + helmetRx * 1.02f, hatY + 0.035f * scale,
            0.03f * scale, 0.03f * scale, fill,
        )

        // Rear velcro patch when viewed from behind
        if (fwdY < -0.2f) {
            fill.color = colCoyoteShade
            canvas.drawRoundRect(
                sHead.x - 0.095f * scale, hatY - 0.155f * scale,
                sHead.x + 0.095f * scale, hatY - 0.055f * scale,
                0.02f * scale, 0.02f * scale, fill,
            )
            fill.color = colBrass
            canvas.drawCircle(sHead.x, hatY - 0.105f * scale, 0.02f * scale, fill)
        }

        // Tactical ear-pro comms headset cups & mini boom mic
        fill.color = colHeadset
        canvas.drawRoundRect(
            sHead.x - helmetRx * 1.05f, hatY - 0.01f * scale,
            sHead.x - helmetRx * 0.72f, hatY + 0.125f * scale,
            0.04f * scale, 0.04f * scale, fill,
        )
        canvas.drawRoundRect(
            sHead.x + helmetRx * 0.72f, hatY - 0.01f * scale,
            sHead.x + helmetRx * 1.05f, hatY + 0.125f * scale,
            0.04f * scale, 0.04f * scale, fill,
        )
        if (fwdY > -0.2f) {
            // Subtle boom microphone curving toward cheek
            stroke.color = colVestShade
            stroke.strokeWidth = (0.02f * scale).coerceAtLeast(1.0f)
            canvas.drawLine(
                sHead.x - helmetRx * 0.85f, hatY + 0.11f * scale,
                sHead.x - 0.09f * scale + fwdX * 0.08f * scale, hatY + 0.18f * scale, stroke,
            )
        }

        // Crisp dark outline + warm top-left sunlight rim stroke
        stroke.color = colOutline
        stroke.strokeWidth = outlineW * 1.05f
        canvas.drawPath(hPath, stroke)
        stroke.color = colWarmRim
        stroke.strokeWidth = (0.020f * scale).coerceAtLeast(0.95f)
        cache.rectB.set(sHead.x - helmetRx * 0.90f, hatY - helmetTopH * 0.96f, sHead.x + helmetRx * 0.90f, hatY + 0.06f * scale)
        canvas.drawArc(cache.rectB, 195f, 110f, false, stroke)

        // Wrap-around smoked tactical visor goggles with glass specular slashes + NVG shroud
        if (fwdY > -0.35f) {
            val gY = hatY - 0.055f * scale
            val gShiftX = fwdX * 0.11f * scale
            // Dark frame strap
            cache.rectA.set(sHead.x + gShiftX - 0.18f * scale, gY - 0.068f * scale, sHead.x + gShiftX + 0.18f * scale, gY + 0.068f * scale)
            fill.color = colGoggleFrame
            canvas.drawRoundRect(cache.rectA, 0.048f * scale, 0.048f * scale, fill)
            // Left & right tinted lenses
            fill.color = colGoggleLens
            canvas.drawRoundRect(sHead.x + gShiftX - 0.145f * scale, gY - 0.044f * scale, sHead.x + gShiftX - 0.015f * scale, gY + 0.044f * scale, 0.025f * scale, 0.025f * scale, fill)
            canvas.drawRoundRect(sHead.x + gShiftX + 0.015f * scale, gY - 0.044f * scale, sHead.x + gShiftX + 0.145f * scale, gY + 0.044f * scale, 0.025f * scale, 0.025f * scale, fill)
            // Diagonal glass reflection glint slashes
            stroke.color = colGoggleSpec
            stroke.strokeWidth = (0.022f * scale).coerceAtLeast(1.0f)
            canvas.drawLine(sHead.x + gShiftX - 0.11f * scale, gY + 0.025f * scale, sHead.x + gShiftX - 0.055f * scale, gY - 0.028f * scale, stroke)
            canvas.drawLine(sHead.x + gShiftX + 0.045f * scale, gY + 0.025f * scale, sHead.x + gShiftX + 0.10f * scale, gY - 0.028f * scale, stroke)

            // 3-screw trapezoidal brass/slate NVG shroud bracket above goggles
            fill.color = colVestShade
            canvas.drawRoundRect(sHead.x + gShiftX - 0.046f * scale, hatY - 0.185f * scale, sHead.x + gShiftX + 0.046f * scale, hatY - 0.115f * scale, 0.015f * scale, 0.015f * scale, fill)
            fill.color = colBrass
            canvas.drawCircle(sHead.x + gShiftX, hatY - 0.150f * scale, 0.018f * scale, fill)
        }

        // Subtle forward visor glint so facing direction stays unmistakable from above
        fill.color = colBrass
        canvas.drawCircle(sVisor.x, sVisor.y - 0.01f * scale, 0.022f * scale, fill)
    }

    /**
     * Sculpted matte tactical carbine with collapsible buttstock, curved ribbed magazine,
     * vented olive handguard, holographic optic with cyan glass glint, fluted barrel,
     * muzzle brake, and star-burst muzzle flash on manual fire.
     */
    private fun drawGun(
        canvas: Canvas,
        cache: RenderCache,
        fill: Paint,
        stroke: Paint,
        scale: Float,
        outlineW: Float,
        recoil: Float,
        reloadProgress: Float,
    ) {
        stroke.strokeCap = Paint.Cap.ROUND

        // 1. Collapsible olive polymer buttstock + rubber buttpad
        buildTaperedQuad(sGunStock.x, sGunStock.y, 0.075f * scale, sGunBodyRear.x, sGunBodyRear.y, 0.048f * scale, cache.pathA)
        fill.color = colGunStock
        canvas.drawPath(cache.pathA, fill)
        stroke.color = colOutline
        stroke.strokeWidth = outlineW * 0.9f
        canvas.drawPath(cache.pathA, stroke)
        // Buttpad edge
        fill.color = colGunMetalDark
        canvas.drawCircle(sGunStock.x, sGunStock.y, 0.068f * scale, fill)

        // 2. Pistol grip seated snugly inside gloved right hand
        stroke.color = colOutline
        stroke.strokeWidth = 0.095f * scale
        canvas.drawLine(sGunBodyRear.x, sGunBodyRear.y, sGunGrip.x, sGunGrip.y, stroke)
        stroke.color = colGunMetalDark
        stroke.strokeWidth = 0.068f * scale
        canvas.drawLine(sGunBodyRear.x, sGunBodyRear.y, sGunGrip.x, sGunGrip.y, stroke)

        // 3. Curved ribbed magazine below mid-receiver (drops out & re-seats during reload)
        val magDrop = if (reloadProgress > 0f) {
            sin(reloadProgress * Math.PI.toFloat()) * 0.16f * scale
        } else {
            0f
        }
        val magX = sGunBodyRear.x + (sGunBodyFront.x - sGunBodyRear.x) * 0.44f
        val magY = sGunBodyRear.y + (sGunBodyFront.y - sGunBodyRear.y) * 0.44f + magDrop
        stroke.color = colOutline
        stroke.strokeWidth = 0.090f * scale
        canvas.drawLine(magX, magY + 0.02f * scale, magX + 0.032f * scale, magY + 0.165f * scale, stroke)
        stroke.color = colGunMetalDark
        stroke.strokeWidth = 0.064f * scale
        canvas.drawLine(magX, magY + 0.02f * scale, magX + 0.032f * scale, magY + 0.165f * scale, stroke)

        // Subtle overhead tactical progress arc while reloading
        if (reloadProgress > 0.01f) {
            val arcR = 0.19f * scale
            val arcY = sHead.y - 0.56f * scale
            cache.rectA.set(sHead.x - arcR, arcY - arcR, sHead.x + arcR, arcY + arcR)
            stroke.color = Color.argb(145, 22, 26, 28)
            stroke.strokeWidth = (0.048f * scale).coerceAtLeast(2.2f)
            canvas.drawArc(cache.rectA, 0f, 360f, false, stroke)
            stroke.color = colGunOptic
            stroke.strokeWidth = (0.034f * scale).coerceAtLeast(1.6f)
            canvas.drawArc(cache.rectA, -90f, reloadProgress * 360f, false, stroke)
        }

        // 4. Sculpted matte receiver body
        buildTaperedQuad(sGunBodyRear.x, sGunBodyRear.y, 0.072f * scale, sGunBodyFront.x, sGunBodyFront.y, 0.064f * scale, cache.pathA, cache.pathB)
        fill.color = colGunMetal
        canvas.drawPath(cache.pathA, fill)
        fill.color = colGunMetalDark
        canvas.drawPath(cache.pathB, fill)

        // Olive vented tactical handguard covering front half of receiver
        val hgX = sGunBodyRear.x + (sGunBodyFront.x - sGunBodyRear.x) * 0.48f
        val hgY = sGunBodyRear.y + (sGunBodyFront.y - sGunBodyRear.y) * 0.48f
        buildTaperedQuad(hgX, hgY, 0.066f * scale, sGunBodyFront.x, sGunBodyFront.y, 0.058f * scale, cache.pathB)
        fill.color = colGunStock
        canvas.drawPath(cache.pathB, fill)
        stroke.color = colGunStockLight
        stroke.strokeWidth = (0.024f * scale).coerceAtLeast(1.0f)
        canvas.drawLine(hgX, hgY - 0.026f * scale, sGunBodyFront.x, sGunBodyFront.y - 0.024f * scale, stroke)

        stroke.color = colOutline
        stroke.strokeWidth = outlineW
        canvas.drawPath(cache.pathA, stroke)

        // Top machined Picatinny rail highlight
        val railLift = 0.052f * scale
        stroke.color = colGunMetalLight
        stroke.strokeWidth = (0.036f * scale).coerceAtLeast(1.4f)
        canvas.drawLine(sGunBodyRear.x, sGunBodyRear.y - railLift, sGunBodyFront.x, sGunBodyFront.y - railLift, stroke)

        // 5. Holographic optic sight housing with glowing cyan lens glint
        val optX = sGunBodyRear.x + (sGunBodyFront.x - sGunBodyRear.x) * 0.28f
        val optY = sGunBodyRear.y + (sGunBodyFront.y - sGunBodyRear.y) * 0.28f - 0.088f * scale
        cache.rectA.set(optX - 0.072f * scale, optY - 0.050f * scale, optX + 0.072f * scale, optY + 0.044f * scale)
        fill.color = colGunMetalDark
        canvas.drawRoundRect(cache.rectA, 0.020f * scale, 0.020f * scale, fill)
        fill.color = colGunMetalLight
        canvas.drawRoundRect(optX - 0.058f * scale, optY - 0.038f * scale, optX + 0.058f * scale, optY + 0.030f * scale, 0.015f * scale, 0.015f * scale, fill)
        fill.color = colGunOptic
        canvas.drawCircle(optX + 0.022f * scale, optY - 0.004f * scale, 0.020f * scale, fill)
        stroke.color = colOutline
        stroke.strokeWidth = outlineW * 0.7f
        canvas.drawRoundRect(cache.rectA, 0.020f * scale, 0.020f * scale, stroke)

        // 6. Slender fluted barrel + slotted muzzle brake
        stroke.color = colOutline
        stroke.strokeWidth = 0.072f * scale + outlineW * 0.6f
        canvas.drawLine(sGunBodyFront.x, sGunBodyFront.y, sGunMuzzle.x, sGunMuzzle.y, stroke)
        stroke.color = colGunMetalLight
        stroke.strokeWidth = 0.046f * scale
        canvas.drawLine(sGunBodyFront.x, sGunBodyFront.y, sGunMuzzle.x, sGunMuzzle.y, stroke)
        // Suppressor / slotted muzzle brake tip
        fill.color = colGunMetalDark
        canvas.drawCircle(sGunMuzzle.x, sGunMuzzle.y, 0.055f * scale, fill)
        fill.color = colGunMetalLight
        canvas.drawCircle(sGunMuzzle.x, sGunMuzzle.y, 0.024f * scale, fill)

        // 7. Dynamic directional star-burst muzzle flash on manual shot
        if (recoil > 0.25f) {
            val f = ((recoil - 0.25f) / 0.75f).coerceIn(0f, 1f)
            val dx = sGunMuzzle.x - sGunBodyFront.x
            val dy = sGunMuzzle.y - sGunBodyFront.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val dirX = dx / len
            val dirY = dy / len
            val perpX = -dirY
            val perpY = dirX

            val mx = sGunMuzzle.x + dirX * (0.04f * scale)
            val my = sGunMuzzle.y + dirY * (0.04f * scale)
            val spikeFwd = (0.34f * f + 0.10f) * scale
            val spikeSide = (0.18f * f + 0.06f) * scale

            // Outer fiery orange star-burst
            cache.pathA.reset()
            cache.pathA.moveTo(mx + dirX * spikeFwd, my + dirY * spikeFwd)
            cache.pathA.lineTo(mx + perpX * spikeSide * 0.42f, my + perpY * spikeSide * 0.42f)
            cache.pathA.lineTo(mx + perpX * spikeSide, my + perpY * spikeSide)
            cache.pathA.lineTo(mx - dirX * spikeSide * 0.35f, my - dirY * spikeSide * 0.35f)
            cache.pathA.lineTo(mx - perpX * spikeSide, my - perpY * spikeSide)
            cache.pathA.lineTo(mx - perpX * spikeSide * 0.42f, my - perpY * spikeSide * 0.42f)
            cache.pathA.close()
            fill.color = Color.argb((f * 215f).toInt(), 248, 134, 52)
            canvas.drawPath(cache.pathA, fill)

            // Crisp white-gold inner core
            fill.color = Color.argb((f * 250f).toInt(), 255, 248, 206)
            canvas.drawCircle(mx + dirX * spikeFwd * 0.22f, my + dirY * spikeFwd * 0.22f, (0.105f * f + 0.035f) * scale, fill)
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
        val expand = 1f + (1f - pulse) * 0.42f
        val rx = proj.widthToPixels(0.56f * expand)
        val ry = proj.depthToPixels(0.38f * expand)
        val alpha = (pulse * if (isActivating) 168f else 120f).toInt().coerceIn(0, 220)
        stroke.color = if (isActivating) {
            Color.argb(alpha, 108, 224, 214)
        } else {
            Color.argb(alpha, 244, 206, 138)
        }
        stroke.strokeWidth = (2.8f + pulse * 2.2f) * proj.zoom
        cache.rectA.set(sShadowBase.x - rx, sShadowBase.y - ry, sShadowBase.x + rx, sShadowBase.y + ry)
        canvas.drawOval(cache.rectA, stroke)
    }

    private fun drawTransitionRimHighlight(
        canvas: Canvas,
        cache: RenderCache,
        stroke: Paint,
        scale: Float,
        pulse: Float,
        isActivating: Boolean,
        rightX: Float,
        activeBlend: Float,
    ) {
        val alpha = (pulse * if (isActivating) 142f else 98f).toInt().coerceIn(0, 190)
        val rimColor = if (isActivating) {
            Color.argb(alpha, 245, 222, 168)
        } else {
            Color.argb(alpha, 128, 224, 214)
        }
        stroke.color = rimColor
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeWidth = (0.042f * scale).coerceAtLeast(1.8f)

        val shSpan = (0.31f + activeBlend * 0.026f + abs(rightX) * 0.04f) * scale
        cache.rectA.set(
            sShoulderCenter.x - shSpan,
            sShoulderCenter.y - 0.12f * scale,
            sShoulderCenter.x + shSpan,
            sShoulderCenter.y + 0.16f * scale,
        )
        canvas.drawArc(cache.rectA, 195f, 150f, false, stroke)

        val helmetRx = 0.285f * scale
        val helmetRy = 0.20f * scale
        val hatY = sHead.y - (0.235f * scale) * 0.35f
        cache.rectB.set(sHead.x - helmetRx, hatY - helmetRy, sHead.x + helmetRx, hatY + helmetRy)
        canvas.drawArc(cache.rectB, 200f, 140f, false, stroke)
    }
}
