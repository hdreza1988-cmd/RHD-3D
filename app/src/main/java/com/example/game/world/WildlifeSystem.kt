package com.example.game.world

import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Procedural desert wildlife species roaming freely around the sandbox.
 */
enum class WildlifeKind {
    SCORPION,
    LIZARD,
}

/**
 * Pre-allocated mutable state for a single wandering desert critter.
 */
class WildlifeCritter(
    val id: Int,
    val kind: WildlifeKind,
    val homeX: Float,
    val homeY: Float,
    val roamRadius: Float,
    var x: Float,
    var y: Float,
    var headingRad: Float,
    val bodyScale: Float,
) {
    var targetX: Float = x
    var targetY: Float = y
    var pauseTimer: Float = 0f
    var moveTimer: Float = 0f
    var speed: Float = 0f
    var gaitPhase: Float = 0f
    var fleeing: Boolean = false
}

/**
 * Pure Kotlin simulation for procedural wandering desert wildlife (scorpions & sand lizards).
 * Critters wander naturally around home territories, pause to bask or ambush, steer around
 * solid structures/rocks, and bolt away briefly when the player walks close.
 */
class WildlifeSystem(
    world: DesertWorld,
    seed: Long = 88421L,
) {
    val critters: Array<WildlifeCritter>
    val count: Int

    private val rng = Random(seed)

    init {
        // Hand-tuned open-sand home anchors covering the spawn courtyard & outer desert regions
        val anchors = arrayOf(
            // Visible quickly around starting courtyard at 1.45x zoom
            Anchor(WildlifeKind.LIZARD, 3.2f, 3.4f, 4.5f, 1.05f),
            Anchor(WildlifeKind.SCORPION, -3.4f, 6.2f, 4.2f, 1.0f),
            Anchor(WildlifeKind.LIZARD, 2.4f, 7.6f, 4.8f, 0.92f),
            // Waystation & western dunes
            Anchor(WildlifeKind.SCORPION, -13.0f, 3.6f, 5.5f, 1.12f),
            Anchor(WildlifeKind.LIZARD, -6.4f, 7.8f, 5.2f, 0.96f),
            Anchor(WildlifeKind.SCORPION, -17.5f, -5.5f, 6.0f, 1.06f),
            // East spur toward Survey Cairn
            Anchor(WildlifeKind.LIZARD, 8.2f, 1.4f, 5.0f, 1.08f),
            Anchor(WildlifeKind.SCORPION, 14.8f, 5.6f, 5.5f, 1.0f),
            Anchor(WildlifeKind.LIZARD, 16.5f, -1.8f, 5.5f, 0.94f),
            // Watchtower / northern approach
            Anchor(WildlifeKind.SCORPION, 4.8f, -10.5f, 6.0f, 1.15f),
            Anchor(WildlifeKind.LIZARD, -4.8f, -14.2f, 6.0f, 1.02f),
            Anchor(WildlifeKind.SCORPION, 12.2f, -12.8f, 5.5f, 0.96f),
            // Southern basin & Red Spire plaza
            Anchor(WildlifeKind.LIZARD, -2.2f, 15.6f, 6.2f, 1.04f),
            Anchor(WildlifeKind.SCORPION, 7.4f, 12.8f, 5.8f, 1.10f),
        )

        critters = Array(anchors.size) { i ->
            val a = anchors[i]
            val startX = a.x + (rng.nextFloat() - 0.5f) * 1.4f
            val startY = a.y + (rng.nextFloat() - 0.5f) * 1.4f
            val critter = WildlifeCritter(
                id = i,
                kind = a.kind,
                homeX = a.x,
                homeY = a.y,
                roamRadius = a.roamRadius,
                x = startX,
                y = startY,
                headingRad = (rng.nextFloat() * 2f - 1f) * PI.toFloat(),
                bodyScale = a.scale,
            )
            pushOutOfObstacles(critter, world)
            critter.gaitPhase = rng.nextFloat() * 12f
            // Mix initial pause & active movement so the sandbox immediately feels alive
            if (i % 2 == 0) {
                pickNewWaypoint(critter, world)
            } else {
                critter.pauseTimer = 0.35f + rng.nextFloat() * 1.2f
            }
            critter
        }
        count = critters.size
    }

    fun update(dt: Float, world: DesertWorld, playerX: Float, playerY: Float) {
        val safeDt = dt.coerceIn(0f, 0.05f)
        if (safeDt <= 0f) return

        val minBoundX = world.minX + 4.5f
        val maxBoundX = world.maxX - 4.5f
        val minBoundY = world.minY + 7.5f
        val maxBoundY = world.maxY - 3.5f

        for (i in 0 until count) {
            val c = critters[i]
            val dxPlayer = c.x - playerX
            val dyPlayer = c.y - playerY
            val distPlayer = hypot(dxPlayer, dyPlayer)

            val fleeTrigger = if (c.kind == WildlifeKind.LIZARD) 4.2f else 3.2f
            val fleeSafe = fleeTrigger + 2.0f

            if (distPlayer < fleeTrigger && distPlayer > 0.001f) {
                c.fleeing = true
                c.pauseTimer = 0f
                val awayAngle = atan2(dyPlayer, dxPlayer)
                val fleeDist = if (c.kind == WildlifeKind.LIZARD) 5.5f else 3.8f
                c.targetX = (c.x + cos(awayAngle) * fleeDist).coerceIn(minBoundX, maxBoundX)
                c.targetY = (c.y + sin(awayAngle) * fleeDist).coerceIn(minBoundY, maxBoundY)
                c.moveTimer = 1.6f
            } else if (c.fleeing && distPlayer > fleeSafe) {
                c.fleeing = false
            }

            if (c.pauseTimer > 0f && !c.fleeing) {
                c.pauseTimer -= safeDt
                c.speed *= (1f - (8f * safeDt)).coerceIn(0f, 1f)
                // Gentle idle tail/antenna breathing phase
                c.gaitPhase += safeDt * if (c.kind == WildlifeKind.SCORPION) 2.2f else 1.8f
                if (c.pauseTimer <= 0f) {
                    pickNewWaypoint(c, world)
                }
                continue
            }

            val toX = c.targetX - c.x
            val toY = c.targetY - c.y
            val distToTarget = hypot(toX, toY)
            c.moveTimer -= safeDt

            if (distToTarget < 0.35f || c.moveTimer <= 0f) {
                c.fleeing = false
                c.pauseTimer = if (c.kind == WildlifeKind.LIZARD) {
                    0.9f + rng.nextFloat() * 1.9f
                } else {
                    0.6f + rng.nextFloat() * 1.5f
                }
                continue
            }

            val desiredAngle = atan2(toY, toX)
            val turnDiff = wrapAngle(desiredAngle - c.headingRad)
            val maxTurnRate = if (c.kind == WildlifeKind.LIZARD) 7.5f else 5.2f
            c.headingRad = wrapAngle(c.headingRad + (turnDiff * (maxTurnRate * safeDt).coerceAtMost(1f)))

            val baseSpeed = when (c.kind) {
                WildlifeKind.LIZARD -> if (c.fleeing) 4.4f else 2.6f
                WildlifeKind.SCORPION -> if (c.fleeing) 2.8f else 1.45f
            }
            c.speed += (baseSpeed - c.speed) * (10f * safeDt).coerceAtMost(1f)

            val prevX = c.x
            val prevY = c.y
            c.x = (c.x + cos(c.headingRad) * c.speed * safeDt).coerceIn(minBoundX, maxBoundX)
            c.y = (c.y + sin(c.headingRad) * c.speed * safeDt).coerceIn(minBoundY, maxBoundY)
            pushOutOfObstacles(c, world)

            // If blocked strongly by a rock or wall, pick a fresh open direction
            val moved = hypot(c.x - prevX, c.y - prevY)
            if (moved < c.speed * safeDt * 0.25f) {
                pickNewWaypoint(c, world)
            }

            val gaitFreq = if (c.kind == WildlifeKind.LIZARD) 11.5f else 9.0f
            c.gaitPhase += safeDt * (gaitFreq * (0.45f + c.speed / baseSpeed))
        }
    }

    private fun pickNewWaypoint(c: WildlifeCritter, world: DesertWorld) {
        val minBoundX = world.minX + 4.5f
        val maxBoundX = world.maxX - 4.5f
        val minBoundY = world.minY + 7.5f
        val maxBoundY = world.maxY - 3.5f

        val angle = rng.nextFloat() * (2f * PI.toFloat())
        val dist = 1.4f + rng.nextFloat() * (c.roamRadius - 1.0f).coerceAtLeast(1.5f)
        c.targetX = (c.homeX + cos(angle) * dist).coerceIn(minBoundX, maxBoundX)
        c.targetY = (c.homeY + sin(angle) * dist).coerceIn(minBoundY, maxBoundY)
        c.moveTimer = if (c.kind == WildlifeKind.LIZARD) {
            1.4f + rng.nextFloat() * 1.4f
        } else {
            2.0f + rng.nextFloat() * 2.0f
        }
    }

    private fun pushOutOfObstacles(c: WildlifeCritter, world: DesertWorld) {
        val pad = 0.45f
        for (entity in world.entities) {
            when (entity) {
                is StructureEntity -> {
                    if (!entity.blocksMovement) continue
                    val b = entity.bounds
                    val cx = c.x.coerceIn(b.minX, b.maxX)
                    val cy = c.y.coerceIn(b.minY, b.maxY)
                    val dx = c.x - cx
                    val dy = c.y - cy
                    val distSq = dx * dx + dy * dy
                    if (distSq < pad * pad) {
                        if (distSq > 0.0001f) {
                            val d = kotlin.math.sqrt(distSq)
                            val push = pad - d
                            c.x += (dx / d) * push
                            c.y += (dy / d) * push
                        } else {
                            c.y = b.maxY + pad
                        }
                    }
                }
                is LandmarkEntity -> {
                    val b = entity.bounds
                    val cx = c.x.coerceIn(b.minX, b.maxX)
                    val cy = c.y.coerceIn(b.minY, b.maxY)
                    val dx = c.x - cx
                    val dy = c.y - cy
                    val distSq = dx * dx + dy * dy
                    if (distSq < pad * pad) {
                        val d = kotlin.math.sqrt(distSq).coerceAtLeast(0.01f)
                        val push = pad - d
                        c.x += (dx / d) * push
                        c.y += (dy / d) * push
                    }
                }
                is RockEntity -> {
                    if (!entity.blocksMovement) continue
                    val rx = entity.radiusX * 0.92f + pad
                    val ry = entity.radiusY * 0.88f + pad
                    val nx = (c.x - entity.x) / rx
                    val ny = (c.y - entity.y) / ry
                    val mag = hypot(nx, ny)
                    if (mag < 1f) {
                        if (mag > 0.0001f) {
                            c.x = entity.x + (nx / mag) * rx
                            c.y = entity.y + (ny / mag) * ry
                        } else {
                            c.y = entity.y + ry
                        }
                    }
                }
                is DiscoveryPointEntity -> {
                    val minDist = entity.collisionRadius + pad
                    val dx = c.x - entity.x
                    val dy = c.y - entity.y
                    val d = hypot(dx, dy)
                    if (d < minDist) {
                        if (d > 0.0001f) {
                            val push = minDist - d
                            c.x += (dx / d) * push
                            c.y += (dy / d) * push
                        } else {
                            c.y = entity.y + minDist
                        }
                    }
                }
                else -> Unit
            }
        }
    }

    private fun wrapAngle(angle: Float): Float {
        var a = angle
        val twoPi = (2.0 * PI).toFloat()
        while (a > PI) a -= twoPi
        while (a < -PI) a += twoPi
        return a
    }

    private class Anchor(
        val kind: WildlifeKind,
        val x: Float,
        val y: Float,
        val roamRadius: Float,
        val scale: Float,
    )
}
