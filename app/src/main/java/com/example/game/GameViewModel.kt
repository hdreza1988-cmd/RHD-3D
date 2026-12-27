package com.example.game

import androidx.lifecycle.ViewModel
import com.example.game.character.FacingDirection8
import com.example.game.character.LocomotionState
import com.example.game.render.RenderStats
import com.example.game.render.WorldRenderer
import com.example.game.settings.GameSettings
import com.example.game.settings.QualityPreset
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlin.math.roundToInt

/**
 * Throttled HUD snapshot emitted to Jetpack Compose overlays so the game Canvas
 * runs smoothly at display refresh rate without triggering heavy full-screen recompositions.
 */
data class GameUiState(
    val isPaused: Boolean = false,
    val isSettingsOpen: Boolean = false,
    val isFullMapOpen: Boolean = false,
    val isDiscoveryDialogOpen: Boolean = false,
    val hasDiscoveredCairn: Boolean = false,
    val canInteract: Boolean = false,
    val playerX: Float = 0f,
    val playerY: Float = 4.5f,
    val facingAngleRad: Float = (-Math.PI * 0.5).toFloat(),
    val facing8: FacingDirection8 = FacingDirection8.N,
    val locomotion: LocomotionState = LocomotionState.IDLE,
    val currentAmmo: Int = 12,
    val magazineCapacity: Int = 12,
    val isReloading: Boolean = false,
    val reloadProgress: Float = 0f,
    val fps: Int = 60,
    val renderStats: RenderStats = RenderStats(),
    val settings: GameSettings = GameSettings(),
)

class GameViewModel : ViewModel() {

    val engine = GameEngine()
    val renderer = WorldRenderer()

    private val _uiState = MutableStateFlow(
        GameUiState(
            playerX = engine.playerX,
            playerY = engine.playerY,
            facingAngleRad = engine.currentPose.facingAngleRad,
            facing8 = engine.currentPose.facing8,
            currentAmmo = engine.currentAmmo,
            magazineCapacity = engine.magazineCapacity,
        )
    )
    val uiState: StateFlow<GameUiState> = _uiState.asStateFlow()

    // Lightweight frame counter for Canvas invalidation tick
    private val _frameTick = MutableStateFlow(0L)
    val frameTick: StateFlow<Long> = _frameTick.asStateFlow()

    private var uiSyncAccumulator = 0f
    private var fpsAccumTime = 0f
    private var fpsFrameCount = 0
    private var currentFps = 60
    private var lastRenderStats = RenderStats()

    val isSimulationActive: Boolean
        get() {
            val s = _uiState.value
            return !s.isPaused && !s.isSettingsOpen && !s.isFullMapOpen && !s.isDiscoveryDialogOpen
        }

    fun onFrame(dt: Float) {
        if (!isSimulationActive) {
            return
        }
        engine.step(dt)
        _frameTick.value = _frameTick.value + 1L

        fpsAccumTime += dt
        fpsFrameCount++
        if (fpsAccumTime >= 0.45f) {
            currentFps = (fpsFrameCount / fpsAccumTime).roundToInt().coerceIn(1, 144)
            fpsAccumTime = 0f
            fpsFrameCount = 0
        }

        uiSyncAccumulator += dt
        if (uiSyncAccumulator >= 0.08f) {
            uiSyncAccumulator = 0f
            syncHudSnapshot()
        }
    }

    fun reportRenderStats(stats: RenderStats) {
        lastRenderStats = stats
    }

    fun onJoystickChange(dx: Float, dy: Float) {
        engine.setJoystickInput(dx, dy)
    }

    fun onInteractPressed() {
        if (engine.triggerDiscovery()) {
            _uiState.update {
                it.copy(
                    hasDiscoveredCairn = true,
                    isDiscoveryDialogOpen = true,
                )
            }
            engine.setJoystickInput(0f, 0f)
        }
    }

    fun onFirePressed() {
        val fired = engine.fire()
        if (fired) {
            _frameTick.value = _frameTick.value + 1L
        }
        syncHudSnapshot()
    }

    fun onReloadPressed() {
        if (engine.reload()) {
            _frameTick.value = _frameTick.value + 1L
            syncHudSnapshot()
        }
    }

    fun dismissDiscoveryDialog() {
        _uiState.update { it.copy(isDiscoveryDialogOpen = false) }
    }

    fun togglePause() {
        engine.setJoystickInput(0f, 0f)
        _uiState.update {
            it.copy(
                isPaused = !it.isPaused,
                isSettingsOpen = false,
                isFullMapOpen = false,
            )
        }
    }

    fun resumeGame() {
        _uiState.update {
            it.copy(
                isPaused = false,
                isSettingsOpen = false,
                isFullMapOpen = false,
                isDiscoveryDialogOpen = false,
            )
        }
    }

    fun openSettings() {
        engine.setJoystickInput(0f, 0f)
        _uiState.update { it.copy(isSettingsOpen = true, isFullMapOpen = false) }
    }

    fun closeSettings() {
        _uiState.update { it.copy(isSettingsOpen = false) }
    }

    fun openFullMap() {
        engine.setJoystickInput(0f, 0f)
        _uiState.update { it.copy(isFullMapOpen = true, isSettingsOpen = false) }
    }

    fun closeFullMap() {
        _uiState.update { it.copy(isFullMapOpen = false) }
    }

    fun resetPlayerToSpawn() {
        engine.resetPlayerToSpawn()
        _frameTick.value = _frameTick.value + 1L
        _uiState.update {
            it.copy(
                isPaused = false,
                isFullMapOpen = false,
                isSettingsOpen = false,
                playerX = engine.playerX,
                playerY = engine.playerY,
                facingAngleRad = engine.currentPose.facingAngleRad,
                facing8 = engine.currentPose.facing8,
                locomotion = engine.currentPose.locomotion,
                currentAmmo = engine.currentAmmo,
                magazineCapacity = engine.magazineCapacity,
                isReloading = engine.isReloading,
                reloadProgress = engine.reloadProgress,
                canInteract = engine.canInteractWithDiscovery,
            )
        }
    }

    fun updateQualityPreset(preset: QualityPreset) {
        _uiState.update { it.copy(settings = it.settings.copy(qualityPreset = preset)) }
        _frameTick.value = _frameTick.value + 1L
    }

    private fun syncHudSnapshot() {
        _uiState.update {
            it.copy(
                playerX = engine.playerX,
                playerY = engine.playerY,
                facingAngleRad = engine.currentPose.facingAngleRad,
                facing8 = engine.currentPose.facing8,
                locomotion = engine.currentPose.locomotion,
                currentAmmo = engine.currentAmmo,
                magazineCapacity = engine.magazineCapacity,
                isReloading = engine.isReloading,
                reloadProgress = engine.reloadProgress,
                canInteract = engine.canInteractWithDiscovery,
                hasDiscoveredCairn = engine.isDiscoveryComplete,
                fps = currentFps,
                renderStats = lastRenderStats,
            )
        }
    }
}
