package com.github.rtgitsrc.note.platform.android

import android.content.Context
import android.database.ContentObserver
import android.database.Cursor
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import com.github.rtgitsrc.note.domain.folder.CreateResult
import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.folder.FolderListing
import com.github.rtgitsrc.note.domain.folder.NoteFolder
import com.github.rtgitsrc.note.domain.folder.ReadResult
import com.github.rtgitsrc.note.domain.folder.RenameResult
import com.github.rtgitsrc.note.domain.folder.WriteResult
import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.FileNotFoundException
import kotlin.coroutines.cancellation.CancellationException

class SafNoteFolder(
    private val context: Context,
    private val treeUri: Uri,
) : NoteFolder {
    private val resolver get() = context.contentResolver
    private val rootDocId: String = DocumentsContract.getTreeDocumentId(treeUri)
    private val rootUri: Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, rootDocId)
    private val childrenUri: Uri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, rootDocId)

    private fun docUri(id: NoteId): Uri = DocumentsContract.buildDocumentUriUsingTree(treeUri, id.value)

    override suspend fun list(): FolderListing = withContext(Dispatchers.IO) {
        try {
            val cursor = resolver.query(childrenUri, PROJECTION, null, null, null)
                ?: return@withContext FolderListing.Failed("The folder provider returned no data")
            cursor.use { c ->
                val entries = ArrayList<NoteEntry>(c.count.coerceAtLeast(0))
                while (c.moveToNext()) rowToEntry(c)?.let(entries::add)
                FolderListing.Ok(entries)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: SecurityException) {
            FolderListing.AccessLost
        } catch (e: IllegalArgumentException) {
            FolderListing.AccessLost
        } catch (e: Exception) {
            FolderListing.Failed(e.message ?: "Could not list the folder")
        }
    }

    override suspend fun stat(id: NoteId): NoteEntry? = withContext(Dispatchers.IO) {
        try {
            resolver.query(docUri(id), PROJECTION, null, null, null)?.use { c ->
                if (c.moveToFirst()) rowToEntry(c) else null
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun read(id: NoteId, maxBytes: Long): ReadResult = withContext(Dispatchers.IO) {
        try {
            val input = resolver.openInputStream(docUri(id))
                ?: return@withContext ReadResult.Failed("Could not open the file")
            val out = ByteArrayOutputStream()
            input.use { stream ->
                val buffer = ByteArray(8192)
                var total = 0L
                while (true) {
                    val n = stream.read(buffer)
                    if (n < 0) break
                    total += n
                    if (total > maxBytes) return@withContext ReadResult.TooLarge
                    out.write(buffer, 0, n)
                }
            }
            val entry = stat(id) ?: return@withContext ReadResult.Missing
            ReadResult.Bytes(out.toByteArray(), entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            ReadResult.Missing
        } catch (e: Exception) {
            ReadResult.Failed(e.message ?: "Could not read the file")
        }
    }

    override suspend fun create(name: String, bytes: ByteArray): CreateResult = withContext(Dispatchers.IO) {
        try {
            when (val listing = list()) {
                is FolderListing.Ok ->
                    if (listing.entries.any { it.name.equals(name, ignoreCase = true) }) {
                        return@withContext CreateResult.NameTaken
                    }

                else -> return@withContext CreateResult.Failed("Could not read the folder")
            }
            val uri = DocumentsContract.createDocument(resolver, rootUri, "application/octet-stream", name)
                ?: return@withContext CreateResult.Failed("Could not create the file")
            val id = NoteId(DocumentsContract.getDocumentId(uri))
            resolver.openOutputStream(uri, "wt")?.use { it.write(bytes) }
                ?: return@withContext CreateResult.Failed("Could not write the file")
            val entry = stat(id)
            if (entry == null || entry.name != name) {
                runCatching { DocumentsContract.deleteDocument(resolver, uri) }
                return@withContext CreateResult.Failed("The folder provider changed the file name")
            }
            CreateResult.Created(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            CreateResult.Failed(e.message ?: "Could not create the file")
        }
    }

    override suspend fun write(id: NoteId, bytes: ByteArray): WriteResult = withContext(Dispatchers.IO) {
        try {
            resolver.openOutputStream(docUri(id), "wt")?.use { it.write(bytes) }
                ?: return@withContext WriteResult.Failed("Could not open the file for writing")
            val entry = stat(id) ?: return@withContext WriteResult.Missing
            WriteResult.Written(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            WriteResult.Missing
        } catch (e: Exception) {
            WriteResult.Failed(e.message ?: "Could not write the file")
        }
    }

    override suspend fun rename(id: NoteId, newName: String): RenameResult = withContext(Dispatchers.IO) {
        try {
            val listing = list() as? FolderListing.Ok
                ?: return@withContext RenameResult.Failed("Could not read the folder")
            if (listing.entries.none { it.id == id }) return@withContext RenameResult.Missing
            if (listing.entries.any { it.id != id && it.name.equals(newName, ignoreCase = true) }) {
                return@withContext RenameResult.NameTaken
            }
            val newUri = DocumentsContract.renameDocument(resolver, docUri(id), newName)
                ?: return@withContext RenameResult.Failed("Could not rename the file")
            val entry = stat(NoteId(DocumentsContract.getDocumentId(newUri)))
                ?: return@withContext RenameResult.Failed("The renamed file could not be found")
            RenameResult.Renamed(entry)
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            RenameResult.Missing
        } catch (e: Exception) {
            RenameResult.Failed(e.message ?: "Could not rename the file")
        }
    }

    override suspend fun delete(id: NoteId): DeleteResult = withContext(Dispatchers.IO) {
        try {
            if (DocumentsContract.deleteDocument(resolver, docUri(id))) {
                DeleteResult.Deleted
            } else if (stat(id) == null) {
                DeleteResult.Missing
            } else {
                DeleteResult.Failed("Could not delete the file")
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: FileNotFoundException) {
            DeleteResult.Missing
        } catch (e: Exception) {
            DeleteResult.Failed(e.message ?: "Could not delete the file")
        }
    }

    override fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }

            override fun onChange(selfChange: Boolean, uri: Uri?) {
                trySend(Unit)
            }
        }
        resolver.registerContentObserver(childrenUri, true, observer)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    private fun rowToEntry(c: Cursor): NoteEntry? {
        val mime = c.getString(2)
        val flags = if (c.isNull(5)) 0 else c.getInt(5)
        if (mime == Document.MIME_TYPE_DIR || flags and Document.FLAG_VIRTUAL_DOCUMENT != 0) return null
        val name = c.getString(1) ?: return null
        return NoteEntry(
            id = NoteId(c.getString(0)),
            name = name,
            lastModified = if (c.isNull(3)) 0L else c.getLong(3),
            size = if (c.isNull(4)) -1L else c.getLong(4),
        )
    }

    private companion object {
        val PROJECTION = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_SIZE,
            Document.COLUMN_FLAGS,
        )
    }
}
