package io.github.simplelauncher.ui

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.HomeTouch
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HomeGesturesTest {

    @get:Rule val rule = createComposeRule()

    /**
     * An icon drag disables the home gestures as it starts. That must not cancel the icon's own gesture
     * (it did: removing the parent's pointer node dropped the whole hit path, cancelling the drag).
     */
    @Test fun disablingDuringAChildGestureDoesNotCancelIt() {
        var enabled by mutableStateOf(true)
        val events = mutableListOf<String>()
        rule.setContent {
            Box(Modifier.size(300.dp).homeGestures(enabled = enabled, onTouch = {})) {
                Box(
                    Modifier.size(100.dp).testTag("child").pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                            events += "down"
                            while (true) {
                                val change = awaitPointerEvent().changes.first()
                                if (!change.pressed) {
                                    // A system cancel arrives as an already-consumed release.
                                    events += if (change.isConsumed) "cancel" else "up"
                                    break
                                }
                                events += "move"
                            }
                        }
                    },
                )
            }
        }
        rule.onNodeWithTag("child").performTouchInput {
            down(center)
            moveBy(Offset(2f, 2f))
        }
        enabled = false
        rule.waitForIdle()
        rule.onNodeWithTag("child").performTouchInput {
            moveBy(Offset(2f, 2f))
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf("down", "move", "move", "up"), events)
    }

    /** After a drag (gestures disabled, then enabled again) the very next swipe works. */
    @Test fun reEnabledGesturesClassifyTheNextTouch() {
        var enabled by mutableStateOf(true)
        val fired = mutableListOf<HomeTouch>()
        rule.setContent {
            Box(Modifier.size(400.dp).testTag("home").homeGestures(enabled = enabled, onTouch = { fired += it }))
        }
        enabled = false
        rule.waitForIdle()
        rule.onNodeWithTag("home").performTouchInput { swipeUp() }
        enabled = true
        rule.waitForIdle()
        assertEquals(emptyList<HomeTouch>(), fired)
        rule.onNodeWithTag("home").performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertEquals(listOf(HomeTouch.Fired(Gesture.SWIPE_UP)), fired)
    }

    /**
     * A swipe up with a natural sideways drift (about 15°) opens the drawer and leaves the pager
     * alone: once the home screen claims a vertical swipe, the pager must not take it over.
     */
    @Test fun slantedSwipeUpBeatsThePager() {
        val fired = mutableListOf<HomeTouch>()
        lateinit var pager: PagerState
        rule.setContent {
            pager = rememberPagerState { 3 }
            Box(Modifier.size(400.dp, 800.dp).testTag("home").homeGestures(enabled = true, onTouch = { fired += it })) {
                HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { Box(Modifier.fillMaxSize()) }
            }
        }
        rule.onNodeWithTag("home").performTouchInput {
            val start = Offset(centerX, bottom - 100f)
            down(start)
            // 20 steps up and to the left: 600 px up, 160 px sideways.
            for (i in 1..20) moveTo(start + Offset(-8f * i, -30f * i))
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf(HomeTouch.Fired(Gesture.SWIPE_UP)), fired)
        assertEquals(0, pager.currentPage)
        assertEquals(0f, pager.currentPageOffsetFraction)
    }
}
