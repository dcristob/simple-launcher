package io.github.simplelauncher.backup

import android.graphics.BitmapFactory
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.IconOverride
import io.github.simplelauncher.apps.shortcutKey
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.layout.Cell
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.layout.DropTarget
import io.github.simplelauncher.layout.HomeItem
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.layout.Span
import io.github.simplelauncher.layout.SwipeAction
import io.github.simplelauncher.layout.key
import io.github.simplelauncher.search.EngineKind
import io.github.simplelauncher.search.SearchEngine
import io.github.simplelauncher.search.SearchEngines
import io.github.simplelauncher.settings.IconShape
import io.github.simplelauncher.settings.SearchBarPosition
import io.github.simplelauncher.settings.SearchSettings
import io.github.simplelauncher.widget.NewWidget
import io.github.simplelauncher.widget.WidgetProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoundTripTest {

    @get:Rule val tmp = TemporaryFolder()

    /** Seeds a varied setup: three pages, a dock folder with an image, a widget, customizations, settings. */
    private suspend fun seed(f: BackupFixture) {
        val l = f.layout
        l.addApp(key("a"), 0)
        l.addApp(key("b"), 0)
        l.drop(null, key("c"), DropTarget(Container.DESKTOP, 1, Cell(2, 3)))
        l.drop(null, key("c2"), DropTarget(Container.DESKTOP, 2, Cell(4, 5)))
        l.drop(null, key("d"), DropTarget(Container.DOCK, 0, Cell(1, 0)))
        l.drop(null, key("e"), DropTarget(Container.DOCK, 0, Cell(1, 0)), center = true)
        l.drop(null, key("w", 10), DropTarget(Container.DOCK, 0, Cell(1, 0)), center = true)
        val folder = l.items.first().first { it.content is ItemContent.Folder }
        val entries = (folder.content as ItemContent.Folder).entries
        l.updateFolder(folder.id, "Tools", SwipeAction.App(entries[1].id), coverMode = true)
        l.setFolderIcon(folder.id, IconOverride.Image(f.image(0xFF00FF00.toInt())))
        l.addWidget(NewWidget(WidgetProvider("wp", "wp.Provider", 0), 42, Span(4, 2)), null, 1)
        f.customizations.setLabel(key("a"), "Alpha")
        f.customizations.setIcon(key("b"), IconOverride.Image(f.image(0xFFFF0000.toInt(), 100)))
        f.customizations.setIcon(key("c"), IconOverride.Pack("pk", "dr"))
        f.customizations.setHidden(key("f"), true)
        f.customizations.setLabel(key("w", 10), "Work")
        f.settings.update { it.copy(drawer = it.drawer.copy(columns = 4), icons = it.icons.copy(shape = IconShape.CIRCLE, pack = "pk")) }
        f.settings.setGesture(Gesture.SWIPE_UP, LauncherAction.LaunchApp(key("w", 10)))
        f.settings.setGesture(Gesture.DOUBLE_TAP, LauncherAction.None)
    }

    private fun pixels(f: BackupFixture, name: String): IntArray {
        val bmp = BitmapFactory.decodeFile(f.iconFiles.file(name)!!.path)
        return IntArray(bmp.width * bmp.height).also { bmp.getPixels(it, 0, bmp.width, 0, 0, bmp.width, bmp.height) }
    }

    /** An item without ids; images as their pixels. */
    private fun normalize(f: BackupFixture, item: HomeItem): List<Any?> {
        val content: Any = when (val c = item.content) {
            is ItemContent.App -> c.key
            is ItemContent.Widget -> c.provider to c.appWidgetId
            is ItemContent.Folder -> listOf(
                c.name,
                c.entries.map { it.app },
                (c.swipe as? SwipeAction.App)?.let { s -> c.entries.indexOfFirst { it.id == s.entryId } } ?: c.swipe,
                c.coverMode,
                (c.icon as? IconOverride.Image)?.let { pixels(f, it.file).toList() } ?: c.icon,
            )
        }
        return listOf(item.container, item.page, item.x, item.y, item.spanX, item.spanY, content)
    }

    @Test fun roundTripIsLossless() = runTest {
        val src = BackupFixture(tmp.newFolder("src"))
        seed(src)
        val bytes = ByteArrayOutputStream().also { src.manager().export(it) }.toByteArray()

        val dst = BackupFixture(tmp.newFolder("dst"))
        val m = dst.manager()
        val report = m.apply(m.read(ByteArrayInputStream(bytes)))
        assertEquals(0, report.skippedApps)
        assertEquals(1, report.widgetsToSetUp)

        val expected = src.layout.items.first().map { normalize(src, it) }.map { n ->
            // The widget comes back as a placeholder: no host ID.
            n.toMutableList().also { if (it[6] is Pair<*, *>) it[6] = (it[6] as Pair<*, *>).first to null }
        }
        assertEquals(expected.sortedBy { it.toString() }, dst.layout.items.first().map { normalize(dst, it) }.sortedBy { it.toString() })
        assertEquals(src.layout.pageCount.first(), dst.layout.pageCount.first())

        val srcC = src.customizations.all.first()
        val dstC = dst.customizations.all.first()
        assertEquals(srcC.keys, dstC.keys)
        for (k in srcC.keys) {
            val a = srcC.getValue(k)
            val b = dstC.getValue(k)
            assertEquals(a.label, b.label)
            assertEquals(a.hidden, b.hidden)
            when (val icon = a.icon) {
                is IconOverride.Image -> {
                    val other = b.icon as IconOverride.Image
                    assertNotEquals(icon.file, other.file)
                    assertEquals(pixels(src, icon.file).toList(), pixels(dst, other.file).toList())
                }
                else -> assertEquals(icon, b.icon)
            }
        }
        assertEquals(src.settings.storedValues(), dst.settings.storedValues())
        assertEquals(AppKey("w", "w.Main", 10), (dst.settings.gestures.first()[Gesture.SWIPE_UP] as LauncherAction.LaunchApp).app)
        src.close()
        dst.close()
    }

    @Test fun pinnedShortcutsSurviveRoundTrip() = runTest {
        val src = BackupFixture(tmp.newFolder("src"))
        val pin = shortcutKey("com.vivaldi.browser", "a/b#c%", 0)
        src.layout.addApp(pin, 0)
        src.layout.drop(null, key("x"), DropTarget(Container.DESKTOP, 0, Cell(3, 3)))
        src.layout.drop(null, shortcutKey("com.vivaldi.browser", "other id", 0), DropTarget(Container.DESKTOP, 0, Cell(3, 3)), center = true)
        src.layout.drop(null, pin, DropTarget(Container.DESKTOP, 0, Cell(3, 3)), center = true)
        src.customizations.setLabel(pin, "Pinned")
        val bytes = ByteArrayOutputStream().also { src.manager().export(it) }.toByteArray()

        val dst = BackupFixture(tmp.newFolder("dst"))
        val m = dst.manager()
        val report = m.apply(m.read(ByteArrayInputStream(bytes)))
        assertEquals(0, report.skippedApps)

        assertEquals(
            src.layout.items.first().map { normalize(src, it) }.sortedBy { it.toString() },
            dst.layout.items.first().map { normalize(dst, it) }.sortedBy { it.toString() },
        )
        val restored = dst.layout.items.first().flatMap { i ->
            when (val c = i.content) {
                is ItemContent.App -> listOf(c.key)
                is ItemContent.Folder -> c.entries.map { it.app }
                else -> emptyList()
            }
        }
        assertTrue(pin in restored)
        val folder = dst.layout.items.first().firstNotNullOf { it.content as? ItemContent.Folder }
        assertTrue(pin in folder.entries.map { it.app })
        assertEquals("Pinned", dst.customizations.all.first().getValue(pin).label)
        src.close()
        dst.close()
    }

    @Test fun searchSettingsSurviveExportImport() = runTest {
        val src = BackupFixture(tmp.newFolder("src"))
        val wanted = SearchSettings(
            bar = SearchBarPosition.ABOVE_DOCK,
            contacts = true,
            engines = listOf(
                SearchEngines.DUCKDUCKGO,
                SearchEngine("YouTube", EngineKind.APP_SEARCH, packageName = "com.google.android.youtube"),
            ),
        )
        assertTrue(src.settings.updateSearch { wanted })
        val bytes = ByteArrayOutputStream().also { src.manager().export(it) }.toByteArray()

        val dst = BackupFixture(tmp.newFolder("dst"))
        val m = dst.manager()
        m.apply(m.read(ByteArrayInputStream(bytes)))

        assertEquals(wanted, dst.settings.search.first())
        src.close()
        dst.close()
    }
}
