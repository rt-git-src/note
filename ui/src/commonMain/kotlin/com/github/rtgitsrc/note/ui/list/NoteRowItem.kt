package com.github.rtgitsrc.note.ui.list

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.glass.icons.GlassIcons
import com.github.rtgitsrc.glass.icons.Icon
import com.github.rtgitsrc.glass.surface.GlassSurface
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.note.domain.list.NoteRow
import com.github.rtgitsrc.note.ui.format.formatNoteDate
import com.github.rtgitsrc.note.ui.format.highlightedText
import com.github.rtgitsrc.note.ui.resources.Res
import com.github.rtgitsrc.note.ui.resources.delete
import com.github.rtgitsrc.note.ui.resources.no_text
import org.jetbrains.compose.resources.stringResource

@Composable
internal fun NoteRowItem(
    row: NoteRow,
    startOfTodayMillis: Long,
    modifier: Modifier = Modifier,
    onOpen: () -> Unit,
    onDeleteRequest: () -> Unit,
) {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val deleteLabel = stringResource(Res.string.delete)
    val dismissState = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value != SwipeToDismissBoxValue.Settled) {
                onDeleteRequest()
            }
            false
        },
    )
    val colors = LocalGlassColors.current
    SwipeToDismissBox(
        state = dismissState,
        modifier = modifier.semantics {
            customActions = listOf(
                CustomAccessibilityAction(label = deleteLabel) {
                    onDeleteRequest()
                    true
                },
            )
        },
        enableDismissFromStartToEnd = isRtl,
        enableDismissFromEndToStart = !isRtl,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(24.dp))
                    .graphicsLayer {
                        // Layer properties can also be queried before swipe anchors are laid out.
                        alpha = if (size.width > 0f && dismissState.dismissDirection != SwipeToDismissBoxValue.Settled) {
                            val offset = dismissState.requireOffset() * if (isRtl) -1f else 1f
                            (-offset / (size.width * 0.5f)).coerceIn(0f, 1f)
                        } else {
                            0f
                        }
                    }
                    .drawWithCache {
                        val radius = minOf(24.dp.toPx(), size.width / 2f, size.height / 2f)
                        val tilePath = Path()
                        onDrawWithContent {
                            // Cut out the moving glass tile, including its rounded trailing edge.
                            val offset = dismissState.requireOffset() * if (isRtl) -1f else 1f
                            tilePath.reset()
                            tilePath.addRoundRect(
                                RoundRect(
                                    left = offset,
                                    top = 0f,
                                    right = size.width + offset,
                                    bottom = size.height,
                                    cornerRadius = CornerRadius(radius),
                                ),
                            )
                            clipRect(left = (size.width + offset - radius).coerceIn(0f, size.width)) {
                                clipPath(tilePath, clipOp = ClipOp.Difference) {
                                    this@onDrawWithContent.drawContent()
                                }
                            }
                        }
                    }
                    .background(colors.error.copy(alpha = 0.18f)),
                contentAlignment = AbsoluteAlignment.CenterRight,
            ) {
                Icon(
                    GlassIcons.Trash,
                    tint = colors.error,
                    size = 22.dp,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )
            }
        },
    ) {
        NoteRow(row = row, startOfTodayMillis = startOfTodayMillis, onOpen = onOpen)
    }
}

@Composable
private fun NoteRow(
    row: NoteRow,
    startOfTodayMillis: Long,
    onOpen: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val note = row.note
    val match = row.match
    val highlightStyle = SpanStyle(
        background = colors.accentSoft,
        color = colors.accent,
        fontWeight = FontWeight.SemiBold,
    )

    GlassSurface(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = 24,
        onClick = onOpen,
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 16.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = highlightedText(note.name, match?.titleHighlights.orEmpty(), highlightStyle),
                    color = colors.text,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(Modifier.height(3.dp))
                val second = match?.snippet?.let { highlightedText(it.text, it.highlights, highlightStyle) }
                    ?: AnnotatedString(note.preview.ifEmpty { if (note.body == null) "" else stringResource(Res.string.no_text) })
                Text(
                    text = second,
                    color = colors.textDim,
                    fontSize = 12.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = formatNoteDate(note.entry.lastModified, startOfTodayMillis),
                color = colors.textDim,
                fontSize = 12.sp,
            )
        }
    }
}
