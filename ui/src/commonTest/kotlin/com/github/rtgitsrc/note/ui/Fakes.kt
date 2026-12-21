package com.github.rtgitsrc.note.ui

import com.github.rtgitsrc.note.domain.events.RefreshBus
import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.list.DateFilter
import com.github.rtgitsrc.note.domain.list.SortOrder
import com.github.rtgitsrc.note.domain.model.Note
import com.github.rtgitsrc.note.domain.model.NoteClock
import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.domain.model.NoteRevision
import com.github.rtgitsrc.note.domain.model.NoteText
import com.github.rtgitsrc.note.domain.model.Previews
import com.github.rtgitsrc.note.domain.repository.NoteRepository
import com.github.rtgitsrc.note.domain.repository.NoteSnapshot
import com.github.rtgitsrc.note.domain.repository.OpenResult
import com.github.rtgitsrc.note.domain.repository.SaveResult
import com.github.rtgitsrc.note.domain.settings.ListPreferences
import com.github.rtgitsrc.note.domain.settings.SettingsStore
import com.github.rtgitsrc.note.domain.settings.ThemeColour
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

class FakeNoteClock(var now: Long = 0, var startOfToday: Long = 0) : NoteClock {
    override fun nowMillis(): Long = now
    override fun startOfTodayMillis(): Long = startOfToday
}

data class SaveCall(
    val id: NoteId?,
    val expected: NoteRevision?,
    val title: String,
    val text: NoteText,
    val overwrite: Boolean,
)

class FakeNoteRepository : NoteRepository {
    val snapshotFlow = MutableStateFlow(NoteSnapshot())
    override val snapshot: StateFlow<NoteSnapshot> = snapshotFlow

    val deleted: MutableList<NoteId> = mutableListOf()
    val saves: MutableList<SaveCall> = mutableListOf()
    val opens: MutableList<NoteId> = mutableListOf()

    var deleteResult: DeleteResult = DeleteResult.Deleted
    var openResult: OpenResult = OpenResult.Missing
    var openGate: CompletableDeferred<Unit>? = null
    var saveResult: SaveResult = SaveResult.Failed("not configured")
    var existingNames: List<String> = emptyList()
    var existingNamesGate: CompletableDeferred<Unit>? = null
    var refreshBus: RefreshBus? = null

    override suspend fun open(id: NoteId): OpenResult {
        opens += id
        openGate?.await()
        return openResult
    }

    override suspend fun save(
        id: NoteId?,
        expected: NoteRevision?,
        title: String,
        text: NoteText,
        overwrite: Boolean,
    ): SaveResult {
        saves += SaveCall(id, expected, title, text, overwrite)
        return saveResult
    }

    override suspend fun delete(id: NoteId): DeleteResult {
        deleted += id
        return deleteResult
    }

    override suspend fun existingNames(): List<String> {
        existingNamesGate?.await()
        return existingNames
    }
}

class FakeSettingsStore(initialFolder: String? = "tree://fake") : SettingsStore {
    val themeFlow = MutableStateFlow(ThemeColour.LAVENDER)
    val folderFlow = MutableStateFlow(initialFolder)
    val listFlow = MutableStateFlow(ListPreferences())

    override val themeColour: Flow<ThemeColour> = themeFlow
    override val notesFolder: Flow<String?> = folderFlow
    override val listPreferences: Flow<ListPreferences> = listFlow

    val themeCalls: MutableList<ThemeColour> = mutableListOf()
    val folderCalls: MutableList<String?> = mutableListOf()
    val sortCalls: MutableList<SortOrder> = mutableListOf()
    val dateFilterCalls: MutableList<DateFilter> = mutableListOf()

    override suspend fun setThemeColour(colour: ThemeColour) {
        themeCalls += colour
        themeFlow.value = colour
    }

    override suspend fun setNotesFolder(handle: String?) {
        folderCalls += handle
        folderFlow.value = handle
    }

    override suspend fun setSortOrder(order: SortOrder) {
        sortCalls += order
        listFlow.value = listFlow.value.copy(sort = order)
    }

    override suspend fun setDateFilter(filter: DateFilter) {
        dateFilterCalls += filter
        listFlow.value = listFlow.value.copy(dateFilter = filter)
    }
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
