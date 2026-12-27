package com.example.game.world

import com.example.game.projection.WorldBounds
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random

/**
 * Generates the standalone playable desert sandbox world with spacious caravan paths,
 * layered sandstone structures, a towering northern landmark, an interactive discovery
 * cairn, desert vegetation, rocks, and deterministic ground chunk details.
 *
 * The sector/chunk structure allows future biomes or desert regions to be appended cleanly.
 */
object WorldGenerator {

    private const val WORLD_MIN_X = -38f
    private const val WORLD_MAX_X = 38f
    private const val WORLD_MIN_Y = -42f
    private const val WORLD_MAX_Y = 30f
    private const val CHUNK_SIZE = 10f

    fun generateDesertSandbox(seed: Long = 202607L): DesertWorld {
        val rng = Random(seed)

        val spawnX = 0f
        val spawnY = 4.5f

        val pathSegments = listOf(
            // Main north-south caravan trail from southern basin through spawn toward Red Spire
            GroundPathSegment(0f, 24f, 0f, 12f, width = 4.4f, isStone = false),
            GroundPathSegment(0f, 12f, 0f, 4.5f, width = 4.8f, isStone = true),
            GroundPathSegment(0f, 4.5f, -0.5f, -5.5f, width = 4.6f, isStone = false),
            GroundPathSegment(-0.5f, -5.5f, 1.0f, -15.5f, width = 4.2f, isStone = false),
            GroundPathSegment(1.0f, -15.5f, 0f, -25.0f, width = 4.8f, isStone = false),

            // West spur to Waystation Outpost
            GroundPathSegment(0f, 2.5f, -7.8f, 1.5f, width = 3.8f, isStone = true),
            GroundPathSegment(-7.8f, 1.5f, -11.2f, -10.5f, width = 3.4f, isStone = false),

            // Northwest spur to Dry Cistern Arch
            GroundPathSegment(-0.5f, -6.5f, -11.2f, -12.5f, width = 3.6f, isStone = false),

            // East spur to Sun-Dial Survey Cairn (discovery point)
            GroundPathSegment(0f, 4.5f, 7.5f, 3.0f, width = 3.8f, isStone = false),
            GroundPathSegment(7.5f, 3.0f, 13.0f, 1.8f, width = 3.6f, isStone = true),

            // Northeast loop toward Watchtower courtyard
            GroundPathSegment(12.2f, 1.8f, 9.8f, -5.0f, width = 3.4f, isStone = false),
            GroundPathSegment(9.8f, -5.0f, 0.5f, -8.5f, width = 3.6f, isStone = false),

            // Scenic path toward Shade Pergola south-east of spawn
            GroundPathSegment(0.5f, 6.2f, 6.2f, 8.8f, width = 3.2f, isStone = false),
        )

        val groundPatches = listOf(
            // Spawn flagstone courtyard
            GroundPatch(spawnX, spawnY, radiusX = 4.6f, radiusY = 3.6f, color = 0xFFDEC59B.toInt(), isFlagstone = true, seed = 101),
            // Waystation apron
            GroundPatch(-8.2f, 1.2f, radiusX = 4.4f, radiusY = 2.9f, color = 0xFFD9BC8F.toInt(), isFlagstone = true, seed = 102),
            // Dry cistern stone slab floor
            GroundPatch(-12.2f, -13.2f, radiusX = 5.4f, radiusY = 4.0f, color = 0xFFBEA88B.toInt(), isFlagstone = true, seed = 103),
            // Watchtower dirt pad
            GroundPatch(9.8f, -6.5f, radiusX = 4.2f, radiusY = 3.4f, color = 0xFFCFA878.toInt(), isFlagstone = false, seed = 104),
            // Survey Cairn stone compass plaza
            GroundPatch(13.0f, 1.8f, radiusX = 3.8f, radiusY = 3.2f, color = 0xFFDEC79F.toInt(), isFlagstone = true, seed = 105),
            // Red Spire northern approach plaza
            GroundPatch(0f, -26.0f, radiusX = 9.5f, radiusY = 6.2f, color = 0xFFCB9263.toInt(), isFlagstone = false, seed = 106),
            // Warm sand dune swells scattered gently across the basin
            GroundPatch(-18f, 10f, radiusX = 8.5f, radiusY = 5.0f, color = 0xFFE8C998.toInt(), isFlagstone = false, seed = 107),
            GroundPatch(20f, 12f, radiusX = 9.0f, radiusY = 5.5f, color = 0xFFE6C48F.toInt(), isFlagstone = false, seed = 108),
            GroundPatch(21f, -14f, radiusX = 8.8f, radiusY = 5.2f, color = 0xFFDFB680.toInt(), isFlagstone = false, seed = 109),
            GroundPatch(-22f, -6f, radiusX = 8.2f, radiusY = 5.4f, color = 0xFFD8AB73.toInt(), isFlagstone = false, seed = 110),
        )

        val entities = mutableListOf<WorldEntity>()

        // --- STRUCTURES ---
        // 1. Waystation Outpost (West-Northwest of spawn)
        entities += StructureEntity(
            id = "waystation_main",
            kind = StructureKind.WAYSTATION,
            x = -8.5f,
            y = -2.4f,
            width = 6.4f,
            depth = 4.2f,
            height = 3.8f,
            roofColor = 0xFFEED9B5.toInt(),
            frontColor = 0xFFC89464.toInt(),
            sideColor = 0xFFA8734A.toInt(),
            accentColor = 0xFF2D948C.toInt(), // Oasis teal awning
            hasDoorway = true,
            hasAwning = true,
            awningDepth = 1.75f,
            label = "Waystation",
        )
        // Supply props tucked by the waystation wall
        entities += StructureEntity(
            id = "crate_waystation_1",
            kind = StructureKind.SUPPLY_CRATE,
            x = -5.2f,
            y = -0.7f,
            width = 0.95f,
            depth = 0.85f,
            height = 0.95f,
            roofColor = 0xFFB5814C.toInt(),
            frontColor = 0xFF926438.toInt(),
            sideColor = 0xFF754E2A.toInt(),
            canOccludePlayer = false,
        )
        entities += StructureEntity(
            id = "barrel_waystation_1",
            kind = StructureKind.WATER_BARREL,
            x = -11.9f,
            y = -0.8f,
            width = 0.78f,
            depth = 0.78f,
            height = 1.05f,
            roofColor = 0xFF7E583A.toInt(),
            frontColor = 0xFF65442A.toInt(),
            sideColor = 0xFF4F341F.toInt(),
            accentColor = 0xFF39444B.toInt(),
            canOccludePlayer = false,
        )

        // 2. Desert Watchtower (Tall landmark structure showcasing 2.5D depth & occlusion)
        entities += StructureEntity(
            id = "watchtower_main",
            kind = StructureKind.WATCHTOWER,
            x = 9.8f,
            y = -9.2f,
            width = 4.2f,
            depth = 4.0f,
            height = 6.8f,
            roofColor = 0xFFE9D0A4.toInt(),
            frontColor = 0xFFC28A5B.toInt(),
            sideColor = 0xFF9B6840.toInt(),
            accentColor = 0xFFB85235.toInt(), // Terracotta trim banner
            hasDoorway = true,
            hasLadder = true,
            label = "Watchtower",
        )
        entities += StructureEntity(
            id = "crate_tower_1",
            kind = StructureKind.SUPPLY_CRATE,
            x = 12.6f,
            y = -7.6f,
            width = 1.0f,
            depth = 0.9f,
            height = 1.0f,
            roofColor = 0xFFB5814C.toInt(),
            frontColor = 0xFF8F6235.toInt(),
            sideColor = 0xFF704A28.toInt(),
            canOccludePlayer = false,
        )

        // 3. Dry Cistern Ruined Wall & Archway Pillar (Northwest sector)
        entities += StructureEntity(
            id = "cistern_back_wall",
            kind = StructureKind.CISTERN_WALL,
            x = -12.6f,
            y = -16.8f,
            width = 7.4f,
            depth = 1.35f,
            height = 3.0f,
            roofColor = 0xFFD5B284.toInt(),
            frontColor = 0xFFAE7B52.toInt(),
            sideColor = 0xFF8C5F3E.toInt(),
            label = "Dry Cistern",
        )
        entities += StructureEntity(
            id = "cistern_pillar_left",
            kind = StructureKind.ARCH_PILLAR,
            x = -15.6f,
            y = -12.6f,
            width = 1.35f,
            depth = 1.35f,
            height = 4.3f,
            roofColor = 0xFFDDBB8D.toInt(),
            frontColor = 0xFFB37F54.toInt(),
            sideColor = 0xFF8D5F3D.toInt(),
        )
        entities += StructureEntity(
            id = "cistern_pillar_right",
            kind = StructureKind.ARCH_PILLAR,
            x = -9.6f,
            y = -12.6f,
            width = 1.35f,
            depth = 1.35f,
            height = 3.5f,
            roofColor = 0xFFDDBB8D.toInt(),
            frontColor = 0xFFB37F54.toInt(),
            sideColor = 0xFF8D5F3D.toInt(),
        )

        // 4. Shade Pergola (South-East of spawn — showcases low foreground occlusion fade)
        entities += StructureEntity(
            id = "pergola_south",
            kind = StructureKind.PERGOLA,
            x = 6.2f,
            y = 8.9f,
            width = 4.6f,
            depth = 3.2f,
            height = 3.1f,
            roofColor = 0xFFC76340.toInt(), // Warm terracotta canvas slats
            frontColor = 0xFF8C623E.toInt(),
            sideColor = 0xFF6E4B2E.toInt(),
            accentColor = 0xFFEFE0C4.toInt(),
            blocksMovement = false,
            isWalkableUnder = true,
            canOccludePlayer = true,
            label = "Shade Canopy",
        )

        // --- DISTANT TOWERING LANDMARK (The Red Spire) ---
        val landmark = LandmarkEntity(
            id = "landmark_red_spire",
            name = "The Red Spire",
            x = 0f,
            y = -34.0f,
            width = 15.5f,
            depth = 8.6f,
            height = 14.2f,
        )
        entities += landmark

        // Flanking mesa buttresses framing the Red Spire
        entities += RockEntity(
            id = "spire_buttress_w",
            variant = RockVariant.SPIRE_BUTTRESS,
            x = -11.5f,
            y = -31.8f,
            radiusX = 4.8f,
            radiusY = 3.2f,
            height = 7.4f,
            seed = 901,
        )
        entities += RockEntity(
            id = "spire_buttress_e",
            variant = RockVariant.SPIRE_BUTTRESS,
            x = 11.8f,
            y = -32.2f,
            radiusX = 4.6f,
            radiusY = 3.0f,
            height = 6.6f,
            seed = 902,
        )

        // --- OPTIONAL INTERACTIVE DISCOVERY POINT ---
        val discoveryPoint = DiscoveryPointEntity(
            id = "discovery_survey_cairn",
            name = "Sun-Dial Survey Cairn",
            x = 13.0f,
            y = 1.8f,
            interactionRadius = 3.2f,
            height = 2.65f,
            collisionRadius = 0.85f,
        )
        entities += discoveryPoint

        // --- HAND-PLACED SCENIC ROCKS (preserving wide sightlines & corridors) ---
        val scenicRocks = listOf(
            RockEntity("rock_s1", RockVariant.MESA_STEP, -6.5f, 11.5f, 2.4f, 1.7f, 2.1f, 201),
            RockEntity("rock_s2", RockVariant.BOULDER, -4.0f, 12.6f, 1.1f, 0.9f, 1.05f, 202),
            RockEntity("rock_e1", RockVariant.SLAB, 17.5f, 4.8f, 2.2f, 1.5f, 1.3f, 203),
            RockEntity("rock_e2", RockVariant.MESA_STEP, 18.2f, -3.5f, 2.8f, 1.9f, 2.7f, 204),
            RockEntity("rock_ne1", RockVariant.BOULDER, 5.2f, -18.5f, 1.9f, 1.4f, 1.9f, 205),
            RockEntity("rock_nw1", RockVariant.BOULDER, -5.8f, -20.5f, 2.1f, 1.5f, 2.2f, 206),
            RockEntity("rock_w1", RockVariant.SLAB, -16.8f, 3.8f, 2.5f, 1.6f, 1.5f, 207),
            RockEntity("rock_w2", RockVariant.MESA_STEP, -19.2f, -4.5f, 3.0f, 2.1f, 3.0f, 208),
            RockEntity("rock_m1", RockVariant.BOULDER, 4.6f, -3.4f, 0.95f, 0.78f, 0.85f, 209),
            RockEntity("rock_m2", RockVariant.BOULDER, -3.8f, 7.6f, 0.82f, 0.68f, 0.72f, 210),
            RockEntity("rock_m3", RockVariant.SLAB, 11.4f, 9.8f, 1.85f, 1.25f, 0.95f, 211),
            RockEntity("rock_m4", RockVariant.BOULDER, 16.0f, -13.5f, 2.2f, 1.55f, 2.15f, 212),
            RockEntity("rock_m5", RockVariant.SLAB, -21.0f, -19.5f, 3.2f, 2.0f, 2.8f, 213),
        )
        entities += scenicRocks

        // --- NATURAL CANYON PERIMETER BOULDERS ---
        addPerimeterBoulders(entities, rng)

        // --- PROCEDURAL DESERT VEGETATION (carefully clear of paths and structures) ---
        val vegKinds = VegetationKind.entries
        var vegIndex = 0
        var attempts = 0
        while (vegIndex < 74 && attempts < 420) {
            attempts++
            val vx = WORLD_MIN_X + 5.5f + rng.nextFloat() * (WORLD_MAX_X - WORLD_MIN_X - 11f)
            val vy = WORLD_MIN_Y + 9.0f + rng.nextFloat() * (WORLD_MAX_Y - WORLD_MIN_Y - 12f)

            if (isOnPath(vx, vy, pathSegments, margin = 1.0f)) continue
            if (distanceToStructures(vx, vy, entities) < 1.35f) continue
            if (hypot(vx - spawnX, vy - spawnY) < 3.4f) continue
            if (hypot(vx - discoveryPoint.x, vy - discoveryPoint.y) < 3.2f) continue

            val kind = when (rng.nextInt(10)) {
                in 0..3 -> VegetationKind.SAGE_BUSH
                in 4..6 -> VegetationKind.GRASS_TUFT
                in 7..8 -> VegetationKind.DRY_SHRUB
                else -> VegetationKind.AGAVE
            }
            val radius = when (kind) {
                VegetationKind.SAGE_BUSH -> 0.58f + rng.nextFloat() * 0.42f
                VegetationKind.GRASS_TUFT -> 0.38f + rng.nextFloat() * 0.25f
                VegetationKind.DRY_SHRUB -> 0.48f + rng.nextFloat() * 0.30f
                VegetationKind.AGAVE -> 0.52f + rng.nextFloat() * 0.22f
            }
            val height = when (kind) {
                VegetationKind.SAGE_BUSH -> 0.72f + rng.nextFloat() * 0.45f
                VegetationKind.GRASS_TUFT -> 0.34f + rng.nextFloat() * 0.22f
                VegetationKind.DRY_SHRUB -> 0.50f + rng.nextFloat() * 0.32f
                VegetationKind.AGAVE -> 0.55f + rng.nextFloat() * 0.24f
            }
            entities += VegetationEntity(
                id = "veg_${vegIndex}_${vegKinds[0].ordinal}",
                kind = kind,
                x = vx,
                y = vy,
                radius = radius,
                height = height,
                seed = rng.nextInt(),
                phaseOffset = rng.nextFloat() * 6.28318f,
            )
            vegIndex++
        }

        // --- DETERMINISTIC GROUND CHUNKS (pebbles & sand ripples, zero full-world bitmap) ---
        val chunks = buildGroundChunks(rng)

        return DesertWorld(
            minX = WORLD_MIN_X,
            maxX = WORLD_MAX_X,
            minY = WORLD_MIN_Y,
            maxY = WORLD_MAX_Y,
            spawnX = spawnX,
            spawnY = spawnY,
            pathSegments = pathSegments,
            groundPatches = groundPatches,
            entities = entities,
            landmark = landmark,
            discoveryPoint = discoveryPoint,
            chunks = chunks,
        )
    }

    private fun addPerimeterBoulders(entities: MutableList<WorldEntity>, rng: Random) {
        var id = 0
        // West & East rim rocks
        var y = WORLD_MIN_Y + 4f
        while (y <= WORLD_MAX_Y - 2f) {
            entities += RockEntity(
                id = "rim_w_${id++}",
                variant = if (id % 2 == 0) RockVariant.MESA_STEP else RockVariant.BOULDER,
                x = WORLD_MIN_X + 1.4f + rng.nextFloat() * 2.2f,
                y = y + (rng.nextFloat() - 0.5f) * 1.4f,
                radiusX = 2.8f + rng.nextFloat() * 1.6f,
                radiusY = 2.4f + rng.nextFloat() * 1.2f,
                height = 2.8f + rng.nextFloat() * 3.0f,
                seed = 1000 + id,
            )
            entities += RockEntity(
                id = "rim_e_${id++}",
                variant = if (id % 2 == 0) RockVariant.MESA_STEP else RockVariant.BOULDER,
                x = WORLD_MAX_X - 1.4f - rng.nextFloat() * 2.2f,
                y = y + (rng.nextFloat() - 0.5f) * 1.4f,
                radiusX = 2.8f + rng.nextFloat() * 1.6f,
                radiusY = 2.4f + rng.nextFloat() * 1.2f,
                height = 2.8f + rng.nextFloat() * 3.2f,
                seed = 2000 + id,
            )
            y += 5.4f
        }

        // South rim rocks
        var x = WORLD_MIN_X + 6f
        while (x <= WORLD_MAX_X - 6f) {
            entities += RockEntity(
                id = "rim_s_${id++}",
                variant = if (id % 3 == 0) RockVariant.MESA_STEP else RockVariant.SLAB,
                x = x + (rng.nextFloat() - 0.5f) * 1.5f,
                y = WORLD_MAX_Y - 0.8f - rng.nextFloat() * 1.5f,
                radiusX = 2.9f + rng.nextFloat() * 1.4f,
                radiusY = 1.9f + rng.nextFloat() * 0.9f,
                height = 1.8f + rng.nextFloat() * 2.0f,
                seed = 3000 + id,
            )
            x += 6.2f
        }

        // North ridge rocks flanking the Red Spire
        var nx = WORLD_MIN_X + 5f
        while (nx <= WORLD_MAX_X - 5f) {
            if (nx > -15f && nx < 15f) {
                nx += 5.8f
                continue
            }
            entities += RockEntity(
                id = "rim_n_${id++}",
                variant = RockVariant.MESA_STEP,
                x = nx + (rng.nextFloat() - 0.5f) * 1.2f,
                y = WORLD_MIN_Y + 7.2f + rng.nextFloat() * 2.5f,
                radiusX = 3.2f + rng.nextFloat() * 1.6f,
                radiusY = 2.4f + rng.nextFloat() * 1.1f,
                height = 4.2f + rng.nextFloat() * 2.8f,
                seed = 4000 + id,
            )
            nx += 6.0f
        }
    }

    private fun buildGroundChunks(rng: Random): List<GroundChunk> {
        val result = mutableListOf<GroundChunk>()
        val pebblePalette = intArrayOf(
            0xFFB58453.toInt(),
            0xFF9B6B42.toInt(),
            0xFFC79E6B.toInt(),
            0xFF8A5A37.toInt(),
        )
        val minCx = kotlin.math.floor(WORLD_MIN_X / CHUNK_SIZE).toInt()
        val maxCx = kotlin.math.ceil(WORLD_MAX_X / CHUNK_SIZE).toInt()
        val minCy = kotlin.math.floor(WORLD_MIN_Y / CHUNK_SIZE).toInt()
        val maxCy = kotlin.math.ceil(WORLD_MAX_Y / CHUNK_SIZE).toInt()

        for (cy in minCy until maxCy) {
            for (cx in minCx until maxCx) {
                val x0 = cx * CHUNK_SIZE
                val y0 = cy * CHUNK_SIZE
                val pebbles = List(14) {
                    PebbleDetail(
                        x = x0 + rng.nextFloat() * CHUNK_SIZE,
                        y = y0 + rng.nextFloat() * CHUNK_SIZE,
                        radiusX = 0.08f + rng.nextFloat() * 0.14f,
                        radiusY = 0.05f + rng.nextFloat() * 0.09f,
                        color = pebblePalette[rng.nextInt(pebblePalette.size)],
                        angleDeg = rng.nextFloat() * 180f,
                    )
                }
                val ripples = List(5) {
                    val angle = 0.18f + (rng.nextFloat() - 0.5f) * 0.14f
                    val len = 1.6f + rng.nextFloat() * 1.9f
                    RippleDetail(
                        x = x0 + rng.nextFloat() * CHUNK_SIZE,
                        y = y0 + rng.nextFloat() * CHUNK_SIZE,
                        length = len * cos(angle),
                        curveHeight = 0.22f + rng.nextFloat() * 0.18f + sin(angle) * 0.1f,
                    )
                }
                result += GroundChunk(
                    chunkX = cx,
                    chunkY = cy,
                    bounds = WorldBounds(x0, y0, x0 + CHUNK_SIZE, y0 + CHUNK_SIZE),
                    pebbles = pebbles,
                    ripples = ripples,
                )
            }
        }
        return result
    }

    private fun isOnPath(px: Float, py: Float, segments: List<GroundPathSegment>, margin: Float): Boolean {
        for (seg in segments) {
            val dx = seg.x2 - seg.x1
            val dy = seg.y2 - seg.y1
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq > 0.0001f) {
                (((px - seg.x1) * dx + (py - seg.y1) * dy) / lenSq).coerceIn(0f, 1f)
            } else {
                0f
            }
            val projX = seg.x1 + t * dx
            val projY = seg.y1 + t * dy
            val dist = hypot(px - projX, py - projY)
            if (dist < seg.width * 0.5f + margin) return true
        }
        return false
    }

    private fun distanceToStructures(px: Float, py: Float, entities: List<WorldEntity>): Float {
        var best = Float.MAX_VALUE
        for (e in entities) {
            if (e is VegetationEntity) continue
            val d = when (e) {
                is StructureEntity -> {
                    val cx = px.coerceIn(e.bounds.minX, e.bounds.maxX)
                    val cy = py.coerceIn(e.bounds.minY, e.bounds.maxY)
                    hypot(px - cx, py - cy)
                }
                is RockEntity -> hypot(px - e.x, py - e.y) - maxOf(e.radiusX, e.radiusY)
                is LandmarkEntity -> hypot(px - e.x, py - e.y) - e.width * 0.55f
                is DiscoveryPointEntity -> hypot(px - e.x, py - e.y) - e.collisionRadius
            }
            if (d < best) best = d
        }
        return best
    }
}
