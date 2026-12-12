package heizige.kk.khatkit.app.feature.assistant

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.findModelById
import heizige.kk.khatkit.app.core.data.datastore.findModelProviderName
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.components.ui.RoleAvatar
import heizige.kk.khatkit.uikit.mochi.kkPressState
import ui.feice.mochi.basic.MochiChipDefaults
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.effect.content.MochiBlurCrossfade
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.list.MochiSwipeAction
import ui.feice.mochi.list.MochiSwipeRow
import ui.feice.mochi.navigation.mochiNavSource
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/** A role is an identity card: portrait first, then duties and the model powering it. */
@Composable
internal fun AssistantRoleNameplate(
    assistant: Assistant,
    settings: Settings,
    memoryCount: Int,
    isCurrent: Boolean,
    sourceKey: String,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    actions: @Composable () -> Unit,
) {
    val interaction = remember { MutableInteractionSource() }
    val name = assistant.name.ifBlank { stringResource(R.string.assistant_page_default_assistant) }
    val badges = roleNameplateBadges(assistant, settings, memoryCount, isCurrent)
    // 模型信息行：角色各自绑模型，列表上看不到模型就得逐个点进去确认。
    val resolvedModelId = assistant.chatModelId ?: settings.chatModelId
    val modelName = settings.findModelById(resolvedModelId)?.displayName?.takeIf { it.isNotBlank() }

    MochiListCard(
        modifier = modifier
            .kkPressState(interaction)
            .mochiNavSource(sourceKey, MochiListDefaults.SectionCorner, MochiDefaults.groupedContainer()),
        showDividers = false,
        // The footer's content transition owns changing height; swiping owns its own geometry.
        animateHeight = false,
    ) {
        MochiSwipeRow(
            actions = listOf(
                MochiSwipeAction(
                    label = stringResource(R.string.assistant_page_delete),
                    color = MochiTheme.colorScheme.error,
                    contentColor = MochiTheme.colorScheme.onError,
                    icon = { tint -> MochiLucideIcon("trash-2", tint = tint) },
                    onClick = onDelete,
                ),
            ),
        ) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .clickable(interaction, indication = null, role = Role.Button, onClick = onClick)
                    .semantics { selected = isCurrent }
                    .padding(MochiListDefaults.RowPadding),
            ) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RoleAvatar(
                        name = name,
                        value = assistant.avatar,
                        avatarShape = assistant.avatarShape,
                        defaultIconName = settings.findModelProviderName(
                            assistant.chatModelId ?: settings.chatModelId
                        ),
                        avatarColor = assistant.avatarColor,
                        modifier = Modifier.size(64.dp).clearAndSetSemantics {},
                    )
                    Column(
                        Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SupportingTextGap),
                    ) {
                        MochiBlurText(
                            text = name,
                            style = MochiTheme.textStyles.titleLarge.copy(fontWeight = FontWeight.SemiBold),
                            color = MochiTheme.colorScheme.onSurface,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (assistant.description.isNotBlank()) {
                            MochiBlurText(
                                text = assistant.description,
                                style = MochiTheme.textStyles.subhead,
                                color = MochiTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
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
                    }
                    Column(Modifier.align(Alignment.Top)) { actions() }
                }
                MochiBlurCrossfade(
                    targetState = badges,
                    contentAlignment = Alignment.BottomStart,
                ) { shownBadges ->
                    if (shownBadges.isNotEmpty()) {
                        val neutral = MochiChipDefaults.colors()
                        MochiChipGroup(
                            modifier = Modifier.fillMaxWidth().padding(top = 12.dp),
                            wrap = true,
                            contentPadding = PaddingValues(0.dp),
                        ) {
                            shownBadges.forEach { badge ->
                                MochiListStatusChip(
                                    text = badge.label,
                                    icon = if (badge.icon != null) {
                                        { tint -> MochiLucideIcon(badge.icon, size = 14.dp, tint = tint) }
                                    } else null,
                                    containerColor = if (badge.current) MochiTheme.colorScheme.primary else neutral.container,
                                    contentColor = if (badge.current) MochiTheme.colorScheme.onPrimary else neutral.content,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class RoleNameplateBadge(val label: String, val icon: String? = null, val current: Boolean = false)

@Composable
private fun roleNameplateBadges(
    assistant: Assistant,
    settings: Settings,
    memoryCount: Int,
    isCurrent: Boolean,
): List<RoleNameplateBadge> {
    val tags = assistant.tags.mapNotNull { tagId -> settings.assistantTags.find { it.id == tagId } }
    return buildList {
        if (isCurrent) {
            add(RoleNameplateBadge(stringResource(R.string.assistant_page_current_assistant), "check", current = true))
        }
        if (assistant.canManageRoles) {
            add(RoleNameplateBadge(stringResource(R.string.assistant_page_supervisor), "shield-check"))
        }
        if (assistant.enableMemory) {
            add(RoleNameplateBadge(stringResource(R.string.assistant_page_memory_count, memoryCount), "brain"))
        }
        tags.take(2).forEach { add(RoleNameplateBadge(it.name)) }
        if (tags.size > 2) {
            add(RoleNameplateBadge(stringResource(R.string.assistant_page_more_tags, tags.size - 2)))
        }
    }
}
