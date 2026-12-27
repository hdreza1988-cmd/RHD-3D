package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.game.GameViewModel
import com.example.game.settings.GameSettings
import com.example.game.settings.QualityPreset
import com.example.ui.GameScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appName_matchesBrand() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("RHD 2.5D", context.getString(R.string.app_name))
    }

    @Test
    fun hudControls_openPauseSettingsQualityAndFullMap() {
        // Real-time withFrameNanos loop drives the game canvas continuously, so step test clock manually
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        composeTestRule.setContent {
            MyApplicationTheme {
                GameScreen(viewModel = vm)
            }
        }
        composeTestRule.mainClock.advanceTimeBy(64L)

        // Verify primary HUD elements exist
        composeTestRule.onNodeWithTag("game_world_canvas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("virtual_joystick").assertIsDisplayed()
        composeTestRule.onNodeWithTag("minimap_widget").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_interact_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_ammo_counter").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_reload_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_fire_button").assertIsDisplayed()

        // Tapping FIRE manually spawns exactly one projectile bolt and decrements ammo counter
        assertEquals(0, vm.engine.projectiles.activeBoltCount)
        assertEquals(12, vm.uiState.value.currentAmmo)
        composeTestRule.onNodeWithTag("hud_fire_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(32L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(1, vm.engine.projectiles.activeBoltCount)
        assertEquals(11, vm.uiState.value.currentAmmo)

        // Tapping RLD starts weapon reload and refills magazine back to 12
        composeTestRule.onNodeWithTag("hud_reload_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(32L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(true, vm.uiState.value.isReloading)
        repeat(90) {
            vm.onFrame(1f / 60f)
        }
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(false, vm.uiState.value.isReloading)
        assertEquals(12, vm.uiState.value.currentAmmo)

        // Tap minimap -> opens full basin map
        composeTestRule.onNodeWithTag("minimap_widget").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("full_map_modal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("close_full_map_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.mainClock.advanceTimeByFrame()

        // Verify locked Display & Camera settings apply immediately at startup
        assertEquals(35f, vm.uiState.value.settings.cameraAngleDegrees, 0.001f)
        assertEquals(0.99f, vm.uiState.value.settings.cameraZoom, 0.001f)
        assertEquals(QualityPreset.HIGH, vm.uiState.value.settings.qualityPreset)
        assertEquals(35f, vm.engine.projection.pitchDegrees, 0.001f)
        assertEquals(0.99f, vm.engine.projection.zoom, 0.001f)

        // Open settings -> verify only the 3 graphics preset controls are present and all extras are removed
        composeTestRule.onNodeWithTag("hud_settings_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("settings_modal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quality_preset_low").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quality_preset_medium").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quality_preset_high").assertIsDisplayed()
        composeTestRule.onNodeWithTag("locked_settings_panel", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithTag("telemetry_switch").assertDoesNotExist()
        composeTestRule.onNodeWithTag("camera_angle_slider").assertDoesNotExist()
        composeTestRule.onNodeWithTag("camera_zoom_slider").assertDoesNotExist()
        composeTestRule.onNodeWithTag("reset_camera_button").assertDoesNotExist()

        // Selecting each graphics preset updates state without changing locked camera settings
        composeTestRule.onNodeWithTag("quality_preset_low").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(QualityPreset.LOW, vm.uiState.value.settings.qualityPreset)
        assertEquals(GameSettings.LOCKED_CAMERA_ANGLE, vm.uiState.value.settings.cameraAngleDegrees, 0.001f)
        assertEquals(GameSettings.LOCKED_CAMERA_ZOOM, vm.uiState.value.settings.cameraZoom, 0.001f)

        composeTestRule.onNodeWithTag("quality_preset_medium").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(QualityPreset.MEDIUM, vm.uiState.value.settings.qualityPreset)
        assertEquals(GameSettings.LOCKED_CAMERA_ANGLE, vm.uiState.value.settings.cameraAngleDegrees, 0.001f)
        assertEquals(GameSettings.LOCKED_CAMERA_ZOOM, vm.uiState.value.settings.cameraZoom, 0.001f)

        composeTestRule.onNodeWithTag("quality_preset_high").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(QualityPreset.HIGH, vm.uiState.value.settings.qualityPreset)
        assertEquals(GameSettings.LOCKED_CAMERA_ANGLE, vm.uiState.value.settings.cameraAngleDegrees, 0.001f)
        assertEquals(GameSettings.LOCKED_CAMERA_ZOOM, vm.uiState.value.settings.cameraZoom, 0.001f)

        composeTestRule.onNodeWithTag("settings_done_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.mainClock.advanceTimeByFrame()

        // Pause -> Resume flow preserves locked camera settings
        composeTestRule.onNodeWithTag("hud_pause_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("pause_overlay").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pause_resume_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(false, vm.uiState.value.isPaused)
        assertEquals(35f, vm.uiState.value.settings.cameraAngleDegrees, 0.001f)
        assertEquals(0.99f, vm.uiState.value.settings.cameraZoom, 0.001f)
        assertEquals(QualityPreset.HIGH, vm.uiState.value.settings.qualityPreset)
        assertEquals(35f, vm.engine.projection.pitchDegrees, 0.001f)
        assertEquals(0.99f, vm.engine.projection.zoom, 0.001f)

        // Fresh restart keeps defaults identical
        val restartedVm = GameViewModel()
        assertEquals(35f, restartedVm.uiState.value.settings.cameraAngleDegrees, 0.001f)
        assertEquals(0.99f, restartedVm.uiState.value.settings.cameraZoom, 0.001f)
        assertEquals(QualityPreset.HIGH, restartedVm.uiState.value.settings.qualityPreset)
        assertEquals(35f, restartedVm.engine.projection.pitchDegrees, 0.001f)
        assertEquals(0.99f, restartedVm.engine.projection.zoom, 0.001f)
    }
}
