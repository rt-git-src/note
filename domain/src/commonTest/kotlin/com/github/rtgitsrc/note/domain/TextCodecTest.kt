package com.github.rtgitsrc.note.domain

import com.github.rtgitsrc.note.domain.model.LineEnding
import com.github.rtgitsrc.note.domain.model.NoteText
import com.github.rtgitsrc.note.domain.text.TextCodec
import com.github.rtgitsrc.note.domain.text.TextCodec.DecodeResult
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs

class TextCodecTest {
    private fun text(bytes: ByteArray): NoteText =
        (TextCodec.decode(bytes) as DecodeResult.Text).value

    private fun bytes(s: String): ByteArray = s.encodeToByteArray()

    @Test
    fun ascii() {
        assertEquals(NoteText("hi"), text(bytes("hi")))
    }

    @Test
    fun bom() {
        val t = text(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + bytes("hi"))
        assertEquals("hi", t.text)
        assertEquals(true, t.hasBom)
    }

    @Test
    fun crlf() {
        val t = text(bytes("a\r\nb\r\n"))
        assertEquals(LineEnding.CRLF, t.lineEnding)
        assertEquals("a\nb\n", t.text)
    }

    @Test
    fun cr() {
        val t = text(bytes("a\rb"))
        assertEquals(LineEnding.CR, t.lineEnding)
        assertEquals("a\nb", t.text)
    }

    @Test
    fun mixedPrefersCrlf() {
        val t = text(bytes("a\r\nb\nc"))
        assertEquals(LineEnding.CRLF, t.lineEnding)
        assertEquals("a\nb\nc", t.text)
    }

    @Test
    fun emptyAndBomOnly() {
        assertEquals(NoteText(""), text(ByteArray(0)))
        val bomOnly = text(byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()))
        assertEquals("", bomOnly.text)
        assertEquals(true, bomOnly.hasBom)
    }

    @Test
    fun nulByte() {
        val data = bytes("12345").copyOf(8)
        data[5] = 0
        assertEquals(DecodeResult.NotText, TextCodec.decode(data))
    }

    @Test
    fun nulAfterSniffWindowIsAccepted() {
        val prefix = "a".repeat(8193).encodeToByteArray()
        val data = prefix + byteArrayOf(0) + "b".encodeToByteArray()
        assertIs<DecodeResult.Text>(TextCodec.decode(data))
    }

    @Test
    fun invalidUtf8() {
        assertEquals(DecodeResult.NotText, TextCodec.decode(byteArrayOf(0xC3.toByte(), 0x28)))
    }

    @Test
    fun roundTrip() {
        val cases = listOf(
            bytes("plain\nlines\n"),
            bytes("crlf\r\nlines\r\n"),
            bytes("cr\rlines\r"),
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + bytes("bom\r\ncrlf"),
            bytes("café 😀\nnext"),
        )
        cases.forEach { original ->
            val decoded = (TextCodec.decode(original) as DecodeResult.Text).value
            assertContentEquals(original, TextCodec.encode(decoded))
        }
    }

    @Test
    fun encodeLf() {
        assertContentEquals(bytes("a\nb"), TextCodec.encode(NoteText("a\nb")))
    }
}
