package com.github.rtgitsrc.note.app.android

import android.database.Cursor
import android.database.MatrixCursor
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import java.io.File

class TestDocumentsProvider : DocumentsProvider() {
    private lateinit var root: File

    override fun onCreate(): Boolean {
        root = File(context!!.cacheDir, "test-docs").apply { deleteRecursively(); mkdirs() }
        return true
    }

    private fun file(id: String) = if (id == "root") root else File(root, id)
    private fun notifyChildren() = context!!.contentResolver.notifyChange(
        DocumentsContract.buildChildDocumentsUri(AUTHORITY, "root"), null,
    )

    override fun queryRoots(projection: Array<out String>?): Cursor =
        MatrixCursor(
            projection ?: arrayOf(
                Root.COLUMN_ROOT_ID,
                Root.COLUMN_DOCUMENT_ID,
                Root.COLUMN_TITLE,
                Root.COLUMN_FLAGS,
                Root.COLUMN_ICON
            )
        ).apply {
            newRow().add(Root.COLUMN_ROOT_ID, "root").add(Root.COLUMN_DOCUMENT_ID, "root")
                .add(Root.COLUMN_TITLE, "Test").add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_CREATE)
                .add(Root.COLUMN_ICON, android.R.drawable.ic_menu_agenda)
        }

    private fun include(cursor: MatrixCursor, id: String) {
        val f = file(id)
        val dir = f.isDirectory
        cursor.newRow()
            .add(Document.COLUMN_DOCUMENT_ID, id)
            .add(Document.COLUMN_DISPLAY_NAME, if (id == "root") "root" else f.name)
            .add(Document.COLUMN_MIME_TYPE, if (dir) Document.MIME_TYPE_DIR else "application/octet-stream")
            .add(Document.COLUMN_LAST_MODIFIED, f.lastModified())
            .add(Document.COLUMN_SIZE, f.length())
            .add(
                Document.COLUMN_FLAGS,
                if (dir) Document.FLAG_DIR_SUPPORTS_CREATE
                else Document.FLAG_SUPPORTS_WRITE or Document.FLAG_SUPPORTS_DELETE or Document.FLAG_SUPPORTS_RENAME,
            )
    }

    private val docProjection = arrayOf(
        Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE,
        Document.COLUMN_LAST_MODIFIED, Document.COLUMN_SIZE, Document.COLUMN_FLAGS,
    )

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor =
        MatrixCursor(projection ?: docProjection).also { include(it, documentId) }

    override fun queryChildDocuments(parentDocumentId: String, projection: Array<out String>?, sortOrder: String?): Cursor =
        MatrixCursor(projection ?: docProjection).also { c ->
            file(parentDocumentId).listFiles()?.forEach { include(c, it.name) }
            c.setNotificationUri(context!!.contentResolver, DocumentsContract.buildChildDocumentsUri(AUTHORITY, parentDocumentId))
        }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor =
        ParcelFileDescriptor.open(file(documentId), ParcelFileDescriptor.parseMode(mode))

    override fun createDocument(parentDocumentId: String, mimeType: String, displayName: String): String {
        File(file(parentDocumentId), displayName).createNewFile()
        notifyChildren()
        return displayName
    }

    override fun deleteDocument(documentId: String) {
        file(documentId).delete(); notifyChildren()
    }

    override fun renameDocument(documentId: String, displayName: String): String? {
        val target = File(root, displayName)
        if (!file(documentId).renameTo(target)) return null
        notifyChildren()
        return displayName
    }

    override fun isChildDocument(parentDocumentId: String, documentId: String): Boolean =
        parentDocumentId == "root" || documentId.startsWith("$parentDocumentId/")

    companion object {
        const val AUTHORITY = "com.github.rtgitsrc.note.test.documents"
    }
}
