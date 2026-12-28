package com.example.game.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import com.example.game.projection.Projection25D
import com.example.game.settings.QualityPreset
import com.example.game.world.DesertWorld
import com.example.game.world.GroundPatch
import kotlin.math.abs
import kotlin.random.Random

/**
 * Renders the desert basin floor, distant sunlit mesa horizon silhouettes,
 * sculpted multi-toned dune swells, compacted caravan trails, beveled flagstone
 * courtyards, and frustum-culled deterministic sand ripples & pebbles.
 * Avoids any full-world or per-frame bitmap/shader allocations.
 */
class GroundRenderer {

    private var cachedHeight = -1f
    private var cachedGradient: LinearGradient? = null

    fun drawGround(
        canvas: Canvas,
        world: DesertWorld,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
    ) {
        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val vw = proj.viewportWidth
        val vh = proj.viewportHeight

        // 1. Base desert gradient sky/sand tone adapting gently north-to-south
        if (cachedGradient == null || abs(cachedHeight - vh) > 2f) {
            cachedHeight = vh
            cachedGradient = LinearGradient(
                0f, 0f, 0f, vh,
                intArrayOf(
                    Color.parseColor("#C5875E"), // Warm sunlit mesa horizon north
                    Color.parseColor("#D49E6E"), // Upper basin warm ochre
                    Color.parseColor("#DFB883"), // Golden midday basin sand
                    Color.parseColor("#E9CD9D"), // Bright sunlit dune foreground south
                ),
                floatArrayOf(0f, 0.24f, 0.62f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        fill.shader = cachedGradient
        canvas.drawRect(0f, 0f, vw, vh, fill)
        fill.shader = null

        // Subtle distant sandstone mesa ridge silhouettes along northern edge (parallax-tinted)
        if (quality.drawGroundGrain) {
            val horizonY = vh * 0.14f
            val parallaxX = -(proj.cameraX * 1.8f) % (vw * 0.65f)
            cache.pathA.reset()
            cache.pathA.moveTo(-vw, 0f)
            cache.pathA.lineTo(vw * 2f, 0f)
            cache.pathA.lineTo(vw * 2f, horizonY * 0.72f)
            cache.pathA.lineTo(parallaxX + vw * 1.25f, horizonY * 0.56f)
            cache.pathA.lineTo(parallaxX + vw * 1.12f, horizonY * 0.38f)
            cache.pathA.lineTo(parallaxX + vw * 0.88f, horizonY * 0.38f)
            cache.pathA.lineTo(parallaxX + vw * 0.76f, horizonY * 0.64f)
            cache.pathA.lineTo(parallaxX + vw * 0.52f, horizonY * 0.48f)
            cache.pathA.lineTo(parallaxX + vw * 0.34f, horizonY * 0.48f)
            cache.pathA.lineTo(parallaxX + vw * 0.22f, horizonY * 0.68f)
            cache.pathA.lineTo(parallaxX - vw * 0.12f, horizonY * 0.44f)
            cache.pathA.lineTo(parallaxX - vw * 0.38f, horizonY * 0.62f)
            cache.pathA.lineTo(-vw, horizonY * 0.70f)
            cache.pathA.close()
            fill.color = Color.argb(34, 152, 86, 56)
            canvas.drawPath(cache.pathA, fill)
        }

        // 2. Sculpted dune swells and basin ground patches
        for (patch in world.groundPatches) {
            proj.project(patch.x, patch.y, 0f, cache.p0)
            val rx = proj.widthToPixels(patch.radiusX)
            val ry = proj.depthToPixels(patch.radiusY)
            if (cache.p0.x + rx < 0f || cache.p0.x - rx > vw ||
                cache.p0.y + ry < 0f || cache.p0.y - ry > vh
            ) {
                continue
            }
            if (patch.isFlagstone) {
                drawFlagstonePatch(canvas, patch, proj, cache, quality)
            } else {
                fill.color = patch.color
                cache.rectA.set(cache.p0.x - rx, cache.p0.y - ry, cache.p0.x + rx, cache.p0.y + ry)
                canvas.drawOval(cache.rectA, fill)
                if (quality.drawGroundGrain) {
                    // Sunlit NW windward dune crest + soft SE leeward trough
                    cache.drawRadialShaderEllipse(
                        canvas = canvas,
                        shader = cache.duneCrestShader,
                        cx = cache.p0.x - rx * 0.16f,
                        cy = cache.p0.y - ry * 0.18f,
                        rx = rx * 0.84f,
                        ry = ry * 0.76f,
                        alpha = 185,
                    )
                    cache.drawRadialShaderEllipse(
                        canvas = canvas,
                        shader = cache.duneTroughShader,
                        cx = cache.p0.x + rx * 0.22f,
                        cy = cache.p0.y + ry * 0.22f,
                        rx = rx * 0.78f,
                        ry = ry * 0.68f,
                        alpha = 145,
                    )
                }
            }
        }

        // 3. Spacious sandy caravan trails connecting every area
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
        // Feathered outer sandy berm
        if (quality.drawGroundGrain) {
            for (seg in world.pathSegments) {
                proj.project(seg.x1, seg.y1, 0f, cache.p0)
                proj.project(seg.x2, seg.y2, 0f, cache.p1)
                stroke.color = Color.argb(66, 174, 122, 72)
                stroke.strokeWidth = proj.widthToPixels(seg.width * 1.18f)
                canvas.drawLine(cache.p0.x, cache.p0.y, cache.p1.x, cache.p1.y, stroke)
            }
        }
        // Outer worn path rim
        for (seg in world.pathSegments) {
            proj.project(seg.x1, seg.y1, 0f, cache.p0)
            proj.project(seg.x2, seg.y2, 0f, cache.p1)
            stroke.color = cache.colPathEdge
            stroke.strokeWidth = proj.widthToPixels(seg.width)
            canvas.drawLine(cache.p0.x, cache.p0.y, cache.p1.x, cache.p1.y, stroke)
        }
        // Bright packed sand center
        for (seg in world.pathSegments) {
            proj.project(seg.x1, seg.y1, 0f, cache.p0)
            proj.project(seg.x2, seg.y2, 0f, cache.p1)
            stroke.color = if (seg.isStone) cache.colPathStone else cache.colPathCore
            stroke.strokeWidth = proj.widthToPixels(seg.width * 0.74f)
            canvas.drawLine(cache.p0.x, cache.p0.y, cache.p1.x, cache.p1.y, stroke)
            if (quality.drawDetailedProps && !seg.isStone) {
                // Subtle sunlit center crown highlight
                stroke.color = Color.argb(68, 255, 245, 224)
                stroke.strokeWidth = proj.widthToPixels(seg.width * 0.34f)
                canvas.drawLine(cache.p0.x, cache.p0.y, cache.p1.x, cache.p1.y, stroke)
            }
        }
        // Subtle stepping slabs on stone-paved path segments
        if (quality.drawDetailedProps) {
            for (seg in world.pathSegments) {
                if (!seg.isStone) continue
                val steps = 6
                for (i in 1 until steps) {
                    val t = i.toFloat() / steps
                    val wx = seg.x1 + (seg.x2 - seg.x1) * t
                    val wy = seg.y1 + (seg.y2 - seg.y1) * t
                    proj.project(wx, wy, 0f, cache.p0)
                    val sw = proj.widthToPixels(0.92f)
                    val sh = proj.depthToPixels(0.58f)
                    cache.rectA.set(cache.p0.x - sw * 0.5f, cache.p0.y - sh * 0.5f, cache.p0.x + sw * 0.5f, cache.p0.y + sh * 0.5f)
                    fill.color = Color.argb(138, 214, 188, 148)
                    canvas.drawRoundRect(cache.rectA, sw * 0.18f, sh * 0.2f, fill)
                    // Sunlit top chamfer highlight
                    stroke.color = Color.argb(95, 252, 236, 206)
                    stroke.strokeWidth = 1.4f
                    canvas.drawLine(cache.rectA.left + 3f, cache.rectA.top + 1.5f, cache.rectA.right - 3f, cache.rectA.top + 1.5f, stroke)
                    stroke.color = Color.argb(72, 128, 92, 58)
                    canvas.drawRoundRect(cache.rectA, sw * 0.18f, sh * 0.2f, stroke)
                }
            }
        }

        // 4. Frustum-culled ground chunk ripples & pebbles
        val visible = cache.visibleBounds
        for (chunk in world.chunks) {
            if (!chunk.bounds.intersects(visible)) continue

            if (quality.drawGroundGrain) {
                stroke.strokeWidth = (1.6f * proj.zoom).coerceAtLeast(1.1f)
                for (r in chunk.ripples) {
                    proj.project(r.x, r.y, 0f, cache.p0)
                    val lenPx = proj.widthToPixels(r.length)
                    val chPx = proj.depthToPixels(r.curveHeight)
                    cache.pathA.reset()
                    cache.pathA.moveTo(cache.p0.x - lenPx * 0.5f, cache.p0.y)
                    cache.pathA.quadTo(cache.p0.x, cache.p0.y - chPx, cache.p0.x + lenPx * 0.5f, cache.p0.y)
                    stroke.color = cache.colRippleLight
                    canvas.drawPath(cache.pathA, stroke)

                    cache.pathA.offset(0f, chPx * 0.45f)
                    stroke.color = cache.colRippleShade
                    canvas.drawPath(cache.pathA, stroke)
                }
            }

            val pebbleCount = quality.maxPebblesPerChunk.coerceAtMost(chunk.pebbles.size)
            for (i in 0 until pebbleCount) {
                val p = chunk.pebbles[i]
                proj.project(p.x, p.y, 0f, cache.p0)
                val rx = proj.widthToPixels(p.radiusX)
                val ry = proj.depthToPixels(p.radiusY)
                if (quality.drawDetailedProps && rx > 2.4f) {
                    fill.color = Color.argb(42, 46, 26, 14)
                    canvas.drawOval(cache.p0.x - rx + 1.4f, cache.p0.y - ry + 1.6f, cache.p0.x + rx + 1.4f, cache.p0.y + ry + 1.6f, fill)
                }
                fill.color = p.color
                canvas.drawOval(cache.p0.x - rx, cache.p0.y - ry, cache.p0.x + rx, cache.p0.y + ry, fill)
            }
        }

        // 5. Recessed oasis cistern with beveled masonry coping & shimmering mineral pool
        proj.project(-12.6f, -13.2f, 0f, cache.p0)
        val cisW = proj.widthToPixels(4.4f)
        val cisH = proj.depthToPixels(2.8f)
        if (cache.p0.x + cisW > 0f && cache.p0.x - cisW < vw &&
            cache.p0.y + cisH > 0f && cache.p0.y - cisH < vh
        ) {
            cache.rectA.set(cache.p0.x - cisW * 0.5f, cache.p0.y - cisH * 0.5f, cache.p0.x + cisW * 0.5f, cache.p0.y + cisH * 0.5f)
            // Outer sandstone masonry coping
            fill.color = Color.parseColor("#B69872")
            canvas.drawRoundRect(cache.rectA, 16f, 16f, fill)
            cache.rectB.set(cache.rectA.left + 7f, cache.rectA.top + 7f, cache.rectA.right - 7f, cache.rectA.bottom - 7f)
            fill.color = Color.parseColor("#755E44")
            canvas.drawRoundRect(cache.rectB, 11f, 11f, fill)
            // Shimmering mineral water surface inside cistern
            val waterInset = 11f
            cache.rectB.set(cache.rectA.left + waterInset, cache.rectA.top + waterInset, cache.rectA.right - waterInset, cache.rectA.bottom - waterInset)
            fill.shader = cache.waterPoolShader
            cache.shaderMatrix.setScale(cache.rectB.width() / 200f, cache.rectB.height() / 200f)
            cache.shaderMatrix.postTranslate(cache.rectB.centerX(), cache.rectB.centerY())
            cache.waterPoolShader.setLocalMatrix(cache.shaderMatrix)
            canvas.drawRoundRect(cache.rectB, 9f, 9f, fill)
            fill.shader = null
            // Crisp sunlit stone coping bevel & water glint
            stroke.color = Color.argb(115, 248, 232, 200)
            stroke.strokeWidth = 1.8f
            canvas.drawLine(cache.rectA.left + 12f, cache.rectA.top + 2f, cache.rectA.right - 12f, cache.rectA.top + 2f, stroke)
            stroke.color = Color.argb(105, 68, 48, 32)
            stroke.strokeWidth = 2f
            canvas.drawRoundRect(cache.rectA, 16f, 16f, stroke)
            stroke.color = Color.argb(120, 178, 244, 242)
            stroke.strokeWidth = 1.6f
            canvas.drawLine(cache.rectB.centerX() - cache.rectB.width() * 0.22f, cache.rectB.centerY() - 2f, cache.rectB.centerX() + cache.rectB.width() * 0.14f, cache.rectB.centerY() - 2f, stroke)
        }
    }

    private fun drawFlagstonePatch(
        canvas: Canvas,
        patch: GroundPatch,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
    ) {
        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val rx = proj.widthToPixels(patch.radiusX)
        val ry = proj.depthToPixels(patch.radiusY)

        // Outer soft sandy rim
        fill.color = Color.argb(150, 194, 150, 102)
        cache.rectA.set(cache.p0.x - rx * 1.10f, cache.p0.y - ry * 1.10f, cache.p0.x + rx * 1.10f, cache.p0.y + ry * 1.10f)
        canvas.drawOval(cache.rectA, fill)

        // Inner paved courtyard
        fill.color = patch.color
        cache.rectA.set(cache.p0.x - rx, cache.p0.y - ry, cache.p0.x + rx, cache.p0.y + ry)
        canvas.drawOval(cache.rectA, fill)

        if (!quality.drawDetailedProps) return

        val rng = Random(patch.seed.toLong())
        val stoneCount = 15
        for (i in 0 until stoneCount) {
            val ox = (rng.nextFloat() - 0.5f) * patch.radiusX * 1.40f
            val oy = (rng.nextFloat() - 0.5f) * patch.radiusY * 1.40f
            proj.project(patch.x + ox, patch.y + oy, 0f, cache.p1)
            val sw = proj.widthToPixels(0.62f + rng.nextFloat() * 0.68f)
            val sh = proj.depthToPixels(0.42f + rng.nextFloat() * 0.44f)
            cache.rectB.set(cache.p1.x - sw * 0.5f, cache.p1.y - sh * 0.5f, cache.p1.x + sw * 0.5f, cache.p1.y + sh * 0.5f)
            val shadeTint = if (i % 3 == 0) Color.argb(68, 255, 242, 218) else Color.argb(48, 214, 182, 140)
            fill.color = shadeTint
            canvas.drawRoundRect(cache.rectB, 6f, 6f, fill)
            // Sunlit top chamfer highlight
            stroke.color = Color.argb(72, 255, 244, 224)
            stroke.strokeWidth = 1.1f
            canvas.drawLine(cache.rectB.left + 4f, cache.rectB.top + 1.2f, cache.rectB.right - 4f, cache.rectB.top + 1.2f, stroke)
            stroke.color = cache.colFlagstoneLine
            stroke.strokeWidth = (1.3f * proj.zoom).coerceAtLeast(1f)
            canvas.drawRoundRect(cache.rectB, 6f, 6f, stroke)
        }
    }
}
