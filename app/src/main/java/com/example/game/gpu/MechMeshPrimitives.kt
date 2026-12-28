package com.example.game.gpu

import com.example.game.cosmetic.CosmeticSurfaceMaterial
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Physical material classes rendered by the OpenGL ES PBR fragment shader.
 */
enum class MechPbrMaterial(
    val metallic: Float,
    val roughness: Float,
    val emissive: Float,
) {
    PAINTED_METAL(metallic = 0.24f, roughness = 0.38f, emissive = 0.0f),
    EXPOSED_STEEL(metallic = 0.88f, roughness = 0.24f, emissive = 0.0f),
    RUBBER_GASKET(metallic = 0.02f, roughness = 0.86f, emissive = 0.0f),
    COMPOSITE_STRUCTURAL(metallic = 0.10f, roughness = 0.62f, emissive = 0.0f),
    OPTIC_GLASS(metallic = 0.12f, roughness = 0.08f, emissive = 0.06f),
    EMISSIVE_CORE(metallic = 0.05f, roughness = 0.18f, emissive = 1.0f),
}

/**
 * Active resolved color + surface finish profile for building cached mech meshes.
 */
data class MechMaterialPalette(
    val primaryColor: Int,
    val highlightColor: Int,
    val accentColor: Int,
    val chassisColor: Int,
    val chassisDarkColor: Int,
    val panelColor: Int,
    val steelColor: Int,
    val steelBrightColor: Int,
    val steelDarkColor: Int,
    val rarityTrimColor: Int,
    val cosmeticSurface: CosmeticSurfaceMaterial,
    val weaponPrimary: Int,
    val weaponSecondary: Int,
    val weaponMetal: Int,
    val weaponAccent: Int,
    val weaponGlow: Int,
) {
    fun resolvePaintParams(mat: MechPbrMaterial): Pair<Float, Float> {
        if (mat != MechPbrMaterial.PAINTED_METAL) return mat.metallic to mat.roughness
        return when (cosmeticSurface) {
            CosmeticSurfaceMaterial.PAINTED_INDUSTRIAL -> 0.26f to 0.36f
            CosmeticSurfaceMaterial.MATTE_COMPOSITE -> 0.08f to 0.72f
            CosmeticSurfaceMaterial.BRUSHED_TITANIUM -> 0.84f to 0.22f
            CosmeticSurfaceMaterial.WEATHED_CERAMIC -> 0.14f to 0.56f
            CosmeticSurfaceMaterial.ANODIZED_ALLOY -> 0.76f to 0.20f
            CosmeticSurfaceMaterial.CARBON_FORGED -> 0.18f to 0.44f
        }
    }
}

/**
 * Immutable indexed triangle mesh belonging to a single articulated [MechBone].
 * Interleaved vertex stride = 13 floats (52 bytes):
 *   [0..2]  position (x, y, z)
 *   [3..5]  normal (nx, ny, nz)
 *   [6..8]  linear sRGB albedo (r, g, b)
 *   [9..12] material (metallic, roughness, ao, emissive)
 */
class IndexedBoneMesh(
    val bone: MechBone,
    val vertices: FloatArray,
    val indices: ShortArray,
) {
    val vertexCount: Int get() = vertices.size / VERTEX_FLOATS
    val triangleCount: Int get() = indices.size / 3

    companion object {
        const val VERTEX_FLOATS = 13
        const val STRIDE_BYTES = VERTEX_FLOATS * 4
    }
}

/**
 * Complete cached 3D GPU mesh bundle for one [MechLoadout] across all 16 bones.
 */
class MechMeshBundle(
    val key: String,
    val bones: Array<IndexedBoneMesh>,
) {
    val totalVertices: Int = bones.sumOf { it.vertexCount }
    val totalTriangles: Int = bones.sumOf { it.triangleCount }
}

/**
 * Watertight right-handed procedural 3D triangle mesh builder for [IndexedBoneMesh].
 * Every emitted triangle has outward-facing normals and consistent CCW winding.
 */
class BoneMeshBuilder(
    val bone: MechBone,
    private val palette: MechMaterialPalette,
) {
    private var verts = FloatArray(1024 * IndexedBoneMesh.VERTEX_FLOATS)
    private var vCount = 0
    private var inds = ShortArray(2048 * 3)
    private var iCount = 0

    fun build(): IndexedBoneMesh = IndexedBoneMesh(
        bone = bone,
        vertices = verts.copyOf(vCount * IndexedBoneMesh.VERTEX_FLOATS),
        indices = inds.copyOf(iCount),
    )

    private fun ensureVertexCapacity(extra: Int) {
        val need = (vCount + extra) * IndexedBoneMesh.VERTEX_FLOATS
        if (need <= verts.size) return
        var newCap = verts.size * 2
        while (newCap < need) newCap *= 2
        verts = verts.copyOf(newCap)
    }

    private fun ensureIndexCapacity(extra: Int) {
        val need = iCount + extra
        if (need <= inds.size) return
        var newCap = inds.size * 2
        while (newCap < need) newCap *= 2
        inds = inds.copyOf(newCap)
    }

    fun addVertex(
        x: Float, y: Float, z: Float,
        nx: Float, ny: Float, nz: Float,
        colorInt: Int,
        mat: MechPbrMaterial,
        ao: Float = 1.0f,
    ): Int {
        ensureVertexCapacity(1)
        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        val (met, rough) = palette.resolvePaintParams(mat)
        val off = vCount * IndexedBoneMesh.VERTEX_FLOATS
        verts[off] = x
        verts[off + 1] = y
        verts[off + 2] = z
        verts[off + 3] = nx / nLen
        verts[off + 4] = ny / nLen
        verts[off + 5] = nz / nLen
        verts[off + 6] = ((colorInt ushr 16) and 0xFF) / 255f
        verts[off + 7] = ((colorInt ushr 8) and 0xFF) / 255f
        verts[off + 8] = (colorInt and 0xFF) / 255f
        verts[off + 9] = met
        verts[off + 10] = rough
        verts[off + 11] = ao.coerceIn(0.35f, 1.15f)
        verts[off + 12] = mat.emissive
        return vCount++
    }

    fun addTriangle(i0: Int, i1: Int, i2: Int) {
        ensureIndexCapacity(3)
        inds[iCount++] = i0.toShort()
        inds[iCount++] = i1.toShort()
        inds[iCount++] = i2.toShort()
    }

    /**
     * Emits a flat hard-shaded quad `(p0, p1, p2, p3)` ensuring CCW winding around the outward normal.
     */
    fun addFlatQuad(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        x2: Float, y2: Float, z2: Float,
        x3: Float, y3: Float, z3: Float,
        colorInt: Int,
        mat: MechPbrMaterial,
        ao: Float = 1.0f,
        outRefX: Float? = null,
        outRefY: Float? = null,
        outRefZ: Float? = null,
    ) {
        val ax = x1 - x0; val ay = y1 - y0; val az = z1 - z0
        val bx = x2 - x0; val by = y2 - y0; val bz = z2 - z0
        var nx = ay * bz - az * by
        var ny = az * bx - ax * bz
        var nz = ax * by - ay * bx
        if (nx * nx + ny * ny + nz * nz < 1e-10f) {
            val cx = x3 - x0; val cy = y3 - y0; val cz = z3 - z0
            nx = by * cz - bz * cy
            ny = bz * cx - bx * cz
            nz = bx * cy - by * cx
        }
        val nLenSq = nx * nx + ny * ny + nz * nz
        if (nLenSq < 1e-10f) return
        val flip = if (outRefX != null && outRefY != null && outRefZ != null) {
            (nx * outRefX + ny * outRefY + nz * outRefZ) < 0f
        } else {
            false
        }
        if (flip) {
            nx = -nx; ny = -ny; nz = -nz
        }
        val i0 = addVertex(x0, y0, z0, nx, ny, nz, colorInt, mat, ao)
        val i1 = addVertex(x1, y1, z1, nx, ny, nz, colorInt, mat, ao)
        val i2 = addVertex(x2, y2, z2, nx, ny, nz, colorInt, mat, ao)
        val i3 = addVertex(x3, y3, z3, nx, ny, nz, colorInt, mat, ao)
        if (!flip) {
            addTriangle(i0, i1, i2)
            addTriangle(i0, i2, i3)
        } else {
            addTriangle(i0, i3, i2)
            addTriangle(i0, i2, i1)
        }
    }

    /**
     * Machined 8-corner chamfered octagonal frustum prism with:
     * - lower bevel skirt
     * - faceted structural vertical belt
     * - upper 45-degree chamfered bevel rim (separate normals for crisp machined highlights)
     * - tilted or flat top/bottom caps
     */
    fun addChamferedPrism(
        cx: Float, cy: Float, cz: Float,
        bHalfX: Float, bHalfY: Float,
        tHalfX: Float, tHalfY: Float,
        height: Float,
        colorInt: Int,
        mat: MechPbrMaterial = MechPbrMaterial.PAINTED_METAL,
        ao: Float = 1.0f,
        chamferFrac: Float = 0.28f,
        bevelZ: Float = -1f,
        topShiftY: Float = 0f,
        topSlopeDzPerY: Float = 0f,
    ) {
        val bx = bHalfX.coerceAtLeast(0.004f)
        val by = bHalfY.coerceAtLeast(0.004f)
        val tx = tHalfX.coerceAtLeast(0.004f)
        val ty = tHalfY.coerceAtLeast(0.004f)
        val h = height.coerceAtLeast(0.006f)

        val minH = minOf(bx, by, tx, ty)
        val bz = (if (bevelZ >= 0f) bevelZ else minOf(h * 0.19f, minH * 0.34f)).coerceIn(0.001f, h * 0.36f)
        val topBevelInset = (bz * 0.88f).coerceAtMost(minH * 0.38f)
        val botBevelInset = (bz * 0.65f).coerceAtMost(minH * 0.30f)

        val zBot = cz - h * 0.5f
        val zLow = zBot + bz * 0.80f
        val zHigh = cz + h * 0.5f - bz
        val zTop = cz + h * 0.5f

        fun makeOctaRing(
            shiftY: Float,
            hx: Float,
            hy: Float,
            zBase: Float,
            slopeScale: Float,
        ): Array<FloatArray> {
            val ch = minOf(hx, hy) * chamferFrac.coerceIn(0.08f, 0.44f)
            val x0 = cx - hx; val x1 = cx - hx + ch; val x2 = cx + hx - ch; val x3 = cx + hx
            val y0 = cy + shiftY - hy; val y1 = cy + shiftY - hy + ch
            val y2 = cy + shiftY + hy - ch; val y3 = cy + shiftY + hy
            // Strictly CCW looking down from +Z
            val coords = arrayOf(
                floatArrayOf(x1, y0),
                floatArrayOf(x2, y0),
                floatArrayOf(x3, y1),
                floatArrayOf(x3, y2),
                floatArrayOf(x2, y3),
                floatArrayOf(x1, y3),
                floatArrayOf(x0, y2),
                floatArrayOf(x0, y1),
            )
            return Array(8) { idx ->
                val px = coords[idx][0]
                val py = coords[idx][1]
                val dyRel = (py - (cy + shiftY))
                floatArrayOf(px, py, zBase + dyRel * topSlopeDzPerY * slopeScale)
            }
        }

        val rA = makeOctaRing(0f, (bx - botBevelInset).coerceAtLeast(0.002f), (by - botBevelInset).coerceAtLeast(0.002f), zBot, 0f)
        val rB = makeOctaRing(0f, bx, by, zLow, 0.12f)
        val rC = makeOctaRing(topShiftY * 0.85f, tx, ty, zHigh, 0.85f)
        val rD = makeOctaRing(topShiftY, (tx - topBevelInset).coerceAtLeast(0.002f), (ty - topBevelInset).coerceAtLeast(0.002f), zTop, 1.0f)

        val avgX = cx
        val avgY = cy + topShiftY * 0.5f

        for (i in 0 until 8) {
            val n = (i + 1) and 7
            val mxB = (rB[i][0] + rB[n][0] + rC[i][0] + rC[n][0]) * 0.25f - avgX
            val myB = (rB[i][1] + rB[n][1] + rC[i][1] + rC[n][1]) * 0.25f - avgY

            // Lower bevel band
            addFlatQuad(
                rA[i][0], rA[i][1], rA[i][2],
                rA[n][0], rA[n][1], rA[n][2],
                rB[n][0], rB[n][1], rB[n][2],
                rB[i][0], rB[i][1], rB[i][2],
                colorInt, mat, ao * 0.88f, mxB, myB, -0.45f,
            )
            // Main structural wall
            addFlatQuad(
                rB[i][0], rB[i][1], rB[i][2],
                rB[n][0], rB[n][1], rB[n][2],
                rC[n][0], rC[n][1], rC[n][2],
                rC[i][0], rC[i][1], rC[i][2],
                colorInt, mat, ao, mxB, myB, 0f,
            )
            // Upper 45-degree chamfer bevel
            addFlatQuad(
                rC[i][0], rC[i][1], rC[i][2],
                rC[n][0], rC[n][1], rC[n][2],
                rD[n][0], rD[n][1], rD[n][2],
                rD[i][0], rD[i][1], rD[i][2],
                colorInt, mat, (ao * 1.04f).coerceAtMost(1.08f), mxB, myB, 0.55f,
            )
        }

        // Top cap (+Z)
        var tCx = 0f; var tCy = 0f; var tCz = 0f
        for (i in 0 until 8) { tCx += rD[i][0]; tCy += rD[i][1]; tCz += rD[i][2] }
        tCx /= 8f; tCy /= 8f; tCz /= 8f
        val topNormZ = 1f
        val topNormY = -topSlopeDzPerY
        val cTopIdx = addVertex(tCx, tCy, tCz, 0f, topNormY, topNormZ, colorInt, mat, ao * 1.02f)
        for (i in 0 until 8) {
            val n = (i + 1) and 7
            val v0 = addVertex(rD[i][0], rD[i][1], rD[i][2], 0f, topNormY, topNormZ, colorInt, mat, ao * 1.02f)
            val v1 = addVertex(rD[n][0], rD[n][1], rD[n][2], 0f, topNormY, topNormZ, colorInt, mat, ao * 1.02f)
            addTriangle(cTopIdx, v0, v1)
        }

        // Bottom cap (-Z)
        var bCx = 0f; var bCy = 0f; var bCz = 0f
        for (i in 0 until 8) { bCx += rA[i][0]; bCy += rA[i][1]; bCz += rA[i][2] }
        bCx /= 8f; bCy /= 8f; bCz /= 8f
        val cBotIdx = addVertex(bCx, bCy, bCz, 0f, 0f, -1f, colorInt, mat, ao * 0.78f)
        for (i in 0 until 8) {
            val n = (i + 1) and 7
            val v0 = addVertex(rA[n][0], rA[n][1], rA[n][2], 0f, 0f, -1f, colorInt, mat, ao * 0.78f)
            val v1 = addVertex(rA[i][0], rA[i][1], rA[i][2], 0f, 0f, -1f, colorInt, mat, ao * 0.78f)
            addTriangle(cBotIdx, v0, v1)
        }
    }

    /**
     * Builds a recessed composite backing channel (`ao = 0.70` groove) topped by a proud
     * chamfered outer armor plate (`ao = 1.05`), giving unmistakable physical armor panel relief.
     */
    fun addSteppedPlate(
        cx: Float, cy: Float, cz: Float,
        halfX: Float, halfY: Float, halfZ: Float,
        plateColor: Int,
        recessColor: Int = palette.chassisDarkColor,
        plateMat: MechPbrMaterial = MechPbrMaterial.PAINTED_METAL,
        depthDirX: Float = 0f,
        depthDirY: Float = 1f,
        depthDirZ: Float = 0f,
        ao: Float = 1.0f,
    ) {
        val dLen = sqrt(depthDirX * depthDirX + depthDirY * depthDirY + depthDirZ * depthDirZ).coerceAtLeast(1e-4f)
        val dx = depthDirX / dLen; val dy = depthDirY / dLen; val dz = depthDirZ / dLen
        val plateThick = when {
            kotlin.math.abs(dy) >= 0.5f -> halfY
            kotlin.math.abs(dx) >= 0.5f -> halfX
            else -> halfZ
        }
        // Recessed composite well slightly wider & deeper behind plate
        addChamferedPrism(
            cx = cx - dx * plateThick * 0.35f,
            cy = cy - dy * plateThick * 0.35f,
            cz = cz - dz * plateThick * 0.35f,
            bHalfX = halfX * 1.08f, bHalfY = halfY * 1.08f,
            tHalfX = halfX * 1.08f, tHalfY = halfY * 1.08f,
            height = halfZ * 2.12f,
            colorInt = recessColor,
            mat = MechPbrMaterial.COMPOSITE_STRUCTURAL,
            ao = ao * 0.72f,
            chamferFrac = 0.22f,
        )
        // Proud outer chamfered armor plate
        addChamferedPrism(
            cx = cx + dx * plateThick * 0.55f,
            cy = cy + dy * plateThick * 0.55f,
            cz = cz + dz * plateThick * 0.55f,
            bHalfX = halfX * 0.94f, bHalfY = halfY * 0.94f,
            tHalfX = halfX * 0.88f, tHalfY = halfY * 0.88f,
            height = halfZ * 1.84f,
            colorInt = plateColor,
            mat = plateMat,
            ao = (ao * 1.05f).coerceAtMost(1.08f),
            chamferFrac = 0.30f,
        )
    }

    /**
     * Smooth cylinder/frustum between arbitrary 3D endpoints `(x0,y0,z0) -> (x1,y1,z1)` with
     * smooth radial surface normals (continuous Gouraud/Phong curve shading) and flat end caps.
     */
    fun addSmoothCylinder(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        r0: Float, r1: Float,
        colorInt: Int,
        mat: MechPbrMaterial = MechPbrMaterial.EXPOSED_STEEL,
        segments: Int = 20,
        ao: Float = 1.0f,
        capStart: Boolean = true,
        capEnd: Boolean = true,
    ) {
        val seg = segments.coerceIn(6, 32)
        val ax = x1 - x0; val ay = y1 - y0; val az = z1 - z0
        val len = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-5f)
        val ux = ax / len; val uy = ay / len; val uz = az / len

        // Robust orthonormal basis (B1, B2) perpendicular to axis U
        var rx = 1f; var ry = 0f; var rz = 0f
        if (kotlin.math.abs(ux) > 0.88f) {
            rx = 0f; ry = 1f; rz = 0f
        }
        var bx = ry * uz - rz * uy
        var by = rz * ux - rx * uz
        var bz = rx * uy - ry * ux
        val bLen = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-5f)
        bx /= bLen; by /= bLen; bz /= bLen

        val cx = uy * bz - uz * by
        val cy = uz * bx - ux * bz
        val cz = ux * by - uy * bx

        val dr = r0 - r1
        val slope = dr / len

        val ring0 = IntArray(seg + 1)
        val ring1 = IntArray(seg + 1)
        for (i in 0..seg) {
            val ang = (i.toFloat() / seg) * (2.0 * PI).toFloat()
            val c = cos(ang)
            val s = sin(ang)
            val radX = bx * c + cx * s
            val radY = by * c + cy * s
            val radZ = bz * c + cz * s
            val nx = radX + ux * slope
            val ny = radY + uy * slope
            val nz = radZ + uz * slope
            ring0[i] = addVertex(x0 + radX * r0, y0 + radY * r0, z0 + radZ * r0, nx, ny, nz, colorInt, mat, ao)
            ring1[i] = addVertex(x1 + radX * r1, y1 + radY * r1, z1 + radZ * r1, nx, ny, nz, colorInt, mat, ao)
        }
        for (i in 0 until seg) {
            addTriangle(ring0[i], ring0[i + 1], ring1[i + 1])
            addTriangle(ring0[i], ring1[i + 1], ring1[i])
        }

        if (capStart && r0 > 0.001f) {
            val cIdx = addVertex(x0, y0, z0, -ux, -uy, -uz, colorInt, mat, ao * 0.88f)
            for (i in 0 until seg) {
                val a0 = (i.toFloat() / seg) * (2.0 * PI).toFloat()
                val a1 = ((i + 1).toFloat() / seg) * (2.0 * PI).toFloat()
                val px0 = x0 + (bx * cos(a0) + cx * sin(a0)) * r0
                val py0 = y0 + (by * cos(a0) + cy * sin(a0)) * r0
                val pz0 = z0 + (bz * cos(a0) + cz * sin(a0)) * r0
                val px1 = x0 + (bx * cos(a1) + cx * sin(a1)) * r0
                val py1 = y0 + (by * cos(a1) + cy * sin(a1)) * r0
                val pz1 = z0 + (bz * cos(a1) + cz * sin(a1)) * r0
                val v0 = addVertex(px1, py1, pz1, -ux, -uy, -uz, colorInt, mat, ao * 0.88f)
                val v1 = addVertex(px0, py0, pz0, -ux, -uy, -uz, colorInt, mat, ao * 0.88f)
                addTriangle(cIdx, v0, v1)
            }
        }

        if (capEnd && r1 > 0.001f) {
            val cIdx = addVertex(x1, y1, z1, ux, uy, uz, colorInt, mat, ao * 1.03f)
            for (i in 0 until seg) {
                val a0 = (i.toFloat() / seg) * (2.0 * PI).toFloat()
                val a1 = ((i + 1).toFloat() / seg) * (2.0 * PI).toFloat()
                val px0 = x1 + (bx * cos(a0) + cx * sin(a0)) * r1
                val py0 = y1 + (by * cos(a0) + cy * sin(a0)) * r1
                val pz0 = z1 + (bz * cos(a0) + cz * sin(a0)) * r1
                val px1 = x1 + (bx * cos(a1) + cx * sin(a1)) * r1
                val py1 = y1 + (by * cos(a1) + cy * sin(a1)) * r1
                val pz1 = z1 + (bz * cos(a1) + cz * sin(a1)) * r1
                val v0 = addVertex(px0, py0, pz0, ux, uy, uz, colorInt, mat, ao * 1.03f)
                val v1 = addVertex(px1, py1, pz1, ux, uy, uz, colorInt, mat, ao * 1.03f)
                addTriangle(cIdx, v0, v1)
            }
        }
    }

    /**
     * Smooth UV-ellipsoid or rounded dome (exact analytical smooth ellipsoid normals).
     * When [phiStartRad] = 0 and [phiEndRad] = PI, builds a full smooth sphere (e.g. shoulder/hip balls);
     * when [phiStartRad] = 0 and [phiEndRad] = PI/2, builds a smooth upper hemisphere dome!
     */
    fun addEllipsoidOrDome(
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        colorInt: Int,
        mat: MechPbrMaterial = MechPbrMaterial.PAINTED_METAL,
        slices: Int = 22,
        stacks: Int = 9,
        phiStartRad: Float = 0f,
        phiEndRad: Float = PI.toFloat(),
        ao: Float = 1.0f,
        capFlatBottom: Boolean = false,
    ) {
        val sl = slices.coerceIn(8, 36)
        val st = stacks.coerceIn(3, 18)
        val invRx = 1f / rx.coerceAtLeast(1e-4f)
        val invRy = 1f / ry.coerceAtLeast(1e-4f)
        val invRz = 1f / rz.coerceAtLeast(1e-4f)

        val grid = Array(st + 1) { IntArray(sl + 1) }
        for (j in 0..st) {
            val vFrac = j.toFloat() / st
            // phi = 0 at +Z pole, PI/2 at equator, PI at -Z pole
            val phi = phiStartRad + (phiEndRad - phiStartRad) * vFrac
            val sinPhi = sin(phi)
            val cosPhi = cos(phi)
            for (i in 0..sl) {
                val theta = (i.toFloat() / sl) * (2.0 * PI).toFloat()
                val cosT = cos(theta)
                val sinT = sin(theta)
                val lx = rx * sinPhi * cosT
                val ly = ry * sinPhi * sinT
                val lz = rz * cosPhi
                val nx = lx * invRx * invRx
                val ny = ly * invRy * invRy
                val nz = lz * invRz * invRz
                grid[j][i] = addVertex(cx + lx, cy + ly, cz + lz, nx, ny, nz, colorInt, mat, ao)
            }
        }
        // CCW around outward normal: j increases downward (pole +Z -> equator -> -Z), theta increases CCW around +Z
        for (j in 0 until st) {
            for (i in 0 until sl) {
                val a = grid[j][i]
                val b = grid[j + 1][i]
                val c = grid[j + 1][i + 1]
                val d = grid[j][i + 1]
                addTriangle(a, b, c)
                addTriangle(a, c, d)
            }
        }

        if (capFlatBottom) {
            val sinBottom = sin(phiEndRad)
            val zBottom = cz + rz * cos(phiEndRad)
            val cIdx = addVertex(cx, cy, zBottom, 0f, 0f, -1f, colorInt, mat, ao * 0.85f)
            for (i in 0 until sl) {
                val a0 = (i.toFloat() / sl) * (2.0 * PI).toFloat()
                val a1 = ((i + 1).toFloat() / sl) * (2.0 * PI).toFloat()
                val v0 = addVertex(
                    cx + rx * sinBottom * cos(a1), cy + ry * sinBottom * sin(a1), zBottom,
                    0f, 0f, -1f, colorInt, mat, ao * 0.85f,
                )
                val v1 = addVertex(
                    cx + rx * sinBottom * cos(a0), cy + ry * sinBottom * sin(a0), zBottom,
                    0f, 0f, -1f, colorInt, mat, ao * 0.85f,
                )
                addTriangle(cIdx, v0, v1)
            }
        }
    }

    /**
     * Articulated corrugated rubber bellows coupling with sculpted crests, recessed dark grooves,
     * and baked groove ambient occlusion.
     */
    fun addCorrugatedBellows(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        radius: Float,
        ribs: Int = 3,
        ao: Float = 0.88f,
        segments: Int = 18,
    ) {
        val ax = x1 - x0; val ay = y1 - y0; val az = z1 - z0
        val len = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-4f)
        val ux = ax / len; val uy = ay / len; val uz = az / len

        var rx = 1f; var ry = 0f; var rz = 0f
        if (kotlin.math.abs(ux) > 0.88f) { rx = 0f; ry = 1f; rz = 0f }
        var bx = ry * uz - rz * uy
        var by = rz * ux - rx * uz
        var bz = rx * uy - ry * ux
        val bLen = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-5f)
        bx /= bLen; by /= bLen; bz /= bLen
        val cx = uy * bz - uz * by
        val cy = uz * bx - ux * bz
        val cz = ux * by - uy * bx

        val rCount = ribs.coerceIn(2, 6)
        val steps = rCount * 2
        val seg = segments.coerceIn(10, 24)
        val rings = Array(steps + 1) { IntArray(seg + 1) }

        for (s in 0..steps) {
            val t = s.toFloat() / steps
            val isCrest = (s and 1) == 1
            val r = radius * if (s == 0 || s == steps) 0.90f else if (isCrest) 1.10f else 0.78f
            val localAo = ao * if (isCrest) 1.00f else 0.62f
            val slope = when {
                s == 0 || s == steps -> 0f
                isCrest -> 0f
                else -> 0f
            }
            val pxC = x0 + ax * t
            val pyC = y0 + ay * t
            val pzC = z0 + az * t
            for (i in 0..seg) {
                val ang = (i.toFloat() / seg) * (2.0 * PI).toFloat()
                val c = cos(ang); val sn = sin(ang)
                val radX = bx * c + cx * sn
                val radY = by * c + cy * sn
                val radZ = bz * c + cz * sn
                rings[s][i] = addVertex(
                    pxC + radX * r, pyC + radY * r, pzC + radZ * r,
                    radX + ux * slope, radY + uy * slope, radZ + uz * slope,
                    palette.chassisDarkColor, MechPbrMaterial.RUBBER_GASKET, localAo,
                )
            }
        }
        for (s in 0 until steps) {
            for (i in 0 until seg) {
                addTriangle(rings[s][i], rings[s][i + 1], rings[s + 1][i + 1])
                addTriangle(rings[s][i], rings[s + 1][i + 1], rings[s + 1][i])
            }
        }
    }

    /**
     * Smooth 3D torus/ring arc around X axis (in YZ plane) or Z axis (in XY plane),
     * used for circular Sentinel halo arcs, chest reactor bezels, and Vanguard roll-cage arches.
     */
    fun addToroidalArc(
        cx: Float, cy: Float, cz: Float,
        majorRadius: Float,
        tubeRadius: Float,
        axisNormalX: Float, axisNormalY: Float, axisNormalZ: Float,
        startDeg: Float,
        sweepDeg: Float,
        colorInt: Int,
        mat: MechPbrMaterial = MechPbrMaterial.EXPOSED_STEEL,
        majorSteps: Int = 20,
        minorSteps: Int = 10,
        ao: Float = 1.0f,
    ) {
        val uLen = sqrt(axisNormalX * axisNormalX + axisNormalY * axisNormalY + axisNormalZ * axisNormalZ).coerceAtLeast(1e-4f)
        val nx = axisNormalX / uLen; val ny = axisNormalY / uLen; val nz = axisNormalZ / uLen
        var rx = 1f; var ry = 0f; var rz = 0f
        if (kotlin.math.abs(nx) > 0.88f) { rx = 0f; ry = 1f; rz = 0f }
        var bx = ry * nz - rz * ny
        var by = rz * nx - rx * nz
        var bz = rx * ny - ry * nx
        val bLen = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-5f)
        bx /= bLen; by /= bLen; bz /= bLen
        val kx = ny * bz - nz * by
        val ky = nz * bx - nx * bz
        val kz = nx * by - ny * bx

        val mSteps = majorSteps.coerceIn(6, 36)
        val nSteps = minorSteps.coerceIn(6, 16)
        val startRad = Math.toRadians(startDeg.toDouble()).toFloat()
        val sweepRad = Math.toRadians(sweepDeg.toDouble()).toFloat()
        val ringVerts = Array(mSteps + 1) { IntArray(nSteps + 1) }

        for (i in 0..mSteps) {
            val u = startRad + sweepRad * (i.toFloat() / mSteps)
            val cu = cos(u); val su = sin(u)
            val radX = bx * cu + kx * su
            val radY = by * cu + ky * su
            val radZ = bz * cu + kz * su
            val ringCenterX = cx + radX * majorRadius
            val ringCenterY = cy + radY * majorRadius
            val ringCenterZ = cz + radZ * majorRadius
            for (j in 0..nSteps) {
                val v = (j.toFloat() / nSteps) * (2.0 * PI).toFloat()
                val cv = cos(v); val sv = sin(v)
                val offX = radX * cv + nx * sv
                val offY = radY * cv + ny * sv
                val offZ = radZ * cv + nz * sv
                ringVerts[i][j] = addVertex(
                    ringCenterX + offX * tubeRadius,
                    ringCenterY + offY * tubeRadius,
                    ringCenterZ + offZ * tubeRadius,
                    offX, offY, offZ,
                    colorInt, mat, ao,
                )
            }
        }
        for (i in 0 until mSteps) {
            for (j in 0 until nSteps) {
                addTriangle(ringVerts[i][j], ringVerts[i + 1][j], ringVerts[i + 1][j + 1])
                addTriangle(ringVerts[i][j], ringVerts[i + 1][j + 1], ringVerts[i][j + 1])
            }
        }
    }
}
