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
    private val baseMechYellow = Color.parseColor("#A68E6C")        // Weathered olive-khaki desert tan armor
    private val baseMechYellowHi = Color.parseColor("#BCA682")      // Sun-worn upper bevel tan
    private val baseMechYellowWear = Color.parseColor("#7D694D")    // Scuffed lower edge & dusty plate
    private val baseCharcoal = Color.parseColor("#383631")          // Warm weathered dark gunmetal armor
    private val baseCharcoalDark = Color.parseColor("#1E1E1D")      // Deep recessed joints, vents & soles
    private val baseCharcoalPanel = Color.parseColor("#545049")     // Tactical slate-gunmetal inset panels
    private val baseSteel = Color.parseColor("#7C7A72")             // Machined drum & axle steel
    private val baseSteelBright = Color.parseColor("#A8A8A0")       // Highlighted piston rods & rim flanges
    private val baseSteelDark = Color.parseColor("#484640")         // Aged dark gunmetal bearings
    private val baseOpticAmber = Color.parseColor("#30E0F8")        // Crisp electric cyan micro-optics
    private val baseStatusCyan = Color.parseColor("#30E0F8")        // Subtle chest & vent cyan slits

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
    private val colEdgeSubtle = Color.argb(30, 18, 20, 24)        // Restrained hairline recessed seam only
    private val colEdgeCrisp = Color.argb(54, 14, 16, 20)         // Subtle mechanical plate border without cartoon ink

    enum class PartMaterial {
        PAINTED_METAL,
        EXPOSED_STEEL,
        RUBBER_GASKET,
        COMPOSITE_STRUCTURAL,
        OPTIC_GLASS,
        EMISSIVE_CORE,
    }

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

    private val maxFaces = 8192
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

    private val ringAx = FloatArray(16)
    private val ringAy = FloatArray(16)
    private val ringAz = FloatArray(16)
    private val ringBx = FloatArray(16)
    private val ringBy = FloatArray(16)
    private val ringBz = FloatArray(16)
    private val ringCx = FloatArray(16)
    private val ringCy = FloatArray(16)
    private val ringCz = FloatArray(16)
    private val ringDx = FloatArray(16)
    private val ringDy = FloatArray(16)
    private val ringDz = FloatArray(16)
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

        // 1. Cohesive projected directional cast shadow (single continuous tapered silhouette, no detached overlap oval)
        if (drawCastShadow) {
            val hTorso = 1.62f + loadout.armorPlating.massFactor * 0.12f + pose.bodyBobMeters
            val hTip = 1.98f + loadout.armorPlating.massFactor * 0.14f + pose.bodyBobMeters
            val midX = worldX + hTorso * proj.shadowOffsetXPerMeter * 0.78f
            val midY = worldY + hTorso * proj.shadowOffsetYPerMeter * 0.78f
            val tipX = worldX + hTip * proj.shadowOffsetXPerMeter * 0.84f
            val tipY = worldY + hTip * proj.shadowOffsetYPerMeter * 0.84f
            proj.project(midX, midY, 0f, sLeftFootShadow)
            proj.project(tipX, tipY, 0f, sShadowTip)

            val dx = sShadowTip.x - sShadowBase.x
            val dy = sShadowTip.y - sShadowBase.y
            val len = hypot(dx, dy).coerceAtLeast(1f)
            val ux = dx / len
            val uy = dy / len
            val nx = -uy
            val ny = ux
            val wBase = rx * 0.64f
            val wMid = rx * 0.56f
            val wHead = rx * 0.28f

            val path = cache.shadowPath
            path.reset()
            path.moveTo(sShadowBase.x + nx * wBase, sShadowBase.y + ny * wBase)
            path.lineTo(sLeftFootShadow.x + nx * wMid, sLeftFootShadow.y + ny * wMid)
            path.lineTo(sShadowTip.x - ux * (wHead * 0.45f) + nx * wHead, sShadowTip.y - uy * (wHead * 0.45f) + ny * wHead)
            path.lineTo(sShadowTip.x + ux * (wHead * 0.65f), sShadowTip.y + uy * (wHead * 0.65f))
            path.lineTo(sShadowTip.x - ux * (wHead * 0.45f) - nx * wHead, sShadowTip.y - uy * (wHead * 0.45f) - ny * wHead)
            path.lineTo(sLeftFootShadow.x - nx * wMid, sLeftFootShadow.y - ny * wMid)
            path.lineTo(sShadowBase.x - nx * wBase, sShadowBase.y - ny * wBase)
            path.close()

            val castAlpha = ((if (drawSoftLayer) 42f else 58f) * shadowAlphaScale).toInt().coerceIn(14, 72)
            fill.color = Color.argb(castAlpha, 38, 22, 13)
            canvas.drawPath(path, fill)
        }

        // 2. Feathered radial ambient occlusion pool under the heavy chassis
        if (drawSoftLayer) {
            cache.drawRadialShaderEllipse(
                canvas = canvas,
                shader = cache.softShadowRadialShader,
                cx = sShadowBase.x,
                cy = sShadowBase.y,
                rx = rx * 1.38f,
                ry = ry * 1.32f,
                alpha = (152f * shadowAlphaScale.coerceIn(0.45f, 1.15f)).toInt().coerceIn(52, 198),
            )
        } else {
            fill.color = Color.argb(68, 30, 18, 11)
            cache.rectA.set(
                sShadowBase.x - rx * 0.88f,
                sShadowBase.y - ry * 0.84f,
                sShadowBase.x + rx * 0.88f,
                sShadowBase.y + ry * 0.84f,
            )
            canvas.drawOval(cache.rectA, fill)
        }

        // 3. Oriented per-foot grounded contact shadows matching exact stride placement & equipped feet silhouette
        val activeBlend = pose.activePoseBlend
        val legSpacing = 0.168f + activeBlend * 0.010f
        val lFootF = pose.leftFootF + 0.036f
        val rFootF = pose.rightFootF + 0.036f
        val lFootR = pose.pelvisShiftR * 0.25f - legSpacing
        val rFootR = pose.pelvisShiftR * 0.25f + legSpacing
        proj.project(worldX + fwdX * lFootF + rightX * lFootR, worldY + fwdY * lFootF + rightY * lFootR, 0f, sLeftFootShadow)
        proj.project(worldX + fwdX * rFootF + rightX * rFootR, worldY + fwdY * rFootF + rightY * rFootR, 0f, sRightFootShadow)
        // Compute projected screen-space angle of mech forward axis so elongated boots cast correctly rotated shadows
        proj.project(worldX + fwdX * (lFootF + 0.15f) + rightX * lFootR, worldY + fwdY * (lFootF + 0.15f) + rightY * lFootR, 0f, sShadowTip)
        val fdx = sShadowTip.x - sLeftFootShadow.x
        val fdy = sShadowTip.y - sLeftFootShadow.y
        val footScreenAngleDeg = kotlin.math.atan2(fdy, fdx) * (180f / PI.toFloat())

        val lSpread = 1f + (1f - pose.leftFootContact) * 0.20f
        val rSpread = 1f + (1f - pose.rightFootContact) * 0.20f
        val feetArch = loadout.equipment.feet?.visualVariant?.archetype
        val footLenMult = when (feetArch) {
            null -> 0.72f
            VisualShapeArchetype.AEGIS_SIEGE -> 1.18f
            VisualShapeArchetype.PHANTOM_RECON -> 1.14f
            VisualShapeArchetype.SENTINEL_GYRO -> 1.05f
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> 1.02f
        }
        val footWidMult = when (feetArch) {
            null -> 0.68f
            VisualShapeArchetype.AEGIS_SIEGE -> 1.28f
            VisualShapeArchetype.PHANTOM_RECON -> 0.78f
            VisualShapeArchetype.SENTINEL_GYRO -> 1.22f
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> 1.00f
        }
        val armorScale = 1f + loadout.armorPlating.massFactor * 0.10f
        val bootRx = proj.widthToPixels(0.195f * armorScale * footLenMult)
        val bootRy = proj.depthToPixels(0.145f * armorScale * footWidMult)
        val lAlpha = ((48f + 78f * pose.leftFootContact) * shadowAlphaScale.coerceIn(0.45f, 1.1f)).toInt().coerceIn(28, 128)
        val rAlpha = ((48f + 78f * pose.rightFootContact) * shadowAlphaScale.coerceIn(0.45f, 1.1f)).toInt().coerceIn(28, 128)

        canvas.save()
        canvas.translate(sLeftFootShadow.x, sLeftFootShadow.y)
        canvas.rotate(footScreenAngleDeg)
        fill.color = Color.argb(lAlpha, 24, 14, 9)
        cache.rectA.set(-bootRx * lSpread, -bootRy * lSpread, bootRx * lSpread, bootRy * lSpread)
        canvas.drawOval(cache.rectA, fill)
        canvas.restore()

        canvas.save()
        canvas.translate(sRightFootShadow.x, sRightFootShadow.y)
        canvas.rotate(footScreenAngleDeg)
        fill.color = Color.argb(rAlpha, 24, 14, 9)
        cache.rectA.set(-bootRx * rSpread, -bootRy * rSpread, bootRx * rSpread, bootRy * rSpread)
        canvas.drawOval(cache.rectA, fill)
        canvas.restore()
    }

    /**
     * Draws lightweight ground transition ring, live weapon muzzle blasts, and overhead reload gauge
     * over a GPU-rendered 3D mech without building any CPU polygon faces.
     */
    fun drawEffectsOverlayOnly(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        worldX: Float,
        worldY: Float,
        pose: CharacterPose,
        nightFactor: Float,
        loadout: MechLoadout,
    ) {
        this.activeNightFactor = nightFactor.coerceIn(0f, 1f)
        this.originX = worldX
        this.originY = worldY
        this.fwdX = cos(pose.facingAngleRad)
        this.fwdY = sin(pose.facingAngleRad)
        this.rightX = -this.fwdY
        this.rightY = this.fwdX
        this.activeProj = proj
        this.faceCount = 0

        val scale = proj.scale
        val effKick = if (pose.fireRecoilKick > 0f) pose.fireRecoilKick else pose.fireRecoil
        val reload = pose.reloadProgress
        val reloadBell = if (reload > 0f) sin(reload * PI.toFloat()) else 0f
        solveSkeleton(
            pose.bodyBobMeters,
            pose.torsoLean,
            pose.torsoTwist,
            pose.activePoseBlend,
            effKick,
            reload,
            reloadBell,
            pose,
            loadout,
        )

        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val strokeCapBackup = stroke.strokeCap
        val strokeJoinBackup = stroke.strokeJoin
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND

        val pulse = pose.transitionPulse
        if (pulse > 0.01f) {
            drawTransitionGroundRing(canvas, proj, cache, stroke, worldX, worldY, pulse, pose.isActivatingTransition)
        }
        drawWeaponEffects(canvas, proj, cache, fill, stroke, scale, effKick, reload, pose, loadout.weaponModel)
        if (pulse > 0.01f) {
            drawTransitionRimHighlight(canvas, proj, cache, stroke, scale, pulse, pose.isActivatingTransition, pose.activePoseBlend)
        }

        stroke.strokeCap = strokeCapBackup
        stroke.strokeJoin = strokeJoinBackup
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
        buildMechArmsAndAttachments(reloadBell, reload, loadout.armAttachment, loadout.armorPlating, eq.arms)
        buildSensorHeadAndRollCage(lean, bob, activeBlend, pose, loadout.armorPlating, eq.helmet)
        buildCosmeticSilhouetteAndPanels(twist, lean, bob, pose, loadout.armorPlating, activeCosmetic)
        buildEquippedRightWeapon(effKick, reload, loadout.weaponModel)

        // 2. Sort visible faces strictly back-to-front by exact orthographic camera depth
        sortFaces()

        // 3. Rasterize sorted armored facets with single-pass FILL_AND_STROKE anti-crack seams (halves drawPath overhead)
        val path = cache.pathA
        val seamStrokeW = (0.0065f * scale).coerceIn(0.36f, 0.72f)
        fill.style = Paint.Style.FILL_AND_STROKE
        fill.strokeCap = Paint.Cap.ROUND
        fill.strokeJoin = Paint.Join.ROUND
        fill.strokeWidth = seamStrokeW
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

            if (f.edgeWidth > 0f) {
                stroke.color = f.edgeColor
                stroke.strokeWidth = f.edgeWidth
                canvas.drawPath(path, stroke)
            }
        }
        fill.style = Paint.Style.FILL

        // 4. Minimal recessed optic glint only under deep darkness (no daylight/plastic wash blobs)
        if (activeNightFactor > 0.45f) {
            val nightGlowAlpha = ((activeNightFactor - 0.45f) / 0.55f * 32f).toInt().coerceIn(0, 34)
            val visorFacingScale = (0.45f + 0.55f * (-fwdY * 0.5f + 0.5f)).coerceIn(0.25f, 1.0f)
            projJointScreen(jHead, sHeadTop)
            cache.drawRadialShaderEllipse(
                canvas = canvas,
                shader = cache.getOrCreateGlowShader(colOpticAmber),
                cx = sHeadTop.x + fwdX * 0.11f * scale,
                cy = sHeadTop.y + fwdY * 0.11f * proj.sinPitch * scale,
                rx = 0.14f * scale,
                ry = 0.10f * scale,
                alpha = (nightGlowAlpha * visorFacingScale).toInt(),
            )
        }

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

        // 1. Machined rotary hip axle drum + rubber socket bellows bridging hip to femur
        emitCylinderSegmented(
            hip.f, hip.r - sideSign * 0.064f, hip.z,
            hip.f, hip.r + sideSign * 0.070f, hip.z,
            0.076f, 0.074f,
            colCharcoal, 0.90f, sides = 12, collarBevel = true, material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitCylinderSegmented(
            hip.f, hip.r - sideSign * 0.072f, hip.z,
            hip.f, hip.r + sideSign * 0.076f, hip.z,
            0.038f, 0.038f,
            colSteel, 1.02f, depthBias = 0.002f, sides = 10, collarBevel = true, material = PartMaterial.EXPOSED_STEEL,
        )

        val thMidAF = hip.f + (knee.f - hip.f) * 0.14f
        val thMidAR = hip.r + (knee.r - hip.r) * 0.14f
        val thMidAZ = hip.z + (knee.z - hip.z) * 0.14f
        val thMidBF = hip.f + (knee.f - hip.f) * 0.82f
        val thMidBR = hip.r + (knee.r - hip.r) * 0.82f
        val thMidBZ = hip.z + (knee.z - hip.z) * 0.82f
        val thMidF = (thMidAF + thMidBF) * 0.5f
        val thMidR = (thMidAR + thMidBR) * 0.5f
        val thMidZ = (thMidAZ + thMidBZ) * 0.5f

        val grAF = knee.f + (ankle.f - knee.f) * 0.16f
        val grAR = knee.r + (ankle.r - knee.r) * 0.16f
        val grAZ = knee.z + (ankle.z - knee.z) * 0.16f
        val grBF = knee.f + (ankle.f - knee.f) * 0.84f
        val grBR = knee.r + (ankle.r - knee.r) * 0.84f
        val grBZ = knee.z + (ankle.z - knee.z) * 0.84f

        // 2. Rubber actuator bellows + inner femur & tibia structural cores + rear steel damper pistons
        emitBellowsJoint(
            hip.f, hip.r, hip.z - 0.01f,
            thMidAF + (knee.f - hip.f) * 0.05f, thMidAR, thMidAZ,
            radius = 0.062f, ribs = 3, ao = 0.84f,
        )
        emitCylinderSegmented(
            hip.f, hip.r, hip.z - 0.01f,
            knee.f, knee.r, knee.z + 0.01f,
            0.058f, 0.050f,
            colCharcoalDark, 0.88f, sides = 10, collarBevel = false, material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitCylinderSegmented(
            hip.f - 0.048f, hip.r + sideSign * 0.036f, hip.z - 0.03f,
            knee.f - 0.045f, knee.r + sideSign * 0.032f, knee.z + 0.03f,
            0.019f, 0.016f,
            colSteelBright, 1.04f, depthBias = 0.002f, sides = 10, collarBevel = true, material = PartMaterial.EXPOSED_STEEL,
        )
        emitBellowsJoint(
            thMidBF, thMidBR, thMidBZ,
            knee.f, knee.r, knee.z + 0.015f,
            radius = 0.056f, ribs = 2, ao = 0.84f,
        )
        emitCylinderSegmented(
            knee.f, knee.r, knee.z - 0.01f,
            ankle.f, ankle.r, ankle.z + 0.02f,
            0.052f, 0.044f,
            colCharcoalDark, 0.88f, sides = 10, collarBevel = false, material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitBellowsJoint(
            knee.f, knee.r, knee.z - 0.015f,
            grAF, grAR, grAZ,
            radius = 0.054f, ribs = 2, ao = 0.84f,
        )

        // 3. Machined twin-clevis knee hinge drum + exposed steel axle pin
        emitCylinderSegmented(
            knee.f, knee.r - sideSign * 0.084f, knee.z,
            knee.f, knee.r + sideSign * 0.084f, knee.z,
            0.068f, 0.068f,
            colCharcoal, 0.92f, depthBias = 0.003f, sides = 12, collarBevel = true, material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitCylinderSegmented(
            knee.f, knee.r - sideSign * 0.094f, knee.z,
            knee.f, knee.r + sideSign * 0.094f, knee.z,
            0.036f, 0.036f,
            colSteelBright, 1.05f, depthBias = 0.005f, sides = 12, collarBevel = true, material = PartMaterial.EXPOSED_STEEL,
        )

        when (legsArch) {
            null -> {
                // Unequipped bare hydraulic skeleton: exposed twin steel damper tubes + structural hip clevis
                emitCylinderSegmented(
                    hip.f + 0.025f, hip.r, hip.z - 0.05f,
                    knee.f + 0.020f, knee.r, knee.z + 0.04f,
                    0.018f, 0.015f,
                    colSteel, 1.02f, depthBias = 0.003f, sides = 10, collarBevel = true, material = PartMaterial.EXPOSED_STEEL,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                val thScale = 1f + armor.massFactor * 0.16f
                emitTaperedPrism(
                    thMidAF, thMidAR, thMidAZ,
                    thMidBF, thMidBR, thMidBZ,
                    0.112f * thScale, 0.104f * thScale,
                    0.094f * thScale, 0.086f * thScale,
                    8, legsPri, 0.98f, edgeNone, 0.003f, capStart = true, capEnd = true, material = PartMaterial.PAINTED_METAL,
                )
                // Stepped outer thigh armor slab inside dark composite channel
                emitSteppedArmorPlate(
                    thMidF, thMidR + sideSign * (0.096f + armor.massFactor * 0.020f), thMidZ,
                    0.056f + armor.massFactor * 0.016f, 0.018f + armor.massFactor * 0.010f, 0.072f + armor.massFactor * 0.020f,
                    colCharcoalPanel, colCharcoalDark, ao = 0.95f, depthBias = 0.006f, plateMat = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                // Chamfered industrial knee armor block
                emitChamferedOrientedBox(
                    knee.f + 0.064f + armor.massFactor * 0.014f, knee.r, knee.z + 0.008f,
                    0.036f + armor.massFactor * 0.012f, 0.068f + armor.massFactor * 0.016f, 0.062f + armor.massFactor * 0.014f,
                    0.028f + armor.massFactor * 0.009f, 0.056f + armor.massFactor * 0.012f,
                    legsHi, 1.03f, edgeSubtle, 0.008f, material = PartMaterial.PAINTED_METAL,
                )
                // Contoured 8-sided composite shin + stepped chamfered painted greave
                val shinScale = 1f + armor.massFactor * 0.20f
                emitTaperedPrism(
                    grAF, knee.r, grAZ,
                    grBF, ankle.r, grBZ,
                    0.088f * shinScale, 0.084f * shinScale,
                    0.072f * shinScale, 0.068f * shinScale,
                    8, colCharcoalPanel, 0.94f, edgeNone, 0.003f, capStart = true, capEnd = true, material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitSteppedArmorPlate(
                    (grAF + grBF) * 0.5f + 0.052f, ankle.r, (grAZ + grBZ) * 0.5f + 0.01f,
                    0.024f, 0.058f, 0.094f,
                    legsPri, colCharcoalDark, ao = 1.00f, depthBias = 0.006f, plateMat = PartMaterial.PAINTED_METAL,
                )
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                // Chamfered heavy thigh armor + stepped outer tasset flank shield
                emitTaperedPrism(
                    thMidAF, thMidAR, thMidAZ,
                    thMidBF, thMidBR, thMidBZ,
                    0.134f, 0.128f,
                    0.116f, 0.112f,
                    8, legsPri, 0.97f, edgeNone, 0.004f, capStart = true, capEnd = true, material = PartMaterial.PAINTED_METAL,
                )
                emitSteppedArmorPlate(
                    thMidF + 0.012f, thMidR + sideSign * 0.136f, thMidZ + 0.014f,
                    0.072f, 0.024f, 0.106f,
                    legsHi, colCharcoalDark, ao = 1.02f, depthBias = 0.008f, plateMat = PartMaterial.PAINTED_METAL,
                )
                // Chamfered heavy wedge siege knee ram shield + hazard center plate
                emitChamferedBox(
                    knee.f + 0.036f, knee.f + 0.126f,
                    knee.r - 0.092f, knee.r + 0.092f,
                    knee.z - 0.076f, knee.z + 0.084f,
                    knee.f + 0.046f, knee.f + 0.102f,
                    knee.r - 0.074f, knee.r + 0.074f,
                    legsPri, 1.02f, edgeSubtle, 0.009f, cornerChamfer = 0.022f, bevelZ = 0.024f, material = PartMaterial.PAINTED_METAL,
                )
                emitSteppedArmorPlate(
                    knee.f + 0.124f, knee.r, knee.z + 0.004f,
                    0.012f, 0.056f, 0.052f,
                    legsAcc, colCharcoalDark, ao = 1.03f, depthBias = 0.011f, plateMat = PartMaterial.PAINTED_METAL,
                )
                // Broad beveled pillar greaves + stepped outer bumper slabs
                emitTaperedPrism(
                    grAF, knee.r, grAZ,
                    grBF, ankle.r, grBZ,
                    0.110f, 0.106f,
                    0.100f, 0.096f,
                    8, legsPri, 0.97f, edgeNone, 0.004f, capStart = true, capEnd = true, material = PartMaterial.PAINTED_METAL,
                )
                emitSteppedArmorPlate(
                    (grAF + grBF) * 0.5f, ankle.r + sideSign * 0.108f, (grAZ + grBZ) * 0.5f,
                    0.062f, 0.022f, 0.106f,
                    legsHi, colCharcoalDark, ao = 1.00f, depthBias = 0.008f, plateMat = PartMaterial.PAINTED_METAL,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Sculpted 10-sided stealth thigh + exposed chrome twin hydraulic damper pistons
                emitTaperedPrism(
                    thMidAF, thMidAR, thMidAZ,
                    thMidBF, thMidBR, thMidBZ,
                    0.082f, 0.074f,
                    0.066f, 0.060f,
                    10, legsPri, 0.98f, edgeNone, 0.003f, capStart = true, capEnd = true, material = PartMaterial.PAINTED_METAL,
                )
                emitCylinderSegmented(
                    hip.f + 0.042f, hip.r + sideSign * 0.042f, hip.z - 0.04f,
                    knee.f + 0.036f, knee.r + sideSign * 0.038f, knee.z + 0.04f,
                    0.017f, 0.015f,
                    colSteelBright, 1.05f, depthBias = 0.005f, sides = 10, collarBevel = true, material = PartMaterial.EXPOSED_STEEL,
                )
                // Multi-faceted swept knee blade fin
                emitTaperedPrism(
                    knee.f + 0.035f, knee.r, knee.z - 0.018f,
                    knee.f + 0.130f, knee.r, knee.z + 0.100f,
                    0.038f, 0.028f,
                    0.016f, 0.012f,
                    8, legsPri, 1.03f, edgeNone, 0.010f, capStart = true, capEnd = true, material = PartMaterial.PAINTED_METAL,
                )
                emitTaperedPrism(
                    grAF, knee.r, grAZ,
                    grBF, ankle.r, grBZ,
                    0.068f, 0.062f,
                    0.052f, 0.048f,
                    10, legsPri, 0.99f, edgeNone, 0.004f, capStart = true, capEnd = true, material = PartMaterial.PAINTED_METAL,
                )
                emitTaperedPrism(
                    grAF - 0.038f, knee.r, grAZ + 0.02f,
                    grAF - 0.088f, knee.r, grAZ - 0.09f,
                    0.020f, 0.014f,
                    0.010f, 0.008f,
                    6, legsAcc, 1.06f, edgeNone, 0.008f, capStart = true, capEnd = true, emissive = true,
                )
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                // Smooth 10-sided thigh + 10-sided outer energy cell cylinder with steel caps
                emitTaperedPrism(
                    thMidAF, thMidAR, thMidAZ,
                    thMidBF, thMidBR, thMidBZ,
                    0.106f, 0.096f,
                    0.084f, 0.078f,
                    10, legsPri, 1.00f, edgeNone, 0.003f, capStart = true, capEnd = true, material = PartMaterial.PAINTED_METAL,
                )
                emitCylinderSegmented(
                    thMidF - 0.01f, thMidR + sideSign * 0.098f, thMidZ + 0.052f,
                    thMidF - 0.01f, thMidR + sideSign * 0.098f, thMidZ - 0.062f,
                    0.029f, 0.028f,
                    colSteel, 1.02f, depthBias = 0.006f, sides = 10, collarBevel = true, material = PartMaterial.EXPOSED_STEEL,
                )
                emitCylinderSegmented(
                    thMidF - 0.01f, thMidR + sideSign * 0.098f, thMidZ + 0.032f,
                    thMidF - 0.01f, thMidR + sideSign * 0.098f, thMidZ - 0.042f,
                    0.031f, 0.030f,
                    legsAcc, 1.06f, depthBias = 0.007f, sides = 10, collarBevel = false, material = PartMaterial.EMISSIVE_CORE,
                )
                // Double-ringed 12-sided gimbal knee drum + emerald core hub + beveled knee cap
                emitCylinderSegmented(
                    knee.f, knee.r - sideSign * 0.102f, knee.z,
                    knee.f, knee.r + sideSign * 0.102f, knee.z,
                    0.025f, 0.025f,
                    legsAcc, 1.06f, depthBias = 0.008f, sides = 12, collarBevel = false, material = PartMaterial.EMISSIVE_CORE,
                )
                emitBeveledDome(
                    knee.f + 0.044f, knee.r, knee.z - 0.024f,
                    knee.f + 0.092f, knee.r, knee.z + 0.042f,
                    0.044f, 0.058f,
                    legsHi, 1.02f, depthBias = 0.009f, sides = 10, material = PartMaterial.PAINTED_METAL,
                )
                // Rounded 10-sided shin greave + twin exposed steel shock absorbers
                emitTaperedPrism(
                    grAF, knee.r, grAZ,
                    grBF, ankle.r, grBZ,
                    0.084f, 0.080f,
                    0.070f, 0.066f,
                    10, legsPri, 0.99f, edgeNone, 0.004f, capStart = true, capEnd = true, material = PartMaterial.PAINTED_METAL,
                )
                for (rSign in -1..1 step 2) {
                    emitCylinderSegmented(
                        knee.f - 0.058f, knee.r + rSign * 0.034f, knee.z - 0.02f,
                        ankle.f - 0.054f, ankle.r + rSign * 0.030f, ankle.z + 0.04f,
                        0.017f, 0.016f,
                        colSteelBright, 1.03f, depthBias = 0.005f, sides = 10, collarBevel = true, material = PartMaterial.EXPOSED_STEEL,
                    )
                }
            }
        }

        // Rear steel calf hydraulic piston (all except Sentinel which already mounts twin shocks)
        if (legsArch != VisualShapeArchetype.SENTINEL_GYRO) {
            emitCylinderSegmented(
                knee.f - 0.058f, knee.r, knee.z - 0.03f,
                ankle.f - 0.052f, ankle.r, ankle.z + 0.04f,
                0.020f, 0.018f,
                colSteelBright, 1.02f, depthBias = 0.003f, sides = 10, collarBevel = true, material = PartMaterial.EXPOSED_STEEL,
            )
        }

        if (legsTier >= 3) {
            emitSteppedArmorPlate(
                thMidF + 0.066f, thMidR + sideSign * 0.058f, thMidZ,
                0.014f, 0.018f, 0.052f,
                legsRarityCol, colCharcoalDark, ao = 1.04f, depthBias = 0.010f,
                plateMat = if (legsTier >= 5) PartMaterial.EMISSIVE_CORE else PartMaterial.EXPOSED_STEEL,
            )
        }

        // 4. Sealed Ankle Rubber Gaiter, Exposed Steel Rotary Hub & Vulcanized Multi-Material Feet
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

        emitBellowsJoint(
            grBF, ankle.r, ankle.z + 0.055f,
            ankle.f, ankle.r, ankle.z + 0.012f,
            radius = 0.054f, ribs = 2, ao = 0.85f,
        )
        emitCylinderSegmented(
            ankle.f, ankle.r - sideSign * 0.078f, ankle.z + 0.015f,
            ankle.f, ankle.r + sideSign * 0.078f, ankle.z + 0.015f,
            0.044f, 0.044f,
            colSteelBright, 1.03f, depthBias = 0.006f, sides = 12, collarBevel = true, material = PartMaterial.EXPOSED_STEEL,
        )

        when (feetArch) {
            null -> {
                emitChamferedBox(
                    ankle.f - 0.075f, ankle.f + 0.115f,
                    ankle.r - 0.056f, ankle.r + 0.056f,
                    heelSoleZ, heelSoleZ + 0.042f,
                    ankle.f - 0.060f, ankle.f + 0.092f,
                    ankle.r - 0.048f, ankle.r + 0.048f,
                    colSteelDark, 0.94f, edgeSubtle, 0.004f,
                    topExtraZ = toeSlopeDelta, material = PartMaterial.EXPOSED_STEEL,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                val heelF = ankle.f - 0.105f
                val toeF = ankle.f + 0.180f
                // Matte vulcanized rubber tread sole
                emitChamferedBox(
                    heelF, toeF,
                    ankle.r - 0.096f, ankle.r + 0.096f,
                    heelSoleZ, heelSoleZ + 0.052f,
                    heelF + 0.006f, toeF - 0.004f,
                    ankle.r - 0.092f, ankle.r + 0.092f,
                    colCharcoalDark, 0.84f, edgeCrisp, 0.004f,
                    topExtraZ = toeSlopeDelta, material = PartMaterial.RUBBER_GASKET,
                )
                // Machined steel midsole rim
                emitChamferedBox(
                    heelF + 0.008f, toeF - 0.008f,
                    ankle.r - 0.088f, ankle.r + 0.088f,
                    heelSoleZ + 0.050f, heelSoleZ + 0.070f,
                    heelF + 0.010f, toeF - 0.010f,
                    ankle.r - 0.084f, ankle.r + 0.084f,
                    colSteel, 0.98f, edgeNone, 0.005f,
                    topExtraZ = toeSlopeDelta * 0.90f, material = PartMaterial.EXPOSED_STEEL,
                )
                // Chamfered painted armored instep + toe bumper
                emitChamferedBox(
                    heelF + 0.012f, toeF - 0.045f,
                    ankle.r - 0.078f, ankle.r + 0.078f,
                    heelSoleZ + 0.068f, ankle.z + 0.022f + heelLift * 0.35f,
                    heelF + 0.022f, ankle.f + 0.078f,
                    ankle.r - 0.066f, ankle.r + 0.066f,
                    feetPri, 1.00f, edgeSubtle, 0.006f,
                    topExtraZ = toeSlopeDelta * 0.60f, material = PartMaterial.PAINTED_METAL,
                )
                emitChamferedBox(
                    toeF - 0.058f, toeF + 0.014f,
                    ankle.r - 0.082f, ankle.r + 0.082f,
                    heelSoleZ + 0.052f + toeSlopeDelta * 0.72f, heelSoleZ + 0.112f + toeSlopeDelta * 0.80f,
                    toeF - 0.050f, toeF - 0.008f,
                    ankle.r - 0.068f, ankle.r + 0.068f,
                    colCharcoalPanel, 0.95f, edgeSubtle, 0.007f,
                    topExtraZ = toeSlopeDelta * 0.25f, material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitChamferedBox(
                    heelF - 0.022f, heelF + 0.032f,
                    ankle.r - 0.068f, ankle.r + 0.068f,
                    heelSoleZ + 0.024f, heelSoleZ + 0.092f,
                    heelF - 0.012f, heelF + 0.032f,
                    ankle.r - 0.058f, ankle.r + 0.058f,
                    colCharcoalPanel, 0.94f, edgeNone, 0.005f, material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                val heelF = ankle.f - 0.135f
                val toeF = ankle.f + 0.205f
                emitChamferedBox(
                    heelF, toeF,
                    ankle.r - 0.134f, ankle.r + 0.134f,
                    heelSoleZ, heelSoleZ + 0.070f,
                    heelF + 0.012f, toeF - 0.010f,
                    ankle.r - 0.122f, ankle.r + 0.122f,
                    colCharcoalDark, 0.84f, edgeCrisp, 0.004f,
                    topExtraZ = toeSlopeDelta, material = PartMaterial.RUBBER_GASKET,
                )
                emitChamferedBox(
                    heelF + 0.016f, toeF - 0.025f,
                    ankle.r - 0.112f, ankle.r + 0.112f,
                    heelSoleZ + 0.068f, ankle.z + 0.036f + heelLift * 0.35f,
                    heelF + 0.026f, ankle.f + 0.096f,
                    ankle.r - 0.092f, ankle.r + 0.092f,
                    feetPri, 1.00f, edgeSubtle, 0.006f,
                    topExtraZ = toeSlopeDelta * 0.55f, material = PartMaterial.PAINTED_METAL,
                )
                emitChamferedBox(
                    toeF - 0.052f, toeF + 0.032f,
                    ankle.r - 0.126f, ankle.r + 0.126f,
                    heelSoleZ + 0.038f + toeSlopeDelta * 0.72f, heelSoleZ + 0.124f + toeSlopeDelta * 0.85f,
                    toeF - 0.042f, toeF + 0.006f,
                    ankle.r - 0.104f, ankle.r + 0.104f,
                    feetHi, 1.02f, edgeSubtle, 0.008f,
                    topExtraZ = toeSlopeDelta * 0.30f, material = PartMaterial.EXPOSED_STEEL,
                )
                emitChamferedBox(
                    heelF - 0.048f, heelF + 0.032f,
                    ankle.r - 0.102f, ankle.r + 0.102f,
                    heelSoleZ + 0.012f, heelSoleZ + 0.106f,
                    heelF - 0.022f, heelF + 0.032f,
                    ankle.r - 0.082f, ankle.r + 0.082f,
                    feetAcc, 0.98f, edgeSubtle, 0.006f, material = PartMaterial.PAINTED_METAL,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                val heelF = ankle.f - 0.090f
                val toeF = ankle.f + 0.218f
                emitChamferedBox(
                    heelF, ankle.f + 0.095f,
                    ankle.r - 0.072f, ankle.r + 0.072f,
                    heelSoleZ, heelSoleZ + 0.044f,
                    heelF + 0.010f, ankle.f + 0.082f,
                    ankle.r - 0.064f, ankle.r + 0.064f,
                    feetPri, 0.96f, edgeSubtle, 0.004f,
                    topExtraZ = toeSlopeDelta * 0.4f, material = PartMaterial.PAINTED_METAL,
                )
                for (clawSide in -1..1 step 2) {
                    val cR = ankle.r + clawSide * 0.044f
                    emitTaperedPrism(
                        ankle.f + 0.075f, cR, heelSoleZ + 0.032f + toeSlopeDelta * 0.45f,
                        toeF, cR + clawSide * 0.012f, heelSoleZ + 0.018f + toeSlopeDelta,
                        0.032f, 0.024f,
                        0.014f, 0.014f,
                        8, colSteelBright, 1.04f, edgeNone, 0.007f, capStart = true, capEnd = true, material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                emitTaperedPrism(
                    heelF + 0.020f, ankle.r, heelSoleZ + 0.042f,
                    heelF - 0.078f, ankle.r, heelSoleZ + 0.078f,
                    0.026f, 0.036f,
                    0.012f, 0.018f,
                    8, feetAcc, 1.04f, edgeNone, 0.007f, capStart = true, capEnd = true, emissive = true,
                )
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                val heelF = ankle.f - 0.115f
                val toeF = ankle.f + 0.185f
                emitChamferedBox(
                    heelF, toeF,
                    ankle.r - 0.082f, ankle.r + 0.082f,
                    heelSoleZ, heelSoleZ + 0.054f,
                    heelF + 0.008f, toeF - 0.008f,
                    ankle.r - 0.074f, ankle.r + 0.074f,
                    colCharcoalDark, 0.85f, edgeCrisp, 0.004f,
                    topExtraZ = toeSlopeDelta, material = PartMaterial.RUBBER_GASKET,
                )
                emitChamferedBox(
                    heelF + 0.015f, toeF - 0.022f,
                    ankle.r - 0.070f, ankle.r + 0.070f,
                    heelSoleZ + 0.052f, ankle.z + 0.024f + heelLift * 0.35f,
                    heelF + 0.022f, ankle.f + 0.082f,
                    ankle.r - 0.060f, ankle.r + 0.060f,
                    feetPri, 1.00f, edgeSubtle, 0.006f,
                    topExtraZ = toeSlopeDelta * 0.6f, material = PartMaterial.PAINTED_METAL,
                )
                for (padSide in -1..1 step 2) {
                    val rInner = ankle.r + padSide * 0.072f
                    val rOuter = ankle.r + padSide * 0.128f
                    val rOuterTop = ankle.r + padSide * 0.114f
                    emitChamferedBox(
                        ankle.f - 0.055f, ankle.f + 0.078f,
                        minOf(rInner, rOuter), maxOf(rInner, rOuter),
                        heelSoleZ, heelSoleZ + 0.058f,
                        ankle.f - 0.045f, ankle.f + 0.062f,
                        minOf(rInner, rOuterTop), maxOf(rInner, rOuterTop),
                        feetHi, 1.01f, edgeSubtle, 0.007f,
                        topExtraZ = toeSlopeDelta * 0.35f, material = PartMaterial.PAINTED_METAL,
                    )
                }
                emitChamferedOrientedBox(
                    ankle.f + 0.082f, ankle.r, heelSoleZ + 0.074f + toeSlopeDelta * 0.55f,
                    0.014f, 0.046f, 0.012f,
                    0.012f, 0.040f,
                    feetAcc, 1.06f, edgeNone, 0.009f, emissive = true,
                )
            }
        }

        if (feetTier >= 4) {
            emitChamferedOrientedBox(
                ankle.f + 0.025f, ankle.r + sideSign * 0.068f, heelSoleZ + 0.066f,
                0.042f, 0.012f, 0.012f,
                0.036f, 0.010f,
                feetRarityCol, 1.06f, edgeNone, 0.009f, emissive = feetTier >= 5,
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

        // 1. Composite Pelvis Block, Rubber Waist Bellows & Steel Turret Collar
        emitTwistedFrustum(
            0f, pelvisZ - 0.075f, 0.145f, 0.205f, pelvisYaw,
            jWaist.f, waistZ + 0.01f, 0.125f, 0.180f, twist * 0.45f,
            colCharcoal, 0.92f, edgeSubtle, 0f,
            centerR0 = pelvisR, centerR1 = jWaist.r,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitChamferedOrientedBox(
            0.142f, pelvisR, pelvisZ - 0.015f,
            0.032f, 0.088f, 0.086f,
            0.028f, 0.096f,
            if (coreItem != null) corePri else colCharcoalDark, 0.97f, edgeSubtle, 0.006f,
            material = if (coreItem != null) PartMaterial.PAINTED_METAL else PartMaterial.COMPOSITE_STRUCTURAL,
        )
        // Rubber articulated waist gaiter + machined steel turret ring
        emitBellowsJoint(
            jWaist.f * 0.72f, jWaist.r, waistZ - 0.026f,
            jWaist.f * 0.92f, jWaist.r, waistZ + 0.022f,
            radius = 0.150f, ribs = 2, ao = 0.86f, depthBias = 0.001f,
        )
        emitTwistedFrustum(
            jWaist.f * 0.86f, waistZ + 0.006f, 0.138f, 0.194f, twist * 0.45f,
            jWaist.f * 0.94f, waistZ + 0.036f, 0.142f, 0.200f, twist * 0.60f,
            colSteelDark, 0.98f, edgeSubtle, 0.004f,
            centerR0 = jWaist.r, centerR1 = jWaist.r,
            material = PartMaterial.EXPOSED_STEEL,
        )
        emitChamferedOrientedBox(
            jWaist.f + 0.146f, jWaist.r, waistZ + 0.008f,
            0.020f, 0.058f, 0.034f,
            0.018f, 0.050f,
            colSteelBright, 1.03f, edgeNone, 0.009f,
            material = PartMaterial.EXPOSED_STEEL,
        )
        for (side in -1..1 step 2) {
            val sideOff = 0.218f + armor.massFactor * 0.030f
            emitSteppedArmorPlate(
                jPelvis.f - 0.01f, pelvisR + side * sideOff, pelvisZ + 0.042f,
                0.072f + armor.massFactor * 0.022f, 0.038f + armor.massFactor * 0.016f, 0.068f + armor.massFactor * 0.018f,
                plateColor = if (armor == ArmorPlating.JUGGERNAUT_SIEGE) colJuggernautPlate else colCharcoalPanel,
                ao = 0.96f, depthBias = 0.007f,
                plateMat = if (armor == ArmorPlating.JUGGERNAUT_SIEGE) PartMaterial.PAINTED_METAL else PartMaterial.COMPOSITE_STRUCTURAL,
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
            colCharcoal, 0.96f, edgeSubtle, 0.002f,
            centerR0 = jWaist.r, centerR1 = chestR,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )

        when (coreArch) {
            null -> {
                // Exposed bare spine & hydraulic chest crossbars when Core is unequipped
                emitCylinderSegmented(
                    rotF(0.02f, 0f), rotR(0.02f, 0f), waistZ + 0.02f,
                    rotF(0.02f, 0f), rotR(0.02f, 0f), chestZ + 0.12f,
                    0.072f, 0.082f, colSteelDark, ao = 0.96f, depthBias = 0.005f,
                    sides = 10, material = PartMaterial.EXPOSED_STEEL,
                )
                emitChamferedOrientedBox(
                    rotF(chestHalfF + 0.010f, 0f), rotR(chestHalfF + 0.010f, 0f), chestZ + 0.015f,
                    0.016f, 0.088f, 0.072f,
                    0.014f, 0.078f,
                    colSteelDark, 0.96f, edgeSubtle, 0.008f,
                    material = PartMaterial.EXPOSED_STEEL,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                emitTwistedFrustum(
                    jChest.f + 0.025f, waistZ + 0.065f, 0.144f + armorFwd * 0.7f, 0.212f + armorWid * 0.7f, twist * 0.65f,
                    jChest.f + 0.022f, chestZ + 0.098f, chestHalfF + 0.012f, chestHalfR + 0.008f, twist,
                    corePri, 1.01f, edgeSubtle, 0.005f,
                    centerR0 = chestR, centerR1 = chestR,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitTwistedFrustum(
                    jChest.f + 0.012f, chestZ + 0.072f, chestHalfF, chestHalfR, twist,
                    jNeckBase.f, chestZ + 0.148f + armor.massFactor * 0.018f, 0.146f + armorFwd * 0.5f, 0.205f + armorWid * 0.5f, twist * 0.95f,
                    coreHi, 1.03f, edgeSubtle, 0.007f,
                    centerR0 = chestR, centerR1 = jNeckBase.r,
                    material = PartMaterial.PAINTED_METAL,
                )
                // Raised upper pectoral armor plates framing sternum vent
                for (side in -1..1 step 2) {
                    emitSteppedArmorPlate(
                        rotF(chestHalfF + 0.016f, side * 0.128f), rotR(chestHalfF + 0.016f, side * 0.128f), chestZ + 0.048f,
                        0.018f, 0.068f, 0.056f,
                        plateColor = coreHi, ao = 1.02f, depthBias = 0.010f,
                    )
                }
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                // Heavy citadel hull + stepped V-prow bulkhead + twin exposed steel ram ribs + armored gorget
                emitTwistedFrustum(
                    jChest.f + 0.030f, waistZ + 0.055f, chestHalfF * 0.85f, chestHalfR * 0.86f, twist * 0.65f,
                    jChest.f + 0.032f, chestZ + 0.105f, chestHalfF + 0.024f, chestHalfR + 0.018f, twist,
                    corePri, 1.00f, edgeSubtle, 0.005f,
                    centerR0 = chestR, centerR1 = chestR,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitSteppedArmorPlate(
                    rotF(chestHalfF + 0.034f, 0f), rotR(chestHalfF + 0.034f, 0f), chestZ + 0.005f,
                    0.042f, 0.210f, 0.128f,
                    plateColor = coreHi, ao = 1.03f, depthBias = 0.011f,
                )
                for (side in -1..1 step 2) {
                    emitChamferedOrientedBox(
                        rotF(chestHalfF + 0.062f, side * 0.118f), rotR(chestHalfF + 0.062f, side * 0.118f), chestZ + 0.012f,
                        0.022f, 0.042f, 0.118f,
                        0.018f, 0.036f,
                        colSteelBright, 1.04f, edgeSubtle, 0.014f,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                emitChamferedOrientedBox(
                    rotF(0.182f, 0f), rotR(0.182f, 0f), chestZ + 0.165f,
                    0.034f, 0.172f, 0.052f,
                    0.026f, 0.156f,
                    coreAcc, 1.03f, edgeSubtle, 0.013f,
                    material = PartMaterial.PAINTED_METAL,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                // Sculpted aero-chevron stealth cowl + faceted nose ridge + recessed intake channels
                emitTwistedFrustum(
                    jChest.f + 0.035f, waistZ + 0.070f, 0.115f, 0.178f, twist * 0.65f,
                    jChest.f + 0.040f, chestZ + 0.100f, chestHalfF + 0.028f, chestHalfR + 0.006f, twist,
                    corePri, 1.02f, edgeSubtle, 0.005f,
                    centerR0 = chestR, centerR1 = chestR,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitChamferedBox(
                    rotF(chestHalfF - 0.01f, 0f), rotF(chestHalfF + 0.078f, 0f),
                    rotR(chestHalfF, 0f) - 0.095f, rotR(chestHalfF, 0f) + 0.095f,
                    chestZ - 0.065f, chestZ + 0.088f,
                    rotF(chestHalfF - 0.01f, 0f), rotF(chestHalfF + 0.046f, 0f),
                    rotR(chestHalfF, 0f) - 0.062f, rotR(chestHalfF, 0f) + 0.062f,
                    coreHi, 1.04f, edgeSubtle, 0.011f,
                    material = PartMaterial.PAINTED_METAL,
                )
                for (side in -1..1 step 2) {
                    emitChamferedOrientedBox(
                        rotF(0.082f, side * 0.212f), rotR(0.082f, side * 0.212f), chestZ + 0.045f,
                        0.072f, 0.026f, 0.052f,
                        0.062f, 0.020f,
                        colCharcoalDark, 0.90f, edgeNone, 0.010f,
                        material = PartMaterial.COMPOSITE_STRUCTURAL,
                    )
                    emitChamferedOrientedBox(
                        rotF(0.088f, side * 0.220f), rotR(0.088f, side * 0.220f), chestZ + 0.045f,
                        0.058f, 0.016f, 0.036f,
                        0.048f, 0.012f,
                        coreAcc, 1.06f, edgeNone, 0.012f, emissive = true,
                    )
                }
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                // Stabilizer chest shield + 12-sided circular reactor collar + emerald core disc
                emitTwistedFrustum(
                    jChest.f + 0.026f, waistZ + 0.065f, chestHalfF * 0.80f, chestHalfR * 0.85f, twist * 0.65f,
                    jChest.f + 0.024f, chestZ + 0.106f, chestHalfF + 0.016f, chestHalfR + 0.012f, twist,
                    corePri, 1.01f, edgeSubtle, 0.005f,
                    centerR0 = chestR, centerR1 = chestR,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitCylinderSegmented(
                    rotF(chestHalfF - 0.01f, 0f), rotR(chestHalfF - 0.01f, 0f), chestZ + 0.018f,
                    rotF(chestHalfF + 0.046f, 0f), rotR(chestHalfF + 0.046f, 0f), chestZ + 0.018f,
                    0.080f, 0.068f,
                    colCharcoalDark, ao = 0.94f, depthBias = 0.012f, sides = 12,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitCylinderSegmented(
                    rotF(chestHalfF + 0.036f, 0f), rotR(chestHalfF + 0.036f, 0f), chestZ + 0.018f,
                    rotF(chestHalfF + 0.054f, 0f), rotR(chestHalfF + 0.054f, 0f), chestZ + 0.018f,
                    0.054f, 0.048f,
                    colSteelBright, ao = 1.04f, depthBias = 0.014f, sides = 12, collarBevel = false,
                    material = PartMaterial.EXPOSED_STEEL,
                )
                emitCylinderSegmented(
                    rotF(chestHalfF + 0.046f, 0f), rotR(chestHalfF + 0.046f, 0f), chestZ + 0.018f,
                    rotF(chestHalfF + 0.060f, 0f), rotR(chestHalfF + 0.060f, 0f), chestZ + 0.018f,
                    0.038f, 0.036f,
                    coreAcc, ao = 1.08f, depthBias = 0.016f, sides = 12, collarBevel = false,
                    capStart = false, capEnd = true, material = PartMaterial.EMISSIVE_CORE,
                )
            }
        }

        // Modular Heavy Chest Reactive / Composite Prow Armor (honors legacy ArmorPlating tiers cleanly)
        when (armor) {
            ArmorPlating.STANDARD_CHASSIS -> Unit
            ArmorPlating.REINFORCED_BULWARK -> {
                emitSteppedArmorPlate(
                    rotF(0.214f + archFwdBonus, 0f), rotR(0.214f + archFwdBonus, 0f), chestZ + 0.015f,
                    0.028f, 0.168f, 0.092f,
                    plateColor = coreHi, ao = 1.04f, depthBias = 0.012f,
                )
                for (side in -1..1 step 2) {
                    emitChamferedOrientedBox(
                        rotF(0.242f + archFwdBonus, side * 0.104f), rotR(0.242f + archFwdBonus, side * 0.104f), chestZ + 0.030f,
                        0.012f, 0.056f, 0.068f,
                        0.010f, 0.050f,
                        colSteelBright, 1.04f, edgeSubtle, 0.014f,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
            }
            ArmorPlating.JUGGERNAUT_SIEGE -> {
                emitSteppedArmorPlate(
                    rotF(0.226f + archFwdBonus, 0f), rotR(0.226f + archFwdBonus, 0f), chestZ - 0.015f,
                    0.038f, 0.215f, 0.122f,
                    plateColor = colCharcoal, ao = 0.96f, depthBias = 0.011f,
                    plateMat = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                for (side in -1..1 step 2) {
                    emitChamferedOrientedBox(
                        rotF(0.252f + archFwdBonus, side * 0.115f), rotR(0.252f + archFwdBonus, side * 0.115f), chestZ + 0.010f,
                        0.022f, 0.044f, 0.106f,
                        0.018f, 0.038f,
                        colSteel, 1.04f, edgeSubtle, 0.014f,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
            }
        }

        // Front Sternum Recessed Vent Grille (for Vanguard/null/Aegis) + Rarity Chest Crest
        if (coreArch != VisualShapeArchetype.SENTINEL_GYRO && coreArch != VisualShapeArchetype.PHANTOM_RECON) {
            val frontOff = 0.204f + armorFwd
            emitChamferedOrientedBox(
                rotF(frontOff, 0f), rotR(frontOff, 0f), chestZ + 0.005f,
                0.022f, 0.118f, 0.104f,
                0.018f, 0.106f,
                colCharcoalDark, 0.88f, edgeSubtle, 0.015f,
                material = PartMaterial.COMPOSITE_STRUCTURAL,
            )
            for (slat in -1..1) {
                emitChamferedOrientedBox(
                    rotF(frontOff + 0.018f, 0f), rotR(frontOff + 0.018f, 0f), chestZ + 0.005f + slat * 0.032f,
                    0.008f, 0.092f, 0.010f,
                    0.006f, 0.088f,
                    colSteel, 1.02f, edgeNone, 0.016f,
                    material = PartMaterial.EXPOSED_STEEL,
                )
            }
        }
        if (coreTier >= 4) {
            emitChamferedOrientedBox(
                rotF(chestHalfF + 0.028f, 0f), rotR(chestHalfF + 0.028f, 0f), chestZ + 0.116f,
                0.014f, 0.112f, 0.016f,
                0.012f, 0.098f,
                coreRarityCol, 1.08f, edgeNone, 0.017f, emissive = true,
            )
        }
        emitChamferedOrientedBox(
            rotF(0.214f + armorFwd, 0.072f), rotR(0.214f + armorFwd, 0.072f), chestZ + 0.068f,
            0.008f, 0.020f, 0.010f,
            0.006f, 0.018f,
            coreAcc, 1.06f, edgeNone, 0.017f, emissive = true,
        )

        // 3. Broad Volumetric Shoulders driven by ARMS Equipment Slot (+ ArmorPlating scale)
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
                    // Exposed steel shoulder yoke cylinder
                    emitCylinderSegmented(
                        shBaseF, shBaseR, chestZ + 0.045f,
                        shOuterF, shOuterR - side * 0.045f, chestZ - 0.010f,
                        0.070f, 0.060f,
                        colCharcoalDark, ao = 0.94f, depthBias = 0.004f, sides = 10,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                    emitTaperedPrism(
                        shBaseF, shBaseR, chestZ + 0.075f,
                        shOuterF, shOuterR - side * 0.032f, chestZ - 0.005f,
                        0.132f + armor.massFactor * 0.032f, 0.104f + armor.massFactor * 0.024f,
                        0.106f + armor.massFactor * 0.028f, 0.086f + armor.massFactor * 0.022f,
                        8, colCharcoal, 0.96f, edgeSubtle, 0.005f, capStart = true, capEnd = true,
                        material = PartMaterial.COMPOSITE_STRUCTURAL,
                    )
                    val cowlOuterR = 0.415f + armor.massFactor * 0.095f
                    val cowlTopZ = chestZ + 0.148f + armor.massFactor * 0.068f
                    emitTaperedPrism(
                        rotF(0.006f, side * (0.215f + armorWid * 0.4f)), rotR(0.006f, side * (0.215f + armorWid * 0.4f)), cowlTopZ,
                        rotF(swingAdj * 0.45f, side * cowlOuterR), rotR(swingAdj * 0.45f, side * cowlOuterR) + pose.clothLagR * 0.14f, chestZ + 0.005f - armor.massFactor * 0.018f,
                        0.144f + armor.massFactor * 0.044f, 0.072f + armor.massFactor * 0.026f,
                        0.122f + armor.massFactor * 0.038f, 0.062f + armor.massFactor * 0.020f,
                        8, armsPri, 1.02f, edgeSubtle, 0.008f, capStart = true, capEnd = true,
                        material = PartMaterial.PAINTED_METAL,
                    )
                    emitCylinderSegmented(
                        rotF(0.055f, side * 0.235f), rotR(0.055f, side * 0.235f), chestZ + 0.184f + armor.massFactor * 0.056f,
                        rotF(-0.055f, side * 0.235f), rotR(-0.055f, side * 0.235f), chestZ + 0.184f + armor.massFactor * 0.056f,
                        0.016f, 0.016f,
                        colSteel, ao = 1.05f, depthBias = 0.012f, sides = 10, material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                VisualShapeArchetype.AEGIS_SIEGE -> {
                    // Towering multi-tiered siege pauldrons with stepped bumper pods
                    val cowlOuterR = 0.495f + armor.massFactor * 0.075f
                    val cowlTopZ = chestZ + 0.228f + armor.massFactor * 0.042f
                    emitTaperedPrism(
                        shBaseF, shBaseR, chestZ + 0.095f,
                        rotF(swingAdj * 0.35f, side * cowlOuterR), rotR(swingAdj * 0.35f, side * cowlOuterR), chestZ - 0.035f,
                        0.175f, 0.132f,
                        0.148f, 0.112f,
                        8, armsPri, 1.01f, edgeSubtle, 0.006f, capStart = true, capEnd = true,
                        material = PartMaterial.PAINTED_METAL,
                    )
                    emitSteppedArmorPlate(
                        rotF(0.006f, side * 0.355f), rotR(0.006f, side * 0.355f), cowlTopZ,
                        0.156f, 0.088f, 0.048f,
                        plateColor = armsHi, ao = 1.04f, depthBias = 0.010f,
                    )
                    emitSteppedArmorPlate(
                        shOuterF, shOuterR + side * 0.078f, chestZ - 0.012f,
                        0.116f, 0.032f, 0.128f,
                        plateColor = armsAcc, ao = 1.02f, depthBias = 0.012f,
                    )
                }
                VisualShapeArchetype.PHANTOM_RECON -> {
                    // Swept upward faceted blade shoulder fins + recessed cyan intake
                    emitTaperedPrism(
                        shBaseF, shBaseR, chestZ + 0.045f,
                        rotF(-0.045f + swingAdj * 0.4f, side * 0.465f), rotR(-0.045f + swingAdj * 0.4f, side * 0.465f), chestZ + 0.215f,
                        0.105f, 0.052f,
                        0.052f, 0.026f,
                        8, armsPri, 1.03f, edgeSubtle, 0.008f, capStart = true, capEnd = true,
                        material = PartMaterial.PAINTED_METAL,
                    )
                    emitChamferedOrientedBox(
                        rotF(0.015f, side * 0.365f), rotR(0.015f, side * 0.365f), chestZ + 0.105f,
                        0.085f, 0.016f, 0.022f,
                        0.070f, 0.012f,
                        armsAcc, 1.06f, edgeNone, 0.011f, emissive = true,
                    )
                }
                VisualShapeArchetype.SENTINEL_GYRO -> {
                    // Smooth 12-sided rounded shoulder dome + steel stabilizer collar
                    emitBeveledDome(
                        shBaseF, rotR(0f, side * 0.330f), chestZ - 0.035f,
                        rotF(swingAdj * 0.3f, side * 0.365f), rotR(swingAdj * 0.3f, side * 0.365f), chestZ + 0.165f,
                        0.136f, 0.128f,
                        armsPri, ao = 1.02f, depthBias = 0.008f, sides = 12,
                        material = PartMaterial.PAINTED_METAL,
                    )
                    emitChamferedOrientedBox(
                        shOuterF, shOuterR + side * 0.022f, chestZ + 0.068f,
                        0.042f, 0.014f, 0.072f,
                        0.036f, 0.012f,
                        armsAcc, 1.06f, edgeNone, 0.012f, emissive = true,
                    )
                }
            }

            if (armsTier >= 4) {
                emitChamferedOrientedBox(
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

        // Spine mounting bridge physically anchoring power pack to rear torso hull
        emitChamferedBox(
            baseF - 0.035f, jChest.f + 0.02f,
            swayR - 0.105f, swayR + 0.105f,
            packBotZ + 0.04f, packTopZ - 0.05f,
            baseF - 0.025f, jChest.f + 0.02f,
            swayTopR - 0.095f, swayTopR + 0.095f,
            colSteelDark, 0.90f, edgeNone, 0f,
            material = PartMaterial.EXPOSED_STEEL,
        )

        when (coreArch) {
            null -> {
                emitChamferedBox(
                    baseF - 0.115f, baseF,
                    swayR - 0.125f, swayR + 0.125f,
                    packBotZ + 0.08f, packTopZ - 0.08f,
                    baseF - 0.095f, baseF,
                    swayTopR - 0.110f, swayTopR + 0.110f,
                    colCharcoalDark, 0.92f, edgeSubtle, 0.002f,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                emitChamferedBox(
                    packBackF, baseF,
                    swayR - 0.205f, swayR + 0.205f,
                    packBotZ, packTopZ,
                    packBackF + 0.032f, baseF,
                    swayTopR - 0.188f, swayTopR + 0.188f,
                    colCharcoal, 0.96f, edgeSubtle, 0.002f,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitChamferedBox(
                    packBackF + 0.006f, baseF + 0.010f,
                    swayTopR - 0.194f, swayTopR + 0.194f,
                    packTopZ - 0.105f, packTopZ + 0.038f,
                    packBackF + 0.044f, baseF + 0.010f,
                    swayTopR - 0.158f, swayTopR + 0.158f,
                    corePri, 1.02f, edgeSubtle, 0.006f,
                    material = PartMaterial.PAINTED_METAL,
                )
                for (side in -1..1 step 2) {
                    val sr = swayR + side * 0.148f
                    val sTopR = swayTopR + side * 0.140f
                    val sf = packBackF + 0.055f
                    emitCylinderSegmented(
                        sf, sr, packBotZ + 0.12f,
                        sf + 0.016f, sTopR, packTopZ + 0.115f,
                        0.036f, 0.032f,
                        colSteel, ao = 1.01f, depthBias = 0.007f, sides = 12,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                // Broad citadel power pack + twin stepped thruster pods
                emitChamferedBox(
                    packBackF - 0.065f, baseF,
                    swayR - 0.245f, swayR + 0.245f,
                    packBotZ - 0.02f, packTopZ + 0.088f,
                    packBackF - 0.015f, baseF,
                    swayTopR - 0.215f, swayTopR + 0.215f,
                    corePri, 0.99f, edgeSubtle, 0.004f,
                    material = PartMaterial.PAINTED_METAL,
                )
                for (side in -1..1 step 2) {
                    emitSteppedArmorPlate(
                        packBackF - 0.035f, swayR + side * 0.265f, (packBotZ + packTopZ) * 0.50f,
                        0.086f, 0.044f, 0.185f,
                        plateColor = coreHi, ao = 1.02f, depthBias = 0.009f,
                    )
                }
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                emitChamferedBox(
                    packBackF + 0.035f, baseF,
                    swayR - 0.155f, swayR + 0.155f,
                    packBotZ + 0.04f, packTopZ - 0.02f,
                    packBackF + 0.055f, baseF,
                    swayTopR - 0.135f, swayTopR + 0.135f,
                    corePri, 0.99f, edgeSubtle, 0.003f,
                    material = PartMaterial.PAINTED_METAL,
                )
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        baseF - 0.04f, swayR + side * 0.12f, packTopZ - 0.04f,
                        packBackF - 0.135f, swayTopR + side * 0.305f, packTopZ + 0.145f,
                        0.068f, 0.028f,
                        0.036f, 0.016f,
                        8, coreHi, 1.02f, edgeSubtle, 0.008f, capStart = true, capEnd = true,
                        material = PartMaterial.PAINTED_METAL,
                    )
                    emitCylinderSegmented(
                        packBackF - 0.02f, swayR + side * 0.14f, packBotZ + 0.14f,
                        packBackF - 0.095f, swayR + side * 0.17f, packBotZ + 0.08f,
                        0.036f, 0.028f,
                        colSteelDark, ao = 0.98f, depthBias = 0.008f, sides = 10,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                    emitCylinderSegmented(
                        packBackF - 0.06f, swayR + side * 0.155f, packBotZ + 0.11f,
                        packBackF - 0.102f, swayR + side * 0.172f, packBotZ + 0.074f,
                        0.024f, 0.020f,
                        coreAcc, ao = 1.08f, depthBias = 0.010f, sides = 10, collarBevel = false,
                        material = PartMaterial.EMISSIVE_CORE,
                    )
                }
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                emitChamferedBox(
                    packBackF + 0.025f, baseF,
                    swayR - 0.135f, swayR + 0.135f,
                    packBotZ + 0.02f, packTopZ + 0.02f,
                    packBackF + 0.045f, baseF,
                    swayTopR - 0.125f, swayTopR + 0.125f,
                    colCharcoal, 0.96f, edgeSubtle, 0.003f,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                for (side in -1..1 step 2) {
                    val cr = swayR + side * 0.165f
                    emitCylinderSegmented(
                        packBackF + 0.015f, cr, packBotZ + 0.04f,
                        packBackF + 0.015f, cr, packTopZ + 0.115f,
                        0.068f, 0.064f,
                        corePri, ao = 1.01f, depthBias = 0.006f, sides = 12,
                        material = PartMaterial.PAINTED_METAL,
                    )
                    emitBeveledDome(
                        packBackF + 0.015f, cr, packTopZ + 0.108f,
                        packBackF + 0.015f, cr, packTopZ + 0.145f,
                        0.060f, 0.060f,
                        coreAcc, ao = 1.08f, depthBias = 0.009f, sides = 12,
                        material = PartMaterial.EMISSIVE_CORE,
                    )
                }
            }
        }

        if (coreItem != null) {
            emitChamferedOrientedBox(
                packBackF - 0.014f, swayTopR, packTopZ - 0.165f,
                0.012f, 0.082f, 0.020f,
                0.010f, 0.074f,
                coreAcc, 1.06f, edgeNone, 0.010f, emissive = true,
            )
        }
        @Suppress("UNUSED_EXPRESSION")
        twist
    }

    private fun buildMechArmsAndAttachments(
        reloadBell: Float,
        reloadProgress: Float,
        armAttachment: ArmAttachment,
        armor: ArmorPlating,
        armsItem: EquipmentInstance?,
    ) {
        buildMechArm(jLShoulder, jLElbow, jLHand, sideSign = -1f, isLeft = true, reloadBell = reloadBell, armAttachment = armAttachment, armsItem = armsItem)
        buildMechArm(jRShoulder, jRElbow, jRHand, sideSign = 1f, isLeft = false, reloadBell = reloadBell, armAttachment = armAttachment, armsItem = armsItem)
        if (armAttachment == ArmAttachment.TWIN_PLASMA_LANCE) {
            buildLeftPlasmaPod(reloadProgress)
        } else if (armAttachment == ArmAttachment.HEAVY_SIEGE_GAUNTLET) {
            buildLeftSiegeBunkerShield(armor, armsItem)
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

        // 1. Rounded Shoulder Ball Joint + Rubber Bellows Coupling
        emitBeveledDome(
            shoulder.f, shoulder.r, shoulder.z - 0.066f,
            shoulder.f, shoulder.r, shoulder.z + 0.056f,
            0.072f, 0.072f,
            colCharcoal, ao = 0.92f, depthBias = 0f, sides = 12,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitBellowsJoint(
            shoulder.f, shoulder.r, shoulder.z,
            shoulder.f + uf * 0.072f, shoulder.r + ur * 0.072f, shoulder.z + uz * 0.072f,
            radius = 0.056f, ribs = 2, ao = 0.86f, depthBias = 0f,
        )

        // 2. Mechanical Upper Arm + Segmented Bicep Damper
        emitCylinderSegmented(
            shoulder.f, shoulder.r, shoulder.z,
            elbow.f, elbow.r, elbow.z,
            0.054f, 0.046f,
            colCharcoalDark, ao = 0.90f, depthBias = 0f, sides = 10, collarBevel = false,
            capStart = false, capEnd = false, material = PartMaterial.RUBBER_GASKET,
        )
        emitCylinderSegmented(
            shoulder.f - 0.036f, shoulder.r + sideSign * 0.046f, shoulder.z,
            elbow.f - 0.036f, elbow.r + sideSign * 0.042f, elbow.z + 0.02f,
            0.018f, 0.016f,
            colSteel, ao = 1.03f, depthBias = 0.002f, sides = 10,
            material = PartMaterial.EXPOSED_STEEL,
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
                if (armsArch == VisualShapeArchetype.SENTINEL_GYRO) 12 else 8,
                if (armsArch == VisualShapeArchetype.AEGIS_SIEGE) armsPri else colCharcoalPanel,
                0.98f, edgeSubtle, 0.003f, capStart = true, capEnd = true,
                material = if (armsArch == VisualShapeArchetype.AEGIS_SIEGE) PartMaterial.PAINTED_METAL else PartMaterial.COMPOSITE_STRUCTURAL,
            )
        }

        // 3. Articulated Mechanical Elbow Hinge Drum (12-sided + machined steel pin)
        val fDirF = hand.f - elbow.f
        val fDirR = hand.r - elbow.r
        val fDirZ = hand.z - elbow.z
        val fLen = sqrt(fDirF * fDirF + fDirR * fDirR + fDirZ * fDirZ).coerceAtLeast(1e-4f)
        val ff = fDirF / fLen; val fr = fDirR / fLen; val fz = fDirZ / fLen

        val elbowSpread = if (armsArch == VisualShapeArchetype.SENTINEL_GYRO) 0.088f else 0.068f
        emitCylinderSegmented(
            elbow.f, elbow.r - sideSign * elbowSpread, elbow.z,
            elbow.f, elbow.r + sideSign * elbowSpread, elbow.z,
            0.062f, 0.062f,
            colCharcoal, ao = 0.94f, depthBias = 0.004f, sides = 12,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitCylinderSegmented(
            elbow.f, elbow.r - sideSign * (elbowSpread + 0.012f), elbow.z,
            elbow.f, elbow.r + sideSign * (elbowSpread + 0.012f), elbow.z,
            0.032f, 0.032f,
            if (armsArch == VisualShapeArchetype.SENTINEL_GYRO) armsAcc else colSteelBright,
            ao = 1.04f, depthBias = 0.006f, sides = 12, collarBevel = false,
            material = if (armsArch == VisualShapeArchetype.SENTINEL_GYRO) PartMaterial.EMISSIVE_CORE else PartMaterial.EXPOSED_STEEL,
        )

        // 4. Modular Forearm Guard & Wrist Coupling
        val bracerStartF = elbow.f + ff * (fLen * 0.20f)
        val bracerStartR = elbow.r + fr * (fLen * 0.20f)
        val bracerStartZ = elbow.z + fz * (fLen * 0.20f)
        emitBellowsJoint(
            elbow.f, elbow.r, elbow.z,
            bracerStartF, bracerStartR, bracerStartZ,
            radius = 0.052f, ribs = 2, ao = 0.88f, depthBias = 0.001f,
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
        val bracerMat = when {
            armsArch == null -> PartMaterial.COMPOSITE_STRUCTURAL
            armAttachment == ArmAttachment.TWIN_PLASMA_LANCE -> PartMaterial.COMPOSITE_STRUCTURAL
            else -> PartMaterial.PAINTED_METAL
        }
        emitTaperedPrism(
            bracerStartF, bracerStartR, bracerStartZ,
            hand.f - ff * 0.025f, hand.r - fr * 0.025f, hand.z - fz * 0.025f,
            bracerRad, bracerRad * 0.96f,
            bracerRad * 0.84f, bracerRad * 0.78f,
            if (armsArch == VisualShapeArchetype.SENTINEL_GYRO) 12 else 8,
            bracerColor, 1.00f, edgeSubtle, 0.005f, capStart = true, capEnd = true,
            material = bracerMat,
        )

        when (armsArch) {
            VisualShapeArchetype.AEGIS_SIEGE -> {
                emitSteppedArmorPlate(
                    (bracerStartF + hand.f) * 0.5f, (bracerStartR + hand.r) * 0.5f + sideSign * 0.088f, (bracerStartZ + hand.z) * 0.5f,
                    0.076f, 0.024f, 0.092f,
                    plateColor = armsHi, ao = 1.03f, depthBias = 0.010f,
                )
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                emitTaperedPrism(
                    bracerStartF + ff * 0.02f, bracerStartR + sideSign * 0.055f, bracerStartZ + 0.02f,
                    hand.f + ff * 0.085f, hand.r + sideSign * 0.055f, hand.z - 0.01f,
                    0.028f, 0.014f,
                    0.012f, 0.008f,
                    6, armsAcc, 1.06f, edgeSubtle, 0.010f, capStart = true, capEnd = true, emissive = true,
                )
            }
            else -> Unit
        }

        emitCylinderSegmented(
            hand.f - ff * 0.044f, hand.r - fr * 0.044f, hand.z - fz * 0.044f,
            hand.f - ff * 0.012f, hand.r - fr * 0.012f, hand.z - fz * 0.012f,
            0.056f, 0.056f,
            colSteel, ao = 1.03f, depthBias = 0.007f, sides = 10, collarBevel = false,
            capStart = false, capEnd = true, material = PartMaterial.EXPOSED_STEEL,
        )
        if (isLeft && reloadBell < 0.25f) {
            emitChamferedOrientedBox(
                bracerStartF + ff * 0.09f, bracerStartR + fr * 0.09f - 0.058f, bracerStartZ + fz * 0.09f + 0.022f,
                0.024f, 0.010f, 0.016f,
                0.020f, 0.008f,
                if (armAttachment == ArmAttachment.TWIN_PLASMA_LANCE) colPlasmaCyan else armsAcc,
                1.06f, edgeNone, 0.011f, emissive = true,
            )
        }

        // 5. Mechanical Hand with Rubber Palm Pad, Steel Knuckle Bar & Segmented Fingers
        emitTaperedPrism(
            hand.f - ff * 0.014f, hand.r - fr * 0.014f, hand.z - fz * 0.014f,
            hand.f + ff * 0.044f, hand.r + fr * 0.044f, hand.z + fz * 0.044f,
            0.052f, 0.046f,
            0.054f, 0.044f,
            8, colCharcoalPanel, 0.96f, edgeSubtle, 0.007f, capStart = true, capEnd = true,
            material = PartMaterial.RUBBER_GASKET,
        )
        emitChamferedOrientedBox(
            hand.f + ff * 0.044f, hand.r + fr * 0.044f, hand.z + fz * 0.044f,
            0.014f, 0.046f, 0.020f,
            0.012f, 0.044f,
            colSteelBright, 1.04f, edgeSubtle, 0.010f,
            material = PartMaterial.EXPOSED_STEEL,
        )
        val fingerCount = if (armsArch == VisualShapeArchetype.PHANTOM_RECON) 2 else 3
        for (idx in 0 until fingerCount) {
            val fIdx = idx - (fingerCount - 1) * 0.5f
            val fingerLat = fIdx * 0.028f
            val baseF = hand.f + ff * 0.050f + (-fr * fingerLat * 0.45f)
            val baseR = hand.r + fr * 0.050f + (ff * fingerLat * 0.45f + (1f - abs(ff)) * fingerLat * 0.55f)
            val baseZ = hand.z + fz * 0.050f - 0.016f
            val fingerLenScale = if (armsArch == VisualShapeArchetype.PHANTOM_RECON) 1.35f else 1.0f
            emitCylinderSegmented(
                baseF, baseR, baseZ,
                baseF + ff * 0.036f * fingerLenScale, baseR + fr * 0.036f * fingerLenScale, baseZ + fz * 0.028f - 0.018f,
                0.011f, 0.010f,
                colCharcoalDark, ao = 0.94f, depthBias = 0.011f, sides = 8, collarBevel = false,
                material = PartMaterial.COMPOSITE_STRUCTURAL,
            )
            emitCylinderSegmented(
                baseF + ff * 0.036f * fingerLenScale, baseR + fr * 0.036f * fingerLenScale, baseZ + fz * 0.028f - 0.018f,
                baseF + ff * 0.046f * fingerLenScale, baseR + fr * 0.046f * fingerLenScale - sideSign * 0.014f, baseZ + fz * 0.024f - 0.044f,
                0.009f, 0.008f,
                colSteel, ao = 1.00f, depthBias = 0.012f, sides = 8, collarBevel = false,
                material = PartMaterial.EXPOSED_STEEL,
            )
        }
        emitCylinderSegmented(
            hand.f + ff * 0.018f, hand.r + fr * 0.018f - sideSign * 0.044f, hand.z + fz * 0.018f + 0.016f,
            hand.f + ff * 0.052f, hand.r + fr * 0.052f - sideSign * 0.058f, hand.z + fz * 0.052f - 0.006f,
            0.012f, 0.009f,
            colSteelDark, ao = 0.98f, depthBias = 0.011f, sides = 8, collarBevel = false,
            material = PartMaterial.EXPOSED_STEEL,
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
            8, colPlasmaHousing, 1.00f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        val coreDrop = if (reloadProgress > 0f) sin(reloadProgress * PI.toFloat()) * 0.04f else 0f
        emitCylinderSegmented(
            podBaseF + ff * 0.04f, podBaseR - 0.030f, podBaseZ - coreDrop + 0.008f,
            podTipF - ff * 0.02f, podTipR - 0.030f, podTipZ - coreDrop + 0.008f,
            0.020f, 0.018f,
            colPlasmaCyan, ao = 1.08f, depthBias = 0.014f, sides = 10, collarBevel = false,
            material = PartMaterial.EMISSIVE_CORE,
        )
        emitCylinderSegmented(
            podTipF, podTipR, podTipZ,
            podTipF + ff * 0.115f, podTipR + fr * 0.05f, podTipZ + fz * 0.115f,
            0.024f, 0.016f,
            colSteelBright, ao = 1.04f, depthBias = 0.012f, sides = 10,
            material = PartMaterial.EXPOSED_STEEL,
        )
    }

    private fun buildLeftSiegeBunkerShield(armor: ArmorPlating, armsItem: EquipmentInstance?) {
        val dirF = jLHand.f - jLElbow.f
        val dirR = jLHand.r - jLElbow.r
        val dirZ = jLHand.z - jLElbow.z
        val dLen = sqrt(dirF * dirF + dirR * dirR + dirZ * dirZ).coerceAtLeast(1e-4f)
        val ff = dirF / dLen
        val fr = dirR / dLen
        val fz = dirZ / dLen

        val shieldHi = setHighlightColor(armsItem, armor)
        val shieldAcc = setAccentColor(armsItem)

        val armR = (jLElbow.r + jLHand.r) * 0.5f
        val cx = (jLElbow.f + jLHand.f) * 0.5f + ff * 0.045f
        val cy = armR - 0.146f
        val cz = (jLElbow.z + jLHand.z) * 0.5f + 0.028f

        // Twin EXPOSED_STEEL mounting arms anchoring bunker shield to left forearm
        for (zOff in -1..1 step 2) {
            emitCylinderSegmented(
                cx - 0.015f, armR - 0.042f, cz + zOff * 0.056f,
                cx - 0.015f, cy + 0.018f, cz + zOff * 0.056f,
                0.018f, 0.016f,
                colSteel, ao = 0.96f, depthBias = 0.010f, sides = 8,
                material = PartMaterial.EXPOSED_STEEL,
            )
        }

        emitSteppedArmorPlate(
            cx, cy, cz,
            0.148f, 0.024f, 0.194f,
            plateColor = shieldHi, ao = 1.03f, depthBias = 0.014f,
        )
        emitChamferedOrientedBox(
            cx + 0.010f, cy - 0.026f, cz - 0.088f,
            0.122f, 0.010f, 0.032f,
            0.112f, 0.008f,
            shieldAcc, 1.04f, edgeSubtle, 0.016f,
            material = PartMaterial.PAINTED_METAL,
        )
        emitChamferedOrientedBox(
            cx + 0.010f, cy - 0.026f, cz + 0.088f,
            0.108f, 0.010f, 0.026f,
            0.098f, 0.008f,
            colSteelBright, 1.04f, edgeSubtle, 0.016f,
            material = PartMaterial.EXPOSED_STEEL,
        )
        for (zOff in -1..1 step 2) {
            emitCylinderSegmented(
                cx + 0.08f, cy - 0.022f, cz + zOff * 0.064f,
                jLHand.f + ff * 0.24f, cy - 0.006f, jLHand.z + fz * 0.12f + zOff * 0.056f,
                0.024f, 0.012f,
                colSteelBright, ao = 1.05f, depthBias = 0.016f, sides = 10,
                material = PartMaterial.EXPOSED_STEEL,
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

        // 1. Articulated Rubber Neck Bellows & Steel Turret Flange
        emitBellowsJoint(
            jNeckBase.f, jNeckBase.r, jNeckBase.z - 0.012f,
            hf - 0.01f, hr, hz - 0.065f,
            radius = 0.076f, ribs = 2, ao = 0.86f, depthBias = 0.001f,
        )
        emitCylinderSegmented(
            jNeckBase.f, jNeckBase.r, jNeckBase.z - 0.012f,
            jNeckBase.f, jNeckBase.r, jNeckBase.z + 0.022f,
            0.092f, 0.086f, colSteelDark, ao = 0.98f, depthBias = 0.003f, sides = 12, collarBevel = false,
            material = PartMaterial.EXPOSED_STEEL,
        )

        when (helmArch) {
            null -> {
                emitChamferedBox(
                    hf - 0.078f, hf + 0.084f,
                    hr - 0.074f, hr + 0.074f,
                    hz - 0.072f, hz + 0.036f,
                    hf - 0.072f, hf + 0.078f,
                    hr - 0.068f, hr + 0.068f,
                    colSteelDark, 0.95f, edgeSubtle, 0.005f,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitChamferedOrientedBox(
                    hf + 0.082f, hr, hz - 0.005f,
                    0.010f, 0.030f, 0.020f,
                    0.008f, 0.026f,
                    colCharcoalDark, 0.86f, edgeNone, 0.010f,
                    material = PartMaterial.OPTIC_GLASS,
                )
                emitChamferedOrientedBox(
                    hf + 0.088f, hr, hz - 0.005f,
                    0.008f, 0.020f, 0.014f,
                    0.007f, 0.016f,
                    colOpticAmber, 1.06f, edgeNone, 0.012f, emissive = true,
                )
            }
            VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
                val headWid = 0.118f + armor.massFactor * 0.018f
                emitChamferedBox(
                    hf - 0.118f, hf + 0.128f,
                    hr - headWid, hr + headWid,
                    hz - 0.088f, hz + 0.042f,
                    hf - 0.110f, hf + 0.116f,
                    hr - (headWid - 0.010f), hr + (headWid - 0.010f),
                    colCharcoal, 0.96f, edgeSubtle, 0.005f,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitChamferedBox(
                    hf - 0.114f + leanTilt, hf + 0.118f + leanTilt + armor.massFactor * 0.022f,
                    hr - (headWid - 0.004f), hr + (headWid - 0.004f),
                    hz + 0.036f, hz + 0.098f + armor.massFactor * 0.020f,
                    hf - 0.096f + leanTilt, hf + 0.090f + leanTilt,
                    hr - 0.088f, hr + 0.088f,
                    helmPri, 1.02f, edgeSubtle, 0.008f,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitChamferedBox(
                    hf + 0.096f, hf + 0.136f,
                    hr - 0.096f, hr + 0.096f,
                    hz - 0.024f, hz + 0.030f,
                    hf + 0.096f, hf + 0.132f,
                    hr - 0.090f, hr + 0.090f,
                    colCharcoalDark, 0.88f, edgeSubtle, 0.009f,
                    material = PartMaterial.OPTIC_GLASS,
                )
                emitChamferedOrientedBox(
                    hf + 0.134f, hr - 0.022f, hz + 0.002f,
                    0.008f, 0.048f, 0.014f,
                    0.006f, 0.042f,
                    helmAcc, 1.06f, edgeNone, 0.014f, emissive = true,
                )
                // Tubular 10-sided Exposed Steel Roll-Cage Arch
                val cageSpan = 0.146f + armor.massFactor * 0.022f
                val cageTopZ = hz + 0.146f + armor.massFactor * 0.022f
                for (side in -1..1 step 2) {
                    val sr = hr + side * cageSpan
                    emitCylinderSegmented(
                        hf - 0.02f, sr, jNeckBase.z - 0.01f,
                        hf + 0.01f, sr, hz + 0.105f + armor.massFactor * 0.016f,
                        0.016f, 0.015f,
                        colSteel, ao = 1.02f, depthBias = 0.008f, sides = 10, collarBevel = false,
                        capStart = false, capEnd = true, material = PartMaterial.EXPOSED_STEEL,
                    )
                    emitCylinderSegmented(
                        hf + 0.01f, sr, hz + 0.105f + armor.massFactor * 0.016f,
                        hf - 0.03f, hr + side * 0.068f, cageTopZ,
                        0.015f, 0.015f,
                        colSteelBright, ao = 1.04f, depthBias = 0.010f, sides = 10, collarBevel = false,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                emitCylinderSegmented(
                    hf - 0.03f, hr - 0.072f, cageTopZ,
                    hf - 0.03f, hr + 0.072f, cageTopZ,
                    0.015f, 0.015f,
                    colSteel, ao = 1.04f, depthBias = 0.011f, sides = 10, collarBevel = false,
                    material = PartMaterial.EXPOSED_STEEL,
                )
            }
            VisualShapeArchetype.AEGIS_SIEGE -> {
                val headWid = 0.154f
                emitChamferedBox(
                    hf - 0.132f, hf + 0.146f,
                    hr - headWid, hr + headWid,
                    hz - 0.092f, hz + 0.048f,
                    hf - 0.120f, hf + 0.138f,
                    hr - (headWid - 0.012f), hr + (headWid - 0.012f),
                    helmPri, 0.99f, edgeSubtle, 0.006f,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitChamferedBox(
                    hf - 0.126f + leanTilt, hf + 0.178f + leanTilt,
                    hr - (headWid + 0.018f), hr + (headWid + 0.018f),
                    hz + 0.040f, hz + 0.128f,
                    hf - 0.106f + leanTilt, hf + 0.148f + leanTilt,
                    hr - 0.125f, hr + 0.125f,
                    helmHi, 1.03f, edgeSubtle, 0.009f,
                    material = PartMaterial.PAINTED_METAL,
                )
                for (side in -1..1 step 2) {
                    emitSteppedArmorPlate(
                        hf + 0.045f, hr + side * (headWid + 0.018f), hz - 0.012f,
                        0.096f, 0.026f, 0.056f,
                        plateColor = colCharcoal, ao = 0.96f, depthBias = 0.010f,
                        plateMat = PartMaterial.COMPOSITE_STRUCTURAL,
                    )
                }
                emitChamferedOrientedBox(
                    hf + 0.144f, hr, hz + 0.004f,
                    0.012f, 0.114f, 0.018f,
                    0.010f, 0.106f,
                    colCharcoalDark, 0.88f, edgeSubtle, 0.012f,
                    material = PartMaterial.OPTIC_GLASS,
                )
                for (oIdx in -1..1) {
                    emitChamferedOrientedBox(
                        hf + 0.152f, hr + oIdx * 0.044f, hz + 0.004f,
                        0.007f, 0.018f, 0.012f,
                        0.006f, 0.016f,
                        helmAcc, 1.06f, edgeNone, 0.015f, emissive = true,
                    )
                }
            }
            VisualShapeArchetype.PHANTOM_RECON -> {
                emitChamferedBox(
                    hf - 0.135f, hf + 0.195f,
                    hr - 0.104f, hr + 0.104f,
                    hz - 0.072f, hz + 0.028f,
                    hf - 0.105f, hf + 0.150f,
                    hr - 0.078f, hr + 0.078f,
                    helmPri, 1.01f, edgeSubtle, 0.006f,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitChamferedBox(
                    hf - 0.110f + leanTilt, hf + 0.165f + leanTilt,
                    hr - 0.088f, hr + 0.088f,
                    hz + 0.024f, hz + 0.086f,
                    hf - 0.095f + leanTilt, hf + 0.102f + leanTilt,
                    hr - 0.046f, hr + 0.046f,
                    helmHi, 1.03f, edgeSubtle, 0.008f,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitChamferedOrientedBox(
                    hf + 0.155f, hr, hz - 0.008f,
                    0.024f, 0.088f, 0.014f,
                    0.020f, 0.078f,
                    helmAcc, 1.08f, edgeNone, 0.015f, emissive = true,
                )
                for (side in -1..1 step 2) {
                    emitCylinderSegmented(
                        hf - 0.03f, hr + side * 0.068f, hz + 0.056f,
                        hf - 0.045f, hr + side * 0.072f, hz + 0.082f,
                        0.018f, 0.016f, colSteel, ao = 1.02f, depthBias = 0.010f, sides = 8,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                    emitTaperedPrism(
                        hf - 0.04f, hr + side * 0.068f, hz + 0.068f,
                        hf - 0.165f + pose.scarfFlutter * 0.25f, hr + side * 0.128f, hz + 0.245f,
                        0.024f, 0.010f,
                        0.010f, 0.006f,
                        6, helmAcc, 1.06f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
                        material = PartMaterial.PAINTED_METAL,
                    )
                }
            }
            VisualShapeArchetype.SENTINEL_GYRO -> {
                // Smooth 12-sided rounded sensor turret dome + cupola + curved 5-segment halo arc
                emitBeveledDome(
                    hf, hr, hz - 0.082f,
                    hf, hr, hz + 0.118f,
                    0.126f, 0.126f,
                    helmPri, ao = 1.01f, depthBias = 0.006f, sides = 12,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitBeveledDome(
                    hf, hr, hz + 0.088f,
                    hf, hr, hz + 0.156f,
                    0.078f, 0.078f,
                    helmHi, ao = 1.04f, depthBias = 0.009f, sides = 12,
                    material = PartMaterial.PAINTED_METAL,
                )
                val haloBaseZ = hz + 0.108f
                val haloR = 0.142f
                val haloF = hf - 0.038f
                for (side in -1..1 step 2) {
                    emitCylinderSegmented(
                        haloF, hr + side * 0.112f, hz + 0.038f,
                        haloF, hr + side * haloR, haloBaseZ,
                        0.014f, 0.012f,
                        colSteel, ao = 1.02f, depthBias = 0.008f, sides = 10, collarBevel = false,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                // Tight continuous 8-segment steel gyro halo over cupola + 3 emerald optic nodes
                val haloSegs = 8
                for (s in 0 until haloSegs) {
                    val a0 = ((s - 0.08f).coerceAtLeast(0f) / haloSegs) * PI.toFloat()
                    val a1 = ((s + 1.08f).coerceAtMost(haloSegs.toFloat()) / haloSegs) * PI.toFloat()
                    val r0 = hr - cos(a0) * haloR
                    val z0 = haloBaseZ + sin(a0) * 0.070f
                    val r1 = hr - cos(a1) * haloR
                    val z1 = haloBaseZ + sin(a1) * 0.070f
                    emitCylinderSegmented(
                        haloF, r0, z0,
                        haloF, r1, z1,
                        0.012f, 0.012f,
                        colSteelBright, ao = 1.03f, depthBias = 0.011f, sides = 10, collarBevel = false,
                        capStart = s == 0, capEnd = s == haloSegs - 1,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                for (side in -1..1) {
                    val ang = when (side) {
                        -1 -> 0.35f
                        1 -> PI.toFloat() - 0.35f
                        else -> PI.toFloat() * 0.5f
                    }
                    emitChamferedOrientedBox(
                        haloF, hr - cos(ang) * haloR, haloBaseZ + sin(ang) * 0.070f,
                        0.016f, 0.016f, 0.018f,
                        0.012f, 0.012f,
                        helmAcc, 1.08f, edgeNone, 0.014f, emissive = true,
                    )
                }
                for (oIdx in -1..1) {
                    emitChamferedOrientedBox(
                        hf + 0.118f, hr + oIdx * 0.036f, hz + 0.012f,
                        0.008f, 0.014f, 0.018f,
                        0.006f, 0.012f,
                        helmAcc, 1.06f, edgeNone, 0.015f, emissive = true,
                    )
                }
            }
        }

        if (helmTier >= 4 && helmArch != null) {
            emitChamferedOrientedBox(
                hf + 0.02f, hr, hz + 0.112f,
                0.045f, 0.072f, 0.014f,
                0.036f, 0.058f,
                helmRarityCol, 1.08f, edgeNone, 0.015f, emissive = true,
            )
        }

        val antBaseF = jChest.f - 0.11f
        val antBaseR = jChest.r - (0.20f + armor.massFactor * 0.035f)
        val antTopZ = hz + 0.235f + armor.massFactor * 0.030f
        emitCylinderSegmented(
            antBaseF, antBaseR, jChest.z + 0.10f,
            antBaseF - 0.025f + pose.scarfFlutter * 0.25f, antBaseR - 0.012f, antTopZ,
            0.012f, 0.006f,
            colSteelDark, ao = 1.00f, depthBias = 0.009f, sides = 8,
            material = PartMaterial.EXPOSED_STEEL,
        )
        emitChamferedOrientedBox(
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
                    8, p.metal, 1.02f, edgeSubtle, 0.009f, capStart = true, capEnd = true,
                    material = PartMaterial.EXPOSED_STEEL,
                )
                emitTaperedPrism(
                    jGunStock.f, jGunStock.r, jGunStock.z - 0.024f,
                    jGunRear.f, jGunRear.r, jGunRear.z - 0.014f,
                    0.010f, hullW * 0.52f, 0.012f, hullW * 0.58f,
                    8, p.secondary, 0.94f, edgeSubtle, 0.009f, capStart = true, capEnd = true,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
            }
            WeaponStockStyle.HEAVY_PAD -> {
                emitTaperedPrism(
                    jGunStock.f - 0.02f, jGunStock.r, jGunStock.z - 0.008f,
                    jGunRear.f, jGunRear.r, jGunRear.z,
                    hullH * 1.05f, hullW * 1.02f, hullH * 0.98f, hullW * 0.90f,
                    8, p.secondary, 0.96f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
                    material = PartMaterial.RUBBER_GASKET,
                )
            }
            WeaponStockStyle.FOLDED_COMPACT -> {
                emitTaperedPrism(
                    jGunStock.f + 0.09f, jGunStock.r, jGunStock.z - 0.004f,
                    jGunRear.f, jGunRear.r, jGunRear.z,
                    hullH * 0.68f, hullW * 0.78f, hullH * 0.85f, hullW * 0.82f,
                    8, p.metal, 0.99f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
                    material = PartMaterial.EXPOSED_STEEL,
                )
            }
            WeaponStockStyle.FINNED_TAIL -> {
                emitTaperedPrism(
                    jGunStock.f - 0.03f, jGunStock.r, jGunStock.z + 0.014f,
                    jGunRear.f, jGunRear.r, jGunRear.z,
                    hullH * 0.52f, hullW * 0.92f, hullH * 0.92f, hullW * 0.82f,
                    8, p.primary, 1.02f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitTaperedPrism(
                    jGunStock.f - 0.04f, jGunStock.r, jGunStock.z + 0.038f,
                    jGunRear.f - 0.06f, jGunRear.r, jGunRear.z + 0.022f,
                    0.012f, 0.016f, 0.014f, 0.018f,
                    6, p.accent, 1.06f, edgeNone, 0.011f, capStart = true, capEnd = true, emissive = true,
                )
            }
            WeaponStockStyle.COUNTERWEIGHT -> {
                emitTaperedPrism(
                    jGunStock.f - 0.04f, jGunStock.r, jGunStock.z - 0.016f,
                    jGunRear.f, jGunRear.r, jGunRear.z,
                    hullH * 1.18f, hullW * 1.16f, hullH * 0.96f, hullW * 0.88f,
                    8, p.secondary, 0.95f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
            }
        }
        // Pistol grip seated in right manipulator
        emitTaperedPrism(
            jGunRear.f + 0.02f, jGunRear.r, jGunRear.z - 0.02f,
            jRHand.f, jRHand.r, jRHand.z - 0.038f,
            0.026f, 0.020f, 0.022f, 0.018f,
            8, p.secondary, 0.92f, edgeNone, 0.008f, capStart = false, capEnd = true,
            material = PartMaterial.RUBBER_GASKET,
        )

        // 2. Main receiver hull + armored cowling (bullpup shifts hull rearward)
        val recStartF = if (sh.silhouette == WeaponSilhouetteStyle.BULLPUP_CARBINE) jGunRear.f - 0.10f else jGunRear.f
        emitTaperedPrism(
            recStartF, jGunRear.r, jGunRear.z,
            recMidF, recMidR, recMidZ,
            hullH, hullW, hullH, hullW * 0.94f,
            8, p.secondary, 0.99f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitTaperedPrism(
            recStartF + 0.03f, jGunRear.r, jGunRear.z + 0.012f,
            jGunFront.f - 0.02f, jGunFront.r, jGunFront.z + 0.010f,
            hullH * 0.96f, hullW * 0.68f, hullH * 0.86f, hullW * 0.60f,
            8, p.primary, 1.03f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
            material = PartMaterial.PAINTED_METAL,
        )

        // 3. Distinct Loading Mechanism / Feed Style
        val magBaseF = if (sh.silhouette == WeaponSilhouetteStyle.BULLPUP_CARBINE) {
            jGunRear.f - 0.03f
        } else {
            jGunRear.f + (jGunFront.f - jGunRear.f) * 0.44f
        }
        when (sh.feed) {
            WeaponFeedStyle.BOX_MAG -> {
                emitChamferedOrientedBox(
                    magBaseF, jGunRear.r, jGunRear.z - 0.072f - magDrop,
                    0.044f, 0.026f, 0.056f, 0.040f, 0.024f,
                    p.secondary, 0.96f, edgeSubtle, 0.010f,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitChamferedOrientedBox(
                    magBaseF, jGunRear.r, jGunRear.z - 0.122f - magDrop,
                    0.042f, 0.024f, 0.012f, 0.040f, 0.022f,
                    p.accent, 1.06f, edgeNone, 0.011f, emissive = true,
                )
            }
            WeaponFeedStyle.CURVED_MAG -> {
                emitTaperedPrism(
                    magBaseF - 0.01f, jGunRear.r, jGunRear.z - 0.024f - magDrop,
                    magBaseF + 0.048f, jGunRear.r, jGunRear.z - 0.130f - magDrop,
                    0.032f, 0.022f, 0.028f, 0.020f,
                    8, p.secondary, 0.96f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitChamferedOrientedBox(
                    magBaseF + 0.048f, jGunRear.r, jGunRear.z - 0.132f - magDrop,
                    0.032f, 0.022f, 0.012f, 0.028f, 0.020f,
                    p.accent, 1.06f, edgeNone, 0.011f, emissive = true,
                )
            }
            WeaponFeedStyle.DRUM_MAG -> {
                emitCylinderSegmented(
                    magBaseF - 0.046f, jGunRear.r, jGunRear.z - 0.074f - magDrop,
                    magBaseF + 0.046f, jGunRear.r, jGunRear.z - 0.074f - magDrop,
                    0.056f, 0.056f,
                    p.secondary, ao = 0.95f, depthBias = 0.010f, sides = 10,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitCylinderSegmented(
                    magBaseF - 0.015f, jGunRear.r, jGunRear.z - 0.074f - magDrop,
                    magBaseF + 0.015f, jGunRear.r, jGunRear.z - 0.074f - magDrop,
                    0.058f, 0.058f,
                    p.accent, ao = 1.06f, depthBias = 0.012f, sides = 10, collarBevel = false,
                    capStart = false, capEnd = false, material = PartMaterial.EMISSIVE_CORE,
                )
            }
            WeaponFeedStyle.BELT_BOX -> {
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        magBaseF - 0.040f, jGunRear.r + side * 0.040f, jGunRear.z - 0.078f - magDrop,
                        magBaseF + 0.040f, jGunRear.r + side * 0.040f, jGunRear.z - 0.078f - magDrop,
                        0.036f, 0.030f, 0.036f, 0.030f,
                        8, p.secondary, 0.96f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
                        material = PartMaterial.COMPOSITE_STRUCTURAL,
                    )
                }
                emitChamferedOrientedBox(
                    magBaseF, jGunRear.r - 0.042f, jGunRear.z - 0.022f - magDrop * 0.5f,
                    0.022f, 0.014f, 0.032f, 0.020f, 0.012f,
                    p.accent, 1.06f, edgeNone, 0.012f, emissive = true,
                )
            }
            WeaponFeedStyle.POWER_CELL -> {
                emitCylinderSegmented(
                    magBaseF - 0.048f, jGunRear.r, jGunRear.z - 0.068f - magDrop,
                    magBaseF + 0.048f, jGunRear.r, jGunRear.z - 0.068f - magDrop,
                    0.034f, 0.034f,
                    p.projectileCore, ao = 1.08f, depthBias = 0.012f, sides = 10,
                    material = PartMaterial.EMISSIVE_CORE,
                )
            }
            WeaponFeedStyle.TOP_STRIP -> {
                emitChamferedOrientedBox(
                    magBaseF, jGunRear.r, jGunRear.z + hullH + 0.038f + magDrop,
                    0.056f, 0.022f, 0.026f, 0.052f, 0.020f,
                    p.secondary, 0.96f, edgeSubtle, 0.010f,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitChamferedOrientedBox(
                    magBaseF, jGunRear.r, jGunRear.z + hullH + 0.062f + magDrop,
                    0.046f, 0.014f, 0.010f, 0.044f, 0.012f,
                    p.accent, 1.08f, edgeNone, 0.012f, emissive = true,
                )
            }
        }

        // 4. Distinct Optic / Sight Style
        val optF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.28f
        val optZ = jGunRear.z + hullH + if (sh.feed == WeaponFeedStyle.TOP_STRIP) 0.072f else 0.028f
        when (sh.optic) {
            WeaponOpticStyle.IRON_SIGHT -> {
                emitChamferedOrientedBox(optF - 0.02f, jGunRear.r, optZ, 0.014f, 0.018f, 0.014f, 0.012f, 0.016f, p.metal, 1.02f, edgeNone, 0.012f, material = PartMaterial.EXPOSED_STEEL)
            }
            WeaponOpticStyle.HOLO_DOT -> {
                emitChamferedOrientedBox(optF, jGunRear.r, optZ, 0.044f, 0.026f, 0.022f, 0.040f, 0.024f, p.secondary, 0.98f, edgeSubtle, 0.014f, material = PartMaterial.COMPOSITE_STRUCTURAL)
                emitChamferedOrientedBox(optF + 0.038f, jGunRear.r, optZ, 0.008f, 0.016f, 0.012f, 0.007f, 0.014f, p.accent, 1.08f, edgeNone, 0.016f, emissive = true)
            }
            WeaponOpticStyle.LONG_SCOPE -> {
                emitCylinderSegmented(
                    optF - 0.09f, jGunRear.r, optZ + 0.010f,
                    optF + 0.14f, jGunRear.r, optZ + 0.010f,
                    0.020f, 0.026f,
                    p.secondary, ao = 0.98f, depthBias = 0.014f, sides = 10,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitChamferedOrientedBox(optF + 0.144f, jGunRear.r, optZ + 0.010f, 0.008f, 0.020f, 0.018f, 0.007f, 0.018f, p.projectileGlow, 1.08f, edgeNone, 0.016f, emissive = true)
            }
            WeaponOpticStyle.THERMAL_BLOCK -> {
                emitChamferedOrientedBox(optF + 0.02f, jGunRear.r, optZ + 0.012f, 0.072f, 0.036f, 0.032f, 0.068f, 0.034f, p.secondary, 0.96f, edgeSubtle, 0.014f, material = PartMaterial.COMPOSITE_STRUCTURAL)
                emitChamferedOrientedBox(optF + 0.088f, jGunRear.r, optZ + 0.012f, 0.009f, 0.026f, 0.020f, 0.008f, 0.024f, p.accent, 1.08f, edgeNone, 0.016f, emissive = true)
            }
            WeaponOpticStyle.DUAL_RANGE -> {
                for (side in -1..1 step 2) {
                    emitCylinderSegmented(
                        optF - 0.04f, jGunRear.r + side * 0.022f, optZ + 0.008f,
                        optF + 0.08f, jGunRear.r + side * 0.022f, optZ + 0.008f,
                        0.015f, 0.018f,
                        p.secondary, ao = 0.98f, depthBias = 0.013f, sides = 10,
                        material = PartMaterial.COMPOSITE_STRUCTURAL,
                    )
                }
                emitChamferedOrientedBox(optF + 0.082f, jGunRear.r, optZ + 0.008f, 0.008f, 0.034f, 0.010f, 0.007f, 0.032f, p.accent, 1.08f, edgeNone, 0.016f, emissive = true)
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
                    emitCylinderSegmented(
                        jGunFront.f - 0.02f, brR, brZ,
                        jGunMuzzle.f, brR, brZ,
                        0.013f, 0.012f,
                        p.metal, ao = 1.03f, depthBias = 0.011f, sides = 8, collarBevel = false,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                emitCylinderSegmented(
                    jGunMuzzle.f - 0.06f, jGunMuzzle.r, jGunMuzzle.z,
                    jGunMuzzle.f - 0.02f, jGunMuzzle.r, jGunMuzzle.z,
                    0.044f, 0.042f,
                    p.secondary, ao = 0.97f, depthBias = 0.013f, sides = 10,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
            }
            WeaponSilhouetteStyle.BULLPUP_CARBINE -> {
                emitCylinderSegmented(
                    jGunFront.f - 0.08f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f - 0.02f, jGunMuzzle.r, jGunMuzzle.z,
                    hullH * 0.68f, 0.020f,
                    p.metal, ao = 1.04f, depthBias = 0.012f, sides = 10,
                    material = PartMaterial.EXPOSED_STEEL,
                )
            }
            WeaponSilhouetteStyle.LONG_RIFLE -> {
                emitCylinderSegmented(
                    jGunFront.f - 0.04f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f, jGunMuzzle.r, jGunMuzzle.z,
                    0.018f, 0.014f,
                    p.metal, ao = 1.06f, depthBias = 0.011f, sides = 10,
                    material = PartMaterial.EXPOSED_STEEL,
                )
                emitTaperedPrism(
                    jGunRear.f + 0.06f, jGunRear.r, jGunRear.z + 0.024f,
                    jGunMuzzle.f - 0.14f, jGunMuzzle.r, jGunMuzzle.z + 0.018f,
                    0.010f, 0.026f, 0.008f, 0.022f,
                    8, p.primary, 1.02f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
                    material = PartMaterial.PAINTED_METAL,
                )
            }
            WeaponSilhouetteStyle.HEAVY_CANNON -> {
                emitTaperedPrism(
                    recMidF, recMidR, recMidZ,
                    jGunMuzzle.f - 0.04f, jGunMuzzle.r, jGunMuzzle.z,
                    hullH * 0.90f, hullW * 0.80f, hullH * 0.78f, hullW * 0.72f,
                    8, p.primary, 1.01f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
                    material = PartMaterial.PAINTED_METAL,
                )
                val sep = 0.030f
                for (i in 0 until minOf(bCount, 3)) {
                    val off = if (bCount == 1) 0f else (i - (minOf(bCount, 3) - 1) * 0.5f) * sep
                    emitCylinderSegmented(
                        jGunFront.f - 0.02f, jGunFront.r + off, jGunFront.z,
                        jGunMuzzle.f + 0.01f, jGunMuzzle.r + off, jGunMuzzle.z,
                        0.024f, 0.024f,
                        p.metal, ao = 1.02f, depthBias = 0.012f, sides = 10,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
            }
            WeaponSilhouetteStyle.TWIN_PARALLEL -> {
                val sep = 0.036f * tScale.coerceAtMost(1.2f)
                for (bSide in -1..1 step 2) {
                    val brR = jGunFront.r + bSide * sep
                    emitCylinderSegmented(
                        jGunFront.f - 0.04f, brR, jGunFront.z,
                        jGunMuzzle.f, brR, jGunMuzzle.z,
                        0.019f, 0.017f,
                        p.metal, ao = 1.04f, depthBias = 0.012f, sides = 10,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                emitTaperedPrism(
                    jGunFront.f + 0.02f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f - 0.06f, jGunMuzzle.r, jGunMuzzle.z,
                    0.010f, 0.016f, 0.010f, 0.014f,
                    6, p.accent, 1.08f, edgeNone, 0.013f, capStart = false, capEnd = true, emissive = true,
                )
            }
            WeaponSilhouetteStyle.PRISM_EMITTER -> {
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        jGunFront.f - 0.04f, jGunFront.r + side * 0.034f, jGunFront.z,
                        jGunMuzzle.f - 0.02f, jGunMuzzle.r + side * 0.020f, jGunMuzzle.z,
                        0.018f, 0.014f, 0.012f, 0.010f,
                        8, p.primary, 1.04f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
                        material = PartMaterial.PAINTED_METAL,
                    )
                }
                emitCylinderSegmented(
                    jGunFront.f - 0.03f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f, jGunMuzzle.r, jGunMuzzle.z,
                    0.022f, 0.014f,
                    p.projectileGlow, ao = 1.10f, depthBias = 0.014f, sides = 10, collarBevel = false,
                    material = PartMaterial.EMISSIVE_CORE,
                )
            }
            WeaponSilhouetteStyle.COIL_ACCELERATOR -> {
                for (zSign in -1..1 step 2) {
                    emitTaperedPrism(
                        jGunRear.f + 0.08f, jGunRear.r, jGunRear.z + zSign * 0.032f,
                        jGunMuzzle.f + 0.01f, jGunMuzzle.r, jGunMuzzle.z + zSign * 0.020f,
                        0.013f, 0.028f, 0.010f, 0.022f,
                        8, p.metal, 1.05f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                emitCylinderSegmented(
                    jGunRear.f + 0.08f, jGunRear.r, jGunRear.z,
                    jGunMuzzle.f - 0.02f, jGunMuzzle.r, jGunMuzzle.z,
                    0.013f, 0.011f,
                    p.projectileGlow, ao = 1.09f, depthBias = 0.013f, sides = 10, collarBevel = false,
                    material = PartMaterial.EMISSIVE_CORE,
                )
                for (k in 1..2) {
                    val fT = k * 0.34f
                    val fx = jGunFront.f + (jGunMuzzle.f - jGunFront.f) * fT
                    val fz = jGunFront.z + (jGunMuzzle.z - jGunFront.z) * fT
                    emitTaperedPrism(
                        fx - 0.016f, jGunFront.r, fz,
                        fx + 0.016f, jGunFront.r, fz,
                        0.044f, 0.036f, 0.044f, 0.036f,
                        8, p.primary, 1.02f, edgeSubtle, 0.013f, capStart = true, capEnd = true,
                        material = PartMaterial.PAINTED_METAL,
                    )
                }
            }
            WeaponSilhouetteStyle.TRENCH_BLASTER -> {
                emitCylinderSegmented(
                    jGunFront.f - 0.05f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f, jGunMuzzle.r, jGunMuzzle.z,
                    0.038f, 0.052f,
                    p.metal, ao = 1.03f, depthBias = 0.012f, sides = 10,
                    material = PartMaterial.EXPOSED_STEEL,
                )
                emitTaperedPrism(
                    jGunFront.f - 0.02f, jGunFront.r, jGunFront.z - 0.036f,
                    jGunMuzzle.f - 0.14f, jGunMuzzle.r, jGunMuzzle.z - 0.036f,
                    0.020f, 0.026f, 0.018f, 0.024f,
                    8, p.primary, 1.00f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
                    material = PartMaterial.PAINTED_METAL,
                )
            }
            WeaponSilhouetteStyle.DRUM_SWEEPER -> {
                emitCylinderSegmented(
                    jGunFront.f - 0.04f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f, jGunMuzzle.r, jGunMuzzle.z,
                    0.031f * tScale, 0.040f * tScale,
                    p.metal, ao = 1.03f, depthBias = 0.012f, sides = 10,
                    material = PartMaterial.EXPOSED_STEEL,
                )
            }
            WeaponSilhouetteStyle.PROTOTYPE_SPINE -> {
                emitCylinderSegmented(
                    jGunFront.f - 0.06f, jGunFront.r, jGunFront.z,
                    jGunFront.f + 0.05f, jGunFront.r, jGunFront.z,
                    0.052f, 0.048f,
                    p.accent, ao = 1.09f, depthBias = 0.014f, sides = 10, collarBevel = false,
                    material = PartMaterial.EMISSIVE_CORE,
                )
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        jGunFront.f, jGunFront.r + side * 0.046f, jGunFront.z,
                        jGunMuzzle.f - 0.03f, jGunMuzzle.r + side * 0.024f, jGunMuzzle.z,
                        0.020f, 0.016f, 0.014f, 0.012f,
                        8, p.metal, 1.06f, edgeSubtle, 0.013f, capStart = true, capEnd = true,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                emitCylinderSegmented(
                    jGunFront.f + 0.04f, jGunFront.r, jGunFront.z,
                    jGunMuzzle.f + 0.02f, jGunMuzzle.r, jGunMuzzle.z,
                    0.016f, 0.012f,
                    p.projectileCore, ao = 1.10f, depthBias = 0.014f, sides = 10, collarBevel = false,
                    material = PartMaterial.EMISSIVE_CORE,
                )
            }
        }

        // 6. Distinct Muzzle Attachment
        when (sh.muzzle) {
            WeaponMuzzleStyle.FLASH_HIDER -> {
                emitCylinderSegmented(
                    jGunMuzzle.f - 0.03f, jGunMuzzle.r, jGunMuzzle.z,
                    jGunMuzzle.f + 0.03f, jGunMuzzle.r, jGunMuzzle.z,
                    0.024f, 0.020f,
                    p.secondary, ao = 0.96f, depthBias = 0.012f, sides = 10,
                    material = PartMaterial.EXPOSED_STEEL,
                )
            }
            WeaponMuzzleStyle.COMPENSATOR_FLAT -> {
                emitChamferedOrientedBox(
                    jGunMuzzle.f + 0.01f, jGunMuzzle.r, jGunMuzzle.z,
                    0.036f, 0.046f, 0.024f, 0.034f, 0.044f,
                    p.secondary, 0.96f, edgeSubtle, 0.012f,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
            }
            WeaponMuzzleStyle.SUPPRESSOR_LONG -> {
                emitCylinderSegmented(
                    jGunMuzzle.f - 0.09f, jGunMuzzle.r, jGunMuzzle.z,
                    jGunMuzzle.f + 0.06f, jGunMuzzle.r, jGunMuzzle.z,
                    0.028f, 0.028f,
                    p.secondary, ao = 0.94f, depthBias = 0.012f, sides = 12,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
            }
            WeaponMuzzleStyle.FLARED_CHOKE -> {
                emitCylinderSegmented(
                    jGunMuzzle.f - 0.03f, jGunMuzzle.r, jGunMuzzle.z,
                    jGunMuzzle.f + 0.04f, jGunMuzzle.r, jGunMuzzle.z,
                    0.038f, 0.058f,
                    p.secondary, ao = 0.96f, depthBias = 0.013f, sides = 12,
                    material = PartMaterial.EXPOSED_STEEL,
                )
            }
            WeaponMuzzleStyle.FOCUS_LENS -> {
                emitCylinderSegmented(
                    jGunMuzzle.f - 0.02f, jGunMuzzle.r, jGunMuzzle.z,
                    jGunMuzzle.f + 0.03f, jGunMuzzle.r, jGunMuzzle.z,
                    0.032f, 0.024f,
                    p.projectileGlow, ao = 1.10f, depthBias = 0.014f, sides = 10, collarBevel = false,
                    material = PartMaterial.EMISSIVE_CORE,
                )
            }
            WeaponMuzzleStyle.FORKED_PRONG -> {
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        jGunMuzzle.f - 0.02f, jGunMuzzle.r + side * 0.024f, jGunMuzzle.z,
                        jGunMuzzle.f + 0.06f, jGunMuzzle.r + side * 0.032f, jGunMuzzle.z,
                        0.010f, 0.010f, 0.006f, 0.006f,
                        6, p.metal, 1.06f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
                        material = PartMaterial.EXPOSED_STEEL,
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

        emitTaperedPrism(
            jGunStock.f, jGunStock.r, jGunStock.z - 0.008f,
            jGunRear.f, jGunRear.r, jGunRear.z,
            0.032f, 0.048f,
            0.036f, 0.044f,
            8, colPlasmaHousing, 0.98f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitTaperedPrism(
            jGunRear.f + 0.02f, jGunRear.r, jGunRear.z - 0.02f,
            jRHand.f, jRHand.r, jRHand.z - 0.038f,
            0.026f, 0.020f,
            0.022f, 0.018f,
            8, colCharcoalDark, 0.93f, edgeNone, 0.008f, capStart = false, capEnd = true,
            material = PartMaterial.RUBBER_GASKET,
        )
        emitTaperedPrism(
            jGunRear.f, jGunRear.r, jGunRear.z,
            recMidF, recMidR, recMidZ,
            0.038f, 0.050f,
            0.038f, 0.048f,
            8, colPlasmaHousing, 1.00f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        for (zSign in -1..1 step 2) {
            emitTaperedPrism(
                jGunRear.f + 0.06f, jGunRear.r, jGunRear.z + zSign * 0.032f,
                jGunMuzzle.f - 0.02f, jGunMuzzle.r, jGunMuzzle.z + zSign * 0.026f,
                0.014f, 0.026f,
                0.012f, 0.022f,
                8, colSteelBright, 1.04f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
                material = PartMaterial.EXPOSED_STEEL,
            )
        }
        emitCylinderSegmented(
            jGunRear.f + 0.08f, jGunRear.r, jGunRear.z,
            jGunMuzzle.f - 0.04f, jGunMuzzle.r, jGunMuzzle.z,
            0.016f, 0.014f,
            colPlasmaCyan, ao = 1.08f, depthBias = 0.013f, sides = 10, collarBevel = false,
            material = PartMaterial.EMISSIVE_CORE,
        )
        val cellF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.42f
        emitCylinderSegmented(
            cellF - 0.042f, jGunRear.r, jGunRear.z - 0.068f - cellDrop,
            cellF + 0.042f, jGunRear.r, jGunRear.z - 0.068f - cellDrop,
            0.034f, 0.034f,
            colPlasmaCore, ao = 1.08f, depthBias = 0.012f, sides = 10, collarBevel = false,
            material = PartMaterial.EMISSIVE_CORE,
        )
        @Suppress("UNUSED_EXPRESSION")
        recoil
    }

    private fun buildHeavySiegeCannon(recoil: Float, reloadProgress: Float) {
        val magDrop = if (reloadProgress > 0f) sin(reloadProgress * PI.toFloat()) * 0.16f else 0f
        val recMidF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.56f
        val recMidR = jGunRear.r + (jGunFront.r - jGunRear.r) * 0.56f
        val recMidZ = jGunRear.z + (jGunFront.z - jGunRear.z) * 0.56f

        emitTaperedPrism(
            jGunStock.f, jGunStock.r, jGunStock.z - 0.012f,
            jGunRear.f, jGunRear.r, jGunRear.z,
            0.036f, 0.068f,
            0.040f, 0.058f,
            8, colCharcoal, 0.96f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitTaperedPrism(
            jGunRear.f + 0.02f, jGunRear.r, jGunRear.z - 0.02f,
            jRHand.f, jRHand.r, jRHand.z - 0.038f,
            0.028f, 0.022f,
            0.024f, 0.020f,
            8, colCharcoalDark, 0.93f, edgeNone, 0.008f, capStart = false, capEnd = true,
            material = PartMaterial.RUBBER_GASKET,
        )
        emitTaperedPrism(
            jGunRear.f, jGunRear.r, jGunRear.z,
            recMidF, recMidR, recMidZ,
            0.044f, 0.072f,
            0.042f, 0.068f,
            8, colCharcoalPanel, 0.99f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitTaperedPrism(
            jGunRear.f + 0.03f, jGunRear.r, jGunRear.z + 0.016f,
            jGunFront.f - 0.02f, jGunFront.r, jGunFront.z + 0.014f,
            0.044f, 0.048f,
            0.038f, 0.042f,
            8, colSiegeHazard, 1.02f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
            material = PartMaterial.PAINTED_METAL,
        )
        val magF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.44f
        for (drumSide in -1..1 step 2) {
            val drR = jGunRear.r + drumSide * 0.048f
            val drZ = jGunRear.z - 0.088f - magDrop
            emitCylinderSegmented(
                magF - 0.042f, drR, drZ,
                magF + 0.042f, drR, drZ,
                0.038f, 0.038f,
                colCharcoalDark, ao = 0.95f, depthBias = 0.011f, sides = 10,
                material = PartMaterial.COMPOSITE_STRUCTURAL,
            )
        }
        for (bSide in -1..1 step 2) {
            val brR = jGunFront.r + bSide * 0.044f
            emitCylinderSegmented(
                jGunFront.f - 0.04f, brR, jGunFront.z,
                jGunMuzzle.f, brR, jGunMuzzle.z,
                0.024f, 0.022f,
                colSteel, ao = 1.03f, depthBias = 0.012f, sides = 10,
                material = PartMaterial.EXPOSED_STEEL,
            )
            emitCylinderSegmented(
                jGunMuzzle.f - 0.054f, brR, jGunMuzzle.z,
                jGunMuzzle.f + 0.022f, brR, jGunMuzzle.z,
                0.034f, 0.032f,
                colCharcoalDark, ao = 0.95f, depthBias = 0.013f, sides = 10,
                material = PartMaterial.EXPOSED_STEEL,
            )
        }
        @Suppress("UNUSED_EXPRESSION")
        recoil
    }

    private fun buildMechAutocannon(recoil: Float, reloadProgress: Float) {
        val magDrop = if (reloadProgress > 0f) sin(reloadProgress * PI.toFloat()) * 0.15f else 0f

        emitTaperedPrism(
            jGunStock.f, jGunStock.r, jGunStock.z - 0.012f,
            jGunRear.f, jGunRear.r, jGunRear.z,
            0.028f, 0.054f,
            0.032f, 0.044f,
            8, colCharcoal, 0.96f, edgeSubtle, 0.010f, capStart = true, capEnd = true,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitTaperedPrism(
            jGunRear.f + 0.02f, jGunRear.r, jGunRear.z - 0.02f,
            jRHand.f, jRHand.r, jRHand.z - 0.038f,
            0.026f, 0.020f,
            0.022f, 0.018f,
            8, colCharcoalDark, 0.93f, edgeNone, 0.008f, capStart = false, capEnd = true,
            material = PartMaterial.RUBBER_GASKET,
        )

        val recMidF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.54f
        val recMidR = jGunRear.r + (jGunFront.r - jGunRear.r) * 0.54f
        val recMidZ = jGunRear.z + (jGunFront.z - jGunRear.z) * 0.54f
        emitTaperedPrism(
            jGunRear.f, jGunRear.r, jGunRear.z,
            recMidF, recMidR, recMidZ,
            0.036f, 0.054f,
            0.036f, 0.050f,
            8, colCharcoalPanel, 0.99f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitTaperedPrism(
            jGunRear.f + 0.03f, jGunRear.r, jGunRear.z + 0.010f,
            jGunFront.f - 0.02f, jGunFront.r, jGunFront.z + 0.008f,
            0.039f, 0.032f,
            0.034f, 0.028f,
            8, colMechYellow, 1.01f, edgeSubtle, 0.012f, capStart = true, capEnd = true,
            material = PartMaterial.PAINTED_METAL,
        )

        emitTaperedPrism(
            recMidF, recMidR, recMidZ,
            jGunFront.f, jGunFront.r, jGunFront.z,
            0.030f, 0.040f,
            0.028f, 0.036f,
            8, colSteelDark, 0.99f, edgeSubtle, 0.011f, capStart = true, capEnd = true,
            material = PartMaterial.EXPOSED_STEEL,
        )

        val magBaseF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.44f
        val magBaseR = jGunRear.r
        val magBaseZ = jGunRear.z - 0.040f - magDrop
        emitCylinderSegmented(
            magBaseF - 0.045f, magBaseR, magBaseZ - 0.045f,
            magBaseF + 0.045f, magBaseR, magBaseZ - 0.045f,
            0.046f, 0.046f,
            colCharcoalDark, ao = 0.95f, depthBias = 0.010f, sides = 10,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitCylinderSegmented(
            magBaseF - 0.012f, magBaseR, magBaseZ - 0.045f,
            magBaseF + 0.014f, magBaseR, magBaseZ - 0.045f,
            0.048f, 0.048f,
            colMechYellowWear, ao = 1.00f, depthBias = 0.012f, sides = 10, collarBevel = false,
            capStart = false, capEnd = false, material = PartMaterial.PAINTED_METAL,
        )

        val optF = jGunRear.f + (jGunFront.f - jGunRear.f) * 0.28f
        val optZ = jGunRear.z + 0.068f
        emitChamferedOrientedBox(
            optF, jGunRear.r, optZ,
            0.052f, 0.026f, 0.024f,
            0.048f, 0.024f,
            colCharcoal, 0.98f, edgeSubtle, 0.014f,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        emitChamferedOrientedBox(
            optF + 0.048f, jGunRear.r, optZ,
            0.008f, 0.016f, 0.014f,
            0.007f, 0.014f,
            colOpticAmber, 1.06f, edgeNone, 0.016f, emissive = true,
        )

        emitCylinderSegmented(
            jGunFront.f, jGunFront.r, jGunFront.z,
            jGunMuzzle.f, jGunMuzzle.r, jGunMuzzle.z,
            0.022f, 0.020f,
            colSteel, ao = 1.02f, depthBias = 0.011f, sides = 10,
            material = PartMaterial.EXPOSED_STEEL,
        )
        emitCylinderSegmented(
            jGunMuzzle.f - 0.055f, jGunMuzzle.r, jGunMuzzle.z,
            jGunMuzzle.f + 0.012f, jGunMuzzle.r, jGunMuzzle.z,
            0.032f, 0.030f,
            colCharcoalDark, ao = 0.95f, depthBias = 0.013f, sides = 10,
            material = PartMaterial.EXPOSED_STEEL,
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
        material: PartMaterial = if (emissive) PartMaterial.EMISSIVE_CORE else PartMaterial.PAINTED_METAL,
    ) {
        val clampedSides = sides.coerceIn(4, 14)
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

        val phase = if (clampedSides == 4) (PI / 4.0).toFloat() else 0f
        val step = (2.0 * PI / clampedSides).toFloat()
        for (i in 0 until clampedSides) {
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

        val wallEdge = if (clampedSides >= 8) edgeNone else edgeStyle
        for (i in 0 until clampedSides) {
            val n = (i + 1) % clampedSides
            emitQuadWorld(
                ringAx[i], ringAy[i], ringAz[i],
                ringAx[n], ringAy[n], ringAz[n],
                ringBx[n], ringBy[n], ringBz[n],
                ringBx[i], ringBy[i], ringBz[i],
                cx, cy, cz,
                baseColor, ao, wallEdge, depthBias, doubleSided = false, emissive = emissive, material = material,
            )
        }
        val capEdge = if (clampedSides >= 8) edgeNone else edgeStyle
        if (capStart) {
            emitFanCap(ax, ay, az, ringAx, ringAy, ringAz, clampedSides, cx, cy, cz, baseColor, ao * 0.94f, capEdge, depthBias, emissive = emissive, material = material)
        }
        if (capEnd) {
            emitFanCap(bx, by, bz, ringBx, ringBy, ringBz, clampedSides, cx, cy, cz, baseColor, ao * 0.96f, capEdge, depthBias, emissive = emissive, material = material)
        }
    }

    /**
     * Smooth 10–12 sided cylindrical/conical housing with optional machined chamfered end collars.
     * Eliminates chunky hexagonal or square polygons on pistons, drums, canisters, and joint hubs.
     */
    private fun emitCylinderSegmented(
        af: Float, ar: Float, az: Float,
        bf: Float, br: Float, bz: Float,
        ra: Float,
        rb: Float,
        baseColor: Int,
        ao: Float = 1.0f,
        depthBias: Float = 0f,
        sides: Int = 10,
        collarBevel: Boolean = true,
        capStart: Boolean = true,
        capEnd: Boolean = true,
        material: PartMaterial = PartMaterial.EXPOSED_STEEL,
    ) {
        val dx = bf - af; val dy = br - ar; val dz = bz - az
        val len = sqrt(dx * dx + dy * dy + dz * dz)
        if (len < 1e-4f) return
        if (!collarBevel || len < 0.045f) {
            emitTaperedPrism(
                af, ar, az, bf, br, bz,
                ra, ra, rb, rb,
                sides, baseColor, ao, edgeNone, depthBias, capStart, capEnd,
                emissive = material == PartMaterial.EMISSIVE_CORE, material = material,
            )
            return
        }
        val cFrac = (minOf(ra, rb) * 0.35f / len).coerceIn(0.06f, 0.18f)
        val c1f = af + dx * cFrac; val c1r = ar + dy * cFrac; val c1z = az + dz * cFrac
        val c2f = bf - dx * cFrac; val c2r = br - dy * cFrac; val c2z = bz - dz * cFrac
        val raCollar = ra * 0.80f
        val rbCollar = rb * 0.80f

        emitTaperedPrism(
            af, ar, az, c1f, c1r, c1z,
            raCollar, raCollar, ra, ra,
            sides, baseColor, ao * 1.04f, edgeNone, depthBias, capStart, capEnd = false,
            emissive = material == PartMaterial.EMISSIVE_CORE, material = material,
        )
        emitTaperedPrism(
            c1f, c1r, c1z, c2f, c2r, c2z,
            ra, ra, rb, rb,
            sides, baseColor, ao, edgeNone, depthBias, capStart = false, capEnd = false,
            emissive = material == PartMaterial.EMISSIVE_CORE, material = material,
        )
        emitTaperedPrism(
            c2f, c2r, c2z, bf, br, bz,
            rb, rb, rbCollar, rbCollar,
            sides, baseColor, ao * 1.04f, edgeNone, depthBias, capStart = false, capEnd = capEnd,
            emissive = material == PartMaterial.EMISSIVE_CORE, material = material,
        )
    }

    /**
     * Multi-ring rounded dome/hemisphere builder (3 stacked smooth rings + top cap)
     * so armored turrets, Sentinel sensor caps, and shoulder domes curve organically.
     */
    private fun emitBeveledDome(
        baseF: Float, baseR: Float, baseZ: Float,
        topF: Float, topR: Float, topZ: Float,
        baseRadF: Float, baseRadR: Float,
        baseColor: Int,
        ao: Float = 1.0f,
        depthBias: Float = 0f,
        sides: Int = 12,
        material: PartMaterial = PartMaterial.PAINTED_METAL,
    ) {
        val t1 = 0.38f
        val t2 = 0.74f
        val r1F = baseRadF * 0.88f; val r1R = baseRadR * 0.88f
        val r2F = baseRadF * 0.62f; val r2R = baseRadR * 0.62f
        val r3F = baseRadF * 0.28f; val r3R = baseRadR * 0.28f

        val f1 = baseF + (topF - baseF) * t1; val rr1 = baseR + (topR - baseR) * t1; val z1 = baseZ + (topZ - baseZ) * t1
        val f2 = baseF + (topF - baseF) * t2; val rr2 = baseR + (topR - baseR) * t2; val z2 = baseZ + (topZ - baseZ) * t2

        emitTaperedPrism(baseF, baseR, baseZ, f1, rr1, z1, baseRadF, baseRadR, r1F, r1R, sides, baseColor, ao * 0.96f, edgeNone, depthBias, capStart = true, capEnd = false, material = material)
        emitTaperedPrism(f1, rr1, z1, f2, rr2, z2, r1F, r1R, r2F, r2R, sides, baseColor, ao * 1.01f, edgeNone, depthBias, capStart = false, capEnd = false, material = material)
        emitTaperedPrism(f2, rr2, z2, topF, topR, topZ, r2F, r2R, r3F, r3R, sides, baseColor, ao * 1.05f, edgeNone, depthBias, capStart = false, capEnd = true, material = material)
    }

    /**
     * Corrugated rubber actuator gaiter/bellows joint connecting adjacent limbs so hips, knees,
     * waist, neck, and elbows read as articulated mechanical couplings instead of floating blocks.
     */
    private fun emitBellowsJoint(
        af: Float, ar: Float, az: Float,
        bf: Float, br: Float, bz: Float,
        radius: Float,
        ribs: Int = 3,
        ao: Float = 0.86f,
        depthBias: Float = -0.002f,
        baseColor: Int = colCharcoalDark,
    ) {
        val count = ribs.coerceIn(2, 4)
        val innerR = radius * 0.78f
        val outerR = radius * 1.04f
        for (i in 0 until count) {
            val t0 = i.toFloat() / count
            val tMid = (i + 0.5f) / count
            val t1 = (i + 1f) / count
            val f0 = af + (bf - af) * t0; val r0 = ar + (br - ar) * t0; val z0 = az + (bz - az) * t0
            val fm = af + (bf - af) * tMid; val rm = ar + (br - ar) * tMid; val zm = az + (bz - az) * tMid
            val f1 = af + (bf - af) * t1; val r1 = ar + (br - ar) * t1; val z1 = az + (bz - az) * t1
            emitTaperedPrism(
                f0, r0, z0, fm, rm, zm,
                innerR, innerR, outerR, outerR,
                10, baseColor, ao * 0.90f, edgeNone, depthBias, capStart = i == 0, capEnd = false,
                material = PartMaterial.RUBBER_GASKET,
            )
            emitTaperedPrism(
                fm, rm, zm, f1, r1, z1,
                outerR, outerR, innerR, innerR,
                10, baseColor, ao, edgeNone, depthBias, capStart = false, capEnd = i == count - 1,
                material = PartMaterial.RUBBER_GASKET,
            )
        }
    }

    /**
     * Volumetric 8-corner chamfered armor slab with lower bevel skirt, solid wall belt,
     * upper 45-degree chamfered bevel rim, and octagonal caps. Eliminates flat cardboard box edges.
     */
    private fun emitChamferedBox(
        bMinF: Float, bMaxF: Float, bMinR: Float, bMaxR: Float, botZ: Float, topZ: Float,
        tMinF: Float, tMaxF: Float, tMinR: Float, tMaxR: Float,
        baseColor: Int,
        ao: Float = 1.0f,
        edgeStyle: Int = edgeNone,
        depthBias: Float = 0f,
        topExtraZ: Float = 0f,
        cornerChamfer: Float = -1f,
        bevelZ: Float = -1f,
        emissive: Boolean = false,
        material: PartMaterial = if (emissive) PartMaterial.EMISSIVE_CORE else PartMaterial.PAINTED_METAL,
    ) {
        val bSpanF = (bMaxF - bMinF).coerceAtLeast(0.004f)
        val bSpanR = (bMaxR - bMinR).coerceAtLeast(0.004f)
        val tSpanF = (tMaxF - tMinF).coerceAtLeast(0.004f)
        val tSpanR = (tMaxR - tMinR).coerceAtLeast(0.004f)
        val spanZ = (topZ - botZ).coerceAtLeast(0.004f)

        val minHalf = minOf(bSpanF, bSpanR, tSpanF, tSpanR) * 0.5f
        val maxChamfer = (minHalf * 0.44f).coerceAtLeast(0.0002f)
        val cChamfer = (if (cornerChamfer >= 0f) cornerChamfer else minHalf * 0.28f).coerceIn(minOf(0.001f, maxChamfer), maxChamfer)
        val maxBz = (spanZ * 0.34f).coerceAtLeast(0.0002f)
        val bz = (if (bevelZ >= 0f) bevelZ else minOf(spanZ * 0.22f, minHalf * 0.36f)).coerceIn(minOf(0.001f, maxBz), maxBz)
        val topBevelInset = (bz * 0.85f).coerceAtMost(minHalf * 0.35f)
        val botBevelInset = (bz * 0.65f).coerceAtMost(minHalf * 0.28f)

        fun fillOctaRing(
            minF: Float, maxF: Float, minR: Float, maxR: Float,
            zBack: Float, zFront: Float,
            ch: Float,
            outX: FloatArray, outY: FloatArray, outZ: FloatArray,
        ) {
            val chF = ch.coerceAtMost((maxF - minF) * 0.42f)
            val chR = ch.coerceAtMost((maxR - minR) * 0.42f)
            // 8 points CCW around (F, R) perimeter
            val f0 = minF; val f1 = minF + chF; val f2 = maxF - chF; val f3 = maxF
            val r0 = minR; val r1 = minR + chR; val r2 = maxR - chR; val r3 = maxR

            outX[0] = toWX(f0, r1); outY[0] = toWY(f0, r1); outZ[0] = zBack
            outX[1] = toWX(f1, r0); outY[1] = toWY(f1, r0); outZ[1] = zBack
            outX[2] = toWX(f2, r0); outY[2] = toWY(f2, r0); outZ[2] = zFront
            outX[3] = toWX(f3, r1); outY[3] = toWY(f3, r1); outZ[3] = zFront
            outX[4] = toWX(f3, r2); outY[4] = toWY(f3, r2); outZ[4] = zFront
            outX[5] = toWX(f2, r3); outY[5] = toWY(f2, r3); outZ[5] = zFront
            outX[6] = toWX(f1, r3); outY[6] = toWY(f1, r3); outZ[6] = zBack
            outX[7] = toWX(f0, r2); outY[7] = toWY(f0, r2); outZ[7] = zBack
        }

        // 4 Rings: Bottom Inner (A), Lower Shoulder (B), Upper Shoulder (C), Top Inner (D)
        fillOctaRing(
            bMinF + botBevelInset, bMaxF - botBevelInset, bMinR + botBevelInset, bMaxR - botBevelInset,
            botZ, botZ + topExtraZ * 0.58f, cChamfer * 0.85f,
            ringAx, ringAy, ringAz,
        )
        fillOctaRing(
            bMinF, bMaxF, bMinR, bMaxR,
            botZ + bz * 0.85f, botZ + bz * 0.85f + topExtraZ * 0.65f, cChamfer,
            ringBx, ringBy, ringBz,
        )
        fillOctaRing(
            tMinF, tMaxF, tMinR, tMaxR,
            topZ - bz, topZ - bz + topExtraZ * 0.94f, cChamfer * 0.95f,
            ringCx, ringCy, ringCz,
        )
        fillOctaRing(
            tMinF + topBevelInset, tMaxF - topBevelInset, tMinR + topBevelInset, tMaxR - topBevelInset,
            topZ, topZ + topExtraZ, cChamfer * 0.85f,
            ringDx, ringDy, ringDz,
        )

        val cx = toWX((bMinF + bMaxF + tMinF + tMaxF) * 0.25f, (bMinR + bMaxR + tMinR + tMaxR) * 0.25f)
        val cy = toWY((bMinF + bMaxF + tMinF + tMaxF) * 0.25f, (bMinR + bMaxR + tMinR + tMaxR) * 0.25f)
        val cz = (botZ + topZ + topExtraZ * 0.5f) * 0.5f

        for (i in 0 until 8) {
            val n = (i + 1) and 7
            // Lower bevel band (never outlines)
            emitQuadWorld(
                ringAx[i], ringAy[i], ringAz[i],
                ringAx[n], ringAy[n], ringAz[n],
                ringBx[n], ringBy[n], ringBz[n],
                ringBx[i], ringBy[i], ringBz[i],
                cx, cy, cz,
                baseColor, ao * 0.90f, edgeNone, depthBias, doubleSided = false, emissive = emissive, material = material,
            )
            // Main structural wall
            emitQuadWorld(
                ringBx[i], ringBy[i], ringBz[i],
                ringBx[n], ringBy[n], ringBz[n],
                ringCx[n], ringCy[n], ringCz[n],
                ringCx[i], ringCy[i], ringCz[i],
                cx, cy, cz,
                baseColor, ao, if ((i and 1) == 0) edgeStyle else edgeNone, depthBias, doubleSided = false, emissive = emissive, material = material,
            )
            // Upper 45-degree chamfer bevel (never outlines so specular rim shines cleanly)
            emitQuadWorld(
                ringCx[i], ringCy[i], ringCz[i],
                ringCx[n], ringCy[n], ringCz[n],
                ringDx[n], ringDy[n], ringDz[n],
                ringDx[i], ringDy[i], ringDz[i],
                cx, cy, cz,
                baseColor, ao * 1.05f, edgeNone, depthBias, doubleSided = false, emissive = emissive, material = material,
            )
        }
        // Top & Bottom caps (using non-radial 3-quad / 2-quad + tri split so zero spoke artifacts appear)
        emitQuadWorld(
            ringDx[0], ringDy[0], ringDz[0],
            ringDx[1], ringDy[1], ringDz[1],
            ringDx[6], ringDy[6], ringDz[6],
            ringDx[7], ringDy[7], ringDz[7],
            cx, cy, cz,
            baseColor, ao * 1.04f, edgeNone, depthBias, doubleSided = false, emissive = emissive, material = material,
        )
        emitQuadWorld(
            ringDx[1], ringDy[1], ringDz[1],
            ringDx[2], ringDy[2], ringDz[2],
            ringDx[5], ringDy[5], ringDz[5],
            ringDx[6], ringDy[6], ringDz[6],
            cx, cy, cz,
            baseColor, ao * 1.04f, edgeNone, depthBias, doubleSided = false, emissive = emissive, material = material,
        )
        emitQuadWorld(
            ringDx[2], ringDy[2], ringDz[2],
            ringDx[3], ringDy[3], ringDz[3],
            ringDx[4], ringDy[4], ringDz[4],
            ringDx[5], ringDy[5], ringDz[5],
            cx, cy, cz,
            baseColor, ao * 1.04f, edgeNone, depthBias, doubleSided = false, emissive = emissive, material = material,
        )
        // Bottom cap
        emitQuadWorld(
            ringAx[0], ringAy[0], ringAz[0],
            ringAx[7], ringAy[7], ringAz[7],
            ringAx[6], ringAy[6], ringAz[6],
            ringAx[1], ringAy[1], ringAz[1],
            cx, cy, cz,
            baseColor, ao * 0.84f, edgeNone, depthBias, doubleSided = false, emissive = emissive, material = material,
        )
        emitQuadWorld(
            ringAx[1], ringAy[1], ringAz[1],
            ringAx[6], ringAy[6], ringAz[6],
            ringAx[5], ringAy[5], ringAz[5],
            ringAx[2], ringAy[2], ringAz[2],
            cx, cy, cz,
            baseColor, ao * 0.84f, edgeNone, depthBias, doubleSided = false, emissive = emissive, material = material,
        )
        emitQuadWorld(
            ringAx[2], ringAy[2], ringAz[2],
            ringAx[5], ringAy[5], ringAz[5],
            ringAx[4], ringAy[4], ringAz[4],
            ringAx[3], ringAy[3], ringAz[3],
            cx, cy, cz,
            baseColor, ao * 0.84f, edgeNone, depthBias, doubleSided = false, emissive = emissive, material = material,
        )
    }

    private fun emitChamferedOrientedBox(
        cf: Float, cr: Float, cz: Float,
        bHalfF: Float, bHalfR: Float, halfZ: Float,
        tHalfF: Float, tHalfR: Float,
        baseColor: Int,
        ao: Float = 1.0f,
        edgeStyle: Int = edgeNone,
        depthBias: Float = 0f,
        emissive: Boolean = false,
        material: PartMaterial = if (emissive) PartMaterial.EMISSIVE_CORE else PartMaterial.PAINTED_METAL,
    ) {
        emitChamferedBox(
            cf - bHalfF, cf + bHalfF, cr - bHalfR, cr + bHalfR, cz - halfZ, cz + halfZ,
            cf - tHalfF, cf + tHalfF, cr - tHalfR, cr + tHalfR,
            baseColor, ao, edgeStyle, depthBias, topExtraZ = 0f,
            emissive = emissive, material = material,
        )
    }

    /**
     * Builds a recessed dark composite seam well topped by a proud chamfered outer armor slab,
     * creating unmistakable panel depth and shadow channels.
     */
    private fun emitSteppedArmorPlate(
        cf: Float, cr: Float, cz: Float,
        halfF: Float, halfR: Float, halfZ: Float,
        plateColor: Int,
        recessColor: Int = colCharcoalDark,
        ao: Float = 1.0f,
        depthBias: Float = 0.004f,
        plateMat: PartMaterial = PartMaterial.PAINTED_METAL,
    ) {
        // Recessed seam well slightly wider, seated behind outer face
        emitChamferedOrientedBox(
            cf - 0.003f, cr, cz,
            halfF * 0.92f, halfR * 1.06f, halfZ * 1.06f,
            halfF * 0.90f, halfR * 1.04f,
            recessColor, ao * 0.80f, edgeNone, depthBias - 0.002f,
            material = PartMaterial.COMPOSITE_STRUCTURAL,
        )
        // Raised outer armor plate with crisp chamfered edges
        emitChamferedOrientedBox(
            cf + 0.006f, cr, cz,
            halfF, halfR, halfZ,
            halfF * 0.88f, halfR * 0.90f,
            plateColor, ao * 1.03f, edgeSubtle, depthBias,
            material = plateMat,
        )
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
        material: PartMaterial = PartMaterial.PAINTED_METAL,
        bevelRim: Boolean = true,
    ) {
        val sides = 8
        val bCos = cos(botTwist); val bSin = sin(botTwist)
        val tCos = cos(topTwist); val tSin = sin(topTwist)

        val spanZ = (topZ - botZ).coerceAtLeast(0.01f)
        val rimH = if (bevelRim) minOf(spanZ * 0.14f, 0.028f) else 0f
        val mainTopZ = topZ - rimH

        for (i in 0 until sides) {
            val ang = (i * (2.0 * PI / sides) + PI / 8.0).toFloat()
            val cf = cos(ang).let { it * 1.12f }.coerceIn(-1f, 1f)
            val cr = sin(ang).let { it * 1.12f }.coerceIn(-1f, 1f)

            val bf = botF + cf * botHalfF * bCos + cr * botHalfR * bSin
            val br = centerR0 - cf * botHalfF * bSin + cr * botHalfR * bCos
            ringAx[i] = toWX(bf, br); ringAy[i] = toWY(bf, br); ringAz[i] = botZ

            val tf = topF + cf * topHalfF * tCos + cr * topHalfR * tSin
            val tr = centerR1 - cf * topHalfF * tSin + cr * topHalfR * tCos
            ringBx[i] = toWX(tf, tr); ringBy[i] = toWY(tf, tr); ringBz[i] = mainTopZ

            if (bevelRim) {
                val rf = topF + cf * (topHalfF * 0.88f) * tCos + cr * (topHalfR * 0.90f) * tSin
                val rr = centerR1 - cf * (topHalfF * 0.88f) * tSin + cr * (topHalfR * 0.90f) * tCos
                ringCx[i] = toWX(rf, rr); ringCy[i] = toWY(rf, rr); ringCz[i] = topZ
            }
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
                baseColor, ao, if ((i and 1) == 0) edgeStyle else edgeNone, depthBias, doubleSided = false, emissive = false, material = material,
            )
            if (bevelRim) {
                emitQuadWorld(
                    ringBx[i], ringBy[i], ringBz[i],
                    ringBx[n], ringBy[n], ringBz[n],
                    ringCx[n], ringCy[n], ringCz[n],
                    ringCx[i], ringCy[i], ringCz[i],
                    cx, cy, cz,
                    baseColor, ao * 1.04f, edgeNone, depthBias, doubleSided = false, emissive = false, material = material,
                )
            }
        }
        val capX = if (bevelRim) ringCx else ringBx
        val capY = if (bevelRim) ringCy else ringBy
        val capZ = if (bevelRim) ringCz else ringBz
        emitFanCap(toWX(topF, centerR1), toWY(topF, centerR1), topZ, capX, capY, capZ, sides, cx, cy, cz, baseColor, ao * 1.02f, edgeNone, depthBias, emissive = false, material = material)
    }

    private fun emitOctaRingFrustum(
        botF: Float, botZ: Float, botHalfF: Float, botHalfR: Float,
        topF: Float, topZ: Float, topHalfF: Float, topHalfR: Float,
        baseColor: Int,
        ao: Float,
        capBottom: Boolean,
        capTop: Boolean,
        centerR: Float = 0f,
        sides: Int = 12,
        material: PartMaterial = PartMaterial.PAINTED_METAL,
    ) {
        val clampedSides = sides.coerceIn(6, 14)
        for (i in 0 until clampedSides) {
            val ang = (i * (2.0 * PI / clampedSides) + PI / clampedSides).toFloat()
            val cf = cos(ang); val cr = sin(ang)
            val bf = botF + cf * botHalfF; val br = centerR + cr * botHalfR
            ringAx[i] = toWX(bf, br); ringAy[i] = toWY(bf, br); ringAz[i] = botZ
            val tf = topF + cf * topHalfF; val tr = centerR + cr * topHalfR
            ringBx[i] = toWX(tf, tr); ringBy[i] = toWY(tf, tr); ringBz[i] = topZ
        }
        val cx = toWX((botF + topF) * 0.5f, centerR)
        val cy = toWY((botF + topF) * 0.5f, centerR)
        val cz = (botZ + topZ) * 0.5f

        for (i in 0 until clampedSides) {
            val n = (i + 1) % clampedSides
            emitQuadWorld(
                ringAx[i], ringAy[i], ringAz[i],
                ringAx[n], ringAy[n], ringAz[n],
                ringBx[n], ringBy[n], ringBz[n],
                ringBx[i], ringBy[i], ringBz[i],
                cx, cy, cz,
                baseColor, ao, edgeNone, 0f, doubleSided = false, emissive = false, material = material,
            )
        }
        if (capBottom) {
            emitFanCap(toWX(botF, centerR), toWY(botF, centerR), botZ, ringAx, ringAy, ringAz, clampedSides, cx, cy, cz, baseColor, ao * 0.88f, edgeNone, 0f, emissive = false, material = material)
        }
        if (capTop) {
            emitFanCap(toWX(topF, centerR), toWY(topF, centerR), topZ, ringBx, ringBy, ringBz, clampedSides, cx, cy, cz, baseColor, ao * 1.03f, edgeNone, 0f, emissive = false, material = material)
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
        material: PartMaterial = if (emissive) PartMaterial.EMISSIVE_CORE else PartMaterial.PAINTED_METAL,
    ) {
        // Delegate through volumetric chamfered armor slab so no block looks like flat cardboard
        emitChamferedBox(
            bMinF, bMaxF, bMinR, bMaxR, botZ, topZ,
            tMinF, tMaxF, tMinR, tMaxR,
            baseColor, ao, edgeStyle, depthBias, topExtraZ,
            emissive = emissive, material = material,
        )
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
        material: PartMaterial = if (emissive) PartMaterial.EMISSIVE_CORE else PartMaterial.PAINTED_METAL,
    ) {
        emitChamferedBox(
            cf - bHalfF, cf + bHalfF, cr - bHalfR, cr + bHalfR, cz - halfZ, cz + halfZ,
            cf - tHalfF, cf + tHalfF, cr - tHalfR, cr + tHalfR,
            baseColor, ao, edgeStyle, depthBias, topExtraZ = 0f, emissive = emissive, material = material,
        )
    }

    @Suppress("unused")
    private fun emitBoxQuadIdx(
        i0: Int, i1: Int, i2: Int, i3: Int,
        cx: Float, cy: Float, cz: Float,
        baseColor: Int,
        ao: Float,
        edgeStyle: Int,
        depthBias: Float,
        emissive: Boolean = false,
        material: PartMaterial = PartMaterial.PAINTED_METAL,
    ) {
        emitQuadWorld(
            tmpBoxX[i0], tmpBoxY[i0], tmpBoxZ[i0],
            tmpBoxX[i1], tmpBoxY[i1], tmpBoxZ[i1],
            tmpBoxX[i2], tmpBoxY[i2], tmpBoxZ[i2],
            tmpBoxX[i3], tmpBoxY[i3], tmpBoxZ[i3],
            cx, cy, cz,
            baseColor, ao, edgeStyle, depthBias, doubleSided = false, emissive = emissive, material = material,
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
        material: PartMaterial = if (emissive) PartMaterial.EMISSIVE_CORE else PartMaterial.PAINTED_METAL,
    ) {
        for (i in 0 until sides) {
            val n = (i + 1) % sides
            emitTriWorld(
                cxCap, cyCap, czCap,
                rx[i], ry[i], rz[i],
                rx[n], ry[n], rz[n],
                volCx, volCy, volCz,
                baseColor, ao, edgeStyle, depthBias, emissive = emissive, material = material,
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
        material: PartMaterial = if (emissive) PartMaterial.EMISSIVE_CORE else PartMaterial.PAINTED_METAL,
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
        face.fillColor = shadeFacet(baseColor, nx, ny, nz, ao, emissive, material)
        val edgeScale = activeMaterial.edgeStrength.coerceIn(0.65f, 1.15f)
        when (edgeStyle) {
            edgeCrisp -> {
                face.edgeColor = colEdgeCrisp
                face.edgeWidth = (0.0085f * proj.scale * edgeScale).coerceIn(0.45f, 0.92f)
            }
            edgeSubtle -> {
                face.edgeColor = colEdgeSubtle
                face.edgeWidth = (0.0062f * proj.scale * edgeScale).coerceIn(0.32f, 0.65f)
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
        material: PartMaterial = if (emissive) PartMaterial.EMISSIVE_CORE else PartMaterial.PAINTED_METAL,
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
        face.fillColor = shadeFacet(baseColor, nx, ny, nz, ao, emissive, material)
        when (edgeStyle) {
            edgeCrisp -> {
                face.edgeColor = colEdgeCrisp
                face.edgeWidth = (0.0085f * proj.scale).coerceIn(0.45f, 0.90f)
            }
            edgeSubtle -> {
                face.edgeColor = colEdgeSubtle
                face.edgeWidth = (0.0062f * proj.scale).coerceIn(0.32f, 0.65f)
            }
            else -> face.edgeWidth = 0f
        }
        faceOrder[faceCount] = faceCount
        faceCount++
    }

    /**
     * Multi-material physically inspired surface shading:
     * - Distinguishes Painted Metal (coupled with CosmeticSurfaceMaterial), Exposed Machined Steel,
     *   High-Roughness Rubber Gaskets, Matte Structural Composite, and Optic Glass
     * - Restrained Blinn-Phong specular & grazing Fresnel aligned with world sunDir / half vector
     * - Contact occlusion & realistic twilight/nocturnal lighting falloff without plastic shine
     */
    private fun shadeFacet(
        baseColor: Int,
        nx: Float,
        ny: Float,
        nz: Float,
        ao: Float,
        emissive: Boolean = false,
        material: PartMaterial = PartMaterial.PAINTED_METAL,
    ): Int {
        val br = Color.red(baseColor)
        val bg = Color.green(baseColor)
        val bb = Color.blue(baseColor)

        if (emissive || material == PartMaterial.EMISSIVE_CORE) {
            val glowDiff = ((nx * sunX + ny * sunY + nz * sunZ + 1f) * 0.5f).coerceIn(0f, 1f)
            val pulseScale = (0.86f + 0.14f * glowDiff + activeNightFactor * 0.18f) * ao.coerceIn(0.92f, 1.12f)
            return Color.rgb(
                (br * pulseScale + 12f * activeNightFactor).toInt().coerceIn(0, 255),
                (bg * pulseScale + 12f * activeNightFactor).toInt().coerceIn(0, 255),
                (bb * pulseScale + 10f * activeNightFactor).toInt().coerceIn(0, 255),
            )
        }

        val mat = activeMaterial
        val ndotl = nx * sunX + ny * sunY + nz * sunZ
        val hemi = ((nz + 1f) * 0.5f).coerceIn(0f, 1f)
        val ndotv = (ny * viewY + nz * viewZ).coerceIn(0f, 1f)
        val ndoth = (nx * halfX + ny * halfY + nz * halfZ).coerceIn(0f, 1f)

        val specExp: Float
        val specStrength: Float
        val metalFactor: Float
        val fresnelStrength: Float
        val diffWrapOffset: Float
        val diffContrast: Float

        when (material) {
            PartMaterial.RUBBER_GASKET -> {
                specExp = 4f
                specStrength = 0.022f
                metalFactor = 0.0f
                fresnelStrength = 0.04f
                diffWrapOffset = 0.35f
                diffContrast = 0.72f
            }
            PartMaterial.COMPOSITE_STRUCTURAL -> {
                specExp = 10f
                specStrength = 0.095f
                metalFactor = 0.08f
                fresnelStrength = 0.12f
                diffWrapOffset = 0.42f
                diffContrast = 0.88f
            }
            PartMaterial.EXPOSED_STEEL -> {
                specExp = 36f
                specStrength = 0.48f
                metalFactor = 0.72f
                fresnelStrength = 0.28f
                diffWrapOffset = 0.38f
                diffContrast = 1.06f
            }
            PartMaterial.OPTIC_GLASS -> {
                specExp = 52f
                specStrength = 0.44f
                metalFactor = 0.10f
                fresnelStrength = 0.34f
                diffWrapOffset = 0.30f
                diffContrast = 0.75f
            }
            PartMaterial.PAINTED_METAL, PartMaterial.EMISSIVE_CORE -> {
                when (mat) {
                    CosmeticSurfaceMaterial.MATTE_COMPOSITE -> { specExp = 9f; specStrength = 0.07f; metalFactor = 0.06f }
                    CosmeticSurfaceMaterial.WEATHED_CERAMIC -> { specExp = 12f; specStrength = 0.11f; metalFactor = 0.08f }
                    CosmeticSurfaceMaterial.PAINTED_INDUSTRIAL -> { specExp = 20f; specStrength = 0.22f; metalFactor = 0.16f }
                    CosmeticSurfaceMaterial.CARBON_FORGED -> { specExp = 26f; specStrength = 0.28f; metalFactor = 0.28f }
                    CosmeticSurfaceMaterial.ANODIZED_ALLOY -> { specExp = 32f; specStrength = 0.36f; metalFactor = 0.44f }
                    CosmeticSurfaceMaterial.BRUSHED_TITANIUM -> { specExp = 40f; specStrength = 0.44f; metalFactor = 0.58f }
                }
                fresnelStrength = 0.14f + mat.specularBoost * 0.28f
                diffWrapOffset = 0.44f
                diffContrast = mat.diffuseContrast
            }
        }

        val wrap = ((ndotl + diffWrapOffset) / (1f + diffWrapOffset)).coerceIn(0f, 1f)
        val smoothDiff = wrap * wrap * (3f - 2f * wrap)

        val blinnSpec = if (ndotl > -0.10f && ndoth > 0.06f) {
            ndoth.pow(specExp) * specStrength * (1f - activeNightFactor * 0.42f) * ao.coerceIn(0.75f, 1.08f)
        } else 0f

        val fresnelBase = (1f - ndotv).let { it * it * (0.45f + 0.55f * it) }
        val rimSun = fresnelBase * (0.28f + 0.72f * ((ndotl + 1f) * 0.5f)) * fresnelStrength * (1f - activeNightFactor * 0.55f)
        val rimSky = fresnelBase * (0.06f + activeNightFactor * 0.18f) * (0.35f + 0.65f * hemi) * (if (material == PartMaterial.RUBBER_GASKET) 0.25f else 1f)

        val nightDim = 1f - activeNightFactor * 0.50f
        val litAmt = (0.34f + 0.70f * smoothDiff * diffContrast) * ao * nightDim
        val warmBoost = ((ndotl - 0.22f) / 0.78f).coerceIn(0f, 1f) * specStrength * 0.42f * (1f - activeNightFactor * 0.55f)
        val coolShade = ((-ndotl + 0.16f) / 1.16f).coerceIn(0f, 1f) * (0.26f + activeNightFactor * 0.22f)
        val sandBounce = ((0.35f - nz) / 1.35f).coerceIn(0f, 1f) * 0.10f * (1f - hemi) * (1f - activeNightFactor * 0.78f) * (if (material == PartMaterial.RUBBER_GASKET) 0.4f else 1f)
        val skyFill = (0.028f + 0.024f * activeNightFactor) * hemi * ao

        val specR = sunTintR * (1f - metalFactor) + (br * 0.68f + sunTintR * 0.32f) * metalFactor
        val specG = sunTintG * (1f - metalFactor) + (bg * 0.68f + sunTintG * 0.32f) * metalFactor
        val specB = sunTintB * (1f - metalFactor) + (bb * 0.68f + sunTintB * 0.32f) * metalFactor

        var r = br * litAmt + sunTintR * warmBoost + specR * blinnSpec + 232f * rimSun + 114f * (rimSky + skyFill) + 216f * sandBounce
        var g = bg * litAmt + sunTintG * warmBoost + specG * blinnSpec + 206f * rimSun + 152f * (rimSky + skyFill) + 174f * sandBounce
        var b = bb * litAmt + sunTintB * warmBoost + specB * blinnSpec + 156f * rimSun + 210f * (rimSky + skyFill) + 120f * sandBounce

        if (coolShade > 0f) {
            val sr = 34f - activeNightFactor * 14f
            val sg = 44f - activeNightFactor * 14f
            val sb = 60f + activeNightFactor * 16f
            val cs = coolShade * (if (material == PartMaterial.RUBBER_GASKET) 0.85f else mat.coolShadeScale)
            r = r * (1f - cs) + sr * cs
            g = g * (1f - cs * 0.76f) + sg * (cs * 0.76f)
            b = b * (1f - cs * 0.52f) + sb * (cs * 0.52f)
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
            CosmeticSilhouette.LOADER_STANDARD -> Unit
            CosmeticSilhouette.BULL_BASTION -> {
                for (side in -1..1 step 2) {
                    emitCylinderSegmented(
                        rotF(0.08f, side * 0.24f), rotR(0.08f, side * 0.24f), chestZ + 0.12f,
                        rotF(0.02f, side * (armSpread + 0.04f)), rotR(0.02f, side * (armSpread + 0.04f)), chestZ + 0.30f,
                        0.028f, 0.022f,
                        colMechYellowHi, ao = 1.03f, depthBias = 0.014f, sides = 10,
                        material = PartMaterial.PAINTED_METAL,
                    )
                    emitChamferedOrientedBox(
                        rotF(0.02f, side * (armSpread + 0.05f)), rotR(0.02f, side * (armSpread + 0.05f)), chestZ + 0.30f,
                        0.068f, 0.042f, 0.028f, 0.054f, 0.032f,
                        colSteelBright, 1.04f, edgeSubtle, 0.016f,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                    emitSteppedArmorPlate(
                        jPelvis.f + 0.02f, jPelvis.r + side * 0.255f, jPelvis.z + 0.05f,
                        0.095f, 0.034f, 0.085f,
                        plateColor = colMechYellow, ao = 1.01f, depthBias = 0.012f,
                    )
                }
            }
            CosmeticSilhouette.VALKYRIE_SWEEP -> {
                for (side in -1..1 step 2) {
                    emitTaperedPrism(
                        packBackF + 0.10f, chestR + side * 0.16f, packTopZ - 0.08f,
                        packBackF - 0.24f, chestR + side * 0.50f, packTopZ + 0.28f,
                        0.072f, 0.022f, 0.024f, 0.012f,
                        8, colMechYellowHi, 1.04f, edgeSubtle, 0.014f, capStart = true, capEnd = true,
                        material = PartMaterial.PAINTED_METAL,
                    )
                    emitTaperedPrism(
                        packBackF - 0.02f, chestR + side * 0.20f, packTopZ - 0.18f,
                        packBackF - 0.20f, chestR + side * 0.42f, packTopZ - 0.04f,
                        0.040f, 0.018f, 0.018f, 0.010f,
                        6, colOpticAmber, 1.08f, edgeSubtle, 0.016f, capStart = true, capEnd = true, emissive = true,
                    )
                    emitTaperedPrism(
                        hf + 0.02f, hr + side * 0.04f, hz + 0.10f,
                        hf - 0.10f, hr + side * 0.16f, hz + 0.26f,
                        0.018f, 0.010f, 0.008f, 0.006f,
                        6, colSteelBright, 1.06f, edgeSubtle, 0.016f, capStart = true, capEnd = true,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
            }
            CosmeticSilhouette.TITAN_CITADEL -> {
                for (side in -1..1 step 2) {
                    emitSteppedArmorPlate(
                        rotF(-0.01f, side * (armSpread + 0.03f)), rotR(-0.01f, side * (armSpread + 0.03f)), chestZ + 0.21f,
                        0.132f, 0.088f, 0.078f,
                        plateColor = colMechYellow, ao = 1.02f, depthBias = 0.015f,
                    )
                    emitChamferedOrientedBox(
                        rotF(0.115f, side * (armSpread + 0.03f)), rotR(0.115f, side * (armSpread + 0.03f)), chestZ + 0.21f,
                        0.014f, 0.068f, 0.042f, 0.012f, 0.062f,
                        colOpticAmber, 1.06f, edgeNone, 0.018f, emissive = true,
                    )
                }
                emitCylinderSegmented(
                    packBackF + 0.08f, chestR + 0.18f, packTopZ,
                    packBackF + 0.08f, chestR + 0.18f, packTopZ + 0.34f,
                    0.022f, 0.016f,
                    colSteel, ao = 1.03f, depthBias = 0.014f, sides = 10,
                    material = PartMaterial.EXPOSED_STEEL,
                )
                emitChamferedOrientedBox(
                    packBackF + 0.08f, chestR + 0.18f, packTopZ + 0.32f,
                    0.022f, 0.118f, 0.038f, 0.018f, 0.104f,
                    colMechYellowHi, 1.05f, edgeSubtle, 0.016f,
                    material = PartMaterial.PAINTED_METAL,
                )
            }
            CosmeticSilhouette.STRIDER_RECON -> {
                emitChamferedBox(
                    hf - 0.06f, hf + 0.21f, hr - 0.088f, hr + 0.088f, hz + 0.04f, hz + 0.10f,
                    hf - 0.08f, hf + 0.16f, hr - 0.062f, hr + 0.062f,
                    colMechYellowHi, 1.04f, edgeSubtle, 0.015f,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitTaperedPrism(
                    packBackF + 0.12f, chestR, packTopZ - 0.02f,
                    packBackF - 0.14f, chestR, packTopZ + 0.26f,
                    0.072f, 0.018f, 0.034f, 0.010f,
                    8, colMechYellowHi, 1.04f, edgeSubtle, 0.014f, capStart = true, capEnd = true,
                    material = PartMaterial.PAINTED_METAL,
                )
                for (side in -1..1 step 2) {
                    val ankle = if (side < 0) jLAnkle else jRAnkle
                    val knee = if (side < 0) jLKnee else jRKnee
                    emitTaperedPrism(
                        knee.f - 0.05f, ankle.r + side * 0.055f, knee.z - 0.04f,
                        knee.f - 0.16f, ankle.r + side * 0.075f, knee.z + 0.10f,
                        0.030f, 0.012f, 0.012f, 0.008f,
                        6, colOpticAmber, 1.06f, edgeSubtle, 0.014f, capStart = true, capEnd = true, emissive = true,
                    )
                }
            }
            CosmeticSilhouette.ORBITAL_DOME -> {
                emitBeveledDome(
                    hf, hr, hz + 0.08f,
                    hf, hr, hz + 0.18f,
                    0.130f, 0.130f,
                    colMechYellowHi, ao = 1.04f, depthBias = 0.014f, sides = 12,
                    material = PartMaterial.PAINTED_METAL,
                )
                for (side in -1..1 step 2) {
                    emitCylinderSegmented(
                        packBackF + 0.08f, chestR + side * 0.21f, packTopZ - 0.28f,
                        packBackF + 0.08f, chestR + side * 0.21f, packTopZ + 0.19f,
                        0.062f, 0.056f,
                        colSteelBright, ao = 1.04f, depthBias = 0.014f, sides = 12,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                    emitBeveledDome(
                        packBackF + 0.08f, chestR + side * 0.21f, packTopZ + 0.18f,
                        packBackF + 0.08f, chestR + side * 0.21f, packTopZ + 0.22f,
                        0.054f, 0.054f,
                        colOpticAmber, ao = 1.08f, depthBias = 0.017f, sides = 12,
                        material = PartMaterial.EMISSIVE_CORE,
                    )
                }
            }
            CosmeticSilhouette.EXCAVATOR_RIG -> {
                for (side in -1..1 step 2) {
                    emitCylinderSegmented(
                        packBackF + 0.04f, chestR + side * 0.175f, packTopZ - 0.10f,
                        packBackF + 0.02f, chestR + side * 0.175f, packTopZ + 0.28f,
                        0.040f, 0.036f,
                        colCharcoalPanel, ao = 0.98f, depthBias = 0.014f, sides = 10,
                        material = PartMaterial.COMPOSITE_STRUCTURAL,
                    )
                    emitCylinderSegmented(
                        packBackF + 0.02f, chestR + side * 0.175f, packTopZ + 0.26f,
                        packBackF - 0.04f, chestR + side * 0.175f, packTopZ + 0.30f,
                        0.032f, 0.026f,
                        colSteelBright, ao = 1.04f, depthBias = 0.015f, sides = 10,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
                emitCylinderSegmented(
                    rotF(-0.08f, -0.22f), rotR(-0.08f, -0.22f), chestZ + 0.14f,
                    rotF(0.10f, -0.24f), rotR(0.10f, -0.24f), chestZ + 0.38f,
                    0.020f, 0.018f,
                    colSteel, ao = 1.03f, depthBias = 0.014f, sides = 10,
                    material = PartMaterial.EXPOSED_STEEL,
                )
                emitChamferedOrientedBox(
                    rotF(0.12f, -0.24f), rotR(0.12f, -0.24f), chestZ + 0.38f,
                    0.028f, 0.072f, 0.030f, 0.022f, 0.064f,
                    colOpticAmber, 1.08f, edgeSubtle, 0.018f, emissive = true,
                )
            }
            CosmeticSilhouette.ARTILLERY_FRAME -> {
                emitChamferedOrientedBox(
                    rotF(-0.04f, -0.28f), rotR(-0.04f, -0.28f), chestZ + 0.24f,
                    0.088f, 0.056f, 0.064f, 0.076f, 0.048f,
                    colCharcoalPanel, 0.99f, edgeSubtle, 0.015f,
                    material = PartMaterial.COMPOSITE_STRUCTURAL,
                )
                emitCylinderSegmented(
                    rotF(-0.18f, -0.28f), rotR(-0.18f, -0.28f), chestZ + 0.26f,
                    rotF(0.38f, -0.28f), rotR(0.38f, -0.28f), chestZ + 0.30f,
                    0.028f, 0.020f,
                    colSteelBright, ao = 1.05f, depthBias = 0.016f, sides = 10,
                    material = PartMaterial.EXPOSED_STEEL,
                )
                emitCylinderSegmented(
                    rotF(0.36f, -0.28f), rotR(0.36f, -0.28f), chestZ + 0.30f,
                    rotF(0.42f, -0.28f), rotR(0.42f, -0.28f), chestZ + 0.30f,
                    0.026f, 0.018f,
                    colOpticAmber, ao = 1.08f, depthBias = 0.018f, sides = 10, collarBevel = false,
                    material = PartMaterial.EMISSIVE_CORE,
                )
                emitChamferedOrientedBox(
                    packBackF - 0.06f, chestR, jPelvis.z + 0.08f,
                    0.052f, 0.220f, 0.054f, 0.036f, 0.190f,
                    colMechYellow, 1.01f, edgeSubtle, 0.014f,
                    material = PartMaterial.PAINTED_METAL,
                )
            }
            CosmeticSilhouette.SCARAB_SHELL -> {
                emitBeveledDome(
                    packBackF + 0.08f, chestR, packTopZ - 0.34f,
                    packBackF + 0.12f, chestR, packTopZ + 0.22f,
                    0.18f, 0.26f,
                    colMechYellow, ao = 1.02f, depthBias = 0.014f, sides = 12,
                    material = PartMaterial.PAINTED_METAL,
                )
                for (side in -1..1 step 2) {
                    emitSteppedArmorPlate(
                        rotF(-0.08f, side * 0.31f), rotR(-0.08f, side * 0.31f), chestZ + 0.04f,
                        0.11f, 0.030f, 0.12f,
                        plateColor = colCharcoalPanel, ao = 0.99f, depthBias = 0.014f,
                        plateMat = PartMaterial.COMPOSITE_STRUCTURAL,
                    )
                }
            }
            CosmeticSilhouette.VANGUARD_CROWN -> {
                emitChamferedBox(
                    hf - 0.05f, hf + 0.14f, hr - 0.024f, hr + 0.024f, hz + 0.09f, hz + 0.24f,
                    hf - 0.12f, hf + 0.08f, hr - 0.014f, hr + 0.014f,
                    colMechYellowHi, 1.05f, edgeSubtle, 0.016f,
                    material = PartMaterial.PAINTED_METAL,
                )
                emitChamferedOrientedBox(
                    hf + 0.11f, hr, hz + 0.19f,
                    0.018f, 0.016f, 0.036f, 0.014f, 0.012f,
                    colOpticAmber, 1.08f, edgeNone, 0.018f, emissive = true,
                )
                for (side in -1..1 step 2) {
                    emitCylinderSegmented(
                        packBackF + 0.04f, chestR + side * 0.16f, packTopZ,
                        packBackF - 0.08f, chestR + side * 0.24f, packTopZ + 0.34f,
                        0.014f, 0.008f,
                        colSteelBright, ao = 1.05f, depthBias = 0.014f, sides = 8,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
            }
        }

        // --- B. DISTINCT PANEL LAYOUTS & TRIM ---
        when (design.panelLayout) {
            CosmeticPanelLayout.STANDARD_UTILITY -> Unit
            CosmeticPanelLayout.CHEVRON_REACTIVE -> {
                for (side in -1..1 step 2) {
                    emitSteppedArmorPlate(
                        rotF(0.245f, side * 0.10f), rotR(0.245f, side * 0.10f), chestZ + 0.08f,
                        0.014f, 0.052f, 0.022f,
                        plateColor = colMechYellowHi, ao = 1.05f, depthBias = 0.018f,
                    )
                    emitSteppedArmorPlate(
                        rotF(0.245f, side * 0.10f), rotR(0.245f, side * 0.10f), chestZ + 0.02f,
                        0.014f, 0.058f, 0.022f,
                        plateColor = colCharcoalPanel, ao = 0.99f, depthBias = 0.018f,
                        plateMat = PartMaterial.COMPOSITE_STRUCTURAL,
                    )
                }
            }
            CosmeticPanelLayout.SLATTED_HEAVY -> {
                for (row in -1..1) {
                    emitChamferedOrientedBox(
                        rotF(0.246f, 0f), rotR(0.246f, 0f), chestZ + 0.01f + row * 0.046f,
                        0.014f, 0.150f, 0.012f, 0.012f, 0.140f,
                        colSteelDark, 1.00f, edgeSubtle, 0.018f,
                        material = PartMaterial.EXPOSED_STEEL,
                    )
                }
            }
            CosmeticPanelLayout.AERO_STREAMLINE -> {
                for (side in -1..1 step 2) {
                    emitChamferedOrientedBox(
                        rotF(0.18f, side * 0.19f), rotR(0.18f, side * 0.19f), chestZ + 0.05f,
                        0.052f, 0.016f, 0.058f, 0.040f, 0.012f,
                        colOpticAmber, 1.06f, edgeNone, 0.018f, emissive = true,
                    )
                }
            }
            CosmeticPanelLayout.HEX_MODULAR -> {
                emitCylinderSegmented(
                    rotF(0.232f, 0f), rotR(0.232f, 0f), chestZ + 0.02f,
                    rotF(0.260f, 0f), rotR(0.260f, 0f), chestZ + 0.02f,
                    0.056f, 0.046f,
                    colSteelBright, ao = 1.04f, depthBias = 0.018f, sides = 8, collarBevel = false,
                    capStart = false, capEnd = true, material = PartMaterial.EXPOSED_STEEL,
                )
                emitCylinderSegmented(
                    rotF(0.256f, 0f), rotR(0.256f, 0f), chestZ + 0.02f,
                    rotF(0.268f, 0f), rotR(0.268f, 0f), chestZ + 0.02f,
                    0.028f, 0.026f,
                    colOpticAmber, ao = 1.08f, depthBias = 0.019f, sides = 10, collarBevel = false,
                    capStart = false, capEnd = true, material = PartMaterial.EMISSIVE_CORE,
                )
            }
            CosmeticPanelLayout.CAGED_EXPEDITION -> {
                for (side in -1..1 step 2) {
                    emitCylinderSegmented(
                        rotF(0.22f, side * 0.16f), rotR(0.22f, side * 0.16f), chestZ - 0.08f,
                        rotF(0.24f, side * 0.16f), rotR(0.24f, side * 0.16f), chestZ + 0.16f,
                        0.015f, 0.015f,
                        colMechYellowHi, ao = 1.05f, depthBias = 0.018f, sides = 10, collarBevel = false,
                        material = PartMaterial.PAINTED_METAL,
                    )
                }
                emitCylinderSegmented(
                    rotF(0.24f, -0.17f), rotR(0.24f, -0.17f), chestZ + 0.15f,
                    rotF(0.24f, 0.17f), rotR(0.24f, 0.17f), chestZ + 0.15f,
                    0.015f, 0.015f,
                    colSteelBright, ao = 1.05f, depthBias = 0.019f, sides = 10, collarBevel = false,
                    material = PartMaterial.EXPOSED_STEEL,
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
