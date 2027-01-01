package heizige.kk.khatkit.app.feature.settings.provider

import androidx.compose.material3.MaterialTheme
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBar
import heizige.kk.khatkit.app.core.ui.components.ui.KkSearchBarLayout
import heizige.kk.khatkit.uikit.mochi.MochiTextButton
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import heizige.kk.khatkit.uikit.mochi.KkCard
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet // 项目内转发，按风格分流：Miuix 走 MochiPrimaryBottomSheet
import androidx.compose.material3.Text
import heizige.kk.khatkit.uikit.mochi.MochiBadge
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastFilter
import heizige.kk.khatkit.ai.provider.Modality
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.ai.registry.ModelRegistry
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ai.ModelAbilityTag
import heizige.kk.khatkit.app.core.ui.components.ai.ModelModalityTag
import heizige.kk.khatkit.app.core.ui.components.ui.AutoAIIcon
import heizige.kk.khatkit.app.core.ui.icons.utility.add
import heizige.kk.khatkit.app.core.ui.icons.navigation.close
import heizige.kk.khatkit.app.core.ui.icons.settings.memory
import heizige.kk.khatkit.app.core.ui.icons.files.package2
import heizige.kk.khatkit.uikit.mochi.SegmentedItem
import heizige.kk.khatkit.uikit.mochi.KkSingleChoiceSegmentedRow
import heizige.kk.khatkit.uikit.mochi.KkMultiChoiceSegmentedRow
import heizige.kk.khatkit.uikit.mochi.MochiBadgedBox
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.uikit.mochi.KkLoadingSkeleton
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.theme.MochiTheme
import ui.feice.mochi.effect.content.MochiCounterText




@Composable
internal fun ModelPicker(
    models: List<Model>,
    selectedModels: List<Model>,
    onModelSelected: (Model) -> Unit,
    onModelDeselected: (Model) -> Unit,
    onAllModelSelected: (List<Model>) -> Unit,
    onAllModelDeselected: (List<Model>) -> Unit,
    loading: Boolean = false,
    loadFailed: Boolean = false,
    onRetry: () -> Unit = {},
    /** 打开可选模型面板的入口；默认是带数量角标的图标按钮。 */
    trigger: @Composable (open: () -> Unit) -> Unit = { open ->
        MochiBadgedBox(
            badge = {
                if (models.isNotEmpty()) {
                    MochiBadge {
                        MochiCounterText(models.size.toLong(), style = MochiTheme.textStyles.labelSmall)
                    }
                }
            }
        ) {
            MochiIconButton(onClick = open, shapes = IconButtonDefaults.shapes()) {
                Icon(package2, null)
            }
        }
    },
) {
    var showModal by remember { mutableStateOf(false) }
        PrimaryBottomSheet(
            visible = showModal,
            title = stringResource(R.string.setting_provider_page_avaliable_models),
            imageVector = memory,
            onDismiss = { showModal = false },
            scrollable = false,
        ) { _ ->
            var filterText by remember { mutableStateOf("") }
            val modelListState = rememberLazyListState()
            val filterKeywords = filterText.split(" ").filter { it.isNotBlank() }
            val filteredModels = models.fastFilter {
                if (filterKeywords.isEmpty()) {
                    true
                } else {
                    filterKeywords.all { keyword ->
                        it.modelId.contains(keyword, ignoreCase = true) ||
                            it.displayName.contains(keyword, ignoreCase = true)
                    }
                }
            }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val unselectedCount = filteredModels.count { model ->
                        selectedModels.none { it.modelId == model.modelId }
                    }

                    MochiTextButton(
                        onClick = {
                            if (unselectedCount > 0) {
                                onAllModelSelected(filteredModels)
                            } else {
                                onAllModelDeselected(filteredModels)
                            }
                        },
                        enabled = filteredModels.isNotEmpty(),
                        shapes = ButtonDefaults.shapes(),
                    ) {
                        Text(
                            if (unselectedCount > 0) stringResource(
                                R.string.setting_provider_page_select_all,
                                unselectedCount
                            ) else stringResource(R.string.setting_provider_page_deselect_models)
                        )
                    }
                }

                KkSearchBarLayout(
                    modifier = Modifier.fillMaxWidth().weight(1f),
                    scrollFraction = ui.feice.mochi.navigation.MochiScrollEdgeDefaults.progress(modelListState),
                    searchBar = {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text(
                                text = stringResource(R.string.setting_provider_page_filter_placeholder),
                                style = MochiTheme.textStyles.footnote,
                                color = MochiTheme.colorScheme.onSurfaceVariant,
                            )
                            KkSearchBar(
                                query = filterText,
                                onQueryChange = { filterText = it },
                                modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
                                placeholder = stringResource(R.string.setting_provider_page_filter_example),
                            )
                        }
                    },
                ) { padding ->
                LazyColumn(
                    state = modelListState,
                    modifier = Modifier.fillMaxWidth().fillMaxHeight(),
                    contentPadding = PaddingValues(
                        top = padding.calculateTopPadding() + 8.dp,
                        bottom = 8.dp,
                    ),
                    flingBehavior = MochiScrollDefaults.flingBehavior(),
                ) {
                    if (loading && models.isNotEmpty()) {
                        item(key = "remote-models-refreshing") {
                            KkLoadingSkeleton(Modifier.fillMaxWidth().padding(bottom = 8.dp), rows = 1)
                        }
                    }
                    if (loading && models.isEmpty()) {
                        item(key = "remote-models-loading") {
                            KkLoadingSkeleton(Modifier.fillMaxWidth(), rows = 5)
                        }
                    } else {
                        mochiListSection(key = "remote-models") {
                            rows(count = filteredModels.size, key = { filteredModels[it].modelId }) { index ->
                                val model = filteredModels[index]
                                val selected = selectedModels.firstOrNull { it.modelId == model.modelId }
                                MochiListRow(
                                    title = model.displayName.ifBlank { model.modelId },
                                    subtitle = model.modelId.takeIf { it != model.displayName },
                                    checked = selected != null,
                                    onClick = {
                                        if (selected != null) onModelDeselected(selected) else onModelSelected(model)
                                    },
                                    leading = {
                                        AutoAIIcon(model.modelId, Modifier.size(MochiListDefaults.LeadingSize))
                                    },
                                )
                            }
                        }
                    }
                }
                }
                if (loadFailed) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.setting_provider_page_model_refresh_failed),
                            modifier = Modifier.weight(1f),
                            style = MochiTheme.textStyles.footnote,
                            color = MochiTheme.colorScheme.error,
                        )
                        MochiTextButton(onClick = onRetry) {
                            Text(stringResource(R.string.setting_about_retry_action))
                        }
                    }
                }
            }
        }
    trigger { showModal = true }
}

/**
 * 模型类型（聊天/图像/嵌入）单选。
 *
 * 标题由外层分组卡片给出，这里只出胶囊行；[fillWidth] 传 `false` 让它和下面几个多选组
 * 一样按文案宽度排布，同一张表单里不会出现「一排等分大药丸 + 一排窄药丸」的错位。
 */
@Composable
internal fun ModelTypeSelector(
    selectedType: ModelType,
    onTypeSelected: (ModelType) -> Unit,
    fillWidth: Boolean = true,
) {
    KkSingleChoiceSegmentedRow(
        items = ModelType.entries.map { type ->
            SegmentedItem(
                label = stringResource(
                    when (type) {
                        ModelType.CHAT -> R.string.setting_provider_page_chat_model
                        ModelType.EMBEDDING -> R.string.setting_provider_page_embedding_model
                        ModelType.IMAGE -> R.string.setting_provider_page_image_model
                        ModelType.VIDEO -> R.string.setting_provider_page_video_model
                    }
                ),
                selected = selectedType == type,
                onClick = { onTypeSelected(type) },
            )
        },
        fillWidth = fillWidth,
    )
}

/** 输入模态的多选行（不带卡片，调用方负责外层分组）。 */
@Composable
internal fun ModelInputModalitySegmented(
    inputModalities: List<Modality>,
    onUpdate: (List<Modality>) -> Unit,
) {
    KkMultiChoiceSegmentedRow(
        items = Modality.entries.map { modality ->
            SegmentedItem(
                label = stringResource(
                    when (modality) {
                        Modality.TEXT -> R.string.setting_provider_page_text
                        Modality.IMAGE -> R.string.setting_provider_page_image
                    }
                ),
                selected = modality in inputModalities,
                onClick = {
                    onUpdate(
                        if (modality in inputModalities) inputModalities - modality
                        else inputModalities + modality
                    )
                },
            )
        },
    )
}

/** 输出模态的多选行（不带卡片，调用方负责外层分组）。 */
@Composable
internal fun ModelOutputModalitySegmented(
    outputModalities: List<Modality>,
    onUpdate: (List<Modality>) -> Unit,
) {
    KkMultiChoiceSegmentedRow(
        items = Modality.entries.map { modality ->
            SegmentedItem(
                label = stringResource(
                    when (modality) {
                        Modality.TEXT -> R.string.setting_provider_page_text
                        Modality.IMAGE -> R.string.setting_provider_page_image
                    }
                ),
                selected = modality in outputModalities,
                onClick = {
                    onUpdate(
                        if (modality in outputModalities) outputModalities - modality
                        else outputModalities + modality
                    )
                },
            )
        },
    )
}

/**
 * 输入/输出模态（文本/图片）多选。
 *
 * 两组各有自己的标题与卡片，所以这里自己出两个 [ModelFormGroup]；调用方只管传数据。
 * 只有聊天模型才显示 —— 图像/嵌入模型的模态由类型本身决定。
 */
@Composable
internal fun ModelModalitySelector(
    model: Model,
    inputModalities: List<Modality>,
    onUpdateInputModalities: (List<Modality>) -> Unit,
    outputModalities: List<Modality>,
    onUpdateOutputModalities: (List<Modality>) -> Unit,
) {
    if (model.type == ModelType.CHAT) {
        ModelFormGroup(stringResource(R.string.setting_provider_page_input_modality)) {
            KkMultiChoiceSegmentedRow(
                items = Modality.entries.map { modality ->
                    SegmentedItem(
                        label = stringResource(
                            when (modality) {
                                Modality.TEXT -> R.string.setting_provider_page_text
                                Modality.IMAGE -> R.string.setting_provider_page_image
                            }
                        ),
                        selected = modality in inputModalities,
                        onClick = {
                            onUpdateInputModalities(
                                if (modality in inputModalities) {
                                    inputModalities - modality
                                } else {
                                    inputModalities + modality
                                }
                            )
                        },
                    )
                },
            )
        }

        ModelFormGroup(stringResource(R.string.setting_provider_page_output_modality)) {
            KkMultiChoiceSegmentedRow(
                items = Modality.entries.map { modality ->
                    SegmentedItem(
                        label = stringResource(
                            when (modality) {
                                Modality.TEXT -> R.string.setting_provider_page_text
                                Modality.IMAGE -> R.string.setting_provider_page_image
                            }
                        ),
                        selected = modality in outputModalities,
                        onClick = {
                            onUpdateOutputModalities(
                                if (modality in outputModalities) {
                                    outputModalities - modality
                                } else {
                                    outputModalities + modality
                                }
                            )
                        },
                    )
                },
            )
        }
    }
}

/** 能力（工具/推理）多选。标题同样交给外层分组卡片。 */
@Composable
fun ModalAbilitySelector(
    abilities: List<ModelAbility>,
    onUpdateAbilities: (List<ModelAbility>) -> Unit,
) {
    KkMultiChoiceSegmentedRow(
        items = ModelAbility.entries.map { ability ->
            SegmentedItem(
                label = stringResource(
                    when (ability) {
                        ModelAbility.TOOL -> R.string.setting_provider_page_tool
                        ModelAbility.REASONING -> R.string.setting_provider_page_reasoning
                    }
                ),
                selected = ability in abilities,
                onClick = {
                    onUpdateAbilities(
                        if (ability in abilities) abilities - ability else abilities + ability
                    )
                },
            )
        },
    )
}
