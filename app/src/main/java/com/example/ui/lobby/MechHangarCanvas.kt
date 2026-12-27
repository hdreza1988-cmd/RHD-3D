package com.example.ui.lobby

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import com.example.game.character.CharacterArtwork
import com.example.game.character.CharacterPose
import com.example.game.character.FacingDirection8
import com.example.game.character.LocomotionState
import com.example.game.character.MechLoadout
import com.example.game.projection.Projection25D
import com.example.game.render.RenderCache
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalCyan
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-bleed aerial 2.5D Desert Military Outpost diorama + interactive mech courtyard pad.
 * Renders layered sandstone canyon ridges, fortified perimeter walls, tarmac helipad with
 * aircraft, barracks/containers, command bunker, tactical map grid, compass rose watermark,
 * and our live rotatable 3D industrial mech standing in the fortified circular defense pit.
 */
@Composable
fun MechHangarCanvas(
    loadout: MechLoadout,
    facingAngleRad: Float,
    onRotateDelta: (Float) -> Unit,
    zoomMultiplier: Float,
    fullOutpostView: Boolean = true,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val artwork = remember { CharacterArtwork() }
    val projection = remember { Projection25D() }
    val renderCache = remember { RenderCache() }
    val scratchPath = remember { Path() }

    var breathPhase by remember { mutableFloatStateOf(0f) }

    LaunchedEffect(Unit) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    breathPhase = (breathPhase + dt * 2.1f) % (2f * PI.toFloat())
                }
                lastNanos = now
            }
        }
    }

    val idleBob = sin(breathPhase) * 0.018f
    val pose = remember(facingAngleRad, breathPhase, idleBob) {
        CharacterPose(
            facingAngleRad = facingAngleRad,
            facing8 = FacingDirection8.fromAngleRad(facingAngleRad),
            locomotion = LocomotionState.IDLE,
            breathPhase = breathPhase,
            bodyBobMeters = idleBob,
            leftFootContact = 1f,
            rightFootContact = 1f,
        )
    }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            detectHorizontalDragGestures { _, dragAmount ->
                onRotateDelta(dragAmount * 0.011f)
            }
        },
    ) {
        val w = size.width
        val h = size.height

        // Anchor the fortified circular mech pit in left-center for Lobby (clear of top-left header
        // and bottom-left dock) or centered for Modular Garage.
        val pitCx = if (fullOutpostView) w * 0.318f else w * 0.50f
        val pitGroundY = if (fullOutpostView) h * 0.635f else h * 0.77f

        // 1. Warm Sunlit Desert Terrain & Layered Canyon Cliffs
        drawDesertTerrainAndCanyons(w, h, scratchPath)

        // 2. Outpost Compound (helipad, barracks, supply containers, command bunker, roads)
        if (fullOutpostView) {
            drawMilitaryOutpostCompound(w, h, scratchPath)
        } else {
            drawGarageApronContext(w, h, pitCx, pitGroundY)
        }

        // 3. Fortified Circular Defense Pit / Turntable where the Live Mech stands
        drawCircularDefensePit(
            w = w,
            h = h,
            cx = pitCx,
            groundY = pitGroundY,
            facingAngleRad = facingAngleRad,
            fullOutpostView = fullOutpostView,
            path = scratchPath,
        )

        // 4. Configure 2.5D Projection anchored directly at (pitCx, pitGroundY)
        projection.configure(
            viewportWidth = w,
            viewportHeight = h,
            density = density,
            pitchDegrees = 35f,
            zoom = 2.0f,
            cameraX = 0f,
            cameraY = 0f,
        )
        val baseScale = projection.scale * projection.sinPitch
        val worldOffsetX = if (projection.scale > 1e-3f) -(pitCx - projection.centerX) / projection.scale else 0f
        val worldOffsetY = if (baseScale > 1e-3f) -(pitGroundY - projection.centerY) / baseScale else 0f
        projection.configure(
            viewportWidth = w,
            viewportHeight = h,
            density = density,
            pitchDegrees = 35f,
            zoom = 2.0f,
            cameraX = worldOffsetX,
            cameraY = worldOffsetY,
        )
        projection.shadowOffsetXPerMeter = 0.72f
        projection.shadowOffsetYPerMeter = 0.44f

        val targetFrac = if (fullOutpostView) 0.34f else 0.56f
        val currentMechHeightPx = projection.heightToPixels(2.05f).coerceAtLeast(1f)
        val desiredMechHeightPx = (h * targetFrac * zoomMultiplier).coerceIn(68f, h * 0.68f)
        val bayCanvasScale = (desiredMechHeightPx / currentMechHeightPx).coerceIn(0.95f, 3.3f)

        // 5. Render Grounded Shadow + Live Modular 3D Mech inside the Fortified Courtyard
        drawIntoCanvas { composeCanvas ->
            val nativeCanvas = composeCanvas.nativeCanvas
            nativeCanvas.save()
            nativeCanvas.scale(bayCanvasScale, bayCanvasScale, pitCx, pitGroundY)
            artwork.drawShadow(
                canvas = nativeCanvas,
                proj = projection,
                cache = renderCache,
                worldX = 0f,
                worldY = 0f,
                pose = pose,
                drawCastShadow = true,
                drawSoftLayer = true,
                shadowAlphaScale = 0.85f,
                loadout = loadout,
            )
            artwork.drawCharacter(
                canvas = nativeCanvas,
                proj = projection,
                cache = renderCache,
                worldX = 0f,
                worldY = 0f,
                pose = pose,
                silhouetteOnly = false,
                sunDirX = -0.58f,
                sunDirY = -0.32f,
                sunDirZ = 0.74f,
                lightTintColor = AndroidColor.rgb(255, 236, 198),
                nightFactor = 0.04f,
                loadout = loadout,
            )
            nativeCanvas.restore()
        }

        // 6. Tactical Command Map Overlay (fine coordinate grid, compass watermark, edge vignette)
        drawTacticalMapOverlay(w, h, fullOutpostView)
    }
}

private fun DrawScope.drawDesertTerrainAndCanyons(
    w: Float,
    h: Float,
    path: Path,
) {
    // Base desert sandstone & dusty ochre ground gradient
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color(0xFF423627),
                Color(0xFF8C7250),
                Color(0xFFB39468),
                Color(0xFF7D6546),
                Color(0xFF3E3122),
            ),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        ),
    )

    // Distant hazy desert basin ridge along top
    path.reset()
    path.moveTo(0f, 0f)
    path.lineTo(w, 0f)
    path.lineTo(w, h * 0.28f)
    path.lineTo(w * 0.76f, h * 0.20f)
    path.lineTo(w * 0.56f, h * 0.25f)
    path.lineTo(w * 0.36f, h * 0.16f)
    path.lineTo(w * 0.16f, h * 0.22f)
    path.lineTo(0f, h * 0.30f)
    path.close()
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF564734), Color(0xFF8E7452)),
            startY = 0f,
            endY = h * 0.30f,
        ),
    )

    // Layered sunlit canyon mesa ridge along upper-left horizon
    path.reset()
    path.moveTo(0f, h * 0.08f)
    path.lineTo(w * 0.16f, h * 0.11f)
    path.lineTo(w * 0.32f, h * 0.16f)
    path.lineTo(w * 0.48f, h * 0.24f)
    path.lineTo(w * 0.39f, h * 0.35f)
    path.lineTo(w * 0.25f, h * 0.40f)
    path.lineTo(w * 0.14f, h * 0.49f)
    path.lineTo(0f, h * 0.56f)
    path.close()
    drawPath(path = path, color = Color(0xFF4F3E2B))

    // Faceted canyon strata & sunlit sandstone plateau cap
    path.reset()
    path.moveTo(w * 0.03f, h * 0.14f)
    path.lineTo(w * 0.21f, h * 0.14f)
    path.lineTo(w * 0.41f, h * 0.23f)
    path.lineTo(w * 0.33f, h * 0.29f)
    path.lineTo(w * 0.16f, h * 0.31f)
    path.lineTo(w * 0.02f, h * 0.38f)
    path.close()
    drawPath(path = path, color = Color(0xFFAF8E61))

    // Shaded escarpment cliff face & diagonal rock ribs
    path.reset()
    path.moveTo(w * 0.16f, h * 0.31f)
    path.lineTo(w * 0.33f, h * 0.29f)
    path.lineTo(w * 0.41f, h * 0.23f)
    path.lineTo(w * 0.45f, h * 0.27f)
    path.lineTo(w * 0.36f, h * 0.36f)
    path.lineTo(w * 0.14f, h * 0.44f)
    path.close()
    drawPath(path = path, color = Color(0xFF6B5339))

    // Foreground shaded cliff rim in lower-left corner
    path.reset()
    path.moveTo(0f, h * 0.54f)
    path.lineTo(w * 0.14f, h * 0.70f)
    path.lineTo(w * 0.26f, h * 0.88f)
    path.lineTo(w * 0.34f, h)
    path.lineTo(0f, h)
    path.close()
    drawPath(path = path, color = Color(0xFF2B2117))

    // Wind-swept sand dune ripples across lower midground
    for (i in 0..4) {
        val y = h * (0.40f + i * 0.12f)
        drawLine(
            color = Color(0xFFD4B483).copy(alpha = 0.14f),
            start = Offset(w * 0.05f, y),
            end = Offset(w * 0.88f, y - h * 0.09f),
            strokeWidth = 3f,
        )
    }
}

private fun DrawScope.drawMilitaryOutpostCompound(
    w: Float,
    h: Float,
    path: Path,
) {
    // 1. Diagonal Base Access Road running bottom-left to top-right
    path.reset()
    path.moveTo(w * 0.28f, h * 1.0f)
    path.lineTo(w * 0.88f, h * 0.22f)
    path.lineTo(w * 0.96f, h * 0.26f)
    path.lineTo(w * 0.42f, h * 1.0f)
    path.close()
    drawPath(path = path, color = Color(0xFF6B5D4A))

    // 2. Fortified Base Perimeter Wall & Berms
    path.reset()
    path.moveTo(w * 0.12f, h * 0.78f)
    path.lineTo(w * 0.22f, h * 0.46f)
    path.lineTo(w * 0.56f, h * 0.21f)
    path.lineTo(w * 0.92f, h * 0.16f)
    path.lineTo(w * 0.96f, h * 0.56f)
    path.lineTo(w * 0.62f, h * 0.76f)
    drawPath(
        path = path,
        color = Color(0xFF473A2B),
        style = Stroke(width = 5.5f),
    )

    // 3. Upper-Center Tarmac Helipad + Aircraft Silhouettes (matching reference photo!)
    path.reset()
    path.moveTo(w * 0.54f, h * 0.30f)
    path.lineTo(w * 0.78f, h * 0.21f)
    path.lineTo(w * 0.84f, h * 0.30f)
    path.lineTo(w * 0.60f, h * 0.40f)
    path.close()
    drawPath(path = path, color = Color(0xFF565852))
    drawPath(path = path, color = Color(0xFF333530), style = Stroke(width = 2f))

    // Helipad landing circle
    drawOval(
        color = Color(0xFFD8BE86).copy(alpha = 0.50f),
        topLeft = Offset(w * 0.60f, h * 0.265f),
        size = Size(w * 0.085f, h * 0.055f),
        style = Stroke(width = 2f),
    )
    drawOval(
        color = Color(0xFFD8BE86).copy(alpha = 0.40f),
        topLeft = Offset(w * 0.70f, h * 0.235f),
        size = Size(w * 0.075f, h * 0.050f),
        style = Stroke(width = 1.8f),
    )

    // Parked Tiltrotor / Helicopter silhouettes on tarmac
    drawAircraftSilhouette(Offset(w * 0.635f, h * 0.29f), w * 0.032f)
    drawAircraftSilhouette(Offset(w * 0.728f, h * 0.255f), w * 0.028f)

    // 4. Command Bunker & Comms Dish (center-left of compound)
    drawIsometricBlock(
        cx = w * 0.46f,
        cy = h * 0.43f,
        bw = w * 0.068f,
        bh = h * 0.044f,
        elev = h * 0.032f,
        topCol = Color(0xFF8B8D77),
        leftCol = Color(0xFF636552),
        rightCol = Color(0xFF424436),
        shadowCol = Color(0xFF2B2319),
        path = path,
    )
    // Perimeter trench connecting defense pit to bunker
    path.reset()
    path.moveTo(w * 0.36f, h * 0.54f)
    path.lineTo(w * 0.43f, h * 0.47f)
    path.lineTo(w * 0.55f, h * 0.44f)
    drawPath(path = path, color = Color(0xFF4F412F), style = Stroke(width = 4.5f))

    // Radar dish beside command bunker
    drawCircle(
        color = Color(0xFFD8D6CC),
        radius = w * 0.012f,
        center = Offset(w * 0.412f, h * 0.405f),
    )
    drawCircle(
        color = Color(0xFF6A695E),
        radius = w * 0.012f,
        center = Offset(w * 0.412f, h * 0.405f),
        style = Stroke(width = 1.6f),
    )

    // 5. Right-Side Barracks Tents & Olive Supply Containers
    for (row in 0..2) {
        val bx = w * (0.76f + row * 0.055f)
        val by = h * (0.37f + row * 0.055f)
        drawIsometricBlock(
            cx = bx,
            cy = by,
            bw = w * 0.062f,
            bh = h * 0.038f,
            elev = h * 0.026f,
            topCol = Color(0xFFA09978),
            leftCol = Color(0xFF726D54),
            rightCol = Color(0xFF4E4A38),
            shadowCol = Color(0xFF2B241A),
            path = path,
        )
    }
    for (i in 0..3) {
        val cx = w * (0.65f + i * 0.042f)
        val cy = h * (0.45f + i * 0.036f)
        drawIsometricBlock(
            cx = cx,
            cy = cy,
            bw = w * 0.040f,
            bh = h * 0.024f,
            elev = h * 0.022f,
            topCol = Color(0xFF72785C),
            leftCol = Color(0xFF515641),
            rightCol = Color(0xFF363A2B),
            shadowCol = Color(0xFF251F16),
            path = path,
        )
    }

    // 6. Armored Patrol Vehicles along base avenue
    drawIsometricBlock(
        cx = w * 0.58f,
        cy = h * 0.52f,
        bw = w * 0.030f,
        bh = h * 0.018f,
        elev = h * 0.016f,
        topCol = Color(0xFF948768),
        leftCol = Color(0xFF665D47),
        rightCol = Color(0xFF423C2D),
        shadowCol = Color(0xFF241E16),
        path = path,
    )
    drawIsometricBlock(
        cx = w * 0.70f,
        cy = h * 0.57f,
        bw = w * 0.030f,
        bh = h * 0.018f,
        elev = h * 0.016f,
        topCol = Color(0xFF877D60),
        leftCol = Color(0xFF5D5642),
        rightCol = Color(0xFF3D382B),
        shadowCol = Color(0xFF241E16),
        path = path,
    )
}

private fun DrawScope.drawGarageApronContext(
    w: Float,
    h: Float,
    cx: Float,
    groundY: Float,
) {
    // Subtle dark tactical spotlight glow framing the centered Mech inside Modular Garage
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                TacticalAmber.copy(alpha = 0.24f),
                TacticalCyan.copy(alpha = 0.06f),
                Color.Transparent,
            ),
            center = Offset(cx, groundY - h * 0.26f),
            radius = w.coerceAtLeast(h) * 0.58f,
        ),
        center = Offset(cx, groundY - h * 0.26f),
        radius = w.coerceAtLeast(h) * 0.58f,
    )
}

private fun DrawScope.drawCircularDefensePit(
    w: Float,
    h: Float,
    cx: Float,
    groundY: Float,
    facingAngleRad: Float,
    fullOutpostView: Boolean,
    path: Path,
) {
    val rx = if (fullOutpostView) (w * 0.165f) else (w * 0.34f).coerceAtMost(h * 0.52f)
    val ry = rx * 0.45f

    // Outer stepped sandbag/earthen berm ring
    drawOval(
        color = Color(0xFF4B3D2C),
        topLeft = Offset(cx - rx * 1.28f, groundY - ry * 1.24f),
        size = Size(rx * 2.56f, ry * 2.48f),
    )
    drawOval(
        color = Color(0xFFA98C62),
        topLeft = Offset(cx - rx * 1.18f, groundY - ry * 1.15f),
        size = Size(rx * 2.36f, ry * 2.30f),
        style = Stroke(width = if (fullOutpostView) 5f else 4f),
    )

    // Packed circular courtyard concrete pad
    drawOval(
        color = Color(0xFF6B5D4A),
        topLeft = Offset(cx - rx, groundY - ry),
        size = Size(rx * 2f, ry * 2f),
    )
    drawOval(
        color = Color(0xFF423629),
        topLeft = Offset(cx - rx * 0.84f, groundY - ry * 0.84f),
        size = Size(rx * 1.68f, ry * 1.68f),
    )

    // Amber tactical sector border + inner cyan calibration ring
    drawOval(
        color = TacticalAmber.copy(alpha = 0.62f),
        topLeft = Offset(cx - rx * 0.86f, groundY - ry * 0.86f),
        size = Size(rx * 1.72f, ry * 1.72f),
        style = Stroke(width = 2.2f),
    )
    drawOval(
        color = TacticalCyan.copy(alpha = 0.35f),
        topLeft = Offset(cx - rx * 0.62f, groundY - ry * 0.62f),
        size = Size(rx * 1.24f, ry * 1.24f),
        style = Stroke(width = 1.4f),
    )

    // Rotating 8-point bearing tick marks showing mech facing on pad
    for (i in 0 until 8) {
        val a = facingAngleRad + i * (PI.toFloat() * 0.25f)
        val ca = cos(a)
        val sa = sin(a)
        drawLine(
            color = if (i == 0) TacticalAmber else Color(0xFFEBD2A6).copy(alpha = 0.45f),
            start = Offset(cx + ca * rx * 0.68f, groundY + sa * ry * 0.68f),
            end = Offset(cx + ca * rx * 0.84f, groundY + sa * ry * 0.84f),
            strokeWidth = if (i == 0) 3.5f else 1.8f,
        )
    }

    // Forward chevron arrow on courtyard floor
    path.reset()
    path.moveTo(cx + cos(facingAngleRad) * rx * 0.56f, groundY + sin(facingAngleRad) * ry * 0.56f)
    path.lineTo(cx + cos(facingAngleRad + 0.26f) * rx * 0.40f, groundY + sin(facingAngleRad + 0.26f) * ry * 0.40f)
    path.lineTo(cx + cos(facingAngleRad - 0.26f) * rx * 0.40f, groundY + sin(facingAngleRad - 0.26f) * ry * 0.40f)
    path.close()
    drawPath(path = path, color = TacticalAmber.copy(alpha = 0.55f))
}

private fun DrawScope.drawIsometricBlock(
    cx: Float,
    cy: Float,
    bw: Float,
    bh: Float,
    elev: Float,
    topCol: Color,
    leftCol: Color,
    rightCol: Color,
    shadowCol: Color,
    path: Path,
) {
    val hw = bw * 0.5f
    val hh = bh * 0.5f

    // Ground cast shadow shifted lower-right
    path.reset()
    path.moveTo(cx, cy + hh)
    path.lineTo(cx + hw + elev * 0.75f, cy + elev * 0.35f)
    path.lineTo(cx + elev * 0.75f, cy - hh + elev * 0.35f)
    path.lineTo(cx + hw, cy)
    path.close()
    drawPath(path = path, color = shadowCol.copy(alpha = 0.46f))

    // Left front wall (ground base up to roof edge)
    path.reset()
    path.moveTo(cx - hw, cy)
    path.lineTo(cx, cy + hh)
    path.lineTo(cx, cy + hh - elev)
    path.lineTo(cx - hw, cy - elev)
    path.close()
    drawPath(path = path, color = leftCol)

    // Right shaded wall (ground base up to roof edge)
    path.reset()
    path.moveTo(cx, cy + hh)
    path.lineTo(cx + hw, cy)
    path.lineTo(cx + hw, cy - elev)
    path.lineTo(cx, cy + hh - elev)
    path.close()
    drawPath(path = path, color = rightCol)

    // Sunlit roof diamond
    path.reset()
    path.moveTo(cx, cy - hh - elev)
    path.lineTo(cx + hw, cy - elev)
    path.lineTo(cx, cy + hh - elev)
    path.lineTo(cx - hw, cy - elev)
    path.close()
    drawPath(path = path, color = topCol)
    drawPath(path = path, color = rightCol.copy(alpha = 0.7f), style = Stroke(width = 1.1f))
}

private fun DrawScope.drawAircraftSilhouette(
    center: Offset,
    radius: Float,
) {
    // Cast shadow + dark fuselage + rotor cross
    drawLine(
        color = Color(0xFF1F2220),
        start = Offset(center.x - radius * 0.85f, center.y + radius * 0.25f),
        end = Offset(center.x + radius * 0.85f, center.y - radius * 0.25f),
        strokeWidth = radius * 0.24f,
    )
    drawLine(
        color = Color(0xFF2B2F2B).copy(alpha = 0.72f),
        start = Offset(center.x - radius * 0.9f, center.y - radius * 0.7f),
        end = Offset(center.x + radius * 0.9f, center.y + radius * 0.7f),
        strokeWidth = 2.2f,
    )
    drawLine(
        color = Color(0xFF2B2F2B).copy(alpha = 0.72f),
        start = Offset(center.x - radius * 0.7f, center.y + radius * 0.9f),
        end = Offset(center.x + radius * 0.7f, center.y - radius * 0.9f),
        strokeWidth = 2.2f,
    )
}

private fun DrawScope.drawTacticalMapOverlay(
    w: Float,
    h: Float,
    fullOutpostView: Boolean,
) {
    // Subtle military map coordinate grid lines across the scene
    val step = (w / 14f).coerceAtLeast(44f)
    val gridColor = Color.White.copy(alpha = 0.045f)
    var gx = step
    while (gx < w) {
        drawLine(color = gridColor, start = Offset(gx, 0f), end = Offset(gx, h), strokeWidth = 1f)
        gx += step
    }
    var gy = step
    while (gy < h) {
        drawLine(color = gridColor, start = Offset(0f, gy), end = Offset(w, gy), strokeWidth = 1f)
        gy += step
    }

    if (fullOutpostView) {
        // Faint tactical compass rose watermark behind top-left title block (as in photo)
        val compassCenter = Offset(w * 0.068f, h * 0.285f)
        val compassR = (h * 0.075f).coerceIn(22f, 42f)
        val compassColor = Color.Black.copy(alpha = 0.24f)
        drawCircle(color = compassColor, radius = compassR, center = compassCenter, style = Stroke(width = 1.4f))
        drawCircle(color = compassColor, radius = compassR * 0.55f, center = compassCenter, style = Stroke(width = 1f))
        drawLine(
            color = compassColor,
            start = Offset(compassCenter.x - compassR * 1.25f, compassCenter.y),
            end = Offset(compassCenter.x + compassR * 1.25f, compassCenter.y),
            strokeWidth = 1.2f,
        )
        drawLine(
            color = compassColor,
            start = Offset(compassCenter.x, compassCenter.y - compassR * 1.25f),
            end = Offset(compassCenter.x, compassCenter.y + compassR * 1.25f),
            strokeWidth = 1.2f,
        )

        // Subtle warm spotlight cone in upper-right outpost sector (as seen under top-right pill)
        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(TacticalAmber.copy(alpha = 0.16f), Color.Transparent),
                center = Offset(w * 0.87f, h * 0.23f),
                radius = w * 0.14f,
            ),
            center = Offset(w * 0.87f, h * 0.23f),
            radius = w * 0.14f,
        )
    }

    // Subtle dark edge vignette ensuring razor-sharp foreground HUD legibility
    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Black.copy(alpha = 0.42f),
                Color.Transparent,
                Color.Transparent,
                Color.Black.copy(alpha = 0.54f),
            ),
        ),
    )
}
