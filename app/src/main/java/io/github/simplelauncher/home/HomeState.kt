package io.github.simplelauncher.home

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue

enum class HomeAction { CLOSE_DRAWER, FIRST_PAGE, NONE }

/**
 * What a Home press does. Nova-like: it closes the drawer; if already on the home screen it goes to
 * the first page; when returning from another app it leaves the page alone.
 */
fun homeIntentAction(drawerOpen: Boolean, alreadyHome: Boolean): HomeAction = when {
    drawerOpen -> HomeAction.CLOSE_DRAWER
    alreadyHome -> HomeAction.FIRST_PAGE
    else -> HomeAction.NONE
}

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
