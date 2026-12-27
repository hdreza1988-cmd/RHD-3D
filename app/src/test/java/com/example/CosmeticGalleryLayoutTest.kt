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
import com.example.game.cosmetic.MechCosmeticCatalog
import com.example.ui.GameScreen
import com.example.ui.theme.MyApplicationTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private fun assertNoOverlap(rule: androidx.compose.ui.test.junit4.ComposeContentTestRule, tagA: String, tagB: String) {
    val a: Rect = rule.onNodeWithTag(tagA).fetchSemanticsNode().boundsInRoot
    val b: Rect = rule.onNodeWithTag(tagB).fetchSemanticsNode().boundsInRoot
    assertFalse("Expected $tagA ($a) and $tagB ($b) not to overlap", a.overlaps(b))
}

private fun scrollCosmeticsToFind(
    rule: androidx.compose.ui.test.junit4.ComposeContentTestRule,
    tag: String,
    maxSwipes: Int = 10,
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
        rule.onNodeWithTag("cosmetics_grid").performTouchInput { swipeUp() }
        rule.mainClock.advanceTimeBy(160L)
        rule.mainClock.advanceTimeByFrame()
        if (displayed()) return
    }
    repeat(maxSwipes) {
        rule.onNodeWithTag("cosmetics_grid").performTouchInput { swipeDown() }
        rule.mainClock.advanceTimeBy(160L)
        rule.mainClock.advanceTimeByFrame()
        if (displayed()) return
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w640dp-h360dp-land")
class CosmeticGallerySmallLandscapeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun smallLandscape_cosmeticsGalleryPreviewRevertConfirmAndDeployWorkWithoutOverlap() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        vm.openGarage(GarageTab.COSMETICS)
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(160L)
        composeTestRule.mainClock.advanceTimeByFrame()

        // Top bar tabs do not overlap on compact 640x360dp landscape phone
        assertNoOverlap(composeTestRule, "garage_back_button", "garage_tab_loadout")
        assertNoOverlap(composeTestRule, "garage_tab_loadout", "garage_tab_inventory")
        assertNoOverlap(composeTestRule, "garage_tab_inventory", "garage_tab_forge")
        assertNoOverlap(composeTestRule, "garage_tab_forge", "garage_tab_cosmetics")
        assertNoOverlap(composeTestRule, "garage_tab_cosmetics", "lobby_map_button")
        assertNoOverlap(composeTestRule, "lobby_settings_button", "garage_deploy_button")

        // Core gallery elements & live turntable canvas do not overlap
        composeTestRule.onNodeWithTag("garage_cosmetics_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cosmetics_grid").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cosmetic_filter_all").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cosmetic_confirm_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cosmetic_confirm_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mech_hangar_canvas").assertIsDisplayed()
        composeTestRule.onNodeWithTag("cosmetic_preview_badge").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hangar_rotate_left_button").assertIsDisplayed()
        composeTestRule.onNodeWithTag("hangar_rotate_right_button").assertIsDisplayed()

        assertNoOverlap(composeTestRule, "mech_hangar_canvas", "garage_cosmetics_root")
        assertNoOverlap(composeTestRule, "cosmetic_preview_badge", "hangar_rotate_left_button")
        assertNoOverlap(composeTestRule, "hangar_rotate_left_button", "hangar_rotate_right_button")
        assertNoOverlap(composeTestRule, "cosmetics_grid", "cosmetic_confirm_bar")

        // Rotation buttons respond without error
        composeTestRule.onNodeWithTag("hangar_rotate_left_button").performClick()
        composeTestRule.onNodeWithTag("hangar_rotate_right_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()

        // Tap card M-02 to preview (must NOT change confirmed selection)
        val previewTag = "cosmetic_card_cos_02_dust_mule"
        scrollCosmeticsToFind(composeTestRule, previewTag)
        composeTestRule.onNodeWithTag(previewTag).assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()

        assertEquals("cos_02_dust_mule", vm.uiState.value.previewCosmeticId)
        assertEquals(MechCosmeticCatalog.DEFAULT_ID, vm.uiState.value.confirmedCosmeticId)
        assertEquals(MechCosmeticCatalog.DEFAULT_ID, vm.engine.mechLoadout.cosmeticId)

        // Revert button clears unconfirmed preview
        composeTestRule.onNodeWithTag("cosmetic_revert_button").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertNull(vm.uiState.value.previewCosmeticId)

        // Filter to Mythic tier, preview M-30, confirm, and deploy to sandbox
        composeTestRule.onNodeWithTag("cosmetic_filter_mythic").performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()

        val mythicTag = "cosmetic_card_cos_30_prototype_zero"
        scrollCosmeticsToFind(composeTestRule, mythicTag)
        composeTestRule.onNodeWithTag(mythicTag).assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()

        composeTestRule.onNodeWithTag("cosmetic_confirm_button").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals("cos_30_prototype_zero", vm.uiState.value.confirmedCosmeticId)
        assertEquals("cos_30_prototype_zero", vm.engine.mechLoadout.cosmeticId)

        composeTestRule.onNodeWithTag("garage_deploy_button").performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        assertEquals("cos_30_prototype_zero", vm.engine.mechLoadout.cosmeticId)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w840dp-h400dp-land")
class CosmeticGalleryStandardLandscapeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun standardLandscape_cosmeticsGalleryShowsCleanSplitAndNoOverlap() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        vm.openGarage(GarageTab.COSMETICS)
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(160L)
        composeTestRule.mainClock.advanceTimeByFrame()

        composeTestRule.onNodeWithTag("garage_cosmetics_root").assertIsDisplayed()
        composeTestRule.onNodeWithTag("mech_hangar_canvas").assertIsDisplayed()
        assertNoOverlap(composeTestRule, "mech_hangar_canvas", "garage_cosmetics_root")
        assertNoOverlap(composeTestRule, "cosmetics_grid", "cosmetic_confirm_bar")
        assertNoOverlap(composeTestRule, "cosmetic_preview_badge", "hangar_rotate_left_button")
        assertNoOverlap(composeTestRule, "garage_tab_cosmetics", "lobby_map_button")

        // Scroll to the bottom of the 30-item grid and confirm M-30 can be reached
        scrollCosmeticsToFind(composeTestRule, "cosmetic_card_cos_30_prototype_zero")
        composeTestRule.onNodeWithTag("cosmetic_card_cos_30_prototype_zero").assertIsDisplayed()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w960dp-h480dp-land")
class CosmeticGalleryWideLandscapeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun wideLandscape_cosmeticsGalleryLayoutAndFilterWork() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        vm.openGarage(GarageTab.COSMETICS)
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(160L)
        composeTestRule.mainClock.advanceTimeByFrame()

        assertNoOverlap(composeTestRule, "mech_hangar_canvas", "garage_cosmetics_root")
        assertNoOverlap(composeTestRule, "cosmetic_preview_badge", "hangar_rotate_left_button")
        assertNoOverlap(composeTestRule, "cosmetics_grid", "cosmetic_confirm_bar")
        composeTestRule.onNodeWithTag("cosmetic_filter_legendary").assertIsDisplayed().performClick()
        composeTestRule.mainClock.advanceTimeBy(80L)
        composeTestRule.mainClock.advanceTimeByFrame()
        composeTestRule.onNodeWithTag("cosmetic_card_cos_21_sunforged_titan").assertIsDisplayed()
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w1280dp-h720dp-land")
class CosmeticGalleryTabletLandscapeTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun tabletLandscape_cosmeticsGalleryLivePreviewDominates() {
        composeTestRule.mainClock.autoAdvance = false
        val vm = GameViewModel()
        vm.openGarage(GarageTab.COSMETICS)
        composeTestRule.setContent {
            MyApplicationTheme { GameScreen(viewModel = vm) }
        }
        composeTestRule.mainClock.advanceTimeBy(160L)
        composeTestRule.mainClock.advanceTimeByFrame()

        val canvasBounds = composeTestRule.onNodeWithTag("mech_hangar_canvas").fetchSemanticsNode().boundsInRoot
        val panelBounds = composeTestRule.onNodeWithTag("modular_garage_panel").fetchSemanticsNode().boundsInRoot
        assertFalse("Canvas must not overlap gallery panel", canvasBounds.overlaps(panelBounds))
        assertTrue("Canvas must remain spacious on tablet", canvasBounds.width >= 300f && canvasBounds.height >= 400f)
        assertNoOverlap(composeTestRule, "cosmetic_preview_badge", "hangar_rotate_left_button")
    }
}
