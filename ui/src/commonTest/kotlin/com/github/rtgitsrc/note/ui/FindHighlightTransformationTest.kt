package com.github.rtgitsrc.note.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import com.github.rtgitsrc.note.ui.editor.FindHighlightTransformation
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class FindHighlightTransformationTest {
    private val others = SpanStyle(background = Color.Yellow)
    private val currentStyle = SpanStyle(background = Color.Red)

    @Test
    fun highlightsCurrentDifferently() {
        val transformation = FindHighlightTransformation(
            matches = listOf(0..0, 2..2),
            current = 1,
            others = others,
            currentStyle = currentStyle,
        )
        val out = transformation.filter(AnnotatedString("aXa")).text
        assertEquals("aXa", out.text)
        assertEquals(2, out.spanStyles.size)
        assertEquals(0, out.spanStyles[0].start)
        assertEquals(1, out.spanStyles[0].end)
        assertEquals(others, out.spanStyles[0].item)
        assertEquals(2, out.spanStyles[1].start)
        assertEquals(3, out.spanStyles[1].end)
        assertEquals(currentStyle, out.spanStyles[1].item)
    }

    @Test
    fun emptyMatchesUnchanged() {
        val input = AnnotatedString("aXa")
        val transformation = FindHighlightTransformation(
            matches = emptyList(),
            current = -1,
            others = others,
            currentStyle = currentStyle,
        )
        val out = transformation.filter(input).text
        assertSame(input, out)
        assertTrue(out.spanStyles.isEmpty())
    }
}
