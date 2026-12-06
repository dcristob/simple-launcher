package io.github.simplelauncher.widget

import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.DropTarget
import io.github.simplelauncher.layout.Span

/** The widget system calls the add flow and the janitor need. */
interface WidgetBinder {
    fun allocateId(): Int
    fun deleteId(id: Int)

    /** Binds without asking when the user already allowed it (or we may); false means "ask the user". */
    fun bindIfAllowed(id: Int, provider: WidgetProvider, span: Span): Boolean
}

/** Where a widget being added goes. */
sealed interface AddTarget {
    /** Dropped from the picker on this cell (its top-left). */
    data class Drop(val target: DropTarget) : AddTarget

    /** Tapped in the picker: the first free area from this page on. */
    data class FirstFree(val page: Int) : AddTarget

    /** A "Tap to set up" placeholder row getting a new binding; it keeps its place and size. */
    data class Existing(val rowId: Long) : AddTarget
}

/** A widget between allocation and placement. Kept in saved state, so it survives process death. */
data class PendingWidget(
    val appWidgetId: Int,
    val provider: WidgetProvider,
    val span: Span,
    val needsConfigure: Boolean,
    val target: AddTarget,
) {
    /** A versioned, single-line form: "1|id|pkg|cls|user|spanX|spanY|configure|target…". */
    fun encode(): String {
        val t = when (target) {
            is AddTarget.Drop -> "D|${target.target.container.name}|${target.target.page}|${target.target.cell.x}|${target.target.cell.y}"
            is AddTarget.FirstFree -> "F|${target.page}"
            is AddTarget.Existing -> "E|${target.rowId}"
        }
        val c = if (needsConfigure) 1 else 0
        return "1|$appWidgetId|${provider.packageName}|${provider.className}|${provider.userSerial}|${span.x}|${span.y}|$c|$t"
    }

    companion object {
        /** The [encode]d form back; null for anything unreadable. */
        fun decode(s: String?): PendingWidget? = runCatching {
            val f = s?.split('|') ?: return null
            if (f.size < 10 || f[0] != "1") return null
            val target = when (f[8]) {
                "D" -> AddTarget.Drop(DropTarget(Container.valueOf(f[9]), f[10].toInt(), Cell(f[11].toInt(), f[12].toInt())))
                "F" -> AddTarget.FirstFree(f[9].toInt())
                "E" -> AddTarget.Existing(f[9].toLong())
                else -> return null
            }
            PendingWidget(
                appWidgetId = f[1].toInt(),
                provider = WidgetProvider(f[2], f[3], f[4].toLong()),
                span = Span(f[5].toInt(), f[6].toInt()),
                needsConfigure = when (f[7]) { "1" -> true; "0" -> false; else -> return null },
                target = target,
            )
        }.getOrNull()
    }
}

/** What the activity does next for the widget being added. */
sealed interface AddStep {
    /** Ask the user to allow binding (ACTION_APPWIDGET_BIND). */
    data class LaunchBind(val appWidgetId: Int, val provider: WidgetProvider) : AddStep

    /** Open the widget's own configuration screen. */
    data class LaunchConfigure(val appWidgetId: Int) : AddStep

    /** Put it in the layout, then report back with [WidgetAddFlow.onPlaced]. */
    data class Place(val pending: PendingWidget) : AddStep

    /** Nothing more to do (finished, cancelled or a stray result). */
    data object Done : AddStep
}

/**
 * Adding a widget: allocate an ID, bind it (asking the user if needed), let the widget configure
 * itself if it wants to, then place it. Any cancel or failure frees the ID, so none leaks.
 */
class WidgetAddFlow(private val binder: WidgetBinder) {

    /** The widget being added; set it to a decoded saved value to resume after process death. */
    var pending: PendingWidget? = null

    fun start(provider: WidgetProvider, span: Span, needsConfigure: Boolean, target: AddTarget): AddStep {
        abandon()
        val id = binder.allocateId()
        val p = PendingWidget(id, provider, span, needsConfigure, target)
        pending = p
        return if (binder.bindIfAllowed(id, provider, span)) afterBind(p) else AddStep.LaunchBind(id, provider)
    }

    fun onBindResult(ok: Boolean): AddStep {
        val p = pending ?: return AddStep.Done
        return if (ok) afterBind(p) else cancel()
    }

    /**
     * The configure screen's result. [appWidgetId] is the ID the result names, if it names one: a
     * result for another widget (a stale screen finishing late) is ignored and the pending one kept.
     */
    fun onConfigureResult(ok: Boolean, appWidgetId: Int? = null): AddStep {
        val p = pending ?: return AddStep.Done
        if (appWidgetId != null && appWidgetId != p.appWidgetId) return AddStep.Done
        return if (ok) AddStep.Place(p) else cancel()
    }

    /** The layout took the widget ([ok]) or had no room for it, which frees the ID. */
    fun onPlaced(ok: Boolean) {
        val p = pending ?: return
        if (!ok) binder.deleteId(p.appWidgetId)
        pending = null
    }

    /** Drops the widget in progress, freeing its ID. */
    fun abandon() {
        pending?.let { binder.deleteId(it.appWidgetId) }
        pending = null
    }

    private fun afterBind(p: PendingWidget): AddStep = if (p.needsConfigure) AddStep.LaunchConfigure(p.appWidgetId) else AddStep.Place(p)

    private fun cancel(): AddStep {
        abandon()
        return AddStep.Done
    }
}
