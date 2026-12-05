package io.github.simplelauncher.widget

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.View
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.HomeTouch
import io.github.simplelauncher.ui.homeGestures
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/**
 * A widget is an Android View inside Compose. These pin how touches are shared between it, the
 * pager, the widget's long press and the global gestures (Launcher3/Nova behaviour).
 */
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WidgetTouchTest {

    @get:Rule val rule = createComposeRule()

    private var clicks = 0
    private val events = mutableListOf<String>()
    private val fired = mutableListOf<HomeTouch>()
    private lateinit var pager: PagerState

    /** A clickable widget. */
    private fun clickable(context: Context) = View(context).apply { setOnClickListener { clicks++ } }

    /** A widget that scrolls (like a list): it asks its parents not to intercept once it moves. */
    @SuppressLint("ClickableViewAccessibility")
    private fun scrolling(context: Context) = object : View(context) {
        override fun onTouchEvent(event: MotionEvent): Boolean {
            if (event.actionMasked == MotionEvent.ACTION_MOVE) parent?.requestDisallowInterceptTouchEvent(true)
            return true
        }
    }

    private fun setUp(widget: (Context) -> View = ::clickable) {
        rule.setContent {
            pager = rememberPagerState { 2 }
            val side = with(LocalDensity.current) { 200.dp.toPx() }
            Box(
                Modifier.size(400.dp, 800.dp).testTag("home").homeGestures(
                    enabled = true,
                    onTouch = { fired += it },
                    blocked = { it.x < side && it.y < side },
                ),
            ) {
                HorizontalPager(state = pager, modifier = Modifier.fillMaxSize()) { page ->
                    Box(Modifier.fillMaxSize()) {
                        if (page == 0) {
                            AndroidView(
                                factory = widget,
                                modifier = Modifier.size(200.dp).testTag("widget").widgetTouch(
                                    enabled = true,
                                    onLongPress = { events += "longPress" },
                                    onDragStart = { events += "dragStart" },
                                    onDrag = { if (events.lastOrNull() != "drag") events += "drag" },
                                    onDragEnd = { events += "dragEnd" },
                                    onDragCancel = { events += "dragCancel" },
                                ),
                            )
                        }
                    }
                }
            }
        }
    }

    private fun holdLongPress() = rule.mainClock.advanceTimeBy(1_000)

    @Test fun tapClicksWidget() {
        setUp()
        rule.onNodeWithTag("widget").performTouchInput { click() }
        rule.waitForIdle()
        assertEquals(1, clicks)
        assertEquals(emptyList<String>(), events)
    }

    @Test fun horizontalSwipeFlipsPage() {
        setUp()
        rule.onNodeWithTag("widget").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(1, pager.currentPage)
        assertEquals(0, clicks)
        assertEquals(emptyList<String>(), events)
    }

    @Test fun scrollingWidgetKeepsSwipe() {
        setUp(::scrolling)
        rule.onNodeWithTag("widget").performTouchInput { swipeLeft() }
        rule.waitForIdle()
        assertEquals(0, pager.currentPage)
        assertEquals(0f, pager.currentPageOffsetFraction)
    }

    @Test fun longPressPicksUp() {
        setUp()
        rule.onNodeWithTag("widget").performTouchInput { down(center) }
        holdLongPress()
        rule.onNodeWithTag("widget").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(listOf("longPress"), events)
        assertEquals(0, clicks)
    }

    @Test fun longPressThenMoveDrags() {
        setUp()
        rule.onNodeWithTag("widget").performTouchInput { down(center) }
        holdLongPress()
        rule.onNodeWithTag("widget").performTouchInput {
            for (i in 1..6) moveBy(Offset(20f, 0f))
            up()
        }
        rule.waitForIdle()
        assertEquals(listOf("longPress", "dragStart", "drag", "dragEnd"), events)
        assertEquals(0, pager.currentPage)
        assertEquals(0f, pager.currentPageOffsetFraction)
        assertEquals(0, clicks)
    }

    @Test fun movedBeforeTimeoutIsNoLongPress() {
        setUp()
        rule.onNodeWithTag("widget").performTouchInput {
            down(center)
            moveBy(Offset(0f, 40f))
        }
        holdLongPress()
        rule.onNodeWithTag("widget").performTouchInput { up() }
        rule.waitForIdle()
        assertEquals(emptyList<String>(), events)
    }

    @Test fun gesturesBlockedOnWidget() {
        setUp()
        rule.onNodeWithTag("widget").performTouchInput { swipeUp() }
        rule.waitForIdle()
        assertEquals(emptyList<HomeTouch>(), fired)
        rule.onNodeWithTag("home").performTouchInput { swipeUp(startY = bottom - 50f, endY = bottom - 600f) }
        rule.waitForIdle()
        assertEquals(listOf(HomeTouch.Fired(Gesture.SWIPE_UP)), fired)
    }
}
