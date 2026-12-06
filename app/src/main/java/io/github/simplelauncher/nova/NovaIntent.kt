package io.github.simplelauncher.nova

import io.github.simplelauncher.gestures.LauncherAction

/**
 * The parts of an Android intent URI (`#Intent;action=…;category=…;package=…;component=…;S.key=…;end`)
 * that a Nova backup uses. Read by hand, never through `Intent.parseUri`: the text is untrusted and
 * only these fields matter.
 */
data class NovaIntent(
    val action: String?,
    val categories: List<String>,
    val packageName: String?,
    /** Package to full class name; `p/.C` is expanded to `p` to `p.C`. */
    val component: Pair<String, String>?,
    /** String extras (`S.key=value`), by key. */
    val extras: Map<String, String>,
)

/** What a Nova intent (a gesture, a folder swipe) asks for, in our terms. */
sealed interface NovaTarget {
    data class Action(val action: LauncherAction) : NovaTarget
    data object FirstItemInFolder : NovaTarget
    data class App(val packageName: String, val className: String) : NovaTarget
    data object Unsupported : NovaTarget
}

object NovaIntents {
    private const val PREFIX = "#Intent;"
    private const val END = "end"
    const val NOVA_PACKAGE = "com.teslacoilsw.launcher"
    private const val ACTION_EXTRA = "LAUNCHER_ACTION"
    private const val SETTINGS_CLASS = "$NOVA_PACKAGE.preferences.SettingsActivity"
    private const val DEEP_SHORTCUT = "com.android.launcher3.DEEP_SHORTCUT"

    /** Nova's own actions (`S.LAUNCHER_ACTION`) that we have; anything else is unsupported. */
    private val ACTIONS = mapOf(
        "SCREEN_OFF" to LauncherAction.LockScreen,
        "APP_DRAWER" to LauncherAction.OpenDrawer,
        "EXPAND_STATUS_BAR" to LauncherAction.ExpandNotifications,
        "SHOW_RECENT_APPS" to LauncherAction.OpenRecents,
        "APP_SEARCH" to LauncherAction.FocusDrawerSearch,
    )
    private const val FIRST_ITEM = "FIRST_ITEM_IN_FOLDER"

    /** An intent URI, or null if it isn't one (no `#Intent;` start or no `;end`). */
    fun parse(uri: String): NovaIntent? {
        if (!uri.startsWith(PREFIX)) return null
        var action: String? = null
        var pkg: String? = null
        var component: Pair<String, String>? = null
        val categories = mutableListOf<String>()
        val extras = LinkedHashMap<String, String>()
        var ended = false
        for (part in uri.substring(PREFIX.length).split(';')) {
            if (part == END) {
                ended = true
                break
            }
            val eq = part.indexOf('=')
            if (eq <= 0) continue
            val key = part.substring(0, eq)
            val value = decode(part.substring(eq + 1))
            when {
                key == "action" -> action = value
                key == "category" -> categories += value
                key == "package" -> pkg = value
                key == "component" -> component = component(value)
                key.startsWith("S.") -> extras[key.substring(2)] = value
            }
        }
        if (!ended) return null
        return NovaIntent(action, categories, pkg, component, extras)
    }

    /** Nova's stored form of an action, `label$#Intent;…;end`; the label is dropped. */
    fun parseAction(value: String): NovaIntent? {
        val at = value.indexOf(PREFIX)
        if (at < 0) return null
        return parse(value.substring(at))
    }

    /** A flattened component, `p/C` or `p/.C`; null when either part is missing. */
    fun component(flat: String): Pair<String, String>? {
        val slash = flat.indexOf('/')
        if (slash <= 0 || slash == flat.length - 1) return null
        val pkg = flat.substring(0, slash)
        val cls = flat.substring(slash + 1)
        return pkg to if (cls.startsWith('.')) pkg + cls else cls
    }

    /** `%xx` escapes decoded as UTF-8; a broken escape is kept as it is. */
    private fun decode(s: String): String {
        if ('%' !in s) return s
        val out = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < s.length) {
            val c = s[i]
            val hi = if (c == '%' && i + 2 < s.length)Character.digit(s[i + 1], 16) else -1
            val lo = if (hi >= 0) Character.digit(s[i + 2], 16) else -1
            if (hi >= 0 && lo >= 0) {
                out.write(hi * 16 + lo)
                i += 3
            } else {
                out.write(c.toString().toByteArray(Charsets.UTF_8))
                i++
            }
        }
        return out.toString(Charsets.UTF_8.name())
    }

    private fun NovaIntent.isNova() = component?.first == NOVA_PACKAGE

    /** Decision 5 of the M8 plan: Nova's actions and settings, apps, or unsupported. */
    fun target(intent: NovaIntent): NovaTarget = with(intent) {
        val novaAction = extras[ACTION_EXTRA]
        when {
            isNova() && novaAction != null -> when (novaAction) {
                FIRST_ITEM -> NovaTarget.FirstItemInFolder
                else -> ACTIONS[novaAction]?.let { NovaTarget.Action(it) } ?: NovaTarget.Unsupported
            }
            isNova() && component?.second == SETTINGS_CLASS -> NovaTarget.Action(LauncherAction.OpenSettings)
            isNova() -> NovaTarget.Unsupported
            DEEP_SHORTCUT in categories -> NovaTarget.Unsupported
            component != null -> NovaTarget.App(component.first, component.second)
            else -> NovaTarget.Unsupported
        }
    }
}

fun NovaIntent.target(): NovaTarget = NovaIntents.target(this)
