package com.example.game.render

import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RuntimeShader
import android.os.Build

/**
 * Hardware-accelerated API 33+ AGSL post-processing optical bloom & cinematic atmospheric vignette glaze.
 * Automatically disabled under Robolectric JVM tests and cleanly skipped on API 24-32 devices so
 * the multi-pass Skia radial/linear shader pipeline remains 100% consistent everywhere.
 */
class AtmosphericPostFx {

    private val isRobolectric: Boolean = runCatching {
        Build.FINGERPRINT.contains("robolectric", ignoreCase = true) ||
            Build.PRODUCT.contains("robolectric", ignoreCase = true) ||
            System.getProperty("java.vm.name")?.contains("HotSpot", ignoreCase = true) == true
    }.getOrDefault(false)

    private var cachedAgslShader: RuntimeShader? = null
    private var shaderInitAttempted = false

    val isAgslSupported: Boolean
        get() = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isRobolectric

    fun drawPostAtmosphericGlaze(
        canvas: Canvas,
        paint: Paint,
        viewportWidth: Float,
        viewportHeight: Float,
        sunNormX: Float,
        sunNormY: Float,
        nightFactor: Float,
        intensity: Float,
    ) {
        if (!isAgslSupported || intensity <= 0.01f) return
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return

        val shader = obtainShader() ?: return
        runCatching {
            shader.setFloatUniform("uResolution", viewportWidth.coerceAtLeast(1f), viewportHeight.coerceAtLeast(1f))
            shader.setFloatUniform("uSunPos", sunNormX.coerceIn(0f, 1f), sunNormY.coerceIn(0f, 0.6f))
            shader.setFloatUniform("uNight", nightFactor.coerceIn(0f, 1f))
            shader.setFloatUniform("uIntensity", intensity.coerceIn(0f, 1f))
            paint.shader = shader
            canvas.drawRect(0f, 0f, viewportWidth, viewportHeight, paint)
            paint.shader = null
        }.onFailure {
            paint.shader = null
        }
    }

    private fun obtainShader(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        if (!shaderInitAttempted) {
            shaderInitAttempted = true
            cachedAgslShader = runCatching {
                RuntimeShader(AGSL_DESERT_ATMOS)
            }.getOrNull()
        }
        return cachedAgslShader
    }

    private companion object {
        private const val AGSL_DESERT_ATMOS = """
            uniform float2 uResolution;
            uniform float2 uSunPos;
            uniform float uNight;
            uniform float uIntensity;

            half4 main(float2 fragCoord) {
                float2 uv = fragCoord / uResolution;
                float2 sunDelta = (uv - uSunPos);
                sunDelta.x *= (uResolution.x / max(uResolution.y, 1.0));
                float sunDist = length(sunDelta);
                float corona = exp(-sunDist * 2.8) * (1.0 - uNight * 0.65) * 0.14 * uIntensity;

                float2 centered = uv - float2(0.5, 0.5);
                float edge = dot(centered, centered);
                float vig = clamp((edge - 0.18) * 0.52, 0.0, 0.24) * uIntensity;

                half3 warmGlow = half3(1.0, 0.88, 0.66) * half(corona);
                half3 vigTint = mix(half3(0.14, 0.07, 0.03), half3(0.03, 0.05, 0.12), half(uNight));
                float outAlpha = clamp(corona + vig, 0.0, 0.28);
                return half4(warmGlow + vigTint * half(vig), half(outAlpha));
            }
        """
    }
}
