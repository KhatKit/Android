package heizige.kk.khatkit.app.core.data.ai

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.app.core.data.ai.tools.agentDigest
import kotlinx.serialization.json.Json

internal data class ApprovalScope(
    val assistant: String, val chat: String, val task: String, val branch: String,
    val message: String, val revision: String,
    val target: String? = null,
)

/** Transient host state, never exported with messages. Restart or eviction requires a fresh user request. */
internal class AgentApprovals(private val now: () -> Long) {
    private data class Key(val chat: String, val message: String, val call: String)
    private data class Ticket(
        val scope: ApprovalScope, val tool: String, val arguments: String, val created: Long, val batch: String?,
    )
    private val entries = linkedMapOf<Key, Ticket>()

    @Synchronized fun issue(scope: ApprovalScope, call: UIMessagePart.Tool, batch: String? = null) {
        require(call.toolCallId.isNotBlank())
        while (entries.size >= 256) entries.remove(entries.keys.first())
        entries[Key(scope.chat, scope.message, call.toolCallId)] =
            Ticket(scope, call.toolName, call.input.encodeToByteArray().agentDigest(), now(), batch)
    }

    /** Before any automatic sibling can run. Still consume each approval at its own execution boundary. */
    @Synchronized fun matchesBatch(scope: ApprovalScope, call: UIMessagePart.Tool, batch: String): Boolean {
        val ticket = entries[Key(scope.chat, scope.message, call.toolCallId)] ?: return false
        return ticket.batch == batch && ticket.matches(scope, call)
    }

    @Synchronized fun consume(scope: ApprovalScope, call: UIMessagePart.Tool): Boolean {
        val ticket = entries.remove(Key(scope.chat, scope.message, call.toolCallId)) ?: return false
        return ticket.matches(scope, call)
    }

    private fun Ticket.matches(expected: ApprovalScope, call: UIMessagePart.Tool) =
        scope == expected && tool == call.toolName && now() - created in 0L until 600_000L &&
            arguments == call.input.encodeToByteArray().agentDigest()

    @Synchronized fun cancel(chat: String) {
        entries.keys.removeAll { it.chat == chat }
    }

    companion object {
        val pending = AgentApprovals { android.os.SystemClock.elapsedRealtime() }
    }
}

internal fun String.requiresBoundApproval() = isAgentOperation() ||
    startsWith("workspace_") || startsWith("coding_")

/** Approval state may advance from Pending to Approved, but the ordered, unstarted calls must match. */
internal fun List<UIMessagePart.Tool>.approvalBatchDigest(target: (UIMessagePart.Tool) -> String?): String =
    Json.encodeToString(filterNot { it.isExecuted }.map {
        listOf(it.toolCallId, it.toolName, it.input.encodeToByteArray().agentDigest(),
            if (it.approvalState is ToolApprovalState.Auto) "auto" else "review", target(it))
    }).encodeToByteArray().agentDigest()

internal fun List<UIMessagePart.Tool>.hasBoundReview() = any {
    !it.isExecuted && it.toolName.requiresBoundApproval() &&
        (it.isPending || it.approvalState is ToolApprovalState.Approved || it.approvalState is ToolApprovalState.Denied)
}
