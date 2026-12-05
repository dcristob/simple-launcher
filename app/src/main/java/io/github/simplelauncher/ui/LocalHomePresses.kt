package io.github.simplelauncher.ui

import androidx.compose.runtime.compositionLocalOf

/** Counts Home presses; long-press menus close when it changes (Nova: Home closes any popup). */
val LocalHomePresses = compositionLocalOf { 0 }
