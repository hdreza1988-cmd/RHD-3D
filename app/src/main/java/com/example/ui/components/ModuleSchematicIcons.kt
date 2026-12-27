package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.ui.theme.OasisTealLight
import com.example.ui.theme.SandstoneCream
import com.example.ui.theme.SandstoneGold
import com.example.ui.theme.SlateBorder
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.SlateSurfaceHigh
import com.example.ui.theme.TerracottaAccent

/**
 * Crisp industrial vector-style schematic badge drawn via Compose Canvas
 * representing the equipped or selectable [ArmAttachment] silhouette.
 */
@Composable
fun ArmModuleSchematicIcon(
    attachment: ArmAttachment,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        when (attachment) {
            ArmAttachment.ROTARY_AUTOCANNON -> {
                // Receiver block
                drawRoundRect(
                    color = SlateSurfaceHigh,
                    topLeft = Offset(w * 0.10f, h * 0.28f),
                    size = Size(w * 0.36f, h * 0.28f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                )
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(w * 0.10f, h * 0.28f),
                    size = Size(w * 0.36f, h * 0.28f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                    style = Stroke(width = w * 0.055f),
                )
                // Underslung drum feed
                drawCircle(
                    color = SandstoneGold.copy(alpha = 0.88f),
                    radius = w * 0.13f,
                    center = Offset(w * 0.30f, h * 0.68f),
                )
                drawCircle(
                    color = SlateObsidian,
                    radius = w * 0.055f,
                    center = Offset(w * 0.30f, h * 0.68f),
                )
                // Twin rotary barrels + muzzle collar
                drawLine(
                    color = SandstoneCream,
                    start = Offset(w * 0.46f, h * 0.35f),
                    end = Offset(w * 0.88f, h * 0.35f),
                    strokeWidth = w * 0.08f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = accentColor,
                    start = Offset(w * 0.46f, h * 0.49f),
                    end = Offset(w * 0.88f, h * 0.49f),
                    strokeWidth = w * 0.075f,
                    cap = StrokeCap.Round,
                )
                drawRect(
                    color = SandstoneGold,
                    topLeft = Offset(w * 0.66f, h * 0.29f),
                    size = Size(w * 0.09f, h * 0.26f),
                )
            }

            ArmAttachment.TWIN_PLASMA_LANCE -> {
                // Angled energy shroud
                val shroud = Path().apply {
                    moveTo(w * 0.10f, h * 0.32f)
                    lineTo(w * 0.54f, h * 0.24f)
                    lineTo(w * 0.64f, h * 0.72f)
                    lineTo(w * 0.12f, h * 0.66f)
                    close()
                }
                drawPath(path = shroud, color = SlateSurfaceHigh)
                drawPath(path = shroud, color = accentColor, style = Stroke(width = w * 0.055f))

                // Glowing dual cyan plasma coils & emitters
                drawLine(
                    color = OasisTealLight,
                    start = Offset(w * 0.26f, h * 0.38f),
                    end = Offset(w * 0.88f, h * 0.34f),
                    strokeWidth = w * 0.09f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.White.copy(alpha = 0.90f),
                    start = Offset(w * 0.56f, h * 0.35f),
                    end = Offset(w * 0.88f, h * 0.34f),
                    strokeWidth = w * 0.035f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = OasisTealLight,
                    start = Offset(w * 0.28f, h * 0.56f),
                    end = Offset(w * 0.84f, h * 0.54f),
                    strokeWidth = w * 0.09f,
                    cap = StrokeCap.Round,
                )
                drawCircle(
                    color = OasisTealLight.copy(alpha = 0.45f),
                    radius = w * 0.10f,
                    center = Offset(w * 0.88f, h * 0.44f),
                )
            }

            ArmAttachment.HEAVY_SIEGE_GAUNTLET -> {
                // Hydraulic bunker shield silhouette on left
                val shield = Path().apply {
                    moveTo(w * 0.10f, h * 0.18f)
                    lineTo(w * 0.34f, h * 0.14f)
                    lineTo(w * 0.38f, h * 0.84f)
                    lineTo(w * 0.12f, h * 0.78f)
                    close()
                }
                drawPath(path = shield, color = TerracottaAccent.copy(alpha = 0.35f))
                drawPath(path = shield, color = accentColor, style = Stroke(width = w * 0.06f))

                // Heavy twin siege bores on right
                drawRoundRect(
                    color = SlateSurfaceHigh,
                    topLeft = Offset(w * 0.42f, h * 0.26f),
                    size = Size(w * 0.48f, h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                )
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(w * 0.42f, h * 0.26f),
                    size = Size(w * 0.48f, h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                    style = Stroke(width = w * 0.05f),
                )
                drawRoundRect(
                    color = SlateSurfaceHigh,
                    topLeft = Offset(w * 0.42f, h * 0.54f),
                    size = Size(w * 0.44f, h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                )
                drawRoundRect(
                    color = SandstoneGold,
                    topLeft = Offset(w * 0.42f, h * 0.54f),
                    size = Size(w * 0.44f, h * 0.20f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                    style = Stroke(width = w * 0.05f),
                )
            }
        }
    }
}

/**
 * Crisp industrial vector-style schematic badge drawn via Compose Canvas
 * representing the equipped or selectable [ArmorPlating] chest/pauldron silhouette.
 */
@Composable
fun ArmorModuleSchematicIcon(
    plating: ArmorPlating,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        when (plating) {
            ArmorPlating.STANDARD_CHASSIS -> {
                // Sleek Class I angular chest frame + compact shoulder bevels
                val hull = Path().apply {
                    moveTo(w * 0.26f, h * 0.22f)
                    lineTo(w * 0.74f, h * 0.22f)
                    lineTo(w * 0.80f, h * 0.44f)
                    lineTo(w * 0.66f, h * 0.82f)
                    lineTo(w * 0.34f, h * 0.82f)
                    lineTo(w * 0.20f, h * 0.44f)
                    close()
                }
                drawPath(path = hull, color = SlateSurfaceHigh)
                drawPath(path = hull, color = accentColor, style = Stroke(width = w * 0.06f))
                // Visor/reactor core line
                drawLine(
                    color = SandstoneGold,
                    start = Offset(w * 0.38f, h * 0.44f),
                    end = Offset(w * 0.62f, h * 0.44f),
                    strokeWidth = w * 0.08f,
                    cap = StrokeCap.Round,
                )
            }

            ArmorPlating.REINFORCED_BULWARK -> {
                // Elevated shoulder plates + angled reactive chest prow
                drawRoundRect(
                    color = SlateSurfaceHigh,
                    topLeft = Offset(w * 0.10f, h * 0.18f),
                    size = Size(w * 0.22f, h * 0.30f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                )
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(w * 0.10f, h * 0.18f),
                    size = Size(w * 0.22f, h * 0.30f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                    style = Stroke(width = w * 0.05f),
                )
                drawRoundRect(
                    color = SlateSurfaceHigh,
                    topLeft = Offset(w * 0.68f, h * 0.18f),
                    size = Size(w * 0.22f, h * 0.30f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                )
                drawRoundRect(
                    color = accentColor,
                    topLeft = Offset(w * 0.68f, h * 0.18f),
                    size = Size(w * 0.22f, h * 0.30f),
                    cornerRadius = CornerRadius(w * 0.05f, w * 0.05f),
                    style = Stroke(width = w * 0.05f),
                )

                val prow = Path().apply {
                    moveTo(w * 0.28f, h * 0.24f)
                    lineTo(w * 0.72f, h * 0.24f)
                    lineTo(w * 0.76f, h * 0.54f)
                    lineTo(w * 0.50f, h * 0.86f)
                    lineTo(w * 0.24f, h * 0.54f)
                    close()
                }
                drawPath(path = prow, color = SlateSurfaceHigh)
                drawPath(path = prow, color = accentColor, style = Stroke(width = w * 0.06f))
                drawLine(
                    color = OasisTealLight,
                    start = Offset(w * 0.36f, h * 0.44f),
                    end = Offset(w * 0.64f, h * 0.44f),
                    strokeWidth = w * 0.08f,
                    cap = StrokeCap.Round,
                )
            }

            ArmorPlating.JUGGERNAUT_SIEGE -> {
                // Dorsal pods + massive siege pauldrons + heavy hexagonal sternum plate
                drawRect(
                    color = SlateBorder,
                    topLeft = Offset(w * 0.24f, h * 0.10f),
                    size = Size(w * 0.18f, h * 0.16f),
                )
                drawRect(
                    color = SlateBorder,
                    topLeft = Offset(w * 0.58f, h * 0.10f),
                    size = Size(w * 0.18f, h * 0.16f),
                )
                val leftPauldron = Path().apply {
                    moveTo(w * 0.06f, h * 0.26f)
                    lineTo(w * 0.30f, h * 0.16f)
                    lineTo(w * 0.32f, h * 0.54f)
                    lineTo(w * 0.10f, h * 0.58f)
                    close()
                }
                val rightPauldron = Path().apply {
                    moveTo(w * 0.94f, h * 0.26f)
                    lineTo(w * 0.70f, h * 0.16f)
                    lineTo(w * 0.68f, h * 0.54f)
                    lineTo(w * 0.90f, h * 0.58f)
                    close()
                }
                drawPath(path = leftPauldron, color = SlateSurfaceHigh)
                drawPath(path = leftPauldron, color = accentColor, style = Stroke(width = w * 0.055f))
                drawPath(path = rightPauldron, color = SlateSurfaceHigh)
                drawPath(path = rightPauldron, color = accentColor, style = Stroke(width = w * 0.055f))

                val core = Path().apply {
                    moveTo(w * 0.26f, h * 0.24f)
                    lineTo(w * 0.74f, h * 0.24f)
                    lineTo(w * 0.80f, h * 0.58f)
                    lineTo(w * 0.62f, h * 0.88f)
                    lineTo(w * 0.38f, h * 0.88f)
                    lineTo(w * 0.20f, h * 0.58f)
                    close()
                }
                drawPath(path = core, color = SlateSurfaceHigh)
                drawPath(path = core, color = accentColor, style = Stroke(width = w * 0.065f))
                drawLine(
                    color = TerracottaAccent,
                    start = Offset(w * 0.36f, h * 0.42f),
                    end = Offset(w * 0.64f, h * 0.42f),
                    strokeWidth = w * 0.075f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = SandstoneGold,
                    start = Offset(w * 0.42f, h * 0.60f),
                    end = Offset(w * 0.58f, h * 0.60f),
                    strokeWidth = w * 0.07f,
                    cap = StrokeCap.Round,
                )
            }
        }
    }
}
