package com.example.ui.minimap

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.game.world.DesertWorld
import com.example.game.world.RockEntity
import com.example.game.world.StructureEntity
import com.example.ui.components.IndustrialIconButton
import com.example.ui.components.tacticalPanelBrush
import com.example.ui.components.topSpecularSheen
import com.example.ui.theme.CharcoalBorder
import com.example.ui.theme.CharcoalElevated
import com.example.ui.theme.DesertSandDeep
import com.example.ui.theme.IndustrialCyan
import com.example.ui.theme.IndustrialYellow
import com.example.ui.theme.IndustrialYellowBright
import com.example.ui.theme.OasisTeal
import com.example.ui.theme.OasisTealLight
import com.example.ui.theme.SandstoneCream
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.TerracottaAccent
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Compact live corner minimap following the player with tactical radar rings,
 * FOV cone, and zero overlapping label clutter.
 */
@Composable
fun MinimapWidget(
    world: DesertWorld,
    playerX: Float,
    playerY: Float,
    facingAngleRad: Float,
    hasDiscoveredCairn: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 96.dp,
) {
    val openCd = stringResource(R.string.map_open_cd)
    Surface(
        modifier = modifier
            .size(size)
            .testTag("minimap_widget")
            .semantics { contentDescription = openCd }
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(14.dp),
        color = Color.Transparent,
        border = BorderStroke(1.5.dp, IndustrialYellow.copy(alpha = 0.72f)),
        shadowElevation = 8.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(tacticalPanelBrush(0.92f))
                .topSpecularSheen(),
        ) {
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(4.dp)
                    .clip(RoundedCornerShape(10.dp)),
            ) {
                val localRadiusMeters = 24f
                drawWorldMap(
                    world = world,
                    playerX = playerX,
                    playerY = playerY,
                    facingAngleRad = facingAngleRad,
                    hasDiscoveredCairn = hasDiscoveredCairn,
                    viewCenterX = playerX,
                    viewCenterY = playerY,
                    halfSpanMeters = localRadiusMeters,
                    showPerimeterTicks = false,
                )
            }
            // Minimal North dot badge at top center
            Text(
                text = stringResource(R.string.dir_n),
                color = IndustrialYellowBright,
                fontSize = 9.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 2.dp)
                    .background(SlateObsidian.copy(alpha = 0.88f), CircleShape)
                    .padding(horizontal = 4.dp),
            )
        }
    }
}

/**
 * Responsive full-screen Desert Basin map modal sized cleanly for small and large landscape screens.
 */
@Composable
fun FullMapModal(
    world: DesertWorld,
    playerX: Float,
    playerY: Float,
    facingAngleRad: Float,
    hasDiscoveredCairn: Boolean,
    onClose: () -> Unit,
) {
    BackHandler(onBack = onClose)

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.72f))
            .clickable(onClick = onClose)
            .safeDrawingPadding()
            .padding(14.dp),
        contentAlignment = Alignment.Center,
    ) {
        val maxModalHeight = (maxHeight - 16.dp).coerceAtLeast(220.dp)
        Surface(
            modifier = Modifier
                .widthIn(max = 620.dp)
                .heightIn(max = maxModalHeight)
                .fillMaxWidth()
                .clickable(enabled = false, onClick = {})
                .testTag("full_map_modal"),
            shape = RoundedCornerShape(18.dp),
            color = Color.Transparent,
            border = BorderStroke(1.5.dp, IndustrialYellow.copy(alpha = 0.72f)),
            shadowElevation = 14.dp,
        ) {
            Row(
                modifier = Modifier
                    .background(tacticalPanelBrush())
                    .topSpecularSheen(color = IndustrialYellow.copy(alpha = 0.4f))
                    .padding(14.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Surface(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .fillMaxHeight()
                        .aspectRatio(1f, matchHeightConstraintsFirst = true),
                    shape = RoundedCornerShape(14.dp),
                    color = SlateObsidian,
                    border = BorderStroke(1.2.dp, CharcoalBorder),
                ) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(8.dp)
                            .clip(RoundedCornerShape(8.dp)),
                    ) {
                        val centerX = (world.minX + world.maxX) * 0.5f
                        val centerY = (world.minY + world.maxY) * 0.5f
                        val span = maxOf(world.maxX - world.minX, world.maxY - world.minY) * 0.52f
                        drawWorldMap(
                            world = world,
                            playerX = playerX,
                            playerY = playerY,
                            facingAngleRad = facingAngleRad,
                            hasDiscoveredCairn = hasDiscoveredCairn,
                            viewCenterX = centerX,
                            viewCenterY = centerY,
                            halfSpanMeters = span,
                            showPerimeterTicks = true,
                        )
                    }
                }

                Column(
                    modifier = Modifier.weight(0.68f),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = CharcoalElevated,
                            border = BorderStroke(1.dp, CharcoalBorder),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Explore,
                                    contentDescription = null,
                                    tint = IndustrialYellowBright,
                                    modifier = Modifier.size(15.dp),
                                )
                                Text(
                                    text = "${playerX.toInt()}, ${(-playerY).toInt()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = TextPrimary,
                                    maxLines = 1,
                                )
                            }
                        }

                        IndustrialIconButton(
                            onClick = onClose,
                            label = stringResource(R.string.hud_close),
                            icon = Icons.Filled.Close,
                            tag = "close_full_map_button",
                        )
                    }

                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        LegendDot(color = OasisTeal, label = stringResource(R.string.map_legend_player))
                        LegendDot(color = TerracottaAccent, label = stringResource(R.string.map_legend_landmark))
                        LegendDot(
                            color = if (hasDiscoveredCairn) IndustrialYellowBright else OasisTeal,
                            label = stringResource(R.string.map_legend_discovery),
                        )
                        LegendDot(color = Color(0xFFB78B5E), label = stringResource(R.string.map_legend_structures))
                    }
                }
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            maxLines = 1,
        )
    }
}

private fun DrawScope.drawWorldMap(
    world: DesertWorld,
    playerX: Float,
    playerY: Float,
    facingAngleRad: Float,
    hasDiscoveredCairn: Boolean,
    viewCenterX: Float,
    viewCenterY: Float,
    halfSpanMeters: Float,
    showPerimeterTicks: Boolean,
) {
    val scale = minOf(size.width, size.height) / (halfSpanMeters * 2f)
    val cx = size.width * 0.5f
    val cy = size.height * 0.5f

    fun mapX(wx: Float): Float = cx + (wx - viewCenterX) * scale
    fun mapY(wy: Float): Float = cy + (wy - viewCenterY) * scale

    drawRect(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF5C4734), Color(0xFF3E3022)),
            center = Offset(cx, cy),
            radius = size.maxDimension * 0.72f,
        ),
        topLeft = Offset(mapX(world.minX), mapY(world.minY)),
        size = Size((world.maxX - world.minX) * scale, (world.maxY - world.minY) * scale),
    )

    if (showPerimeterTicks) {
        val gridCol = IndustrialCyan.copy(alpha = 0.08f)
        var gx = -30f
        while (gx <= 30f) {
            drawLine(gridCol, Offset(mapX(gx), mapY(world.minY)), Offset(mapX(gx), mapY(world.maxY)), 1f)
            gx += 10f
        }
        var gy = -40f
        while (gy <= 30f) {
            drawLine(gridCol, Offset(mapX(world.minX), mapY(gy)), Offset(mapX(world.maxX), mapY(gy)), 1f)
            gy += 10f
        }
    } else {
        // Tactical radar range rings inside minimap
        val rMax = minOf(size.width, size.height) * 0.45f
        drawCircle(
            color = IndustrialCyan.copy(alpha = 0.14f),
            radius = rMax * 0.52f,
            center = Offset(cx, cy),
            style = Stroke(width = 1f),
        )
        drawCircle(
            color = IndustrialCyan.copy(alpha = 0.18f),
            radius = rMax * 0.96f,
            center = Offset(cx, cy),
            style = Stroke(width = 1f),
        )
    }

    for (seg in world.pathSegments) {
        drawLine(
            color = Color(0xFF2E2116).copy(alpha = 0.45f),
            start = Offset(mapX(seg.x1), mapY(seg.y1)),
            end = Offset(mapX(seg.x2), mapY(seg.y2)),
            strokeWidth = (seg.width * scale * 1.10f).coerceAtLeast(3.2f),
            cap = StrokeCap.Round,
        )
        drawLine(
            color = DesertSandDeep.copy(alpha = 0.94f),
            start = Offset(mapX(seg.x1), mapY(seg.y1)),
            end = Offset(mapX(seg.x2), mapY(seg.y2)),
            strokeWidth = (seg.width * scale * 0.78f).coerceAtLeast(2.0f),
            cap = StrokeCap.Round,
        )
    }

    for (e in world.entities) {
        if (e is RockEntity) {
            drawOval(
                color = Color(0xFF2A1910).copy(alpha = 0.4f),
                topLeft = Offset(mapX(e.x - e.radiusX) + 1.5f, mapY(e.y - e.radiusY) + 1.5f),
                size = Size(e.radiusX * 2f * scale, e.radiusY * 2f * scale),
            )
            drawOval(
                color = Color(0xFF936243).copy(alpha = 0.92f),
                topLeft = Offset(mapX(e.x - e.radiusX), mapY(e.y - e.radiusY)),
                size = Size(e.radiusX * 2f * scale, e.radiusY * 2f * scale),
            )
        }
    }

    for (e in world.entities) {
        if (e is StructureEntity) {
            drawRect(
                color = Color.Black.copy(alpha = 0.35f),
                topLeft = Offset(mapX(e.bounds.minX) + 2f, mapY(e.bounds.minY) + 2f),
                size = Size(e.width * scale, e.depth * scale),
            )
            drawRect(
                color = if (e.isWalkableUnder) Color(0xFFD6815C) else Color(0xFFEBD0A8),
                topLeft = Offset(mapX(e.bounds.minX), mapY(e.bounds.minY)),
                size = Size(e.width * scale, e.depth * scale),
            )
            drawRect(
                color = Color(0xFF3E291B),
                topLeft = Offset(mapX(e.bounds.minX), mapY(e.bounds.minY)),
                size = Size(e.width * scale, e.depth * scale),
                style = Stroke(width = 1f),
            )
        }
    }

    val lm = world.landmark
    drawRect(
        color = TerracottaAccent,
        topLeft = Offset(mapX(lm.bounds.minX), mapY(lm.bounds.minY)),
        size = Size(lm.width * scale, lm.depth * scale),
    )
    drawRect(
        color = IndustrialYellow.copy(alpha = 0.90f),
        topLeft = Offset(mapX(lm.bounds.minX), mapY(lm.bounds.minY)),
        size = Size(lm.width * scale, lm.depth * scale),
        style = Stroke(width = 1.6f),
    )

    val dp = world.discoveryPoint
    val dpPos = Offset(mapX(dp.x), mapY(dp.y))
    val dpCol = if (hasDiscoveredCairn) IndustrialYellowBright else OasisTealLight
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(dpCol.copy(alpha = 0.55f), Color.Transparent),
            center = dpPos,
            radius = (4.2f * scale).coerceAtLeast(8f),
        ),
        radius = (4.2f * scale).coerceAtLeast(8f),
        center = dpPos,
    )
    drawCircle(color = dpCol, radius = (1.6f * scale).coerceAtLeast(4f), center = dpPos)

    val pPos = Offset(mapX(playerX), mapY(playerY))
    val arrowLen = if (showPerimeterTicks) 11.dp.toPx() else 8.dp.toPx()
    val arrowWidth = arrowLen * 0.62f
    val fx = cos(facingAngleRad)
    val fy = sin(facingAngleRad)
    val rx = -fy
    val ry = fx

    // Subtle directional scanner FOV cone
    val coneRadius = arrowLen * 3.1f
    val fovHalfRad = 0.42f
    val coneLeftAngle = facingAngleRad - fovHalfRad
    val coneRightAngle = facingAngleRad + fovHalfRad
    val conePath = Path().apply {
        moveTo(pPos.x, pPos.y)
        lineTo(pPos.x + cos(coneLeftAngle) * coneRadius, pPos.y + sin(coneLeftAngle) * coneRadius)
        lineTo(pPos.x + cos(coneRightAngle) * coneRadius, pPos.y + sin(coneRightAngle) * coneRadius)
        close()
    }
    drawPath(
        path = conePath,
        brush = Brush.radialGradient(
            colors = listOf(OasisTealLight.copy(alpha = 0.34f), Color.Transparent),
            center = pPos,
            radius = coneRadius,
        ),
    )

    val tip = Offset(pPos.x + fx * arrowLen, pPos.y + fy * arrowLen)
    val left = Offset(pPos.x - fx * arrowLen * 0.55f - rx * arrowWidth, pPos.y - fy * arrowLen * 0.55f - ry * arrowWidth)
    val right = Offset(pPos.x - fx * arrowLen * 0.55f + rx * arrowWidth, pPos.y - fy * arrowLen * 0.55f + ry * arrowWidth)

    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(right.x, right.y)
        lineTo(pPos.x, pPos.y)
        lineTo(left.x, left.y)
        close()
    }
    drawCircle(color = Color.Black.copy(alpha = 0.48f), radius = arrowLen * 0.85f, center = pPos)
    drawPath(path, color = OasisTealLight)
    drawPath(path, color = SandstoneCream, style = Stroke(width = 1.5f))
}
