package io.github.simplelauncher.widget

import androidx.compose.foundation.layout.Box
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onNodeWithTag
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.layout.Span
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WidgetPickerTest {

    @get:Rule val rule = createComposeRule()

    private val cell = CellSize(80f, 115f)

    private fun widget(pkg: String, label: String, span: Span) = PickerWidget(
        WidgetSpec(WidgetProvider(pkg, "$pkg.$label", 0), label, 100, 100),
        WidgetSpans(span, span, span),
    )

    private val groups = listOf(
        WidgetGroup("a", 0, "Alarms", listOf(widget("a", "Next alarm", Span(4, 2)))),
        WidgetGroup("c", 0, "Clock", listOf(widget("c", "Analog", Span(2, 2)), widget("c", "Digital", Span(3, 1)))),
    )

    private fun show(groups: List<WidgetGroup>?, onAdd: (PickerWidget) -> Unit = {}) = rule.setContent {
        androidx.compose.runtime.CompositionLocalProvider(
            io.github.simplelauncher.drag.LocalDragController provides io.github.simplelauncher.drag.DragController(),
        ) {
        WidgetPicker(
            groups = groups,
            cell = cell,
            onClose = {},
            onAdd = onAdd,
            onDragOut = {},
            preview = { _, m -> Box(m) },
        )
        }
    }

    @Test fun showsGroupsAndSizes() {
        show(groups)
        rule.onNodeWithText("Alarms").assertIsDisplayed()
        rule.onNodeWithText("Next alarm").assertIsDisplayed()
        rule.onNodeWithText("4 × 2").assertIsDisplayed()
        rule.onNodeWithTag(WIDGET_PICKER_LIST).performScrollToNode(hasText("Clock"))
        rule.onNodeWithText("Clock").assertIsDisplayed()
        rule.onNodeWithText("3 × 1").assertExists()
    }

    @Test fun tapAddsWidget() {
        val added = mutableListOf<PickerWidget>()
        show(groups) { added += it }
        rule.onNodeWithText("Next alarm").performClick()
        rule.waitForIdle()
        assertEquals(listOf(groups[0].widgets[0]), added)
    }

    @Test fun emptyShowsMessage() {
        show(emptyList())
        rule.onNodeWithText("No widgets available").assertIsDisplayed()
    }
}
