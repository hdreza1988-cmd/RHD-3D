package com.example.ui.garage

import android.graphics.Bitmap
import android.graphics.Canvas as AndroidCanvas
import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.core.graphics.createBitmap
import com.example.game.character.CharacterArtwork
import com.example.game.character.CharacterPose
import com.example.game.character.FacingDirection8
import com.example.game.character.LocomotionState
import com.example.game.character.MechLoadout
import com.example.game.cosmetic.MechCosmeticDesign
import com.example.game.projection.Projection25D
import com.example.game.render.RenderCache
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Generates and caches procedural offscreen thumbnails for cosmetic gallery cards using the
 * exact existing [CharacterArtwork] + [Projection25D] 3D mech renderer.
 * Rendering runs off the main UI thread on a single confined background lane so opening the
 * gallery never blocks layout or triggers SurfaceSyncGroup timeouts.
 */
object CosmeticThumbnailCache {
    private const val SIZE_PX = 96

    @OptIn(ExperimentalCoroutinesApi::class)
    private val renderDispatcher = Dispatchers.Default.limitedParallelism(1)

    private val cache = ConcurrentHashMap<String, ImageBitmap>(32)
    private val artwork = CharacterArtwork()
    private val projection = Projection25D()
    private val renderCache = RenderCache()
    private val showcasePose = CharacterPose(
        facingAngleRad = 2.15f,
        facing8 = FacingDirection8.fromAngleRad(2.15f),
        locomotion = LocomotionState.IDLE,
        breathPhase = 0f,
        bodyBobMeters = 0f,
        leftFootContact = 1f,
        rightFootContact = 1f,
    )

    fun getCached(designId: String): ImageBitmap? = cache[designId]

    suspend fun getOrRenderAsync(design: MechCosmeticDesign): ImageBitmap {
        cache[design.id]?.let { return it }
        return withContext(renderDispatcher) {
            getOrRender(design)
        }
    }

    @Synchronized
    fun getOrRender(design: MechCosmeticDesign): ImageBitmap {
        cache[design.id]?.let { return it }

        val bitmap: Bitmap = createBitmap(SIZE_PX, SIZE_PX, Bitmap.Config.ARGB_8888)
        val canvas = AndroidCanvas(bitmap)
        canvas.drawColor(AndroidColor.TRANSPARENT)

        val cx = SIZE_PX * 0.50f
        val groundY = SIZE_PX * 0.86f
        val sizeF = SIZE_PX.toFloat()

        projection.configure(
            viewportWidth = sizeF,
            viewportHeight = sizeF,
            density = 1.0f,
            pitchDegrees = 35f,
            zoom = 2.0f,
            cameraX = 0f,
            cameraY = 0f,
        )
        val baseScale = projection.scale * projection.sinPitch
        val worldOffsetX = if (projection.scale > 1e-3f) -(cx - projection.centerX) / projection.scale else 0f
        val worldOffsetY = if (baseScale > 1e-3f) -(groundY - projection.centerY) / baseScale else 0f
        projection.configure(
            viewportWidth = sizeF,
            viewportHeight = sizeF,
            density = 1.0f,
            pitchDegrees = 35f,
            zoom = 2.0f,
            cameraX = worldOffsetX,
            cameraY = worldOffsetY,
        )
        projection.shadowOffsetXPerMeter = 0.65f
        projection.shadowOffsetYPerMeter = 0.42f

        val currentMechHeightPx = projection.heightToPixels(2.15f).coerceAtLeast(1f)
        val desiredMechHeightPx = SIZE_PX * 0.72f
        val thumbScale = (desiredMechHeightPx / currentMechHeightPx).coerceIn(0.45f, 2.2f)

        val loadout = MechLoadout(cosmeticId = design.id)

        canvas.save()
        canvas.scale(thumbScale, thumbScale, cx, groundY)
        artwork.drawShadow(
            canvas = canvas,
            proj = projection,
            cache = renderCache,
            worldX = 0f,
            worldY = 0f,
            pose = showcasePose,
            drawCastShadow = false,
            drawSoftLayer = true,
            shadowAlphaScale = 0.55f,
            loadout = loadout,
        )
        artwork.drawCharacter(
            canvas = canvas,
            proj = projection,
            cache = renderCache,
            worldX = 0f,
            worldY = 0f,
            pose = showcasePose,
            silhouetteOnly = false,
            sunDirX = -0.58f,
            sunDirY = -0.32f,
            sunDirZ = 0.74f,
            lightTintColor = AndroidColor.rgb(255, 238, 204),
            nightFactor = 0.04f,
            loadout = loadout,
        )
        canvas.restore()

        val imageBitmap = bitmap.asImageBitmap()
        cache[design.id] = imageBitmap
        return imageBitmap
    }
}

@Composable
fun CosmeticMechThumbnail(
    design: MechCosmeticDesign,
    modifier: Modifier = Modifier,
) {
    var bmp by remember(design.id) { mutableStateOf(CosmeticThumbnailCache.getCached(design.id)) }
    LaunchedEffect(design.id) {
        if (bmp == null) {
            bmp = CosmeticThumbnailCache.getOrRenderAsync(design)
        }
    }

    val ready = bmp
    if (ready != null) {
        Image(
            bitmap = ready,
            contentDescription = null,
            contentScale = ContentScale.Fit,
            modifier = modifier,
        )
    } else {
        // Instant lightweight silhouette swatch while the procedural 3D render completes off-thread
        val primary = Color(design.palette.primary)
        val chassis = Color(design.palette.chassis)
        val accent = Color(design.palette.accent)
        Canvas(modifier = modifier) {
            val w = size.width
            val h = size.height
            drawRoundRect(
                color = primary.copy(alpha = 0.72f),
                topLeft = Offset(w * 0.28f, h * 0.22f),
                size = Size(w * 0.44f, h * 0.34f),
                cornerRadius = CornerRadius(w * 0.08f),
            )
            drawRoundRect(
                color = chassis.copy(alpha = 0.85f),
                topLeft = Offset(w * 0.34f, h * 0.56f),
                size = Size(w * 0.13f, h * 0.26f),
                cornerRadius = CornerRadius(w * 0.04f),
            )
            drawRoundRect(
                color = chassis.copy(alpha = 0.85f),
                topLeft = Offset(w * 0.53f, h * 0.56f),
                size = Size(w * 0.13f, h * 0.26f),
                cornerRadius = CornerRadius(w * 0.04f),
            )
            drawCircle(
                color = accent,
                radius = w * 0.06f,
                center = Offset(w * 0.50f, h * 0.32f),
            )
        }
    }
}
