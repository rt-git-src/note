package com.github.rtgitsrc.note.domain.folder

import com.github.rtgitsrc.note.domain.model.NoteEntry
import com.github.rtgitsrc.note.domain.model.NoteId
import kotlinx.coroutines.flow.Flow

sealed interface FolderListing {
    data class Ok(val entries: List<NoteEntry>) : FolderListing
    data object AccessLost : FolderListing          // permission revoked / folder deleted
    data class Failed(val message: String) : FolderListing
}

sealed interface ReadResult {
    data class Bytes(val data: ByteArray, val entry: NoteEntry) : ReadResult {
        override fun equals(other: Any?): Boolean {
            if (this === other) return true
            if (javaClass != other?.javaClass) return false
            other as Bytes
            if (!data.contentEquals(other.data)) return false
            if (entry != other.entry) return false
            return true
        }

        override fun hashCode(): Int {
            var result = data.contentHashCode()
            result = 31 * result + entry.hashCode()
            return result
        }
    }

    data object TooLarge : ReadResult
    data object Missing : ReadResult
    data class Failed(val message: String) : ReadResult
}

sealed interface WriteResult {
    data class Written(val entry: NoteEntry) : WriteResult
    data object Missing : WriteResult
    data class Failed(val message: String) : WriteResult
}

sealed interface CreateResult {
    data class Created(val entry: NoteEntry) : CreateResult
    data object NameTaken : CreateResult
    data class Failed(val message: String) : CreateResult
}

sealed interface RenameResult {
    data class Renamed(val entry: NoteEntry) : RenameResult
    data object NameTaken : RenameResult
    data object Missing : RenameResult
    data class Failed(val message: String) : RenameResult
}

sealed interface DeleteResult {
    data object Deleted : DeleteResult
    data object Missing : DeleteResult
    data class Failed(val message: String) : DeleteResult
}

interface NoteFolder {
    /** Phase 1: direct child **files** only (no directories, no virtual documents), one provider query. */
    suspend fun list(): FolderListing
    suspend fun stat(id: NoteId): NoteEntry?

    /** Reads at most [maxBytes]; larger files give [ReadResult.TooLarge]. */
    suspend fun read(id: NoteId, maxBytes: Long): ReadResult

    /** Fails with [CreateResult.NameTaken] when a file with this name exists (ignoring case). Never silently renames. */
    suspend fun create(name: String, bytes: ByteArray): CreateResult

    /** Replaces the whole content (truncate + write). */
    suspend fun write(id: NoteId, bytes: ByteArray): WriteResult
    suspend fun rename(id: NoteId, newName: String): RenameResult
    suspend fun delete(id: NoteId): DeleteResult

    /** Cold flow; collecting registers the provider's change observer. Emits Unit on any reported change. */
    fun changes(): Flow<Unit>
}

fun interface NoteFolderFactory {
    /** [handle] is the opaque folder handle saved in settings (the SAF tree URI as a string). */
    fun open(handle: String): NoteFolder
}
