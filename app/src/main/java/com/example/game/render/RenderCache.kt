package com.example.game.render

import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.example.game.projection.ScreenPoint
import com.example.game.projection.WorldBounds
import com.example.game.world.WorldEntity

/**
 * Reusable pre-allocated Paints, Paths, RectFs, and scratch geometry buffers.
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

    // Reusable rectangles
    val rectA = RectF()
    val rectB = RectF()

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
