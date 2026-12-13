package heizige.kk.khatkit.app.feature.assistant.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.datastore.findModelById
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.Tag
import heizige.kk.khatkit.app.core.ui.components.ui.UIAvatar
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiChipDefaults
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

/**
 * 角色设置目录。简介与设置入口使用 Mochi 的分组列表，详情页由统一导航宿主承载。
 */
@Composable
fun AssistantDetailPage(id: String) {
    val vm: AssistantDetailViewModel =
        hiltViewModel<AssistantDetailViewModel, AssistantDetailViewModel.Factory>(
            key = "assistant-$id",
            creationCallback = { it.create(id) },
        )
    val assistant by vm.assistant.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val providers by vm.providers.collectAsStateWithLifecycle()
    val navController = LocalNavController.current
    var showShare by remember(assistant.id) { mutableStateOf(false) }
    val title = assistant.name.ifBlank {
        stringResource(R.string.assistant_page_default_assistant)
    }
    val modelId = assistant.chatModelId ?: settings.chatModelId
    val providerName = providers
        .firstOrNull { provider -> provider.models.any { it.id == modelId } }
        ?.name
    // 模型信息行与角色卡同一套取数口径：优先角色自身绑定，回落全局默认模型。
    val modelName = settings
        .findModelById(modelId)
        ?.displayName?.takeIf { it.isNotBlank() }
    val resolvedTags = assistant.tags.mapNotNull { tagId ->
        settings.assistantTags.find { it.id == tagId }
    }

    MochiLazyCompactTitleScaffold(
        title = stringResource(R.string.chat_role_panel_role_settings),
        navigationIcon = {
            MochiBackButton(onClick = { navController.popBackStack() })
        },
        actions = {
            if (!assistant.tavernCardJson.isNullOrBlank()) {
                MochiBarIconButton(
                    onClick = { showShare = true },
                    navId = "share",
                    contentKey = "share-2",
                ) {
                    MochiLucideIcon(
                        name = "share-2",
                        contentDescription = stringResource(R.string.share),
                    )
                }
            }
        },
    ) {
        item(key = "assistant_profile") {
            AssistantProfileCard(
                assistant = assistant,
                providerName = providerName,
                modelName = modelName,
                title = title,
                tags = resolvedTags,
            )
        }

        item(key = "assistant_settings") {
            MochiListSection(header = stringResource(R.string.chat_role_panel_section_role)) {
                AssistantDetailEntry(
                    icon = "settings-outline",
                    title = stringResource(R.string.assistant_page_tab_basic),
                    subtitle = stringResource(R.string.assistant_detail_basic_desc),
                    onClick = { navController.navigate(Screen.AssistantBasic(id)) },
                )
                AssistantDetailEntry(
                    icon = "chatbubble-ellipses-outline",
                    title = stringResource(R.string.assistant_page_tab_prompt),
                    subtitle = stringResource(R.string.assistant_detail_prompt_desc),
                    onClick = { navController.navigate(Screen.AssistantPrompt(id)) },
                )
                AssistantDetailEntry(
                    icon = "bulb-outline",
                    title = stringResource(R.string.assistant_page_tab_memory),
                    subtitle = stringResource(R.string.assistant_detail_memory_desc),
                    onClick = { navController.navigate(Screen.AssistantMemory(id)) },
                )
            }
        }
        item(key = "capabilities") {
            MochiListSection(header = stringResource(R.string.assistant_capabilities)) {
                AssistantDetailEntry(
                    icon = "extension-puzzle-outline",
                    title = stringResource(R.string.assistant_page_tab_extensions),
                    subtitle = stringResource(R.string.assistant_detail_extensions_desc),
                    onClick = { navController.navigate(Screen.AssistantInjections(id)) },
                )
                AssistantDetailEntry(
                    icon = "server-outline",
                    title = stringResource(R.string.assistant_page_tab_mcp),
                    subtitle = stringResource(R.string.assistant_detail_mcp_desc),
                    onClick = { navController.navigate(Screen.AssistantMcp(id)) },
                )
                AssistantDetailEntry(
                    icon = "construct-outline",
                    title = stringResource(R.string.assistant_page_tab_local_tools),
                    subtitle = stringResource(R.string.assistant_detail_local_tools_desc),
                    onClick = { navController.navigate(Screen.AssistantLocalTool(id)) },
                )
                AssistantDetailEntry(
                    icon = "code-slash-outline",
                    title = stringResource(R.string.assistant_page_tab_request),
                    subtitle = stringResource(R.string.assistant_detail_request_desc),
                    onClick = { navController.navigate(Screen.AssistantRequest(id)) },
                )
            }
        }
    }
    AssistantShareSheet(
        assistant = assistant,
        visible = showShare,
        onDismissRequest = { showShare = false },
    )
}

@Composable
private fun AssistantDetailEntry(
    icon: String,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
) {
    MochiListRow(
        title = title,
        subtitle = subtitle,
        leading = { MochiIonicon(icon) },
        chevron = true,
        onClick = onClick,
    )
}

@Composable
internal fun AssistantProfileCard(
    assistant: Assistant,
    providerName: String?,
    modelName: String?,
    title: String,
    tags: List<Tag> = emptyList(),
    description: String = assistant.description,
) {
    MochiListCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(MochiListDefaults.RowPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            UIAvatar(
                value = assistant.avatar,
                name = title,
                onUpdate = null,
                avatarShape = assistant.avatarShape,
                defaultIconName = providerName,
                avatarColor = assistant.avatarColor,
                modifier = Modifier.size(80.dp),
            )
            MochiBlurText(
                text = title,
                modifier = Modifier.fillMaxWidth(),
                style = MochiTheme.textStyles.headlineMedium.copy(
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                ),
                color = MochiTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                contentAlignment = Alignment.Center,
            )
            if (description.isNotBlank()) {
                MochiBlurText(
                    text = description,
                    modifier = Modifier.fillMaxWidth(),
                    style = MochiTheme.textStyles.subhead.copy(
                        textAlign = TextAlign.Center,
                    ),
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                    contentAlignment = Alignment.Center,
                )
            }
            if (modelName != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MochiLucideIcon(
                        name = "cpu",
                        size = 12.dp,
                        tint = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                    MochiBlurText(
                        text = modelName,
                        style = MochiTheme.textStyles.footnote,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (tags.isNotEmpty()) {
                val neutral = MochiChipDefaults.colors()
                MochiChipGroup(
                    modifier = Modifier.fillMaxWidth(),
                    wrap = true,
                    contentPadding = PaddingValues(0.dp),
                ) {
                    tags.forEach { tag ->
                        MochiListStatusChip(
                            text = tag.name,
                            containerColor = neutral.container,
                            contentColor = neutral.content,
                        )
                    }
                }
            }
        }
    }
}
