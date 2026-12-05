package io.github.simplelauncher.home

import org.junit.Assert.assertEquals
import org.junit.Test

class DefaultPageTest {
    @Test fun defaultPageClampsToPages() {
        assertEquals(1, defaultPage(3, 2))
        assertEquals(0, defaultPage(0, 1))
        assertEquals(0, defaultPage(-1, 3))
        assertEquals(2, defaultPage(2, 5))
        assertEquals(0, defaultPage(4, 0))
    }
}
