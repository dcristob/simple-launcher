package io.github.simplelauncher.folder

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.layout.FolderEntry
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.layout.SwipeAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FolderGesturesTest {

    private fun k(p: String) = AppKey(p, "$p.Main", 0)
    private val a = FolderEntry(1, k("a"))
    private val b = FolderEntry(2, k("b"))
    private val c = FolderEntry(3, k("c"))
    private fun folder(swipe: SwipeAction = SwipeAction.FirstApp, cover: Boolean = false, entries: List<FolderEntry> = listOf(a, b, c)) =
        ItemContent.Folder("F", entries, swipe, cover)

    @Test fun default_tapOpens_swipeLaunchesFirst() {
        assertEquals(FolderAction.Open, FolderGestures.onTap(folder()))
        assertEquals(FolderAction.Launch(k("a")), FolderGestures.onSwipeUp(folder()))
    }

    @Test fun chosenApp_swipeLaunchesIt() =
        assertEquals(FolderAction.Launch(k("b")), FolderGestures.onSwipeUp(folder(SwipeAction.App(2))))

    @Test fun chosenAppMissing_fallsBackToFirst() =
        assertEquals(FolderAction.Launch(k("a")), FolderGestures.onSwipeUp(folder(SwipeAction.App(99))))

    @Test fun none_swipeDoesNothing() =
        assertEquals(FolderAction.Nothing, FolderGestures.onSwipeUp(folder(SwipeAction.None)))

    @Test fun cover_tapLaunchesTarget_swipeOpens() {
        val f = folder(SwipeAction.App(3), cover = true)
        assertEquals(FolderAction.Launch(k("c")), FolderGestures.onTap(f))
        assertEquals(FolderAction.Open, FolderGestures.onSwipeUp(f))
    }

    @Test fun coverWithNone_tapLaunchesFirst() =
        assertEquals(FolderAction.Launch(k("a")), FolderGestures.onTap(folder(SwipeAction.None, cover = true)))

    @Test fun coverIcon_nullWithoutCover_targetWithCover() {
        assertNull(FolderGestures.coverIcon(folder(SwipeAction.App(2))))
        assertEquals(k("b"), FolderGestures.coverIcon(folder(SwipeAction.App(2), cover = true)))
        assertEquals(k("a"), FolderGestures.coverIcon(folder(SwipeAction.None, cover = true)))
    }

    @Test fun emptyFolder_tapOpens_swipeNothing() {
        val f = folder(cover = true, entries = emptyList())
        assertEquals(FolderAction.Open, FolderGestures.onTap(f))
        assertEquals(FolderAction.Nothing, FolderGestures.onSwipeUp(folder(entries = emptyList())))
    }

    @Test fun globalSwipeRunsAction() {
        val f = folder(SwipeAction.Global(LauncherAction.LockScreen))
        assertEquals(FolderAction.Run(LauncherAction.LockScreen), FolderGestures.onSwipeUp(f))
        assertEquals(FolderAction.Open, FolderGestures.onTap(f))
        assertNull(FolderGestures.coverIcon(f))
    }

    @Test fun coverModeGlobalTapRunsAction() {
        val f = folder(SwipeAction.Global(LauncherAction.OpenRecents), cover = true)
        assertEquals(FolderAction.Run(LauncherAction.OpenRecents), FolderGestures.onTap(f))
        assertEquals(FolderAction.Open, FolderGestures.onSwipeUp(f))
        assertEquals(k("a"), FolderGestures.coverIcon(f))
    }
}
