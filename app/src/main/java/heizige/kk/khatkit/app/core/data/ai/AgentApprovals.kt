package heizige.kk.khatkit.app.core.data.ai

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.tools.agentDigest

internal data class ApprovalScope(
    val assistant: String, val chat: String, val task: String, val branch: String,
    val message: String, val revision: String,
    val target: String? = null,
)

/** Transient host state, never exported with messages. Restart or eviction requires a fresh user request. */
internal class AgentApprovals(private val now: () -> Long) {
    private data class Key(val chat: String, val message: String, val call: String)
    private data class Ticket(val scope: ApprovalScope, val tool: String, val arguments: String, val created: Long)
    private val entries = linkedMapOf<Key, Ticket>()

    @Synchronized fun issue(scope: ApprovalScope, call: UIMessagePart.Tool) {
        require(call.toolCallId.isNotBlank())
        while (entries.size >= 256) entries.remove(entries.keys.first())
        entries[Key(scope.chat, scope.message, call.toolCallId)] =
            Ticket(scope, call.toolName, call.input.encodeToByteArray().agentDigest(), now())
    }

    @Synchronized fun consume(scope: ApprovalScope, call: UIMessagePart.Tool): Boolean {
        val ticket = entries.remove(Key(scope.chat, scope.message, call.toolCallId)) ?: return false
        return ticket.scope == scope && ticket.tool == call.toolName &&
            now() - ticket.created in 0L until 600_000L &&
            ticket.arguments == call.input.encodeToByteArray().agentDigest()
    }

    @Synchronized fun cancel(chat: String) {
        entries.keys.removeAll { it.chat == chat }
    }

    companion object {
        val pending = AgentApprovals { android.os.SystemClock.elapsedRealtime() }
    }
}

internal fun String.requiresBoundApproval() = isAgentOperation() ||
    startsWith("workspace_") || startsWith("coding_")
