package com.example.game.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import com.example.game.projection.Projection25D
import com.example.game.projection.ScreenPoint
import com.example.game.projection.WorldBounds
import com.example.game.settings.QualityPreset
import com.example.game.world.WildlifeCritter
import com.example.game.world.WildlifeKind
import com.example.game.world.WildlifeSystem
import kotlin.math.cos
import kotlin.math.sin

/**
 * Allocation-free procedural Canvas renderer for wandering desert scorpions and sand lizards.
 * Projects body segments, elevated curved scorpion tails, undulating lizard tails,
 * articulated legs, carapace specular glints, and grounded contact shadows cleanly with 2.5D camera.
 */
class WildlifeRenderer {

    private val colScorpionBody = Color.parseColor("#6B3B21")     // Warm mahogany chitin
    private val colScorpionLight = Color.parseColor("#A46238")    // Sunlit ridge highlight
    private val colScorpionSpec = Color.parseColor("#E3A676")     // Glossy chitin specular ridge
    private val colScorpionDark = Color.parseColor("#3E2012")     // Legs & segment shade
    private val colStinger = Color.parseColor("#F5B64C")          // Glowing amber stinger tip

    private val colLizardBody = Color.parseColor("#6C7D4C")       // Desert olive skink
    private val colLizardLight = Color.parseColor("#AEC074")      // Sunlit dorsal ridge
    private val colLizardSpec = Color.parseColor("#DCE6A8")       // Scale highlight
    private val colLizardStripe = Color.parseColor("#474E2E")     // Dorsal diamond markings
    private val colLizardBelly = Color.parseColor("#C7A76B")      // Warm sand flank

    private val colOutline = Color.argb(150, 26, 15, 10)
    private val colShadow = Color.argb(74, 42, 24, 14)

    private val s0 = ScreenPoint()
    private val s1 = ScreenPoint()
    private val s2 = ScreenPoint()
    private val s3 = ScreenPoint()
    private val s4 = ScreenPoint()

    fun drawShadows(
        canvas: Canvas,
        wildlife: WildlifeSystem,
        proj: Projection25D,
        visible: WorldBounds,
        cache: RenderCache,
        quality: QualityPreset,
    ) {
        val maxRender = if (quality == QualityPreset.LOW) minOf(6, wildlife.count) else wildlife.count
        val fill = cache.fillPaint
        fill.color = colShadow

        for (i in 0 until maxRender) {
            val c = wildlife.critters[i]
            if (!visible.intersects(c.x - 1f, c.y - 1f, c.x + 1f, c.y + 1f)) continue

            proj.project(c.x + 0.05f, c.y + 0.04f, 0f, s0)
            val rx = proj.widthToPixels(if (c.kind == WildlifeKind.SCORPION) 0.24f * c.bodyScale else 0.20f * c.bodyScale)
            val ry = proj.depthToPixels(if (c.kind == WildlifeKind.SCORPION) 0.16f * c.bodyScale else 0.11f * c.bodyScale)
            if (quality.drawSoftShadows) {
                cache.drawRadialShaderEllipse(canvas, cache.softShadowRadialShader, s0.x, s0.y, rx * 1.32f, ry * 1.32f, 118)
            } else {
                canvas.drawOval(s0.x - rx, s0.y - ry, s0.x + rx, s0.y + ry, fill)
            }
        }
    }

    fun drawWildlife(
        canvas: Canvas,
        wildlife: WildlifeSystem,
        proj: Projection25D,
        visible: WorldBounds,
        cache: RenderCache,
        quality: QualityPreset,
    ) {
        val maxRender = if (quality == QualityPreset.LOW) minOf(6, wildlife.count) else wildlife.count
        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val capBackup = stroke.strokeCap
        val joinBackup = stroke.strokeJoin
        stroke.strokeCap = Paint.Cap.ROUND
        stroke.strokeJoin = Paint.Join.ROUND

        for (i in 0 until maxRender) {
            val c = wildlife.critters[i]
            if (!visible.intersects(c.x - 1f, c.y - 1f, c.x + 1f, c.y + 1f)) continue

            when (c.kind) {
                WildlifeKind.SCORPION -> drawScorpion(canvas, c, proj, fill, stroke, quality)
                WildlifeKind.LIZARD -> drawLizard(canvas, c, proj, fill, stroke, quality)
            }
        }

        stroke.strokeCap = capBackup
        stroke.strokeJoin = joinBackup
    }

    private fun drawScorpion(
        canvas: Canvas,
        c: WildlifeCritter,
        proj: Projection25D,
        fill: Paint,
        stroke: Paint,
        quality: QualityPreset,
    ) {
        val scale = proj.scale * c.bodyScale
        val fx = cos(c.headingRad)
        val fy = sin(c.headingRad)
        val rx = -fy
        val ry = fx
        val detail = quality != QualityPreset.LOW

        fun pt(f: Float, r: Float, z: Float, out: ScreenPoint) {
            proj.project(
                c.x + (fx * f + rx * r) * c.bodyScale,
                c.y + (fy * f + ry * r) * c.bodyScale,
                z * c.bodyScale,
                out,
            )
        }

        val stride = sin(c.gaitPhase) * if (c.speed > 0.1f) 0.055f else 0.008f
        val tailSway = sin(c.gaitPhase * 0.45f) * 0.04f

        if (detail) {
            stroke.color = colScorpionDark
            stroke.strokeWidth = (0.026f * scale).coerceAtLeast(1.1f)
            for (legIdx in 0 until 4) {
                val baseF = 0.09f - legIdx * 0.068f
                val step = if (legIdx % 2 == 0) stride else -stride
                pt(baseF, -0.07f, 0.04f, s0)
                pt(baseF + step, -0.22f, 0.01f, s1)
                canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
                pt(baseF, 0.07f, 0.04f, s0)
                pt(baseF - step, 0.22f, 0.01f, s1)
                canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
            }
        }

        val clawSpread = 0.115f + sin(c.gaitPhase * 0.35f) * 0.015f
        pt(0.14f, -0.06f, 0.06f, s0)
        pt(0.27f, -clawSpread, 0.07f, s1)
        pt(0.36f, -clawSpread * 0.65f, 0.06f, s2)
        stroke.color = colOutline
        stroke.strokeWidth = (0.058f * scale).coerceAtLeast(2.2f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        canvas.drawLine(s1.x, s1.y, s2.x, s2.y, stroke)
        stroke.color = colScorpionLight
        stroke.strokeWidth = (0.036f * scale).coerceAtLeast(1.3f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        canvas.drawLine(s1.x, s1.y, s2.x, s2.y, stroke)

        pt(0.14f, 0.06f, 0.06f, s0)
        pt(0.27f, clawSpread, 0.07f, s1)
        pt(0.36f, clawSpread * 0.65f, 0.06f, s2)
        stroke.color = colOutline
        stroke.strokeWidth = (0.058f * scale).coerceAtLeast(2.2f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        canvas.drawLine(s1.x, s1.y, s2.x, s2.y, stroke)
        stroke.color = colScorpionBody
        stroke.strokeWidth = (0.036f * scale).coerceAtLeast(1.3f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        canvas.drawLine(s1.x, s1.y, s2.x, s2.y, stroke)

        pt(-0.15f, 0f, 0.06f, s0)
        pt(0.14f, 0f, 0.06f, s1)
        stroke.color = colOutline
        stroke.strokeWidth = (0.175f * scale).coerceAtLeast(4.5f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        stroke.color = colScorpionBody
        stroke.strokeWidth = (0.145f * scale).coerceAtLeast(3.5f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)

        if (detail) {
            pt(-0.08f, -0.02f, 0.09f, s0)
            pt(0.10f, -0.02f, 0.09f, s1)
            stroke.color = colScorpionLight
            stroke.strokeWidth = (0.058f * scale).coerceAtLeast(1.6f)
            canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
            // Specular chitin glint
            pt(-0.03f, -0.03f, 0.10f, s0)
            pt(0.06f, -0.03f, 0.10f, s1)
            stroke.color = colScorpionSpec
            stroke.strokeWidth = (0.022f * scale).coerceAtLeast(1.0f)
            canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        }

        pt(-0.16f, tailSway * 0.4f, 0.08f, s0)
        pt(-0.30f, tailSway * 0.8f, 0.22f, s1)
        pt(-0.26f, tailSway, 0.38f, s2)
        pt(-0.12f, tailSway * 1.1f, 0.44f, s3)
        pt(-0.04f, tailSway * 1.1f, 0.40f, s4)

        stroke.color = colOutline
        stroke.strokeWidth = (0.078f * scale).coerceAtLeast(2.6f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        canvas.drawLine(s1.x, s1.y, s2.x, s2.y, stroke)
        canvas.drawLine(s2.x, s2.y, s3.x, s3.y, stroke)
        stroke.color = colScorpionLight
        stroke.strokeWidth = (0.050f * scale).coerceAtLeast(1.6f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        canvas.drawLine(s1.x, s1.y, s2.x, s2.y, stroke)
        canvas.drawLine(s2.x, s2.y, s3.x, s3.y, stroke)

        fill.color = Color.argb(95, 255, 200, 90)
        canvas.drawCircle(s4.x, s4.y, (0.058f * scale).coerceAtLeast(2.2f), fill)
        fill.color = colStinger
        canvas.drawCircle(s4.x, s4.y, (0.036f * scale).coerceAtLeast(1.5f), fill)
    }

    private fun drawLizard(
        canvas: Canvas,
        c: WildlifeCritter,
        proj: Projection25D,
        fill: Paint,
        stroke: Paint,
        quality: QualityPreset,
    ) {
        val scale = proj.scale * c.bodyScale
        val fx = cos(c.headingRad)
        val fy = sin(c.headingRad)
        val rx = -fy
        val ry = fx
        val detail = quality != QualityPreset.LOW

        fun pt(f: Float, r: Float, z: Float, out: ScreenPoint) {
            proj.project(
                c.x + (fx * f + rx * r) * c.bodyScale,
                c.y + (fy * f + ry * r) * c.bodyScale,
                z * c.bodyScale,
                out,
            )
        }

        val swayAmp = if (c.speed > 0.1f) 0.08f else 0.02f
        val wag1 = sin(c.gaitPhase) * swayAmp
        val wag2 = sin(c.gaitPhase - 1.2f) * swayAmp * 1.6f
        val legStride = sin(c.gaitPhase) * if (c.speed > 0.1f) 0.06f else 0f

        if (detail) {
            stroke.color = colLizardStripe
            stroke.strokeWidth = (0.032f * scale).coerceAtLeast(1.2f)
            pt(0.10f, -0.05f, 0.04f, s0)
            pt(0.16f + legStride, -0.17f, 0.01f, s1)
            canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
            pt(0.10f, 0.05f, 0.04f, s0)
            pt(0.16f - legStride, 0.17f, 0.01f, s1)
            canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
            pt(-0.10f, -0.05f, 0.04f, s0)
            pt(-0.16f - legStride, -0.17f, 0.01f, s1)
            canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
            pt(-0.10f, 0.05f, 0.04f, s0)
            pt(-0.16f + legStride, 0.17f, 0.01f, s1)
            canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        }

        pt(-0.15f, -wag1 * 0.25f, 0.05f, s0)
        pt(-0.34f, wag1, 0.04f, s1)
        pt(-0.56f, wag2, 0.03f, s2)
        stroke.color = colOutline
        stroke.strokeWidth = (0.082f * scale).coerceAtLeast(2.6f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        stroke.strokeWidth = (0.048f * scale).coerceAtLeast(1.8f)
        canvas.drawLine(s1.x, s1.y, s2.x, s2.y, stroke)
        stroke.color = colLizardBelly
        stroke.strokeWidth = (0.058f * scale).coerceAtLeast(1.8f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        stroke.color = colLizardLight
        stroke.strokeWidth = (0.032f * scale).coerceAtLeast(1.1f)
        canvas.drawLine(s1.x, s1.y, s2.x, s2.y, stroke)

        pt(-0.15f, 0f, 0.06f, s0)
        pt(0.15f, 0f, 0.065f, s1)
        stroke.color = colOutline
        stroke.strokeWidth = (0.145f * scale).coerceAtLeast(4.0f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)
        stroke.color = colLizardBody
        stroke.strokeWidth = (0.118f * scale).coerceAtLeast(3.0f)
        canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)

        if (detail) {
            pt(-0.10f, 0f, 0.085f, s0)
            pt(0.11f, 0f, 0.085f, s1)
            stroke.color = colLizardLight
            stroke.strokeWidth = (0.045f * scale).coerceAtLeast(1.4f)
            canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)

            pt(-0.04f, -0.01f, 0.092f, s0)
            pt(0.07f, -0.01f, 0.092f, s1)
            stroke.color = colLizardSpec
            stroke.strokeWidth = (0.018f * scale).coerceAtLeast(0.9f)
            canvas.drawLine(s0.x, s0.y, s1.x, s1.y, stroke)

            pt(-0.04f, 0f, 0.09f, s0)
            pt(0.06f, 0f, 0.09f, s1)
            fill.color = colLizardStripe
            canvas.drawCircle(s0.x, s0.y, (0.025f * scale).coerceAtLeast(1.1f), fill)
            canvas.drawCircle(s1.x, s1.y, (0.025f * scale).coerceAtLeast(1.1f), fill)
        }

        pt(0.24f, 0f, 0.075f, s2)
        pt(0.18f, -0.055f, 0.08f, s3)
        pt(0.18f, 0.055f, 0.08f, s4)
        fill.color = colOutline
        canvas.drawCircle(s2.x, s2.y, (0.075f * scale).coerceAtLeast(2.6f), fill)
        fill.color = colLizardLight
        canvas.drawCircle(s2.x, s2.y, (0.058f * scale).coerceAtLeast(2.0f), fill)
        if (detail) {
            fill.color = colOutline
            canvas.drawCircle(s3.x, s3.y, (0.018f * scale).coerceAtLeast(0.9f), fill)
            canvas.drawCircle(s4.x, s4.y, (0.018f * scale).coerceAtLeast(0.9f), fill)
        }
    }
}
