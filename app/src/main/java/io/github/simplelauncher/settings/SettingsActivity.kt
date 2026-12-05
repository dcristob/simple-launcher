package io.github.simplelauncher.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.LauncherApplication
import io.github.simplelauncher.system.LauncherAccessibilityService
import io.github.simplelauncher.ui.LauncherTheme
import kotlinx.coroutines.launch

/** Launcher settings, in their own task (like Nova Settings). Changes apply to home immediately. */
class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as LauncherApplication).container
        setContent {
            LauncherTheme {
                var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
                BackHandler(enabled = screen != Screen.MAIN) { screen = Screen.MAIN }
                when (screen) {
                    Screen.MAIN -> SettingsScreen(onGestures = { screen = Screen.GESTURES }, onBack = ::finish)
                    Screen.GESTURES -> {
                        val bindings by container.gestureBindings.collectAsStateWithLifecycle()
                        val apps by container.appRepository.apps.collectAsStateWithLifecycle()
                        val serviceOn by LauncherAccessibilityService.connected.collectAsStateWithLifecycle()
                        GestureSettingsScreen(
                            bindings = bindings,
                            apps = apps,
                            serviceOn = serviceOn,
                            // The app scope, so a change isn't lost if the activity closes right away.
                            onSet = { g, a -> container.appScope.launch { container.settings.setGesture(g, a) } },
                            onBack = { screen = Screen.MAIN },
                        )
                    }
                }
            }
        }
    }

    private enum class Screen { MAIN, GESTURES }
}
