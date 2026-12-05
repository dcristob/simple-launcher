package io.github.simplelauncher.ui

import androidx.compose.runtime.Composable

/** A menu entry that edits the home layout (Remove, Add to home screen, Widgets): hidden while it is locked. */
@Composable
fun LayoutEditItem(content: @Composable () -> Unit) {
    if (!LocalAppearance.current.general.lockLayout) content()
}
