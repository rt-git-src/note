package com.github.rtgitsrc.note.ui.editor

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.backhandler.BackHandler
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.glass.components.ErrorText
import com.github.rtgitsrc.glass.components.GlassField
import com.github.rtgitsrc.glass.components.GlassPillButton
import com.github.rtgitsrc.glass.components.IconGlassButton
import com.github.rtgitsrc.glass.components.SectionLabel
import com.github.rtgitsrc.glass.components.VSpacer
import com.github.rtgitsrc.glass.components.WarnText
import com.github.rtgitsrc.glass.icons.GlassIcons
import com.github.rtgitsrc.glass.surface.GlassSurface
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.note.ui.components.ConfirmDialog
import com.github.rtgitsrc.note.ui.components.MessageDialog
import com.github.rtgitsrc.note.ui.resources.Res
import com.github.rtgitsrc.note.ui.resources.back
import com.github.rtgitsrc.note.ui.resources.banner_changed_dirty
import com.github.rtgitsrc.note.ui.resources.banner_deleted
import com.github.rtgitsrc.note.ui.resources.banner_keep_mine
import com.github.rtgitsrc.note.ui.resources.banner_overwrite
import com.github.rtgitsrc.note.ui.resources.banner_reload
import com.github.rtgitsrc.note.ui.resources.banner_stale_save
import com.github.rtgitsrc.note.ui.resources.body_hint
import com.github.rtgitsrc.note.ui.resources.cancel
import com.github.rtgitsrc.note.ui.resources.confirm_delete
import com.github.rtgitsrc.note.ui.resources.delete
import com.github.rtgitsrc.note.ui.resources.delete_failed
import com.github.rtgitsrc.note.ui.resources.delete_note_message
import com.github.rtgitsrc.note.ui.resources.delete_note_title
import com.github.rtgitsrc.note.ui.resources.discard
import com.github.rtgitsrc.note.ui.resources.discard_message
import com.github.rtgitsrc.note.ui.resources.discard_title
import com.github.rtgitsrc.note.ui.resources.editor_edit_title
import com.github.rtgitsrc.note.ui.resources.editor_new_title
import com.github.rtgitsrc.note.ui.resources.find_in_note
import com.github.rtgitsrc.note.ui.resources.keep_editing
import com.github.rtgitsrc.note.ui.resources.name_error_empty
import com.github.rtgitsrc.note.ui.resources.name_error_forbidden
import com.github.rtgitsrc.note.ui.resources.name_error_reserved
import com.github.rtgitsrc.note.ui.resources.name_error_taken
import com.github.rtgitsrc.note.ui.resources.name_error_too_long
import com.github.rtgitsrc.note.ui.resources.not_text
import com.github.rtgitsrc.note.ui.resources.note_label
import com.github.rtgitsrc.note.ui.resources.note_not_found
import com.github.rtgitsrc.note.ui.resources.open_failed
import com.github.rtgitsrc.note.ui.resources.save
import com.github.rtgitsrc.note.ui.resources.save_failed
import com.github.rtgitsrc.note.ui.resources.title_hint
import com.github.rtgitsrc.note.ui.resources.title_label
import org.jetbrains.compose.resources.stringResource

@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun EditorScreen(
    state: EditorUiState,
    title: String,
    body: TextFieldValue,
    onTitleChange: (String) -> Unit,
    onBodyChange: (TextFieldValue) -> Unit,
    onBack: () -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onOverwrite: () -> Unit,
    onReload: () -> Unit,
    onKeepMine: () -> Unit,
    onDismissSaveFailed: () -> Unit,
    onDismissDeleteFailed: () -> Unit,
    findOpen: Boolean = false,
    findQuery: String = "",
    findMatchCount: Int = 0,
    currentFindIndex: Int = -1,
    onOpenFind: () -> Unit = {},
    onCloseFind: () -> Unit = {},
    onFindQueryChange: (String) -> Unit = {},
    onFindNext: () -> Unit = {},
    onFindPrevious: () -> Unit = {},
    findMatches: List<IntRange> = emptyList(),
) {
    val colors = LocalGlassColors.current
    var showDiscard by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }
    val bodyFocus = remember { FocusRequester() }
    val scroll = rememberScrollState()
    var layoutResult by remember { mutableStateOf<TextLayoutResult?>(null) }

    when (state.phase) {
        EditorPhase.LOADING -> Box(Modifier.fillMaxSize())
        EditorPhase.NOT_FOUND, EditorPhase.NOT_TEXT, EditorPhase.FAILED -> {
            val message = when (state.phase) {
                EditorPhase.NOT_FOUND -> stringResource(Res.string.note_not_found)
                EditorPhase.NOT_TEXT -> stringResource(Res.string.not_text)
                else -> stringResource(Res.string.open_failed)
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(text = message, color = colors.text, fontSize = 16.sp)
                    VSpacer(16)
                    GlassPillButton(text = stringResource(Res.string.back), onClick = onBack)
                }
            }
        }

        EditorPhase.READY -> {
            val requestClose: () -> Unit = {
                if (state.dirty) showDiscard = true else onBack()
            }
            BackHandler(onBack = requestClose)
            BackHandler(enabled = findOpen) { onCloseFind() }

            Box(
                Modifier
                    .fillMaxSize()
                    .imePadding(),
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(Res.string.cancel),
                            color = colors.accent,
                            fontSize = 14.sp,
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(onClick = requestClose)
                                .padding(8.dp),
                        )
                        Text(
                            text = stringResource(
                                if (state.isNew) Res.string.editor_new_title else Res.string.editor_edit_title,
                            ),
                            color = colors.text,
                            fontSize = 18.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(Res.string.save),
                            color = colors.accent,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier
                                .alpha(if (state.canSave) 1f else 0.4f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable(enabled = state.canSave, onClick = onSave)
                                .padding(8.dp),
                        )
                    }

                    Row(
                        Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconGlassButton(
                            icon = GlassIcons.Search,
                            contentDescription = stringResource(Res.string.find_in_note),
                            onClick = { if (findOpen) onCloseFind() else onOpenFind() },
                        )
                        if (!state.isNew) {
                            IconGlassButton(
                                icon = GlassIcons.Trash,
                                contentDescription = stringResource(Res.string.delete),
                                onClick = { showDelete = true },
                            )
                        }
                    }

                    if (findOpen) {
                        Box(Modifier.padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 10.dp)) {
                            FindBar(
                                query = findQuery,
                                matchCount = findMatchCount,
                                currentIndex = currentFindIndex,
                                onQueryChange = onFindQueryChange,
                                onPrevious = onFindPrevious,
                                onNext = onFindNext,
                                onClose = onCloseFind,
                            )
                        }
                    }

                    Column(
                        Modifier
                            .weight(1f)
                            .padding(horizontal = 24.dp),
                    ) {
                        SectionLabel(stringResource(Res.string.title_label))
                        VSpacer(8)
                        GlassField(Modifier.fillMaxWidth()) {
                            BasicTextField(
                                value = title,
                                onValueChange = onTitleChange,
                                singleLine = true,
                                textStyle = TextStyle(
                                    color = colors.text,
                                    fontSize = 17.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                                cursorBrush = SolidColor(colors.accent),
                                modifier = Modifier.fillMaxWidth(),
                                decorationBox = { inner ->
                                    if (title.isEmpty()) {
                                        Text(
                                            text = stringResource(Res.string.title_hint),
                                            color = colors.textDim,
                                            fontSize = 17.sp,
                                        )
                                    }
                                    inner()
                                },
                            )
                        }
                        state.titleError?.let { error ->
                            VSpacer(6)
                            ErrorText(stringResource(error.messageRes()))
                        }
                        VSpacer(16)
                        state.banner?.let { banner ->
                            Banner(
                                banner = banner,
                                onReload = onReload,
                                onKeepMine = onKeepMine,
                                onOverwrite = onOverwrite,
                            )
                            VSpacer(16)
                        }
                        SectionLabel(stringResource(Res.string.note_label))
                        VSpacer(8)
                        val highlightTransformation: VisualTransformation = if (findMatches.isEmpty()) {
                            VisualTransformation.None
                        } else {
                            remember(findMatches, currentFindIndex) {
                                FindHighlightTransformation(
                                    matches = findMatches,
                                    current = currentFindIndex,
                                    others = SpanStyle(background = colors.accentSoft),
                                    currentStyle = SpanStyle(background = colors.accent, color = colors.onAccent),
                                )
                            }
                        }
                        GlassField(Modifier.weight(1f).fillMaxWidth(), minHeight = 160) {
                            Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
                                BasicTextField(
                                    value = body,
                                    onValueChange = onBodyChange,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .defaultMinSize(minHeight = 200.dp)
                                        .focusRequester(bodyFocus),
                                    textStyle = TextStyle(color = colors.text, fontSize = 16.sp, lineHeight = 23.sp),
                                    cursorBrush = SolidColor(colors.accent),
                                    visualTransformation = highlightTransformation,
                                    onTextLayout = { layoutResult = it },
                                    decorationBox = { inner ->
                                        if (body.text.isEmpty()) {
                                            Text(
                                                text = stringResource(Res.string.body_hint),
                                                color = colors.textDim,
                                                fontSize = 16.sp,
                                            )
                                        }
                                        inner()
                                    },
                                )
                            }
                        }
                        VSpacer(16)
                    }
                }
            }

            LaunchedEffect(Unit) {
                if (state.isNew) runCatching { bodyFocus.requestFocus() }
            }

            LaunchedEffect(currentFindIndex, findMatches, layoutResult) {
                val layout = layoutResult ?: return@LaunchedEffect
                val range = findMatches.getOrNull(currentFindIndex) ?: return@LaunchedEffect
                if (range.first >= layout.layoutInput.text.length) return@LaunchedEffect
                val line = layout.getLineForOffset(range.first)
                val target = (layout.getLineTop(line) - 80f).coerceAtLeast(0f)
                scroll.animateScrollTo(target.toInt())
            }

            if (showDiscard) {
                ConfirmDialog(
                    title = stringResource(Res.string.discard_title),
                    message = stringResource(Res.string.discard_message),
                    confirm = stringResource(Res.string.discard),
                    dismiss = stringResource(Res.string.keep_editing),
                    onConfirm = {
                        showDiscard = false
                        onBack()
                    },
                    onDismiss = { showDiscard = false },
                )
            }
            if (showDelete) {
                ConfirmDialog(
                    title = stringResource(Res.string.delete_note_title),
                    message = stringResource(Res.string.delete_note_message, title),
                    confirm = stringResource(Res.string.confirm_delete),
                    onConfirm = {
                        showDelete = false
                        onDelete()
                    },
                    onDismiss = { showDelete = false },
                )
            }
            if (state.saveFailed) {
                MessageDialog(
                    title = stringResource(Res.string.editor_edit_title),
                    message = stringResource(Res.string.save_failed),
                    onDismiss = onDismissSaveFailed,
                )
            }
            if (state.deleteFailed) {
                MessageDialog(
                    title = stringResource(Res.string.delete_note_title),
                    message = stringResource(Res.string.delete_failed),
                    onDismiss = onDismissDeleteFailed,
                )
            }
        }
    }
}

@Composable
private fun Banner(
    banner: EditorBanner,
    onReload: () -> Unit,
    onKeepMine: () -> Unit,
    onOverwrite: () -> Unit,
) {
    GlassSurface(Modifier.fillMaxWidth(), cornerRadius = 18) {
        Column(Modifier.padding(14.dp)) {
            when (banner) {
                EditorBanner.CHANGED_ON_DISK -> {
                    WarnText(stringResource(Res.string.banner_changed_dirty))
                    Row(
                        Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassPillButton(text = stringResource(Res.string.banner_reload), onClick = onReload)
                        GlassPillButton(text = stringResource(Res.string.banner_keep_mine), onClick = onKeepMine)
                    }
                }

                EditorBanner.DELETED_ON_DISK -> WarnText(stringResource(Res.string.banner_deleted))
                EditorBanner.STALE_SAVE -> {
                    WarnText(stringResource(Res.string.banner_stale_save))
                    Row(
                        Modifier.padding(top = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        GlassPillButton(text = stringResource(Res.string.banner_reload), onClick = onReload)
                        GlassPillButton(text = stringResource(Res.string.banner_overwrite), onClick = onOverwrite)
                    }
                }
            }
        }
    }
}

private fun TitleError.messageRes() = when (this) {
    TitleError.EMPTY -> Res.string.name_error_empty
    TitleError.TOO_LONG -> Res.string.name_error_too_long
    TitleError.FORBIDDEN_CHARACTER -> Res.string.name_error_forbidden
    TitleError.RESERVED -> Res.string.name_error_reserved
    TitleError.TAKEN -> Res.string.name_error_taken
}
