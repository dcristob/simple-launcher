package io.github.simplelauncher.nova

import io.github.simplelauncher.gestures.LauncherAction
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NovaIntentTest {

    private fun novaAction(token: String) =
        "Label$#Intent;action=com.teslacoilsw.launcher.ACTION;launchFlags=0x10000000;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=$token;end"

    @Test fun parsesAppIntent() {
        val i = NovaIntents.parse(
            "#Intent;action=android.intent.action.MAIN;category=android.intent.category.LAUNCHER;launchFlags=0x10200000;" +
                "package=com.example.mail;component=com.example.mail/.Main;end",
        )!!
        assertEquals("android.intent.action.MAIN", i.action)
        assertEquals(listOf("android.intent.category.LAUNCHER"), i.categories)
        assertEquals("com.example.mail", i.packageName)
        assertEquals("com.example.mail" to "com.example.mail.Main", i.component)
        assertEquals(NovaTarget.App("com.example.mail", "com.example.mail.Main"), i.target())
    }

    @Test fun parsesLabelledNovaAction() {
        assertEquals(NovaTarget.Action(LauncherAction.LockScreen), NovaIntents.parseAction(novaAction("SCREEN_OFF"))!!.target())
    }

    @Test fun labelWithDollarSign() {
        val i = NovaIntents.parseAction("A\$B$#Intent;component=com.example.a/com.example.a.X;end")!!
        assertEquals("com.example.a" to "com.example.a.X", i.component)
    }

    @Test fun percentDecoding() {
        val i = NovaIntents.parse("#Intent;component=com.teslacoilsw.launcher/.NovaShortcutHandler;S.LAUNCHER_ACTION=APP%5FDRAWER;end")!!
        assertEquals("APP_DRAWER", i.extras["LAUNCHER_ACTION"])
        assertEquals(NovaTarget.Action(LauncherAction.OpenDrawer), i.target())
        // A broken escape is kept as it is.
        assertEquals("a%zz", NovaIntents.parse("#Intent;S.k=a%zz;end")!!.extras["k"])
    }

    @Test fun actionTable() {
        fun t(token: String) = NovaIntents.parseAction(novaAction(token))!!.target()
        assertEquals(NovaTarget.Action(LauncherAction.LockScreen), t("SCREEN_OFF"))
        assertEquals(NovaTarget.Action(LauncherAction.OpenDrawer), t("APP_DRAWER"))
        assertEquals(NovaTarget.Action(LauncherAction.ExpandNotifications), t("EXPAND_STATUS_BAR"))
        assertEquals(NovaTarget.Action(LauncherAction.OpenRecents), t("SHOW_RECENT_APPS"))
        assertEquals(NovaTarget.Action(LauncherAction.FocusDrawerSearch), t("APP_SEARCH"))
        assertEquals(NovaTarget.FirstItemInFolder, t("FIRST_ITEM_IN_FOLDER"))
        assertEquals(NovaTarget.Unsupported, t("SHOW_PREVIEWS"))
        assertEquals(NovaTarget.Unsupported, t("TEXT_SEARCH"))
    }

    @Test fun novaSettingsIsOpenSettings() {
        val i = NovaIntents.parseAction(
            "Settings$#Intent;action=android.intent.action.MAIN;launchFlags=0x30008000;component=com.teslacoilsw.launcher/.preferences.SettingsActivity;end",
        )!!
        assertEquals(NovaTarget.Action(LauncherAction.OpenSettings), i.target())
        // Any other Nova activity isn't something we have.
        assertEquals(NovaTarget.Unsupported, NovaIntents.parse("#Intent;component=com.teslacoilsw.launcher/.Other;end")!!.target())
    }

    @Test fun deepShortcutUnsupported() {
        val i = NovaIntents.parse(
            "#Intent;action=android.intent.action.MAIN;category=com.android.launcher3.DEEP_SHORTCUT;package=com.example.a;" +
                "component=com.example.a/.Main;S.shortcut_id=x;end",
        )!!
        assertEquals(NovaTarget.Unsupported, i.target())
    }

    @Test fun garbageIsNull() {
        assertNull(NovaIntents.parse(""))
        assertNull(NovaIntents.parse("nope"))
        assertNull(NovaIntents.parse("#Intent;action=x"))
        assertNull(NovaIntents.parseAction("label without intent"))
        assertEquals(NovaTarget.Unsupported, NovaIntents.parse("#Intent;component=/;end")!!.target())
        assertEquals(NovaTarget.Unsupported, NovaIntents.parse("#Intent;action=android.intent.action.MAIN;end")!!.target())
        NovaIntents.parse("#Intent;" + ";".repeat(100_000) + "end")
        assertNull(NovaIntents.component("nocomponent"))
        assertNull(NovaIntents.component("p/"))
        assertNull(NovaIntents.component("/c"))
        assertEquals("p" to "p.C", NovaIntents.component("p/.C"))
        assertEquals("p" to "q.C", NovaIntents.component("p/q.C"))
    }
}
