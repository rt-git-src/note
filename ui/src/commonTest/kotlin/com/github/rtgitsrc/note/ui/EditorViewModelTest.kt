package com.github.rtgitsrc.note.ui

import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.model.LineEnding
import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.domain.model.NoteRevision
import com.github.rtgitsrc.note.domain.model.NoteText
import com.github.rtgitsrc.note.domain.names.NameError
import com.github.rtgitsrc.note.domain.repository.FolderStatus
import com.github.rtgitsrc.note.domain.repository.NoteSnapshot
import com.github.rtgitsrc.note.domain.repository.OpenResult
import com.github.rtgitsrc.note.domain.repository.SaveResult
import com.github.rtgitsrc.note.ui.editor.EditorBanner
import com.github.rtgitsrc.note.ui.editor.EditorPhase
import com.github.rtgitsrc.note.ui.editor.EditorViewModel
import com.github.rtgitsrc.note.ui.editor.TitleError
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class EditorViewModelTest {
    @AfterTest
    fun tearDown() = Dispatchers.resetMain()

    private fun entry(name: String, lastModified: Long, size: Long, id: String = "id1") =
        NoteEntry(NoteId(id), name, lastModified, size)

    private fun rev(modified: Long, size: Long) = NoteRevision(modified, size)

    private fun opened(name: String = "a.txt", text: String = "abc", modified: Long = 5, size: Long = 3) =
        OpenResult.Opened(entry(name, modified, size), NoteText(text))

    private fun TestScope.newVm(
        noteId: String = "",
        repo: FakeNoteRepository = FakeNoteRepository(),
    ): EditorViewModel {
        Dispatchers.setMain(StandardTestDispatcher(testScheduler))
        return EditorViewModel(noteId, repo)
    }

    private fun TestScope.idle() = advanceUntilIdle()

    @Test
    fun newNoteDefaultsAndSave() = runTest {
        val repo = FakeNoteRepository().apply {
            existingNames = listOf("Untitled")
            saveResult = SaveResult.Saved(entry("Untitled 2", 1, 0), NoteText(""))
        }
        val vm = newVm(noteId = "", repo = repo)
        idle()
        assertEquals("Untitled 2", vm.title)
        assertEquals(EditorPhase.READY, vm.state.value.phase)
        assertTrue(vm.state.value.isNew)
        assertFalse(vm.state.value.dirty)
        assertTrue(vm.state.value.canSave)

        vm.save()
        idle()
        val call = repo.saves.single()
        assertNull(call.id)
        assertNull(call.expected)
        assertEquals("Untitled 2", call.title)
        assertEquals(NoteText(""), call.text)
        assertTrue(vm.state.value.finished)
    }

    @Test
    fun newNoteFirstUntitled() = runTest {
        val repo = FakeNoteRepository().apply { existingNames = emptyList() }
        val vm = newVm(noteId = "", repo = repo)
        idle()
        assertEquals("Untitled", vm.title)
        assertTrue(vm.state.value.canSave)
    }

    @Test
    fun existingNoteLoadAndDirty() = runTest {
        val repo = FakeNoteRepository().apply { openResult = opened() }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()
        assertEquals("a.txt", vm.title)
        assertEquals("abc", vm.body.text)
        assertFalse(vm.state.value.dirty)
        assertFalse(vm.state.value.canSave)
        assertEquals(EditorPhase.READY, vm.state.value.phase)

        vm.onBodyChange(TextFieldValue("abcd"))
        idle()
        assertTrue(vm.state.value.dirty)
        assertTrue(vm.state.value.canSave)

        vm.onBodyChange(TextFieldValue("abc"))
        idle()
        assertFalse(vm.state.value.dirty)

        vm.onTitleChange("b.txt")
        idle()
        assertTrue(vm.state.value.dirty)
    }

    @Test
    fun titleValidation() = runTest {
        val repo = FakeNoteRepository().apply {
            openResult = opened(name = "a.txt")
            existingNames = listOf("a.txt", "Other")
        }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()

        vm.onTitleChange("")
        idle()
        assertEquals(TitleError.EMPTY, vm.state.value.titleError)
        assertFalse(vm.state.value.canSave)

        vm.onTitleChange("a/b")
        idle()
        assertEquals(TitleError.FORBIDDEN_CHARACTER, vm.state.value.titleError)

        vm.onTitleChange("a".repeat(101))
        idle()
        assertEquals(TitleError.TOO_LONG, vm.state.value.titleError)

        vm.onTitleChange("..")
        idle()
        assertEquals(TitleError.RESERVED, vm.state.value.titleError)

        vm.onTitleChange("other")
        idle()
        assertEquals(TitleError.TAKEN, vm.state.value.titleError)
        assertFalse(vm.state.value.canSave)

        vm.onTitleChange("A.TXT")
        idle()
        assertNull(vm.state.value.titleError)
    }

    @Test
    fun titleErrorRefreshesWhenAnotherNoteAppearsInSnapshot() = runTest {
        val repo = FakeNoteRepository().apply {
            openResult = opened(name = "a.txt")
            existingNames = listOf("a.txt")
        }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()

        vm.onTitleChange("Other")
        idle()
        assertNull(vm.state.value.titleError)

        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(
                note("a.txt", "abc", modified = 5, size = 3, id = "id1"),
                note("Other", "x", modified = 1, size = 1, id = "id2"),
            ),
        )
        runCurrent()
        assertEquals(TitleError.TAKEN, vm.state.value.titleError)
        assertFalse(vm.state.value.canSave)
    }

    @Test
    fun titleErrorRefreshesWhenInitialNamesArriveLate() = runTest {
        val gate = CompletableDeferred<Unit>()
        val repo = FakeNoteRepository().apply {
            openResult = opened(name = "a.txt")
            existingNames = listOf("a.txt", "Other")
            existingNamesGate = gate
        }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()

        vm.onTitleChange("Other")
        idle()
        assertNull(vm.state.value.titleError)

        gate.complete(Unit)
        idle()
        assertEquals(TitleError.TAKEN, vm.state.value.titleError)
        assertFalse(vm.state.value.canSave)
    }

    @Test
    fun reloadToSameTextDoesNotLeaveStaleDirtyState() = runTest {
        val repo = FakeNoteRepository().apply { openResult = opened(text = "old") }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()

        vm.onBodyChange(TextFieldValue("X"))
        idle()
        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(note("a.txt", "X", modified = 7, size = 1, id = "id1")),
        )
        runCurrent()
        assertEquals(EditorBanner.CHANGED_ON_DISK, vm.state.value.banner)

        repo.openResult = OpenResult.Opened(entry("a.txt", 7, 1), NoteText("X"))
        vm.reload()
        idle()
        assertNull(vm.state.value.banner)
        assertFalse(vm.state.value.dirty)

        // The reload assigned the same text the field already held; a later external
        // change must still be treated as a clean note and reload silently.
        repo.openResult = OpenResult.Opened(entry("a.txt", 8, 1), NoteText("Y"))
        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(note("a.txt", "Y", modified = 8, size = 1, id = "id1")),
        )
        runCurrent()
        assertEquals("Y", vm.body.text)
        assertNull(vm.state.value.banner)
        assertFalse(vm.state.value.dirty)
    }

    @Test
    fun saveOutcomes() = runTest {
        val repo = FakeNoteRepository().apply { openResult = opened() }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()
        vm.onBodyChange(TextFieldValue("changed"))
        idle()

        repo.saveResult = SaveResult.Stale(entry("a.txt", 6, 7))
        vm.save()
        idle()
        assertEquals(EditorBanner.STALE_SAVE, vm.state.value.banner)
        assertFalse(vm.state.value.finished)
        assertFalse(vm.state.value.saving)

        repo.saveResult = SaveResult.Saved(entry("a.txt", 8, 8), NoteText("changed"))
        vm.overwrite()
        idle()
        assertTrue(repo.saves.last().overwrite)
        assertTrue(vm.state.value.finished)

        // Separate VM for the remaining outcomes
        val repo2 = FakeNoteRepository().apply { openResult = opened() }
        val vm2 = newVm(noteId = "id1", repo = repo2)
        idle()
        vm2.onBodyChange(TextFieldValue("x"))
        idle()

        repo2.saveResult = SaveResult.Stale(null)
        vm2.save()
        idle()
        assertEquals(EditorBanner.DELETED_ON_DISK, vm2.state.value.banner)

        repo2.saveResult = SaveResult.NameTaken
        vm2.save()
        idle()
        assertEquals(TitleError.TAKEN, vm2.state.value.titleError)
        vm2.onTitleChange("changed2")
        idle()
        assertNull(vm2.state.value.titleError)

        repo2.saveResult = SaveResult.InvalidName(NameError.EMPTY)
        vm2.save()
        idle()
        assertEquals(TitleError.EMPTY, vm2.state.value.titleError)
        vm2.onTitleChange("changed2")
        idle()

        repo2.saveResult = SaveResult.Failed("nope")
        vm2.save()
        idle()
        assertTrue(vm2.state.value.saveFailed)
        vm2.dismissSaveFailed()
        idle()
        assertFalse(vm2.state.value.saveFailed)
    }

    @Test
    fun lineEndingsAndBomPreserved() = runTest {
        val repo = FakeNoteRepository().apply {
            openResult = OpenResult.Opened(entry("a.txt", 5, 4), NoteText("a\nb", LineEnding.CRLF, hasBom = true))
        }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()
        vm.onBodyChange(TextFieldValue("a\nb\nc"))
        idle()
        repo.saveResult = SaveResult.Saved(entry("a.txt", 6, 7), NoteText("a\nb\nc", LineEnding.CRLF, hasBom = true))
        vm.save()
        idle()
        val call = repo.saves.single()
        assertEquals(LineEnding.CRLF, call.text.lineEnding)
        assertTrue(call.text.hasBom)
        assertEquals("a\nb\nc", call.text.text)
    }

    @Test
    fun externalChangeWithoutEditsReloadsSilently() = runTest {
        val repo = FakeNoteRepository().apply { openResult = opened(text = "old") }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()
        repo.openResult = OpenResult.Opened(entry("a.txt", 7, 3), NoteText("new"))
        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(note("a.txt", "new", modified = 7, size = 3, id = "id1")),
        )
        runCurrent()
        assertEquals("new", vm.body.text)
        assertNull(vm.state.value.banner)
        assertFalse(vm.state.value.dirty)
    }

    @Test
    fun externalChangeWithEditsShowsBannerAndKeepMine() = runTest {
        val repo = FakeNoteRepository().apply { openResult = opened(text = "old") }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()
        vm.onBodyChange(TextFieldValue("mine"))
        idle()
        val snapshot = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(note("a.txt", "disk", modified = 7, size = 4, id = "id1")),
        )
        repo.snapshotFlow.value = snapshot
        runCurrent()
        assertEquals(EditorBanner.CHANGED_ON_DISK, vm.state.value.banner)
        assertEquals("mine", vm.body.text)

        vm.keepMine()
        runCurrent()
        assertNull(vm.state.value.banner)
        repo.snapshotFlow.value = snapshot
        runCurrent()
        assertNull(vm.state.value.banner)
    }

    @Test
    fun externalChangeWithEditsReload() = runTest {
        val repo = FakeNoteRepository().apply { openResult = opened(text = "old") }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()
        vm.onBodyChange(TextFieldValue("mine"))
        idle()
        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(note("a.txt", "disk", modified = 7, size = 4, id = "id1")),
        )
        runCurrent()
        assertEquals(EditorBanner.CHANGED_ON_DISK, vm.state.value.banner)
        repo.openResult = OpenResult.Opened(entry("a.txt", 7, 4), NoteText("disk"))
        vm.reload()
        idle()
        assertEquals("disk", vm.body.text)
        assertFalse(vm.state.value.dirty)
        assertNull(vm.state.value.banner)
    }

    @Test
    fun silentReloadDoesNotOverlapAndPreservesTyping() = runTest {
        val repo = FakeNoteRepository().apply { openResult = opened(text = "old") }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()
        val opensBefore = repo.opens.size
        val gate = CompletableDeferred<Unit>()
        repo.openGate = gate
        repo.openResult = OpenResult.Opened(entry("a.txt", 7, 4), NoteText("disk"))

        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(note("a.txt", "disk", modified = 7, size = 4, id = "id1")),
        )
        runCurrent()
        assertEquals(opensBefore + 1, repo.opens.size)

        // A second snapshot for the same revision must not start another read while the first is in flight.
        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(
                note("a.txt", "disk", modified = 7, size = 4, id = "id1"),
                note("b.txt", "b", modified = 1, size = 1, id = "id2"),
            ),
        )
        runCurrent()
        assertEquals(opensBefore + 1, repo.opens.size)

        vm.onBodyChange(TextFieldValue("typing"))
        idle()
        gate.complete(Unit)
        idle()

        assertEquals("typing", vm.body.text)
        assertTrue(vm.state.value.dirty)
        assertEquals(EditorBanner.CHANGED_ON_DISK, vm.state.value.banner)
    }

    @Test
    fun silentReloadAppliesWhenNothingWasTypedDuringRead() = runTest {
        val repo = FakeNoteRepository().apply { openResult = opened(text = "old") }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()
        val gate = CompletableDeferred<Unit>()
        repo.openGate = gate
        repo.openResult = OpenResult.Opened(entry("a.txt", 7, 3), NoteText("new"))

        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(note("a.txt", "new", modified = 7, size = 3, id = "id1")),
        )
        runCurrent()
        gate.complete(Unit)
        idle()

        assertEquals("new", vm.body.text)
        assertNull(vm.state.value.banner)
        assertFalse(vm.state.value.dirty)
    }

    @Test
    fun ownRevisionsIgnored() = runTest {
        val repo = FakeNoteRepository().apply { openResult = opened() }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()
        val openCalls = repo.opens.size
        repo.snapshotFlow.value = NoteSnapshot(
            status = FolderStatus.READY,
            notes = listOf(note("a.txt", "abc", modified = 5, size = 3, id = "id1")),
        )
        runCurrent()
        assertNull(vm.state.value.banner)
        assertEquals(openCalls, repo.opens.size)
    }

    @Test
    fun externalDeleteAndSaveRecreates() = runTest {
        val repo = FakeNoteRepository().apply { openResult = opened() }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()

        repo.snapshotFlow.value = NoteSnapshot(status = FolderStatus.ERROR, notes = emptyList())
        runCurrent()
        assertNull(vm.state.value.banner)

        repo.snapshotFlow.value = NoteSnapshot(status = FolderStatus.LOADING, notes = emptyList())
        runCurrent()
        assertNull(vm.state.value.banner)

        repo.snapshotFlow.value = NoteSnapshot(status = FolderStatus.READY, notes = emptyList())
        runCurrent()
        assertEquals(EditorBanner.DELETED_ON_DISK, vm.state.value.banner)
        assertTrue(vm.state.value.canSave)

        repo.saveResult = SaveResult.Saved(entry("a.txt", 9, 3), NoteText("abc"))
        vm.save()
        idle()
        assertTrue(repo.saves.single().overwrite)
    }

    @Test
    fun openFailures() = runTest {
        val repo = FakeNoteRepository()
        repo.openResult = OpenResult.Missing
        assertEquals(EditorPhase.NOT_FOUND, newVm(noteId = "x", repo = repo).also { idle() }.state.value.phase)

        repo.openResult = OpenResult.NotText
        assertEquals(EditorPhase.NOT_TEXT, newVm(noteId = "x", repo = repo).also { idle() }.state.value.phase)

        repo.openResult = OpenResult.Failed("boom")
        assertEquals(EditorPhase.FAILED, newVm(noteId = "x", repo = repo).also { idle() }.state.value.phase)
    }

    @Test
    fun deleteOutcomes() = runTest {
        val repo = FakeNoteRepository().apply { openResult = opened() }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()

        repo.deleteResult = DeleteResult.Deleted
        vm.delete()
        idle()
        assertTrue(vm.state.value.finished)

        val repo2 = FakeNoteRepository().apply { openResult = opened() }
        val vm2 = newVm(noteId = "id1", repo = repo2)
        idle()
        repo2.deleteResult = DeleteResult.Missing
        vm2.delete()
        idle()
        assertTrue(vm2.state.value.finished)

        val repo3 = FakeNoteRepository().apply { openResult = opened() }
        val vm3 = newVm(noteId = "id1", repo = repo3)
        idle()
        repo3.deleteResult = DeleteResult.Failed("x")
        vm3.delete()
        idle()
        assertTrue(vm3.state.value.deleteFailed)
        vm3.dismissDeleteFailed()
        idle()
        assertFalse(vm3.state.value.deleteFailed)

        val repo4 = FakeNoteRepository().apply { existingNames = emptyList() }
        val vm4 = newVm(noteId = "", repo = repo4)
        idle()
        vm4.delete()
        idle()
        assertTrue(repo4.deleted.isEmpty())
        assertFalse(vm4.state.value.finished)
    }

    // ---- M11 find tests ----

    private fun TestScope.findVm(): Pair<EditorViewModel, FakeNoteRepository> {
        val repo = FakeNoteRepository().apply { openResult = opened(text = "aXa a") }
        val vm = newVm(noteId = "id1", repo = repo)
        idle()
        return vm to repo
    }

    @Test
    fun findMatchesNavigationAndWrap() = runTest {
        val (vm, _) = findVm()
        vm.openFind()
        assertTrue(vm.findOpen)
        vm.onFindQueryChange("a")
        assertEquals(listOf(0..0, 2..2, 4..4), vm.findMatches)
        assertEquals(0, vm.currentFindIndex)

        vm.findNext()
        assertEquals(1, vm.currentFindIndex)
        vm.findNext()
        assertEquals(2, vm.currentFindIndex)
        vm.findNext()
        assertEquals(0, vm.currentFindIndex)
        vm.findPrevious()
        assertEquals(2, vm.currentFindIndex)
    }

    @Test
    fun findCaseInsensitiveAndNoMatches() = runTest {
        val (vm, _) = findVm()
        vm.openFind()
        vm.onFindQueryChange("A")
        assertEquals(listOf(0..0, 2..2, 4..4), vm.findMatches)
        vm.onFindQueryChange("zz")
        assertTrue(vm.findMatches.isEmpty())
        assertEquals(-1, vm.currentFindIndex)
        vm.findNext()
        assertEquals(-1, vm.currentFindIndex)
    }

    @Test
    fun findStartsAtOrAfterCursor() = runTest {
        val (vm, _) = findVm()
        vm.openFind()
        vm.onBodyChange(TextFieldValue("aXa a", TextRange(3)))
        idle()
        vm.onFindQueryChange("a")
        assertEquals(2, vm.currentFindIndex)
    }

    @Test
    fun findUpdatesWhenBodyEditedAndCloseClears() = runTest {
        val (vm, _) = findVm()
        vm.openFind()
        vm.onFindQueryChange("a")
        vm.onBodyChange(TextFieldValue("aXa a a"))
        idle()
        assertEquals(4, vm.findMatches.size)
        vm.closeFind()
        assertFalse(vm.findOpen)
        assertEquals("", vm.findQuery)
        assertTrue(vm.findMatches.isEmpty())
    }
}
