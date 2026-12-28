package com.example.game.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.game.projection.Projection25D
import com.example.game.settings.QualityPreset
import com.example.game.world.DiscoveryPointEntity
import com.example.game.world.LandmarkEntity
import com.example.game.world.RockEntity
import com.example.game.world.RockVariant
import com.example.game.world.StructureEntity
import com.example.game.world.StructureKind
import com.example.game.world.VegetationEntity
import com.example.game.world.VegetationKind
import kotlin.math.cos
import kotlin.math.sin

/**
 * Procedurally renders 2.5D architectural structures, faceted desert rocks,
 * swaying desert vegetation, the towering Red Spire landmark, and the interactive
 * Sun-Dial Survey Cairn with mathematically grounded directional cast shadows.
 */
class StructureRenderer {

    // --- SHADOW PASS (always drawn flat on ground plane wz = 0) ---

    fun drawStructureShadow(
        canvas: Canvas,
        s: StructureEntity,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
        shadowAlphaScale: Float = 1f,
    ) {
        val minX = s.bounds.minX
        val maxX = s.bounds.maxX
        val minY = s.bounds.minY
        val maxY = s.bounds.maxY

        // Contact AO band directly under structure footprint
        proj.project(minX, minY, 0f, cache.p0)
        proj.project(maxX, maxY, 0f, cache.p1)
        val aoAlpha = ((if (s.isWalkableUnder) 32 else 74) * shadowAlphaScale).toInt().coerceIn(10, 90)
        cache.fillPaint.color = Color.argb(aoAlpha, 42, 24, 14)
        cache.rectA.set(cache.p0.x - 4f, cache.p0.y - 2f, cache.p1.x + 4f, cache.p1.y + 4f)
        canvas.drawRect(cache.rectA, cache.fillPaint)

        if (!quality.drawCastShadows) return

        val shDx = s.height * proj.shadowOffsetXPerMeter
        val shDy = s.height * proj.shadowOffsetYPerMeter
        val path = cache.shadowPath
        path.reset()

        if (s.isWalkableUnder) {
            // Walkable awning canopy casts a clean projected rectangle (no twisted wall hull)
            proj.project(minX + shDx, minY + shDy, 0f, cache.p0)
            proj.project(maxX + shDx, maxY + shDy, 0f, cache.p1)
            val canopyAlpha = (42f * shadowAlphaScale).toInt().coerceIn(10, 56)
            cache.fillPaint.color = Color.argb(canopyAlpha, 46, 26, 15)
            cache.rectA.set(cache.p0.x, cache.p0.y, cache.p1.x, cache.p1.y)
            canvas.drawRect(cache.rectA, cache.fillPaint)
            return
        }

        // Convex swept footprint hull supporting both East (+shDx) and West (-shDx) sun angles
        if (shDx >= 0f) {
            proj.project(minX, maxY, 0f, cache.p0)
            proj.project(maxX, maxY, 0f, cache.p1)
            proj.project(maxX, minY, 0f, cache.p2)
            proj.project(maxX + shDx, minY + shDy, 0f, cache.p3)
            proj.project(maxX + shDx, maxY + shDy, 0f, cache.p4)
            proj.project(minX + shDx, maxY + shDy, 0f, cache.p5)
        } else {
            proj.project(minX, minY, 0f, cache.p0)
            proj.project(minX, maxY, 0f, cache.p1)
            proj.project(maxX, maxY, 0f, cache.p2)
            proj.project(maxX + shDx, maxY + shDy, 0f, cache.p3)
            proj.project(minX + shDx, maxY + shDy, 0f, cache.p4)
            proj.project(minX + shDx, minY + shDy, 0f, cache.p5)
        }
        path.moveTo(cache.p0.x, cache.p0.y)
        path.lineTo(cache.p1.x, cache.p1.y)
        path.lineTo(cache.p2.x, cache.p2.y)
        path.lineTo(cache.p3.x, cache.p3.y)
        path.lineTo(cache.p4.x, cache.p4.y)
        path.lineTo(cache.p5.x, cache.p5.y)
        path.close()

        val alpha = (66f * shadowAlphaScale).toInt().coerceIn(14, 78)
        cache.fillPaint.color = Color.argb(alpha, 46, 26, 15)
        canvas.drawPath(path, cache.fillPaint)

        if (quality.drawSoftShadows) {
            val softAlpha = (26f * shadowAlphaScale).toInt().coerceIn(6, 36)
            cache.fillPaint.color = Color.argb(softAlpha, 46, 26, 15)
            path.offset(if (shDx >= 0f) 6f else -6f, 4f)
            canvas.drawPath(path, cache.fillPaint)
        }
    }

    fun drawRockShadow(
        canvas: Canvas,
        r: RockEntity,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
        shadowAlphaScale: Float = 1f,
    ) {
        proj.project(r.x, r.y, 0f, cache.p0)
        val rx = proj.widthToPixels(r.radiusX * 1.05f)
        val ry = proj.depthToPixels(r.radiusY * 0.96f)
        val aoAlpha = (80f * shadowAlphaScale).toInt().coerceIn(18, 92)
        cache.fillPaint.color = Color.argb(aoAlpha, 40, 22, 12)
        cache.rectA.set(cache.p0.x - rx, cache.p0.y - ry * 0.72f, cache.p0.x + rx, cache.p0.y + ry * 0.85f)
        canvas.drawOval(cache.rectA, cache.fillPaint)

        if (!quality.drawCastShadows) return
        val shX = r.x + r.height * proj.shadowOffsetXPerMeter * 0.68f
        val shY = r.y + r.height * proj.shadowOffsetYPerMeter * 0.68f
        proj.project(shX, shY, 0f, cache.p1)
        val dx = cache.p1.x - cache.p0.x
        val dy = cache.p1.y - cache.p0.y
        val path = cache.shadowPath
        path.reset()
        if (dx >= 0f) {
            path.moveTo(cache.p0.x - rx * 0.4f, cache.p0.y + ry * 0.65f)
            path.lineTo(cache.p0.x + rx * 0.85f, cache.p0.y - ry * 0.35f)
            path.lineTo(cache.p0.x + rx * 0.85f + dx, cache.p0.y - ry * 0.25f + dy)
            path.lineTo(cache.p0.x - rx * 0.1f + dx, cache.p0.y + ry * 0.65f + dy)
        } else {
            path.moveTo(cache.p0.x + rx * 0.4f, cache.p0.y + ry * 0.65f)
            path.lineTo(cache.p0.x - rx * 0.85f, cache.p0.y - ry * 0.35f)
            path.lineTo(cache.p0.x - rx * 0.85f + dx, cache.p0.y - ry * 0.25f + dy)
            path.lineTo(cache.p0.x + rx * 0.1f + dx, cache.p0.y + ry * 0.65f + dy)
        }
        path.close()
        val castAlpha = (58f * shadowAlphaScale).toInt().coerceIn(12, 72)
        cache.fillPaint.color = Color.argb(castAlpha, 46, 26, 15)
        canvas.drawPath(path, cache.fillPaint)
    }

    fun drawVegetationShadow(
        canvas: Canvas,
        v: VegetationEntity,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
        shadowAlphaScale: Float = 1f,
    ) {
        val ox = if (quality.drawCastShadows) v.height * proj.shadowOffsetXPerMeter * 0.34f else 0f
        val oy = if (quality.drawCastShadows) v.height * proj.shadowOffsetYPerMeter * 0.22f else 0.06f
        proj.project(v.x + ox, v.y + oy, 0f, cache.p0)
        val rx = proj.widthToPixels(v.radius * if (quality.drawCastShadows) 1.15f else 0.9f)
        val ry = proj.depthToPixels(v.radius * 0.72f)
        val alpha = (64f * shadowAlphaScale).toInt().coerceIn(14, 76)
        cache.fillPaint.color = Color.argb(alpha, 44, 26, 14)
        cache.rectA.set(cache.p0.x - rx, cache.p0.y - ry, cache.p0.x + rx, cache.p0.y + ry)
        canvas.drawOval(cache.rectA, cache.fillPaint)
    }

    fun drawLandmarkShadow(
        canvas: Canvas,
        l: LandmarkEntity,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
        shadowAlphaScale: Float = 1f,
    ) {
        if (!quality.drawCastShadows) return
        val shDx = l.height * proj.shadowOffsetXPerMeter * 0.82f
        val shDy = l.height * proj.shadowOffsetYPerMeter * 0.75f
        if (shDx >= 0f) {
            proj.project(l.bounds.minX, l.bounds.maxY, 0f, cache.p0)
            proj.project(l.bounds.maxX, l.bounds.maxY, 0f, cache.p1)
            proj.project(l.bounds.maxX, l.bounds.minY, 0f, cache.p2)
            proj.project(l.bounds.maxX + shDx, l.bounds.minY + shDy, 0f, cache.p3)
            proj.project(l.bounds.maxX + shDx, l.bounds.maxY + shDy, 0f, cache.p4)
            proj.project(l.bounds.minX + shDx * 0.85f, l.bounds.maxY + shDy * 0.92f, 0f, cache.p5)
        } else {
            proj.project(l.bounds.minX, l.bounds.minY, 0f, cache.p0)
            proj.project(l.bounds.minX, l.bounds.maxY, 0f, cache.p1)
            proj.project(l.bounds.maxX, l.bounds.maxY, 0f, cache.p2)
            proj.project(l.bounds.maxX + shDx * 0.85f, l.bounds.maxY + shDy * 0.92f, 0f, cache.p3)
            proj.project(l.bounds.minX + shDx, l.bounds.maxY + shDy, 0f, cache.p4)
            proj.project(l.bounds.minX + shDx, l.bounds.minY + shDy, 0f, cache.p5)
        }
        cache.shadowPath.reset()
        cache.shadowPath.moveTo(cache.p0.x, cache.p0.y)
        cache.shadowPath.lineTo(cache.p1.x, cache.p1.y)
        cache.shadowPath.lineTo(cache.p2.x, cache.p2.y)
        cache.shadowPath.lineTo(cache.p3.x, cache.p3.y)
        cache.shadowPath.lineTo(cache.p4.x, cache.p4.y)
        cache.shadowPath.lineTo(cache.p5.x, cache.p5.y)
        cache.shadowPath.close()
        val alpha = (56f * shadowAlphaScale).toInt().coerceIn(12, 68)
        cache.fillPaint.color = Color.argb(alpha, 48, 25, 16)
        canvas.drawPath(cache.shadowPath, cache.fillPaint)
    }

    // --- 2.5D SOLID ENTITY PASS ---

    fun drawStructure(
        canvas: Canvas,
        s: StructureEntity,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
        alpha: Float,
    ) {
        val savedLayer = if (alpha < 0.99f) {
            val pad = proj.widthToPixels(maxOf(s.width, s.height) * 0.8f + 2f)
            proj.project(s.x, s.y, s.height * 0.5f, cache.p0)
            canvas.saveLayerAlpha(
                cache.p0.x - pad,
                cache.p0.y - pad,
                cache.p0.x + pad,
                cache.p0.y + pad,
                (alpha * 255f).toInt().coerceIn(60, 255),
            )
        } else -1

        when (s.kind) {
            StructureKind.PERGOLA -> drawPergola(canvas, s, proj, cache, quality)
            StructureKind.WATER_BARREL -> drawBarrel(canvas, s, proj, cache)
            else -> drawArchitecturalBox(canvas, s, proj, cache, quality)
        }

        if (savedLayer != -1) {
            canvas.restoreToCount(savedLayer)
        }
    }

    private fun drawArchitecturalBox(
        canvas: Canvas,
        s: StructureEntity,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
    ) {
        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val x0 = s.bounds.minX
        val x1 = s.bounds.maxX
        val y0 = s.bounds.minY
        val y1 = s.bounds.maxY
        val h = s.height

        // Project 4 roof corners and 2 bottom front/side edges
        proj.project(x0, y0, h, cache.p0) // Roof NW
        proj.project(x1, y0, h, cache.p1) // Roof NE
        proj.project(x1, y1, h, cache.p2) // Roof SE
        proj.project(x0, y1, h, cache.p3) // Roof SW
        proj.project(x0, y1, 0f, cache.p4) // Base SW
        proj.project(x1, y1, 0f, cache.p5) // Base SE
        proj.project(x1, y0, 0f, cache.p6) // Base NE

        // Front & right architectural wall with sunlit gradient depth
        fill.color = s.frontColor
        canvas.drawRect(cache.p3.x, cache.p3.y, cache.p5.x, cache.p5.y, fill)

        val bevelW = (cache.p5.x - cache.p4.x) * 0.14f
        fill.color = s.sideColor
        canvas.drawRect(cache.p5.x - bevelW, cache.p3.y, cache.p5.x, cache.p5.y, fill)

        if (quality.drawGroundGrain) {
            cache.applyUnitLinearGradient(fill, cache.archVerticalLightShader, cache.p3.x, cache.p3.y, cache.p5.x, cache.p5.y)
            canvas.drawRect(cache.p3.x, cache.p3.y, cache.p5.x, cache.p5.y, fill)
            fill.shader = null
        }

        // Vertical wall masonry bands & sunlit cornice trim for tactile sandstone look
        if (quality.drawDetailedProps && h >= 2.2f) {
            stroke.color = Color.argb(46, 74, 42, 22)
            stroke.strokeWidth = 1.6f
            val bands = (h / 1.15f).toInt().coerceIn(2, 6)
            for (i in 1 until bands) {
                val bz = (h * i) / bands
                proj.project(x0, y1, bz, cache.p7)
                canvas.drawLine(cache.p7.x + 2f, cache.p7.y, cache.p5.x - 2f, cache.p7.y, stroke)
            }
            // Sunlit upper wall cornice highlight
            stroke.color = Color.argb(90, 255, 240, 210)
            stroke.strokeWidth = (2.0f * proj.zoom).coerceAtLeast(1.2f)
            canvas.drawLine(cache.p3.x + 2f, cache.p3.y + 2f, cache.p5.x - bevelW, cache.p3.y + 2f, stroke)
        }

        // Front-wall base weathering gradient band
        val baseH = proj.heightToPixels(0.32f.coerceAtMost(h * 0.3f))
        fill.color = Color.argb(54, 68, 38, 20)
        canvas.drawRect(cache.p4.x, cache.p4.y - baseH, cache.p5.x, cache.p5.y, fill)

        // Recessed arched doorway on front wall with warm interior lantern bounce
        if (s.hasDoorway) {
            val dw = s.width * 0.25f
            val dh = 1.85f.coerceAtMost(h * 0.65f)
            proj.project(s.x - dw * 0.5f, y1, dh, cache.p6)
            proj.project(s.x + dw * 0.5f, y1, 0f, cache.p7)
            fill.color = cache.colDoorFrame
            canvas.drawRoundRect(cache.p6.x - 5f, cache.p6.y - 5f, cache.p7.x + 5f, cache.p7.y, 12f, 12f, fill)
            fill.color = cache.colDoorDark
            canvas.drawRoundRect(cache.p6.x, cache.p6.y, cache.p7.x, cache.p7.y, 10f, 10f, fill)
            if (quality.drawDetailedProps) {
                cache.drawRadialShaderEllipse(
                    canvas = canvas,
                    shader = cache.getOrCreateGlowShader(cache.colBeaconGold),
                    cx = (cache.p6.x + cache.p7.x) * 0.5f,
                    cy = cache.p6.y + (cache.p7.y - cache.p6.y) * 0.42f,
                    rx = (cache.p7.x - cache.p6.x) * 0.48f,
                    ry = (cache.p7.y - cache.p6.y) * 0.45f,
                    alpha = 88,
                )
            }
        }

        // Watchtower recessed arrow slits with warm ember slit glow & scalloped banner
        if (s.kind == StructureKind.WATCHTOWER && quality.drawDetailedProps) {
            val slitOffsets = floatArrayOf(-0.95f, 0.95f)
            for (ox in slitOffsets) {
                proj.project(s.x + ox, y1, 4.7f, cache.p6)
                val sw = proj.widthToPixels(0.28f)
                val sh = proj.heightToPixels(0.95f)
                fill.color = cache.colDoorDark
                canvas.drawRoundRect(cache.p6.x - sw * 0.5f, cache.p6.y, cache.p6.x + sw * 0.5f, cache.p6.y + sh, 4f, 4f, fill)
                fill.color = Color.argb(140, 255, 184, 78)
                canvas.drawRoundRect(cache.p6.x - sw * 0.24f, cache.p6.y + 3f, cache.p6.x + sw * 0.24f, cache.p6.y + sh - 3f, 2f, 2f, fill)
            }
            if (s.accentColor != 0) {
                proj.project(s.x, y1, 3.65f, cache.p6)
                val bw = proj.widthToPixels(0.68f)
                val bh = proj.heightToPixels(1.55f)
                fill.color = s.accentColor
                cache.pathA.reset()
                cache.pathA.moveTo(cache.p6.x - bw * 0.5f, cache.p6.y)
                cache.pathA.lineTo(cache.p6.x + bw * 0.5f, cache.p6.y)
                cache.pathA.lineTo(cache.p6.x + bw * 0.5f, cache.p6.y + bh)
                cache.pathA.lineTo(cache.p6.x, cache.p6.y + bh * 0.80f)
                cache.pathA.lineTo(cache.p6.x - bw * 0.5f, cache.p6.y + bh)
                cache.pathA.close()
                canvas.drawPath(cache.pathA, fill)
            }
            // Side wooden ladder
            if (s.hasLadder) {
                stroke.color = cache.colWoodDark
                stroke.strokeWidth = (2.6f * proj.zoom).coerceAtLeast(1.6f)
                proj.project(x1 - 0.55f, y1, 0.1f, cache.p6)
                proj.project(x1 - 0.55f, y1, h - 0.4f, cache.p7)
                canvas.drawLine(cache.p6.x, cache.p6.y, cache.p7.x, cache.p7.y, stroke)
                val rungSpan = proj.widthToPixels(0.38f)
                canvas.drawLine(cache.p6.x - rungSpan, cache.p6.y, cache.p7.x - rungSpan, cache.p7.y, stroke)
                var rz = 0.55f
                while (rz < h - 0.6f) {
                    proj.project(x1 - 0.55f, y1, rz, cache.p6)
                    canvas.drawLine(cache.p6.x - rungSpan, cache.p6.y, cache.p6.x, cache.p6.y, stroke)
                    rz += 0.65f
                }
            }
        }

        // Supply crate cross-bracing
        if (s.kind == StructureKind.SUPPLY_CRATE) {
            stroke.color = cache.colWoodDark
            stroke.strokeWidth = 2f
            canvas.drawLine(cache.p3.x + 2f, cache.p3.y + 2f, cache.p5.x - 2f, cache.p5.y - 2f, stroke)
            canvas.drawLine(cache.p2.x - 2f, cache.p2.y + 2f, cache.p4.x + 2f, cache.p4.y - 2f, stroke)
        }

        // Top sunlit roof slab with diagonal lighting sheen
        fill.color = s.roofColor
        canvas.drawRect(cache.p0.x, cache.p0.y, cache.p2.x, cache.p2.y, fill)
        if (quality.drawGroundGrain) {
            cache.applyUnitLinearGradient(fill, cache.archRoofBevelShader, cache.p0.x, cache.p0.y, cache.p2.x, cache.p2.y)
            canvas.drawRect(cache.p0.x, cache.p0.y, cache.p2.x, cache.p2.y, fill)
            fill.shader = null
        }

        // Recessed roof terrace parapet lip for architectural realism
        if (quality.drawDetailedProps && (s.kind == StructureKind.WAYSTATION || s.kind == StructureKind.WATCHTOWER)) {
            val inset = proj.widthToPixels(0.38f)
            val insetY = proj.depthToPixels(0.36f)
            fill.color = Color.argb(46, 138, 88, 52)
            canvas.drawRect(cache.p0.x + inset, cache.p0.y + insetY, cache.p2.x - inset, cache.p2.y - insetY, fill)
            // Crenellations on Watchtower roof
            if (s.kind == StructureKind.WATCHTOWER) {
                val merlonCount = 4
                val mw = (cache.p2.x - cache.p0.x) / (merlonCount * 1.7f)
                val mh = proj.heightToPixels(0.38f)
                fill.color = s.roofColor
                stroke.color = Color.argb(90, 92, 56, 32)
                stroke.strokeWidth = 1.6f
                for (i in 0 until merlonCount) {
                    val mx = cache.p0.x + (i + 0.15f) * ((cache.p2.x - cache.p0.x) / merlonCount)
                    canvas.drawRect(mx, cache.p2.y - mh, mx + mw, cache.p2.y + 2f, fill)
                    canvas.drawRect(mx, cache.p2.y - mh, mx + mw, cache.p2.y + 2f, stroke)
                    canvas.drawRect(mx, cache.p0.y - mh, mx + mw, cache.p0.y + 2f, fill)
                }
            }
        }

        // Crisp subtle sandstone outline separating roof and front wall
        stroke.color = Color.argb(95, 76, 46, 26)
        stroke.strokeWidth = (1.6f * proj.zoom).coerceAtLeast(1.1f)
        canvas.drawRect(cache.p0.x, cache.p0.y, cache.p2.x, cache.p2.y, stroke)
        canvas.drawRect(cache.p3.x, cache.p3.y, cache.p5.x, cache.p5.y, stroke)

        // Slanted Oasis-Teal Fabric Awning protruding from Waystation front wall
        if (s.hasAwning && s.accentColor != 0) {
            val awZHigh = 2.48f
            val awZLow = 1.78f
            proj.project(x0 + 0.45f, y1, awZHigh, cache.p0)
            proj.project(x1 - 0.45f, y1, awZHigh, cache.p1)
            proj.project(x1 - 0.45f, y1 + s.awningDepth, awZLow, cache.p2)
            proj.project(x0 + 0.45f, y1 + s.awningDepth, awZLow, cache.p3)

            // Support timber poles
            stroke.color = cache.colWoodDark
            stroke.strokeWidth = (3.4f * proj.zoom).coerceAtLeast(2f)
            proj.project(x0 + 0.6f, y1 + s.awningDepth, 0f, cache.p6)
            canvas.drawLine(cache.p3.x + 6f, cache.p3.y, cache.p6.x, cache.p6.y, stroke)
            proj.project(x1 - 0.6f, y1 + s.awningDepth, 0f, cache.p7)
            canvas.drawLine(cache.p2.x - 6f, cache.p2.y, cache.p7.x, cache.p7.y, stroke)

            // Main teal canvas slope
            fill.color = s.accentColor
            canvas.drawRect(cache.p0.x, cache.p0.y, cache.p2.x, cache.p2.y, fill)

            // Cream sun-bleached awning stripes
            val stripes = 5
            val sw = (cache.p2.x - cache.p0.x) / (stripes * 2f)
            fill.color = cache.colAwningStripeLight
            for (i in 0 until stripes) {
                val sx = cache.p0.x + (i * 2f + 0.5f) * sw
                canvas.drawRect(sx, cache.p0.y, sx + sw * 0.85f, cache.p2.y, fill)
            }
            // Front valence drape
            fill.color = Color.argb(72, 24, 62, 58)
            canvas.drawRect(cache.p3.x, cache.p3.y, cache.p2.x, cache.p2.y + 8f * proj.zoom, fill)
        }
    }

    private fun drawPergola(
        canvas: Canvas,
        s: StructureEntity,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
    ) {
        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val x0 = s.bounds.minX
        val x1 = s.bounds.maxX
        val y0 = s.bounds.minY
        val y1 = s.bounds.maxY
        val h = s.height

        // 4 sturdy timber posts
        stroke.color = cache.colWoodDark
        stroke.strokeWidth = (5.5f * proj.zoom).coerceAtLeast(3f)
        val corners = arrayOf(x0 + 0.2f to y0 + 0.2f, x1 - 0.2f to y0 + 0.2f, x0 + 0.2f to y1 - 0.2f, x1 - 0.2f to y1 - 0.2f)
        for ((px, py) in corners) {
            proj.project(px, py, 0f, cache.p0)
            proj.project(px, py, h, cache.p1)
            canvas.drawLine(cache.p0.x, cache.p0.y, cache.p1.x, cache.p1.y, stroke)
        }

        // Cross timber roof frame + striped terracotta shade canopy
        proj.project(x0, y0, h, cache.p0)
        proj.project(x1, y1, h, cache.p2)
        fill.color = s.roofColor
        canvas.drawRect(cache.p0.x, cache.p0.y, cache.p2.x, cache.p2.y, fill)

        if (quality.drawDetailedProps) {
            val slats = 4
            val slH = (cache.p2.y - cache.p0.y) / (slats * 2f)
            fill.color = s.accentColor
            for (i in 0 until slats) {
                val sy = cache.p0.y + (i * 2f + 0.5f) * slH
                canvas.drawRect(cache.p0.x + 2f, sy, cache.p2.x - 2f, sy + slH * 0.85f, fill)
            }
        }
        stroke.color = cache.colWoodDark
        stroke.strokeWidth = (3f * proj.zoom).coerceAtLeast(2f)
        canvas.drawRect(cache.p0.x, cache.p0.y, cache.p2.x, cache.p2.y, stroke)
    }

    private fun drawBarrel(
        canvas: Canvas,
        s: StructureEntity,
        proj: Projection25D,
        cache: RenderCache,
    ) {
        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        proj.project(s.x, s.y, 0f, cache.p0)
        proj.project(s.x, s.y, s.height, cache.p1)
        val rx = proj.widthToPixels(s.width * 0.48f)
        val ry = proj.depthToPixels(s.depth * 0.36f)
        fill.color = s.frontColor
        canvas.drawRect(cache.p0.x - rx, cache.p1.y, cache.p0.x + rx, cache.p0.y, fill)
        fill.color = s.sideColor
        canvas.drawRect(cache.p0.x + rx * 0.1f, cache.p1.y, cache.p0.x + rx, cache.p0.y, fill)
        // Iron hoops
        stroke.color = s.accentColor
        stroke.strokeWidth = (2.2f * proj.zoom).coerceAtLeast(1.4f)
        val h1 = cache.p1.y + (cache.p0.y - cache.p1.y) * 0.32f
        val h2 = cache.p1.y + (cache.p0.y - cache.p1.y) * 0.72f
        canvas.drawLine(cache.p0.x - rx, h1, cache.p0.x + rx, h1, stroke)
        canvas.drawLine(cache.p0.x - rx, h2, cache.p0.x + rx, h2, stroke)
        // Top lid
        fill.color = s.roofColor
        canvas.drawOval(cache.p1.x - rx, cache.p1.y - ry, cache.p1.x + rx, cache.p1.y + ry, fill)
    }

    fun drawRock(
        canvas: Canvas,
        r: RockEntity,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
        alpha: Float,
    ) {
        val savedLayer = if (alpha < 0.99f) {
            proj.project(r.x, r.y, r.height * 0.5f, cache.p0)
            val pad = proj.widthToPixels(maxOf(r.radiusX, r.height) * 1.5f)
            canvas.saveLayerAlpha(cache.p0.x - pad, cache.p0.y - pad, cache.p0.x + pad, cache.p0.y + pad, (alpha * 255f).toInt())
        } else -1

        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val h = r.height
        val rx = r.radiusX
        val ry = r.radiusY
        val taper = when (r.variant) {
            RockVariant.BOULDER -> 0.72f
            RockVariant.SLAB -> 0.88f
            RockVariant.MESA_STEP -> 0.80f
            RockVariant.SPIRE_BUTTRESS -> 0.60f
        }
        val skew = ((r.seed % 11) - 5) * 0.04f

        // Base front-left, front-right, back-left, back-right
        proj.project(r.x - rx, r.y + ry * 0.4f, 0f, cache.p0)
        proj.project(r.x - rx * 0.1f + skew * rx, r.y + ry, 0f, cache.p1)
        proj.project(r.x + rx, r.y + ry * 0.35f, 0f, cache.p2)
        // Top ridge
        proj.project(r.x - rx * taper, r.y - ry * 0.18f, h * 0.88f, cache.p3)
        proj.project(r.x + skew * rx, r.y + ry * 0.15f, h, cache.p4)
        proj.project(r.x + rx * taper, r.y - ry * 0.15f, h * 0.84f, cache.p5)
        proj.project(r.x, r.y - ry * taper * 0.85f, h * 0.92f, cache.p6)

        // Front-left sunlit face
        cache.pathA.reset()
        cache.pathA.moveTo(cache.p0.x, cache.p0.y)
        cache.pathA.lineTo(cache.p1.x, cache.p1.y)
        cache.pathA.lineTo(cache.p4.x, cache.p4.y)
        cache.pathA.lineTo(cache.p3.x, cache.p3.y)
        cache.pathA.close()
        fill.color = if (r.variant == RockVariant.SPIRE_BUTTRESS) cache.colSpireBand2 else cache.colRockFront
        canvas.drawPath(cache.pathA, fill)

        // Front-right shaded face
        cache.pathB.reset()
        cache.pathB.moveTo(cache.p1.x, cache.p1.y)
        cache.pathB.lineTo(cache.p2.x, cache.p2.y)
        cache.pathB.lineTo(cache.p5.x, cache.p5.y)
        cache.pathB.lineTo(cache.p4.x, cache.p4.y)
        cache.pathB.close()
        fill.color = if (r.variant == RockVariant.SPIRE_BUTTRESS) cache.colSpireShadow else cache.colRockSide
        canvas.drawPath(cache.pathB, fill)

        // Top plateau sunlit facet
        cache.pathC.reset()
        cache.pathC.moveTo(cache.p3.x, cache.p3.y)
        cache.pathC.lineTo(cache.p4.x, cache.p4.y)
        cache.pathC.lineTo(cache.p5.x, cache.p5.y)
        cache.pathC.lineTo(cache.p6.x, cache.p6.y)
        cache.pathC.close()
        fill.color = if (r.variant == RockVariant.SPIRE_BUTTRESS) cache.colSpireTop else cache.colRockTop
        canvas.drawPath(cache.pathC, fill)

        if (quality.drawDetailedProps && h >= 1.2f) {
            // Geological strata band & sunlit quartz mineral vein across rock face
            proj.project(r.x - rx * 0.85f, r.y + ry * 0.45f, h * 0.46f, cache.p0)
            proj.project(r.x + rx * 0.82f, r.y + ry * 0.42f, h * 0.42f, cache.p2)
            stroke.color = Color.argb(72, 92, 46, 26)
            stroke.strokeWidth = (2.4f * proj.zoom).coerceAtLeast(1.3f)
            canvas.drawLine(cache.p0.x, cache.p0.y, cache.p2.x, cache.p2.y, stroke)

            proj.project(r.x - rx * 0.72f, r.y + ry * 0.38f, h * 0.62f, cache.p0)
            proj.project(r.x + rx * 0.56f, r.y + ry * 0.36f, h * 0.58f, cache.p2)
            stroke.color = Color.argb(66, 248, 222, 184)
            stroke.strokeWidth = (1.6f * proj.zoom).coerceAtLeast(1.0f)
            canvas.drawLine(cache.p0.x, cache.p0.y, cache.p2.x, cache.p2.y, stroke)
        }

        // Crisp sunlit NW crest bevel rim
        stroke.color = Color.argb(115, 246, 198, 152)
        stroke.strokeWidth = (1.7f * proj.zoom).coerceAtLeast(1.1f)
        canvas.drawLine(cache.p3.x, cache.p3.y, cache.p4.x, cache.p4.y, stroke)
        stroke.color = Color.argb(72, 74, 38, 22)
        stroke.strokeWidth = (1.3f * proj.zoom).coerceAtLeast(1f)
        canvas.drawPath(cache.pathC, stroke)

        if (savedLayer != -1) canvas.restoreToCount(savedLayer)
    }

    fun drawVegetation(
        canvas: Canvas,
        v: VegetationEntity,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
        timeSec: Float,
    ) {
        val fill = cache.fillPaint
        val sway = if (quality.drawWindSway) sin(timeSec * 2.1f + v.phaseOffset) * 0.08f * proj.scale else 0f
        proj.project(v.x, v.y, 0f, cache.p0)
        proj.project(v.x, v.y, v.height, cache.p1)
        val rx = proj.widthToPixels(v.radius)
        val ry = proj.depthToPixels(v.radius * 0.85f)

        when (v.kind) {
            VegetationKind.SAGE_BUSH -> {
                // Dark base cluster
                fill.color = cache.colSageDark
                canvas.drawOval(cache.p0.x - rx * 0.92f, cache.p0.y - ry * 0.78f, cache.p0.x + rx * 0.92f, cache.p0.y + ry * 0.55f, fill)
                // Mid foliage puffs with slight breeze sway
                fill.color = cache.colSageMid
                val cx = cache.p1.x + sway
                val cy = cache.p1.y
                canvas.drawCircle(cx - rx * 0.36f, cy + ry * 0.25f, rx * 0.52f, fill)
                canvas.drawCircle(cx + rx * 0.38f, cy + ry * 0.28f, rx * 0.48f, fill)
                canvas.drawCircle(cx, cy - ry * 0.05f, rx * 0.56f, fill)
                // Sunlit NW crown highlights + tiny desert sage blossoms
                fill.color = cache.colSageTop
                canvas.drawCircle(cx - rx * 0.20f, cy - ry * 0.14f, rx * 0.36f, fill)
                if (quality.drawDetailedProps) {
                    canvas.drawCircle(cx + rx * 0.22f, cy + ry * 0.02f, rx * 0.25f, fill)
                    fill.color = Color.argb(215, 244, 198, 108)
                    canvas.drawCircle(cx - rx * 0.24f, cy - ry * 0.22f, (rx * 0.11f).coerceAtLeast(1.8f), fill)
                    canvas.drawCircle(cx + rx * 0.18f, cy - ry * 0.06f, (rx * 0.09f).coerceAtLeast(1.5f), fill)
                }
            }
            VegetationKind.GRASS_TUFT -> {
                val stroke = cache.strokePaint
                stroke.strokeCap = Paint.Cap.ROUND
                stroke.strokeWidth = (2.6f * proj.zoom).coerceAtLeast(1.5f)
                for (i in -2..2) {
                    val spread = i * rx * 0.38f
                    stroke.color = if (i < 0) cache.colGrassLight else cache.colGrassDark
                    val tipX = cache.p0.x + spread + sway * 1.4f
                    val tipY = cache.p1.y + kotlin.math.abs(i) * 3f
                    canvas.drawLine(cache.p0.x + spread * 0.25f, cache.p0.y, tipX, tipY, stroke)
                    if (quality.drawDetailedProps && kotlin.math.abs(i) <= 1) {
                        fill.color = Color.argb(200, 244, 218, 146)
                        canvas.drawCircle(tipX, tipY, (2.1f * proj.zoom).coerceAtLeast(1.3f), fill)
                    }
                }
            }
            VegetationKind.DRY_SHRUB -> {
                val stroke = cache.strokePaint
                stroke.strokeCap = Paint.Cap.ROUND
                stroke.strokeWidth = (2.4f * proj.zoom).coerceAtLeast(1.4f)
                stroke.color = cache.colDryShrubDark
                canvas.drawLine(cache.p0.x, cache.p0.y, cache.p1.x - rx * 0.45f + sway, cache.p1.y, stroke)
                canvas.drawLine(cache.p0.x, cache.p0.y, cache.p1.x + rx * 0.50f + sway, cache.p1.y + 3f, stroke)
                stroke.color = cache.colDryShrubLight
                canvas.drawLine(cache.p0.x, cache.p0.y, cache.p1.x + sway * 1.1f, cache.p1.y - ry * 0.25f, stroke)
            }
            VegetationKind.AGAVE -> {
                val blades = 7
                val stroke = cache.strokePaint
                stroke.strokeWidth = (1.3f * proj.zoom).coerceAtLeast(1f)
                for (i in 0 until blades) {
                    val a = i * (6.28318f / blades) + (v.seed and 7) * 0.2f
                    val bx = cache.p0.x + cos(a) * rx * 0.95f + sway * 0.35f
                    val by = cache.p0.y + sin(a) * ry * 0.72f - (if (i % 2 == 0) proj.heightToPixels(v.height * 0.45f) else 0f)
                    cache.pathA.reset()
                    cache.pathA.moveTo(cache.p0.x, cache.p0.y - proj.heightToPixels(0.18f))
                    cache.pathA.lineTo(cache.p0.x + cos(a + 0.35f) * rx * 0.28f, cache.p0.y + sin(a + 0.35f) * ry * 0.2f)
                    cache.pathA.lineTo(bx, by)
                    cache.pathA.lineTo(cache.p0.x + cos(a - 0.35f) * rx * 0.28f, cache.p0.y + sin(a - 0.35f) * ry * 0.2f)
                    cache.pathA.close()
                    fill.color = if (sin(a) < 0f) cache.colAgaveTop else cache.colAgaveMid
                    canvas.drawPath(cache.pathA, fill)
                    if (quality.drawDetailedProps) {
                        stroke.color = Color.argb(120, 142, 204, 188)
                        canvas.drawLine(cache.p0.x, cache.p0.y - proj.heightToPixels(0.16f), bx, by, stroke)
                    }
                }
                if (quality.drawDetailedProps) {
                    fill.color = Color.argb(235, 240, 148, 96)
                    canvas.drawCircle(cache.p0.x, cache.p0.y - proj.heightToPixels(0.22f), (rx * 0.14f).coerceAtLeast(2.2f), fill)
                }
            }
        }
    }

    /**
     * Draws the towering stepped desert monolith ("The Red Spire") with atmospheric warmth.
     */
    fun drawLandmark(
        canvas: Canvas,
        l: LandmarkEntity,
        proj: Projection25D,
        cache: RenderCache,
        alpha: Float,
    ) {
        val savedLayer = if (alpha < 0.99f) {
            proj.project(l.x, l.y, l.height * 0.45f, cache.p0)
            val pad = proj.widthToPixels(l.width * 1.15f)
            canvas.saveLayerAlpha(cache.p0.x - pad, cache.p0.y - pad, cache.p0.x + pad, cache.p0.y + pad, (alpha * 255f).toInt())
        } else -1

        // Three stepped geological tiers tapering upward for unmistakable 2.5D monumentality
        drawSpireTier(canvas, l.x, l.y, l.width, l.depth, 0f, l.height * 0.38f, proj, cache, cache.colSpireBand1, cache.colSpireShadow, cache.colSpireBand2)
        drawSpireTier(canvas, l.x - 0.5f, l.y - 0.3f, l.width * 0.72f, l.depth * 0.74f, l.height * 0.34f, l.height * 0.74f, proj, cache, cache.colSpireBand2, cache.colSpireBand3, cache.colSpireTop)
        drawSpireTier(canvas, l.x + 0.6f, l.y - 0.2f, l.width * 0.38f, l.depth * 0.48f, l.height * 0.68f, l.height, proj, cache, cache.colSpireBand1, cache.colSpireShadow, cache.colSpireTop)

        // Soft atmospheric desert haze & radiant warm sun-corona around Red Spire peak
        proj.project(l.x, l.y, l.height, cache.p0)
        cache.drawRadialShaderEllipse(
            canvas = canvas,
            shader = cache.sunCoronaShader,
            cx = cache.p0.x,
            cy = cache.p0.y + 8f,
            rx = proj.widthToPixels(l.width * 0.85f),
            ry = proj.widthToPixels(l.width * 0.55f),
            alpha = 115,
        )

        if (savedLayer != -1) canvas.restoreToCount(savedLayer)
    }

    private fun drawSpireTier(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        w: Float,
        d: Float,
        zBot: Float,
        zTop: Float,
        proj: Projection25D,
        cache: RenderCache,
        frontCol: Int,
        sideCol: Int,
        topCol: Int,
    ) {
        val hw = w * 0.5f
        val hd = d * 0.5f
        val tw = hw * 0.84f
        val td = hd * 0.82f

        proj.project(cx - hw, cy + hd, zBot, cache.p0)
        proj.project(cx + hw * 0.18f, cy + hd + 0.3f, zBot, cache.p1)
        proj.project(cx + hw, cy + hd * 0.85f, zBot, cache.p2)
        proj.project(cx - tw, cy + td * 0.3f, zTop, cache.p3)
        proj.project(cx + tw * 0.15f, cy + td * 0.45f, zTop, cache.p4)
        proj.project(cx + tw, cy + td * 0.25f, zTop, cache.p5)
        proj.project(cx, cy - td, zTop, cache.p6)

        // Sunlit west/south face
        cache.pathA.reset()
        cache.pathA.moveTo(cache.p0.x, cache.p0.y)
        cache.pathA.lineTo(cache.p1.x, cache.p1.y)
        cache.pathA.lineTo(cache.p4.x, cache.p4.y)
        cache.pathA.lineTo(cache.p3.x, cache.p3.y)
        cache.pathA.close()
        cache.fillPaint.color = frontCol
        canvas.drawPath(cache.pathA, cache.fillPaint)

        // Shaded east face
        cache.pathB.reset()
        cache.pathB.moveTo(cache.p1.x, cache.p1.y)
        cache.pathB.lineTo(cache.p2.x, cache.p2.y)
        cache.pathB.lineTo(cache.p5.x, cache.p5.y)
        cache.pathB.lineTo(cache.p4.x, cache.p4.y)
        cache.pathB.close()
        cache.fillPaint.color = sideCol
        canvas.drawPath(cache.pathB, cache.fillPaint)

        // Sun-baked plateau top
        cache.pathC.reset()
        cache.pathC.moveTo(cache.p3.x, cache.p3.y)
        cache.pathC.lineTo(cache.p4.x, cache.p4.y)
        cache.pathC.lineTo(cache.p5.x, cache.p5.y)
        cache.pathC.lineTo(cache.p6.x, cache.p6.y)
        cache.pathC.close()
        cache.fillPaint.color = topCol
        canvas.drawPath(cache.pathC, cache.fillPaint)
    }

    /**
     * Draws the interactive Sun-Dial Survey Cairn discovery point with pulsing ground ring
     * and animated brass gnomon beacon.
     */
    fun drawDiscoveryPoint(
        canvas: Canvas,
        d: DiscoveryPointEntity,
        proj: Projection25D,
        cache: RenderCache,
        isDiscovered: Boolean,
        isInRange: Boolean,
        timeSec: Float,
    ) {
        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        proj.project(d.x, d.y, 0f, cache.p0)

        // Pulsing interaction ring on the ground
        val pulse = 0.5f + 0.5f * sin(timeSec * 3.1f)
        val ringCol = if (isDiscovered) cache.colBeaconGold else cache.colBeaconTeal
        val baseRx = proj.widthToPixels(if (isInRange) 1.55f + pulse * 0.25f else 1.25f + pulse * 0.2f)
        val baseRy = proj.depthToPixels(if (isInRange) 1.55f + pulse * 0.25f else 1.25f + pulse * 0.2f)

        stroke.color = Color.argb(if (isInRange) 210 else 135, Color.red(ringCol), Color.green(ringCol), Color.blue(ringCol))
        stroke.strokeWidth = (if (isInRange) 3.4f else 2.2f) * proj.zoom
        cache.rectA.set(cache.p0.x - baseRx, cache.p0.y - baseRy, cache.p0.x + baseRx, cache.p0.y + baseRy)
        canvas.drawOval(cache.rectA, stroke)

        // Sunlit stone circular plinth with engraved brass compass dial
        val plinthRx = proj.widthToPixels(0.96f)
        val plinthRy = proj.depthToPixels(0.78f)
        fill.color = Color.parseColor("#B89872")
        canvas.drawOval(cache.p0.x - plinthRx, cache.p0.y - plinthRy * 0.65f, cache.p0.x + plinthRx, cache.p0.y + plinthRy * 0.85f, fill)

        proj.project(d.x, d.y, 0.42f, cache.p1)
        fill.color = Color.parseColor("#E3C99F")
        canvas.drawOval(cache.p1.x - plinthRx * 0.96f, cache.p1.y - plinthRy * 0.72f, cache.p1.x + plinthRx * 0.96f, cache.p1.y + plinthRy * 0.72f, fill)
        stroke.color = Color.argb(145, 212, 162, 74)
        stroke.strokeWidth = (1.6f * proj.zoom).coerceAtLeast(1.1f)
        canvas.drawOval(cache.p1.x - plinthRx * 0.72f, cache.p1.y - plinthRy * 0.52f, cache.p1.x + plinthRx * 0.72f, cache.p1.y + plinthRy * 0.52f, stroke)

        // Stacked sandstone survey cairn stones
        val radii = floatArrayOf(0.54f, 0.40f, 0.26f)
        val heights = floatArrayOf(0.65f, 1.08f, 1.44f)
        for (i in 0..2) {
            proj.project(d.x, d.y, heights[i], cache.p2)
            val sr = proj.widthToPixels(radii[i])
            val sry = proj.depthToPixels(radii[i] * 0.68f)
            fill.color = if (i % 2 == 0) cache.colRockFront else cache.colRockTop
            canvas.drawOval(cache.p2.x - sr, cache.p2.y - sry, cache.p2.x + sr, cache.p2.y + sry, fill)
            stroke.color = Color.argb(90, 255, 232, 198)
            stroke.strokeWidth = 1.2f
            canvas.drawArc(cache.p2.x - sr, cache.p2.y - sry, cache.p2.x + sr, cache.p2.y + sry, 195f, 150f, false, stroke)
        }

        // Brass sundial gnomon fin & glowing beacon crystal at apex with HDR bloom
        proj.project(d.x, d.y, d.height, cache.p3)
        stroke.color = cache.colBrass
        stroke.strokeWidth = (3.4f * proj.zoom).coerceAtLeast(2f)
        canvas.drawLine(cache.p2.x, cache.p2.y, cache.p3.x, cache.p3.y, stroke)

        val orbR = proj.widthToPixels(0.22f + pulse * 0.04f)
        val orbY = cache.p3.y - proj.heightToPixels(0.22f * pulse)
        val beaconShader = cache.getOrCreateGlowShader(ringCol)
        cache.drawRadialShaderEllipse(
            canvas = canvas,
            shader = beaconShader,
            cx = cache.p3.x,
            cy = orbY,
            rx = orbR * 3.4f,
            ry = orbR * 3.4f,
            alpha = (165 + pulse * 65f).toInt().coerceIn(110, 235),
        )
        fill.color = ringCol
        canvas.drawCircle(cache.p3.x, orbY, orbR, fill)
        fill.color = Color.argb(235, 255, 255, 255)
        canvas.drawCircle(cache.p3.x, orbY, orbR * 0.45f, fill)
    }
}
