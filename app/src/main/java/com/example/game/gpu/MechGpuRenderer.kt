package com.example.game.gpu

import android.graphics.Bitmap
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES20
import android.opengl.GLES30
import android.util.Log
import com.example.game.character.CharacterPose
import com.example.game.character.MechLoadout
import com.example.game.settings.QualityPreset
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer
import java.util.concurrent.Callable
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Genuine GPU-accelerated OpenGL ES 2.0 renderer for the articulated 3D mech rig.
 *
 * Architecture:
 * - Prefers an OpenGL ES 3.0 context with hardware **MSAA** (`2x`/`4x` multisampled renderbuffers
 *   resolved via `glBlitFramebuffer` before readback) and falls back gracefully to single-sampled
 *   OpenGL ES 2.0 FBO rendering when ES 3.0 or MSAA is unsupported by the GPU driver.
 * - Static vertex (`GL_ARRAY_BUFFER`) & index (`GL_ELEMENT_ARRAY_BUFFER`) buffers are uploaded
 *   once per [MechMeshBundle.key] and cached in GPU memory (zero per-frame mesh rebuilds).
 * - FBO resolution scales dynamically with [QualityPreset] (and supersamples more aggressively
 *   when MSAA is unavailable so silhouettes stay crisp and anti-aliased).
 * - If hardware EGL/GLES initialization fails (e.g., headless JVM tests or unsupported GPU),
 *   fails safely by returning `null` so callers seamlessly fall back to Canvas rendering.
 */
class MechGpuRenderer {

    private class GpuBoneBuffers(
        val vboId: Int,
        val iboId: Int,
        val indexCount: Int,
    )

    private class GpuBundleBuffers(
        val key: String,
        val bones: Array<GpuBoneBuffers?>,
    )

    private val glExecutor = Executors.newSingleThreadExecutor { runnable ->
        Thread(runnable, "MechGpuRenderer-GL").apply { isDaemon = true }
    }

    @Volatile
    var isReleased: Boolean = false
        private set

    @Volatile
    var gpuInitFailed: Boolean = false
        private set

    @Volatile
    var activeGlVersion: Int = 0
        private set

    @Volatile
    var maxSupportedMsaaSamples: Int = 0
        private set

    @Volatile
    var activeMsaaSamples: Int = 0
        private set

    val isMsaaActive: Boolean
        get() = activeMsaaSamples >= 2

    // Owned exclusively by GL worker thread
    private var eglDisplay: EGLDisplay? = null
    private var eglContext: EGLContext? = null
    private var eglSurface: EGLSurface? = null
    private var glInitialized = false

    private var programId = 0
    private var attrPos = -1
    private var attrNormal = -1
    private var attrColor = -1
    private var attrMaterial = -1
    private var unifViewProj = -1
    private var unifBoneModel = -1
    private var unifWorldRot = -1
    private var unifLightDir = -1
    private var unifViewDir = -1
    private var unifLightTint = -1
    private var unifNightFactor = -1

    // Single-sample resolve FBO (always present when initialized)
    private var fboId = 0
    private var colorTexId = 0
    private var depthRbId = 0
    // Optional OpenGL ES 3.0 multisample render FBO
    private var msaaFboId = 0
    private var msaaColorRbId = 0
    private var msaaDepthRbId = 0
    private var msaaDisabledByDriver = false
    private var fboW = 0
    private var fboH = 0

    private var readBackBuffer: ByteBuffer? = null
    private var outputBitmap: Bitmap? = null

    private val vboCache = object : LinkedHashMap<String, GpuBundleBuffers>(12, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, GpuBundleBuffers>?): Boolean {
            if (size > 8 && eldest != null) {
                deleteGpuBundle(eldest.value)
                return true
            }
            return false
        }
    }

    // Pre-allocated kinematic + matrix scratch state used on GL worker thread
    private val skeleton = MechSkeletonState()
    private val viewProjMatrix = FloatArray(16)
    private val worldRotMatrix = FloatArray(9)
    private val glbPipeline = GlbGpuPipeline()

    /**
     * Renders [loadout] in [pose] to an offscreen RGBA [Bitmap] anchored at
     * `(anchorPxX, anchorPxY)` inside the FBO viewport, matching [com.example.game.projection.Projection25D].
     *
     * Returns `null` if OpenGL ES initialization fails or is unavailable on the host runtime.
     */
    fun renderMechToBitmap(
        loadout: MechLoadout,
        pose: CharacterPose,
        pitchDegrees: Float,
        scalePxPerMeter: Float,
        fboWidthPx: Int,
        fboHeightPx: Int,
        anchorPxX: Float,
        anchorPxY: Float,
        sunDirX: Float,
        sunDirY: Float,
        sunDirZ: Float,
        lightTintArgb: Int,
        nightFactor: Float,
        quality: QualityPreset,
    ): Bitmap? {
        if (isReleased || gpuInitFailed) return null
        val targetW = fboWidthPx.coerceIn(32, 1024)
        val targetH = fboHeightPx.coerceIn(32, 1024)
        val bundle = MechPartMeshes.getOrBuildBundle(loadout)

        return try {
            glExecutor.submit(
                Callable<Bitmap?> {
                    renderOnGlThread(
                        bundle = bundle,
                        loadout = loadout,
                        pose = pose,
                        pitchDegrees = pitchDegrees,
                        scalePxPerMeter = scalePxPerMeter,
                        fboWidthPx = targetW,
                        fboHeightPx = targetH,
                        anchorPxX = anchorPxX,
                        anchorPxY = anchorPxY,
                        sunDirX = sunDirX,
                        sunDirY = sunDirY,
                        sunDirZ = sunDirZ,
                        lightTintArgb = lightTintArgb,
                        nightFactor = nightFactor,
                        quality = quality,
                    )
                },
            ).get(250, TimeUnit.MILLISECONDS)
        } catch (t: Throwable) {
            Log.w(TAG, "GPU mech render unavailable; falling back to Canvas", t)
            gpuInitFailed = true
            null
        }
    }

    /**
     * Renders an imported glTF 2.0 [GlbModelAsset] using the same EGL context, depth buffer,
     * MSAA renderbuffers, and [Projection25D] view-projection matrix as the procedural mech.
     */
    fun renderGlbToBitmap(
        asset: GlbModelAsset,
        pose: CharacterPose,
        pitchDegrees: Float,
        scalePxPerMeter: Float,
        fboWidthPx: Int,
        fboHeightPx: Int,
        anchorPxX: Float,
        anchorPxY: Float,
        sunDirX: Float,
        sunDirY: Float,
        sunDirZ: Float,
        lightTintArgb: Int,
        nightFactor: Float,
        quality: QualityPreset,
    ): Bitmap? {
        if (isReleased || gpuInitFailed) return null
        val targetW = fboWidthPx.coerceIn(32, 1024)
        val targetH = fboHeightPx.coerceIn(32, 1024)

        return try {
            glExecutor.submit(
                Callable<Bitmap?> {
                    renderGlbOnGlThread(
                        asset = asset,
                        pose = pose,
                        pitchDegrees = pitchDegrees,
                        scalePxPerMeter = scalePxPerMeter,
                        fboWidthPx = targetW,
                        fboHeightPx = targetH,
                        anchorPxX = anchorPxX,
                        anchorPxY = anchorPxY,
                        sunDirX = sunDirX,
                        sunDirY = sunDirY,
                        sunDirZ = sunDirZ,
                        lightTintArgb = lightTintArgb,
                        nightFactor = nightFactor,
                        quality = quality,
                    )
                },
            ).get(250, TimeUnit.MILLISECONDS)
        } catch (t: Throwable) {
            Log.w(TAG, "GPU GLB render failed; falling back to procedural mech", t)
            null
        }
    }

    private fun renderGlbOnGlThread(
        asset: GlbModelAsset,
        pose: CharacterPose,
        pitchDegrees: Float,
        scalePxPerMeter: Float,
        fboWidthPx: Int,
        fboHeightPx: Int,
        anchorPxX: Float,
        anchorPxY: Float,
        sunDirX: Float,
        sunDirY: Float,
        sunDirZ: Float,
        lightTintArgb: Int,
        nightFactor: Float,
        quality: QualityPreset,
    ): Bitmap? {
        if (!ensureGlInitialized()) {
            gpuInitFailed = true
            return null
        }
        if (!glbPipeline.ensureInitialized(::compileShader)) {
            return null
        }
        val desiredSamples = desiredMsaaSamples(quality)
        if (!ensureFboSize(fboWidthPx, fboHeightPx, desiredSamples)) {
            gpuInitFailed = true
            return null
        }

        MechKinematics.buildMechViewProjMatrix(
            facingAngleRad = pose.facingAngleRad,
            pitchDegrees = pitchDegrees,
            scalePxPerMeter = scalePxPerMeter,
            fboWidthPx = fboWidthPx,
            fboHeightPx = fboHeightPx,
            anchorPxX = anchorPxX,
            anchorPxY = anchorPxY,
            outMatrix = viewProjMatrix,
            outWorldRot3x3 = worldRotMatrix,
        )
        val viewDir = MechKinematics.cameraViewDirWorld(pitchDegrees)

        val renderTargetFbo = if (msaaFboId != 0 && activeMsaaSamples >= 2) msaaFboId else fboId
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, renderTargetFbo)
        GLES20.glViewport(0, 0, fboWidthPx, fboHeightPx)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDepthMask(true)

        glbPipeline.drawAsset(
            asset = asset,
            pose = pose,
            viewProjMatrix = viewProjMatrix,
            worldRotMatrix = worldRotMatrix,
            viewDir = viewDir,
            sunDirX = sunDirX,
            sunDirY = sunDirY,
            sunDirZ = sunDirZ,
            lightTintArgb = lightTintArgb,
            nightFactor = nightFactor,
        )

        val rb = readBackBuffer ?: return null
        rb.position(0)
        if (renderTargetFbo == msaaFboId && activeGlVersion >= 3) {
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, msaaFboId)
            GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fboId)
            GLES30.glBlitFramebuffer(
                0, 0, fboWidthPx, fboHeightPx,
                0, 0, fboWidthPx, fboHeightPx,
                GLES30.GL_COLOR_BUFFER_BIT,
                GLES30.GL_NEAREST,
            )
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboId)
        }
        GLES20.glReadPixels(0, 0, fboWidthPx, fboHeightPx, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, rb)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

        val bmp = outputBitmap?.takeIf { !it.isRecycled && it.width == fboWidthPx && it.height == fboHeightPx }
            ?: Bitmap.createBitmap(fboWidthPx, fboHeightPx, Bitmap.Config.ARGB_8888).also {
                outputBitmap = it
            }
        rb.position(0)
        bmp.copyPixelsFromBuffer(rb)
        return bmp
    }

    private fun renderOnGlThread(
        bundle: MechMeshBundle,
        loadout: MechLoadout,
        pose: CharacterPose,
        pitchDegrees: Float,
        scalePxPerMeter: Float,
        fboWidthPx: Int,
        fboHeightPx: Int,
        anchorPxX: Float,
        anchorPxY: Float,
        sunDirX: Float,
        sunDirY: Float,
        sunDirZ: Float,
        lightTintArgb: Int,
        nightFactor: Float,
        quality: QualityPreset,
    ): Bitmap? {
        if (!ensureGlInitialized()) {
            gpuInitFailed = true
            return null
        }

        val desiredSamples = desiredMsaaSamples(quality)
        if (!ensureFboSize(fboWidthPx, fboHeightPx, desiredSamples)) {
            gpuInitFailed = true
            return null
        }

        val gpuBundle = vboCache[bundle.key] ?: uploadBundle(bundle).also {
            vboCache[bundle.key] = it
        }

        MechKinematics.solveSkeleton(pose, loadout, skeleton)
        MechKinematics.buildMechViewProjMatrix(
            facingAngleRad = pose.facingAngleRad,
            pitchDegrees = pitchDegrees,
            scalePxPerMeter = scalePxPerMeter,
            fboWidthPx = fboWidthPx,
            fboHeightPx = fboHeightPx,
            anchorPxX = anchorPxX,
            anchorPxY = anchorPxY,
            outMatrix = viewProjMatrix,
            outWorldRot3x3 = worldRotMatrix,
        )
        val viewDir = MechKinematics.cameraViewDirWorld(pitchDegrees)

        val renderTargetFbo = if (msaaFboId != 0 && activeMsaaSamples >= 2) msaaFboId else fboId
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, renderTargetFbo)
        GLES20.glViewport(0, 0, fboWidthPx, fboHeightPx)
        GLES20.glClearColor(0f, 0f, 0f, 0f)
        GLES20.glClear(GLES20.GL_COLOR_BUFFER_BIT or GLES20.GL_DEPTH_BUFFER_BIT)

        GLES20.glEnable(GLES20.GL_DEPTH_TEST)
        GLES20.glDepthFunc(GLES20.GL_LEQUAL)
        GLES20.glDepthMask(true)
        GLES20.glDisable(GLES20.GL_BLEND)
        // buildMechViewProjMatrix flips screen Y so Bitmap row 0 = top; CW winding in NDC matches right-handed CCW meshes
        GLES20.glEnable(GLES20.GL_CULL_FACE)
        GLES20.glCullFace(GLES20.GL_BACK)
        GLES20.glFrontFace(GLES20.GL_CW)

        GLES20.glUseProgram(programId)
        GLES20.glUniformMatrix4fv(unifViewProj, 1, false, viewProjMatrix, 0)
        GLES20.glUniformMatrix3fv(unifWorldRot, 1, false, worldRotMatrix, 0)
        GLES20.glUniform3f(unifLightDir, sunDirX, sunDirY, sunDirZ)
        GLES20.glUniform3f(unifViewDir, viewDir[0], viewDir[1], viewDir[2])
        val tr = ((lightTintArgb ushr 16) and 0xFF) / 255f
        val tg = ((lightTintArgb ushr 8) and 0xFF) / 255f
        val tb = (lightTintArgb and 0xFF) / 255f
        GLES20.glUniform3f(unifLightTint, tr, tg, tb)
        GLES20.glUniform1f(unifNightFactor, nightFactor.coerceIn(0f, 1f))

        GLES20.glEnableVertexAttribArray(attrPos)
        GLES20.glEnableVertexAttribArray(attrNormal)
        GLES20.glEnableVertexAttribArray(attrColor)
        GLES20.glEnableVertexAttribArray(attrMaterial)

        val stride = IndexedBoneMesh.STRIDE_BYTES
        for (boneIdx in 0 until MechBone.COUNT) {
            val gpuBone = gpuBundle.bones[boneIdx] ?: continue
            if (gpuBone.indexCount == 0) continue

            GLES20.glUniformMatrix4fv(unifBoneModel, 1, false, skeleton.boneMatrices[boneIdx], 0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, gpuBone.vboId)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, gpuBone.iboId)

            GLES20.glVertexAttribPointer(attrPos, 3, GLES20.GL_FLOAT, false, stride, 0)
            GLES20.glVertexAttribPointer(attrNormal, 3, GLES20.GL_FLOAT, false, stride, 12)
            GLES20.glVertexAttribPointer(attrColor, 3, GLES20.GL_FLOAT, false, stride, 24)
            GLES20.glVertexAttribPointer(attrMaterial, 4, GLES20.GL_FLOAT, false, stride, 36)

            GLES20.glDrawElements(GLES20.GL_TRIANGLES, gpuBone.indexCount, GLES20.GL_UNSIGNED_SHORT, 0)
        }

        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)

        val rb = readBackBuffer ?: ByteBuffer.allocateDirect(fboWidthPx * fboHeightPx * 4)
            .order(ByteOrder.nativeOrder())
            .also { readBackBuffer = it }
        rb.position(0)
        if (msaaFboId != 0 && activeMsaaSamples >= 2) {
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, msaaFboId)
            GLES30.glBindFramebuffer(GLES30.GL_DRAW_FRAMEBUFFER, fboId)
            GLES30.glBlitFramebuffer(
                0, 0, fboWidthPx, fboHeightPx,
                0, 0, fboWidthPx, fboHeightPx,
                GLES30.GL_COLOR_BUFFER_BIT,
                GLES30.GL_NEAREST,
            )
            GLES30.glBindFramebuffer(GLES30.GL_READ_FRAMEBUFFER, fboId)
        }
        GLES20.glReadPixels(0, 0, fboWidthPx, fboHeightPx, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, rb)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)

        val bmp = outputBitmap?.takeIf { !it.isRecycled && it.width == fboWidthPx && it.height == fboHeightPx }
            ?: Bitmap.createBitmap(fboWidthPx, fboHeightPx, Bitmap.Config.ARGB_8888).also {
                outputBitmap = it
            }
        rb.position(0)
        bmp.copyPixelsFromBuffer(rb)
        return bmp
    }

    private fun desiredMsaaSamples(quality: QualityPreset): Int {
        if (activeGlVersion < 3 || msaaDisabledByDriver || maxSupportedMsaaSamples < 2) return 0
        val cap = maxSupportedMsaaSamples
        return when (quality) {
            QualityPreset.LOW -> 0
            QualityPreset.MEDIUM -> minOf(2, cap)
            QualityPreset.HIGH -> minOf(4, cap)
        }
    }

    private fun ensureGlInitialized(): Boolean {
        if (glInitialized) return true
        return try {
            val display = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
            if (display == null || display == EGL14.EGL_NO_DISPLAY) return false
            val versions = IntArray(2)
            if (!EGL14.eglInitialize(display, versions, 0, versions, 1)) return false

            val (cfg, ctx, glMajor) = createPreferredGlContext(display) ?: return false

            val surfAttribs = intArrayOf(EGL14.EGL_WIDTH, 1, EGL14.EGL_HEIGHT, 1, EGL14.EGL_NONE)
            val surf = EGL14.eglCreatePbufferSurface(display, cfg, surfAttribs, 0)
            if (surf == null || surf == EGL14.EGL_NO_SURFACE) return false

            if (!EGL14.eglMakeCurrent(display, surf, surf, ctx)) return false

            val glVersionStr = GLES20.glGetString(GLES20.GL_VERSION) ?: ""
            val verifiedEs3 = glMajor >= 3 && glVersionStr.contains("ES 3")
            val resolvedGlVersion = if (verifiedEs3) 3 else 2
            val resolvedMaxMsaa = if (verifiedEs3) {
                val maxArr = IntArray(1)
                GLES30.glGetIntegerv(GLES30.GL_MAX_SAMPLES, maxArr, 0)
                if (maxArr[0] >= 2) maxArr[0] else 0
            } else {
                0
            }

            val vs = compileShader(GLES20.GL_VERTEX_SHADER, MechShaders.VERTEX_SHADER)
            val fs = compileShader(GLES20.GL_FRAGMENT_SHADER, MechShaders.FRAGMENT_SHADER)
            if (vs == 0 || fs == 0) return false

            val prog = GLES20.glCreateProgram()
            GLES20.glAttachShader(prog, vs)
            GLES20.glAttachShader(prog, fs)
            GLES20.glLinkProgram(prog)
            val linked = IntArray(1)
            GLES20.glGetProgramiv(prog, GLES20.GL_LINK_STATUS, linked, 0)
            GLES20.glDeleteShader(vs)
            GLES20.glDeleteShader(fs)
            if (linked[0] == 0) {
                Log.w(TAG, "Program link failed: ${GLES20.glGetProgramInfoLog(prog)}")
                GLES20.glDeleteProgram(prog)
                return false
            }

            val glRenderer = GLES20.glGetString(GLES20.GL_RENDERER)
            if (glRenderer.isNullOrBlank()) {
                Log.w(TAG, "No real OpenGL ES renderer available (GL_RENDERER blank); falling back to Canvas")
                GLES20.glDeleteProgram(prog)
                return false
            }

            attrPos = GLES20.glGetAttribLocation(prog, "aPosition")
            attrNormal = GLES20.glGetAttribLocation(prog, "aNormal")
            attrColor = GLES20.glGetAttribLocation(prog, "aColor")
            attrMaterial = GLES20.glGetAttribLocation(prog, "aMaterial")

            unifViewProj = GLES20.glGetUniformLocation(prog, "uViewProj")
            unifBoneModel = GLES20.glGetUniformLocation(prog, "uBoneModel")
            unifWorldRot = GLES20.glGetUniformLocation(prog, "uWorldRot")
            unifLightDir = GLES20.glGetUniformLocation(prog, "uLightDir")
            unifViewDir = GLES20.glGetUniformLocation(prog, "uViewDir")
            unifLightTint = GLES20.glGetUniformLocation(prog, "uLightTint")
            unifNightFactor = GLES20.glGetUniformLocation(prog, "uNightFactor")

            val attrsValid = attrPos >= 0 && attrNormal >= 0 && attrColor >= 0 && attrMaterial >= 0 &&
                setOf(attrPos, attrNormal, attrColor, attrMaterial).size == 4
            val unifsValid = unifViewProj >= 0 && unifBoneModel >= 0 && unifWorldRot >= 0
            if (!attrsValid || !unifsValid) {
                Log.w(TAG, "Invalid GLSL attribute/uniform bindings on $glRenderer; falling back to Canvas")
                GLES20.glDeleteProgram(prog)
                return false
            }

            eglDisplay = display
            eglContext = ctx
            eglSurface = surf
            programId = prog
            activeGlVersion = resolvedGlVersion
            maxSupportedMsaaSamples = resolvedMaxMsaa

            glInitialized = true
            true
        } catch (t: Throwable) {
            Log.w(TAG, "OpenGL ES init exception", t)
            false
        }
    }

    private fun compileShader(type: Int, src: String): Int {
        val shader = GLES20.glCreateShader(type)
        if (shader == 0) return 0
        GLES20.glShaderSource(shader, src)
        GLES20.glCompileShader(shader)
        val compiled = IntArray(1)
        GLES20.glGetShaderiv(shader, GLES20.GL_COMPILE_STATUS, compiled, 0)
        if (compiled[0] == 0) {
            Log.w(TAG, "Shader compile failed: ${GLES20.glGetShaderInfoLog(shader)}")
            GLES20.glDeleteShader(shader)
            return 0
        }
        return shader
    }

    private fun createPreferredGlContext(display: EGLDisplay): Triple<EGLConfig, EGLContext, Int>? {
        val configs = arrayOfNulls<EGLConfig>(1)
        val numConfigs = IntArray(1)

        // Try OpenGL ES 3.0 first for native hardware MSAA renderbuffers
        val es3ConfigAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGLExt.EGL_OPENGL_ES3_BIT_KHR,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_NONE,
        )
        if (EGL14.eglChooseConfig(display, es3ConfigAttribs, 0, configs, 0, 1, numConfigs, 0) &&
            numConfigs[0] > 0 && configs[0] != null
        ) {
            val es3Cfg = configs[0]!!
            val es3CtxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 3, EGL14.EGL_NONE)
            val es3Ctx = EGL14.eglCreateContext(display, es3Cfg, EGL14.EGL_NO_CONTEXT, es3CtxAttribs, 0)
            if (es3Ctx != null && es3Ctx != EGL14.EGL_NO_CONTEXT) {
                return Triple(es3Cfg, es3Ctx, 3)
            }
        }

        // Compatible fallback: OpenGL ES 2.0 (uses SSAA supersampling when MSAA is unavailable)
        val es2ConfigAttribs = intArrayOf(
            EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
            EGL14.EGL_SURFACE_TYPE, EGL14.EGL_PBUFFER_BIT,
            EGL14.EGL_RED_SIZE, 8,
            EGL14.EGL_GREEN_SIZE, 8,
            EGL14.EGL_BLUE_SIZE, 8,
            EGL14.EGL_ALPHA_SIZE, 8,
            EGL14.EGL_DEPTH_SIZE, 16,
            EGL14.EGL_NONE,
        )
        if (!EGL14.eglChooseConfig(display, es2ConfigAttribs, 0, configs, 0, 1, numConfigs, 0) ||
            numConfigs[0] <= 0 || configs[0] == null
        ) {
            return null
        }
        val es2Cfg = configs[0]!!
        val es2CtxAttribs = intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE)
        val es2Ctx = EGL14.eglCreateContext(display, es2Cfg, EGL14.EGL_NO_CONTEXT, es2CtxAttribs, 0)
        if (es2Ctx == null || es2Ctx == EGL14.EGL_NO_CONTEXT) return null
        return Triple(es2Cfg, es2Ctx, 2)
    }

    private fun ensureFboSize(w: Int, h: Int, desiredSamples: Int): Boolean {
        val targetSamples = if (desiredSamples >= 2) desiredSamples else 0
        if (fboId != 0 && fboW == w && fboH == h && activeMsaaSamples == targetSamples) return true

        deleteFbo()
        val ids = IntArray(1)

        // Single-sampled resolve / fallback FBO
        GLES20.glGenFramebuffers(1, ids, 0)
        fboId = ids[0]

        GLES20.glGenTextures(1, ids, 0)
        colorTexId = ids[0]
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, colorTexId)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(
            GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0,
            GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, null,
        )

        GLES20.glGenRenderbuffers(1, ids, 0)
        depthRbId = ids[0]
        GLES20.glBindRenderbuffer(GLES20.GL_RENDERBUFFER, depthRbId)
        GLES20.glRenderbufferStorage(GLES20.GL_RENDERBUFFER, GLES20.GL_DEPTH_COMPONENT16, w, h)

        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboId)
        GLES20.glFramebufferTexture2D(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0,
            GLES20.GL_TEXTURE_2D, colorTexId, 0,
        )
        GLES20.glFramebufferRenderbuffer(
            GLES20.GL_FRAMEBUFFER, GLES20.GL_DEPTH_ATTACHMENT,
            GLES20.GL_RENDERBUFFER, depthRbId,
        )

        val status = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
        if (status != GLES20.GL_FRAMEBUFFER_COMPLETE) {
            Log.w(TAG, "Framebuffer incomplete: 0x${Integer.toHexString(status)}")
            deleteFbo()
            return false
        }

        // Optional ES 3.0 MSAA renderbuffer FBO (gracefully drops to single-sample if unsupported)
        if (targetSamples >= 2 && activeGlVersion >= 3 && !msaaDisabledByDriver) {
            val msaaOk = tryCreateMsaaFbo(w, h, targetSamples)
            if (msaaOk) {
                activeMsaaSamples = targetSamples
            } else {
                deleteMsaaFbo()
                msaaDisabledByDriver = true
                activeMsaaSamples = 0
                Log.w(TAG, "MSAA ${targetSamples}x unavailable on current GL driver; falling back to single-sample + SSAA")
            }
        } else {
            activeMsaaSamples = 0
        }

        fboW = w
        fboH = h
        readBackBuffer = ByteBuffer.allocateDirect(w * h * 4).order(ByteOrder.nativeOrder())
        return true
    }

    private fun tryCreateMsaaFbo(w: Int, h: Int, samples: Int): Boolean {
        return try {
            val ids = IntArray(1)
            GLES30.glGenFramebuffers(1, ids, 0)
            msaaFboId = ids[0]

            GLES30.glGenRenderbuffers(1, ids, 0)
            msaaColorRbId = ids[0]
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, msaaColorRbId)
            GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, GLES30.GL_RGBA8, w, h)

            GLES30.glGenRenderbuffers(1, ids, 0)
            msaaDepthRbId = ids[0]
            GLES30.glBindRenderbuffer(GLES30.GL_RENDERBUFFER, msaaDepthRbId)
            GLES30.glRenderbufferStorageMultisample(GLES30.GL_RENDERBUFFER, samples, GLES30.GL_DEPTH_COMPONENT16, w, h)

            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, msaaFboId)
            GLES30.glFramebufferRenderbuffer(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_COLOR_ATTACHMENT0,
                GLES30.GL_RENDERBUFFER, msaaColorRbId,
            )
            GLES30.glFramebufferRenderbuffer(
                GLES30.GL_FRAMEBUFFER, GLES30.GL_DEPTH_ATTACHMENT,
                GLES30.GL_RENDERBUFFER, msaaDepthRbId,
            )

            val msaaStatus = GLES30.glCheckFramebufferStatus(GLES30.GL_FRAMEBUFFER)
            GLES30.glBindFramebuffer(GLES30.GL_FRAMEBUFFER, 0)
            msaaStatus == GLES30.GL_FRAMEBUFFER_COMPLETE && GLES20.glGetError() == GLES20.GL_NO_ERROR
        } catch (t: Throwable) {
            Log.w(TAG, "MSAA FBO creation failed", t)
            false
        }
    }

    private fun uploadBundle(bundle: MechMeshBundle): GpuBundleBuffers {
        val boneBufs = arrayOfNulls<GpuBoneBuffers>(MechBone.COUNT)
        val genIds = IntArray(2)
        for (i in 0 until MechBone.COUNT) {
            val mesh = bundle.bones[i]
            if (mesh.vertexCount == 0 || mesh.indices.isEmpty()) continue
            GLES20.glGenBuffers(2, genIds, 0)
            val vbo = genIds[0]
            val ibo = genIds[1]

            val vBuf: FloatBuffer = ByteBuffer.allocateDirect(mesh.vertices.size * 4)
                .order(ByteOrder.nativeOrder())
                .asFloatBuffer()
                .put(mesh.vertices)
            vBuf.position(0)
            GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, vbo)
            GLES20.glBufferData(GLES20.GL_ARRAY_BUFFER, mesh.vertices.size * 4, vBuf, GLES20.GL_STATIC_DRAW)

            val iBuf = ByteBuffer.allocateDirect(mesh.indices.size * 2)
                .order(ByteOrder.nativeOrder())
                .asShortBuffer()
                .put(mesh.indices)
            iBuf.position(0)
            GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, ibo)
            GLES20.glBufferData(GLES20.GL_ELEMENT_ARRAY_BUFFER, mesh.indices.size * 2, iBuf, GLES20.GL_STATIC_DRAW)

            boneBufs[i] = GpuBoneBuffers(vbo, ibo, mesh.indices.size)
        }
        GLES20.glBindBuffer(GLES20.GL_ARRAY_BUFFER, 0)
        GLES20.glBindBuffer(GLES20.GL_ELEMENT_ARRAY_BUFFER, 0)
        return GpuBundleBuffers(bundle.key, boneBufs)
    }

    private fun deleteGpuBundle(bundle: GpuBundleBuffers) {
        val ids = IntArray(2)
        for (b in bundle.bones) {
            if (b != null) {
                ids[0] = b.vboId
                ids[1] = b.iboId
                GLES20.glDeleteBuffers(2, ids, 0)
            }
        }
    }

    private fun deleteMsaaFbo() {
        val ids = IntArray(1)
        if (msaaColorRbId != 0) {
            ids[0] = msaaColorRbId
            GLES20.glDeleteRenderbuffers(1, ids, 0)
            msaaColorRbId = 0
        }
        if (msaaDepthRbId != 0) {
            ids[0] = msaaDepthRbId
            GLES20.glDeleteRenderbuffers(1, ids, 0)
            msaaDepthRbId = 0
        }
        if (msaaFboId != 0) {
            ids[0] = msaaFboId
            GLES20.glDeleteFramebuffers(1, ids, 0)
            msaaFboId = 0
        }
        activeMsaaSamples = 0
    }

    private fun deleteFbo() {
        deleteMsaaFbo()
        val ids = IntArray(1)
        if (colorTexId != 0) {
            ids[0] = colorTexId
            GLES20.glDeleteTextures(1, ids, 0)
            colorTexId = 0
        }
        if (depthRbId != 0) {
            ids[0] = depthRbId
            GLES20.glDeleteRenderbuffers(1, ids, 0)
            depthRbId = 0
        }
        if (fboId != 0) {
            ids[0] = fboId
            GLES20.glDeleteFramebuffers(1, ids, 0)
            fboId = 0
        }
        fboW = 0
        fboH = 0
    }

    fun release() {
        if (isReleased) return
        isReleased = true
        try {
            glExecutor.submit {
                vboCache.values.forEach { deleteGpuBundle(it) }
                vboCache.clear()
                glbPipeline.release()
                deleteFbo()
                if (programId != 0) {
                    GLES20.glDeleteProgram(programId)
                    programId = 0
                }
                val disp = eglDisplay
                val surf = eglSurface
                val ctx = eglContext
                if (disp != null && disp != EGL14.EGL_NO_DISPLAY) {
                    EGL14.eglMakeCurrent(disp, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                    if (surf != null && surf != EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(disp, surf)
                    if (ctx != null && ctx != EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(disp, ctx)
                    EGL14.eglTerminate(disp)
                }
                eglDisplay = null
                eglSurface = null
                eglContext = null
                activeGlVersion = 0
                maxSupportedMsaaSamples = 0
                activeMsaaSamples = 0
                glInitialized = false
            }.get(250, TimeUnit.MILLISECONDS)
        } catch (_: Throwable) {
            // Best-effort cleanup
        } finally {
            outputBitmap?.recycle()
            outputBitmap = null
            readBackBuffer = null
            glExecutor.shutdown()
        }
    }

    companion object {
        private const val TAG = "MechGpuRenderer"
    }
}
