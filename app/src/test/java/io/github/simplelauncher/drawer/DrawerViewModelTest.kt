package io.github.simplelauncher.drawer

import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.app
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
        val vm = DrawerViewModel(apps)
        advanceUntilIdle()
        assertEquals(listOf("Camera", "Google Maps", "Maps", "Phone"), labels(vm.results.value))
    }

    @Test
    fun queryFiltersResults() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps)
        vm.onQueryChange("ma")
        advanceUntilIdle()
        assertEquals(listOf("Maps", "Google Maps", "Camera"), labels(vm.results.value))
    }

    @Test
    fun resultsUpdateWhenAppsChange() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps)
        vm.onQueryChange("mail")
        advanceUntilIdle()
        assertEquals(emptyList<String>(), labels(vm.results.value))
        apps.value = apps.value + app("Mail")
        advanceUntilIdle()
        assertEquals(listOf("Mail"), labels(vm.results.value))
    }

    @Test
    fun topResultNullForBlankQuery() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps)
        vm.onQueryChange("  ")
        advanceUntilIdle()
        assertNull(vm.topResult())
    }

    @Test
    fun topResultNullWhenNoMatches() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps)
        vm.onQueryChange("zzz")
        advanceUntilIdle()
        assertNull(vm.topResult())
    }

    @Test
    fun topResultIsFirstRanked() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps)
        vm.onQueryChange("map")
        advanceUntilIdle()
        assertEquals("Maps", vm.topResult()?.label)
    }

    @Test
    fun clearQueryRestoresAll() = runTest(dispatcher) {
        val vm = DrawerViewModel(apps)
        vm.onQueryChange("map")
        advanceUntilIdle()
        vm.clearQuery()
        advanceUntilIdle()
        assertEquals("", vm.query.value)
        assertEquals(4, vm.results.value.size)
    }

    @Test
    fun hiddenAppNotSearchable() = runTest(dispatcher) {
        val vm = DrawerViewModel(MutableStateFlow(listOf(app("Maps"), app("Camera").copy(hidden = true))))
        vm.onQueryChange("cam")
        advanceUntilIdle()
        assertEquals(emptyList<String>(), labels(vm.results.value))
        assertNull(vm.topResult())
    }

    @Test
    fun hiddenAppsNotInRow() = runTest(dispatcher) {
        val hidden = app("Secret").copy(hidden = true)
        val source = MutableStateFlow(listOf(app("Maps"), hidden))
        val launches = MutableStateFlow(listOf(Launch(hidden.key, 9, 9), Launch(app("Maps").key, 1, 1)))
        val vm = DrawerViewModel(source, launches, MutableStateFlow(io.github.simplelauncher.settings.DrawerRow.FREQUENT))
        advanceUntilIdle()
        assertEquals(listOf("Maps"), labels(vm.rowApps.value))
    }

    @Test
    fun appsOutsideTheDrawerNeitherSearchedNorInRow() = runTest(dispatcher) {
        val pin = app("Route").copy(inDrawer = false)
        val source = MutableStateFlow(listOf(app("Maps"), pin))
        val launches = MutableStateFlow(listOf(Launch(pin.key, 9, 9), Launch(app("Maps").key, 1, 1)))
        val vm = DrawerViewModel(source, launches, MutableStateFlow(io.github.simplelauncher.settings.DrawerRow.FREQUENT))
        vm.onQueryChange("r")
        advanceUntilIdle()
        assertEquals(listOf("Maps"), labels(vm.rowApps.value))
        assertEquals(emptyList<String>(), labels(vm.results.value).filter { it == "Route" })
    }

    @Test
    fun rowEmptyWhenOff() = runTest(dispatcher) {
        val launches = MutableStateFlow(listOf(Launch(app("Maps").key, 1, 1)))
        val vm = DrawerViewModel(apps, launches, MutableStateFlow(io.github.simplelauncher.settings.DrawerRow.OFF))
        advanceUntilIdle()
        assertEquals(emptyList<String>(), labels(vm.rowApps.value))
    }
}
