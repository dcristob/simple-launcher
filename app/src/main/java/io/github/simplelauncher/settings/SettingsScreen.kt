package io.github.simplelauncher.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R

/** The areas of settings, in the order the settings home lists them. */
enum class SettingsSection { HOME, DOCK, DRAWER, SEARCH, FOLDERS, ICONS, LABELS, GESTURES, GENERAL, BACKUP }

/**
 * The settings home: one row per area, in the spec's order (Home, Dock, Drawer, Search, Folders, Icons,
 * Labels, Gestures, General, Backup).
 */
@Composable
fun SettingsScreen(onOpen: (SettingsSection) -> Unit, onBack: () -> Unit) {
    SettingsScaffold(stringResource(R.string.settings_title), onBack) {
        SettingsSection.entries.forEach { section ->
            item(key = section.name) {
                val (title, summary) = when (section) {
                    SettingsSection.HOME -> R.string.settings_home to R.string.settings_home_summary
                    SettingsSection.DOCK -> R.string.settings_dock to R.string.settings_dock_summary
                    SettingsSection.DRAWER -> R.string.settings_drawer to R.string.settings_drawer_summary
                    SettingsSection.SEARCH -> R.string.settings_search to R.string.settings_search_summary
                    SettingsSection.FOLDERS -> R.string.settings_folders to R.string.settings_folders_summary
                    SettingsSection.GENERAL -> R.string.settings_general to R.string.settings_general_summary
                    SettingsSection.ICONS -> R.string.settings_icons to R.string.settings_icons_summary
                    SettingsSection.LABELS -> R.string.settings_labels to R.string.settings_labels_summary
                    SettingsSection.GESTURES -> R.string.settings_gestures to R.string.settings_gestures_summary
                    SettingsSection.BACKUP -> R.string.settings_backup to R.string.settings_backup_summary
                }
                SettingRow(stringResource(title), stringResource(summary), onClick = { onOpen(section) })
            }
        }
    }
}

/** A settings page: a top bar with Back, and a list. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScaffold(title: String, onBack: () -> Unit, content: LazyListScope.() -> Unit) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
                    }
                },
            )
        },
    ) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), content = content)
    }
}

@Composable
fun SettingRow(title: String, summary: String?, onClick: () -> Unit, enabled: Boolean = true) {
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 16.dp)
            .alpha(if (enabled) 1f else DISABLED_ALPHA),
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge)
        summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
    }
}

/** How faded a disabled setting is. */
const val DISABLED_ALPHA = 0.38f
