package com.github.rtgitsrc.note.ui.platform

import androidx.compose.runtime.Composable

/** Opens the system folder picker. The result is the opaque folder handle (SAF tree URI string) or null if cancelled/failed. */
@Composable
expect fun rememberFolderPicker(onResult: (String?) -> Unit): () -> Unit

interface AppInfo {
    val version: String
}
