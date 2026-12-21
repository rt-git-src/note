package com.github.rtgitsrc.note.ui.editor

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.text.input.TextFieldValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.domain.model.NoteRevision
import com.github.rtgitsrc.note.domain.model.NoteText
import com.github.rtgitsrc.note.domain.names.NameCheck
import com.github.rtgitsrc.note.domain.names.NameError
import com.github.rtgitsrc.note.domain.names.NoteNames
import com.github.rtgitsrc.note.domain.repository.FolderStatus
import com.github.rtgitsrc.note.domain.repository.NoteRepository
import com.github.rtgitsrc.note.domain.repository.OpenResult
import com.github.rtgitsrc.note.domain.repository.SaveResult
import com.github.rtgitsrc.note.domain.search.TextSearch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class EditorPhase { LOADING, READY, NOT_FOUND, NOT_TEXT, FAILED }

enum class EditorBanner {
    /** External change while there are unsaved edits: Reload / Keep mine. */
    CHANGED_ON_DISK,

    /** File deleted or renamed externally: no actions; Save re-creates the file. */
    DELETED_ON_DISK,

    /** Save was rejected because the file changed: Reload / Overwrite. */
    STALE_SAVE,
}

enum class TitleError { EMPTY, TOO_LONG, FORBIDDEN_CHARACTER, RESERVED, TAKEN }

data class EditorUiState(
    val phase: EditorPhase = EditorPhase.LOADING,
    val isNew: Boolean = false,
    val dirty: Boolean = false,
    val canSave: Boolean = false,
    val titleError: TitleError? = null,
    val banner: EditorBanner? = null,
    val saving: Boolean = false,
    val saveFailed: Boolean = false,
    val deleteFailed: Boolean = false,
    /** Set after a successful save or delete: the screen pops itself. */
    val finished: Boolean = false,
)

class EditorViewModel(
    noteId: String,
    private val repository: NoteRepository,
) : ViewModel() {

    private data class Flags(
        val phase: EditorPhase = EditorPhase.LOADING,
        val isNew: Boolean = false,
        val titleError: TitleError? = null,
        val banner: EditorBanner? = null,
        val saving: Boolean = false,
        val saveFailed: Boolean = false,
        val deleteFailed: Boolean = false,
        val finished: Boolean = false,
        /** Bumped when non-snapshot inputs to the derived state change. */
        val refresh: Int = 0,
    )

    var title: String by mutableStateOf("")
        private set
    var body: TextFieldValue by mutableStateOf(TextFieldValue(""))
        private set

    var findOpen: Boolean by mutableStateOf(false)
        private set
    var findQuery: String by mutableStateOf("")
        private set
    var findIndex: Int by mutableIntStateOf(-1)
        private set

    private var currentId: NoteId? = null
    private var baselineName: String = ""
    private var baselineText: NoteText = NoteText("")
    private var baselineRevision: NoteRevision? = null
    private val knownRevisions: MutableSet<NoteRevision> = mutableSetOf()
    private var externallyDeleted = false
    private var otherNames: List<String> = emptyList()

    private val flags = MutableStateFlow(Flags())

    val findMatches: List<IntRange> by derivedStateOf {
        if (!findOpen) emptyList() else TextSearch.findAll(body.text, findQuery)
    }

    val currentFindIndex: Int by derivedStateOf {
        if (findMatches.isEmpty()) -1 else findIndex.coerceIn(0, findMatches.lastIndex)
    }

    val state: StateFlow<EditorUiState> = combine(
        snapshotFlow { title to body.text },
        flags,
    ) { [currentTitle, currentBody], f ->
        val dirty = currentTitle != baselineName || currentBody != baselineText.text
        val titleError = f.titleError ?: computeTitleError(currentTitle)
        EditorUiState(
            phase = f.phase,
            isNew = f.isNew,
            dirty = dirty,
            canSave = f.phase == EditorPhase.READY && !f.saving && titleError == null &&
                    (f.isNew || dirty || externallyDeleted),
            titleError = titleError,
            banner = f.banner,
            saving = f.saving,
            saveFailed = f.saveFailed,
            deleteFailed = f.deleteFailed,
            finished = f.finished,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, EditorUiState())

    init {
        if (noteId.isEmpty()) {
            viewModelScope.launch {
                val names = repository.existingNames()
                otherNames = names
                val initial = NoteNames.nextUntitled(names)
                currentId = null
                baselineName = initial
                baselineText = NoteText("")
                baselineRevision = null
                title = initial
                body = TextFieldValue("")
                notifySnapshot()
                flags.value = Flags(phase = EditorPhase.READY, isNew = true)
            }
        } else {
            val id = NoteId(noteId)
            currentId = id
            viewModelScope.launch {
                when (val result = repository.open(id)) {
                    is OpenResult.Opened -> {
                        applyLoaded(result.entry, result.text)
                        baselineRevision = result.entry.revision
                        knownRevisions += result.entry.revision
                        externallyDeleted = false
                        flags.value = Flags(phase = EditorPhase.READY)
                        viewModelScope.launch {
                            otherNames = repository.existingNames()
                                .filterNot { it.equals(result.entry.name, ignoreCase = true) }
                            refreshDerived()
                        }
                        observeExternalChanges(id)
                    }

                    OpenResult.Missing -> flags.value = Flags(phase = EditorPhase.NOT_FOUND)
                    OpenResult.NotText -> flags.value = Flags(phase = EditorPhase.NOT_TEXT)
                    is OpenResult.Failed -> flags.value = Flags(phase = EditorPhase.FAILED)
                }
            }
        }
    }

    private fun applyLoaded(entry: NoteEntry, text: NoteText) {
        baselineName = entry.name
        baselineText = text
        title = entry.name
        body = TextFieldValue(text.text)
        notifySnapshot()
    }

    private fun notifySnapshot() {
        Snapshot.sendApplyNotifications()
    }

    private fun computeTitleError(value: String): TitleError? {
        if (flags.value.phase != EditorPhase.READY && value.isEmpty()) return null
        return when (val check = NoteNames.validate(value)) {
            is NameCheck.Invalid -> when (check.error) {
                NameError.EMPTY -> TitleError.EMPTY
                NameError.TOO_LONG -> TitleError.TOO_LONG
                NameError.FORBIDDEN_CHARACTER -> TitleError.FORBIDDEN_CHARACTER
                NameError.RESERVED -> TitleError.RESERVED
            }

            is NameCheck.Ok -> if (NoteNames.isTaken(check.name, otherNames)) TitleError.TAKEN else null
        }
    }

    private fun observeExternalChanges(id: NoteId) {
        viewModelScope.launch {
            repository.snapshot.collect { snapshot ->
                if (snapshot.status != FolderStatus.READY) return@collect
                val names = snapshot.notes.filter { it.id != id }.map { it.name }
                if (names != otherNames) {
                    otherNames = names
                    refreshDerived()
                }
                val entry = snapshot.notes.firstOrNull { it.id == id }?.entry
                if (entry == null) {
                    if (!externallyDeleted) {
                        externallyDeleted = true
                        updateFlags { it.copy(banner = EditorBanner.DELETED_ON_DISK) }
                    }
                    return@collect
                }
                if (entry.revision in knownRevisions) return@collect
                val dirty = title != baselineName || body.text != baselineText.text
                if (!dirty) {
                    knownRevisions += entry.revision
                    reload()
                } else {
                    knownRevisions += entry.revision
                    updateFlags { it.copy(banner = EditorBanner.CHANGED_ON_DISK) }
                }
            }
        }
    }

    /** Keeps the derived state (title error) in sync when the flags change from outside a title/body edit. */
    private fun refreshDerived() {
        val current = flags.value
        flags.value = current.copy(refresh = current.refresh + 1)
    }

    private fun updateFlags(transform: (Flags) -> Flags) {
        flags.value = transform(flags.value)
    }

    fun onTitleChange(value: String) {
        title = value
        if (flags.value.titleError != null) updateFlags { it.copy(titleError = null) }
        notifySnapshot()
    }

    fun onBodyChange(value: TextFieldValue) {
        body = value
        notifySnapshot()
    }

    fun save() {
        if (!canSaveNow()) return
        persist(overwrite = externallyDeleted)
    }

    fun overwrite() {
        if (flags.value.phase != EditorPhase.READY || flags.value.saving) return
        persist(overwrite = true)
    }

    private fun canSaveNow(): Boolean {
        val f = flags.value
        if (f.phase != EditorPhase.READY || f.saving) return false
        if ((f.titleError ?: computeTitleError(title)) != null) return false
        val dirty = title != baselineName || body.text != baselineText.text
        return f.isNew || dirty || externallyDeleted
    }

    private fun persist(overwrite: Boolean) {
        updateFlags { it.copy(saving = true, saveFailed = false) }
        viewModelScope.launch {
            val text = NoteText(body.text, baselineText.lineEnding, baselineText.hasBom)
            val result = repository.save(
                id = currentId,
                expected = baselineRevision,
                title = title,
                text = text,
                overwrite = overwrite,
            )
            when (result) {
                is SaveResult.Saved -> {
                    knownRevisions += result.entry.revision
                    updateFlags { it.copy(saving = false, finished = true) }
                }

                is SaveResult.Stale -> {
                    val deleted = result.current == null
                    externallyDeleted = deleted
                    updateFlags {
                        it.copy(
                            saving = false,
                            banner = if (deleted) EditorBanner.DELETED_ON_DISK else EditorBanner.STALE_SAVE,
                        )
                    }
                }

                is SaveResult.InvalidName -> {
                    val mapped = when (result.error) {
                        NameError.EMPTY -> TitleError.EMPTY
                        NameError.TOO_LONG -> TitleError.TOO_LONG
                        NameError.FORBIDDEN_CHARACTER -> TitleError.FORBIDDEN_CHARACTER
                        NameError.RESERVED -> TitleError.RESERVED
                    }
                    updateFlags { it.copy(saving = false, titleError = mapped) }
                }

                SaveResult.NameTaken -> updateFlags { it.copy(saving = false, titleError = TitleError.TAKEN) }
                is SaveResult.Failed -> updateFlags { it.copy(saving = false, saveFailed = true) }
            }
        }
    }

    fun reload() {
        val id = currentId ?: return
        // Remember what the user is looking at now: text typed while the read below
        // is in flight must not be silently replaced by the loaded text.
        val titleAtStart = title
        val bodyAtStart = body.text
        viewModelScope.launch {
            when (val result = repository.open(id)) {
                is OpenResult.Opened -> {
                    knownRevisions += result.entry.revision
                    externallyDeleted = false
                    if (title != titleAtStart || body.text != bodyAtStart) {
                        updateFlags { it.copy(banner = EditorBanner.CHANGED_ON_DISK) }
                    } else {
                        applyLoaded(result.entry, result.text)
                        baselineRevision = result.entry.revision
                        updateFlags { it.copy(banner = null) }
                    }
                }

                OpenResult.Missing, OpenResult.NotText, is OpenResult.Failed -> {
                    externallyDeleted = true
                    updateFlags { it.copy(banner = EditorBanner.DELETED_ON_DISK) }
                }
            }
        }
    }

    fun keepMine() {
        updateFlags { it.copy(banner = null) }
    }

    fun delete() {
        val id = currentId ?: return
        viewModelScope.launch {
            when (repository.delete(id)) {
                DeleteResult.Deleted, DeleteResult.Missing -> updateFlags { it.copy(finished = true) }
                is DeleteResult.Failed -> updateFlags { it.copy(deleteFailed = true) }
            }
        }
    }

    fun dismissSaveFailed() {
        updateFlags { it.copy(saveFailed = false) }
    }

    fun dismissDeleteFailed() {
        updateFlags { it.copy(deleteFailed = false) }
    }

    fun openFind() {
        findOpen = true
    }

    fun closeFind() {
        findOpen = false
        findQuery = ""
        findIndex = -1
    }

    fun onFindQueryChange(query: String) {
        findQuery = query
        findIndex = TextSearch.indexAtOrAfter(findMatches, body.selection.min)
    }

    fun findNext() {
        findIndex = TextSearch.next(currentFindIndex, findMatches.size)
    }

    fun findPrevious() {
        findIndex = TextSearch.previous(currentFindIndex, findMatches.size)
    }
}
