package io.github.simplelauncher.pin

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.layout.LayoutRepository

/** Puts a newly pinned shortcut on home unless it is already there (desktop, dock or folder). True if added. */
suspend fun placePinned(key: AppKey, layout: LayoutRepository, preferredPage: Int): Boolean {
    if (layout.containsApp(key)) return false
    return layout.addApp(key, preferredPage)
}
