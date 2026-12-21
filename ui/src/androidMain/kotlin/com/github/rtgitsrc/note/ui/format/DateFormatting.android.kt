package com.github.rtgitsrc.note.ui.format

import java.text.DateFormat
import java.util.Date

actual fun formatNoteDate(lastModified: Long, startOfTodayMillis: Long): String {
    if (lastModified <= 0) return ""
    return if (lastModified >= startOfTodayMillis) {
        DateFormat.getTimeInstance(DateFormat.SHORT).format(Date(lastModified))
    } else {
        DateFormat.getDateInstance(DateFormat.SHORT).format(Date(lastModified))
    }
}
