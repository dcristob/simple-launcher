package io.github.simplelauncher.folder

import org.junit.Assert.assertEquals
import org.junit.Test

class FolderPanelLayoutTest {

    @Test fun centersOnAnchor() = assertEquals(400f, panelTop(500f, 200f, 0f, 1000f))

    @Test fun clampsToTop() = assertEquals(0f, panelTop(50f, 200f, 0f, 1000f))

    @Test fun clampsToBottom() = assertEquals(800f, panelTop(950f, 200f, 0f, 1000f))

    @Test fun opensJustAboveTheIcon() =
        assertEquals(570f, panelTopBesideAnchor(anchorTop = 800f, anchorBottom = 900f, panelHeight = 200f, minTop = 40f, maxBottom = 2000f, margin = 30f))

    @Test fun opensJustBelowAnIconNearTheTop() =
        assertEquals(230f, panelTopBesideAnchor(anchorTop = 100f, anchorBottom = 200f, panelHeight = 200f, minTop = 40f, maxBottom = 2000f, margin = 30f))

    @Test fun fitsNeitherSideFallsBackToCentered() =
        assertEquals(300f, panelTopBesideAnchor(anchorTop = 500f, anchorBottom = 600f, panelHeight = 500f, minTop = 40f, maxBottom = 1000f, margin = 30f))

    @Test fun tallerThanScreenBesideAnchorUsesTop() =
        assertEquals(40f, panelTopBesideAnchor(anchorTop = 500f, anchorBottom = 600f, panelHeight = 1200f, minTop = 40f, maxBottom = 1000f, margin = 30f))

    @Test fun tallerThanSpaceUsesTop() = assertEquals(40f, panelTop(500f, 1200f, 40f, 1000f))

    @Test fun dockFolderStaysAboveTheDock() = assertEquals(2400f, panelBottomLimit(anchorTop = 2400f, screenBottom = 2700f, aboveAnchor = true))

    @Test fun gridFolderUsesTheScreenBottom() = assertEquals(2700f, panelBottomLimit(anchorTop = 2400f, screenBottom = 2700f, aboveAnchor = false))
}
