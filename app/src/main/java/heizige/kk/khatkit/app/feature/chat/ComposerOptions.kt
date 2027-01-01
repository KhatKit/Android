package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.ai.core.ReasoningLevel
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.provider.ModelType
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.ai.tools.local.LocalToolOption
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.ui.components.ai.ReasoningStepSlider
import heizige.kk.khatkit.app.core.ui.components.ai.label
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.*
import ui.feice.mochi.effect.content.MochiRollText
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.theme.MochiTheme
import java.net.URI
import kotlin.uuid.Uuid

internal enum class ModelLocation(val title: Int) {
    Cloud(R.string.models_cloud), Local(R.string.models_local), Downloaded(R.string.models_downloaded),
}

internal data class ChatChoice(val model: Model, val provider: String, val location: ModelLocation)

internal fun chatChoices(providers: List<ProviderSetting>, downloaded: Set<Uuid> = emptySet()): List<ChatChoice> =
    providers.filter { it.enabled }.flatMap { provider ->
        val host = (provider as? ProviderSetting.ApiKey)?.baseUrl?.let { url ->
            runCatching { URI(url).host?.lowercase()?.removeSurrounding("[", "]") }.getOrNull()
        }
        val local = host in setOf("localhost", "::1", "10.0.2.2") || host?.startsWith("127.") == true
        provider.models.filter { it.type == ModelType.CHAT }.map { model ->
            ChatChoice(model, provider.name, when {
                model.id in downloaded -> ModelLocation.Downloaded
                local -> ModelLocation.Local
                else -> ModelLocation.Cloud
            })
        }
    }.distinctBy { it.model.id }.sortedBy { it.location }

@Composable
internal fun ModelMenuChip(
    choices: List<ChatChoice>,
    selectedId: Uuid?,
    expanded: MutableState<Boolean> = remember { mutableStateOf(false) },
    enabled: Boolean = true,
    onSelect: (Uuid) -> Unit,
) {
    val nav = LocalNavController.current
    val options = mutableListOf<MochiItem>()
    choices.forEachIndexed { index, choice ->
        val previous = choices.getOrNull(index - 1)
        if (previous?.location != choice.location || previous.provider != choice.provider) {
            val location = stringResource(choice.location.title)
            val source = if (choice.provider.isBlank()) location
                else stringResource(R.string.chat_menu_source, choice.provider, location)
            options += MochiItem(source, enabled = false, divider = index > 0)
        }
        options += MochiItem(choice.model.displayName, checked = choice.model.id == selectedId, onClick = {
            if (choice.model.id != selectedId) onSelect(choice.model.id)
        })
    }
    ComposerMenuChip(stringResource(R.string.select_model), options.ifEmpty {
        listOf(MochiItem(stringResource(R.string.chat_welcome_connect_model), onClick = { nav.navigate(Screen.SettingProvider) }))
    }, enabled, expanded)
}

internal enum class LocalAccess(val label: Int, val tools: List<LocalToolOption>) {
    Off(R.string.tools_off, emptyList()),
    Read(R.string.tools_read, listOf(LocalToolOption.TimeInfo, LocalToolOption.ScreenTime)),
    All(R.string.tools_all, LocalToolOption.ALL),
}

@Composable
internal fun AgentOptionChips(
    targets: List<Assistant>,
    settings: Settings,
    choices: List<ChatChoice>,
    enabled: Boolean = true,
    update: (Set<Uuid>, (Assistant) -> Assistant) -> Unit,
) {
    val nav = LocalNavController.current
    val capable = targets.filter { agent ->
        choices.any { it.model.id == (agent.chatModelId ?: settings.chatModelId) && ModelAbility.REASONING in it.model.abilities }
    }
    val level = capable.map { it.reasoningLevel }.distinct().singleOrNull()
    val levels = ReasoningLevel.entries
    val capableIds = capable.mapTo(mutableSetOf()) { it.id }
    key(capableIds) {
        ReasoningSliderChip(
            label = stringResource(R.string.thinking_level),
            labels = levels.map { it.label() },
            selectedIndex = level?.ordinal ?: -1,
            initialIndex = level?.ordinal ?: ReasoningLevel.AUTO.ordinal,
            enabled = enabled && capableIds.isNotEmpty(),
        ) { index ->
            update(capableIds) { it.copy(reasoningLevel = levels[index]) }
        }
    }

    val ids = targets.mapTo(mutableSetOf()) { it.id }
    var confirm by remember(ids, enabled) { mutableStateOf(false) }
    val scope = stringResource(R.string.tools_scope)
    fun apply(access: LocalAccess) = update(ids) { it.copy(localTools = access.tools) }
    val choicesByAccess = LocalAccess.entries.map { access ->
        val checked = targets.isNotEmpty() && targets.all { it.localTools.toSet() == access.tools.toSet() }
        MochiItem(stringResource(access.label), checked = checked, onClick = {
            if (!checked) {
                if (access == LocalAccess.All) confirm = true else apply(access)
            }
        })
    }
    ComposerMenuChip(
        stringResource(R.string.permission),
        listOf(MochiItem(scope, enabled = false)) + choicesByAccess +
            MochiItem(stringResource(R.string.setting_page_permissions), divider = true,
                onClick = { nav.navigate(Screen.SettingPermissions) }),
        enabled && targets.isNotEmpty(),
    )
    MochiDialog(
        visible = confirm,
        title = stringResource(R.string.tools_confirm),
        message = stringResource(R.string.tools_confirm_body, ids.size),
        onDismissRequest = { confirm = false },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(stringResource(R.string.confirm), role = MochiDialogActionRole.Destructive) {
                if (confirm && enabled) apply(LocalAccess.All)
                confirm = false
            },
        ),
    )
}

@Composable
internal fun ComposerChipRow(revealFirst: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    LaunchedEffect(revealFirst) { if (revealFirst) scroll.scrollTo(0) }
    Row(
        Modifier.fillMaxWidth().heightIn(min = 44.dp)
            .mochiScrollFadeMask(scroll, vertical = false)
            .horizontalScroll(scroll, flingBehavior = MochiScrollDefaults.flingBehavior())
            .padding(horizontal = MochiListDefaults.RowPadding),
        horizontalArrangement = Arrangement.spacedBy(MochiChipDefaults.Spacing),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

@Composable
internal fun ComposerMenuChip(
    label: String,
    options: List<MochiItem>,
    enabled: Boolean = true,
    expanded: MutableState<Boolean> = remember { mutableStateOf(false) },
    modifier: Modifier = Modifier,
    onOpen: () -> Unit = {},
) {
    val selected = options.indexOfFirst { it.checked }
    MochiDropdown(
        expanded = expanded.value && enabled,
        onExpandedChange = {
            if (it) onOpen()
            expanded.value = it
        },
        items = options.toImmutableList(),
        selectedIndex = selected,
        onItemClick = {}, // Each MochiItem owns its action, including grouped model choices.
        enabled = enabled,
        modifier = modifier.semantics(mergeDescendants = true) {
            if (selected >= 0) stateDescription = options[selected].label
        },
        colors = composerChipColors(),
        buttonMinHeight = MochiChipDefaults.Height,
        buttonPadding = MochiChipDefaults.ContentPadding,
        menuWidth = 280.dp,
    ) { ComposerChipLabel(label) }
}

@Composable
internal fun ReasoningSliderChip(
    label: String,
    labels: List<String>,
    selectedIndex: Int,
    enabled: Boolean,
    initialIndex: Int = selectedIndex.coerceAtLeast(0),
    onOpen: () -> Unit = {},
    onSelect: (Int) -> Unit,
) {
    if (labels.isEmpty()) return
    var expanded by remember(labels, selectedIndex, enabled) { mutableStateOf(false) }
    var draft by remember(labels, selectedIndex) { mutableIntStateOf(initialIndex) }
    val title = stringResource(R.string.reasoning_picker_title)
    MochiPopoverButton(
        expanded = expanded,
        onExpandedChange = {
            if (it) {
                draft = initialIndex
                onOpen()
            }
            expanded = it
        },
        enabled = enabled,
        modifier = Modifier.semantics(mergeDescendants = true) {
            contentDescription = title
            labels.getOrNull(selectedIndex)?.let { stateDescription = it }
        },
        colors = composerChipColors(),
        buttonMinHeight = MochiChipDefaults.Height,
        buttonPadding = MochiChipDefaults.ContentPadding,
        popover = {
            var forward by remember { mutableStateOf(true) }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MochiRollText(
                    text = labels[draft],
                    modifier = Modifier.weight(1f),
                    style = MochiTheme.textStyles.navTitle,
                    forward = forward,
                )
                // Dragging previews steps locally. In particular, never send intermediate CLI commands.
                MochiButton(
                    style = MochiButtonStyle.Text,
                    onClick = {
                        if (expanded && enabled && draft != selectedIndex) onSelect(draft)
                        expanded = false
                    },
                ) { Text(stringResource(R.string.confirm)) }
            }
            if (labels.size > 1) {
                ReasoningStepSlider(draft, labels[draft], labels.size) { next ->
                    if (next != draft) {
                        forward = next > draft
                        draft = next
                    }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(labels.first(), style = MochiTheme.textStyles.footnote)
                    Text(labels.last(), style = MochiTheme.textStyles.footnote)
                }
            }
        },
    ) { ComposerChipLabel(label) }
}

@Composable
private fun composerChipColors(): MochiDropdownColors {
    val chip = MochiChipDefaults.colors()
    return MochiDropdownDefaults.dropdownColors(buttonColor = chip.container, buttonContentColor = chip.content)
}

@Composable
private fun ComposerChipLabel(label: String) {
    Text(label, modifier = Modifier.widthIn(max = 160.dp), style = MochiTheme.textStyles.subhead,
        maxLines = 1, overflow = TextOverflow.Ellipsis)
    Spacer(Modifier.width(4.dp))
    MochiLucideIcon("chevron-down", size = 16.dp)
}
