package heizige.kk.khatkit.app.feature.orca

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.GroupChat
import heizige.kk.khatkit.app.core.data.repository.ConversationRepository
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.helper.ChatManager
import heizige.kk.khatkit.app.feature.orca.helper.OrcaCliManager
import heizige.kk.khatkit.app.feature.workspace.helper.WorkspaceTerminalSessionManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.uuid.Uuid

@HiltViewModel
class OrcaViewModel @Inject constructor(
    settingsRepository: SettingsRepository,
    workspaces: WorkspaceRepository,
    conversations: ConversationRepository,
    private val chat: ChatManager,
    internal val terminals: WorkspaceTerminalSessionManager,
    internal val cli: OrcaCliManager,
    internal val installer: heizige.kk.khatkit.app.feature.orca.helper.CliInstallManager,
    internal val live: heizige.kk.khatkit.app.feature.orca.helper.CliSessionManager,
) : ViewModel() {
    val settings = settingsRepository.settingsFlow
    val spaces = workspaces.listFlow().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())
    val sending = MutableStateFlow(false)
    val dispatchFailed = MutableStateFlow(false)
    internal val sessions = combine(
        conversations.getRoleConversationSummaries(), chat.getConversationJobs(), chat.errors,
    ) { summaries, jobs, errors ->
        val lastError = errors.groupBy { it.conversationId }.mapValues { (_, items) -> items.maxOf { it.timestamp } }
        panelConversations(summaries, jobs.keys, lastError)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    internal fun activeConversation(id: Uuid) = chat.activeConversation(id)

    fun stop(id: Uuid) = viewModelScope.launch { chat.stopGeneration(id) }

    fun dispatch(ids: Set<Uuid>, task: String, onDispatched: (Set<Uuid>) -> Unit) {
        if (task.isBlank() || ids.isEmpty() || !sending.compareAndSet(false, true)) return
        dispatchFailed.value = false
        viewModelScope.launch {
            val sent = mutableSetOf<Uuid>()
            try {
                // Enqueue only. Each provider runs in its own app-scoped conversation job.
                for (id in ids) {
                    try {
                        chat.startAgentTask(id, task.trim())
                        sent += id
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        dispatchFailed.value = true
                    }
                }
                onDispatched(sent)
            } finally {
                sending.value = false
            }
        }
    }
}

internal data class PanelConversation(val conversation: Conversation, val running: Boolean, val failed: Boolean)

/** Keep every active job visible even when older than the recent history window. */
internal fun panelConversations(
    summaries: List<Conversation>, running: Set<Uuid>, lastError: Map<Uuid?, Long>,
): List<PanelConversation> {
    val (active, recent) = summaries.filter { it.type == GroupChat.TYPE_DIRECT }.partition { it.id in running }
    return (active + recent.take(8)).map { conversation ->
        val failure = lastError[conversation.id]
        PanelConversation(conversation, conversation.id in running, failure != null && failure >= conversation.updateAt.toEpochMilli())
    }
}
