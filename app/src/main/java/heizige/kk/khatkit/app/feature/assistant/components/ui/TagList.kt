package heizige.kk.khatkit.app.feature.assistant.components.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastForEach
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.model.Tag
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipDefaults
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiRemovableChip
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme
import kotlin.uuid.Uuid

@Composable
fun TagsInput(
    value: List<Uuid>,
    tags: List<Tag>,
    modifier: Modifier = Modifier,
    onValueChange: (value: List<Uuid>, tags: List<Tag>) -> Unit,
) {
    var showAddDialog by rememberSaveable { mutableStateOf(false) }
    // 输入态提到外层：MochiDialog 用 visible 驱动，关闭时才有退场动画
    var tagName by rememberSaveable { mutableStateOf("") }
    var showError by rememberSaveable { mutableStateOf(false) }
    // MochiDialog 点按钮后一定会调 onDismissRequest；重名校验失败时要留在原地继续改，
    // 所以这里置位，让紧接着的那次 onDismissRequest 只清标志、不关对话框
    var keepOpenAfterValidation by remember { mutableStateOf(false) }

    fun resetAndClose() {
        showAddDialog = false
        tagName = ""
        showError = false
        keepOpenAfterValidation = false
    }

    // 根据value获取对应的tags
    val selectedTags = tags.filter { tag -> value.contains(tag.id) }

    MochiChipGroup(
        modifier = modifier.fillMaxWidth(),
        wrap = true,
        contentPadding = PaddingValues(0.dp),
    ) {
        selectedTags.fastForEach { tag ->
            MochiRemovableChip(
                label = tag.name,
                onRemove = { onValueChange(value.filter { it != tag.id }, tags) },
                removeDescription = stringResource(R.string.a11y_remove_tag, tag.name),
            )
        }
        MochiChip(
            label = stringResource(R.string.add),
            selected = false,
            onClick = { showAddDialog = true },
            leadingIcon = { MochiIonicon("add-outline", size = 18.dp) },
        )
    }

    val unselectedTags = tags.filter { tag -> !value.contains(tag.id) }
    val tagNameLabel = stringResource(R.string.tag_input_dialog_label)

    MochiDialog(
        visible = showAddDialog,
        onDismissRequest = {
            if (keepOpenAfterValidation) {
                keepOpenAfterValidation = false
            } else {
                resetAndClose()
            }
        },
        title = stringResource(R.string.tag_input_dialog_title),
        icon = { MochiIonicon("pricetags-outline") },
        actions = persistentListOf(
            MochiDialogAction(
                label = stringResource(R.string.cancel),
                role = MochiDialogActionRole.Cancel,
            ),
            MochiDialogAction(
                label = stringResource(R.string.confirm),
                role = MochiDialogActionRole.Primary,
                enabled = tagName.isNotBlank(),
                onClick = {
                    val trimmedName = tagName.trim()
                    // 检查是否已存在同名标签
                    val existingTag = tags.find { it.name.equals(trimmedName, ignoreCase = true) }
                    if (existingTag != null) {
                        // 同名：显示错误并留在对话框里（吞掉紧随其后的 onDismissRequest）
                        showError = true
                        keepOpenAfterValidation = true
                    } else {
                        keepOpenAfterValidation = false
                        // 新标签的 id 既进 tags 也进 value，必须同一个
                        val newTag = Tag(id = Uuid.random(), name = trimmedName)
                        onValueChange(value + newTag.id, tags + newTag)
                    }
                },
            ),
        ),
        dismissOnOutsideTap = true,
    ) {
        Column(
            modifier = Modifier
                .heightIn(max = 360.dp)
                .verticalScroll(
                    rememberScrollState(),
                    flingBehavior = MochiScrollDefaults.flingBehavior(),
                ),
            verticalArrangement = Arrangement.spacedBy(MochiChipDefaults.Spacing),
        ) {
            if (unselectedTags.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.tag_input_dialog_existing_tags),
                    style = MochiTheme.textStyles.subhead,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )

                MochiChipGroup(
                    modifier = Modifier.fillMaxWidth(),
                    wrap = true,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    unselectedTags.forEach { tag ->
                        MochiChip(
                            label = tag.name,
                            selected = false,
                            onClick = {
                                onValueChange(value + tag.id, tags)
                                resetAndClose()
                            },
                        )
                    }
                }
            }

            Text(
                text = stringResource(R.string.tag_input_dialog_create_new),
                style = MochiTheme.textStyles.subhead,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
            MochiTextField(
                value = tagName,
                onValueChange = {
                    tagName = it
                    showError = false
                    keepOpenAfterValidation = false
                },
                placeholder = stringResource(R.string.tag_input_dialog_placeholder),
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = tagNameLabel },
                singleLine = true,
                error = if (showError) stringResource(R.string.tag_input_dialog_tag_exists) else null,
            )
        }
    }
}
