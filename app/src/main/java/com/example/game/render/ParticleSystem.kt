package com.example.game.render

import android.graphics.Canvas
import android.graphics.Color
import com.example.game.projection.Projection25D
import com.example.game.projection.ScreenPoint
import com.example.game.settings.QualityPreset
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight pre-allocated particle pool for footstep dust puffs and drifting desert motes.
 * Zero object allocations occur during update or draw.
 */
class ParticleSystem {

    private class DustPuff(
        var active: Boolean = false,
        var wx: Float = 0f,
        var wy: Float = 0f,
        var wz: Float = 0f,
        var vx: Float = 0f,
        var vy: Float = 0f,
        var vz: Float = 0f,
        var age: Float = 0f,
        var life: Float = 0.5f,
        var size: Float = 0.22f,
    )

    private class AmbientMote(
        var wx: Float = 0f,
        var wy: Float = 0f,
        var wz: Float = 0f,
        var speedX: Float = 0.8f,
        var speedY: Float = 0.2f,
        var phase: Float = 0f,
        var sizePx: Float = 3f,
    )

    private val puffs = Array(28) { DustPuff() }
    private var nextPuffIndex = 0
    private val motes = Array(38) { AmbientMote() }
    private val scratch = ScreenPoint()
    private var elapsedTime = 0f

    init {
        val rng = Random(99173L)
        for (m in motes) {
            m.wx = -34f + rng.nextFloat() * 68f
            m.wy = -36f + rng.nextFloat() * 62f
            m.wz = 0.6f + rng.nextFloat() * 5.2f
            m.speedX = 0.75f + rng.nextFloat() * 1.15f
            m.speedY = 0.14f + rng.nextFloat() * 0.35f
            m.phase = rng.nextFloat() * 6.28318f
            m.sizePx = 1.8f + rng.nextFloat() * 2.8f
        }
    }

    fun emitFootstep(wx: Float, wy: Float, isRunning: Boolean) {
        val count = if (isRunning) 2 else 1
        for (i in 0 until count) {
            val p = puffs[nextPuffIndex]
            nextPuffIndex = (nextPuffIndex + 1) % puffs.size
            p.active = true
            val spread = if (i == 0) -0.14f else 0.14f
            p.wx = wx + spread
            p.wy = wy + (if (i == 0) 0.05f else -0.05f)
            p.wz = 0.05f
            p.vx = spread * 1.8f + 0.35f
            p.vy = -0.1f + i * 0.18f
            p.vz = if (isRunning) 0.85f else 0.48f
            p.age = 0f
            p.life = if (isRunning) 0.56f else 0.42f
            p.size = if (isRunning) 0.25f else 0.18f
        }
    }

    fun clearPuffs() {
        for (p in puffs) p.active = false
    }

    fun update(dt: Float, worldMinX: Float, worldMaxX: Float, worldMinY: Float, worldMaxY: Float) {
        val safeDt = dt.coerceIn(0f, 0.05f)
        elapsedTime += safeDt

        for (p in puffs) {
            if (!p.active) continue
            p.age += safeDt
            if (p.age >= p.life) {
                p.active = false
                continue
            }
            p.wx += p.vx * safeDt
            p.wy += p.vy * safeDt
            p.wz += p.vz * safeDt
            p.vz *= 0.94f
        }

        for (m in motes) {
            m.wx += m.speedX * safeDt
            m.wy += m.speedY * safeDt + sin(elapsedTime * 0.8f + m.phase) * 0.18f * safeDt
            if (m.wx > worldMaxX) m.wx = worldMinX
            if (m.wy > worldMaxY) m.wy = worldMinY
        }
    }

    fun drawFootstepPuffs(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
    ) {
        if (!quality.drawFootstepDust) return
        val fill = cache.fillPaint
        for (p in puffs) {
            if (!p.active) continue
            val t = (p.age / p.life).coerceIn(0f, 1f)
            val alpha = ((1f - t) * (1f - t) * 135f).toInt().coerceIn(0, 255)
            val r = proj.widthToPixels(p.size * (0.7f + t * 1.15f))
            proj.project(p.wx, p.wy, p.wz, scratch)
            fill.color = Color.argb(alpha, 234, 206, 162)
            canvas.drawCircle(scratch.x, scratch.y, r, fill)
        }
    }

    fun drawAmbientMotes(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
    ) {
        if (!quality.drawDustMotes) return
        val limit = quality.maxDustMotes.coerceAtMost(motes.size)
        val fill = cache.fillPaint
        for (i in 0 until limit) {
            val m = motes[i]
            val bobZ = m.wz + sin(elapsedTime * 1.1f + m.phase) * 0.35f
            proj.project(m.wx, m.wy, bobZ, scratch)
            if (scratch.x < -12f || scratch.x > proj.viewportWidth + 12f ||
                scratch.y < -12f || scratch.y > proj.viewportHeight + 12f
            ) {
                continue
            }
            val shimmer = (0.45f + 0.55f * sin(elapsedTime * 2.2f + m.phase)).coerceIn(0.2f, 1f)
            fill.color = Color.argb((85f * shimmer).toInt(), 255, 242, 208)
            canvas.drawCircle(scratch.x, scratch.y, m.sizePx * proj.zoom.coerceIn(0.75f, 1.3f), fill)
        }
    }
}
