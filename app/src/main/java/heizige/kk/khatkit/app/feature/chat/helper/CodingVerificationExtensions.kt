package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.ai.ui.finishPendingTools
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.feature.chat.data.CodingRunBinding
import kotlin.uuid.Uuid

/** StateFlow can still hold the previous task while the selected branch is being rechecked. */
internal fun Conversation.selectsCodingTask(binding: CodingRunBinding): Boolean =
    groupConfig == null && id.toString() == binding.conversationId &&
        assistantId.toString() == binding.assistantId &&
        messageNodes.lastOrNull { it.role == MessageRole.USER }?.currentMessage?.id?.toString() == binding.branchId

internal data class PendingApproval(
    val branch: Uuid?,
    val message: Uuid,
    val tool: UIMessagePart.Tool,
)

/** Old histories without ownership are unambiguous only for a single user variant. */
internal fun Conversation.ownsTools(message: UIMessage, branch: Uuid?): Boolean {
    if (message.role != MessageRole.ASSISTANT) return false
    if (message.toolBranchId != null) return message.toolBranchId == branch
    return branch == null || getMessageNodeByMessageId(branch)?.messages?.size == 1
}

internal fun Conversation.hasActivePendingTools(): Boolean {
    val message = messageNodes.lastOrNull()?.currentMessage ?: return false
    return message.getTools().any { it.isPending } &&
        ownsTools(message, messageNodes.lastOrNull { it.role == MessageRole.USER }?.currentMessage?.id)
}

internal fun Conversation.finishActiveTools(cancel: (UIMessagePart.Tool) -> UIMessagePart.Tool): Conversation {
    val node = messageNodes.lastOrNull() ?: return this
    val message = node.currentMessage
    val branch = messageNodes.lastOrNull { it.role == MessageRole.USER }?.currentMessage?.id
    if (groupConfig == null && !ownsTools(message, branch)) return this
    val updated = message.finishPendingTools(cancel)
    if (updated == message) return this
    val messages = node.messages.toMutableList().apply { set(node.selectIndex, updated) }
    return copy(messageNodes = messageNodes.dropLast(1) + node.copy(messages = messages))
}

internal fun Conversation.pendingApproval(
    callId: String,
    sourceMessage: Uuid? = null,
    sourceBranch: Uuid? = null,
): PendingApproval? {
    val message = messageNodes.lastOrNull()?.currentMessage ?: return null
    val branch = currentMessages.lastOrNull { it.role == MessageRole.USER }?.id
    if (!ownsTools(message, branch)) return null
    if (sourceMessage != null) {
        if (sourceMessage != message.id || sourceBranch != branch) return null
    } else if (sourceBranch != null || currentMessages.dropLast(1).any { previous ->
            previous.getTools().any { it.isPending && it.toolCallId == callId }
        }) return null
    val tool = message.getTools().singleOrNull { it.toolCallId == callId } ?: return null
    if (!tool.isPending) return null
    return PendingApproval(branch, message.id, tool)
}

internal fun Conversation.resolveApproval(target: PendingApproval, state: ToolApprovalState): Conversation? {
    if (pendingApproval(target.tool.toolCallId, target.message, target.branch) != target) return null
    val node = messageNodes.last()
    val message = node.currentMessage
    val updated = message.copy(parts = message.parts.map { if (it == target.tool) target.tool.copy(approvalState = state) else it })
    val messages = node.messages.toMutableList().apply { set(node.selectIndex, updated) }
    return copy(messageNodes = messageNodes.dropLast(1) + node.copy(messages = messages))
}

internal fun List<UIMessage>.savedToolsForBranch(branchId: String): List<UIMessagePart.Tool> {
    val index = indexOfLast { it.role == MessageRole.USER }
    if (index < 0 || this[index].id.toString() != branchId) return emptyList()
    return drop(index + 1).filter { it.role == MessageRole.ASSISTANT &&
        (it.toolBranchId == null || it.toolBranchId.toString() == branchId) }
        .flatMap { it.getTools() }.groupBy { it.toolCallId }
        .values.mapNotNull { it.singleOrNull()?.takeIf { tool -> tool.isExecuted } }
}
