package com.github.rtgitsrc.note.data

import com.github.rtgitsrc.note.domain.folder.CreateResult
import com.github.rtgitsrc.note.domain.folder.DeleteResult
import com.github.rtgitsrc.note.domain.folder.FolderListing
import com.github.rtgitsrc.note.domain.folder.NoteFolder
import com.github.rtgitsrc.note.domain.folder.ReadResult
import com.github.rtgitsrc.note.domain.folder.RenameResult
import com.github.rtgitsrc.note.domain.folder.WriteResult
import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import java.io.File

class JvmDirectoryNoteFolder(private val dir: File) : NoteFolder {
    private fun entry(f: File) = NoteEntry(NoteId(f.name), f.name, f.lastModified(), f.length())
    override suspend fun list(): FolderListing =
        FolderListing.Ok(dir.listFiles { f -> f.isFile }.orEmpty().map(::entry))   // sub-directories ignored (D2)

    override suspend fun stat(id: NoteId): NoteEntry? = File(dir, id.value).takeIf { it.isFile }?.let(::entry)
    override suspend fun read(id: NoteId, maxBytes: Long): ReadResult {
        val f = File(dir, id.value)
        if (!f.isFile) return ReadResult.Missing
        if (f.length() > maxBytes) return ReadResult.TooLarge
        return ReadResult.Bytes(f.readBytes(), entry(f))
    }

    override suspend fun create(name: String, bytes: ByteArray): CreateResult {
        if (dir.listFiles().orEmpty().any { it.name.equals(name, ignoreCase = true) }) return CreateResult.NameTaken
        val f = File(dir, name); f.writeBytes(bytes); return CreateResult.Created(entry(f))
    }

    override suspend fun write(id: NoteId, bytes: ByteArray): WriteResult {
        val f = File(dir, id.value); if (!f.isFile) return WriteResult.Missing
        f.writeBytes(bytes); return WriteResult.Written(entry(f))
    }

    override suspend fun rename(id: NoteId, newName: String): RenameResult {
        val f = File(dir, id.value); if (!f.isFile) return RenameResult.Missing
        if (dir.listFiles().orEmpty().any { it != f && it.name.equals(newName, ignoreCase = true) }) return RenameResult.NameTaken
        val target = File(dir, newName); f.renameTo(target); return RenameResult.Renamed(entry(target))
    }

    override suspend fun delete(id: NoteId): DeleteResult {
        val f = File(dir, id.value)
        return if (!f.isFile) DeleteResult.Missing else if (f.delete()) DeleteResult.Deleted else DeleteResult.Failed("delete failed")
    }

    override fun changes(): Flow<Unit> = emptyFlow()    // polling only
}
