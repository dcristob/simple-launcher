package io.github.simplelauncher.home

import android.content.pm.ActivityInfo

/** The home activity's requested orientation: the system's choice when [rotate], else portrait. */
fun homeOrientation(rotate: Boolean): Int =
    if (rotate) ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED else ActivityInfo.SCREEN_ORIENTATION_PORTRAIT
