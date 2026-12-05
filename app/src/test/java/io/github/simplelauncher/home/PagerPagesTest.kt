package io.github.simplelauncher.home

import org.junit.Assert.assertEquals
import org.junit.Test

class PagerPagesTest {
    @Test fun idleShowsStoredPages() = assertEquals(2, pagerPageCount(stored = 2, dragging = false, holdPages = 0))
    @Test fun draggingAddsSparePage() = assertEquals(3, pagerPageCount(stored = 2, dragging = true, holdPages = 0))
    @Test fun droppedOnNewPageKeepsItUntilSaved() = assertEquals(3, pagerPageCount(stored = 2, dragging = false, holdPages = 3))
    @Test fun holdNeverShrinksStored() = assertEquals(4, pagerPageCount(stored = 4, dragging = false, holdPages = 2))
}
