package com.github.rtgitsrc.note.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object FolderSetupRoute

@Serializable
data object ListRoute

/** [id] = NoteId.value; empty = new note. */
@Serializable
data class EditorRoute(val id: String = "")

@Serializable
data object SettingsRoute
