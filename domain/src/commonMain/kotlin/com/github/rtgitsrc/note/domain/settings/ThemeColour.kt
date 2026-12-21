package com.github.rtgitsrc.note.domain.settings

enum class ThemeColour(val storageId: String) {
    LAVENDER("lavender"), SKY("sky"), MINT("mint"), PEACH("peach"), ROSE("rose"), SAND("sand");

    companion object {
        fun fromStorageId(id: String?): ThemeColour? = entries.firstOrNull { it.storageId == id }
    }
}
