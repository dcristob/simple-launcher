package io.github.simplelauncher.icons

import org.xmlpull.v1.XmlPullParser

/**
 * An icon pack's `appfilter.xml`: which drawable themes which activity ([icons], keyed "pkg/cls"),
 * and how to dress up the apps it doesn't theme: drawn at [scale] over one of [backs], with [mask]
 * cut out and [upon] drawn on top.
 */
data class AppFilter(
    val icons: Map<String, String>,
    val backs: List<String>,
    val mask: String?,
    val upon: String?,
    val scale: Float,
) {
    fun drawableFor(packageName: String, className: String): String? = icons["$packageName/$className"]

    companion object {
        val EMPTY = AppFilter(emptyMap(), emptyList(), null, null, 1f)
    }
}

/** Reads the ADW/Nova icon pack XML files. Never throws: a broken file gives what was read before the error. */
object IconPackParser {

    private val COMPONENT = Regex("""^ComponentInfo\{([^/{}]+)/([^/{}]+)}$""")

    fun parseAppFilter(parser: XmlPullParser): AppFilter {
        val icons = LinkedHashMap<String, String>()
        val backs = mutableListOf<String>()
        var mask: String? = null
        var upon: String? = null
        var scale = 1f
        forEachTag(parser) { tag ->
            when (tag) {
                "item" -> {
                    val drawable = parser.attr("drawable")
                    val m = parser.attr("component")?.trim()?.let(COMPONENT::matchEntire)
                    if (drawable != null && m != null) {
                        val (pkg, cls) = m.destructured
                        val fullClass = if (cls.startsWith(".")) pkg + cls else cls
                        icons.putIfAbsent("$pkg/$fullClass", drawable)
                    }
                }
                "iconback" -> backs += parser.imgs()
                "iconmask" -> mask = parser.imgs().firstOrNull() ?: mask
                "iconupon" -> upon = parser.imgs().firstOrNull() ?: upon
                "scale" -> scale = parser.attr("factor")?.toFloatOrNull()?.takeIf { it.isFinite() }?.coerceIn(0.1f, 2f) ?: scale
            }
        }
        return AppFilter(icons, backs, mask, upon, scale)
    }

    /** `drawable.xml`: the pack's drawables in its own order (categories are ignored). */
    fun parseDrawableList(parser: XmlPullParser): List<String> {
        val names = LinkedHashSet<String>()
        forEachTag(parser) { tag -> if (tag == "item") parser.attr("drawable")?.let(names::add) }
        return names.toList()
    }

    private inline fun forEachTag(parser: XmlPullParser, onTag: (String) -> Unit) {
        try {
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG) onTag(parser.name)
                event = parser.next()
            }
        } catch (_: Exception) {
            // A truncated or invalid file: keep what was read.
        }
    }

    /** A non-blank attribute value. */
    private fun XmlPullParser.attr(name: String): String? =
        getAttributeValue(null, name)?.trim()?.takeIf { it.isNotEmpty() }

    /** The values of `img1`, `img2`, … in order. */
    private fun XmlPullParser.imgs(): List<String> =
        (0 until attributeCount).mapNotNull { i ->
            val index = getAttributeName(i).takeIf { it.startsWith("img") }?.removePrefix("img")?.toIntOrNull()
            val value = getAttributeValue(i)?.trim()
            if (index == null || value.isNullOrEmpty()) null else index to value
        }.sortedBy { it.first }.map { it.second }
}
