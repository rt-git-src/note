package com.github.rtgitsrc.note.data

import com.github.rtgitsrc.note.domain.events.RefreshBus
import com.github.rtgitsrc.note.domain.folder.CreateResult
import com.github.rtgitsrc.note.domain.folder.FolderListing
import com.github.rtgitsrc.note.domain.folder.NoteFolder
import com.github.rtgitsrc.note.domain.folder.NoteFolderFactory
import com.github.rtgitsrc.note.domain.list.DateFilter
import com.github.rtgitsrc.note.domain.list.SortOrder
import com.github.rtgitsrc.note.domain.model.LineEnding
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.domain.model.NoteText
import com.github.rtgitsrc.note.domain.repository.FolderNoteRepository
import com.github.rtgitsrc.note.domain.repository.NoteSnapshot
import com.github.rtgitsrc.note.domain.repository.OpenResult
import com.github.rtgitsrc.note.domain.repository.SaveResult
import com.github.rtgitsrc.note.domain.settings.ListPreferences
import com.github.rtgitsrc.note.domain.settings.SettingsStore
import com.github.rtgitsrc.note.domain.settings.ThemeColour
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

@OptIn(ExperimentalCoroutinesApi::class)
class LiveUpdateIntegrationTest {

    private class MemorySettingsStore(initialFolder: String?) : SettingsStore {
        private val theme = MutableStateFlow(ThemeColour.LAVENDER)
        private val folder = MutableStateFlow(initialFolder)
        private val list = MutableStateFlow(ListPreferences())
        override val themeColour: Flow<ThemeColour> = theme
        override val notesFolder: Flow<String?> = folder
        override val listPreferences: Flow<ListPreferences> = list
        override suspend fun setThemeColour(colour: ThemeColour) { theme.value = colour }
        override suspend fun setNotesFolder(handle: String?) { folder.value = handle }
        override suspend fun setSortOrder(order: SortOrder) { list.value = list.value.copy(sort = order) }
        override suspend fun setDateFilter(filter: DateFilter) { list.value = list.value.copy(dateFilter = filter) }
    }

    private fun tempDir(): File = Files.createTempDirectory("note-live").toFile()

    private class Harness(
        val dir: File,
        val repo: FolderNoteRepository,
        val snapshots: MutableList<NoteSnapshot>,
    ) {
        val latest: NoteSnapshot get() = snapshots.last()
        fun names(): List<String> = latest.notes.map { it.name }
        fun note(name: String) = latest.notes.first { it.name == name }
    }

    private fun TestScope.harness(): Harness {
        val dir = tempDir()
        val settings = MemorySettingsStore("dir")
        val factory = object : NoteFolderFactory {
            override fun open(handle: String): NoteFolder = JvmDirectoryNoteFolder(dir)
        }
        val repo = FolderNoteRepository(
            settings = settings,
            factory = factory,
            refreshBus = RefreshBus(),
            scope = backgroundScope,
            pollIntervalMillis = 5_000,
        )
        val snapshots = mutableListOf<NoteSnapshot>()
        backgroundScope.launch { repo.snapshot.collect { snapshots += it } }
        return Harness(dir, repo, snapshots)
    }

    private fun TestScope.settle(ms: Long = 1) {
        advanceTimeBy(ms)
        runCurrent()
    }

    @Test
    fun filesAppearOnFirstScanWithPreviewsIncludingHidden() = runTest {
        val h = harness()
        File(h.dir, "a.txt").writeText("alpha")
        File(h.dir, "b").writeText("beta body")
        File(h.dir, ".hidden").writeText("secret")
        runCurrent()
        val final = h.latest
        assertTrue(final.notes.any { it.name == "a.txt" && it.body == "alpha" && it.preview == "alpha" })
        assertTrue(final.notes.any { it.name == "b" && it.body == "beta body" })
        assertTrue(final.notes.any { it.name == ".hidden" && it.body == "secret" })
        assertEquals(3, final.notes.size)
        assertNull(final.indexing)
    }

    @Test
    fun newFileAppearsAfterPoll() = runTest {
        val h = harness()
        File(h.dir, "a.txt").writeText("a")
        runCurrent()
        assertEquals(listOf("a.txt"), h.names())

        File(h.dir, "new.txt").writeText("new")
        advanceTimeBy(4_999)
        runCurrent()
        assertTrue("new.txt" !in h.names(), "should not have polled yet")

        advanceTimeBy(1)
        runCurrent()
        assertTrue("new.txt" in h.names())
    }

    @Test
    fun editedFileUpdatesPreviewOnNextPoll() = runTest {
        val h = harness()
        val f = File(h.dir, "a.txt")
        f.writeText("old")
        runCurrent()
        assertEquals("old", h.note("a.txt").preview)

        val prevModified = f.lastModified()
        f.writeText("new content")
        f.setLastModified(prevModified + 2_000)
        advanceTimeBy(5_000)
        runCurrent()
        assertEquals("new content", h.note("a.txt").preview)
    }

    @Test
    fun deletedAndRenamedFilesUpdate() = runTest {
        val h = harness()
        val a = File(h.dir, "a.txt").apply { writeText("alpha") }
        val b = File(h.dir, "b.txt").apply { writeText("beta") }
        runCurrent()
        assertEquals(setOf("a.txt", "b.txt"), h.names().toSet())

        assertTrue(a.delete())
        settle(5_000)
        assertEquals(setOf("b.txt"), h.names().toSet())

        assertTrue(b.renameTo(File(h.dir, "renamed.txt")))
        settle(5_000)
        assertEquals(setOf("renamed.txt"), h.names().toSet())
    }

    @Test
    fun directoriesLargeFilesAndBinaryFilesAreFiltered() = runTest {
        val h = harness()
        File(h.dir, "dir").mkdir()
        File(File(h.dir, "dir"), "inside.txt").writeText("not listed")
        File(h.dir, "big.txt").writeBytes(ByteArray(3 * 1024 * 1024) { 'x'.code.toByte() })
        File(h.dir, "binary.bin").writeBytes(byteArrayOf(1, 2, 0, 3, 4))
        runCurrent()

        val phase1 = h.snapshots.firstOrNull { it.status == com.github.rtgitsrc.note.domain.repository.FolderStatus.READY && it.indexing != null }
        assertNotNull(phase1)
        assertTrue(phase1.notes.any { it.name == "binary.bin" })
        assertTrue(phase1.notes.none { it.name == "dir" || it.name == "inside.txt" || it.name == "big.txt" })

        val final = h.latest
        assertTrue(final.notes.none { it.name == "binary.bin" }, "binary file should disappear after phase 2")
        assertNull(final.indexing)
    }

    @Test
    fun saveCreatesFileAndDuplicateIsNameTaken() = runTest {
        val h = harness()
        runCurrent()
        val saved = h.repo.save(null, null, "new note", NoteText("hello"))
        assertIs<SaveResult.Saved>(saved)
        val file = File(h.dir, "new note")
        assertTrue(file.isFile)
        assertEquals("hello", file.readText())

        val dup = h.repo.save(null, null, "NEW NOTE", NoteText("other"))
        assertEquals(SaveResult.NameTaken, dup)
        assertEquals("hello", file.readText())
    }

    @Test
    fun crlfAndBomRoundTripOnDisk() = runTest {
        val h = harness()
        val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
        val original = bom + "x\r\ny".toByteArray()
        val file = File(h.dir, "crlf.txt").apply { writeBytes(original) }
        runCurrent()
        val id = NoteId("crlf.txt")
        val opened = h.repo.open(id)
        assertIs<OpenResult.Opened>(opened)
        assertEquals(LineEnding.CRLF, opened.text.lineEnding)
        assertTrue(opened.text.hasBom)
        assertEquals("x\ny", opened.text.text)

        val saved = h.repo.save(
            id = id,
            expected = opened.entry.revision,
            title = "crlf.txt",
            text = opened.text.copy(text = "x\r\nz".replace("\r\n", "\n")),
        )
        assertIs<SaveResult.Saved>(saved)
        val expectedBytes = bom + "x\r\nz".toByteArray()
        assertTrue(expectedBytes.contentEquals(file.readBytes()), "bytes were ${file.readBytes().toList()}")
    }

    @Test
    fun staleDetectionOnRealFiles() = runTest {
        val h = harness()
        val file = File(h.dir, "a.txt")
        file.writeText("v1")
        runCurrent()
        val id = NoteId("a.txt")
        val opened = h.repo.open(id)
        assertIs<OpenResult.Opened>(opened)
        val oldRevision = opened.entry.revision

        val prevModified = file.lastModified()
        file.writeText("external change")
        file.setLastModified(prevModified + 2_000)

        val stale = h.repo.save(id, oldRevision, "a.txt", NoteText("mine"))
        assertIs<SaveResult.Stale>(stale)
        assertEquals("external change", file.readText())

        val saved = h.repo.save(id, oldRevision, "a.txt", NoteText("mine"), overwrite = true)
        assertIs<SaveResult.Saved>(saved)
        assertEquals("mine", file.readText())
    }

    @Test
    fun scaleSmokeTest600Files() = runTest {
        val h = harness()
        repeat(600) { i ->
            File(h.dir, "note-$i.txt").writeText("body $i")
        }
        runCurrent()
        var guard = 0
        while (h.latest.indexing != null && guard++ < 10_000) {
            advanceTimeBy(1)
            runCurrent()
        }
        val final = h.latest
        assertEquals(600, final.notes.size)
        assertNull(final.indexing)
        assertTrue(final.notes.all { it.body != null })
    }

    @Test
    fun removedFolderListsEmpty() = runTest {
        val h = harness()
        File(h.dir, "a.txt").writeText("a")
        runCurrent()
        assertEquals(1, h.latest.notes.size)

        h.dir.deleteRecursively()
        settle(5_000)
        assertTrue(h.latest.notes.isEmpty())
        val listing = JvmDirectoryNoteFolder(h.dir).list()
        assertIs<FolderListing.Ok>(listing)
        assertTrue(listing.entries.isEmpty())
    }
}
