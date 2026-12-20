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
import androidx.compose.ui.test.onAllNodesWithTag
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

    @Config(qualifiers = TALL)
    @Test fun mainListsSectionsInOrder() {
        val opened = mutableListOf<SettingsSection>()
        rule.setContent { SettingsScreen(onOpen = { opened += it }, onBack = {}) }
        val tops = listOf("Home", "Dock", "Drawer", "Search", "Folders", "Icons", "Labels", "Gestures", "General", "Backup").map(::top)
        assertEquals(tops.sorted(), tops)
        assertEquals(10, SettingsSection.entries.size)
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

    @Test fun homeSlidersCallSeparately() {
        val columns = mutableListOf<Int>()
        val rows = mutableListOf<Int>()
        rule.setContent {
            HomeSettingsScreen(GridSize(), defaultPage = 0, pageCount = 2, onColumns = { columns += it }, onRows = { rows += it }, onDefaultPage = {}, onBack = {})
        }
        rule.onAllNodesWithTag(SLIDER_TAG)[0].performSemanticsAction(SemanticsActions.SetProgress) { it(4f) }
        assertEquals(listOf(4), columns)
        assertEquals(emptyList<Int>(), rows)
    }

    @Test fun defaultPageChoices() {
        val pages = mutableListOf<Int>()
        rule.setContent {
            HomeSettingsScreen(GridSize(), defaultPage = 0, pageCount = 3, onColumns = {}, onRows = {}, onDefaultPage = { pages += it }, onBack = {})
        }
        rule.onNodeWithText("Default page").performClick()
        rule.onNodeWithText("Page 3").assertExists()
        rule.onNodeWithText("Page 2").performClick()
        assertEquals(listOf(1), pages)
    }

    @Test fun dockColourDisabledWithoutBackground() {
        rule.setContent {
            DockSettingsScreen(DockStyle(), labelsShown = false, onSlots = {}, onShowLabels = {}, onChange = {}, onBack = {})
        }
        rule.onNodeWithText("Colour").assertIsNotEnabled()
    }

    @Test fun dockBackgroundChoice() {
        val changes = mutableListOf<DockStyle>()
        rule.setContent {
            DockSettingsScreen(DockStyle(), labelsShown = false, onSlots = {}, onShowLabels = {}, onChange = { changes += it(DockStyle()) }, onBack = {})
        }
        rule.onNodeWithText("Background").performClick()
        rule.onNodeWithText("Pill").performClick()
        assertEquals(listOf(DockStyle(background = DockBackground.PILL)), changes)
    }

    @Test fun drawerColumnsDisabledForList() {
        rule.setContent {
            DrawerSettingsScreen(DrawerStyle(layout = DrawerLayout.LIST), hiddenCount = 0, onChange = {}, onHiddenApps = {}, onBack = {})
        }
        rule.onAllNodesWithTag(SLIDER_TAG)[0].assertIsNotEnabled()
    }

    @Config(qualifiers = TALL)
    @Test fun drawerRowChoice() {
        val changes = mutableListOf<DrawerStyle>()
        rule.setContent {
            DrawerSettingsScreen(DrawerStyle(), hiddenCount = 0, onChange = { changes += it(DrawerStyle()) }, onHiddenApps = {}, onBack = {})
        }
        rule.onNodeWithText("Recent/frequent row").performClick()
        rule.onNodeWithText("Frequent apps").performClick()
        assertEquals(DrawerRow.FREQUENT, changes.single().row)
    }

    @Test fun statusIconsDisabledWhenBarHidden() {
        rule.setContent {
            GeneralSettingsScreen(GeneralSettings(statusBar = false), dynamicAvailable = true, onChange = {}, onBack = {})
        }
        rule.onNodeWithText("Status bar icons").assertIsNotEnabled()
    }

    @Test fun lockSwitchToggles() {
        val changes = mutableListOf<GeneralSettings>()
        rule.setContent {
            GeneralSettingsScreen(GeneralSettings(), dynamicAvailable = false, onChange = { changes += it(GeneralSettings()) }, onBack = {})
        }
        rule.onNodeWithText("Material You").assertDoesNotExist()
        rule.onNodeWithText("Lock home layout").performClick()
        assertEquals(listOf(GeneralSettings(lockLayout = true)), changes)
    }

    @Test fun rotationSwitchToggles() {
        val changes = mutableListOf<GeneralSettings>()
        rule.setContent {
            GeneralSettingsScreen(GeneralSettings(), dynamicAvailable = false, onChange = { changes += it(GeneralSettings()) }, onBack = {})
        }
        rule.onNodeWithText("Rotate home screen").performClick()
        assertEquals(listOf(GeneralSettings(rotateHome = false)), changes)
    }

    @Test fun folderStyleChoice() {
        val changes = mutableListOf<FolderStyle>()
        rule.setContent { FolderSettingsScreen(FolderStyle(), onChange = { changes += it(FolderStyle()) }, onBack = {}) }
        rule.onNodeWithText("Icon style").performClick()
        rule.onNodeWithText("Stacked").performClick()
        assertEquals(listOf(FolderStyle(preview = FolderPreview.STACKED)), changes)
    }

    @Test fun hexRejectsSign() {
        assertEquals(null, parseHexColor("+12345"))
        assertEquals(null, parseHexColor("-1"))
        assertEquals(null, parseHexColor("-12345"))
        assertEquals(0xFF123456, parseHexColor("123456"))
    }

    @Test fun hiddenAppsOrderedOnceLoaded() {
        val cam = AppInfo(AppKey("cam", "cam.Main", 0), "Camera")
        val zed = AppInfo(AppKey("zed", "zed.Main", 0), "Zed", hidden = true)
        val apps = androidx.compose.runtime.mutableStateOf(emptyList<AppInfo>())
        rule.setContent { HiddenAppsScreen(apps = apps.value, onSetHidden = { _, _ -> }, onBack = {}) }
        apps.value = listOf(cam, zed)
        rule.waitForIdle()
        assertTrue(top("Zed") < top("Camera"))
    }
}

/** A screen tall enough for every row of a settings list to be composed. */
private const val TALL = "w411dp-h1600dp"
