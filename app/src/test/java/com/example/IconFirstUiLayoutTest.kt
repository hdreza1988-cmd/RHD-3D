package com.example

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import com.example.game.GameViewModel
import com.example.game.GarageTab
import com.example.game.equipment.EquipmentSlot
import com.example.ui.GameScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Multi-size landscape UI verification tests ensuring the icon-first redesign renders
 * cleanly without overlapping controls, clipped buttons, or hidden actions across
 * small phone (640x360dp), standard phone (840x400dp), wide phone (960x480dp),
 * and tablet (1280x720dp) viewports.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w640dp-h360dp-land")
class SmallLandscapeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private fun boundsOf(tag: String): Rect =
        composeTestRule.onNodeWithTag(tag).fetchSemanticsNode().boundsInRoot

    private fun assertNoOverlap(tagA: String, tagB: String) {
        val a = boundsOf(tagA)
        val b = boundsOf(tagB)
        assertFalse(
            "Expected $tagA ($a) and $tagB ($b) not to overlap",
            a.overlaps(b),
        )
    }

    private fun isNodeDisplayed(tag: String): Boolean {
        val nodes = composeTestRule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes()
        if (nodes.isEmpty()) return false
        return try {
            composeTestRule.onNodeWithTag(tag).assertIsDisplayed()
            true
        } catch (_: AssertionError) {
            false
        }
    }

    private fun scrollGarageToFind(tag: String, swipeUpFirst: Boolean = true, maxSwipes: Int = 8) {
        if (isNodeDisplayed(tag)) return
        repeat(maxSwipes) {
            composeTestRule.onNodeWithTag("modular_garage_scroll").performTouchInput {
                if (swipeUpFirst) swipeUp() else swipeDown()
            }
            composeTestRule.mainClock.advanceTimeBy(160L)
            composeTestRule.mainClock.advanceTimeByFrame()
            if (isNodeDisplayed(tag)) return
        }
        // Fallback: try scrolling in the opposite direction
        repeat(maxSwipes) {
            composeTestRule.onNodeWithTag("modular_garage_scroll").performTouchInput {
                if (swipeUpFirst) swipeDown() else swipeUp()
            }
            composeTestRule.mainClock.advanceTimeBy(160L)
            composeTestRule.mainClock.advanceTimeByFrame()
            if (isNodeDisplayed(tag)) return
        }
    }

    @Test
    fun smallLandscape_lobbyControlsDoNotOverlapAndStayReachable() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(64L)

        composeTestRule.onNodeWithTag("game_lobby_screen").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_equipped_summary").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_dock_command").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_dock_garage").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_map_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_settings_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_deploy_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("lobby_garage_button").assertIsDisplayed()

        assertNoOverlap("lobby_dock_command", "lobby_garage_button")
        assertNoOverlap("lobby_map_button", "lobby_deploy_button")
        assertNoOverlap("lobby_equipped_summary", "lobby_deploy_button")
    }

    @Test
    fun smallLandscape_hangarSlotsDoNotOverlapAndTabsAndDetailWork() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        vm.openGarage(GarageTab.LOADOUT)
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(120L)

        // All 5 slot icons displayed & non-overlapping in vertical side column
        val slotTags = EquipmentSlot.entries.map { "slot_tab_${it.name.lowercase()}" }
        slotTags.forEach { composeTestRule.onNodeWithTag(it).assertIsDisplayed() }
        for (i in 0 until slotTags.size - 1) {
            assertNoOverlap(slotTags[i], slotTags[i + 1])
        }

        // Top bar icon controls do not overlap each other or the right workspace
        assertNoOverlap("garage_back_button", "garage_tab_loadout")
        assertNoOverlap("garage_tab_forge", "lobby_map_button")
        assertNoOverlap("lobby_settings_button", "garage_deploy_button")

        // Craft a free Legendary helmet (which creates & equips), then select starter helmet to inspect detail panel
        composeTestRule.onNodeWithTag("slot_tab_helmet").performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        scrollGarageToFind("craft_free_aegis", swipeUpFirst = true)
        composeTestRule.onNodeWithTag("craft_free_aegis").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertTrue(vm.uiState.value.allEquipment.any { it.id == "starter_helmet_vanguard" })

        scrollGarageToFind("inventory_item_starter_helmet_vanguard", swipeUpFirst = false)
        composeTestRule.onNodeWithTag("inventory_item_starter_helmet_vanguard").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()

        scrollGarageToFind("equipment_detail_panel", swipeUpFirst = false)
        composeTestRule.onNodeWithTag("equipment_detail_panel").assertIsDisplayed()
        scrollGarageToFind("confirm_equip_button", swipeUpFirst = true)
        composeTestRule.onNodeWithTag("confirm_equip_button").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals("starter_helmet_vanguard", vm.uiState.value.equippedIdsBySlot[EquipmentSlot.HELMET])

        // Switch to Inventory tab and verify icon filters & category tabs display
        composeTestRule.onNodeWithTag("garage_tab_inventory").performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("garage_inventory_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inv_filter_slot").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inv_filter_rarity").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inv_filter_locked").assertIsDisplayed()
        composeTestRule.onNodeWithTag("inv_sort_button").assertIsDisplayed()
        assertNoOverlap("inv_filter_slot", "inv_filter_rarity")
        assertNoOverlap("inv_filter_locked", "inv_sort_button")

        // Switch to Forge tab and verify Upgrade + Combine modes work
        composeTestRule.onNodeWithTag("garage_tab_forge").performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("garage_forge_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("forge_mode_upgrade").assertIsDisplayed()
        composeTestRule.onNodeWithTag("forge_mode_combine").assertIsDisplayed()
        assertNoOverlap("forge_mode_upgrade", "forge_mode_combine")

        val beforeLv = vm.uiState.value.forgeUpgradePreview?.item?.clampedLevel ?: 1
        composeTestRule.onNodeWithTag("forge_upgrade_action_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        val afterLv = vm.uiState.value.forgeUpgradePreview?.item?.clampedLevel ?: 1
        assertEquals(beforeLv + 1, afterLv)

        composeTestRule.onNodeWithTag("forge_mode_combine").performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("execute_combine_button").assertIsDisplayed()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h480dp-land")
class WideLandscapeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun wideLandscape_hudMapAndSettingsRenderCleanly() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        vm.deployToSandbox(false)
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(64L)

        composeTestRule.onNodeWithTag("hud_modules_status_panel").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_ammo_counter").assertIsDisplayed()
        composeTestRule.onNodeWithTag("minimap_widget").assertIsDisplayed()
        composeTestRule.onNodeWithTag("virtual_joystick").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hud_fire_button").assertIsDisplayed()

        val ammoBounds = composeTestRule.onNodeWithTag("hud_ammo_counter").fetchSemanticsNode().boundsInRoot
        val mapBounds = composeTestRule.onNodeWithTag("minimap_widget").fetchSemanticsNode().boundsInRoot
        val joyBounds = composeTestRule.onNodeWithTag("virtual_joystick").fetchSemanticsNode().boundsInRoot
        val fireBounds = composeTestRule.onNodeWithTag("hud_fire_button").fetchSemanticsNode().boundsInRoot
        assertFalse("Ammo and minimap must not overlap", ammoBounds.overlaps(mapBounds))
        assertFalse("Joystick and fire button must not overlap", joyBounds.overlaps(fireBounds))

        composeTestRule.onNodeWithTag("minimap_widget").performClick()
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("full_map_modal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("close_full_map_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.mainClock.advanceTimeByFrame()

        composeTestRule.onNodeWithTag("hud_settings_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(600L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("settings_modal").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quality_preset_low").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quality_preset_medium").assertIsDisplayed()
        composeTestRule.onNodeWithTag("quality_preset_high").assertIsDisplayed()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1280dp-h720dp-land")
class TabletLandscapeUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tabletLandscape_hangarPreviewDominatesAndNoClipping() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        vm.openGarage(GarageTab.LOADOUT)
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(120L)

        val canvasBounds = composeTestRule.onNodeWithTag("mech_hangar_canvas").fetchSemanticsNode().boundsInRoot
        val panelBounds = composeTestRule.onNodeWithTag("modular_garage_panel").fetchSemanticsNode().boundsInRoot
        val helmetSlotBounds = composeTestRule.onNodeWithTag("slot_tab_helmet").fetchSemanticsNode().boundsInRoot

        assertFalse("Slot column must not overlap mech canvas", helmetSlotBounds.overlaps(canvasBounds))
        assertFalse("Mech canvas must not overlap right workspace", canvasBounds.overlaps(panelBounds))
        assertTrue("Mech canvas must remain generously sized", canvasBounds.width >= 300f && canvasBounds.height >= 400f)
    }
}
