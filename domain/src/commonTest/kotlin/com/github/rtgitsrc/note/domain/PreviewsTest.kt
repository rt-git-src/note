package com.github.rtgitsrc.note.domain

import com.github.rtgitsrc.note.domain.model.Previews
import kotlin.test.Test
import kotlin.test.assertEquals

class PreviewsTest {
    @Test
    fun cases() {
        assertEquals("hello", Previews.of("\n\n  hello  \nworld"))
        assertEquals("", Previews.of(""))
        assertEquals(160, Previews.of("x".repeat(200)).length)
    }
}
