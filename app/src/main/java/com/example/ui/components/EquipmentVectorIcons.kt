package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.game.equipment.EquipmentRarity
import com.example.game.equipment.EquipmentSet
import com.example.game.equipment.EquipmentSlot
import com.example.ui.garage.rarityColor
import com.example.ui.garage.setPrimaryColor

/**
 * Procedural vector icon for the 5 Mech Equipment Slots (HELMET, CORE, ARMS, LEGS, FEET).
 * Renders an original crisp, industrial vector silhouette readable at 16dp to 64dp.
 */
@Composable
fun EquipmentSlotIcon(
    slot: EquipmentSlot,
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        when (slot) {
            EquipmentSlot.HELMET -> {
                // Tactical Angular Sensor Helm with Visor Slit
                val helmPath = Path().apply {
                    moveTo(w * 0.22f, h * 0.32f)
                    lineTo(w * 0.50f, h * 0.14f)
                    lineTo(w * 0.78f, h * 0.32f)
                    lineTo(w * 0.74f, h * 0.70f)
                    lineTo(w * 0.50f, h * 0.86f)
                    lineTo(w * 0.26f, h * 0.70f)
                    close()
                }
                drawPath(
                    path = helmPath,
                    color = tint.copy(alpha = 0.25f),
                )
                drawPath(
                    path = helmPath,
                    color = tint,
                    style = Stroke(width = w * 0.08f, cap = StrokeCap.Round),
                )
                // Visor slit
                drawLine(
                    color = Color.White,
                    start = Offset(w * 0.34f, h * 0.46f),
                    end = Offset(w * 0.66f, h * 0.46f),
                    strokeWidth = w * 0.10f,
                    cap = StrokeCap.Round,
                )
                // Sensor optic dot
                drawCircle(
                    color = tint,
                    radius = w * 0.06f,
                    center = Offset(w * 0.50f, h * 0.32f),
                )
            }

            EquipmentSlot.CORE -> {
                // Heavy Armored Chassis & Central Reactor Diode
                val corePath = Path().apply {
                    moveTo(w * 0.18f, h * 0.24f)
                    lineTo(w * 0.82f, h * 0.24f)
                    lineTo(w * 0.76f, h * 0.58f)
                    lineTo(w * 0.50f, h * 0.84f)
                    lineTo(w * 0.24f, h * 0.58f)
                    close()
                }
                drawPath(
                    path = corePath,
                    color = tint.copy(alpha = 0.25f),
                )
                drawPath(
                    path = corePath,
                    color = tint,
                    style = Stroke(width = w * 0.08f, cap = StrokeCap.Round),
                )
                // Central reactor core
                drawCircle(
                    color = Color.White,
                    radius = w * 0.12f,
                    center = Offset(w * 0.50f, h * 0.48f),
                )
                drawCircle(
                    color = tint,
                    radius = w * 0.16f,
                    center = Offset(w * 0.50f, h * 0.48f),
                    style = Stroke(width = w * 0.05f),
                )
            }

            EquipmentSlot.ARMS -> {
                // Articulated Hydraulic Shoulder & Forearm Actuator
                // Left shoulder pauldron
                drawRoundRect(
                    color = tint.copy(alpha = 0.25f),
                    topLeft = Offset(w * 0.14f, h * 0.20f),
                    size = Size(w * 0.28f, h * 0.32f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                )
                drawRoundRect(
                    color = tint,
                    topLeft = Offset(w * 0.14f, h * 0.20f),
                    size = Size(w * 0.28f, h * 0.32f),
                    cornerRadius = CornerRadius(w * 0.06f, w * 0.06f),
                    style = Stroke(width = w * 0.08f),
                )
                // Forearm weapon rail / claw
                drawLine(
                    color = tint,
                    start = Offset(w * 0.46f, h * 0.36f),
                    end = Offset(w * 0.86f, h * 0.36f),
                    strokeWidth = w * 0.10f,
                    cap = StrokeCap.Round,
                )
                drawLine(
                    color = Color.White,
                    start = Offset(w * 0.50f, h * 0.56f),
                    end = Offset(w * 0.84f, h * 0.56f),
                    strokeWidth = w * 0.08f,
                    cap = StrokeCap.Round,
                )
                // Joint hinge
                drawCircle(
                    color = tint,
                    radius = w * 0.08f,
                    center = Offset(w * 0.44f, h * 0.46f),
                )
            }

            EquipmentSlot.LEGS -> {
                // Heavy Reinforced Hydraulic Thigh & Knee Housing
                val legLeft = Path().apply {
                    moveTo(w * 0.24f, h * 0.18f)
                    lineTo(w * 0.44f, h * 0.18f)
                    lineTo(w * 0.40f, h * 0.52f)
                    lineTo(w * 0.28f, h * 0.52f)
                    close()
                }
                val legRight = Path().apply {
                    moveTo(w * 0.56f, h * 0.18f)
                    lineTo(w * 0.76f, h * 0.18f)
                    lineTo(w * 0.72f, h * 0.52f)
                    lineTo(w * 0.60f, h * 0.52f)
                    close()
                }
                drawPath(path = legLeft, color = tint.copy(alpha = 0.25f))
                drawPath(path = legLeft, color = tint, style = Stroke(width = w * 0.07f))
                drawPath(path = legRight, color = tint.copy(alpha = 0.25f))
                drawPath(path = legRight, color = tint, style = Stroke(width = w * 0.07f))

                // Heavy armored knee caps
                drawCircle(color = Color.White, radius = w * 0.08f, center = Offset(w * 0.34f, h * 0.62f))
                drawCircle(color = Color.White, radius = w * 0.08f, center = Offset(w * 0.66f, h * 0.62f))
                // Lower strutter lines
                drawLine(color = tint, start = Offset(w * 0.34f, h * 0.70f), end = Offset(w * 0.30f, h * 0.88f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
                drawLine(color = tint, start = Offset(w * 0.66f, h * 0.70f), end = Offset(w * 0.70f, h * 0.88f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
            }

            EquipmentSlot.FEET -> {
                // Heavy Grounded Industrial Tread Sole / Stomp Boot
                val footPath = Path().apply {
                    moveTo(w * 0.18f, h * 0.38f)
                    lineTo(w * 0.50f, h * 0.24f)
                    lineTo(w * 0.68f, h * 0.40f)
                    lineTo(w * 0.84f, h * 0.68f)
                    lineTo(w * 0.16f, h * 0.68f)
                    close()
                }
                drawPath(path = footPath, color = tint.copy(alpha = 0.25f))
                drawPath(path = footPath, color = tint, style = Stroke(width = w * 0.08f, cap = StrokeCap.Round))
                // Tread sole bar
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(w * 0.12f, h * 0.72f),
                    size = Size(w * 0.76f, h * 0.14f),
                    cornerRadius = CornerRadius(w * 0.04f, w * 0.04f),
                )
                // Heel rivet
                drawCircle(
                    color = tint,
                    radius = w * 0.06f,
                    center = Offset(w * 0.30f, h * 0.54f),
                )
            }
        }
    }
}

/**
 * Procedural emblem badge for the four RHD Equipment Sets.
 */
@Composable
fun EquipmentSetEmblem(
    set: EquipmentSet,
    modifier: Modifier = Modifier,
) {
    val col = setPrimaryColor(set)
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height

        when (set) {
            EquipmentSet.VANGUARD -> {
                // Dual Chevron Tactical Wings (Industrial balance & mobility)
                val c1 = Path().apply {
                    moveTo(w * 0.18f, h * 0.30f)
                    lineTo(w * 0.50f, h * 0.50f)
                    lineTo(w * 0.82f, h * 0.30f)
                }
                val c2 = Path().apply {
                    moveTo(w * 0.18f, h * 0.54f)
                    lineTo(w * 0.50f, h * 0.74f)
                    lineTo(w * 0.82f, h * 0.54f)
                }
                drawPath(c1, col, style = Stroke(width = w * 0.12f, cap = StrokeCap.Round))
                drawPath(c2, col, style = Stroke(width = w * 0.12f, cap = StrokeCap.Round))
            }

            EquipmentSet.AEGIS -> {
                // Tower Bastion Fortress Shield (Heavy durability & defense)
                val shield = Path().apply {
                    moveTo(w * 0.22f, h * 0.20f)
                    lineTo(w * 0.78f, h * 0.20f)
                    lineTo(w * 0.78f, h * 0.58f)
                    lineTo(w * 0.50f, h * 0.84f)
                    lineTo(w * 0.22f, h * 0.58f)
                    close()
                }
                drawPath(shield, col.copy(alpha = 0.3f))
                drawPath(shield, col, style = Stroke(width = w * 0.11f, cap = StrokeCap.Round))
                drawLine(col, Offset(w * 0.50f, h * 0.30f), Offset(w * 0.50f, h * 0.72f), strokeWidth = w * 0.09f, cap = StrokeCap.Round)
            }

            EquipmentSet.PHANTOM -> {
                // Diamond Stealth Wing / Crosshair (Lightweight speed)
                val diamond = Path().apply {
                    moveTo(w * 0.50f, h * 0.16f)
                    lineTo(w * 0.84f, h * 0.50f)
                    lineTo(w * 0.50f, h * 0.84f)
                    lineTo(w * 0.16f, h * 0.50f)
                    close()
                }
                drawPath(diamond, col.copy(alpha = 0.3f))
                drawPath(diamond, col, style = Stroke(width = w * 0.11f, cap = StrokeCap.Round))
                drawCircle(Color.White, radius = w * 0.08f, center = Offset(w * 0.50f, h * 0.50f))
            }

            EquipmentSet.SENTINEL -> {
                // Optical Radar Beacon & Sensor Wings (Recovery & reliability)
                drawCircle(col, radius = w * 0.28f, center = Offset(w * 0.50f, h * 0.50f), style = Stroke(width = w * 0.10f))
                drawCircle(Color.White, radius = w * 0.12f, center = Offset(w * 0.50f, h * 0.50f))
                drawLine(col, Offset(w * 0.12f, h * 0.50f), Offset(w * 0.88f, h * 0.50f), strokeWidth = w * 0.08f, cap = StrokeCap.Round)
            }
        }
    }
}

/**
 * Animated tactical glowing background border modifier for buttons and HUD capsules.
 */
@Composable
fun Modifier.pulsingBorderGlow(
    color: Color,
    minAlpha: Float = 0.35f,
    maxAlpha: Float = 0.90f,
    durationMillis: Int = 1600,
): Modifier {
    val transition = rememberInfiniteTransition(label = "pulse_glow")
    val alpha by transition.animateFloat(
        initialValue = minAlpha,
        targetValue = maxAlpha,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "alpha_glow",
    )

    return this.drawBehind {
        val strokeWidth = 2.dp.toPx()
        drawRoundRect(
            brush = Brush.radialGradient(
                colors = listOf(color.copy(alpha = alpha * 0.4f), Color.Transparent),
                center = Offset(size.width / 2f, size.height / 2f),
                radius = (size.width + size.height) / 2.2f,
            ),
            size = size,
            cornerRadius = CornerRadius(10.dp.toPx()),
        )
        drawRoundRect(
            color = color.copy(alpha = alpha),
            size = size,
            cornerRadius = CornerRadius(10.dp.toPx()),
            style = Stroke(width = strokeWidth),
        )
    }
}

/**
 * High-tech tactical pulsing status beacon with breathing inner core and expanding ring wave.
 */
@Composable
fun PulsingStatusBeacon(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 10.dp,
) {
    val transition = rememberInfiniteTransition(label = "beacon_pulse")
    val scale by transition.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.7f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "beacon_scale",
    )
    val ringAlpha by transition.animateFloat(
        initialValue = 0.8f,
        targetValue = 0.0f,
        animationSpec = infiniteRepeatable(
            animation = tween(1400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse,
        ),
        label = "beacon_alpha",
    )

    Box(
        modifier = modifier.size(size * 1.8f),
        contentAlignment = Alignment.Center,
    ) {
        // Expanding ring wave
        Box(
            modifier = Modifier
                .size(size * scale)
                .border(1.2.dp, color.copy(alpha = ringAlpha), CircleShape),
        )
        // Solid core
        Box(
            modifier = Modifier
                .size(size)
                .background(color, CircleShape),
        )
    }
}
