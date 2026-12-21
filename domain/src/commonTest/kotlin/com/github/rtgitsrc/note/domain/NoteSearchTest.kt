package com.github.rtgitsrc.note.domain

import com.github.rtgitsrc.note.domain.search.NoteSearch
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class NoteSearchTest {
    @Test
    fun titleOnly() {
        val m = NoteSearch.match(note("Shopping", "milk"), "shop")
        assertNotNull(m)
        assertEquals(listOf(0..3), m.titleHighlights)
        assertNull(m.snippet)
    }

    @Test
    fun bodyOnly() {
        val m = NoteSearch.match(note("a", "buy MILK today"), "milk")
        assertNotNull(m)
        assertEquals(emptyList(), m.titleHighlights)
        assertEquals("buy MILK today", m.snippet?.text)
        assertEquals(listOf(4..7), m.snippet?.highlights)
    }

    @Test
    fun both() {
        val m = NoteSearch.match(note("Milk list", "buy milk"), "milk")
        assertNotNull(m)
        assertEquals(listOf(0..3), m.titleHighlights)
        assertEquals("buy milk", m.snippet?.text)
        assertEquals(listOf(4..7), m.snippet?.highlights)
    }

    @Test
    fun noHitAndBlank() {
        assertNull(NoteSearch.match(note("a", "b"), "c"))
        assertNull(NoteSearch.match(note("a", "b"), "  "))
    }

    @Test
    fun trimmedQuery() {
        assertEquals(NoteSearch.match(note("a", "buy milk"), "milk"), NoteSearch.match(note("a", "buy milk"), "  milk "))
    }

    @Test
    fun nullBodyMatchesTitleOnly() {
        val m = NoteSearch.match(note("Shopping", null), "shop")
        assertNotNull(m)
        assertNull(m.snippet)
        assertNull(NoteSearch.match(note("Other", null), "shop"))
    }

    @Test
    fun multilineUsesMatchingLine() {
        val m = NoteSearch.match(note("x", "first line\nsecond needle line\nthird"), "needle")
        assertNotNull(m)
        assertEquals("second needle line", m.snippet?.text)
        assertEquals(listOf(7..12), m.snippet?.highlights)
    }

    @Test
    fun longLineIsTrimmedWithEllipses() {
        val body = "x".repeat(100) + "needle" + "y".repeat(100)
        val m = NoteSearch.match(note("x", body), "needle")
        assertNotNull(m)
        val snippet = m.snippet!!
        assertTrue(snippet.text.startsWith("…"), snippet.text)
        assertTrue(snippet.text.endsWith("…"), snippet.text)
        assertTrue(snippet.text.contains("needle"))
        assertTrue(snippet.text.length <= 30 + 6 + 70 + 2)
        val r = snippet.highlights.single()
        assertTrue(snippet.text.substring(r.first, r.last + 1).equals("needle", ignoreCase = true))
    }

    @Test
    fun matchAtStart() {
        val m = NoteSearch.match(note("x", "needle rest"), "needle")
        assertNotNull(m)
        assertEquals("needle rest", m.snippet?.text)
        assertEquals(listOf(0..5), m.snippet?.highlights)
    }
}
