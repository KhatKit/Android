package heizige.kk.khatkit.app.feature.assistant


import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.launch
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.datastore.removeAssistant
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.Avatar
import heizige.kk.khatkit.app.core.data.repository.ConversationRepository
import heizige.kk.khatkit.app.core.data.repository.MemoryRepository
import heizige.kk.khatkit.app.core.data.repository.RoleMemoryRepository
import kotlin.uuid.Uuid

@HiltViewModel
class AssistantViewModel @Inject constructor(
    private val settingsStore: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val conversationRepo: ConversationRepository,
    private val filesManager: FilesManager,
    private val roleMemoryRepository: RoleMemoryRepository,
) : ViewModel() {
    val settings: StateFlow<Settings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, Settings.dummy())

    private val memoryCounts = mutableMapOf<Uuid, StateFlow<Int>>()

    fun updateSettings(settings: Settings) {
        viewModelScope.launch {
            settingsStore.update(settings)
        }
    }

    fun addAssistant(assistant: Assistant) {
        viewModelScope.launch {
            settingsStore.update { settings ->
                settings.copy(
                    assistants = settings.assistants.plus(assistant)
                )
            }
        }
    }

    fun setCurrentAssistant(assistant: Assistant) {
        viewModelScope.launch {
            settingsStore.updateAssistant(assistant.id)
        }
    }

    fun moveAssistant(assistant: Assistant, offset: Int) {
        viewModelScope.launch {
            settingsStore.update { current ->
                val from = current.assistants.indexOfFirst { it.id == assistant.id }
                if (from < 0 || current.assistants.isEmpty()) return@update current
                val items = current.assistants.toMutableList()
                val moved = items.removeAt(from)
                val to = (from + offset).coerceIn(0, items.size)
                items.add(to, moved)
                current.copy(assistants = items)
            }
        }
    }

    fun removeAssistant(assistant: Assistant) {
        viewModelScope.launch {
            cleanupAssistantFiles(assistant)

            val settings = settings.value
            // 删除最后一个助手时回落到默认助手，避免出现空列表中间态（getCurrentAssistant().first() 会崩）
            settingsStore.update(settings.removeAssistant(assistant))
            memoryRepository.deleteMemoriesOfAssistant(assistant.id.toString())
            roleMemoryRepository.deleteRoleMemory(assistant.id)
            conversationRepo.deleteConversationOfAssistant(assistant.id)
        }
    }

    private fun cleanupAssistantFiles(assistant: Assistant) {
        val uris = buildList {
            (assistant.avatar as? Avatar.Image)?.let { add(it.url.toUri()) }
            assistant.background?.let { add(it.toUri()) }
        }

        if (uris.isNotEmpty()) {
            filesManager.deleteChatFiles(uris)
        }
    }

    fun copyAssistant(assistant: Assistant, copyMemories: Boolean = false) {
        viewModelScope.launch {
            val settings = settings.value
            val copiedAssistant = assistant.copy(
                id = kotlin.uuid.Uuid.random(),
                name = "${assistant.name} (Clone)",
                avatar = if(assistant.avatar is Avatar.Image) Avatar.Dummy else assistant.avatar,
            )
            if (copyMemories) {
                roleMemoryRepository.importLegacy(assistant.id, assistant.id.toString(),
                    memoryRepository.getMemoriesOfAssistant(assistant.id.toString()).map { it.content })
                memoryRepository.copyMemories(assistant.id.toString(), copiedAssistant.id.toString())
                roleMemoryRepository.copyProfile(assistant.id, copiedAssistant.id)
            }
            settingsStore.update { current ->
                current.copy(assistants = current.assistants.plus(copiedAssistant))
            }
        }
    }

    // 页面与搜索浮层共享同一条上游，避免两份可见条目重复读取旧库及执行迁移。
    // 最后一位生命周期订阅者离开后立即停止上游，保留最近计数供下次订阅使用。
    fun getMemoryCount(assistantId: Uuid): StateFlow<Int> = synchronized(memoryCounts) {
        memoryCounts.getOrPut(assistantId) {
            flow {
                roleMemoryRepository.importLegacy(
                    assistantId,
                    assistantId.toString(),
                    memoryRepository.getMemoriesOfAssistant(assistantId.toString()).map { it.content },
                )
                emitAll(roleMemoryRepository.memoryCount(assistantId))
            }.stateIn(
                viewModelScope,
                SharingStarted.WhileSubscribed(),
                0,
            )
        }
    }
}
