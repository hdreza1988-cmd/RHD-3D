package com.example.game

import com.example.game.camera.GameCamera
import com.example.game.character.CharacterAnimator
import com.example.game.character.CharacterPose
import com.example.game.projection.Projection25D
import com.example.game.projection.WorldPoint
import com.example.game.render.DayNightCycle
import com.example.game.render.ParticleSystem
import com.example.game.render.ProjectileSystem
import com.example.game.world.DesertWorld
import com.example.game.world.DiscoveryPointEntity
import com.example.game.world.LandmarkEntity
import com.example.game.world.RockEntity
import com.example.game.world.StructureEntity
import com.example.game.world.WildlifeSystem
import com.example.game.world.WorldGenerator
import kotlin.math.exp
import kotlin.math.hypot

/**
 * Pure Kotlin simulation engine for RHD 2.5D Prototype.
 * Handles projected joystick movement, sliding collisions, character animation,
 * camera tracking, discovery proximity, and particle simulation.
 */
class GameEngine(
    val world: DesertWorld = WorldGenerator.generateDesertSandbox(),
) {
    val projection = Projection25D()
    val camera = GameCamera(initialX = world.spawnX, initialY = world.spawnY - 0.9f)
    val animator = CharacterAnimator()
    val particles = ParticleSystem()
    val projectiles = ProjectileSystem()
    val wildlife = WildlifeSystem(world)
    val dayNight = DayNightCycle()

    var playerX: Float = world.spawnX
        private set
    var playerY: Float = world.spawnY
        private set
    var velocityX: Float = 0f
        private set
    var velocityY: Float = 0f
        private set

    var elapsedTimeSec: Float = 0f
        private set
    var isDiscoveryComplete: Boolean = false
        private set
    var canInteractWithDiscovery: Boolean = false
        private set

    private val playerRadius = 0.42f
    private val maxSpeedMetersPerSec = 6.2f
    private val accelStiffness = 14f
    private val frictionStiffness = 16f

    private var joystickX: Float = 0f
    private var joystickY: Float = 0f
    val magazineCapacity: Int = 12
    val reloadDurationSec: Float = 1.35f
    var currentAmmo: Int = magazineCapacity
        private set
    var isReloading: Boolean = false
        private set
    private var reloadTimerSec: Float = 0f
    val reloadProgress: Float
        get() = if (isReloading) {
            (1f - reloadTimerSec / reloadDurationSec).coerceIn(0f, 1f)
        } else {
            0f
        }

    private var fireCooldownSec: Float = 0f
    private val minFireCooldownSec: Float = 0.20f
    private val scratchDir = WorldPoint()

    val currentPose: CharacterPose
        get() = animator.pose

    fun setJoystickInput(screenX: Float, screenY: Float) {
        val mag = hypot(screenX, screenY)
        if (mag > 1f) {
            joystickX = screenX / mag
            joystickY = screenY / mag
        } else {
            joystickX = screenX
            joystickY = screenY
        }
    }

    fun resetPlayerToSpawn() {
        playerX = world.spawnX
        playerY = world.spawnY
        velocityX = 0f
        velocityY = 0f
        joystickX = 0f
        joystickY = 0f
        animator.reset()
        camera.snapTo(world.spawnX, world.spawnY - 0.9f)
        particles.clearPuffs()
        projectiles.clear()
        fireCooldownSec = 0f
        currentAmmo = magazineCapacity
        isReloading = false
        reloadTimerSec = 0f
        updateDiscoveryProximity()
    }

    fun triggerDiscovery(): Boolean {
        if (!canInteractWithDiscovery) return false
        isDiscoveryComplete = true
        return true
    }

    /**
     * Manual-only gun fire along the soldier's current facing direction.
     * Never fires automatically. Refuses to fire while reloading or empty
     * (and automatically kicks off a reload if pulled on an empty magazine).
     */
    fun fire(): Boolean {
        if (isReloading || fireCooldownSec > 0f) return false
        if (currentAmmo <= 0) {
            reload()
            return false
        }
        currentAmmo--
        fireCooldownSec = minFireCooldownSec
        projectiles.fireFromMuzzle(playerX, playerY, animator.facingAngleRad)
        animator.triggerFireRecoil()
        return true
    }

    /**
     * Initiates a manual tactical reload if the magazine is below capacity and not already reloading.
     */
    fun reload(): Boolean {
        if (isReloading || currentAmmo >= magazineCapacity) return false
        isReloading = true
        reloadTimerSec = reloadDurationSec
        return true
    }

    fun step(dt: Float) {
        val safeDt = dt.coerceIn(0f, 0.05f)
        elapsedTimeSec += safeDt
        dayNight.update(safeDt)
        projection.shadowOffsetXPerMeter = dayNight.shadowOffsetXPerMeter
        projection.shadowOffsetYPerMeter = dayNight.shadowOffsetYPerMeter

        // Map screen-space joystick input into world ground direction honoring camera tilt
        projection.mapJoystickToWorldDirection(joystickX, joystickY, scratchDir)
        val inputMag = hypot(scratchDir.x, scratchDir.y)

        val targetVx = scratchDir.x * maxSpeedMetersPerSec
        val targetVy = scratchDir.y * maxSpeedMetersPerSec

        val stiffness = if (inputMag > 0.04f) accelStiffness else frictionStiffness
        val alpha = 1f - exp(-stiffness * safeDt)
        velocityX += (targetVx - velocityX) * alpha
        velocityY += (targetVy - velocityY) * alpha

        if (hypot(velocityX, velocityY) < 0.03f && inputMag < 0.04f) {
            velocityX = 0f
            velocityY = 0f
        }

        // Move and resolve sliding collisions against world boundaries, structures, rocks, and props
        val prevX = playerX
        val prevY = playerY
        playerX += velocityX * safeDt
        playerY += velocityY * safeDt
        resolveCollisions()

        if (isReloading) {
            reloadTimerSec -= safeDt
            if (reloadTimerSec <= 0f) {
                reloadTimerSec = 0f
                isReloading = false
                currentAmmo = magazineCapacity
            }
        }

        // Advance articulated character animation using actual post-collision speed & trigger dust behind exact striking boot
        val animVx = if (safeDt > 1e-4f) (playerX - prevX) / safeDt else velocityX
        val animVy = if (safeDt > 1e-4f) (playerY - prevY) / safeDt else velocityY
        val stepped = animator.update(safeDt, animVx, animVy, maxSpeedMetersPerSec, reloadProgress)
        if (stepped) {
            val isRunning = hypot(animVx, animVy) > maxSpeedMetersPerSec * 0.6f
            particles.emitFootstep(
                wx = playerX,
                wy = playerY,
                facingAngleRad = animator.facingAngleRad,
                isLeftFoot = animator.lastFootstepIsLeft,
                isRunning = isRunning,
            )
        }

        if (fireCooldownSec > 0f) {
            fireCooldownSec = (fireCooldownSec - safeDt).coerceAtLeast(0f)
        }
        particles.update(safeDt, world.minX, world.maxX, world.minY, world.maxY)
        projectiles.update(safeDt, world)
        wildlife.update(safeDt, world, playerX, playerY)

        camera.update(
            dt = safeDt,
            targetX = playerX,
            targetY = playerY,
            velocityX = velocityX,
            velocityY = velocityY,
            maxSpeed = maxSpeedMetersPerSec,
            worldMinX = world.minX,
            worldMaxX = world.maxX,
            worldMinY = world.minY,
            worldMaxY = world.maxY,
        )

        updateDiscoveryProximity()
    }

    private fun updateDiscoveryProximity() {
        val d = world.discoveryPoint
        val dist = hypot(playerX - d.x, playerY - d.y)
        canInteractWithDiscovery = dist <= d.interactionRadius
    }

    private fun resolveCollisions() {
        // Soft inner basin perimeter
        playerX = playerX.coerceIn(world.minX + 3.8f, world.maxX - 3.8f)
        playerY = playerY.coerceIn(world.minY + 6.8f, world.maxY - 2.6f)

        for (entity in world.entities) {
            when (entity) {
                is StructureEntity -> {
                    if (!entity.blocksMovement) continue
                    pushOutOfAabb(
                        entity.bounds.minX,
                        entity.bounds.minY,
                        entity.bounds.maxX,
                        entity.bounds.maxY,
                    )
                }
                is LandmarkEntity -> {
                    pushOutOfAabb(
                        entity.bounds.minX + 0.6f,
                        entity.bounds.minY + 0.6f,
                        entity.bounds.maxX - 0.6f,
                        entity.bounds.maxY - 0.4f,
                    )
                }
                is RockEntity -> {
                    if (!entity.blocksMovement) continue
                    pushOutOfEllipse(entity.x, entity.y, entity.radiusX * 0.88f, entity.radiusY * 0.82f)
                }
                is DiscoveryPointEntity -> {
                    pushOutOfCircle(entity.x, entity.y, entity.collisionRadius)
                }
                else -> Unit
            }
        }
    }

    private fun pushOutOfAabb(minX: Float, minY: Float, maxX: Float, maxY: Float) {
        val closestX = playerX.coerceIn(minX, maxX)
        val closestY = playerY.coerceIn(minY, maxY)
        val dx = playerX - closestX
        val dy = playerY - closestY
        val distSq = dx * dx + dy * dy
        if (distSq >= playerRadius * playerRadius) return

        if (distSq > 0.00001f) {
            val dist = kotlin.math.sqrt(distSq)
            val overlap = playerRadius - dist
            playerX += (dx / dist) * overlap
            playerY += (dy / dist) * overlap
        } else {
            // Player center slipped inside box; push out along shortest axis
            val penLeft = playerX - minX
            val penRight = maxX - playerX
            val penTop = playerY - minY
            val penBot = maxY - playerY
            val minPen = minOf(penLeft, penRight, penTop, penBot)
            when (minPen) {
                penLeft -> playerX = minX - playerRadius
                penRight -> playerX = maxX + playerRadius
                penTop -> playerY = minY - playerRadius
                else -> playerY = maxY + playerRadius
            }
        }
    }

    private fun pushOutOfCircle(cx: Float, cy: Float, radius: Float) {
        val dx = playerX - cx
        val dy = playerY - cy
        val minDist = radius + playerRadius
        val distSq = dx * dx + dy * dy
        if (distSq >= minDist * minDist) return
        if (distSq > 0.00001f) {
            val dist = kotlin.math.sqrt(distSq)
            val push = minDist - dist
            playerX += (dx / dist) * push
            playerY += (dy / dist) * push
        } else {
            playerY = cy + minDist
        }
    }

    private fun pushOutOfEllipse(cx: Float, cy: Float, rx: Float, ry: Float) {
        val effRx = (rx + playerRadius).coerceAtLeast(0.2f)
        val effRy = (ry + playerRadius).coerceAtLeast(0.2f)
        val nx = (playerX - cx) / effRx
        val ny = (playerY - cy) / effRy
        val mag = hypot(nx, ny)
        if (mag >= 1f) return
        if (mag > 0.0001f) {
            playerX = cx + (nx / mag) * effRx
            playerY = cy + (ny / mag) * effRy
        } else {
            playerY = cy + effRy
        }
    }
}
