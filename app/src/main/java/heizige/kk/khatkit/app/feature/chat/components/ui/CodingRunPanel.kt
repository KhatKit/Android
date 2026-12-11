package heizige.kk.khatkit.app.feature.chat.components.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.feature.chat.ChatViewModel
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeState
import heizige.kk.khatkit.app.feature.chat.data.CodingFileChange
import heizige.kk.khatkit.app.feature.chat.data.CodingRun
import heizige.kk.khatkit.app.feature.chat.data.CodingRunStatus
import heizige.kk.khatkit.app.feature.chat.data.CodingStepStatus
import heizige.kk.khatkit.app.feature.chat.data.CodingToolEvidence
import heizige.kk.khatkit.app.feature.chat.data.CodingToolState
import heizige.kk.khatkit.workspace.WorkspaceCommandRead
import heizige.kk.khatkit.workspace.WorkspaceCommandSession
import heizige.kk.khatkit.workspace.WorkspaceCommandState
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiConfirmationDialogBox
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.effect.overscroll.MochiScrollDefaults
import ui.feice.mochi.icons.MochiIonicon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListLeadingStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSectionFooter
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.theme.MochiTheme

data class CodingRunDetails(
    val runId: String? = null,
    val changes: List<CodingFileChange> = emptyList(),
    val commands: List<WorkspaceCommandSession> = emptyList(),
    val clearedCommandCount: Int? = null,
    val changesMissing: Boolean = false,
)

data class CodingChangePreview(
    val runId: String,
    val changeId: String,
    val path: String,
    val diff: String,
    val limited: Boolean,
)

/** A single compact row shares the composer's measured height; details remain in the chat. */
@Composable
fun CodingRunPanel(vm: ChatViewModel, generating: Boolean, modifier: Modifier = Modifier) {
    val run by vm.codingRun.collectAsStateWithLifecycle()
    val selected = run ?: return
    key(selected.id) {
        val sheet = rememberMochiSheetState()
        val details by vm.codingDetails.collectAsStateWithLifecycle()
        val log by vm.codingCommandLog.collectAsStateWithLifecycle()
        val changePreview by vm.codingChangePreview.collectAsStateWithLifecycle()
        val busy by vm.codingBusy.collectAsStateWithLifecycle()
        val error by vm.codingError.collectAsStateWithLifecycle()
        val conversation by vm.conversation.collectAsStateWithLifecycle()
        val hasPendingTools = conversation.currentMessages.any { message ->
            message.parts.any { it is UIMessagePart.Tool && it.isPending }
        }
        LaunchedEffect(sheet.isVisible, selected.updatedAt) {
            if (sheet.isVisible) vm.refreshCodingDetails(selected)
        }
        val completed = selected.plan.count {
            it.status == CodingStepStatus.COMPLETED || it.status == CodingStepStatus.SKIPPED
        }
        val currentStep = selected.plan.firstOrNull { it.status == CodingStepStatus.RUNNING }
        MochiListCard(modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            MochiListRow(
                title = stringResource(R.string.chat_coding_task),
                subtitle = currentStep?.title ?: selected.binding.cwd,
                value = if (selected.plan.isNotEmpty()) {
                    stringResource(R.string.chat_coding_plan_progress, completed, selected.plan.size)
                } else null,
                status = { MochiListStatusChip(text = codingStatusText(selected.status)) },
                leading = { MochiIonicon("code-slash-outline") },
                leadingStyle = MochiListLeadingStyle.Symbol,
                onClick = { sheet.show() },
                chevron = true,
            )
        }
        MochiSheet(
            state = sheet,
            onDismiss = { sheet.hide() },
        ) {
            MochiSheetHeader(
                title = stringResource(R.string.chat_coding_task),
                navigationIcon = {
                    MochiBarButton(
                        text = stringResource(R.string.chat_coding_close),
                        onClick = { sheet.hide() },
                    )
                },
            )
            MochiSheetContent(modifier = Modifier.weight(1f, fill = false), scrollable = false) {
                CodingRunDetailsContent(
                    run = selected,
                    details = details.takeIf { it.runId == selected.id } ?: CodingRunDetails(),
                    log = log?.takeIf { read ->
                        details.runId == selected.id && details.commands.any { it.id == read.session.id }
                    },
                    changePreview = changePreview?.takeIf { it.runId == selected.id },
                    busy = busy,
                    error = error,
                    canResume = selected.status.canResume && !generating && !hasPendingTools,
                    canRevert = !selected.status.isInFlight && !generating && !busy,
                    onResume = { vm.resumeCodingRun(selected) },
                    onStop = vm::stopGeneration,
                    onRefresh = { vm.refreshCodingDetails(selected) },
                    onReadLog = { sessionId, next -> vm.readCodingCommandLog(selected, sessionId, next) },
                    onRevert = { change -> vm.revertCodingChange(selected, change) },
                    onReview = { change -> vm.reviewCodingChange(selected, change) },
                    onClearFinishedLogs = { vm.clearFinishedCodingCommands(selected) },
                )
            }
        }
    }
}

@Composable
private fun CodingRunDetailsContent(
    run: CodingRun,
    details: CodingRunDetails,
    log: WorkspaceCommandRead?,
    changePreview: CodingChangePreview?,
    busy: Boolean,
    error: String?,
    canResume: Boolean,
    canRevert: Boolean,
    onResume: () -> Unit,
    onStop: () -> Unit,
    onRefresh: () -> Unit,
    onReadLog: (String, Boolean) -> Unit,
    onRevert: (CodingFileChange) -> Unit,
    onReview: (CodingFileChange) -> Unit,
    onClearFinishedLogs: () -> Unit,
) {
    val planTitle = stringResource(R.string.chat_coding_plan)
    val evidenceTitle = stringResource(R.string.chat_coding_execution_records)
    val commandsTitle = stringResource(R.string.chat_coding_commands)
    val changesTitle = stringResource(R.string.chat_coding_changes)
    val changesFooter = stringResource(R.string.chat_coding_changes_footer)
    val evidence = run.tools.filter {
        it.exitCode != null || it.failed || it.sessionId != null ||
            it.state == CodingToolState.STARTED || it.state == CodingToolState.UNKNOWN
    }
    LazyColumn(
        modifier = Modifier.fillMaxWidth().heightIn(max = 600.dp),
        contentPadding = PaddingValues(bottom = 12.dp),
        flingBehavior = MochiScrollDefaults.flingBehavior(),
    ) {
        mochiListSection(key = "scope") {
            row("goal") {
                MochiListRow(
                    title = run.goal,
                    subtitle = run.binding.cwd,
                    status = { MochiListStatusChip(text = codingStatusText(run.status)) },
                )
            }
            if (run.reason != null) {
                row("reason") {
                    MochiListRow(
                        title = stringResource(R.string.chat_coding_stop_reason),
                        subtitle = codingReasonText(run.reason),
                    )
                }
            }
            row("actions") {
                MochiListRow(
                    title = stringResource(R.string.chat_coding_execution_records),
                    value = pluralStringResource(R.plurals.chat_coding_tool_count, run.tools.size, run.tools.size),
                    trailing = {
                        when {
                            run.status.isInFlight -> MochiButton(
                                onClick = onStop, enabled = !busy, style = MochiButtonStyle.Tonal,
                            ) { Text(stringResource(R.string.stop)) }
                            canResume -> MochiButton(
                                onClick = onResume, enabled = !busy, style = MochiButtonStyle.Tonal,
                            ) { Text(stringResource(R.string.chat_coding_resume)) }
                        }
                    },
                )
            }
        }
        if (run.plan.isNotEmpty()) {
            mochiListSection(key = "plan", header = planTitle) {
                rows(run.plan, key = { it.id }) { step ->
                    MochiListRow(
                        title = step.title,
                        subtitle = step.note,
                        status = { MochiListStatusChip(text = codingStepText(step.status)) },
                    )
                }
            }
        }
        mochiListSection(key = "evidence", header = evidenceTitle) {
            if (evidence.isEmpty()) {
                row("empty") { MochiListRow(title = stringResource(R.string.chat_coding_no_checks)) }
            } else rows(evidence, key = { it.toolCallId }) { tool ->
                MochiListRow(
                    title = tool.name,
                    subtitle = codingEvidenceText(tool),
                    status = {
                        if (tool.state == CodingToolState.UNKNOWN || tool.state == CodingToolState.STARTED) {
                            MochiListStatusChip(text = stringResource(R.string.chat_coding_outcome_unknown))
                        } else if (tool.failed) {
                            MochiListStatusChip(text = stringResource(R.string.chat_coding_check_failed))
                        }
                    },
                )
            }
        }
        mochiListSection(key = "commands", header = commandsTitle) {
            row("refresh") {
                MochiListRow(
                    title = stringResource(R.string.chat_coding_refresh_records),
                    onClick = onRefresh, enabled = !busy, loading = busy,
                )
            }
            row("clear-finished") {
                ClearFinishedCommandLogsRow(enabled = !busy, onClear = onClearFinishedLogs)
            }
            details.clearedCommandCount?.let { count ->
                row("cleared-count") {
                    MochiListRow(
                        title = pluralStringResource(R.plurals.chat_coding_cleared_logs, count, count),
                    )
                }
            }
            if (details.commands.isEmpty()) {
                row("empty") { MochiListRow(title = stringResource(R.string.chat_coding_no_commands)) }
            } else rows(details.commands, key = { it.id }) { command ->
                MochiListRow(
                    title = command.command.take(512),
                    subtitle = command.exitCode?.let { stringResource(R.string.chat_coding_exit_code, it) }
                        ?: stringResource(R.string.chat_coding_no_exit_code),
                    status = { MochiListStatusChip(text = codingCommandText(command.state)) },
                    onClick = { onReadLog(command.id, false) },
                    chevron = true,
                    enabled = !busy,
                )
            }
        }
        if (log != null) {
            item(key = "command-log:${log.session.id}") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    CommandLogText(stringResource(R.string.chat_coding_stdout), log.stdout)
                    CommandLogText(stringResource(R.string.chat_coding_stderr), log.stderr)
                    if (log.session.truncated) {
                        MochiListSectionFooter(stringResource(R.string.chat_coding_log_truncated))
                    }
                    MochiButton(
                        onClick = { onReadLog(log.session.id, true) },
                        enabled = !busy,
                        style = MochiButtonStyle.Tonal,
                    ) {
                        Text(stringResource(
                            if (log.hasMore) R.string.chat_coding_read_more else R.string.chat_coding_refresh_log,
                        ))
                    }
                }
            }
        }
        mochiListSection(key = "changes", header = changesTitle, footer = changesFooter) {
            if (details.changes.isEmpty()) {
                row("empty") {
                    MochiListRow(title = stringResource(
                        if (details.changesMissing) R.string.chat_coding_changes_missing else R.string.chat_coding_no_changes,
                    ))
                }
            } else rows(details.changes, key = { it.id }) { change ->
                CodingChangeRow(
                    change = change,
                    enabled = canRevert,
                    onRevert = { onRevert(change) },
                    onReview = { onReview(change) },
                    reviewEnabled = !busy,
                )
            }
            if (details.changesMissing && details.changes.isNotEmpty()) {
                row("missing") {
                    MochiListRow(title = stringResource(R.string.chat_coding_changes_missing))
                }
            }
        }
        if (changePreview != null) {
            item(key = "change-preview:${changePreview.changeId}") {
                Column {
                    CommandLogText(changePreview.path, changePreview.diff)
                    if (changePreview.limited) {
                        MochiListSectionFooter(stringResource(R.string.chat_coding_diff_limited))
                    } else if (changePreview.diff.isBlank()) {
                        MochiListSectionFooter(stringResource(R.string.chat_coding_diff_empty))
                    }
                }
            }
        }
        if (error != null) {
            item(key = "error") {
                MochiListSectionFooter(error, color = MochiTheme.colorScheme.error)
            }
        }
    }
}

@Composable
private fun ClearFinishedCommandLogsRow(enabled: Boolean, onClear: () -> Unit) {
    var confirming by rememberSaveable { mutableStateOf(false) }
    MochiListRow(
        title = stringResource(R.string.chat_coding_clear_logs),
        subtitle = stringResource(R.string.chat_coding_clear_logs_scope),
        trailing = {
            MochiConfirmationDialogBox(
                expanded = confirming,
                onExpandedChange = { confirming = it },
                title = stringResource(R.string.chat_coding_clear_logs),
                message = stringResource(R.string.chat_coding_clear_logs_message),
                enabled = enabled,
                actions = persistentListOf(
                    MochiDialogAction(
                        label = stringResource(R.string.chat_coding_clear_logs),
                        role = MochiDialogActionRole.Destructive,
                        enabled = enabled,
                        onClick = onClear,
                    ),
                ),
                buttonMinHeight = 44.dp,
                buttonPadding = PaddingValues(10.dp),
            ) {
                MochiIonicon(
                    "trash-outline",
                    size = 24.dp,
                    contentDescription = stringResource(R.string.chat_coding_clear_logs),
                )
            }
        },
    )
}

@Composable
private fun CodingChangeRow(
    change: CodingFileChange,
    enabled: Boolean,
    onRevert: () -> Unit,
    onReview: () -> Unit,
    reviewEnabled: Boolean,
) {
    var confirming by rememberSaveable(change.id) { mutableStateOf(false) }
    MochiListRow(
        title = change.path,
        subtitle = stringResource(
            R.string.chat_coding_change_hashes, change.beforeSha256.take(12), change.afterSha256.take(12),
        ),
        status = { MochiListStatusChip(text = codingChangeText(change.state)) },
        onClick = onReview,
        enabled = reviewEnabled,
        chevron = true,
        trailing = if (change.state == CodingChangeState.APPLIED) ({
            MochiConfirmationDialogBox(
                expanded = confirming,
                onExpandedChange = { confirming = it },
                title = stringResource(R.string.chat_coding_revert),
                message = stringResource(R.string.chat_coding_revert_message, change.path),
                enabled = enabled,
                actions = persistentListOf(
                    MochiDialogAction(
                        label = stringResource(R.string.chat_coding_revert),
                        role = MochiDialogActionRole.Destructive,
                        enabled = enabled,
                        onClick = onRevert,
                    ),
                ),
                buttonMinHeight = 44.dp,
                buttonPadding = PaddingValues(10.dp),
            ) {
                MochiIonicon(
                    "arrow-undo-outline",
                    size = 24.dp,
                    contentDescription = stringResource(R.string.chat_coding_revert),
                )
            }
        }) else null,
    )
}

@Composable
private fun CommandLogText(title: String, content: String) {
    if (content.isBlank()) return
    Column(modifier = Modifier.padding(MochiListDefaults.RowPadding)) {
        MochiBlurText(title, style = MochiTheme.textStyles.navTitle)
        SelectionContainer {
            Text(
                content,
                style = MochiTheme.textStyles.footnote.copy(fontFamily = FontFamily.Monospace),
                color = MochiTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun codingStatusText(status: CodingRunStatus): String = stringResource(when (status) {
    CodingRunStatus.RUNNING -> R.string.chat_coding_running
    CodingRunStatus.WAITING_APPROVAL -> R.string.chat_coding_waiting_approval
    CodingRunStatus.WAITING_USER -> R.string.chat_coding_waiting_user
    CodingRunStatus.PAUSED -> R.string.chat_coding_paused
    CodingRunStatus.CANCELLED -> R.string.chat_coding_cancelled
    CodingRunStatus.INTERRUPTED -> R.string.chat_coding_interrupted
    CodingRunStatus.FAILED -> R.string.chat_coding_failed
    CodingRunStatus.COMPLETED -> R.string.chat_coding_completed
})

@Composable
private fun codingStepText(status: CodingStepStatus): String = stringResource(when (status) {
    CodingStepStatus.PENDING -> R.string.chat_coding_step_pending
    CodingStepStatus.RUNNING -> R.string.chat_coding_running
    CodingStepStatus.COMPLETED -> R.string.chat_coding_step_completed
    CodingStepStatus.SKIPPED -> R.string.chat_coding_step_skipped
    CodingStepStatus.FAILED -> R.string.chat_coding_failed
})

@Composable
private fun codingCommandText(status: WorkspaceCommandState): String = stringResource(when (status) {
    WorkspaceCommandState.RUNNING -> R.string.chat_coding_running
    WorkspaceCommandState.EXITED -> R.string.chat_coding_command_exited
    WorkspaceCommandState.TIMED_OUT -> R.string.chat_coding_command_timeout
    WorkspaceCommandState.CANCELLED -> R.string.chat_coding_cancelled
    WorkspaceCommandState.INTERRUPTED -> R.string.chat_coding_interrupted
})

@Composable
private fun codingChangeText(status: CodingChangeState): String = stringResource(when (status) {
    CodingChangeState.PREPARED -> R.string.chat_coding_change_prepared
    CodingChangeState.APPLIED -> R.string.chat_coding_change_applied
    CodingChangeState.REVERTED -> R.string.chat_coding_change_reverted
    CodingChangeState.CONFLICT -> R.string.chat_coding_change_conflict
    CodingChangeState.UNKNOWN -> R.string.chat_coding_outcome_unknown
})

@Composable
private fun codingEvidenceText(tool: CodingToolEvidence): String = when {
    tool.exitCode != null -> stringResource(R.string.chat_coding_exit_code, tool.exitCode)
    tool.state == CodingToolState.NOT_STARTED -> stringResource(R.string.chat_coding_not_started)
    tool.state == CodingToolState.STARTED || tool.state == CodingToolState.UNKNOWN ->
        stringResource(R.string.chat_coding_outcome_unknown)
    tool.sessionId != null -> stringResource(R.string.chat_coding_command_session, tool.sessionId)
    tool.failed -> stringResource(R.string.chat_coding_check_failed)
    else -> stringResource(R.string.chat_coding_no_exit_code)
}

@Composable
private fun codingReasonText(reason: String): String = stringResource(when (reason) {
    "step_limit" -> R.string.chat_coding_reason_step_limit
    "execution_outcome_unknown", "execution_interrupted" -> R.string.chat_coding_reason_unknown
    "plan_incomplete" -> R.string.chat_coding_reason_plan
    "commands_stopped_before_finish" -> R.string.chat_coding_reason_commands
    "waiting_approval" -> R.string.chat_coding_waiting_approval
    "user_stopped", "cancelled" -> R.string.chat_coding_cancelled
    "finished" -> R.string.chat_coding_reason_finished
    else -> R.string.chat_coding_reason_review
})
