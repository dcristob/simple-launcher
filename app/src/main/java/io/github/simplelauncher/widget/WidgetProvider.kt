package io.github.simplelauncher.widget

/**
 * A widget provider (an app's `AppWidgetProvider` receiver) for one user profile. Pure Kotlin; the
 * Android glue converts it to a `ComponentName` and a `UserHandle`.
 */
data class WidgetProvider(val packageName: String, val className: String, val userSerial: Long) {
    /** `ComponentName.flattenToString()` form: "pkg/cls" (the class always fully qualified). */
    fun component(): String = "$packageName/$className"

    companion object {
        /** Parses [component] ("pkg/cls" or "pkg/.Cls"); null if either is unreadable. */
        fun of(component: String?, userSerial: Long?): WidgetProvider? {
            if (component == null || userSerial == null) return null
            val slash = component.indexOf('/')
            if (slash <= 0 || slash == component.length - 1) return null
            val pkg = component.substring(0, slash)
            val cls = component.substring(slash + 1).let { if (it.startsWith(".")) pkg + it else it }
            return WidgetProvider(pkg, cls, userSerial)
        }
    }
}

/** A widget about to be placed: its provider, the host ID bound to it, and its size in cells. */
data class NewWidget(val provider: WidgetProvider, val appWidgetId: Int, val span: io.github.simplelauncher.layout.Span)
