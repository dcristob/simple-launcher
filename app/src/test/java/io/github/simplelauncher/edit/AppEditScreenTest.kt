package io.github.simplelauncher.edit

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class AppEditScreenTest {

    @get:Rule val rule = createComposeRule()

    private val gmail = AppInfo(AppKey("g", "g.Main", 0), "Gmail")

    private fun show(app: AppInfo = gmail, onSave: (String) -> Unit = {}) = rule.setContent {
        AppEditScreen(
            app = app,
            icon = null,
            onPickPack = {},
            onPickImage = {},
            onResetIcon = {},
            onSave = onSave,
            onBack = {},
        )
    }

    private fun fieldText() =
        rule.onNodeWithTag(NAME_FIELD).fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsProperties.EditableText].text

    @Test fun saveSendsName() {
        val saved = mutableListOf<String>()
        show(onSave = { saved += it })
        rule.onNodeWithTag(NAME_FIELD).performTextReplacement("Mail")
        rule.onNodeWithText("Save").performClick()
        assertEquals(listOf("Mail"), saved)
    }

    @Test fun placeholderIsSystemName() {
        show()
        rule.onNodeWithTag(NAME_FIELD).performClick()
        rule.onNodeWithText("Gmail").assertExists() // the placeholder, shown in the focused empty field
        assertEquals("", fieldText())
    }

    @Test fun nameHintShownUnfocused() {
        show()
        rule.onNodeWithText("Gmail").assertExists() // the placeholder, without touching the field
        rule.onNodeWithText("Name").assertExists()
    }

    @Test fun renamedAppPrefillsCustomName() {
        show(app = gmail.copy(label = "Mail"))
        assertEquals("Mail", fieldText())
    }

    @Test fun iconMenuOffersThreeSources() {
        show()
        rule.onNodeWithContentDescription("Change icon").performClick()
        rule.onNodeWithText("Icon pack…").assertExists()
        rule.onNodeWithText("Image…").assertExists()
        rule.onNodeWithText("Reset").assertExists()
    }

    /** The "Name" heading starts where its field starts, not centred above it. */
    @Test fun nameHeadingStartAligned() {
        show()
        val heading = rule.onNodeWithText("Name").fetchSemanticsNode().boundsInRoot
        val field = rule.onNodeWithTag(NAME_FIELD).fetchSemanticsNode().boundsInRoot
        assertTrue("heading at ${heading.left}, field at ${field.left}", kotlin.math.abs(heading.left - field.left) <= 3f)
    }
}
