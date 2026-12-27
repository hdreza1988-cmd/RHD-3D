package com.example.game.world

import com.example.game.projection.WorldBounds

enum class StructureKind {
    WAYSTATION,
    WATCHTOWER,
    CISTERN_WALL,
    ARCH_PILLAR,
    PERGOLA,
    SUPPLY_CRATE,
    WATER_BARREL,
}

enum class RockVariant {
    BOULDER,
    SLAB,
    MESA_STEP,
    SPIRE_BUTTRESS,
}

enum class VegetationKind {
    SAGE_BUSH,
    GRASS_TUFT,
    AGAVE,
    DRY_SHRUB,
}

/**
 * Base contract for all 2.5D world entities supporting depth sorting and culling.
 */
sealed class WorldEntity {
    abstract val id: String
    abstract val x: Float
    abstract val y: Float
    abstract val height: Float
    abstract val sortY: Float
    abstract val bounds: WorldBounds
    abstract val canOccludePlayer: Boolean
    open val occlusionAlphaTarget: Float = 0.42f
}

/**
 * Box-like architectural or prop structure with visible height, roof, and side walls.
 */
data class StructureEntity(
    override val id: String,
    val kind: StructureKind,
    override val x: Float,
    override val y: Float,
    val width: Float,
    val depth: Float,
    override val height: Float,
    val roofColor: Int,
    val frontColor: Int,
    val sideColor: Int,
    val accentColor: Int = 0,
    val blocksMovement: Boolean = true,
    override val canOccludePlayer: Boolean = height >= 1.8f,
    val hasDoorway: Boolean = false,
    val hasAwning: Boolean = false,
    val hasLadder: Boolean = false,
    val awningDepth: Float = 1.6f,
    val isWalkableUnder: Boolean = false,
    val label: String = "",
) : WorldEntity() {
    override val sortY: Float = y + depth * 0.5f
    override val bounds: WorldBounds = WorldBounds(
        minX = x - width * 0.5f,
        minY = y - depth * 0.5f,
        maxX = x + width * 0.5f,
        maxY = y + depth * 0.5f,
    )
}

/**
 * Multi-faceted sandstone rock formation with height and directional facets.
 */
data class RockEntity(
    override val id: String,
    val variant: RockVariant,
    override val x: Float,
    override val y: Float,
    val radiusX: Float,
    val radiusY: Float,
    override val height: Float,
    val seed: Int,
    val blocksMovement: Boolean = true,
    override val canOccludePlayer: Boolean = height >= 1.6f,
) : WorldEntity() {
    override val sortY: Float = y + radiusY * 0.45f
    override val bounds: WorldBounds = WorldBounds(
        minX = x - radiusX,
        minY = y - radiusY,
        maxX = x + radiusX,
        maxY = y + radiusY,
    )
}

/**
 * Desert shrub, grass clump, or agave rosette with optional subtle wind sway.
 */
data class VegetationEntity(
    override val id: String,
    val kind: VegetationKind,
    override val x: Float,
    override val y: Float,
    val radius: Float,
    override val height: Float,
    val seed: Int,
    val phaseOffset: Float,
    override val canOccludePlayer: Boolean = false,
) : WorldEntity() {
    override val sortY: Float = y + radius * 0.35f
    override val bounds: WorldBounds = WorldBounds(
        minX = x - radius,
        minY = y - radius,
        maxX = x + radius,
        maxY = y + radius,
    )
}

/**
 * Towering distant landmark rising dramatically on the northern desert mesa ridge.
 */
data class LandmarkEntity(
    override val id: String,
    val name: String,
    override val x: Float,
    override val y: Float,
    val width: Float,
    val depth: Float,
    override val height: Float,
) : WorldEntity() {
    override val sortY: Float = y + depth * 0.5f
    override val canOccludePlayer: Boolean = true
    override val occlusionAlphaTarget: Float = 0.55f
    override val bounds: WorldBounds = WorldBounds(
        minX = x - width * 0.5f,
        minY = y - depth * 0.5f,
        maxX = x + width * 0.5f,
        maxY = y + depth * 0.5f,
    )
}

/**
 * Optional interactive point of interest in the desert sandbox.
 */
data class DiscoveryPointEntity(
    override val id: String,
    val name: String,
    override val x: Float,
    override val y: Float,
    val interactionRadius: Float,
    override val height: Float = 2.0f,
    val collisionRadius: Float = 0.85f,
) : WorldEntity() {
    override val sortY: Float = y + collisionRadius * 0.4f
    override val canOccludePlayer: Boolean = false
    override val bounds: WorldBounds = WorldBounds(
        minX = x - collisionRadius,
        minY = y - collisionRadius,
        maxX = x + collisionRadius,
        maxY = y + collisionRadius,
    )
}

/**
 * Decorative ground patch (packed sand path node, flagstone apron, or dry cistern slab).
 */
data class GroundPathSegment(
    val x1: Float,
    val y1: Float,
    val x2: Float,
    val y2: Float,
    val width: Float,
    val isStone: Boolean = false,
)

data class GroundPatch(
    val x: Float,
    val y: Float,
    val radiusX: Float,
    val radiusY: Float,
    val color: Int,
    val isFlagstone: Boolean = false,
    val seed: Int = 0,
)

/**
 * Deterministic procedural ground details cached per expandable 8x8m world sector.
 */
data class PebbleDetail(
    val x: Float,
    val y: Float,
    val radiusX: Float,
    val radiusY: Float,
    val color: Int,
    val angleDeg: Float,
)

data class RippleDetail(
    val x: Float,
    val y: Float,
    val length: Float,
    val curveHeight: Float,
)

data class GroundChunk(
    val chunkX: Int,
    val chunkY: Int,
    val bounds: WorldBounds,
    val pebbles: List<PebbleDetail>,
    val ripples: List<RippleDetail>,
)

/**
 * Complete expandable desert sandbox definition.
 */
data class DesertWorld(
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
    val spawnX: Float,
    val spawnY: Float,
    val pathSegments: List<GroundPathSegment>,
    val groundPatches: List<GroundPatch>,
    val entities: List<WorldEntity>,
    val landmark: LandmarkEntity,
    val discoveryPoint: DiscoveryPointEntity,
    val chunks: List<GroundChunk>,
)
