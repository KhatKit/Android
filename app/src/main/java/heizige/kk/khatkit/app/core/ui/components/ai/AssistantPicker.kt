package heizige.kk.khatkit.app.core.ui.components.ai

import androidx.compose.foundation.lazy.rememberLazyListState
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.shape.MochiCapsule
import heizige.kk.khatkit.uikit.mochi.MochiIconButton
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.MochiSegmentedControl
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.rememberMochiSheetState
import androidx.compose.runtime.LaunchedEffect
import heizige.kk.khatkit.uikit.mochi.KkSurface
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet // 项目内转发，按风格分流：Miuix 走 MochiPrimaryBottomSheet
import androidx.compose.material3.Text
import heizige.kk.khatkit.app.core.ui.components.ui.KkFilterChip
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.findModelById
import heizige.kk.khatkit.app.core.data.datastore.findModelProviderName
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.components.ui.UIAvatar
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.core.ui.hooks.rememberAssistantState
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.core.ui.icons.utility.editNote
import heizige.kk.khatkit.app.core.ui.icons.chat.groups
import heizige.kk.khatkit.app.core.ui.icons.utility.search
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows

@Composable
fun AssistantPicker(
    settings: Settings,
    onUpdateSettings: (Settings) -> Unit,
    modifier: Modifier = Modifier,
    onClickSetting: () -> Unit,
) {
    val state = rememberAssistantState(settings, onUpdateSettings)
    val defaultAssistantName = stringResource(R.string.assistant_page_default_assistant)
    var showPicker by remember { mutableStateOf(false) }

    KkSurface(
        onClick = {
            showPicker = true
        },
        shape = MochiCapsule,
        color = Color.Transparent,
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp),
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
        ) {
            Spacer(Modifier.width(4.dp))
            Icon(search, contentDescription = null)

            Spacer(Modifier.width(12.dp))

            Box(Modifier.weight(1f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = state.currentAssistant.name.ifEmpty { defaultAssistantName },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(Modifier.weight(1f))

                    UIAvatar(
                        name = state.currentAssistant.name.ifEmpty { defaultAssistantName },
                        value = state.currentAssistant.avatar,
                        avatarShape = state.currentAssistant.avatarShape,
                        avatarColor = state.currentAssistant.avatarColor,
                        defaultIconName = settings.findModelProviderName(
                            state.currentAssistant.chatModelId ?: settings.chatModelId
                        ),
                        onClick = onClickSetting
                    )
                }
            }
        }
    }

    // U7b-6：state 由这里持有，去 if 门控。
    val pickerSheet = rememberMochiSheetState()
    LaunchedEffect(showPicker) { if (showPicker) pickerSheet.show() else pickerSheet.hide() }
    AssistantPickerSheet(
        sheetState = pickerSheet,
            settings = settings,
            currentAssistant = state.currentAssistant,
            onAssistantSelected = { assistant ->
                showPicker = false
                state.setSelectAssistant(assistant)
            },
            onDismiss = {
                showPicker = false
            }
        )
}

@Composable
fun AssistantPickerSheet(
    sheetState: MochiSheetState,
    settings: Settings,
    currentAssistant: Assistant,
    onAssistantSelected: (Assistant) -> Unit,
    onDismiss: () -> Unit,
    conversationId: Uuid? = null,
    externalCli: (@Composable () -> Unit)? = null,
) {
    val defaultAssistantName = stringResource(R.string.assistant_page_default_assistant)
    var showingCli by remember { mutableStateOf(false) }

    // 标签过滤状态
    var selectedTagIds by remember { mutableStateOf(emptySet<Uuid>()) }

    // 根据选中的标签过滤助手
    val filteredAssistants =
        remember(settings.assistants, selectedTagIds) {
            if (selectedTagIds.isEmpty()) {
                settings.assistants
            } else {
                settings.assistants.filter { assistant -> assistant.tags.any { tagId -> tagId in selectedTagIds } }
            }
        }

    val navController = LocalNavController.current

    val manage = {
        onDismiss()
        navController.navigate(
            when {
                showingCli -> Screen.MultiAgent
                conversationId != null -> Screen.RoleChatPanel(currentAssistant.id.toString(), conversationId.toString())
                else -> Screen.Assistant
            }
        )
    }
    PrimaryBottomSheet(
        state = sheetState,
        title = stringResource(if (showingCli) R.string.agent_page_external_cli else R.string.assistant_page_title),
        imageVector = groups,
        confirmText = stringResource(R.string.assistant_page_manage),
        onConfirm = manage,
        onDismiss = onDismiss,
        scrollable = false,
    ) { _ ->
        Column(modifier = Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (externalCli != null) {
                MochiSegmentedControl(
                    selectedIndex = if (showingCli) 1 else 0,
                    onSelect = { showingCli = it == 1 },
                    items = persistentListOf(
                        stringResource(R.string.agent_page_assistants),
                        stringResource(R.string.agent_page_external_cli),
                    ),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 44.dp),
                )
                if (showingCli) {
                    externalCli()
                    return@Column
                }
            }
            // 标签过滤器
            if (settings.assistantTags.isNotEmpty()) {
                val horizontalListState = rememberLazyListState()
                LazyRow(
                    modifier = Modifier.mochiScrollFadeMask(horizontalListState, vertical = false),
                    state = horizontalListState,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 8.dp),
                    flingBehavior = MochiScrollDefaults.flingBehavior(),
                ) {
                    items(settings.assistantTags, key = { tag -> tag.id }) { tag ->
                        KkFilterChip(
                            onClick = {
                                selectedTagIds =
                                    if (tag.id in selectedTagIds) {
                                        selectedTagIds - tag.id
                                    } else {
                                        selectedTagIds + tag.id
                                    }
                            },
                            label = tag.name,
                            selected = tag.id in selectedTagIds,
                            shape = MochiCapsule,
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
            }

            LazyColumn(modifier = Modifier.weight(1f), flingBehavior = MochiScrollDefaults.flingBehavior()) {
                mochiListSection("assistant-choices") {
                    rows(filteredAssistants, key = { it.id }) { assistant ->
                        AssistantChoiceRow(
                            assistant = assistant,
                            defaultAssistantName = defaultAssistantName,
                            selected = assistant.id == currentAssistant.id,
                            onClick = {
                                onAssistantSelected(assistant)
                                sheetState.hide()
                            },
                            subtitle =
                                listOfNotNull(
                                        assistant.description.takeIf { it.isNotBlank() },
                                        if (assistant.canManageRoles) stringResource(R.string.assistant_manager) else null,
                                        settings.findModelById(assistant.chatModelId ?: settings.chatModelId)?.displayName,
                                    )
                                    .joinToString("\n")
                                    .takeIf { it.isNotBlank() },
                            providerName = settings.findModelProviderName(assistant.chatModelId ?: settings.chatModelId),
                            trailing = {
                                MochiIconButton(
                                    onClick = {
                                        onDismiss()
                                        navController.navigate(Screen.AssistantDetail(assistant.id.toString()))
                                    },
                                    shapes = IconButtonDefaults.shapes(),
                                ) {
                                    Icon(imageVector = editNote, contentDescription = stringResource(R.string.edit))
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
