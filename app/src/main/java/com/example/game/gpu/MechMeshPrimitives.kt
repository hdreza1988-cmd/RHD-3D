package com.example.game.gpu

import com.example.game.cosmetic.CosmeticSurfaceMaterial
import kotlin.math.PI
import kotlin.math.abs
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
    PAINTED_METAL(metallic = 0.16f, roughness = 0.54f, emissive = 0.0f),
    EXPOSED_STEEL(metallic = 0.88f, roughness = 0.25f, emissive = 0.0f),
    RUBBER_GASKET(metallic = 0.04f, roughness = 0.84f, emissive = 0.0f),
    COMPOSITE_STRUCTURAL(metallic = 0.44f, roughness = 0.46f, emissive = 0.0f),
    OPTIC_GLASS(metallic = 0.14f, roughness = 0.08f, emissive = 0.04f),
    EMISSIVE_CORE(metallic = 0.05f, roughness = 0.16f, emissive = 1.0f),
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
            CosmeticSurfaceMaterial.PAINTED_INDUSTRIAL -> 0.16f to 0.54f
            CosmeticSurfaceMaterial.MATTE_COMPOSITE -> 0.08f to 0.72f
            CosmeticSurfaceMaterial.BRUSHED_TITANIUM -> 0.84f to 0.21f
            CosmeticSurfaceMaterial.WEATHED_CERAMIC -> 0.14f to 0.58f
            CosmeticSurfaceMaterial.ANODIZED_ALLOY -> 0.76f to 0.19f
            CosmeticSurfaceMaterial.CARBON_FORGED -> 0.22f to 0.44f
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
 * Complete cached 3D GPU mesh bundle for one [MechLoadout] across all 17 bones.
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
 *
 * All industrial armor panels use physically modeled **rounded fillets** (`3–5` bevel segments)
 * with **smooth normals across curved bevel arcs** and **face-weighted normals** keeping large
 * armor planes crisply planar while highlights travel continuously around every machined edge.
 * Genuine panel seams between stepped plates and backing channels retain crisp hard edges and AO.
 */
class BoneMeshBuilder(
    val bone: MechBone,
    private val palette: MechMaterialPalette,
) {
    private var verts = FloatArray(1024 * IndexedBoneMesh.VERTEX_FLOATS)
    private var vCount = 0
    private var inds = ShortArray(2048 * 3)
    private var iCount = 0

    // Optional right-handed local transform scope (supports nested angled armor plates & curved fingers)
    private var hasTransform = false
    private var tM00 = 1f; private var tM01 = 0f; private var tM02 = 0f
    private var tM10 = 0f; private var tM11 = 1f; private var tM12 = 0f
    private var tM20 = 0f; private var tM21 = 0f; private var tM22 = 1f
    private var tX = 0f; private var tY = 0f; private var tZ = 0f

    fun withLocalTransform(
        tx: Float = 0f,
        ty: Float = 0f,
        tz: Float = 0f,
        pitchDeg: Float = 0f,
        rollDeg: Float = 0f,
        yawDeg: Float = 0f,
        block: () -> Unit,
    ) {
        val prevHas = hasTransform
        val p00 = tM00; val p01 = tM01; val p02 = tM02
        val p10 = tM10; val p11 = tM11; val p12 = tM12
        val p20 = tM20; val p21 = tM21; val p22 = tM22
        val ptx = tX; val pty = tY; val ptz = tZ

        val rx = Math.toRadians(pitchDeg.toDouble()).toFloat()
        val ry = Math.toRadians(rollDeg.toDouble()).toFloat()
        val rz = Math.toRadians(yawDeg.toDouble()).toFloat()
        val cx = cos(rx); val sx = sin(rx)
        val cy = cos(ry); val sy = sin(ry)
        val cz = cos(rz); val sz = sin(rz)

        // Rz(yaw) * Rx(pitch) * Ry(roll) (right-handed, det = +1)
        val l00 = cz * cy - sz * sx * sy
        val l01 = -sz * cx
        val l02 = cz * sy + sz * sx * cy
        val l10 = sz * cy + cz * sx * sy
        val l11 = cz * cx
        val l12 = sz * sy - cz * sx * cy
        val l20 = -cx * sy
        val l21 = sx
        val l22 = cx * cy

        if (!prevHas) {
            tM00 = l00; tM01 = l01; tM02 = l02
            tM10 = l10; tM11 = l11; tM12 = l12
            tM20 = l20; tM21 = l21; tM22 = l22
            tX = tx; tY = ty; tZ = tz
        } else {
            tM00 = p00 * l00 + p01 * l10 + p02 * l20
            tM01 = p00 * l01 + p01 * l11 + p02 * l21
            tM02 = p00 * l02 + p01 * l12 + p02 * l22
            tM10 = p10 * l00 + p11 * l10 + p12 * l20
            tM11 = p10 * l01 + p11 * l11 + p12 * l21
            tM12 = p10 * l02 + p11 * l12 + p12 * l22
            tM20 = p20 * l00 + p21 * l10 + p22 * l20
            tM21 = p20 * l01 + p21 * l11 + p22 * l21
            tM22 = p20 * l02 + p21 * l12 + p22 * l22
            tX = p00 * tx + p01 * ty + p02 * tz + ptx
            tY = p10 * tx + p11 * ty + p12 * tz + pty
            tZ = p20 * tx + p21 * ty + p22 * tz + ptz
        }
        hasTransform = true
        try {
            block()
        } finally {
            hasTransform = prevHas
            tM00 = p00; tM01 = p01; tM02 = p02
            tM10 = p10; tM11 = p11; tM12 = p12
            tM20 = p20; tM21 = p21; tM22 = p22
            tX = ptx; tY = pty; tZ = ptz
        }
    }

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
        val vx: Float; val vy: Float; val vz: Float
        val rnx: Float; val rny: Float; val rnz: Float
        if (hasTransform) {
            vx = tM00 * x + tM01 * y + tM02 * z + tX
            vy = tM10 * x + tM11 * y + tM12 * z + tY
            vz = tM20 * x + tM21 * y + tM22 * z + tZ
            rnx = tM00 * nx + tM01 * ny + tM02 * nz
            rny = tM10 * nx + tM11 * ny + tM12 * nz
            rnz = tM20 * nx + tM21 * ny + tM22 * nz
        } else {
            vx = x; vy = y; vz = z
            rnx = nx; rny = ny; rnz = nz
        }
        val nLen = sqrt(rnx * rnx + rny * rny + rnz * rnz).coerceAtLeast(1e-5f)
        val (met, rough) = palette.resolvePaintParams(mat)
        val off = vCount * IndexedBoneMesh.VERTEX_FLOATS
        verts[off] = vx
        verts[off + 1] = vy
        verts[off + 2] = vz
        verts[off + 3] = rnx / nLen
        verts[off + 4] = rny / nLen
        verts[off + 5] = rnz / nLen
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
     * Machined rounded-bevel industrial armor slab/frustum with:
     * - 4 rounded vertical corner fillets (`cornerSegs` smooth arc segments each -> flat side planes preserved!)
     * - Top & bottom rounded quarter-circle bevel rims (`bevelSegs` segments each, scaled proportionally to part thickness)
     * - **Face-weighted normals**: straight walls and caps remain crisp & planar (zero ballooning),
     *   while curved corners and bevel rims interpolate smoothly so specular highlights glide continuously.
     *
     * Keeps the historical [addChamferedPrism] name/defaults so all 5 equipment slots, variants,
     * cosmetics, and 30 weapons inherit machined rounded bevels consistently.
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
        bevelSegs: Int = 3,
        cornerSegs: Int = 3,
    ) {
        val bx = bHalfX.coerceAtLeast(0.004f)
        val by = bHalfY.coerceAtLeast(0.004f)
        val tx = tHalfX.coerceAtLeast(0.004f)
        val ty = tHalfY.coerceAtLeast(0.004f)
        val h = height.coerceAtLeast(0.006f)

        val minH = minOf(bx, by, tx, ty)
        val maxH = maxOf(bx, by, tx, ty)
        val thickness = minOf(h, minH * 2f)

        // Physically proportional bevel radius: tight micro-bevel on thin fins/bars,
        // substantial machined edge on chunky armor housings — never toy-like over-rounding.
        val autoBevel = minOf(
            thickness * 0.22f,
            maxH * 0.14f,
            h * 0.26f,
        )
        val bevelR = (if (bevelZ >= 0f) bevelZ else autoBevel)
            .coerceIn(0.0012f, minOf(h * 0.34f, minH * 0.38f))

        // Corner fillet radius scaled smoothly by part footprint and chamferFrac
        val cornerFrac = chamferFrac.coerceIn(0.10f, 0.38f)
        val cSeg = cornerSegs.coerceIn(2, 5)
        val bSeg = bevelSegs.coerceIn(2, 5)

        val zBot = cz - h * 0.5f
        val zTop = cz + h * 0.5f
        val zWallBot = zBot + bevelR
        val zWallTop = zTop - bevelR
        val wallH = (zWallTop - zWallBot).coerceAtLeast(0.0008f)

        // Corner count: 4 corners * (cSeg + 1) vertices -> duplicated endpoint normals on flat walls
        // ensure large industrial planes keep pure crisp planar normals while corners are silky smooth!
        val perimCount = 4 * (cSeg + 1)
        val unitCornerNx = FloatArray(perimCount)
        val unitCornerNy = FloatArray(perimCount)
        val cornerSignX = IntArray(perimCount)
        val cornerSignY = IntArray(perimCount)

        run {
            val halfPi = (PI * 0.5).toFloat()
            val startAngles = floatArrayOf(-halfPi, 0f, halfPi, PI.toFloat())
            val sx = intArrayOf(1, 1, -1, -1)
            val sy = intArrayOf(-1, 1, 1, -1)
            var idx = 0
            for (c in 0 until 4) {
                val a0 = startAngles[c]
                for (k in 0..cSeg) {
                    val ang = a0 + halfPi * (k.toFloat() / cSeg)
                    // Snap exact endpoints to pure axis normals for zero normal bleed onto flat faces
                    val nx: Float
                    val ny: Float
                    when {
                        c == 0 && k == 0 -> { nx = 0f; ny = -1f }
                        c == 0 && k == cSeg -> { nx = 1f; ny = 0f }
                        c == 1 && k == 0 -> { nx = 1f; ny = 0f }
                        c == 1 && k == cSeg -> { nx = 0f; ny = 1f }
                        c == 2 && k == 0 -> { nx = 0f; ny = 1f }
                        c == 2 && k == cSeg -> { nx = -1f; ny = 0f }
                        c == 3 && k == 0 -> { nx = -1f; ny = 0f }
                        c == 3 && k == cSeg -> { nx = 0f; ny = -1f }
                        else -> { nx = cos(ang); ny = sin(ang) }
                    }
                    unitCornerNx[idx] = nx
                    unitCornerNy[idx] = ny
                    cornerSignX[idx] = sx[c]
                    cornerSignY[idx] = sy[c]
                    idx++
                }
            }
        }

        // Precompute normalized top cap normal for sloped surfaces
        val rawTopNy = -topSlopeDzPerY
        val rawTopNz = 1f
        val topNLen = sqrt(rawTopNy * rawTopNy + rawTopNz * rawTopNz).coerceAtLeast(1e-5f)
        val topCapNy = rawTopNy / topNLen
        val topCapNz = rawTopNz / topNLen

        // Gentle taper slope tilt so wall normals blend continuously into bevel arcs on frustums
        val taperX = (bx - tx) / h
        val taperY = (by - ty) / h

        // Build vertical profile rings:
        //   Bottom rounded bevel: bSeg + 1 rings (phi = -PI/2 -> 0)
        //   Top rounded bevel:    bSeg + 1 rings (phi = 0 -> +PI/2)
        // Total rings = 2 * (bSeg + 1); ring index bSeg -> bSeg+1 forms the crisp planar main wall.
        val ringCount = 2 * (bSeg + 1)
        val ringVerts = Array(ringCount) { IntArray(perimCount) }
        val botInsetArr = FloatArray(ringCount)
        val botCornerR = minOf(bx, by) * cornerFrac
        val topCornerR = minOf(tx, ty) * cornerFrac

        for (r in 0 until ringCount) {
            val isTop = r > bSeg
            val phi = if (!isTop) {
                val u = r.toFloat() / bSeg // 0 -> 1
                -(PI * 0.5).toFloat() * (1f - u) // -PI/2 -> 0
            } else {
                val u = (r - (bSeg + 1)).toFloat() / bSeg // 0 -> 1
                (PI * 0.5).toFloat() * u // 0 -> +PI/2
            }
            val cosPhi = cos(phi)
            val sinPhi = sin(phi)

            // Offset inward from outer wall plane by rounded bevel profile: inset = bevelR * (1 - cosPhi)
            val inset = (bevelR * (1f - cosPhi)).coerceAtMost(minH * 0.42f)
            botInsetArr[r] = inset

            val zRingBase = if (!isTop) {
                zWallBot + sinPhi * bevelR
            } else {
                zWallTop + sinPhi * bevelR
            }

            // Linear height fraction along full prism for smooth frustum taper & shiftY
            val tH = ((zRingBase - zBot) / h).coerceIn(0f, 1f)
            val hx = (bx + (tx - bx) * tH - inset).coerceAtLeast(0.0018f)
            val hy = (by + (ty - by) * tH - inset).coerceAtLeast(0.0018f)
            val shiftY = topShiftY * tH
            val slopeScale = tH
            // Keep corner fillet radius >= micro-floor while shrinking organically by bevel inset
            val chBase = botCornerR + (topCornerR - botCornerR) * tH
            val ch = (chBase - inset * 0.65f).coerceIn(0.0012f, minOf(hx, hy) * 0.65f)

            // Subtle physical AO shading: undersides slightly recessed, upper bevel softly catching light
            val localAo = when {
                !isTop -> ao * (0.82f + 0.17f * cosPhi)
                r == bSeg + 1 -> ao
                else -> (ao * (1.0f + 0.032f * sinPhi)).coerceAtMost(1.07f)
            }

            for (i in 0 until perimCount) {
                val ux = unitCornerNx[i]
                val uy = unitCornerNy[i]
                val sx = cornerSignX[i].toFloat()
                val sy = cornerSignY[i].toFloat()

                val centerX = cx + sx * (hx - ch)
                val centerY = cy + shiftY + sy * (hy - ch)
                val px = centerX + ux * ch
                val py = centerY + uy * ch
                val dyRel = py - (cy + shiftY)
                val pz = zRingBase + dyRel * topSlopeDzPerY * slopeScale

                // Compute smooth outward bevel normal blended cleanly with wall taper & cap tilt
                val wTiltZ = (abs(ux) * taperX + abs(uy) * taperY) * 0.72f
                val wNormX = ux
                val wNormY = uy
                val wNormZ = wTiltZ
                val wLen = sqrt(wNormX * wNormX + wNormY * wNormY + wNormZ * wNormZ).coerceAtLeast(1e-5f)
                val wnx = wNormX / wLen
                val wny = wNormY / wLen
                val wnz = wNormZ / wLen

                val nx: Float
                val ny: Float
                val nz: Float
                if (isTop) {
                    // Weighted blend toward flat cap at top edge and pure wall at bottom of top bevel
                    val capBlend = if (r == ringCount - 1) 1.0f else sinPhi
                    val wallBlend = if (r == bSeg + 1) 1.0f else cosPhi
                    nx = wnx * wallBlend
                    ny = wny * wallBlend + topCapNy * capBlend
                    nz = wnz * wallBlend + topCapNz * capBlend
                } else {
                    val botBlend = if (r == 0) 1.0f else -sinPhi
                    val wallBlend = if (r == bSeg) 1.0f else cosPhi
                    nx = wnx * wallBlend
                    ny = wny * wallBlend
                    nz = wnz * wallBlend - botBlend
                }

                ringVerts[r][i] = addVertex(px, py, pz, nx, ny, nz, colorInt, mat, localAo)
            }
        }

        // Stitch side wall + bottom bevel + top bevel quads strictly CCW outward
        for (r in 0 until ringCount - 1) {
            val row0 = ringVerts[r]
            val row1 = ringVerts[r + 1]
            for (i in 0 until perimCount) {
                val n = (i + 1) % perimCount
                addTriangle(row0[i], row0[n], row1[n])
                addTriangle(row0[i], row1[n], row1[i])
            }
        }

        // Flat top cap (+Z) using pure cap normal for crisp planar reflections on top faces
        val topRing = ringVerts[ringCount - 1]
        val topRingInset = botInsetArr[ringCount - 1]
        val topHx = (tx - topRingInset).coerceAtLeast(0.0018f)
        val topHy = (ty - topRingInset).coerceAtLeast(0.0018f)
        val topCh = (topCornerR - topRingInset * 0.65f).coerceIn(0.0012f, minOf(topHx, topHy) * 0.65f)
        val topCy = cy + topShiftY
        val cTopIdx = addVertex(cx, topCy, zTop, 0f, topCapNy, topCapNz, colorInt, mat, (ao * 1.02f).coerceAtMost(1.07f))
        val topCapLoop = IntArray(perimCount)
        for (i in 0 until perimCount) {
            val sx = cornerSignX[i].toFloat()
            val sy = cornerSignY[i].toFloat()
            val px = cx + sx * (topHx - topCh) + unitCornerNx[i] * topCh
            val py = topCy + sy * (topHy - topCh) + unitCornerNy[i] * topCh
            val pz = zTop + (py - topCy) * topSlopeDzPerY
            topCapLoop[i] = addVertex(px, py, pz, 0f, topCapNy, topCapNz, colorInt, mat, (ao * 1.02f).coerceAtMost(1.07f))
        }
        for (i in 0 until perimCount) {
            val n = (i + 1) % perimCount
            addTriangle(cTopIdx, topCapLoop[i], topCapLoop[n])
        }
        @Suppress("UNUSED_VARIABLE") val _topRef = topRing

        // Flat bottom cap (-Z) using pure downward normal
        val botRingInset = botInsetArr[0]
        val botHx = (bx - botRingInset).coerceAtLeast(0.0018f)
        val botHy = (by - botRingInset).coerceAtLeast(0.0018f)
        val botCh = (botCornerR - botRingInset * 0.65f).coerceIn(0.0012f, minOf(botHx, botHy) * 0.65f)
        val cBotIdx = addVertex(cx, cy, zBot, 0f, 0f, -1f, colorInt, mat, ao * 0.78f)
        val botCapLoop = IntArray(perimCount)
        for (i in 0 until perimCount) {
            val sx = cornerSignX[i].toFloat()
            val sy = cornerSignY[i].toFloat()
            val px = cx + sx * (botHx - botCh) + unitCornerNx[i] * botCh
            val py = cy + sy * (botHy - botCh) + unitCornerNy[i] * botCh
            botCapLoop[i] = addVertex(px, py, zBot, 0f, 0f, -1f, colorInt, mat, ao * 0.78f)
        }
        for (i in 0 until perimCount) {
            val n = (i + 1) % perimCount
            addTriangle(cBotIdx, botCapLoop[n], botCapLoop[i])
        }
    }

    /**
     * Builds a recessed composite backing channel (`ao = 0.70` groove) topped by a proud
     * rounded-bevel outer armor plate (`ao = 1.04`), preserving crisp hard seam separation
     * between backing frame and raised armor while rolling specular light across each bevel.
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
        bevelSegs: Int = 3,
        cornerSegs: Int = 3,
    ) {
        val dLen = sqrt(depthDirX * depthDirX + depthDirY * depthDirY + depthDirZ * depthDirZ).coerceAtLeast(1e-4f)
        val dx = depthDirX / dLen; val dy = depthDirY / dLen; val dz = depthDirZ / dLen
        val plateThick = when {
            abs(dy) >= 0.5f -> halfY
            abs(dx) >= 0.5f -> halfX
            else -> halfZ
        }
        // Recessed composite well slightly wider & deeper behind plate (tight machined seam gap)
        addChamferedPrism(
            cx = cx - dx * plateThick * 0.34f,
            cy = cy - dy * plateThick * 0.34f,
            cz = cz - dz * plateThick * 0.34f,
            bHalfX = halfX * 1.06f, bHalfY = halfY * 1.06f,
            tHalfX = halfX * 1.06f, tHalfY = halfY * 1.06f,
            height = halfZ * 2.10f,
            colorInt = recessColor,
            mat = MechPbrMaterial.COMPOSITE_STRUCTURAL,
            ao = ao * 0.70f,
            chamferFrac = 0.22f,
            bevelSegs = 2,
            cornerSegs = 2,
        )
        // Proud outer rounded-bevel armor plate
        addChamferedPrism(
            cx = cx + dx * plateThick * 0.52f,
            cy = cy + dy * plateThick * 0.52f,
            cz = cz + dz * plateThick * 0.52f,
            bHalfX = halfX * 0.94f, bHalfY = halfY * 0.94f,
            tHalfX = halfX * 0.89f, tHalfY = halfY * 0.89f,
            height = halfZ * 1.84f,
            colorInt = plateColor,
            mat = plateMat,
            ao = (ao * 1.04f).coerceAtMost(1.07f),
            chamferFrac = 0.26f,
            bevelSegs = bevelSegs,
            cornerSegs = cornerSegs,
        )
    }

    /**
     * Smooth cylinder/frustum between arbitrary 3D endpoints `(x0,y0,z0) -> (x1,y1,z1)` with
     * smooth radial surface normals AND optional **rounded machined lip bevels** at capped ends
     * so drums, hinge pins, gun barrels, and thruster stacks never have harsh 90° silhouettes.
     */
    fun addSmoothCylinder(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        r0: Float, r1: Float,
        colorInt: Int,
        mat: MechPbrMaterial = MechPbrMaterial.EXPOSED_STEEL,
        segments: Int = 22,
        ao: Float = 1.0f,
        capStart: Boolean = true,
        capEnd: Boolean = true,
        bevelEnds: Boolean = true,
        endBevelSegs: Int = 2,
    ) {
        val seg = segments.coerceIn(10, 36)
        val ax = x1 - x0; val ay = y1 - y0; val az = z1 - z0
        val len = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-5f)
        val ux = ax / len; val uy = ay / len; val uz = az / len

        // Robust orthonormal basis (B1, B2) perpendicular to axis U
        var rx = 1f; var ry = 0f; var rz = 0f
        if (abs(ux) > 0.88f) {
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

        val lip0 = if (bevelEnds && capStart && r0 > 0.004f) {
            minOf(r0 * 0.16f, len * 0.18f)
        } else 0f
        val lip1 = if (bevelEnds && capEnd && r1 > 0.004f) {
            minOf(r1 * 0.16f, len * 0.18f)
        } else 0f

        val eSeg = endBevelSegs.coerceIn(1, 3)

        // Build profile stations: (tAlong, radius, normalRadScale, normalAxialScale, aoMult)
        val stations = ArrayList<FloatArray>()
        if (lip0 > 0f) {
            for (k in 0..eSeg) {
                val phi = -(PI * 0.5).toFloat() * (1f - k.toFloat() / eSeg) // -PI/2 -> 0
                val cp = cos(phi)
                val sp = sin(phi)
                val dist = lip0 * (1f + sp)
                val rad = (r0 - lip0 * (1f - cp)).coerceAtLeast(0.0005f)
                stations.add(floatArrayOf(dist / len, rad, cp, sp, 0.88f + 0.12f * cp))
            }
        } else {
            stations.add(floatArrayOf(0f, r0, 1f, slope, 1f))
        }

        if (lip1 > 0f) {
            for (k in 0..eSeg) {
                val phi = (PI * 0.5).toFloat() * (k.toFloat() / eSeg) // 0 -> +PI/2
                val cp = cos(phi)
                val sp = sin(phi)
                val dist = len - lip1 * (1f - sp)
                val rad = (r1 - lip1 * (1f - cp)).coerceAtLeast(0.0005f)
                stations.add(floatArrayOf(dist / len, rad, cp, sp, 1f + 0.025f * sp))
            }
        } else {
            stations.add(floatArrayOf(1f, r1, 1f, slope, 1f))
        }

        val rings = Array(stations.size) { IntArray(seg + 1) }
        for (sIdx in stations.indices) {
            val st = stations[sIdx]
            val t = st[0]
            val rad = st[1]
            val nRadW = st[2]
            val nAxW = st[3]
            val localAo = (ao * st[4]).coerceAtMost(1.06f)
            val pxC = x0 + ax * t
            val pyC = y0 + ay * t
            val pzC = z0 + az * t

            for (i in 0..seg) {
                val ang = (i.toFloat() / seg) * (2.0 * PI).toFloat()
                val c = cos(ang)
                val s = sin(ang)
                val radX = bx * c + cx * s
                val radY = by * c + cy * s
                val radZ = bz * c + cz * s
                val nx = radX * nRadW + ux * nAxW
                val ny = radY * nRadW + uy * nAxW
                val nz = radZ * nRadW + uz * nAxW
                rings[sIdx][i] = addVertex(
                    pxC + radX * rad, pyC + radY * rad, pzC + radZ * rad,
                    nx, ny, nz, colorInt, mat, localAo,
                )
            }
        }

        for (sIdx in 0 until stations.size - 1) {
            for (i in 0 until seg) {
                addTriangle(rings[sIdx][i], rings[sIdx][i + 1], rings[sIdx + 1][i + 1])
                addTriangle(rings[sIdx][i], rings[sIdx + 1][i + 1], rings[sIdx + 1][i])
            }
        }

        if (capStart && r0 > 0.001f) {
            val capR = (r0 - lip0).coerceAtLeast(0.0005f)
            val cIdx = addVertex(x0, y0, z0, -ux, -uy, -uz, colorInt, mat, ao * 0.88f)
            for (i in 0 until seg) {
                val a0 = (i.toFloat() / seg) * (2.0 * PI).toFloat()
                val a1 = ((i + 1).toFloat() / seg) * (2.0 * PI).toFloat()
                val px0 = x0 + (bx * cos(a0) + cx * sin(a0)) * capR
                val py0 = y0 + (by * cos(a0) + cy * sin(a0)) * capR
                val pz0 = z0 + (bz * cos(a0) + cz * sin(a0)) * capR
                val px1 = x0 + (bx * cos(a1) + cx * sin(a1)) * capR
                val py1 = y0 + (by * cos(a1) + cy * sin(a1)) * capR
                val pz1 = z0 + (bz * cos(a1) + cz * sin(a1)) * capR
                val v0 = addVertex(px1, py1, pz1, -ux, -uy, -uz, colorInt, mat, ao * 0.88f)
                val v1 = addVertex(px0, py0, pz0, -ux, -uy, -uz, colorInt, mat, ao * 0.88f)
                addTriangle(cIdx, v0, v1)
            }
        }

        if (capEnd && r1 > 0.001f) {
            val capR = (r1 - lip1).coerceAtLeast(0.0005f)
            val cIdx = addVertex(x1, y1, z1, ux, uy, uz, colorInt, mat, ao * 1.02f)
            for (i in 0 until seg) {
                val a0 = (i.toFloat() / seg) * (2.0 * PI).toFloat()
                val a1 = ((i + 1).toFloat() / seg) * (2.0 * PI).toFloat()
                val px0 = x1 + (bx * cos(a0) + cx * sin(a0)) * capR
                val py0 = y1 + (by * cos(a0) + cy * sin(a0)) * capR
                val pz0 = z1 + (bz * cos(a0) + cz * sin(a0)) * capR
                val px1 = x1 + (bx * cos(a1) + cx * sin(a1)) * capR
                val py1 = y1 + (by * cos(a1) + cy * sin(a1)) * capR
                val pz1 = z1 + (bz * cos(a1) + cz * sin(a1)) * capR
                val v0 = addVertex(px0, py0, pz0, ux, uy, uz, colorInt, mat, ao * 1.02f)
                val v1 = addVertex(px1, py1, pz1, ux, uy, uz, colorInt, mat, ao * 1.02f)
                addTriangle(cIdx, v0, v1)
            }
        }
    }

    /**
     * Smooth UV-ellipsoid or rounded dome (exact analytical smooth ellipsoid normals).
     */
    fun addEllipsoidOrDome(
        cx: Float, cy: Float, cz: Float,
        rx: Float, ry: Float, rz: Float,
        colorInt: Int,
        mat: MechPbrMaterial = MechPbrMaterial.PAINTED_METAL,
        slices: Int = 24,
        stacks: Int = 10,
        phiStartRad: Float = 0f,
        phiEndRad: Float = PI.toFloat(),
        ao: Float = 1.0f,
        capFlatBottom: Boolean = false,
    ) {
        val sl = slices.coerceIn(10, 36)
        val st = stacks.coerceIn(4, 18)
        val invRx = 1f / rx.coerceAtLeast(1e-4f)
        val invRy = 1f / ry.coerceAtLeast(1e-4f)
        val invRz = 1f / rz.coerceAtLeast(1e-4f)

        val grid = Array(st + 1) { IntArray(sl + 1) }
        for (j in 0..st) {
            val vFrac = j.toFloat() / st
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
     * Articulated corrugated rubber bellows coupling with **rounded sinusoidal ribs**,
     * analytical surface derivative normals, and recessed dark groove ambient occlusion.
     */
    fun addCorrugatedBellows(
        x0: Float, y0: Float, z0: Float,
        x1: Float, y1: Float, z1: Float,
        radius: Float,
        ribs: Int = 3,
        ao: Float = 0.88f,
        segments: Int = 20,
    ) {
        val ax = x1 - x0; val ay = y1 - y0; val az = z1 - z0
        val len = sqrt(ax * ax + ay * ay + az * az).coerceAtLeast(1e-4f)
        val ux = ax / len; val uy = ay / len; val uz = az / len

        var rx = 1f; var ry = 0f; var rz = 0f
        if (abs(ux) > 0.88f) { rx = 0f; ry = 1f; rz = 0f }
        var bx = ry * uz - rz * uy
        var by = rz * ux - rx * uz
        var bz = rx * uy - ry * ux
        val bLen = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-5f)
        bx /= bLen; by /= bLen; bz /= bLen
        val cx = uy * bz - uz * by
        val cy = uz * bx - ux * bz
        val cz = ux * by - uy * bx

        val rCount = ribs.coerceIn(2, 6)
        val steps = rCount * 4
        val seg = segments.coerceIn(14, 28)
        val rings = Array(steps + 1) { IntArray(seg + 1) }

        val amp = 0.16f
        val freq = (2.0 * PI * rCount).toFloat()

        for (s in 0..steps) {
            val t = s.toFloat() / steps
            val phase = t * freq
            // Smooth sinusoidal ridge profile: valleys at 0, 2*PI; crests at PI
            val wave = (1f - cos(phase)) * 0.5f // 0 -> 1 -> 0
            val r = radius * (0.86f + wave * (amp * 2f))
            // Analytical slope dr/dz along axis U -> true curved normal tilt!
            val drDt = radius * amp * freq * sin(phase)
            val slope = -(drDt / len).coerceIn(-0.95f, 0.95f)
            val localAo = ao * (0.64f + 0.36f * wave)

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
     * Smooth 3D torus/ring arc with watertight end caps when open (`sweepDeg < 360`).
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
        majorSteps: Int = 24,
        minorSteps: Int = 12,
        ao: Float = 1.0f,
    ) {
        val uLen = sqrt(axisNormalX * axisNormalX + axisNormalY * axisNormalY + axisNormalZ * axisNormalZ).coerceAtLeast(1e-4f)
        val nx = axisNormalX / uLen; val ny = axisNormalY / uLen; val nz = axisNormalZ / uLen
        var rx = 1f; var ry = 0f; var rz = 0f
        if (abs(nx) > 0.88f) { rx = 0f; ry = 1f; rz = 0f }
        var bx = ry * nz - rz * ny
        var by = rz * nx - rx * nz
        var bz = rx * ny - ry * nx
        val bLen = sqrt(bx * bx + by * by + bz * bz).coerceAtLeast(1e-5f)
        bx /= bLen; by /= bLen; bz /= bLen
        val kx = ny * bz - nz * by
        val ky = nz * bx - nx * bz
        val kz = nx * by - ny * bx

        val mSteps = majorSteps.coerceIn(10, 40)
        val nSteps = minorSteps.coerceIn(8, 18)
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

        // Watertight rounded end caps on open torus arcs
        if (abs(sweepDeg) < 359.5f) {
            for (endIdx in intArrayOf(0, mSteps)) {
                val u = startRad + sweepRad * (endIdx.toFloat() / mSteps)
                val cu = cos(u); val su = sin(u)
                val radX = bx * cu + kx * su
                val radY = by * cu + ky * su
                val radZ = bz * cu + kz * su
                val sign = if (endIdx == 0) -1f else 1f
                // Tangent direction along major sweep
                val tx = (-bx * su + kx * cu) * sign
                val ty = (-by * su + ky * cu) * sign
                val tz = (-bz * su + kz * cu) * sign
                val ringCenterX = cx + radX * majorRadius
                val ringCenterY = cy + radY * majorRadius
                val ringCenterZ = cz + radZ * majorRadius
                val cIdx = addVertex(ringCenterX, ringCenterY, ringCenterZ, tx, ty, tz, colorInt, mat, ao * 0.92f)
                for (j in 0 until nSteps) {
                    val v0 = (j.toFloat() / nSteps) * (2.0 * PI).toFloat()
                    val v1 = ((j + 1).toFloat() / nSteps) * (2.0 * PI).toFloat()
                    val p0x = ringCenterX + (radX * cos(v0) + nx * sin(v0)) * tubeRadius
                    val p0y = ringCenterY + (radY * cos(v0) + ny * sin(v0)) * tubeRadius
                    val p0z = ringCenterZ + (radZ * cos(v0) + nz * sin(v0)) * tubeRadius
                    val p1x = ringCenterX + (radX * cos(v1) + nx * sin(v1)) * tubeRadius
                    val p1y = ringCenterY + (radY * cos(v1) + ny * sin(v1)) * tubeRadius
                    val p1z = ringCenterZ + (radZ * cos(v1) + nz * sin(v1)) * tubeRadius
                    val i0 = addVertex(p0x, p0y, p0z, tx, ty, tz, colorInt, mat, ao * 0.92f)
                    val i1 = addVertex(p1x, p1y, p1z, tx, ty, tz, colorInt, mat, ao * 0.92f)
                    if (endIdx == 0) {
                        addTriangle(cIdx, i0, i1)
                    } else {
                        addTriangle(cIdx, i1, i0)
                    }
                }
            }
        }
    }
}
