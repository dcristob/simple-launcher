package io.github.simplelauncher.home

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.drag.DockZone
import io.github.simplelauncher.drag.DragController
import io.github.simplelauncher.drag.LocalDragController
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.settings.DockBackground
import io.github.simplelauncher.settings.DockStyle
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class DockStyleTest {

    @get:Rule val rule = createComposeRule()

    private fun backdrop(style: DockStyle) {
        rule.setContent {
            Box(Modifier.size(200.dp, 50.dp).background(Color.Red).testTag("dock")) { DockBackdrop(style, Modifier.size(200.dp, 50.dp)) }
        }
    }

    @Test fun noBackgroundByDefault() {
        backdrop(DockStyle())
        val img = rule.onNodeWithTag("dock").captureToImage().asAndroidBitmapCompat()
        assertEquals(Color.Red.toArgb(), img.getPixel(img.width / 2, img.height / 2))
    }

    @Test fun pillBackgroundDrawn() {
        backdrop(DockStyle(background = DockBackground.PILL, color = 0xFF0000FF, opacity = 100, paddingDp = 0))
        val img = rule.onNodeWithTag("dock").captureToImage().asAndroidBitmapCompat()
        assertEquals(Color.Blue.toArgb(), img.getPixel(img.width / 2, img.height / 2))
        assertEquals(Color.Red.toArgb(), img.getPixel(1, 1))
    }

    @Test fun rectangleKeepsCorners() {
        backdrop(DockStyle(background = DockBackground.RECTANGLE, color = 0xFF0000FF, opacity = 100, paddingDp = 0))
        val img = rule.onNodeWithTag("dock").captureToImage().asAndroidBitmapCompat()
        assertEquals(Color.Blue.toArgb(), img.getPixel(1, 1))
    }

    @Test fun homeWaitsForSettings() {
        val loaded = androidx.compose.runtime.mutableStateOf(false)
        rule.setContent { SettingsGate(loaded.value) { androidx.compose.material3.Text("home") } }
        rule.onNodeWithText("home").assertDoesNotExist()
        loaded.value = true
        rule.onNodeWithText("home").assertExists()
    }

    @Test fun dockHasConfiguredSlots() {
        val drag = DragController()
        val item = HomeItem(1, Container.DOCK, 0, 3, 0, ItemContent.App(AppKey("a", "a.Main", 0)))
        rule.setContent {
            CompositionLocalProvider(LocalDragController provides drag) {
                Box(Modifier.size(400.dp, 120.dp)) {
                    Dock(listOf(item), emptyMap(), DockStyle(slots = 4), onRemove = {}, onOpenFolder = { _, _ -> }, onEditFolder = {})
                }
            }
        }
        rule.waitForIdle()
        assertEquals(4, (drag.zone("dock") as DockZone).slots)
    }
}

private fun androidx.compose.ui.graphics.ImageBitmap.asAndroidBitmapCompat() = asAndroidBitmap()
