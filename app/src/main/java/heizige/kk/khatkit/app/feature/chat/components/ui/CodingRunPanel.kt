package heizige.kk.khatkit.app.feature.chat.components.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.text.selection.SelectionContainer
import ui.feice.mochi.basic.Text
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
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.tools.AgentSetup
import heizige.kk.khatkit.app.feature.chat.helper.setup
import heizige.kk.khatkit.app.feature.chat.ChatViewModel
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeState
import heizige.kk.khatkit.app.feature.chat.data.CodingFileChange
import heizige.kk.khatkit.app.feature.chat.data.CodingRun
import heizige.kk.khatkit.app.feature.chat.data.CodingRunStatus
import heizige.kk.khatkit.app.feature.chat.data.CodingStepStatus
import heizige.kk.khatkit.app.feature.chat.data.CodingToolEvidence
import heizige.kk.khatkit.app.feature.chat.data.CodingToolState
import heizige.kk.khatkit.app.feature.chat.data.CodingVerification
import heizige.kk.khatkit.app.feature.chat.data.CodingVerificationStatus
import heizige.kk.khatkit.app.feature.chat.data.VerificationAttempt
import heizige.kk.khatkit.app.feature.chat.data.VerificationCheck
import heizige.kk.khatkit.app.feature.chat.data.VerificationKind
import heizige.kk.khatkit.app.feature.chat.data.VerificationTarget
import heizige.kk.khatkit.app.feature.chat.helper.hasActivePendingTools
import heizige.kk.khatkit.app.feature.chat.helper.AgentStatus
import heizige.kk.khatkit.app.feature.chat.helper.showProgress
import heizige.kk.khatkit.app.feature.chat.helper.selectsCodingTask
import heizige.kk.khatkit.workspace.WorkspaceCommandRead
import heizige.kk.khatkit.workspace.WorkspaceCommandSession
import heizige.kk.khatkit.workspace.WorkspaceCommandState
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiConfirmationDialogBox
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiSheet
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
import androidx.compose.foundation.layout.fillMaxSize
import heizige.kk.khatkit.uikit.mochi.KkSheetHeader
import heizige.kk.khatkit.uikit.mochi.KkSheetScaffold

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
fun CodingRunPanel(vm: ChatViewModel, generating: Boolean, onHide: (String) -> Unit, modifier: Modifier = Modifier) {
    val run by vm.codingRun.collectAsStateWithLifecycle()
    val conversation by vm.conversation.collectAsStateWithLifecycle()
    val selected = run?.takeIf { conversation.selectsCodingTask(it.binding) }
    val task by vm.agentTask.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val assistantId = conversation.assistantId.takeIf { id -> settings.assistants.any { it.id == id } }?.toString()
    val active = task?.takeIf { it.state == "running" && generating && conversation.groupConfig == null &&
        (selected?.id != null && selected.id == it.codingRun ||
            it.codingRun == null && it.showProgress(AgentStatus.RUNNING)) &&
        conversation.currentMessages.lastOrNull { m -> m.role == heizige.kk.khatkit.ai.core.MessageRole.USER }
            ?.id.toString() == it.branch }
    if (active != null && vm.inputState.messageContent.isEmpty() && vm.inputState.editingMessage == null) {
        val text = vm.inputState.textContent.text.toString()
        if (text.isNotBlank() && text.length <= 4096 && active.amendments.size < 16 &&
            text.length + active.amendments.sumOf { it.length } <= 8192) {
            ui.feice.mochi.basic.MochiChipGroup(modifier = Modifier.fillMaxWidth()) {
                ui.feice.mochi.basic.MochiChip(label = stringResource(R.string.chat_agent_amend_goal),
                    selected = false, onClick = { vm.amendGoal(active.branch, text) })
            }
        }
    }
    if (selected == null) {
        val current = task ?: return
        if (current.codingRun != null || conversation.groupConfig != null ||
            conversation.currentMessages.lastOrNull { it.role == heizige.kk.khatkit.ai.core.MessageRole.USER }
                ?.id.toString() != current.branch) return
        val pending = if (conversation.hasActivePendingTools()) {
            conversation.currentMessages.last().getTools().filter { it.isPending }.map { it.toolName }
        } else emptyList()
        key(conversation.assistantId, current.branch) {
            AgentTaskPanel(current, generating, pending, modifier, assistantId, onHide = { onHide(current.branch) }) { stop ->
                vm.controlAgent(current, stop)
            }
        }
        return
    }
    key(selected.id) {
        val sheet = rememberMochiSheetState()
        val details by vm.codingDetails.collectAsStateWithLifecycle()
        val log by vm.codingCommandLog.collectAsStateWithLifecycle()
        val changePreview by vm.codingChangePreview.collectAsStateWithLifecycle()
        val busy by vm.codingBusy.collectAsStateWithLifecycle()
        val error by vm.codingError.collectAsStateWithLifecycle()
        val conversation by vm.conversation.collectAsStateWithLifecycle()
        val hasPendingTools = conversation.hasActivePendingTools()
        LaunchedEffect(sheet.isVisible, selected.updatedAt) { if (sheet.isVisible) vm.refreshCodingDetails(selected) }
        val completed = selected.plan.count { it.status == CodingStepStatus.COMPLETED || it.status == CodingStepStatus.SKIPPED }
        val currentStep = selected.plan.firstOrNull { it.status == CodingStepStatus.RUNNING }
        MochiListCard(modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            MochiListRow(
                title = stringResource(R.string.chat_coding_task),
                subtitle = currentStep?.title ?: selected.binding.cwd,
                value =
                    if (selected.plan.isNotEmpty()) {
                        stringResource(R.string.chat_coding_plan_progress, completed, selected.plan.size)
                    } else null,
                status = {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        MochiListStatusChip(text = codingStatusText(selected.status))
                        MochiListStatusChip(text = codingVerificationStatusText(selected.verification.status))
                    }
                },
                leading = { MochiIonicon("code-slash-outline") },
                leadingStyle = MochiListLeadingStyle.Symbol,
                onClick = { sheet.show() },
                trailing = { HideTaskButton { onHide(selected.binding.branchId) } },
            )
        }
        MochiSheet(state = sheet, onDismiss = { sheet.hide() }) {
            KkSheetScaffold(
                header = { KkSheetHeader(title = stringResource(R.string.chat_coding_task)) },
                onDismiss = { sheet.hide() },
                modifier = Modifier.weight(1f, fill = false),
                scrollable = false,
            ) {
                CodingRunDetailsContent(
                    run = selected,
                    setup = task?.takeIf {
                        !generating && !busy && !hasPendingTools && assistantId == selected.binding.assistantId &&
                            it.codingRun == selected.id && it.branch == selected.binding.branchId
                    }?.setup(),
                    dismiss = sheet::hide,
                    details = details.takeIf { it.runId == selected.id } ?: CodingRunDetails(),
                    log = log?.takeIf { read -> details.runId == selected.id && details.commands.any { it.id == read.session.id } },
                    changePreview = changePreview?.takeIf { it.runId == selected.id },
                    busy = busy,
                    error = error,
                    canResume = selected.status.canResume && !generating && !hasPendingTools,
                    canRevert = !selected.status.isInFlight && !generating && !busy,
                    onResume = { vm.resumeCodingRun(selected) },
                    onStop = { vm.stopCodingRun(selected) },
                    onRefresh = { vm.refreshCodingDetails(selected) },
                    onReadLog = { sessionId, next -> vm.readCodingCommandLog(selected, sessionId, next) },
                    onStopCommand = { sessionId -> vm.stopCodingCommand(selected, sessionId) },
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
    setup: AgentSetup?,
    dismiss: () -> Unit,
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
    onStopCommand: (String) -> Unit,
    onRevert: (CodingFileChange) -> Unit,
    onReview: (CodingFileChange) -> Unit,
    onClearFinishedLogs: () -> Unit,
) {
    val planTitle = stringResource(R.string.chat_coding_plan)
    val evidenceTitle = stringResource(R.string.chat_coding_execution_records)
    val commandsTitle = stringResource(R.string.chat_coding_commands)
    val changesTitle = stringResource(R.string.chat_coding_changes)
    val changesFooter = stringResource(R.string.chat_coding_changes_footer)
    val verificationTitle = stringResource(R.string.chat_coding_verification_section)
    val evidence =
        run.tools.filter {
            it.exitCode != null ||
                it.failed ||
                it.sessionId != null ||
                it.state == CodingToolState.STARTED ||
                it.state == CodingToolState.UNKNOWN
        }
    val verificationChecks = run.verification.checks
    val verificationStatus = run.verification.status
    LazyColumn(modifier = Modifier.fillMaxSize(), flingBehavior = MochiScrollDefaults.flingBehavior()) {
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
                    MochiListRow(title = stringResource(R.string.chat_coding_stop_reason), subtitle = codingReasonText(run.reason))
                }
            }
            if (setup != null) row("setup") { AgentSetupRow(setup, run.binding.assistantId, dismiss) }
            row("actions") {
                MochiListRow(
                    title = stringResource(R.string.chat_coding_execution_records),
                    value = pluralStringResource(R.plurals.chat_coding_tool_count, run.tools.size, run.tools.size),
                    trailing = {
                        when {
                            run.status.isInFlight ->
                                MochiButton(onClick = onStop, enabled = !busy, style = MochiButtonStyle.Tonal) {
                                    Text(stringResource(R.string.stop))
                                }
                            canResume ->
                                MochiButton(onClick = onResume, enabled = !busy, style = MochiButtonStyle.Tonal) {
                                    Text(stringResource(R.string.chat_coding_resume))
                                }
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
            } else
                rows(evidence, key = { it.toolCallId }) { tool ->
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
        mochiListSection(key = "verification", header = verificationTitle) {
            if (verificationChecks.isEmpty()) {
                row("empty") {
                    MochiListRow(
                        title = stringResource(R.string.chat_coding_no_verification),
                        status = { MochiListStatusChip(text = codingVerificationStatusText(verificationStatus)) },
                    )
                }
            } else {
                row("summary") {
                    MochiListRow(
                        title = stringResource(R.string.chat_coding_verification_section),
                        subtitle = codingVerificationProgressText(run.verification),
                        status = { MochiListStatusChip(text = codingVerificationStatusText(verificationStatus)) },
                    )
                }
                rows(verificationChecks, key = { it.command }) { check ->
                    val attempt = run.verification.attempts.lastOrNull { it.command == check.command }
                    val checkStatus = run.verification.statusFor(check.command)
                    MochiListRow(
                        title = when (check.kind) {
                            VerificationKind.MANUAL -> stringResource(R.string.chat_coding_verification_kind_manual)
                            VerificationKind.INTERACTION -> stringResource(R.string.chat_coding_verification_kind_interaction)
                            else -> check.command
                        },
                        subtitle = codingVerificationSubtitle(check, attempt, run.verification.current),
                        status = { MochiListStatusChip(text = codingVerificationStatusText(checkStatus)) },
                        trailing = if (checkStatus == CodingVerificationStatus.PASSED) ({
                            MochiIonicon("checkmark-circle-outline", size = 20.dp)
                        }) else null,
                    )
                }
            }
        }
        mochiListSection(key = "commands", header = commandsTitle) {
            row("refresh") {
                MochiListRow(
                    title = stringResource(R.string.chat_coding_refresh_records),
                    onClick = onRefresh,
                    enabled = !busy,
                    loading = busy,
                )
            }
            row("clear-finished") { ClearFinishedCommandLogsRow(enabled = !busy, onClear = onClearFinishedLogs) }
            details.clearedCommandCount?.let { count ->
                row("cleared-count") { MochiListRow(title = pluralStringResource(R.plurals.chat_coding_cleared_logs, count, count)) }
            }
            if (details.commands.isEmpty()) {
                row("empty") { MochiListRow(title = stringResource(R.string.chat_coding_no_commands)) }
            } else
                rows(details.commands, key = { it.id }) { command ->
                    MochiListRow(
                        title = command.command.take(512),
                        subtitle =
                            command.exitCode?.let { stringResource(R.string.chat_coding_exit_code, it) }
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
                    if (log.session.background && log.session.state == WorkspaceCommandState.RUNNING) {
                        MochiButton(onClick = { onStopCommand(log.session.id) }, enabled = !busy,
                            style = MochiButtonStyle.Tonal) {
                            Text(stringResource(R.string.stop))
                        }
                    }
                    if (log.session.truncated) {
                        MochiListSectionFooter(stringResource(R.string.chat_coding_log_truncated))
                    }
                    MochiButton(onClick = { onReadLog(log.session.id, true) }, enabled = !busy, style = MochiButtonStyle.Tonal) {
                        Text(stringResource(if (log.hasMore) R.string.chat_coding_read_more else R.string.chat_coding_refresh_log))
                    }
                }
            }
        }
        mochiListSection(key = "changes", header = changesTitle, footer = changesFooter) {
            if (details.changes.isEmpty()) {
                row("empty") {
                    MochiListRow(
                        title = stringResource(
                            if (details.changesMissing) R.string.chat_coding_changes_missing else R.string.chat_coding_no_changes,
                        )
                    )
                }
            } else
                rows(details.changes, key = { it.id }) { change ->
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
            item(key = "error") { MochiListSectionFooter(error, color = MochiTheme.colorScheme.error) }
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

@Composable
private fun codingVerificationStatusText(status: CodingVerificationStatus): String = stringResource(when (status) {
    CodingVerificationStatus.NOT_RUN -> R.string.chat_coding_verification_not_run
    CodingVerificationStatus.RUNNING -> R.string.chat_coding_verification_running
    CodingVerificationStatus.PASSED -> R.string.chat_coding_verification_passed
    CodingVerificationStatus.FAILED -> R.string.chat_coding_verification_failed
    CodingVerificationStatus.PARTIAL -> R.string.chat_coding_verification_partial
    CodingVerificationStatus.BLOCKED -> R.string.chat_coding_verification_blocked
})

@Composable
private fun codingVerificationProgressText(verification: CodingVerification): String {
    val requiredChecks = verification.checks.filter { it.required }
    val requiredCount = requiredChecks.size
    if (requiredCount == 0) return stringResource(R.string.chat_coding_verification_not_run)
    val passedCount = requiredChecks.count { verification.statusFor(it.command) == CodingVerificationStatus.PASSED }
    return stringResource(R.string.chat_coding_verification_progress, passedCount, requiredCount)
}

@Composable
private fun codingVerificationSubtitle(
    check: VerificationCheck,
    attempt: VerificationAttempt?,
    current: VerificationTarget?,
): String {
    val parts = mutableListOf<String>()
    if (check.required) {
        parts.add(stringResource(R.string.chat_coding_verification_required))
    } else {
        parts.add(stringResource(R.string.chat_coding_verification_optional))
    }
    attempt?.let {
        it.exitCode?.let { code -> parts.add(stringResource(R.string.chat_coding_verification_exit_code, code)) }
        it.assertions?.let { assertions -> parts.add(stringResource(R.string.chat_coding_verification_assertions, assertions)) }
        if (it.logPath != null) {
            parts.add(stringResource(R.string.chat_coding_verification_log_path, it.logPath))
        } else if (it.status != CodingVerificationStatus.RUNNING) {
            parts.add(stringResource(R.string.chat_coding_verification_no_log))
        }
        if (it.target == null || current == null || it.target != current) {
            parts.add(stringResource(R.string.chat_coding_verification_target_expired))
        }
    }
    return parts.joinToString(" • ")
}
