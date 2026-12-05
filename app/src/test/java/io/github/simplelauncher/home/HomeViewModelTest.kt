package io.github.simplelauncher.home

import io.github.simplelauncher.layout.appKey
import io.github.simplelauncher.layout.ItemContent
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.AppInfo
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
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

    @After fun tearDown() {
        db.close()
        Dispatchers.resetMain()
    }

    private fun desk(x: Int, y: Int) = DropTarget(Container.DESKTOP, 0, Cell(x, y))

    @Test
    fun itemsHideUnresolvableAppsButKeepThem() = runTest {
        repo.drop(null, key("com.x"), desk(0, 0))
        repo.drop(null, key("com.gone"), desk(1, 0))
        val vm = HomeViewModel(repo, apps)
        assertEquals(listOf("com.x"), vm.items.first { it.isNotEmpty() }.map { it.appKey?.packageName })
        assertEquals(2, repo.items.first().size)
    }

    @Test
    fun onDrop_removeResultDeletesItem() = runTest {
        repo.drop(null, key("com.x"), desk(0, 0))
        val id = repo.items.first().single().id
        val vm = HomeViewModel(repo, apps)
        vm.applyDrop(DragSubject(ItemContent.App(key("com.x")), id, DragSource.HOME), DropResult.Remove) {}
        assertEquals(0, repo.items.first().size)
    }

    @Test
    fun onDrop_rejectCallsOnRejected() = runTest {
        for (y in 0 until 6) for (x in 0 until 5) repo.drop(null, key("f$x$y"), desk(x, y))
        val before = repo.items.first()
        val vm = HomeViewModel(repo, apps)
        var rejected = 0
        vm.applyDrop(DragSubject(ItemContent.App(key("com.x")), null, DragSource.DRAWER), DropResult.OnCell(desk(2, 2))) { rejected++ }
        assertEquals(1, rejected)
        assertEquals(before, repo.items.first())
    }

    @Test
    fun addToHome_usesGivenPage() = runTest {
        repo.drop(null, key("com.y"), DropTarget(Container.DESKTOP, 1, Cell(0, 0)))
        val vm = HomeViewModel(repo, apps)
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
        val vm = HomeViewModel(repo, apps)
        assertEquals(listOf("a", "b"), vm.items.first { it.isNotEmpty() }.single().content.names())
        assertEquals(listOf("a", "gone", "b"), repo.items.first().single().content.names())
    }

    @Test
    fun folderWithNoResolvableAppIsHidden() = runTest {
        folderOf("gone1", "gone2")
        repo.drop(null, key("com.x"), desk(3, 3))
        val vm = HomeViewModel(repo, apps)
        assertEquals(listOf(key("com.x")), vm.items.first { it.isNotEmpty() }.map { it.appKey })
        assertEquals(2, repo.items.first().size)
    }

    @Test
    fun onDrop_centerCreatesFolder() = runTest {
        apps.value = apps.value + AppInfo(key("com.y"), "Y")
        repo.drop(null, key("com.y"), desk(0, 0))
        val vm = HomeViewModel(repo, apps)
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
        val vm = HomeViewModel(repo, apps)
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
        val vm = HomeViewModel(repo, apps)
        vm.items.first { it.isNotEmpty() }
        // The panel shows [a, b]; dropping a at visible rank 1 means "after b".
        vm.applyDrop(DragSubject(ItemContent.App(a.app), a.id, DragSource.FOLDER), DropResult.InFolder(folder.id, 1)) {}
        assertEquals(listOf("gone", "b", "a"), repo.items.first().single().content.names())
    }

    @Test
    fun onDrop_centerOnCellWithOnlyAHiddenAppDoesNotMakeAFolder() = runTest {
        repo.drop(null, key("gone"), desk(2, 2))
        val vm = HomeViewModel(repo, apps)
        vm.applyDrop(DragSubject(ItemContent.App(key("com.x")), null, DragSource.DRAWER), DropResult.OnCell(desk(2, 2), center = true)) {}
        val all = repo.items.first()
        assertEquals(listOf(true, true), all.map { it.content is ItemContent.App })
        assertEquals(Cell(2, 2), all.single { it.appKey == key("com.x") }.let { Cell(it.x, it.y) })
    }

    @Test
    fun pickerDropGoesToAddFlow() = runTest {
        val vm = HomeViewModel(repo, apps)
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
}
