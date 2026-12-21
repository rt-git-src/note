package com.github.rtgitsrc.note.domain.model

import kotlin.jvm.JvmInline

@JvmInline
value class NoteId(val value: String)

/** What the document provider reports; used to detect external changes. */
data class NoteRevision(val lastModified: Long, val size: Long)

/** Phase-1 information about one file. [name] is the full file name = the note's title. */
data class NoteEntry(
    val id: NoteId,
    val name: String,
    val lastModified: Long,
    val size: Long,
) {
    val revision: NoteRevision get() = NoteRevision(lastModified, size)
}

enum class LineEnding(val sequence: String) { LF("\n"), CRLF("\r\n"), CR("\r") }

/** Decoded file content. [text] always uses `\n`; [lineEnding] and [hasBom] are re-applied by [com.github.rtgitsrc.note.domain.text.TextCodec.encode]. */
data class NoteText(
    val text: String,
    val lineEnding: LineEnding = LineEnding.LF,
    val hasBom: Boolean = false,
)

/** A listed note. [text] is null until phase 2 has read the file. */
data class Note(
    val entry: NoteEntry,
    val text: NoteText? = null,
    val preview: String = "",
) {
    val id: NoteId get() = entry.id
    val name: String get() = entry.name
    val body: String? get() = text?.text
}

object Previews {
    const val MAX_LENGTH = 160

    /** First non-blank line, trimmed, at most [MAX_LENGTH] characters. Empty string if there is none. */
    fun of(text: String): String {
        val line = text.lineSequence().map { it.trim() }.firstOrNull { it.isNotEmpty() } ?: return ""
        return if (line.length <= MAX_LENGTH) line else line.substring(0, MAX_LENGTH)
    }
}
