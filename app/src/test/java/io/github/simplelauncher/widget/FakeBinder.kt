package io.github.simplelauncher.widget

import io.github.simplelauncher.layout.Span

/** Records what the add flow and the janitor ask of the widget system. */
class FakeBinder(var allowed: Boolean = true, private var nextId: Int = 100) : WidgetBinder {
    val allocated = mutableListOf<Int>()
    val deleted = mutableListOf<Int>()
    val bound = mutableListOf<Int>()

    override fun allocateId(): Int = nextId++.also { allocated += it }
    override fun deleteId(id: Int) {
        deleted += id
    }
    override fun bindIfAllowed(id: Int, provider: WidgetProvider, span: Span): Boolean = allowed.also { if (it) bound += id }
}
