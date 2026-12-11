package io.github.simplelauncher.drawer

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import io.github.simplelauncher.LauncherApplication
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.search.AppSearch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import io.github.simplelauncher.settings.DrawerRow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** The drawer's search over [source], which should be the drawer's apps; hidden and non-drawer apps never show. */
class DrawerViewModel(
    source: StateFlow<List<AppInfo>>,
    launches: Flow<List<Launch>> = flowOf(emptyList()),
    row: Flow<DrawerRow> = flowOf(DrawerRow.OFF),
) : ViewModel() {

    private val apps: StateFlow<List<AppInfo>> =
        source.map { list -> list.filter { it.inDrawer && !it.hidden } }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** The recent/frequent row: visible apps in [row]'s order (the screen shows as many as fit). */
    val rowApps: StateFlow<List<AppInfo>> = combine(apps, launches, row) { list, history, r ->
        val byKey = list.associateBy { it.key }
        LaunchHistory.ranked(history, r).mapNotNull { byKey[it] }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _query = MutableStateFlow("")
    val query: StateFlow<String> = _query.asStateFlow()

    val results: StateFlow<List<AppInfo>> =
        combine(apps, _query) { a, q -> AppSearch.search(a, q) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    fun onQueryChange(q: String) {
        _query.value = q
    }

    fun clearQuery() {
        _query.value = ""
    }

    /** The app Enter should launch: the best match for a non-blank query, or null. */
    fun topResult(): AppInfo? {
        if (_query.value.isBlank()) return null
        return AppSearch.search(apps.value, _query.value).firstOrNull()
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LauncherApplication
                DrawerViewModel(
                    app.container.appRepository.drawerApps,
                    app.container.launchHistory.launches,
                    app.container.appearance.map { it.drawer.row },
                )
            }
        }
    }
}
