package io.github.simplelauncher.edit

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.LauncherApplication
import io.github.simplelauncher.R
import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.IconOverride
import io.github.simplelauncher.icons.IconPackInfo
import io.github.simplelauncher.icons.rememberAppIcon
import io.github.simplelauncher.ui.LauncherTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import io.github.simplelauncher.settings.guardedSave
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Edits one app's name and icon (Nova's "Edit"). Icon choices are stored at once; the name when
 * Save is pressed. Writes run in the app scope, so closing the screen never loses them.
 */
class AppEditActivity : ComponentActivity() {

    private val container get() = (application as LauncherApplication).container
    private lateinit var key: AppKey

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult
        val c = container
        c.appScope.launch {
            // Saved and stored under the icon-files lock, so the start-up sweep can't delete it in between.
            val stored = c.iconFilesLock.withLock {
                val name = withContext(Dispatchers.IO) {
                    runCatching { contentResolver.openInputStream(uri)?.let(c.iconFiles::import) }.getOrNull()
                } ?: return@withLock false
                val replaced = runCatching { c.customizations.setIcon(key, IconOverride.Image(name)) }.getOrElse {
                    withContext(Dispatchers.IO) { c.iconFiles.delete(name) }
                    return@withLock false
                }
                replaced?.let { withContext(Dispatchers.IO) { c.iconFiles.delete(it) } }
                true
            }
            if (!stored) Toast.makeText(applicationContext, R.string.edit_image_failed, Toast.LENGTH_SHORT).show()
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        key = intent.getStringExtra(EXTRA_APP)?.let(AppKey::unflatten) ?: return finish()
        val c = container
        val pickerIconPx = (resources.displayMetrics.density * PICKER_ICON_DP).toInt()
        setContent {
            val appearance by container.appearance.collectAsStateWithLifecycle()
            LauncherTheme(appearance.general) {
                val apps by c.appRepository.apps.collectAsStateWithLifecycle()
                val app = apps.firstOrNull { it.key == key }
                // The app was uninstalled while this screen was open (or never existed).
                LaunchedEffect(apps, app) { if (apps.isNotEmpty() && app == null) finish() }
                if (app == null) return@LauncherTheme
                var picking by rememberSaveable { mutableStateOf(false) }
                BackHandler(enabled = picking) { picking = false }
                val icon by rememberAppIcon(key, c.iconCache)
                if (picking) {
                    val packs by produceState<List<IconPackInfo>?>(null) {
                        value = withContext(Dispatchers.IO) { runCatching { c.iconPacks.installed() }.getOrDefault(emptyList()) }
                    }
                    IconPackPickerScreen(
                        packs = packs,
                        suggested = { pkg -> withContext(Dispatchers.IO) { c.iconPacks.matchFor(pkg, key) } },
                        names = { pkg -> withContext(Dispatchers.IO) { c.iconPacks.drawableNames(pkg) } },
                        loadIcon = { pkg, name ->
                            withContext(Dispatchers.IO) {
                                runCatching { c.iconPacks.drawable(pkg, name)?.toBitmap(pickerIconPx, pickerIconPx)?.asImageBitmap() }.getOrNull()
                            }
                        },
                        onPick = {
                            setIcon(it)
                            picking = false
                        },
                        onBack = { picking = false },
                    )
                } else {
                    AppEditScreen(
                        app = app,
                        icon = icon,
                        onPickPack = { picking = true },
                        onPickImage = { pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                        onResetIcon = { setIcon(null) },
                        onSave = { name ->
                            c.appScope.launch { guardedSave({ c.customizations.setLabel(key, name); true }) { saveFailed() } }
                            finish()
                        },
                        onBack = ::finish,
                    )
                }
            }
        }
    }

    /** Stores [icon] (null = back to the pack/system icon) and deletes the image it replaced. */
    private fun setIcon(icon: IconOverride?) {
        val c = container
        c.appScope.launch {
            guardedSave({
                c.customizations.setIcon(key, icon)?.let { withContext(Dispatchers.IO) { c.iconFiles.delete(it) } }
                true
            }) { saveFailed() }
        }
    }

    private fun saveFailed() = Toast.makeText(applicationContext, R.string.save_failed, Toast.LENGTH_SHORT).show()

    companion object {
        private const val EXTRA_APP = "app"
        private const val PICKER_ICON_DP = 56

        fun intent(context: Context, key: AppKey): Intent =
            Intent(context, AppEditActivity::class.java).putExtra(EXTRA_APP, key.flatten())
    }
}
