package io.github.simplelauncher.gestures

/** The configurable home-screen gestures, with their defaults (spec goal 6). Names are persisted. */
enum class Gesture(val default: LauncherAction) {
    DOUBLE_TAP(LauncherAction.LockScreen),
    SWIPE_UP(LauncherAction.OpenDrawer),
    SWIPE_DOWN(LauncherAction.ExpandNotifications),
    TWO_FINGER_SWIPE_UP(LauncherAction.None),
    TWO_FINGER_SWIPE_DOWN(LauncherAction.None),
    PINCH_IN(LauncherAction.None),
    HOME_PRESSED(LauncherAction.DefaultPage),
}
