package io.github.simplelauncher.folder

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderPanelLayoutTest {

    @Test fun centersOnAnchor() = assertEquals(400f, panelTop(500f, 200f, 0f, 1000f))

    @Test fun clampsToTop() = assertEquals(0f, panelTop(50f, 200f, 0f, 1000f))

    @Test fun clampsToBottom() = assertEquals(800f, panelTop(950f, 200f, 0f, 1000f))

    @Test fun atTopIgnoresAnchor() = assertEquals(40f, panelTop(800f, 200f, 40f, 1000f, atTop = true))

    @Test fun tallerThanSpaceUsesTop() = assertEquals(40f, panelTop(500f, 1200f, 40f, 1000f))

    @Test fun dockFolderStaysAboveTheDock() = assertEquals(2400f, panelBottomLimit(anchorTop = 2400f, screenBottom = 2700f, aboveAnchor = true))

    @Test fun gridFolderUsesTheScreenBottom() = assertEquals(2700f, panelBottomLimit(anchorTop = 2400f, screenBottom = 2700f, aboveAnchor = false))
}
