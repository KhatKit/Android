package heizige.kk.khatkit.app.feature.chat

import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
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
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.uikit.mochi.rememberKkReduceMotion
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.*
import ui.feice.mochi.effect.mask.mochiScrollFadeMask
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.theme.MochiTheme
import java.net.URI
import kotlin.uuid.Uuid

private val OptionHeight = 44.dp
private val menuTiming = tween<Float>(durationMillis = 120)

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
    val options = choices.mapIndexed { index, choice ->
        val heading = if (choices.getOrNull(index - 1)?.location != choice.location)
            stringResource(choice.location.title) else null
        ChipOption(choice.model.displayName, choice.model.id == selectedId, heading, choice.provider) {
            if (choice.model.id != selectedId) onSelect(choice.model.id)
        }
    }
    ComposerMenuChip(stringResource(R.string.select_model), options.ifEmpty {
        listOf(ChipOption(stringResource(R.string.chat_welcome_connect_model)) { nav.navigate(Screen.SettingProvider) })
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
    val levels = listOf(
        ReasoningLevel.OFF to R.string.reasoning_off, ReasoningLevel.AUTO to R.string.reasoning_auto,
        ReasoningLevel.LOW to R.string.reasoning_light, ReasoningLevel.MEDIUM to R.string.reasoning_medium,
        ReasoningLevel.HIGH to R.string.reasoning_heavy, ReasoningLevel.XHIGH to R.string.reasoning_xhigh,
        ReasoningLevel.MAX to R.string.reasoning_max,
    )
    ComposerMenuChip(stringResource(R.string.thinking_level), levels.map { (value, title) ->
        ChipOption(stringResource(title), value == level) {
            update(capable.mapTo(mutableSetOf()) { it.id }) { it.copy(reasoningLevel = value) }
        }
    }, enabled && capable.isNotEmpty())

    val ids = targets.mapTo(mutableSetOf()) { it.id }
    var confirm by remember(ids, enabled) { mutableStateOf(false) }
    val scope = stringResource(R.string.tools_scope)
    fun apply(access: LocalAccess) = update(ids) { it.copy(localTools = access.tools) }
    val choicesByAccess = LocalAccess.entries.map { access ->
        val checked = targets.isNotEmpty() && targets.all { it.localTools.toSet() == access.tools.toSet() }
        ChipOption(stringResource(access.label), checked, if (access == LocalAccess.Off) scope else null) {
            if (!checked) {
                if (access == LocalAccess.All) confirm = true else apply(access)
            }
        }
    }
    ComposerMenuChip(stringResource(R.string.permission), choicesByAccess +
        ChipOption(stringResource(R.string.setting_page_permissions), heading = stringResource(R.string.app_name)) {
            nav.navigate(Screen.SettingPermissions)
        }, enabled && targets.isNotEmpty())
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
        Modifier.fillMaxWidth().heightIn(min = OptionHeight)
            .mochiScrollFadeMask(scroll, vertical = false)
            .horizontalScroll(scroll, flingBehavior = MochiScrollDefaults.flingBehavior())
            .padding(horizontal = MochiListDefaults.RowPadding),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

internal data class ChipOption(
    val label: String,
    val checked: Boolean = false,
    val heading: String? = null,
    val detail: String? = null,
    val select: () -> Unit,
)

@Composable
internal fun ComposerMenuChip(
    label: String,
    options: List<ChipOption>,
    enabled: Boolean = true,
    expanded: MutableState<Boolean> = remember { mutableStateOf(false) },
) {
    val scheme = MochiTheme.colorScheme
    val current = options.singleOrNull { it.checked }?.label
    val active = current != null || expanded.value
    val motion = MochiTheme.motionScheme.menu
    val reduce = rememberKkReduceMotion()
    val timing = if (reduce) snap<Float>() else menuTiming
    MochiPopoverButton(
        expanded = expanded.value && enabled,
        onExpandedChange = { expanded.value = it },
        enabled = enabled,
        modifier = Modifier.semantics(mergeDescendants = true) {
            if (current != null) stateDescription = current
            if (!enabled) disabled()
        },
        colors = MochiDropdownDefaults.dropdownColors(
            buttonColor = if (active) scheme.primaryContainer else scheme.surfaceContainerHigh,
            buttonContentColor = if (active) scheme.onPrimaryContainer else scheme.onSurface,
        ),
        behavior = MochiDropdownDefaults.behavior(align = MochiAlign.Start, liquidCover = false),
        motion = motion.copy(openSpatial = timing, closeSpatial = timing, openEffects = timing, closeEffects = timing),
        buttonMinHeight = 32.dp, buttonPadding = PaddingValues(horizontal = 12.dp),
        width = 272.dp, contentPadding = PaddingValues(0.dp),
        popover = {
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = OptionHeight * 6.5f),
                flingBehavior = MochiScrollDefaults.flingBehavior(),
            ) {
                options.forEachIndexed { index, item ->
                    item.heading?.let { heading ->
                        item("heading-$index") {
                            Text(heading, style = MochiTheme.textStyles.footnote, color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = MochiListDefaults.RowPadding, vertical = 8.dp))
                        }
                    }
                    item("option-$index") {
                        MochiSurface(
                            onClick = {
                                if (expanded.value) {
                                    expanded.value = false
                                    item.select()
                                }
                            },
                            modifier = Modifier.semantics { selected = item.checked },
                            color = Color.Transparent, shape = MochiTheme.shapes.small,
                        ) {
                            Row(Modifier.fillMaxWidth().heightIn(min = OptionHeight).padding(horizontal = MochiListDefaults.RowPadding),
                                verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(item.label, maxLines = 1, overflow = TextOverflow.Ellipsis,
                                        style = MochiTheme.textStyles.subhead)
                                    item.detail?.let { Text(it, style = MochiTheme.textStyles.labelMedium,
                                        color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                                }
                                if (item.checked) MochiLucideIcon("check", tint = scheme.primary, size = 20.dp)
                            }
                        }
                    }
                }
            }
        },
    ) {
        Text(label, style = MochiTheme.textStyles.footnote, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(4.dp))
        MochiLucideIcon("chevron-down", size = 16.dp)
    }
}
