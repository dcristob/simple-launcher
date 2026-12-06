package io.github.simplelauncher.edit

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.asImageBitmap
import androidx.core.graphics.drawable.toBitmap
import io.github.simplelauncher.LauncherApplication
import io.github.simplelauncher.R
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import io.github.simplelauncher.apps.IconOverride
import io.github.simplelauncher.icons.IconPackInfo
import io.github.simplelauncher.ui.LauncherTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import io.github.simplelauncher.settings.guardedSave
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Picks a custom icon for one folder: an icon pack drawable (the pack picker) or an image (the
 * system photo picker, opened at once). The choice is stored right away; the replaced image is deleted.
 */
class FolderIconActivity : ComponentActivity() {

    private val container get() = (application as LauncherApplication).container
    private var folderId = 0L

    private val pickImage = registerForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri == null) return@registerForActivityResult finish()
        val c = container
        val id = folderId
        c.appScope.launch {
            // Saved and stored under the icon-files lock, so the start-up sweep can't delete it in between.
            val stored = c.iconFilesLock.withLock {
                val name = withContext(Dispatchers.IO) {
                    runCatching { contentResolver.openInputStream(uri)?.let(c.iconFiles::import) }.getOrNull()
                } ?: return@withLock false
                val replaced = runCatching { c.layoutRepository.setFolderIcon(id, IconOverride.Image(name)) }.getOrElse {
                    withContext(Dispatchers.IO) { c.iconFiles.delete(name) }
                    return@withLock false
                }
                replaced?.let { withContext(Dispatchers.IO) { c.iconFiles.delete(it) } }
                true
            }
            if (!stored) Toast.makeText(applicationContext, R.string.edit_image_failed, Toast.LENGTH_SHORT).show()
        }
        finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        folderId = intent.getLongExtra(EXTRA_FOLDER, -1L).takeIf { it >= 0 } ?: return finish()
        if (intent.getBooleanExtra(EXTRA_IMAGE, false)) {
            if (savedInstanceState == null) pickImage.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
            return
        }
        val c = container
        val pickerIconPx = (resources.displayMetrics.density * PICKER_ICON_DP).toInt()
        setContent {
            val appearance by container.appearance.collectAsStateWithLifecycle()
            LauncherTheme(appearance.general) {
                val packs by produceState<List<IconPackInfo>?>(null) {
                    value = withContext(Dispatchers.IO) { runCatching { c.iconPacks.installed() }.getOrDefault(emptyList()) }
                }
                IconPackPickerScreen(
                    packs = packs,
                    suggested = { null },
                    names = { pkg -> withContext(Dispatchers.IO) { c.iconPacks.drawableNames(pkg) } },
                    loadIcon = { pkg, name ->
                        withContext(Dispatchers.IO) {
                            runCatching { c.iconPacks.drawable(pkg, name)?.toBitmap(pickerIconPx, pickerIconPx)?.asImageBitmap() }.getOrNull()
                        }
                    },
                    onPick = {
                        setFolderIcon(it)
                        finish()
                    },
                    onBack = ::finish,
                )
            }
        }
    }

    private fun setFolderIcon(icon: IconOverride) {
        val c = container
        val id = folderId
        c.appScope.launch {
            guardedSave({
                c.layoutRepository.setFolderIcon(id, icon)?.let { withContext(Dispatchers.IO) { c.iconFiles.delete(it) } }
                true
            }) { Toast.makeText(applicationContext, R.string.save_failed, Toast.LENGTH_SHORT).show() }
        }
    }

    companion object {
        private const val EXTRA_FOLDER = "folder"
        private const val EXTRA_IMAGE = "image"
        private const val PICKER_ICON_DP = 56

        /** Opens the pack picker, or with [image] the photo picker, for folder [folderId]. */
        fun intent(context: Context, folderId: Long, image: Boolean): Intent =
            Intent(context, FolderIconActivity::class.java).putExtra(EXTRA_FOLDER, folderId).putExtra(EXTRA_IMAGE, image)
    }
}
