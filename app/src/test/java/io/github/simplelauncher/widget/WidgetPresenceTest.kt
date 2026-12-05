package io.github.simplelauncher.widget

import io.github.simplelauncher.layout.AppPresence
import org.junit.Assert.assertEquals
import org.junit.Test

class WidgetPresenceTest {

    private val clock = WidgetProvider("w.p", "w.p.Clock", 0)
    private val listed = listOf("w.p/w.p.Clock", "o.q/o.q.Other")

    private fun decide(available: Boolean = true, providers: List<String> = listed, pkg: PackageState = PackageState.INSTALLED) =
        decideWidgetPresence(clock, available, providers) { pkg }

    @Test fun listedIsPresent() = assertEquals(AppPresence.Present, decide())

    @Test fun unavailableUserIsUnknown() = assertEquals(AppPresence.Unknown, decide(available = false, providers = emptyList()))

    @Test fun emptyListIsUnknown() = assertEquals(AppPresence.Unknown, decide(providers = emptyList()))

    @Test fun uninstalledIsMissing() = assertEquals(AppPresence.Missing, decide(providers = listOf("o.q/o.q.Other"), pkg = PackageState.MISSING))

    @Test fun droppedByUpdateIsMissing() = assertEquals(AppPresence.Missing, decide(providers = listOf("o.q/o.q.Other"), pkg = PackageState.INSTALLED))

    @Test fun disabledAppIsUnknown() = assertEquals(AppPresence.Unknown, decide(providers = listOf("o.q/o.q.Other"), pkg = PackageState.DISABLED))
}
