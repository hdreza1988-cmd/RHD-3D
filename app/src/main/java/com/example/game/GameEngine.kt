package com.example.game

import com.example.game.camera.GameCamera
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
import com.example.game.character.CharacterAnimator
import com.example.game.character.CharacterPose
import com.example.game.character.MechLoadout
import com.example.game.equipment.EquipmentStatsCalculator
import com.example.game.equipment.EquippedEquipmentSnapshot
import com.example.game.projection.Projection25D
import com.example.game.projection.WorldPoint
import com.example.game.render.DayNightCycle
import com.example.game.render.ParticleSystem
import com.example.game.render.ProjectileSystem
import com.example.game.weapon.MechWeaponCatalog
import com.example.game.weapon.WeaponArchetype
import com.example.game.weapon.WeaponTrait
import com.example.game.world.DesertWorld
import com.example.game.world.DiscoveryPointEntity
import com.example.game.world.LandmarkEntity
import com.example.game.world.RockEntity
import com.example.game.world.StructureEntity
import com.example.game.world.WildlifeSystem
import com.example.game.world.WorldGenerator
import kotlin.math.PI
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
    private val baseMaxSpeedMetersPerSec = 6.2f
    private val accelStiffness = 14f
    private val frictionStiffness = 16f

    var mechLoadout: MechLoadout = MechLoadout()
        private set

    val effectiveMaxSpeedMetersPerSec: Float
        get() = mechLoadout.attributes.movementSpeedMps * mechLoadout.armorPlating.speedMultiplier

    private var joystickX: Float = 0f
    private var joystickY: Float = 0f
    val magazineCapacity: Int
        get() = mechLoadout.weaponModel.magazineCapacity
    val reloadDurationSec: Float
        get() = mechLoadout.weaponModel.reloadDurationSec
    var currentAmmo: Int = mechLoadout.weaponModel.magazineCapacity
        private set
    var isReloading: Boolean = false
        private set
    private var reloadTimerSec: Float = 0f
    val reloadProgress: Float
        get() = if (isReloading) {
            (1f - reloadTimerSec / activeReloadDurationSec.coerceAtLeast(0.1f)).coerceIn(0f, 1f)
        } else {
            0f
        }

    private var fireCooldownSec: Float = 0f
    private val minFireCooldownSec: Float
        get() = mechLoadout.weaponModel.fireCooldownSec
    private var consecutiveShotCount: Int = 0
    private var spinUpResetTimer: Float = 0f
    private var burstShotsPending: Int = 0
    private var burstTimerSec: Float = 0f
    private var staggeredFollowUpPending: Boolean = false
    private var staggeredFollowUpTimer: Float = 0f
    private var staggeredFollowUpSide: Float = 1f
    private var shotsSinceReload: Int = 0
    private var activeReloadDurationSec: Float = 1.35f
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
        consecutiveShotCount = 0
        spinUpResetTimer = 0f
        burstShotsPending = 0
        burstTimerSec = 0f
        staggeredFollowUpPending = false
        staggeredFollowUpTimer = 0f
        shotsSinceReload = 0
        currentAmmo = magazineCapacity
        isReloading = false
        reloadTimerSec = 0f
        activeReloadDurationSec = reloadDurationSec
        updateDiscoveryProximity()
    }

    fun equipLoadout(newLoadout: MechLoadout) {
        val weaponChanged = newLoadout.weaponId != mechLoadout.weaponId ||
            newLoadout.armAttachment != mechLoadout.armAttachment
        mechLoadout = newLoadout
        if (weaponChanged) {
            isReloading = false
            reloadTimerSec = 0f
            activeReloadDurationSec = newLoadout.weaponModel.reloadDurationSec
            fireCooldownSec = 0f
            consecutiveShotCount = 0
            spinUpResetTimer = 0f
            burstShotsPending = 0
            burstTimerSec = 0f
            staggeredFollowUpPending = false
            staggeredFollowUpTimer = 0f
            shotsSinceReload = 0
            currentAmmo = newLoadout.weaponModel.magazineCapacity
        }
    }

    fun equipWeaponModel(weaponId: String) {
        val valid = MechWeaponCatalog.findById(weaponId) ?: return
        if (valid.id == mechLoadout.weaponId && valid.archetype.legacyAttachment == mechLoadout.armAttachment) return
        equipLoadout(
            mechLoadout.copy(
                weaponId = valid.id,
                armAttachment = valid.archetype.legacyAttachment,
            ),
        )
    }

    fun equipArmAttachment(attachment: ArmAttachment) {
        val defaultWeapon = MechWeaponCatalog.defaultForLegacyAttachment(attachment)
        if (attachment == mechLoadout.armAttachment && defaultWeapon.id == mechLoadout.weaponId) return
        equipLoadout(
            mechLoadout.copy(
                armAttachment = attachment,
                weaponId = defaultWeapon.id,
            ),
        )
    }

    fun equipArmorPlating(plating: ArmorPlating) {
        if (plating == mechLoadout.armorPlating) return
        equipLoadout(mechLoadout.copy(armorPlating = plating))
    }

    fun equipEquipmentSnapshot(snapshot: EquippedEquipmentSnapshot) {
        val attrs = EquipmentStatsCalculator.evaluate(snapshot).attributes
        equipLoadout(mechLoadout.copy(equipment = snapshot, attributes = attrs))
    }

    fun restorePersistedState(loadout: MechLoadout, discoveredCairn: Boolean) {
        equipLoadout(loadout)
        if (discoveredCairn) {
            isDiscoveryComplete = true
        }
    }

    fun triggerDiscovery(): Boolean {
        if (!canInteractWithDiscovery) return false
        isDiscoveryComplete = true
        return true
    }

    /**
     * Manual-only gun fire along the mech's current facing direction.
     * Adapts beams/bolts, pellet count, fan spread, velocity, recoil, and all 30 unique traits
     * directly from the equipped [com.example.game.weapon.MechWeaponModel].
     */
    fun fire(): Boolean {
        if (isReloading || fireCooldownSec > 0f) return false
        if (currentAmmo <= 0) {
            reload()
            return false
        }
        val weapon = mechLoadout.weaponModel
        val trait = weapon.trait

        consecutiveShotCount = (consecutiveShotCount + 1).coerceAtMost(8)
        spinUpResetTimer = 0.72f
        val spinUpMult = when (trait) {
            WeaponTrait.SPIN_UP_RPM -> (1f - (consecutiveShotCount - 1) * 0.06f).coerceAtLeast(0.62f)
            WeaponTrait.OVERDRIVE_SWEEP -> (1f - (consecutiveShotCount - 1) * 0.05f).coerceAtLeast(0.68f)
            else -> 1f
        }
        fireCooldownSec = minFireCooldownSec * spinUpMult

        val fired = emitWeaponShot(weapon = weapon, isBurstFollowUp = false)
        if (fired && trait == WeaponTrait.THREE_ROUND_BURST && currentAmmo > 0) {
            burstShotsPending = minOf(2, currentAmmo)
            burstTimerSec = 0.065f
        } else if (fired && (trait == WeaponTrait.TWIN_STAGGER || trait == WeaponTrait.DOUBLE_TAP)) {
            staggeredFollowUpPending = true
            staggeredFollowUpTimer = if (trait == WeaponTrait.TWIN_STAGGER) 0.042f else 0.055f
            staggeredFollowUpSide = if ((consecutiveShotCount and 1) == 0) 1f else -1f
        }
        return fired
    }

    private fun emitWeaponShot(
        weapon: com.example.game.weapon.MechWeaponModel,
        isBurstFollowUp: Boolean,
        isStaggeredSecondBarrel: Boolean = false,
    ): Boolean {
        if (!isStaggeredSecondBarrel && currentAmmo <= 0) return false
        val trait = weapon.trait
        val isFirstRoundCrit = trait == WeaponTrait.FIRST_ROUND_CRIT && shotsSinceReload == 0
        val isLastRoundBoost = trait == WeaponTrait.LAST_ROUND_OVERCHARGE && currentAmmo <= 2
        if (!isStaggeredSecondBarrel) {
            currentAmmo--
            shotsSinceReload++
        }

        val style = when (weapon.archetype) {
            WeaponArchetype.AUTOMATIC -> ProjectileSystem.BoltStyle.AUTOMATIC
            WeaponArchetype.LASER -> ProjectileSystem.BoltStyle.LASER
            WeaponArchetype.SNIPER -> ProjectileSystem.BoltStyle.SNIPER
            WeaponArchetype.MAGAZINE -> ProjectileSystem.BoltStyle.MAGAZINE
            WeaponArchetype.SCATTER -> ProjectileSystem.BoltStyle.SCATTER
        }

        val isStaggeredWeapon = trait == WeaponTrait.TWIN_STAGGER || trait == WeaponTrait.DOUBLE_TAP
        val pellets = if (isStaggeredWeapon) 1 else weapon.pelletsPerShot.coerceAtLeast(1)
        val stabilizerSpreadScale = if (trait == WeaponTrait.HIGH_CAPACITY) {
            (1f - (consecutiveShotCount - 1) * 0.05f).coerceAtLeast(0.70f)
        } else {
            1f
        }
        val spreadRad = weapon.spreadDeg * stabilizerSpreadScale * (PI.toFloat() / 180f)

        val bounces = when (trait) {
            WeaponTrait.RICOCHET_ROUNDS, WeaponTrait.RICOCHET_PELLET -> 2
            else -> 0
        }
        val pierce = when {
            trait == WeaponTrait.PIERCE_BEAM -> 2
            trait == WeaponTrait.HEAVY_SLUG || trait == WeaponTrait.SHOCK_CORRIDOR -> 1
            isLastRoundBoost -> 1
            else -> 0
        }
        val split = trait == WeaponTrait.PRISM_SPLIT
        val machRings = trait == WeaponTrait.SHOCK_CORRIDOR || isFirstRoundCrit
        val isBeam = weapon.archetype == WeaponArchetype.LASER
        val beamDuration = when (trait) {
            WeaponTrait.FAST_RECYCLE -> 0.16f
            WeaponTrait.CONTINUOUS_BEAM, WeaponTrait.TWIN_WAVE_BEAM -> 0.24f
            WeaponTrait.CRYO_LANCE, WeaponTrait.PIERCE_BEAM, WeaponTrait.PRISM_SPLIT -> 0.26f
            else -> 0.22f
        }
        val isCryoBeam = trait == WeaponTrait.CRYO_LANCE
        val trailEmbers = trait == WeaponTrait.INCENDIARY_SPARKS || trait == WeaponTrait.DRAGON_BREATH
        val contrail = trait == WeaponTrait.ZERO_SPREAD ||
            trait == WeaponTrait.SUPPRESSED_RECOIL ||
            trait == WeaponTrait.HYPER_VELOCITY ||
            trait == WeaponTrait.DOUBLE_TAP ||
            trait == WeaponTrait.SHOCK_CORRIDOR ||
            isFirstRoundCrit
        val electricArc = trait == WeaponTrait.HYPER_VELOCITY || isLastRoundBoost

        val sparkLifeScale = when {
            trait == WeaponTrait.DRAGON_BREATH -> 1.85f
            trait == WeaponTrait.INCENDIARY_SPARKS || trait == WeaponTrait.CRYO_LANCE -> 1.75f
            isLastRoundBoost -> 1.60f
            else -> 1f
        }
        val spinUpSpeedBoost = if (trait == WeaponTrait.SPIN_UP_RPM) {
            1f + (consecutiveShotCount - 1) * 0.025f
        } else {
            1f
        }
        val speedBoost = when {
            isFirstRoundCrit -> 1.25f
            isLastRoundBoost -> 1.24f
            trait == WeaponTrait.HYPER_VELOCITY -> 1.14f
            else -> 1f
        } * spinUpSpeedBoost
        val lenBoost = when {
            isFirstRoundCrit -> 1.38f
            isLastRoundBoost -> 1.30f
            trait == WeaponTrait.ZERO_SPREAD -> 1.12f
            else -> 1f
        }
        val thickBoost = when {
            isFirstRoundCrit -> 1.35f
            isLastRoundBoost -> 1.26f
            trait == WeaponTrait.HEAVY_SLUG -> 1.16f
            else -> 1f
        }
        val sparkBonus = when {
            isFirstRoundCrit -> 6
            isLastRoundBoost -> 5
            trait == WeaponTrait.SUPPRESSED_RECOIL -> -3
            else -> 0
        }

        for (i in 0 until pellets) {
            val t = if (pellets == 1) 0f else (i.toFloat() / (pellets - 1).toFloat()) - 0.5f
            val staggerDir = if (isStaggeredSecondBarrel) staggeredFollowUpSide else -staggeredFollowUpSide
            val angleOffset = when {
                isStaggeredWeapon -> staggerDir * (spreadRad * 0.35f)
                trait == WeaponTrait.DUCKBILL_FLAT -> t * spreadRad * 1.15f
                else -> t * spreadRad
            }
            val lateralOffset = when {
                isStaggeredWeapon -> staggerDir * if (trait == WeaponTrait.TWIN_STAGGER) 0.10f else 0.055f
                trait == WeaponTrait.DUCKBILL_FLAT -> t * 0.24f
                pellets == 1 -> 0f
                pellets == 2 -> t * 0.11f
                else -> t * 0.09f
            }
            val waveAmp = when (trait) {
                WeaponTrait.TWIN_WAVE_BEAM -> 0.11f
                WeaponTrait.OVERDRIVE_SWEEP -> 0.08f
                WeaponTrait.PLASMA_NOVA_FAN -> 0.06f
                else -> 0f
            }
            val wavePhase = if (i % 2 == 0) 0f else PI.toFloat()
            val pelletSpeedScale = if (trait == WeaponTrait.WIDE_FAN) {
                0.88f + i * 0.06f
            } else {
                1f
            }

            projectiles.fireFromMuzzle(
                originX = playerX,
                originY = playerY,
                facingAngleRad = animator.facingAngleRad,
                speedMetersPerSec = weapon.projectileSpeedMps * speedBoost * pelletSpeedScale,
                style = style,
                lateralOffsetExtra = lateralOffset,
                angleOffsetRad = angleOffset,
                maxLifeSec = weapon.boltLifetimeSec,
                colorCore = weapon.palette.projectileCore,
                colorGlow = weapon.palette.projectileGlow,
                lengthScale = weapon.boltLengthScale * lenBoost,
                thicknessScale = weapon.boltThicknessScale * thickBoost,
                sparkCount = (weapon.sparkCount + sparkBonus).coerceAtLeast(3),
                bouncesLeft = bounces,
                pierceLeft = pierce,
                splitOnImpact = split,
                waveAmp = waveAmp,
                wavePhase = wavePhase,
                machRings = machRings,
                sparkLifeScale = sparkLifeScale,
                world = world,
                isBeam = isBeam,
                beamDurationSec = beamDuration,
                isCryoBeam = isCryoBeam,
                trailEmbers = trailEmbers,
                contrail = contrail,
                electricArc = electricArc,
            )
        }

        val baseDur = when (weapon.archetype) {
            WeaponArchetype.AUTOMATIC -> 0.14f
            WeaponArchetype.LASER -> 0.17f
            WeaponArchetype.SNIPER -> 0.24f
            WeaponArchetype.MAGAZINE -> 0.19f
            WeaponArchetype.SCATTER -> 0.26f
        } * when {
            trait == WeaponTrait.SUPPRESSED_RECOIL -> 0.72f
            isStaggeredSecondBarrel -> 0.76f
            isBurstFollowUp -> 0.78f
            else -> 1f
        }
        val recoilDur = (baseDur + weapon.recoilKick * 0.08f).coerceIn(0.12f, 0.44f)
        val kickStrength = weapon.recoilKick * when {
            isFirstRoundCrit -> 1.22f
            isLastRoundBoost -> 1.18f
            trait == WeaponTrait.HEAVY_SLUG -> 1.18f
            trait == WeaponTrait.SUPPRESSED_RECOIL -> 0.62f
            trait == WeaponTrait.HIGH_CAPACITY -> stabilizerSpreadScale
            isStaggeredSecondBarrel -> 0.78f
            isBurstFollowUp -> 0.80f
            else -> 1f
        }
        animator.triggerFireRecoil(
            durationSec = recoilDur,
            archetype = weapon.archetype,
            recoilStrength = kickStrength,
        )
        return true
    }

    /**
     * Initiates a manual tactical reload if the magazine is below capacity and not already reloading.
     * Supports trait-specific reload speeds:
     * - [WeaponTrait.QUICK_STRIP]: 50% faster when at least half full
     * - [WeaponTrait.TACTICAL_RELOAD]: 30% faster when performed mid-magazine
     * - [WeaponTrait.FAST_RECYCLE]: 22% faster capacitor cycle when not fully drained
     */
    fun reload(): Boolean {
        if (isReloading || currentAmmo >= magazineCapacity) return false
        val weapon = mechLoadout.weaponModel
        val speedMult = when {
            weapon.trait == WeaponTrait.QUICK_STRIP && currentAmmo >= (magazineCapacity / 2) -> 0.50f
            weapon.trait == WeaponTrait.TACTICAL_RELOAD && currentAmmo > 0 -> 0.70f
            weapon.trait == WeaponTrait.FAST_RECYCLE && currentAmmo > 0 -> 0.78f
            else -> 1.0f
        }
        activeReloadDurationSec = weapon.reloadDurationSec * speedMult
        isReloading = true
        reloadTimerSec = activeReloadDurationSec
        burstShotsPending = 0
        burstTimerSec = 0f
        staggeredFollowUpPending = false
        staggeredFollowUpTimer = 0f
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

        val activeMaxSpeed = effectiveMaxSpeedMetersPerSec
        val targetVx = scratchDir.x * activeMaxSpeed
        val targetVy = scratchDir.y * activeMaxSpeed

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
                shotsSinceReload = 0
            }
        } else {
            if (staggeredFollowUpPending) {
                staggeredFollowUpTimer -= safeDt
                if (staggeredFollowUpTimer <= 0f) {
                    staggeredFollowUpPending = false
                    emitWeaponShot(
                        weapon = mechLoadout.weaponModel,
                        isBurstFollowUp = true,
                        isStaggeredSecondBarrel = true,
                    )
                }
            }
            if (burstShotsPending > 0) {
                burstTimerSec -= safeDt
                if (burstTimerSec <= 0f) {
                    if (currentAmmo > 0) {
                        emitWeaponShot(weapon = mechLoadout.weaponModel, isBurstFollowUp = true)
                        burstShotsPending--
                        burstTimerSec = 0.065f
                    } else {
                        burstShotsPending = 0
                    }
                }
            }
        }

        if (spinUpResetTimer > 0f) {
            spinUpResetTimer -= safeDt
            if (spinUpResetTimer <= 0f) consecutiveShotCount = 0
        }

        // Advance articulated character animation using actual post-collision speed & armor mass
        val animVx = if (safeDt > 1e-4f) (playerX - prevX) / safeDt else velocityX
        val animVy = if (safeDt > 1e-4f) (playerY - prevY) / safeDt else velocityY
        val stepped = animator.update(
            dt = safeDt,
            vx = animVx,
            vy = animVy,
            maxSpeed = activeMaxSpeed,
            reloadProgress = reloadProgress,
            heavyArmorMassFactor = mechLoadout.armorPlating.massFactor,
        )
        if (stepped) {
            val isRunning = hypot(animVx, animVy) > activeMaxSpeed * 0.6f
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
            maxSpeed = activeMaxSpeed,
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
