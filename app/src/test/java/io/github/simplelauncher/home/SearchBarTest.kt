package io.github.simplelauncher.home

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.settings.SearchBarPosition
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SearchBarTest {

    @get:Rule val rule = createComposeRule()

    private var taps = 0
    private var longs = 0
    private var mics = 0

    private fun show(position: SearchBarPosition, mic: Boolean = true) {
        rule.setContent {
            Column(Modifier.fillMaxWidth()) {
                HomeBottom(
                    position = position,
                    searchBar = { SearchBar(micAvailable = mic, onTap = { taps++ }, onMic = { mics++ }, onLongPress = { longs++ }) },
                    dock = { Box(Modifier.fillMaxWidth().height(88.dp).testTag(DOCK_TAG)) },
                )
            }
        }
        rule.waitForIdle()
    }

    @Test fun offComposesNoBar() {
        show(SearchBarPosition.OFF)
        rule.onNodeWithTag(SEARCH_BAR_TAG).assertDoesNotExist()
    }

    @Test fun belowDockIsUnderDock() {
        show(SearchBarPosition.BELOW_DOCK)
        val bar = rule.onNodeWithTag(SEARCH_BAR_TAG).getUnclippedBoundsInRoot()
        val dock = rule.onNodeWithTag(DOCK_TAG).getUnclippedBoundsInRoot()
        assertTrue(bar.top >= dock.bottom)
    }

    @Test fun aboveDockIsOverDock() {
        show(SearchBarPosition.ABOVE_DOCK)
        val bar = rule.onNodeWithTag(SEARCH_BAR_TAG).getUnclippedBoundsInRoot()
        val dock = rule.onNodeWithTag(DOCK_TAG).getUnclippedBoundsInRoot()
        assertTrue(bar.bottom <= dock.top)
    }

    @Test fun micHiddenWhenUnavailable() {
        show(SearchBarPosition.BELOW_DOCK, mic = false)
        rule.onNodeWithTag(SEARCH_MIC_TAG).assertDoesNotExist()
    }

    @Test fun micShownWhenAvailable() {
        show(SearchBarPosition.BELOW_DOCK, mic = true)
        rule.onNodeWithTag(SEARCH_MIC_TAG).assertIsDisplayed()
    }

    @Test fun tapCallsOnTap() {
        show(SearchBarPosition.BELOW_DOCK)
        rule.onNodeWithTag(SEARCH_BAR_TAG).performClick()
        assertEquals(1, taps)
    }

    @Test fun exposesClickAndLongClickSemantics() {
        show(SearchBarPosition.BELOW_DOCK)
        val bar = rule.onNodeWithTag(SEARCH_BAR_TAG)
        bar.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
        bar.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnLongClick))
        bar.performSemanticsAction(SemanticsActions.OnLongClick)
        assertEquals(1, longs)
        bar.performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(1, taps)
    }

    @Test fun barIsLabelledAndMicStaysSeparatelyClickable() {
        show(SearchBarPosition.BELOW_DOCK)
        val bar = rule.onNodeWithTag(SEARCH_BAR_TAG)
        bar.assert(androidx.compose.ui.test.hasText("Search"))
        bar.assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
        // Merged tree: the mic is its own node with its own click action, not folded into the bar.
        rule.onNodeWithTag(SEARCH_MIC_TAG)
            .assert(SemanticsMatcher.keyIsDefined(SemanticsActions.OnClick))
        rule.onNodeWithTag(SEARCH_MIC_TAG).assertIsDisplayed()
    }

    @Test fun micIsADistinctNodeFromTheBar() {
        show(SearchBarPosition.BELOW_DOCK)
        val mic = rule.onNodeWithTag(SEARCH_MIC_TAG)
        val bar = rule.onNodeWithTag(SEARCH_BAR_TAG)
        mic.assert(!androidx.compose.ui.test.hasText("Search"))
        bar.assert(!androidx.compose.ui.test.hasContentDescription("Voice search"))
        mic.performClick()
        assertEquals(1, mics)
        assertEquals(0, taps)
    }
}
