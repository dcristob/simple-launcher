package io.github.simplelauncher.folder

import android.graphics.Bitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.LauncherApplication
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.IconOverride
import io.github.simplelauncher.layout.FolderEntry
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.settings.Appearance
import io.github.simplelauncher.settings.FolderPreview
import io.github.simplelauncher.settings.FolderStyle
import io.github.simplelauncher.ui.LocalAppearance
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class FolderStyleTest {

    @get:Rule val rule = createComposeRule()

    private fun folder(n: Int, icon: IconOverride? = null) =
        ItemContent.Folder("F", (1..n).map { FolderEntry(it.toLong(), AppKey("p$it", "p$it.Main", 0)) }, icon = icon)

    private fun picture(folder: ItemContent.Folder, preview: FolderPreview = FolderPreview.GRID) {
        rule.setContent {
            CompositionLocalProvider(LocalAppearance provides Appearance(folders = FolderStyle(preview = preview))) {
                FolderPicture(folder, 56.dp)
            }
        }
        rule.waitForIdle()
    }

    @Test fun gridPreviewDrawsFour() {
        picture(folder(5))
        assertEquals(4, rule.onAllNodesWithTag(PREVIEW_ICON_TAG).fetchSemanticsNodes().size)
    }

    @Test fun stackedPreviewDrawsThree() {
        picture(folder(5), FolderPreview.STACKED)
        val nodes = rule.onAllNodesWithTag(PREVIEW_ICON_TAG).fetchSemanticsNodes()
        assertEquals(3, nodes.size)
        val lefts = nodes.map { it.boundsInRoot.left }
        assertEquals(lefts.sorted(), lefts.distinct().sorted())
        assertEquals(3, lefts.distinct().size)
    }

    @Test fun customIconBeatsPreview() {
        val container = (ApplicationProvider.getApplicationContext<LauncherApplication>()).container
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.BLUE) }
        val name = container.iconFiles.import(ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray().inputStream())!!
        picture(folder(5, IconOverride.Image(name)))
        rule.waitUntil(30_000) { rule.onAllNodesWithTag(CUSTOM_ICON_TAG).fetchSemanticsNodes().isNotEmpty() }
        rule.onNodeWithTag(CUSTOM_ICON_TAG).assertExists()
        assertEquals(0, rule.onAllNodesWithTag(PREVIEW_ICON_TAG).fetchSemanticsNodes().size)
    }

    @Test fun brokenCustomIconFallsBackToPreview() {
        picture(folder(5, IconOverride.Image("missing.png")))
        rule.waitUntil(30_000) { rule.onAllNodesWithTag(PREVIEW_ICON_TAG).fetchSemanticsNodes().size == 4 }
    }

    @Test fun customIconLoadingShowsNoPreview() {
        val container = (ApplicationProvider.getApplicationContext<LauncherApplication>()).container
        val bmp = Bitmap.createBitmap(16, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.RED) }
        val name = container.iconFiles.import(ByteArrayOutputStream().also { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }.toByteArray().inputStream())!!
        rule.mainClock.autoAdvance = false
        picture(folder(5, IconOverride.Image(name)))
        // The first frame, before the image has loaded: no preview flashes in its place.
        assertEquals(0, rule.onAllNodesWithTag(PREVIEW_ICON_TAG).fetchSemanticsNodes().size)
        rule.mainClock.autoAdvance = true
        rule.waitUntil(30_000) { rule.onAllNodesWithTag(CUSTOM_ICON_TAG).fetchSemanticsNodes().isNotEmpty() }
        assertEquals(0, rule.onAllNodesWithTag(PREVIEW_ICON_TAG).fetchSemanticsNodes().size)
    }

    @Test fun panelUsesFolderColour() {
        assertEquals(Color.Green, folderPanelColor(FolderStyle(color = 0xFF00FF00, opacity = 100), Color.Black))
        assertEquals(Color.Black.copy(alpha = 0.5f), folderPanelColor(FolderStyle(opacity = 50), Color.Black))
        assertEquals(Color.Black, folderPanelColor(FolderStyle(), Color.Black))
    }

    @Test fun editDialogOffersIcon() {
        var picked = ""
        rule.setContent {
            FolderEditDialog(
                folder = folder(2),
                labels = emptyMap(),
                onDismiss = {},
                onSave = { _, _, _ -> },
                onPickIconPack = { picked = "pack" },
                onPickIconImage = { picked = "image" },
                onResetIcon = { picked = "reset" },
            )
        }
        rule.onNodeWithText("Icon…").performClick()
        rule.onNodeWithText("Image…").assertExists()
        rule.onNodeWithText("Reset").assertExists()
        rule.onNodeWithText("Icon pack…").performClick()
        assertEquals("pack", picked)
    }
}
