package com.example.ui.lobby

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.example.game.character.CharacterPose
import com.example.game.character.FacingDirection8
import com.example.game.character.LocomotionState
import com.example.game.character.MechLoadout
import com.example.game.gpu.MechRenderBridge
import com.example.game.projection.Projection25D
import com.example.game.render.RenderCache
import com.example.game.settings.QualityPreset
import com.example.ui.theme.TacticalAmber
import com.example.ui.theme.TacticalCyan
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-bleed aerial 2.5D Desert Military Outpost diorama + interactive armored mech bay.
 * Renders multi-strata canyon ridges with atmospheric haze, fortified perimeter walls,
 * concrete tarmac helipad with marked VTOL gunships, barracks/containers, command bunker
 * with live sweeping radar dish, armored patrol trucks, volumetric gantry spotlights,
 * riveted hazard-chevron turntable pit, and our live rotatable 3D industrial mech.
 */
@Composable
fun MechHangarCanvas(
    loadout: MechLoadout,
    facingAngleRad: Float,
    onRotateDelta: (Float) -> Unit,
    zoomMultiplier: Float,
    fullOutpostView: Boolean = true,
    quality: QualityPreset = QualityPreset.HIGH,
    modifier: Modifier = Modifier,
) {
    val density = LocalDensity.current.density
    val mechBridge = remember { MechRenderBridge() }
    val projection = remember { Projection25D() }
    val renderCache = remember { RenderCache() }
    val scratchPath = remember { Path() }

    DisposableEffect(mechBridge) {
        onDispose { mechBridge.release() }
    }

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

        // 1. Warm Sunlit Desert Terrain & Multi-Strata Canyon Cliffs
        drawDesertTerrainAndCanyons(w, h, scratchPath)

        // 2. Outpost Compound (helipad, VTOLs, barracks, supply containers, bunker, patrol trucks)
        if (fullOutpostView) {
            drawMilitaryOutpostCompound(w, h, breathPhase, scratchPath)
        } else {
            drawGarageApronContext(w, h, pitCx, pitGroundY, breathPhase, scratchPath)
        }

        // 3. Fortified Circular Defense Turntable Pit where the Live Mech stands
        drawCircularDefensePit(
            w = w,
            h = h,
            cx = pitCx,
            groundY = pitGroundY,
            facingAngleRad = facingAngleRad,
            animPhase = breathPhase,
            fullOutpostView = fullOutpostView,
            path = scratchPath,
        )

        // Volumetric gantry spotlights framing the mech turntable
        drawTurntableSpotlightCones(w, h, pitCx, pitGroundY, fullOutpostView, scratchPath)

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

        // 5. Render Grounded Shadow + Live GPU-Rendered 3D Mech with PBR lighting
        drawIntoCanvas { composeCanvas ->
            val nativeCanvas = composeCanvas.nativeCanvas
            nativeCanvas.save()
            nativeCanvas.scale(bayCanvasScale, bayCanvasScale, pitCx, pitGroundY)
            mechBridge.drawShadow(
                canvas = nativeCanvas,
                proj = projection,
                cache = renderCache,
                worldX = 0f,
                worldY = 0f,
                pose = pose,
                drawCastShadow = true,
                drawSoftLayer = true,
                shadowAlphaScale = 0.88f,
                loadout = loadout,
            )
            mechBridge.drawMech(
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
                quality = quality,
                extraScaleFactor = bayCanvasScale,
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
    // Richer sunlit desert sandstone & dusty ochre terrain gradient
    drawRect(
        brush = Brush.linearGradient(
            colors = listOf(
                Color(0xFF3E3124),
                Color(0xFF8E724F),
                Color(0xFFB99A6E),
                Color(0xFF826847),
                Color(0xFF33271B),
            ),
            start = Offset(0f, 0f),
            end = Offset(w, h),
        ),
    )

    // Distant hazy desert basin mesa ridge along top with warm golden horizon mist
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
            colors = listOf(Color(0xFF4F402E), Color(0xFF937754)),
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
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(Color(0xFF5A4530), Color(0xFF423222)),
            startY = h * 0.08f,
            endY = h * 0.56f,
        ),
    )

    // Faceted canyon strata & sunlit sandstone plateau cap
    path.reset()
    path.moveTo(w * 0.03f, h * 0.14f)
    path.lineTo(w * 0.21f, h * 0.14f)
    path.lineTo(w * 0.41f, h * 0.23f)
    path.lineTo(w * 0.33f, h * 0.29f)
    path.lineTo(w * 0.16f, h * 0.31f)
    path.lineTo(w * 0.02f, h * 0.38f)
    path.close()
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFFC29F70), Color(0xFF9F7E54)),
            start = Offset(w * 0.02f, h * 0.14f),
            end = Offset(w * 0.41f, h * 0.38f),
        ),
    )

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
    drawPath(path = path, color = Color(0xFF281E14))

    // Wind-swept sand dune ripples & warm sunlit dune crests
    for (i in 0..4) {
        val y = h * (0.40f + i * 0.12f)
        drawLine(
            color = Color(0xFFDFC191).copy(alpha = 0.16f),
            start = Offset(w * 0.05f, y),
            end = Offset(w * 0.88f, y - h * 0.09f),
            strokeWidth = 3.2f,
        )
        drawLine(
            color = Color(0xFF423120).copy(alpha = 0.12f),
            start = Offset(w * 0.05f, y + 3f),
            end = Offset(w * 0.88f, y - h * 0.09f + 3f),
            strokeWidth = 2.0f,
        )
    }
}

private fun DrawScope.drawMilitaryOutpostCompound(
    w: Float,
    h: Float,
    animPhase: Float,
    path: Path,
) {
    // 1. Diagonal Base Access Road with dual worn tire tracks
    path.reset()
    path.moveTo(w * 0.28f, h * 1.0f)
    path.lineTo(w * 0.88f, h * 0.22f)
    path.lineTo(w * 0.96f, h * 0.26f)
    path.lineTo(w * 0.42f, h * 1.0f)
    path.close()
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF635543), Color(0xFF756651)),
            start = Offset(w * 0.28f, h),
            end = Offset(w * 0.92f, h * 0.24f),
        ),
    )
    drawLine(
        color = Color(0xFFEBD2A6).copy(alpha = 0.16f),
        start = Offset(w * 0.35f, h),
        end = Offset(w * 0.92f, h * 0.24f),
        strokeWidth = 1.6f,
    )

    // 2. Fortified Base Perimeter Wall & Berms + warm perimeter floodlight beacons
    path.reset()
    path.moveTo(w * 0.12f, h * 0.78f)
    path.lineTo(w * 0.22f, h * 0.46f)
    path.lineTo(w * 0.56f, h * 0.21f)
    path.lineTo(w * 0.92f, h * 0.16f)
    path.lineTo(w * 0.96f, h * 0.56f)
    path.lineTo(w * 0.62f, h * 0.76f)
    drawPath(path = path, color = Color(0xFF3E3224), style = Stroke(width = 7f))
    drawPath(path = path, color = Color(0xFF6B5842), style = Stroke(width = 2.6f))

    val beaconPts = arrayOf(
        Offset(w * 0.22f, h * 0.46f),
        Offset(w * 0.56f, h * 0.21f),
        Offset(w * 0.92f, h * 0.16f),
        Offset(w * 0.96f, h * 0.56f),
    )
    for (pt in beaconPts) {
        drawCircle(color = TacticalAmber.copy(alpha = 0.26f), radius = w * 0.011f, center = pt)
        drawCircle(color = TacticalAmber, radius = 2.5f, center = pt)
    }

    // 3. Upper-Center Tarmac Helipad + Painted Landing Pads + Detailed VTOL Gunships
    path.reset()
    path.moveTo(w * 0.54f, h * 0.30f)
    path.lineTo(w * 0.78f, h * 0.21f)
    path.lineTo(w * 0.84f, h * 0.30f)
    path.lineTo(w * 0.60f, h * 0.40f)
    path.close()
    drawPath(
        path = path,
        brush = Brush.linearGradient(
            colors = listOf(Color(0xFF4F534D), Color(0xFF62655E)),
            start = Offset(w * 0.54f, h * 0.30f),
            end = Offset(w * 0.84f, h * 0.30f),
        ),
    )
    drawPath(path = path, color = Color(0xFF2B2D28), style = Stroke(width = 2.4f))

    // Helipad landing rings + painted "H" markings
    drawHelipadCircle(Offset(w * 0.642f, h * 0.292f), w * 0.042f, h * 0.027f)
    drawHelipadCircle(Offset(w * 0.737f, h * 0.260f), w * 0.037f, h * 0.025f)

    // Detailed Parked Tiltrotor / Helicopter Gunships with canopy glass & rotor blur
    drawDetailedAircraft(Offset(w * 0.635f, h * 0.29f), w * 0.033f, animPhase, path)
    drawDetailedAircraft(Offset(w * 0.728f, h * 0.255f), w * 0.029f, animPhase + 1.4f, path)

    // 4. Command Bunker with glowing slit windows + Live Radar Dish Sweep
    drawIsometricBlock(
        cx = w * 0.46f,
        cy = h * 0.43f,
        bw = w * 0.072f,
        bh = h * 0.046f,
        elev = h * 0.034f,
        topCol = Color(0xFF8E917A),
        leftCol = Color(0xFF636552),
        rightCol = Color(0xFF424436),
        shadowCol = Color(0xFF261E15),
        path = path,
    )
    // Illuminated tactical command strip along bunker facade
    drawLine(
        color = TacticalCyan.copy(alpha = 0.80f),
        start = Offset(w * 0.432f, h * 0.418f),
        end = Offset(w * 0.454f, h * 0.430f),
        strokeWidth = 2.6f,
    )

    // Perimeter trench connecting defense pit to bunker
    path.reset()
    path.moveTo(w * 0.36f, h * 0.54f)
    path.lineTo(w * 0.43f, h * 0.47f)
    path.lineTo(w * 0.55f, h * 0.44f)
    drawPath(path = path, color = Color(0xFF4A3D2C), style = Stroke(width = 5f))

    // Radar dish with animated rotating sweep beam
    val radarCenter = Offset(w * 0.412f, h * 0.405f)
    val radarR = w * 0.013f
    drawCircle(color = Color(0xFFDEDCD2), radius = radarR, center = radarCenter)
    drawCircle(color = Color(0xFF5D5C52), radius = radarR, center = radarCenter, style = Stroke(width = 1.8f))
    val sweepAng = animPhase * 1.1f
    val beamLen = radarR * 2.4f
    path.reset()
    path.moveTo(radarCenter.x, radarCenter.y)
    path.lineTo(radarCenter.x + cos(sweepAng - 0.32f) * beamLen, radarCenter.y + sin(sweepAng - 0.32f) * beamLen * 0.72f)
    path.lineTo(radarCenter.x + cos(sweepAng + 0.32f) * beamLen, radarCenter.y + sin(sweepAng + 0.32f) * beamLen * 0.72f)
    path.close()
    drawPath(path = path, color = TacticalCyan.copy(alpha = 0.24f))

    // 5. Right-Side Barracks & Olive Supply Containers with rib corrugation
    for (row in 0..2) {
        val bx = w * (0.76f + row * 0.055f)
        val by = h * (0.37f + row * 0.055f)
        drawIsometricBlock(
            cx = bx,
            cy = by,
            bw = w * 0.062f,
            bh = h * 0.038f,
            elev = h * 0.026f,
            topCol = Color(0xFFA59D7C),
            leftCol = Color(0xFF726D54),
            rightCol = Color(0xFF4E4A38),
            shadowCol = Color(0xFF282117),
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
            topCol = Color(0xFF788062),
            leftCol = Color(0xFF515641),
            rightCol = Color(0xFF363A2B),
            shadowCol = Color(0xFF231D15),
            path = path,
        )
    }

    // 6. Armored Patrol Vehicles along base avenue with cabin glass & headlamps
    drawPatrolVehicle(Offset(w * 0.58f, h * 0.52f), w * 0.032f, h * 0.018f, h * 0.016f, path)
    drawPatrolVehicle(Offset(w * 0.70f, h * 0.57f), w * 0.032f, h * 0.018f, h * 0.016f, path)
}

private fun DrawScope.drawHelipadCircle(
    center: Offset,
    rx: Float,
    ry: Float,
) {
    drawOval(
        color = Color(0xFFE0C384).copy(alpha = 0.58f),
        topLeft = Offset(center.x - rx, center.y - ry),
        size = Size(rx * 2f, ry * 2f),
        style = Stroke(width = 2.2f),
    )
    // "H" marker lines inside pad
    val hx = rx * 0.34f
    val hy = ry * 0.36f
    val markColor = Color(0xFFE0C384).copy(alpha = 0.45f)
    drawLine(markColor, Offset(center.x - hx, center.y - hy), Offset(center.x - hx, center.y + hy), strokeWidth = 2f)
    drawLine(markColor, Offset(center.x + hx, center.y - hy), Offset(center.x + hx, center.y + hy), strokeWidth = 2f)
    drawLine(markColor, Offset(center.x - hx, center.y), Offset(center.x + hx, center.y), strokeWidth = 2f)
}

private fun DrawScope.drawDetailedAircraft(
    center: Offset,
    radius: Float,
    animPhase: Float,
    path: Path,
) {
    // Ground shadow
    drawLine(
        color = Color(0xFF1A1D1B).copy(alpha = 0.52f),
        start = Offset(center.x - radius * 0.85f + 4f, center.y + radius * 0.30f + 5f),
        end = Offset(center.x + radius * 0.85f + 4f, center.y - radius * 0.20f + 5f),
        strokeWidth = radius * 0.26f,
    )
    // Tail boom + main gunship fuselage
    drawLine(
        color = Color(0xFF282D2A),
        start = Offset(center.x - radius * 0.90f, center.y + radius * 0.26f),
        end = Offset(center.x + radius * 0.82f, center.y - radius * 0.24f),
        strokeWidth = radius * 0.26f,
    )
    // Sunlit spine highlight & tinted cockpit canopy glass
    drawLine(
        color = Color(0xFF4F5A54),
        start = Offset(center.x - radius * 0.35f, center.y + radius * 0.08f),
        end = Offset(center.x + radius * 0.65f, center.y - radius * 0.21f),
        strokeWidth = radius * 0.14f,
    )
    drawCircle(
        color = Color(0xFF38BDF8).copy(alpha = 0.72f),
        radius = radius * 0.14f,
        center = Offset(center.x + radius * 0.45f, center.y - radius * 0.14f),
    )
    // Subtle translucent spinning rotor disc halo
    drawCircle(
        color = Color(0xFFCBD5E1).copy(alpha = 0.14f),
        radius = radius * 0.95f,
        center = center,
    )
    val rotA = animPhase * 2.5f
    for (b in 0..1) {
        val a = rotA + b * (PI.toFloat() * 0.5f)
        val dx = cos(a) * radius * 0.95f
        val dy = sin(a) * radius * 0.58f
        drawLine(
            color = Color(0xFF94A3B8).copy(alpha = 0.55f),
            start = Offset(center.x - dx, center.y - dy),
            end = Offset(center.x + dx, center.y + dy),
            strokeWidth = 2.0f,
        )
    }
    @Suppress("UNUSED_EXPRESSION")
    path
}

private fun DrawScope.drawPatrolVehicle(
    center: Offset,
    bw: Float,
    bh: Float,
    elev: Float,
    path: Path,
) {
    drawIsometricBlock(
        cx = center.x,
        cy = center.y,
        bw = bw,
        bh = bh,
        elev = elev,
        topCol = Color(0xFF988B6C),
        leftCol = Color(0xFF665D47),
        rightCol = Color(0xFF423C2D),
        shadowCol = Color(0xFF241E16),
        path = path,
    )
    // Windshield + twin warm headlamp glow
    drawCircle(
        color = TacticalCyan.copy(alpha = 0.55f),
        radius = bw * 0.10f,
        center = Offset(center.x - bw * 0.16f, center.y - elev * 0.5f),
    )
    drawCircle(
        color = TacticalAmber.copy(alpha = 0.72f),
        radius = bw * 0.12f,
        center = Offset(center.x + bw * 0.42f, center.y - elev * 0.25f),
    )
}

private fun DrawScope.drawGarageApronContext(
    w: Float,
    h: Float,
    cx: Float,
    groundY: Float,
    animPhase: Float,
    path: Path,
) {
    // Rich armored hangar bay floor spotlight & subtle deck ribs
    val bayRadius = w.coerceAtLeast(h) * 0.62f
    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(
                TacticalAmber.copy(alpha = 0.26f),
                TacticalCyan.copy(alpha = 0.08f),
                Color.Transparent,
            ),
            center = Offset(cx, groundY - h * 0.26f),
            radius = bayRadius,
        ),
        center = Offset(cx, groundY - h * 0.26f),
        radius = bayRadius,
    )
    // Subtle angled steel gantry deck beams framing the bay floor
    val deckAlpha = 0.12f + 0.03f * sin(animPhase)
    for (side in -1..1 step 2) {
        drawLine(
            color = TacticalCyan.copy(alpha = deckAlpha),
            start = Offset(cx + side * w * 0.46f, h * 0.12f),
            end = Offset(cx + side * w * 0.16f, groundY),
            strokeWidth = 2.2f,
        )
    }
    @Suppress("UNUSED_EXPRESSION")
    path
}

private fun DrawScope.drawCircularDefensePit(
    w: Float,
    h: Float,
    cx: Float,
    groundY: Float,
    facingAngleRad: Float,
    animPhase: Float,
    fullOutpostView: Boolean,
    path: Path,
) {
    val rx = if (fullOutpostView) (w * 0.165f) else (w * 0.34f).coerceAtMost(h * 0.52f)
    val ry = rx * 0.45f

    // Outer stepped sandbag / earthen berm ring
    drawOval(
        color = Color(0xFF423526),
        topLeft = Offset(cx - rx * 1.28f, groundY - ry * 1.24f),
        size = Size(rx * 2.56f, ry * 2.48f),
    )
    drawOval(
        color = Color(0xFFB39468),
        topLeft = Offset(cx - rx * 1.18f, groundY - ry * 1.15f),
        size = Size(rx * 2.36f, ry * 2.30f),
        style = Stroke(width = if (fullOutpostView) 5.5f else 4.2f),
    )

    // Packed circular courtyard steel/concrete turntable pad with radial spotlight falloff
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF7D6D58), Color(0xFF544738)),
            center = Offset(cx, groundY),
            radius = rx,
        ),
        topLeft = Offset(cx - rx, groundY - ry),
        size = Size(rx * 2f, ry * 2f),
    )
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF4B3E30), Color(0xFF2B2219)),
            center = Offset(cx, groundY),
            radius = rx * 0.85f,
        ),
        topLeft = Offset(cx - rx * 0.84f, groundY - ry * 0.84f),
        size = Size(rx * 1.68f, ry * 1.68f),
    )

    // Painted industrial caution chevron arcs around the turntable lip
    for (seg in 0 until 8) {
        val startDeg = seg * 45f + 8f
        drawArc(
            color = if (seg % 2 == 0) TacticalAmber.copy(alpha = 0.52f) else Color(0xFF1F2226).copy(alpha = 0.72f),
            startAngle = startDeg,
            sweepAngle = 22f,
            useCenter = false,
            topLeft = Offset(cx - rx * 0.93f, groundY - ry * 0.93f),
            size = Size(rx * 1.86f, ry * 1.86f),
            style = Stroke(width = if (fullOutpostView) 3.4f else 4.2f),
        )
    }

    // Amber tactical sector border + pulsing holographic cyan calibration ring
    val cyanAlpha = 0.34f + 0.14f * sin(animPhase * 1.8f)
    drawOval(
        color = TacticalAmber.copy(alpha = 0.72f),
        topLeft = Offset(cx - rx * 0.86f, groundY - ry * 0.86f),
        size = Size(rx * 1.72f, ry * 1.72f),
        style = Stroke(width = 2.4f),
    )
    drawOval(
        color = TacticalCyan.copy(alpha = cyanAlpha),
        topLeft = Offset(cx - rx * 0.62f, groundY - ry * 0.62f),
        size = Size(rx * 1.24f, ry * 1.24f),
        style = Stroke(width = 1.6f),
    )

    // Rotating 8-point bearing tick marks showing mech facing on pad
    for (i in 0 until 8) {
        val a = facingAngleRad + i * (PI.toFloat() * 0.25f)
        val ca = cos(a)
        val sa = sin(a)
        drawLine(
            color = if (i == 0) TacticalAmber else Color(0xFFEBD2A6).copy(alpha = 0.50f),
            start = Offset(cx + ca * rx * 0.68f, groundY + sa * ry * 0.68f),
            end = Offset(cx + ca * rx * 0.84f, groundY + sa * ry * 0.84f),
            strokeWidth = if (i == 0) 3.8f else 1.8f,
        )
    }

    // Forward chevron arrow on courtyard floor
    path.reset()
    path.moveTo(cx + cos(facingAngleRad) * rx * 0.56f, groundY + sin(facingAngleRad) * ry * 0.56f)
    path.lineTo(cx + cos(facingAngleRad + 0.26f) * rx * 0.40f, groundY + sin(facingAngleRad + 0.26f) * ry * 0.40f)
    path.lineTo(cx + cos(facingAngleRad - 0.26f) * rx * 0.40f, groundY + sin(facingAngleRad - 0.26f) * ry * 0.40f)
    path.close()
    drawPath(path = path, color = TacticalAmber.copy(alpha = 0.68f))
}

private fun DrawScope.drawTurntableSpotlightCones(
    w: Float,
    h: Float,
    pitCx: Float,
    pitGroundY: Float,
    fullOutpostView: Boolean,
    path: Path,
) {
    val coneHalf = if (fullOutpostView) w * 0.14f else w * 0.22f
    val topY = 0f
    // Warm left-top spotlight beam onto mech turntable
    path.reset()
    path.moveTo((pitCx - coneHalf * 1.4f).coerceAtLeast(0f), topY)
    path.lineTo((pitCx - coneHalf * 0.6f).coerceAtLeast(0f), topY)
    path.lineTo(pitCx + coneHalf * 0.9f, pitGroundY)
    path.lineTo(pitCx - coneHalf * 0.9f, pitGroundY)
    path.close()
    drawPath(
        path = path,
        brush = Brush.verticalGradient(
            colors = listOf(
                TacticalAmber.copy(alpha = 0.12f),
                TacticalAmber.copy(alpha = 0.03f),
                Color.Transparent,
            ),
            startY = 0f,
            endY = pitGroundY,
        ),
    )

    // Subtle cool cyan fill cone from upper-right gantry inside Garage view
    if (!fullOutpostView) {
        path.reset()
        path.moveTo((pitCx + coneHalf * 0.7f).coerceAtMost(w), topY)
        path.lineTo((pitCx + coneHalf * 1.4f).coerceAtMost(w), topY)
        path.lineTo(pitCx + coneHalf * 0.9f, pitGroundY)
        path.lineTo(pitCx - coneHalf * 0.5f, pitGroundY)
        path.close()
        drawPath(
            path = path,
            brush = Brush.verticalGradient(
                colors = listOf(
                    TacticalCyan.copy(alpha = 0.10f),
                    TacticalCyan.copy(alpha = 0.02f),
                    Color.Transparent,
                ),
                startY = 0f,
                endY = pitGroundY,
            ),
        )
    }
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

    path.reset()
    path.moveTo(cx, cy + hh)
    path.lineTo(cx + hw + elev * 0.75f, cy + elev * 0.35f)
    path.lineTo(cx + elev * 0.75f, cy - hh + elev * 0.35f)
    path.lineTo(cx + hw, cy)
    path.close()
    drawPath(path = path, color = shadowCol.copy(alpha = 0.48f))

    path.reset()
    path.moveTo(cx - hw, cy)
    path.lineTo(cx, cy + hh)
    path.lineTo(cx, cy + hh - elev)
    path.lineTo(cx - hw, cy - elev)
    path.close()
    drawPath(path = path, color = leftCol)

    path.reset()
    path.moveTo(cx, cy + hh)
    path.lineTo(cx + hw, cy)
    path.lineTo(cx + hw, cy - elev)
    path.lineTo(cx, cy + hh - elev)
    path.close()
    drawPath(path = path, color = rightCol)

    path.reset()
    path.moveTo(cx, cy - hh - elev)
    path.lineTo(cx + hw, cy - elev)
    path.lineTo(cx, cy + hh - elev)
    path.lineTo(cx - hw, cy - elev)
    path.close()
    drawPath(path = path, color = topCol)
    drawPath(path = path, color = Color.White.copy(alpha = 0.14f), style = Stroke(width = 1.0f))
}

private fun DrawScope.drawTacticalMapOverlay(
    w: Float,
    h: Float,
    fullOutpostView: Boolean,
) {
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

        drawCircle(
            brush = Brush.radialGradient(
                colors = listOf(TacticalAmber.copy(alpha = 0.18f), Color.Transparent),
                center = Offset(w * 0.87f, h * 0.23f),
                radius = w * 0.14f,
            ),
            center = Offset(w * 0.87f, h * 0.23f),
            radius = w * 0.14f,
        )
    }

    drawRect(
        brush = Brush.verticalGradient(
            colors = listOf(
                Color.Black.copy(alpha = 0.44f),
                Color.Transparent,
                Color.Transparent,
                Color.Black.copy(alpha = 0.56f),
            ),
        ),
    )
}
