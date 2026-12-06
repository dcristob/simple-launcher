package io.github.simplelauncher.edit

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.IconOverride
import io.github.simplelauncher.icons.IconPackInfo
import io.github.simplelauncher.search.AppSearch

/**
 * Pick an icon from any installed pack: first the pack, then one of its drawables (searchable,
 * the pack's own icon for this app first). Icons load per visible cell, never all at once.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun IconPackPickerScreen(
    packs: List<IconPackInfo>?,
    suggested: suspend (packageName: String) -> String?,
    names: suspend (packageName: String) -> List<String>,
    loadIcon: suspend (packageName: String, name: String) -> ImageBitmap?,
    onPick: (IconOverride.Pack) -> Unit,
    onBack: () -> Unit,
) {
    var pack by rememberSaveable { mutableStateOf<String?>(null) }
    val title = packs?.firstOrNull { it.packageName == pack }?.label ?: stringResource(R.string.edit_pick_pack)
    androidx.activity.compose.BackHandler(enabled = pack != null) { pack = null }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = { if (pack != null) pack = null else onBack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.settings_back))
                    }
                },
            )
        },
    ) { padding ->
        val current = pack
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                packs == null -> Unit
                packs.isEmpty() -> Message(stringResource(R.string.edit_no_packs))
                current == null -> LazyColumn {
                    items(packs, key = { it.packageName }) { p ->
                        Text(
                            p.label,
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.fillMaxWidth().clickable { pack = p.packageName }.padding(horizontal = 24.dp, vertical = 16.dp),
                        )
                    }
                }
                else -> PackIcons(current, suggested, names, loadIcon, onPick)
            }
        }
    }
}

@Composable
private fun PackIcons(
    pack: String,
    suggested: suspend (String) -> String?,
    names: suspend (String) -> List<String>,
    loadIcon: suspend (String, String) -> ImageBitmap?,
    onPick: (IconOverride.Pack) -> Unit,
) {
    var query by rememberSaveable(pack) { mutableStateOf("") }
    val all by produceState<List<String>?>(null, pack) {
        val first = suggested(pack)
        val list = names(pack)
        value = if (first == null) list else listOf(first) + (list - first)
    }
    // Drawables the pack lists but can't load: dropped from the grid instead of left as blank cells.
    val failed = remember(pack) { mutableStateListOf<String>() }
    val shown = remember(all, query, failed.size) {
        val q = AppSearch.normalize(query)
        all.orEmpty().filter { it !in failed && (q.isEmpty() || AppSearch.normalize(it.replace('_', ' ')).contains(q)) }
    }
    Column {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.edit_search_icons)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        if (all != null && shown.isEmpty()) {
            Message(stringResource(R.string.edit_no_icons))
        } else {
            LazyVerticalGrid(columns = GridCells.Adaptive(72.dp), contentPadding = PaddingValues(8.dp)) {
                items(shown, key = { it }) { name ->
                    val icon by produceState<ImageBitmap?>(null, pack, name) {
                        value = loadIcon(pack, name)
                        if (value == null && name !in failed) failed += name
                    }
                    Box(
                        Modifier.aspectRatio(1f).testTag(ICON_CELL_TAG).clickable { onPick(IconOverride.Pack(pack, name)) }.padding(8.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        icon?.let { Image(it, contentDescription = name, modifier = Modifier.size(56.dp)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Message(text: String) {
    Text(text, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.padding(24.dp))
}

/** Test tag of one icon in a pack's grid. */
const val ICON_CELL_TAG = "icon_pack_cell"
