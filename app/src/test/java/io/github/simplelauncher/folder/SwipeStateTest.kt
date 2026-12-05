package io.github.simplelauncher.folder

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.layout.SwipeAction
import org.junit.Assert.assertEquals
import org.junit.Test

class SwipeStateTest {

    @Test fun roundTripsEverySwipeAction() {
        listOf(
            SwipeAction.None,
            SwipeAction.FirstApp,
            SwipeAction.App(42),
            SwipeAction.Global(LauncherAction.LockScreen),
            SwipeAction.Global(LauncherAction.LaunchApp(AppKey("p", "p.Main", 10))),
        ).forEach { assertEquals(it, SwipeState.restore(SwipeState.save(it))) }
    }

    @Test fun garbageRestoresFirstApp() = assertEquals(SwipeAction.FirstApp, SwipeState.restore("???"))
}
