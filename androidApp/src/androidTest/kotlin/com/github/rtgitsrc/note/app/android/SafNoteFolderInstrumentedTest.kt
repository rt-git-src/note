package com.github.rtgitsrc.note.app.android

import android.content.Context
import android.provider.DocumentsContract
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.runner.AndroidJUnit4
import com.github.rtgitsrc.note.domain.folder.CreateResult
import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.folder.FolderListing
import com.github.rtgitsrc.note.domain.folder.ReadResult
import com.github.rtgitsrc.note.domain.folder.RenameResult
import com.github.rtgitsrc.note.domain.folder.WriteResult
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.platform.android.SafNoteFolder
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class SafNoteFolderInstrumentedTest {
    private lateinit var context: Context
    private lateinit var folder: SafNoteFolder

    @Before
    fun setUp() {
        context = InstrumentationRegistry.getInstrumentation().targetContext
        File(context.cacheDir, "test-docs").deleteRecursively()
        val tree = DocumentsContract.buildTreeDocumentUri(TestDocumentsProvider.AUTHORITY, "root")
        folder = SafNoteFolder(context, tree)
    }

    @Test
    fun emptyFolderListsOk() = runBlocking {
        assertEquals(FolderListing.Ok(emptyList()), folder.list())
    }

    @Test
    fun createAndList() = runBlocking {
        val result = folder.create("hello", "hi".toByteArray())
        assertTrue(result is CreateResult.Created)
        val created = result as CreateResult.Created
        assertEquals("hello", created.entry.name)
        assertEquals(2L, created.entry.size)
        val listing = folder.list()
        assertTrue(listing is FolderListing.Ok)
        assertTrue((listing as FolderListing.Ok).entries.any { it.name == "hello" })
    }

    @Test
    fun createSameNameDifferentCaseIsTaken() = runBlocking {
        assertTrue(folder.create("hello", "hi".toByteArray()) is CreateResult.Created)
        assertEquals(CreateResult.NameTaken, folder.create("HELLO", "x".toByteArray()))
    }

    @Test
    fun readAndTooLarge() = runBlocking {
        val created = folder.create("hello", "hi".toByteArray()) as CreateResult.Created
        val read = folder.read(created.entry.id, 10)
        assertTrue(read is ReadResult.Bytes)
        assertEquals("hi", (read as ReadResult.Bytes).data.decodeToString())
        assertEquals(ReadResult.TooLarge, folder.read(created.entry.id, 1))
    }

    @Test
    fun writeTruncates() = runBlocking {
        val created = folder.create("hello", "0123456789".toByteArray()) as CreateResult.Created
        val written = folder.write(created.entry.id, "abc".toByteArray())
        assertTrue(written is WriteResult.Written)
        assertEquals(3L, (written as WriteResult.Written).entry.size)
        val read = folder.read(created.entry.id, 100)
        assertTrue(read is ReadResult.Bytes)
        assertEquals("abc", (read as ReadResult.Bytes).data.decodeToString())
    }

    @Test
    fun renameChangesListing() = runBlocking {
        val created = folder.create("hello", "hi".toByteArray()) as CreateResult.Created
        val renamed = folder.rename(created.entry.id, "world")
        assertTrue(renamed is RenameResult.Renamed)
        assertEquals("world", (renamed as RenameResult.Renamed).entry.name)
        val listing = folder.list() as FolderListing.Ok
        assertEquals(listOf("world"), listing.entries.map { it.name })
    }

    @Test
    fun deleteTwice() = runBlocking {
        val created = folder.create("hello", "hi".toByteArray()) as CreateResult.Created
        assertEquals(DeleteResult.Deleted, folder.delete(created.entry.id))
        assertEquals(DeleteResult.Missing, folder.delete(created.entry.id))
    }

    @Test
    fun changesEmitOnCreate() = runBlocking {
        val signal = async { withTimeout(5_000) { folder.changes().first() } }
        delay(200)
        assertTrue(folder.create("observed", "x".toByteArray()) is CreateResult.Created)
        signal.await()
    }

    @Test
    fun unknownIdReadsMissing() = runBlocking {
        assertEquals(ReadResult.Missing, folder.read(NoteId("nope"), 10))
    }
}
