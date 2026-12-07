package io.github.simplelauncher.launch

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import io.github.simplelauncher.R

/** Opens the system wallpaper picker ("Wallpaper & style" on a Pixel). False when no app can set a wallpaper. */
fun openWallpaperPicker(context: Context): Boolean {
    val pick = Intent(Intent.ACTION_SET_WALLPAPER)
    // The chooser itself always resolves, so ask first: otherwise "no app" shows an empty chooser.
    if (context.packageManager.queryIntentActivities(pick, 0).isEmpty()) return false
    return try {
        val chooser = Intent.createChooser(pick, context.getString(R.string.wallpaper_picker_title))
        if (context !is android.app.Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
        true
    } catch (_: ActivityNotFoundException) {
        false
    }
}
