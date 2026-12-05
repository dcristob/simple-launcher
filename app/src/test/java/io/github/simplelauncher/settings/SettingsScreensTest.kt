package io.github.simplelauncher.settings

import io.github.simplelauncher.R
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.hasAnyAncestor
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.icons.IconPackInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SettingsScreensTest {

    @get:Rule val rule = createComposeRule()

    private fun top(text: String) = rule.onNodeWithText(text).fetchSemanticsNode().boundsInRoot.top

    @Test fun mainListsSectionsInOrder() {
        val opened = mutableListOf<SettingsSection>()
        rule.setContent { SettingsScreen(onOpen = { opened += it }, onBack = {}) }
        val tops = listOf("Drawer", "Icons", "Labels", "Gestures").map(::top)
        assertEquals(tops.sorted(), tops)
        rule.onNodeWithText("Icons").performClick()
        assertEquals(listOf(SettingsSection.ICONS), opened)
    }

    @Test fun pickPackSetsSettings() {
        val changes = mutableListOf<IconSettings>()
        rule.setContent {
            IconSettingsScreen(
                icons = IconSettings(),
                packs = listOf(IconPackInfo("a.pkg", "Pack A"), IconPackInfo("b.pkg", "Pack B")),
                onChange = { changes += it(IconSettings()) },
                onBack = {},
            )
        }
        rule.onNodeWithText("Icon pack").performClick()
        rule.onNodeWithText("Pack B").performClick()
        assertEquals(listOf(IconSettings(pack = "b.pkg")), changes)
    }

    @Test fun sizeSliderSteps() {
        val values = mutableListOf<Int>()
        rule.setContent {
            SliderRow(title = "Size", value = 100, range = 50..150, step = 5, format = R.string.settings_percent, onChange = { values += it })
        }
        rule.onNodeWithText("100 %").assertExists()
        rule.onNodeWithTag(SLIDER_TAG).performSemanticsAction(SemanticsActions.SetProgress) { it(122f) }
        assertEquals(120, values.last())
    }

    @Test fun labelControlsDisabledWhenHidden() {
        rule.setContent { LabelSettingsScreen(appearance = Appearance(), onChange = { _, _ -> }, onBack = {}) }
        rule.onNodeWithText("Dock").performClick()
        rule.onNodeWithTag(SLIDER_TAG).assertIsNotEnabled()
        rule.onNodeWithText("Shadow").assertIsNotEnabled()
    }

    @Test fun labelShowToggles() {
        val changes = mutableListOf<Pair<LabelArea, LabelStyle>>()
        rule.setContent { LabelSettingsScreen(appearance = Appearance(), onChange = { a, change -> changes += a to change(LabelStyle.defaultFor(a)) }, onBack = {}) }
        rule.onNodeWithText("Dock").performClick()
        rule.onNodeWithText("Show labels").performClick()
        assertEquals(LabelArea.DOCK to LabelStyle.defaultFor(LabelArea.DOCK).copy(show = true), changes.single())
    }

    @Test fun colorDialogValidatesHex() {
        val picked = mutableListOf<Long?>()
        rule.setContent { ColorDialog(title = "Colour", color = null, defaultLabel = "Default", onPick = { picked += it }, onDismiss = {}) }
        rule.onNode(hasSetTextAction()).performTextReplacement("#12")
        rule.onNodeWithText("OK").assertIsNotEnabled()
        rule.onNode(hasSetTextAction()).performTextReplacement("#336699")
        rule.onNodeWithText("OK").assertIsEnabled().performClick()
        assertEquals(listOf<Long?>(0xFF336699), picked)
    }

    @Test fun parsesHexColors() {
        assertEquals(0xFF336699, parseHexColor("#336699"))
        assertEquals(0x80336699, parseHexColor("80336699"))
        assertEquals(null, parseHexColor("#12"))
        assertEquals(null, parseHexColor("#GG0000"))
    }

    @Test fun hiddenAppsToggle() {
        val cam = AppInfo(AppKey("cam", "cam.Main", 0), "Camera")
        val maps = AppInfo(AppKey("maps", "maps.Main", 0), "Maps")
        val calls = mutableListOf<Pair<AppKey, Boolean>>()
        rule.setContent { HiddenAppsScreen(apps = listOf(maps, cam), onSetHidden = { k, h -> calls += k to h }, onBack = {}) }
        rule.onNodeWithText("Camera").performClick()
        assertEquals(listOf(cam.key to true), calls)
        rule.onNode(hasSetTextAction()).performTextInput("cam")
        rule.onNodeWithText("Maps").assertDoesNotExist()
        rule.onNodeWithText("Camera").assertExists()
    }

    @Test fun hiddenAppsListedFirst() {
        val cam = AppInfo(AppKey("cam", "cam.Main", 0), "Camera")
        val zed = AppInfo(AppKey("zed", "zed.Main", 0), "Zed", hidden = true)
        rule.setContent { HiddenAppsScreen(apps = listOf(cam, zed), onSetHidden = { _, _ -> }, onBack = {}) }
        assertTrue(top("Zed") < top("Camera"))
    }
}
