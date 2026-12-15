package io.github.simplelauncher.drawer

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.widget.Toast
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Call
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import io.github.simplelauncher.R
import io.github.simplelauncher.search.ContactHit
import io.github.simplelauncher.search.SearchEngine
import io.github.simplelauncher.search.contactViewIntent
import io.github.simplelauncher.search.dialIntent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

const val ENGINE_ROW_TAG = "engine_row"
const val CONTACT_ROW_TAG = "contact_row"
const val SHOW_ALL_APPS_TAG = "show_all_apps"

private val RowShape = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 10.dp)

@Composable
fun ShowAllAppsRow(total: Int, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Text(
        stringResource(R.string.search_show_all_apps, total),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier.testTag(SHOW_ALL_APPS_TAG).clickable(onClick = onClick).then(RowShape),
    )
}

@Composable
fun EngineRow(engine: SearchEngine, query: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val icon = remember(engine.packageName) {
        engine.packageName?.let {
            try {
                context.packageManager.getApplicationIcon(it).toBitmapOrNull()
            } catch (_: Exception) {
                null
            }
        }
    }
    // The drawer has no Surface behind it, so content colour must be set here (as app labels do).
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Row(
            modifier.testTag(ENGINE_ROW_TAG).clickable(onClick = onClick).then(RowShape),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (icon != null) {
                Image(icon.asImageBitmap(), contentDescription = null, modifier = Modifier.size(28.dp))
            } else {
                // material-icons-core has no "public" globe; the search glass stands in.
                Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(28.dp))
            }
            Text(
                stringResource(R.string.search_engine_row, engine.name, query),
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(start = 16.dp),
            )
        }
    }
}

@Composable
fun ContactRow(hit: ContactHit, onLaunched: () -> Unit, modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val photo by produceState<Bitmap?>(null, hit.photoUri) {
        value = hit.photoUri?.let { uri ->
            withContext(Dispatchers.IO) {
                try {
                    context.contentResolver.openInputStream(Uri.parse(uri))?.use(BitmapFactory::decodeStream)
                } catch (_: Exception) {
                    null
                }
            }
        }
    }
    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        Row(
            modifier.testTag(CONTACT_ROW_TAG).clickable { if (startGuarded(context, hit.name, contactViewIntent(hit))) onLaunched() }
                .padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val image = photo
            if (image != null) {
                Image(image.asImageBitmap(), contentDescription = null, modifier = Modifier.size(36.dp).clip(CircleShape))
            } else {
                Box(
                    Modifier.size(36.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        hit.name.take(1).uppercase(),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                    )
                }
            }
            Text(
                hit.name,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(start = 16.dp),
            )
            hit.number?.let { number ->
                IconButton(onClick = { if (startGuarded(context, hit.name, dialIntent(number))) onLaunched() }) {
                    Icon(Icons.Outlined.Call, contentDescription = stringResource(R.string.search_call_contact, hit.name))
                }
            }
        }
    }
}

/** Starts [intent]; on failure shows a toast naming [what] and returns false. */
private fun startGuarded(context: Context, what: String, intent: Intent): Boolean = try {
    context.startActivity(intent)
    true
} catch (_: ActivityNotFoundException) {
    failed(context, what)
} catch (_: SecurityException) {
    failed(context, what)
}

private fun failed(context: Context, what: String): Boolean {
    Toast.makeText(context, context.getString(R.string.search_engine_failed, what), Toast.LENGTH_SHORT).show()
    return false
}

private fun android.graphics.drawable.Drawable.toBitmapOrNull(): Bitmap? {
    val w = intrinsicWidth.coerceAtLeast(1)
    val h = intrinsicHeight.coerceAtLeast(1)
    return try {
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also {
            val canvas = android.graphics.Canvas(it)
            setBounds(0, 0, w, h)
            draw(canvas)
        }
    } catch (_: Exception) {
        null
    }
}
