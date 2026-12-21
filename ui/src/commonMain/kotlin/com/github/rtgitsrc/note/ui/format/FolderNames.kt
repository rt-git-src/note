package com.github.rtgitsrc.note.ui.format

/** Readable name of a SAF tree URI string, e.g. "content://com.android.externalstorage.documents/tree/primary%3ANotes%2FWork" -> "Notes/Work". */
fun folderDisplayName(handle: String): String {
    val last = handle.substringAfterLast("/tree/", handle)
    val decoded = last.replace("%2F", "/", ignoreCase = true).replace("%3A", ":", ignoreCase = true)
    return decoded.substringAfter(':', decoded).ifEmpty { decoded }
}
