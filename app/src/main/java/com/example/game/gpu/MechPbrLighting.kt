package com.example.game.gpu

import android.graphics.Bitmap
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sqrt

/**
 * Exact 1:1 Kotlin reference implementation of [MechShaders.FRAGMENT_SHADER] plus a
 * perspective-correct (`1/w`) Z-buffer triangle rasterizer consuming the exact same
 * [MechMeshBundle] VBOs and [MechKinematics] matrices.
 *
 * Enables deterministic offline/CI verification of geometry, smooth normals,
 * depth sorting, and PBR shading even in environments without a hardware EGL driver.
 */
object MechPbrLighting {

    fun shadeFragment(
        nx: Float, ny: Float, nz: Float,
        vx: Float, vy: Float, vz: Float,
        lx: Float, ly: Float, lz: Float,
        cr: Float, cg: Float, cb: Float,
        metallicIn: Float,
        roughnessIn: Float,
        aoIn: Float,
        emissiveIn: Float,
        tintR: Float, tintG: Float, tintB: Float,
        nightFactor: Float,
    ): Int {
        val nLen = sqrt(nx * nx + ny * ny + nz * nz).coerceAtLeast(1e-5f)
        val nnx = nx / nLen; val nny = ny / nLen; val nnz = nz / nLen

        val vLen = sqrt(vx * vx + vy * vy + vz * vz).coerceAtLeast(1e-5f)
        val nvx = vx / vLen; val nvy = vy / vLen; val nvz = vz / vLen

        val lLen = sqrt(lx * lx + ly * ly + lz * lz).coerceAtLeast(1e-5f)
        val nlx = lx / lLen; val nly = ly / lLen; val nlz = lz / lLen

        val hxRaw = nlx + nvx; val hyRaw = nly + nvy; val hzRaw = nlz + nvz
        val hLen = sqrt(hxRaw * hxRaw + hyRaw * hyRaw + hzRaw * hzRaw).coerceAtLeast(1e-5f)
        val nhx = hxRaw / hLen; val nhy = hyRaw / hLen; val nhz = hzRaw / hLen

        val ar = cr.coerceIn(0f, 1f).pow(2.2f)
        val ag = cg.coerceIn(0f, 1f).pow(2.2f)
        val ab = cb.coerceIn(0f, 1f).pow(2.2f)

        val metallic = metallicIn.coerceIn(0f, 1f)
        val roughness = roughnessIn.coerceIn(0.06f, 0.96f)
        val ao = aoIn.coerceIn(0.35f, 1.15f)
        val emissive = emissiveIn.coerceIn(0f, 1f)

        val nDotL = max(nnx * nlx + nny * nly + nnz * nlz, 0f)
        val nDotV = max(nnx * nvx + nny * nvy + nnz * nvz, 0.02f)
        val nDotH = max(nnx * nhx + nny * nhy + nnz * nhz, 0f)
        val hDotV = max(nhx * nvx + nhy * nvy + nhz * nvz, 0f)

        val alpha = roughness * roughness
        val a2 = alpha * alpha
        val denom = (nDotH * nDotH) * (a2 - 1f) + 1f
        val d = a2 / max(3.14159265f * denom * denom, 0.002f)

        val f0R = 0.04f + (ar - 0.04f) * metallic
        val f0G = 0.04f + (ag - 0.04f) * metallic
        val f0B = 0.04f + (ab - 0.04f) * metallic
        val fPow = (1f - hDotV).coerceIn(0f, 1f).pow(5f)
        val fR = f0R + (1f - f0R) * fPow
        val fG = f0G + (1f - f0G) * fPow
        val fB = f0B + (1f - f0B) * fPow

        val rp1 = roughness + 1f
        val k = rp1 * rp1 * 0.125f
        val gL = nDotL / (nDotL * (1f - k) + k)
        val gV = nDotV / (nDotV * (1f - k) + k)
        val g = gL * gV
        val specDen = max(4f * nDotL * nDotV, 0.08f)
        val specWeight = 0.32f + (0.95f - 0.32f) * metallic

        val specR = min((d * g * fR) / specDen, 1.45f) * specWeight
        val specG = min((d * g * fG) / specDen, 1.45f) * specWeight
        val specB = min((d * g * fB) / specDen, 1.45f) * specWeight

        val kDr = (1f - fR) * (1f - metallic)
        val kDg = (1f - fG) * (1f - metallic)
        val kDb = (1f - fB) * (1f - metallic)

        val tr = tintR.coerceIn(0f, 1f).pow(2.2f)
        val tg = tintG.coerceIn(0f, 1f).pow(2.2f)
        val tb = tintB.coerceIn(0f, 1f).pow(2.2f)
        val sunStrength = 2.35f + (0.95f - 2.35f) * nightFactor
        val sunNdl = nDotL * sunStrength

        val dirR = (kDr * ar + specR) * tr * sunNdl
        val dirG = (kDg * ag + specG) * tg * sunNdl
        val dirB = (kDb * ab + specB) * tb * sunNdl

        val upFrac = (nnz * 0.5f + 0.5f).coerceIn(0f, 1f)
        val skyR = 0.18f + (0.08f - 0.18f) * nightFactor
        val skyG = 0.25f + (0.13f - 0.25f) * nightFactor
        val skyB = 0.36f + (0.26f - 0.36f) * nightFactor
        val gndR = 0.32f + (0.06f - 0.32f) * nightFactor
        val gndG = 0.24f + (0.08f - 0.24f) * nightFactor
        val gndB = 0.16f + (0.14f - 0.16f) * nightFactor
        val hemiR = gndR + (skyR - gndR) * upFrac
        val hemiG = gndG + (skyG - gndG) * upFrac
        val hemiB = gndB + (skyB - gndB) * upFrac

        val diffAlbScale = 0.88f + (0.42f - 0.88f) * metallic
        val ambScale = ao * (0.76f + (0.94f - 0.76f) * nightFactor)
        val ambR = (ar * diffAlbScale + f0R * 0.32f) * hemiR * ambScale
        val ambG = (ag * diffAlbScale + f0G * 0.32f) * hemiG * ambScale
        val ambB = (ab * diffAlbScale + f0B * 0.32f) * hemiB * ambScale

        val fresnel = (1f - nDotV).coerceIn(0f, 1f).pow(3.6f)
        val dayRimR = tr * 0.45f + 0.22f
        val dayRimG = tg * 0.45f + 0.27f
        val dayRimB = tb * 0.45f + 0.34f
        val rimScale = fresnel * (0.14f + (0.34f - 0.14f) * metallic) * (0.45f + 0.55f * upFrac)
        val rimR = (dayRimR + (0.34f - dayRimR) * nightFactor) * rimScale
        val rimG = (dayRimG + (0.50f - dayRimG) * nightFactor) * rimScale
        val rimB = (dayRimB + (0.78f - dayRimB) * nightFactor) * rimScale

        val emitScale = emissive * (1.05f + 0.60f * nightFactor)
        val linR = dirR + ambR + rimR + ar * emitScale
        val linG = dirG + ambG + rimG + ag * emitScale
        val linB = dirB + ambB + rimB + ab * emitScale

        fun toneMap(x: Float): Int {
            val mapped = ((x * (2.51f * x + 0.03f)) / (x * (2.43f * x + 0.59f) + 0.14f)).coerceIn(0f, 1f)
            return (mapped.pow(1f / 2.2f) * 255f + 0.5f).toInt().coerceIn(0, 255)
        }

        val outR = toneMap(linR)
        val outG = toneMap(linG)
        val outB = toneMap(linB)
        return (0xFF shl 24) or (outR shl 16) or (outG shl 8) or outB
    }

    /**
     * Perspective-correct (`1/w`) Z-buffer software rasterizer for [MechMeshBundle] into an ARGB Bitmap.
     * Mirrors GL pipeline steps 1:1 (CW screen front-face culling, Z-buffer `<=`, normal interpolation).
     */
    fun renderBundleToBitmap(
        bundle: MechMeshBundle,
        skeleton: MechSkeletonState,
        viewProj: FloatArray,
        worldRot3x3: FloatArray,
        viewDir: FloatArray,
        sunDirX: Float,
        sunDirY: Float,
        sunDirZ: Float,
        lightTintArgb: Int,
        nightFactor: Float,
        widthPx: Int,
        heightPx: Int,
    ): Bitmap {
        val pixels = IntArray(widthPx * heightPx)
        val zBuffer = FloatArray(widthPx * heightPx) { Float.POSITIVE_INFINITY }

        val tr = ((lightTintArgb ushr 16) and 0xFF) / 255f
        val tg = ((lightTintArgb ushr 8) and 0xFF) / 255f
        val tb = (lightTintArgb and 0xFF) / 255f

        val pLocal = FloatArray(4)
        val pClip = FloatArray(4)

        val vx = viewDir[0]; val vy = viewDir[1]; val vz = viewDir[2]

        for (boneIdx in 0 until MechBone.COUNT) {
            val mesh = bundle.bones[boneIdx]
            val vCount = mesh.vertexCount
            if (vCount == 0 || mesh.triangleCount == 0) continue

            val bm = skeleton.boneMatrices[boneIdx]
            val verts = mesh.vertices

            val sx = FloatArray(vCount)
            val sy = FloatArray(vCount)
            val sz = FloatArray(vCount)
            val invW = FloatArray(vCount)
            val wnx = FloatArray(vCount)
            val wny = FloatArray(vCount)
            val wnz = FloatArray(vCount)

            for (i in 0 until vCount) {
                val base = i * IndexedBoneMesh.VERTEX_FLOATS
                val px = verts[base]; val py = verts[base + 1]; val pz = verts[base + 2]
                MechKinematics.multiplyMat4Vec4(bm, px, py, pz, 1f, pLocal)
                MechKinematics.multiplyMat4Vec4(viewProj, pLocal[0], pLocal[1], pLocal[2], pLocal[3], pClip)

                val w = pClip[3].coerceAtLeast(1e-4f)
                val iw = 1f / w
                invW[i] = iw
                sx[i] = (pClip[0] * iw * 0.5f + 0.5f) * widthPx
                sy[i] = (pClip[1] * iw * 0.5f + 0.5f) * heightPx
                sz[i] = pClip[2] * iw

                val nx = verts[base + 3]; val ny = verts[base + 4]; val nz = verts[base + 5]
                val bnx = bm[0] * nx + bm[4] * ny + bm[8] * nz
                val bny = bm[1] * nx + bm[5] * ny + bm[9] * nz
                val bnz = bm[2] * nx + bm[6] * ny + bm[10] * nz

                val finX = worldRot3x3[0] * bnx + worldRot3x3[3] * bny + worldRot3x3[6] * bnz
                val finY = worldRot3x3[1] * bnx + worldRot3x3[4] * bny + worldRot3x3[7] * bnz
                val finZ = worldRot3x3[2] * bnx + worldRot3x3[5] * bny + worldRot3x3[8] * bnz
                val nLen = sqrt(finX * finX + finY * finY + finZ * finZ).coerceAtLeast(1e-5f)
                wnx[i] = finX / nLen
                wny[i] = finY / nLen
                wnz[i] = finZ / nLen
            }

            val inds = mesh.indices
            var t = 0
            while (t < inds.size) {
                val i0 = inds[t].toInt() and 0xFFFF
                val i1 = inds[t + 1].toInt() and 0xFFFF
                val i2 = inds[t + 2].toInt() and 0xFFFF
                t += 3

                val x0 = sx[i0]; val y0 = sy[i0]
                val x1 = sx[i1]; val y1 = sy[i1]
                val x2 = sx[i2]; val y2 = sy[i2]

                // GL_CW front-face winding under Y-down Bitmap projection:
                // signed screen area (v1-v0) x (v2-v0) < 0 means CW -> front facing!
                val area2 = (x1 - x0) * (y2 - y0) - (y1 - y0) * (x2 - x0)
                if (area2 >= -1e-4f) continue
                val invArea = 1f / area2

                val minX = max(0, floor(minOf(x0, x1, x2)).toInt())
                val maxX = min(widthPx - 1, ceil(maxOf(x0, x1, x2)).toInt())
                val minY = max(0, floor(minOf(y0, y1, y2)).toInt())
                val maxY = min(heightPx - 1, ceil(maxOf(y0, y1, y2)).toInt())
                if (minX > maxX || minY > maxY) continue

                val b0 = i0 * IndexedBoneMesh.VERTEX_FLOATS
                val b1 = i1 * IndexedBoneMesh.VERTEX_FLOATS
                val b2 = i2 * IndexedBoneMesh.VERTEX_FLOATS

                val iw0 = invW[i0]; val iw1 = invW[i1]; val iw2 = invW[i2]
                val z0 = sz[i0]; val z1 = sz[i1]; val z2 = sz[i2]

                for (pyPix in minY..maxY) {
                    val cy = pyPix + 0.5f
                    val rowOff = pyPix * widthPx
                    for (pxPix in minX..maxX) {
                        val cx = pxPix + 0.5f
                        val e0 = (x1 - cx) * (y2 - cy) - (y1 - cy) * (x2 - cx)
                        val e1 = (x2 - cx) * (y0 - cy) - (y2 - cy) * (x0 - cx)
                        val e2 = (x0 - cx) * (y1 - cy) - (y0 - cy) * (x1 - cx)
                        if (e0 <= 1e-4f && e1 <= 1e-4f && e2 <= 1e-4f) {
                            val w0 = e0 * invArea
                            val w1 = e1 * invArea
                            val w2 = e2 * invArea

                            val depth = w0 * z0 + w1 * z1 + w2 * z2
                            val pIdx = rowOff + pxPix
                            if (depth <= zBuffer[pIdx]) {
                                zBuffer[pIdx] = depth

                                // True perspective-correct 1/w attribute interpolation
                                val pw0 = w0 * iw0
                                val pw1 = w1 * iw1
                                val pw2 = w2 * iw2
                                val wSum = (pw0 + pw1 + pw2).coerceAtLeast(1e-6f)
                                val p0 = pw0 / wSum; val p1 = pw1 / wSum; val p2 = pw2 / wSum

                                val inx = wnx[i0] * p0 + wnx[i1] * p1 + wnx[i2] * p2
                                val iny = wny[i0] * p0 + wny[i1] * p1 + wny[i2] * p2
                                val inz = wnz[i0] * p0 + wnz[i1] * p1 + wnz[i2] * p2

                                val cr = verts[b0 + 6] * p0 + verts[b1 + 6] * p1 + verts[b2 + 6] * p2
                                val cg = verts[b0 + 7] * p0 + verts[b1 + 7] * p1 + verts[b2 + 7] * p2
                                val cb = verts[b0 + 8] * p0 + verts[b1 + 8] * p1 + verts[b2 + 8] * p2

                                val met = verts[b0 + 9] * p0 + verts[b1 + 9] * p1 + verts[b2 + 9] * p2
                                val rgh = verts[b0 + 10] * p0 + verts[b1 + 10] * p1 + verts[b2 + 10] * p2
                                val ao = verts[b0 + 11] * p0 + verts[b1 + 11] * p1 + verts[b2 + 11] * p2
                                val emi = verts[b0 + 12] * p0 + verts[b1 + 12] * p1 + verts[b2 + 12] * p2

                                pixels[pIdx] = shadeFragment(
                                    inx, iny, inz,
                                    vx, vy, vz,
                                    sunDirX, sunDirY, sunDirZ,
                                    cr, cg, cb,
                                    met, rgh, ao, emi,
                                    tr, tg, tb,
                                    nightFactor,
                                )
                            }
                        }
                    }
                }
            }
        }

        val bmp = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        bmp.setPixels(pixels, 0, widthPx, 0, 0, widthPx, heightPx)
        return bmp
    }
}
