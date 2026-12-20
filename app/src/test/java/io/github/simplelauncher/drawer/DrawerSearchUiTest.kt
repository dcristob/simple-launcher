package io.github.simplelauncher.drawer

import kotlin.coroutines.EmptyCoroutineContext
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.app
import io.github.simplelauncher.drag.DragController
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.search.EngineKind
import io.github.simplelauncher.search.SearchEngine
import io.github.simplelauncher.settings.Appearance
import io.github.simplelauncher.settings.DrawerStyle
import io.github.simplelauncher.settings.SearchSettings
import io.github.simplelauncher.ui.LocalAppearance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class DrawerSearchUiTest {

    @get:Rule val rule = createComposeRule()

    private val engines = listOf(
        SearchEngine("Web", EngineKind.LINK, "https://x.test/?q=%s"),
        SearchEngine("Maps", EngineKind.LINK, "https://m.test/?q=%s"),
    )

    private fun show(count: Int, engines: List<SearchEngine>, query: String = "app") {
        val apps = (1..count).map { app("App%02d".format(it)) }
        val vm = DrawerViewModel(
            MutableStateFlow(apps),
            search = flowOf(SearchSettings(engines = engines)),
            checkContext = EmptyCoroutineContext,
        )
        rule.setContent {
            CompositionLocalProvider(
                LocalDragController provides DragController(),
                LocalAppearance provides Appearance(drawer = DrawerStyle(columns = 5)),
            ) {
                DrawerScreen(viewModel = vm, onClose = {}, onDragOut = {}, onAddToHome = {})
            }
        }
        rule.waitForIdle()
        if (query.isNotEmpty()) rule.onNode(hasSetTextAction()).performTextInput(query)
        rule.waitForIdle()
    }

    private fun appNodes() = rule.onAllNodes(hasText("App", substring = true) and !hasSetTextAction())

    @Test fun blankQueryHasNoEngineRows() {
        show(1, engines, query = "")
        rule.onAllNodesWithTag("engine_row").assertCountEquals(0)
    }

    @Test fun queryShowsOneRowPerEngine() {
        show(1, engines)
        rule.onAllNodesWithTag("engine_row").assertCountEquals(2)
    }

    @Test fun identicalEnginesRenderTwoRows() {
        show(1, listOf(engines[0], engines[0]))
        rule.onAllNodesWithTag("engine_row").assertCountEquals(2)
    }

    @Test fun appsCappedWithShowAll() {
        show(12, engines)
        appNodes().assertCountEquals(10)
        rule.onNodeWithTag("show_all_apps").performClick()
        rule.waitForIdle()
        appNodes().assertCountEquals(12)
        rule.onAllNodesWithTag("show_all_apps").assertCountEquals(0)
    }

    @Test fun noCapWithoutFollowers() {
        show(12, emptyList())
        appNodes().assertCountEquals(12)
        rule.onAllNodesWithTag("show_all_apps").assertCountEquals(0)
    }
}
