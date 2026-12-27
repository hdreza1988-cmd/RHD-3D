package com.example.ui.minimap

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.game.world.DesertWorld
import com.example.game.world.RockEntity
import com.example.game.world.StructureEntity
import com.example.ui.theme.DesertSandDeep
import com.example.ui.theme.OasisTeal
import com.example.ui.theme.SandstoneCream
import com.example.ui.theme.SandstoneGold
import com.example.ui.theme.SlateObsidian
import com.example.ui.theme.SlateSurface
import com.example.ui.theme.TerracottaAccent
import kotlin.math.cos
import kotlin.math.sin

/**
 * Compact live corner minimap following the player with accurate world projection
 * and facing direction arrow. Tapping opens the full Desert Basin map.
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
) {
    val openCd = stringResource(R.string.map_open_cd)
    Surface(
        modifier = modifier
            .size(104.dp)
            .testTag("minimap_widget")
            .semantics { contentDescription = openCd }
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        color = SlateObsidian.copy(alpha = 0.84f),
        border = BorderStroke(1.5.dp, SandstoneGold.copy(alpha = 0.6f)),
        shadowElevation = 6.dp,
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            Canvas(modifier = Modifier.fillMaxSize().padding(5.dp)) {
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
            // Tiny North indicator badge
            Text(
                text = stringResource(R.string.dir_n),
                style = MaterialTheme.typography.labelSmall,
                color = SandstoneGold,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .padding(top = 3.dp)
                    .background(SlateObsidian.copy(alpha = 0.72f), CircleShape)
                    .padding(horizontal = 4.dp),
            )
            // Subtle tap hint pill bottom center
            Text(
                text = stringResource(R.string.hud_map).uppercase(),
                style = MaterialTheme.typography.labelSmall,
                color = SandstoneCream.copy(alpha = 0.82f),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 3.dp)
                    .background(SlateObsidian.copy(alpha = 0.72f), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp),
            )
        }
    }
}

/**
 * Full-screen Desert Basin map modal displaying the entire playable sandbox,
 * structures, caravan paths, Red Spire landmark, Sun-Dial Survey Cairn, and player arrow.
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

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.68f))
                .clickable(onClick = onClose)
                .safeDrawingPadding()
                .padding(16.dp),
            contentAlignment = Alignment.Center,
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 680.dp)
                    .fillMaxWidth()
                    .clickable(enabled = false, onClick = {})
                    .testTag("full_map_modal"),
                shape = RoundedCornerShape(22.dp),
                color = SlateSurface,
                border = BorderStroke(1.5.dp, SandstoneGold.copy(alpha = 0.6f)),
                shadowElevation = 12.dp,
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        modifier = Modifier
                            .weight(1f, fill = false)
                            .aspectRatio(1f),
                        shape = RoundedCornerShape(16.dp),
                        color = SlateObsidian,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    ) {
                        Canvas(modifier = Modifier.fillMaxSize().padding(10.dp)) {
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
                        modifier = Modifier.weight(0.75f),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = stringResource(R.string.map_title),
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = stringResource(
                                        R.string.hud_coordinates_fmt,
                                        playerX.toInt(),
                                        (-playerY).toInt(),
                                    ),
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SandstoneGold,
                                )
                            }
                            IconButton(
                                onClick = onClose,
                                modifier = Modifier.testTag("close_full_map_button"),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Close,
                                    contentDescription = stringResource(R.string.hud_close),
                                    tint = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            LegendDot(color = OasisTeal, label = stringResource(R.string.map_legend_player))
                            LegendDot(color = TerracottaAccent, label = stringResource(R.string.map_legend_landmark))
                            LegendDot(
                                color = if (hasDiscoveredCairn) SandstoneGold else OasisTeal,
                                label = stringResource(R.string.map_legend_discovery),
                            )
                            LegendDot(color = Color(0xFFB78B5E), label = stringResource(R.string.map_legend_structures))
                        }

                        Text(
                            text = stringResource(R.string.map_subtitle),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .background(color, CircleShape),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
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

    // Subtle warm desert terrain background rect
    drawRect(
        color = Color(0xFF4F3E2E),
        topLeft = Offset(mapX(world.minX), mapY(world.minY)),
        size = Size((world.maxX - world.minX) * scale, (world.maxY - world.minY) * scale),
    )

    // Subtle coordinate grid lines
    if (showPerimeterTicks) {
        val gridCol = Color.White.copy(alpha = 0.08f)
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
    }

    // Spacious caravan paths
    for (seg in world.pathSegments) {
        drawLine(
            color = DesertSandDeep.copy(alpha = 0.92f),
            start = Offset(mapX(seg.x1), mapY(seg.y1)),
            end = Offset(mapX(seg.x2), mapY(seg.y2)),
            strokeWidth = (seg.width * scale * 0.85f).coerceAtLeast(2.2f),
            cap = StrokeCap.Round,
        )
    }

    // Rocks & rim boulders
    for (e in world.entities) {
        if (e is RockEntity) {
            drawOval(
                color = Color(0xFF835539).copy(alpha = 0.88f),
                topLeft = Offset(mapX(e.x - e.radiusX), mapY(e.y - e.radiusY)),
                size = Size(e.radiusX * 2f * scale, e.radiusY * 2f * scale),
            )
        }
    }

    // Structures
    for (e in world.entities) {
        if (e is StructureEntity) {
            drawRect(
                color = if (e.isWalkableUnder) Color(0xFFD07A55) else Color(0xFFE6C89E),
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

    // Red Spire northern landmark
    val lm = world.landmark
    drawRect(
        color = TerracottaAccent,
        topLeft = Offset(mapX(lm.bounds.minX), mapY(lm.bounds.minY)),
        size = Size(lm.width * scale, lm.depth * scale),
    )
    drawRect(
        color = SandstoneGold.copy(alpha = 0.85f),
        topLeft = Offset(mapX(lm.bounds.minX), mapY(lm.bounds.minY)),
        size = Size(lm.width * scale, lm.depth * scale),
        style = Stroke(width = 1.5f),
    )

    // Discovery Point beacon marker
    val dp = world.discoveryPoint
    val dpPos = Offset(mapX(dp.x), mapY(dp.y))
    val dpCol = if (hasDiscoveredCairn) SandstoneGold else OasisTeal
    drawCircle(color = dpCol.copy(alpha = 0.35f), radius = (3.4f * scale).coerceAtLeast(6f), center = dpPos)
    drawCircle(color = dpCol, radius = (1.6f * scale).coerceAtLeast(3.8f), center = dpPos)

    // Player accurate position + directional chevron arrow
    val pPos = Offset(mapX(playerX), mapY(playerY))
    val arrowLen = if (showPerimeterTicks) 11.dp.toPx() else 8.dp.toPx()
    val arrowWidth = arrowLen * 0.62f
    val fx = cos(facingAngleRad)
    val fy = sin(facingAngleRad)
    val rx = -fy
    val ry = fx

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
    drawCircle(color = Color.Black.copy(alpha = 0.45f), radius = arrowLen * 0.8f, center = pPos)
    drawPath(path, color = OasisTeal)
    drawPath(path, color = SandstoneCream, style = Stroke(width = 1.4f))
}
