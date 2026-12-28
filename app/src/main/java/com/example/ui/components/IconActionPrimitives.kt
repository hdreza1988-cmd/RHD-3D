package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Grain
import androidx.compose.material.icons.filled.Healing
import androidx.compose.material.icons.filled.NightsStay
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.WbSunny
import androidx.compose.material.icons.filled.WbTwilight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PlainTooltip
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TooltipAnchorPosition
import androidx.compose.material3.TooltipBox
import androidx.compose.material3.TooltipDefaults
import androidx.compose.material3.rememberTooltipState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.equipment.EquipmentRarity
import com.example.game.render.DayPhase
import com.example.ui.garage.rarityColor
import com.example.ui.theme.AmberGoldDeep
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.CharcoalPanel
import com.example.ui.theme.GlassElevatedBottom
import com.example.ui.theme.GlassElevatedTop
import com.example.ui.theme.GlassPanelBottom
import com.example.ui.theme.GlassPanelTop
import com.example.ui.theme.GlassSpecularRim
import com.example.ui.theme.IndustrialCyan
import com.example.ui.theme.IndustrialYellow
import com.example.ui.theme.IndustrialYellowBright
import com.example.ui.theme.StatusDanger
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

fun tacticalPanelBrush(alpha: Float = 1f): Brush = Brush.verticalGradient(
    colors = listOf(
        GlassPanelTop.copy(alpha = alpha),
        GlassPanelBottom.copy(alpha = alpha),
    ),
)

fun tacticalElevatedBrush(alpha: Float = 1f): Brush = Brush.verticalGradient(
    colors = listOf(
        GlassElevatedTop.copy(alpha = alpha),
        GlassElevatedBottom.copy(alpha = alpha),
    ),
)

fun tacticalAmberActionBrush(): Brush = Brush.verticalGradient(
    colors = listOf(
        IndustrialYellowBright,
        IndustrialYellow,
        AmberGoldDeep,
    ),
)

fun Modifier.topSpecularSheen(
    color: Color = GlassSpecularRim,
    insetPx: Float = 12f,
): Modifier = drawBehind {
    if (size.width > insetPx * 2f) {
        drawLine(
            color = color,
            start = Offset(insetPx, 1f),
            end = Offset(size.width - insetPx, 1f),
            strokeWidth = 1.2.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

/**
 * Reusable 48dp minimum touch target icon button with dark industrial glass styling,
 * subtle top-edge specular sheen, active state border glow, and long-press plain tooltip.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IndustrialIconButton(
    onClick: () -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    selected: Boolean = false,
    enabled: Boolean = true,
    containerColor: Color = if (selected) IndustrialYellow.copy(alpha = 0.22f) else CharcoalPanel,
    contentColor: Color = if (selected) IndustrialYellowBright else TextSecondary,
    borderColor: Color = if (selected) IndustrialYellow else CharcoalBorder,
    borderWidth: Dp = if (selected) 1.6.dp else 1.dp,
    shape: RoundedCornerShape = RoundedCornerShape(10.dp),
    touchSize: Dp = 48.dp,
    iconSize: Dp = 20.dp,
    tag: String? = null,
    badge: (@Composable () -> Unit)? = null,
    customContent: (@Composable () -> Unit)? = null,
) {
    val effectiveBase = if (enabled) containerColor else CharcoalPanel.copy(alpha = 0.45f)
    val fillBrush = if (effectiveBase.alpha <= 0.02f) {
        Brush.verticalGradient(listOf(Color.Transparent, Color.Transparent))
    } else {
        Brush.verticalGradient(
            listOf(
                lerp(effectiveBase, Color.White, 0.07f),
                lerp(effectiveBase, Color.Black, 0.14f),
            ),
        )
    }

    TooltipBox(
        positionProvider = TooltipDefaults.rememberTooltipPositionProvider(TooltipAnchorPosition.Above),
        tooltip = {
            PlainTooltip(
                containerColor = CharcoalElevated,
                contentColor = TextPrimary,
            ) {
                Text(text = label, style = MaterialTheme.typography.labelSmall)
            }
        },
        state = rememberTooltipState(),
    ) {
        Surface(
            onClick = onClick,
            enabled = enabled,
            shape = shape,
            color = Color.Transparent,
            border = BorderStroke(borderWidth, if (enabled) borderColor else CharcoalBorder.copy(alpha = 0.4f)),
            modifier = modifier
                .defaultMinSize(minWidth = touchSize, minHeight = touchSize)
                .then(if (tag != null) Modifier.testTag(tag) else Modifier)
                .semantics { contentDescription = label },
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .clip(shape)
                    .background(fillBrush)
                    .then(
                        if (enabled && effectiveBase.alpha > 0.05f) {
                            Modifier.topSpecularSheen(
                                color = if (selected) borderColor.copy(alpha = 0.45f) else GlassSpecularRim,
                            )
                        } else {
                            Modifier
                        },
                    ),
            ) {
                if (customContent != null) {
                    customContent()
                } else if (icon != null) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (enabled) contentColor else contentColor.copy(alpha = 0.35f),
                        modifier = Modifier.size(iconSize),
                    )
                }
                if (badge != null) {
                    Box(modifier = Modifier.align(Alignment.TopEnd).padding(2.dp)) {
                        badge()
                    }
                }
            }
        }
    }
}

/**
 * Compact geometric rarity indicator using color + distinctive pip/rank bar.
 * Communicates 6 rarity tiers visually without bulky text labels.
 */
@Composable
fun RarityPipBadge(
    rarity: EquipmentRarity,
    modifier: Modifier = Modifier,
    showShortCode: Boolean = false,
) {
    val col = rarityColor(rarity)
    Surface(
        color = col.copy(alpha = 0.18f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, col.copy(alpha = 0.85f)),
        modifier = modifier.semantics { contentDescription = rarity.displayName },
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            // Tier rank diamond icon scaled subtly by rarity tier
            Canvas(modifier = Modifier.size(7.dp)) {
                val w = size.width
                val h = size.height
                val p = Path().apply {
                    moveTo(w * 0.5f, 0f)
                    lineTo(w, h * 0.5f)
                    lineTo(w * 0.5f, h)
                    lineTo(0f, h * 0.5f)
                    close()
                }
                drawPath(p, color = col)
            }
            if (showShortCode) {
                Text(
                    text = rarity.shortCode,
                    color = col,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
            } else {
                // Visual rank ticks (1..6) for instant scan
                Row(horizontalArrangement = Arrangement.spacedBy(1.5.dp)) {
                    repeat(rarity.visualTier.coerceIn(1, 6)) {
                        Box(
                            modifier = Modifier
                                .size(width = 2.5.dp, height = 5.dp)
                                .background(col, RoundedCornerShape(1.dp)),
                        )
                    }
                }
            }
        }
    }
}

/**
 * Procedural 3->1 Combine / Forge fusion vector icon.
 */
@Composable
fun CombineForgeIcon(
    tint: Color,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val stroke = w * 0.09f
        // Three source nodes on the left merging into one bright output node on the right
        drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.20f, h * 0.22f))
        drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.20f, h * 0.50f))
        drawCircle(tint, radius = w * 0.11f, center = Offset(w * 0.20f, h * 0.78f))
        drawLine(tint.copy(alpha = 0.85f), Offset(w * 0.28f, h * 0.22f), Offset(w * 0.58f, h * 0.50f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint.copy(alpha = 0.85f), Offset(w * 0.28f, h * 0.50f), Offset(w * 0.58f, h * 0.50f), strokeWidth = stroke, cap = StrokeCap.Round)
        drawLine(tint.copy(alpha = 0.85f), Offset(w * 0.28f, h * 0.78f), Offset(w * 0.58f, h * 0.50f), strokeWidth = stroke, cap = StrokeCap.Round)
        // Output star diamond
        val out = Path().apply {
            moveTo(w * 0.76f, h * 0.24f)
            lineTo(w * 0.96f, h * 0.50f)
            lineTo(w * 0.76f, h * 0.76f)
            lineTo(w * 0.56f, h * 0.50f)
            close()
        }
        drawPath(out, tint.copy(alpha = 0.3f))
        drawPath(out, Color.White, style = Stroke(width = w * 0.07f))
    }
}

/**
 * Icon mapping for the 6 core mech attributes so stat readouts stay visual and compact.
 */
enum class StatMetricKind(val icon: ImageVector, val label: String, val tint: Color) {
    DURABILITY(Icons.Filled.Favorite, "Durability", StatusSuccess),
    ARMOR(Icons.Filled.Shield, "Armor", IndustrialCyan),
    MITIGATION(Icons.Filled.Security, "Mitigation %", Color(0xFF60A5FA)),
    SPEED(Icons.Filled.Speed, "Speed (m/s)", IndustrialYellowBright),
    STABILITY(Icons.Filled.Bolt, "Stability", Color(0xFFC084FC)),
    RECOVERY(Icons.Filled.Healing, "Recovery (/s)", Color(0xFF2DD4BF)),
}

/**
 * Compact stat readout chip pairing a clear attribute icon with value and optional colored delta.
 */
@Composable
fun StatIconChip(
    kind: StatMetricKind,
    valueText: String,
    modifier: Modifier = Modifier,
    deltaVal: Float? = null,
    deltaText: String? = null,
) {
    val deltaColor = when {
        deltaVal == null -> TextSecondary
        deltaVal > 0.001f -> StatusSuccess
        deltaVal < -0.001f -> StatusDanger
        else -> TextSecondary
    }
    Surface(
        shape = RoundedCornerShape(6.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, CharcoalBorder),
        modifier = modifier.semantics(mergeDescendants = true) {
            contentDescription = buildString {
                append(kind.label).append(' ').append(valueText)
                if (!deltaText.isNullOrEmpty()) append(" (").append(deltaText).append(')')
            }
        },
    ) {
        Row(
            modifier = Modifier
                .background(tacticalPanelBrush())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                imageVector = kind.icon,
                contentDescription = null,
                tint = kind.tint,
                modifier = Modifier.size(13.dp),
            )
            Text(
                text = valueText,
                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                color = TextPrimary,
                maxLines = 1,
            )
            if (!deltaText.isNullOrEmpty() && deltaVal != null && kotlin.math.abs(deltaVal) > 0.001f) {
                Text(
                    text = deltaText,
                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                    color = deltaColor,
                    maxLines = 1,
                )
            }
        }
    }
}

/**
 * Crisp icon representation of the current desert day/night cycle phase.
 */
@Composable
fun DayPhaseIcon(
    phase: DayPhase,
    modifier: Modifier = Modifier,
    size: Dp = 15.dp,
) {
    val (icon, tint, label) = when (phase) {
        DayPhase.NIGHT -> Triple(Icons.Filled.NightsStay, Color(0xFF93C5FD), "Night")
        DayPhase.DAWN -> Triple(Icons.Filled.WbTwilight, Color(0xFFFBBF24), "Dawn")
        DayPhase.MORNING -> Triple(Icons.Filled.WbSunny, IndustrialYellowBright, "Morning")
        DayPhase.DAY -> Triple(Icons.Filled.WbSunny, Color(0xFFFFE082), "Day")
        DayPhase.GOLDEN_HOUR -> Triple(Icons.Filled.Grain, Color(0xFFFB923C), "Golden Hour")
        DayPhase.DUSK -> Triple(Icons.Filled.DarkMode, Color(0xFFA78BFA), "Dusk")
    }
    Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tint,
        modifier = modifier.size(size),
    )
}

/**
 * Minimal tiny dot badge used to indicate equipped state or notification presence.
 */
@Composable
fun StatusDot(color: Color, size: Dp = 8.dp, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(size)
            .background(color, CircleShape),
    )
}
