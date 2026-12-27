package com.example.game.camera

import kotlin.math.exp

/**
 * Smoothly follows the player while keeping the camera angle fixed and clamping
 * to generous soft world boundaries so the desert basin always fills the frame.
 */
class GameCamera(
    initialX: Float = 0f,
    initialY: Float = 2f,
) {
    var x: Float = initialX
        private set
    var y: Float = initialY
        private set

    // Slight look-ahead offsets make exploration feel responsive and readable
    private var lookAheadX: Float = 0f
    private var lookAheadY: Float = 0f

    // Frame-rate independent smoothing responsiveness
    private val followStiffness = 7.2f
    private val lookAheadStiffness = 4.0f
    private val maxLookAheadMeters = 1.65f

    fun snapTo(targetX: Float, targetY: Float) {
        x = targetX
        y = targetY
        lookAheadX = 0f
        lookAheadY = 0f
    }

    fun update(
        dt: Float,
        targetX: Float,
        targetY: Float,
        velocityX: Float,
        velocityY: Float,
        maxSpeed: Float,
        worldMinX: Float,
        worldMaxX: Float,
        worldMinY: Float,
        worldMaxY: Float,
    ) {
        val safeDt = dt.coerceIn(0f, 0.05f)
        val speedRatioX = if (maxSpeed > 0.01f) (velocityX / maxSpeed).coerceIn(-1f, 1f) else 0f
        val speedRatioY = if (maxSpeed > 0.01f) (velocityY / maxSpeed).coerceIn(-1f, 1f) else 0f

        val desiredLookX = speedRatioX * maxLookAheadMeters
        val desiredLookY = speedRatioY * maxLookAheadMeters * 0.85f - 0.9f // Bias slightly north so ahead terrain reads well

        val lookAlpha = 1f - exp(-lookAheadStiffness * safeDt)
        lookAheadX += (desiredLookX - lookAheadX) * lookAlpha
        lookAheadY += (desiredLookY - lookAheadY) * lookAlpha

        val desiredX = (targetX + lookAheadX).coerceIn(worldMinX + 4f, worldMaxX - 4f)
        val desiredY = (targetY + lookAheadY).coerceIn(worldMinY + 4f, worldMaxY - 4f)

        val alpha = 1f - exp(-followStiffness * safeDt)
        x += (desiredX - x) * alpha
        y += (desiredY - y) * alpha
    }
}
