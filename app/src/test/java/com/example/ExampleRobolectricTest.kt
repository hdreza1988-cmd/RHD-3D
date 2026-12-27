package com.example

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ApplicationProvider
import com.example.game.GameSessionStage
import com.example.game.GameViewModel
import com.example.game.character.ArmAttachment
import com.example.game.character.ArmorPlating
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
@Config(sdk = [36], qualifiers = "w840dp-h400dp-land")
class ExampleRobolectricTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun appName_matchesBrand() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("RHD 2.5D", context.getString(R.string.app_name))
    }

    @Test
    fun lobbyDeployAndHudControls_openPauseSettingsQualityAndFullMap() {
        // Real-time withFrameNanos loop drives the game canvas continuously, so step test clock manually
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        composeTestRule.setContent {
            MyApplicationTheme {
                GameScreen(viewModel = vm)
            }
        }
        composeTestRule.mainClock.advanceTimeBy(64L)

        // App starts in the integrated Desert Outpost Lobby main screen
        assertEquals(GameSessionStage.LOBBY, vm.uiState.value.sessionStage)
        composeTestRule.onNodeWithTag("game_lobby_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mech_hangar_canvas").assertIsDisplayed()
        composeTestRule.onNode(hasText("RHD")).assertIsDisplayed()
        composeTestRule.onNode(hasText("v${vm.uiState.value.gameVersionName}")).assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_equipped_summary").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_dock_command").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_dock_garage").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_garage_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_deploy_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_map_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_settings_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hangar_rotate_right_button").assertIsDisplayed()

        // 3-segment quick arm selector in COMBAT OPERATIONS updates loadout immediately, then reset to default
        composeTestRule.onNodeWithTag("lobby_quick_arm_twin_plasma_lance").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(ArmAttachment.TWIN_PLASMA_LANCE, vm.uiState.value.mechLoadout.armAttachment)

        composeTestRule.onNodeWithTag("lobby_quick_arm_heavy_siege_gauntlet").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(ArmAttachment.HEAVY_SIEGE_GAUNTLET, vm.uiState.value.mechLoadout.armAttachment)

        composeTestRule.onNodeWithTag("lobby_quick_arm_rotary_autocannon").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(ArmAttachment.ROTARY_AUTOCANNON, vm.uiState.value.mechLoadout.armAttachment)

        // Dock rotate button works smoothly without leaving Lobby
        composeTestRule.onNodeWithTag("hangar_rotate_right_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(64L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(GameSessionStage.LOBBY, vm.uiState.value.sessionStage)

        // Deploy from Lobby into the Sandbox
        composeTestRule.onNodeWithTag("lobby_deploy_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(400L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(GameSessionStage.SANDBOX, vm.uiState.value.sessionStage)

        // Verify primary HUD elements + Top-Left Equipped Modules Visual Status Panel exist
        composeTestRule.onNodeWithTag("game_world_canvas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_modules_status_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_status_arm_module").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_status_armor_module").assertIsDisplayed()
        composeTestRule.onNodeWithTag("virtual_joystick").assertIsDisplayed()
        composeTestRule.onNodeWithTag("minimap_widget").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_interact_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_ammo_counter").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_reload_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_fire_button").assertIsDisplayed()

        // Tapping FIRE manually spawns exactly one projectile bolt and decrements ammo counter
        assertEquals(0, vm.engine.projectiles.activeBoltCount)
        assertEquals(24, vm.uiState.value.currentAmmo)
        composeTestRule.onNodeWithTag("hud_fire_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(32L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(1, vm.engine.projectiles.activeBoltCount)
        assertEquals(23, vm.uiState.value.currentAmmo)

        // Tapping RLD starts weapon reload and refills magazine back to 24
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
        assertEquals(24, vm.uiState.value.currentAmmo)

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
        composeTestRule.onNodeWithTag("pause_garage_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("pause_lobby_button").assertIsDisplayed()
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
        assertEquals(GameSessionStage.LOBBY, restartedVm.uiState.value.sessionStage)
        assertEquals(35f, restartedVm.uiState.value.settings.cameraAngleDegrees, 0.001f)
        assertEquals(0.99f, restartedVm.uiState.value.settings.cameraZoom, 0.001f)
        assertEquals(QualityPreset.HIGH, restartedVm.uiState.value.settings.qualityPreset)
        assertEquals(35f, restartedVm.engine.projection.pitchDegrees, 0.001f)
        assertEquals(0.99f, restartedVm.engine.projection.zoom, 0.001f)
    }

    @Test
    fun modularGarage_swapsModulesBetweenSessionsAndUpdatesTopLeftHudStatusPanel() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        composeTestRule.setContent {
            MyApplicationTheme {
                GameScreen(viewModel = vm)
            }
        }
        composeTestRule.mainClock.advanceTimeBy(64L)

        // Open Modular Garage directly from the Lobby
        composeTestRule.onNodeWithTag("lobby_garage_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(GameSessionStage.GARAGE, vm.uiState.value.sessionStage)
        composeTestRule.onNodeWithTag("modular_garage_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("modular_garage_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mech_hangar_canvas").assertIsDisplayed()

        // Open labeled RIG modules view inside the Equipment Browser to swap weapon & armor tiers
        composeTestRule.onNodeWithTag("equipment_modules_toggle").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()

        // Verify all arm & armor upgrade schematic buttons are immediately visible
        composeTestRule.onNodeWithTag("garage_arm_rotary_autocannon").assertIsDisplayed()
        composeTestRule.onNodeWithTag("garage_arm_twin_plasma_lance").assertIsDisplayed()
        composeTestRule.onNodeWithTag("garage_arm_heavy_siege_gauntlet").assertIsDisplayed()
        composeTestRule.onNodeWithTag("garage_armor_standard_chassis").assertIsDisplayed()
        composeTestRule.onNodeWithTag("garage_armor_reinforced_bulwark").assertIsDisplayed()
        composeTestRule.onNodeWithTag("garage_armor_juggernaut_siege").assertIsDisplayed()

        // Equip Twin Plasma Lance + Reinforced Bulwark
        composeTestRule.onNodeWithTag("garage_arm_twin_plasma_lance").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(ArmAttachment.TWIN_PLASMA_LANCE, vm.uiState.value.mechLoadout.armAttachment)
        assertEquals(14, vm.uiState.value.magazineCapacity)

        composeTestRule.onNodeWithTag("garage_armor_reinforced_bulwark").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(ArmorPlating.REINFORCED_BULWARK, vm.uiState.value.mechLoadout.armorPlating)

        // Deploy to Sandbox and verify Top-Left HUD Module Status Panel reflects equipped modules
        composeTestRule.onNodeWithTag("garage_deploy_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(GameSessionStage.SANDBOX, vm.uiState.value.sessionStage)
        composeTestRule.onNodeWithTag("hud_modules_status_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_status_arm_module").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_status_armor_module").assertIsDisplayed()
        composeTestRule.onNode(androidx.compose.ui.test.hasContentDescription("PLASMA LANCE", substring = true)).assertIsDisplayed()
        composeTestRule.onNode(androidx.compose.ui.test.hasContentDescription("BULWARK II", substring = true)).assertIsDisplayed()

        // Pause between sessions -> return to Modular Garage -> swap to Heavy Siege Gauntlet & Juggernaut Siege
        composeTestRule.onNodeWithTag("hud_pause_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("pause_garage_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(GameSessionStage.GARAGE, vm.uiState.value.sessionStage)
        composeTestRule.onNodeWithTag("equipment_modules_toggle").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()

        composeTestRule.onNodeWithTag("garage_arm_heavy_siege_gauntlet").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("garage_armor_juggernaut_siege").performClick()
        composeTestRule.mainClock.advanceTimeBy(120L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(ArmAttachment.HEAVY_SIEGE_GAUNTLET, vm.uiState.value.mechLoadout.armAttachment)
        assertEquals(ArmorPlating.JUGGERNAUT_SIEGE, vm.uiState.value.mechLoadout.armorPlating)

        // Back to Lobby verifies Resume Patrol state, then Deploy reflects updated HUD Status Panel
        composeTestRule.onNodeWithTag("garage_back_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(GameSessionStage.LOBBY, vm.uiState.value.sessionStage)
        composeTestRule.onNodeWithTag("lobby_restart_patrol_button").assertIsDisplayed()

        composeTestRule.onNodeWithTag("lobby_deploy_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(500L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNode(androidx.compose.ui.test.hasContentDescription("SIEGE CANNON", substring = true)).assertIsDisplayed()
        composeTestRule.onNode(androidx.compose.ui.test.hasContentDescription("JUGGERNAUT III", substring = true)).assertIsDisplayed()
    }

    @Test
    fun mainActivity_configuresImmersiveHiddenSystemBars() {
        val controller = org.robolectric.Robolectric.buildActivity(MainActivity::class.java)
            .create()
            .resume()
        val activity = controller.get()
        val insetsController = androidx.core.view.WindowCompat.getInsetsController(
            activity.window,
            activity.window.decorView,
        )
        assertEquals(
            androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE,
            insetsController.systemBarsBehavior,
        )
        activity.onWindowFocusChanged(true)
        assertEquals(
            androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE,
            insetsController.systemBarsBehavior,
        )
        controller.pause().stop().destroy()
    }
}
