package io.github.simplelauncher.pin

import android.content.pm.LauncherApps
import android.content.pm.ShortcutInfo
import android.os.Bundle
import android.os.UserManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.LauncherApplication
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.shortcutKey
import io.github.simplelauncher.ui.LauncherTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Confirms a shortcut an app (usually a browser) asked to pin. Add accepts the request and puts the
 * shortcut on home; Cancel, Back and a tap outside the card leave without accepting.
 */
class PinShortcutActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val launcherApps = getSystemService(LauncherApps::class.java)
        val request = launcherApps.getPinItemRequest(intent)
        if (request == null || request.requestType != LauncherApps.PinItemRequest.REQUEST_TYPE_SHORTCUT || !request.isValid) {
            return finish()
        }
        val info = request.shortcutInfo ?: return finish()
        val dpi = resources.displayMetrics.densityDpi
        setContent {
            val appearance by (application as LauncherApplication).container.appearance.collectAsStateWithLifecycle()
            LauncherTheme(appearance.general, systemBars = false) {
                val icon by produceState<ImageBitmap?>(null, info) {
                    value = withContext(Dispatchers.IO) {
                        runCatching { launcherApps.getShortcutIconDrawable(info, dpi)?.toBitmap()?.asImageBitmap() }.getOrNull()
                    }
                }
                PinCard(
                    icon = icon,
                    label = (info.shortLabel ?: info.longLabel)?.toString().orEmpty(),
                    onCancel = ::finish,
                    onAdd = { add(request, info) },
                )
            }
        }
    }

    /** Set by the first tap on Add; later taps (before the activity is gone) do nothing. */
    private var added = false

    private fun add(request: LauncherApps.PinItemRequest, info: ShortcutInfo) {
        if (added) return
        added = true
        val accepted = runCatching { request.accept() }.getOrDefault(false)
        if (accepted) {
            val c = (application as LauncherApplication).container
            val serial = getSystemService(UserManager::class.java).getSerialNumberForUser(info.userHandle)
            val key = shortcutKey(info.`package`, info.id, serial)
            // On the app scope so it survives this activity finishing.
            c.appScope.launch {
                c.pins.accepted(info.`package`)
                placePinned(key, c.layoutRepository, c.appearance.value.general.defaultPage)
            }
        }
        finish()
    }
}

@Composable
private fun PinCard(icon: ImageBitmap?, label: String, onCancel: () -> Unit, onAdd: () -> Unit) {
    Box(
        Modifier
            .fillMaxSize()
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onCancel)
            .padding(24.dp),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = RoundedCornerShape(28.dp),
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp,
            // A tap on the card must not reach the dismissing layer behind.
            modifier = Modifier.clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {},
        ) {
            Column(Modifier.padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (icon != null) {
                    Image(icon, contentDescription = null, modifier = Modifier.size(56.dp))
                } else {
                    Box(Modifier.size(56.dp).background(Color.Transparent))
                }
                Text(
                    label,
                    modifier = Modifier.padding(top = 16.dp, bottom = 16.dp),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    TextButton(onCancel) { Text(stringResource(R.string.pin_cancel)) }
                    TextButton(onAdd) { Text(stringResource(R.string.pin_add)) }
                }
            }
        }
    }
}
