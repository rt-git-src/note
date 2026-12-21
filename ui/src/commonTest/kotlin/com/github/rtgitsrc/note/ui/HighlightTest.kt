package com.github.rtgitsrc.note.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.SpanStyle
import com.github.rtgitsrc.note.ui.format.highlightedText
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HighlightTest {
    private val style = SpanStyle(background = Color.Yellow)

    @Test
    fun ranges() {
        val out = highlightedText("abcdefg", listOf(0..1, 4..5), style)
        assertEquals("abcdefg", out.text)
        assertEquals(2, out.spanStyles.size)
        assertEquals(0 to 2, out.spanStyles[0].start to out.spanStyles[0].end)
        assertEquals(4 to 6, out.spanStyles[1].start to out.spanStyles[1].end)
        out.spanStyles.forEach { assertEquals(style, it.item) }
    }

    @Test
    fun clipsPastEnd() {
        val out = highlightedText("abc", listOf(1..10), style)
        assertEquals(1, out.spanStyles.single().start)
        assertEquals(3, out.spanStyles.single().end)
    }

    @Test
    fun emptyList() {
        val out = highlightedText("abc", emptyList<IntRange>(), style)
        assertEquals("abc", out.text)
        assertTrue(out.spanStyles.isEmpty())
    }
}
