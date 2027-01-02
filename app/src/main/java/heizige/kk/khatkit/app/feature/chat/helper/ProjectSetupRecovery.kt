package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.app.core.data.ai.tools.REQUEST_PROJECT_SETUP
import heizige.kk.khatkit.app.core.data.ai.tools.requestsProjectSetup
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.feature.chat.data.AgentTask

internal const val WAITING_WORKSPACE = "waiting_workspace"

internal fun AgentTask.waitingForWorkspace(chat: Conversation): Boolean {
    if (state != WAITING_WORKSPACE || codingRun != null || remaining <= 0 || chat.groupConfig != null ||
        calls.any { it.result == null }) return false
    val user = chat.currentMessages.lastOrNull { it.role == MessageRole.USER } ?: return false
    val last = chat.currentMessages.lastOrNull() ?: return false
    if (user.id.toString() != branch || last.role != MessageRole.ASSISTANT || !chat.ownsTools(last, user.id)) return false
    val receipt = calls.lastOrNull() ?: return false
    val tools = last.getTools()
    val marker = tools.lastOrNull() ?: return false
    return tools.all { it.isExecuted } && marker.requestsProjectSetup() && !receipt.failed &&
        receipt.name == REQUEST_PROJECT_SETUP && receipt.id == marker.toolCallId && receipt.input == marker.input
}

/** Only the first binding may change. A paused repair cannot redirect the task to another project. */
internal fun AgentTask.matchesSetupTarget(chat: Conversation, workspaceId: String?) =
    project == "null:${chat.workspaceCwd}" || workspaceId != null && project == "$workspaceId:${chat.workspaceCwd}"

internal fun AgentTask.afterProjectSetup(chat: Conversation, workspaceId: String): AgentTask {
    require(waitingForWorkspace(chat) && workspaceId.isNotBlank())
    require(matchesSetupTarget(chat, workspaceId))
    return copy(project = "$workspaceId:${chat.workspaceCwd}", state = "paused")
}
