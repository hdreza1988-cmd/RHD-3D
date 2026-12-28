package com.example.game.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.RadialGradient
import android.graphics.Shader
import com.example.game.character.CharacterPose
import com.example.game.character.MechLoadout
import com.example.game.gpu.MechRenderBridge
import com.example.game.projection.Projection25D
import com.example.game.settings.QualityPreset
import com.example.game.world.DesertWorld
import com.example.game.world.DiscoveryPointEntity
import com.example.game.world.LandmarkEntity
import com.example.game.world.RockEntity
import com.example.game.world.StructureEntity
import com.example.game.world.VegetationEntity
import com.example.game.world.WildlifeSystem
import com.example.game.world.WorldEntity
import kotlin.math.abs
import kotlin.math.sin
import kotlin.random.Random

/**
 * Render telemetry exposed to the optional Debug/Telemetry HUD overlay.
 */
data class RenderStats(
    val drawnEntities: Int = 0,
    val culledEntities: Int = 0,
    val occludedCount: Int = 0,
    val playerOccluded: Boolean = false,
)

/**
 * Coordinates the full 2.5D rendering pipeline:
 * 1. Ground plane, caravan trails, sculpted dunes, and culled chunk details
 * 2. Flat directional cast shadows & radial contact shadows
 * 3. Depth-sorted world entities + articulated Blinn-Phong PBR explorer mech
 * 4. Foreground occlusion fading + translucent silhouette hint
 * 5. Procedural day/night ambient lighting, doorway/beacon glow pools, volumetric sun shafts,
 *    star flares, dust motes & optional API 33+ AGSL atmospheric post-glaze
 */
class WorldRenderer {

    val cache = RenderCache()
    private val groundRenderer = GroundRenderer()
    private val structureRenderer = StructureRenderer()
    private val mechRenderBridge = MechRenderBridge()
    private val wildlifeRenderer = WildlifeRenderer()
    private val atmosphericPostFx = AtmosphericPostFx()

    private val occlusionAlphas = HashMap<String, Float>(24)

    // Cached shaders (only rebuilt when dimensions, direction, or tint color change)
    private var hazeShader: LinearGradient? = null
    private var hazeHeight = -1f
    private var hazeColorCached = 0
    private var sunGlazeShader: LinearGradient? = null
    private var sunGlazeWidth = -1f
    private var sunGlazeHeight = -1f
    private var sunGlazeColorCached = 0
    private var sunGlazeFromLeftCached = true
    private var sunShaftShader: LinearGradient? = null
    private var sunShaftHeight = -1f
    private var vignetteShader: RadialGradient? = null
    private var vignetteWidth = -1f
    private var vignetteHeight = -1f

    private val warmLanternShader = RadialGradient(
        0f, 0f, 100f,
        intArrayOf(
            Color.argb(185, 255, 214, 146),
            Color.argb(78, 255, 188, 108),
            Color.argb(0, 255, 188, 108),
        ),
        floatArrayOf(0f, 0.48f, 1f),
        Shader.TileMode.CLAMP,
    )
    private val cairnGlowShader = RadialGradient(
        0f, 0f, 100f,
        intArrayOf(
            Color.argb(196, 134, 224, 212),
            Color.argb(82, 92, 186, 178),
            Color.argb(0, 92, 186, 178),
        ),
        floatArrayOf(0f, 0.45f, 1f),
        Shader.TileMode.CLAMP,
    )
    private val spireGlowShader = RadialGradient(
        0f, 0f, 100f,
        intArrayOf(
            Color.argb(165, 246, 162, 102),
            Color.argb(62, 224, 118, 76),
            Color.argb(0, 224, 118, 76),
        ),
        floatArrayOf(0f, 0.50f, 1f),
        Shader.TileMode.CLAMP,
    )

    private val starCount = 28
    private val starXFrac = FloatArray(starCount)
    private val starYFrac = FloatArray(starCount)
    private val starSizePx = FloatArray(starCount)
    private val starPhase = FloatArray(starCount)

    init {
        val rng = Random(44109L)
        for (i in 0 until starCount) {
            starXFrac[i] = 0.03f + rng.nextFloat() * 0.94f
            starYFrac[i] = 0.02f + rng.nextFloat() * 0.21f
            starSizePx[i] = 1.2f + rng.nextFloat() * 1.9f
            starPhase[i] = rng.nextFloat() * 6.28318f
        }
    }

    fun render(
        canvas: Canvas,
        world: DesertWorld,
        proj: Projection25D,
        particles: ParticleSystem,
        projectiles: ProjectileSystem,
        wildlife: WildlifeSystem,
        playerX: Float,
        playerY: Float,
        playerPose: CharacterPose,
        isDiscovered: Boolean,
        canInteractWithDiscovery: Boolean,
        quality: QualityPreset,
        timeSec: Float,
        dayNight: DayNightCycle? = null,
        mechLoadout: MechLoadout = MechLoadout(),
    ): RenderStats {
        val shadowScale = dayNight?.shadowAlphaScale ?: 1f
        val sunX = dayNight?.sunDirX ?: -0.555f
        val sunY = dayNight?.sunDirY ?: -0.230f
        val sunZ = dayNight?.sunDirZ ?: 0.799f
        val charTint = dayNight?.characterSunTintColor ?: Color.rgb(255, 240, 210)
        val nightFactor = dayNight?.nightFactor ?: 0f
        val footstepDustColor = dayNight?.dustBaseColor ?: Color.rgb(234, 206, 162)
        val moteDustColor = dayNight?.dustBaseColor ?: Color.rgb(255, 242, 208)

        val visible = proj.computeVisibleWorldBounds(cache.visibleBounds)

        groundRenderer.drawGround(canvas, world, proj, cache, quality)

        val drawList = cache.sortedEntities
        drawList.clear()
        var culled = 0
        for (entity in world.entities) {
            val extraHeightPad = entity.height * 0.9f
            val shPadLeft = (entity.height * proj.shadowOffsetXPerMeter).coerceAtMost(0f)
            val shPadRight = (entity.height * proj.shadowOffsetXPerMeter).coerceAtLeast(0f)
            val isVisible = visible.intersects(
                entity.bounds.minX + shPadLeft - 1f,
                entity.bounds.minY - extraHeightPad,
                entity.bounds.maxX + shPadRight + 1f,
                entity.bounds.maxY + entity.height * proj.shadowOffsetYPerMeter + 1.5f,
            )
            if (isVisible) {
                drawList.add(entity)
            } else {
                culled++
            }
        }

        drawList.sortBy { it.sortY }

        for (entity in drawList) {
            when (entity) {
                is StructureEntity -> structureRenderer.drawStructureShadow(canvas, entity, proj, cache, quality, shadowScale)
                is RockEntity -> structureRenderer.drawRockShadow(canvas, entity, proj, cache, quality, shadowScale)
                is VegetationEntity -> structureRenderer.drawVegetationShadow(canvas, entity, proj, cache, quality, shadowScale)
                is LandmarkEntity -> structureRenderer.drawLandmarkShadow(canvas, entity, proj, cache, quality, shadowScale)
                is DiscoveryPointEntity -> {
                    proj.project(entity.x + 0.14f, entity.y + 0.10f, 0f, cache.p0)
                    val rx = proj.widthToPixels(1.05f)
                    val ry = proj.depthToPixels(0.84f)
                    if (quality.drawSoftShadows) {
                        cache.drawRadialShaderEllipse(canvas, cache.softShadowRadialShader, cache.p0.x, cache.p0.y, rx * 1.25f, ry * 1.25f, (130f * shadowScale).toInt().coerceIn(45, 160))
                    } else {
                        cache.fillPaint.color = Color.argb((66f * shadowScale).toInt().coerceIn(18, 80), 42, 24, 14)
                        canvas.drawOval(cache.p0.x - rx, cache.p0.y - ry, cache.p0.x + rx, cache.p0.y + ry, cache.fillPaint)
                    }
                }
            }
        }

        mechRenderBridge.drawShadow(
            canvas = canvas,
            proj = proj,
            cache = cache,
            worldX = playerX,
            worldY = playerY,
            pose = playerPose,
            drawCastShadow = quality.drawCastShadows,
            drawSoftLayer = quality.drawSoftShadows,
            shadowAlphaScale = shadowScale,
            loadout = mechLoadout,
        )

        wildlifeRenderer.drawShadows(canvas, wildlife, proj, visible, cache, quality)
        projectiles.drawShadows(canvas, proj, cache, quality)
        particles.drawFootstepPuffs(canvas, proj, cache, quality, dustColor = footstepDustColor)
        wildlifeRenderer.drawWildlife(canvas, wildlife, proj, visible, cache, quality)

        proj.project(playerX, playerY, 0f, cache.p6)
        proj.project(playerX, playerY, 1.95f, cache.p7)
        val pHalfW = proj.widthToPixels(0.45f)
        val pLeft = cache.p6.x - pHalfW
        val pRight = cache.p6.x + pHalfW
        val pTop = cache.p7.y
        val pBottom = cache.p6.y

        var playerDrawn = false
        var occludedCount = 0
        var playerOccluded = false

        for (entity in drawList) {
            if (!playerDrawn && entity.sortY >= playerY) {
                mechRenderBridge.drawMech(
                    canvas = canvas,
                    proj = proj,
                    cache = cache,
                    worldX = playerX,
                    worldY = playerY,
                    pose = playerPose,
                    silhouetteOnly = false,
                    sunDirX = sunX,
                    sunDirY = sunY,
                    sunDirZ = sunZ,
                    lightTintColor = charTint,
                    nightFactor = nightFactor,
                    loadout = mechLoadout,
                    quality = quality,
                )
                playerDrawn = true
            }

            var targetAlpha = 1f
            if (entity.canOccludePlayer && entity.sortY > playerY) {
                if (screenOverlapsEntity(entity, proj, pLeft, pTop, pRight, pBottom)) {
                    targetAlpha = entity.occlusionAlphaTarget
                    playerOccluded = true
                    occludedCount++
                }
            }
            val currentAlpha = occlusionAlphas[entity.id] ?: 1f
            val nextAlpha = currentAlpha + (targetAlpha - currentAlpha) * 0.22f
            if (nextAlpha < 0.995f) {
                occlusionAlphas[entity.id] = nextAlpha
            } else {
                occlusionAlphas.remove(entity.id)
            }

            when (entity) {
                is StructureEntity -> structureRenderer.drawStructure(canvas, entity, proj, cache, quality, nextAlpha)
                is RockEntity -> structureRenderer.drawRock(canvas, entity, proj, cache, quality, nextAlpha)
                is VegetationEntity -> structureRenderer.drawVegetation(canvas, entity, proj, cache, quality, timeSec)
                is LandmarkEntity -> structureRenderer.drawLandmark(canvas, entity, proj, cache, nextAlpha)
                is DiscoveryPointEntity -> structureRenderer.drawDiscoveryPoint(
                    canvas,
                    entity,
                    proj,
                    cache,
                    isDiscovered = isDiscovered,
                    isInRange = canInteractWithDiscovery,
                    timeSec = timeSec,
                )
            }
        }

        if (!playerDrawn) {
            mechRenderBridge.drawMech(
                canvas = canvas,
                proj = proj,
                cache = cache,
                worldX = playerX,
                worldY = playerY,
                pose = playerPose,
                silhouetteOnly = false,
                sunDirX = sunX,
                sunDirY = sunY,
                sunDirZ = sunZ,
                lightTintColor = charTint,
                nightFactor = nightFactor,
                loadout = mechLoadout,
                quality = quality,
            )
        }

        if (playerOccluded && quality.drawOccludedSilhouette) {
            mechRenderBridge.drawMech(
                canvas = canvas,
                proj = proj,
                cache = cache,
                worldX = playerX,
                worldY = playerY,
                pose = playerPose,
                silhouetteOnly = true,
                loadout = mechLoadout,
                quality = quality,
            )
        }

        projectiles.drawProjectiles(canvas, proj, cache)
        particles.drawAmbientMotes(canvas, proj, cache, quality, dustColor = moteDustColor, nightFactor = nightFactor)
        drawAtmosphere(canvas, world, proj, playerX, playerY, isDiscovered, quality, timeSec, dayNight)

        return RenderStats(
            drawnEntities = drawList.size + 1,
            culledEntities = culled,
            occludedCount = occludedCount,
            playerOccluded = playerOccluded,
        )
    }

    private fun screenOverlapsEntity(
        entity: WorldEntity,
        proj: Projection25D,
        pLeft: Float,
        pTop: Float,
        pRight: Float,
        pBottom: Float,
    ): Boolean {
        val minX = proj.projectX(entity.bounds.minX)
        val maxX = proj.projectX(entity.bounds.maxX)
        val topY = proj.projectY(entity.bounds.minY, entity.height)
        val botY = proj.projectY(entity.bounds.maxY, 0f)
        return pRight > minX && pLeft < maxX && pBottom > topY && pTop < botY
    }

    private fun drawAtmosphere(
        canvas: Canvas,
        world: DesertWorld,
        proj: Projection25D,
        playerX: Float,
        playerY: Float,
        isDiscovered: Boolean,
        quality: QualityPreset,
        timeSec: Float,
        dayNight: DayNightCycle?,
    ) {
        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val w = proj.viewportWidth
        val h = proj.viewportHeight
        val hazeColor = dayNight?.horizonHazeColor ?: Color.argb(66, 240, 194, 148)
        val glazeColor = dayNight?.directionalGlazeColor ?: Color.argb(34, 255, 232, 178)
        val glazeFromLeft = dayNight?.glazeFromLeft ?: true
        val ambientColor = dayNight?.ambientTintColor ?: Color.TRANSPARENT
        val starVis = dayNight?.starVisibility ?: 0f
        val warmLight = dayNight?.warmLightIntensity ?: 0f
        val nightFactor = dayNight?.nightFactor ?: 0f

        // 1. Dynamic full-viewport ambient lighting veil (keeps night crisp and readable)
        if (Color.alpha(ambientColor) > 0) {
            fill.shader = null
            fill.alpha = 255
            fill.color = ambientColor
            canvas.drawRect(0f, 0f, w, h, fill)
        }

        // 2. Northern atmospheric horizon haze transitioning from warm apricot day to indigo night
        val hBand = h * 0.25f
        if (hazeShader == null || abs(hazeHeight - hBand) > 2f || hazeColorCached != hazeColor) {
            hazeHeight = hBand
            hazeColorCached = hazeColor
            val transparentHaze = Color.argb(0, Color.red(hazeColor), Color.green(hazeColor), Color.blue(hazeColor))
            hazeShader = LinearGradient(
                0f, 0f, 0f, hBand,
                hazeColor,
                transparentHaze,
                Shader.TileMode.CLAMP,
            )
        }
        fill.shader = hazeShader
        fill.alpha = 255
        canvas.drawRect(0f, 0f, w, hBand, fill)
        fill.shader = null

        // 3. Subtle twinkling stars with 4-point cross flares on brightest stars
        if (starVis > 0.05f && quality.drawDustMotes) {
            for (i in 0 until starCount) {
                val sx = w * starXFrac[i]
                val sy = h * starYFrac[i]
                val horizonFade = (1f - (starYFrac[i] / 0.25f)).coerceIn(0f, 1f)
                val twinkle = 0.55f + 0.45f * sin(timeSec * 1.9f + starPhase[i])
                val a = (starVis * horizonFade * twinkle * 195f).toInt().coerceIn(0, 210)
                if (a > 6) {
                    fill.color = Color.argb(a, 232, 238, 255)
                    canvas.drawCircle(sx, sy, starSizePx[i], fill)
                    if (quality.drawSoftShadows && i % 5 == 0 && twinkle > 0.72f) {
                        val arm = starSizePx[i] * 3.1f
                        stroke.color = Color.argb((a * 0.65f).toInt(), 220, 232, 255)
                        stroke.strokeWidth = 1.1f
                        canvas.drawLine(sx - arm, sy, sx + arm, sy, stroke)
                        canvas.drawLine(sx, sy - arm, sx, sy + arm, stroke)
                    }
                }
            }
        }

        // 4. Diagonal volumetric sun shafts on HIGH quality during daytime / golden hour
        if (quality.drawSoftShadows && nightFactor < 0.75f) {
            val shaftAlpha = ((1f - nightFactor / 0.75f) * 34f).toInt().coerceIn(0, 38)
            if (shaftAlpha > 2) {
                if (sunShaftShader == null || abs(sunShaftHeight - h) > 2f) {
                    sunShaftHeight = h
                    sunShaftShader = LinearGradient(
                        0f, 0f, 0f, h * 0.85f,
                        intArrayOf(
                            Color.argb(64, 255, 240, 198),
                            Color.argb(24, 255, 226, 174),
                            Color.argb(0, 255, 220, 162),
                        ),
                        floatArrayOf(0f, 0.42f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                val tilt = if (glazeFromLeft) w * 0.24f else -w * 0.24f
                val baseStart = if (glazeFromLeft) w * 0.06f else w * 0.52f
                fill.shader = sunShaftShader
                fill.alpha = shaftAlpha * 3
                for (beam in 0 until 2) {
                    val xStart = baseStart + beam * w * 0.26f
                    val bw = w * (0.10f + beam * 0.03f)
                    cache.pathA.reset()
                    cache.pathA.moveTo(xStart, 0f)
                    cache.pathA.lineTo(xStart + bw, 0f)
                    cache.pathA.lineTo(xStart + bw * 1.6f + tilt, h * 0.82f)
                    cache.pathA.lineTo(xStart + tilt, h * 0.82f)
                    cache.pathA.close()
                    canvas.drawPath(cache.pathA, fill)
                }
                fill.shader = null
                fill.alpha = 255
            }
        }

        // 5. Soft warm local glow pools during dusk & moonlit night (MEDIUM & HIGH presets)
        if (warmLight > 0.05f && quality.drawCastShadows) {
            val pulse = 0.92f + 0.08f * sin(timeSec * 2.4f)

            proj.project(playerX, playerY, 0.85f, cache.p0)
            drawRadialGlow(
                canvas = canvas,
                shader = warmLanternShader,
                cx = cache.p0.x,
                cy = cache.p0.y,
                rx = proj.widthToPixels(3.5f),
                ry = proj.depthToPixels(3.1f),
                alpha = (warmLight * 102f * pulse).toInt().coerceIn(0, 128),
            )

            // Warm doorway spill pools in front of visible buildings
            for (entity in cache.sortedEntities) {
                if (entity is StructureEntity && entity.hasDoorway) {
                    proj.project(entity.x, entity.bounds.maxY + 0.45f, 0.4f, cache.p0)
                    drawRadialGlow(
                        canvas = canvas,
                        shader = warmLanternShader,
                        cx = cache.p0.x,
                        cy = cache.p0.y,
                        rx = proj.widthToPixels(2.6f),
                        ry = proj.depthToPixels(1.9f),
                        alpha = (warmLight * 86f * pulse).toInt().coerceIn(0, 112),
                    )
                }
            }

            val dp = world.discoveryPoint
            proj.project(dp.x, dp.y, 1.0f, cache.p0)
            if (cache.p0.x > -240f && cache.p0.x < w + 240f && cache.p0.y > -240f && cache.p0.y < h + 240f) {
                val cairnBoost = if (isDiscovered) 0.78f else 1.12f
                drawRadialGlow(
                    canvas = canvas,
                    shader = cairnGlowShader,
                    cx = cache.p0.x,
                    cy = cache.p0.y,
                    rx = proj.widthToPixels(4.0f),
                    ry = proj.depthToPixels(3.4f),
                    alpha = (warmLight * 116f * cairnBoost * pulse).toInt().coerceIn(0, 145),
                )
            }

            val lm = world.landmark
            proj.project(lm.x, lm.y, lm.height * 0.62f, cache.p0)
            if (cache.p0.x > -320f && cache.p0.x < w + 320f && cache.p0.y > -320f && cache.p0.y < h + 320f) {
                drawRadialGlow(
                    canvas = canvas,
                    shader = spireGlowShader,
                    cx = cache.p0.x,
                    cy = cache.p0.y,
                    rx = proj.widthToPixels(6.2f),
                    ry = proj.depthToPixels(5.4f),
                    alpha = (warmLight * 90f * pulse).toInt().coerceIn(0, 116),
                )
            }
        }

        // 6. Dynamic directional sunlight / moonlight sheen flipping across the sky on HIGH quality
        if (quality.drawSoftShadows && Color.alpha(glazeColor) > 0) {
            if (
                sunGlazeShader == null ||
                abs(sunGlazeWidth - w) > 2f ||
                abs(sunGlazeHeight - h) > 2f ||
                sunGlazeColorCached != glazeColor ||
                sunGlazeFromLeftCached != glazeFromLeft
            ) {
                sunGlazeWidth = w
                sunGlazeHeight = h
                sunGlazeColorCached = glazeColor
                sunGlazeFromLeftCached = glazeFromLeft
                val startX = if (glazeFromLeft) 0f else w
                val endX = if (glazeFromLeft) w * 0.72f else w * 0.28f
                val transparentGlaze = Color.argb(0, Color.red(glazeColor), Color.green(glazeColor), Color.blue(glazeColor))
                sunGlazeShader = LinearGradient(
                    startX, 0f, endX, h * 0.65f,
                    glazeColor,
                    transparentGlaze,
                    Shader.TileMode.CLAMP,
                )
            }
            fill.shader = sunGlazeShader
            fill.alpha = 255
            canvas.drawRect(0f, 0f, w, h, fill)
            fill.shader = null
        }

        // 7. Atmospheric optical corona + edge vignette (AGSL RuntimeShader on API 33+, Skia RadialGradient fallback otherwise)
        if (quality.drawSoftShadows) {
            val sunNormX = if (glazeFromLeft) 0.16f else 0.84f
            if (atmosphericPostFx.isAgslSupported) {
                atmosphericPostFx.drawPostAtmosphericGlaze(
                    canvas = canvas,
                    paint = fill,
                    viewportWidth = w,
                    viewportHeight = h,
                    sunNormX = sunNormX,
                    sunNormY = 0.08f,
                    nightFactor = nightFactor,
                    intensity = 0.85f,
                )
            } else {
                if (vignetteShader == null || abs(vignetteWidth - w) > 4f || abs(vignetteHeight - h) > 4f) {
                    vignetteWidth = w
                    vignetteHeight = h
                    vignetteShader = RadialGradient(
                        w * 0.5f,
                        h * 0.5f,
                        maxOf(w, h) * 0.68f,
                        intArrayOf(Color.TRANSPARENT, Color.argb(26, 28, 16, 10), Color.argb(62, 20, 12, 8)),
                        floatArrayOf(0.55f, 0.82f, 1f),
                        Shader.TileMode.CLAMP,
                    )
                }
                fill.shader = vignetteShader
                fill.alpha = 255
                canvas.drawRect(0f, 0f, w, h, fill)
                fill.shader = null
            }
        }

        fill.alpha = 255
    }

    private fun drawRadialGlow(
        canvas: Canvas,
        shader: RadialGradient,
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        alpha: Int,
    ) {
        if (alpha <= 2 || rx <= 2f || ry <= 2f) return
        val fill = cache.fillPaint
        fill.shader = shader
        fill.alpha = alpha
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(rx / 100f, ry / 100f)
        canvas.drawCircle(0f, 0f, 100f, fill)
        canvas.restore()
        fill.shader = null
        fill.alpha = 255
    }

    fun release() {
        mechRenderBridge.release()
    }
}
