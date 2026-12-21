package com.github.rtgitsrc.note.domain.text

import com.github.rtgitsrc.note.domain.model.LineEnding
import com.github.rtgitsrc.note.domain.model.NoteText

object TextCodec {
    const val MAX_BYTES: Long = 2L * 1024 * 1024
    private const val SNIFF_BYTES = 8192

    sealed interface DecodeResult {
        data class Text(val value: NoteText) : DecodeResult
        data object NotText : DecodeResult
    }

    fun decode(bytes: ByteArray): DecodeResult {
        val hasBom = bytes.size >= 3
                && bytes[0] == 0xEF.toByte()
                && bytes[1] == 0xBB.toByte()
                && bytes[2] == 0xBF.toByte()
        val start = if (hasBom) 3 else 0
        val sniffEnd = minOf(bytes.size, start + SNIFF_BYTES)
        for (i in start until sniffEnd) {
            if (bytes[i] == 0.toByte()) return DecodeResult.NotText
        }
        val raw = try {
            bytes.decodeToString(start, bytes.size, throwOnInvalidSequence = true)
        } catch (_: Exception) {
            return DecodeResult.NotText
        }
        val ending = when {
            raw.contains("\r\n") -> LineEnding.CRLF
            raw.contains('\r') -> LineEnding.CR
            else -> LineEnding.LF
        }
        val normalised = if (ending == LineEnding.LF) raw else raw.replace("\r\n", "\n").replace('\r', '\n')
        return DecodeResult.Text(NoteText(normalised, ending, hasBom))
    }

    fun encode(note: NoteText): ByteArray {
        val body = if (note.lineEnding == LineEnding.LF) note.text else note.text.replace("\n", note.lineEnding.sequence)
        val data = body.encodeToByteArray()
        return if (note.hasBom) byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + data else data
    }
}
