package com.example.game.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import com.example.game.projection.ScreenPoint
import com.example.game.projection.WorldBounds
import com.example.game.world.WorldEntity

/**
 * Reusable pre-allocated Paints, Paths, RectFs, Shaders, and scratch geometry buffers.
 * Minimizes per-frame allocations inside the Compose Canvas draw loop.
 */
class RenderCache {
    val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(66, 48, 28, 16)
    }
    val softShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(30, 56, 32, 18)
    }
    val contactShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.argb(92, 42, 24, 14)
    }

    // Reusable paths
    val pathA = Path()
    val pathB = Path()
    val pathC = Path()
    val shadowPath = Path()

    // Reusable rectangles & matrix
    val rectA = RectF()
    val rectB = RectF()
    val shaderMatrix = Matrix()

    // Reusable projection scratch points
    val p0 = ScreenPoint()
    val p1 = ScreenPoint()
    val p2 = ScreenPoint()
    val p3 = ScreenPoint()
    val p4 = ScreenPoint()
    val p5 = ScreenPoint()
    val p6 = ScreenPoint()
    val p7 = ScreenPoint()

    val visibleBounds = WorldBounds()

    // Reusable depth-sorted render list (0 = player sentinel)
    val sortedEntities = ArrayList<WorldEntity>(160)

    // Pre-allocated unit shaders scaled via shaderMatrix or canvas transforms (zero per-frame allocations)
    val archVerticalLightShader = LinearGradient(
        0f, 0f, 0f, 1f,
        intArrayOf(
            Color.argb(42, 255, 242, 212),
            Color.argb(0, 255, 242, 212),
            Color.argb(68, 28, 16, 10),
        ),
        floatArrayOf(0f, 0.45f, 1f),
        Shader.TileMode.CLAMP,
    )

    val archRoofBevelShader = LinearGradient(
        0f, 0f, 1f, 1f,
        intArrayOf(
            Color.argb(44, 255, 246, 224),
            Color.argb(0, 255, 246, 224),
            Color.argb(38, 92, 52, 28),
        ),
        floatArrayOf(0f, 0.52f, 1f),
        Shader.TileMode.CLAMP,
    )

    val softShadowRadialShader = RadialGradient(
        0f, 0f, 100f,
        intArrayOf(
            Color.argb(138, 30, 17, 10),
            Color.argb(66, 38, 22, 13),
            Color.argb(0, 38, 22, 13),
        ),
        floatArrayOf(0f, 0.56f, 1f),
        Shader.TileMode.CLAMP,
    )

    val softDustShader = RadialGradient(
        0f, 0f, 100f,
        intArrayOf(
            Color.argb(190, 242, 214, 170),
            Color.argb(92, 228, 192, 146),
            Color.argb(0, 228, 192, 146),
        ),
        floatArrayOf(0f, 0.46f, 1f),
        Shader.TileMode.CLAMP,
    )

    val bokehMoteShader = RadialGradient(
        0f, 0f, 100f,
        intArrayOf(
            Color.argb(240, 255, 250, 224),
            Color.argb(104, 255, 232, 180),
            Color.argb(0, 255, 220, 162),
        ),
        floatArrayOf(0f, 0.38f, 1f),
        Shader.TileMode.CLAMP,
    )

    val duneCrestShader = RadialGradient(
        0f, 0f, 100f,
        intArrayOf(
            Color.argb(74, 250, 228, 188),
            Color.argb(28, 236, 200, 148),
            Color.argb(0, 236, 200, 148),
        ),
        floatArrayOf(0f, 0.55f, 1f),
        Shader.TileMode.CLAMP,
    )

    val duneTroughShader = RadialGradient(
        0f, 0f, 100f,
        intArrayOf(
            Color.argb(58, 146, 88, 50),
            Color.argb(22, 160, 100, 58),
            Color.argb(0, 160, 100, 58),
        ),
        floatArrayOf(0f, 0.58f, 1f),
        Shader.TileMode.CLAMP,
    )

    val waterPoolShader = RadialGradient(
        0f, 0f, 100f,
        intArrayOf(
            Color.argb(215, 72, 178, 172),
            Color.argb(185, 42, 128, 134),
            Color.argb(120, 32, 92, 102),
        ),
        floatArrayOf(0f, 0.62f, 1f),
        Shader.TileMode.CLAMP,
    )

    val sunCoronaShader = RadialGradient(
        0f, 0f, 100f,
        intArrayOf(
            Color.argb(150, 255, 244, 210),
            Color.argb(56, 255, 212, 148),
            Color.argb(0, 255, 196, 124),
        ),
        floatArrayOf(0f, 0.40f, 1f),
        Shader.TileMode.CLAMP,
    )

    val spireAtmosphericHaze = LinearGradient(
        0f, 0f, 0f, 1f,
        intArrayOf(
            Color.argb(58, 244, 200, 158),
            Color.argb(14, 244, 200, 158),
            Color.argb(0, 244, 200, 158),
        ),
        floatArrayOf(0f, 0.42f, 1f),
        Shader.TileMode.CLAMP,
    )

    // Small fixed-capacity glow shader cache keyed by RGB (avoids per-frame RadialGradient allocations)
    private val glowKeys = IntArray(16)
    private val glowShaders = arrayOfNulls<RadialGradient>(16)
    private var glowCacheSize = 0
    private var glowReplaceCursor = 0

    fun getOrCreateGlowShader(rgbColor: Int): RadialGradient {
        val key = rgbColor and 0x00FFFFFF
        for (i in 0 until glowCacheSize) {
            if (glowKeys[i] == key) {
                glowShaders[i]?.let { return it }
            }
        }
        val r = (key ushr 16) and 0xFF
        val g = (key ushr 8) and 0xFF
        val b = key and 0xFF
        val created = RadialGradient(
            0f, 0f, 100f,
            intArrayOf(
                Color.argb(235, ((r + 255) ushr 1), ((g + 255) ushr 1), ((b + 255) ushr 1)),
                Color.argb(128, r, g, b),
                Color.argb(36, r, g, b),
                Color.argb(0, r, g, b),
            ),
            floatArrayOf(0f, 0.30f, 0.68f, 1f),
            Shader.TileMode.CLAMP,
        )
        val slot = if (glowCacheSize < glowKeys.size) {
            glowCacheSize++
        } else {
            val idx = glowReplaceCursor
            glowReplaceCursor = (glowReplaceCursor + 1) % glowKeys.size
            idx
        }
        glowKeys[slot] = key
        glowShaders[slot] = created
        return created
    }

    fun drawRadialShaderEllipse(
        canvas: Canvas,
        shader: RadialGradient,
        cx: Float,
        cy: Float,
        rx: Float,
        ry: Float,
        alpha: Int,
    ) {
        if (alpha <= 2 || rx <= 1.5f || ry <= 1.5f) return
        val prevShader = fillPaint.shader
        val prevAlpha = fillPaint.alpha
        fillPaint.shader = shader
        fillPaint.alpha = alpha.coerceIn(0, 255)
        canvas.save()
        canvas.translate(cx, cy)
        canvas.scale(rx / 100f, ry / 100f)
        canvas.drawCircle(0f, 0f, 100f, fillPaint)
        canvas.restore()
        fillPaint.shader = prevShader
        fillPaint.alpha = prevAlpha
    }

    fun applyUnitLinearGradient(
        paint: Paint,
        shader: LinearGradient,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ) {
        val w = (right - left).coerceAtLeast(1f)
        val h = (bottom - top).coerceAtLeast(1f)
        shaderMatrix.setScale(w, h)
        shaderMatrix.postTranslate(left, top)
        shader.setLocalMatrix(shaderMatrix)
        paint.shader = shader
    }

    // Pre-computed desert palette integers (zero Color.parseColor calls per frame)
    val colSandBase = Color.parseColor("#DAB179")
    val colSandNorth = Color.parseColor("#CD9868")
    val colSandSouth = Color.parseColor("#E3C290")
    val colPathEdge = Color.parseColor("#C2945D")
    val colPathCore = Color.parseColor("#EEDAB5")
    val colPathStone = Color.parseColor("#DEC79F")
    val colFlagstoneLine = Color.parseColor("#B5976E")
    val colRippleLight = Color.argb(68, 250, 232, 198)
    val colRippleShade = Color.argb(42, 148, 96, 52)
    val colDoorDark = Color.parseColor("#352116")
    val colDoorFrame = Color.parseColor("#7E5434")
    val colWood = Color.parseColor("#8C5D39")
    val colWoodLight = Color.parseColor("#B28052")
    val colWoodDark = Color.parseColor("#5B3A22")
    val colAwningStripeLight = Color.parseColor("#EFE3CB")
    val colSageTop = Color.parseColor("#8A9B64")
    val colSageMid = Color.parseColor("#677946")
    val colSageDark = Color.parseColor("#475630")
    val colGrassLight = Color.parseColor("#C7AC63")
    val colGrassDark = Color.parseColor("#8C773B")
    val colDryShrubLight = Color.parseColor("#A58351")
    val colDryShrubDark = Color.parseColor("#6F5230")
    val colAgaveTop = Color.parseColor("#5A9386")
    val colAgaveMid = Color.parseColor("#3C6D64")
    val colRockTop = Color.parseColor("#CE8A5D")
    val colRockFront = Color.parseColor("#AA663E")
    val colRockSide = Color.parseColor("#82492D")
    val colRockHighlight = Color.parseColor("#E6A979")
    val colSpireBand1 = Color.parseColor("#B75838")
    val colSpireBand2 = Color.parseColor("#CE724A")
    val colSpireBand3 = Color.parseColor("#9B4229")
    val colSpireTop = Color.parseColor("#E5A270")
    val colSpireShadow = Color.parseColor("#723120")
    val colBeaconTeal = Color.parseColor("#33B2A7")
    val colBeaconGold = Color.parseColor("#F0C267")
    val colBrass = Color.parseColor("#D8A64A")
    val colDustMote = Color.argb(90, 255, 240, 206)
    val colDustPuff = Color.argb(120, 232, 202, 158)
}
