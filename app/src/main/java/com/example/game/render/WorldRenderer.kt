package com.example.game.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Shader
import com.example.game.character.CharacterArtwork
import com.example.game.character.CharacterPose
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
 * 1. Ground plane, caravan trails, and culled chunk details
 * 2. Flat directional cast shadows & contact shadows
 * 3. Depth-sorted world entities + articulated player explorer
 * 4. Foreground occlusion fading + translucent silhouette hint
 * 5. Atmospheric sunlight glaze & desert dust particles
 */
class WorldRenderer {

    val cache = RenderCache()
    private val groundRenderer = GroundRenderer()
    private val structureRenderer = StructureRenderer()
    private val characterArtwork = CharacterArtwork()
    private val wildlifeRenderer = WildlifeRenderer()

    // Smooth per-entity foreground fade map keyed by entity id
    private val occlusionAlphas = HashMap<String, Float>(24)
    private var hazeShader: LinearGradient? = null
    private var hazeHeight = -1f
    private var sunGlazeShader: LinearGradient? = null
    private var sunGlazeWidth = -1f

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
    ): RenderStats {
        // 1. Compute conservative frustum bounds for culling
        val visible = proj.computeVisibleWorldBounds(cache.visibleBounds)

        // 2. Ground layer (sand, trails, flagstones, ripples, pebbles)
        groundRenderer.drawGround(canvas, world, proj, cache, quality)

        // 3. Collect & cull visible entities into reusable ArrayList
        val drawList = cache.sortedEntities
        drawList.clear()
        var culled = 0
        for (entity in world.entities) {
            val extraHeightPad = entity.height * 0.9f
            val isVisible = visible.intersects(
                entity.bounds.minX - 1f,
                entity.bounds.minY - extraHeightPad,
                entity.bounds.maxX + entity.height * proj.shadowOffsetXPerMeter + 1f,
                entity.bounds.maxY + entity.height * proj.shadowOffsetYPerMeter + 1.5f,
            )
            if (isVisible) {
                drawList.add(entity)
            } else {
                culled++
            }
        }

        // 4. Depth sort back-to-front by projected ground depth (sortY ascending)
        drawList.sortBy { it.sortY }

        // 5. Flat ground-plane shadows pass (prevents shadows from floating over objects)
        for (entity in drawList) {
            when (entity) {
                is StructureEntity -> structureRenderer.drawStructureShadow(canvas, entity, proj, cache, quality)
                is RockEntity -> structureRenderer.drawRockShadow(canvas, entity, proj, cache, quality)
                is VegetationEntity -> structureRenderer.drawVegetationShadow(canvas, entity, proj, cache, quality)
                is LandmarkEntity -> structureRenderer.drawLandmarkShadow(canvas, entity, proj, cache, quality)
                is DiscoveryPointEntity -> {
                    // Discovery plinth uses compact contact shadow
                    proj.project(entity.x + 0.14f, entity.y + 0.10f, 0f, cache.p0)
                    val rx = proj.widthToPixels(1.05f)
                    val ry = proj.depthToPixels(0.84f)
                    cache.fillPaint.color = Color.argb(66, 42, 24, 14)
                    canvas.drawOval(cache.p0.x - rx, cache.p0.y - ry, cache.p0.x + rx, cache.p0.y + ry, cache.fillPaint)
                }
            }
        }

        // Player ground shadow
        characterArtwork.drawShadow(
            canvas = canvas,
            proj = proj,
            cache = cache,
            worldX = playerX,
            worldY = playerY,
            pose = playerPose,
            drawCastShadow = quality.drawCastShadows,
            drawSoftLayer = quality.drawSoftShadows,
        )

        // Dust puffs, wildlife shadows & critters skitter low over the sand
        wildlifeRenderer.drawShadows(canvas, wildlife, proj, visible, cache, quality)
        projectiles.drawShadows(canvas, proj, cache, quality)
        particles.drawFootstepPuffs(canvas, proj, cache, quality)
        wildlifeRenderer.drawWildlife(canvas, wildlife, proj, visible, cache, quality)

        // Compute player's screen silhouette box for foreground occlusion detection
        proj.project(playerX, playerY, 0f, cache.p6)
        proj.project(playerX, playerY, 1.95f, cache.p7)
        val pHalfW = proj.widthToPixels(0.45f)
        val pLeft = cache.p6.x - pHalfW
        val pRight = cache.p6.x + pHalfW
        val pTop = cache.p7.y
        val pBottom = cache.p6.y

        // 6. Interleaved depth-sorted draw pass
        var playerDrawn = false
        var occludedCount = 0
        var playerOccluded = false

        for (entity in drawList) {
            // Draw player as soon as we reach the first entity closer (greater sortY) than the player
            if (!playerDrawn && entity.sortY >= playerY) {
                characterArtwork.drawCharacter(canvas, proj, cache, playerX, playerY, playerPose, silhouetteOnly = false)
                playerDrawn = true
            }

            // Compute smooth opacity fade if this tall foreground object currently obscures the player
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
            characterArtwork.drawCharacter(canvas, proj, cache, playerX, playerY, playerPose, silhouetteOnly = false)
        }

        // Draw subtle translucent explorer silhouette when obscured by foreground architecture
        if (playerOccluded && quality.drawOccludedSilhouette) {
            characterArtwork.drawCharacter(canvas, proj, cache, playerX, playerY, playerPose, silhouetteOnly = true)
        }

        // 7. Active manual-fired bolts, impact sparks, ambient dust motes & atmosphere
        projectiles.drawProjectiles(canvas, proj, cache)
        particles.drawAmbientMotes(canvas, proj, cache, quality)
        drawAtmosphere(canvas, proj, quality)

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

    private fun drawAtmosphere(canvas: Canvas, proj: Projection25D, quality: QualityPreset) {
        val fill = cache.fillPaint
        // Soft warm northern atmospheric haze framing the Red Spire distance
        val hBand = proj.viewportHeight * 0.24f
        if (hazeShader == null || kotlin.math.abs(hazeHeight - hBand) > 2f) {
            hazeHeight = hBand
            hazeShader = LinearGradient(
                0f, 0f, 0f, hBand,
                Color.argb(66, 240, 194, 148),
                Color.argb(0, 240, 194, 148),
                Shader.TileMode.CLAMP,
            )
        }
        fill.shader = hazeShader
        canvas.drawRect(0f, 0f, proj.viewportWidth, hBand, fill)
        fill.shader = null

        // Upper-left warm afternoon sunlight sheen on HIGH quality
        if (quality.drawSoftShadows) {
            val w = proj.viewportWidth
            if (sunGlazeShader == null || kotlin.math.abs(sunGlazeWidth - w) > 2f) {
                sunGlazeWidth = w
                sunGlazeShader = LinearGradient(
                    0f, 0f, w * 0.72f, proj.viewportHeight * 0.65f,
                    Color.argb(34, 255, 232, 178),
                    Color.argb(0, 255, 232, 178),
                    Shader.TileMode.CLAMP,
                )
            }
            fill.shader = sunGlazeShader
            canvas.drawRect(0f, 0f, w, proj.viewportHeight, fill)
            fill.shader = null
        }
    }
}
