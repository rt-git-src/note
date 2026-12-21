package com.github.rtgitsrc.note.ui.format

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString

fun highlightedText(text: String, ranges: List<IntRange>, highlight: SpanStyle): AnnotatedString =
    buildAnnotatedString {
        append(text)
        ranges.forEach { r ->
            val start = r.first.coerceIn(0, text.length)
            val end = (r.last + 1).coerceIn(start, text.length)
            if (end > start) addStyle(highlight, start, end)
        }
    }
