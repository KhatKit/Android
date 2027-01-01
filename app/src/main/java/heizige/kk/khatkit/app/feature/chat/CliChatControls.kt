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
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiLucideIcon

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

/** Only structured catalog data enters these menus, never text scraped from an overlaid TUI. */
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
        if (cli == OrcaCli.Aider) {
            ComposerMenuChip(
                label = state.mode ?: mode, enabled = state.canControl,
                modifier = Modifier.semantics { contentDescription = mode },
                onOpen = dismissInput,
                options = aiderModes.map { option ->
                    MochiItem(option, checked = option.equals(state.mode, true),
                        onClick = { apply(CliControl.Mode, option) })
                },
            )
        } else MochiChip(
            label = state.mode ?: mode, selected = false, enabled = state.canControl,
            modifier = Modifier.semantics { contentDescription = mode },
            leadingIcon = { MochiLucideIcon("repeat", size = 16.dp) },
            onClick = {
                when (cli) {
                    OrcaCli.OpenCode, OrcaCli.Codex -> apply(CliControl.Mode)
                    else -> confirm = CliControl.Mode
                }
            },
        )
        val models = mutableListOf<MochiItem>()
        if (groups.isEmpty()) {
            models += MochiItem(
                stringResource(if (loading) R.string.workspace_detail_loading else R.string.agent_catalog_retry),
                enabled = !loading, onClick = ::reload,
            )
        }
        for ((provider, entries) in groups) {
            if (groups.size > 1 && provider.isNotBlank()) {
                models += MochiItem(provider, enabled = false, divider = models.isNotEmpty())
            }
            entries.forEach { choice ->
                models += MochiItem(choice.label, checked = active == choice, onClick = {
                    if (active != choice) scope.launch { chat.chooseModel(choice, selected = selected) }
                })
            }
        }
        ComposerMenuChip(
            label = active?.label ?: state.model ?: model, enabled = state.canControl,
            modifier = Modifier.widthIn(max = 136.dp).semantics { contentDescription = model },
            options = models, onOpen = dismissInput,
        )
        if (active != null && active.efforts.isNotEmpty()) {
            val efforts = if (cli == OrcaCli.OpenCode) (listOf("default") + active.efforts).distinct() else active.efforts
            ComposerMenuChip(
                label = state.effort ?: effort, enabled = state.canControl,
                modifier = Modifier.semantics { contentDescription = effort },
                onOpen = dismissInput,
                options = efforts.map { option ->
                    MochiItem(option, checked = option.equals(state.effort ?: "default", true),
                        onClick = { scope.launch { chat.chooseModel(active, option, selected) } })
                },
            )
        }
        if (cli.control(CliControl.Compact) != null) MochiChip(
            label = stringResource(R.string.chat_page_compress_context), selected = false, enabled = state.canControl,
            onClick = { confirm = CliControl.Compact },
        )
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
