package io.github.simplelauncher.home

import io.github.simplelauncher.layout.appKey
import io.github.simplelauncher.layout.ItemContent
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.shortcutKey
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.DragSubject
import io.github.simplelauncher.drag.DropResult
import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.DropTarget
import io.github.simplelauncher.layout.LayoutRepository
import io.github.simplelauncher.layout.db.LauncherDatabase
import io.github.simplelauncher.layout.inMemoryDb
import io.github.simplelauncher.layout.key
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class HomeViewModelTest {

    private lateinit var db: LauncherDatabase
    private lateinit var repo: LayoutRepository
    private val apps = MutableStateFlow(listOf(AppInfo(key("com.x"), "X")))

    @Before fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        db = inMemoryDb()
        repo = LayoutRepository(db)
    }

    /**
     * Every view model made by a test, cleared before the database closes: a view model left alive
     * keeps sharing Room flows on Main, and a re-query after `db.close()` failed the next test with
     * UncaughtExceptionsBeforeTest ("attempt to re-open an already-closed object").
     */
    private val viewModels = androidx.lifecycle.ViewModelStore()
    private val scopes = mutableListOf<Job>()

    private fun track(vm: HomeViewModel): HomeViewModel =
        androidx.lifecycle.ViewModelProvider(
            viewModels,
            object : androidx.lifecycle.ViewModelProvider.Factory {
                @Suppress("UNCHECKED_CAST")
                override fun <T : androidx.lifecycle.ViewModel> create(modelClass: Class<T>): T = vm as T
            },
        )["vm${System.identityHashCode(vm)}", HomeViewModel::class.java].also { scopes += it.viewModelScope.coroutineContext.job }

    @After fun tearDown() {
        viewModels.clear()
        // Clearing only cancels: a Room query already on Room's executor still finishes, then resumes
        // through Dispatchers.Main. If that lands during resetMain() it throws "Dispatchers.Main is
        // used concurrently with setting it", and the next test fails in setUp. Wait for it here.
        runBlocking { withTimeout(10_000) { scopes.joinAll() } }
        db.close()
        Dispatchers.resetMain()
    }

    private fun desk(x: Int, y: Int) = DropTarget(Container.DESKTOP, 0, Cell(x, y))

    @Test
    fun itemsHideUnresolvableAppsButKeepThem() = runTest {
        repo.drop(null, key("com.x"), desk(0, 0))
        repo.drop(null, key("com.gone"), desk(1, 0))
        val vm = track(HomeViewModel(repo, apps))
        assertEquals(listOf("com.x"), vm.items.first { it.isNotEmpty() }.map { it.appKey?.packageName })
        assertEquals(2, repo.items.first().size)
    }

    @Test
    fun placedNonBrowserPinOutsideTheDrawerIsShown() = runTest {
        val pin = shortcutKey("maps", "route", 0)
        apps.value = apps.value + AppInfo(pin, "Route", inDrawer = false)
        repo.drop(null, pin, desk(0, 0))
        val vm = track(HomeViewModel(repo, apps))
        assertEquals(listOf(pin), vm.items.first { it.isNotEmpty() }.map { it.appKey })
    }

    @Test
    fun onDrop_removeResultDeletesItem() = runTest {
        repo.drop(null, key("com.x"), desk(0, 0))
        val id = repo.items.first().single().id
        val vm = track(HomeViewModel(repo, apps))
        vm.applyDrop(DragSubject(ItemContent.App(key("com.x")), id, DragSource.HOME), DropResult.Remove) {}
        assertEquals(0, repo.items.first().size)
    }

    @Test
    fun onDrop_rejectCallsOnRejected() = runTest {
        for (y in 0 until 6) for (x in 0 until 5) repo.drop(null, key("f$x$y"), desk(x, y))
        val before = repo.items.first()
        val vm = track(HomeViewModel(repo, apps))
        var rejected = 0
        vm.applyDrop(DragSubject(ItemContent.App(key("com.x")), null, DragSource.DRAWER), DropResult.OnCell(desk(2, 2))) { rejected++ }
        assertEquals(1, rejected)
        assertEquals(before, repo.items.first())
    }

    @Test
    fun addToHome_usesGivenPage() = runTest {
        repo.drop(null, key("com.y"), DropTarget(Container.DESKTOP, 1, Cell(0, 0)))
        val vm = track(HomeViewModel(repo, apps))
        vm.applyAddToHome(key("com.x"), page = 1)
        val x = repo.items.first().single { it.appKey == key("com.x") }
        assertEquals(1 to Cell(1, 0), x.page to Cell(x.x, x.y))
    }

    private suspend fun folderOf(vararg pkgs: String) {
        repo.drop(null, key(pkgs[0]), desk(0, 0))
        for (p in pkgs.drop(1)) repo.drop(null, key(p), desk(0, 0), center = true)
    }

    private fun ItemContent.names() = (this as ItemContent.Folder).entries.map { it.app.packageName }

    @Test
    fun folderEntriesHideUnresolvableApps() = runTest {
        apps.value = listOf(AppInfo(key("a"), "A"), AppInfo(key("b"), "B"))
        folderOf("a", "gone", "b")
        val vm = track(HomeViewModel(repo, apps))
        assertEquals(listOf("a", "b"), vm.items.first { it.isNotEmpty() }.single().content.names())
        assertEquals(listOf("a", "gone", "b"), repo.items.first().single().content.names())
    }

    @Test
    fun folderWithNoResolvableAppIsHidden() = runTest {
        folderOf("gone1", "gone2")
        repo.drop(null, key("com.x"), desk(3, 3))
        val vm = track(HomeViewModel(repo, apps))
        assertEquals(listOf(key("com.x")), vm.items.first { it.isNotEmpty() }.map { it.appKey })
        assertEquals(2, repo.items.first().size)
    }

    @Test
    fun onDrop_centerCreatesFolder() = runTest {
        apps.value = apps.value + AppInfo(key("com.y"), "Y")
        repo.drop(null, key("com.y"), desk(0, 0))
        val vm = track(HomeViewModel(repo, apps))
        vm.items.first { it.isNotEmpty() }
        vm.applyDrop(DragSubject(ItemContent.App(key("com.x")), null, DragSource.DRAWER), DropResult.OnCell(desk(0, 0), center = true)) {}
        assertEquals(listOf("com.y", "com.x"), repo.items.first().single().content.names())
    }

    @Test
    fun onDrop_inFolderReorders() = runTest {
        folderOf("a", "b", "c")
        val folder = repo.items.first().single()
        val c = (folder.content as ItemContent.Folder).entries.last()
        apps.value = listOf("a", "b", "c").map { AppInfo(key(it), it) }
        val vm = track(HomeViewModel(repo, apps))
        vm.items.first { it.isNotEmpty() }
        vm.applyDrop(DragSubject(ItemContent.App(c.app), c.id, DragSource.FOLDER), DropResult.InFolder(folder.id, 0)) {}
        assertEquals(listOf("c", "a", "b"), repo.items.first().single().content.names())
    }

    @Test
    fun onDrop_inFolderReorderSkipsHiddenEntries() = runTest {
        apps.value = listOf(AppInfo(key("a"), "A"), AppInfo(key("b"), "B"))
        folderOf("gone", "a", "b")
        val folder = repo.items.first().single()
        val a = (folder.content as ItemContent.Folder).entries.single { it.app == key("a") }
        val vm = track(HomeViewModel(repo, apps))
        vm.items.first { it.isNotEmpty() }
        // The panel shows [a, b]; dropping a at visible rank 1 means "after b".
        vm.applyDrop(DragSubject(ItemContent.App(a.app), a.id, DragSource.FOLDER), DropResult.InFolder(folder.id, 1)) {}
        assertEquals(listOf("gone", "b", "a"), repo.items.first().single().content.names())
    }

    @Test
    fun onDrop_centerOnCellWithOnlyAHiddenAppDoesNotMakeAFolder() = runTest {
        repo.drop(null, key("gone"), desk(2, 2))
        val vm = track(HomeViewModel(repo, apps))
        vm.applyDrop(DragSubject(ItemContent.App(key("com.x")), null, DragSource.DRAWER), DropResult.OnCell(desk(2, 2), center = true)) {}
        val all = repo.items.first()
        assertEquals(listOf(true, true), all.map { it.content is ItemContent.App })
        assertEquals(Cell(2, 2), all.single { it.appKey == key("com.x") }.let { Cell(it.x, it.y) })
    }

    @Test
    fun pickerDropGoesToAddFlow() = runTest {
        val vm = track(HomeViewModel(repo, apps))
        val dropped = mutableListOf<DropTarget>()
        vm.onPickerDrop = { dropped += it }
        val subject = DragSubject(
            ItemContent.Widget(io.github.simplelauncher.widget.WidgetProvider("w", "w.W", 0), null), null, DragSource.PICKER,
            io.github.simplelauncher.layout.Span(2, 2),
        )
        vm.applyDrop(subject, DropResult.OnCell(desk(1, 1))) {}
        assertEquals(listOf(desk(1, 1)), dropped)
        assertEquals(0, repo.items.first().size)
    }

    // --- Adding widgets ---

    private val wp = io.github.simplelauncher.widget.WidgetProvider("w.p", "w.p.Clock", 0)
    private val binder = io.github.simplelauncher.widget.FakeBinder()
    private fun spec(configure: Boolean = false) =
        io.github.simplelauncher.widget.WidgetSpec(wp, "Clock", 100, 100, needsConfigure = configure)
    private val span2 = io.github.simplelauncher.layout.Span(2, 2)

    @Test
    fun pendingSavedAndRestored() = runTest {
        val handle = androidx.lifecycle.SavedStateHandle()
        val vm = track(HomeViewModel(repo, apps, handle, binder))
        val step = vm.startWidget(spec(configure = true), span2, io.github.simplelauncher.widget.AddTarget.FirstFree(0))
        assertEquals(io.github.simplelauncher.widget.AddStep.LaunchConfigure(100), step)
        assertEquals(100, vm.pendingWidgetId.value)
        org.junit.Assert.assertNotNull(handle.get<String>("pendingWidget"))
        val restored = track(HomeViewModel(repo, apps, handle, binder))
        assertEquals(100, restored.pendingWidgetId.value)
        org.junit.Assert.assertTrue(restored.onConfigureResult(true) is io.github.simplelauncher.widget.AddStep.Place)
    }

    @Test
    fun placeFirstFreeAddsRow() = runTest {
        val vm = track(HomeViewModel(repo, apps, androidx.lifecycle.SavedStateHandle(), binder))
        val step = vm.startWidget(spec(), span2, io.github.simplelauncher.widget.AddTarget.FirstFree(0))
        val pending = (step as io.github.simplelauncher.widget.AddStep.Place).pending
        org.junit.Assert.assertTrue(vm.place(pending))
        val w = repo.items.first().single()
        assertEquals(ItemContent.Widget(wp, 100), w.content)
        assertEquals(null, vm.pendingWidgetId.value)
        assertEquals(emptyList<Int>(), binder.deleted)
    }

    @Test
    fun placeExistingSetsId() = runTest {
        val row = db.layoutDao().insert(
            io.github.simplelauncher.layout.db.HomeItemEntity(
                container = "DESKTOP", page = 0, x = 1, y = 1, spanX = 2, spanY = 2,
                kind = io.github.simplelauncher.layout.db.HomeItemEntity.KIND_WIDGET, appKey = null,
                packageName = "w.p", userSerial = 0, appWidgetId = null, widgetProvider = "w.p/w.p.Clock",
            ),
        )
        val vm = track(HomeViewModel(repo, apps, androidx.lifecycle.SavedStateHandle(), binder))
        val step = vm.startWidget(spec(), span2, io.github.simplelauncher.widget.AddTarget.Existing(row))
        org.junit.Assert.assertTrue(vm.place((step as io.github.simplelauncher.widget.AddStep.Place).pending))
        val items = repo.items.first()
        assertEquals(1, items.size)
        assertEquals(ItemContent.Widget(wp, 100), items.single().content)
        assertEquals(listOf(1, 1), listOf(items.single().x, items.single().y))
    }

    @Test
    fun placeRejectedFreesId() = runTest {
        for (y in 0 until 6) for (x in 0 until 5) repo.drop(null, key("f$x$y"), desk(x, y))
        val vm = track(HomeViewModel(repo, apps, androidx.lifecycle.SavedStateHandle(), binder))
        val step = vm.startWidget(spec(), span2, io.github.simplelauncher.widget.AddTarget.Drop(desk(0, 0)))
        org.junit.Assert.assertFalse(vm.place((step as io.github.simplelauncher.widget.AddStep.Place).pending))
        assertEquals(listOf(100), binder.deleted)
        assertEquals(null, vm.pendingWidgetId.value)
    }

    /**
     * Placing must finish even if the activity goes away mid-way (its scope is cancelled): a widget
     * stored in the layout but still "pending" would have its ID freed by the next add.
     */
    @Test
    fun cancelledPlaceStillCompletes() = runTest {
        val vm = track(HomeViewModel(repo, apps, androidx.lifecycle.SavedStateHandle(), binder))
        val step = vm.startWidget(spec(), span2, io.github.simplelauncher.widget.AddTarget.FirstFree(0))
        val pending = (step as io.github.simplelauncher.widget.AddStep.Place).pending
        val job = launch(start = kotlinx.coroutines.CoroutineStart.UNDISPATCHED) { vm.place(pending) }
        job.cancel()
        job.join()
        val placed = kotlinx.coroutines.withContext(Dispatchers.Default) {
            kotlinx.coroutines.withTimeoutOrNull(5_000) { repo.items.first { it.isNotEmpty() } }
        }
        org.junit.Assert.assertNotNull("the widget was placed", placed)
        assertEquals(null, vm.pendingWidgetId.value)
        vm.startWidget(spec(), span2, io.github.simplelauncher.widget.AddTarget.FirstFree(0))
        org.junit.Assert.assertFalse(100 in binder.deleted)
    }

    private val unpinned = mutableListOf<AppKey>()
    private fun pinVm() = track(HomeViewModel(repo, apps, unpin = { unpinned += it }, isBrowser = { it == "browser" }))
    /** `remove` launches on the view model's scope; wait for it (the unpin hops to IO). */
    private suspend fun HomeViewModel.removeAndWait(id: Long) {
        remove(id).join()
    }

    private val mapsPin = shortcutKey("maps", "route", 0)

    @Test
    fun removingAMapsPinUnpinsIt() = runTest {
        repo.drop(null, mapsPin, desk(0, 0))
        pinVm().removeAndWait(repo.items.first().single().id)
        assertEquals(listOf(mapsPin), unpinned)
    }

    @Test
    fun removingABrowserPinDoesNotUnpin() = runTest {
        repo.drop(null, shortcutKey("browser", "site", 0), desk(0, 0))
        pinVm().removeAndWait(repo.items.first().single().id)
        assertEquals(emptyList<AppKey>(), unpinned)
    }

    @Test
    fun removingAFolderHoldingAMapsPinUnpinsIt() = runTest {
        repo.drop(null, key("com.x"), desk(0, 0))
        repo.drop(null, mapsPin, desk(0, 0), center = true)
        val folder = repo.items.first().single()
        pinVm().removeAndWait(folder.id)
        assertEquals(listOf(mapsPin), unpinned)
    }

    @Test
    fun removingOneOfTwoEntriesOfAMapsPinKeepsItPinned() = runTest {
        repo.drop(null, mapsPin, desk(0, 0))
        repo.drop(null, mapsPin, desk(1, 0))
        pinVm().removeAndWait(repo.items.first().first().id)
        assertEquals(emptyList<AppKey>(), unpinned)
        assertEquals(1, repo.items.first().size)
    }

    @Test
    fun dragToRemoveUnpinsAMapsPin() = runTest {
        repo.drop(null, mapsPin, desk(0, 0))
        val id = repo.items.first().single().id
        pinVm().applyDrop(DragSubject(ItemContent.App(mapsPin), id, DragSource.HOME), DropResult.Remove) {}
        assertEquals(listOf(mapsPin), unpinned)
    }
}
