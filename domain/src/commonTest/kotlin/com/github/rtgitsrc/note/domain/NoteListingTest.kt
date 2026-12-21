package com.github.rtgitsrc.note.domain

import com.github.rtgitsrc.note.domain.list.DateFilter
import com.github.rtgitsrc.note.domain.list.ListQuery
import com.github.rtgitsrc.note.domain.list.NoteListing
import com.github.rtgitsrc.note.domain.list.SortDirection
import com.github.rtgitsrc.note.domain.list.SortField
import com.github.rtgitsrc.note.domain.list.SortOrder
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class NoteListingTest {
    private val hour = 60L * 60 * 1000
    private val day = 24 * hour
    private val now = 100 * day
    private val clock = FakeNoteClock(now = now, startOfToday = now - 3 * hour)

    private fun names(rows: List<com.github.rtgitsrc.note.domain.list.NoteRow>) = rows.map { it.note.name }

    @Test
    fun filterRunsBeforeSearch() {
        val notes = listOf(
            note("today-matching", "needle", modified = now - hour),
            note("old-matching", "needle", modified = now - 5 * hour),
        )
        val rows = NoteListing.build(notes, ListQuery(search = "needle", dateFilter = DateFilter.TODAY), clock)
        assertEquals(listOf("today-matching"), names(rows))
    }

    @Test
    fun dateFilters() {
        fun kept(filter: DateFilter, modified: Long): Boolean =
            NoteListing.build(listOf(note("n", "", modified = modified)), ListQuery(dateFilter = filter), clock).isNotEmpty()

        assertEquals(true, kept(DateFilter.TODAY, now - hour))
        assertEquals(false, kept(DateFilter.TODAY, now - 5 * hour))
        assertEquals(true, kept(DateFilter.LAST_7_DAYS, now - 6 * day))
        assertEquals(false, kept(DateFilter.LAST_7_DAYS, now - 8 * day))
        assertEquals(true, kept(DateFilter.LAST_30_DAYS, now - 29 * day))
        assertEquals(false, kept(DateFilter.LAST_30_DAYS, now - 31 * day))
        assertEquals(true, kept(DateFilter.ALL, 0))
    }

    @Test
    fun modifiedSort() {
        val notes = listOf(note("old", modified = 1), note("new", modified = 3), note("mid", modified = 2))
        assertEquals(listOf("new", "mid", "old"), names(NoteListing.build(notes, ListQuery(), clock)))
        assertEquals(
            listOf("old", "mid", "new"),
            names(NoteListing.build(notes, ListQuery(sort = SortOrder(SortField.MODIFIED, SortDirection.ASCENDING)), clock)),
        )
        // Ties are broken by ascending name regardless of direction (comparator is reversed as a whole).
        val ties = listOf(note("b", modified = 5), note("a", modified = 5))
        assertEquals(listOf("b", "a"), names(NoteListing.build(ties, ListQuery(), clock)))
    }

    @Test
    fun nameSortNaturalCaseInsensitive() {
        val notes = listOf("b", "A", "a10", "a2").map { note(it) }
        val asc = NoteListing.build(notes, ListQuery(sort = SortOrder(SortField.NAME, SortDirection.ASCENDING)), clock)
        assertEquals(listOf("A", "a2", "a10", "b"), names(asc))
        val desc = NoteListing.build(notes, ListQuery(sort = SortOrder(SortField.NAME, SortDirection.DESCENDING)), clock)
        assertEquals(listOf("b", "a10", "a2", "A"), names(desc))
    }

    @Test
    fun sizeSort() {
        val notes = listOf(note("s", "a"), note("l", "aaaaa"), note("m", "aaa"))
        assertEquals(
            listOf("l", "m", "s"),
            names(NoteListing.build(notes, ListQuery(sort = SortOrder(SortField.SIZE, SortDirection.DESCENDING)), clock)),
        )
    }

    @Test
    fun searchAndSortCarryMatch() {
        val notes = listOf(note("alpha", "needle", modified = 1), note("beta", "other", modified = 2), note("needle", "x", modified = 3))
        val rows = NoteListing.build(notes, ListQuery(search = "needle"), clock)
        assertEquals(listOf("needle", "alpha"), names(rows))
        rows.forEach { assertNotNull(it.match) }
        val noSearch = NoteListing.build(notes, ListQuery(), clock)
        noSearch.forEach { assertNull(it.match) }
    }
}
