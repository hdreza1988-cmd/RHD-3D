package com.example.ui.garage

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.game.equipment.EquipmentInstance
import com.example.game.equipment.EquipmentSlot
import com.example.game.equipment.VisualShapeArchetype
import com.example.ui.theme.CharcoalBase
import com.example.ui.theme.IndustrialCyan
import com.example.ui.theme.SlateObsidian

/**
 * Crisp 1-2 word model label for compact equipment browser cards so every card stays readable
 * across small and large landscape viewports without truncation or overlap.
 */
fun shortEquipmentModelName(item: EquipmentInstance): String = when (item.visualVariant.id) {
    // Helmet
    "helm_vanguard_rollcage" -> "Roll-Cage"
    "helm_aegis_bulwark" -> "Siege Brow"
    "helm_phantom_recon" -> "Recon Wedge"
    "helm_sentinel_halo" -> "Halo Dome"
    // Core
    "core_vanguard_hull" -> "Exo-Hull"
    "core_aegis_citadel" -> "Citadel"
    "core_phantom_frame" -> "Aero-Frame"
    "core_sentinel_reactor" -> "Gyro-Core"
    // Arms
    "arms_vanguard_rig" -> "Utility Rig"
    "arms_aegis_bastion" -> "Bastion"
    "arms_phantom_strikers" -> "Strikers"
    "arms_sentinel_gyro" -> "Stabilizer"
    // Legs
    "legs_vanguard_strider" -> "Strider"
    "legs_aegis_pillars" -> "Pillars"
    "legs_phantom_actuators" -> "Sprint Strut"
    "legs_sentinel_gyro" -> "Gyro Legs"
    // Feet
    "feet_vanguard_stompers" -> "Stompers"
    "feet_aegis_anchors" -> "Anchors"
    "feet_phantom_talons" -> "Talon Skids"
    "feet_sentinel_tripads" -> "Tri-Pads"
    else -> item.visualVariant.displayName.substringAfterLast(' ')
}

/**
 * Procedural vector thumbnail depicting the actual distinct silhouette geometry for each of the
 * 20 modular equipment variants (5 slots x 4 shape archetypes). Instant rendering with zero
 * bitmap overhead and razor-sharp fidelity at every DPI.
 */
@Composable
fun EquipmentVariantThumbnail(
    slot: EquipmentSlot,
    archetype: VisualShapeArchetype,
    primaryColor: Color,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val strokeW = (w * 0.032f).coerceAtLeast(0.8f)
        val outline = SlateObsidian.copy(alpha = 0.54f)
        val fillDark = primaryColor.copy(alpha = 0.42f)
        val fillSolid = primaryColor.copy(alpha = 0.92f)
        val visorCol = if (archetype == VisualShapeArchetype.PHANTOM_RECON) IndustrialCyan else accentColor

        when (slot) {
            EquipmentSlot.HELMET -> drawHelmetGeometry(w, h, strokeW, archetype, fillSolid, fillDark, accentColor, visorCol, outline)
            EquipmentSlot.CORE -> drawCoreGeometry(w, h, strokeW, archetype, fillSolid, fillDark, accentColor, visorCol, outline)
            EquipmentSlot.ARMS -> drawArmsGeometry(w, h, strokeW, archetype, fillSolid, fillDark, accentColor, visorCol, outline)
            EquipmentSlot.LEGS -> drawLegsGeometry(w, h, strokeW, archetype, fillSolid, fillDark, accentColor, visorCol, outline)
            EquipmentSlot.FEET -> drawFeetGeometry(w, h, strokeW, archetype, fillSolid, fillDark, accentColor, visorCol, outline)
        }
    }
}

private fun DrawScope.drawPoly(path: Path, fill: Color, stroke: Color, strokeW: Float) {
    drawPath(path = path, color = fill)
    // Subtle top-left bevel specular rim + restrained seam stroke
    drawPath(
        path = path,
        color = Color.White.copy(alpha = 0.16f),
        style = Stroke(width = (strokeW * 1.15f).coerceAtLeast(0.9f), cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
    drawPath(
        path = path,
        color = stroke,
        style = Stroke(width = strokeW, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}

private fun DrawScope.drawHelmetGeometry(
    w: Float, h: Float, sw: Float, arch: VisualShapeArchetype,
    fill: Color, dark: Color, accent: Color, visor: Color, outline: Color,
) {
    when (arch) {
        VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
            // Sloped turret hood + steel roll-cage arch + comms mast
            drawLine(accent, Offset(w * 0.72f, h * 0.30f), Offset(w * 0.72f, h * 0.08f), sw * 0.9f, StrokeCap.Round)
            drawCircle(accent, w * 0.045f, Offset(w * 0.72f, h * 0.08f))
            val body = Path().apply {
                moveTo(w * 0.24f, h * 0.30f); lineTo(w * 0.76f, h * 0.30f)
                lineTo(w * 0.80f, h * 0.70f); lineTo(w * 0.62f, h * 0.84f)
                lineTo(w * 0.38f, h * 0.84f); lineTo(w * 0.20f, h * 0.70f); close()
            }
            drawPoly(body, fill, outline, sw)
            // Roll-cage arch bars
            val cage = Path().apply {
                moveTo(w * 0.16f, h * 0.62f); lineTo(w * 0.24f, h * 0.20f)
                lineTo(w * 0.76f, h * 0.20f); lineTo(w * 0.84f, h * 0.62f)
            }
            drawPath(cage, Color(0xFFB8C2CC), style = Stroke(sw * 1.15f, cap = StrokeCap.Round, join = StrokeJoin.Round))
            // Wide visor panel
            drawRoundRect(CharcoalBase, Offset(w * 0.29f, h * 0.44f), Size(w * 0.42f, h * 0.18f), CornerRadius(w * 0.04f))
            drawLine(visor, Offset(w * 0.34f, h * 0.53f), Offset(w * 0.66f, h * 0.53f), sw * 1.1f, StrokeCap.Round)
        }
        VisualShapeArchetype.AEGIS_SIEGE -> {
            // Broad overhanging brow slab + cheek bolsters + tri-lens slit
            val brow = Path().apply {
                moveTo(w * 0.10f, h * 0.24f); lineTo(w * 0.90f, h * 0.24f)
                lineTo(w * 0.84f, h * 0.44f); lineTo(w * 0.16f, h * 0.44f); close()
            }
            val lower = Path().apply {
                moveTo(w * 0.16f, h * 0.44f); lineTo(w * 0.84f, h * 0.44f)
                lineTo(w * 0.88f, h * 0.76f); lineTo(w * 0.64f, h * 0.86f)
                lineTo(w * 0.36f, h * 0.86f); lineTo(w * 0.12f, h * 0.76f); close()
            }
            drawPoly(lower, dark, outline, sw)
            drawPoly(brow, fill, outline, sw)
            // Cheek armor blocks
            drawRoundRect(fill, Offset(w * 0.13f, h * 0.52f), Size(w * 0.18f, h * 0.24f), CornerRadius(w * 0.03f))
            drawRoundRect(fill, Offset(w * 0.69f, h * 0.52f), Size(w * 0.18f, h * 0.24f), CornerRadius(w * 0.03f))
            // Tri-lens slit
            for (dx in listOf(0.37f, 0.50f, 0.63f)) {
                drawCircle(visor, w * 0.055f, Offset(w * dx, h * 0.56f))
            }
        }
        VisualShapeArchetype.PHANTOM_RECON -> {
            // Swept wedge nose + wraparound cyan visor + twin rear blades
            val leftFin = Path().apply { moveTo(w * 0.18f, h * 0.34f); lineTo(w * 0.08f, h * 0.08f); lineTo(w * 0.30f, h * 0.26f); close() }
            val rightFin = Path().apply { moveTo(w * 0.82f, h * 0.34f); lineTo(w * 0.92f, h * 0.08f); lineTo(w * 0.70f, h * 0.26f); close() }
            drawPoly(leftFin, accent, outline, sw * 0.8f)
            drawPoly(rightFin, accent, outline, sw * 0.8f)
            val wedge = Path().apply {
                moveTo(w * 0.50f, h * 0.18f); lineTo(w * 0.84f, h * 0.44f)
                lineTo(w * 0.72f, h * 0.74f); lineTo(w * 0.50f, h * 0.88f)
                lineTo(w * 0.28f, h * 0.74f); lineTo(w * 0.16f, h * 0.44f); close()
            }
            drawPoly(wedge, fill, outline, sw)
            val optic = Path().apply {
                moveTo(w * 0.24f, h * 0.48f); lineTo(w * 0.50f, h * 0.60f); lineTo(w * 0.76f, h * 0.48f)
            }
            drawPath(optic, visor, style = Stroke(sw * 1.45f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        VisualShapeArchetype.SENTINEL_GYRO -> {
            // Raised octagonal dome + halo sensor bar + quad telemetry dots
            drawArc(
                color = accent,
                startAngle = 195f,
                sweepAngle = 150f,
                useCenter = false,
                topLeft = Offset(w * 0.10f, h * 0.08f),
                size = Size(w * 0.80f, h * 0.42f),
                style = Stroke(sw * 1.1f, cap = StrokeCap.Round),
            )
            val dome = Path().apply {
                moveTo(w * 0.32f, h * 0.22f); lineTo(w * 0.68f, h * 0.22f)
                lineTo(w * 0.82f, h * 0.42f); lineTo(w * 0.80f, h * 0.70f)
                lineTo(w * 0.62f, h * 0.85f); lineTo(w * 0.38f, h * 0.85f)
                lineTo(w * 0.20f, h * 0.70f); lineTo(w * 0.18f, h * 0.42f); close()
            }
            drawPoly(dome, fill, outline, sw)
            drawRoundRect(CharcoalBase, Offset(w * 0.28f, h * 0.42f), Size(w * 0.44f, h * 0.24f), CornerRadius(w * 0.09f))
            for ((dx, dy) in listOf(0.40f to 0.50f, 0.60f to 0.50f, 0.40f to 0.60f, 0.60f to 0.60f)) {
                drawCircle(visor, w * 0.042f, Offset(w * dx, h * dy))
            }
        }
    }
}

private fun DrawScope.drawCoreGeometry(
    w: Float, h: Float, sw: Float, arch: VisualShapeArchetype,
    fill: Color, dark: Color, accent: Color, visor: Color, outline: Color,
) {
    when (arch) {
        VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
            // Twin exhaust stacks + trapezoidal chest + front louver slats
            drawRoundRect(Color(0xFF94A3B8), Offset(w * 0.22f, h * 0.10f), Size(w * 0.10f, h * 0.24f), CornerRadius(w * 0.03f))
            drawRoundRect(Color(0xFF94A3B8), Offset(w * 0.68f, h * 0.10f), Size(w * 0.10f, h * 0.24f), CornerRadius(w * 0.03f))
            val hull = Path().apply {
                moveTo(w * 0.18f, h * 0.26f); lineTo(w * 0.82f, h * 0.26f)
                lineTo(w * 0.74f, h * 0.78f); lineTo(w * 0.50f, h * 0.88f)
                lineTo(w * 0.26f, h * 0.78f); close()
            }
            drawPoly(hull, fill, outline, sw)
            for (y in listOf(0.40f, 0.52f, 0.64f)) {
                drawLine(CharcoalBase, Offset(w * 0.30f, h * y), Offset(w * 0.70f, h * y), sw * 1.15f, StrokeCap.Round)
            }
            drawCircle(accent, w * 0.055f, Offset(w * 0.50f, h * 0.33f))
        }
        VisualShapeArchetype.AEGIS_SIEGE -> {
            // High collar gorget + thick V-prow bulkhead + vertical ram ribs
            drawRoundRect(dark, Offset(w * 0.16f, h * 0.12f), Size(w * 0.68f, h * 0.20f), CornerRadius(w * 0.05f))
            val prow = Path().apply {
                moveTo(w * 0.10f, h * 0.28f); lineTo(w * 0.90f, h * 0.28f)
                lineTo(w * 0.86f, h * 0.72f); lineTo(w * 0.50f, h * 0.90f)
                lineTo(w * 0.14f, h * 0.72f); close()
            }
            drawPoly(prow, fill, outline, sw)
            for (x in listOf(0.32f, 0.50f, 0.68f)) {
                drawLine(outline, Offset(w * x, h * 0.32f), Offset(w * x, h * 0.76f), sw * 1.1f, StrokeCap.Round)
            }
            drawLine(accent, Offset(w * 0.24f, h * 0.44f), Offset(w * 0.76f, h * 0.44f), sw * 0.95f, StrokeCap.Round)
        }
        VisualShapeArchetype.PHANTOM_RECON -> {
            // Swept jet thrusters + trimmed chevron aero-hull
            val jetL = Path().apply { moveTo(w * 0.20f, h * 0.34f); lineTo(w * 0.08f, h * 0.14f); lineTo(w * 0.34f, h * 0.24f); close() }
            val jetR = Path().apply { moveTo(w * 0.80f, h * 0.34f); lineTo(w * 0.92f, h * 0.14f); lineTo(w * 0.66f, h * 0.24f); close() }
            drawPoly(jetL, dark, outline, sw * 0.8f)
            drawPoly(jetR, dark, outline, sw * 0.8f)
            val hull = Path().apply {
                moveTo(w * 0.18f, h * 0.28f); lineTo(w * 0.50f, h * 0.20f); lineTo(w * 0.82f, h * 0.28f)
                lineTo(w * 0.66f, h * 0.84f); lineTo(w * 0.50f, h * 0.90f); lineTo(w * 0.34f, h * 0.84f); close()
            }
            drawPoly(hull, fill, outline, sw)
            val chev = Path().apply {
                moveTo(w * 0.28f, h * 0.42f); lineTo(w * 0.50f, h * 0.60f); lineTo(w * 0.72f, h * 0.42f)
            }
            drawPath(chev, visor, style = Stroke(sw * 1.3f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
        VisualShapeArchetype.SENTINEL_GYRO -> {
            // Twin side battery pods + hexagonal sternum + glowing gyro ring
            drawRoundRect(dark, Offset(w * 0.08f, h * 0.30f), Size(w * 0.16f, h * 0.42f), CornerRadius(w * 0.05f))
            drawRoundRect(dark, Offset(w * 0.76f, h * 0.30f), Size(w * 0.16f, h * 0.42f), CornerRadius(w * 0.05f))
            val hex = Path().apply {
                moveTo(w * 0.30f, h * 0.20f); lineTo(w * 0.70f, h * 0.20f)
                lineTo(w * 0.82f, h * 0.50f); lineTo(w * 0.70f, h * 0.82f)
                lineTo(w * 0.30f, h * 0.82f); lineTo(w * 0.18f, h * 0.50f); close()
            }
            drawPoly(hex, fill, outline, sw)
            drawCircle(CharcoalBase, w * 0.18f, Offset(w * 0.50f, h * 0.50f))
            drawCircle(visor, w * 0.13f, Offset(w * 0.50f, h * 0.50f), style = Stroke(sw * 1.15f))
            drawCircle(accent, w * 0.06f, Offset(w * 0.50f, h * 0.50f))
        }
    }
}

private fun DrawScope.drawArmsGeometry(
    w: Float, h: Float, sw: Float, arch: VisualShapeArchetype,
    fill: Color, dark: Color, accent: Color, visor: Color, outline: Color,
) {
    when (arch) {
        VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
            // Trapezoid pauldron + piston arm + clamp forearm
            val pad = Path().apply {
                moveTo(w * 0.14f, h * 0.22f); lineTo(w * 0.50f, h * 0.18f)
                lineTo(w * 0.46f, h * 0.48f); lineTo(w * 0.16f, h * 0.48f); close()
            }
            drawPoly(pad, fill, outline, sw)
            drawLine(Color(0xFFB8C2CC), Offset(w * 0.34f, h * 0.48f), Offset(w * 0.46f, h * 0.70f), sw * 1.8f, StrokeCap.Round)
            val guard = Path().apply {
                moveTo(w * 0.42f, h * 0.58f); lineTo(w * 0.86f, h * 0.52f)
                lineTo(w * 0.88f, h * 0.74f); lineTo(w * 0.46f, h * 0.78f); close()
            }
            drawPoly(guard, fill, outline, sw)
            drawCircle(accent, w * 0.06f, Offset(w * 0.44f, h * 0.68f))
        }
        VisualShapeArchetype.AEGIS_SIEGE -> {
            // Towering siege pauldron + massive slab shield forearm
            val pad = Path().apply {
                moveTo(w * 0.10f, h * 0.12f); lineTo(w * 0.54f, h * 0.10f)
                lineTo(w * 0.56f, h * 0.50f); lineTo(w * 0.08f, h * 0.52f); close()
            }
            drawPoly(pad, fill, outline, sw)
            drawRoundRect(dark, Offset(w * 0.18f, h * 0.18f), Size(w * 0.26f, h * 0.14f), CornerRadius(w * 0.03f))
            val shield = Path().apply {
                moveTo(w * 0.42f, h * 0.42f); lineTo(w * 0.90f, h * 0.36f)
                lineTo(w * 0.92f, h * 0.84f); lineTo(w * 0.44f, h * 0.88f); close()
            }
            drawPoly(shield, fill, outline, sw)
            drawLine(accent, Offset(w * 0.52f, h * 0.62f), Offset(w * 0.82f, h * 0.58f), sw * 1.1f, StrokeCap.Round)
        }
        VisualShapeArchetype.PHANTOM_RECON -> {
            // Swept blade shoulder fin + slim dual pistons + sharp talon
            val fin = Path().apply {
                moveTo(w * 0.10f, h * 0.16f); lineTo(w * 0.56f, h * 0.30f)
                lineTo(w * 0.38f, h * 0.46f); lineTo(w * 0.14f, h * 0.40f); close()
            }
            drawPoly(fin, fill, outline, sw)
            drawLine(Color(0xFF94A3B8), Offset(w * 0.32f, h * 0.44f), Offset(w * 0.50f, h * 0.66f), sw * 0.9f, StrokeCap.Round)
            drawLine(Color(0xFF94A3B8), Offset(w * 0.40f, h * 0.40f), Offset(w * 0.58f, h * 0.62f), sw * 0.9f, StrokeCap.Round)
            val blade = Path().apply {
                moveTo(w * 0.46f, h * 0.60f); lineTo(w * 0.92f, h * 0.48f); lineTo(w * 0.60f, h * 0.82f); close()
            }
            drawPoly(blade, fill, outline, sw)
            drawLine(visor, Offset(w * 0.54f, h * 0.62f), Offset(w * 0.82f, h * 0.53f), sw * 0.9f, StrokeCap.Round)
        }
        VisualShapeArchetype.SENTINEL_GYRO -> {
            // Domed shoulder cap + double-ring elbow + diagnostic bracer
            drawCircle(fill, w * 0.21f, Offset(w * 0.29f, h * 0.32f))
            drawCircle(outline, w * 0.21f, Offset(w * 0.29f, h * 0.32f), style = Stroke(sw))
            drawCircle(accent, w * 0.11f, Offset(w * 0.46f, h * 0.56f), style = Stroke(sw * 1.1f))
            drawRoundRect(fill, Offset(w * 0.50f, h * 0.50f), Size(w * 0.40f, h * 0.24f), CornerRadius(w * 0.08f))
            drawRoundRect(outline, Offset(w * 0.50f, h * 0.50f), Size(w * 0.40f, h * 0.24f), CornerRadius(w * 0.08f), style = Stroke(sw))
            drawLine(visor, Offset(w * 0.58f, h * 0.62f), Offset(w * 0.82f, h * 0.62f), sw * 1.1f, StrokeCap.Round)
        }
    }
}

private fun DrawScope.drawLegsGeometry(
    w: Float, h: Float, sw: Float, arch: VisualShapeArchetype,
    fill: Color, dark: Color, accent: Color, visor: Color, outline: Color,
) {
    when (arch) {
        VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
            for (sx in listOf(0f, 0.38f)) {
                val x = w * sx
                val thigh = Path().apply {
                    moveTo(x + w * 0.18f, h * 0.14f); lineTo(x + w * 0.42f, h * 0.14f)
                    lineTo(x + w * 0.40f, h * 0.50f); lineTo(x + w * 0.20f, h * 0.50f); close()
                }
                drawPoly(thigh, fill, outline, sw)
                drawCircle(dark, w * 0.085f, Offset(x + w * 0.30f, h * 0.52f))
                drawCircle(outline, w * 0.085f, Offset(x + w * 0.30f, h * 0.52f), style = Stroke(sw * 0.9f))
                val shin = Path().apply {
                    moveTo(x + w * 0.21f, h * 0.58f); lineTo(x + w * 0.39f, h * 0.58f)
                    lineTo(x + w * 0.43f, h * 0.88f); lineTo(x + w * 0.17f, h * 0.88f); close()
                }
                drawPoly(shin, fill, outline, sw)
            }
        }
        VisualShapeArchetype.AEGIS_SIEGE -> {
            for (sx in listOf(0f, 0.42f)) {
                val x = w * sx
                drawRoundRect(fill, Offset(x + w * 0.10f, h * 0.12f), Size(w * 0.34f, h * 0.38f), CornerRadius(w * 0.05f))
                drawRoundRect(outline, Offset(x + w * 0.10f, h * 0.12f), Size(w * 0.34f, h * 0.38f), CornerRadius(w * 0.05f), style = Stroke(sw))
                val knee = Path().apply {
                    moveTo(x + w * 0.10f, h * 0.46f); lineTo(x + w * 0.44f, h * 0.46f)
                    lineTo(x + w * 0.46f, h * 0.62f); lineTo(x + w * 0.08f, h * 0.62f); close()
                }
                drawPoly(knee, accent, outline, sw * 0.9f)
                drawRoundRect(fill, Offset(x + w * 0.09f, h * 0.62f), Size(w * 0.36f, h * 0.27f), CornerRadius(w * 0.04f))
                drawRoundRect(outline, Offset(x + w * 0.09f, h * 0.62f), Size(w * 0.36f, h * 0.27f), CornerRadius(w * 0.04f), style = Stroke(sw))
            }
        }
        VisualShapeArchetype.PHANTOM_RECON -> {
            for ((sx, dir) in listOf(0.24f to -1f, 0.76f to 1f)) {
                val cx = w * sx
                drawLine(Color(0xFF94A3B8), Offset(cx, h * 0.16f), Offset(cx + dir * w * 0.04f, h * 0.50f), sw * 1.4f, StrokeCap.Round)
                val thigh = Path().apply {
                    moveTo(cx - w * 0.08f, h * 0.14f); lineTo(cx + w * 0.08f, h * 0.14f)
                    lineTo(cx + dir * w * 0.02f, h * 0.44f); close()
                }
                drawPoly(thigh, fill, outline, sw * 0.9f)
                val fin = Path().apply {
                    moveTo(cx, h * 0.44f); lineTo(cx + dir * w * 0.14f, h * 0.54f); lineTo(cx, h * 0.62f); close()
                }
                drawPoly(fin, visor, outline, sw * 0.7f)
                drawLine(fill, Offset(cx, h * 0.54f), Offset(cx - dir * w * 0.05f, h * 0.88f), sw * 1.9f, StrokeCap.Round)
            }
        }
        VisualShapeArchetype.SENTINEL_GYRO -> {
            for (sx in listOf(0.28f, 0.72f)) {
                val cx = w * sx
                val thigh = Path().apply {
                    moveTo(cx - w * 0.11f, h * 0.16f); lineTo(cx + w * 0.11f, h * 0.16f)
                    lineTo(cx + w * 0.08f, h * 0.44f); lineTo(cx, h * 0.50f); lineTo(cx - w * 0.08f, h * 0.44f); close()
                }
                drawPoly(thigh, fill, outline, sw)
                drawCircle(CharcoalBase, w * 0.10f, Offset(cx, h * 0.54f))
                drawCircle(accent, w * 0.10f, Offset(cx, h * 0.54f), style = Stroke(sw * 1.15f))
                drawLine(dark, Offset(cx - w * 0.06f, h * 0.62f), Offset(cx - w * 0.06f, h * 0.86f), sw * 1.0f, StrokeCap.Round)
                drawLine(fill, Offset(cx + w * 0.05f, h * 0.62f), Offset(cx + w * 0.05f, h * 0.86f), sw * 1.5f, StrokeCap.Round)
            }
        }
    }
}

private fun DrawScope.drawFeetGeometry(
    w: Float, h: Float, sw: Float, arch: VisualShapeArchetype,
    fill: Color, dark: Color, accent: Color, visor: Color, outline: Color,
) {
    when (arch) {
        VisualShapeArchetype.VANGUARD_INDUSTRIAL -> {
            val boot = Path().apply {
                moveTo(w * 0.16f, h * 0.36f); lineTo(w * 0.52f, h * 0.24f)
                lineTo(w * 0.84f, h * 0.64f); lineTo(w * 0.14f, h * 0.64f); close()
            }
            drawPoly(boot, fill, outline, sw)
            drawRoundRect(dark, Offset(w * 0.10f, h * 0.66f), Size(w * 0.80f, h * 0.18f), CornerRadius(w * 0.04f))
            drawRoundRect(outline, Offset(w * 0.10f, h * 0.66f), Size(w * 0.80f, h * 0.18f), CornerRadius(w * 0.04f), style = Stroke(sw))
            for (x in listOf(0.24f, 0.44f, 0.64f)) {
                drawLine(accent, Offset(w * x, h * 0.72f), Offset(w * (x + 0.08f), h * 0.72f), sw * 0.9f, StrokeCap.Round)
            }
        }
        VisualShapeArchetype.AEGIS_SIEGE -> {
            // Heavy flared siege anchor with thick cleats and rear heel spur
            val body = Path().apply {
                moveTo(w * 0.08f, h * 0.30f); lineTo(w * 0.60f, h * 0.20f)
                lineTo(w * 0.92f, h * 0.60f); lineTo(w * 0.06f, h * 0.60f); close()
            }
            drawPoly(body, fill, outline, sw)
            drawRoundRect(dark, Offset(w * 0.04f, h * 0.60f), Size(w * 0.92f, h * 0.26f), CornerRadius(w * 0.04f))
            drawRoundRect(outline, Offset(w * 0.04f, h * 0.60f), Size(w * 0.92f, h * 0.26f), CornerRadius(w * 0.04f), style = Stroke(sw))
            for (x in listOf(0.18f, 0.38f, 0.58f, 0.78f)) {
                drawLine(accent, Offset(w * x, h * 0.60f), Offset(w * x, h * 0.84f), sw * 1.1f)
            }
        }
        VisualShapeArchetype.PHANTOM_RECON -> {
            // Sleek agile foot + split toe talons + swept heel spur
            val body = Path().apply {
                moveTo(w * 0.28f, h * 0.42f); lineTo(w * 0.52f, h * 0.24f)
                lineTo(w * 0.90f, h * 0.70f); lineTo(w * 0.62f, h * 0.76f)
                lineTo(w * 0.32f, h * 0.66f); lineTo(w * 0.08f, h * 0.74f); close()
            }
            drawPoly(body, fill, outline, sw)
            drawLine(visor, Offset(w * 0.56f, h * 0.52f), Offset(w * 0.88f, h * 0.76f), sw * 1.2f, StrokeCap.Round)
            drawLine(accent, Offset(w * 0.30f, h * 0.62f), Offset(w * 0.10f, h * 0.78f), sw * 1.1f, StrokeCap.Round)
        }
        VisualShapeArchetype.SENTINEL_GYRO -> {
            // Wide tri-lobe pad with outriggers & center tread ring
            drawRoundRect(dark, Offset(w * 0.08f, h * 0.62f), Size(w * 0.84f, h * 0.20f), CornerRadius(w * 0.09f))
            drawRoundRect(outline, Offset(w * 0.08f, h * 0.62f), Size(w * 0.84f, h * 0.20f), CornerRadius(w * 0.09f), style = Stroke(sw))
            val dome = Path().apply {
                moveTo(w * 0.24f, h * 0.60f); lineTo(w * 0.50f, h * 0.26f); lineTo(w * 0.76f, h * 0.60f); close()
            }
            drawPoly(dome, fill, outline, sw)
            drawCircle(accent, w * 0.09f, Offset(w * 0.50f, h * 0.54f))
        }
    }
}
