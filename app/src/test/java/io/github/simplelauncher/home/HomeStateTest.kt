package io.github.simplelauncher.home

import org.junit.Assert.assertEquals
import org.junit.Test

class HomeStateTest {

    @Test fun homeWithDrawerOpenClosesDrawer() =
        assertEquals(HomeAction.CLOSE_DRAWER, homeIntentAction(drawerOpen = true, alreadyHome = true))

    @Test fun homeWhileOnHomeGoesToFirstPage() =
        assertEquals(HomeAction.FIRST_PAGE, homeIntentAction(drawerOpen = false, alreadyHome = true))

    @Test fun homeFromAnotherAppKeepsPage() =
        assertEquals(HomeAction.NONE, homeIntentAction(drawerOpen = false, alreadyHome = false))

    @Test fun holdOnlyForDropOntoNewPage() {
        val hold = PageHold()
        hold.onDrop(targetPage = 1, storedPages = 2) // existing page
        assertEquals(0, hold.pages)
        hold.onDrop(targetPage = 2, storedPages = 2) // spare page
        assertEquals(3, hold.pages)
    }

    @Test fun holdClearsWhenStoredCatchesUp() {
        val hold = PageHold()
        hold.onDrop(targetPage = 1, storedPages = 1)
        hold.onStoredPagesChanged(1)
        assertEquals(2, hold.pages)
        hold.onStoredPagesChanged(2)
        assertEquals(0, hold.pages)
    }

    @Test fun holdClearsOnReject() {
        val hold = PageHold()
        hold.onDrop(targetPage = 1, storedPages = 1)
        hold.onRejected()
        assertEquals(0, hold.pages)
    }
}
