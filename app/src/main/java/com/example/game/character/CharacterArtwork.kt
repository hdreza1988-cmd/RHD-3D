package com.example.game.character

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.game.cosmetic.CosmeticPanelLayout
import com.example.game.cosmetic.CosmeticSilhouette
import com.example.game.cosmetic.CosmeticSurfaceMaterial
import com.example.game.cosmetic.MechCosmeticCatalog
import com.example.game.cosmetic.MechCosmeticDesign
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.VisualShapeArchetype
import com.example.game.projection.Projection25D
import com.example.game.projection.ScreenPoint
import com.example.game.render.RenderCache
import com.example.game.weapon.MechWeaponModel
import com.example.game.weapon.WeaponArchetype
import com.example.game.weapon.WeaponFeedStyle
import com.example.game.weapon.WeaponMuzzleStyle
import com.example.game.weapon.WeaponOpticStyle
import com.example.game.weapon.WeaponSilhouetteStyle
import com.example.game.weapon.WeaponStockStyle
import com.example.game.weapon.WeaponTrait
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow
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
    private val baseMechYellow = Color.parseColor("#DF9E22")
    private val baseMechYellowHi = Color.parseColor("#F0B83D")
    private val baseMechYellowWear = Color.parseColor("#B87E17")
    private val baseCharcoal = Color.parseColor("#2B3037")
    private val baseCharcoalDark = Color.parseColor("#1C1F24")
    private val baseCharcoalPanel = Color.parseColor("#3D444E")
    private val baseSteel = Color.parseColor("#A8B2BC")
    private val baseSteelBright = Color.parseColor("#C8D1DA")
    private val baseSteelDark = Color.parseColor("#6B747E")
    private val baseOpticAmber = Color.parseColor("#FFA928")
    private val baseStatusCyan = Color.parseColor("#47C7BE")

    private var colMechYellow = baseMechYellow                    // Main industrial cowling
    private var colMechYellowHi = baseMechYellowHi                // Upper angled hood & shoulder bevel
    private var colMechYellowWear = baseMechYellowWear            // Scuffed lower edge & weathered plate

    private var colCharcoal = baseCharcoal                        // Heavy structural chassis & housings
    private var colCharcoalDark = baseCharcoalDark                // Deep recessed joints, vents & soles
    private var colCharcoalPanel = baseCharcoalPanel              // Layered charcoal armor & autocannon

    private var colSteel = baseSteel                              // Brushed metallic silver pistons/trim
    private var colSteelBright = baseSteelBright                  // Machined collar & scratched edge wear
    private var colSteelDark = baseSteelDark                      // Hinges, exhaust stacks & finger knuckles

    private var colOpticAmber = baseOpticAmber                    // Restrained sensor visor optics & rear vent
    private var colStatusCyan = baseStatusCyan                    // Subtle chest & rear power status slit
    private val colPlasmaCyan = Color.parseColor("#3BE8F5")       // Plasma lance coils & muzzle glow
    private val colPlasmaCore = Color.parseColor("#BDFBFF")       // High-intensity plasma filament
    private val colPlasmaHousing = Color.parseColor("#2A3D49")    // Insulated slate plasma shroud
    private val colSiegeHazard = Color.parseColor("#E36D24")      // Heavy siege caution accent
    private val colJuggernautPlate = Color.parseColor("#4C5460") // Heavy composite gunmetal plating

    private var activeCosmetic: MechCosmeticDesign = MechCosmeticCatalog.defaultDesign
    private var activeMaterial: CosmeticSurfaceMaterial = CosmeticSurfaceMaterial.PAINTED_INDUSTRIAL

    // Set-specific & Rarity accent palette (industrialized to keep coherent mech identity)
    private val colPhantomDark = Color.parseColor("#22343F")
    private val colPhantomBody = Color.parseColor("#2F4858")
    private val colPhantomCyan = Color.parseColor("#38BDF8")
    private val colSentinelOlive = Color.parseColor("#546542")
    private val colSentinelLight = Color.parseColor("#758C5A")
    private val colSentinelEmerald = Color.parseColor("#34D399")
    private val colAegisSlate = Color.parseColor("#47515E")
    private val colAegisTrim = Color.parseColor("#94A3B8")
    private val colRarityRare = Color.parseColor("#38BDF8")
    private val colRarityEpic = Color.parseColor("#A855F7")
    private val colRarityLegend = Color.parseColor("#F5A623")
    private val colRarityMythic = Color.parseColor("#FB7185")

    private val colSilhouetteTint = Color.argb(136, 232, 168, 52)
    private val colEdgeSubtle = Color.argb(88, 22, 24, 28)        // Crisp industrial panel seam lines
    private val colEdgeCrisp = Color.argb(132, 16, 18, 22)        // Heavy tread sole & armored rim borders

    // Dynamic light direction & tint (updated per draw from DayNightCycle)
    private var sunX = -0.555f
    private var sunY = -0.230f
    private var sunZ = 0.799f
    private var halfX = -0.250f
    private var halfY = 0.265f
    private var halfZ = 0.620f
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

    private val maxFaces = 4096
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
        } * when (loadout.equipment.core?.visualVariant?.archetype) {
            VisualShapeArchetype.AEGIS_SIEGE -> 1.08f
            VisualShapeArchetype.PHANTOM_RECON -> 0.93f
            else -> 1.00f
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

        // 2. Feathered radial ambient occlusion pool under the heavy chassis
        if (drawSoftLayer) {
            cache.drawRadialShaderEllipse(
                canvas = canvas,
                shader = cache.softShadowRadialShader,
                cx = sShadowBase.x,
                cy = sShadowBase.y,
                rx = rx * 1.42f,
                ry = ry * 1.38f,
                alpha = (165f * shadowAlphaScale.coerceIn(0.45f, 1.15f)).toInt().coerceIn(60, 210),
            )
        } else {
            fill.color = Color.argb(74, 34, 20, 12)
            cache.rectA.set(
                sShadowBase.x - rx * 0.90f,
                sShadowBase.y - ry * 0.88f,
                sShadowBase.x + rx * 0.90f,
                sShadowBase.y + ry * 0.88f,
            )
            canvas.drawOval(cache.rectA, fill)
        }

        // 3. Per-foot heavy grounded contact shadows matching exact stride placement & equipped feet shape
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
        val feetArchScale = when (loadout.equipment.feet?.visualVariant?.archetype) {
            null -> 0.72f
            VisualShapeArchetype.AEGIS_SIEGE -> 1.26f
            VisualShapeArchetype.PHANTOM_RECON -> 0.86f
            VisualShapeArchetype.SENTINEL_GYRO -> 1.14f
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> 1.00f
        }
        val footArmorScale = (1f + loadout.armorPlating.massFactor * 0.12f) * feetArchScale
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
        val hx = this.sunX
        val hy = this.sunY + this.viewY
        val hz = this.sunZ + this.viewZ
        val hLen = sqrt(hx * hx + hy * hy + hz * hz).coerceAtLeast(1e-5f)
        this.halfX = hx / hLen
        this.halfY = hy / hLen
        this.halfZ = hz / hLen
        this.activeProj = proj
        this.faceCount = 0
        applyCosmeticDesign(loadout.cosmeticDesign)

        val scale = proj.scale
        val bob = pose.bodyBobMeters
        val lean = pose.torsoLean
        val twist = pose.torsoTwist
        val activeBlend = pose.activePoseBlend
        val effKick = if (pose.fireRecoilKick > 0f) pose.fireRecoilKick else pose.fireRecoil
        val reload = pose.reloadProgress
        val reloadBell = if (reload > 0f) sin(reload * PI.toFloat()) else 0f

        solveSkeleton(bob, lean, twist, activeBlend, effKick, reload, reloadBell, pose, loadout)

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

        // 1. Emit complete layered industrial mech geometry with modular 5-slot equipment & weapon attachments
        val eq = loadout.equipment
        buildMechLegsAndFeet(pose, loadout.armorPlating, eq.legs, eq.feet)
        buildMechTorsoAndShoulders(twist, lean, bob, activeBlend, pose, loadout.armorPlating, eq.core, eq.arms)
        buildRearPowerHousing(twist, lean, bob, pose, loadout.armorPlating, eq.core)
        buildMechArmsAndAttachments(reloadBell, reload, loadout.armAttachment, eq.arms)
        buildSensorHeadAndRollCage(lean, bob, activeBlend, pose, loadout.armorPlating, eq.helmet)
        buildCosmeticSilhouetteAndPanels(twist, lean, bob, pose, loadout.armorPlating, activeCosmetic)
        buildEquippedRightWeapon(effKick, reload, loadout.weaponModel)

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

        // 4. Subtle radial visor & chest core optic aura (especially striking at twilight/night)
        val opticBloomAlpha = (24 + (activeNightFactor * 72f).toInt()).coerceIn(18, 96)
        val visorFacingScale = (0.55f + 0.45f * (-fwdY * 0.5f + 0.5f)).coerceIn(0.35f, 1.0f)
        val opticShader = cache.getOrCreateGlowShader(colOpticAmber)
        projJointScreen(jHead, sHeadTop)
        cache.drawRadialShaderEllipse(
            canvas = canvas,
            shader = opticShader,
            cx = sHeadTop.x + fwdX * 0.08f * scale,
            cy = sHeadTop.y + fwdY * 0.08f * proj.sinPitch * scale,
            rx = 0.24f * scale,
            ry = 0.18f * scale,
            alpha = (opticBloomAlpha * visorFacingScale).toInt(),
        )
        projJointScreen(jChest, sShoulderCenter)
        cache.drawRadialShaderEllipse(
            canvas = canvas,
            shader = cache.getOrCreateGlowShader(colStatusCyan),
            cx = sShoulderCenter.x + fwdX * 0.10f * scale,
            cy = sShoulderCenter.y + fwdY * 0.10f * proj.sinPitch * scale,
            rx = 0.20f * scale,
            ry = 0.16f * scale,
            alpha = (opticBloomAlpha * 0.85f).toInt(),
        )

        // 5. Weapon-specific muzzle blast & overhead reload progress arc
        drawWeaponEffects(canvas, proj, cache, fill, stroke, scale, effKick, reload, pose, loadout.weaponModel)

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

        // Broad angular industrial shoulders (expand outward smoothly under heavy armor & Aegis arms)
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
        jLShoulder.set(jChest.f - sinT * shHalfW, jChest.r - cosT * shHalfW, chestZ - 0.010f + shTiltZ)
        jRShoulder.set(jChest.f + sinT * shHalfW, jChest.r + cosT * shHalfW, chestZ - 0.010f - shTiltZ)

        // Right manipulator braced inward toward weapon muzzle line matching ProjectileSystem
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
        val effRecoil = recoil * recoilBoost
        val rHandF = 0.35f + activeBlend * 0.025f + rCarryF - effRecoil * 0.088f * backKickScale - reloadBell * 0.045f
        val rHandR = 0.255f + jChest.r * 0.20f + shExtra * 0.45f + effRecoil * 0.030f * sideTorqueScale + rotaryJitter - reloadBell * 0.055f
        val rHandZ = 1.13f + bob - pDrop * 0.78f + rCarryZ - activeBlend * 0.008f + effRecoil * 0.026f * climbScale - reloadBell * 0.055f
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
        val lIdleF = jLShoulder.f + pose.leftArmSwing * 0.22f + 0.065f + activeBlend * 0.040f + lBraceShiftF - effRecoil * 0.045f * braceKickScale
        val lIdleR = jLShoulder.r - (0.018f + activeBlend * 0.014f) + lFwdDrive * 0.015f - effRecoil * 0.022f * braceKickScale
        val lIdleZ = 0.915f + bob - pDrop * 0.72f + lFwdDrive * 0.135f + max(0f, -pose.leftArmSwing) * 0.055f + activeBlend * 0.030f + lBraceLiftZ + effRecoil * 0.038f * braceKickScale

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

        val muzzleExtraLen = if (weapon.isDefault) {
            0f
        } else {
            ((weapon.shape.barrelLengthScale - 1.0f) * 0.58f).coerceIn(-0.14f, 0.30f) +
                if (weapon.shape.muzzle == WeaponMuzzleStyle.SUPPRESSOR_LONG) 0.06f else 0f
        }
        val gunPitch = effRecoil * 0.095f * climbScale - reloadBell * 0.20f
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
    // Set / Rarity Visual Helpers
    // -------------------------------------------------------------------------
    private fun applyCosmeticDesign(design: MechCosmeticDesign) {
        activeCosmetic = design
        activeMaterial = design.material
        if (design.isDefault) {
            colMechYellow = baseMechYellow
            colMechYellowHi = baseMechYellowHi
            colMechYellowWear = baseMechYellowWear
            colCharcoal = baseCharcoal
            colCharcoalDark = baseCharcoalDark
            colCharcoalPanel = baseCharcoalPanel
            colSteel = baseSteel
            colSteelBright = baseSteelBright
            colSteelDark = baseSteelDark
            colOpticAmber = baseOpticAmber
            colStatusCyan = baseStatusCyan
        } else {
            val p = design.palette
            colMechYellow = p.primary
            colMechYellowHi = p.highlight
            colMechYellowWear = p.primaryWear
            colCharcoal = p.chassis
            colCharcoalDark = p.chassisDark
            colCharcoalPanel = p.panel
            colSteel = p.metal
            colSteelBright = p.metalBright
            colSteelDark = p.metalDark
            colOpticAmber = p.accent
            colStatusCyan = p.accent
        }
    }

    private fun setPrimaryColor(item: EquipmentInstance?, armor: ArmorPlating): Int {
        if (item == null) return colCharcoalDark
        if (!activeCosmetic.isDefault) return colMechYellow
        return when (item.set) {
            EquipmentSet.VANGUARD -> if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colJuggernautPlate else colMechYellow
            EquipmentSet.AEGIS -> colAegisSlate
            EquipmentSet.PHANTOM -> colPhantomBody
            EquipmentSet.SENTINEL -> colSentinelOlive
        }
    }

    private fun setHighlightColor(item: EquipmentInstance?, armor: ArmorPlating): Int {
        if (item == null) return colSteelDark
        if (!activeCosmetic.isDefault) return colMechYellowHi
        return when (item.set) {
            EquipmentSet.VANGUARD -> if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colMechYellow else colMechYellowHi
            EquipmentSet.AEGIS -> colAegisTrim
            EquipmentSet.PHANTOM -> colPhantomDark
            EquipmentSet.SENTINEL -> colSentinelLight
        }
    }

    private fun setAccentColor(item: EquipmentInstance?): Int {
        if (item == null) return colSteelDark
        if (!activeCosmetic.isDefault) return colOpticAmber
        return when (item.set) {
            EquipmentSet.VANGUARD -> colOpticAmber
            EquipmentSet.AEGIS -> colSiegeHazard
            EquipmentSet.PHANTOM -> colPhantomCyan
            EquipmentSet.SENTINEL -> colSentinelEmerald
        }
    }

    private fun rarityTrimColor(item: EquipmentInstance?): Int {
        if (item == null) return colSteelDark
        return when (item.rarity) {
            EquipmentRarity.COMMON -> colSteelDark
            EquipmentRarity.UNCOMMON -> colSentinelEmerald
            EquipmentRarity.RARE -> colRarityRare
            EquipmentRarity.EPIC -> colRarityEpic
            EquipmentRarity.LEGENDARY -> colRarityLegend
            EquipmentRarity.MYTHIC -> colRarityMythic
        }
    }

    // -------------------------------------------------------------------------
    // Geometry Builders (5-Slot Modular Industrial Humanoid Mech)
    // -------------------------------------------------------------------------
    private fun buildMechLegsAndFeet(
        pose: CharacterPose,
        armor: ArmorPlating,
        legsItem: EquipmentInstance?,
        feetItem: EquipmentInstance?,
    ) {
        buildMechLeg(jLHip, jLKnee, jLAnkle, sideSign = -1f, footPitch = pose.leftFootPitch, armor = armor, legsItem = legsItem, feetItem = feetItem)
        buildMechLeg(jRHip, jRKnee, jRAnkle, sideSign = 1f, footPitch = pose.rightFootPitch, armor = armor, legsItem = legsItem, feetItem = feetItem)
    }

    private fun buildMechLeg(
        hip: Vec3,
        knee: Vec3,
        ankle: Vec3,
        sideSign: Float,
        footPitch: Float,
        armor: ArmorPlating,
        legsItem: EquipmentInstance?,
        feetItem: EquipmentInstance?,
    ) {
        val legsArch = legsItem?.visualVariant?.archetype
        val legsPri = setPrimaryColor(legsItem, armor)
        val legsHi = setHighlightColor(legsItem, armor)
        val legsAcc = setAccentColor(legsItem)
        val legsTier = legsItem?.rarity?.visualTier ?: 0
        val legsRarityCol = rarityTrimColor(legsItem)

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
            0.060f, 0.058f,
            0.052f, 0.050f,
            6, colCharcoalDark, 0.90f, edgeNone, 0f, capStart = false, capEnd = false,
        )
        emitTaperedPrism(
            hip.f - 0.048f, hip.r + sideSign * 0.036f, hip.z - 0.03f,
            knee.f - 0.045f, knee.r + sideSign * 0.032f, knee.z + 0.03f,
            0.020f, 0.020f,
            0.016f, 0.016f,
            4, colSteel, 1.02f, edgeNone, 0.002f, capStart = true, capEnd = true,
        )

        // 3. Modular Thigh & Knee & Lower Leg Geometry
        val thMidAF = hip.f + (knee.f - hip.f) * 0.14f
        val thMidAR = hip.r + (knee.r - hip.r) * 0.14f
        val thMidAZ = hip.z + (knee.z - hip.z) * 0.14f
        val thMidBF = hip.f + (knee.f - hip.f) * 0.80f
        val thMidBR = hip.r + (knee.r - hip.r) * 0.80f
        val thMidBZ = hip.z + (knee.z - hip.z) * 0.80f
        val thMidF = (thMidAF + thMidBF) * 0.5f
        val thMidR = (thMidAR + thMidBR) * 0.5f
        val thMidZ = (thMidAZ + thMidBZ) * 0.5f

        val grAF = knee.f + (ankle.f - knee.f) * 0.18f
        val grAZ = knee.z + (ankle.z - knee.z) * 0.18f
        val grBF = knee.f + (ankle.f - knee.f) * 0.84f
        val grBZ = knee.z + (ankle.z - knee.z) * 0.84f

        // Base shin hydraulic core
        emitTaperedPrism(
            knee.f, knee.r, knee.z - 0.01f,
            ankle.f, ankle.r, ankle.z + 0.02f,
            0.054f, 0.052f,
            0.046f, 0.044f,
            6, colCharcoalDark, 0.90f, edgeNone, 0f, capStart = false, capEnd = false,
        )

        // Knee mechanical axle housing
        emitTaperedPrism(
            knee.f, knee.r - sideSign * 0.082f, knee.z,
            knee.f, knee.r + sideSign * 0.082f, knee.z,
            0.068f, 0.068f,
            0.068f, 0.068f,
            6, colCharcoal, 0.94f, edgeCrisp, 0.004f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            knee.f, knee.r - sideSign * 0.090f, knee.z,
            knee.f, knee.r + sideSign * 0.090f, knee.z,
            0.036f, 0.036f,
            0.036f, 0.036f,
            6, colSteelBright, 1.04f, edgeSubtle, 0.006f, capStart = true, capEnd = true,
        )

        when (legsArch) {
            null -> {
                // Unequipped bare hydraulic skeleton: exposed silver twin damper tubes only
                emitTaperedPrism(
                    hip.f + 0.025f, hip.r, hip.z - 0.05f,
                    knee.f + 0.020f, knee.r, knee.z + 0.04f,
                    0.018f, 0.018f,
                    0.015f, 0.015f,
                    4, colSteel, 1.01f, edgeSubtle, 0.003f, capStart = true, capEnd = true,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                val thScale = 1f + armor.massFactor * 0.18f
                emitTaperedPrism(
                    thMidAF, thMidAR, thMidAZ,
                    thMidBF, thMidBR, thMidBZ,
                    0.116f * thScale, 0.106f * thScale,
                    0.094f * thScale, 0.088f * thScale,
                    4, legsPri, 0.99f, edgeSubtle, 0.003f, capStart = true, capEnd = true,
                )
                emitOrientedBoxLocal(
                    thMidF, thMidR + sideSign * (0.096f + armor.massFactor * 0.022f), thMidZ,
                    0.056f + armor.massFactor * 0.018f, 0.018f + armor.massFactor * 0.012f, 0.072f + armor.massFactor * 0.022f,
                    0.050f + armor.massFactor * 0.016f, 0.016f + armor.massFactor * 0.010f,
                    colCharcoalPanel, 0.97f, edgeCrisp, 0.006f,
                )
                // Classic angled knee guard
                emitOrientedBoxLocal(
                    knee.f + 0.064f + armor.massFactor * 0.016f, knee.r, knee.z + 0.008f,
                    0.036f + armor.massFactor * 0.014f, 0.068f + armor.massFactor * 0.018f, 0.064f + armor.massFactor * 0.016f,
                    0.028f + armor.massFactor * 0.010f, 0.056f + armor.massFactor * 0.014f,
                    legsHi, 1.03f, edgeCrisp, 0.008f,
                )
                // Classic armored shin greaves
                val shinScale = 1f + armor.massFactor * 0.22f
                emitTaperedPrism(
                    grAF, knee.r, grAZ,
                    grBF, ankle.r, grBZ,
                    0.088f * shinScale, 0.084f * shinScale,
                    0.072f * shinScale, 0.068f * shinScale,
                    4, colCharcoalPanel, 0.97f, edgeCrisp, 0.003f, capStart = true, capEnd = true,
                )
                emitOrientedBoxLocal(
                    (grAF + grBF) * 0.5f + 0.052f, ankle.r, (grAZ + grBZ) * 0.5f + 0.01f,
                    0.024f, 0.056f, 0.092f,
                    0.020f, 0.048f,
                    legsPri, 0.99f, edgeSubtle, 0.006f,
                )
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                // Wide flared thigh tasset skirts + heavy bulk thigh armor
                emitTaperedPrism(
                    thMidAF, thMidAR, thMidAZ,
                    thMidBF, thMidBR, thMidBZ,
                    0.138f, 0.132f,
                    0.118f, 0.114f,
                    4, legsPri, 0.98f, edgeCrisp, 0.004f, capStart = true, capEnd = true,
                )
                emitOrientedBoxLocal(
                    thMidF + 0.012f, thMidR + sideSign * 0.138f, thMidZ + 0.016f,
                    0.072f, 0.024f, 0.106f,
                    0.062f, 0.018f,
                    legsHi, 1.02f, edgeCrisp, 0.008f,
                )
                // Heavy protruding wedge siege knee ram shield
                emitFrustumBox(
                    knee.f + 0.036f, knee.f + 0.128f,
                    knee.r - 0.092f, knee.r + 0.092f,
                    knee.z - 0.078f, knee.z + 0.086f,
                    knee.f + 0.046f, knee.f + 0.102f,
                    knee.r - 0.074f, knee.r + 0.074f,
                    legsPri, 1.03f, edgeCrisp, 0.009f,
                )
                emitOrientedBoxLocal(
                    knee.f + 0.126f, knee.r, knee.z + 0.004f,
                    0.014f, 0.056f, 0.054f,
                    0.010f, 0.048f,
                    legsAcc, 1.04f, edgeCrisp, 0.011f,
                )
                // Thick armored pillar shin greaves + outer flank armor slabs
                emitTaperedPrism(
                    grAF, knee.r, grAZ,
                    grBF, ankle.r, grBZ,
                    0.112f, 0.108f,
                    0.102f, 0.098f,
                    4, legsPri, 0.98f, edgeCrisp, 0.004f, capStart = true, capEnd = true,
                )
                emitOrientedBoxLocal(
                    (grAF + grBF) * 0.5f, ankle.r + sideSign * 0.108f, (grAZ + grBZ) * 0.5f,
                    0.062f, 0.022f, 0.108f,
                    0.054f, 0.016f,
                    legsHi, 1.01f, edgeCrisp, 0.008f,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Cutaway slim thigh cowl exposing twin chrome actuator pistons
                emitTaperedPrism(
                    thMidAF, thMidAR, thMidAZ,
                    thMidBF, thMidBR, thMidBZ,
                    0.084f, 0.074f,
                    0.068f, 0.062f,
                    6, legsPri, 0.98f, edgeSubtle, 0.003f, capStart = true, capEnd = true,
                )
                emitTaperedPrism(
                    hip.f + 0.042f, hip.r + sideSign * 0.042f, hip.z - 0.04f,
                    knee.f + 0.036f, knee.r + sideSign * 0.038f, knee.z + 0.04f,
                    0.018f, 0.018f,
                    0.015f, 0.015f,
                    4, colSteelBright, 1.05f, edgeNone, 0.005f, capStart = true, capEnd = true,
                )
                // Sharp upward-swept aerodynamic knee blade fin
                emitTaperedPrism(
                    knee.f + 0.035f, knee.r, knee.z - 0.018f,
                    knee.f + 0.132f, knee.r, knee.z + 0.102f,
                    0.038f, 0.028f,
                    0.014f, 0.012f,
                    4, legsPri, 1.04f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
                )
                // Slim sprint calf strut with swept rear vent fin
                emitTaperedPrism(
                    grAF, knee.r, grAZ,
                    grBF, ankle.r, grBZ,
                    0.068f, 0.062f,
                    0.052f, 0.048f,
                    6, legsPri, 0.99f, edgeSubtle, 0.004f, capStart = true, capEnd = true,
                )
                emitTaperedPrism(
                    grAF - 0.038f, knee.r, grAZ + 0.02f,
                    grAF - 0.088f, knee.r, grAZ - 0.09f,
                    0.022f, 0.014f,
                    0.010f, 0.008f,
                    4, legsAcc, 1.08f, edgeNone, 0.008f, capStart = true, capEnd = true, emissive = true,
                )
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                // Layered chevron thigh armor + outer canister cell
                emitTaperedPrism(
                    thMidAF, thMidAR, thMidAZ,
                    thMidBF, thMidBR, thMidBZ,
                    0.108f, 0.098f,
                    0.086f, 0.080f,
                    6, legsPri, 1.00f, edgeSubtle, 0.003f, capStart = true, capEnd = true,
                )
                emitTaperedPrism(
                    thMidF - 0.01f, thMidR + sideSign * 0.098f, thMidZ + 0.05f,
                    thMidF - 0.01f, thMidR + sideSign * 0.098f, thMidZ - 0.06f,
                    0.028f, 0.028f,
                    0.026f, 0.026f,
                    6, legsAcc, 1.08f, edgeSubtle, 0.007f, capStart = true, capEnd = true, emissive = true,
                )
                // Double-ringed gimbal knee housing with glowing emerald axle core
                emitTaperedPrism(
                    knee.f, knee.r - sideSign * 0.102f, knee.z,
                    knee.f, knee.r + sideSign * 0.102f, knee.z,
                    0.024f, 0.024f,
                    0.024f, 0.024f,
                    6, legsAcc, 1.10f, edgeNone, 0.008f, capStart = true, capEnd = true, emissive = true,
                )
                emitTaperedPrism(
                    knee.f + 0.045f, knee.r, knee.z - 0.03f,
                    knee.f + 0.088f, knee.r, knee.z + 0.05f,
                    0.044f, 0.058f,
                    0.034f, 0.048f,
                    6, legsHi, 1.02f, edgeCrisp, 0.009f, capStart = true, capEnd = true,
                )
                // Hexagonal shin greave + twin rear shock absorbers
                emitTaperedPrism(
                    grAF, knee.r, grAZ,
                    grBF, ankle.r, grBZ,
                    0.084f, 0.080f,
                    0.070f, 0.066f,
                    6, legsPri, 0.99f, edgeCrisp, 0.004f, capStart = true, capEnd = true,
                )
                for (rSign in -1..1 step 2) {
                    emitTaperedPrism(
                        knee.f - 0.058f, knee.r + rSign * 0.034f, knee.z - 0.02f,
                        ankle.f - 0.054f, ankle.r + rSign * 0.030f, ankle.z + 0.04f,
                        0.018f, 0.018f,
                        0.016f, 0.016f,
                        4, colSteelBright, 1.03f, edgeNone, 0.005f, capStart = true, capEnd = true,
                    )
                }
            }
        }

        // Rear silver calf hydraulic piston rod (all except Sentinel which adds twin shocks)
        if (legsArch != VisualShapeArchetype.SENTINEL_GYRO) {
            emitTaperedPrism(
                knee.f - 0.058f, knee.r, knee.z - 0.03f,
                ankle.f - 0.052f, ankle.r, ankle.z + 0.04f,
                0.020f, 0.020f,
                0.018f, 0.018f,
                4, colSteel, 1.02f, edgeNone, 0.003f, capStart = true, capEnd = true,
            )
        }

        // Higher-rarity visual trim on legs (Rare+ metallic inlay, Legendary+ glowing knee crest)
        if (legsTier >= 3) {
            emitOrientedBoxLocal(
                thMidF + 0.068f, thMidR + sideSign * 0.058f, thMidZ,
                0.016f, 0.018f, 0.055f,
                0.014f, 0.014f,
                legsRarityCol, 1.08f, edgeNone, 0.010f, emissive = legsTier >= 5,
            )
        }

        // 4. Articulated Ankle Drum + Modular Grounded Feet Geometry
        val feetArch = feetItem?.visualVariant?.archetype
        val feetPri = setPrimaryColor(feetItem, armor)
        val feetHi = setHighlightColor(feetItem, armor)
        val feetAcc = setAccentColor(feetItem)
        val feetTier = feetItem?.rarity?.visualTier ?: 0
        val feetRarityCol = rarityTrimColor(feetItem)

        val clampedPitch = footPitch.coerceIn(-0.26f, 0.32f)
        val bootBaseZ = max(0f, ankle.z - 0.115f)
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

        when (feetArch) {
            null -> {
                // Bare minimalist steel peg skid
                emitFrustumBox(
                    ankle.f - 0.075f, ankle.f + 0.115f,
                    ankle.r - 0.056f, ankle.r + 0.056f,
                    heelSoleZ, heelSoleZ + 0.042f,
                    ankle.f - 0.060f, ankle.f + 0.092f,
                    ankle.r - 0.048f, ankle.r + 0.048f,
                    colSteelDark, 0.94f, edgeCrisp, 0.004f,
                    topExtraZ = toeSlopeDelta,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                val heelF = ankle.f - 0.105f
                val toeF = ankle.f + 0.180f
                emitFrustumBox(
                    heelF, toeF,
                    ankle.r - 0.096f, ankle.r + 0.096f,
                    heelSoleZ, heelSoleZ + 0.054f,
                    heelF + 0.006f, toeF - 0.004f,
                    ankle.r - 0.092f, ankle.r + 0.092f,
                    colCharcoalDark, 0.88f, edgeCrisp, 0.004f,
                    topExtraZ = toeSlopeDelta,
                )
                emitFrustumBox(
                    heelF + 0.008f, toeF - 0.008f,
                    ankle.r - 0.088f, ankle.r + 0.088f,
                    heelSoleZ + 0.052f, heelSoleZ + 0.070f,
                    heelF + 0.010f, toeF - 0.010f,
                    ankle.r - 0.084f, ankle.r + 0.084f,
                    colSteelDark, 0.96f, edgeSubtle, 0.005f,
                    topExtraZ = toeSlopeDelta * 0.90f,
                )
                emitFrustumBox(
                    heelF + 0.012f, toeF - 0.045f,
                    ankle.r - 0.078f, ankle.r + 0.078f,
                    heelSoleZ + 0.068f, ankle.z + 0.022f + heelLift * 0.35f,
                    heelF + 0.022f, ankle.f + 0.078f,
                    ankle.r - 0.066f, ankle.r + 0.066f,
                    feetPri, 0.99f, edgeSubtle, 0.006f,
                    topExtraZ = toeSlopeDelta * 0.60f,
                )
                emitFrustumBox(
                    toeF - 0.058f, toeF + 0.014f,
                    ankle.r - 0.082f, ankle.r + 0.082f,
                    heelSoleZ + 0.054f + toeSlopeDelta * 0.72f, heelSoleZ + 0.112f + toeSlopeDelta * 0.80f,
                    toeF - 0.050f, toeF - 0.008f,
                    ankle.r - 0.068f, ankle.r + 0.068f,
                    colCharcoal, 0.96f, edgeCrisp, 0.007f,
                    topExtraZ = toeSlopeDelta * 0.25f,
                )
                emitFrustumBox(
                    heelF - 0.022f, heelF + 0.032f,
                    ankle.r - 0.068f, ankle.r + 0.068f,
                    heelSoleZ + 0.024f, heelSoleZ + 0.092f,
                    heelF - 0.012f, heelF + 0.032f,
                    ankle.r - 0.058f, ankle.r + 0.058f,
                    colCharcoalPanel, 0.94f, edgeSubtle, 0.005f,
                )
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                // Extra-wide flared siege anchor base + heavy dozer toe cleats + twin rear heel anchors
                val heelF = ankle.f - 0.135f
                val toeF = ankle.f + 0.205f
                emitFrustumBox(
                    heelF, toeF,
                    ankle.r - 0.134f, ankle.r + 0.134f,
                    heelSoleZ, heelSoleZ + 0.072f,
                    heelF + 0.012f, toeF - 0.010f,
                    ankle.r - 0.122f, ankle.r + 0.122f,
                    colCharcoalDark, 0.88f, edgeCrisp, 0.004f,
                    topExtraZ = toeSlopeDelta,
                )
                emitFrustumBox(
                    heelF + 0.016f, toeF - 0.025f,
                    ankle.r - 0.112f, ankle.r + 0.112f,
                    heelSoleZ + 0.070f, ankle.z + 0.036f + heelLift * 0.35f,
                    heelF + 0.026f, ankle.f + 0.096f,
                    ankle.r - 0.092f, ankle.r + 0.092f,
                    feetPri, 1.00f, edgeCrisp, 0.006f,
                    topExtraZ = toeSlopeDelta * 0.55f,
                )
                // Heavy angled dozer bumper cleat at toe
                emitFrustumBox(
                    toeF - 0.052f, toeF + 0.032f,
                    ankle.r - 0.126f, ankle.r + 0.126f,
                    heelSoleZ + 0.038f + toeSlopeDelta * 0.72f, heelSoleZ + 0.124f + toeSlopeDelta * 0.85f,
                    toeF - 0.042f, toeF + 0.006f,
                    ankle.r - 0.104f, ankle.r + 0.104f,
                    feetHi, 1.02f, edgeCrisp, 0.008f,
                    topExtraZ = toeSlopeDelta * 0.30f,
                )
                // Rear hydraulic stabilizer anchor
                emitFrustumBox(
                    heelF - 0.048f, heelF + 0.032f,
                    ankle.r - 0.102f, ankle.r + 0.102f,
                    heelSoleZ + 0.012f, heelSoleZ + 0.106f,
                    heelF - 0.022f, heelF + 0.032f,
                    ankle.r - 0.082f, ankle.r + 0.082f,
                    feetAcc, 0.98f, edgeCrisp, 0.006f,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Sleek tapered chassis with split dual articulated toe talons + swept-back heel spur
                val heelF = ankle.f - 0.090f
                val toeF = ankle.f + 0.218f
                emitFrustumBox(
                    heelF, ankle.f + 0.095f,
                    ankle.r - 0.072f, ankle.r + 0.072f,
                    heelSoleZ, heelSoleZ + 0.044f,
                    heelF + 0.010f, ankle.f + 0.082f,
                    ankle.r - 0.064f, ankle.r + 0.064f,
                    feetPri, 0.96f, edgeCrisp, 0.004f,
                    topExtraZ = toeSlopeDelta * 0.4f,
                )
                // Split twin forward-pointing claw talons with visible center notch
                for (clawSide in -1..1 step 2) {
                    val cR = ankle.r + clawSide * 0.044f
                    emitTaperedPrism(
                        ankle.f + 0.075f, cR, heelSoleZ + 0.032f + toeSlopeDelta * 0.45f,
                        toeF, cR + clawSide * 0.012f, heelSoleZ + 0.018f + toeSlopeDelta,
                        0.032f, 0.024f,
                        0.014f, 0.014f,
                        4, colSteelBright, 1.03f, edgeCrisp, 0.007f, capStart = true, capEnd = true,
                    )
                }
                // Swept agile rear heel spur
                emitTaperedPrism(
                    heelF + 0.020f, ankle.r, heelSoleZ + 0.042f,
                    heelF - 0.078f, ankle.r, heelSoleZ + 0.078f,
                    0.028f, 0.038f,
                    0.012f, 0.018f,
                    4, feetAcc, 1.05f, edgeSubtle, 0.007f, capStart = true, capEnd = true, emissive = true,
                )
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                // Wide tri-pad stabilizer foot with twin lateral outrigger pads
                val heelF = ankle.f - 0.115f
                val toeF = ankle.f + 0.185f
                emitFrustumBox(
                    heelF, toeF,
                    ankle.r - 0.082f, ankle.r + 0.082f,
                    heelSoleZ, heelSoleZ + 0.056f,
                    heelF + 0.008f, toeF - 0.008f,
                    ankle.r - 0.074f, ankle.r + 0.074f,
                    colCharcoalDark, 0.90f, edgeCrisp, 0.004f,
                    topExtraZ = toeSlopeDelta,
                )
                emitFrustumBox(
                    heelF + 0.015f, toeF - 0.022f,
                    ankle.r - 0.070f, ankle.r + 0.070f,
                    heelSoleZ + 0.054f, ankle.z + 0.024f + heelLift * 0.35f,
                    heelF + 0.022f, ankle.f + 0.082f,
                    ankle.r - 0.060f, ankle.r + 0.060f,
                    feetPri, 1.00f, edgeCrisp, 0.006f,
                    topExtraZ = toeSlopeDelta * 0.6f,
                )
                // Twin lateral tri-pad stabilizer outriggers left & right of ankle
                for (padSide in -1..1 step 2) {
                    emitFrustumBox(
                        ankle.f - 0.055f, ankle.f + 0.078f,
                        ankle.r + padSide * 0.072f, ankle.r + padSide * 0.128f,
                        heelSoleZ, heelSoleZ + 0.058f,
                        ankle.f - 0.045f, ankle.f + 0.062f,
                        ankle.r + padSide * 0.072f, ankle.r + padSide * 0.114f,
                        feetHi, 1.01f, edgeCrisp, 0.007f,
                        topExtraZ = toeSlopeDelta * 0.35f,
                    )
                }
                emitOrientedBoxLocal(
                    ankle.f + 0.082f, ankle.r, heelSoleZ + 0.074f + toeSlopeDelta * 0.55f,
                    0.014f, 0.046f, 0.012f,
                    0.012f, 0.040f,
                    feetAcc, 1.08f, edgeNone, 0.009f, emissive = true,
                )
            }
        }

        if (feetTier >= 4) {
            emitOrientedBoxLocal(
                ankle.f + 0.025f, ankle.r + sideSign * 0.068f, heelSoleZ + 0.066f,
                0.042f, 0.012f, 0.012f,
                0.036f, 0.010f,
                feetRarityCol, 1.08f, edgeNone, 0.009f, emissive = feetTier >= 5,
            )
        }
    }

    private fun buildMechTorsoAndShoulders(
        twist: Float,
        lean: Float,
        bob: Float,
        activeBlend: Float,
        pose: CharacterPose,
        armor: ArmorPlating,
        coreItem: EquipmentInstance?,
        armsItem: EquipmentInstance?,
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

        val coreArch = coreItem?.visualVariant?.archetype
        val corePri = setPrimaryColor(coreItem, armor)
        val coreHi = setHighlightColor(coreItem, armor)
        val coreAcc = setAccentColor(coreItem)
        val coreTier = coreItem?.rarity?.visualTier ?: 0
        val coreRarityCol = rarityTrimColor(coreItem)

        // 1. Armored Charcoal Pelvis Block & Hydraulic Waist Turret Ring
        emitTwistedFrustum(
            0f, pelvisZ - 0.075f, 0.145f, 0.205f, pelvisYaw,
            jWaist.f, waistZ + 0.02f, 0.125f, 0.180f, twist * 0.45f,
            colCharcoal, 0.92f, edgeCrisp, 0f,
            centerR0 = pelvisR, centerR1 = jWaist.r,
        )
        emitOrientedBoxLocal(
            0.142f, pelvisR, pelvisZ - 0.015f,
            0.032f, 0.088f, 0.086f,
            0.028f, 0.096f,
            if (coreItem != null) corePri else colCharcoalDark, 0.97f, edgeSubtle, 0.006f,
        )
        emitTwistedFrustum(
            jWaist.f * 0.72f, waistZ - 0.022f, 0.132f, 0.188f, twist * 0.4f,
            jWaist.f * 0.90f, waistZ + 0.028f, 0.136f, 0.194f, twist * 0.55f,
            colSteelDark, 0.98f, edgeSubtle, 0.004f,
            centerR0 = jWaist.r, centerR1 = jWaist.r,
        )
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
        }

        // 2. Modular Torso Core Structure
        val archWidBonus = when (coreArch) {
            null -> -0.048f
            VisualShapeArchetype.AEGIS_SIEGE -> 0.044f
            VisualShapeArchetype.PHANTOM_RECON -> -0.022f
            VisualShapeArchetype.SENTINEL_GYRO -> 0.012f
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> 0f
        }
        val archFwdBonus = when (coreArch) {
            null -> -0.036f
            VisualShapeArchetype.AEGIS_SIEGE -> 0.042f
            VisualShapeArchetype.PHANTOM_RECON -> 0.016f
            VisualShapeArchetype.SENTINEL_GYRO -> 0.014f
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> 0f
        }
        val armorWid = armor.massFactor * 0.034f + archWidBonus
        val armorFwd = armor.massFactor * 0.028f + archFwdBonus
        val chestHalfR = (0.268f + activeBlend * 0.010f + armorWid).coerceAtLeast(0.18f)
        val chestHalfF = (0.192f + armorFwd).coerceAtLeast(0.13f)

        emitTwistedFrustum(
            jWaist.f, waistZ + 0.015f, (0.142f + armorFwd * 0.5f).coerceAtLeast(0.10f), (0.192f + armorWid * 0.5f).coerceAtLeast(0.14f), twist * 0.45f,
            jChest.f, chestZ + 0.110f, chestHalfF, chestHalfR, twist,
            colCharcoal, 0.96f, edgeCrisp, 0.002f,
            centerR0 = jWaist.r, centerR1 = chestR,
        )

        when (coreArch) {
            null -> {
                // Exposed bare spine & hydraulic chest crossbars when Core is unequipped
                emitOrientedBoxLocal(
                    rotF(chestHalfF + 0.010f, 0f), rotR(chestHalfF + 0.010f, 0f), chestZ + 0.015f,
                    0.016f, 0.088f, 0.072f,
                    0.014f, 0.078f,
                    colSteelDark, 0.96f, edgeCrisp, 0.008f,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                emitTwistedFrustum(
                    jChest.f + 0.025f, waistZ + 0.065f, 0.144f + armorFwd * 0.7f, 0.212f + armorWid * 0.7f, twist * 0.65f,
                    jChest.f + 0.022f, chestZ + 0.098f, chestHalfF + 0.012f, chestHalfR + 0.008f, twist,
                    corePri, 1.01f, edgeCrisp, 0.005f,
                    centerR0 = chestR, centerR1 = chestR,
                )
                emitTwistedFrustum(
                    jChest.f + 0.012f, chestZ + 0.072f, chestHalfF, chestHalfR, twist,
                    jNeckBase.f, chestZ + 0.148f + armor.massFactor * 0.018f, 0.146f + armorFwd * 0.5f, 0.205f + armorWid * 0.5f, twist * 0.95f,
                    coreHi, 1.03f, edgeSubtle, 0.007f,
                    centerR0 = chestR, centerR1 = jNeckBase.r,
                )
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                // Heavy citadel hull + angled V-prow bulkhead + twin vertical ram ribs + armored gorget
                emitTwistedFrustum(
                    jChest.f + 0.030f, waistZ + 0.055f, chestHalfF * 0.85f, chestHalfR * 0.86f, twist * 0.65f,
                    jChest.f + 0.032f, chestZ + 0.105f, chestHalfF + 0.024f, chestHalfR + 0.018f, twist,
                    corePri, 1.00f, edgeCrisp, 0.005f,
                    centerR0 = chestR, centerR1 = chestR,
                )
                emitOrientedBoxLocal(
                    rotF(chestHalfF + 0.034f, 0f), rotR(chestHalfF + 0.034f, 0f), chestZ + 0.005f,
                    0.042f, 0.210f, 0.128f,
                    0.028f, 0.180f,
                    coreHi, 1.03f, edgeCrisp, 0.011f,
                )
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        rotF(chestHalfF + 0.058f, side * 0.118f), rotR(chestHalfF + 0.058f, side * 0.118f), chestZ + 0.012f,
                        0.022f, 0.042f, 0.118f,
                        0.018f, 0.036f,
                        colSteelBright, 1.04f, edgeCrisp, 0.014f,
                    )
                }
                emitOrientedBoxLocal(
                    rotF(0.182f, 0f), rotR(0.182f, 0f), chestZ + 0.165f,
                    0.034f, 0.172f, 0.052f,
                    0.026f, 0.156f,
                    coreAcc, 1.03f, edgeCrisp, 0.013f,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Sculpted aero-chevron stealth cowl + side intake wings
                emitTwistedFrustum(
                    jChest.f + 0.035f, waistZ + 0.070f, 0.115f, 0.178f, twist * 0.65f,
                    jChest.f + 0.040f, chestZ + 0.100f, chestHalfF + 0.028f, chestHalfR + 0.006f, twist,
                    corePri, 1.02f, edgeCrisp, 0.005f,
                    centerR0 = chestR, centerR1 = chestR,
                )
                // Pointed stealth prow nose ridge
                emitFrustumBox(
                    rotF(chestHalfF - 0.01f, 0f), rotF(chestHalfF + 0.076f, 0f),
                    rotR(chestHalfF, 0f) - 0.095f, rotR(chestHalfF, 0f) + 0.095f,
                    chestZ - 0.065f, chestZ + 0.088f,
                    rotF(chestHalfF - 0.01f, 0f), rotF(chestHalfF + 0.046f, 0f),
                    rotR(chestHalfF, 0f) - 0.062f, rotR(chestHalfF, 0f) + 0.062f,
                    coreHi, 1.04f, edgeCrisp, 0.011f,
                )
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        rotF(0.085f, side * 0.215f), rotR(0.085f, side * 0.215f), chestZ + 0.045f,
                        0.068f, 0.024f, 0.048f,
                        0.056f, 0.018f,
                        coreAcc, 1.08f, edgeSubtle, 0.012f, emissive = true,
                    )
                }
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                // Hexagonal stabilizer chest shield framing central glowing Gyro Reactor Core
                emitTwistedFrustum(
                    jChest.f + 0.026f, waistZ + 0.065f, chestHalfF * 0.80f, chestHalfR * 0.85f, twist * 0.65f,
                    jChest.f + 0.024f, chestZ + 0.106f, chestHalfF + 0.016f, chestHalfR + 0.012f, twist,
                    corePri, 1.01f, edgeCrisp, 0.005f,
                    centerR0 = chestR, centerR1 = chestR,
                )
                // Prominent circular reactor housing + glowing emerald core disc on sternum
                emitTaperedPrism(
                    rotF(chestHalfF - 0.01f, 0f), rotR(chestHalfF - 0.01f, 0f), chestZ + 0.018f,
                    rotF(chestHalfF + 0.048f, 0f), rotR(chestHalfF + 0.048f, 0f), chestZ + 0.018f,
                    0.076f, 0.076f,
                    0.064f, 0.064f,
                    6, colCharcoalDark, 0.96f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
                )
                emitTaperedPrism(
                    rotF(chestHalfF + 0.040f, 0f), rotR(chestHalfF + 0.040f, 0f), chestZ + 0.018f,
                    rotF(chestHalfF + 0.056f, 0f), rotR(chestHalfF + 0.056f, 0f), chestZ + 0.018f,
                    0.042f, 0.042f,
                    0.040f, 0.040f,
                    6, coreAcc, 1.12f, edgeNone, 0.016f, capStart = false, capEnd = true, emissive = true,
                )
            }
        }

        // Modular Heavy Chest Reactive / Composite Prow Armor (honors legacy ArmorPlating tiers cleanly)
        when (armor) {
            ArmorPlating.STANDARD_CHASSIS -> Unit
            ArmorPlating.REINFORCED_BULWARK -> {
                emitOrientedBoxLocal(
                    rotF(0.214f + archFwdBonus, 0f), rotR(0.214f + archFwdBonus, 0f), chestZ + 0.015f,
                    0.028f, 0.168f, 0.092f,
                    0.022f, 0.148f,
                    coreHi, 1.05f, edgeCrisp, 0.012f,
                )
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        rotF(0.236f + archFwdBonus, side * 0.104f), rotR(0.236f + archFwdBonus, side * 0.104f), chestZ + 0.030f,
                        0.012f, 0.056f, 0.068f,
                        0.010f, 0.050f,
                        colSteelBright, 1.04f, edgeCrisp, 0.014f,
                    )
                }
            }
            ArmorPlating.JUGGERNAUT_SIEGE -> {
                emitOrientedBoxLocal(
                    rotF(0.226f + archFwdBonus, 0f), rotR(0.226f + archFwdBonus, 0f), chestZ - 0.015f,
                    0.038f, 0.215f, 0.122f,
                    0.030f, 0.188f,
                    colCharcoal, 0.96f, edgeCrisp, 0.011f,
                )
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        rotF(0.246f + archFwdBonus, side * 0.115f), rotR(0.246f + archFwdBonus, side * 0.115f), chestZ + 0.010f,
                        0.022f, 0.044f, 0.106f,
                        0.018f, 0.038f,
                        colSteel, 1.04f, edgeCrisp, 0.014f,
                    )
                }
            }
        }

        // Front Sternum Industrial Vent Grille (for Vanguard/null) + Rarity Chest Crest
        if (coreArch != VisualShapeArchetype.SENTINEL_GYRO && coreArch != VisualShapeArchetype.PHANTOM_RECON) {
            val frontOff = 0.202f + armorFwd
            emitOrientedBoxLocal(
                rotF(frontOff, 0f), rotR(frontOff, 0f), chestZ + 0.005f,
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
        }
        if (coreTier >= 4) {
            emitOrientedBoxLocal(
                rotF(chestHalfF + 0.028f, 0f), rotR(chestHalfF + 0.028f, 0f), chestZ + 0.116f,
                0.014f, 0.112f, 0.016f,
                0.012f, 0.098f,
                coreRarityCol, 1.08f, edgeNone, 0.017f, emissive = true,
            )
        }
        emitOrientedBoxLocal(
            rotF(0.214f + armorFwd, 0.072f), rotR(0.214f + armorFwd, 0.072f), chestZ + 0.068f,
            0.008f, 0.020f, 0.010f,
            0.006f, 0.018f,
            coreAcc, 1.08f, edgeNone, 0.017f, emissive = true,
        )

        // 3. Broad Angular Shoulders driven by ARMS Equipment Slot (+ ArmorPlating scale)
        val armsArch = armsItem?.visualVariant?.archetype
        val armsPri = setPrimaryColor(armsItem, armor)
        val armsHi = setHighlightColor(armsItem, armor)
        val armsAcc = setAccentColor(armsItem)
        val armsTier = armsItem?.rarity?.visualTier ?: 0
        val armsRarityCol = rarityTrimColor(armsItem)

        val lFlapSwing = pose.leftArmSwing * 0.018f + pose.clothLagF * 0.25f
        val rFlapSwing = pose.rightArmSwing * 0.014f + pose.clothLagF * 0.20f
        for (side in -1..1 step 2) {
            val swingAdj = if (side < 0) lFlapSwing else rFlapSwing
            val shBaseF = rotF(0f, side * (0.235f + armorWid * 0.6f))
            val shBaseR = rotR(0f, side * (0.235f + armorWid * 0.6f))
            val shSpanR = 0.392f + armor.massFactor * 0.088f
            val shOuterF = rotF(swingAdj * 0.45f, side * shSpanR)
            val shOuterR = rotR(swingAdj * 0.45f, side * shSpanR) + pose.clothLagR * 0.14f

            when (armsArch) {
                null -> {
                    // Minimal exposed steel shoulder yoke
                    emitTaperedPrism(
                        shBaseF, shBaseR, chestZ + 0.045f,
                        shOuterF, shOuterR - side * 0.045f, chestZ - 0.010f,
                        0.072f, 0.068f,
                        0.062f, 0.058f,
                        6, colCharcoalDark, 0.94f, edgeCrisp, 0.004f, capStart = true, capEnd = true,
                    )
                }
                VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                    emitTaperedPrism(
                        shBaseF, shBaseR, chestZ + 0.075f,
                        shOuterF, shOuterR - side * 0.032f, chestZ - 0.005f,
                        0.132f + armor.massFactor * 0.032f, 0.104f + armor.massFactor * 0.024f,
                        0.106f + armor.massFactor * 0.028f, 0.086f + armor.massFactor * 0.022f,
                        4, colCharcoal, 0.96f, edgeCrisp, 0.005f, capStart = true, capEnd = true,
                    )
                    val cowlOuterR = 0.415f + armor.massFactor * 0.095f
                    val cowlTopZ = chestZ + 0.148f + armor.massFactor * 0.068f
                    emitTaperedPrism(
                        rotF(0.006f, side * (0.215f + armorWid * 0.4f)), rotR(0.006f, side * (0.215f + armorWid * 0.4f)), cowlTopZ,
                        rotF(swingAdj * 0.45f, side * cowlOuterR), rotR(swingAdj * 0.45f, side * cowlOuterR) + pose.clothLagR * 0.14f, chestZ + 0.005f - armor.massFactor * 0.018f,
                        0.144f + armor.massFactor * 0.044f, 0.072f + armor.massFactor * 0.026f,
                        0.122f + armor.massFactor * 0.038f, 0.062f + armor.massFactor * 0.020f,
                        4, armsPri, 1.02f, edgeCrisp, 0.008f, capStart = true, capEnd = true,
                    )
                    emitTaperedPrism(
                        rotF(0.055f, side * 0.235f), rotR(0.055f, side * 0.235f), chestZ + 0.184f + armor.massFactor * 0.056f,
                        rotF(-0.055f, side * 0.235f), rotR(-0.055f, side * 0.235f), chestZ + 0.184f + armor.massFactor * 0.056f,
                        0.014f, 0.014f,
                        0.014f, 0.014f,
                        4, colSteel, 1.05f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
                    )
                }
                VisualShapeArchetype.AEGIS_SIEGE -> {
                    // Towering multi-tiered siege pauldrons with vertical outer bumper pods
                    val cowlOuterR = 0.495f + armor.massFactor * 0.075f
                    val cowlTopZ = chestZ + 0.228f + armor.massFactor * 0.042f
                    emitTaperedPrism(
                        shBaseF, shBaseR, chestZ + 0.095f,
                        rotF(swingAdj * 0.35f, side * cowlOuterR), rotR(swingAdj * 0.35f, side * cowlOuterR), chestZ - 0.035f,
                        0.175f, 0.132f,
                        0.148f, 0.112f,
                        4, armsPri, 1.01f, edgeCrisp, 0.006f, capStart = true, capEnd = true,
                    )
                    // Raised crest shield cap
                    emitOrientedBoxLocal(
                        rotF(0.006f, side * 0.355f), rotR(0.006f, side * 0.355f), cowlTopZ,
                        0.156f, 0.088f, 0.048f,
                        0.128f, 0.072f,
                        armsHi, 1.04f, edgeCrisp, 0.010f,
                    )
                    // Outer heavy vertical bastion bumper pod
                    emitOrientedBoxLocal(
                        shOuterF, shOuterR + side * 0.078f, chestZ - 0.012f,
                        0.116f, 0.032f, 0.128f,
                        0.098f, 0.024f,
                        armsAcc, 1.02f, edgeCrisp, 0.012f,
                    )
                }
                VisualShapeArchetype.PHANTOM_RECON -> {
                    // Swept upward aerodynamic blade shoulder fins
                    emitTaperedPrism(
                        shBaseF, shBaseR, chestZ + 0.045f,
                        rotF(-0.045f + swingAdj * 0.4f, side * 0.465f), rotR(-0.045f + swingAdj * 0.4f, side * 0.465f), chestZ + 0.215f,
                        0.105f, 0.052f,
                        0.052f, 0.026f,
                        4, armsPri, 1.03f, edgeCrisp, 0.008f, capStart = true, capEnd = true,
                    )
                    emitOrientedBoxLocal(
                        rotF(0.015f, side * 0.365f), rotR(0.015f, side * 0.365f), chestZ + 0.105f,
                        0.085f, 0.016f, 0.022f,
                        0.070f, 0.012f,
                        armsAcc, 1.09f, edgeNone, 0.011f, emissive = true,
                    )
                }
                VisualShapeArchetype.SENTINEL_GYRO -> {
                    // Domed octagonal shoulder caps with glowing emerald diagnostic ring
                    emitOctaRingFrustum(
                        shBaseF, chestZ - 0.035f, 0.132f, 0.124f,
                        rotF(swingAdj * 0.3f, side * 0.365f), chestZ + 0.155f, 0.110f, 0.105f,
                        armsPri, 1.02f, capBottom = true, capTop = true,
                        centerR = rotR(0f, side * 0.330f),
                    )
                    emitOrientedBoxLocal(
                        shOuterF, shOuterR + side * 0.018f, chestZ + 0.068f,
                        0.042f, 0.014f, 0.072f,
                        0.036f, 0.012f,
                        armsAcc, 1.08f, edgeNone, 0.012f, emissive = true,
                    )
                }
            }

            if (armsTier >= 4) {
                emitOrientedBoxLocal(
                    shOuterF, shOuterR + side * 0.026f, chestZ + 0.082f,
                    0.038f, 0.012f, 0.022f,
                    0.032f, 0.010f,
                    armsRarityCol, 1.08f, edgeNone, 0.013f, emissive = true,
                )
            }
        }
        @Suppress("UNUSED_EXPRESSION")
        lean; @Suppress("UNUSED_EXPRESSION")
        bob
    }

    private fun buildRearPowerHousing(
        twist: Float,
        lean: Float,
        bob: Float,
        pose: CharacterPose,
        armor: ArmorPlating,
        coreItem: EquipmentInstance?,
    ) {
        val bounce = pose.backpackBounce
        val pDrop = pose.pelvisDropMeters
        val leanFwd = lean * 0.25f
        val swayR = jChest.r + pose.backpackSwayR
        val swayTopR = swayR + pose.backpackRoll * 0.12f
        val baseF = -0.175f + leanFwd * 0.55f + pose.backpackLagF
        val packBackF = baseF - 0.215f
        val packBotZ = 1.060f + bob - pDrop * 0.88f + bounce * 0.85f
        val packTopZ = 1.545f + bob - pDrop * 0.86f + bounce

        val coreArch = coreItem?.visualVariant?.archetype
        val corePri = setPrimaryColor(coreItem, armor)
        val coreHi = setHighlightColor(coreItem, armor)
        val coreAcc = setAccentColor(coreItem)

        when (coreArch) {
            null -> {
                // Compact bare backup cell
                emitFrustumBox(
                    baseF - 0.115f, baseF,
                    swayR - 0.125f, swayR + 0.125f,
                    packBotZ + 0.08f, packTopZ - 0.08f,
                    baseF - 0.095f, baseF,
                    swayTopR - 0.110f, swayTopR + 0.110f,
                    colCharcoalDark, 0.92f, edgeCrisp, 0.002f,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                emitFrustumBox(
                    packBackF, baseF,
                    swayR - 0.205f, swayR + 0.205f,
                    packBotZ, packTopZ,
                    packBackF + 0.032f, baseF,
                    swayTopR - 0.188f, swayTopR + 0.188f,
                    colCharcoal, 0.96f, edgeCrisp, 0.002f,
                )
                emitFrustumBox(
                    packBackF + 0.006f, baseF + 0.010f,
                    swayTopR - 0.194f, swayTopR + 0.194f,
                    packTopZ - 0.105f, packTopZ + 0.038f,
                    packBackF + 0.044f, baseF + 0.010f,
                    swayTopR - 0.158f, swayTopR + 0.158f,
                    corePri, 1.02f, edgeSubtle, 0.006f,
                )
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
                }
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                // Broad citadel power pack + twin side armored thruster pods + heavy raised dorsal hood
                emitFrustumBox(
                    packBackF - 0.065f, baseF,
                    swayR - 0.245f, swayR + 0.245f,
                    packBotZ - 0.02f, packTopZ + 0.088f,
                    packBackF - 0.015f, baseF,
                    swayTopR - 0.215f, swayTopR + 0.215f,
                    corePri, 0.99f, edgeCrisp, 0.004f,
                )
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        packBackF - 0.035f, swayR + side * 0.265f, (packBotZ + packTopZ) * 0.50f,
                        0.086f, 0.044f, 0.185f,
                        0.072f, 0.034f,
                        coreHi, 1.02f, edgeCrisp, 0.009f,
                    )
                }
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Swept twin aerodynamic wing thrusters angled outward + glowing cyan exhaust nozzles
                emitFrustumBox(
                    packBackF + 0.035f, baseF,
                    swayR - 0.155f, swayR + 0.155f,
                    packBotZ + 0.04f, packTopZ - 0.02f,
                    packBackF + 0.055f, baseF,
                    swayTopR - 0.135f, swayTopR + 0.135f,
                    corePri, 0.99f, edgeCrisp, 0.003f,
                )
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        baseF - 0.04f, swayR + side * 0.12f, packTopZ - 0.04f,
                        packBackF - 0.135f, swayTopR + side * 0.305f, packTopZ + 0.145f,
                        0.068f, 0.028f,
                        0.036f, 0.016f,
                        4, coreHi, 1.02f, edgeCrisp, 0.008f, capStart = true, capEnd = true,
                    )
                    emitTaperedPrism(
                        packBackF - 0.02f, swayR + side * 0.14f, packBotZ + 0.14f,
                        packBackF - 0.095f, swayR + side * 0.17f, packBotZ + 0.08f,
                        0.034f, 0.034f,
                        0.026f, 0.026f,
                        6, coreAcc, 1.12f, edgeNone, 0.010f, capStart = true, capEnd = true, emissive = true,
                    )
                }
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                // Twin tall cylindrical battery/gyro capacitor canisters flanking central telemetry spine
                emitFrustumBox(
                    packBackF + 0.025f, baseF,
                    swayR - 0.135f, swayR + 0.135f,
                    packBotZ + 0.02f, packTopZ + 0.02f,
                    packBackF + 0.045f, baseF,
                    swayTopR - 0.125f, swayTopR + 0.125f,
                    colCharcoal, 0.96f, edgeCrisp, 0.003f,
                )
                for (side in -1..1 step 2) {
                    val cr = swayR + side * 0.165f
                    emitTaperedPrism(
                        packBackF + 0.015f, cr, packBotZ + 0.04f,
                        packBackF + 0.015f, cr, packTopZ + 0.125f,
                        0.068f, 0.068f,
                        0.064f, 0.064f,
                        8, corePri, 1.01f, edgeCrisp, 0.006f, capStart = true, capEnd = true,
                    )
                    emitTaperedPrism(
                        packBackF + 0.015f, cr, packTopZ + 0.105f,
                        packBackF + 0.015f, cr, packTopZ + 0.135f,
                        0.066f, 0.066f,
                        0.062f, 0.062f,
                        8, coreAcc, 1.10f, edgeNone, 0.009f, capStart = false, capEnd = true, emissive = true,
                    )
                }
            }
        }

        if (coreItem != null) {
            emitOrientedBoxLocal(
                packBackF - 0.014f, swayTopR, packTopZ - 0.165f,
                0.012f, 0.082f, 0.020f,
                0.010f, 0.074f,
                coreAcc, 1.09f, edgeSubtle, 0.010f, emissive = true,
            )
        }
        @Suppress("UNUSED_EXPRESSION")
        twist
    }

    private fun buildMechArmsAndAttachments(
        reloadBell: Float,
        reloadProgress: Float,
        armAttachment: ArmAttachment,
        armsItem: EquipmentInstance?,
    ) {
        buildMechArm(jLShoulder, jLElbow, jLHand, sideSign = -1f, isLeft = true, reloadBell = reloadBell, armAttachment = armAttachment, armsItem = armsItem)
        buildMechArm(jRShoulder, jRElbow, jRHand, sideSign = 1f, isLeft = false, reloadBell = reloadBell, armAttachment = armAttachment, armsItem = armsItem)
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
        armsItem: EquipmentInstance?,
    ) {
        val dirF = elbow.f - shoulder.f
        val dirR = elbow.r - shoulder.r
        val dirZ = elbow.z - shoulder.z
        val dLen = sqrt(dirF * dirF + dirR * dirR + dirZ * dirZ).coerceAtLeast(1e-4f)
        val uf = dirF / dLen; val ur = dirR / dLen; val uz = dirZ / dLen

        val armsArch = armsItem?.visualVariant?.archetype
        val armsPri = setPrimaryColor(armsItem, ArmorPlating.STANDARD_CHASSIS)
        val armsHi = setHighlightColor(armsItem, ArmorPlating.STANDARD_CHASSIS)
        val armsAcc = setAccentColor(armsItem)

        // 1. Shoulder Ball Joint
        emitOctaRingFrustum(
            shoulder.f, shoulder.z - 0.066f, 0.072f, 0.072f,
            shoulder.f, shoulder.z + 0.056f, 0.072f, 0.072f,
            colCharcoal, 0.92f, capBottom = true, capTop = true,
            centerR = shoulder.r,
        )

        // 2. Mechanical Upper Arm
        emitTaperedPrism(
            shoulder.f, shoulder.r, shoulder.z,
            elbow.f, elbow.r, elbow.z,
            0.054f, 0.052f,
            0.046f, 0.044f,
            6, colCharcoalDark, 0.92f, edgeNone, 0f, capStart = false, capEnd = false,
        )
        emitTaperedPrism(
            shoulder.f - 0.036f, shoulder.r + sideSign * 0.046f, shoulder.z,
            elbow.f - 0.036f, elbow.r + sideSign * 0.042f, elbow.z + 0.02f,
            0.018f, 0.018f,
            0.016f, 0.016f,
            4, colSteel, 1.03f, edgeNone, 0.002f, capStart = true, capEnd = true,
        )
        if (armsArch != null) {
            val bicepRad = when (armsArch) {
                VisualShapeArchetype.AEGIS_SIEGE -> 0.092f
                VisualShapeArchetype.PHANTOM_RECON -> 0.062f
                else -> 0.076f
            }
            emitTaperedPrism(
                shoulder.f + uf * 0.065f, shoulder.r + ur * 0.065f, shoulder.z + uz * 0.065f,
                elbow.f - uf * 0.042f, elbow.r - ur * 0.042f, elbow.z - uz * 0.042f,
                bicepRad, bicepRad * 0.95f,
                bicepRad * 0.88f, bicepRad * 0.84f,
                if (armsArch == VisualShapeArchetype.SENTINEL_GYRO) 6 else 4,
                if (armsArch == VisualShapeArchetype.AEGIS_SIEGE) armsPri else colCharcoalPanel,
                0.98f, edgeSubtle, 0.003f, capStart = true, capEnd = true,
            )
        }

        // 3. Articulated Mechanical Elbow Hinge Drum
        val fDirF = hand.f - elbow.f
        val fDirR = hand.r - elbow.r
        val fDirZ = hand.z - elbow.z
        val fLen = sqrt(fDirF * fDirF + fDirR * fDirR + fDirZ * fDirZ).coerceAtLeast(1e-4f)
        val ff = fDirF / fLen; val fr = fDirR / fLen; val fz = fDirZ / fLen

        val elbowSpread = if (armsArch == VisualShapeArchetype.SENTINEL_GYRO) 0.088f else 0.068f
        emitTaperedPrism(
            elbow.f, elbow.r - sideSign * elbowSpread, elbow.z,
            elbow.f, elbow.r + sideSign * elbowSpread, elbow.z,
            0.062f, 0.062f,
            0.062f, 0.062f,
            6, colCharcoal, 0.94f, edgeCrisp, 0.004f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            elbow.f, elbow.r - sideSign * (elbowSpread + 0.010f), elbow.z,
            elbow.f, elbow.r + sideSign * (elbowSpread + 0.010f), elbow.z,
            0.032f, 0.032f,
            0.032f, 0.032f,
            6, if (armsArch == VisualShapeArchetype.SENTINEL_GYRO) armsAcc else colSteelBright,
            1.04f, edgeNone, 0.006f, capStart = true, capEnd = true,
            emissive = armsArch == VisualShapeArchetype.SENTINEL_GYRO,
        )

        // 4. Modular Forearm Guard & Shields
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
        val bracerColor = when {
            armAttachment == ArmAttachment.TWIN_PLASMA_LANCE -> colPlasmaHousing
            armAttachment == ArmAttachment.HEAVY_SIEGE_GAUNTLET && !isLeft -> colSiegeHazard
            armsArch == null -> colCharcoalDark
            else -> armsPri
        }
        val bracerRad = when (armsArch) {
            null -> 0.050f
            VisualShapeArchetype.AEGIS_SIEGE -> 0.094f
            VisualShapeArchetype.PHANTOM_RECON -> 0.064f
            VisualShapeArchetype.SENTINEL_GYRO -> 0.078f
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> 0.074f
        }
        emitTaperedPrism(
            bracerStartF, bracerStartR, bracerStartZ,
            hand.f - ff * 0.025f, hand.r - fr * 0.025f, hand.z - fz * 0.025f,
            bracerRad, bracerRad * 0.96f,
            bracerRad * 0.84f, bracerRad * 0.78f,
            if (armsArch == VisualShapeArchetype.SENTINEL_GYRO) 6 else 4,
            bracerColor, 1.00f, edgeCrisp, 0.005f, capStart = true, capEnd = true,
        )

        // Extra archetype-specific forearm geometry
        when (armsArch) {
            VisualShapeArchetype.AEGIS_SIEGE -> {
                // Thick outer gauntlet buckler plate
                emitOrientedBoxLocal(
                    (bracerStartF + hand.f) * 0.5f, (bracerStartR + hand.r) * 0.5f + sideSign * 0.088f, (bracerStartZ + hand.z) * 0.5f,
                    0.076f, 0.024f, 0.092f,
                    0.064f, 0.018f,
                    armsHi, 1.03f, edgeCrisp, 0.010f,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Sleek swept forearm blade cowl
                emitTaperedPrism(
                    bracerStartF + ff * 0.02f, bracerStartR + sideSign * 0.055f, bracerStartZ + 0.02f,
                    hand.f + ff * 0.085f, hand.r + sideSign * 0.055f, hand.z - 0.01f,
                    0.028f, 0.014f,
                    0.012f, 0.008f,
                    4, armsAcc, 1.08f, edgeSubtle, 0.010f, capStart = true, capEnd = true, emissive = true,
                )
            }
            else -> Unit
        }

        emitTaperedPrism(
            hand.f - ff * 0.042f, hand.r - fr * 0.042f, hand.z - fz * 0.042f,
            hand.f - ff * 0.012f, hand.r - fr * 0.012f, hand.z - fz * 0.012f,
            0.056f, 0.054f,
            0.056f, 0.054f,
            6, colSteel, 1.03f, edgeSubtle, 0.007f, capStart = false, capEnd = true,
        )
        if (isLeft && reloadBell < 0.25f) {
            emitOrientedBoxLocal(
                bracerStartF + ff * 0.09f, bracerStartR + fr * 0.09f - 0.058f, bracerStartZ + fz * 0.09f + 0.022f,
                0.024f, 0.010f, 0.016f,
                0.020f, 0.008f,
                if (armAttachment == ArmAttachment.TWIN_PLASMA_LANCE) colPlasmaCyan else armsAcc,
                1.08f, edgeNone, 0.011f, emissive = true,
            )
        }

        // 5. Mechanical Hand with Segmented Fingers & Opposing Thumb
        emitTaperedPrism(
            hand.f - ff * 0.014f, hand.r - fr * 0.014f, hand.z - fz * 0.014f,
            hand.f + ff * 0.044f, hand.r + fr * 0.044f, hand.z + fz * 0.044f,
            0.052f, 0.046f,
            0.054f, 0.044f,
            4, colCharcoalPanel, 0.97f, edgeCrisp, 0.007f, capStart = true, capEnd = true,
        )
        emitOrientedBoxLocal(
            hand.f + ff * 0.044f, hand.r + fr * 0.044f, hand.z + fz * 0.044f,
            0.014f, 0.046f, 0.020f,
            0.012f, 0.044f,
            colSteelBright, 1.04f, edgeSubtle, 0.010f,
        )
        val fingerCount = if (armsArch == VisualShapeArchetype.PHANTOM_RECON) 2 else 3
        for (idx in 0 until fingerCount) {
            val fIdx = idx - (fingerCount - 1) * 0.5f
            val fingerLat = fIdx * 0.028f
            val baseF = hand.f + ff * 0.050f + (-fr * fingerLat * 0.45f)
            val baseR = hand.r + fr * 0.050f + (ff * fingerLat * 0.45f + (1f - abs(ff)) * fingerLat * 0.55f)
            val baseZ = hand.z + fz * 0.050f - 0.016f
            val fingerLenScale = if (armsArch == VisualShapeArchetype.PHANTOM_RECON) 1.35f else 1.0f
            emitTaperedPrism(
                baseF, baseR, baseZ,
                baseF + ff * 0.036f * fingerLenScale, baseR + fr * 0.036f * fingerLenScale, baseZ + fz * 0.028f - 0.018f,
                0.011f, 0.011f,
                0.010f, 0.010f,
                4, colCharcoalDark, 0.94f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
            )
            emitTaperedPrism(
                baseF + ff * 0.036f * fingerLenScale, baseR + fr * 0.036f * fingerLenScale, baseZ + fz * 0.028f - 0.018f,
                baseF + ff * 0.046f * fingerLenScale, baseR + fr * 0.046f * fingerLenScale - sideSign * 0.014f, baseZ + fz * 0.024f - 0.044f,
                0.009f, 0.009f,
                0.008f, 0.008f,
                4, colSteel, 1.00f, edgeNone, 0.012f, capStart = true, capEnd = true,
            )
        }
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

        emitTaperedPrism(
            podBaseF, podBaseR, podBaseZ,
            podTipF, podTipR, podTipZ,
            0.058f, 0.048f,
            0.048f, 0.038f,
            4, colPlasmaHousing, 1.00f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
        )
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

        emitOrientedBoxLocal(
            cx, cy + 0.014f, cz,
            0.165f, 0.028f, 0.215f,
            0.145f, 0.022f,
            colCharcoal, 0.96f, edgeCrisp, 0.011f,
        )
        emitOrientedBoxLocal(
            cx + 0.014f, cy - 0.014f, cz,
            0.146f, 0.020f, 0.192f,
            0.122f, 0.016f,
            colMechYellowHi, 1.03f, edgeCrisp, 0.013f,
        )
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
        helmetItem: EquipmentInstance?,
    ) {
        val hf = jHead.f
        val hr = jHead.r
        val hz = jHead.z
        val leanTilt = lean * 0.04f

        val helmArch = helmetItem?.visualVariant?.archetype
        val helmPri = setPrimaryColor(helmetItem, armor)
        val helmHi = setHighlightColor(helmetItem, armor)
        val helmAcc = setAccentColor(helmetItem)
        val helmTier = helmetItem?.rarity?.visualTier ?: 0
        val helmRarityCol = rarityTrimColor(helmetItem)

        // 1. Thick Charcoal Neck Gimbal Mount
        emitTaperedPrism(
            jNeckBase.f, jNeckBase.r, jNeckBase.z - 0.01f,
            hf - 0.01f, hr, hz - 0.07f,
            0.078f, 0.076f,
            0.072f, 0.070f,
            6, colCharcoalDark, 0.91f, edgeSubtle, 0.002f, capStart = false, capEnd = true,
        )

        when (helmArch) {
            null -> {
                // Unarmored bare sensor gimbal cube with single tiny optic lens
                emitFrustumBox(
                    hf - 0.078f, hf + 0.084f,
                    hr - 0.074f, hr + 0.074f,
                    hz - 0.072f, hz + 0.036f,
                    hf - 0.072f, hf + 0.078f,
                    hr - 0.068f, hr + 0.068f,
                    colSteelDark, 0.95f, edgeCrisp, 0.005f,
                )
                emitOrientedBoxLocal(
                    hf + 0.086f, hr, hz - 0.005f,
                    0.010f, 0.022f, 0.016f,
                    0.008f, 0.018f,
                    colOpticAmber, 1.08f, edgeNone, 0.012f, emissive = true,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                val headWid = 0.118f + armor.massFactor * 0.018f
                emitFrustumBox(
                    hf - 0.118f, hf + 0.128f,
                    hr - headWid, hr + headWid,
                    hz - 0.088f, hz + 0.042f,
                    hf - 0.110f, hf + 0.116f,
                    hr - (headWid - 0.010f), hr + (headWid - 0.010f),
                    colCharcoal, 0.96f, edgeCrisp, 0.005f,
                )
                emitFrustumBox(
                    hf - 0.114f + leanTilt, hf + 0.118f + leanTilt + armor.massFactor * 0.022f,
                    hr - (headWid - 0.004f), hr + (headWid - 0.004f),
                    hz + 0.036f, hz + 0.098f + armor.massFactor * 0.020f,
                    hf - 0.096f + leanTilt, hf + 0.090f + leanTilt,
                    hr - 0.088f, hr + 0.088f,
                    helmPri, 1.02f, edgeCrisp, 0.008f,
                )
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
                    helmAcc, 1.08f, edgeNone, 0.014f, emissive = true,
                )
                // Steel Roll-Cage Arch & Comms Mast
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
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                // Broad fortified siege block + overhanging brow slab + cheek bolsters + tri-optic slit
                val headWid = 0.154f
                emitFrustumBox(
                    hf - 0.132f, hf + 0.146f,
                    hr - headWid, hr + headWid,
                    hz - 0.092f, hz + 0.048f,
                    hf - 0.120f, hf + 0.138f,
                    hr - (headWid - 0.012f), hr + (headWid - 0.012f),
                    helmPri, 0.99f, edgeCrisp, 0.006f,
                )
                // Overhanging armored brow visor hood
                emitFrustumBox(
                    hf - 0.126f + leanTilt, hf + 0.178f + leanTilt,
                    hr - (headWid + 0.018f), hr + (headWid + 0.018f),
                    hz + 0.040f, hz + 0.128f,
                    hf - 0.106f + leanTilt, hf + 0.148f + leanTilt,
                    hr - 0.125f, hr + 0.125f,
                    helmHi, 1.03f, edgeCrisp, 0.009f,
                )
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        hf + 0.045f, hr + side * (headWid + 0.018f), hz - 0.012f,
                        0.096f, 0.026f, 0.056f,
                        0.084f, 0.020f,
                        colCharcoal, 0.96f, edgeCrisp, 0.010f,
                    )
                }
                // Recessed visor slit + tri-lens amber optics
                emitOrientedBoxLocal(
                    hf + 0.144f, hr, hz + 0.004f,
                    0.012f, 0.114f, 0.018f,
                    0.010f, 0.106f,
                    colCharcoalDark, 0.90f, edgeCrisp, 0.012f,
                )
                for (oIdx in -1..1) {
                    emitOrientedBoxLocal(
                        hf + 0.152f, hr + oIdx * 0.044f, hz + 0.004f,
                        0.007f, 0.018f, 0.012f,
                        0.006f, 0.016f,
                        helmAcc, 1.09f, edgeNone, 0.015f, emissive = true,
                    )
                }
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Slept aerodynamic wedge nose cowl + panoramic cyan visor + twin swept dorsal V-blades
                emitFrustumBox(
                    hf - 0.135f, hf + 0.195f,
                    hr - 0.104f, hr + 0.104f,
                    hz - 0.072f, hz + 0.028f,
                    hf - 0.105f, hf + 0.150f,
                    hr - 0.078f, hr + 0.078f,
                    helmPri, 1.01f, edgeCrisp, 0.006f,
                )
                emitFrustumBox(
                    hf - 0.110f + leanTilt, hf + 0.165f + leanTilt,
                    hr - 0.088f, hr + 0.088f,
                    hz + 0.024f, hz + 0.086f,
                    hf - 0.095f + leanTilt, hf + 0.102f + leanTilt,
                    hr - 0.046f, hr + 0.046f,
                    helmHi, 1.03f, edgeCrisp, 0.008f,
                )
                // Wraparound glowing cyan recon optic band
                emitOrientedBoxLocal(
                    hf + 0.155f, hr, hz - 0.008f,
                    0.024f, 0.088f, 0.014f,
                    0.020f, 0.078f,
                    helmAcc, 1.12f, edgeNone, 0.015f, emissive = true,
                )
                // Twin swept-back dorsal V-fin blades ("rabbit ear" stealth antennae)
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        hf - 0.04f, hr + side * 0.068f, hz + 0.068f,
                        hf - 0.165f + pose.scarfFlutter * 0.25f, hr + side * 0.128f, hz + 0.245f,
                        0.024f, 0.010f,
                        0.010f, 0.006f,
                        4, helmAcc, 1.07f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
                    )
                }
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                // Tall octagonal sensor dome turret + raised circular halo radar ring + quad emerald optics
                emitOctaRingFrustum(
                    hf, hz - 0.082f, 0.124f, 0.124f,
                    hf, hz + 0.095f, 0.102f, 0.102f,
                    helmPri, 1.01f, capBottom = true, capTop = true,
                    centerR = hr,
                )
                emitOctaRingFrustum(
                    hf, hz + 0.088f, 0.078f, 0.078f,
                    hf, hz + 0.148f, 0.052f, 0.052f,
                    helmHi, 1.04f, capBottom = true, capTop = true,
                    centerR = hr,
                )
                // Raised halo ring bar mounted on rear twin pillars
                val haloZ = hz + 0.185f
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        hf - 0.065f, hr + side * 0.108f, hz + 0.045f,
                        hf - 0.065f, hr + side * 0.132f, haloZ,
                        0.014f, 0.014f,
                        0.012f, 0.012f,
                        4, colSteel, 1.03f, edgeSubtle, 0.009f, capStart = true, capEnd = true,
                    )
                }
                emitTaperedPrism(
                    hf - 0.065f, hr - 0.136f, haloZ,
                    hf - 0.065f, hr + 0.136f, haloZ,
                    0.016f, 0.016f,
                    0.016f, 0.016f,
                    6, helmAcc, 1.09f, edgeSubtle, 0.012f, capStart = true, capEnd = true, emissive = true,
                )
                // Quad telemetry optics across turret front
                for (oIdx in -1..1) {
                    emitOrientedBoxLocal(
                        hf + 0.118f, hr + oIdx * 0.036f, hz + 0.012f,
                        0.008f, 0.014f, 0.018f,
                        0.006f, 0.012f,
                        helmAcc, 1.10f, edgeNone, 0.015f, emissive = true,
                    )
                }
            }
        }

        // Higher-rarity cranial crown trim + asymmetrical comms mast
        if (helmTier >= 4 && helmArch != null) {
            emitOrientedBoxLocal(
                hf + 0.02f, hr, hz + 0.112f,
                0.045f, 0.072f, 0.014f,
                0.036f, 0.058f,
                helmRarityCol, 1.10f, edgeNone, 0.015f, emissive = true,
            )
        }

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
            helmAcc, 1.06f, edgeNone, 0.012f, emissive = true,
        )

        @Suppress("UNUSED_EXPRESSION")
        bob; @Suppress("UNUSED_EXPRESSION")
        activeBlend
    }

    private fun buildEquippedRightWeapon(recoil: Float, reloadProgress: Float, weapon: MechWeaponModel) {
        if (weapon.isDefault) {
            buildMechAutocannon(recoil, reloadProgress)
        } else {
            buildCustomArmoryWeapon(recoil, reloadProgress, weapon)
        }
    }

    private fun buildCustomArmoryWeapon(
        recoil: Float,
        reloadProgress: Float,
        weapon: MechWeaponModel,
    ) {
        val p = weapon.palette
        val sh = weapon.shape
        val magDrop = if (reloadProgress > 0f) sin(reloadProgress * PI.toFloat()) * 0.16f else 0f
        val recMidF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.56f
        val recMidR = jGunRear.r + (jGunFront.r - jGunRear.r) * 0.56f
        val recMidZ = jGunRear.z + (jGunFront.z - jGunRear.z) * 0.56f
        val tScale = sh.chassisThicknessScale.coerceIn(0.76f, 1.36f)
        val hullW = 0.050f * tScale
        val hullH = 0.036f * tScale

        // 1. Distinct Stock Style
        when (sh.stock) {
            WeaponStockStyle.SKELETON -> {
                emitTaperedPrism(
                    jGunStock.f, jGunStock.r, jGunStock.z + 0.012f,
                    jGunRear.f, jGunRear.r, jGunRear.z + 0.010f,
                    0.012f, hullW * 0.58f, 0.014f, hullW * 0.62f,
                    4, p.metal, 1.02f, edgeCrisp, 0.009f, capStart = true, capEnd = true,
                )
                emitTaperedPrism(
                    jGunStock.f, jGunStock.r, jGunStock.z - 0.024f,
                    jGunRear.f, jGunRear.r, jGunRear.z - 0.014f,
                    0.010f, hullW * 0.52f, 0.012f, hullW * 0.58f,
                    4, p.secondary, 0.94f, edgeSubtle, 0.009f, capStart = true, capEnd = true,
                )
            }
            WeaponStockStyle.HEAVY_PAD -> {
                emitTaperedPrism(
                    jGunStock.f - 0.02f, jGunStock.r, jGunStock.z - 0.008f,
                    jGunRear.f, jGunRear.r, jGunRear.z,
                    hullH * 1.05f, hullW * 1.02f, hullH * 0.98f, hullW * 0.90f,
                    4, p.secondary, 0.96f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
                )
            }
            WeaponStockStyle.FOLDED_COMPACT -> {
                emitTaperedPrism(
                    jGunStock.f + 0.09f, jGunStock.r, jGunStock.z - 0.004f,
                    jGunRear.f, jGunRear.r, jGunRear.z,
                    hullH * 0.68f, hullW * 0.78f, hullH * 0.85f, hullW * 0.82f,
                    4, p.metal, 0.99f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
                )
            }
            WeaponStockStyle.FINNED_TAIL -> {
                emitTaperedPrism(
                    jGunStock.f - 0.03f, jGunStock.r, jGunStock.z + 0.014f,
                    jGunRear.f, jGunRear.r, jGunRear.z,
                    hullH * 0.52f, hullW * 0.92f, hullH * 0.92f, hullW * 0.82f,
                    4, p.primary, 1.02f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
                )
                emitTaperedPrism(
                    jGunStock.f - 0.04f, jGunStock.r, jGunStock.z + 0.038f,
                    jGunRear.f - 0.06f, jGunRear.r, jGunRear.z + 0.022f,
                    0.012f, 0.016f, 0.014f, 0.018f,
                    4, p.accent, 1.10f, edgeNone, 0.011f, capStart = true, capEnd = true, emissive = true,
                )
            }
            WeaponStockStyle.COUNTERWEIGHT -> {
                emitTaperedPrism(
                    jGunStock.f - 0.04f, jGunStock.r, jGunStock.z - 0.016f,
                    jGunRear.f, jGunRear.r, jGunRear.z,
                    hullH * 1.18f, hullW * 1.16f, hullH * 0.96f, hullW * 0.88f,
                    6, p.secondary, 0.95f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
                )
            }
        }
        // Pistol grip seated in right manipulator
        emitTaperedPrism(
            jGunRear.f + 0.02f, jGunRear.r, jGunRear.z - 0.02f,
            jRHand.f, jRHand.r, jRHand.z - 0.038f,
            0.026f, 0.020f, 0.022f, 0.018f,
            4, p.secondary, 0.92f, edgeNone, 0.008f, capStart = false, capEnd = true,
        )

        // 2. Main receiver hull + armored cowling (bullpup shifts hull rearward)
        val recStartF = if (sh.silhouette == WeaponSilhouetteStyle.BULLPUP_CARBINE) jGunRear.f - 0.10f else jGunRear.f
        emitTaperedPrism(
            recStartF, jGunRear.r, jGunRear.z,
            recMidF, recMidR, recMidZ,
            hullH, hullW, hullH, hullW * 0.94f,
            4, p.secondary, 0.99f, edgeCrisp, 0.011f, capStart = true, capEnd = true,
        )
        emitTaperedPrism(
            recStartF + 0.03f, jGunRear.r, jGunRear.z + 0.012f,
            jGunFront.f - 0.02f, jGunFront.r, jGunFront.z + 0.010f,
            hullH * 0.96f, hullW * 0.68f, hullH * 0.86f, hullW * 0.60f,
            4, p.primary, 1.03f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
        )

        // 3. Distinct Loading Mechanism / Feed Style
        val magBaseF = if (sh.silhouette == WeaponSilhouetteStyle.BULLPUP_CARBINE) {
            jGunRear.f - 0.03f
        } else {
            jGunRear.f + (jGunFront.f - jGunRear.f) * 0.44f
        }
        when (sh.feed) {
            WeaponFeedStyle.BOX_MAG -> {
                emitOrientedBoxLocal(
                    magBaseF, jGunRear.r, jGunRear.z - 0.072f - magDrop,
                    0.044f, 0.026f, 0.056f, 0.040f, 0.024f,
                    p.secondary, 0.96f, edgeCrisp, 0.010f,
                )
                emitOrientedBoxLocal(
                    magBaseF, jGunRear.r, jGunRear.z - 0.122f - magDrop,
                    0.042f, 0.024f, 0.012f, 0.040f, 0.022f,
                    p.accent, 1.08f, edgeNone, 0.011f, emissive = true,
                )
            }
            WeaponFeedStyle.CURVED_MAG -> {
                emitTaperedPrism(
                    magBaseF - 0.01f, jGunRear.r, jGunRear.z - 0.024f - magDrop,
                    magBaseF + 0.048f, jGunRear.r, jGunRear.z - 0.130f - magDrop,
                    0.032f, 0.022f, 0.028f, 0.020f,
                    4, p.secondary, 0.96f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
                )
                emitOrientedBoxLocal(
                    magBaseF + 0.048f, jGunRear.r, jGunRear.z - 0.132f - magDrop,
                    0.032f, 0.022f, 0.012f, 0.028f, 0.020f,
                    p.accent, 1.08f, edgeNone, 0.011f, emissive = true,
                )
            }
            WeaponFeedStyle.DRUM_MAG -> {
                emitTaperedPrism(
                    magBaseF - 0.046f, jGunRear.r, jGunRear.z - 0.074f - magDrop,
                    magBaseF + 0.046f, jGunRear.r, jGunRear.z - 0.074f - magDrop,
                    0.056f, 0.056f, 0.056f, 0.056f,
                    6, p.secondary, 0.95f, edgeCrisp, 0.010f, capStart = true, capEnd = true,
                )
                emitTaperedPrism(
                    magBaseF - 0.015f, jGunRear.r, jGunRear.z - 0.074f - magDrop,
                    magBaseF + 0.015f, jGunRear.r, jGunRear.z - 0.074f - magDrop,
                    0.058f, 0.058f, 0.058f, 0.058f,
                    6, p.accent, 1.08f, edgeNone, 0.012f, capStart = false, capEnd = false, emissive = true,
                )
            }
            WeaponFeedStyle.BELT_BOX -> {
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        magBaseF - 0.040f, jGunRear.r + side * 0.040f, jGunRear.z - 0.078f - magDrop,
                        magBaseF + 0.040f, jGunRear.r + side * 0.040f, jGunRear.z - 0.078f - magDrop,
                        0.036f, 0.030f, 0.036f, 0.030f,
                        4, p.secondary, 0.96f, edgeCrisp, 0.011f, capStart = true, capEnd = true,
                    )
                }
                emitOrientedBoxLocal(
                    magBaseF, jGunRear.r - 0.042f, jGunRear.z - 0.022f - magDrop * 0.5f,
                    0.022f, 0.014f, 0.032f, 0.020f, 0.012f,
                    p.accent, 1.08f, edgeNone, 0.012f, emissive = true,
                )
            }
            WeaponFeedStyle.POWER_CELL -> {
                emitTaperedPrism(
                    magBaseF - 0.048f, jGunRear.r, jGunRear.z - 0.068f - magDrop,
                    magBaseF + 0.048f, jGunRear.r, jGunRear.z - 0.068f - magDrop,
                    0.034f, 0.034f, 0.034f, 0.034f,
                    6, p.projectileCore, 1.14f, edgeSubtle, 0.012f, capStart = true, capEnd = true, emissive = true,
                )
            }
            WeaponFeedStyle.TOP_STRIP -> {
                emitOrientedBoxLocal(
                    magBaseF, jGunRear.r, jGunRear.z + hullH + 0.038f + magDrop,
                    0.056f, 0.022f, 0.026f, 0.052f, 0.020f,
                    p.secondary, 0.96f, edgeCrisp, 0.010f,
                )
                emitOrientedBoxLocal(
                    magBaseF, jGunRear.r, jGunRear.z + hullH + 0.062f + magDrop,
                    0.046f, 0.014f, 0.010f, 0.044f, 0.012f,
                    p.accent, 1.12f, edgeNone, 0.012f, emissive = true,
                )
            }
        }

        // 4. Distinct Optic / Sight Style
        val optF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.28f
        val optZ = jGunRear.z + hullH + if (sh.feed == WeaponFeedStyle.TOP_STRIP) 0.072f else 0.028f
        when (sh.optic) {
            WeaponOpticStyle.IRON_SIGHT -> {
                emitOrientedBoxLocal(optF - 0.02f, jGunRear.r, optZ, 0.014f, 0.018f, 0.014f, 0.012f, 0.016f, p.metal, 1.02f, edgeNone, 0.012f)
            }
            WeaponOpticStyle.HOLO_DOT -> {
                emitOrientedBoxLocal(optF, jGunRear.r, optZ, 0.044f, 0.026f, 0.022f, 0.040f, 0.024f, p.secondary, 0.98f, edgeSubtle, 0.014f)
                emitOrientedBoxLocal(optF + 0.038f, jGunRear.r, optZ, 0.008f, 0.016f, 0.012f, 0.007f, 0.014f, p.accent, 1.14f, edgeNone, 0.016f, emissive = true)
            }
            WeaponOpticStyle.LONG_SCOPE -> {
                emitTaperedPrism(
                    optF - 0.09f, jGunRear.r, optZ + 0.010f,
                    optF + 0.14f, jGunRear.r, optZ + 0.010f,
                    0.020f, 0.020f, 0.026f, 0.026f,
                    6, p.secondary, 0.98f, edgeCrisp, 0.014f, capStart = true, capEnd = true,
                )
                emitOrientedBoxLocal(optF + 0.144f, jGunRear.r, optZ + 0.010f, 0.008f, 0.020f, 0.018f, 0.007f, 0.018f, p.projectileGlow, 1.16f, edgeNone, 0.016f, emissive = true)
            }
            WeaponOpticStyle.THERMAL_BLOCK -> {
                emitOrientedBoxLocal(optF + 0.02f, jGunRear.r, optZ + 0.012f, 0.072f, 0.036f, 0.032f, 0.068f, 0.034f, p.secondary, 0.96f, edgeCrisp, 0.014f)
                emitOrientedBoxLocal(optF + 0.088f, jGunRear.r, optZ + 0.012f, 0.009f, 0.026f, 0.020f, 0.008f, 0.024f, p.accent, 1.16f, edgeNone, 0.016f, emissive = true)
            }
            WeaponOpticStyle.DUAL_RANGE -> {
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        optF - 0.04f, jGunRear.r + side * 0.022f, optZ + 0.008f,
                        optF + 0.08f, jGunRear.r + side * 0.022f, optZ + 0.008f,
                        0.015f, 0.015f, 0.018f, 0.018f,
                        6, p.secondary, 0.98f, edgeSubtle, 0.013f, capStart = true, capEnd = true,
                    )
                }
                emitOrientedBoxLocal(optF + 0.082f, jGunRear.r, optZ + 0.008f, 0.008f, 0.034f, 0.010f, 0.007f, 0.032f, p.accent, 1.14f, edgeNone, 0.016f, emissive = true)
            }
        }

        // 5. Distinct 3D Barrel Assembly across 10 Silhouettes + real barrelCount
        val bCount = sh.barrelCount.coerceIn(1, 6)
        when (sh.silhouette) {
            WeaponSilhouetteStyle.ROTARY_GATLING -> {
                val rOff = 0.028f * tScale.coerceAtMost(1.2f)
                for (i in 0 until bCount) {
                    val ang = i * (2f * PI.toFloat() / bCount) + recoil * 1.45f
                    val brR = jGunFront.r + cos(ang) * rOff
                    val brZ = jGunFront.z + sin(ang) * rOff
                    emitTaperedPrism(
                        jGunFront.f - 0.02f, brR, brZ,
                        jGunMuzzle.f, brR, brZ,
                        0.013f, 0.013f, 0.012f, 0.012f,
                        6, p.metal, 1.03f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
                    )
                }
                emitTaperedPrism(
                    jGunMuzzle.f - 0.06f, jGunMuzzle.r, jGunMuzzle.z,
                    jGunMuzzle.f - 0.02f, jGunMuzzle.r, jGunMuzzle.z,
                    0.044f, 0.044f, 0.042f, 0.042f,
                    6, p.secondary, 0.97f, edgeCrisp, 0.013f, capStart = true, capEnd = true,
                )
            }
            WeaponSilhouetteStyle.BULLPUP_CARBINE -> {
                emitTaperedPrism(
                    jGunFront.f - 0.08f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f - 0.02f, jGunMuzzle.r, jGunMuzzle.z,
                    hullH * 0.68f, hullW * 0.66f, 0.020f, 0.020f,
                    6, p.metal, 1.04f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
                )
            }
            WeaponSilhouetteStyle.LONG_RIFLE -> {
                emitTaperedPrism(
                    jGunFront.f - 0.04f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f, jGunMuzzle.r, jGunMuzzle.z,
                    0.018f, 0.018f, 0.014f, 0.014f,
                    6, p.metal, 1.06f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
                )
                emitTaperedPrism(
                    jGunRear.f + 0.06f, jGunRear.r, jGunRear.z + 0.024f,
                    jGunMuzzle.f - 0.14f, jGunMuzzle.r, jGunMuzzle.z + 0.018f,
                    0.010f, 0.026f, 0.008f, 0.022f,
                    4, p.primary, 1.02f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
                )
            }
            WeaponSilhouetteStyle.HEAVY_CANNON -> {
                emitTaperedPrism(
                    recMidF, recMidR, recMidZ,
                    jGunMuzzle.f - 0.04f, jGunMuzzle.r, jGunMuzzle.z,
                    hullH * 0.90f, hullW * 0.80f, hullH * 0.78f, hullW * 0.72f,
                    4, p.primary, 1.01f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
                )
                val sep = 0.030f
                for (i in 0 until minOf(bCount, 3)) {
                    val off = if (bCount == 1) 0f else (i - (minOf(bCount, 3) - 1) * 0.5f) * sep
                    emitTaperedPrism(
                        jGunFront.f - 0.02f, jGunFront.r + off, jGunFront.z,
                        jGunMuzzle.f + 0.01f, jGunMuzzle.r + off, jGunMuzzle.z,
                        0.024f, 0.024f, 0.024f, 0.024f,
                        6, p.metal, 1.02f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
                    )
                }
            }
            WeaponSilhouetteStyle.TWIN_PARALLEL -> {
                val sep = 0.036f * tScale.coerceAtMost(1.2f)
                for (bSide in -1..1 step 2) {
                    val brR = jGunFront.r + bSide * sep
                    emitTaperedPrism(
                        jGunFront.f - 0.04f, brR, jGunFront.z,
                        jGunMuzzle.f, brR, jGunMuzzle.z,
                        0.019f, 0.019f, 0.017f, 0.017f,
                        6, p.metal, 1.04f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
                    )
                }
                emitTaperedPrism(
                    jGunFront.f + 0.02f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f - 0.06f, jGunMuzzle.r, jGunMuzzle.z,
                    0.010f, 0.016f, 0.010f, 0.014f,
                    4, p.accent, 1.12f, edgeNone, 0.013f, capStart = false, capEnd = true, emissive = true,
                )
            }
            WeaponSilhouetteStyle.PRISM_EMITTER -> {
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        jGunFront.f - 0.04f, jGunFront.r + side * 0.034f, jGunFront.z,
                        jGunMuzzle.f - 0.02f, jGunMuzzle.r + side * 0.020f, jGunMuzzle.z,
                        0.018f, 0.014f, 0.012f, 0.010f,
                        4, p.primary, 1.04f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
                    )
                }
                emitTaperedPrism(
                    jGunFront.f - 0.03f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f, jGunMuzzle.r, jGunMuzzle.z,
                    0.022f, 0.022f, 0.014f, 0.014f,
                    6, p.projectileGlow, 1.18f, edgeNone, 0.014f, capStart = true, capEnd = true, emissive = true,
                )
            }
            WeaponSilhouetteStyle.COIL_ACCELERATOR -> {
                for (zSign in -1..1 step 2) {
                    emitTaperedPrism(
                        jGunRear.f + 0.08f, jGunRear.r, jGunRear.z + zSign * 0.032f,
                        jGunMuzzle.f + 0.01f, jGunMuzzle.r, jGunMuzzle.z + zSign * 0.020f,
                        0.013f, 0.028f, 0.010f, 0.022f,
                        4, p.metal, 1.05f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
                    )
                }
                emitTaperedPrism(
                    jGunRear.f + 0.08f, jGunRear.r, jGunRear.z,
                    jGunMuzzle.f - 0.02f, jGunMuzzle.r, jGunMuzzle.z,
                    0.013f, 0.016f, 0.011f, 0.014f,
                    6, p.projectileGlow, 1.15f, edgeNone, 0.013f, capStart = true, capEnd = true, emissive = true,
                )
                for (k in 1..2) {
                    val fT = k * 0.34f
                    val fx = jGunFront.f + (jGunMuzzle.f - jGunFront.f) * fT
                    val fz = jGunFront.z + (jGunMuzzle.z - jGunFront.z) * fT
                    emitTaperedPrism(
                        fx - 0.016f, jGunFront.r, fz,
                        fx + 0.016f, jGunFront.r, fz,
                        0.044f, 0.036f, 0.044f, 0.036f,
                        4, p.primary, 1.02f, edgeCrisp, 0.013f, capStart = true, capEnd = true,
                    )
                }
            }
            WeaponSilhouetteStyle.TRENCH_BLASTER -> {
                emitTaperedPrism(
                    jGunFront.f - 0.05f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f, jGunMuzzle.r, jGunMuzzle.z,
                    0.036f, 0.038f, 0.048f, 0.056f,
                    6, p.metal, 1.03f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
                )
                emitTaperedPrism(
                    jGunFront.f - 0.02f, jGunFront.r, jGunFront.z - 0.036f,
                    jGunMuzzle.f - 0.14f, jGunMuzzle.r, jGunMuzzle.z - 0.036f,
                    0.020f, 0.026f, 0.018f, 0.024f,
                    4, p.primary, 1.00f, edgeCrisp, 0.011f, capStart = true, capEnd = true,
                )
            }
            WeaponSilhouetteStyle.DRUM_SWEEPER -> {
                emitTaperedPrism(
                    jGunFront.f - 0.04f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f, jGunMuzzle.r, jGunMuzzle.z,
                    0.030f * tScale, 0.032f * tScale, 0.038f * tScale, 0.042f * tScale,
                    6, p.metal, 1.03f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
                )
            }
            WeaponSilhouetteStyle.PROTOTYPE_SPINE -> {
                emitTaperedPrism(
                    jGunFront.f - 0.06f, jGunFront.r, jGunFront.z,
                    jGunFront.f + 0.05f, jGunFront.r, jGunFront.z,
                    0.052f, 0.052f, 0.048f, 0.048f,
                    6, p.accent, 1.15f, edgeSubtle, 0.014f, capStart = true, capEnd = true, emissive = true,
                )
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        jGunFront.f, jGunFront.r + side * 0.046f, jGunFront.z,
                        jGunMuzzle.f - 0.03f, jGunMuzzle.r + side * 0.024f, jGunMuzzle.z,
                        0.020f, 0.016f, 0.014f, 0.012f,
                        4, p.metal, 1.06f, edgeCrisp, 0.013f, capStart = true, capEnd = true,
                    )
                }
                emitTaperedPrism(
                    jGunFront.f + 0.04f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f + 0.02f, jGunMuzzle.r, jGunMuzzle.z,
                    0.016f, 0.016f, 0.012f, 0.012f,
                    6, p.projectileCore, 1.16f, edgeNone, 0.014f, capStart = true, capEnd = true, emissive = true,
                )
            }
        }

        // 6. Distinct Muzzle Attachment
        when (sh.muzzle) {
            WeaponMuzzleStyle.FLASH_HIDER -> {
                emitTaperedPrism(
                    jGunMuzzle.f - 0.03f, jGunMuzzle.r, jGunMuzzle.z,
                    jGunMuzzle.f + 0.03f, jGunMuzzle.r, jGunMuzzle.z,
                    0.024f, 0.024f, 0.020f, 0.020f,
                    6, p.secondary, 0.96f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
                )
            }
            WeaponMuzzleStyle.COMPENSATOR_FLAT -> {
                emitOrientedBoxLocal(
                    jGunMuzzle.f + 0.01f, jGunMuzzle.r, jGunMuzzle.z,
                    0.036f, 0.046f, 0.024f, 0.034f, 0.044f,
                    p.secondary, 0.96f, edgeCrisp, 0.012f,
                )
            }
            WeaponMuzzleStyle.SUPPRESSOR_LONG -> {
                emitTaperedPrism(
                    jGunMuzzle.f - 0.09f, jGunMuzzle.r, jGunMuzzle.z,
                    jGunMuzzle.f + 0.06f, jGunMuzzle.r, jGunMuzzle.z,
                    0.028f, 0.028f, 0.028f, 0.028f,
                    6, p.secondary, 0.94f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
                )
            }
            WeaponMuzzleStyle.FLARED_CHOKE -> {
                emitTaperedPrism(
                    jGunMuzzle.f - 0.03f, jGunMuzzle.r, jGunMuzzle.z,
                    jGunMuzzle.f + 0.04f, jGunMuzzle.r, jGunMuzzle.z,
                    0.036f, 0.040f, 0.056f, 0.062f,
                    6, p.secondary, 0.96f, edgeCrisp, 0.013f, capStart = true, capEnd = true,
                )
            }
            WeaponMuzzleStyle.FOCUS_LENS -> {
                emitTaperedPrism(
                    jGunMuzzle.f - 0.02f, jGunMuzzle.r, jGunMuzzle.z,
                    jGunMuzzle.f + 0.03f, jGunMuzzle.r, jGunMuzzle.z,
                    0.032f, 0.032f, 0.024f, 0.024f,
                    6, p.projectileGlow, 1.18f, edgeSubtle, 0.014f, capStart = true, capEnd = true, emissive = true,
                )
            }
            WeaponMuzzleStyle.FORKED_PRONG -> {
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        jGunMuzzle.f - 0.02f, jGunMuzzle.r + side * 0.024f, jGunMuzzle.z,
                        jGunMuzzle.f + 0.06f, jGunMuzzle.r + side * 0.032f, jGunMuzzle.z,
                        0.010f, 0.010f, 0.006f, 0.006f,
                        4, p.metal, 1.06f, edgeCrisp, 0.012f, capStart = true, capEnd = true,
                    )
                }
            }
        }
        @Suppress("UNUSED_EXPRESSION")
        recoil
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
        pose: CharacterPose,
        weapon: MechWeaponModel,
    ) {
        val glowColor = weapon.palette.projectileGlow
        val coreColor = weapon.palette.projectileCore
        val glowR = (glowColor ushr 16) and 0xFF
        val glowG = (glowColor ushr 8) and 0xFF
        val glowB = glowColor and 0xFF
        val coreR = (coreColor ushr 16) and 0xFF
        val coreG = (coreColor ushr 8) and 0xFF
        val coreB = coreColor and 0xFF

        // Overhead mechanical reload progress gauge arc
        if (reloadProgress > 0.01f) {
            projJointScreen(jHead, sHeadTop)
            val arcR = 0.16f * scale
            val arcY = sHeadTop.y - 0.44f * scale
            cache.rectA.set(sHeadTop.x - arcR, arcY - arcR, sHeadTop.x + arcR, arcY + arcR)
            stroke.color = Color.argb(156, 20, 22, 26)
            stroke.strokeWidth = (0.044f * scale).coerceAtLeast(2.0f)
            canvas.drawArc(cache.rectA, 0f, 360f, false, stroke)
            stroke.color = glowColor
            stroke.strokeWidth = (0.032f * scale).coerceAtLeast(1.5f)
            canvas.drawArc(cache.rectA, -90f, reloadProgress * 360f, false, stroke)
        }

        // Archetype-specific muzzle flash & grounded light spill on manual fire
        val flash = if (pose.fireFlashIntensity > 0f) {
            pose.fireFlashIntensity.coerceIn(0f, 1f)
        } else if (recoil > 0.25f) {
            ((recoil - 0.25f) / 0.75f).coerceIn(0f, 1f)
        } else {
            0f
        }
        if (flash > 0.01f) {
            val arch = if (pose.fireFlashIntensity > 0f) pose.fireRecoilArchetype else weapon.archetype
            val phase = if (pose.fireFlashIntensity > 0f) {
                pose.fireRecoilPhase.coerceIn(0f, 1f)
            } else {
                ((1f - flash) * 0.45f).coerceIn(0f, 1f)
            }
            val seed = pose.fireShotSeed
            val sizeBoost = weapon.muzzleBlastScale.coerceIn(0.70f, 1.85f)

            // Subtle grounded muzzle light spill directly beneath the muzzle (amplified at dusk/night)
            val muzzleWorldX = originX + fwdX * jGunMuzzle.f + rightX * jGunMuzzle.r
            val muzzleWorldY = originY + fwdY * jGunMuzzle.f + rightY * jGunMuzzle.r
            proj.project(muzzleWorldX, muzzleWorldY, 0f, sShadowTip)
            val spillScale = when (arch) {
                WeaponArchetype.SCATTER -> 1.28f
                WeaponArchetype.SNIPER -> 1.18f
                WeaponArchetype.LASER -> 1.08f
                WeaponArchetype.MAGAZINE -> 0.98f
                WeaponArchetype.AUTOMATIC -> 0.86f
            } * sizeBoost
            val spillRx = proj.widthToPixels(0.68f * spillScale * (0.72f + flash * 0.36f))
            val spillRy = proj.depthToPixels(0.46f * spillScale * (0.72f + flash * 0.36f))
            val nightBoost = 1f + activeNightFactor * 1.25f
            val spillAlpha = (flash * 92f * nightBoost).toInt().coerceIn(0, 175)
            val muzzleGlowShader = cache.getOrCreateGlowShader(glowColor)
            if (spillAlpha > 2) {
                cache.drawRadialShaderEllipse(
                    canvas = canvas,
                    shader = muzzleGlowShader,
                    cx = sShadowTip.x,
                    cy = sShadowTip.y,
                    rx = spillRx,
                    ry = spillRy,
                    alpha = spillAlpha,
                )
            }

            projJointScreen(jGunFront, sGunFrontScr)
            projJointScreen(jGunMuzzle, sGunMuzzleScr)
            val dx = sGunMuzzleScr.x - sGunFrontScr.x
            val dy = sGunMuzzleScr.y - sGunFrontScr.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val dirX = dx / len
            val dirY = dy / len
            val perpX = -dirY
            val perpY = dirX

            val mx = sGunMuzzleScr.x + dirX * (0.042f * scale)
            val my = sGunMuzzleScr.y + dirY * (0.042f * scale)
            val haloR = (0.30f + flash * 0.24f) * scale * sizeBoost
            cache.drawRadialShaderEllipse(
                canvas = canvas,
                shader = muzzleGlowShader,
                cx = mx,
                cy = my,
                rx = haloR,
                ry = haloR,
                alpha = (flash * (135f + activeNightFactor * 60f)).toInt().coerceIn(0, 215),
            )
            drawMuzzleFlashForArchetype(
                canvas = canvas,
                cache = cache,
                fill = fill,
                stroke = stroke,
                arch = arch,
                trait = weapon.trait,
                mx = mx,
                my = my,
                dirX = dirX,
                dirY = dirY,
                perpX = perpX,
                perpY = perpY,
                scale = scale,
                sizeBoost = sizeBoost,
                flash = flash,
                phase = phase,
                seed = seed,
                glowR = glowR,
                glowG = glowG,
                glowB = glowB,
                coreR = coreR,
                coreG = coreG,
                coreB = coreB,
            )
            @Suppress("UNUSED_EXPRESSION")
            sGunRearScr
        }
    }

    private fun drawMuzzleFlashForArchetype(
        canvas: Canvas,
        cache: RenderCache,
        fill: Paint,
        stroke: Paint,
        arch: WeaponArchetype,
        trait: WeaponTrait,
        mx: Float,
        my: Float,
        dirX: Float,
        dirY: Float,
        perpX: Float,
        perpY: Float,
        scale: Float,
        sizeBoost: Float,
        flash: Float,
        phase: Float,
        seed: Int,
        glowR: Int,
        glowG: Int,
        glowB: Int,
        coreR: Int,
        coreG: Int,
        coreB: Int,
    ) {
        val path = cache.pathA
        val flip = if ((seed and 1) == 0) 1f else -1f
        val spinJitter = ((seed * 37) and 7) * 0.04f - 0.14f

        when (arch) {
            WeaponArchetype.AUTOMATIC -> {
                val fwdLen = (0.34f * flash + 0.12f) * scale * sizeBoost
                val sideLen = (0.20f * flash + 0.07f) * scale * sizeBoost
                val ventW = sideLen * 0.34f

                path.reset()
                path.moveTo(mx + dirX * fwdLen * 0.16f, my + dirY * fwdLen * 0.16f)
                path.lineTo(mx + perpX * sideLen - dirX * ventW * 0.5f, my + perpY * sideLen - dirY * ventW * 0.5f)
                path.lineTo(mx + perpX * sideLen * 0.62f + dirX * ventW * 0.65f, my + perpY * sideLen * 0.62f + dirY * ventW * 0.65f)
                path.lineTo(mx + dirX * fwdLen, my + dirY * fwdLen)
                path.lineTo(mx - perpX * sideLen * 0.62f + dirX * ventW * 0.65f, my - perpY * sideLen * 0.62f + dirY * ventW * 0.65f)
                path.lineTo(mx - perpX * sideLen - dirX * ventW * 0.5f, my - perpY * sideLen - dirY * ventW * 0.5f)
                path.close()
                fill.color = Color.argb((flash * 224f).toInt().coerceIn(0, 255), glowR, glowG, glowB)
                canvas.drawPath(path, fill)

                path.reset()
                path.moveTo(mx + dirX * fwdLen * 0.78f, my + dirY * fwdLen * 0.78f)
                path.lineTo(mx + perpX * sideLen * 0.30f + dirX * fwdLen * 0.12f, my + perpY * sideLen * 0.30f + dirY * fwdLen * 0.12f)
                path.lineTo(mx - dirX * sideLen * 0.18f, my - dirY * sideLen * 0.18f)
                path.lineTo(mx - perpX * sideLen * 0.30f + dirX * fwdLen * 0.12f, my - perpY * sideLen * 0.30f + dirY * fwdLen * 0.12f)
                path.close()
                fill.color = Color.argb((flash * 250f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                canvas.drawPath(path, fill)

                val emberCount = if (trait == WeaponTrait.INCENDIARY_SPARKS) 4 else 2
                val emberR = (0.024f * scale * sizeBoost).coerceAtLeast(1.3f)
                fill.color = Color.argb((flash * 215f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                for (e in 0 until emberCount) {
                    val sign = if (e % 2 == 0) 1f else -1f
                    val dist = fwdLen * (0.48f + e * 0.14f + phase * 0.55f)
                    val off = sideLen * (0.34f + e * 0.10f) * flip * sign
                    canvas.drawCircle(mx + dirX * dist + perpX * off, my + dirY * dist + perpY * off, emberR * (1f - e * 0.12f), fill)
                }
            }

            WeaponArchetype.LASER -> {
                val beamLen = (0.72f * flash + 0.22f) * scale * sizeBoost
                val beamW = (0.056f * flash + 0.018f) * scale * sizeBoost
                val baseR = (0.12f + (1f - flash) * 0.08f) * scale * sizeBoost
                val ringDist = (0.08f + phase * 0.22f) * scale * sizeBoost

                stroke.color = Color.argb((flash * 210f).toInt().coerceIn(0, 255), glowR, glowG, glowB)
                stroke.strokeWidth = (0.032f * flash * scale * sizeBoost).coerceAtLeast(1.5f)
                canvas.drawCircle(mx + dirX * ringDist, my + dirY * ringDist, baseR * (1.0f + phase * 0.68f), stroke)
                if (trait == WeaponTrait.PIERCE_BEAM) {
                    canvas.drawCircle(mx + dirX * ringDist * 1.9f, my + dirY * ringDist * 1.9f, baseR * (0.72f + phase * 0.45f), stroke)
                }

                path.reset()
                path.moveTo(mx + dirX * beamLen, my + dirY * beamLen)
                path.lineTo(mx + perpX * beamW * 1.45f, my + perpY * beamW * 1.45f)
                path.lineTo(mx - perpX * beamW * 1.45f, my - perpY * beamW * 1.45f)
                path.close()
                fill.color = Color.argb((flash * 195f).toInt().coerceIn(0, 255), glowR, glowG, glowB)
                canvas.drawPath(path, fill)

                path.reset()
                path.moveTo(mx + dirX * beamLen * 0.92f, my + dirY * beamLen * 0.92f)
                path.lineTo(mx + perpX * beamW * 0.62f, my + perpY * beamW * 0.62f)
                path.lineTo(mx - perpX * beamW * 0.62f, my - perpY * beamW * 0.62f)
                path.close()
                fill.color = Color.argb((flash * 255f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                canvas.drawPath(path, fill)

                stroke.color = Color.argb((flash * 228f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                stroke.strokeWidth = (0.016f * scale * sizeBoost).coerceAtLeast(1.1f)
                if (trait == WeaponTrait.PRISM_SPLIT) {
                    for (k in -1..1) {
                        val raySpread = k * 0.45f
                        val ex = mx + (dirX + perpX * raySpread) * beamLen * 0.56f
                        val ey = my + (dirY + perpY * raySpread) * beamLen * 0.56f
                        canvas.drawLine(mx, my, ex, ey, stroke)
                    }
                } else if (trait == WeaponTrait.CRYO_LANCE) {
                    val cr = (0.14f * flash + 0.05f) * scale * sizeBoost
                    canvas.drawLine(mx - perpX * cr, my - perpY * cr, mx + perpX * cr, my + perpY * cr, stroke)
                    canvas.drawLine(mx - dirX * cr * 0.7f - perpX * cr * 0.7f, my - dirY * cr * 0.7f - perpY * cr * 0.7f, mx + dirX * cr * 0.7f + perpX * cr * 0.7f, my + dirY * cr * 0.7f + perpY * cr * 0.7f, stroke)
                    canvas.drawLine(mx - dirX * cr * 0.7f + perpX * cr * 0.7f, my - dirY * cr * 0.7f + perpY * cr * 0.7f, mx + dirX * cr * 0.7f - perpX * cr * 0.7f, my + dirY * cr * 0.7f - perpY * cr * 0.7f, stroke)
                } else {
                    for (i in 0 until 2) {
                        val s = if (i == 0) 1f else -1f
                        val arcLen = beamLen * 0.45f
                        val kink = 0.056f * flip * s * scale * sizeBoost
                        path.reset()
                        path.moveTo(mx, my)
                        path.lineTo(mx + dirX * arcLen * 0.45f + perpX * kink, my + dirY * arcLen * 0.45f + perpY * kink)
                        path.lineTo(mx + dirX * arcLen + perpX * (kink * 0.4f), my + dirY * arcLen + perpY * (kink * 0.4f))
                        canvas.drawPath(path, stroke)
                    }
                }
            }

            WeaponArchetype.SNIPER -> {
                if (trait == WeaponTrait.SUPPRESSED_RECOIL) {
                    val suppLen = (0.36f * flash + 0.12f) * scale * sizeBoost
                    val suppW = (0.040f * flash + 0.014f) * scale * sizeBoost
                    stroke.color = Color.argb((flash * 168f).toInt().coerceIn(0, 255), glowR, glowG, glowB)
                    stroke.strokeWidth = (0.022f * scale).coerceAtLeast(1.2f)
                    canvas.drawCircle(mx + dirX * suppLen * 0.35f, my + dirY * suppLen * 0.35f, suppW * 2.2f, stroke)

                    path.reset()
                    path.moveTo(mx + dirX * suppLen, my + dirY * suppLen)
                    path.lineTo(mx + perpX * suppW, my + perpY * suppW)
                    path.lineTo(mx - perpX * suppW, my - perpY * suppW)
                    path.close()
                    fill.color = Color.argb((flash * 225f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                    canvas.drawPath(path, fill)
                } else {
                    val needleLen = (0.98f * flash + 0.28f) * scale * sizeBoost
                    val needleW = (0.044f * flash + 0.014f) * scale * sizeBoost
                    val glintSpan = (0.32f * flash + 0.10f) * scale * sizeBoost

                    path.reset()
                    path.moveTo(mx + dirX * needleLen, my + dirY * needleLen)
                    path.lineTo(mx + perpX * needleW * 1.4f + dirX * needleLen * 0.06f, my + perpY * needleW * 1.4f + dirY * needleLen * 0.06f)
                    path.lineTo(mx - dirX * needleW * 0.8f, my - dirY * needleW * 0.8f)
                    path.lineTo(mx - perpX * needleW * 1.4f + dirX * needleLen * 0.06f, my - perpY * needleW * 1.4f + dirY * needleLen * 0.06f)
                    path.close()
                    fill.color = Color.argb((flash * 212f).toInt().coerceIn(0, 255), glowR, glowG, glowB)
                    canvas.drawPath(path, fill)

                    val discCount = if (trait == WeaponTrait.SHOCK_CORRIDOR) 4 else 3
                    for (i in 0 until discCount) {
                        val t = 0.18f + i * 0.22f + phase * 0.15f
                        val discDist = needleLen * t
                        val discHalf = (0.08f + i * 0.034f + phase * 0.09f) * scale * sizeBoost * (0.55f + flash * 0.55f)
                        val discThick = ((0.034f - i * 0.005f) * flash * scale * sizeBoost).coerceAtLeast(1.4f)
                        val cx = mx + dirX * discDist
                        val cy = my + dirY * discDist
                        stroke.color = Color.argb((flash * (232 - i * 34)).toInt().coerceIn(0, 255), glowR, glowG, glowB)
                        stroke.strokeWidth = discThick
                        canvas.drawLine(cx - perpX * discHalf, cy - perpY * discHalf, cx + perpX * discHalf, cy + perpY * discHalf, stroke)
                        stroke.color = Color.argb((flash * (248 - i * 28)).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                        stroke.strokeWidth = (discThick * 0.48f).coerceAtLeast(1.0f)
                        canvas.drawLine(cx - perpX * discHalf * 0.72f, cy - perpY * discHalf * 0.72f, cx + perpX * discHalf * 0.72f, cy + perpY * discHalf * 0.72f, stroke)
                    }

                    path.reset()
                    path.moveTo(mx + dirX * needleLen * 0.92f, my + dirY * needleLen * 0.92f)
                    path.lineTo(mx + perpX * needleW * 0.55f, my + perpY * needleW * 0.55f)
                    path.lineTo(mx - perpX * needleW * 0.55f, my - perpY * needleW * 0.55f)
                    path.close()
                    fill.color = Color.argb((flash * 255f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                    canvas.drawPath(path, fill)

                    stroke.color = Color.argb((flash * 238f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                    stroke.strokeWidth = (0.022f * scale * sizeBoost).coerceAtLeast(1.2f)
                    canvas.drawLine(mx - perpX * glintSpan, my - perpY * glintSpan, mx + perpX * glintSpan, my + perpY * glintSpan, stroke)
                    fill.color = Color.argb((flash * 255f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                    canvas.drawCircle(mx, my, (0.068f * flash + 0.020f) * scale * sizeBoost, fill)
                }
            }

            WeaponArchetype.MAGAZINE -> {
                val fwdLen = (0.42f * flash + 0.14f) * scale * sizeBoost
                val sideLen = (0.28f * flash + 0.09f) * scale * sizeBoost
                val ringR = (0.09f + phase * 0.18f) * scale * sizeBoost

                stroke.color = Color.argb((flash * 172f).toInt().coerceIn(0, 255), glowR, glowG, glowB)
                stroke.strokeWidth = (0.028f * flash * scale * sizeBoost).coerceAtLeast(1.4f)
                canvas.drawCircle(mx + dirX * fwdLen * 0.22f, my + dirY * fwdLen * 0.22f, ringR, stroke)

                path.reset()
                path.moveTo(mx + dirX * fwdLen, my + dirY * fwdLen)
                path.lineTo(mx + dirX * fwdLen * 0.24f + perpX * sideLen * 0.34f, my + dirY * fwdLen * 0.24f + perpY * sideLen * 0.34f)
                path.lineTo(mx + perpX * sideLen, my + perpY * sideLen)
                path.lineTo(mx - dirX * sideLen * 0.30f, my - dirY * sideLen * 0.30f)
                path.lineTo(mx - perpX * sideLen, my - perpY * sideLen)
                path.lineTo(mx + dirX * fwdLen * 0.24f - perpX * sideLen * 0.34f, my + dirY * fwdLen * 0.24f - perpY * sideLen * 0.34f)
                path.close()
                fill.color = Color.argb((flash * 234f).toInt().coerceIn(0, 255), glowR, glowG, glowB)
                canvas.drawPath(path, fill)

                fill.color = Color.argb((flash * 255f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                canvas.drawCircle(mx + dirX * fwdLen * 0.24f, my + dirY * fwdLen * 0.24f, (0.095f * flash + 0.032f) * scale * sizeBoost, fill)
            }

            WeaponArchetype.SCATTER -> {
                val coneLen = (0.46f * flash + 0.15f) * scale * sizeBoost
                val coneHalfW = (0.36f * flash + 0.12f) * scale * sizeBoost

                stroke.color = Color.argb((flash * 204f).toInt().coerceIn(0, 255), glowR, glowG, glowB)
                stroke.strokeWidth = (0.038f * flash * scale * sizeBoost).coerceAtLeast(1.6f)
                canvas.drawLine(
                    mx - perpX * coneHalfW * 0.42f,
                    my - perpY * coneHalfW * 0.42f,
                    mx + perpX * coneHalfW * 0.42f,
                    my + perpY * coneHalfW * 0.42f,
                    stroke,
                )

                path.reset()
                path.moveTo(mx - dirX * coneHalfW * 0.14f, my - dirY * coneHalfW * 0.14f)
                path.lineTo(mx + dirX * coneLen * 0.80f + perpX * coneHalfW, my + dirY * coneLen * 0.80f + perpY * coneHalfW)
                path.lineTo(mx + dirX * coneLen, my + dirY * coneLen)
                path.lineTo(mx + dirX * coneLen * 0.80f - perpX * coneHalfW, my + dirY * coneLen * 0.80f - perpY * coneHalfW)
                path.close()
                fill.color = Color.argb((flash * 196f).toInt().coerceIn(0, 255), glowR, glowG, glowB)
                canvas.drawPath(path, fill)

                stroke.color = Color.argb((flash * 248f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                stroke.strokeWidth = (0.022f * flash * scale * sizeBoost + 0.008f * scale).coerceAtLeast(1.2f)
                val rayCount = if (trait == WeaponTrait.PLASMA_NOVA_FAN) 6 else 5
                for (i in 0 until rayCount) {
                    val fan = (i - (rayCount - 1) * 0.5f) * 0.44f + spinJitter * 0.45f
                    val startDist = coneLen * (0.14f + phase * 0.25f)
                    val endDist = coneLen * (0.94f + phase * 0.56f) * (1f - (if (i == rayCount / 2) 0f else 0.06f))
                    val sx = mx + dirX * startDist + perpX * (startDist * fan * 0.72f)
                    val sy = my + dirY * startDist + perpY * (startDist * fan * 0.72f)
                    val ex = mx + dirX * endDist + perpX * (endDist * fan * 0.72f)
                    val ey = my + dirY * endDist + perpY * (endDist * fan * 0.72f)
                    canvas.drawLine(sx, sy, ex, ey, stroke)
                }

                if (trait == WeaponTrait.DRAGON_BREATH) {
                    val emberR = (0.032f * scale * sizeBoost).coerceAtLeast(1.6f)
                    fill.color = Color.argb((flash * 224f).toInt().coerceIn(0, 255), glowR, glowG, glowB)
                    for (k in -1..1) {
                        val d = coneLen * (0.72f + phase * 0.55f + kotlin.math.abs(k) * 0.10f)
                        val o = coneHalfW * k * 0.65f
                        canvas.drawCircle(mx + dirX * d + perpX * o, my + dirY * d + perpY * o, emberR, fill)
                    }
                }

                fill.color = Color.argb((flash * 248f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
                canvas.drawCircle(mx + dirX * coneLen * 0.16f, my + dirY * coneLen * 0.16f, (0.118f * flash + 0.034f) * scale * sizeBoost, fill)
            }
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
        val edgeScale = activeMaterial.edgeStrength
        when (edgeStyle) {
            edgeCrisp -> {
                face.edgeColor = colEdgeCrisp
                face.edgeWidth = (0.015f * proj.scale * edgeScale).coerceIn(0.80f, 1.75f)
            }
            edgeSubtle -> {
                face.edgeColor = colEdgeSubtle
                face.edgeWidth = (0.011f * proj.scale * edgeScale).coerceIn(0.60f, 1.35f)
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
     * PBR-inspired Blinn-Phong + Fresnel shading model:
     * - Wrapped diffuse + sky hemisphere fill
     * - Half-vector Blinn-Phong specular glint calibrated per [CosmeticSurfaceMaterial]
     * - Grazing-angle Fresnel rim separation (warm sunlight rim vs cool nocturnal rim)
     * - Warm desert sand bounce under downward armor decks & crisp self-lit optics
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
            val pulseScale = (0.94f + 0.16f * glowDiff + activeNightFactor * 0.12f) * ao.coerceIn(0.95f, 1.15f)
            return Color.rgb(
                (br * pulseScale + 18f * activeNightFactor).toInt().coerceIn(0, 255),
                (bg * pulseScale + 16f * activeNightFactor).toInt().coerceIn(0, 255),
                (bb * pulseScale + 14f * activeNightFactor).toInt().coerceIn(0, 255),
            )
        }

        val mat = activeMaterial
        val ndotl = nx * sunX + ny * sunY + nz * sunZ
        val wrap = ((ndotl + 0.52f) / 1.52f).coerceIn(0f, 1f)
        val smoothDiff = wrap * wrap * (3f - 2f * wrap)
        val hemi = ((nz + 1f) * 0.5f).coerceIn(0f, 1f)

        val ndotv = (ny * viewY + nz * viewZ).coerceIn(0f, 1f)
        val ndoth = (nx * halfX + ny * halfY + nz * halfZ).coerceIn(0f, 1f)

        val specExp: Float
        val specStrength: Float
        when (mat) {
            CosmeticSurfaceMaterial.MATTE_COMPOSITE -> { specExp = 7f; specStrength = 0.08f }
            CosmeticSurfaceMaterial.WEATHED_CERAMIC -> { specExp = 11f; specStrength = 0.13f }
            CosmeticSurfaceMaterial.PAINTED_INDUSTRIAL -> { specExp = 18f; specStrength = 0.24f }
            CosmeticSurfaceMaterial.CARBON_FORGED -> { specExp = 26f; specStrength = 0.34f }
            CosmeticSurfaceMaterial.ANODIZED_ALLOY -> { specExp = 30f; specStrength = 0.42f }
            CosmeticSurfaceMaterial.BRUSHED_TITANIUM -> { specExp = 38f; specStrength = 0.54f }
        }
        val blinnSpec = if (ndotl > -0.15f && ndoth > 0.05f) {
            ndoth.pow(specExp) * specStrength * (1f - activeNightFactor * 0.30f) * ao.coerceIn(0.75f, 1.1f)
        } else 0f

        val fresnelBase = (1f - ndotv).let { it * it * (0.45f + 0.55f * it) }
        val rimSun = fresnelBase * (0.35f + 0.65f * ((ndotl + 1f) * 0.5f)) * (0.12f + mat.specularBoost * 0.45f) * (1f - activeNightFactor * 0.45f)
        val rimSky = fresnelBase * (0.08f + activeNightFactor * 0.22f) * (0.40f + 0.60f * hemi)

        val nightDim = 1f - activeNightFactor * 0.24f
        val litAmt = (0.43f + 0.66f * smoothDiff * mat.diffuseContrast) * ao * nightDim
        val warmBoost = ((ndotl - 0.16f) / 0.84f).coerceIn(0f, 1f) * (mat.specularBoost - activeNightFactor * 0.04f).coerceAtLeast(0.02f)
        val coolShade = ((-ndotl + 0.14f) / 1.14f).coerceIn(0f, 1f) * (0.28f + activeNightFactor * 0.16f)
        val sandBounce = ((0.38f - nz) / 1.38f).coerceIn(0f, 1f) * 0.13f * (1f - hemi) * (1f - activeNightFactor * 0.72f)
        val skyFill = (0.035f + 0.025f * activeNightFactor) * hemi * ao

        // Metallic materials tint part of specular reflection with surface hue; dielectrics reflect neutral-warm sun
        val metalBlend = (mat.metallicTint * 2.2f).coerceIn(0f, 0.72f)
        val specR = sunTintR * (1f - metalBlend) + (br * 0.65f + sunTintR * 0.35f) * metalBlend
        val specG = sunTintG * (1f - metalBlend) + (bg * 0.65f + sunTintG * 0.35f) * metalBlend
        val specB = sunTintB * (1f - metalBlend) + (bb * 0.65f + sunTintB * 0.35f) * metalBlend

        var r = br * litAmt + sunTintR * warmBoost + specR * blinnSpec + 242f * rimSun + 118f * (rimSky + skyFill) + 228f * sandBounce
        var g = bg * litAmt + sunTintG * warmBoost + specG * blinnSpec + 214f * rimSun + 158f * (rimSky + skyFill) + 184f * sandBounce
        var b = bb * litAmt + sunTintB * warmBoost + specB * blinnSpec + 162f * rimSun + 218f * (rimSky + skyFill) + 128f * sandBounce

        if (coolShade > 0f) {
            val sr = 42f - activeNightFactor * 16f
            val sg = 52f - activeNightFactor * 16f
            val sb = 68f + activeNightFactor * 18f
            val cs = coolShade * mat.coolShadeScale
            r = r * (1f - cs) + sr * cs
            g = g * (1f - cs * 0.75f) + sg * (cs * 0.75f)
            b = b * (1f - cs * 0.50f) + sb * (cs * 0.50f)
        }

        return Color.rgb(
            r.toInt().coerceIn(0, 255),
            g.toInt().coerceIn(0, 255),
            b.toInt().coerceIn(0, 255),
        )
    }

    /**
     * Emits distinct silhouette architecture and secondary panel-layout plates for each cosmetic design
     * while respecting articulated torso twist, lean, recoil, and reload motion.
     */
    private fun buildCosmeticSilhouetteAndPanels(
        twist: Float,
        lean: Float,
        bob: Float,
        pose: CharacterPose,
        armor: ArmorPlating,
        design: MechCosmeticDesign,
    ) {
        val sinT = sin(twist)
        val cosT = cos(twist)
        val chestZ = jChest.z
        val chestR = jChest.r
        val hf = jHead.f
        val hr = jHead.r
        val hz = jHead.z
        val packBackF = -0.39f + lean * 0.14f + pose.backpackLagF
        val packTopZ = 1.545f + bob - pose.pelvisDropMeters * 0.86f + pose.backpackBounce
        val armSpread = 0.40f + armor.massFactor * 0.08f

        fun rotF(f: Float, r: Float): Float = jChest.f + f * cosT + r * sinT
        fun rotR(f: Float, r: Float): Float = chestR - f * sinT + r * cosT

        // --- A. DISTINCT SILHOUETTE MODIFIERS ---
        when (design.silhouette) {
            CosmeticSilhouette.LOADER_STANDARD -> Unit // Classic exo-loader profile
            CosmeticSilhouette.BULL_BASTION -> {
                // Curved industrial bull-bar arches towering over both shoulders + wide waist guards
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        rotF(0.08f, side * 0.24f), rotR(0.08f, side * 0.24f), chestZ + 0.12f,
                        rotF(0.02f, side * (armSpread + 0.04f)), rotR(0.02f, side * (armSpread + 0.04f)), chestZ + 0.30f,
                        0.030f, 0.026f, 0.024f, 0.022f,
                        6, colMechYellowHi, 1.03f, edgeCrisp, 0.014f, capStart = true, capEnd = true,
                    )
                    emitOrientedBoxLocal(
                        rotF(0.02f, side * (armSpread + 0.05f)), rotR(0.02f, side * (armSpread + 0.05f)), chestZ + 0.30f,
                        0.068f, 0.042f, 0.028f, 0.054f, 0.032f,
                        colSteelBright, 1.04f, edgeCrisp, 0.016f,
                    )
                    emitOrientedBoxLocal(
                        jPelvis.f + 0.02f, jPelvis.r + side * 0.255f, jPelvis.z + 0.05f,
                        0.095f, 0.034f, 0.085f, 0.075f, 0.026f,
                        colMechYellow, 1.01f, edgeCrisp, 0.012f,
                    )
                }
            }
            CosmeticSilhouette.VALKYRIE_SWEEP -> {
                // Swept-back twin dorsal thruster wings + forward-canted V-crest on head
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        packBackF + 0.10f, chestR + side * 0.16f, packTopZ - 0.08f,
                        packBackF - 0.24f, chestR + side * 0.50f, packTopZ + 0.28f,
                        0.072f, 0.022f, 0.024f, 0.012f,
                        4, colMechYellowHi, 1.04f, edgeCrisp, 0.014f, capStart = true, capEnd = true,
                    )
                    emitTaperedPrism(
                        packBackF - 0.02f, chestR + side * 0.20f, packTopZ - 0.18f,
                        packBackF - 0.20f, chestR + side * 0.42f, packTopZ - 0.04f,
                        0.040f, 0.018f, 0.018f, 0.010f,
                        4, colOpticAmber, 1.10f, edgeSubtle, 0.016f, capStart = true, capEnd = true, emissive = true,
                    )
                    emitTaperedPrism(
                        hf + 0.02f, hr + side * 0.04f, hz + 0.10f,
                        hf - 0.10f, hr + side * 0.16f, hz + 0.26f,
                        0.018f, 0.010f, 0.008f, 0.006f,
                        4, colSteelBright, 1.06f, edgeSubtle, 0.016f, capStart = true, capEnd = true,
                    )
                }
            }
            CosmeticSilhouette.TITAN_CITADEL -> {
                // Towering square fortress pauldrons + rear vertical radar mast & armored dorsal shield
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        rotF(-0.01f, side * (armSpread + 0.03f)), rotR(-0.01f, side * (armSpread + 0.03f)), chestZ + 0.21f,
                        0.132f, 0.088f, 0.078f, 0.118f, 0.078f,
                        colMechYellow, 1.02f, edgeCrisp, 0.015f,
                    )
                    emitOrientedBoxLocal(
                        rotF(0.115f, side * (armSpread + 0.03f)), rotR(0.115f, side * (armSpread + 0.03f)), chestZ + 0.21f,
                        0.014f, 0.068f, 0.042f, 0.012f, 0.062f,
                        colOpticAmber, 1.08f, edgeCrisp, 0.018f, emissive = true,
                    )
                }
                emitTaperedPrism(
                    packBackF + 0.08f, chestR + 0.18f, packTopZ,
                    packBackF + 0.08f, chestR + 0.18f, packTopZ + 0.34f,
                    0.022f, 0.022f, 0.016f, 0.016f,
                    4, colSteel, 1.03f, edgeSubtle, 0.014f, capStart = true, capEnd = true,
                )
                emitOrientedBoxLocal(
                    packBackF + 0.08f, chestR + 0.18f, packTopZ + 0.32f,
                    0.022f, 0.118f, 0.038f, 0.018f, 0.104f,
                    colMechYellowHi, 1.05f, edgeCrisp, 0.016f,
                )
            }
            CosmeticSilhouette.STRIDER_RECON -> {
                // Sleek forward-cant brow sensor visor + swept dorsal fin + agile calf stabilizer fins
                emitFrustumBox(
                    hf - 0.06f, hf + 0.21f, hr - 0.088f, hr + 0.088f, hz + 0.04f, hz + 0.10f,
                    hf - 0.08f, hf + 0.16f, hr - 0.062f, hr + 0.062f,
                    colMechYellowHi, 1.04f, edgeCrisp, 0.015f,
                )
                emitTaperedPrism(
                    packBackF + 0.12f, chestR, packTopZ - 0.02f,
                    packBackF - 0.14f, chestR, packTopZ + 0.26f,
                    0.072f, 0.018f, 0.034f, 0.010f,
                    4, colMechYellowHi, 1.04f, edgeCrisp, 0.014f, capStart = true, capEnd = true,
                )
                for (side in -1..1 step 2) {
                    val ankle = if (side < 0) jLAnkle else jRAnkle
                    val knee = if (side < 0) jLKnee else jRKnee
                    emitTaperedPrism(
                        knee.f - 0.05f, ankle.r + side * 0.055f, knee.z - 0.04f,
                        knee.f - 0.16f, ankle.r + side * 0.075f, knee.z + 0.10f,
                        0.030f, 0.012f, 0.012f, 0.008f,
                        4, colOpticAmber, 1.08f, edgeSubtle, 0.014f, capStart = true, capEnd = true, emissive = true,
                    )
                }
            }
            CosmeticSilhouette.ORBITAL_DOME -> {
                // Raised circular collar halo + octagonal comms dome + twin cryo-tanks behind shoulders
                emitOctaRingFrustum(
                    hf, hz + 0.08f, 0.130f, 0.130f,
                    hf, hz + 0.18f, 0.084f, 0.084f,
                    colMechYellowHi, 1.04f, capBottom = true, capTop = true, centerR = hr,
                )
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        packBackF + 0.08f, chestR + side * 0.21f, packTopZ - 0.28f,
                        packBackF + 0.08f, chestR + side * 0.21f, packTopZ + 0.19f,
                        0.062f, 0.062f, 0.056f, 0.056f,
                        8, colSteelBright, 1.04f, edgeCrisp, 0.014f, capStart = true, capEnd = true,
                    )
                    emitTaperedPrism(
                        packBackF + 0.08f, chestR + side * 0.21f, packTopZ + 0.17f,
                        packBackF + 0.08f, chestR + side * 0.21f, packTopZ + 0.21f,
                        0.060f, 0.060f, 0.048f, 0.048f,
                        8, colOpticAmber, 1.12f, edgeNone, 0.017f, capStart = false, capEnd = true, emissive = true,
                    )
                }
            }
            CosmeticSilhouette.EXCAVATOR_RIG -> {
                // Asymmetric work-light crane bar + twin thick exhaust stacks + heavy front roll-bar bumper
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        packBackF + 0.04f, chestR + side * 0.175f, packTopZ - 0.10f,
                        packBackF + 0.02f, chestR + side * 0.175f, packTopZ + 0.28f,
                        0.040f, 0.040f, 0.036f, 0.036f,
                        6, colCharcoalPanel, 0.98f, edgeCrisp, 0.014f, capStart = true, capEnd = true,
                    )
                    emitTaperedPrism(
                        packBackF + 0.02f, chestR + side * 0.175f, packTopZ + 0.26f,
                        packBackF - 0.04f, chestR + side * 0.175f, packTopZ + 0.30f,
                        0.032f, 0.032f, 0.026f, 0.026f,
                        6, colSteelBright, 1.04f, edgeCrisp, 0.015f, capStart = true, capEnd = true,
                    )
                }
                // Overhead work-lamp boom mounted over left shoulder
                emitTaperedPrism(
                    rotF(-0.08f, -0.22f), rotR(-0.08f, -0.22f), chestZ + 0.14f,
                    rotF(0.10f, -0.24f), rotR(0.10f, -0.24f), chestZ + 0.38f,
                    0.020f, 0.020f, 0.018f, 0.018f,
                    4, colSteel, 1.03f, edgeSubtle, 0.014f, capStart = true, capEnd = true,
                )
                emitOrientedBoxLocal(
                    rotF(0.12f, -0.24f), rotR(0.12f, -0.24f), chestZ + 0.38f,
                    0.028f, 0.072f, 0.030f, 0.022f, 0.064f,
                    colOpticAmber, 1.12f, edgeCrisp, 0.018f, emissive = true,
                )
            }
            CosmeticSilhouette.ARTILLERY_FRAME -> {
                // Over-shoulder stabilized long rail pylon on left shoulder + rear brace spade
                emitOrientedBoxLocal(
                    rotF(-0.04f, -0.28f), rotR(-0.04f, -0.28f), chestZ + 0.24f,
                    0.088f, 0.056f, 0.064f, 0.076f, 0.048f,
                    colCharcoalPanel, 0.99f, edgeCrisp, 0.015f,
                )
                emitTaperedPrism(
                    rotF(-0.18f, -0.28f), rotR(-0.18f, -0.28f), chestZ + 0.26f,
                    rotF(0.38f, -0.28f), rotR(0.38f, -0.28f), chestZ + 0.30f,
                    0.028f, 0.028f, 0.020f, 0.020f,
                    6, colSteelBright, 1.05f, edgeCrisp, 0.016f, capStart = true, capEnd = true,
                )
                emitTaperedPrism(
                    rotF(0.36f, -0.28f), rotR(0.36f, -0.28f), chestZ + 0.30f,
                    rotF(0.42f, -0.28f), rotR(0.42f, -0.28f), chestZ + 0.30f,
                    0.026f, 0.026f, 0.018f, 0.018f,
                    6, colOpticAmber, 1.12f, edgeNone, 0.018f, capStart = true, capEnd = true, emissive = true,
                )
                emitOrientedBoxLocal(
                    packBackF - 0.06f, chestR, jPelvis.z + 0.08f,
                    0.052f, 0.220f, 0.054f, 0.036f, 0.190f,
                    colMechYellow, 1.01f, edgeCrisp, 0.014f,
                )
            }
            CosmeticSilhouette.SCARAB_SHELL -> {
                // Smoothly arched wide beetle-like dorsal carapace dome & angled flank plates
                emitOctaRingFrustum(
                    packBackF + 0.06f, packTopZ - 0.34f, 0.16f, 0.26f,
                    packBackF + 0.10f, packTopZ + 0.16f, 0.18f, 0.22f,
                    colMechYellow, 1.01f, capBottom = true, capTop = true, centerR = chestR,
                )
                emitOctaRingFrustum(
                    packBackF + 0.10f, packTopZ + 0.14f, 0.16f, 0.20f,
                    packBackF + 0.14f, packTopZ + 0.22f, 0.10f, 0.12f,
                    colMechYellowHi, 1.04f, capBottom = false, capTop = true, centerR = chestR,
                )
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        rotF(-0.08f, side * 0.31f), rotR(-0.08f, side * 0.31f), chestZ + 0.04f,
                        0.11f, 0.030f, 0.12f, 0.09f, 0.022f,
                        colCharcoalPanel, 0.99f, edgeCrisp, 0.014f,
                    )
                }
            }
            CosmeticSilhouette.VANGUARD_CROWN -> {
                // Tall angular commander dorsal fin crest + dual swept comms whips + shoulder chevrons
                emitFrustumBox(
                    hf - 0.05f, hf + 0.14f, hr - 0.024f, hr + 0.024f, hz + 0.09f, hz + 0.24f,
                    hf - 0.12f, hf + 0.08f, hr - 0.014f, hr + 0.014f,
                    colMechYellowHi, 1.05f, edgeCrisp, 0.016f,
                )
                emitOrientedBoxLocal(
                    hf + 0.11f, hr, hz + 0.19f,
                    0.018f, 0.016f, 0.036f, 0.014f, 0.012f,
                    colOpticAmber, 1.12f, edgeNone, 0.018f, emissive = true,
                )
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        packBackF + 0.04f, chestR + side * 0.16f, packTopZ,
                        packBackF - 0.08f, chestR + side * 0.24f, packTopZ + 0.34f,
                        0.014f, 0.014f, 0.008f, 0.008f,
                        4, colSteelBright, 1.05f, edgeNone, 0.014f, capStart = true, capEnd = true,
                    )
                }
            }
        }

        // --- B. DISTINCT PANEL LAYOUTS & TRIM ---
        when (design.panelLayout) {
            CosmeticPanelLayout.STANDARD_UTILITY -> Unit
            CosmeticPanelLayout.CHEVRON_REACTIVE -> {
                // Angled ERA reactive bricks across chest flanks and thigh plates
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        rotF(0.245f, side * 0.10f), rotR(0.245f, side * 0.10f), chestZ + 0.08f,
                        0.014f, 0.052f, 0.022f, 0.012f, 0.042f,
                        colMechYellowHi, 1.05f, edgeCrisp, 0.018f,
                    )
                    emitOrientedBoxLocal(
                        rotF(0.245f, side * 0.10f), rotR(0.245f, side * 0.10f), chestZ + 0.02f,
                        0.014f, 0.058f, 0.022f, 0.012f, 0.048f,
                        colCharcoalPanel, 0.99f, edgeCrisp, 0.018f,
                    )
                }
            }
            CosmeticPanelLayout.SLATTED_HEAVY -> {
                // Horizontal armored sternum louvers + bold belt seam ribs
                for (row in -1..1) {
                    emitOrientedBoxLocal(
                        rotF(0.246f, 0f), rotR(0.246f, 0f), chestZ + 0.01f + row * 0.046f,
                        0.014f, 0.150f, 0.012f, 0.012f, 0.140f,
                        colSteelDark, 1.00f, edgeCrisp, 0.018f,
                    )
                }
            }
            CosmeticPanelLayout.AERO_STREAMLINE -> {
                // Flush swept intake strips & glowing accent cheek ribs
                for (side in -1..1 step 2) {
                    emitOrientedBoxLocal(
                        rotF(0.18f, side * 0.19f), rotR(0.18f, side * 0.19f), chestZ + 0.05f,
                        0.052f, 0.016f, 0.058f, 0.040f, 0.012f,
                        colOpticAmber, 1.08f, edgeSubtle, 0.018f, emissive = true,
                    )
                }
            }
            CosmeticPanelLayout.HEX_MODULAR -> {
                // Hexagonal center armor medallion + side telemetry rivets
                emitTaperedPrism(
                    rotF(0.232f, 0f), rotR(0.232f, 0f), chestZ + 0.02f,
                    rotF(0.260f, 0f), rotR(0.260f, 0f), chestZ + 0.02f,
                    0.056f, 0.056f, 0.046f, 0.046f,
                    6, colSteelBright, 1.04f, edgeCrisp, 0.018f, capStart = false, capEnd = true,
                )
                emitTaperedPrism(
                    rotF(0.256f, 0f), rotR(0.256f, 0f), chestZ + 0.02f,
                    rotF(0.268f, 0f), rotR(0.268f, 0f), chestZ + 0.02f,
                    0.028f, 0.028f, 0.026f, 0.026f,
                    6, colOpticAmber, 1.12f, edgeNone, 0.019f, capStart = false, capEnd = true, emissive = true,
                )
            }
            CosmeticPanelLayout.CAGED_EXPEDITION -> {
                // External tubular hazard frame rails across chest & side pack bumper bars
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        rotF(0.22f, side * 0.16f), rotR(0.22f, side * 0.16f), chestZ - 0.08f,
                        rotF(0.24f, side * 0.16f), rotR(0.24f, side * 0.16f), chestZ + 0.16f,
                        0.015f, 0.015f, 0.015f, 0.015f,
                        4, colMechYellowHi, 1.05f, edgeCrisp, 0.018f, capStart = true, capEnd = true,
                    )
                }
                emitTaperedPrism(
                    rotF(0.24f, -0.17f), rotR(0.24f, -0.17f), chestZ + 0.15f,
                    rotF(0.24f, 0.17f), rotR(0.24f, 0.17f), chestZ + 0.15f,
                    0.015f, 0.015f, 0.015f, 0.015f,
                    4, colSteelBright, 1.05f, edgeCrisp, 0.019f, capStart = true, capEnd = true,
                )
            }
        }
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
