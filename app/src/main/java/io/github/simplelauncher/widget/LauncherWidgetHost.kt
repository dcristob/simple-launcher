package io.github.simplelauncher.widget

import android.appwidget.AppWidgetHost
import android.content.Context
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

/** The launcher's one widget host. Listening follows the home activity's start/stop. */
class LauncherWidgetHost(context: Context) : AppWidgetHost(context, HOST_ID) {

    private val changes = MutableSharedFlow<Unit>(extraBufferCapacity = 1, onBufferOverflow = BufferOverflow.DROP_OLDEST)

    /** Emits when installed widget providers change (an app update added or dropped one). */
    val providerChanges: SharedFlow<Unit> = changes

    override fun onProvidersChanged() {
        changes.tryEmit(Unit)
    }

    companion object {
        const val HOST_ID = 1024
    }
}
