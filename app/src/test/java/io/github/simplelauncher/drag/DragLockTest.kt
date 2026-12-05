package io.github.simplelauncher.drag

import androidx.compose.ui.geometry.Offset
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.widget.WidgetProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DragLockTest {

    @Test fun lockedRefusesEveryDragSource() {
        var told = 0
        val drag = DragController().apply {
            locked = true
            onLocked = { told++ }
        }
        val app = ItemContent.App(AppKey("a", "a.Main", 0))
        val widget = ItemContent.Widget(WidgetProvider("w", "w.P", 0), null)
        DragSource.entries.forEach { source ->
            val content = if (source == DragSource.PICKER) widget else app
            drag.start(DragSubject(content, null, source), Offset(1f, 1f))
            assertFalse(source.name, drag.isDragging)
        }
        assertEquals(DragSource.entries.size, told)
    }

    @Test fun refuseLockedExplainsOnce() {
        var told = 0
        val drag = DragController().apply { onLocked = { told++ } }
        assertFalse(drag.refuseLocked())
        drag.locked = true
        assertTrue(drag.refuseLocked())
        assertEquals(1, told)
    }

    @Test fun unlockedStarts() {
        val drag = DragController()
        drag.start(DragSubject(ItemContent.App(AppKey("a", "a.Main", 0)), 1L, DragSource.HOME), Offset.Zero)
        assertTrue(drag.isDragging)
    }
}
