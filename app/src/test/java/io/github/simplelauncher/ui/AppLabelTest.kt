package io.github.simplelauncher.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.settings.Appearance
import io.github.simplelauncher.settings.IconSettings
import io.github.simplelauncher.settings.LabelArea
import io.github.simplelauncher.settings.LabelStyle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class AppLabelTest {

    @get:Rule val rule = createComposeRule()

    private fun show(appearance: Appearance, content: @Composable () -> Unit) = rule.setContent {
        CompositionLocalProvider(LocalAppearance provides appearance, content = content)
    }

    private fun layoutOf(text: String): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        rule.onNodeWithText(text).fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(results)
        return results.single()
    }

    private fun Appearance.with(area: LabelArea, style: LabelStyle) = copy(labels = labels + (area to style))

    @Test fun defaultLabelsAsBefore() {
        show(Appearance()) {
            Box { AppLabel("Home app", LabelArea.HOME) }
            Box { AppLabel("Dock app", LabelArea.DOCK) }
        }
        rule.onNodeWithText("Home app").assertExists()
        rule.onNodeWithText("Dock app").assertDoesNotExist()
        assertEquals(12.sp, layoutOf("Home app").layoutInput.style.fontSize)
    }

    @Test fun hiddenLabelNotComposed() {
        show(Appearance().with(LabelArea.HOME, LabelStyle(show = false, shadow = true))) { AppLabel("Mail", LabelArea.HOME) }
        rule.onNodeWithText("Mail").assertDoesNotExist()
    }

    @Test fun twoLinesAllowed() {
        val text = "A rather long application name"
        show(Appearance().with(LabelArea.DRAWER, LabelStyle(show = true, shadow = false, maxLines = 2))) {
            Box(Modifier.width(60.dp)) { AppLabel(text, LabelArea.DRAWER) }
        }
        assertEquals(2, layoutOf(text).lineCount)
    }

    @Test fun sizeApplied() {
        show(Appearance().with(LabelArea.FOLDER, LabelStyle(show = true, sizeSp = 16, shadow = false))) { AppLabel("Mail", LabelArea.FOLDER) }
        assertEquals(16.sp, layoutOf("Mail").layoutInput.style.fontSize)
    }

    @Test fun iconSizeScales() {
        var size = 0.dp
        show(Appearance(icons = IconSettings(sizePercent = 120))) { size = iconSize(50.dp) }
        rule.waitForIdle()
        assertEquals(60.dp, size)
    }
}
