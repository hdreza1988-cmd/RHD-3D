package com.example.game.render

import android.graphics.Canvas
import android.graphics.Color
import com.example.game.projection.Projection25D
import com.example.game.projection.ScreenPoint
import com.example.game.settings.QualityPreset
import com.example.game.world.DesertWorld
import com.example.game.world.DiscoveryPointEntity
import com.example.game.world.LandmarkEntity
import com.example.game.world.RockEntity
import com.example.game.world.StructureEntity
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pre-allocated pool of manual-fired 2.5D gun bolts and impact sparks.
 * Bolts originate from the character's right-hand carbine muzzle at wz = 1.18m,
 * cast matching ground shadows, and burst against solid structures, rocks, and landmarks.
 */
class ProjectileSystem {

    enum class BoltStyle {
        AUTOCANNON,
        PLASMA,
        HEAVY_SIEGE,
    }

    private class Bolt(
        var active: Boolean = false,
        var wx: Float = 0f,
        var wy: Float = 0f,
        var wz: Float = 1.18f,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var age: Float = 0f,
        var maxLife: Float = 1.45f,
        var style: BoltStyle = BoltStyle.AUTOCANNON,
    )

    private class ImpactSpark(
        var active: Boolean = false,
        var wx: Float = 0f,
        var wy: Float = 0f,
        var wz: Float = 1.15f,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var vz: Float = 0f,
        var age: Float = 0f,
        var life: Float = 0.28f,
        var style: BoltStyle = BoltStyle.AUTOCANNON,
    )

    private val bolts = Array(24) { Bolt() }
    private var nextBoltIdx = 0
    private val sparks = Array(64) { ImpactSpark() }
    private var nextSparkIdx = 0

    private val pHead = ScreenPoint()
    private val pTail = ScreenPoint()
    private val pShadow = ScreenPoint()

    val boltSpeedMetersPerSec = 24.0f
    private val boltRadius = 0.20f

    var activeBoltCount: Int = 0
        private set
    var totalImpacts: Int = 0
        private set

    fun fireFromMuzzle(
        originX: Float,
        originY: Float,
        facingAngleRad: Float,
        heightZ: Float = 1.18f,
        speedMetersPerSec: Float = boltSpeedMetersPerSec,
        style: BoltStyle = BoltStyle.AUTOCANNON,
        lateralOffsetExtra: Float = 0f,
    ) {
        val fwdX = cos(facingAngleRad)
        val fwdY = sin(facingAngleRad)
        // Right vector matches CharacterArtwork local right offset so bolts exit the barrel tip
        val rightX = -fwdY
        val rightY = fwdX

        val bolt = bolts[nextBoltIdx]
        nextBoltIdx = (nextBoltIdx + 1) % bolts.size
        bolt.active = true
        bolt.wx = originX + fwdX * 0.96f + rightX * (0.24f + lateralOffsetExtra)
        bolt.wy = originY + fwdY * 0.96f + rightY * (0.24f + lateralOffsetExtra)
        bolt.wz = heightZ
        bolt.vx = fwdX * speedMetersPerSec
        bolt.vy = fwdY * speedMetersPerSec
        bolt.age = 0f
        bolt.maxLife = 1.45f
        bolt.style = style
        activeBoltCount = bolts.count { it.active }
    }

    fun clear() {
        for (b in bolts) b.active = false
        for (s in sparks) s.active = false
        activeBoltCount = 0
        totalImpacts = 0
    }

    fun update(dt: Float, world: DesertWorld) {
        val safeDt = dt.coerceIn(0f, 0.05f)
        var count = 0

        for (b in bolts) {
            if (!b.active) continue
            b.age += safeDt
            if (b.age >= b.maxLife) {
                b.active = false
                continue
            }
            b.wx += b.vx * safeDt
            b.wy += b.vy * safeDt

            if (b.wx < world.minX || b.wx > world.maxX || b.wy < world.minY || b.wy > world.maxY || hitsObstacle(b.wx, b.wy, world)) {
                spawnImpact(b.wx, b.wy, b.wz, b.style)
                totalImpacts++
                b.active = false
                continue
            }
            count++
        }
        activeBoltCount = count

        for (s in sparks) {
            if (!s.active) continue
            s.age += safeDt
            if (s.age >= s.life) {
                s.active = false
                continue
            }
            s.wx += s.vx * safeDt
            s.wy += s.vy * safeDt
            s.wz += s.vz * safeDt
            s.vz -= 7.8f * safeDt
            if (s.wz < 0.05f) s.wz = 0.05f
        }
    }

    private fun hitsObstacle(px: Float, py: Float, world: DesertWorld): Boolean {
        for (e in world.entities) {
            when (e) {
                is StructureEntity -> {
                    if (!e.blocksMovement) continue
                    if (px >= e.bounds.minX - boltRadius && px <= e.bounds.maxX + boltRadius &&
                        py >= e.bounds.minY - boltRadius && py <= e.bounds.maxY + boltRadius
                    ) {
                        return true
                    }
                }
                is LandmarkEntity -> {
                    if (px >= e.bounds.minX + 0.4f && px <= e.bounds.maxX - 0.4f &&
                        py >= e.bounds.minY + 0.4f && py <= e.bounds.maxY - 0.3f
                    ) {
                        return true
                    }
                }
                is RockEntity -> {
                    if (!e.blocksMovement) continue
                    val nx = (px - e.x) / (e.radiusX * 0.88f + boltRadius)
                    val ny = (py - e.y) / (e.radiusY * 0.82f + boltRadius)
                    if (nx * nx + ny * ny <= 1f) return true
                }
                is DiscoveryPointEntity -> {
                    if (hypot(px - e.x, py - e.y) <= e.collisionRadius + boltRadius) return true
                }
                else -> Unit
            }
        }
        return false
    }

    private fun spawnImpact(wx: Float, wy: Float, wz: Float, style: BoltStyle) {
        val sparkCount = if (style == BoltStyle.HEAVY_SIEGE) 9 else 7
        for (i in 0 until sparkCount) {
            val s = sparks[nextSparkIdx]
            nextSparkIdx = (nextSparkIdx + 1) % sparks.size
            val angle = i * (6.28318f / sparkCount) + (nextSparkIdx and 3) * 0.22f
            val spd = 2.8f + (i % 3) * 1.15f
            s.active = true
            s.wx = wx
            s.wy = wy
            s.wz = wz
            s.vx = cos(angle) * spd
            s.vy = sin(angle) * spd
            s.vz = 1.7f + (i % 2) * 1.2f
            s.age = 0f
            s.life = 0.26f + (i % 2) * 0.08f
            s.style = style
        }
    }

    fun drawShadows(canvas: Canvas, proj: Projection25D, cache: RenderCache, quality: QualityPreset) {
        if (!quality.drawCastShadows) return
        val fill = cache.fillPaint
        for (b in bolts) {
            if (!b.active) continue
            proj.project(b.wx + 0.25f, b.wy + 0.16f, 0f, pShadow)
            val rx = proj.widthToPixels(if (b.style == BoltStyle.HEAVY_SIEGE) 0.26f else 0.22f)
            val ry = proj.depthToPixels(if (b.style == BoltStyle.HEAVY_SIEGE) 0.15f else 0.13f)
            fill.color = Color.argb(62, 42, 24, 14)
            canvas.drawOval(pShadow.x - rx, pShadow.y - ry, pShadow.x + rx, pShadow.y + ry, fill)
        }
    }

    fun drawProjectiles(canvas: Canvas, proj: Projection25D, cache: RenderCache) {
        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val scale = proj.scale

        for (b in bolts) {
            if (!b.active) continue
            proj.project(b.wx, b.wy, b.wz, pHead)
            val tailFactor = when (b.style) {
                BoltStyle.PLASMA -> 0.052f
                BoltStyle.HEAVY_SIEGE -> 0.048f
                BoltStyle.AUTOCANNON -> 0.044f
            }
            proj.project(b.wx - b.vx * tailFactor, b.wy - b.vy * tailFactor, b.wz, pTail)

            when (b.style) {
                BoltStyle.PLASMA -> {
                    stroke.color = Color.argb(132, 34, 198, 224)
                    stroke.strokeWidth = (0.24f * scale).coerceAtLeast(4.4f)
                    canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)

                    stroke.color = Color.argb(248, 138, 246, 255)
                    stroke.strokeWidth = (0.11f * scale).coerceAtLeast(2.4f)
                    canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)

                    fill.color = Color.argb(255, 228, 255, 255)
                    canvas.drawCircle(pHead.x, pHead.y, (0.11f * scale).coerceAtLeast(2.8f), fill)
                }
                BoltStyle.HEAVY_SIEGE -> {
                    stroke.color = Color.argb(136, 222, 92, 34)
                    stroke.strokeWidth = (0.26f * scale).coerceAtLeast(4.8f)
                    canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)

                    stroke.color = Color.argb(250, 255, 198, 72)
                    stroke.strokeWidth = (0.125f * scale).coerceAtLeast(2.8f)
                    canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)

                    fill.color = Color.argb(255, 255, 242, 196)
                    canvas.drawCircle(pHead.x, pHead.y, (0.125f * scale).coerceAtLeast(3.0f), fill)
                }
                BoltStyle.AUTOCANNON -> {
                    stroke.color = Color.argb(118, 232, 114, 62)
                    stroke.strokeWidth = (0.22f * scale).coerceAtLeast(4f)
                    canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)

                    stroke.color = Color.argb(248, 255, 230, 148)
                    stroke.strokeWidth = (0.10f * scale).coerceAtLeast(2.2f)
                    canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)

                    fill.color = Color.argb(255, 255, 249, 226)
                    canvas.drawCircle(pHead.x, pHead.y, (0.105f * scale).coerceAtLeast(2.6f), fill)
                }
            }
        }

        // Impact sparks bursting against rock/structure surfaces
        for (s in sparks) {
            if (!s.active) continue
            val t = (s.age / s.life).coerceIn(0f, 1f)
            val alpha = ((1f - t) * 238f).toInt().coerceIn(0, 255)
            proj.project(s.wx, s.wy, s.wz, pHead)
            val r = (0.09f * (1f - t * 0.45f) * scale).coerceAtLeast(1.8f)
            fill.color = when (s.style) {
                BoltStyle.PLASMA -> Color.argb(alpha, 128, 244, 255)
                BoltStyle.HEAVY_SIEGE -> Color.argb(alpha, 255, 182, 76)
                BoltStyle.AUTOCANNON -> Color.argb(alpha, 255, 208, 120)
            }
            canvas.drawCircle(pHead.x, pHead.y, r, fill)
        }
    }
}
