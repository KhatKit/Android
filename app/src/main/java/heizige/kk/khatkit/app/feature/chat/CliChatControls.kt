package heizige.kk.khatkit.app.feature.chat

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.app.core.ui.icons.settings.tune
import heizige.kk.khatkit.app.feature.orca.data.CliControl
import heizige.kk.khatkit.app.feature.orca.data.OrcaCli
import heizige.kk.khatkit.app.feature.orca.data.aiderModes
import heizige.kk.khatkit.app.feature.orca.data.control
import heizige.kk.khatkit.app.feature.orca.helper.CliModel
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalChatSession
import heizige.kk.khatkit.app.feature.workspace.helper.TerminalChatState
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.launch
import ui.feice.mochi.basic.MochiChip
import ui.feice.mochi.basic.MochiChipGroup
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSheetState
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows

private enum class Panel { Models, Modes, Efforts }

@Composable
internal fun CliChoiceSheet(state: MochiSheetState, title: String, choices: LazyListScope.() -> Unit) {
    PrimaryBottomSheet(
        state = state, title = title, imageVector = tune, onDismiss = {}, scrollable = false,
    ) { _ ->
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            flingBehavior = MochiScrollDefaults.flingBehavior(),
            content = choices,
        )
    }
}

/** Only structured catalog data enters this sheet, never text scraped from an overlaid TUI. */
@Composable
internal fun CliChatControls(
    chat: TerminalChatSession,
    state: TerminalChatState,
    selected: () -> Boolean,
    dismissInput: () -> Unit,
    loadModels: suspend (OrcaCli) -> List<CliModel>,
) {
    val cli = chat.cli ?: return
    val scope = rememberCoroutineScope()
    val mode = stringResource(R.string.agent_switch_mode)
    val model = stringResource(R.string.model_list_select_model)
    val effort = stringResource(R.string.reasoning_picker_title)
    val sheet = rememberMochiSheetState()
    var panel by remember(chat) { mutableStateOf(Panel.Models) }
    var confirm by remember(chat) { mutableStateOf<CliControl?>(null) }
    var catalog by remember(chat) { mutableStateOf(chat.models) }
    var loading by remember(chat) { mutableStateOf(false) }
    fun reload() {
        if (loading) return
        loading = true
        scope.launch {
            try {
                catalog = loadModels(cli)
                chat.setModels(catalog)
            } finally { loading = false }
        }
    }
    LaunchedEffect(chat) { if (catalog.isEmpty()) reload() }
    val groups = remember(catalog) { catalog.groupBy { it.provider } }
    val active = remember(state.model, state.modelId, catalog) {
        catalog.singleOrNull { it.id == state.modelId } ?: catalog.singleOrNull { it.label == state.model || it.id == state.model }
    }
    fun show(target: Panel) {
        dismissInput()
        panel = target
        if (target == Panel.Models && catalog.isEmpty()) reload()
        sheet.show()
    }
    fun apply(action: CliControl, value: String? = null) {
        dismissInput()
        scope.launch { chat.control(action, value, selected) }
    }
    MochiChipGroup(modifier = Modifier.fillMaxWidth()) {
        if (state.busy) MochiChip(
            label = stringResource(R.string.stop), selected = false,
            leadingIcon = { MochiLucideIcon("square", size = 16.dp) },
            onClick = { apply(CliControl.Stop) }, enabled = !state.sending,
        )
        MochiChip(
            label = state.mode ?: mode, selected = false, enabled = state.canControl,
            modifier = Modifier.semantics { contentDescription = mode },
            leadingIcon = { MochiLucideIcon("repeat", size = 16.dp) },
            onClick = {
                when (cli) {
                    OrcaCli.OpenCode, OrcaCli.Codex -> apply(CliControl.Mode)
                    OrcaCli.Aider -> show(Panel.Modes)
                    else -> confirm = CliControl.Mode
                }
            },
        )
        MochiChip(
            label = active?.label ?: state.model ?: model, selected = false, enabled = state.canControl,
            modifier = Modifier.widthIn(max = 136.dp).semantics { contentDescription = model },
            leadingIcon = { MochiLucideIcon("cpu", size = 16.dp) },
            onClick = { show(Panel.Models) },
        )
        if (!active?.efforts.isNullOrEmpty()) MochiChip(
            label = state.effort ?: effort,
            leadingIcon = if (state.effort != null) ({ MochiLucideIcon("brain", size = 16.dp) }) else null,
            modifier = Modifier.semantics { contentDescription = effort },
            selected = false, enabled = state.canControl, onClick = { show(Panel.Efforts) },
        )
        if (cli.control(CliControl.Compact) != null) MochiChip(
            label = stringResource(R.string.chat_page_compress_context), selected = false, enabled = state.canControl,
            onClick = { confirm = CliControl.Compact },
        )
    }
    CliChoiceSheet(
        state = sheet,
        title = when (panel) { Panel.Models -> model; Panel.Modes -> mode; Panel.Efforts -> effort },
    ) {
        when (panel) {
            Panel.Models -> {
                if (groups.isEmpty()) item {
                    MochiListSection {
                        MochiListRow(
                            title = stringResource(if (loading) R.string.workspace_detail_loading else R.string.agent_catalog_retry),
                            enabled = !loading, loading = loading, onClick = ::reload,
                        )
                    }
                }
                for ((provider, entries) in groups) {
                    mochiListSection(key = "models:$provider", header = provider.takeIf { it.isNotBlank() && groups.size > 1 }) {
                        rows(entries, key = { it.id }) { choice ->
                            MochiListRow(
                                title = choice.label, enabled = state.canControl,
                                selected = active == choice, checked = active == choice,
                                onClick = {
                                    sheet.hide()
                                    if (active != choice) scope.launch { chat.chooseModel(choice, selected = selected) }
                                },
                            )
                        }
                    }
                }
            }
            Panel.Modes, Panel.Efforts -> item {
                val modes = panel == Panel.Modes
                val options = when {
                    modes -> aiderModes
                    cli == OrcaCli.OpenCode -> (listOf("default") + active?.efforts.orEmpty()).distinct()
                    else -> active?.efforts.orEmpty()
                }
                MochiListSection {
                    for (option in options) {
                        val current = if (modes) state.mode else state.effort ?: "default"
                        MochiListRow(
                            title = option, enabled = state.canControl,
                            selected = option.equals(current, true), checked = option.equals(current, true),
                            onClick = {
                                sheet.hide()
                                if (modes) apply(CliControl.Mode, option)
                                else if (active != null) scope.launch { chat.chooseModel(active, option, selected) }
                            },
                        )
                    }
                }
            }
        }
    }
    val action = confirm
    MochiDialog(
        visible = action != null,
        title = if (action == CliControl.Mode) mode else stringResource(R.string.chat_page_compress_context),
        message = stringResource(if (action == CliControl.Mode) R.string.agent_mode_hint else R.string.agent_compact_hint),
        onDismissRequest = { confirm = null },
        actions = persistentListOf(
            MochiDialogAction(stringResource(R.string.common_cancel), role = MochiDialogActionRole.Cancel),
            MochiDialogAction(
                stringResource(R.string.common_confirm), role = MochiDialogActionRole.Primary,
                enabled = state.canControl, onClick = { if (action != null) apply(action) },
            ),
        ),
    )
}
