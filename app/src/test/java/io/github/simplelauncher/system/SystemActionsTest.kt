package io.github.simplelauncher.system

import android.accessibilityservice.AccessibilityService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SystemActionsTest {

    private val performed = mutableListOf<Int>()
    private val service = GlobalActionPerformer { performed += it; true }

    private class FakeStatusBar(private val works: Boolean) : StatusBarPanels {
        val calls = mutableListOf<String>()
        override fun expandNotifications(): Boolean { calls += "notifications"; return works }
        override fun expandQuickSettings(): Boolean { calls += "quick"; return works }
    }

    @Test fun lockUsesService() {
        val bar = FakeStatusBar(true)
        assertTrue(SystemActions({ service }, bar).run(SystemAction.LOCK))
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_LOCK_SCREEN), performed)
        assertEquals(emptyList<String>(), bar.calls)
    }

    @Test fun lockWithoutServiceFails() {
        val bar = FakeStatusBar(true)
        assertFalse(SystemActions({ null }, bar).run(SystemAction.LOCK))
        assertEquals(emptyList<String>(), bar.calls)
    }

    @Test fun recentsWithoutServiceFails() = assertFalse(SystemActions({ null }, FakeStatusBar(true)).run(SystemAction.RECENTS))

    @Test fun recentsUsesService() {
        assertTrue(SystemActions({ service }, FakeStatusBar(true)).run(SystemAction.RECENTS))
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_RECENTS), performed)
    }

    @Test fun notificationsPreferService() {
        val bar = FakeStatusBar(true)
        assertTrue(SystemActions({ service }, bar).run(SystemAction.NOTIFICATIONS))
        assertEquals(listOf(AccessibilityService.GLOBAL_ACTION_NOTIFICATIONS), performed)
        assertEquals(emptyList<String>(), bar.calls)
    }

    @Test fun notificationsFallBackToStatusBar() {
        val bar = FakeStatusBar(true)
        assertTrue(SystemActions({ null }, bar).run(SystemAction.NOTIFICATIONS))
        assertEquals(listOf("notifications"), bar.calls)
    }

    @Test fun quickSettingsBothFail() {
        val bar = FakeStatusBar(false)
        assertFalse(SystemActions({ null }, bar).run(SystemAction.QUICK_SETTINGS))
        assertEquals(listOf("quick"), bar.calls)
    }

    @Test fun serviceRefusingFallsBack() {
        val bar = FakeStatusBar(true)
        assertTrue(SystemActions({ GlobalActionPerformer { false } }, bar).run(SystemAction.QUICK_SETTINGS))
        assertEquals(listOf("quick"), bar.calls)
    }
}
