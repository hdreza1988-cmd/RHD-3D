package com.example.game.projection

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Reusable 2D screen coordinate container to avoid per-frame allocations.
 */
data class ScreenPoint(
    var x: Float = 0f,
    var y: Float = 0f,
)

/**
 * Reusable 2D world ground coordinate container.
 */
data class WorldPoint(
    var x: Float = 0f,
    var y: Float = 0f,
)

/**
 * Axis-aligned bounding box in world ground meters used for culling and collision.
 */
data class WorldBounds(
    var minX: Float = 0f,
    var minY: Float = 0f,
    var maxX: Float = 0f,
    var maxY: Float = 0f,
) {
    fun intersects(other: WorldBounds): Boolean {
        return maxX >= other.minX && minX <= other.maxX &&
            maxY >= other.minY && minY <= other.maxY
    }

    fun intersects(oMinX: Float, oMinY: Float, oMaxX: Float, oMaxY: Float): Boolean {
        return maxX >= oMinX && minX <= oMaxX && maxY >= oMinY && minY <= oMaxY
    }
}

/**
 * Fixed angled orthographic projection representing a camera looking down at the
 * ground plane at [pitchDegrees] from the ground (default ~60 degrees).
 *
 * World coordinates (meters):
 * - wx: East (+) / West (-)
 * - wy: South (+) / North (-)
 * - wz: Vertical elevation above ground (+)
 *
 * Projection equations:
 *   screenX = centerX + (wx - camX) * scale
 *   screenY = centerY + (wy - camY) * sin(pitch) * scale - wz * cos(pitch) * scale
 *
 * At 90 degrees (pure top-down), sin = 1.0 and cos = 0.0.
 * At 60 degrees (default), sin = 0.866 and cos = 0.500 (spacious ground + crisp vertical sides).
 * At 40 degrees (low oblique), sin = 0.643 and cos = 0.766 (dramatic tall side elevation).
 */
class Projection25D {
    var pitchDegrees: Float = 35f
        private set
    var sinPitch: Float = sin(Math.toRadians(35.0)).toFloat()
        private set
    var cosPitch: Float = cos(Math.toRadians(35.0)).toFloat()
        private set

    var basePixelsPerMeter: Float = 44f
        private set
    var zoom: Float = 0.99f
        private set
    var scale: Float = 44f * 0.99f
        private set

    var viewportWidth: Float = 1080f
        private set
    var viewportHeight: Float = 1920f
        private set
    var centerX: Float = 540f
        private set
    var centerY: Float = 960f
        private set

    var cameraX: Float = 0f
    var cameraY: Float = 0f

    // Sun direction vector projecting shadows onto ground (+X East, +Y South)
    // Afternoon sun from West-Northwest creates dramatic diagonal shadows; updated by DayNightCycle.
    var shadowOffsetXPerMeter: Float = 0.82f
    var shadowOffsetYPerMeter: Float = 0.52f

    fun configure(
        viewportWidth: Float,
        viewportHeight: Float,
        density: Float,
        pitchDegrees: Float,
        zoom: Float,
        cameraX: Float,
        cameraY: Float,
    ) {
        this.viewportWidth = viewportWidth.coerceAtLeast(1f)
        this.viewportHeight = viewportHeight.coerceAtLeast(1f)
        this.centerX = this.viewportWidth * 0.5f
        // Slightly lower center anchor keeps more northern horizon and tall landmarks visible
        this.centerY = this.viewportHeight * 0.57f

        // Responsive base scale so character and nearby structures stay readable in landscape
        val minDimDp = minOf(this.viewportWidth, this.viewportHeight) / density.coerceAtLeast(0.75f)
        val adaptiveMetersAcross = when {
            minDimDp < 440f -> 13.5f
            minDimDp < 700f -> 16.5f
            else -> 20.0f
        }
        this.basePixelsPerMeter = minOf(this.viewportWidth, this.viewportHeight) / adaptiveMetersAcross

        val clampedPitch = pitchDegrees.coerceIn(35f, 80f)
        if (clampedPitch != this.pitchDegrees) {
            this.pitchDegrees = clampedPitch
            val rad = Math.toRadians(clampedPitch.toDouble())
            this.sinPitch = sin(rad).toFloat()
            this.cosPitch = cos(rad).toFloat()
        }
        this.zoom = zoom.coerceIn(0.75f, 2.10f)
        this.scale = this.basePixelsPerMeter * this.zoom
        this.cameraX = cameraX
        this.cameraY = cameraY
    }

    /**
     * Projects a 3D world point (wx, wy, wz) into screen pixel coordinates.
     */
    fun project(wx: Float, wy: Float, wz: Float, out: ScreenPoint): ScreenPoint {
        out.x = centerX + (wx - cameraX) * scale
        out.y = centerY + (wy - cameraY) * sinPitch * scale - wz * cosPitch * scale
        return out
    }

    fun projectX(wx: Float): Float = centerX + (wx - cameraX) * scale

    fun projectY(wy: Float, wz: Float = 0f): Float =
        centerY + (wy - cameraY) * sinPitch * scale - wz * cosPitch * scale

    /**
     * Converts a ground-plane screen offset (dx, dy) into world ground delta (dwx, dwy).
     */
    fun unprojectGroundDelta(screenDx: Float, screenDy: Float, out: WorldPoint): WorldPoint {
        out.x = screenDx / scale
        out.y = screenDy / (sinPitch * scale)
        return out
    }

    /**
     * Converts an absolute screen pixel position (sx, sy) to the ground plane (wz = 0).
     */
    fun screenToGround(sx: Float, sy: Float, out: WorldPoint): WorldPoint {
        out.x = cameraX + (sx - centerX) / scale
        out.y = cameraY + (sy - centerY) / (sinPitch * scale)
        return out
    }

    /**
     * Maps normalized joystick input (jx, jy) in screen space into world movement
     * direction so the player moves on screen exactly where the thumb points, while
     * maintaining uniform ground speed across all 8 directions.
     */
    fun mapJoystickToWorldDirection(jx: Float, jy: Float, out: WorldPoint): WorldPoint {
        val rawMag = hypot(jx, jy)
        if (rawMag < 0.001f) {
            out.x = 0f
            out.y = 0f
            return out
        }
        val dx = jx
        val dy = jy / sinPitch
        val worldMag = hypot(dx, dy)
        val clampedInput = rawMag.coerceAtMost(1f)
        out.x = (dx / worldMag) * clampedInput
        out.y = (dy / worldMag) * clampedInput
        return out
    }

    /**
     * Projects a vertical height in meters to screen pixels upward.
     */
    fun heightToPixels(heightMeters: Float): Float = heightMeters * cosPitch * scale

    /**
     * Projects a horizontal distance (east-west) in meters to screen pixels.
     */
    fun widthToPixels(widthMeters: Float): Float = widthMeters * scale

    /**
     * Projects a ground depth (north-south) in meters to screen pixels.
     */
    fun depthToPixels(depthMeters: Float): Float = depthMeters * sinPitch * scale

    /**
     * Computes a conservative visible world bounds rectangle for frustum culling,
     * padded for tall structures and long cast shadows.
     */
    fun computeVisibleWorldBounds(
        out: WorldBounds,
        paddingLeftMeters: Float = 8f,
        paddingRightMeters: Float = 6f,
        paddingTopMeters: Float = 8f,
        paddingBottomMeters: Float = 16f, // Extra southern padding catches tall roofs projecting into view
    ): WorldBounds {
        val halfWorldW = (viewportWidth * 0.5f) / scale
        val topWorldSpan = centerY / (sinPitch * scale)
        val bottomWorldSpan = (viewportHeight - centerY) / (sinPitch * scale)

        out.minX = cameraX - halfWorldW - paddingLeftMeters
        out.maxX = cameraX + halfWorldW + paddingRightMeters
        out.minY = cameraY - topWorldSpan - paddingTopMeters
        out.maxY = cameraY + bottomWorldSpan + paddingBottomMeters
        return out
    }
}
