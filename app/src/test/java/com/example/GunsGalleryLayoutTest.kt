package com.example

import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.assertContentDescriptionContains
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.test.swipeUp
import com.example.game.GameViewModel
import com.example.game.GarageTab
import com.example.game.weapon.MechWeaponCatalog
import com.example.ui.GameScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private fun assertGunsNoOverlap(rule: ComposeContentTestRule, tagA: String, tagB: String) {
    val a: Rect = rule.onNodeWithTag(tagA).fetchSemanticsNode().boundsInRoot
    val b: Rect = rule.onNodeWithTag(tagB).fetchSemanticsNode().boundsInRoot
    assertFalse("Expected $tagA ($a) and $tagB ($b) not to overlap", a.overlaps(b))
}

private fun scrollGunsToFind(
    rule: ComposeContentTestRule,
    tag: String,
    maxSwipes: Int = 12,
) {
    fun displayed(): Boolean {
        if (rule.onAllNodes(hasTestTag(tag)).fetchSemanticsNodes().isEmpty()) return false
        return try {
            rule.onNodeWithTag(tag).assertIsDisplayed()
            true
        } catch (_: AssertionError) {
            false
        }
    }
    if (displayed()) return
    repeat(maxSwipes) {
        rule.onNodeWithTag("guns_grid").performTouchInput { swipeUp() }
        rule.mainClock.advanceTimeBy(600L)
        rule.mainClock.advanceTimeByFrame()
        if (displayed()) return
    }
    repeat(maxSwipes) {
        rule.onNodeWithTag("guns_grid").performTouchInput { swipeDown() }
        rule.mainClock.advanceTimeBy(600L)
        rule.mainClock.advanceTimeByFrame()
        if (displayed()) return
    }
}

private fun scrollRowToFind(
    rule: ComposeContentTestRule,
    rowTag: String,
    itemTag: String,
    maxSwipes: Int = 8,
) {
    fun displayed(): Boolean {
        if (rule.onAllNodes(hasTestTag(itemTag)).fetchSemanticsNodes().isEmpty()) return false
        return try {
            rule.onNodeWithTag(itemTag).assertIsDisplayed()
            true
        } catch (_: AssertionError) {
            false
        }
    }
    if (displayed()) return
    repeat(maxSwipes) {
        rule.onNodeWithTag(rowTag).performTouchInput { swipeLeft() }
        rule.mainClock.advanceTimeBy(400L)
        rule.mainClock.advanceTimeByFrame()
        if (displayed()) return
    }
    repeat(maxSwipes) {
        rule.onNodeWithTag(rowTag).performTouchInput { swipeRight() }
        rule.mainClock.advanceTimeBy(400L)
        rule.mainClock.advanceTimeByFrame()
        if (displayed()) return
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w640dp-h360dp-land")
class GunsGallerySmallLandscapeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun smallLandscape_all5TabsAndGunsPreviewRevertConfirmDeployWorkWithoutOverlap() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        vm.openGarage(GarageTab.GUNS)
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(160L)
        composeTestRule.mainClock.advanceTimeByFrame()

        // All 5 top-bar tabs fit cleanly without overlap on compact 640x360dp phone
        assertGunsNoOverlap(composeTestRule, "garage_back_button", "garage_tab_loadout")
        assertGunsNoOverlap(composeTestRule, "garage_tab_loadout", "garage_tab_inventory")
        assertGunsNoOverlap(composeTestRule, "garage_tab_inventory", "garage_tab_forge")
        assertGunsNoOverlap(composeTestRule, "garage_tab_forge", "garage_tab_cosmetics")
        assertGunsNoOverlap(composeTestRule, "garage_tab_cosmetics", "garage_tab_guns")
        assertGunsNoOverlap(composeTestRule, "garage_tab_guns", "lobby_map_button")
        assertGunsNoOverlap(composeTestRule, "lobby_settings_button", "garage_deploy_button")

        // Core Guns panel & live mech turntable do not overlap
        composeTestRule.onNodeWithTag("garage_guns_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("guns_grid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gun_filter_all").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gun_confirm_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gun_confirm_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mech_hangar_canvas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("weapon_preview_badge").assertIsDisplayed()

        assertGunsNoOverlap(composeTestRule, "mech_hangar_canvas", "garage_guns_root")
        assertGunsNoOverlap(composeTestRule, "weapon_preview_badge", "hangar_rotate_left_button")
        assertGunsNoOverlap(composeTestRule, "guns_grid", "gun_confirm_bar")

        // Interactive Radar / Bar archetype comparison chart works cleanly in compact layout
        composeTestRule.onNodeWithTag("gun_archetype_chart").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gun_chart_canvas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gun_archetype_chart").assertContentDescriptionContains("RADAR comparison", substring = true)
        composeTestRule.onNodeWithTag("gun_chart_mode_toggle").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("gun_archetype_chart").assertContentDescriptionContains("BAR comparison", substring = true)
        scrollRowToFind(composeTestRule, "gun_chart_controls_row", "gun_chart_arch_sniper")
        composeTestRule.onNodeWithTag("gun_chart_arch_sniper").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("gun_archetype_chart").assertContentDescriptionContains("vs Sniper average", substring = true)
        scrollRowToFind(composeTestRule, "gun_chart_controls_row", "gun_chart_mode_toggle")
        composeTestRule.onNodeWithTag("gun_chart_mode_toggle").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()

        // Preview W-02 without altering confirmed gun
        composeTestRule.onNodeWithTag("gun_card_gun_02_dust_viper").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals("gun_02_dust_viper", vm.uiState.value.previewWeaponId)
        assertEquals(MechWeaponCatalog.DEFAULT_ID, vm.uiState.value.confirmedWeaponId)

        // Revert clears unconfirmed preview
        composeTestRule.onNodeWithTag("gun_revert_button").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertNull(vm.uiState.value.previewWeaponId)

        // Filter to Laser (6 models), preview W-12, confirm equip, and deploy
        composeTestRule.onNodeWithTag("gun_filter_laser").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()

        scrollGunsToFind(composeTestRule, "gun_card_gun_12_nova_prism")
        val gridBounds = composeTestRule.onNodeWithTag("guns_grid").fetchSemanticsNode().boundsInRoot
        val cardBounds = composeTestRule.onNodeWithTag("gun_card_gun_12_nova_prism").fetchSemanticsNode().boundsInRoot
        composeTestRule.onNodeWithTag("gun_card_gun_12_nova_prism").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals(
            "card=$cardBounds grid=$gridBounds filter=${composeTestRule.onAllNodes(hasTestTag("gun_card_gun_01_loader_rotary")).fetchSemanticsNodes().size}",
            "gun_12_nova_prism",
            vm.uiState.value.previewWeaponId,
        )

        composeTestRule.onNodeWithTag("gun_confirm_button").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals("gun_12_nova_prism", vm.uiState.value.confirmedWeaponId)
        assertEquals("gun_12_nova_prism", vm.engine.mechLoadout.weaponId)

        composeTestRule.onNodeWithTag("garage_deploy_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals("gun_12_nova_prism", vm.engine.mechLoadout.weaponId)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w840dp-h400dp-land")
class GunsGalleryStandardLandscapeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun standardLandscape_gunsTabShowsSplitAndReachesW30() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        vm.openGarage(GarageTab.GUNS)
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(160L)
        composeTestRule.mainClock.advanceTimeByFrame()

        assertGunsNoOverlap(composeTestRule, "mech_hangar_canvas", "garage_guns_root")
        assertGunsNoOverlap(composeTestRule, "guns_grid", "gun_confirm_bar")
        assertGunsNoOverlap(composeTestRule, "weapon_preview_badge", "hangar_rotate_left_button")
        assertGunsNoOverlap(composeTestRule, "garage_tab_guns", "lobby_map_button")

        composeTestRule.onNodeWithTag("gun_archetype_chart").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gun_chart_mode_toggle").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        scrollRowToFind(composeTestRule, "gun_chart_controls_row", "gun_chart_arch_scatter")
        composeTestRule.onNodeWithTag("gun_chart_arch_scatter").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("gun_archetype_chart").assertContentDescriptionContains("BAR comparison", substring = true)
        composeTestRule.onNodeWithTag("gun_archetype_chart").assertContentDescriptionContains("Shotgun average", substring = true)

        scrollGunsToFind(composeTestRule, "gun_card_gun_30_apex_shredder")
        composeTestRule.onNodeWithTag("gun_card_gun_30_apex_shredder").assertIsDisplayed()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h480dp-land")
class GunsGalleryWideLandscapeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun wideLandscape_gunsTabLayoutAndRailgunFilterWork() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        vm.openGarage(GarageTab.GUNS)
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(160L)
        composeTestRule.mainClock.advanceTimeByFrame()

        assertGunsNoOverlap(composeTestRule, "mech_hangar_canvas", "garage_guns_root")
        assertGunsNoOverlap(composeTestRule, "guns_grid", "gun_confirm_bar")
        composeTestRule.onNodeWithTag("gun_filter_sniper").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("gun_card_gun_13_bastion_twin").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gun_card_gun_18_titan_doomsday").assertIsDisplayed()

        composeTestRule.onNodeWithTag("gun_filter_magazine").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("gun_card_gun_19_gauss_mark1").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gun_card_gun_24_horizon_zero").assertIsDisplayed()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1280dp-h720dp-land")
class GunsGalleryTabletLandscapeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tabletLandscape_gunsTabAll5TabsAndGridNoOverlap() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        vm.openGarage(GarageTab.GUNS)
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(160L)
        composeTestRule.mainClock.advanceTimeByFrame()

        assertGunsNoOverlap(composeTestRule, "garage_tab_cosmetics", "garage_tab_guns")
        assertGunsNoOverlap(composeTestRule, "garage_tab_guns", "lobby_map_button")
        assertGunsNoOverlap(composeTestRule, "mech_hangar_canvas", "garage_guns_root")
        assertGunsNoOverlap(composeTestRule, "guns_grid", "gun_confirm_bar")
        composeTestRule.onNodeWithTag("gun_archetype_chart").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gun_chart_mode_toggle").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gun_card_gun_01_loader_rotary").assertIsDisplayed()
        composeTestRule.onNodeWithTag("gun_card_gun_15_anvil_howitzer").assertIsDisplayed()
    }
}
