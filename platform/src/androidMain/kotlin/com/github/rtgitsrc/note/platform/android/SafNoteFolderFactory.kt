package com.github.rtgitsrc.note.platform.android

import android.content.Context
import com.github.rtgitsrc.note.domain.folder.CreateResult
import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.folder.FolderListing
import com.github.rtgitsrc.note.domain.folder.NoteFolder
import com.github.rtgitsrc.note.domain.folder.NoteFolderFactory
import com.github.rtgitsrc.note.domain.folder.ReadResult
import com.github.rtgitsrc.note.domain.folder.RenameResult
import com.github.rtgitsrc.note.domain.folder.WriteResult
import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import androidx.core.net.toUri

class SafNoteFolderFactory(private val context: Context) : NoteFolderFactory {
    override fun open(handle: String): NoteFolder =
        try {
            SafNoteFolder(context, handle.toUri())
        } catch (_: IllegalArgumentException) {
            AccessLostFolder
        }
}

/** Returned for a handle that is not a valid tree URI: every call reports lost access. */
private object AccessLostFolder : NoteFolder {
    override suspend fun list() = FolderListing.AccessLost
    override suspend fun stat(id: NoteId): NoteEntry? = null
    override suspend fun read(id: NoteId, maxBytes: Long) = ReadResult.Missing
    override suspend fun create(name: String, bytes: ByteArray) = CreateResult.Failed("No access to the folder")
    override suspend fun write(id: NoteId, bytes: ByteArray) = WriteResult.Failed("No access to the folder")
    override suspend fun rename(id: NoteId, newName: String) = RenameResult.Failed("No access to the folder")
    override suspend fun delete(id: NoteId) = DeleteResult.Failed("No access to the folder")
    override fun changes(): Flow<Unit> = emptyFlow()
}
