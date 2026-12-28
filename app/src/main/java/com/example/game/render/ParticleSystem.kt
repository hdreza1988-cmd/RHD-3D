package com.example.game.render

import android.graphics.Canvas
import android.graphics.Color
import com.example.game.projection.Projection25D
import com.example.game.projection.ScreenPoint
import com.example.game.settings.QualityPreset
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

/**
 * Lightweight pre-allocated particle pool for soft volumetric radial boot-dust wisps,
 * kicked sand grains, and drifting bokeh desert ambient motes.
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
        var life: Float = 0.45f,
        var size: Float = 0.14f,
        var drag: Float = 0.90f,
        var peakAlpha: Float = 72f,
        var isGrain: Boolean = false,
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

    private val puffs = Array(48) { DustPuff() }
    private var nextPuffIndex = 0
    private val motes = Array(38) { AmbientMote() }
    private val scratch = ScreenPoint()
    private var elapsedTime = 0f
    private var spawnSeed = 17

    var activePuffCount: Int = 0
        private set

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

    /**
     * Backward-compatible overload emitting centered footstep dust.
     */
    fun emitFootstep(wx: Float, wy: Float, isRunning: Boolean) {
        emitFootstep(wx, wy, facingAngleRad = 0f, isLeftFoot = true, isRunning = isRunning)
    }

    /**
     * Emits subtle sand dust wisps right behind the alternating stepping boot's heel,
     * drifting gently opposite the explorer's movement/facing vector.
     */
    fun emitFootstep(
        wx: Float,
        wy: Float,
        facingAngleRad: Float,
        isLeftFoot: Boolean,
        isRunning: Boolean,
    ) {
        val fwdX = cos(facingAngleRad)
        val fwdY = sin(facingAngleRad)
        val rightX = -fwdY
        val rightY = fwdX
        val side = if (isLeftFoot) -1f else 1f

        val bootX = wx - fwdX * 0.16f + rightX * (side * 0.135f)
        val bootY = wy - fwdY * 0.16f + rightY * (side * 0.135f)

        val wispCount = if (isRunning) 2 else 1
        for (i in 0 until wispCount) {
            val p = nextPuff()
            val j = ((spawnSeed++ * 37) and 15) / 15f - 0.5f
            val latSpread = (j * 0.55f + (if (i == 0) side * 0.18f else -side * 0.14f))
            val kick = if (isRunning) (1.05f + i * 0.35f) else (0.52f + i * 0.16f)

            p.active = true
            p.isGrain = false
            p.wx = bootX + rightX * (j * 0.10f) - fwdX * (i * 0.08f)
            p.wy = bootY + rightY * (j * 0.10f) - fwdY * (i * 0.08f)
            p.wz = 0.03f + i * 0.02f
            p.vx = -fwdX * kick + rightX * latSpread
            p.vy = -fwdY * kick + rightY * latSpread
            p.vz = if (isRunning) (0.52f + i * 0.18f) else 0.28f
            p.age = 0f
            p.life = if (isRunning) (0.56f + i * 0.12f) else 0.44f
            p.size = if (isRunning) (0.175f + i * 0.055f) else 0.145f
            p.drag = 0.90f
            p.peakAlpha = if (isRunning) (122f - i * 16f) else 84f
        }

        val grainCount = if (isRunning) 2 else 1
        for (i in 0 until grainCount) {
            val p = nextPuff()
            val j = ((spawnSeed++ * 53) and 15) / 15f - 0.5f
            val backSpd = if (isRunning) (1.35f + i * 0.45f) else 0.72f
            val latSpd = j * (if (isRunning) 0.95f else 0.48f)

            p.active = true
            p.isGrain = true
            p.wx = bootX + rightX * (j * 0.07f)
            p.wy = bootY + rightY * (j * 0.07f)
            p.wz = 0.04f
            p.vx = -fwdX * backSpd + rightX * latSpd
            p.vy = -fwdY * backSpd + rightY * latSpd
            p.vz = if (isRunning) (0.92f + i * 0.22f) else 0.48f
            p.age = 0f
            p.life = if (isRunning) (0.38f + i * 0.08f) else 0.28f
            p.size = if (isRunning) 0.042f else 0.032f
            p.drag = 0.94f
            p.peakAlpha = if (isRunning) 142f else 102f
        }
        recountActivePuffs()
    }

    private fun nextPuff(): DustPuff {
        val p = puffs[nextPuffIndex]
        nextPuffIndex = (nextPuffIndex + 1) % puffs.size
        return p
    }

    private fun recountActivePuffs() {
        var c = 0
        for (p in puffs) if (p.active) c++
        activePuffCount = c
    }

    fun clearPuffs() {
        for (p in puffs) p.active = false
        activePuffCount = 0
    }

    fun update(dt: Float, worldMinX: Float, worldMaxX: Float, worldMinY: Float, worldMaxY: Float) {
        val safeDt = dt.coerceIn(0f, 0.05f)
        elapsedTime += safeDt

        var active = 0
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
            p.vx *= p.drag
            p.vy *= p.drag
            if (p.isGrain) {
                p.vz -= 4.2f * safeDt
                if (p.wz < 0.02f) p.wz = 0.02f
            } else {
                p.vz *= 0.92f
            }
            active++
        }
        activePuffCount = active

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
        dustColor: Int = Color.rgb(234, 206, 162),
    ) {
        if (!quality.drawFootstepDust) return
        val fill = cache.fillPaint
        val dr = Color.red(dustColor)
        val dg = Color.green(dustColor)
        val db = Color.blue(dustColor)

        for (p in puffs) {
            if (!p.active) continue
            val t = (p.age / p.life).coerceIn(0f, 1f)
            val envelope = if (t < 0.16f) (t / 0.16f) else (1f - (t - 0.16f) / 0.84f)
            val fade = envelope * envelope
            val alpha = (fade * p.peakAlpha).toInt().coerceIn(0, 255)
            if (alpha <= 2) continue

            proj.project(p.wx, p.wy, p.wz, scratch)
            if (p.isGrain) {
                val r = proj.widthToPixels(p.size).coerceAtLeast(1.3f)
                fill.color = Color.argb(alpha, (dr * 0.86f).toInt(), (dg * 0.82f).toInt(), (db * 0.78f).toInt())
                canvas.drawCircle(scratch.x, scratch.y, r, fill)
            } else {
                val grow = 0.75f + t * 1.65f
                val rx = proj.widthToPixels(p.size * grow)
                val ry = proj.depthToPixels(p.size * grow * 0.92f).coerceAtLeast(rx * 0.45f)
                if (quality.drawSoftShadows) {
                    cache.drawRadialShaderEllipse(
                        canvas = canvas,
                        shader = cache.softDustShader,
                        cx = scratch.x,
                        cy = scratch.y,
                        rx = rx * 1.55f,
                        ry = ry * 1.48f,
                        alpha = (alpha * 1.35f).toInt().coerceIn(0, 225),
                    )
                } else {
                    fill.color = Color.argb(alpha, (dr + 18).coerceAtMost(255), (dg + 16).coerceAtMost(255), (db + 14).coerceAtMost(255))
                    cache.rectA.set(scratch.x - rx, scratch.y - ry, scratch.x + rx, scratch.y + ry)
                    canvas.drawOval(cache.rectA, fill)
                }
            }
        }
    }

    fun drawAmbientMotes(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        quality: QualityPreset,
        dustColor: Int = Color.rgb(255, 242, 208),
        nightFactor: Float = 0f,
    ) {
        if (!quality.drawDustMotes) return
        val limit = quality.maxDustMotes.coerceAtMost(motes.size)
        val fill = cache.fillPaint
        val dr = Color.red(dustColor)
        val dg = Color.green(dustColor)
        val db = Color.blue(dustColor)
        val maxAlpha = (92f * (1f - nightFactor * 0.42f)).coerceIn(36f, 98f)
        val zoomClamp = proj.zoom.coerceIn(0.75f, 1.35f)

        for (i in 0 until limit) {
            val m = motes[i]
            val bobZ = m.wz + sin(elapsedTime * 1.1f + m.phase) * 0.35f
            proj.project(m.wx, m.wy, bobZ, scratch)
            if (scratch.x < -16f || scratch.x > proj.viewportWidth + 16f ||
                scratch.y < -16f || scratch.y > proj.viewportHeight + 16f
            ) {
                continue
            }
            val shimmer = (0.42f + 0.58f * sin(elapsedTime * 2.2f + m.phase)).coerceIn(0.2f, 1f)
            val r = m.sizePx * zoomClamp
            if (quality.drawSoftShadows && i % 2 == 0) {
                cache.drawRadialShaderEllipse(
                    canvas = canvas,
                    shader = cache.bokehMoteShader,
                    cx = scratch.x,
                    cy = scratch.y,
                    rx = r * 2.4f,
                    ry = r * 2.4f,
                    alpha = (maxAlpha * shimmer * 1.25f).toInt().coerceIn(0, 180),
                )
            }
            fill.color = Color.argb((maxAlpha * shimmer).toInt(), dr, dg, db)
            canvas.drawCircle(scratch.x, scratch.y, r * 0.78f, fill)
        }
    }
}
