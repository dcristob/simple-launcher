package io.github.simplelauncher.folder

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.layout.FolderEntry
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.layout.SwipeAction

sealed interface FolderAction {
    data object Open : FolderAction
    data class Launch(val app: AppKey) : FolderAction
    data object Nothing : FolderAction
}

/**
 * What tapping and swiping up on a folder icon do (Nova): tap opens, swipe up launches the swipe
 * target. In cover mode the two swap, and the icon shows the app that a tap launches.
 * "First app" is the first entry given, so callers pass only the apps that currently resolve.
 */
object FolderGestures {

    fun swipeTarget(folder: ItemContent.Folder): FolderEntry? = when (val swipe = folder.swipe) {
        SwipeAction.None -> null
        SwipeAction.FirstApp -> folder.entries.firstOrNull()
        is SwipeAction.App -> folder.entries.firstOrNull { it.id == swipe.entryId } ?: folder.entries.firstOrNull()
    }

    fun onTap(folder: ItemContent.Folder): FolderAction =
        if (folder.coverMode) coverEntry(folder)?.let { FolderAction.Launch(it.app) } ?: FolderAction.Open
        else FolderAction.Open

    fun onSwipeUp(folder: ItemContent.Folder): FolderAction =
        if (folder.coverMode) FolderAction.Open
        else swipeTarget(folder)?.let { FolderAction.Launch(it.app) } ?: FolderAction.Nothing

    /** The app whose icon replaces the 4-app preview, or null to draw the preview. */
    fun coverIcon(folder: ItemContent.Folder): AppKey? = if (folder.coverMode) coverEntry(folder)?.app else null

    private fun coverEntry(folder: ItemContent.Folder) = swipeTarget(folder) ?: folder.entries.firstOrNull()
}
