package com.github.rtgitsrc.note.ui.list

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.github.rtgitsrc.glass.components.GlassPillButton
import com.github.rtgitsrc.glass.components.HSpacer
import com.github.rtgitsrc.glass.components.RadioDot
import com.github.rtgitsrc.glass.components.SectionLabel
import com.github.rtgitsrc.glass.components.SelectableRow
import com.github.rtgitsrc.glass.components.VSpacer
import com.github.rtgitsrc.glass.theme.LocalGlassColors
import com.github.rtgitsrc.note.domain.list.DateFilter
import com.github.rtgitsrc.note.domain.list.SortDirection
import com.github.rtgitsrc.note.domain.list.SortField
import com.github.rtgitsrc.note.domain.list.SortOrder
import com.github.rtgitsrc.note.ui.resources.Res
import com.github.rtgitsrc.note.ui.resources.filter_30_days
import com.github.rtgitsrc.note.ui.resources.filter_7_days
import com.github.rtgitsrc.note.ui.resources.filter_all
import com.github.rtgitsrc.note.ui.resources.filter_modified
import com.github.rtgitsrc.note.ui.resources.filter_today
import com.github.rtgitsrc.note.ui.resources.reset
import com.github.rtgitsrc.note.ui.resources.sort_ascending
import com.github.rtgitsrc.note.ui.resources.sort_by
import com.github.rtgitsrc.note.ui.resources.sort_descending
import com.github.rtgitsrc.note.ui.resources.sort_modified
import com.github.rtgitsrc.note.ui.resources.sort_name
import com.github.rtgitsrc.note.ui.resources.sort_order
import com.github.rtgitsrc.note.ui.resources.sort_size
import org.jetbrains.compose.resources.stringResource

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SortFilterSheet(
    sort: SortOrder,
    dateFilter: DateFilter,
    onSortField: (SortField) -> Unit,
    onSortDirection: (SortDirection) -> Unit,
    onDateFilter: (DateFilter) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit,
) {
    val colors = LocalGlassColors.current
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = colors.background,
        contentColor = colors.text,
    ) {
        Column(
            modifier = Modifier.padding(start = 24.dp, end = 24.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionLabel(stringResource(Res.string.sort_by))
                if (sort != SortOrder() || dateFilter != DateFilter.ALL) {
                    GlassPillButton(text = stringResource(Res.string.reset), onClick = onReset)
                }
            }
            OptionRow(sort.field == SortField.MODIFIED, stringResource(Res.string.sort_modified)) {
                onSortField(SortField.MODIFIED)
            }
            OptionRow(sort.field == SortField.NAME, stringResource(Res.string.sort_name)) {
                onSortField(SortField.NAME)
            }
            OptionRow(sort.field == SortField.SIZE, stringResource(Res.string.sort_size)) {
                onSortField(SortField.SIZE)
            }
            VSpacer(8)
            SectionLabel(stringResource(Res.string.sort_order))
            OptionRow(sort.direction == SortDirection.ASCENDING, stringResource(Res.string.sort_ascending)) {
                onSortDirection(SortDirection.ASCENDING)
            }
            OptionRow(sort.direction == SortDirection.DESCENDING, stringResource(Res.string.sort_descending)) {
                onSortDirection(SortDirection.DESCENDING)
            }
            VSpacer(8)
            SectionLabel(stringResource(Res.string.filter_modified))
            OptionRow(dateFilter == DateFilter.ALL, stringResource(Res.string.filter_all)) {
                onDateFilter(DateFilter.ALL)
            }
            OptionRow(dateFilter == DateFilter.TODAY, stringResource(Res.string.filter_today)) {
                onDateFilter(DateFilter.TODAY)
            }
            OptionRow(dateFilter == DateFilter.LAST_7_DAYS, stringResource(Res.string.filter_7_days)) {
                onDateFilter(DateFilter.LAST_7_DAYS)
            }
            OptionRow(dateFilter == DateFilter.LAST_30_DAYS, stringResource(Res.string.filter_30_days)) {
                onDateFilter(DateFilter.LAST_30_DAYS)
            }
        }
    }
}

@Composable
private fun OptionRow(selected: Boolean, label: String, onClick: () -> Unit) {
    val colors = LocalGlassColors.current
    SelectableRow(selected = selected, onClick = onClick) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioDot(selected)
            HSpacer(12)
            Text(label, color = colors.text, fontSize = 15.sp)
        }
    }
}
