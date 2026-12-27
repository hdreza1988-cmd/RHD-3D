package com.example.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.game.GameViewModel
import com.example.game.settings.GameSettings
import com.example.ui.hud.DiscoveryDialog
import com.example.ui.hud.GameHud
import com.example.ui.hud.PauseOverlay
import com.example.ui.minimap.FullMapModal
import com.example.ui.settings.SettingsOverlay

/**
 * Main playable RHD 2.5D Prototype screen hosting the full-bleed procedural Canvas
 * driven by a steady frame loop and layered with crisp screen-space Compose HUD overlays.
 */
@Composable
fun GameScreen(
    viewModel: GameViewModel,
    modifier: Modifier = Modifier,
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val density = LocalDensity.current.density

    // Smooth monotonic frame loop synced with display vsync
    LaunchedEffect(viewModel) {
        var lastNanos = 0L
        while (true) {
            withFrameNanos { now ->
                if (lastNanos != 0L) {
                    val dt = ((now - lastNanos) / 1_000_000_000f).coerceIn(0f, 0.05f)
                    viewModel.onFrame(dt)
                }
                lastNanos = now
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // Isolated Canvas composable reading fast frameTick without recomposing HUD
        DesertWorldCanvas(
            viewModel = viewModel,
            density = density,
            modifier = Modifier
                .fillMaxSize()
                .testTag("game_world_canvas"),
        )

        // Screen-space controls, compass, minimap, pause & settings triggers
        GameHud(
            world = viewModel.engine.world,
            state = uiState,
            onJoystickChange = viewModel::onJoystickChange,
            onInteractClick = viewModel::onInteractPressed,
            onFireClick = viewModel::onFirePressed,
            onReloadClick = viewModel::onReloadPressed,
            onPauseClick = viewModel::togglePause,
            onSettingsClick = viewModel::openSettings,
            onMinimapClick = viewModel::openFullMap,
        )

        // Pause Overlay
        AnimatedVisibility(
            visible = uiState.isPaused && !uiState.isSettingsOpen && !uiState.isFullMapOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            PauseOverlay(
                onResume = viewModel::resumeGame,
                onOpenSettings = viewModel::openSettings,
                onResetPlayer = viewModel::resetPlayerToSpawn,
            )
        }

        // Settings Modal
        AnimatedVisibility(
            visible = uiState.isSettingsOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            SettingsOverlay(
                settings = uiState.settings,
                onQualityChange = viewModel::updateQualityPreset,
                onClose = viewModel::closeSettings,
            )
        }

        // Full Desert Basin Map Modal
        AnimatedVisibility(
            visible = uiState.isFullMapOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            FullMapModal(
                world = viewModel.engine.world,
                playerX = uiState.playerX,
                playerY = uiState.playerY,
                facingAngleRad = uiState.facingAngleRad,
                hasDiscoveredCairn = uiState.hasDiscoveredCairn,
                onClose = viewModel::closeFullMap,
            )
        }

        // Interactive Discovery Point Modal
        AnimatedVisibility(
            visible = uiState.isDiscoveryDialogOpen,
            enter = fadeIn(),
            exit = fadeOut(),
        ) {
            DiscoveryDialog(
                onAcknowledge = viewModel::dismissDiscoveryDialog,
            )
        }
    }
}

@Composable
private fun DesertWorldCanvas(
    viewModel: GameViewModel,
    density: Float,
    modifier: Modifier = Modifier,
) {
    val frameTick by viewModel.frameTick.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    Canvas(modifier = modifier) {
        // Reading frameTick invalidates only this draw phase each frame
        @Suppress("UNUSED_VARIABLE")
        val tick = frameTick
        val engine = viewModel.engine

        engine.projection.configure(
            viewportWidth = size.width,
            viewportHeight = size.height,
            density = density,
            pitchDegrees = GameSettings.LOCKED_CAMERA_ANGLE,
            zoom = GameSettings.LOCKED_CAMERA_ZOOM,
            cameraX = engine.camera.x,
            cameraY = engine.camera.y,
        )

        drawIntoCanvas { composeCanvas ->
            val stats = viewModel.renderer.render(
                canvas = composeCanvas.nativeCanvas,
                world = engine.world,
                proj = engine.projection,
                particles = engine.particles,
                projectiles = engine.projectiles,
                wildlife = engine.wildlife,
                playerX = engine.playerX,
                playerY = engine.playerY,
                playerPose = engine.currentPose,
                isDiscovered = engine.isDiscoveryComplete,
                canInteractWithDiscovery = engine.canInteractWithDiscovery,
                quality = uiState.settings.qualityPreset,
                timeSec = engine.elapsedTimeSec,
                dayNight = engine.dayNight,
            )
            viewModel.reportRenderStats(stats)
        }
    }
}
