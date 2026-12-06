package io.github.simplelauncher.edit

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppInfo

/** Test tag of the name field. */
const val NAME_FIELD = "edit-name"

/**
 * Nova's Edit screen for one app: its icon (tap for "Icon pack…", "Image…", "Reset"; these apply at
 * once) and its name (saved with Save; empty means the app's own name).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppEditScreen(
    app: AppInfo,
    icon: ImageBitmap?,
    onPickPack: () -> Unit,
    onPickImage: () -> Unit,
    onResetIcon: () -> Unit,
    onSave: (label: String) -> Unit,
    onBack: () -> Unit,
) {
    var name by rememberSaveable(app.key) { mutableStateOf(if (app.label != app.systemLabel) app.label else "") }
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val changeIcon = stringResource(R.string.edit_change_icon)

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.edit_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
                    }
                },
            )
        },
    ) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp),
        ) {
            Box {
                Surface(
                    shape = CircleShape,
                    tonalElevation = 2.dp,
                    modifier = Modifier
                        .size(112.dp)
                        .clip(CircleShape)
                        .clickable { menuOpen = true }
                        .semantics { contentDescription = changeIcon },
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(88.dp)) }
                    }
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.edit_icon_pack)) }, onClick = { menuOpen = false; onPickPack() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.edit_icon_image)) }, onClick = { menuOpen = false; onPickImage() })
                    DropdownMenuItem(text = { Text(stringResource(R.string.edit_icon_reset)) }, onClick = { menuOpen = false; onResetIcon() })
                }
            }
            // A heading rather than a floating label, so the app's own name (the placeholder) shows
            // whenever the field is empty, focused or not.
            Text(stringResource(R.string.edit_name), style = MaterialTheme.typography.labelLarge, modifier = Modifier.align(Alignment.Start))
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                placeholder = { Text(app.systemLabel) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag(NAME_FIELD),
            )
            Button(onClick = { onSave(name) }, modifier = Modifier.align(Alignment.End)) {
                Text(stringResource(R.string.edit_save), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}
