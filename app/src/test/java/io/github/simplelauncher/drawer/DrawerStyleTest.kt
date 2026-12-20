package io.github.simplelauncher.drawer

import kotlin.coroutines.EmptyCoroutineContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.app
import io.github.simplelauncher.drag.DragController
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.settings.Appearance
import io.github.simplelauncher.settings.DrawerLayout
import io.github.simplelauncher.settings.DrawerRow
import io.github.simplelauncher.settings.DrawerStyle
import io.github.simplelauncher.settings.SearchPosition
import io.github.simplelauncher.ui.LocalAppearance
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DrawerStyleTest {

    @get:Rule val rule = createComposeRule()

    private val alpha = app("Alpha")
    private val beta = app("Beta")

    private fun show(style: DrawerStyle, launches: List<Launch> = emptyList()) {
        val vm = DrawerViewModel(MutableStateFlow(listOf(alpha, beta)), MutableStateFlow(launches), MutableStateFlow(style.row), checkContext = EmptyCoroutineContext)
        rule.setContent {
            CompositionLocalProvider(LocalDragController provides DragController(), LocalAppearance provides Appearance(drawer = style)) {
                DrawerScreen(viewModel = vm, onClose = {}, onDragOut = {}, onAddToHome = {})
            }
        }
        rule.waitForIdle()
    }

    @Test fun listLayoutShowsOnePerRow() {
        show(DrawerStyle(layout = DrawerLayout.LIST))
        val a = rule.onNodeWithText("Alpha").getUnclippedBoundsInRoot()
        val b = rule.onNodeWithText("Beta").getUnclippedBoundsInRoot()
        assertEquals(a.left, b.left)
        assertTrue(b.top > a.top)
    }

    @Test fun searchAtBottom() {
        show(DrawerStyle(search = SearchPosition.BOTTOM))
        val field = rule.onNode(hasSetTextAction()).getUnclippedBoundsInRoot()
        assertTrue(field.top > rule.onNodeWithText("Alpha").getUnclippedBoundsInRoot().top)
    }

    @Test fun rowHiddenWhileSearching() {
        show(DrawerStyle(row = DrawerRow.RECENT), listOf(Launch(alpha.key, 1, 1)))
        rule.onNodeWithTag(DRAWER_ROW_TAG).assertExists()
        rule.onNode(hasSetTextAction()).performTextInput("a")
        rule.onNodeWithTag(DRAWER_ROW_TAG).assertDoesNotExist()
    }

    @Test fun rowOffByDefault() {
        show(DrawerStyle(), listOf(Launch(alpha.key, 1, 1)))
        rule.onNodeWithTag(DRAWER_ROW_TAG).assertDoesNotExist()
    }
}
