package io.github.simplelauncher.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import io.github.simplelauncher.AppContainer
import io.github.simplelauncher.LauncherApplication

@Composable
fun appContainer(): AppContainer = (LocalContext.current.applicationContext as LauncherApplication).container
