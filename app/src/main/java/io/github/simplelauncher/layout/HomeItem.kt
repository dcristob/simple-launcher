package io.github.simplelauncher.layout

import io.github.simplelauncher.apps.AppKey

enum class Container { DESKTOP, DOCK }

/** One app placed on the home screen or dock. Dock items always have page = 0, y = 0 and x = slot. */
data class HomeItem(
    val id: Long,
    val container: Container,
    val page: Int,
    val x: Int,
    val y: Int,
    val app: AppKey,
    val spanX: Int = 1,
    val spanY: Int = 1,
)

data class Cell(val x: Int, val y: Int)

data class DropTarget(val container: Container, val page: Int, val cell: Cell)

sealed interface DropPlan {
    data class Place(val target: DropTarget) : DropPlan
    data class PlaceAndDisplace(val target: DropTarget, val displacedId: Long, val displacedTo: Cell) : DropPlan
    data object Reject : DropPlan
}
