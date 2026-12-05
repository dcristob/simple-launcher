package io.github.simplelauncher.drag

import androidx.compose.runtime.staticCompositionLocalOf

val LocalDragController = staticCompositionLocalOf<DragController> { error("No DragController provided") }
