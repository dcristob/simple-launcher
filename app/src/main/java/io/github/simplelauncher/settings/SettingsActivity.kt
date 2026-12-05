package io.github.simplelauncher.settings

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.LauncherApplication
import io.github.simplelauncher.icons.IconPackInfo
import io.github.simplelauncher.system.LauncherAccessibilityService
import io.github.simplelauncher.ui.LauncherTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Launcher settings, in their own task (like Nova Settings). Changes apply to home immediately. */
class SettingsActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        val container = (application as LauncherApplication).container
        // Writes use the app scope, so a change isn't lost if the activity closes right away.
        fun save(block: suspend () -> Unit) {
            container.appScope.launch { block() }
        }
        setContent {
            val appearance by container.appearance.collectAsStateWithLifecycle()
            LauncherTheme(appearance.general) {
                var screen by rememberSaveable { mutableStateOf(Screen.MAIN) }
                BackHandler(enabled = screen != Screen.MAIN) { screen = screen.parent }
                val back = { screen = screen.parent }
                val apps by container.appRepository.apps.collectAsStateWithLifecycle()
                when (screen) {
                    Screen.MAIN -> SettingsScreen(
                        onOpen = { section ->
                            screen = when (section) {
                                SettingsSection.DRAWER -> Screen.DRAWER
                                SettingsSection.ICONS -> Screen.ICONS
                                SettingsSection.LABELS -> Screen.LABELS
                                SettingsSection.GESTURES -> Screen.GESTURES
                            }
                        },
                        onBack = ::finish,
                    )
                    Screen.GESTURES -> {
                        val bindings by container.gestureBindings.collectAsStateWithLifecycle()
                        val serviceOn by LauncherAccessibilityService.connected.collectAsStateWithLifecycle()
                        GestureSettingsScreen(
                            bindings = bindings,
                            apps = apps,
                            serviceOn = serviceOn,
                            onSet = { g, a -> save { container.settings.setGesture(g, a) } },
                            onBack = back,
                        )
                    }
                    Screen.ICONS -> {
                        val packs by produceState<List<IconPackInfo>?>(null) {
                            value = withContext(Dispatchers.IO) { runCatching { container.iconPacks.installed() }.getOrDefault(emptyList()) }
                        }
                        IconSettingsScreen(
                            icons = appearance.icons,
                            packs = packs,
                            onChange = { change -> save { container.settings.update { it.copy(icons = change(it.icons)) } } },
                            onBack = back,
                        )
                    }
                    Screen.LABELS -> LabelSettingsScreen(
                        appearance = appearance,
                        onChange = { area, change -> save { container.settings.update { it.copy(labels = it.labels + (area to change(it.label(area)))) } } },
                        onBack = back,
                    )
                    Screen.DRAWER -> DrawerSettingsScreen(
                        hiddenCount = apps.count { it.hidden },
                        onHiddenApps = { screen = Screen.HIDDEN_APPS },
                        onBack = back,
                    )
                    Screen.HIDDEN_APPS -> HiddenAppsScreen(
                        apps = apps,
                        onSetHidden = { key, hidden -> save { container.customizations.setHidden(key, hidden) } },
                        onBack = back,
                    )
                }
            }
        }
    }

    private enum class Screen {
        MAIN, GESTURES, ICONS, LABELS, DRAWER, HIDDEN_APPS;

        val parent: Screen get() = if (this == HIDDEN_APPS) DRAWER else MAIN
    }
}
