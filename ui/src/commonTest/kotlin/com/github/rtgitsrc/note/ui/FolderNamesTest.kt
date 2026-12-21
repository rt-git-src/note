package com.github.rtgitsrc.note.ui

import com.github.rtgitsrc.note.ui.format.folderDisplayName
import kotlin.test.Test
import kotlin.test.assertEquals

class FolderNamesTest {
    @Test
    fun cases() {
        assertEquals(
            "Notes",
            folderDisplayName("content://com.android.externalstorage.documents/tree/primary%3ANotes"),
        )
        assertEquals(
            "Notes/Work",
            folderDisplayName("content://com.android.externalstorage.documents/tree/primary%3ANotes%2FWork"),
        )
        assertEquals(
            "primary:",
            folderDisplayName("content://com.android.externalstorage.documents/tree/primary%3A"),
        )
        assertEquals("garbage", folderDisplayName("garbage"))
    }
}
