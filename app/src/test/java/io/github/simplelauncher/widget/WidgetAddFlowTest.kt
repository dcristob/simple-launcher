package io.github.simplelauncher.widget

import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.DropTarget
import io.github.simplelauncher.layout.Span
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WidgetAddFlowTest {

    private val binder = FakeBinder()
    private val flow = WidgetAddFlow(binder)
    private val provider = WidgetProvider("w.p", "w.p.Clock", 10)
    private val span = Span(2, 2)

    private fun start(needsConfigure: Boolean = false, target: AddTarget = AddTarget.FirstFree(0)) =
        flow.start(provider, span, needsConfigure, target)

    @Test fun allowedBindWithoutConfigurePlaces() {
        val step = start()
        assertEquals(AddStep.Place(PendingWidget(100, provider, span, false, AddTarget.FirstFree(0))), step)
        assertEquals(listOf(100), binder.bound)
    }

    @Test fun allowedBindWithConfigureLaunches() = assertEquals(AddStep.LaunchConfigure(100), start(needsConfigure = true))

    @Test fun deniedBindAsksUser() {
        binder.allowed = false
        assertEquals(AddStep.LaunchBind(100, provider), start())
    }

    @Test fun bindCancelFreesId() {
        binder.allowed = false
        start()
        assertEquals(AddStep.Done, flow.onBindResult(false))
        assertEquals(listOf(100), binder.deleted)
        assertNull(flow.pending)
    }

    @Test fun bindOkThenConfigure() {
        binder.allowed = false
        start(needsConfigure = true)
        assertEquals(AddStep.LaunchConfigure(100), flow.onBindResult(true))
    }

    @Test fun configureCancelFreesId() {
        start(needsConfigure = true)
        assertEquals(AddStep.Done, flow.onConfigureResult(false))
        assertEquals(listOf(100), binder.deleted)
        assertNull(flow.pending)
    }

    @Test fun configureOkPlaces() {
        start(needsConfigure = true)
        assertEquals(AddStep.Place(PendingWidget(100, provider, span, true, AddTarget.FirstFree(0))), flow.onConfigureResult(true))
    }

    @Test fun placementRejectedFreesId() {
        start()
        flow.onPlaced(false)
        assertEquals(listOf(100), binder.deleted)
        assertNull(flow.pending)
    }

    @Test fun placementOkKeepsId() {
        start()
        assertEquals(100, flow.pending?.appWidgetId)
        flow.onPlaced(true)
        assertTrue(binder.deleted.isEmpty())
        assertNull(flow.pending)
    }

    @Test fun startWhilePendingAbandonsOld() {
        start(needsConfigure = true)
        start(needsConfigure = true)
        assertEquals(listOf(100), binder.deleted)
        assertEquals(101, flow.pending?.appWidgetId)
    }

    @Test fun configureResultForOtherIdIgnored() {
        start(needsConfigure = true)
        assertEquals(AddStep.Done, flow.onConfigureResult(true, 9))
        assertEquals(100, flow.pending?.appWidgetId)
        assertEquals(emptyList<Int>(), binder.deleted)
        assertEquals(AddStep.Place(PendingWidget(100, provider, span, true, AddTarget.FirstFree(0))), flow.onConfigureResult(true, 100))
    }

    @Test fun configureResultWithoutIdAccepted() {
        start(needsConfigure = true)
        assertEquals(AddStep.Place(PendingWidget(100, provider, span, true, AddTarget.FirstFree(0))), flow.onConfigureResult(true, null))
    }

    @Test fun strayResultIsIgnored() {
        assertEquals(AddStep.Done, flow.onConfigureResult(true))
        assertEquals(AddStep.Done, flow.onBindResult(true))
        flow.onPlaced(false)
        assertTrue(binder.allocated.isEmpty() && binder.deleted.isEmpty())
    }

    @Test fun abandonFreesPending() {
        start(needsConfigure = true)
        flow.abandon()
        assertEquals(listOf(100), binder.deleted)
        assertNull(flow.pending)
    }

    @Test fun pendingSurvivesEncoding() {
        val targets = listOf(
            AddTarget.Drop(DropTarget(Container.DESKTOP, 2, Cell(3, 4))),
            AddTarget.FirstFree(1),
            AddTarget.Existing(77L),
        )
        for (t in targets) {
            val p = PendingWidget(42, provider, Span(4, 2), true, t)
            assertEquals(p, PendingWidget.decode(p.encode()))
        }
        assertNull(PendingWidget.decode("garbage"))
        assertNull(PendingWidget.decode("1|x|y"))
        assertNull(PendingWidget.decode(null))
    }

    @Test fun restoredFlowCompletes() {
        start(needsConfigure = true)
        val saved = flow.pending!!.encode()
        val restored = WidgetAddFlow(binder).apply { pending = PendingWidget.decode(saved) }
        assertEquals(AddStep.Place(PendingWidget.decode(saved)!!), restored.onConfigureResult(true))
    }
}
