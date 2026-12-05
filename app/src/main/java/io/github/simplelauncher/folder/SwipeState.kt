package io.github.simplelauncher.folder

import androidx.compose.runtime.saveable.Saver
import io.github.simplelauncher.gestures.ActionCodec
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.layout.SwipeAction

/** Saves a [SwipeAction] as text, so the Edit-folder dialog keeps the user's choice across rotation. */
object SwipeState {
    private const val NONE = "NONE"
    private const val FIRST_APP = "FIRST_APP"
    private const val ENTRY = "ENTRY:"
    private const val ACTION = "ACTION:"

    fun save(swipe: SwipeAction): String = when (swipe) {
        SwipeAction.None -> NONE
        SwipeAction.FirstApp -> FIRST_APP
        is SwipeAction.App -> ENTRY + swipe.entryId
        is SwipeAction.Global -> ACTION + ActionCodec.encode(swipe.action)
    }

    fun restore(saved: String): SwipeAction = when {
        saved == NONE -> SwipeAction.None
        saved.startsWith(ENTRY) -> saved.removePrefix(ENTRY).toLongOrNull()?.let { SwipeAction.App(it) } ?: SwipeAction.FirstApp
        saved.startsWith(ACTION) -> ActionCodec.decode(saved.removePrefix(ACTION))
            ?.takeIf { it != LauncherAction.None }
            ?.let { SwipeAction.Global(it) } ?: SwipeAction.FirstApp
        else -> SwipeAction.FirstApp
    }

    val Saver: Saver<SwipeAction, String> = Saver(save = { save(it) }, restore = { restore(it) })
}
