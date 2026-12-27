package com.example.game.settings

/**
 * Rendering quality presets controlling texture richness, shadow passes,
 * particle count, and ambient environmental detail.
 */
enum class QualityPreset(
    val displayName: String,
    val drawGroundGrain: Boolean,
    val drawSoftShadows: Boolean,
    val drawCastShadows: Boolean,
    val drawWindSway: Boolean,
    val drawDustMotes: Boolean,
    val maxDustMotes: Int,
    val drawFootstepDust: Boolean,
    val drawOccludedSilhouette: Boolean,
    val drawDetailedProps: Boolean,
    val maxPebblesPerChunk: Int,
) {
    LOW(
        displayName = "LOW",
        drawGroundGrain = false,
        drawSoftShadows = false,
        drawCastShadows = false,
        drawWindSway = false,
        drawDustMotes = false,
        maxDustMotes = 0,
        drawFootstepDust = false,
        drawOccludedSilhouette = false,
        drawDetailedProps = false,
        maxPebblesPerChunk = 3,
    ),
    MEDIUM(
        displayName = "MEDIUM",
        drawGroundGrain = true,
        drawSoftShadows = false,
        drawCastShadows = true,
        drawWindSway = true,
        drawDustMotes = true,
        maxDustMotes = 18,
        drawFootstepDust = true,
        drawOccludedSilhouette = true,
        drawDetailedProps = true,
        maxPebblesPerChunk = 8,
    ),
    HIGH(
        displayName = "HIGH",
        drawGroundGrain = true,
        drawSoftShadows = true,
        drawCastShadows = true,
        drawWindSway = true,
        drawDustMotes = true,
        maxDustMotes = 38,
        drawFootstepDust = true,
        drawOccludedSilhouette = true,
        drawDetailedProps = true,
        maxPebblesPerChunk = 14,
    ),
}

/**
 * User-configurable graphics settings selecting between 3 rendering presets (LOW, MEDIUM, HIGH),
 * while keeping the camera projection locked to 35° tilt and 0.99x zoom.
 */
data class GameSettings(
    val qualityPreset: QualityPreset = DEFAULT_QUALITY_PRESET,
) {
    val cameraAngleDegrees: Float
        get() = LOCKED_CAMERA_ANGLE

    val cameraZoom: Float
        get() = LOCKED_CAMERA_ZOOM

    companion object {
        const val LOCKED_CAMERA_ANGLE = 35f
        const val LOCKED_CAMERA_ZOOM = 0.99f
        val DEFAULT_QUALITY_PRESET: QualityPreset = QualityPreset.HIGH

        const val DEFAULT_CAMERA_ANGLE = LOCKED_CAMERA_ANGLE
        const val DEFAULT_CAMERA_ZOOM = LOCKED_CAMERA_ZOOM
    }
}
