package heizige.kk.khatkit.app.feature.agents

import androidx.lifecycle.ViewModel
import androidx.compose.runtime.mutableStateOf
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.feature.chat.helper.ChatManager
import heizige.kk.khatkit.app.feature.chat.helper.hasActivePendingTools
import heizige.kk.khatkit.app.feature.chat.hooks.ChatInputState
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import javax.inject.Inject
import kotlin.uuid.Uuid

internal enum class Phase { Idle, Thinking, Waiting, Done, Error, Stopped }
internal data class Answer(val phase: Phase, val conversation: Uuid? = null, val text: String = "")

@HiltViewModel
internal class AgentBoardViewModel @Inject constructor(
    private val store: SettingsRepository,
    private val chat: ChatManager,
) : ViewModel() {
    val input = ChatInputState()
    val selection = mutableStateOf(emptySet<Uuid>())
    val mode = mutableStateOf(Collaboration.Parallel)
    val settings = store.settingsFlow
    val answers = MutableStateFlow<Map<Uuid, Answer>>(emptyMap())
    val running = MutableStateFlow(false)
    private var job: Job? = null

    fun updateAgents(ids: Set<Uuid>, edit: (Assistant) -> Assistant) {
        viewModelScope.launch {
            store.update { current ->
                current.copy(assistants = current.assistants.map { if (it.id in ids) edit(it) else it })
            }
        }
    }

    fun run(mode: Collaboration, ids: List<Uuid>, handoff: String, review: String) {
        val prompt = input.textContent.text.toString().trim()
        if (prompt.isEmpty() || ids.isEmpty() || (mode == Collaboration.Debate && ids.size < 2) ||
            !running.compareAndSet(false, true)) return
        answers.value = emptyMap()
        job = viewModelScope.launch {
            try {
                runAgentPlan(mode, ids, prompt, handoff, review, ::submit)
            } finally {
                running.value = false
            }
        }
    }

    fun stop() { job?.cancel() }

    private suspend fun submit(agent: Uuid, prompt: String): String? {
        fun show(answer: Answer) { answers.update { it + (agent to answer) } }
        var id: Uuid? = null
        show(Answer(Phase.Thinking))
        try {
            currentCoroutineContext().ensureActive()
            // Only this short handoff is atomic: even a rapid Stop must know which job it owns.
            val conversation = withContext(NonCancellable) { chat.startAgentTask(agent, prompt) }
            id = conversation
            show(Answer(Phase.Thinking, id))
            chat.addConversationReference(conversation)
            try {
                val state = chat.getConversationFlow(conversation)
                while (true) {
                    currentCoroutineContext().ensureActive()
                    val generation = chat.getGenerationJobStateFlow(conversation).first()
                    generation?.join()
                    if (generation?.isCancelled == true) {
                        show(Answer(Phase.Stopped, id))
                        return null
                    }
                    if (!state.value.hasActivePendingTools()) break
                    show(Answer(Phase.Waiting, id))
                    state.first { !it.hasActivePendingTools() }
                    show(Answer(Phase.Thinking, id))
                }
                val reply = state.value.currentMessages.lastOrNull()?.takeIf { it.role == MessageRole.ASSISTANT }
                val text = reply?.parts?.filterIsInstance<UIMessagePart.Text>()?.joinToString("\n") { it.text }?.trim()
                if (text.isNullOrBlank() || chat.errors.value.any { it.conversationId == conversation }) {
                    show(Answer(Phase.Error, id))
                    return null
                }
                show(Answer(Phase.Done, id, text))
                return text
            } finally {
                chat.removeConversationReference(conversation)
            }
        } catch (cancelled: CancellationException) {
            show(Answer(Phase.Stopped, id))
            id?.let { withContext(NonCancellable) { chat.stopGeneration(it) } }
            throw cancelled
        } catch (_: Exception) {
            show(Answer(Phase.Error, id))
            return null
        }
    }
}
