package com.github.rtgitsrc.note.domain.repository

import com.github.rtgitsrc.note.domain.events.RefreshBus
import com.github.rtgitsrc.note.domain.folder.CreateResult
import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.folder.FolderListing
import com.github.rtgitsrc.note.domain.folder.NoteFolder
import com.github.rtgitsrc.note.domain.folder.NoteFolderFactory
import com.github.rtgitsrc.note.domain.folder.ReadResult
import com.github.rtgitsrc.note.domain.folder.RenameResult
import com.github.rtgitsrc.note.domain.folder.WriteResult
import com.github.rtgitsrc.note.domain.model.Note
import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.domain.model.NoteRevision
import com.github.rtgitsrc.note.domain.model.NoteText
import com.github.rtgitsrc.note.domain.model.Previews
import com.github.rtgitsrc.note.domain.names.NameCheck
import com.github.rtgitsrc.note.domain.names.NoteNames
import com.github.rtgitsrc.note.domain.settings.SettingsStore
import com.github.rtgitsrc.note.domain.text.TextCodec
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit

@OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
class FolderNoteRepository(
    private val settings: SettingsStore,
    private val factory: NoteFolderFactory,
    private val refreshBus: RefreshBus,
    scope: CoroutineScope,
    private val pollIntervalMillis: Long = 5_000,
    private val observerDebounceMillis: Long = 300,
    private val readConcurrency: Int = 4,
    private val progressChunk: Int = 50,
) : NoteRepository {

    private class Cached(val revision: NoteRevision, val text: NoteText?, val preview: String)

    private val cache = HashMap<NoteId, Cached>()
    private var previous: NoteSnapshot = NoteSnapshot()
    private val folderMutex = Mutex()
    private var lastHandle: String? = null
    private var lastFolder: NoteFolder? = null

    private suspend fun folderFor(handle: String): NoteFolder = folderMutex.withLock {
        val existing = lastFolder
        if (lastHandle == handle && existing != null) {
            existing
        } else {
            val folder = factory.open(handle)
            if (lastHandle != handle) {
                cache.clear()
                previous = NoteSnapshot(status = FolderStatus.LOADING)
            }
            lastHandle = handle
            lastFolder = folder
            folder
        }
    }

    override val snapshot: StateFlow<NoteSnapshot> = settings.notesFolder
        .distinctUntilChanged()
        .flatMapLatest { handle ->
            if (handle == null) {
                flowOf(NoteSnapshot(status = FolderStatus.NO_FOLDER))
            } else {
                scanFlow(folderFor(handle)).onStart { emit(NoteSnapshot(status = FolderStatus.LOADING)) }
            }
        }
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), NoteSnapshot(status = FolderStatus.LOADING))

    private fun scanFlow(folder: NoteFolder): Flow<NoteSnapshot> {
        val triggers = merge(
            flowOf(Unit),
            folder.changes().debounce(observerDebounceMillis),
            refreshBus.events,
            flow {
                while (true) {
                    delay(pollIntervalMillis)
                    emit(Unit)
                }
            },
        )
        return triggers.conflate().transformLatest { scanOnce(folder) }
    }

    private suspend fun FlowCollector<NoteSnapshot>.publish(snapshot: NoteSnapshot) {
        previous = snapshot
        emit(snapshot)
    }

    private suspend fun FlowCollector<NoteSnapshot>.scanOnce(folder: NoteFolder) {
        val listing = folder.list()
        val entries: List<NoteEntry> = when (listing) {
            is FolderListing.Ok -> listing.entries
            FolderListing.AccessLost -> {
                publish(NoteSnapshot(status = FolderStatus.ACCESS_LOST))
                return
            }
            is FolderListing.Failed -> {
                publish(previous.copy(status = FolderStatus.ERROR, errorMessage = listing.message, indexing = null))
                return
            }
        }
        val candidates = entries.filter { it.size <= TextCodec.MAX_BYTES }
        val ids = candidates.mapTo(HashSet()) { it.id }
        cache.keys.retainAll(ids)
        val toLoad = candidates.filter { cache[it.id]?.revision != it.revision }
        publish(
            NoteSnapshot(
                status = FolderStatus.READY,
                notes = buildNotes(candidates),
                indexing = if (toLoad.isEmpty()) null else IndexProgress(0, toLoad.size),
            ),
        )
        if (toLoad.isEmpty()) return
        val total = toLoad.size
        var done = 0
        coroutineScope {
            for (chunk in toLoad.chunked(progressChunk)) {
                val semaphore = Semaphore(readConcurrency)
                val loaded = chunk.map { entry ->
                    async { semaphore.withPermit { load(folder, entry) } }
                }.awaitAll()
                chunk.forEachIndexed { index, entry ->
                    loaded[index]?.let { cache[entry.id] = it }
                }
                done += chunk.size
                publish(
                    NoteSnapshot(
                        status = FolderStatus.READY,
                        notes = buildNotes(candidates),
                        indexing = if (done >= total) null else IndexProgress(done, total),
                    ),
                )
            }
        }
    }

    private suspend fun load(folder: NoteFolder, entry: NoteEntry): Cached? =
        when (val result = folder.read(entry.id, TextCodec.MAX_BYTES)) {
            is ReadResult.Bytes -> when (val decoded = TextCodec.decode(result.data)) {
                is TextCodec.DecodeResult.Text -> Cached(entry.revision, decoded.value, Previews.of(decoded.value.text))
                TextCodec.DecodeResult.NotText -> Cached(entry.revision, null, "")
            }
            ReadResult.TooLarge -> Cached(entry.revision, null, "")
            ReadResult.Missing -> null
            is ReadResult.Failed -> null
        }

    private fun buildNotes(candidates: List<NoteEntry>): List<Note> = candidates.mapNotNull { entry ->
        val cached = cache[entry.id]
        when {
            cached == null -> Note(entry)
            cached.text == null -> null
            else -> Note(entry, cached.text, cached.preview)
        }
    }

    private suspend fun currentFolder(): NoteFolder? {
        val handle = settings.notesFolder.first() ?: return null
        return folderFor(handle)
    }

    override suspend fun open(id: NoteId): OpenResult {
        val folder = currentFolder() ?: return OpenResult.Failed("No notes folder")
        return when (val result = folder.read(id, TextCodec.MAX_BYTES)) {
            is ReadResult.Bytes -> when (val decoded = TextCodec.decode(result.data)) {
                is TextCodec.DecodeResult.Text -> OpenResult.Opened(result.entry, decoded.value)
                TextCodec.DecodeResult.NotText -> OpenResult.NotText
            }
            ReadResult.TooLarge -> OpenResult.NotText
            ReadResult.Missing -> OpenResult.Missing
            is ReadResult.Failed -> OpenResult.Failed(result.message)
        }
    }

    override suspend fun save(
        id: NoteId?,
        expected: NoteRevision?,
        title: String,
        text: NoteText,
        overwrite: Boolean,
    ): SaveResult {
        val name = when (val check = NoteNames.validate(title)) {
            is NameCheck.Ok -> check.name
            is NameCheck.Invalid -> return SaveResult.InvalidName(check.error)
        }
        val folder = currentFolder() ?: return SaveResult.Failed("No notes folder")
        val listing = when (val l = folder.list()) {
            is FolderListing.Ok -> l
            FolderListing.AccessLost -> return SaveResult.Failed("Folder access lost")
            is FolderListing.Failed -> return SaveResult.Failed(l.message)
        }
        val bytes = TextCodec.encode(text)
        val current = id?.let { existing -> listing.entries.firstOrNull { it.id == existing } }
        val creating = id == null || (current == null && overwrite)
        if (creating) {
            if (NoteNames.isTaken(name, listing.entries.map { it.name })) return SaveResult.NameTaken
            return when (val created = folder.create(name, bytes)) {
                is CreateResult.Created -> {
                    refreshBus.ping()
                    SaveResult.Saved(created.entry, text)
                }
                CreateResult.NameTaken -> SaveResult.NameTaken
                is CreateResult.Failed -> SaveResult.Failed(created.message)
            }
        }
        val existingId = id ?: return SaveResult.Failed("No notes folder")
        if (current == null) return SaveResult.Stale(null)
        if (!overwrite && expected != null && current.revision != expected) return SaveResult.Stale(current)
        val renaming = name != current.name
        if (renaming && NoteNames.isTaken(name, listing.entries.filter { it.id != existingId }.map { it.name })) {
            return SaveResult.NameTaken
        }
        var finalEntry: NoteEntry = when (val written = folder.write(existingId, bytes)) {
            is WriteResult.Written -> written.entry
            WriteResult.Missing -> return SaveResult.Stale(null)
            is WriteResult.Failed -> return SaveResult.Failed(written.message)
        }
        if (renaming) {
            finalEntry = when (val renamed = folder.rename(existingId, name)) {
                is RenameResult.Renamed -> renamed.entry
                RenameResult.NameTaken -> return SaveResult.NameTaken
                RenameResult.Missing -> return SaveResult.Stale(null)
                is RenameResult.Failed -> return SaveResult.Failed(renamed.message)
            }
        }
        refreshBus.ping()
        return SaveResult.Saved(finalEntry, text)
    }

    override suspend fun delete(id: NoteId): DeleteResult {
        val folder = currentFolder() ?: return DeleteResult.Failed("No notes folder")
        val result = folder.delete(id)
        if (result == DeleteResult.Deleted) refreshBus.ping()
        return result
    }

    override suspend fun existingNames(): List<String> {
        val folder = currentFolder() ?: return emptyList()
        return when (val listing = folder.list()) {
            is FolderListing.Ok -> listing.entries.map { it.name }
            else -> emptyList()
        }
    }
}
