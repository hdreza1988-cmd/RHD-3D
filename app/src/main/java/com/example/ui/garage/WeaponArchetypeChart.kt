package com.example.ui.garage

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.game.weapon.ArchetypeCombatSummary
import com.example.game.weapon.GunChartMode
import com.example.game.weapon.MechWeaponModel
import com.example.game.weapon.WeaponArchetype
import com.example.game.weapon.WeaponCombatProfile
import com.example.game.weapon.WeaponComparisonMetrics
import com.example.ui.components.tacticalElevatedBrush
import com.example.ui.components.topSpecularSheen
import com.example.ui.theme.CharcoalBase
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.IndustrialCyan
import com.example.ui.theme.IndustrialYellow
import com.example.ui.theme.IndustrialYellowBright
import com.example.ui.theme.OasisTealLight
import com.example.ui.theme.StatusForgePurple
import com.example.ui.theme.StatusSuccess
import com.example.ui.theme.TerracottaAccent
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

internal fun archetypeAccentColor(archetype: WeaponArchetype): Color = when (archetype) {
    WeaponArchetype.AUTOMATIC -> IndustrialYellowBright
    WeaponArchetype.LASER -> IndustrialCyan
    WeaponArchetype.SNIPER -> OasisTealLight
    WeaponArchetype.MAGAZINE -> StatusForgePurple
    WeaponArchetype.SCATTER -> TerracottaAccent
}

/**
 * Interactive Radar / Bar comparison chart placed inside the gun detail panel.
 * Compares Damage, Fire Rate, and Range across all 5 [WeaponArchetype]s alongside the
 * currently previewed or equipped [activeWeapon].
 */
@Composable
fun WeaponArchetypeChartSection(
    activeWeapon: MechWeaponModel,
    comparedArchetype: WeaponArchetype,
    onSelectComparedArchetype: (WeaponArchetype) -> Unit,
    chartMode: GunChartMode,
    onToggleChartMode: () -> Unit,
    compactMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val activeProfile = remember(activeWeapon.id) {
        WeaponComparisonMetrics.profileFor(activeWeapon)
    }
    val comparedSummary = remember(comparedArchetype) {
        WeaponComparisonMetrics.summaryFor(comparedArchetype)
    }
    val allSummaries = remember { WeaponComparisonMetrics.archetypeSummaries }

    val animGunDmg by animateFloatAsState(
        targetValue = activeProfile.damageNormalized,
        animationSpec = tween(durationMillis = 140),
        label = "gun_dmg",
    )
    val animGunRof by animateFloatAsState(
        targetValue = activeProfile.fireRateNormalized,
        animationSpec = tween(durationMillis = 140),
        label = "gun_rof",
    )
    val animGunRng by animateFloatAsState(
        targetValue = activeProfile.rangeNormalized,
        animationSpec = tween(durationMillis = 140),
        label = "gun_rng",
    )
    val animCompDmg by animateFloatAsState(
        targetValue = comparedSummary.profile.damageNormalized,
        animationSpec = tween(durationMillis = 140),
        label = "comp_dmg",
    )
    val animCompRof by animateFloatAsState(
        targetValue = comparedSummary.profile.fireRateNormalized,
        animationSpec = tween(durationMillis = 140),
        label = "comp_rof",
    )
    val animCompRng by animateFloatAsState(
        targetValue = comparedSummary.profile.rangeNormalized,
        animationSpec = tween(durationMillis = 140),
        label = "comp_rng",
    )

    val gunAccent = archetypeAccentColor(activeWeapon.archetype)
    val compAccent = archetypeAccentColor(comparedArchetype)
    val textMeasurer = rememberTextMeasurer()

    val sectionHeight = if (compactMode) 78.dp else 104.dp
    val canvasWidth = if (compactMode) 114.dp else 148.dp

    Surface(
        shape = RoundedCornerShape(9.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, CharcoalBorder.copy(alpha = 0.88f)),
        modifier = modifier
            .fillMaxWidth()
            .testTag("gun_archetype_chart")
            .semantics {
                contentDescription =
                    "${chartMode.shortLabel} comparison: ${activeWeapon.shortName} vs ${comparedArchetype.displayName} average. " +
                    "Damage ${activeProfile.damageScore} vs ${comparedSummary.profile.damageScore}, " +
                    "Fire rate ${String.format("%.1f", activeProfile.fireRateShotsPerSec)} vs ${String.format("%.1f", comparedSummary.profile.fireRateShotsPerSec)} per second, " +
                    "Range ${activeProfile.rangeMeters.toInt()}m vs ${comparedSummary.profile.rangeMeters.toInt()}m"
            },
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(sectionHeight)
                .background(tacticalElevatedBrush(0.68f))
                .topSpecularSheen()
                .padding(horizontal = 5.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            // LEFT: Interactive Radar or Grouped Bar Canvas
            Box(
                modifier = Modifier
                    .width(canvasWidth)
                    .fillMaxHeight()
                    .background(CharcoalBase.copy(alpha = 0.72f), RoundedCornerShape(6.dp))
                    .padding(2.dp),
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("gun_chart_canvas")
                        .pointerInput(chartMode, comparedArchetype) {
                            detectTapGestures { offset ->
                                val archetypes = WeaponArchetype.entries
                                if (chartMode == GunChartMode.BAR && size.width > 0) {
                                    val idx = ((offset.x / size.width.toFloat()) * archetypes.size)
                                        .toInt()
                                        .coerceIn(0, archetypes.lastIndex)
                                    onSelectComparedArchetype(archetypes[idx])
                                } else {
                                    val nextIdx = (archetypes.indexOf(comparedArchetype) + 1) % archetypes.size
                                    onSelectComparedArchetype(archetypes[nextIdx])
                                }
                            }
                        },
                ) {
                    if (chartMode == GunChartMode.RADAR) {
                        drawArchetypeRadarChart(
                            textMeasurer = textMeasurer,
                            gunDmg = animGunDmg,
                            gunRof = animGunRof,
                            gunRng = animGunRng,
                            compDmg = animCompDmg,
                            compRof = animCompRof,
                            compRng = animCompRng,
                            gunColor = gunAccent,
                            compColor = compAccent,
                            isSameArchetype = activeWeapon.archetype == comparedArchetype,
                            compactMode = compactMode,
                        )
                    } else {
                        drawArchetypeBarChart(
                            textMeasurer = textMeasurer,
                            summaries = allSummaries,
                            activeProfile = activeProfile,
                            comparedArchetype = comparedArchetype,
                            compactMode = compactMode,
                        )
                    }
                }
            }

            // RIGHT: Mode Toggle + Archetype Comparison Pills + Live DMG / ROF / RNG Readouts
            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                // Single 48.dp-tall interactive strip: Mode Toggle (Radar/Bar) + 5 Archetype Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .horizontalScroll(rememberScrollState())
                        .testTag("gun_chart_controls_row"),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                ) {
                    // Interactive Mode Switch: Radar <-> Bar
                    Box(
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("gun_chart_mode_toggle")
                            .clickable(onClick = onToggleChartMode)
                            .semantics {
                                contentDescription = if (chartMode == GunChartMode.RADAR) {
                                    "Switch to grouped bar chart"
                                } else {
                                    "Switch to radar chart"
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = IndustrialYellow.copy(alpha = 0.18f),
                            border = BorderStroke(1.dp, IndustrialYellow.copy(alpha = 0.8f)),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(3.dp),
                            ) {
                                Icon(
                                    imageVector = if (chartMode == GunChartMode.RADAR) Icons.Filled.Radar else Icons.Filled.BarChart,
                                    contentDescription = null,
                                    tint = IndustrialYellowBright,
                                    modifier = Modifier.size(13.dp),
                                )
                                Text(
                                    text = chartMode.shortLabel,
                                    color = IndustrialYellowBright,
                                    fontSize = 9.sp,
                                    lineHeight = 11.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                )
                            }
                        }
                    }

                    // 5 Archetype Benchmark Selector Chips
                    WeaponArchetype.entries.forEach { arch ->
                        val isCompared = comparedArchetype == arch
                        val archCol = archetypeAccentColor(arch)
                        Box(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("gun_chart_arch_${arch.name.lowercase()}")
                                .clickable { onSelectComparedArchetype(arch) }
                                .semantics {
                                    contentDescription = "Compare with ${arch.displayName} archetype average"
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = if (isCompared) archCol.copy(alpha = 0.24f) else CharcoalBase.copy(alpha = 0.8f),
                                border = BorderStroke(
                                    width = if (isCompared) 1.3.dp else 1.dp,
                                    color = if (isCompared) archCol else CharcoalBorder,
                                ),
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 4.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(6.dp)
                                            .background(archCol, CircleShape),
                                    )
                                    Text(
                                        text = arch.shortCode,
                                        color = if (isCompared) TextPrimary else archCol,
                                        fontSize = 8.sp,
                                        lineHeight = 10.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                    )
                                }
                            }
                        }
                    }
                }

                // Bottom Comparison Metric Readouts (Active Gun vs Selected Archetype Avg)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    AxisComparisonPill(
                        axis = "DMG",
                        gunValue = "${activeProfile.damageScore}",
                        compValue = "${comparedSummary.profile.damageScore}",
                        delta = activeProfile.damageNormalized - comparedSummary.profile.damageNormalized,
                        accent = TerracottaAccent,
                    )
                    AxisComparisonPill(
                        axis = "ROF",
                        gunValue = String.format("%.1f", activeProfile.fireRateShotsPerSec),
                        compValue = String.format("%.1f", comparedSummary.profile.fireRateShotsPerSec),
                        delta = activeProfile.fireRateNormalized - comparedSummary.profile.fireRateNormalized,
                        accent = IndustrialYellowBright,
                    )
                    AxisComparisonPill(
                        axis = "RNG",
                        gunValue = "${activeProfile.rangeMeters.toInt()}m",
                        compValue = "${comparedSummary.profile.rangeMeters.toInt()}m",
                        delta = activeProfile.rangeNormalized - comparedSummary.profile.rangeNormalized,
                        accent = IndustrialCyan,
                    )
                    if (!compactMode) {
                        Text(
                            text = "vs ${comparedArchetype.shortCode} AVG",
                            color = compAccent,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AxisComparisonPill(
    axis: String,
    gunValue: String,
    compValue: String,
    delta: Float,
    accent: Color,
) {
    val deltaColor = when {
        kotlin.math.abs(delta) < 0.03f -> TextSecondary
        delta > 0f -> StatusSuccess
        else -> TerracottaAccent
    }
    Surface(
        shape = RoundedCornerShape(5.dp),
        color = CharcoalBase.copy(alpha = 0.85f),
        border = BorderStroke(1.dp, accent.copy(alpha = 0.4f)),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Text(
                text = axis,
                color = accent,
                fontSize = 8.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Text(
                text = gunValue,
                color = deltaColor,
                fontSize = 9.sp,
                lineHeight = 11.sp,
                fontWeight = FontWeight.ExtraBold,
                maxLines = 1,
            )
            Text(
                text = "/$compValue",
                color = TextMuted,
                fontSize = 8.sp,
                lineHeight = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
        }
    }
}

private fun DrawScope.drawArchetypeRadarChart(
    textMeasurer: TextMeasurer,
    gunDmg: Float,
    gunRof: Float,
    gunRng: Float,
    compDmg: Float,
    compRof: Float,
    compRng: Float,
    gunColor: Color,
    compColor: Color,
    isSameArchetype: Boolean,
    compactMode: Boolean,
) {
    val w = size.width
    val h = size.height
    if (w <= 8f || h <= 8f) return

    val cx = w * 0.5f
    val cy = h * 0.56f
    val radius = min(w * 0.34f, h * 0.38f)

    // 3 evenly spaced axes: Top (DMG), Bottom-Right (ROF), Bottom-Left (RNG)
    val angles = floatArrayOf(
        (-PI / 2.0).toFloat(),
        (PI / 6.0).toFloat(),
        (5.0 * PI / 6.0).toFloat(),
    )
    val labels = arrayOf("DMG", "ROF", "RNG")
    val axisColors = arrayOf(TerracottaAccent, IndustrialYellowBright, IndustrialCyan)

    fun pt(angle: Float, norm: Float): Offset {
        val r = radius * norm.coerceIn(0.05f, 1.0f)
        return Offset(cx + cos(angle) * r, cy + sin(angle) * r)
    }

    // Concentric triangular grid (33%, 66%, 100%)
    for (ring in 1..3) {
        val frac = ring / 3f
        val ringPath = Path().apply {
            val p0 = pt(angles[0], frac)
            val p1 = pt(angles[1], frac)
            val p2 = pt(angles[2], frac)
            moveTo(p0.x, p0.y)
            lineTo(p1.x, p1.y)
            lineTo(p2.x, p2.y)
            close()
        }
        drawPath(
            path = ringPath,
            color = CharcoalBorder.copy(alpha = if (ring == 3) 0.95f else 0.55f),
            style = Stroke(width = 1.dp.toPx()),
        )
    }

    // Axis spokes
    for (a in angles) {
        drawLine(
            color = CharcoalBorder.copy(alpha = 0.7f),
            start = Offset(cx, cy),
            end = pt(a, 1f),
            strokeWidth = 1.dp.toPx(),
        )
    }

    // Compared archetype polygon
    val compPoints = listOf(
        pt(angles[0], compDmg),
        pt(angles[1], compRof),
        pt(angles[2], compRng),
    )
    val compPath = Path().apply {
        moveTo(compPoints[0].x, compPoints[0].y)
        lineTo(compPoints[1].x, compPoints[1].y)
        lineTo(compPoints[2].x, compPoints[2].y)
        close()
    }
    drawPath(compPath, color = compColor.copy(alpha = 0.16f))
    drawPath(
        path = compPath,
        color = compColor.copy(alpha = 0.85f),
        style = Stroke(
            width = 1.4.dp.toPx(),
            pathEffect = if (isSameArchetype) {
                PathEffect.dashPathEffect(floatArrayOf(6f, 4f), 0f)
            } else {
                null
            },
        ),
    )

    // Subtle atmospheric radial center glow under radar
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(gunColor.copy(alpha = 0.14f), Color.Transparent),
            center = Offset(cx, cy),
            radius = radius * 1.15f,
        ),
        radius = radius * 1.15f,
        center = Offset(cx, cy),
    )

    // Active gun polygon
    val gunPoints = listOf(
        pt(angles[0], gunDmg),
        pt(angles[1], gunRof),
        pt(angles[2], gunRng),
    )
    val gunPath = Path().apply {
        moveTo(gunPoints[0].x, gunPoints[0].y)
        lineTo(gunPoints[1].x, gunPoints[1].y)
        lineTo(gunPoints[2].x, gunPoints[2].y)
        close()
    }
    drawPath(
        path = gunPath,
        brush = Brush.radialGradient(
            colors = listOf(gunColor.copy(alpha = 0.42f), gunColor.copy(alpha = 0.18f)),
            center = Offset(cx, cy),
            radius = radius,
        ),
    )
    drawPath(gunPath, color = gunColor, style = Stroke(width = 2.1.dp.toPx()))
    for (vp in gunPoints) {
        drawCircle(color = gunColor.copy(alpha = 0.35f), radius = 4.6.dp.toPx(), center = vp)
        drawCircle(color = CharcoalBase, radius = 3.0.dp.toPx(), center = vp)
        drawCircle(color = gunColor, radius = 2.1.dp.toPx(), center = vp)
    }

    // Crisp axis labels outside triangle tips
    val labelStyle = TextStyle(
        fontSize = if (compactMode) 7.5.sp else 9.sp,
        fontWeight = FontWeight.ExtraBold,
    )
    for (i in 0..2) {
        val measured = textMeasurer.measure(labels[i], style = labelStyle.copy(color = axisColors[i]))
        val lw = measured.size.width.toFloat()
        val lh = measured.size.height.toFloat()
        val tip = pt(angles[i], 1f)
        val lx = when (i) {
            0 -> (tip.x - lw * 0.5f).coerceIn(2f, w - lw - 2f)
            1 -> (tip.x + 2f).coerceAtMost(w - lw - 2f)
            else -> (tip.x - lw - 2f).coerceAtLeast(2f)
        }
        val ly = when (i) {
            0 -> (tip.y - lh - 1f).coerceAtLeast(0f)
            else -> (tip.y - lh * 0.35f).coerceIn(0f, h - lh)
        }
        drawText(measured, topLeft = Offset(lx, ly))
    }
}

private fun DrawScope.drawArchetypeBarChart(
    textMeasurer: TextMeasurer,
    summaries: List<ArchetypeCombatSummary>,
    activeProfile: WeaponCombatProfile,
    comparedArchetype: WeaponArchetype,
    compactMode: Boolean,
) {
    val w = size.width
    val h = size.height
    if (w <= 8f || h <= 8f || summaries.isEmpty()) return

    val padX = 4.dp.toPx()
    val topPad = 4.dp.toPx()
    val labelBandH = if (compactMode) 12.dp.toPx() else 14.dp.toPx()
    val chartH = (h - topPad - labelBandH).coerceAtLeast(16f)
    val baseY = topPad + chartH
    val groupW = (w - padX * 2f) / summaries.size.toFloat()

    // Subtle horizontal 50% and 100% gridlines
    drawLine(
        color = CharcoalBorder.copy(alpha = 0.55f),
        start = Offset(padX, topPad + chartH * 0.5f),
        end = Offset(w - padX, topPad + chartH * 0.5f),
        strokeWidth = 0.8.dp.toPx(),
    )
    drawLine(
        color = CharcoalBorder.copy(alpha = 0.85f),
        start = Offset(padX, baseY),
        end = Offset(w - padX, baseY),
        strokeWidth = 1.dp.toPx(),
    )

    val labelStyle = TextStyle(
        fontSize = if (compactMode) 6.5.sp else 7.5.sp,
        fontWeight = FontWeight.ExtraBold,
    )

    summaries.forEachIndexed { idx, summary ->
        val isCompared = summary.archetype == comparedArchetype
        val archColor = archetypeAccentColor(summary.archetype)
        val gx = padX + idx * groupW

        if (isCompared) {
            drawRoundRect(
                color = archColor.copy(alpha = 0.14f),
                topLeft = Offset(gx + 1.dp.toPx(), topPad - 1.dp.toPx()),
                size = Size((groupW - 2.dp.toPx()).coerceAtLeast(4f), chartH + labelBandH),
                cornerRadius = CornerRadius(4.dp.toPx()),
            )
        }

        // 3 bars inside this archetype column: DMG, ROF, RNG
        val barW = ((groupW - 6.dp.toPx()) / 3f).coerceAtLeast(2.dp.toPx())
        val barGap = ((groupW - barW * 3f) / 4f).coerceAtLeast(0.5.dp.toPx())
        val values = floatArrayOf(
            summary.profile.damageNormalized,
            summary.profile.fireRateNormalized,
            summary.profile.rangeNormalized,
        )
        val colors = arrayOf(TerracottaAccent, IndustrialYellowBright, IndustrialCyan)

        for (b in 0..2) {
            val bh = (chartH * values[b].coerceIn(0.05f, 1f)).coerceAtLeast(2f)
            val bx = gx + barGap + b * (barW + barGap)
            val by = baseY - bh
            val topCol = lerp(colors[b], Color.White, if (isCompared) 0.24f else 0.08f)
            val botCol = lerp(colors[b], Color.Black, 0.28f)
            val alpha = if (isCompared) 1f else 0.65f
            drawRoundRect(
                brush = Brush.verticalGradient(
                    colors = listOf(topCol.copy(alpha = alpha), botCol.copy(alpha = alpha)),
                    startY = by,
                    endY = baseY,
                ),
                topLeft = Offset(bx, by),
                size = Size(barW, bh),
                cornerRadius = CornerRadius(barW * 0.4f),
            )
        }

        // Short archetype code beneath column
        val codeText = textMeasurer.measure(
            text = summary.archetype.shortCode,
            style = labelStyle.copy(color = if (isCompared) TextPrimary else TextMuted),
        )
        val tx = (gx + (groupW - codeText.size.width) * 0.5f).coerceIn(0f, w - codeText.size.width)
        val ty = (baseY + (labelBandH - codeText.size.height) * 0.5f).coerceAtMost(h - codeText.size.height)
        drawText(codeText, topLeft = Offset(tx, ty))
    }

    // Active gun dashed benchmark markers across the bar chart
    val activeMarkers = arrayOf(
        activeProfile.damageNormalized to TerracottaAccent,
        activeProfile.fireRateNormalized to IndustrialYellowBright,
        activeProfile.rangeNormalized to IndustrialCyan,
    )
    activeMarkers.forEach { (norm, col) ->
        val y = baseY - chartH * norm.coerceIn(0.05f, 1f)
        drawLine(
            color = col.copy(alpha = 0.78f),
            start = Offset(padX, y),
            end = Offset(w - padX, y),
            strokeWidth = 1.dp.toPx(),
            cap = StrokeCap.Round,
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 4f), 0f),
        )
    }
}
