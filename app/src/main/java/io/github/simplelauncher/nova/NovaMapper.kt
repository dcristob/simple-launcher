package io.github.simplelauncher.nova

import io.github.simplelauncher.backup.AppRef
import io.github.simplelauncher.backup.Backup
import io.github.simplelauncher.backup.BackupItem
import io.github.simplelauncher.backup.BackupJson
import io.github.simplelauncher.backup.BackupSwipe
import io.github.simplelauncher.backup.ProfileKind
import io.github.simplelauncher.backup.SettingValue
import io.github.simplelauncher.gestures.ActionCodec
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.layout.Container
import io.github.simplelauncher.settings.SettingsCodec
import kotlin.math.ceil
import kotlin.math.floor

/** What a Nova import brings (gestures) and skips, by kind. */
data class NovaSummary(
    /** Gestures imported. */
    val gestures: Int,
    /** Pinned and deep shortcuts, which we don't support. */
    val shortcuts: Int,
    /** Gestures and folder swipes bound to something we don't have (or that don't parse). */
    val skippedGestures: Int,
    /** Other item types, items in unknown containers or off-range pages, folders left with no apps. */
    val otherItems: Int,
    /** Nova 9's automatic drawer category folders. */
    val drawerFolders: Int,
    /** Search providers (Bing, ...) Simple Launcher doesn't have. */
    val skippedSearchProviders: Int = 0,
    /** Nova had contacts in search on; we never switch that on for you. */
    val searchContactsNotImported: Boolean = false,
)

/** A Nova backup as our [Backup] (layout plus the settings Nova provides) and what was skipped. */
data class NovaImport(val backup: Backup, val summary: NovaSummary)

/** Nova's `favorites` rows and `nova.xml` → [Backup]. Pure. See the M8 plan, "The Nova format" and decisions 2–8. */
object NovaMapper {
    private const val DESKTOP = -100L
    private const val DOCK = -101L
    private const val TYPE_APP = 0
    private const val TYPE_SHORTCUT = 1
    private const val TYPE_FOLDER = 2
    private const val TYPE_WIDGET = 4
    private const val TYPE_DEEP_SHORTCUT = 6
    private const val DRAWER_GROUP_MAX = -200L
    private const val DEFAULT_DOCK_COLUMNS = 5

    private val GESTURES = mapOf(
        "gesture_double_tap" to Gesture.DOUBLE_TAP,
        "gesture_swipe_up" to Gesture.SWIPE_UP,
        "gesture_swipe_down" to Gesture.SWIPE_DOWN,
        "gesture_two_finger_scroll_up" to Gesture.TWO_FINGER_SWIPE_UP,
        "gesture_two_finger_scroll_down" to Gesture.TWO_FINGER_SWIPE_DOWN,
        "gesture_pinch" to Gesture.PINCH_IN,
        "home_button_intent" to Gesture.HOME_PRESSED,
    )

    fun toBackup(tables: NovaTables, prefs: Map<String, Any>, createdAt: Long): NovaImport {
        var shortcuts = 0
        var skippedGestures = 0
        var otherItems = 0

        val pageCount = maxOf(
            (prefs["workspace_screen_count"] as? Int) ?: 1,
            (tables.rows.filter { it.container == DESKTOP }.maxOfOrNull { it.screen } ?: 0) + 1,
        ).coerceIn(1, BackupJson.MAX_PAGES)
        val dockColumns = ((prefs["dock_grid_cols"] as? Int) ?: DEFAULT_DOCK_COLUMNS).coerceAtLeast(1)

        val topLevel = tables.rows.filter { it.container == DESKTOP || it.container == DOCK }
        val folderIds = topLevel.filter { it.itemType == TYPE_FOLDER }.map { it.id }.toSet()
        val children = tables.rows.filter { it.container in folderIds }.groupBy { it.container!! }

        /** Counts a row that isn't imported: shortcuts by themselves, everything else as "other". */
        fun skip(row: NovaRow) {
            if (row.itemType == TYPE_SHORTCUT || row.itemType == TYPE_DEEP_SHORTCUT || row.isDeepShortcut()) shortcuts++ else otherItems++
        }

        // Rows that are neither top-level nor in a top-level folder: orphans and nested folders.
        // The sentinel row (null container) and drawer category folder contents aren't items.
        for (row in tables.rows) {
            val c = row.container ?: continue
            if (c == DESKTOP || c == DOCK || c in folderIds || c <= DRAWER_GROUP_MAX) continue
            skip(row)
        }

        val items = mutableListOf<BackupItem>()
        for (row in topLevel) {
            val inside = children[row.id].orEmpty()
            val place = place(row, pageCount, dockColumns)
            if (place == null) {
                skip(row)
                inside.forEach(::skip)
                continue
            }
            val (container, page, x, y) = place
            when (row.itemType) {
                TYPE_APP -> {
                    val app = row.appRef()
                    if (app != null) items += BackupItem.App(container, page, x, y, app) else skip(row)
                }
                TYPE_WIDGET -> {
                    val provider = row.provider?.let(NovaIntents::component)
                    if (provider == null) {
                        otherItems++
                    } else {
                        items += BackupItem.Widget(
                            container, page, x, y, span(row.spanX), span(row.spanY),
                            AppRef(provider.first, provider.second, profile(row.profileId)),
                        )
                    }
                }
                TYPE_FOLDER -> {
                    val apps = mutableListOf<AppRef>()
                    for (child in inside.sortedWith(compareBy({ it.rank }, { it.id }))) {
                        val app = if (child.itemType == TYPE_APP) child.appRef() else null
                        if (app != null) apps += app else skip(child)
                    }
                    if (apps.isEmpty()) {
                        otherItems++
                        continue
                    }
                    val (swipe, skipped) = swipe(row.flingUp, apps)
                    if (skipped) skippedGestures++
                    val name = (row.title ?: "").take(BackupJson.MAX_STRING)
                    items += BackupItem.Folder(container, page, x, y, name, coverMode = false, swipe = swipe, icon = null, apps = apps)
                }
                else -> skip(row)
            }
        }

        val settings = LinkedHashMap<String, SettingValue>()
        grid(prefs)?.let { (cols, rows) ->
            settings["grid.columns"] = SettingValue.Int(cols)
            settings["grid.rows"] = SettingValue.Int(rows)
        }
        (prefs["dock_grid_cols"] as? Int)?.let { settings["dock.slots"] = SettingValue.Int(it) }
        (prefs["drawer_app_grid_cols"] as? Int)?.let { settings["drawer.columns"] = SettingValue.Int(it) }

        val search = NovaSearch.map(prefs)
        settings.putAll(search.settings)

        var gestures = 0
        for ((key, value) in prefs) {
            // Bindings are strings; other `gesture_*` prefs are Nova flags, not gestures.
            if ((!key.startsWith("gesture_") && key !in GESTURES) || value !is String) continue
            val gesture = GESTURES[key]
            val target = (value as? String)?.let(NovaIntents::parseAction)?.target()
            val setting = when (target) {
                is NovaTarget.Action -> SettingValue.Str(ActionCodec.encode(target.action))
                is NovaTarget.App -> SettingValue.App(AppRef(target.packageName, target.className, ProfileKind.PERSONAL))
                else -> null
            }
            if (gesture == null || setting == null) {
                skippedGestures++
            } else {
                settings[SettingsCodec.gestureKey(gesture).name] = setting
                gestures++
            }
        }

        val backup = Backup(
            createdAt = createdAt,
            appVersion = "nova",
            pageCount = pageCount,
            items = items,
            customizations = emptyList(),
            settings = settings,
        )
        return NovaImport(backup, NovaSummary(gestures, shortcuts, skippedGestures, otherItems, tables.drawerFolders, search.skippedProviders, search.contactsWasOn))
    }

    private data class Place(val container: Container, val page: Int, val x: Int, val y: Int)

    /** Where a top-level row goes; null if its page is out of range. Half cells: positions floor. */
    private fun place(row: NovaRow, pageCount: Int, dockColumns: Int): Place? {
        if (row.screen < 0) return null
        val x = cell(row.cellX)
        return if (row.container == DOCK) {
            // Later Nova dock pages continue past the last slot; LayoutFit moves them as dock overflow.
            Place(Container.DOCK, 0, (row.screen.toLong() * dockColumns + x).coerceIn(0, MAX_CELL.toLong()).toInt(), 0)
        } else {
            if (row.screen >= pageCount) return null
            Place(Container.DESKTOP, row.screen, x, cell(row.cellY))
        }
    }

    private fun cell(v: Double): Int = if (v.isNaN()) 0 else floor(v).toInt().coerceIn(0, MAX_CELL)

    /** Half cells: spans ceil (a 4.5-wide widget becomes 5 wide). */
    private fun span(v: Double): Int = if (v.isNaN()) 1 else ceil(v).toInt().coerceIn(1, BackupJson.MAX_SPAN)

    /** The largest cell a backup may hold; LayoutFit moves anything past the grid. */
    private const val MAX_CELL = BackupJson.MAX_SPAN - 1

    private fun profile(id: Long?): ProfileKind = if (id == null || id == -1L || id == 0L) ProfileKind.PERSONAL else ProfileKind.WORK

    private fun NovaRow.intent(): NovaIntent? = intent?.let(NovaIntents::parse)

    private fun NovaRow.isDeepShortcut() = itemType == TYPE_APP && intent()?.target() == NovaTarget.Unsupported &&
        intent()?.categories?.contains("com.android.launcher3.DEEP_SHORTCUT") == true

    private fun NovaRow.appRef(): AppRef? =
        (intent()?.target() as? NovaTarget.App)?.let { AppRef(it.packageName, it.className, profile(profileId)) }

    /** A folder's swipe up and whether it was bound to something we don't have. */
    private fun swipe(flingUp: String?, apps: List<AppRef>): Pair<BackupSwipe, Boolean> {
        if (flingUp == null) return BackupSwipe.None to false
        return when (val t = NovaIntents.parseAction(flingUp)?.target()) {
            NovaTarget.FirstItemInFolder -> BackupSwipe.FirstApp to false
            is NovaTarget.Action -> BackupSwipe.Action(ActionCodec.encode(t.action)) to false
            is NovaTarget.App -> {
                val index = apps.indexOfFirst { it.packageName == t.packageName && it.className == t.className }
                (if (index >= 0) BackupSwipe.App(index) else BackupSwipe.LaunchApp(AppRef(t.packageName, t.className, ProfileKind.PERSONAL))) to false
            }
            else -> BackupSwipe.None to true
        }
    }

    /** Nova's desktop grid: the int keys, else `desktop_grid` ("CxR…"); null if neither reads. */
    private fun grid(prefs: Map<String, Any>): Pair<Int, Int>? {
        val cols = prefs["desktop_grid_cols"] as? Int
        val rows = prefs["desktop_grid_rows"] as? Int
        if (cols != null && rows != null) return cols to rows
        val text = prefs["desktop_grid"] as? String ?: return null
        val x = text.indexOf('x')
        if (x <= 0) return null
        val c = text.substring(0, x).toIntOrNull() ?: return null
        val r = text.substring(x + 1).takeWhile { it.isDigit() }.toIntOrNull() ?: return null
        return c to r
    }
}
