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
import io.github.simplelauncher.search.ContactHit
import io.github.simplelauncher.search.ContactsSource
import io.github.simplelauncher.search.EnterAction
import io.github.simplelauncher.search.SearchEngine
import io.github.simplelauncher.search.enterAction
import io.github.simplelauncher.settings.SearchSettings
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.mapLatest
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

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
/** The drawer's search over [source], which should be the drawer's apps; hidden and non-drawer apps never show. */
class DrawerViewModel(
    source: StateFlow<List<AppInfo>>,
    launches: Flow<List<Launch>> = flowOf(emptyList()),
    row: Flow<DrawerRow> = flowOf(DrawerRow.OFF),
    search: Flow<SearchSettings> = flowOf(SearchSettings()),
    private val canOpen: (SearchEngine) -> Boolean = { true },
    private val contacts: ContactsSource? = null,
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

    private val searchSettings: StateFlow<SearchSettings> =
        search.stateIn(viewModelScope, SharingStarted.Eagerly, SearchSettings())

    private fun openableEngines(q: String, settings: SearchSettings): List<SearchEngine> =
        if (q.isBlank()) emptyList() else settings.engines.filter(canOpen)

    /** Engines to offer for the query: none when blank, else the openable ones in order. */
    val engineRows: StateFlow<List<SearchEngine>> =
        combine(apps, _query, searchSettings) { _, q, s -> openableEngines(q, s) }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    /** Contact matches: only when enabled, permitted and the query is not blank; newer queries cancel older ones. */
    val contactHits: StateFlow<List<ContactHit>> =
        combine(_query, searchSettings) { q, s -> q to s.contacts }
            .debounce { (q, _) -> if (q.isBlank()) 0L else 150L }
            .mapLatest { (q, on) ->
                val source = contacts
                if (!on || source == null || q.isBlank() || !source.permitted()) emptyList() else source.search(q.trim())
            }
            .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val _appsExpanded = MutableStateFlow(false)
    val appsExpanded: StateFlow<Boolean> = _appsExpanded.asStateFlow()

    fun expandApps() {
        _appsExpanded.value = true
    }

    fun onQueryChange(q: String) {
        _query.value = q
        _appsExpanded.value = false
    }

    fun clearQuery() {
        _query.value = ""
        _appsExpanded.value = false
    }

    /** What Enter does now: launch the best app, else search the first engine, else nothing. */
    fun enter(): EnterAction? {
        val q = _query.value
        return enterAction(q, AppSearch.search(apps.value, q), openableEngines(q, searchSettings.value))
    }

    companion object {
        val Factory: ViewModelProvider.Factory = viewModelFactory {
            initializer {
                val app = this[APPLICATION_KEY] as LauncherApplication
                DrawerViewModel(
                    app.container.appRepository.drawerApps,
                    app.container.launchHistory.launches,
                    app.container.appearance.map { it.drawer.row },
                    app.container.settings.search,
                    app.container.engineLauncher::canOpen,
                    app.container.contacts,
                )
            }
        }
    }
}
