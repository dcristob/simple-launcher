package io.github.simplelauncher.drawer

import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.app
import io.github.simplelauncher.search.ContactHit
import io.github.simplelauncher.search.ContactsSource
import io.github.simplelauncher.search.EnterAction
import io.github.simplelauncher.search.SearchEngine
import io.github.simplelauncher.search.SearchEngines
import io.github.simplelauncher.settings.SearchSettings
import kotlinx.coroutines.delay
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DrawerViewModelTest {

    private val dispatcher = StandardTestDispatcher()
    private val apps = MutableStateFlow(listOf(app("Maps"), app("Google Maps"), app("Phone"), app("Camera")))

    @Before fun setUp() = Dispatchers.setMain(dispatcher)
    @After fun tearDown() = Dispatchers.resetMain()

    private fun labels(list: List<AppInfo>) = list.map { it.label }

    @Test
    fun emptyQueryShowsAllApps() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps, checkContext = dispatcher)
        advanceUntilIdle()
        assertEquals(listOf("Camera", "Google Maps", "Maps", "Phone"), labels(vm.results.value))
    }

    @Test
    fun queryFiltersResults() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps, checkContext = dispatcher)
        vm.onQueryChange("ma")
        advanceUntilIdle()
        assertEquals(listOf("Maps", "Google Maps", "Camera"), labels(vm.results.value))
    }

    @Test
    fun resultsUpdateWhenAppsChange() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps, checkContext = dispatcher)
        vm.onQueryChange("mail")
        advanceUntilIdle()
        assertEquals(emptyList<String>(), labels(vm.results.value))
        apps.value = apps.value + app("Mail")
        advanceUntilIdle()
        assertEquals(listOf("Mail"), labels(vm.results.value))
    }

    @Test
    fun topResultNullForBlankQuery() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps, checkContext = dispatcher)
        vm.onQueryChange("  ")
        advanceUntilIdle()
        assertNull(vm.enter())
    }

    @Test
    fun topResultNullWhenNoMatches() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps, search = MutableStateFlow(SearchSettings(engines = emptyList())), checkContext = dispatcher)
        vm.onQueryChange("zzz")
        advanceUntilIdle()
        assertNull(vm.enter())
    }

    @Test
    fun topResultIsFirstRanked() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps, checkContext = dispatcher)
        vm.onQueryChange("map")
        advanceUntilIdle()
        assertEquals("Maps", (vm.enter() as EnterAction.Launch).app.label)
    }

    @Test
    fun clearQueryRestoresAll() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps, checkContext = dispatcher)
        vm.onQueryChange("map")
        advanceUntilIdle()
        vm.clearQuery()
        advanceUntilIdle()
        assertEquals("", vm.query.value)
        assertEquals(4, vm.results.value.size)
    }

    @Test
    fun hiddenAppNotSearchable() = runTest(dispatcher) {
        val vm = DrawerViewModel(
            MutableStateFlow(listOf(app("Maps"), app("Camera").copy(hidden = true))),
            search = MutableStateFlow(SearchSettings(engines = emptyList())),
            checkContext = dispatcher,
        )
        vm.onQueryChange("cam")
        advanceUntilIdle()
        assertEquals(emptyList<String>(), labels(vm.results.value))
        assertNull(vm.enter())
    }

    @Test
    fun hiddenAppsNotInRow() = runTest(dispatcher) {
        val hidden = app("Secret").copy(hidden = true)
        val source = MutableStateFlow(listOf(app("Maps"), hidden))
        val launches = MutableStateFlow(listOf(Launch(hidden.key, 9, 9), Launch(app("Maps").key, 1, 1)))
        val vm = DrawerViewModel(source, launches, MutableStateFlow(io.github.simplelauncher.settings.DrawerRow.FREQUENT), checkContext = dispatcher)
        advanceUntilIdle()
        assertEquals(listOf("Maps"), labels(vm.rowApps.value))
    }

    @Test
    fun appsOutsideTheDrawerNeitherSearchedNorInRow() = runTest(dispatcher) {
        val pin = app("Route").copy(inDrawer = false)
        val source = MutableStateFlow(listOf(app("Maps"), pin))
        val launches = MutableStateFlow(listOf(Launch(pin.key, 9, 9), Launch(app("Maps").key, 1, 1)))
        val vm = DrawerViewModel(source, launches, MutableStateFlow(io.github.simplelauncher.settings.DrawerRow.FREQUENT), checkContext = dispatcher)
        vm.onQueryChange("r")
        advanceUntilIdle()
        assertEquals(listOf("Maps"), labels(vm.rowApps.value))
        assertEquals(emptyList<String>(), labels(vm.results.value).filter { it == "Route" })
    }

    @Test
    fun rowEmptyWhenOff() = runTest(dispatcher) {
        val launches = MutableStateFlow(listOf(Launch(app("Maps").key, 1, 1)))
        val vm = DrawerViewModel(apps, launches, MutableStateFlow(io.github.simplelauncher.settings.DrawerRow.OFF), checkContext = dispatcher)
        advanceUntilIdle()
        assertEquals(emptyList<String>(), labels(vm.rowApps.value))
    }

    private class FakeContacts(
        var permitted: Boolean = true,
        val delays: Map<String, Long> = emptyMap(),
    ) : ContactsSource {
        override fun permitted() = permitted
        override suspend fun search(query: String, limit: Int): List<ContactHit> {
            delay(delays[query] ?: 0)
            return listOf(ContactHit("lookup:$query", "C-$query", null, null))
        }
    }

    private val g = SearchEngines.GOOGLE
    private val d = SearchEngines.DUCKDUCKGO
    private val openable = mutableSetOf(g.name, d.name)

    private fun searchVm(
        settings: SearchSettings = SearchSettings(contacts = true, engines = listOf(g, d)),
        contacts: ContactsSource? = null,
    ) = DrawerViewModel(
        apps,
        search = MutableStateFlow(settings),
        canOpen = { it.name in openable },
        contacts = contacts,
        checkContext = dispatcher,
    )

    @Test
    fun engineRowsEmptyForBlankQuery() = runTest(dispatcher) {
        val vm = searchVm()
        advanceUntilIdle()
        assertEquals(emptyList<SearchEngine>(), vm.engineRows.value)
    }

    @Test
    fun engineRowsSkipUnopenable() = runTest(dispatcher) {
        openable.remove(g.name)
        val vm = searchVm()
        vm.onQueryChange("x")
        advanceUntilIdle()
        assertEquals(listOf(d), vm.engineRows.value)
    }

    @Test
    fun uninstalledEngineDropsAfterAppsChange() = runTest(dispatcher) {
        val vm = searchVm()
        vm.onQueryChange("zzz")
        advanceUntilIdle()
        assertEquals(listOf(g, d), vm.engineRows.value)
        assertEquals(EnterAction.Search(g), vm.enter())
        openable.remove(g.name)
        apps.value = apps.value + app("Other")
        advanceUntilIdle()
        assertEquals(listOf(d), vm.engineRows.value)
        assertEquals(EnterAction.Search(d), vm.enter())
    }

    @Test
    fun engineAvailabilityNotCheckedPerKeystroke() = runTest(dispatcher) {
        var checks = 0
        val vm = DrawerViewModel(
            apps,
            search = MutableStateFlow(SearchSettings(engines = listOf(g, d))),
            canOpen = { checks++; true },
            checkContext = dispatcher,
        )
        advanceUntilIdle()
        val before = checks
        for (q in listOf("a", "ab", "abc", "abcd")) {
            vm.onQueryChange(q)
            advanceUntilIdle()
        }
        assertEquals(listOf(g, d), vm.engineRows.value)
        assertEquals(before, checks)
    }

    @Test
    fun failingContactsGiveNoHitsAndNoCrash() = runTest(dispatcher) {
        val boom = object : ContactsSource {
            override fun permitted() = true
            override suspend fun search(query: String, limit: Int): List<ContactHit> = throw IllegalStateException("provider")
        }
        val vm = searchVm(contacts = boom)
        vm.onQueryChange("an")
        advanceUntilIdle()
        assertEquals(emptyList<ContactHit>(), vm.contactHits.value)
    }

    @Test
    fun contactsOnlyWhenEnabledAndPermitted() = runTest(dispatcher) {
        val off = searchVm(SearchSettings(contacts = false), FakeContacts())
        off.onQueryChange("an")
        advanceUntilIdle()
        assertEquals(emptyList<ContactHit>(), off.contactHits.value)

        val denied = searchVm(contacts = FakeContacts(permitted = false))
        denied.onQueryChange("an")
        advanceUntilIdle()
        assertEquals(emptyList<ContactHit>(), denied.contactHits.value)

        val on = searchVm(contacts = FakeContacts())
        on.onQueryChange("an")
        advanceUntilIdle()
        assertEquals(listOf("C-an"), on.contactHits.value.map { it.name })
    }

    @Test
    fun staleContactsNeverWin() = runTest(dispatcher) {
        val vm = searchVm(contacts = FakeContacts(delays = mapOf("a" to 500L)))
        vm.onQueryChange("a")
        testScheduler.advanceTimeBy(200)
        testScheduler.runCurrent()
        vm.onQueryChange("an")
        advanceUntilIdle()
        assertEquals(listOf("C-an"), vm.contactHits.value.map { it.name })
    }

    @Test
    fun expandResetsOnQueryChange() = runTest(dispatcher) {
        val vm = searchVm()
        vm.onQueryChange("a")
        advanceUntilIdle()
        assertFalse(vm.appsExpanded.value)
        vm.expandApps()
        assertTrue(vm.appsExpanded.value)
        vm.onQueryChange("ab")
        advanceUntilIdle()
        assertFalse(vm.appsExpanded.value)
    }
}
