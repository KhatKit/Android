/*
 * 排序/分组面板（对应 ImageToolbox `MediaSearchAndFilter`，Apache-2.0, T8RIN）。
 *
 * 两页：分组维度（按时间/类型 + 年月日粒度 + 分组顺序）与排序维度 + 升降序。
 */

package heizige.kk.khatkit.mediapicker.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.mediapicker.R
import heizige.kk.khatkit.mediapicker.domain.MediaDateGroup
import heizige.kk.khatkit.mediapicker.domain.MediaDisplaySettings
import heizige.kk.khatkit.mediapicker.domain.MediaGrouping
import heizige.kk.khatkit.mediapicker.domain.MediaOrder
import heizige.kk.khatkit.mediapicker.domain.OrderType
import kotlinx.collections.immutable.toPersistentList
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiSheetScaffold
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurVisibility
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListSection

@Composable
internal fun MediaFilterSheet(settings: MediaDisplaySettings, onSettingsChange: (MediaDisplaySettings) -> Unit, onDismiss: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(0) }

    val sheet = rememberMochiSheetState()
    LaunchedEffect(sheet) { sheet.show() }
    MochiSheet(state = sheet, onDismiss = onDismiss, hideNavigationBar = false) {
        MochiSheetScaffold(
            header = {
                MochiSheetHeader(
                    title = stringResource(if (page == 0) R.string.media_picker_gallery_grouping else R.string.media_picker_sorting),
                    navigationIcon = {
                        MochiBarIconButton(onClick = sheet::hide, navId = "sheet.leading", contentKey = "x") {
                            MochiLucideIcon("x", contentDescription = stringResource(R.string.media_picker_close))
                        }
                    },
                )
            }
        ) {
            MochiSegmentedControl(
                selectedIndex = page,
                onSelect = { page = it },
                items =
                    listOf(stringResource(R.string.media_picker_gallery_grouping), stringResource(R.string.media_picker_sorting))
                        .toPersistentList(),
                modifier = Modifier.fillMaxWidth(),
            )
            MochiBlurCrossfade(targetState = page) { selectedPage ->
                if (selectedPage == 0) MediaGroupingOptions(settings, onSettingsChange) else MediaSortingOptions(settings, onSettingsChange)
            }
        }
    }
}

@Composable
private fun MediaGroupingOptions(settings: MediaDisplaySettings, onChange: (MediaDisplaySettings) -> Unit) {
    val allLabel = stringResource(R.string.media_picker_all)
    val allSelected = settings.dateGroup == MediaDateGroup.None
    Column(verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing)) {
        MochiListSection {
            MochiListRow(title = allLabel, checked = allSelected, onClick = { onChange(settings.copy(dateGroup = MediaDateGroup.None)) })
            MediaGrouping.entries.forEach { grouping ->
                val selected = settings.dateGroup != MediaDateGroup.None && settings.grouping == grouping
                MochiListRow(
                    title = stringResource(grouping.labelRes()),
                    checked = selected,
                    onClick = {
                        onChange(
                            settings.copy(
                                grouping = grouping,
                                dateGroup = settings.dateGroup.takeUnless { it == MediaDateGroup.None } ?: MediaDateGroup.Day,
                            )
                        )
                    },
                )
                if (grouping == MediaGrouping.DateModified || grouping == MediaGrouping.DateTaken) {
                    MochiBlurVisibility(visible = selected) {
                        DateGroupSegmented(selected = settings.dateGroup, onSelect = { onChange(settings.copy(dateGroup = it)) })
                    }
                }
            }
        }
        OptionOrderRow(
            title = stringResource(R.string.media_picker_gallery_order),
            order = settings.groupOrder,
            onChange = { onChange(settings.copy(groupOrder = it)) },
        )
    }
}

@Composable
private fun MediaSortingOptions(settings: MediaDisplaySettings, onChange: (MediaDisplaySettings) -> Unit) {
    val order = settings.mediaOrder.orderType
    val items =
        remember(order) {
            listOf(
                R.string.media_picker_filename to MediaOrder.Label(order),
                R.string.media_picker_path to MediaOrder.Path(order),
                R.string.media_picker_sort_by_size to MediaOrder.Size(order),
                R.string.media_picker_sort_by_date_modified to MediaOrder.Date(order),
                R.string.media_picker_caption_date_taken to MediaOrder.DateTaken(order),
                R.string.media_picker_shuffle to MediaOrder.Random(order),
            )
        }
    Column(verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SectionSpacing)) {
        MochiListSection {
            items.forEach { (titleRes, item) ->
                val selected = settings.mediaOrder::class == item::class
                MochiListRow(
                    title = stringResource(titleRes),
                    checked = selected,
                    onClick = { onChange(settings.copy(mediaOrder = if (item is MediaOrder.Random) item.copy(order) else item)) },
                )
            }
        }
        if (settings.mediaOrder !is MediaOrder.Random) {
            OptionOrderRow(
                title = stringResource(R.string.media_picker_gallery_order),
                order = settings.mediaOrder.orderType,
                onChange = { onChange(settings.copy(mediaOrder = settings.mediaOrder.copy(it))) },
            )
        }
    }
}

@Composable
private fun OptionOrderRow(title: String, order: OrderType, onChange: (OrderType) -> Unit) {
    MochiListSection(header = title) {
        listOf(OrderType.Ascending, OrderType.Descending).forEach { type ->
            MochiListRow(
                title =
                    stringResource(if (type == OrderType.Ascending) R.string.media_picker_ascending else R.string.media_picker_descending),
                checked = type == order,
                onClick = { onChange(type) },
            )
        }
    }
}

@Composable
private fun DateGroupSegmented(
    selected: MediaDateGroup,
    onSelect: (MediaDateGroup) -> Unit,
) {
    val options = listOf(
        MediaDateGroup.Year to R.string.media_picker_years,
        MediaDateGroup.Month to R.string.media_picker_months,
        MediaDateGroup.Day to R.string.media_picker_days,
    )
    MochiSegmentedControl(
        selectedIndex = options.indexOfFirst { it.first == selected }.coerceAtLeast(0),
        onSelect = { onSelect(options[it].first) },
        items = options.map { stringResource(it.second) }.toPersistentList(),
        modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
    )
}

private fun MediaGrouping.labelRes(): Int = when (this) {
    MediaGrouping.DateModified -> R.string.media_picker_sort_by_date_modified
    MediaGrouping.DateTaken -> R.string.media_picker_caption_date_taken
    MediaGrouping.MimeType -> R.string.media_picker_sort_by_mime_type
    MediaGrouping.Extension -> R.string.media_picker_sort_by_extension
}
