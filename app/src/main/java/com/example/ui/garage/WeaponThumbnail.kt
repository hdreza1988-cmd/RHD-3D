package com.example.ui.garage

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.game.weapon.MechWeaponModel
import com.example.game.weapon.WeaponFeedStyle
import com.example.game.weapon.WeaponMuzzleStyle
import com.example.game.weapon.WeaponOpticStyle
import com.example.game.weapon.WeaponSilhouetteStyle
import com.example.game.weapon.WeaponStockStyle

/**
 * Procedural vector thumbnail depicting every [MechWeaponModel] using its exact
 * [com.example.game.weapon.WeaponShapeSpec] (10 silhouettes, 5 stocks, 6 feed mechanisms,
 * 5 optics, 6 muzzles, real barrel count & proportions) and unique color scheme.
 */
@Composable
fun WeaponThumbnail(
    weapon: MechWeaponModel,
    modifier: Modifier = Modifier,
) {
    val p = weapon.palette
    val sh = weapon.shape
    val primary = Color(p.primary)
    val secondary = Color(p.secondary)
    val metal = Color(p.metal)
    val accent = Color(p.accent)
    val glow = Color(p.projectileGlow)
    val core = Color(p.projectileCore)

    Canvas(
        modifier = modifier.semantics {
            contentDescription = "${weapon.code} ${weapon.name} (${weapon.archetype.displayName}, ${weapon.trait.shortLabel})"
        },
    ) {
        val w = size.width
        val h = size.height
        if (w <= 0f || h <= 0f) return@Canvas

        val outline = Color(0xFF0E1217)
        val strokeW = (h * 0.026f).coerceAtLeast(1f)

        // Subtle industrial glow backdrop tied to the gun's projectile glow color
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(glow.copy(alpha = 0.24f), Color.Transparent),
                center = Offset(w * 0.62f, h * 0.48f),
                radius = w * 0.50f,
            ),
            radius = w * 0.50f,
            center = Offset(w * 0.62f, h * 0.48f),
        )

        val midY = h * 0.49f
        val thick = sh.chassisThicknessScale.coerceIn(0.76f, 1.34f)
        val bodyH = h * (0.20f * thick).coerceIn(0.15f, 0.29f)
        val bodyTop = midY - bodyH * 0.5f

        // 1. Stock (5 distinct styles)
        val stockEnd = w * 0.22f
        when (sh.stock) {
            WeaponStockStyle.SKELETON -> {
                drawLine(metal, Offset(w * 0.05f, midY - bodyH * 0.34f), Offset(stockEnd, bodyTop + bodyH * 0.2f), strokeWidth = (h * 0.048f).coerceAtLeast(1.4f))
                drawLine(secondary, Offset(w * 0.07f, midY + bodyH * 0.38f), Offset(stockEnd, bodyTop + bodyH * 0.85f), strokeWidth = (h * 0.042f).coerceAtLeast(1.2f))
                drawLine(secondary, Offset(w * 0.06f, midY - bodyH * 0.42f), Offset(w * 0.07f, midY + bodyH * 0.45f), strokeWidth = (h * 0.055f).coerceAtLeast(1.5f))
            }
            WeaponStockStyle.HEAVY_PAD -> {
                val sPath = Path().apply {
                    moveTo(w * 0.04f, midY - bodyH * 0.46f)
                    lineTo(stockEnd, bodyTop)
                    lineTo(stockEnd, bodyTop + bodyH * 0.96f)
                    lineTo(w * 0.05f, midY + bodyH * 0.62f)
                    close()
                }
                drawPath(sPath, secondary)
                drawPath(sPath, outline, style = Stroke(width = strokeW))
                drawRect(accent, Offset(w * 0.04f, midY - bodyH * 0.42f), Size(w * 0.025f, bodyH * 0.95f))
            }
            WeaponStockStyle.FOLDED_COMPACT -> {
                drawRoundRect(metal, Offset(w * 0.12f, midY - bodyH * 0.32f), Size(w * 0.11f, bodyH * 0.64f), CornerRadius(h * 0.03f))
                drawRoundRect(outline, Offset(w * 0.12f, midY - bodyH * 0.32f), Size(w * 0.11f, bodyH * 0.64f), CornerRadius(h * 0.03f), style = Stroke(width = strokeW))
            }
            WeaponStockStyle.FINNED_TAIL -> {
                val fPath = Path().apply {
                    moveTo(w * 0.03f, midY - bodyH * 0.72f)
                    lineTo(stockEnd, bodyTop)
                    lineTo(stockEnd, bodyTop + bodyH * 0.88f)
                    lineTo(w * 0.07f, midY + bodyH * 0.44f)
                    close()
                }
                drawPath(fPath, primary)
                drawPath(fPath, outline, style = Stroke(width = strokeW))
                drawLine(accent, Offset(w * 0.04f, midY - bodyH * 0.66f), Offset(w * 0.16f, bodyTop - h * 0.01f), strokeWidth = (h * 0.032f).coerceAtLeast(1.2f))
            }
            WeaponStockStyle.COUNTERWEIGHT -> {
                val cPath = Path().apply {
                    moveTo(w * 0.03f, midY - bodyH * 0.56f)
                    lineTo(stockEnd, bodyTop - h * 0.02f)
                    lineTo(stockEnd, bodyTop + bodyH * 1.05f)
                    lineTo(w * 0.04f, midY + bodyH * 0.72f)
                    close()
                }
                drawPath(cPath, secondary)
                drawRect(metal, Offset(w * 0.055f, midY - bodyH * 0.25f), Size(w * 0.09f, bodyH * 0.50f))
                drawPath(cPath, outline, style = Stroke(width = strokeW))
            }
        }

        // 2. Pistol grip
        val gripPath = Path().apply {
            moveTo(w * 0.24f, bodyTop + bodyH * 0.85f)
            lineTo(w * 0.32f, bodyTop + bodyH * 0.85f)
            lineTo(w * 0.28f, h * 0.83f)
            lineTo(w * 0.20f, h * 0.81f)
            close()
        }
        drawPath(gripPath, secondary)

        // 3. Receiver hull & bullpup offset
        val isBullpup = sh.silhouette == WeaponSilhouetteStyle.BULLPUP_CARBINE
        val recX = if (isBullpup) w * 0.16f else w * 0.21f
        val recW = w * when (sh.silhouette) {
            WeaponSilhouetteStyle.DRUM_SWEEPER -> 0.31f
            WeaponSilhouetteStyle.LONG_RIFLE -> 0.32f
            WeaponSilhouetteStyle.HEAVY_CANNON -> 0.41f
            WeaponSilhouetteStyle.BULLPUP_CARBINE -> 0.38f
            else -> 0.35f
        }

        // 4. Feed / Loading Mechanism (6 distinct styles)
        val feedX = if (isBullpup) w * 0.22f else w * 0.42f
        when (sh.feed) {
            WeaponFeedStyle.BOX_MAG -> {
                drawRoundRect(secondary, Offset(feedX - w * 0.045f, bodyTop + bodyH * 0.86f), Size(w * 0.09f, h * 0.26f), CornerRadius(h * 0.025f))
                drawRect(accent, Offset(feedX - w * 0.036f, bodyTop + bodyH * 0.86f + h * 0.20f), Size(w * 0.072f, h * 0.045f))
            }
            WeaponFeedStyle.CURVED_MAG -> {
                val cm = Path().apply {
                    moveTo(feedX - w * 0.04f, bodyTop + bodyH * 0.86f)
                    lineTo(feedX + w * 0.04f, bodyTop + bodyH * 0.86f)
                    lineTo(feedX + w * 0.085f, h * 0.89f)
                    lineTo(feedX + w * 0.005f, h * 0.89f)
                    close()
                }
                drawPath(cm, secondary)
                drawLine(accent, Offset(feedX + w * 0.01f, h * 0.86f), Offset(feedX + w * 0.08f, h * 0.86f), strokeWidth = (h * 0.032f).coerceAtLeast(1.2f))
            }
            WeaponFeedStyle.DRUM_MAG -> {
                val c = Offset(feedX, bodyTop + bodyH + h * 0.11f)
                val r = h * 0.155f
                drawCircle(secondary, r, c)
                drawCircle(accent, r * 0.44f, c)
                drawCircle(outline, r, c, style = Stroke(width = strokeW))
            }
            WeaponFeedStyle.BELT_BOX -> {
                drawRoundRect(secondary, Offset(feedX - w * 0.06f, bodyTop + bodyH * 0.84f), Size(w * 0.125f, h * 0.23f), CornerRadius(h * 0.02f))
                for (k in 0..2) {
                    drawRect(accent, Offset(feedX - w * 0.042f + k * w * 0.032f, bodyTop + bodyH * 0.88f), Size(w * 0.018f, h * 0.14f))
                }
            }
            WeaponFeedStyle.POWER_CELL -> {
                drawRoundRect(secondary, Offset(feedX - w * 0.065f, bodyTop + bodyH * 0.86f), Size(w * 0.13f, h * 0.19f), CornerRadius(h * 0.04f))
                drawRoundRect(glow, Offset(feedX - w * 0.045f, bodyTop + bodyH * 0.94f), Size(w * 0.09f, h * 0.11f), CornerRadius(h * 0.03f))
                drawCircle(core, h * 0.04f, Offset(feedX, bodyTop + bodyH + h * 0.06f))
            }
            WeaponFeedStyle.TOP_STRIP -> {
                drawRoundRect(secondary, Offset(feedX - w * 0.055f, bodyTop - h * 0.15f), Size(w * 0.11f, h * 0.16f), CornerRadius(h * 0.02f))
                drawRect(accent, Offset(feedX - w * 0.042f, bodyTop - h * 0.13f), Size(w * 0.084f, h * 0.05f))
            }
        }

        // 5. Optic / Sight (5 distinct styles)
        val optX = if (sh.feed == WeaponFeedStyle.TOP_STRIP) w * 0.23f else w * 0.27f
        val optBaseY = bodyTop - h * 0.01f
        when (sh.optic) {
            WeaponOpticStyle.IRON_SIGHT -> {
                drawRect(metal, Offset(optX + w * 0.02f, optBaseY - h * 0.08f), Size(w * 0.035f, h * 0.08f))
            }
            WeaponOpticStyle.HOLO_DOT -> {
                drawRoundRect(secondary, Offset(optX, optBaseY - h * 0.13f), Size(w * 0.13f, h * 0.12f), CornerRadius(h * 0.02f))
                drawRect(accent, Offset(optX + w * 0.105f, optBaseY - h * 0.11f), Size(w * 0.028f, h * 0.075f))
            }
            WeaponOpticStyle.LONG_SCOPE -> {
                drawLine(secondary, Offset(optX - w * 0.04f, optBaseY - h * 0.11f), Offset(optX + w * 0.25f, optBaseY - h * 0.11f), strokeWidth = (h * 0.105f).coerceAtLeast(2.4f), cap = StrokeCap.Round)
                drawRect(metal, Offset(optX + w * 0.02f, optBaseY - h * 0.08f), Size(w * 0.03f, h * 0.08f))
                drawRect(metal, Offset(optX + w * 0.14f, optBaseY - h * 0.08f), Size(w * 0.03f, h * 0.08f))
                drawCircle(glow, h * 0.042f, Offset(optX + w * 0.25f, optBaseY - h * 0.11f))
            }
            WeaponOpticStyle.THERMAL_BLOCK -> {
                drawRoundRect(secondary, Offset(optX, optBaseY - h * 0.18f), Size(w * 0.16f, h * 0.17f), CornerRadius(h * 0.03f))
                drawRect(accent, Offset(optX + w * 0.125f, optBaseY - h * 0.14f), Size(w * 0.035f, h * 0.10f))
            }
            WeaponOpticStyle.DUAL_RANGE -> {
                drawRoundRect(secondary, Offset(optX, optBaseY - h * 0.15f), Size(w * 0.15f, h * 0.13f), CornerRadius(h * 0.025f))
                drawCircle(accent, h * 0.032f, Offset(optX + w * 0.12f, optBaseY - h * 0.085f))
                drawCircle(glow, h * 0.028f, Offset(optX + w * 0.06f, optBaseY - h * 0.10f))
            }
        }

        // 6. Main Receiver Body
        drawRoundRect(secondary, Offset(recX, bodyTop), Size(recW, bodyH), CornerRadius(h * 0.035f))
        drawRoundRect(primary, Offset(recX + w * 0.02f, bodyTop + bodyH * 0.12f), Size(recW - w * 0.04f, bodyH * 0.56f), CornerRadius(h * 0.025f))
        drawRoundRect(outline, Offset(recX, bodyTop), Size(recW, bodyH), CornerRadius(h * 0.035f), style = Stroke(width = strokeW))

        // 7. Barrel Assembly across 10 Silhouettes + real barrelCount & barrelLengthScale
        val barrelStartX = recX + recW - w * 0.015f
        val lenFactor = sh.barrelLengthScale.coerceIn(0.74f, 1.48f)
        val barrelEndX = (barrelStartX + w * 0.30f * lenFactor).coerceIn(w * 0.72f, w * 0.90f)
        val bCount = sh.barrelCount.coerceIn(1, 6)

        when (sh.silhouette) {
            WeaponSilhouetteStyle.ROTARY_GATLING -> {
                val rows = minOf(bCount, 4)
                val span = h * 0.16f
                for (i in 0 until rows) {
                    val t = if (rows == 1) 0f else (i.toFloat() / (rows - 1).toFloat()) - 0.5f
                    val by = midY + t * span
                    drawLine(metal, Offset(barrelStartX, by), Offset(barrelEndX, by), strokeWidth = (h * 0.038f).coerceAtLeast(1.4f), cap = StrokeCap.Butt)
                }
                drawRect(secondary, Offset(barrelStartX + (barrelEndX - barrelStartX) * 0.55f, midY - h * 0.11f), Size(w * 0.045f, h * 0.22f))
                drawRect(accent, Offset(barrelEndX - w * 0.04f, midY - h * 0.10f), Size(w * 0.04f, h * 0.20f))
            }
            WeaponSilhouetteStyle.BULLPUP_CARBINE -> {
                drawLine(metal, Offset(barrelStartX - w * 0.02f, midY), Offset(barrelEndX, midY), strokeWidth = (h * 0.10f).coerceAtLeast(2.8f))
                drawLine(accent, Offset(barrelStartX, midY - h * 0.045f), Offset(barrelEndX - w * 0.05f, midY - h * 0.045f), strokeWidth = (h * 0.025f).coerceAtLeast(1.1f))
            }
            WeaponSilhouetteStyle.LONG_RIFLE -> {
                drawLine(metal, Offset(barrelStartX - w * 0.02f, midY), Offset(barrelEndX, midY), strokeWidth = (h * 0.068f).coerceAtLeast(2.2f))
                drawLine(primary, Offset(barrelStartX, midY - h * 0.06f), Offset(barrelEndX - w * 0.09f, midY - h * 0.06f), strokeWidth = (h * 0.036f).coerceAtLeast(1.3f))
                drawLine(accent, Offset(barrelStartX, midY + h * 0.045f), Offset(barrelEndX - w * 0.12f, midY + h * 0.045f), strokeWidth = (h * 0.020f).coerceAtLeast(1f))
            }
            WeaponSilhouetteStyle.HEAVY_CANNON -> {
                drawRoundRect(primary, Offset(barrelStartX - w * 0.03f, midY - bodyH * 0.44f), Size((barrelEndX - barrelStartX) + w * 0.01f, bodyH * 0.88f), CornerRadius(h * 0.03f))
                for (k in 0..1) {
                    val vx = barrelStartX + w * (0.04f + k * 0.08f)
                    drawRect(secondary, Offset(vx, midY - bodyH * 0.22f), Size(w * 0.04f, bodyH * 0.44f))
                }
                drawLine(metal, Offset(barrelEndX - w * 0.06f, midY), Offset(barrelEndX + w * 0.02f, midY), strokeWidth = (h * 0.12f).coerceAtLeast(3f))
            }
            WeaponSilhouetteStyle.TWIN_PARALLEL -> {
                val sep = h * 0.075f
                for (s in -1..1 step 2) {
                    drawLine(metal, Offset(barrelStartX, midY + s * sep), Offset(barrelEndX, midY + s * sep), strokeWidth = (h * 0.058f).coerceAtLeast(2f))
                }
                drawLine(accent, Offset(barrelStartX + w * 0.02f, midY), Offset(barrelEndX - w * 0.04f, midY), strokeWidth = (h * 0.032f).coerceAtLeast(1.3f))
            }
            WeaponSilhouetteStyle.PRISM_EMITTER -> {
                val topJaw = Path().apply {
                    moveTo(barrelStartX - w * 0.02f, midY - h * 0.09f)
                    lineTo(barrelEndX, midY - h * 0.035f)
                    lineTo(barrelEndX - w * 0.04f, midY - h * 0.01f)
                    lineTo(barrelStartX, midY - h * 0.04f)
                    close()
                }
                val botJaw = Path().apply {
                    moveTo(barrelStartX - w * 0.02f, midY + h * 0.09f)
                    lineTo(barrelEndX, midY + h * 0.035f)
                    lineTo(barrelEndX - w * 0.04f, midY + h * 0.01f)
                    lineTo(barrelStartX, midY + h * 0.04f)
                    close()
                }
                drawPath(topJaw, primary)
                drawPath(botJaw, primary)
                drawLine(glow, Offset(barrelStartX, midY), Offset(barrelEndX, midY), strokeWidth = (h * 0.062f).coerceAtLeast(2f))
                drawLine(core, Offset(barrelStartX + w * 0.02f, midY), Offset(barrelEndX, midY), strokeWidth = (h * 0.026f).coerceAtLeast(1f))
            }
            WeaponSilhouetteStyle.COIL_ACCELERATOR -> {
                drawLine(metal, Offset(barrelStartX - w * 0.02f, midY - h * 0.082f), Offset(barrelEndX, midY - h * 0.055f), strokeWidth = (h * 0.046f).coerceAtLeast(1.8f))
                drawLine(metal, Offset(barrelStartX - w * 0.02f, midY + h * 0.082f), Offset(barrelEndX, midY + h * 0.055f), strokeWidth = (h * 0.046f).coerceAtLeast(1.8f))
                drawLine(glow, Offset(barrelStartX, midY), Offset(barrelEndX, midY), strokeWidth = (h * 0.046f).coerceAtLeast(1.8f))
                for (k in 0..1) {
                    val fx = barrelStartX + (barrelEndX - barrelStartX) * (0.35f + k * 0.35f)
                    drawRect(primary, Offset(fx, midY - h * 0.13f), Size(w * 0.038f, h * 0.26f))
                }
            }
            WeaponSilhouetteStyle.TRENCH_BLASTER -> {
                val cone = Path().apply {
                    moveTo(barrelStartX - w * 0.02f, midY - h * 0.09f)
                    lineTo(barrelEndX, midY - h * 0.15f)
                    lineTo(barrelEndX, midY + h * 0.15f)
                    lineTo(barrelStartX - w * 0.02f, midY + h * 0.09f)
                    close()
                }
                drawPath(cone, metal)
                drawRect(primary, Offset(barrelStartX + w * 0.02f, midY + h * 0.08f), Size(w * 0.14f, h * 0.08f))
            }
            WeaponSilhouetteStyle.DRUM_SWEEPER -> {
                drawLine(metal, Offset(barrelStartX - w * 0.02f, midY), Offset(barrelEndX, midY), strokeWidth = (h * 0.115f).coerceAtLeast(3f))
                drawRect(accent, Offset(barrelStartX + w * 0.04f, midY - h * 0.085f), Size(w * 0.04f, h * 0.17f))
            }
            WeaponSilhouetteStyle.PROTOTYPE_SPINE -> {
                val cc = Offset(barrelStartX + w * 0.05f, midY)
                drawCircle(glow.copy(alpha = 0.52f), h * 0.18f, cc)
                drawCircle(accent, h * 0.13f, cc)
                drawCircle(core, h * 0.068f, cc)
                drawLine(metal, Offset(barrelStartX + w * 0.06f, midY - h * 0.09f), Offset(barrelEndX, midY - h * 0.045f), strokeWidth = (h * 0.042f).coerceAtLeast(1.6f))
                drawLine(metal, Offset(barrelStartX + w * 0.06f, midY + h * 0.09f), Offset(barrelEndX, midY + h * 0.045f), strokeWidth = (h * 0.042f).coerceAtLeast(1.6f))
                drawLine(core, Offset(barrelStartX + w * 0.10f, midY), Offset(barrelEndX, midY), strokeWidth = (h * 0.036f).coerceAtLeast(1.3f))
            }
        }

        // 8. Muzzle Attachment (6 distinct styles)
        val mEndX = (barrelEndX + w * 0.06f).coerceAtMost(w * 0.96f)
        when (sh.muzzle) {
            WeaponMuzzleStyle.FLASH_HIDER -> {
                drawRect(secondary, Offset(barrelEndX - w * 0.01f, midY - h * 0.08f), Size(mEndX - barrelEndX + w * 0.02f, h * 0.16f))
            }
            WeaponMuzzleStyle.COMPENSATOR_FLAT -> {
                drawRect(secondary, Offset(barrelEndX - w * 0.01f, midY - h * 0.11f), Size(w * 0.06f, h * 0.22f))
                drawRect(accent, Offset(barrelEndX + w * 0.01f, midY - h * 0.06f), Size(w * 0.02f, h * 0.12f))
            }
            WeaponMuzzleStyle.SUPPRESSOR_LONG -> {
                drawRoundRect(secondary, Offset(barrelEndX - w * 0.04f, midY - h * 0.075f), Size(w * 0.12f, h * 0.15f), CornerRadius(h * 0.03f))
            }
            WeaponMuzzleStyle.FLARED_CHOKE -> {
                val choke = Path().apply {
                    moveTo(barrelEndX - w * 0.01f, midY - h * 0.09f)
                    lineTo(mEndX, midY - h * 0.19f)
                    lineTo(mEndX, midY + h * 0.19f)
                    lineTo(barrelEndX - w * 0.01f, midY + h * 0.09f)
                    close()
                }
                drawPath(choke, secondary)
                drawRect(accent, Offset(mEndX - w * 0.015f, midY - h * 0.14f), Size(w * 0.018f, h * 0.28f))
            }
            WeaponMuzzleStyle.FOCUS_LENS -> {
                drawCircle(glow.copy(alpha = 0.85f), h * 0.085f, Offset(mEndX - w * 0.01f, midY))
                drawCircle(core, h * 0.045f, Offset(mEndX - w * 0.01f, midY))
            }
            WeaponMuzzleStyle.FORKED_PRONG -> {
                drawLine(metal, Offset(barrelEndX, midY - h * 0.065f), Offset(mEndX + w * 0.01f, midY - h * 0.10f), strokeWidth = (h * 0.035f).coerceAtLeast(1.3f))
                drawLine(metal, Offset(barrelEndX, midY + h * 0.065f), Offset(mEndX + w * 0.01f, midY + h * 0.10f), strokeWidth = (h * 0.035f).coerceAtLeast(1.3f))
            }
        }

        // Subtle muzzle glint indicating spread/pellet signature
        val tipX = w * 0.96f
        if (weapon.pelletsPerShot >= 3) {
            drawCircle(glow.copy(alpha = 0.82f), radius = h * 0.030f, center = Offset(tipX, midY - h * 0.10f))
            drawCircle(core, radius = h * 0.030f, center = Offset(tipX, midY))
            drawCircle(glow.copy(alpha = 0.82f), radius = h * 0.030f, center = Offset(tipX, midY + h * 0.10f))
        } else {
            drawCircle(glow.copy(alpha = 0.70f), radius = h * 0.036f, center = Offset(tipX, midY))
            drawCircle(core, radius = h * 0.018f, center = Offset(tipX, midY))
        }
    }
}
