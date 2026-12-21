package com.github.rtgitsrc.note.domain

import com.github.rtgitsrc.note.domain.names.NameCheck
import com.github.rtgitsrc.note.domain.names.NameError
import com.github.rtgitsrc.note.domain.names.NoteNames
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class NoteNamesTest {
    private fun error(raw: String): NameError =
        (NoteNames.validate(raw) as NameCheck.Invalid).error

    @Test
    fun trims() {
        assertEquals(NameCheck.Ok("a"), NoteNames.validate("  a  "))
    }

    @Test
    fun empty() {
        assertEquals(NameError.EMPTY, error(""))
        assertEquals(NameError.EMPTY, error("   "))
    }

    @Test
    fun length() {
        assertIs<NameCheck.Ok>(NoteNames.validate("a".repeat(100)))
        assertEquals(NameError.TOO_LONG, error("a".repeat(101)))
    }

    @Test
    fun forbiddenCharacters() {
        listOf("a/b", "a\\b", "a:b", "a*b", "a?b", "a\"b", "a<b", "a>b", "a|b", "a\u0001b").forEach {
            assertEquals(NameError.FORBIDDEN_CHARACTER, error(it), it)
        }
    }

    @Test
    fun reserved() {
        assertEquals(NameError.RESERVED, error("."))
        assertEquals(NameError.RESERVED, error(".."))
    }

    @Test
    fun allowedNames() {
        listOf(".hidden", "todo.txt", "no extension", "日本語").forEach {
            assertIs<NameCheck.Ok>(NoteNames.validate(it), it)
        }
    }

    @Test
    fun isTaken() {
        assertTrue(NoteNames.isTaken("ABC", listOf("abc")))
        assertFalse(NoteNames.isTaken("abd", listOf("abc")))
    }

    @Test
    fun nextUntitled() {
        assertEquals("Untitled", NoteNames.nextUntitled(emptyList()))
        assertEquals("Untitled 2", NoteNames.nextUntitled(listOf("Untitled")))
        assertEquals("Untitled 3", NoteNames.nextUntitled(listOf("untitled", "Untitled 2")))
        assertEquals("Untitled", NoteNames.nextUntitled(listOf("Untitled 2")))
    }
}
