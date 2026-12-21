package com.github.rtgitsrc.note.domain.names

enum class NameError { EMPTY, TOO_LONG, FORBIDDEN_CHARACTER, RESERVED }

sealed interface NameCheck {
    data class Ok(val name: String) : NameCheck
    data class Invalid(val error: NameError) : NameCheck
}

object NoteNames {
    const val MAX_LENGTH = 100
    private val FORBIDDEN = setOf('/', '\\', ':', '*', '?', '"', '<', '>', '|')

    /** Applies rule D12 except uniqueness. The returned name is trimmed. */
    fun validate(raw: String): NameCheck {
        val name = raw.trim()
        return when {
            name.isEmpty() -> NameCheck.Invalid(NameError.EMPTY)
            name.length > MAX_LENGTH -> NameCheck.Invalid(NameError.TOO_LONG)
            name.any { it in FORBIDDEN || it.code < 0x20 || it.code == 0x7F } ->
                NameCheck.Invalid(NameError.FORBIDDEN_CHARACTER)

            name == "." || name == ".." -> NameCheck.Invalid(NameError.RESERVED)
            else -> NameCheck.Ok(name)
        }
    }

    /** True when [name] equals one of [existingNames] ignoring case. */
    fun isTaken(name: String, existingNames: Collection<String>): Boolean =
        existingNames.any { it.equals(name, ignoreCase = true) }

    /** `Untitled`, `Untitled 2`, `Untitled 3`, … – the first one not taken. */
    fun nextUntitled(existingNames: Collection<String>): String {
        if (!isTaken("Untitled", existingNames)) return "Untitled"
        var n = 2
        while (isTaken("Untitled $n", existingNames)) n++
        return "Untitled $n"
    }
}
