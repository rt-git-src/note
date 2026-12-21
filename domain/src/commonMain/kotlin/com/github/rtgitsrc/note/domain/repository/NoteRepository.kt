package com.github.rtgitsrc.note.domain.repository

import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.model.Note
import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.domain.model.NoteRevision
import com.github.rtgitsrc.note.domain.model.NoteText
import com.github.rtgitsrc.note.domain.names.NameError
import kotlinx.coroutines.flow.StateFlow

enum class FolderStatus { NO_FOLDER, LOADING, READY, ACCESS_LOST, ERROR }

data class IndexProgress(val done: Int, val total: Int)

data class NoteSnapshot(
    val status: FolderStatus = FolderStatus.LOADING,
    val notes: List<Note> = emptyList(),
    /** Non-null while phase 2 is still reading files. */
    val indexing: IndexProgress? = null,
    val errorMessage: String? = null,
)

sealed interface OpenResult {
    data class Opened(val entry: NoteEntry, val text: NoteText) : OpenResult
    data object Missing : OpenResult

    /** Binary, invalid UTF-8 or larger than 2 MiB. */
    data object NotText : OpenResult
    data class Failed(val message: String) : OpenResult
}

sealed interface SaveResult {
    data class Saved(val entry: NoteEntry, val text: NoteText) : SaveResult

    /** The file changed (or vanished: [current] == null) since the editor loaded it. */
    data class Stale(val current: NoteEntry?) : SaveResult
    data class InvalidName(val error: NameError) : SaveResult
    data object NameTaken : SaveResult
    data class Failed(val message: String) : SaveResult
}

interface NoteRepository {
    /** Hot while collected. Polling and observing only run while there is at least one collector (plus 5 s grace). */
    val snapshot: StateFlow<NoteSnapshot>

    suspend fun open(id: NoteId): OpenResult

    /**
     * [id] == null creates a new note. For an existing note [expected] is the revision the editor loaded.
     * [overwrite] skips the stale check (and re-creates the file if it vanished).
     * The title is validated with [com.github.rtgitsrc.note.domain.names.NoteNames] (D12). Name uniqueness ignores case.
     */
    suspend fun save(
        id: NoteId?,
        expected: NoteRevision?,
        title: String,
        text: NoteText,
        overwrite: Boolean = false,
    ): SaveResult

    suspend fun delete(id: NoteId): DeleteResult

    /** Existing note names, used by the editor to propose "Untitled N" and to pre-check collisions. */
    suspend fun existingNames(): List<String>
}
