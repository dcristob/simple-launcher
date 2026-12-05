package io.github.simplelauncher.icons

import android.util.Xml
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.xmlpull.v1.XmlPullParser
import java.io.StringReader

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class IconPackParserTest {

    private fun parser(xml: String): XmlPullParser = Xml.newPullParser().apply { setInput(StringReader(xml)) }

    private fun filter(body: String) = IconPackParser.parseAppFilter(parser("<resources>$body</resources>"))

    private fun item(component: String, drawable: String) = """<item component="$component" drawable="$drawable"/>"""

    @Test fun mapsComponents() {
        val f = filter(item("ComponentInfo{com.a/com.a.Main}", "a"))
        assertEquals("a", f.drawableFor("com.a", "com.a.Main"))
        assertNull(f.drawableFor("com.a", "com.a.Other"))
    }

    @Test fun relativeClassExpanded() {
        assertEquals("b", filter(item("ComponentInfo{com.b/.Main}", "b")).drawableFor("com.b", "com.b.Main"))
    }

    @Test fun firstMappingWins() {
        val f = filter(item("ComponentInfo{com.a/com.a.Main}", "first") + item("ComponentInfo{com.a/com.a.Main}", "second"))
        assertEquals("first", f.drawableFor("com.a", "com.a.Main"))
    }

    @Test fun malformedItemsSkipped() {
        val f = filter(
            item("garbage", "x") +
                """<item component="ComponentInfo{com.c/com.c.Main}"/>""" +
                item("ComponentInfo{com.d/com.d.Main}", "") +
                item("ComponentInfo{/}", "e") +
                item("ComponentInfo{com.ok/com.ok.Main}", "ok"),
        )
        assertEquals(mapOf("com.ok/com.ok.Main" to "ok"), f.icons)
    }

    @Test fun backMaskUponScale() {
        val f = filter("""<iconback img1="b1" img2="b2"/><iconmask img1="m"/><iconupon img1="u"/><scale factor="0.75"/>""")
        assertEquals(listOf("b1", "b2"), f.backs)
        assertEquals("m", f.mask)
        assertEquals("u", f.upon)
        assertEquals(0.75f, f.scale, 0.0001f)
    }

    @Test fun scaleDefaultsAndClamps() {
        assertEquals(1f, filter("").scale, 0f)
        assertEquals(1f, filter("""<scale factor="abc"/>""").scale, 0f)
        assertEquals(2f, filter("""<scale factor="9"/>""").scale, 0f)
        assertEquals(0.1f, filter("""<scale factor="0"/>""").scale, 0f)
    }

    @Test fun truncatedXmlKeepsWhatWasRead() {
        val f = IconPackParser.parseAppFilter(parser("<resources>" + item("ComponentInfo{com.a/com.a.Main}", "a") + "<item component="))
        assertEquals(mapOf("com.a/com.a.Main" to "a"), f.icons)
    }

    @Test fun drawableListSkipsCategories() {
        val names = IconPackParser.parseDrawableList(
            parser("""<resources><version>1</version><category title="A"/><item drawable="x"/><item drawable="y"/><item drawable=""/></resources>"""),
        )
        assertEquals(listOf("x", "y"), names)
    }

    @Test fun thousandsOfItemsFast() {
        val body = (0 until 5_000).joinToString("") { item("ComponentInfo{p$it/p$it.Main}", "d$it") }
        val start = System.nanoTime()
        val f = filter(body)
        val ms = (System.nanoTime() - start) / 1_000_000
        assertEquals(5_000, f.icons.size)
        assertTrue("took $ms ms", ms < 1_000)
    }

    @Test fun componentParsedWithoutRegex() {
        assertEquals("com.a" to "com.a.Main", IconPackParser.parseComponent("ComponentInfo{com.a/com.a.Main}"))
        assertNull(IconPackParser.parseComponent("ComponentInfo{com.a/}"))
        assertNull(IconPackParser.parseComponent("ComponentInfo{/x}"))
        assertNull(IconPackParser.parseComponent("ComponentInfo{a/b/c}"))
        assertNull(IconPackParser.parseComponent("ComponentInfo{a{/b}"))
        assertNull(IconPackParser.parseComponent("com.a/com.a.Main"))
    }

    /** Android's regex engine (ICU) rejects patterns the JVM accepts, so the parser must not use one. */
    @Test fun parserHasNoRegex() {
        val regexFields = IconPackParser::class.java.declaredFields.filter {
            it.type == Regex::class.java || it.type == java.util.regex.Pattern::class.java
        }
        assertEquals(emptyList<String>(), regexFields.map { it.name })
    }
}
