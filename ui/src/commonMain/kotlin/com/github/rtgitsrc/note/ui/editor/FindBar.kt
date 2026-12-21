package com.github.rtgitsrc.note.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.glass.components.HSpacer
import com.github.rtgitsrc.glass.icons.GlassIcons
import com.github.rtgitsrc.glass.icons.Icon
import com.github.rtgitsrc.glass.surface.GlassSurface
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.note.ui.resources.Res
import com.github.rtgitsrc.note.ui.resources.find_close
import com.github.rtgitsrc.note.ui.resources.find_counter
import com.github.rtgitsrc.note.ui.resources.find_hint
import com.github.rtgitsrc.note.ui.resources.find_next
import com.github.rtgitsrc.note.ui.resources.find_none
import com.github.rtgitsrc.note.ui.resources.find_previous
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun FindBar(
    query: String,
    matchCount: Int,
    currentIndex: Int,
    onQueryChange: (String) -> Unit,
    onPrevious: () -> Unit,
    onNext: () -> Unit,
    onClose: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focusRequester.requestFocus() } }
    val hasMatches = matchCount > 0
    val previousLabel = stringResource(Res.string.find_previous)
    val nextLabel = stringResource(Res.string.find_next)
    val closeLabel = stringResource(Res.string.find_close)

    GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 19) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp)
                .padding(horizontal = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(GlassIcons.Search, tint = colors.textDim, size = 18.dp)
            HSpacer(8)
            Box(Modifier.weight(1f)) {
                BasicTextField(
                    value = query,
                    onValueChange = onQueryChange,
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    textStyle = TextStyle(color = colors.text, fontSize = 15.sp),
                    cursorBrush = SolidColor(colors.accent),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                    keyboardActions = KeyboardActions(onSearch = { onNext() }),
                    decorationBox = { inner ->
                        if (query.isEmpty()) {
                            Text(
                                text = stringResource(Res.string.find_hint),
                                color = colors.textDim,
                                fontSize = 15.sp,
                            )
                        }
                        inner()
                    },
                )
            }
            val counter = when {
                query.isEmpty() -> ""
                matchCount == 0 -> stringResource(Res.string.find_none)
                else -> stringResource(Res.string.find_counter, currentIndex + 1, matchCount)
            }
            if (counter.isNotEmpty()) {
                Text(text = counter, color = colors.textDim, fontSize = 12.sp)
                HSpacer(4)
            }
            FindActionButton(GlassIcons.ChevronUp, previousLabel, enabled = hasMatches, onClick = onPrevious)
            FindActionButton(GlassIcons.ChevronDown, nextLabel, enabled = hasMatches, onClick = onNext)
            FindActionButton(GlassIcons.Close, closeLabel, enabled = true, onClick = onClose)
        }
    }
}

@Composable
private fun FindActionButton(
    icon: com.github.rtgitsrc.glass.icons.GlassIcon,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    Box(
        modifier = Modifier
            .size(40.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .semantics { contentDescription = label }
            .clickable(enabled = enabled, onClickLabel = label, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, tint = colors.textDim, size = 20.dp)
    }
}
