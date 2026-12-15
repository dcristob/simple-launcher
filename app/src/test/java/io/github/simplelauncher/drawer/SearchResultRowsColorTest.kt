package io.github.simplelauncher.drawer

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.search.ContactHit
import io.github.simplelauncher.search.EngineKind
import io.github.simplelauncher.search.SearchEngine
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** The drawer has no Surface behind it: result rows must not fall back to black text in dark mode. */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class SearchResultRowsColorTest {

    @get:Rule val rule = createComposeRule()

    private val dark = darkColorScheme()

    private fun SemanticsNodeInteraction.textColor(): Color {
        val results = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.first().layoutInput.style.color
    }

    @Test fun engineRowTextIsReadableInDarkTheme() {
        rule.setContent {
            MaterialTheme(colorScheme = dark) {
                EngineRow(SearchEngine("Web", EngineKind.LINK, "https://x.test/?q=%s"), "cats", onClick = {})
            }
        }
        assertEquals(dark.onSurface, rule.onNodeWithText("cats", substring = true, useUnmergedTree = true).textColor())
    }

    @Test fun contactRowTextIsReadableInDarkTheme() {
        rule.setContent {
            MaterialTheme(colorScheme = dark) {
                ContactRow(ContactHit("content://x/1", "Ana", photoUri = null, number = null), onLaunched = {})
            }
        }
        assertEquals(dark.onSurface, rule.onNodeWithText("Ana", useUnmergedTree = true).textColor())
        assertEquals(dark.onSecondaryContainer, rule.onNodeWithText("A", useUnmergedTree = true).textColor())
    }
}
