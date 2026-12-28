package com.example.game.gpu

import android.content.Context
import android.util.Log
import java.io.FileNotFoundException

/**
 * Singleton cache owning the player mech `.glb` asset so both the Hangar/Garage
 * and Gameplay share one parsed mesh & texture hierarchy without reloading per frame.
 *
 * Asset lookup priority:
 * 1. `assets/models/player_mech.glb`
 * 2. `assets/models/desert-mech.glb`
 */
object GlbModelRepository {
    private const val TAG = "GlbModelRepository"

    val CANDIDATE_ASSET_PATHS: List<String> = listOf(
        "models/player_mech.glb",
        "models/desert-mech.glb",
    )

    @Volatile
    var loadState: GlbLoadState = GlbLoadState.NotLoaded
        private set

    val loadedAsset: GlbModelAsset?
        get() = (loadState as? GlbLoadState.Loaded)?.asset

    val isGlbActive: Boolean
        get() = loadState is GlbLoadState.Loaded

    @Synchronized
    fun initialize(context: Context): GlbLoadState {
        if (loadState is GlbLoadState.Loaded || loadState is GlbLoadState.Missing) {
            return loadState
        }
        val assetManager = context.applicationContext.assets
        for (path in CANDIDATE_ASSET_PATHS) {
            val rawBytes = try {
                assetManager.open(path).use { it.readBytes() }
            } catch (_: FileNotFoundException) {
                continue
            } catch (t: Throwable) {
                Log.w(TAG, "Failed to open GLB asset $path", t)
                loadState = GlbLoadState.Failed(path, t.message ?: "Unable to read GLB asset")
                return loadState
            }

            return try {
                val parsed = GlbModelLoader.parse(rawBytes, sourcePath = path)
                Log.i(
                    TAG,
                    "Loaded GLB $path: rig=${parsed.report.rigKind}, tris=${parsed.report.triangleCount}, " +
                        "verts=${parsed.report.vertexCount}, mats=${parsed.report.materialCount}, " +
                        "tex=${parsed.report.textureCount}, scale=${parsed.report.appliedScale}",
                )
                parsed.report.warnings.forEach { Log.w(TAG, "GLB notice: $it") }
                loadState = GlbLoadState.Loaded(parsed)
                loadState
            } catch (t: Throwable) {
                Log.e(TAG, "Failed to parse GLB asset $path", t)
                loadState = GlbLoadState.Failed(path, t.message ?: "GLB parse error")
                loadState
            }
        }
        loadState = GlbLoadState.Missing(CANDIDATE_ASSET_PATHS)
        Log.i(TAG, "No player GLB found in $CANDIDATE_ASSET_PATHS; keeping procedural 3D OpenGL ES mech.")
        return loadState
    }

    /** Installs a parsed asset directly (used by unit tests and runtime hot-swap tooling). */
    @Synchronized
    fun installAsset(asset: GlbModelAsset) {
        (loadState as? GlbLoadState.Loaded)?.asset?.release()
        loadState = GlbLoadState.Loaded(asset)
    }

    @Synchronized
    fun clearCache() {
        (loadState as? GlbLoadState.Loaded)?.asset?.release()
        loadState = GlbLoadState.NotLoaded
    }
}
