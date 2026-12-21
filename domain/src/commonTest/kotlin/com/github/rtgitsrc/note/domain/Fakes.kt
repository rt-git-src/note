package com.github.rtgitsrc.note.domain

import com.github.rtgitsrc.note.domain.model.Note
import com.github.rtgitsrc.note.domain.model.NoteClock
import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.domain.model.NoteText
import com.github.rtgitsrc.note.domain.model.Previews

class FakeNoteClock(var now: Long, var startOfToday: Long) : NoteClock {
    override fun nowMillis(): Long = now
    override fun startOfTodayMillis(): Long = startOfToday
}

fun note(
    name: String,
    body: String? = "",
    modified: Long = 0,
    size: Long = body?.length?.toLong() ?: 0,
    id: String = name,
): Note = Note(
    entry = NoteEntry(NoteId(id), name, modified, size),
    text = body?.let { NoteText(it) },
    preview = Previews.of(body ?: ""),
)
