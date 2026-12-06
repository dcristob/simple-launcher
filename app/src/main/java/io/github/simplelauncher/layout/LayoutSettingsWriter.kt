package io.github.simplelauncher.layout

import io.github.simplelauncher.settings.GridSize
import io.github.simplelauncher.settings.SettingsRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Changes the grid and dock sizes, the only settings that move layout items. The layout is fitted to
 * the new size before the setting is saved, so a crash in between leaves a layout that fits both
 * sizes, and fitted again afterwards for anything placed meanwhile under the old size. One change at
 * a time.
 */
class LayoutSettingsWriter(
    private val layout: LayoutRepository,
    private val settings: SettingsRepository,
    private val homePage: () -> Int,
) {
    private val mutex = Mutex()

    /** False if the setting couldn't be saved (the layout already fits the new grid). */
    suspend fun setGrid(columns: Int, rows: Int): Boolean = change { a ->
        a.copy(grid = GridSize(columns.coerceIn(GridSize.MIN_COLUMNS, GridSize.MAX_COLUMNS), rows.coerceIn(GridSize.MIN_ROWS, GridSize.MAX_ROWS)))
    }

    /** Columns only: rows stay as stored (never a screen's possibly stale copy of them). */
    suspend fun setColumns(columns: Int): Boolean = change { a ->
        a.copy(grid = a.grid.copy(columns = columns.coerceIn(GridSize.MIN_COLUMNS, GridSize.MAX_COLUMNS)))
    }

    /** Rows only: columns stay as stored. */
    suspend fun setRows(rows: Int): Boolean = change { a ->
        a.copy(grid = a.grid.copy(rows = rows.coerceIn(GridSize.MIN_ROWS, GridSize.MAX_ROWS)))
    }

    suspend fun setDockSlots(slots: Int): Boolean = change { a ->
        a.copy(dock = a.dock.copy(slots = slots.coerceIn(io.github.simplelauncher.settings.DockStyle.MIN_SLOTS, io.github.simplelauncher.settings.DockStyle.MAX_SLOTS)))
    }

    /** Runs [block] while no grid or dock change can run (a backup import replaces the whole layout). */
    suspend fun <T> exclusive(block: suspend () -> T): T = mutex.withLock { block() }

    private suspend fun change(edit: (io.github.simplelauncher.settings.Appearance) -> io.github.simplelauncher.settings.Appearance): Boolean =
        mutex.withLock {
            val target = edit(settings.appearance.first()).layout
            layout.fitTo(target, homePage())
            val saved = settings.update { edit(it) }
            if (saved) layout.fitTo(target, homePage())
            saved
        }
}
