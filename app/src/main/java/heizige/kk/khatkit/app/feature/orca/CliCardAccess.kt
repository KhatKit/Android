package heizige.kk.khatkit.app.feature.orca

import androidx.compose.runtime.*
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.tools.KhatKitToolProvider
import heizige.kk.khatkit.app.core.ui.components.ui.PrimaryBottomSheet
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeState
import heizige.kk.khatkit.app.feature.chat.data.CodingFileChange
import heizige.kk.khatkit.app.feature.orca.helper.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import ui.feice.mochi.icons.rememberMochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

@Composable
internal fun CliCardAccess(
    manager: CliSessionManager, workspace: String, agent: String,
    dismiss: () -> Unit, start: (CliCardGrant?) -> Unit,
) {
    var enabled by remember { mutableStateOf(false) }
    var cloud by remember { mutableStateOf(false) }
    val selected = remember { mutableStateMapOf<String, String>() }
    val choices by produceState<List<KhatKitToolProvider.CliCardChoice>?>(null, enabled) {
        if (!enabled) return@produceState
        value = try { manager.cards.provider.cliCards() }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) { emptyList() }
    }
    PrimaryBottomSheet(
        imageVector = rememberMochiLucideIcon("shield"),
        visible = true, title = stringResource(R.string.agent_workspace_agent, workspace, cliDisplayName(agent)),
        confirmText = stringResource(R.string.agent_page_start), onDismiss = dismiss,
        onConfirm = {
            start(if (enabled && (cloud || selected.isNotEmpty())) CliCardGrant(selected.toMap(), cloud) else null)
        },
    ) {
        MochiListSection {
            MochiListRow(title = stringResource(R.string.agent_cards_allow),
                subtitle = stringResource(R.string.agent_cards_scope), checked = enabled, selected = enabled,
                onClick = { enabled = !enabled })
            if (enabled) MochiListRow(title = stringResource(R.string.agent_cards_cloud), checked = cloud,
                selected = cloud, onClick = { cloud = !cloud })
        }
        if (enabled) MochiListSection {
            if (choices == null) MochiListRow(title = stringResource(R.string.agent_page_scanning), loading = true)
            for (choice in choices.orEmpty()) {
                val name = choice.spec.name
                val checked = selected[name] == choice.pin
                MochiListRow(title = name, value = choice.spec.card?.manifest?.version?.toString(),
                    subtitle = choice.descriptor.description, checked = checked, selected = checked,
                    onClick = { if (checked) selected.remove(name) else selected[name] = choice.pin })
            }
        }
    }
}

@Composable
internal fun CliCardControls(session: CliChatSession, selected: () -> Boolean) {
    val host = session.cardHost ?: return
    val execution = session.execution ?: return
    val pending by host.pending.collectAsStateWithLifecycle()
    val changes by execution.edits.collectAsStateWithLifecycle()
    val scope = rememberCoroutineScope()
    var review by remember(session) { mutableStateOf<CodingFileChange?>(null) }
    var conflict by remember(session) { mutableStateOf(false) }
    var list by remember(session) { mutableStateOf(false) }
    val request = pending
    if (request != null) key(request) {
        var shown by remember { mutableStateOf(selected()) }
        MochiListSection {
            MochiListRow(title = request.tool, subtitle = stringResource(R.string.workspace_detail_tool_approval),
                chevron = true, onClick = { shown = true })
        }
        PrimaryBottomSheet(visible = shown, title = request.tool,
            imageVector = rememberMochiLucideIcon("shield"),
            confirmText = stringResource(R.string.approval_allow_once),
            onConfirm = { if (selected()) host.decide(request, true) },
            onDismiss = { shown = false }) {
            MochiListSection {
                MochiListRow(title = session.agent, value = request.native, subtitle = request.owner.workspace)
                MochiListRow(title = stringResource(R.string.approval_deny), onClick = {
                    if (selected()) host.decide(request, false)
                })
            }
            ui.feice.mochi.basic.Text(request.input.toString())
        }
    }
    if (changes.isEmpty()) return
    val title = stringResource(R.string.chat_coding_changes)
    MochiListSection {
        MochiListRow(title = title, value = changes.size.toString(), chevron = true, onClick = { list = true })
    }
    PrimaryBottomSheet(visible = list, title = title, imageVector = rememberMochiLucideIcon("files"),
        onDismiss = { list = false }) {
        MochiListSection {
            if (conflict) MochiListRow(title = stringResource(R.string.agent_cards_revert_failed))
            changes.forEach { change ->
                MochiListRow(title = change.path, value = change.state.name,
                    enabled = change.state == CodingChangeState.APPLIED,
                    onClick = { review = change })
            }
        }
    }
    review?.let { change ->
        PrimaryBottomSheet(visible = true, title = stringResource(R.string.chat_coding_revert),
            imageVector = rememberMochiLucideIcon("undo-2"),
            confirmText = stringResource(R.string.confirm), onDismiss = { review = null }, onConfirm = {
                review = null
                if (selected()) scope.launch {
                    conflict = false
                    try { execution.revert(change) }
                    catch (e: CancellationException) { throw e }
                    catch (_: Exception) { conflict = true }
                }
            }) { ui.feice.mochi.basic.Text(change.path) }
    }
}
