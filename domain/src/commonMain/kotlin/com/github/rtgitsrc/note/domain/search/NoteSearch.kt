package com.github.rtgitsrc.note.domain.search

import com.github.rtgitsrc.note.domain.model.Note

/** One line of body text around the first match. [highlights] are inclusive ranges inside [text]. */
data class Snippet(val text: String, val highlights: List<IntRange>)

data class SearchMatch(
    val titleHighlights: List<IntRange>,
    val snippet: Snippet?,
)

object NoteSearch {
    private const val BEFORE = 30
    private const val AFTER = 70

    /**
     * Matches [rawQuery] (trimmed, literal, case-insensitive) against title and body.
     * Returns null when neither matches. A body that is not loaded yet (`null`) only matches by title.
     * The snippet exists only when the body matches.
     */
    fun match(note: Note, rawQuery: String): SearchMatch? {
        val query = rawQuery.trim()
        if (query.isEmpty()) return null
        val titleHits = TextSearch.findAll(note.name, query)
        val body = note.body
        val bodyStart = body?.indexOf(query, ignoreCase = true) ?: -1
        if (titleHits.isEmpty() && bodyStart < 0) return null
        val snippet = if (body != null && bodyStart >= 0) snippetAround(body, bodyStart, query) else null
        return SearchMatch(titleHits, snippet)
    }

    internal fun snippetAround(body: String, matchStart: Int, query: String): Snippet {
        val lineStart = body.lastIndexOf('\n', matchStart - 1) + 1
        val lineEnd = body.indexOf('\n', matchStart).let { if (it < 0) body.length else it }
        val start = maxOf(lineStart, matchStart - BEFORE)
        val end = minOf(lineEnd, matchStart + query.length + AFTER)
        val text = if (start > lineStart) {
            "…"
        } else {
            ""
        } + body.substring(start, end).trim() + if (end < lineEnd) {
            "…"
        } else {
            ""
        }
        return Snippet(text, TextSearch.findAll(text, query))
    }
}
