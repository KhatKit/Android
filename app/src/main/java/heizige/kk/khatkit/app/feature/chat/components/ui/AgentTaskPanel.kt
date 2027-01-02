package heizige.kk.khatkit.app.feature.chat.components.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.Screen
import heizige.kk.khatkit.app.core.data.ai.tools.AgentSetup
import heizige.kk.khatkit.app.core.ui.context.LocalNavController
import heizige.kk.khatkit.app.feature.chat.data.AgentTask
import heizige.kk.khatkit.app.feature.chat.data.AgentCall
import heizige.kk.khatkit.app.feature.chat.helper.AgentReceipt
import heizige.kk.khatkit.app.feature.chat.helper.receipt
import heizige.kk.khatkit.app.feature.chat.helper.AgentStatus
import heizige.kk.khatkit.app.feature.chat.helper.agentStep
import heizige.kk.khatkit.app.feature.chat.helper.canResume
import heizige.kk.khatkit.app.feature.chat.helper.showProgress
import heizige.kk.khatkit.app.feature.chat.helper.setup
import heizige.kk.khatkit.app.feature.chat.helper.status
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiLazySheetScaffold
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.effect.content.MochiBlurText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.list.mochiListSection
import ui.feice.mochi.list.rows
import ui.feice.mochi.theme.MochiTheme

@Composable
internal fun HideTaskButton(onHide: () -> Unit) {
    MochiIconButton(
        onClick = onHide,
        // Keep the close action separate from the list row's "open details" semantics.
        modifier = Modifier.semantics(mergeDescendants = true) {},
        style = MochiButtonStyle.Text,
        size = 44.dp,
    ) {
        MochiLucideIcon("x", contentDescription = stringResource(R.string.chat_task_hide), size = 18.dp)
    }
}

internal fun AgentSetup.titleResource() = when (this) {
    AgentSetup.CAPABILITIES -> R.string.agent_devices
    AgentSetup.FOLDER -> R.string.agent_folder_pick
    AgentSetup.WORKSPACE -> R.string.agent_project_setup
    AgentSetup.PERMISSIONS -> R.string.setting_page_permissions
    AgentSetup.MODEL -> R.string.assistant_page_chat_model
}

@Composable
internal fun AgentSetupRow(setup: AgentSetup, assistantId: String, dismiss: () -> Unit) {
    val nav = LocalNavController.current
    MochiListRow(
        title = stringResource(setup.titleResource()),
        subtitle = stringResource(R.string.agent_setup_manual),
        chevron = true,
        onClick = {
            dismiss()
            nav.navigate(when (setup) {
                AgentSetup.CAPABILITIES, AgentSetup.FOLDER -> Screen.AssistantInjections(assistantId)
                AgentSetup.WORKSPACE, AgentSetup.MODEL -> Screen.AssistantBasic(assistantId)
                AgentSetup.PERMISSIONS -> Screen.SettingPermissions
            })
        },
    )
}

@Composable
internal fun AgentTaskPanel(
    task: AgentTask,
    generating: Boolean,
    pending: List<String>,
    modifier: Modifier,
    assistantId: String? = null,
    onHide: () -> Unit,
    onControl: (stop: Boolean) -> Unit,
) {
    val status = task.status(generating, pending)
    if (!task.showProgress(status)) return
    val setup = if (assistantId != null && !generating && pending.isEmpty()) task.setup() else null
    val sheet = rememberMochiSheetState()
    val steps = remember(task.plan) { task.plan.map { it.agentStep() } }
    val done = steps.count { it.done }
    val next = steps.indexOfFirst { !it.done }
    val summary = if (setup != null) stringResource(R.string.agent_setup_title) else stringResource(when (status) {
        AgentStatus.RUNNING -> R.string.chat_coding_running
        AgentStatus.APPROVAL -> R.string.chat_coding_waiting_approval
        AgentStatus.ANSWER -> R.string.chat_coding_waiting_user
        AgentStatus.PAUSED -> R.string.chat_coding_paused
        AgentStatus.FAILED -> R.string.chat_coding_failed
        AgentStatus.INTERRUPTED -> R.string.chat_coding_interrupted
        AgentStatus.UNKNOWN -> R.string.chat_coding_outcome_unknown
        AgentStatus.LIMIT -> R.string.chat_agent_limit
        AgentStatus.FINISHED -> R.string.chat_coding_completed
        AgentStatus.COMPLETED -> R.string.chat_agent_plan_done
    })
    val hint = when {
        status == AgentStatus.UNKNOWN -> stringResource(R.string.chat_agent_unknown_hint)
        pending.isNotEmpty() -> pending.first()
        setup != null -> stringResource(setup.titleResource())
        task.planNeedsReview -> stringResource(R.string.chat_agent_review_plan)
        next >= 0 -> steps[next].title
        task.calls.any { it.failed } -> stringResource(R.string.chat_coding_check_failed)
        else -> task.amendments.lastOrNull() ?: task.goal.ifBlank { null }
    }
    val count = pluralStringResource(R.plurals.chat_coding_tool_count, task.calls.size, task.calls.size)
    MochiListCard(modifier = modifier.fillMaxWidth().padding(horizontal = 8.dp), showDividers = false) {
        MochiListRow(
            title = summary,
            subtitle = hint,
            value = if (steps.isEmpty()) count else stringResource(R.string.chat_coding_plan_progress, done, steps.size),
            onClick = sheet::show,
            trailing = { HideTaskButton(onHide) },
        )
        if (steps.isNotEmpty()) {
            MochiProgressBar(
                progress = done.toFloat() / steps.size,
                modifier = Modifier.fillMaxWidth().padding(horizontal = MochiListDefaults.RowPadding)
                    .padding(bottom = MochiListDefaults.RowVerticalPadding),
            )
        }
    }
    MochiSheet(state = sheet, onDismiss = sheet::hide) {
        val goal = stringResource(R.string.chat_agent_goal)
        val plan = stringResource(R.string.chat_coding_plan)
        val note = stringResource(if (task.planNeedsReview) R.string.chat_agent_review_plan else R.string.chat_agent_plan_note)
        val updates = stringResource(R.string.chat_agent_amendments)
        val records = stringResource(R.string.chat_coding_execution_records)
        val stop = generating && status == AgentStatus.RUNNING
        val resume = !generating && pending.isEmpty() && task.canResume
        MochiLazySheetScaffold(
            header = {
                MochiSheetHeader(
                    title = stringResource(R.string.chat_agent_task),
                    actions = {
                        MochiBarIconButton(onClick = sheet::hide) {
                            MochiLucideIcon("x", contentDescription = stringResource(R.string.khatkit_close))
                        }
                    },
                )
            },
        ) {
            mochiListSection(key = "task", header = goal) {
                row("state") {
                    MochiListRow(title = summary, value = count, subtitle = when {
                        status == AgentStatus.UNKNOWN || pending.isNotEmpty() -> hint
                        task.calls.any { it.failed } -> stringResource(R.string.chat_coding_check_failed)
                        else -> null
                    })
                }
                if (setup != null && assistantId != null) {
                    row("setup") { AgentSetupRow(setup, assistantId, sheet::hide) }
                }
                if (stop || resume) {
                    row("control") {
                        MochiListRow(
                            title = stringResource(if (stop) R.string.stop else R.string.chat_coding_resume),
                            destructive = stop,
                            onClick = { onControl(stop) },
                        )
                    }
                }
                if (task.goal.isNotBlank()) row("goal") { TaskText(task.goal) }
            }
            if (steps.isNotEmpty()) {
                mochiListSection(key = "plan", header = plan, footer = note) {
                    steps.forEachIndexed { index, step ->
                        row("step:$index") {
                            TaskText(step.title, stringResource(when {
                                step.done -> R.string.chat_coding_step_completed
                                index == next && status == AgentStatus.RUNNING && !task.planNeedsReview ->
                                    R.string.chat_coding_running
                                else -> R.string.chat_coding_step_pending
                            }))
                        }
                    }
                }
            }
            if (task.amendments.isNotEmpty()) {
                mochiListSection(key = "updates", header = updates) {
                    task.amendments.forEachIndexed { index, text -> row("update:$index") { TaskText(text) } }
                }
            }
            if (task.calls.isNotEmpty()) {
                mochiListSection(key = "records", header = records) {
                    rows(task.calls, key = { it.id }) { call ->
                        MochiListRow(
                            title = if (call.name == "agent_update_plan") stringResource(R.string.chat_agent_plan_update)
                                else call.name,
                            subtitle = call.receiptDetails(),
                            status = { MochiListStatusChip(text = stringResource(call.receipt(status == AgentStatus.RUNNING).label())) },
                        )
                    }
                }
            }
        }
    }
}

private fun AgentReceipt.label() = when (this) {
    AgentReceipt.UNKNOWN -> R.string.chat_coding_outcome_unknown
    AgentReceipt.RUNNING -> R.string.chat_coding_running
    AgentReceipt.RECORDED -> R.string.chat_agent_recorded
    AgentReceipt.NOT_STARTED -> R.string.chat_coding_not_started
    AgentReceipt.DENIED -> R.string.agent_receipt_denied
    AgentReceipt.CANCELLED -> R.string.chat_coding_cancelled
    AgentReceipt.MISSING -> R.string.agent_receipt_missing
    AgentReceipt.FAILED -> R.string.chat_coding_failed
    AgentReceipt.RETURNED -> R.string.agent_receipt_returned
    AgentReceipt.ASSERTION -> R.string.agent_receipt_assertion
    AgentReceipt.TESTS -> R.string.agent_receipt_tests
    AgentReceipt.ABI -> R.string.agent_receipt_abi
    AgentReceipt.ROOT_VERIFIED -> R.string.agent_receipt_root_verified
    AgentReceipt.ROOT_NOT_GRANTED -> R.string.agent_receipt_root_denied
    AgentReceipt.ROOT_UNVERIFIED -> R.string.agent_receipt_root_unknown
}

@Composable
private fun AgentCall.receiptDetails(): String? {
    val approval = when (evidence?.approval) {
        "approved" -> stringResource(R.string.agent_receipt_approved)
        "denied" -> stringResource(R.string.agent_receipt_denied)
        else -> null
    }
    val runs = if (cardRuns.isEmpty()) null else stringResource(R.string.agent_receipt_runs, cardRuns.size)
    return listOfNotNull(evidence?.code, approval, evidence?.backend, runs).joinToString(" / ").ifEmpty { null }
}

// A standard row truncates its title to one line. Keep the full user text and step visible here.
@Composable
private fun TaskText(text: String, status: String? = null) {
    Column(
        Modifier.fillMaxWidth().padding(MochiListDefaults.RowPadding, MochiListDefaults.RowVerticalPadding),
        verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SupportingTextGap),
    ) {
        if (status == null) Text(text, style = MochiTheme.textStyles.body)
        else {
            MochiBlurText(text, style = MochiTheme.textStyles.body)
            MochiListStatusChip(text = status)
        }
    }
}
