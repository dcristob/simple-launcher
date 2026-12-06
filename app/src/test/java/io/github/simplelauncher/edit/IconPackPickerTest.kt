package io.github.simplelauncher.edit

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.icons.IconPackInfo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class IconPackPickerTest {

    @get:Rule val rule = createComposeRule()

    @Test fun failedDrawablesNotShown() {
        rule.setContent {
            IconPackPickerScreen(
                packs = listOf(IconPackInfo("p", "Pack")),
                suggested = { null },
                names = { listOf("a", "b", "c") },
                loadIcon = { _, name -> if (name == "b") null else ImageBitmap(4, 4) },
                onPick = {},
                onBack = {},
            )
        }
        rule.onNodeWithText("Pack").performClick()
        rule.waitUntil(30_000) { rule.onAllNodesWithTag(ICON_CELL_TAG).fetchSemanticsNodes().size == 2 }
        rule.onNodeWithContentDescription("a").assertExists()
        rule.onNodeWithContentDescription("c").assertExists()
        assertEquals(2, rule.onAllNodesWithTag(ICON_CELL_TAG).fetchSemanticsNodes().size)
    }
}
