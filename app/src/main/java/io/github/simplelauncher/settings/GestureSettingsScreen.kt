package io.github.simplelauncher.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.GestureBindings
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.system.AccessibilityHelpDialog
import io.github.simplelauncher.system.openAccessibilitySettings

/** The Gestures section: the accessibility service's state, then what each gesture does. */
@Composable
fun GestureSettingsScreen(
    bindings: GestureBindings,
    apps: List<AppInfo>,
    serviceOn: Boolean,
    onSet: (Gesture, LauncherAction) -> Unit,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val labels = remember(apps) { apps.associateBy { it.key } }
    var editing by rememberSaveable { mutableStateOf<Gesture?>(null) }
    var showHelp by rememberSaveable { mutableStateOf(false) }

    SettingsScaffold(stringResource(R.string.settings_gestures), onBack) {
        item {
            SettingRow(
                title = stringResource(R.string.settings_accessibility),
                summary = stringResource(if (serviceOn) R.string.settings_accessibility_on else R.string.settings_accessibility_off),
                onClick = { if (serviceOn) openAccessibilitySettings(context) else showHelp = true },
            )
        }
        Gesture.entries.forEach { gesture ->
            item(key = gesture.name) {
                SettingRow(
                    title = stringResource(gestureName(gesture)),
                    summary = actionLabel(bindings[gesture], labels),
                    onClick = { editing = gesture },
                )
            }
        }
    }

    editing?.let { gesture ->
        ActionPickerDialog(
            title = stringResource(gestureName(gesture)),
            current = bindings[gesture],
            apps = apps,
            onDismiss = { editing = null },
            onPick = { action ->
                onSet(gesture, action)
                editing = null
            },
        )
    }
    if (showHelp) AccessibilityHelpDialog(onDismiss = { showHelp = false })
}
