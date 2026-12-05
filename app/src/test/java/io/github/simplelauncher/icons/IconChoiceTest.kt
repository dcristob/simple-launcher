package io.github.simplelauncher.icons

import io.github.simplelauncher.apps.AppKey
import io.github.simplelauncher.apps.IconOverride
import org.junit.Assert.assertEquals
import org.junit.Test

class IconChoiceTest {

    private val k = AppKey("com.a", "com.a.Main", 0)
    private val mapped = AppFilter(mapOf("com.a/com.a.Main" to "a"), listOf("b1"), null, null, 1f)
    private val unmapped = mapped.copy(icons = emptyMap())

    @Test fun imageOverrideFirst() = assertEquals(
        listOf(IconSource.File("x.png"), IconSource.PackDrawable("g", "a"), IconSource.System("g")),
        iconSources(k, IconOverride.Image("x.png"), "g", mapped),
    )

    @Test fun packOverrideThenGlobal() = assertEquals(
        listOf(IconSource.PackDrawable("p2", "d"), IconSource.PackDrawable("g", "a"), IconSource.System("g")),
        iconSources(k, IconOverride.Pack("p2", "d"), "g", mapped),
    )

    @Test fun globalPackMapping() = assertEquals(
        listOf(IconSource.PackDrawable("g", "a"), IconSource.System("g")),
        iconSources(k, null, "g", mapped),
    )

    @Test fun unthemedAppWrapped() =
        assertEquals(listOf(IconSource.System("g")), iconSources(k, null, "g", unmapped))

    @Test fun unthemedNoBackIsPlain() =
        assertEquals(listOf(IconSource.System(null)), iconSources(k, null, "g", unmapped.copy(backs = emptyList())))

    @Test fun noPack() =
        assertEquals(listOf(IconSource.System(null)), iconSources(k, null, null, null))

    @Test fun filterMissingFallsBack() =
        assertEquals(listOf(IconSource.System(null)), iconSources(k, null, "g", null))
}
