package com.github.rtgitsrc.note.domain

import com.github.rtgitsrc.note.domain.events.RefreshBus
import com.github.rtgitsrc.note.domain.folder.CreateResult
import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.folder.FolderListing
import com.github.rtgitsrc.note.domain.model.LineEnding
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.domain.model.NoteRevision
import com.github.rtgitsrc.note.domain.model.NoteText
import com.github.rtgitsrc.note.domain.names.NameError
import com.github.rtgitsrc.note.domain.repository.FolderNoteRepository
import com.github.rtgitsrc.note.domain.repository.FolderStatus
import com.github.rtgitsrc.note.domain.repository.IndexProgress
import com.github.rtgitsrc.note.domain.repository.NoteSnapshot
import com.github.rtgitsrc.note.domain.repository.OpenResult
import com.github.rtgitsrc.note.domain.repository.SaveResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class FolderNoteRepositoryTest {

    private class Harness(
        val folder: FakeNoteFolder,
        val settings: FakeSettingsStore,
        val factory: FakeNoteFolderFactory,
        val refreshBus: RefreshBus,
        val repo: FolderNoteRepository,
        val snapshots: MutableList<NoteSnapshot>,
    ) {
        val latest: NoteSnapshot get() = snapshots.last()
        fun names(snapshot: NoteSnapshot = latest) = snapshot.notes.map { it.name }
    }

    private fun TestScope.harness(
        folder: FakeNoteFolder = FakeNoteFolder(),
        settings: FakeSettingsStore = FakeSettingsStore(),
        factory: FakeNoteFolderFactory = FakeNoteFolderFactory(folder),
        progressChunk: Int = 50,
    ): Harness {
        val bus = RefreshBus()
        val repo = FolderNoteRepository(
            settings = settings,
            factory = factory,
            refreshBus = bus,
            scope = backgroundScope,
            progressChunk = progressChunk,
        )
        val snapshots = mutableListOf<NoteSnapshot>()
        backgroundScope.launch { repo.snapshot.collect { snapshots += it } }
        return Harness(folder, settings, factory, bus, repo, snapshots)
    }

    private fun TestScope.settle(ms: Long = 1) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun initialLoad() = runTest {
        val h = harness()
        h.folder.externalWrite("a", "alpha")
        h.folder.externalWrite("b", "beta")
        h.settings.setNotesFolder("tree://fake")
        runCurrent()

        val values = h.snapshots.toList()
        assertTrue(values.any { it.status == FolderStatus.LOADING }, "missing LOADING: $values")
        val phase1 = values.firstOrNull { it.status == FolderStatus.READY && it.notes.all { n -> n.body == null } && it.notes.size == 2 }
        assertNotNull(phase1, "missing phase-1 snapshot: $values")
        assertEquals(IndexProgress(0, 2), phase1.indexing)
        val final = h.latest
        assertEquals(FolderStatus.READY, final.status)
        assertEquals(setOf("a", "b"), h.names().toSet())
        assertEquals("alpha", final.notes.first { it.name == "a" }.preview)
        assertEquals("beta", final.notes.first { it.name == "b" }.preview)
        assertNull(final.indexing)
    }

    @Test
    fun notTextIsDropped() = runTest {
        val h = harness()
        val nul = "abc".encodeToByteArray() + byteArrayOf(0) + "def".encodeToByteArray()
        val invalid = byteArrayOf(0xC3.toByte(), 0x28)
        h.folder.externalWrite("nul", nul)
        h.folder.externalWrite("invalid", invalid)
        h.folder.externalWrite("huge", ByteArray(2 * 1024 * 1024 + 1))
        h.folder.externalWrite(".hidden", "secret")
        runCurrent()

        val phase1 = h.snapshots.firstOrNull { it.status == FolderStatus.READY && it.indexing != null }
        assertNotNull(phase1)
        assertEquals(setOf("nul", "invalid", ".hidden"), phase1.notes.map { it.name }.toSet())
        assertTrue(h.snapshots.none { s -> s.notes.any { it.name == "huge" } }, "oversized file must never be listed")
        val final = h.latest
        assertEquals(listOf(".hidden"), h.names(final))
        assertEquals("secret", final.notes.single().preview)
    }

    @Test
    fun cacheSkipsUnchangedFiles() = runTest {
        val h = harness()
        h.folder.externalWrite("a", "alpha")
        runCurrent()
        val readsAfterFirst = h.folder.readCount
        val listsAfterFirst = h.folder.listCount
        assertEquals(1, readsAfterFirst)

        repeat(3) {
            h.refreshBus.ping()
            runCurrent()
        }
        assertEquals(readsAfterFirst, h.folder.readCount)
        assertTrue(h.folder.listCount > listsAfterFirst)
        assertEquals("alpha", h.latest.notes.single().preview)

        h.folder.externalWrite("a", "new")
        settle(300)
        assertEquals(readsAfterFirst + 1, h.folder.readCount)
        assertEquals("new", h.latest.notes.single().preview)
    }

    @Test
    fun observerEmitsDebounced() = runTest {
        val h = harness()
        runCurrent()
        settle(1_000)
        val baseLists = h.folder.listCount
        h.folder.externalWrite("c", "x")
        settle(300)
        assertTrue("c" in h.names(), "observer scan did not run: ${h.latest}")

        val beforeBurst = h.folder.listCount
        repeat(5) { i ->
            h.folder.externalWrite("burst$i", "x$i")
            settle(20)
        }
        settle(400)
        assertEquals(beforeBurst + 1, h.folder.listCount, "burst should be debounced to one scan")
        assertTrue(h.folder.listCount > baseLists)
        assertTrue("burst4" in h.names())
    }

    @Test
    fun pollingOnly() = runTest {
        val h = harness()
        runCurrent()
        h.folder.emitChanges = false
        h.folder.externalWrite("d", "x")
        advanceTimeBy(4_999)
        runCurrent()
        assertTrue("d" !in h.names(), "poll ran too early")
        advanceTimeBy(1)
        runCurrent()
        assertTrue("d" in h.names(), "poll did not run at 5s")
    }

    @Test
    fun pollingStopsWithoutCollectors() = runTest {
        val folder = FakeNoteFolder()
        val bus = RefreshBus()
        val repo = FolderNoteRepository(
            settings = FakeSettingsStore(),
            factory = FakeNoteFolderFactory(folder),
            refreshBus = bus,
            scope = backgroundScope,
        )
        val job: Job = backgroundScope.launch { repo.snapshot.collect {} }
        runCurrent()
        job.cancel()
        advanceTimeBy(10_000)
        runCurrent()
        val count = folder.listCount
        advanceTimeBy(50_000)
        runCurrent()
        assertEquals(count, folder.listCount, "polling kept running after collectors stopped")
    }

    @Test
    fun externalRenameAndDelete() = runTest {
        val h = harness()
        h.folder.externalWrite("a", "alpha")
        h.folder.externalWrite("b", "beta")
        runCurrent()
        h.folder.externalRename("a", "a2")
        settle(300)
        assertEquals(setOf("a2", "b"), h.names().toSet())
        h.folder.externalDelete("b")
        settle(300)
        assertEquals(setOf("a2"), h.names().toSet())
    }

    @Test
    fun progressReportsChunks() = runTest {
        val h = harness(progressChunk = 50)
        repeat(120) { i -> h.folder.externalWrite("n$i", "body $i") }
        runCurrent()
        val indexing = h.snapshots.mapNotNull { it.indexing }.distinct()
        assertEquals(listOf(IndexProgress(0, 120), IndexProgress(50, 120), IndexProgress(100, 120)), indexing)
        assertNull(h.latest.indexing)
        assertEquals(120, h.latest.notes.size)
    }

    @Test
    fun failureStatusesAndRecovery() = runTest {
        val h = harness()
        h.folder.externalWrite("a", "alpha")
        runCurrent()
        assertEquals(FolderStatus.READY, h.latest.status)

        h.folder.listOverride = FolderListing.Failed("x")
        h.refreshBus.ping()
        runCurrent()
        assertEquals(FolderStatus.ERROR, h.latest.status)
        assertEquals("x", h.latest.errorMessage)
        assertEquals(listOf("a"), h.names())

        h.folder.listOverride = null
        h.refreshBus.ping()
        runCurrent()
        assertEquals(FolderStatus.READY, h.latest.status)
        assertNull(h.latest.errorMessage)
        assertEquals(listOf("a"), h.names())

        h.folder.listOverride = FolderListing.AccessLost
        h.refreshBus.ping()
        runCurrent()
        assertEquals(FolderStatus.ACCESS_LOST, h.latest.status)
        assertTrue(h.latest.notes.isEmpty())
    }

    @Test
    fun folderSwitching() = runTest {
        val folderA = FakeNoteFolder().apply { externalWrite("fromA", "a") }
        val folderB = FakeNoteFolder().apply { externalWrite("fromB", "b") }
        val settings = FakeSettingsStore("tree://a")
        val factory = FakeNoteFolderFactory(folderA)
        factory.folders["tree://b"] = folderB
        val h = harness(folder = folderA, settings = settings, factory = factory)
        runCurrent()
        assertEquals(listOf("fromA"), h.names())

        settings.setNotesFolder(null)
        runCurrent()
        assertEquals(FolderStatus.NO_FOLDER, h.latest.status)
        assertTrue(h.latest.notes.isEmpty())

        settings.setNotesFolder("tree://b")
        runCurrent()
        assertEquals(FolderStatus.READY, h.latest.status)
        assertEquals(listOf("fromB"), h.names())
        assertEquals(listOf("tree://a", "tree://b"), factory.opened)
    }

    @Test
    fun repickAfterAccessLostGoesLoadingThenReady() = runTest {
        val h = harness()
        h.folder.externalWrite("a", "alpha")
        runCurrent()
        h.folder.listOverride = FolderListing.AccessLost
        h.refreshBus.ping()
        runCurrent()
        assertEquals(FolderStatus.ACCESS_LOST, h.latest.status)

        val other = FakeNoteFolder().apply { externalWrite("other", "o") }
        h.factory.folders["tree://other"] = other
        h.folder.listOverride = null
        val mark = h.snapshots.size
        h.settings.setNotesFolder("tree://other")
        runCurrent()
        val after = h.snapshots.drop(mark)
        assertTrue(after.any { it.status == FolderStatus.LOADING }, "expected LOADING after re-pick: $after")
        assertEquals(FolderStatus.READY, h.latest.status)
        assertEquals(listOf("other"), h.names())
        assertTrue(after.indexOfFirst { it.status == FolderStatus.LOADING } < after.indexOfFirst { it.status == FolderStatus.READY })
    }

    @Test
    fun openCases() = runTest {
        val h = harness()
        val id = h.folder.externalWrite("a", "a\r\nb")
        h.folder.externalWrite("bom", byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "hi".encodeToByteArray())
        h.folder.externalWrite("bin", byteArrayOf(0x00, 0x01))
        runCurrent()

        val listing = (h.folder.list() as FolderListing.Ok).entries
        fun idOf(name: String) = listing.first { it.name == name }.id

        val opened = h.repo.open(id)
        assertIs<OpenResult.Opened>(opened)
        assertEquals("a\nb", opened.text.text)
        assertEquals(LineEnding.CRLF, opened.text.lineEnding)
        val bomOpened = h.repo.open(idOf("bom"))
        assertIs<OpenResult.Opened>(bomOpened)
        assertEquals("hi", bomOpened.text.text)
        assertTrue(bomOpened.text.hasBom)

        assertEquals(OpenResult.NotText, h.repo.open(idOf("bin")))
        assertEquals(OpenResult.Missing, h.repo.open(NoteId("nope")))
    }

    @Test
    fun saveNew() = runTest {
        val h = harness()
        h.folder.externalWrite("abc", "existing")
        runCurrent()

        val saved = h.repo.save(null, null, " x ", NoteText("hello"))
        assertIs<SaveResult.Saved>(saved)
        assertEquals("x", saved.entry.name)
        assertContentEquals("hello".encodeToByteArray(), h.folder.bytesOf("x"))
        assertEquals(saved.entry.revision, h.folder.stat(saved.entry.id)?.revision)

        assertEquals(SaveResult.InvalidName(NameError.FORBIDDEN_CHARACTER), h.repo.save(null, null, "a/b", NoteText("")))
        assertEquals(SaveResult.NameTaken, h.repo.save(null, null, "ABC", NoteText("")))
    }

    @Test
    fun saveExisting() = runTest {
        val h = harness()
        val id = h.folder.externalWrite("a", "original")
        runCurrent()
        val current = h.folder.stat(id)!!

        val saved = h.repo.save(id, current.revision, "a", NoteText("updated"))
        assertIs<SaveResult.Saved>(saved)
        assertTrue(saved.entry.revision != current.revision)
        assertContentEquals("updated".encodeToByteArray(), h.folder.bytesOf("a"))

        // Stale detection
        assertEquals(SaveResult.Stale(saved.entry), h.repo.save(id, current.revision, "a", NoteText("stale")))
        val forced = h.repo.save(id, current.revision, "a", NoteText("forced"), overwrite = true)
        assertIs<SaveResult.Saved>(forced)
        assertContentEquals("forced".encodeToByteArray(), h.folder.bytesOf("a"))

        // Rename + content change in one save
        val renamed = h.repo.save(id, forced.entry.revision, "renamed", NoteText("renamed body"))
        assertIs<SaveResult.Saved>(renamed)
        assertEquals("renamed", renamed.entry.name)
        assertContentEquals("renamed body".encodeToByteArray(), h.folder.bytesOf("renamed"))
        assertTrue(h.folder.names().none { it == "a" })

        // Rename onto existing name: NameTaken, nothing written
        h.folder.externalWrite("other", "other body")
        val revisionBefore = h.folder.stat(id)!!.revision
        val bytesBefore = h.folder.bytesOf("renamed")!!.copyOf()
        assertEquals(SaveResult.NameTaken, h.repo.save(id, revisionBefore, "OTHER", NoteText("should not write")))
        assertEquals(revisionBefore, h.folder.stat(id)!!.revision)
        assertContentEquals(bytesBefore, h.folder.bytesOf("renamed"))

        // Case-only rename
        val caseRenamed = h.repo.save(id, revisionBefore, "RENAMED", NoteText("renamed body"))
        assertIs<SaveResult.Saved>(caseRenamed)
        assertEquals("RENAMED", caseRenamed.entry.name)

        // Deleted externally
        h.folder.externalDelete("RENAMED")
        assertEquals(SaveResult.Stale(null), h.repo.save(id, caseRenamed.entry.revision, "RENAMED", NoteText("x")))
        val recreated = h.repo.save(id, caseRenamed.entry.revision, "RENAMED", NoteText("recreated"), overwrite = true)
        assertIs<SaveResult.Saved>(recreated)
        assertContentEquals("recreated".encodeToByteArray(), h.folder.bytesOf("RENAMED"))
    }

    @Test
    fun crlfAndBomPreservedOnSave() = runTest {
        val h = harness()
        val bytes = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "x\r\ny".encodeToByteArray()
        val id = h.folder.externalWrite("crlf", bytes)
        runCurrent()
        val opened = h.repo.open(id)
        assertIs<OpenResult.Opened>(opened)
        assertTrue(opened.text.hasBom)
        assertEquals(LineEnding.CRLF, opened.text.lineEnding)
        val saved = h.repo.save(id, opened.entry.revision, "crlf", opened.text.copy(text = "x\nz"))
        assertIs<SaveResult.Saved>(saved)
        assertContentEquals(
            byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte()) + "x\r\nz".encodeToByteArray(),
            h.folder.bytesOf("crlf"),
        )
    }

    @Test
    fun deleteAndSnapshotUpdate() = runTest {
        val h = harness()
        val id = h.folder.externalWrite("a", "alpha")
        runCurrent()
        assertEquals(DeleteResult.Deleted, h.repo.delete(id))
        assertEquals(DeleteResult.Missing, h.repo.delete(id))
        runCurrent()
        assertTrue(h.names().isEmpty())
    }
}
