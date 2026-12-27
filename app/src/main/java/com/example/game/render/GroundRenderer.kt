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
import kotlin.random.Random

/**
 * Renders the desert basin floor, compacted caravan trails, flagstone courtyards,
 * and frustum-culled deterministic sand ripples & pebbles.
 * Avoids any full-world bitmap allocation.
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

        // 1. Base desert gradient sky/sand tone adapting gently north-to-south
        val vh = proj.viewportHeight
        if (cachedGradient == null || kotlin.math.abs(cachedHeight - vh) > 2f) {
            cachedHeight = vh
            cachedGradient = LinearGradient(
                0f, 0f, 0f, vh,
                intArrayOf(
                    Color.parseColor("#C99166"), // Warm sunlit mesa haze north
                    Color.parseColor("#DAB07A"), // Basin ochre mid
                    Color.parseColor("#E6C695"), // Bright cream sand south
                ),
                floatArrayOf(0f, 0.45f, 1f),
                Shader.TileMode.CLAMP,
            )
        }
        fill.shader = cachedGradient
        canvas.drawRect(0f, 0f, proj.viewportWidth, vh, fill)
        fill.shader = null

        // 2. Soft dune swells and basin ground patches
        for (patch in world.groundPatches) {
            proj.project(patch.x, patch.y, 0f, cache.p0)
            val rx = proj.widthToPixels(patch.radiusX)
            val ry = proj.depthToPixels(patch.radiusY)
            if (cache.p0.x + rx < 0f || cache.p0.x - rx > proj.viewportWidth ||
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
                    fill.color = Color.argb(30, 255, 240, 210)
                    cache.rectB.set(
                        cache.p0.x - rx * 0.72f,
                        cache.p0.y - ry * 0.68f,
                        cache.p0.x + rx * 0.56f,
                        cache.p0.y + ry * 0.45f,
                    )
                    canvas.drawOval(cache.rectB, fill)
                }
            }
        }

        // 3. Spacious sandy caravan trails connecting every area
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND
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
            stroke.strokeWidth = proj.widthToPixels(seg.width * 0.76f)
            canvas.drawLine(cache.p0.x, cache.p0.y, cache.p1.x, cache.p1.y, stroke)
        }
        // Subtle stepping slabs on stone-paved path segments
        if (quality.drawDetailedProps) {
            for (seg in world.pathSegments) {
                if (!seg.isStone) continue
                val steps = 5
                for (i in 1 until steps) {
                    val t = i.toFloat() / steps
                    val wx = seg.x1 + (seg.x2 - seg.x1) * t
                    val wy = seg.y1 + (seg.y2 - seg.y1) * t
                    proj.project(wx, wy, 0f, cache.p0)
                    val sw = proj.widthToPixels(0.9f)
                    val sh = proj.depthToPixels(0.58f)
                    cache.rectA.set(cache.p0.x - sw * 0.5f, cache.p0.y - sh * 0.5f, cache.p0.x + sw * 0.5f, cache.p0.y + sh * 0.5f)
                    fill.color = Color.argb(120, 206, 180, 140)
                    canvas.drawRoundRect(cache.rectA, sw * 0.18f, sh * 0.2f, fill)
                    stroke.color = Color.argb(65, 130, 96, 62)
                    stroke.strokeWidth = 1.4f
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
                fill.color = p.color
                canvas.drawOval(cache.p0.x - rx, cache.p0.y - ry, cache.p0.x + rx, cache.p0.y + ry, fill)
            }
        }

        // 5. Subtle dry cistern recessed pool outline
        proj.project(-12.6f, -13.2f, 0f, cache.p0)
        val cisW = proj.widthToPixels(4.2f)
        val cisH = proj.depthToPixels(2.6f)
        if (cache.p0.x + cisW > 0f && cache.p0.x - cisW < proj.viewportWidth &&
            cache.p0.y + cisH > 0f && cache.p0.y - cisH < vh
        ) {
            cache.rectA.set(cache.p0.x - cisW * 0.5f, cache.p0.y - cisH * 0.5f, cache.p0.x + cisW * 0.5f, cache.p0.y + cisH * 0.5f)
            fill.color = Color.parseColor("#8A765D")
            canvas.drawRoundRect(cache.rectA, 12f, 12f, fill)
            cache.rectB.set(cache.rectA.left + 8f, cache.rectA.top + 8f, cache.rectA.right - 8f, cache.rectA.bottom - 8f)
            fill.color = Color.parseColor("#A58D6E")
            canvas.drawRoundRect(cache.rectB, 8f, 8f, fill)
            stroke.color = Color.argb(90, 74, 54, 38)
            stroke.strokeWidth = 2f
            canvas.drawRoundRect(cache.rectA, 12f, 12f, stroke)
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
        fill.color = Color.argb(145, 198, 156, 108)
        cache.rectA.set(cache.p0.x - rx * 1.08f, cache.p0.y - ry * 1.08f, cache.p0.x + rx * 1.08f, cache.p0.y + ry * 1.08f)
        canvas.drawOval(cache.rectA, fill)

        // Inner paved courtyard
        fill.color = patch.color
        cache.rectA.set(cache.p0.x - rx, cache.p0.y - ry, cache.p0.x + rx, cache.p0.y + ry)
        canvas.drawOval(cache.rectA, fill)

        if (!quality.drawDetailedProps) return

        val rng = Random(patch.seed.toLong())
        val stoneCount = 12
        stroke.color = cache.colFlagstoneLine
        stroke.strokeWidth = (1.3f * proj.zoom).coerceAtLeast(1f)
        for (i in 0 until stoneCount) {
            val ox = (rng.nextFloat() - 0.5f) * patch.radiusX * 1.35f
            val oy = (rng.nextFloat() - 0.5f) * patch.radiusY * 1.35f
            proj.project(patch.x + ox, patch.y + oy, 0f, cache.p1)
            val sw = proj.widthToPixels(0.65f + rng.nextFloat() * 0.65f)
            val sh = proj.depthToPixels(0.45f + rng.nextFloat() * 0.42f)
            cache.rectB.set(cache.p1.x - sw * 0.5f, cache.p1.y - sh * 0.5f, cache.p1.x + sw * 0.5f, cache.p1.y + sh * 0.5f)
            fill.color = Color.argb(55, 255, 240, 214)
            canvas.drawRoundRect(cache.rectB, 6f, 6f, fill)
            canvas.drawRoundRect(cache.rectB, 6f, 6f, stroke)
        }
    }
}
