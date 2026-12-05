package io.github.simplelauncher.layout

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.IconOverride
import io.github.simplelauncher.gestures.LauncherAction
import io.github.simplelauncher.widget.WidgetProvider

/** Where a layout row lives. [FOLDER] is only used by the apps inside a folder, never by a [HomeItem]. */
enum class Container { DESKTOP, DOCK, FOLDER }

/** What a home-screen slot holds. */
sealed interface ItemContent {
    data class App(val key: AppKey) : ItemContent

    /** A folder: its apps in folder order, its swipe-up action and whether it is in cover mode. */
    data class Folder(
        val name: String,
        val entries: List<FolderEntry>,
        val swipe: SwipeAction = SwipeAction.FirstApp,
        val coverMode: Boolean = false,
        /** A custom icon in place of the preview; null draws the preview (or the cover app). */
        val icon: IconOverride? = null,
    ) : ItemContent

    /** A widget from [provider]. [appWidgetId] null means "needs setup" (restored, or unbound). */
    data class Widget(val provider: WidgetProvider, val appWidgetId: Int?) : ItemContent
}

/** One app inside a folder; [id] is its own layout row id. */
data class FolderEntry(val id: Long, val app: AppKey)

/** What swiping up on a folder icon does (or tapping it, in cover mode). */
sealed interface SwipeAction {
    data object None : SwipeAction
    data object FirstApp : SwipeAction
    data class App(val entryId: Long) : SwipeAction

    /** A global action (lock screen, notifications, any app…), as the home gestures offer. */
    data class Global(val action: LauncherAction) : SwipeAction
}

val ItemContent.appKey: AppKey? get() = (this as? ItemContent.App)?.key

/** One app, folder or widget placed on the home screen or dock. Dock items always have page = 0, y = 0 and x = slot. */
data class HomeItem(
    val id: Long,
    val container: Container,
    val page: Int,
    val x: Int,
    val y: Int,
    val content: ItemContent,
    val spanX: Int = 1,
    val spanY: Int = 1,
)

val HomeItem.appKey: AppKey? get() = content.appKey

val HomeItem.area: Area get() = Area(x, y, spanX, spanY)
val HomeItem.span: Span get() = Span(spanX, spanY)

data class Cell(val x: Int, val y: Int)

/** A size in cells. */
data class Span(val x: Int, val y: Int)

/** A rectangle of cells: top-left ([x], [y]) and size. */
data class Area(val x: Int, val y: Int, val spanX: Int, val spanY: Int) {
    fun overlaps(other: Area): Boolean =
        x < other.x + other.spanX && other.x < x + spanX && y < other.y + other.spanY && other.y < y + spanY
}

/** An item that moves out of the way to [to] (its new top-left). */
data class Move(val id: Long, val to: Cell)

data class DropTarget(val container: Container, val page: Int, val cell: Cell)

sealed interface DropPlan {
    data class Place(val target: DropTarget) : DropPlan
    /** Place at [target] after the items in the way move as [moves] says. */
    data class PlaceAndDisplace(val target: DropTarget, val moves: List<Move>) : DropPlan
    data object Reject : DropPlan

    /** Make a folder at the occupant's cell holding the occupant, then the dragged app. */
    data class CreateFolder(val occupantId: Long) : DropPlan

    /** Append the dragged app to this folder. */
    data class AddToFolder(val folderId: Long) : DropPlan
}
