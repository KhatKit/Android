package heizige.kk.khatkit.app.feature.assistant.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.ai.tools.AgentDevicePolicy
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.uikit.mochi.KkSwitch
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.components.ai.ModelListSheet
import heizige.kk.khatkit.app.core.ui.components.ai.ReasoningSettingRow
import heizige.kk.khatkit.app.core.ui.components.ai.rememberModelListState
import heizige.kk.khatkit.app.core.ui.components.ui.SliderValueEditor
import heizige.kk.khatkit.app.core.ui.components.ui.SliderValueInputDialog
import heizige.kk.khatkit.app.feature.assistant.components.ui.TagsInput
import heizige.kk.khatkit.app.core.ui.components.ui.UIAvatar
import heizige.kk.khatkit.app.core.ui.components.ui.RoleAvatar
import heizige.kk.khatkit.app.core.ui.components.ui.roleAvatarColors
import heizige.kk.khatkit.app.core.ui.components.ui.roleAvatarShape
import heizige.kk.khatkit.app.core.ui.components.ui.roleAvatarShapeLabel
import heizige.kk.khatkit.app.core.ui.components.ui.sliderValueText
import heizige.kk.khatkit.app.core.ui.hooks.heroAnimation
import kotlin.math.roundToInt
import heizige.kk.khatkit.app.core.ui.components.theme.ThemeCustomColorSheet
import heizige.kk.khatkit.app.feature.assistant.components.ui.AvatarShapeSheet
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiListTextFieldRow
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListPickerRow
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.MochiListSliderRow
import ui.feice.mochi.list.mochiListDivider
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.theme.MochiTheme
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.core.data.model.Tag as DataTag

@Composable
fun AssistantBasicPage(id: String) {
    val vm: AssistantDetailViewModel = hiltViewModel<AssistantDetailViewModel, AssistantDetailViewModel.Factory>(key = "assistant-$id", creationCallback = { it.create(id) })
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val providers by vm.providers.collectAsStateWithLifecycle()
    val tags by vm.tags.collectAsStateWithLifecycle()
    val workspaces by vm.workspaces.collectAsStateWithLifecycle()
    AssistantBasicContent(
        assistant = assistant,
        providers = providers,
        tags = tags,
        workspaces = workspaces,
        onUpdate = { vm.update(it) },
        vm = vm,
    )
}

/**
 * 基本设置是一张长表单：紧凑顶栏固定，正文按 Mochi 分组卡片懒加载。
 * 标题与分组标题保持各自层级，不重复显示一份大标题。
 */
@Composable
internal fun AssistantBasicContent(
    assistant: Assistant,
    providers: List<heizige.kk.khatkit.ai.provider.ProviderSetting>,
    tags: List<DataTag>,
    workspaces: List<WorkspaceEntity>,
    onUpdate: (Assistant) -> Unit,
    vm: AssistantDetailViewModel,
) {
    val avatarShapeSheet = rememberMochiSheetState()
    val avatarName = assistant.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }
    val avatarColors = roleAvatarColors(assistant.avatarColor)
    var showAvatarColorSheet by remember { mutableStateOf(false) }
    val chatModelState = rememberModelListState(
        modelId = assistant.chatModelId,
        providers = providers,
        type = ModelType.CHAT,
    )
    var showOpacityEditor by remember { mutableStateOf(false) }
    val providerName = providers
        .firstOrNull { provider -> provider.models.any { it.id == assistant.chatModelId } }
        ?.name

    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.assistant_page_tab_basic),
        navigationIcon = { MochiBackButton() },
    ) {
        item("avatar") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp),
                contentAlignment = Alignment.Center,
            ) {
                UIAvatar(
                    value = assistant.avatar,
                    name = avatarName,
                    onUpdate = { avatar ->
                        onUpdate(
                            assistant.copy(
                                avatar = avatar
                            )
                        )
                    },
                    avatarShape = assistant.avatarShape,
                    defaultIconName = providerName,
                    avatarColor = assistant.avatarColor,
                    modifier = Modifier
                        .size(80.dp)
                        .heroAnimation("assistant_${assistant.id}")
                )
            }
        }

        item("identity") {
            MochiListSection {
                MochiListTextFieldRow(
                    value = assistant.name,
                    onValueChange = { onUpdate(assistant.copy(name = it)) },
                    label = stringResource(R.string.assistant_page_name),
                    singleLine = false,
                )
                // UID 要能长按选中复制：SelectionContainer 包一层，分隔线起点由它登记给卡片。
                SelectionContainer(Modifier.mochiListDivider(MochiListDefaults.TextRowPadding)) {
                    MochiListRow(
                        title = stringResource(R.string.assistant_basic_page_role_uid),
                        subtitle = assistant.id.toString(),
                    )
                }
                MochiListTextFieldRow(
                    value = assistant.description,
                    onValueChange = { onUpdate(assistant.copy(description = it)) },
                    label = stringResource(R.string.assistant_page_duties),
                    singleLine = false,
                )
            }
        }

        item("avatarStyle") {
            MochiListSection {
                MochiListRow(
                    title = stringResource(R.string.assistant_basic_page_avatar_shape),
                    subtitle = stringResource(roleAvatarShapeLabel(assistant.avatarShape)),
                    chevron = true,
                    onClick = { avatarShapeSheet.show() },
                    trailing = {
                        RoleAvatar(
                            name = assistant.name,
                            value = assistant.avatar,
                            avatarShape = assistant.avatarShape,
                            avatarColor = assistant.avatarColor,
                            defaultIconName = providerName,
                            modifier = Modifier.size(32.dp),
                        )
                    },
                )
                // 整行打开 Mochi 原生选色面板；确认写回 "#AARRGGBB"，重置清回 null。
                // 预览、选色初值与实际头像共用配色；未设置或非法旧值跟随当前主题。
                MochiListRow(
                    title = stringResource(R.string.assistant_page_avatar_color),
                    subtitle = assistant.avatarColor?.takeIf { it.isNotBlank() }
                        ?: stringResource(R.string.assistant_page_avatar_color_default),
                    onClick = { showAvatarColorSheet = true },
                    trailing = {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(roleAvatarShape(assistant.avatarShape))
                                .background(avatarColors.container)
                        )
                    },
                )
                MochiListRow(
                    title = stringResource(R.string.assistant_page_use_assistant_avatar),
                    subtitle = stringResource(R.string.assistant_page_use_assistant_avatar_desc),
                    onClick = {
                        onUpdate(
                            assistant.copy(
                                useAssistantAvatar = !assistant.useAssistantAvatar
                            )
                        )
                    },
                    trailing = {
                        MochiSwitch(
                            checked = assistant.useAssistantAvatar,
                            onCheckedChange = {
                                onUpdate(
                                    assistant.copy(
                                        useAssistantAvatar = it
                                    )
                                )
                            },
                        )
                    },
                )
            }
        }

        item("tags") {
            MochiListSection(header = stringResource(R.string.assistant_page_tags)) {
                SectionBlock {
                    TagsInput(
                        value = assistant.tags,
                        tags = tags,
                        onValueChange = { tagIds, tagList ->
                            vm.updateTags(tagIds, tagList)
                        },
                    )
                }
            }
        }

        item("workspace") {
            val noBinding = stringResource(R.string.workspace_no_binding)
            val workspaceOptions = remember(workspaces, noBinding) {
                (listOf(noBinding) + workspaces.map { it.name }).toImmutableList()
            }
            // 0 = 未绑定；找不到已绑定的工作区时也落在「未绑定」，与原 Select 一致。
            val selectedWorkspaceIndex = workspaces
                .indexOfFirst { it.id == assistant.workspaceId?.toString() }
                .let { if (it < 0) 0 else it + 1 }
            MochiListSection(footer = stringResource(R.string.assistant_page_workspace_desc)) {
                MochiListPickerRow(
                    title = stringResource(R.string.assistant_page_workspace),
                    options = workspaceOptions,
                    selectedIndex = selectedWorkspaceIndex,
                    onSelect = { index ->
                        val workspace = if (index == 0) null else workspaces.getOrNull(index - 1)
                        onUpdate(
                            assistant.copy(
                                workspaceId = workspace?.id?.let { Uuid.parse(it) }
                            )
                        )
                    },
                )
                ProjectAutonomyRow(assistant.id, workspaces.getOrNull(selectedWorkspaceIndex - 1))
            }
        }

        item("chatModel") {
            MochiListSection(footer = stringResource(R.string.assistant_page_chat_model_desc)) {
                MochiListRow(
                    title = stringResource(R.string.assistant_page_chat_model),
                    subtitle = chatModelState.currentModel?.displayName
                        ?: stringResource(R.string.model_list_select_model),
                    chevron = true,
                    onClick = { chatModelState.open() },
                )
            }
        }

        item("sampling") {
            MochiListSection {
                MochiListRow(
                    title = stringResource(R.string.assistant_page_temperature),
                    subtitle = stringResource(R.string.assistant_page_temperature_warning),
                    onClick = {
                        onUpdate(
                            assistant.copy(
                                temperature = if (assistant.temperature == null) 1.0f else null
                            )
                        )
                    },
                    trailing = {
                        MochiSwitch(
                            checked = assistant.temperature != null,
                            onCheckedChange = { enabled ->
                                onUpdate(
                                    assistant.copy(
                                        temperature = if (enabled) 1.0f else null
                                    )
                                )
                            },
                        )
                    },
                )
                if (assistant.temperature != null) {
                    var temperatureInput by remember(assistant.id) {
                        mutableStateOf(assistant.temperature.toString())
                    }
                    val temperatureValue = temperatureInput.parseDecimalOrNull()
                    SectionBlock {
                        MochiTextField(
                            value = temperatureInput,
                            onValueChange = { value ->
                                temperatureInput = value
                                value.parseDecimalOrNull()?.takeIf { it in 0f..2f }?.let { temperature ->
                                    onUpdate(
                                        assistant.copy(
                                            temperature = temperature
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            error = if (temperatureValue == null || temperatureValue !in 0f..2f) {
                                stringResource(R.string.assistant_page_temperature_range)
                            } else {
                                null
                            },
                            supportingText = stringResource(R.string.assistant_page_temperature_range),
                        )
                    }
                }
                MochiListRow(
                    title = stringResource(R.string.assistant_page_top_p),
                    subtitle = stringResource(R.string.assistant_page_top_p_warning),
                    onClick = {
                        onUpdate(
                            assistant.copy(
                                topP = if (assistant.topP == null) 1.0f else null
                            )
                        )
                    },
                    trailing = {
                        MochiSwitch(
                            checked = assistant.topP != null,
                            onCheckedChange = { enabled ->
                                onUpdate(
                                    assistant.copy(
                                        topP = if (enabled) 1.0f else null
                                    )
                                )
                            },
                        )
                    },
                )
                assistant.topP?.let { topP ->
                    var topPInput by remember(assistant.id) {
                        mutableStateOf(topP.toString())
                    }
                    val topPValue = topPInput.parseDecimalOrNull()
                    SectionBlock {
                        MochiTextField(
                            value = topPInput,
                            onValueChange = { value ->
                                topPInput = value
                                value.parseDecimalOrNull()?.takeIf { it in 0f..1f }?.let { nextTopP ->
                                    onUpdate(
                                        assistant.copy(
                                            topP = nextTopP
                                        )
                                    )
                                }
                            },
                            modifier = Modifier.fillMaxWidth(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            singleLine = true,
                            error = if (topPValue == null || topPValue !in 0f..1f) {
                                stringResource(R.string.assistant_page_top_p_range)
                            } else {
                                null
                            },
                            supportingText = stringResource(R.string.assistant_page_top_p_range),
                        )
                    }
                }
            }
        }

        item("contextMessageLimit") {
            var contextMessageLimitInput by remember(
                assistant.id,
                assistant.contextMessageLimit
            ) {
                mutableStateOf(assistant.contextMessageLimit.toString())
            }
            var contextMessageLimitFocused by remember(assistant.id) {
                mutableStateOf(false)
            }
            val focusManager = LocalFocusManager.current

            fun commitContextMessageLimit() {
                val value = contextMessageLimitInput.toIntOrNull()
                if (value == null) {
                    contextMessageLimitInput = assistant.contextMessageLimit.toString()
                    return
                }

                contextMessageLimitInput = value.toString()
                if (value != assistant.contextMessageLimit) {
                    onUpdate(assistant.copy(contextMessageLimit = value))
                }
            }

            Column(Modifier.fillMaxWidth()) {
                MochiListSection(
                    header = stringResource(R.string.assistant_page_context_message_limit),
                    footer = stringResource(R.string.assistant_page_context_message_limit_desc),
                ) {
                    SectionBlock {
                        MochiTextField(
                            value = contextMessageLimitInput,
                            onValueChange = { input ->
                                if (input.all(Char::isDigit) &&
                                    (input.isEmpty() || input.toIntOrNull() != null)
                                ) {
                                    contextMessageLimitInput = input
                                    input.toIntOrNull()
                                        ?.takeIf { it != assistant.contextMessageLimit }
                                        ?.let { onUpdate(assistant.copy(contextMessageLimit = it)) }
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .onFocusChanged { focusState ->
                                    if (contextMessageLimitFocused && !focusState.isFocused) {
                                        commitContextMessageLimit()
                                    }
                                    contextMessageLimitFocused = focusState.isFocused
                                },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = { focusManager.clearFocus() }
                            ),
                            singleLine = true,
                            supportingText = stringResource(R.string.assistant_page_context_message_limit_hint),
                        )
                    }
                }
                if (assistant.contextMessageLimit > 0) {
                    MochiListSectionFooter(
                        text = stringResource(R.string.assistant_page_context_message_limit_warning),
                        color = MochiTheme.colorScheme.error,
                    )
                }
            }
        }

        item("output") {
            MochiListSection {
                MochiListRow(
                    title = stringResource(R.string.assistant_page_stream_output),
                    subtitle = stringResource(R.string.assistant_page_stream_output_desc),
                    onClick = {
                        onUpdate(
                            assistant.copy(
                                streamOutput = !assistant.streamOutput
                            )
                        )
                    },
                    trailing = {
                        MochiSwitch(
                            checked = assistant.streamOutput,
                            onCheckedChange = {
                                onUpdate(
                                    assistant.copy(
                                        streamOutput = it
                                    )
                                )
                            },
                        )
                    },
                )
                ReasoningSettingRow(
                    reasoningLevel = assistant.reasoningLevel,
                    onUpdateReasoningLevel = { level ->
                        onUpdate(assistant.copy(reasoningLevel = level))
                    },
                )
            }
        }

        item("maxTokens") {
            MochiListSection(
                header = stringResource(R.string.assistant_page_max_tokens),
                footer = stringResource(R.string.assistant_page_max_tokens_desc),
            ) {
                SectionBlock {
                    MochiTextField(
                        value = assistant.maxTokens?.toString() ?: "",
                        onValueChange = { text ->
                            val tokens = if (text.isBlank()) {
                                null
                            } else {
                                text.toIntOrNull()?.takeIf { it > 0 }
                            }
                            onUpdate(
                                assistant.copy(
                                    maxTokens = tokens
                                )
                            )
                        },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = stringResource(R.string.assistant_page_max_tokens_no_limit),
                        supportingText = if (assistant.maxTokens != null) {
                            stringResource(R.string.assistant_page_max_tokens_limit, assistant.maxTokens)
                        } else {
                            stringResource(R.string.assistant_page_max_tokens_no_token_limit)
                        },
                    )
                }
            }
        }

        item("background") {
            BackgroundPicker(
                background = assistant.background,
                backgroundOpacity = assistant.backgroundOpacity,
                onUpdate = { background ->
                    onUpdate(
                        assistant.copy(
                            background = background
                        )
                    )
                },
                adjustments = {
                    if (assistant.background != null) {
                        val backgroundOpacity = assistant.backgroundOpacity.coerceIn(0f, 1f)
                        MochiListSliderRow(
                            value = backgroundOpacity,
                            onValueChange = { onBackgroundOpacityChange(assistant, onUpdate, it) },
                            valueRange = 0f..1f,
                            steps = 19,
                            title = stringResource(R.string.assistant_page_background_opacity),
                            valueText = sliderValueText(
                                value = backgroundOpacity,
                                displayScale = 100f,
                                suffix = "%",
                            ),
                            supportingText = stringResource(R.string.assistant_page_background_opacity_desc),
                            trailing = {
                                MochiIconButton(
                                    onClick = { showOpacityEditor = true },
                                    style = MochiButtonStyle.Text,
                                    size = 32.dp,
                                ) {
                                    MochiIonicon(
                                        name = "create",
                                        contentDescription = stringResource(R.string.assistant_page_background_opacity),
                                        size = 18.dp,
                                        tint = MochiTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                        )
                    }
                },
            )
        }
    }

    ModelListSheet(
        state = chatModelState,
        onSelect = {
            onUpdate(
                assistant.copy(
                    chatModelId = it.id
                )
            )
        },
    )

    SliderValueInputDialog(
        visible = showOpacityEditor,
        title = stringResource(R.string.assistant_page_background_opacity),
        editor = SliderValueEditor(
            value = assistant.backgroundOpacity.coerceIn(0f, 1f),
            valueRange = 0f..1f,
            defaultValue = 1.0f,
            onValueChange = { onBackgroundOpacityChange(assistant, onUpdate, it) },
            displayScale = 100f,
            suffix = "%",
            steps = 19,
        ),
        onDismiss = { showOpacityEditor = false },
    )

    AvatarShapeSheet(
        state = avatarShapeSheet,
        assistant = assistant,
        defaultIconName = providerName,
        onSelect = { onUpdate(assistant.copy(avatarShape = it)) },
    )

    ThemeCustomColorSheet(
        visible = showAvatarColorSheet,
        initialColor = avatarColors.container,
        history = emptyList(),
        onDismiss = { showAvatarColorSheet = false },
        onClear = {
            onUpdate(assistant.copy(avatarColor = null))
            showAvatarColorSheet = false
        },
        onConfirm = { color ->
            // 只在这里做一次 Color -> 字符串：对话框回调给的是 Color，写回的仍是原来的字符串字段。
            onUpdate(assistant.copy(avatarColor = String.format("#%08X", color.toArgb())))
            showAvatarColorSheet = false
        },
    )
}

@Composable
private fun ProjectAutonomyRow(assistantId: Uuid, workspace: WorkspaceEntity?) {
    val nav = LocalNavController.current
    val context = LocalContext.current
    val policy = remember(assistantId, context) { AgentDevicePolicy(context, assistantId) }
    val status = workspace?.toWorkspace()?.shellStatus
    MochiListRow(
        title = stringResource(if (workspace == null) R.string.agent_project_setup else R.string.workspace_detail_shell_status),
        subtitle = stringResource(when (status) {
            null -> R.string.agent_project_bind
            WorkspaceShellStatus.READY -> R.string.workspace_detail_shell_ready
            WorkspaceShellStatus.DISABLED -> R.string.workspace_detail_shell_disabled
            WorkspaceShellStatus.INSTALLING -> R.string.workspace_detail_shell_installing
            else -> R.string.workspace_detail_shell_broken
        }),
        chevron = true,
        onClick = { nav.navigate(if (workspace == null) Screen.Workspaces else Screen.WorkspaceDetail(workspace.id)) },
    )
    if (workspace == null) return
    var enabled by remember(policy, workspace.id, workspace.root, workspace.directoryPath, workspace.createdAt) {
        mutableStateOf(policy.projectEnabled(workspace))
    }
    var confirm by remember(policy, workspace.id, workspace.root, workspace.directoryPath, workspace.createdAt, status) {
        mutableStateOf(false)
    }
    MochiListRow(
        title = stringResource(R.string.agent_project_autonomy),
        subtitle = stringResource(if (status == WorkspaceShellStatus.READY) R.string.agent_project_summary else R.string.agent_project_requires_shell),
        trailing = {
            KkSwitch(
                checked = enabled,
                enabled = enabled || status == WorkspaceShellStatus.READY,
                onCheckedChange = { next ->
                    if (next) confirm = true
                    else {
                        policy.revokeProject()
                        enabled = false
                    }
                },
            )
        },
    )
    MochiDialog(
        visible = confirm,
        title = stringResource(R.string.agent_project_autonomy),
        message = stringResource(R.string.agent_project_confirm, workspace.name),
        onDismissRequest = { confirm = false },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.cancel), role = MochiDialogActionRole.Cancel) { confirm = false },
            MochiDialogAction(stringResource(R.string.confirm)) {
                policy.authorizeProject(workspace)
                enabled = true
                confirm = false
            },
        ),
    )
}

/** 背景透明度写回：两位小数、夹在 0..1，与原 sliderItem 的写法一致（滑块和数值输入弹窗共用）。 */
private fun onBackgroundOpacityChange(assistant: Assistant, onUpdate: (Assistant) -> Unit, value: Float) {
    onUpdate(
        assistant.copy(
            backgroundOpacity = (value.coerceIn(0f, 1f) * 100).roundToInt() / 100f
        )
    )
}

/**
 * 分组卡片里的自定义内容（输入框、标签）：左右与行文字对齐（[MochiListDefaults.RowPadding]），
 * 上下同样留白；卡片按它登记的起点画分隔线。
 */
@Composable
private fun SectionBlock(content: @Composable () -> Unit) {
    Box(
        modifier = Modifier
            .mochiListDivider(MochiListDefaults.TextRowPadding)
            .fillMaxWidth()
            .padding(MochiListDefaults.RowPadding),
    ) {
        content()
    }
}

private fun String.parseDecimalOrNull(): Float? = replace(',', '.').toFloatOrNull()
