package io.github.simplelauncher.home

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.util.Consumer
import androidx.core.view.WindowCompat
import io.github.simplelauncher.drawer.DrawerScreen
import io.github.simplelauncher.drawer.DrawerViewModel

class HomeActivity : ComponentActivity() {

    private val drawerViewModel: DrawerViewModel by viewModels { DrawerViewModel.Factory }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            LauncherTheme {
                var drawerOpen by rememberSaveable { mutableStateOf(false) }
                val closeDrawer = {
                    drawerOpen = false
                    drawerViewModel.clearQuery()
                }

                // Pressing Home while already home closes the drawer (later: a configurable gesture).
                DisposableEffect(Unit) {
                    val listener = Consumer<Intent> { intent ->
                        if (intent.hasCategory(Intent.CATEGORY_HOME)) closeDrawer()
                    }
                    addOnNewIntentListener(listener)
                    onDispose { removeOnNewIntentListener(listener) }
                }
                BackHandler(enabled = drawerOpen) { closeDrawer() }
                // Back on the home screen does nothing; otherwise Android 9-11 finishes and recreates us.
                BackHandler(enabled = !drawerOpen) { }

                // Over the wallpaper the bars need light icons; over the drawer they follow the theme.
                val dark = isSystemInDarkTheme()
                LaunchedEffect(drawerOpen, dark) {
                    val lightBars = drawerOpen && !dark
                    WindowCompat.getInsetsController(window, window.decorView).apply {
                        isAppearanceLightStatusBars = lightBars
                        isAppearanceLightNavigationBars = lightBars
                    }
                }

                Box(Modifier.fillMaxSize()) {
                    HomeScreen(onOpenDrawer = { drawerOpen = true })
                    AnimatedVisibility(
                        visible = drawerOpen,
                        enter = slideInVertically { it } + fadeIn(),
                        exit = slideOutVertically { it } + fadeOut(),
                    ) {
                        DrawerScreen(viewModel = drawerViewModel, onClose = closeDrawer)
                    }
                }
            }
        }
    }
}

@Composable
private fun LauncherTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    val context = LocalContext.current
    val scheme = when {
        android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S ->
            if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        dark -> darkColorScheme()
        else -> lightColorScheme()
    }
    MaterialTheme(colorScheme = scheme, content = content)
}
