package io.github.simplelauncher.drawer

import io.github.simplelauncher.search.EnterAction
import io.github.simplelauncher.search.shownAppCount
import androidx.compose.foundation.background
import io.github.simplelauncher.ui.safeTop
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import io.github.simplelauncher.ui.LocalAppearance
import io.github.simplelauncher.settings.SearchPosition
import io.github.simplelauncher.settings.DrawerLayout
import io.github.simplelauncher.apps.AppInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Clear
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.LauncherApplication
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppKey

/** Pull-down distance (dp) past the top of the list that closes the drawer. */
private const val CLOSE_PULL_DP = 96
/** Downward fling velocity (px/s) at the top of the list that closes the drawer. */
private const val LIST_CAP = 6
private const val CLOSE_FLING_VELOCITY = 2000f

@Composable
fun DrawerScreen(
    viewModel: DrawerViewModel,
    onClose: () -> Unit,
    onDragOut: () -> Unit,
    onAddToHome: (AppKey) -> Unit,
    modifier: Modifier = Modifier,
    focusSearch: Boolean = false,
) {
    val container = (LocalContext.current.applicationContext as LauncherApplication).container
    val query by viewModel.query.collectAsStateWithLifecycle()
    val results by viewModel.results.collectAsStateWithLifecycle()
    // The field's own value, so a query set from outside (voice) lands with the cursor at the end.
    var fieldValue by remember { mutableStateOf(TextFieldValue(query, TextRange(query.length))) }
    if (fieldValue.text != query) fieldValue = TextFieldValue(query, TextRange(query.length))
    val focusRequester = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val gridState = rememberLazyGridState()

    val closeOnLaunch = {
        keyboard?.hide()
        viewModel.clearQuery()
        onClose()
    }

    val closePullPx = with(LocalDensity.current) { CLOSE_PULL_DP.dp.toPx() }
    val pullToClose = remember(closePullPx) {
        object : NestedScrollConnection {
            var pulled = 0f
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                if (source == NestedScrollSource.UserInput && available.y > 0f) {
                    pulled += available.y
                    if (pulled > closePullPx) {
                        pulled = 0f
                        onClose()
                    }
                } else if (available.y < 0f || consumed.y != 0f) {
                    pulled = 0f
                }
                return Offset.Zero
            }

            override suspend fun onPreFling(available: Velocity): Velocity {
                pulled = 0f
                return Velocity.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                if (available.y > CLOSE_FLING_VELOCITY) onClose()
                return Velocity.Zero
            }
        }
    }

    // Nova: opening the drawer doesn't pop the keyboard; the "Search apps" action does.
    LaunchedEffect(Unit) {
        if (focusSearch) {
            focusRequester.requestFocus()
            keyboard?.show()
        }
    }

    val style = LocalAppearance.current.drawer
    val engineRows by viewModel.engineRows.collectAsStateWithLifecycle()
    val contactHits by viewModel.contactHits.collectAsStateWithLifecycle()
    val appsExpanded by viewModel.appsExpanded.collectAsStateWithLifecycle()
    val rowApps by viewModel.rowApps.collectAsStateWithLifecycle()
    val background = (style.color?.let { Color(it or 0xFF000000) } ?: MaterialTheme.colorScheme.surface)
        .copy(alpha = style.opacity / 100f)
    val list = style.layout == DrawerLayout.LIST
    val launchItem: @Composable (AppInfo, Boolean, Modifier) -> Unit = { app, asList, itemModifier ->
        AppGridItem(
            app = app,
            iconCache = container.iconCache,
            actions = container.appActions,
            onLaunched = closeOnLaunch,
            onDragOut = {
                keyboard?.hide()
                onDragOut()
            },
            onAddToHome = {
                keyboard?.hide()
                onAddToHome(app.key)
            },
            list = asList,
            modifier = itemModifier,
        )
    }
    val searchField: @Composable (Modifier) -> Unit = { fieldModifier ->
        TextField(
            value = fieldValue,
            onValueChange = {
                fieldValue = it
                viewModel.onQueryChange(it.text)
            },
            placeholder = { Text(stringResource(R.string.drawer_search_hint)) },
            leadingIcon = { Icon(Icons.Outlined.Search, contentDescription = null) },
            trailingIcon = {
                if (query.isNotEmpty()) {
                    IconButton(onClick = viewModel::clearQuery) {
                        Icon(Icons.Outlined.Clear, contentDescription = stringResource(R.string.drawer_clear_search))
                    }
                }
            },
            singleLine = true,
            shape = RoundedCornerShape(28.dp),
            colors = TextFieldDefaults.colors(
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
            ),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
            keyboardActions = KeyboardActions(
                onSearch = {
                    when (val action = viewModel.enter()) {
                        is EnterAction.Launch -> {
                            container.appActions.launch(action.app.key, null)
                            closeOnLaunch()
                        }
                        is EnterAction.Search ->
                            if (container.engineLauncher.open(action.engine, viewModel.query.value.trim())) closeOnLaunch()
                        null -> Unit
                    }
                },
            ),
            modifier = fieldModifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .focusRequester(focusRequester),
        )
    }

    Column(
        modifier
            .fillMaxSize()
            .background(background)
            .windowInsetsPadding(WindowInsets.safeTop)
            .imePadding(),
    ) {
        if (style.search == SearchPosition.TOP) searchField(Modifier)
        LazyVerticalGrid(
            columns = GridCells.Fixed(if (list) 1 else style.columns),
            state = gridState,
            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 8.dp),
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .nestedScroll(pullToClose)
                .then(if (style.search == SearchPosition.TOP) Modifier.navigationBarsPadding() else Modifier),
        ) {
            // Recent or frequent apps, one row above the rest; not while searching.
            if (query.isEmpty() && rowApps.isNotEmpty()) {
                item(key = ROW_KEY, span = { GridItemSpan(maxLineSpan) }) {
                    Row(Modifier.fillMaxWidth().testTag(DRAWER_ROW_TAG)) {
                        val shown = rowApps.take(style.columns)
                        shown.forEach { app -> launchItem(app, false, Modifier.weight(1f)) }
                        repeat(style.columns - shown.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            val searching = query.isNotBlank()
            val cap = if (list) LIST_CAP else 2 * style.columns
            val followers = engineRows.isNotEmpty() || contactHits.isNotEmpty()
            val shown = if (searching) shownAppCount(results.size, cap, appsExpanded, followers) else results.size
            items(results.take(shown), key = { it.key.flatten() }) { app -> launchItem(app, list, Modifier) }
            if (searching) {
                if (shown < results.size) {
                    item(key = "search-show-all", span = { GridItemSpan(maxLineSpan) }) {
                        ShowAllAppsRow(results.size, onClick = viewModel::expandApps)
                    }
                }
                itemsIndexed(contactHits, key = { i, hit -> "contact-$i-" + hit.lookupUri }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { _, hit ->
                    ContactRow(hit, onLaunched = closeOnLaunch)
                }
                itemsIndexed(engineRows, key = { i, e -> "engine-$i-" + e.name + e.template + e.packageName }, span = { _, _ -> GridItemSpan(maxLineSpan) }) { _, engine ->
                    EngineRow(engine, query.trim(), onClick = {
                        if (container.engineLauncher.open(engine, query.trim())) closeOnLaunch()
                    })
                }
            }
        }
        if (style.search == SearchPosition.BOTTOM) searchField(Modifier.navigationBarsPadding())
    }
}

/** Test tag of the recent/frequent apps row. */
const val DRAWER_ROW_TAG = "drawer_row"
private const val ROW_KEY = "drawer-row"

