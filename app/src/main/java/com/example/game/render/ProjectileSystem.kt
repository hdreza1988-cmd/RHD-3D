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
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Pre-allocated pool of manual-fired 2.5D gun projectiles, continuous raycasted laser beams,
 * and impact/ember sparks.
 * Projectiles originate from the character's right-hand weapon muzzle at wz = 1.18m,
 * cast matching ground shadows/glow strips, and execute live weapon traits (continuous raycast beams,
 * multi-obstacle beam piercing, prism beam splitting, sinusoidal wave beams/bolts, ricochet,
 * ember trails, Mach shock rings, electric arcs, and contrails).
 */
class ProjectileSystem {

    enum class BoltStyle {
        AUTOMATIC,
        LASER,
        SNIPER,
        MAGAZINE,
        SCATTER,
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
        var style: BoltStyle = BoltStyle.AUTOMATIC,
        var colorCore: Int = 0,
        var colorGlow: Int = 0,
        var lengthScale: Float = 1f,
        var thicknessScale: Float = 1f,
        var sparkCount: Int = 7,
        var bouncesLeft: Int = 0,
        var pierceLeft: Int = 0,
        var pierceCooldown: Float = 0f,
        var splitOnImpact: Boolean = false,
        var waveAmp: Float = 0f,
        var wavePhase: Float = 0f,
        var waveFreq: Float = 20f,
        var machRings: Boolean = false,
        var sparkLifeScale: Float = 1f,
        var trailEmbers: Boolean = false,
        var contrail: Boolean = false,
        var electricArc: Boolean = false,
        var emberTimer: Float = 0f,
    )

    private class LaserBeam(
        var active: Boolean = false,
        var startX: Float = 0f,
        var startY: Float = 0f,
        var endX: Float = 0f,
        var endY: Float = 0f,
        var wz: Float = 1.18f,
        var dirX: Float = 1f,
        var dirY: Float = 0f,
        var age: Float = 0f,
        var duration: Float = 0.24f,
        var colorCore: Int = 0,
        var colorGlow: Int = 0,
        var thicknessScale: Float = 1f,
        var sparkCount: Int = 8,
        var sparkLifeScale: Float = 1f,
        var pierceLeft: Int = 0,
        var splitOnImpact: Boolean = false,
        var waveAmp: Float = 0f,
        var wavePhase: Float = 0f,
        var isCryoBeam: Boolean = false,
        var needsRaycast: Boolean = false,
        var pierceNodeCount: Int = 0,
        val pierceNodeX: FloatArray = FloatArray(4),
        val pierceNodeY: FloatArray = FloatArray(4),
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
        var style: BoltStyle = BoltStyle.AUTOMATIC,
        var color: Int = 0,
    )

    private val bolts = Array(64) { Bolt() }
    private var nextBoltIdx = 0
    private val beams = Array(32) { LaserBeam() }
    private var nextBeamIdx = 0
    private val sparks = Array(128) { ImpactSpark() }
    private var nextSparkIdx = 0

    private val pHead = ScreenPoint()
    private val pTail = ScreenPoint()
    private val pMid = ScreenPoint()
    private val pShadow = ScreenPoint()

    val boltSpeedMetersPerSec = 24.0f
    private val boltRadius = 0.20f
    private val maxLaserRangeMeters = 34.0f

    var activeBoltCount: Int = 0
        private set
    var activeBeamCount: Int = 0
        private set
    var totalImpacts: Int = 0
        private set
    var totalRicochets: Int = 0
        private set
    var totalSplits: Int = 0
        private set
    var totalPierces: Int = 0
        private set

    fun firstActiveBeamLengthMeters(): Float {
        for (b in beams) {
            if (b.active) {
                return hypot(b.endX - b.startX, b.endY - b.startY)
            }
        }
        return 0f
    }

    fun fireFromMuzzle(
        originX: Float,
        originY: Float,
        facingAngleRad: Float,
        heightZ: Float = 1.18f,
        speedMetersPerSec: Float = boltSpeedMetersPerSec,
        style: BoltStyle = BoltStyle.AUTOMATIC,
        lateralOffsetExtra: Float = 0f,
        angleOffsetRad: Float = 0f,
        maxLifeSec: Float = 1.45f,
        colorCore: Int = 0,
        colorGlow: Int = 0,
        lengthScale: Float = 1f,
        thicknessScale: Float = 1f,
        sparkCount: Int = if (style == BoltStyle.SCATTER) 9 else 7,
        bouncesLeft: Int = 0,
        pierceLeft: Int = 0,
        splitOnImpact: Boolean = false,
        waveAmp: Float = 0f,
        wavePhase: Float = 0f,
        machRings: Boolean = false,
        sparkLifeScale: Float = 1f,
        world: DesertWorld? = null,
        isBeam: Boolean = (style == BoltStyle.LASER),
        beamDurationSec: Float = 0.24f,
        isCryoBeam: Boolean = false,
        trailEmbers: Boolean = false,
        contrail: Boolean = false,
        electricArc: Boolean = false,
    ) {
        val fwdX = cos(facingAngleRad)
        val fwdY = sin(facingAngleRad)
        val rightX = -fwdY
        val rightY = fwdX

        val shotAngle = facingAngleRad + angleOffsetRad
        val dirX = cos(shotAngle)
        val dirY = sin(shotAngle)
        val muzzleX = originX + fwdX * 0.96f + rightX * (0.24f + lateralOffsetExtra)
        val muzzleY = originY + fwdY * 0.96f + rightY * (0.24f + lateralOffsetExtra)

        if (isBeam) {
            spawnBeam(
                startX = muzzleX,
                startY = muzzleY,
                wz = heightZ,
                dirX = dirX,
                dirY = dirY,
                duration = beamDurationSec,
                colorCore = colorCore,
                colorGlow = colorGlow,
                thicknessScale = thicknessScale,
                sparkCount = sparkCount,
                sparkLifeScale = sparkLifeScale,
                pierceLeft = pierceLeft,
                splitOnImpact = splitOnImpact,
                waveAmp = waveAmp,
                wavePhase = wavePhase,
                isCryoBeam = isCryoBeam,
                world = world,
            )
        } else {
            spawnBolt(
                wx = muzzleX,
                wy = muzzleY,
                wz = heightZ,
                vx = dirX * speedMetersPerSec,
                vy = dirY * speedMetersPerSec,
                maxLife = maxLifeSec,
                style = style,
                colorCore = colorCore,
                colorGlow = colorGlow,
                lengthScale = lengthScale,
                thicknessScale = thicknessScale,
                sparkCount = sparkCount,
                bouncesLeft = bouncesLeft,
                pierceLeft = pierceLeft,
                splitOnImpact = splitOnImpact,
                waveAmp = waveAmp,
                wavePhase = wavePhase,
                machRings = machRings,
                sparkLifeScale = sparkLifeScale,
                trailEmbers = trailEmbers,
                contrail = contrail,
                electricArc = electricArc,
            )
        }
        recountActive()
    }

    private fun spawnBeam(
        startX: Float,
        startY: Float,
        wz: Float,
        dirX: Float,
        dirY: Float,
        duration: Float,
        colorCore: Int,
        colorGlow: Int,
        thicknessScale: Float,
        sparkCount: Int,
        sparkLifeScale: Float,
        pierceLeft: Int,
        splitOnImpact: Boolean,
        waveAmp: Float,
        wavePhase: Float,
        isCryoBeam: Boolean,
        world: DesertWorld?,
    ) {
        val beam = beams[nextBeamIdx]
        nextBeamIdx = (nextBeamIdx + 1) % beams.size
        beam.active = true
        beam.startX = startX
        beam.startY = startY
        beam.endX = startX + dirX * maxLaserRangeMeters
        beam.endY = startY + dirY * maxLaserRangeMeters
        beam.wz = wz
        beam.dirX = dirX
        beam.dirY = dirY
        beam.age = 0f
        beam.duration = duration.coerceIn(0.12f, 0.50f)
        beam.colorCore = colorCore
        beam.colorGlow = colorGlow
        beam.thicknessScale = thicknessScale.coerceIn(0.55f, 2.4f)
        beam.sparkCount = sparkCount.coerceIn(3, 18)
        beam.sparkLifeScale = sparkLifeScale.coerceIn(0.6f, 2.4f)
        beam.pierceLeft = pierceLeft.coerceAtLeast(0)
        beam.splitOnImpact = splitOnImpact
        beam.waveAmp = waveAmp
        beam.wavePhase = wavePhase
        beam.isCryoBeam = isCryoBeam
        beam.pierceNodeCount = 0

        if (world != null) {
            beam.needsRaycast = false
            resolveBeamRaycast(beam, world)
        } else {
            beam.needsRaycast = true
        }
    }

    private fun resolveBeamRaycast(beam: LaserBeam, world: DesertWorld) {
        val step = 0.25f
        val maxSteps = (maxLaserRangeMeters / step).toInt()
        var prevX = beam.startX
        var prevY = beam.startY
        var pierceRemaining = beam.pierceLeft
        var insideObstacle = false
        var hitX = beam.startX + beam.dirX * maxLaserRangeMeters
        var hitY = beam.startY + beam.dirY * maxLaserRangeMeters
        var struckSurface = false
        var hitAxisX = false
        var hitAxisY = false

        for (s in 1..maxSteps) {
            val dist = s * step
            val px = beam.startX + beam.dirX * dist
            val py = beam.startY + beam.dirY * dist

            val outX = px < world.minX || px > world.maxX
            val outY = py < world.minY || py > world.maxY
            if (outX || outY) {
                hitX = px.coerceIn(world.minX, world.maxX)
                hitY = py.coerceIn(world.minY, world.maxY)
                struckSurface = true
                hitAxisX = outX
                hitAxisY = outY
                break
            }

            val hitObs = hitsObstacle(px, py, world, radius = 0.10f)
            if (hitObs && !insideObstacle) {
                if (pierceRemaining > 0) {
                    pierceRemaining--
                    totalPierces++
                    if (beam.pierceNodeCount < beam.pierceNodeX.size) {
                        val idx = beam.pierceNodeCount++
                        beam.pierceNodeX[idx] = px
                        beam.pierceNodeY[idx] = py
                    }
                    spawnImpact(px, py, beam.wz, BoltStyle.LASER, beam.colorGlow, (beam.sparkCount * 0.65f).toInt(), beam.sparkLifeScale)
                    insideObstacle = true
                } else {
                    hitX = px
                    hitY = py
                    struckSurface = true
                    hitAxisX = hitsObstacle(px, prevY, world, radius = 0.10f)
                    hitAxisY = hitsObstacle(prevX, py, world, radius = 0.10f)
                    break
                }
            } else if (!hitObs && insideObstacle) {
                insideObstacle = false
                if (beam.pierceNodeCount < beam.pierceNodeX.size) {
                    val idx = beam.pierceNodeCount++
                    beam.pierceNodeX[idx] = px
                    beam.pierceNodeY[idx] = py
                }
            }
            prevX = px
            prevY = py
        }

        beam.endX = hitX
        beam.endY = hitY

        if (struckSurface) {
            spawnImpact(hitX, hitY, beam.wz, BoltStyle.LASER, beam.colorGlow, beam.sparkCount, beam.sparkLifeScale)
            totalImpacts++

            if (beam.splitOnImpact) {
                totalSplits++
                val reflectAngle = when {
                    hitAxisX && !hitAxisY -> atan2(beam.dirY, -beam.dirX)
                    hitAxisY && !hitAxisX -> atan2(-beam.dirY, beam.dirX)
                    else -> atan2(-beam.dirY, -beam.dirX)
                }
                for (k in -1..1) {
                    val ang = reflectAngle + k * 0.56f
                    val rdx = cos(ang)
                    val rdy = sin(ang)
                    spawnBeam(
                        startX = prevX,
                        startY = prevY,
                        wz = beam.wz,
                        dirX = rdx,
                        dirY = rdy,
                        duration = beam.duration * 0.85f,
                        colorCore = beam.colorCore,
                        colorGlow = beam.colorGlow,
                        thicknessScale = beam.thicknessScale * 0.72f,
                        sparkCount = 5,
                        sparkLifeScale = beam.sparkLifeScale,
                        pierceLeft = 0,
                        splitOnImpact = false,
                        waveAmp = 0f,
                        wavePhase = 0f,
                        isCryoBeam = beam.isCryoBeam,
                        world = world,
                    )
                }
            }
        }
    }

    private fun spawnBolt(
        wx: Float,
        wy: Float,
        wz: Float,
        vx: Float,
        vy: Float,
        maxLife: Float,
        style: BoltStyle,
        colorCore: Int,
        colorGlow: Int,
        lengthScale: Float,
        thicknessScale: Float,
        sparkCount: Int,
        bouncesLeft: Int = 0,
        pierceLeft: Int = 0,
        splitOnImpact: Boolean = false,
        waveAmp: Float = 0f,
        wavePhase: Float = 0f,
        machRings: Boolean = false,
        sparkLifeScale: Float = 1f,
        trailEmbers: Boolean = false,
        contrail: Boolean = false,
        electricArc: Boolean = false,
    ) {
        val bolt = bolts[nextBoltIdx]
        nextBoltIdx = (nextBoltIdx + 1) % bolts.size
        bolt.active = true
        bolt.wx = wx
        bolt.wy = wy
        bolt.wz = wz
        bolt.vx = vx
        bolt.vy = vy
        bolt.age = 0f
        bolt.maxLife = maxLife.coerceAtLeast(0.25f)
        bolt.style = style
        bolt.colorCore = colorCore
        bolt.colorGlow = colorGlow
        bolt.lengthScale = lengthScale.coerceIn(0.5f, 3.0f)
        bolt.thicknessScale = thicknessScale.coerceIn(0.5f, 2.5f)
        bolt.sparkCount = sparkCount.coerceIn(3, 18)
        bolt.bouncesLeft = bouncesLeft.coerceAtLeast(0)
        bolt.pierceLeft = pierceLeft.coerceAtLeast(0)
        bolt.pierceCooldown = 0f
        bolt.splitOnImpact = splitOnImpact
        bolt.waveAmp = waveAmp
        bolt.wavePhase = wavePhase
        bolt.waveFreq = 22f
        bolt.machRings = machRings
        bolt.sparkLifeScale = sparkLifeScale.coerceIn(0.6f, 2.4f)
        bolt.trailEmbers = trailEmbers
        bolt.contrail = contrail
        bolt.electricArc = electricArc
        bolt.emberTimer = 0f
    }

    private fun recountActive() {
        var boltCount = 0
        for (b in bolts) if (b.active) boltCount++
        var beamCount = 0
        for (bm in beams) if (bm.active) beamCount++
        activeBeamCount = beamCount
        activeBoltCount = boltCount + beamCount
    }

    fun clear() {
        for (b in bolts) b.active = false
        for (bm in beams) bm.active = false
        for (s in sparks) s.active = false
        activeBoltCount = 0
        activeBeamCount = 0
        totalImpacts = 0
        totalRicochets = 0
        totalSplits = 0
        totalPierces = 0
    }

    fun update(dt: Float, world: DesertWorld) {
        val safeDt = dt.coerceIn(0f, 0.05f)

        // Update active continuous laser beams
        for (i in beams.indices) {
            val bm = beams[i]
            if (!bm.active) continue
            if (bm.needsRaycast) {
                bm.needsRaycast = false
                resolveBeamRaycast(bm, world)
            }
            bm.age += safeDt
            if (bm.age >= bm.duration) {
                bm.active = false
            }
        }

        // Update active ballistic bolts
        for (i in bolts.indices) {
            val b = bolts[i]
            if (!b.active) continue
            b.age += safeDt
            if (b.pierceCooldown > 0f) b.pierceCooldown -= safeDt
            if (b.age >= b.maxLife) {
                b.active = false
                continue
            }

            val prevX = b.wx
            val prevY = b.wy
            b.wx += b.vx * safeDt
            b.wy += b.vy * safeDt

            if (b.waveAmp > 0.001f) {
                val spd = hypot(b.vx, b.vy).coerceAtLeast(1f)
                val perpX = -b.vy / spd
                val perpY = b.vx / spd
                val waveStep = cos(b.age * b.waveFreq + b.wavePhase) * b.waveAmp * safeDt * 18f
                b.wx += perpX * waveStep
                b.wy += perpY * waveStep
            }

            if (b.trailEmbers) {
                b.emberTimer += safeDt
                if (b.emberTimer >= 0.026f) {
                    b.emberTimer = 0f
                    spawnTrailingEmber(b)
                }
            }

            val hitBoundX = b.wx < world.minX || b.wx > world.maxX
            val hitBoundY = b.wy < world.minY || b.wy > world.maxY
            val hitObs = if (!hitBoundX && !hitBoundY) hitsObstacle(b.wx, b.wy, world) else false

            if (hitBoundX || hitBoundY || hitObs) {
                if (hitObs && b.pierceLeft > 0 && b.pierceCooldown <= 0f) {
                    b.pierceLeft--
                    b.pierceCooldown = 0.14f
                    totalPierces++
                    spawnImpact(b.wx, b.wy, b.wz, b.style, b.colorGlow, (b.sparkCount * 0.7f).toInt(), b.sparkLifeScale)
                    continue
                }

                if (b.bouncesLeft > 0) {
                    b.bouncesLeft--
                    totalRicochets++
                    spawnImpact(prevX, prevY, b.wz, b.style, b.colorGlow, 4, b.sparkLifeScale * 0.85f)
                    if (hitBoundX) {
                        b.vx = -b.vx
                        b.wx = b.wx.coerceIn(world.minX + 0.05f, world.maxX - 0.05f)
                    } else if (hitBoundY) {
                        b.vy = -b.vy
                        b.wy = b.wy.coerceIn(world.minY + 0.05f, world.maxY - 0.05f)
                    } else {
                        val blockedX = hitsObstacle(b.wx, prevY, world)
                        val blockedY = hitsObstacle(prevX, b.wy, world)
                        if (blockedX && !blockedY) {
                            b.vx = -b.vx
                        } else if (blockedY && !blockedX) {
                            b.vy = -b.vy
                        } else {
                            b.vx = -b.vx
                            b.vy = -b.vy
                        }
                        b.wx = prevX
                        b.wy = prevY
                    }
                    continue
                }

                spawnImpact(b.wx, b.wy, b.wz, b.style, b.colorGlow, b.sparkCount, b.sparkLifeScale)
                totalImpacts++

                if (b.splitOnImpact) {
                    totalSplits++
                    val baseAngle = atan2(b.vy, b.vx) + PI.toFloat()
                    val spd = hypot(b.vx, b.vy).coerceAtLeast(18f) * 0.82f
                    for (k in -1..1) {
                        val ang = baseAngle + k * 0.62f
                        spawnBolt(
                            wx = prevX,
                            wy = prevY,
                            wz = b.wz,
                            vx = cos(ang) * spd,
                            vy = sin(ang) * spd,
                            maxLife = 0.55f,
                            style = BoltStyle.SNIPER,
                            colorCore = b.colorCore,
                            colorGlow = b.colorGlow,
                            lengthScale = b.lengthScale * 0.72f,
                            thicknessScale = b.thicknessScale * 0.72f,
                            sparkCount = 5,
                            splitOnImpact = false,
                        )
                    }
                }

                b.active = false
                continue
            }
        }
        recountActive()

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

    private fun spawnTrailingEmber(b: Bolt) {
        val s = sparks[nextSparkIdx]
        nextSparkIdx = (nextSparkIdx + 1) % sparks.size
        val jitter = ((nextSparkIdx and 3) - 1.5f) * 0.65f
        s.active = true
        s.wx = b.wx - b.vx * 0.015f
        s.wy = b.wy - b.vy * 0.015f
        s.wz = b.wz
        s.vx = -b.vx * 0.06f + jitter
        s.vy = -b.vy * 0.06f - jitter
        s.vz = 0.6f + (nextSparkIdx and 1) * 0.7f
        s.age = 0f
        s.life = 0.22f * b.sparkLifeScale
        s.style = b.style
        s.color = if (b.colorGlow != 0) b.colorGlow else defaultGlowColor(b.style)
    }

    private fun hitsObstacle(px: Float, py: Float, world: DesertWorld, radius: Float = boltRadius): Boolean {
        for (e in world.entities) {
            when (e) {
                is StructureEntity -> {
                    if (!e.blocksMovement) continue
                    if (px >= e.bounds.minX - radius && px <= e.bounds.maxX + radius &&
                        py >= e.bounds.minY - radius && py <= e.bounds.maxY + radius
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
                    val nx = (px - e.x) / (e.radiusX * 0.88f + radius)
                    val ny = (py - e.y) / (e.radiusY * 0.82f + radius)
                    if (nx * nx + ny * ny <= 1f) return true
                }
                is DiscoveryPointEntity -> {
                    if (hypot(px - e.x, py - e.y) <= e.collisionRadius + radius) return true
                }
                else -> Unit
            }
        }
        return false
    }

    private fun spawnImpact(
        wx: Float,
        wy: Float,
        wz: Float,
        style: BoltStyle,
        colorGlow: Int,
        sparkCount: Int,
        lifeScale: Float = 1f,
    ) {
        val count = sparkCount.coerceIn(3, 18)
        for (i in 0 until count) {
            val s = sparks[nextSparkIdx]
            nextSparkIdx = (nextSparkIdx + 1) % sparks.size
            val angle = i * (6.28318f / count) + (nextSparkIdx and 3) * 0.22f
            val spd = 2.8f + (i % 3) * 1.15f
            s.active = true
            s.wx = wx
            s.wy = wy
            s.wz = wz
            s.vx = cos(angle) * spd
            s.vy = sin(angle) * spd
            s.vz = 1.7f + (i % 2) * 1.2f
            s.age = 0f
            s.life = (0.26f + (i % 2) * 0.08f) * lifeScale
            s.style = style
            s.color = colorGlow
        }
    }

    fun drawShadows(canvas: Canvas, proj: Projection25D, cache: RenderCache, quality: QualityPreset) {
        if (!quality.drawCastShadows) return
        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val scale = proj.scale

        for (b in bolts) {
            if (!b.active) continue
            proj.project(b.wx + 0.25f, b.wy + 0.16f, 0f, pShadow)
            val baseRx = if (b.style == BoltStyle.SCATTER) 0.23f else if (b.style == BoltStyle.SNIPER) 0.25f else 0.21f
            val baseRy = if (b.style == BoltStyle.SCATTER) 0.14f else 0.12f
            val rx = proj.widthToPixels(baseRx * b.thicknessScale.coerceAtMost(1.4f))
            val ry = proj.depthToPixels(baseRy * b.thicknessScale.coerceAtMost(1.4f))
            fill.color = Color.argb(62, 42, 24, 14)
            canvas.drawOval(pShadow.x - rx, pShadow.y - ry, pShadow.x + rx, pShadow.y + ry, fill)
        }

        // Ground light spill strip under active continuous laser beams
        for (bm in beams) {
            if (!bm.active) continue
            val lifeFrac = (1f - bm.age / bm.duration).coerceIn(0f, 1f)
            val glowColor = if (bm.colorGlow != 0) bm.colorGlow else defaultGlowColor(BoltStyle.LASER)
            val alpha = (lifeFrac * 44f).toInt().coerceIn(0, 80)
            if (alpha <= 2) continue
            proj.project(bm.startX + 0.14f, bm.startY + 0.10f, 0f, pTail)
            proj.project(bm.endX + 0.14f, bm.endY + 0.10f, 0f, pHead)
            stroke.color = Color.argb(alpha, Color.red(glowColor), Color.green(glowColor), Color.blue(glowColor))
            stroke.strokeWidth = (0.36f * bm.thicknessScale * scale).coerceAtLeast(4f)
            canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)
        }
    }

    fun drawProjectiles(canvas: Canvas, proj: Projection25D, cache: RenderCache) {
        val fill = cache.fillPaint
        val stroke = cache.strokePaint
        val scale = proj.scale

        // 1. Continuous Raycasted Laser Beams
        for (bm in beams) {
            if (!bm.active) continue
            drawLaserBeam(canvas, proj, cache, fill, stroke, scale, bm)
        }

        // 2. Ballistic & Plasma Bolts
        for (b in bolts) {
            if (!b.active) continue
            proj.project(b.wx, b.wy, b.wz, pHead)
            val baseTail = when (b.style) {
                BoltStyle.LASER -> 0.062f
                BoltStyle.SNIPER -> 0.064f
                BoltStyle.MAGAZINE -> 0.046f
                BoltStyle.SCATTER -> 0.036f
                BoltStyle.AUTOMATIC -> 0.044f
            }
            val tailFactor = baseTail * b.lengthScale
            proj.project(b.wx - b.vx * tailFactor, b.wy - b.vy * tailFactor, b.wz, pTail)

            val tScale = b.thicknessScale
            val glowColor = if (b.colorGlow != 0) b.colorGlow else defaultGlowColor(b.style)
            val coreColor = if (b.colorCore != 0) b.colorCore else defaultCoreColor(b.style)
            val glowR = (glowColor ushr 16) and 0xFF
            val glowG = (glowColor ushr 8) and 0xFF
            val glowB = glowColor and 0xFF
            val coreR = (coreColor ushr 16) and 0xFF
            val coreG = (coreColor ushr 8) and 0xFF
            val coreB = coreColor and 0xFF

            if (b.contrail) {
                proj.project(b.wx - b.vx * tailFactor * 2.4f, b.wy - b.vy * tailFactor * 2.4f, b.wz, pMid)
                stroke.color = Color.argb(82, glowR, glowG, glowB)
                stroke.strokeWidth = (0.070f * tScale * scale).coerceAtLeast(1.8f)
                canvas.drawLine(pMid.x, pMid.y, pTail.x, pTail.y, stroke)
            }

            val outerWidth = when (b.style) {
                BoltStyle.LASER -> 0.24f
                BoltStyle.SNIPER -> 0.18f
                BoltStyle.MAGAZINE -> 0.23f
                BoltStyle.SCATTER -> 0.22f
                BoltStyle.AUTOMATIC -> 0.21f
            } * tScale
            val innerWidth = when (b.style) {
                BoltStyle.LASER -> 0.105f
                BoltStyle.SNIPER -> 0.088f
                BoltStyle.MAGAZINE -> 0.11f
                BoltStyle.SCATTER -> 0.105f
                BoltStyle.AUTOMATIC -> 0.095f
            } * tScale

            val outerAlpha = when (b.style) {
                BoltStyle.LASER -> 178
                BoltStyle.SNIPER -> 158
                else -> 136
            }
            stroke.color = Color.argb(outerAlpha, glowR, glowG, glowB)
            stroke.strokeWidth = (outerWidth * scale).coerceAtLeast(3.8f)
            canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)

            val midR = (glowR + coreR) / 2
            val midG = (glowG + coreG) / 2
            val midB = (glowB + coreB) / 2
            stroke.color = Color.argb(248, midR, midG, midB)
            stroke.strokeWidth = (innerWidth * scale).coerceAtLeast(2.2f)
            canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)

            if (b.electricArc) {
                val dx = pHead.x - pTail.x
                val dy = pHead.y - pTail.y
                val len = hypot(dx, dy).coerceAtLeast(1f)
                val px = -dy / len
                val py = dx / len
                val amp = 0.08f * scale
                val path = cache.pathA
                path.reset()
                path.moveTo(pTail.x, pTail.y)
                path.lineTo(pTail.x + dx * 0.35f + px * amp, pTail.y + dy * 0.35f + py * amp)
                path.lineTo(pTail.x + dx * 0.68f - px * amp, pTail.y + dy * 0.68f - py * amp)
                path.lineTo(pHead.x, pHead.y)
                stroke.color = Color.argb(228, coreR, coreG, coreB)
                stroke.strokeWidth = (0.030f * scale).coerceAtLeast(1.3f)
                canvas.drawPath(path, stroke)
            }

            if (b.machRings) {
                val dx = pHead.x - pTail.x
                val dy = pHead.y - pTail.y
                val len = hypot(dx, dy).coerceAtLeast(1f)
                val px = -dy / len
                val py = dx / len
                stroke.color = Color.argb(205, glowR, glowG, glowB)
                stroke.strokeWidth = (0.045f * scale).coerceAtLeast(1.6f)
                for (rIdx in 1..2) {
                    val t = rIdx * 0.34f
                    val cx = pHead.x - dx * t
                    val cy = pHead.y - dy * t
                    val half = (0.14f + rIdx * 0.07f) * scale
                    canvas.drawLine(cx - px * half, cy - py * half, cx + px * half, cy + py * half, stroke)
                }
            }

            val headR = (innerWidth * (if (b.style == BoltStyle.LASER || b.style == BoltStyle.SNIPER) 1.15f else 1.02f) * scale).coerceAtLeast(2.6f)
            cache.drawRadialShaderEllipse(
                canvas = canvas,
                shader = cache.getOrCreateGlowShader(glowColor),
                cx = pHead.x,
                cy = pHead.y,
                rx = headR * 2.8f,
                ry = headR * 2.8f,
                alpha = if (b.style == BoltStyle.LASER || b.style == BoltStyle.SNIPER) 150 else 115,
            )
            fill.color = Color.argb(255, coreR, coreG, coreB)
            canvas.drawCircle(pHead.x, pHead.y, headR, fill)
        }

        // 3. Impact & Ember Sparks
        for (s in sparks) {
            if (!s.active) continue
            val t = (s.age / s.life).coerceIn(0f, 1f)
            val alpha = ((1f - t) * 238f).toInt().coerceIn(0, 255)
            proj.project(s.wx, s.wy, s.wz, pHead)
            val r = (0.09f * (1f - t * 0.45f) * scale).coerceAtLeast(1.8f)
            val sparkBase = if (s.color != 0) s.color else defaultSparkColor(s.style)
            fill.color = Color.argb(
                alpha,
                (sparkBase ushr 16) and 0xFF,
                (sparkBase ushr 8) and 0xFF,
                sparkBase and 0xFF,
            )
            canvas.drawCircle(pHead.x, pHead.y, r, fill)
        }
    }

    private fun drawLaserBeam(
        canvas: Canvas,
        proj: Projection25D,
        cache: RenderCache,
        fill: android.graphics.Paint,
        stroke: android.graphics.Paint,
        scale: Float,
        bm: LaserBeam,
    ) {
        val lifeFrac = (1f - bm.age / bm.duration).coerceIn(0f, 1f)
        val pulse = 0.88f + 0.12f * sin(bm.age * 52f)
        val glowColor = if (bm.colorGlow != 0) bm.colorGlow else defaultGlowColor(BoltStyle.LASER)
        val coreColor = if (bm.colorCore != 0) bm.colorCore else defaultCoreColor(BoltStyle.LASER)
        val glowR = (glowColor ushr 16) and 0xFF
        val glowG = (glowColor ushr 8) and 0xFF
        val glowB = glowColor and 0xFF
        val coreR = (coreColor ushr 16) and 0xFF
        val coreG = (coreColor ushr 8) and 0xFF
        val coreB = coreColor and 0xFF

        proj.project(bm.startX, bm.startY, bm.wz, pTail)
        proj.project(bm.endX, bm.endY, bm.wz, pHead)

        val outerAlpha = (lifeFrac * 150f * pulse).toInt().coerceIn(0, 255)
        val midAlpha = (lifeFrac * 240f).toInt().coerceIn(0, 255)
        val coreAlpha = (lifeFrac * 255f).toInt().coerceIn(0, 255)
        val widthFactor = (0.38f + 0.62f * lifeFrac) * bm.thicknessScale

        val outerW = (0.30f * widthFactor * scale).coerceAtLeast(4.4f)
        val midW = (0.145f * widthFactor * scale).coerceAtLeast(2.5f)
        val coreW = (0.062f * widthFactor * scale).coerceAtLeast(1.4f)

        if (bm.waveAmp > 0.001f) {
            val path = cache.pathA
            path.reset()
            val perpX = -bm.dirY
            val perpY = bm.dirX
            val segments = 14
            for (i in 0..segments) {
                val t = i / segments.toFloat()
                val wx = bm.startX + (bm.endX - bm.startX) * t
                val wy = bm.startY + (bm.endY - bm.startY) * t
                val env = sin(t * PI.toFloat()).coerceIn(0f, 1f)
                val wave = sin(t * PI.toFloat() * 5f + bm.wavePhase + bm.age * 28f) * bm.waveAmp * env
                proj.project(wx + perpX * wave, wy + perpY * wave, bm.wz, pMid)
                if (i == 0) path.moveTo(pMid.x, pMid.y) else path.lineTo(pMid.x, pMid.y)
            }
            stroke.color = Color.argb(outerAlpha, glowR, glowG, glowB)
            stroke.strokeWidth = outerW
            canvas.drawPath(path, stroke)

            stroke.color = Color.argb(midAlpha, (glowR + coreR) / 2, (glowG + coreG) / 2, (glowB + coreB) / 2)
            stroke.strokeWidth = midW
            canvas.drawPath(path, stroke)

            stroke.color = Color.argb(coreAlpha, coreR, coreG, coreB)
            stroke.strokeWidth = coreW
            canvas.drawPath(path, stroke)
        } else {
            stroke.color = Color.argb(outerAlpha, glowR, glowG, glowB)
            stroke.strokeWidth = outerW
            canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)

            stroke.color = Color.argb(midAlpha, (glowR + coreR) / 2, (glowG + coreG) / 2, (glowB + coreB) / 2)
            stroke.strokeWidth = midW
            canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)

            stroke.color = Color.argb(coreAlpha, coreR, coreG, coreB)
            stroke.strokeWidth = coreW
            canvas.drawLine(pTail.x, pTail.y, pHead.x, pHead.y, stroke)
        }

        // Cryo beam frost rings evenly spaced along the active ray
        if (bm.isCryoBeam) {
            stroke.color = Color.argb((lifeFrac * 215f).toInt().coerceIn(0, 255), coreR, coreG, coreB)
            stroke.strokeWidth = (0.028f * scale).coerceAtLeast(1.3f)
            for (k in 1..4) {
                val frac = k * 0.20f
                val rx = pTail.x + (pHead.x - pTail.x) * frac
                val ry = pTail.y + (pHead.y - pTail.y) * frac
                val ringR = (0.095f + (1f - lifeFrac) * 0.06f) * scale
                canvas.drawCircle(rx, ry, ringR, stroke)
            }
        }

        // Pierce entry/exit corona nodes along W-11 Solar Pierce Laser
        val beamShader = cache.getOrCreateGlowShader(glowColor)
        for (i in 0 until bm.pierceNodeCount) {
            proj.project(bm.pierceNodeX[i], bm.pierceNodeY[i], bm.wz, pMid)
            cache.drawRadialShaderEllipse(canvas, beamShader, pMid.x, pMid.y, (0.32f * scale).coerceAtLeast(6.0f), (0.32f * scale).coerceAtLeast(6.0f), (lifeFrac * 200f).toInt())
            fill.color = Color.argb(coreAlpha, coreR, coreG, coreB)
            canvas.drawCircle(pMid.x, pMid.y, (0.07f * scale).coerceAtLeast(1.6f), fill)
        }

        // Aperture origin lens flare & impact terminal bloom
        val originR = (0.14f * widthFactor * scale).coerceAtLeast(2.8f)
        cache.drawRadialShaderEllipse(canvas, beamShader, pTail.x, pTail.y, originR * 2.6f, originR * 2.6f, (lifeFrac * 185f).toInt())
        fill.color = Color.argb(coreAlpha, coreR, coreG, coreB)
        canvas.drawCircle(pTail.x, pTail.y, originR * 0.48f, fill)

        val impactR = (0.21f * widthFactor * scale).coerceAtLeast(3.6f)
        cache.drawRadialShaderEllipse(canvas, beamShader, pHead.x, pHead.y, impactR * 3.0f, impactR * 3.0f, (lifeFrac * 220f).toInt())
        fill.color = Color.argb(coreAlpha, coreR, coreG, coreB)
        canvas.drawCircle(pHead.x, pHead.y, impactR * 0.48f, fill)
    }

    private fun defaultGlowColor(style: BoltStyle): Int = when (style) {
        BoltStyle.LASER -> Color.rgb(34, 211, 238)
        BoltStyle.SNIPER -> Color.rgb(56, 189, 248)
        BoltStyle.MAGAZINE -> Color.rgb(96, 165, 250)
        BoltStyle.SCATTER -> Color.rgb(245, 158, 11)
        BoltStyle.AUTOMATIC -> Color.rgb(255, 169, 40)
    }

    private fun defaultCoreColor(style: BoltStyle): Int = when (style) {
        BoltStyle.LASER -> Color.rgb(232, 252, 255)
        BoltStyle.SNIPER -> Color.rgb(255, 255, 255)
        BoltStyle.MAGAZINE -> Color.rgb(234, 243, 255)
        BoltStyle.SCATTER -> Color.rgb(255, 244, 217)
        BoltStyle.AUTOMATIC -> Color.rgb(255, 247, 214)
    }

    private fun defaultSparkColor(style: BoltStyle): Int = when (style) {
        BoltStyle.LASER -> Color.rgb(128, 244, 255)
        BoltStyle.SNIPER -> Color.rgb(165, 243, 252)
        BoltStyle.MAGAZINE -> Color.rgb(147, 197, 253)
        BoltStyle.SCATTER -> Color.rgb(253, 186, 116)
        BoltStyle.AUTOMATIC -> Color.rgb(255, 208, 120)
    }
}
