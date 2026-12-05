package io.github.simplelauncher.home

/**
 * Pages the pager shows: the stored pages, plus a spare empty page while dragging, and never fewer
 * than [holdPages] — the page an item was just dropped on stays until the database catches up.
 */
fun pagerPageCount(stored: Int, dragging: Boolean, holdPages: Int): Int =
    maxOf(stored + if (dragging) 1 else 0, holdPages)
