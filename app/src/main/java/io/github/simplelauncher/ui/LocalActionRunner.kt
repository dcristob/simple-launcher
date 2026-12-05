package io.github.simplelauncher.ui

import androidx.compose.runtime.staticCompositionLocalOf
import io.github.simplelauncher.gestures.LauncherAction

/** Runs a [LauncherAction] (gestures, folder swipe-up). Provided by HomeActivity. */
val LocalActionRunner = staticCompositionLocalOf<(LauncherAction) -> Unit> { {} }
