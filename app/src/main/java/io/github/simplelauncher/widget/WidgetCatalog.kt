package io.github.simplelauncher.widget

import java.text.Collator

/** A widget offered by the picker, with its spans on the current grid. */
data class PickerWidget(val spec: WidgetSpec, val spans: WidgetSpans)

/** One app's widgets in the picker (an app in another profile is its own group). */
data class WidgetGroup(val packageName: String, val userSerial: Long, val appLabel: String, val widgets: List<PickerWidget>)

/** Builds the picker's list: grouped by app, alphabetical, without widgets that can't be placed. */
object WidgetCatalog {

    fun groups(
        specs: List<WidgetSpec>,
        appLabel: (packageName: String, userSerial: Long) -> String?,
        cell: CellSize,
        columns: Int,
        rows: Int,
    ): List<WidgetGroup> {
        val collator = Collator.getInstance()
        return specs
            .filter { it.showInPicker }
            .mapNotNull { spec -> WidgetSizing.spans(spec, cell, columns, rows)?.let { PickerWidget(spec, it) } }
            .groupBy { it.spec.provider.packageName to it.spec.provider.userSerial }
            .map { (key, widgets) ->
                val (pkg, user) = key
                WidgetGroup(pkg, user, appLabel(pkg, user) ?: pkg, widgets.sortedWith(compareBy(collator) { it.spec.label }))
            }
            .sortedWith(compareBy<WidgetGroup, String>(collator) { it.appLabel }.thenBy { it.userSerial }.thenBy { it.packageName })
    }
}
