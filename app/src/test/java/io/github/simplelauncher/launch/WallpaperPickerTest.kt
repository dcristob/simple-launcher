package io.github.simplelauncher.launch

import android.app.Activity
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.ResolveInfo
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class WallpaperPickerTest {

    @Test fun opensAChooserForSetWallpaper() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        shadowOf(activity.packageManager).addResolveInfoForIntent(
            Intent(Intent.ACTION_SET_WALLPAPER),
            ResolveInfo().apply { activityInfo = ActivityInfo().apply { packageName = "com.example.wallpaper"; name = "Picker" } },
        )
        assertTrue(openWallpaperPicker(activity))
        val started = shadowOf(activity).nextStartedActivity
        assertEquals(Intent.ACTION_CHOOSER, started.action)
        @Suppress("DEPRECATION")
        val target = started.getParcelableExtra<Intent>(Intent.EXTRA_INTENT)
        assertEquals(Intent.ACTION_SET_WALLPAPER, target?.action)
    }

    @Test fun noWallpaperAppReturnsFalseAndStartsNothing() {
        val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
        assertFalse(openWallpaperPicker(activity))
        assertNull(shadowOf(activity).nextStartedActivity)
    }
}
