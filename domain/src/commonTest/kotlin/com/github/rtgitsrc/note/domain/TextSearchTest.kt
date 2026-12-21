package com.github.rtgitsrc.note.domain

import com.github.rtgitsrc.note.domain.search.TextSearch
import kotlin.test.Test
import kotlin.test.assertEquals

class TextSearchTest {
    @Test
    fun findAll() {
        assertEquals(listOf(0..2, 3..5), TextSearch.findAll("Abcabc", "abc"))
        assertEquals(listOf(0..1, 2..3), TextSearch.findAll("aaaa", "aa"))
        assertEquals(emptyList(), TextSearch.findAll("abc", ""))
        assertEquals(emptyList(), TextSearch.findAll("abc", "abcd"))
        assertEquals(listOf(0..1), TextSearch.findAll("ÄÖ", "äö"))
    }

    @Test
    fun nextAndPrevious() {
        assertEquals(0, TextSearch.next(-1, 3))
        assertEquals(0, TextSearch.next(2, 3))
        assertEquals(-1, TextSearch.next(0, 0))
        assertEquals(2, TextSearch.previous(0, 3))
        assertEquals(2, TextSearch.previous(-1, 3))
        assertEquals(1, TextSearch.previous(2, 3))
        assertEquals(-1, TextSearch.previous(0, 0))
    }

    @Test
    fun indexAtOrAfter() {
        val matches = listOf(2..3, 8..9)
        assertEquals(1, TextSearch.indexAtOrAfter(matches, 5))
        assertEquals(0, TextSearch.indexAtOrAfter(matches, 10))
        assertEquals(-1, TextSearch.indexAtOrAfter(emptyList(), 0))
    }
}
