package io.github.simplelauncher.drawer

import android.graphics.Rect
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.icons.IconCache
import io.github.simplelauncher.icons.rememberAppIcon
import io.github.simplelauncher.ui.AppMenu
import io.github.simplelauncher.ui.longPressDrag
import io.github.simplelauncher.settings.LabelArea
import io.github.simplelauncher.ui.AppLabel
import io.github.simplelauncher.ui.LocalAppearance
import io.github.simplelauncher.ui.iconSize
import io.github.simplelauncher.R
import io.github.simplelauncher.drag.DragSource
import io.github.simplelauncher.drag.DragSubject
import io.github.simplelauncher.layout.ItemContent
import io.github.simplelauncher.drag.LocalDragController
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Clear
import android.widget.Toast
import androidx.compose.ui.platform.LocalContext
import io.github.simplelauncher.ui.appContainer
import io.github.simplelauncher.ui.LayoutEditItem
import kotlinx.coroutines.launch
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.ui.res.stringResource
import io.github.simplelauncher.launch.AppActions

/** Drawer icons' size at 100%. */
private val DRAWER_ICON_SIZE = 48.dp

/** List-layout icons' size at 100%. */
private val LIST_ICON_SIZE = 40.dp

@Composable
fun AppGridItem(
    app: AppInfo,
    iconCache: IconCache,
    actions: AppActions,
    onLaunched: () -> Unit,
    onDragOut: () -> Unit,
    onAddToHome: () -> Unit,
    modifier: Modifier = Modifier,
    /** The drawer's list layout: icon and name side by side, one app per line. */
    list: Boolean = false,
) {
    val drag = LocalDragController.current
    val icon by rememberAppIcon(app.key, iconCache)
    val iconSize = iconSize(if (list) LIST_ICON_SIZE else DRAWER_ICON_SIZE)
    var bounds by remember { mutableStateOf<Rect?>(null) }
    var menuOpen by remember { mutableStateOf(false) }
    val haptics = LocalHapticFeedback.current

    Box(modifier) {
        val gestures = Modifier
            .fillMaxWidth()
            .longPressDrag(
                onTap = {
                    actions.launch(app.key, bounds)
                    onLaunched()
                },
                onLongPress = {
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    menuOpen = true
                },
                onDragStart = { at ->
                    menuOpen = false
                    if (!drag.refuseLocked()) {
                        onDragOut()
                        drag.start(DragSubject(ItemContent.App(app.key), null, DragSource.DRAWER), at)
                    }
                },
                onDrag = drag::move,
                onDragEnd = drag::finish,
                onDragCancel = drag::cancel,
            )
        val showLabel = LocalAppearance.current.label(LabelArea.DRAWER).show
        val iconBox: @Composable () -> Unit = {
            Box(
                Modifier
                    .size(iconSize)
                    .onGloballyPositioned { coords ->
                        val r = coords.boundsInWindow()
                        bounds = Rect(r.left.toInt(), r.top.toInt(), r.right.toInt(), r.bottom.toInt())
                    },
            ) {
                icon?.let { Image(it, contentDescription = null, modifier = Modifier.size(iconSize)) }
            }
        }
        if (list) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.fillMaxWidth().then(gestures).padding(horizontal = 8.dp, vertical = 6.dp),
            ) {
                iconBox()
                if (showLabel) {
                    Spacer(Modifier.width(16.dp))
                    AppLabel(app.label, LabelArea.DRAWER, Modifier.weight(1f), textAlign = TextAlign.Start)
                }
            }
        } else {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.fillMaxWidth().then(gestures).padding(vertical = 8.dp),
            ) {
                iconBox()
                if (showLabel) {
                    Spacer(Modifier.height(4.dp))
                    AppLabel(app.label, LabelArea.DRAWER, Modifier.padding(horizontal = 4.dp))
                }
            }
        }
        AppMenu(
            app = app.key,
            actions = actions,
            expanded = menuOpen,
            onDismiss = { menuOpen = false },
            onShortcutLaunched = onLaunched,
        ) { dismiss ->
            LayoutEditItem {
                DropdownMenuItem(
                    text = { Text(stringResource(R.string.menu_add_to_home)) },
                    leadingIcon = { Icon(Icons.Outlined.Add, contentDescription = null) },
                    onClick = {
                        dismiss()
                        onAddToHome()
                    },
                )
            }
            val container = appContainer()
            val context = LocalContext.current
            DropdownMenuItem(
                text = { Text(stringResource(R.string.menu_hide_from_drawer)) },
                leadingIcon = { Icon(Icons.Outlined.Clear, contentDescription = null) },
                onClick = {
                    dismiss()
                    container.appScope.launch { container.customizations.setHidden(app.key, true) }
                    Toast.makeText(context, R.string.app_hidden, Toast.LENGTH_SHORT).show()
                },
            )
        }
    }
}
