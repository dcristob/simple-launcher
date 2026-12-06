package io.github.simplelauncher.nova

import androidx.test.ext.junit.runners.AndroidJUnit4
import io.github.simplelauncher.backup.BackupError
import io.github.simplelauncher.backup.BackupException
import org.junit.Assert.assertEquals
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@RunWith(AndroidJUnit4::class)
@Config(sdk = [35])
class NovaPrefsTest {

    private fun read(xml: String) = NovaPrefs.read(xml.byteInputStream())

    private fun assertDamaged(xml: String) {
        try {
            read(xml)
            fail("expected DAMAGED")
        } catch (e: BackupException) {
            assertEquals(BackupError.DAMAGED, e.error)
        }
    }

    @Test fun readsTypedValues() {
        val prefs = read(
            """<?xml version='1.0' encoding='utf-8' standalone='yes' ?>
            <map>
                <int name="desktop_grid_cols" value="6" />
                <boolean name="b" value="true" />
                <string name="s">x$#Intent;end</string>
                <long name="l" value="1" />
                <float name="f" value="1.5" />
                <set name="z"><string>a</string></set>
                <int name="bad" value="six" />
            </map>""",
        )
        assertEquals(mapOf("desktop_grid_cols" to 6, "b" to true, "s" to "x$#Intent;end"), prefs)
    }

    @Test fun entityExpansionRefused() {
        assertDamaged(
            """<?xml version="1.0"?>
            <!DOCTYPE map [<!ENTITY a "aaaaaaaaaa"><!ENTITY b "&a;&a;&a;&a;&a;&a;&a;&a;&a;&a;">]>
            <map><string name="s">&b;</string></map>""",
        )
    }

    @Test fun malformedIsDamaged() {
        assertDamaged("<map><int name=")
        assertDamaged("not xml at all")
    }
}
