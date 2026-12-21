package com.github.rtgitsrc.note.domain

import com.github.rtgitsrc.note.domain.folder.CreateResult
import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.folder.FolderListing
import com.github.rtgitsrc.note.domain.folder.NoteFolder
import com.github.rtgitsrc.note.domain.folder.NoteFolderFactory
import com.github.rtgitsrc.note.domain.folder.ReadResult
import com.github.rtgitsrc.note.domain.folder.RenameResult
import com.github.rtgitsrc.note.domain.folder.WriteResult
import com.github.rtgitsrc.note.domain.list.DateFilter
import com.github.rtgitsrc.note.domain.list.SortOrder
import com.github.rtgitsrc.note.domain.model.Note
import com.github.rtgitsrc.note.domain.model.NoteClock
import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.domain.model.NoteText
import com.github.rtgitsrc.note.domain.model.Previews
import com.github.rtgitsrc.note.domain.settings.ListPreferences
import com.github.rtgitsrc.note.domain.settings.SettingsStore
import com.github.rtgitsrc.note.domain.settings.ThemeColour
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow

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

class FakeNoteFolder : NoteFolder {
    private class Doc(var name: String, var bytes: ByteArray, var modified: Long)

    private val docs = LinkedHashMap<String, Doc>()          // id -> doc
    private var nextId = 1
    private var clock = 1_000L                               // strictly increasing "lastModified"
    private val changeFlow = MutableSharedFlow<Unit>(extraBufferCapacity = 16)

    var emitChanges = true               // set false to test polling only
    var listOverride: FolderListing? = null   // e.g. AccessLost / Failed
    var listCount = 0; private set
    var readCount = 0; private set
    var writeCount = 0; private set

    private fun entry(id: String, d: Doc) = NoteEntry(NoteId(id), d.name, d.modified, d.bytes.size.toLong())
    private fun touch() = ++clock

    /** Simulates another app creating/overwriting a file. */
    fun externalWrite(name: String, bytes: ByteArray): NoteId {
        val existing = docs.entries.firstOrNull { it.value.name == name }
        val id = existing?.key ?: "id-${nextId++}"
        docs[id] = Doc(name, bytes, touch())
        if (emitChanges) changeFlow.tryEmit(Unit)
        return NoteId(id)
    }

    fun externalWrite(name: String, text: String) = externalWrite(name, text.encodeToByteArray())
    fun externalDelete(name: String) {
        docs.entries.removeAll { it.value.name == name }
        if (emitChanges) changeFlow.tryEmit(Unit)
    }

    fun externalRename(old: String, new: String) {
        val d = docs.values.firstOrNull { it.name == old } ?: return
        val id = "id-${nextId++}"
        docs.entries.removeAll { it.value === d }
        docs[id] = Doc(new, d.bytes.copyOf(), touch())
        if (emitChanges) changeFlow.tryEmit(Unit)
    }

    fun bytesOf(name: String): ByteArray? = docs.values.firstOrNull { it.name == name }?.bytes
    fun names(): List<String> = docs.values.map { it.name }

    override suspend fun list(): FolderListing {
        listCount++
        return listOverride ?: FolderListing.Ok(docs.map { entry(it.key, it.value) })
    }

    override suspend fun stat(id: NoteId) = docs[id.value]?.let { entry(id.value, it) }
    override suspend fun read(id: NoteId, maxBytes: Long): ReadResult {
        readCount++
        val d = docs[id.value] ?: return ReadResult.Missing
        return if (d.bytes.size > maxBytes) ReadResult.TooLarge else ReadResult.Bytes(d.bytes.copyOf(), entry(id.value, d))
    }

    override suspend fun create(name: String, bytes: ByteArray): CreateResult {
        if (docs.values.any { it.name.equals(name, ignoreCase = true) }) return CreateResult.NameTaken
        val id = "id-${nextId++}"; docs[id] = Doc(name, bytes, touch())
        return CreateResult.Created(entry(id, docs.getValue(id)))
    }

    override suspend fun write(id: NoteId, bytes: ByteArray): WriteResult {
        writeCount++
        val d = docs[id.value] ?: return WriteResult.Missing
        d.bytes = bytes; d.modified = touch(); return WriteResult.Written(entry(id.value, d))
    }

    override suspend fun rename(id: NoteId, newName: String): RenameResult {
        val d = docs[id.value] ?: return RenameResult.Missing
        if (docs.any { it.key != id.value && it.value.name.equals(newName, ignoreCase = true) }) return RenameResult.NameTaken
        d.name = newName   // the id stays the same in the fake
        return RenameResult.Renamed(entry(id.value, d))
    }

    override suspend fun delete(id: NoteId): DeleteResult =
        if (docs.remove(id.value) != null) DeleteResult.Deleted else DeleteResult.Missing

    override fun changes(): Flow<Unit> = changeFlow
}

class FakeSettingsStore(initialFolder: String? = "tree://fake") : SettingsStore {
    private val _theme = MutableStateFlow(ThemeColour.LAVENDER)
    private val _folder = MutableStateFlow(initialFolder)
    private val _list = MutableStateFlow(ListPreferences())
    override val themeColour: Flow<ThemeColour> = _theme
    override val notesFolder: Flow<String?> = _folder
    override val listPreferences: Flow<ListPreferences> = _list
    val sortCalls = mutableListOf<SortOrder>()
    val dateFilterCalls = mutableListOf<DateFilter>()
    override suspend fun setThemeColour(colour: ThemeColour) {
        _theme.value = colour
    }

    override suspend fun setNotesFolder(handle: String?) {
        _folder.value = handle
    }

    override suspend fun setSortOrder(order: SortOrder) {
        sortCalls += order
        _list.value = _list.value.copy(sort = order)
    }

    override suspend fun setDateFilter(filter: DateFilter) {
        dateFilterCalls += filter
        _list.value = _list.value.copy(dateFilter = filter)
    }
}

class FakeNoteFolderFactory(val folder: FakeNoteFolder = FakeNoteFolder()) : NoteFolderFactory {
    val opened = mutableListOf<String>()
    var folders = mutableMapOf<String, NoteFolder>()          // optional per-handle override
    override fun open(handle: String): NoteFolder {
        opened += handle
        return folders[handle] ?: folder
    }
}
