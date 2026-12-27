package com.example.ui.controls

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateOffsetAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.ui.theme.OasisTeal
import com.example.ui.theme.SandstoneCream
import com.example.ui.theme.SandstoneGold
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.SlateSurface
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Responsive screen-space virtual joystick mapping drag direction cleanly to the
 * 2.5D projected ground plane. Returns smoothly via spring animation on release.
 */
@Composable
fun VirtualJoystick(
    onInputChanged: (dx: Float, dy: Float) -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 132.dp,
    enabled: Boolean = true,
) {
    val density = LocalDensity.current
    val outerRadiusPx = with(density) { (size / 2).toPx() }
    val knobRadiusPx = outerRadiusPx * 0.36f
    val maxTravelPx = outerRadiusPx - knobRadiusPx * 0.92f

    var rawKnobOffset by remember { mutableStateOf(Offset.Zero) }
    var isDragging by remember { mutableStateOf(false) }

    val animatedOffset by animateOffsetAsState(
        targetValue = rawKnobOffset,
        animationSpec = if (isDragging) {
            spring(stiffness = Spring.StiffnessHigh, dampingRatio = 1f)
        } else {
            spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.72f)
        },
        label = "joystick_knob",
    )

    val cd = stringResource(R.string.joystick_cd)

    Box(
        modifier = modifier
            .size(size)
            .testTag("virtual_joystick")
            .semantics { contentDescription = cd }
            .pointerInput(enabled, maxTravelPx) {
                if (!enabled) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    isDragging = true
                    val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)

                    fun emitFrom(pos: Offset) {
                        val delta = pos - center
                        val dist = hypot(delta.x, delta.y)
                        val clamped = if (dist > maxTravelPx && dist > 0.001f) {
                            Offset(delta.x / dist * maxTravelPx, delta.y / dist * maxTravelPx)
                        } else {
                            delta
                        }
                        rawKnobOffset = clamped
                        val normX = (clamped.x / maxTravelPx).coerceIn(-1f, 1f)
                        val normY = (clamped.y / maxTravelPx).coerceIn(-1f, 1f)
                        // Tiny deadzone avoids accidental jitter at rest
                        if (hypot(normX, normY) < 0.07f) {
                            onInputChanged(0f, 0f)
                        } else {
                            onInputChanged(normX, normY)
                        }
                    }

                    emitFrom(down.position)
                    down.consume()

                    val pointerId = down.id
                    while (true) {
                        val event = awaitPointerEvent()
                        val change = event.changes.firstOrNull { it.id == pointerId } ?: break
                        if (!change.pressed) {
                            change.consume()
                            break
                        }
                        emitFrom(change.position)
                        change.consume()
                    }
                    isDragging = false
                    rawKnobOffset = Offset.Zero
                    onInputChanged(0f, 0f)
                }
            },
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(this.size.width * 0.5f, this.size.height * 0.5f)
            val baseR = this.size.minDimension * 0.48f

            // Translucent warm obsidian outer pad
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        SlateSurface.copy(alpha = 0.62f),
                        SlateObsidian.copy(alpha = 0.78f),
                    ),
                    center = center,
                    radius = baseR,
                ),
                radius = baseR,
                center = center,
            )

            // Outer sandstone gold ring
            drawCircle(
                color = if (isDragging) SandstoneGold.copy(alpha = 0.85f) else SandstoneGold.copy(alpha = 0.42f),
                radius = baseR,
                center = center,
                style = Stroke(width = if (isDragging) 2.5.dp.toPx() else 1.5.dp.toPx()),
            )

            // 8 directional tick marks matching 8-way character movement
            for (i in 0 until 8) {
                val angle = i * (Math.PI / 4.0)
                val isCardinal = i % 2 == 0
                val inner = baseR * if (isCardinal) 0.76f else 0.84f
                val outer = baseR * 0.94f
                val sx = center.x + (cos(angle) * inner).toFloat()
                val sy = center.y + (sin(angle) * inner).toFloat()
                val ex = center.x + (cos(angle) * outer).toFloat()
                val ey = center.y + (sin(angle) * outer).toFloat()
                drawLine(
                    color = SandstoneCream.copy(alpha = if (isCardinal) 0.52f else 0.28f),
                    start = Offset(sx, sy),
                    end = Offset(ex, ey),
                    strokeWidth = if (isCardinal) 2.dp.toPx() else 1.2.dp.toPx(),
                )
            }

            // Direction vector line while dragging
            val knobCenter = center + animatedOffset
            if (isDragging && hypot(animatedOffset.x, animatedOffset.y) > 4f) {
                drawLine(
                    color = OasisTeal.copy(alpha = 0.55f),
                    start = center,
                    end = knobCenter,
                    strokeWidth = 3.dp.toPx(),
                )
            }

            // Soft thumb knob shadow
            drawCircle(
                color = Color.Black.copy(alpha = 0.32f),
                radius = knobRadiusPx * 1.06f,
                center = knobCenter + Offset(2.dp.toPx(), 3.dp.toPx()),
            )

            // Main sculpted thumb knob
            drawCircle(
                brush = Brush.radialGradient(
                    colors = if (isDragging) {
                        listOf(SandstoneCream, SandstoneGold)
                    } else {
                        listOf(SandstoneGold.copy(alpha = 0.92f), Color(0xFFA97542).copy(alpha = 0.9f))
                    },
                    center = knobCenter - Offset(knobRadiusPx * 0.25f, knobRadiusPx * 0.25f),
                    radius = knobRadiusPx * 1.3f,
                ),
                radius = knobRadiusPx,
                center = knobCenter,
            )

            drawCircle(
                color = if (isDragging) OasisTeal else SlateObsidian.copy(alpha = 0.65f),
                radius = knobRadiusPx,
                center = knobCenter,
                style = Stroke(width = if (isDragging) 2.5.dp.toPx() else 1.5.dp.toPx()),
            )

            // Inner grip dot
            drawCircle(
                color = SlateObsidian.copy(alpha = 0.45f),
                radius = knobRadiusPx * 0.26f,
                center = knobCenter,
            )
        }
    }
}
