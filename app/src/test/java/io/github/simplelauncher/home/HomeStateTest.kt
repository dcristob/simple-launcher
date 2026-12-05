package io.github.simplelauncher.home

import android.content.Intent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeStateTest {

    @Test fun homeWithDrawerOpenClosesDrawer() =
        assertEquals(HomeAction.CLOSE_DRAWER, homeIntentAction(dialogOpen = false, drawerOpen = true, folderOpen = false, alreadyHome = true))

    @Test fun homeWhileOnHomeRunsHomeGesture() =
        assertEquals(HomeAction.HOME_GESTURE, homeIntentAction(dialogOpen = false, drawerOpen = false, folderOpen = false, alreadyHome = true))

    @Test fun homeWithDialogOpenClosesDialog() =
        assertEquals(HomeAction.CLOSE_DIALOG, homeIntentAction(dialogOpen = true, drawerOpen = true, folderOpen = true, alreadyHome = true))

    @Test fun homeFromAnotherAppClosesDialog() =
        assertEquals(HomeAction.CLOSE_DIALOG, homeIntentAction(dialogOpen = true, drawerOpen = false, folderOpen = false, alreadyHome = false))

    @Test fun focusedHomeIsAlreadyHome() = assertTrue(isAlreadyHome(hasWindowFocus = true, intentFlags = 0x10000100))

    @Test fun unfocusedHomeIsNotAlreadyHome() = assertFalse(isAlreadyHome(hasWindowFocus = false, intentFlags = 0x10000100))

    @Test fun broughtToFrontIsNotAlreadyHome() =
        assertFalse(isAlreadyHome(hasWindowFocus = true, intentFlags = Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT))

    @Test fun homeFromAnotherAppKeepsPage() =
        assertEquals(HomeAction.NONE, homeIntentAction(dialogOpen = false, drawerOpen = false, folderOpen = false, alreadyHome = false))

    @Test fun homeWithFolderOpenClosesFolder() =
        assertEquals(HomeAction.CLOSE_FOLDER, homeIntentAction(dialogOpen = false, drawerOpen = false, folderOpen = true, alreadyHome = true))

    @Test fun homeFromAnotherAppClosesFolder() =
        assertEquals(HomeAction.CLOSE_FOLDER, homeIntentAction(dialogOpen = false, drawerOpen = false, folderOpen = true, alreadyHome = false))

    @Test fun homeWithDrawerAndFolderClosesDrawer() =
        assertEquals(HomeAction.CLOSE_DRAWER, homeIntentAction(dialogOpen = false, drawerOpen = true, folderOpen = true, alreadyHome = true))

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

    @Test fun homeClosesPickerFirst() = assertEquals(
        HomeAction.CLOSE_PICKER,
        homeIntentAction(dialogOpen = false, drawerOpen = false, folderOpen = true, alreadyHome = true, pickerOpen = true),
    )

    @Test fun homeClosesWidgetFrame() = assertEquals(
        HomeAction.CLOSE_WIDGET_FRAME,
        homeIntentAction(dialogOpen = false, drawerOpen = false, folderOpen = false, alreadyHome = true, widgetFrameOpen = true),
    )

    @Test fun dialogStillWins() = assertEquals(
        HomeAction.CLOSE_DIALOG,
        homeIntentAction(dialogOpen = true, drawerOpen = false, folderOpen = false, alreadyHome = true, pickerOpen = true),
    )
}
