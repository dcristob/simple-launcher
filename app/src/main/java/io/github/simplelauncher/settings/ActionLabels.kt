package io.github.simplelauncher.settings

import androidx.annotation.StringRes
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppInfo
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.gestures.Gesture
import io.github.simplelauncher.gestures.LauncherAction

/** How an action reads in settings; an app that isn't installed shows its package name. */
@Composable
fun actionLabel(action: LauncherAction, labels: Map<AppKey, AppInfo>): String = when (action) {
    is LauncherAction.LaunchApp ->
        stringResource(R.string.action_open_named_app, labels[action.app]?.label ?: action.app.packageName)
    else -> stringResource(actionName(action))
}

@StringRes
fun actionName(action: LauncherAction): Int = when (action) {
    LauncherAction.None -> R.string.action_none
    LauncherAction.OpenDrawer -> R.string.action_open_drawer
    LauncherAction.FocusDrawerSearch -> R.string.action_drawer_search
    LauncherAction.LockScreen -> R.string.action_lock_screen
    LauncherAction.ExpandNotifications -> R.string.action_notifications
    LauncherAction.ExpandQuickSettings -> R.string.action_quick_settings
    LauncherAction.OpenRecents -> R.string.action_recents
    LauncherAction.DefaultPage -> R.string.action_default_page
    LauncherAction.OpenSettings -> R.string.action_settings
    is LauncherAction.LaunchApp -> R.string.action_launch_app
}

@StringRes
fun gestureName(gesture: Gesture): Int = when (gesture) {
    Gesture.DOUBLE_TAP -> R.string.gesture_double_tap
    Gesture.SWIPE_UP -> R.string.gesture_swipe_up
    Gesture.SWIPE_DOWN -> R.string.gesture_swipe_down
    Gesture.TWO_FINGER_SWIPE_UP -> R.string.gesture_two_finger_swipe_up
    Gesture.TWO_FINGER_SWIPE_DOWN -> R.string.gesture_two_finger_swipe_down
    Gesture.PINCH_IN -> R.string.gesture_pinch_in
    Gesture.HOME_PRESSED -> R.string.gesture_home_pressed
}
