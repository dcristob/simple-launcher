package io.github.simplelauncher.nova

import android.util.Xml
import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserException
import java.io.IOException
import java.io.InputStream

/**
 * Nova's SharedPreferences file (`nova.xml`): the `<string>`, `<int>` and `<boolean>` children of
 * `<map>`, by name. A DOCTYPE is refused, so no entity is ever expanded.
 */
object NovaPrefs {

    /** Throws [BackupException] (DAMAGED) for malformed XML or a DOCTYPE. */
    fun read(xml: InputStream): Map<String, Any> {
        val out = LinkedHashMap<String, Any>()
        try {
            val p = Xml.newPullParser()
            p.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
            p.setInput(xml, null)
            while (true) {
                when (p.nextToken()) {
                    XmlPullParser.END_DOCUMENT -> break
                    XmlPullParser.DOCDECL, XmlPullParser.ENTITY_REF -> throw BackupException(BackupError.DAMAGED)
                    // Depth 2: a child of the root <map>.
                    XmlPullParser.START_TAG -> if (p.depth == 2) readValue(p)?.let { (k, v) -> out[k] = v }
                }
            }
        } catch (e: XmlPullParserException) {
            throw BackupException(BackupError.DAMAGED, e)
        } catch (e: IOException) {
            throw BackupException(BackupError.DAMAGED, e)
        } catch (e: RuntimeException) {
            throw BackupException(BackupError.DAMAGED, e)
        }
        return out
    }

    /** The value of a `<map>` child the parser is on; for `<string>` it consumes the text and end tag. */
    private fun readValue(p: XmlPullParser): Pair<String, Any>? {
        val name = p.getAttributeValue(null, "name") ?: return null
        val value = p.getAttributeValue(null, "value")
        return when (p.name) {
            "int" -> value?.toIntOrNull()?.let { name to it }
            "boolean" -> when (value) {
                "true" -> name to true
                "false" -> name to false
                else -> null
            }
            "string" -> name to readText(p)
            else -> null
        }
    }

    /** The text of the current element; leaves the parser on its end tag. */
    private fun readText(p: XmlPullParser): String {
        val sb = StringBuilder()
        while (true) {
            when (p.nextToken()) {
                XmlPullParser.TEXT, XmlPullParser.CDSECT, XmlPullParser.IGNORABLE_WHITESPACE -> sb.append(p.text)
                XmlPullParser.ENTITY_REF -> {
                    // Only the five predefined entities: the parser resolves them into text.
                    sb.append(p.text ?: throw BackupException(BackupError.DAMAGED))
                }
                XmlPullParser.END_TAG -> return sb.toString()
                XmlPullParser.COMMENT -> Unit
                else -> throw BackupException(BackupError.DAMAGED)
            }
        }
    }
}
