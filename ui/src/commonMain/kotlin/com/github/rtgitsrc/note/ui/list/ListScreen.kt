package com.github.rtgitsrc.note.ui.list

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.glass.components.DimText
import com.github.rtgitsrc.glass.components.GlassPillButton
import com.github.rtgitsrc.glass.components.HSpacer
import com.github.rtgitsrc.glass.components.IconGlassButton
import com.github.rtgitsrc.glass.components.PrimaryButton
import com.github.rtgitsrc.glass.components.VSpacer
import com.github.rtgitsrc.glass.components.WarnText
import com.github.rtgitsrc.glass.icons.GlassIcons
import com.github.rtgitsrc.glass.icons.Icon
import com.github.rtgitsrc.glass.surface.GlassSurface
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.note.domain.list.DateFilter
import com.github.rtgitsrc.note.domain.list.SortDirection
import com.github.rtgitsrc.note.domain.list.SortField
import com.github.rtgitsrc.note.domain.model.Note
import com.github.rtgitsrc.note.domain.model.NoteId
import com.github.rtgitsrc.note.ui.components.ConfirmDialog
import com.github.rtgitsrc.note.ui.components.MessageDialog
import com.github.rtgitsrc.note.ui.resources.Res
import com.github.rtgitsrc.note.ui.resources.add_note
import com.github.rtgitsrc.note.ui.resources.app_name
import com.github.rtgitsrc.note.ui.resources.clear_search
import com.github.rtgitsrc.note.ui.resources.confirm_delete
import com.github.rtgitsrc.note.ui.resources.create_note
import com.github.rtgitsrc.note.ui.resources.delete_failed
import com.github.rtgitsrc.note.ui.resources.delete_note_message
import com.github.rtgitsrc.note.ui.resources.delete_note_title
import com.github.rtgitsrc.note.ui.resources.empty_line
import com.github.rtgitsrc.note.ui.resources.empty_title
import com.github.rtgitsrc.note.ui.resources.folder_error
import com.github.rtgitsrc.note.ui.resources.indexing_progress
import com.github.rtgitsrc.note.ui.resources.no_matches_line
import com.github.rtgitsrc.note.ui.resources.no_matches_title
import com.github.rtgitsrc.note.ui.resources.note_count
import com.github.rtgitsrc.note.ui.resources.note_count_filtered
import com.github.rtgitsrc.note.ui.resources.note_count_one
import com.github.rtgitsrc.note.ui.resources.reset
import com.github.rtgitsrc.note.ui.resources.search_notes
import com.github.rtgitsrc.note.ui.resources.settings
import com.github.rtgitsrc.note.ui.resources.sort_and_filter
import org.jetbrains.compose.resources.stringResource

@Composable
fun ListScreen(
    state: ListUiState,
    onCreate: () -> Unit,
    onOpen: (NoteId) -> Unit,
    onSettings: () -> Unit,
    onSearchChange: (String) -> Unit,
    onSortFieldChange: (SortField) -> Unit,
    onSortDirectionChange: (SortDirection) -> Unit,
    onDateFilterChange: (DateFilter) -> Unit,
    onResetFilters: () -> Unit,
    onDelete: (Note) -> Unit,
    onDismissError: () -> Unit,
) {
    val colors = LocalGlassColors.current
    var pendingDelete by remember { mutableStateOf<Note?>(null) }
    var showSheet by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, top = 8.dp, bottom = 130.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                ListHeader(state = state, onSettings = onSettings)
            }
            item {
                SearchRow(
                    state = state,
                    onSearchChange = onSearchChange,
                    onSortClick = { showSheet = true },
                )
            }
            if (state.folderError) {
                item { WarnText(stringResource(Res.string.folder_error)) }
            }
            val indexing = state.indexing
            if (indexing != null) {
                item {
                    DimText(stringResource(Res.string.indexing_progress, indexing.done, indexing.total))
                }
            }
            if (state.isEmptyFolder) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillParentMaxHeight(0.6f),
                        contentAlignment = Alignment.Center,
                    ) {
                        EmptyState(onCreate = onCreate)
                    }
                }
            } else if (state.noMatches) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillParentMaxHeight(0.6f),
                        contentAlignment = Alignment.Center,
                    ) {
                        NoMatchesState(
                            onReset = {
                                onResetFilters()
                                onSearchChange("")
                            },
                        )
                    }
                }
            }
            items(state.rows, key = { it.note.id.value }) { row ->
                NoteRowItem(
                    row = row,
                    startOfTodayMillis = state.startOfTodayMillis,
                    modifier = Modifier.animateItem(),
                    onOpen = { onOpen(row.note.id) },
                    onDeleteRequest = { pendingDelete = row.note },
                )
            }
        }

        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .padding(end = 24.dp, bottom = 24.dp),
        ) {
            val description = stringResource(Res.string.add_note)
            Box(
                Modifier
                    .size(64.dp)
                    .clip(RoundedCornerShape(24.dp))
                    .clickable(onClickLabel = description, onClick = onCreate)
                    .semantics { contentDescription = description },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.matchParentSize()) {
                    drawRoundRect(
                        color = colors.accent,
                        cornerRadius = CornerRadius(24.dp.toPx(), 24.dp.toPx()),
                    )
                }
                Icon(GlassIcons.Plus, tint = colors.onAccent, size = 26.dp)
            }
        }
    }

    pendingDelete?.let { note ->
        ConfirmDialog(
            title = stringResource(Res.string.delete_note_title),
            message = stringResource(Res.string.delete_note_message, note.name),
            confirm = stringResource(Res.string.confirm_delete),
            onConfirm = {
                pendingDelete = null
                onDelete(note)
            },
            onDismiss = { pendingDelete = null },
        )
    }

    if (state.deleteFailed) {
        MessageDialog(
            title = stringResource(Res.string.delete_note_title),
            message = stringResource(Res.string.delete_failed),
            onDismiss = onDismissError,
        )
    }

    if (showSheet) {
        SortFilterSheet(
            sort = state.sort,
            dateFilter = state.dateFilter,
            onSortField = onSortFieldChange,
            onSortDirection = onSortDirectionChange,
            onDateFilter = onDateFilterChange,
            onReset = onResetFilters,
            onDismiss = { showSheet = false },
        )
    }
}

@Composable
private fun ListHeader(state: ListUiState, onSettings: () -> Unit) {
    val colors = LocalGlassColors.current
    Column(Modifier.padding(bottom = 4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = stringResource(Res.string.app_name),
                    color = colors.text,
                    fontSize = 32.sp,
                    fontWeight = FontWeight.Bold,
                )
                VSpacer(4)
                val countText = if (state.filtersActive || state.search.isNotBlank()) {
                    stringResource(Res.string.note_count_filtered, state.rows.size, state.totalCount)
                } else if (state.totalCount == 1) {
                    stringResource(Res.string.note_count_one)
                } else {
                    stringResource(Res.string.note_count, state.totalCount)
                }
                Text(
                    text = countText,
                    color = colors.textDim,
                    fontSize = 14.sp,
                )
            }
            IconGlassButton(
                icon = GlassIcons.Gear,
                contentDescription = stringResource(Res.string.settings),
                onClick = onSettings,
            )
        }
        VSpacer(18)
    }
}

@Composable
private fun SearchRow(
    state: ListUiState,
    onSearchChange: (String) -> Unit,
    onSortClick: () -> Unit,
) {
    val colors = LocalGlassColors.current
    val clearLabel = stringResource(Res.string.clear_search)
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GlassSurface(
            modifier = Modifier
                .weight(1f)
                .height(50.dp),
            cornerRadius = 19,
        ) {
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(GlassIcons.Search, tint = colors.textDim, size = 20.dp)
                HSpacer(10)
                Box(Modifier.weight(1f)) {
                    BasicTextField(
                        value = state.search,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = TextStyle(color = colors.text, fontSize = 15.sp),
                        cursorBrush = SolidColor(colors.accent),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        decorationBox = { inner ->
                            if (state.search.isEmpty()) {
                                Text(
                                    text = stringResource(Res.string.search_notes),
                                    color = colors.textDim,
                                    fontSize = 15.sp,
                                )
                            }
                            inner()
                        },
                    )
                }
                if (state.search.isNotEmpty()) {
                    Icon(
                        icon = GlassIcons.Close,
                        tint = colors.textDim,
                        size = 18.dp,
                        modifier = Modifier
                            .semantics { contentDescription = clearLabel }
                            .clickable(onClickLabel = clearLabel) { onSearchChange("") },
                    )
                }
            }
        }
        Box {
            IconGlassButton(
                icon = GlassIcons.Sort,
                contentDescription = stringResource(Res.string.sort_and_filter),
                onClick = onSortClick,
            )
            if (state.filtersActive) {
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(9.dp)
                        .background(colors.accent, CircleShape),
                )
            }
        }
    }
}

@Composable
private fun EmptyState(onCreate: () -> Unit) {
    val colors = LocalGlassColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(Res.string.empty_title),
            color = colors.text,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        VSpacer(4)
        Text(
            text = stringResource(Res.string.empty_line),
            color = colors.textDim,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        VSpacer(20)
        PrimaryButton(
            text = stringResource(Res.string.create_note),
            leadingIcon = GlassIcons.Plus,
            onClick = onCreate,
        )
    }
}

@Composable
private fun NoMatchesState(onReset: () -> Unit) {
    val colors = LocalGlassColors.current
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = stringResource(Res.string.no_matches_title),
            color = colors.text,
            fontSize = 22.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        VSpacer(4)
        Text(
            text = stringResource(Res.string.no_matches_line),
            color = colors.textDim,
            fontSize = 14.sp,
            textAlign = TextAlign.Center,
        )
        VSpacer(20)
        GlassPillButton(
            text = stringResource(Res.string.reset),
            onClick = onReset,
        )
    }
}
