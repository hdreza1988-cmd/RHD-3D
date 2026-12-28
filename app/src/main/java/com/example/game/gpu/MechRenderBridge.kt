package com.example.game.gpu

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffColorFilter
import android.graphics.Rect
import android.graphics.RectF
import com.example.game.character.CharacterArtwork
import com.example.game.character.CharacterPose
import com.example.game.character.MechLoadout
import com.example.game.projection.Projection25D
import com.example.game.projection.ScreenPoint
import com.example.game.render.RenderCache
import com.example.game.settings.QualityPreset
import kotlin.math.roundToInt

/**
 * Coordinates GPU OpenGL ES 3D mech rendering (for both Hangar/Garage and Gameplay)
 * with soft ground contact/cast shadows, world-occlusion silhouettes behind taller buildings,
 * live weapon muzzle effects, and a safe Canvas fallback if OpenGL ES init fails.
 */
class MechRenderBridge(
    private val characterArtwork: CharacterArtwork = CharacterArtwork(),
    private val gpuRenderer: MechGpuRenderer = MechGpuRenderer(),
) {
    private val anchorScreen = ScreenPoint()
    private val srcRect = Rect()
    private val dstRect = RectF()

    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        isFilterBitmap = true
    }
    private val silhouettePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
        isFilterBitmap = true
        alpha = 84
        colorFilter = PorterDuffColorFilter(Color.argb(255, 244, 178, 56), PorterDuff.Mode.SRC_IN)
    }

    enum class ModelSource {
        GLB,
        PROCEDURAL_3D,
        CANVAS_FALLBACK,
    }

    private var lastRenderedBitmap: Bitmap? = null
    private val lastDstRect = RectF()

    @Volatile
    var activeModelSource: ModelSource = ModelSource.PROCEDURAL_3D
        private set

    val isUsingGpuFallback: Boolean
        get() = gpuRenderer.gpuInitFailed

    fun drawShadow(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        worldX: Float,
        worldY: Float,
        pose: CharacterPose,
        drawCastShadow: Boolean,
        drawSoftLayer: Boolean,
        shadowAlphaScale: Float = 1f,
        loadout: MechLoadout = MechLoadout(),
    ) {
        characterArtwork.drawShadow(
            canvas = canvas,
            proj = proj,
            cache = cache,
            worldX = worldX,
            worldY = worldY,
            pose = pose,
            drawCastShadow = drawCastShadow,
            drawSoftLayer = drawSoftLayer,
            shadowAlphaScale = shadowAlphaScale,
            loadout = loadout,
        )
    }

    fun drawMech(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        worldX: Float,
        worldY: Float,
        pose: CharacterPose,
        silhouetteOnly: Boolean = false,
        sunDirX: Float = -0.555f,
        sunDirY: Float = -0.230f,
        sunDirZ: Float = 0.799f,
        lightTintColor: Int = Color.rgb(255, 240, 210),
        nightFactor: Float = 0f,
        loadout: MechLoadout = MechLoadout(),
        quality: QualityPreset = QualityPreset.HIGH,
        extraScaleFactor: Float = 1f,
    ) {
        if (silhouetteOnly) {
            val prevBmp = lastRenderedBitmap
            if (!gpuRenderer.gpuInitFailed && prevBmp != null && !prevBmp.isRecycled && !lastDstRect.isEmpty) {
                srcRect.set(0, 0, prevBmp.width, prevBmp.height)
                canvas.drawBitmap(prevBmp, srcRect, lastDstRect, silhouettePaint)
            } else {
                characterArtwork.drawCharacter(
                    canvas = canvas,
                    proj = proj,
                    cache = cache,
                    worldX = worldX,
                    worldY = worldY,
                    pose = pose,
                    silhouetteOnly = true,
                    loadout = loadout,
                )
            }
            return
        }

        proj.project(worldX, worldY, 0f, anchorScreen)
        val displayScale = proj.scale * extraScaleFactor.coerceIn(0.4f, 4.0f)

        val logicalW = (BOX_METERS_W * displayScale).coerceAtLeast(32f)
        val logicalH = (BOX_METERS_H * displayScale).coerceAtLeast(32f)

        val targetSs = if (gpuRenderer.isMsaaActive) {
            when (quality) {
                QualityPreset.LOW -> 1.00f
                QualityPreset.MEDIUM -> 1.20f
                QualityPreset.HIGH -> 1.35f
            }
        } else {
            // Boost supersampling on ES 2.0 / non-MSAA drivers to reduce silhouette stair-stepping
            when (quality) {
                QualityPreset.LOW -> 1.00f
                QualityPreset.MEDIUM -> 1.35f
                QualityPreset.HIGH -> 1.75f
            }
        }
        val cappedSs = minOf(targetSs, 1024f / logicalW, 1024f / logicalH).coerceAtLeast(0.25f)
        val fboRenderScale = displayScale * cappedSs
        val fboW = (BOX_METERS_W * fboRenderScale).roundToInt().coerceIn(64, 1024)
        val fboH = (BOX_METERS_H * fboRenderScale).roundToInt().coerceIn(64, 1024)

        val glbAsset = GlbModelRepository.loadedAsset
        val glbBmp = if (glbAsset != null) {
            gpuRenderer.renderGlbToBitmap(
                asset = glbAsset,
                pose = pose,
                pitchDegrees = proj.pitchDegrees,
                scalePxPerMeter = fboRenderScale,
                fboWidthPx = fboW,
                fboHeightPx = fboH,
                anchorPxX = fboW * ANCHOR_FRAC_X,
                anchorPxY = fboH * ANCHOR_FRAC_Y,
                sunDirX = sunDirX,
                sunDirY = sunDirY,
                sunDirZ = sunDirZ,
                lightTintArgb = lightTintColor,
                nightFactor = nightFactor,
                quality = quality,
            )
        } else {
            null
        }

        if (glbBmp != null && !glbBmp.isRecycled) {
            activeModelSource = ModelSource.GLB
            val canvasSpanW = (BOX_METERS_W * proj.scale)
            val canvasSpanH = (BOX_METERS_H * proj.scale)
            dstRect.set(
                anchorScreen.x - canvasSpanW * ANCHOR_FRAC_X,
                anchorScreen.y - canvasSpanH * ANCHOR_FRAC_Y,
                anchorScreen.x + canvasSpanW * (1f - ANCHOR_FRAC_X),
                anchorScreen.y + canvasSpanH * (1f - ANCHOR_FRAC_Y),
            )
            srcRect.set(0, 0, glbBmp.width, glbBmp.height)
            canvas.drawBitmap(glbBmp, srcRect, dstRect, bitmapPaint)
            lastRenderedBitmap = glbBmp
            lastDstRect.set(dstRect)
            return
        }

        val bmp = gpuRenderer.renderMechToBitmap(
            loadout = loadout,
            pose = pose,
            pitchDegrees = proj.pitchDegrees,
            scalePxPerMeter = fboRenderScale,
            fboWidthPx = fboW,
            fboHeightPx = fboH,
            anchorPxX = fboW * ANCHOR_FRAC_X,
            anchorPxY = fboH * ANCHOR_FRAC_Y,
            sunDirX = sunDirX,
            sunDirY = sunDirY,
            sunDirZ = sunDirZ,
            lightTintArgb = lightTintColor,
            nightFactor = nightFactor,
            quality = quality,
        )

        if (bmp != null && !bmp.isRecycled) {
            activeModelSource = ModelSource.PROCEDURAL_3D
            // Note: dstRect is specified around unscaled proj coordinates if canvas already has Canvas.scale,
            // or around proj.project when extraScaleFactor=1f. Adjust dst extent in current canvas space:
            val canvasSpanW = (BOX_METERS_W * proj.scale)
            val canvasSpanH = (BOX_METERS_H * proj.scale)
            dstRect.set(
                anchorScreen.x - canvasSpanW * ANCHOR_FRAC_X,
                anchorScreen.y - canvasSpanH * ANCHOR_FRAC_Y,
                anchorScreen.x + canvasSpanW * (1f - ANCHOR_FRAC_X),
                anchorScreen.y + canvasSpanH * (1f - ANCHOR_FRAC_Y),
            )
            srcRect.set(0, 0, bmp.width, bmp.height)
            canvas.drawBitmap(bmp, srcRect, dstRect, bitmapPaint)

            lastRenderedBitmap = bmp
            lastDstRect.set(dstRect)

            characterArtwork.drawEffectsOverlayOnly(
                canvas = canvas,
                proj = proj,
                cache = cache,
                worldX = worldX,
                worldY = worldY,
                pose = pose,
                nightFactor = nightFactor,
                loadout = loadout,
            )
            return
        }

        // Safe Canvas fallback when OpenGL ES initialization fails
        activeModelSource = ModelSource.CANVAS_FALLBACK
        characterArtwork.drawCharacter(
            canvas = canvas,
            proj = proj,
            cache = cache,
            worldX = worldX,
            worldY = worldY,
            pose = pose,
            silhouetteOnly = false,
            sunDirX = sunDirX,
            sunDirY = sunDirY,
            sunDirZ = sunDirZ,
            lightTintColor = lightTintColor,
            nightFactor = nightFactor,
            loadout = loadout,
        )
    }

    fun release() {
        lastRenderedBitmap = null
        lastDstRect.setEmpty()
        gpuRenderer.release()
    }

    companion object {
        const val BOX_METERS_W = 3.0f
        const val BOX_METERS_H = 3.3f
        const val ANCHOR_FRAC_X = 0.50f
        const val ANCHOR_FRAC_Y = 0.74f
    }
}
