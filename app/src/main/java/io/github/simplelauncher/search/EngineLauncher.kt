package io.github.simplelauncher.search

import android.app.SearchManager
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.widget.Toast
import io.github.simplelauncher.R

/** Runs a query on a [SearchEngine]. */
interface EngineLauncher {
    /** True when the engine is valid and something on the device can handle it. */
    fun canOpen(e: SearchEngine): Boolean

    /** Starts the engine with [query]; false (after a toast) when it can't be started. */
    fun open(e: SearchEngine, query: String): Boolean
}

class AndroidEngineLauncher(private val context: Context) : EngineLauncher {
    private val pm: PackageManager get() = context.packageManager

    fun intentFor(e: SearchEngine, query: String): Intent {
        val intent = when (e.kind) {
            EngineKind.LINK -> Intent(Intent.ACTION_VIEW, Uri.parse(SearchEngines.expand(e.template.orEmpty(), query)))
            EngineKind.APP_SEARCH -> Intent(Intent.ACTION_SEARCH).putExtra(SearchManager.QUERY, query)
        }
        e.packageName?.let { intent.setPackage(it) }
        return intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    override fun canOpen(e: SearchEngine): Boolean =
        e.problem() == null && try {
            pm.resolveActivity(intentFor(e, "q"), 0) != null
        } catch (_: RuntimeException) {
            false
        }

    override fun open(e: SearchEngine, query: String): Boolean = try {
        context.startActivity(intentFor(e, query))
        true
    } catch (_: ActivityNotFoundException) {
        failed(e)
    } catch (_: SecurityException) {
        failed(e)
    }

    private fun failed(e: SearchEngine): Boolean {
        Toast.makeText(context, context.getString(R.string.search_engine_failed, e.name), Toast.LENGTH_SHORT).show()
        return false
    }

    /** Packages that can open a link built from [template]. */
    fun linkHandlers(template: String): List<String> = try {
        val probe = SearchEngine("", EngineKind.LINK, template)
        pm.queryIntentActivities(intentFor(probe, "q"), PackageManager.MATCH_ALL)
            .mapNotNull { it.activityInfo?.packageName }
            .distinct()
    } catch (_: RuntimeException) {
        emptyList()
    }

    /** Packages with an activity that handles in-app search. */
    fun searchApps(): List<String> = try {
        pm.queryIntentActivities(Intent(Intent.ACTION_SEARCH), 0)
            .mapNotNull { it.activityInfo?.packageName }
            .distinct()
    } catch (_: RuntimeException) {
        emptyList()
    }
}
