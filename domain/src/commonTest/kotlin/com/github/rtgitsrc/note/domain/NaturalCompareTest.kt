package com.github.rtgitsrc.note.domain

import com.github.rtgitsrc.note.domain.list.naturalCompare
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class NaturalCompareTest {
    @Test
    fun cases() {
        assertTrue(naturalCompare("a2", "a10") < 0)
        assertEquals(0, naturalCompare("a02", "a2"))
        assertEquals(0, naturalCompare("Apple", "apple"))
        assertTrue(naturalCompare("a", "ab") < 0)
        assertTrue(naturalCompare("", "a") < 0)
        assertTrue(naturalCompare("file9", "file10") < 0)
    }
}
