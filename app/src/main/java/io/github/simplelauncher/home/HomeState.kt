package io.github.simplelauncher.home

import android.content.Intent
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

enum class HomeAction { CLOSE_DIALOG, CLOSE_PICKER, CLOSE_DRAWER, CLOSE_FOLDER, CLOSE_WIDGET_FRAME, HOME_GESTURE, NONE }

/**
 * What a Home press does. Nova-like: it closes an open dialog, else the widget picker, else the
 * drawer, else an open folder, else a widget's resize frame;
 * if already on the home screen it runs the "Home pressed" gesture; when returning from another app
 * it leaves the page alone.
 */
fun homeIntentAction(
    dialogOpen: Boolean,
    drawerOpen: Boolean,
    folderOpen: Boolean,
    alreadyHome: Boolean,
    pickerOpen: Boolean = false,
    widgetFrameOpen: Boolean = false,
): HomeAction = when {
    dialogOpen -> HomeAction.CLOSE_DIALOG
    pickerOpen -> HomeAction.CLOSE_PICKER
    drawerOpen -> HomeAction.CLOSE_DRAWER
    folderOpen -> HomeAction.CLOSE_FOLDER
    widgetFrameOpen -> HomeAction.CLOSE_WIDGET_FRAME
    alreadyHome -> HomeAction.HOME_GESTURE
    else -> HomeAction.NONE
}

/**
 * Whether a Home intent found us already on the home screen (as Launcher3 decides it). The activity's
 * lifecycle can't tell: Android pauses it before delivering the intent even when it's in front.
 */
fun isAlreadyHome(hasWindowFocus: Boolean, intentFlags: Int): Boolean =
    hasWindowFocus && intentFlags and Intent.FLAG_ACTIVITY_BROUGHT_TO_FRONT == 0

/**
 * Keeps a just-created page in the pager after a drop onto the spare page, until the stored page
 * count includes it (or the drop is rejected). Without it the pager briefly loses the page and
 * falls back to an earlier one.
 */
class PageHold {
    var pages by mutableIntStateOf(0)
        private set

    fun onDrop(targetPage: Int, storedPages: Int) {
        if (targetPage >= storedPages) pages = targetPage + 1
    }

    fun onStoredPagesChanged(stored: Int) {
        if (stored >= pages) pages = 0
    }

    fun onRejected() {
        pages = 0
    }
}
