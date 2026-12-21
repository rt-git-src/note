package com.github.rtgitsrc.note.ui.editor

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation

class FindHighlightTransformation(
    private val matches: List<IntRange>,
    private val current: Int,
    private val others: SpanStyle,
    private val currentStyle: SpanStyle,
) : VisualTransformation {
    override fun filter(text: AnnotatedString): TransformedText {
        if (matches.isEmpty()) return TransformedText(text, OffsetMapping.Identity)
        val annotated = buildAnnotatedString {
            append(text)
            matches.forEachIndexed { i, r ->
                val start = r.first.coerceIn(0, text.length)
                val end = (r.last + 1).coerceIn(start, text.length)
                if (end > start) addStyle(if (i == current) currentStyle else others, start, end)
            }
        }
        return TransformedText(annotated, OffsetMapping.Identity)
    }
}
