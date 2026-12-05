package io.github.simplelauncher.system

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.accessibility.AccessibilityEvent
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference

/**
 * Lets gestures lock the screen (a normal lock: biometric unlock keeps working), open notifications
 * and quick settings, and show recent apps. It receives no events and can't read the screen.
 */
class LauncherAccessibilityService : AccessibilityService(), GlobalActionPerformer {

    override fun onServiceConnected() {
        super.onServiceConnected()
        current = WeakReference(this)
        _connected.value = true
    }

    override fun onUnbind(intent: Intent?): Boolean {
        disconnect()
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        disconnect()
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    override fun perform(globalAction: Int): Boolean = performGlobalAction(globalAction)

    private fun disconnect() {
        if (current.get() === this) {
            current = WeakReference(null)
            _connected.value = false
        }
    }

    companion object {
        @Volatile private var current = WeakReference<LauncherAccessibilityService>(null)
        private val _connected = MutableStateFlow(false)

        /** Whether the service is enabled and running. */
        val connected: StateFlow<Boolean> = _connected.asStateFlow()

        /** The running service, or null when it isn't enabled. */
        val instance: GlobalActionPerformer? get() = current.get()
    }
}
