package io.github.simplelauncher.widget

import android.app.Activity
import android.appwidget.AppWidgetHostView
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.UserHandle
import android.os.UserManager
import android.util.SizeF
import io.github.simplelauncher.layout.AppPresence
import io.github.simplelauncher.layout.Span

/** The Android side of widgets: the system's provider list, bindings, IDs and sizes. */
class AndroidWidgets(
    private val context: Context,
    private val host: LauncherWidgetHost,
    /** The home grid's cell size, once measured. */
    private val cellSize: () -> CellSize?,
) : WidgetBinder {

    private val manager: AppWidgetManager = AppWidgetManager.getInstance(context)
    private val launcherApps: LauncherApps = context.getSystemService(LauncherApps::class.java)
    private val userManager: UserManager = context.getSystemService(UserManager::class.java)
    private val density get() = context.resources.displayMetrics.density

    fun userFor(serial: Long): UserHandle? = runCatching { userManager.getUserForSerialNumber(serial) }.getOrNull()

    override fun allocateId(): Int = host.allocateAppWidgetId()

    override fun deleteId(id: Int) {
        runCatching { host.deleteAppWidgetId(id) }
    }

    override fun bindIfAllowed(id: Int, provider: WidgetProvider, span: Span): Boolean {
        val user = userFor(provider.userSerial) ?: return false
        val options = cellSize()?.let { sizeOptions(span, it) }
        return runCatching { manager.bindAppWidgetIdIfAllowed(id, user, component(provider), options) }.getOrDefault(false)
    }

    fun hostIds(): IntArray = runCatching { host.appWidgetIds }.getOrDefault(IntArray(0))

    /** Every widget provider of every profile. Blocking; call off the main thread. */
    fun specs(): List<WidgetSpec> = launcherApps.profiles.flatMap { user ->
        val serial = userManager.getSerialNumberForUser(user)
        runCatching { manager.getInstalledProvidersForProfile(user) }.getOrDefault(emptyList())
            .map { toSpec(it, serial) }
    }

    /** The provider [id] is bound to, or null when it isn't bound (show "Tap to set up"). */
    fun boundInfo(id: Int): AppWidgetProviderInfo? = runCatching { manager.getAppWidgetInfo(id) }.getOrNull()

    /** The system's info for [provider], for previews and resize limits. */
    fun providerInfo(provider: WidgetProvider): AppWidgetProviderInfo? {
        val user = userFor(provider.userSerial) ?: return null
        return runCatching { manager.getInstalledProvidersForProfile(user) }.getOrNull()
            ?.firstOrNull { it.provider == component(provider) }
    }

    fun toSpec(info: AppWidgetProviderInfo, userSerial: Long): WidgetSpec {
        fun dp(px: Int) = if (px <= 0) 0 else Math.round(px / density)
        val features = info.widgetFeatures
        val s31 = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S
        val optional = s31 && features and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        return WidgetSpec(
            provider = WidgetProvider(info.provider.packageName, info.provider.className, userSerial),
            label = runCatching { info.loadLabel(context.packageManager) }.getOrNull() ?: info.provider.className,
            minWidthDp = dp(info.minWidth),
            minHeightDp = dp(info.minHeight),
            minResizeWidthDp = dp(info.minResizeWidth),
            minResizeHeightDp = dp(info.minResizeHeight),
            maxResizeWidthDp = if (s31) dp(info.maxResizeWidth) else 0,
            maxResizeHeightDp = if (s31) dp(info.maxResizeHeight) else 0,
            targetCellWidth = if (s31) info.targetCellWidth else 0,
            targetCellHeight = if (s31) info.targetCellHeight else 0,
            resizeHorizontal = info.resizeMode and AppWidgetProviderInfo.RESIZE_HORIZONTAL != 0,
            resizeVertical = info.resizeMode and AppWidgetProviderInfo.RESIZE_VERTICAL != 0,
            needsConfigure = info.configure != null && !optional,
            showInPicker = info.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 &&
                features and AppWidgetProviderInfo.WIDGET_FEATURE_HIDE_FROM_PICKER == 0,
        )
    }

    /**
     * Whether [provider] still exists. Anything that can't be told for sure (the user is gone or
     * locked, a paused work profile, an empty provider list, a disabled app) is [AppPresence.Unknown],
     * which keeps the widget. Blocking; call off the main thread.
     */
    fun presence(provider: WidgetProvider): AppPresence = runCatching {
        val user = userFor(provider.userSerial)
        val available = user != null && !userManager.isQuietModeEnabled(user) && userManager.isUserUnlocked(user)
        val providers = if (available) {
            manager.getInstalledProvidersForProfile(user).map { it.provider.flattenToString() }
        } else {
            emptyList()
        }
        decideWidgetPresence(provider, available, providers) {
            try {
                if (launcherApps.getApplicationInfo(provider.packageName, 0, user!!).enabled) PackageState.INSTALLED else PackageState.DISABLED
            } catch (e: PackageManager.NameNotFoundException) {
                PackageState.MISSING
            }
        }
    }.getOrDefault(AppPresence.Unknown)

    /** The system dialog asking the user to let us bind [id] to [provider]. */
    fun bindIntent(id: Int, provider: WidgetProvider): Intent =
        Intent(AppWidgetManager.ACTION_APPWIDGET_BIND)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id)
            .putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, component(provider))
            .apply { userFor(provider.userSerial)?.let { putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER_PROFILE, it) } }

    /** Opens the widget's configuration screen; false if it couldn't (treat it as a cancel). */
    fun startConfigure(activity: Activity, id: Int, requestCode: Int): Boolean = runCatching {
        host.startAppWidgetConfigureActivityForResult(activity, id, 0, requestCode, null)
    }.isSuccess

    /** The size options a widget gets for [span] cells of [cell]. */
    fun sizeOptions(span: Span, cell: CellSize): Bundle {
        val w = (span.x * cell.widthDp).toInt()
        val h = (span.y * cell.heightDp).toInt()
        return Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(w.toFloat(), h.toFloat())))
            }
        }
    }

    private fun component(p: WidgetProvider) = ComponentName(p.packageName, p.className)
}

/** Tells a hosted widget its size in cells of [cell]. */
fun AppWidgetHostView.reportSize(span: Span, cell: CellSize) {
    val w = span.x * cell.widthDp
    val h = span.y * cell.heightDp
    runCatching {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            updateAppWidgetSize(Bundle(), listOf(SizeF(w, h)))
        } else {
            // The only size API before Android 12.
            @Suppress("DEPRECATION")
            updateAppWidgetSize(null, w.toInt(), h.toInt(), w.toInt(), h.toInt())
        }
    }
}
