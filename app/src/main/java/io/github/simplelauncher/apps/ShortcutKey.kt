package io.github.simplelauncher.apps

import java.net.URLDecoder
import java.net.URLEncoder

/** Class-name prefix marking an [AppKey] as a pinned shortcut rather than a launcher activity. */
const val SHORTCUT_PREFIX = "shortcut:"

/**
 * Key for a pinned shortcut. The id is URL-encoded so the class name never contains `/` or `#`,
 * which keeps [AppKey.flatten]/[AppKey.unflatten] working.
 */
fun shortcutKey(packageName: String, id: String, userSerial: Long): AppKey =
    AppKey(packageName, SHORTCUT_PREFIX + URLEncoder.encode(id, "UTF-8"), userSerial)

val AppKey.isShortcut: Boolean get() = className.startsWith(SHORTCUT_PREFIX)

/** The original shortcut id, or null for an activity key or a malformed (e.g. hand-edited) shortcut key. */
val AppKey.shortcutId: String?
    get() = if (isShortcut) {
        try {
            URLDecoder.decode(className.removePrefix(SHORTCUT_PREFIX), "UTF-8")
        } catch (e: IllegalArgumentException) {
            null
        }
    } else null
