package heizige.kk.khatkit.app.feature.chat.data

import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.getCurrentAssistant
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.GroupChat
import kotlin.uuid.Uuid

internal fun Settings.chatOnlyRole(): Assistant? =
    assistants.firstOrNull { it.id == assistantId && it.workspaceId == null }
        ?: assistants.firstOrNull { it.workspaceId == null }

/** Workspace bindings belong to roles, so never detach a role used by other conversations. */
internal fun Settings.selectChatOnlyRole(newRoleName: String): Settings {
    val role = chatOnlyRole()
    if (role != null) return if (role.id == assistantId) this else copy(assistantId = role.id)
    val created = Assistant(name = newRoleName, chatModelId = getCurrentAssistant().chatModelId)
    return copy(assistants = assistants + created, assistantId = created.id)
}

internal fun selectRoleChat(
    roleId: Uuid,
    current: Conversation?,
    chats: List<Conversation>,
    running: Set<Uuid>,
): Uuid? {
    fun Conversation.isDirectRoleChat() = assistantId == roleId && type == GroupChat.TYPE_DIRECT
    if (current?.isDirectRoleChat() == true) return current.id
    val own = chats.filter { it.isDirectRoleChat() }.sortedByDescending { it.updateAt }
    return own.firstOrNull { it.id in running }?.id ?: own.firstOrNull()?.id
}
