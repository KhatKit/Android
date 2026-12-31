package heizige.kk.khatkit.app.feature.assistant.detail

import dagger.assisted.Assisted
import dagger.assisted.AssistedFactory
import dagger.assisted.AssistedInject
import dagger.hilt.android.lifecycle.HiltViewModel
import android.util.Log
import androidx.core.net.toUri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.content.ContentResolver
import android.net.Uri
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.files.SkillManager
import heizige.kk.khatkit.app.core.data.files.SkillMetadata
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.AssistantMemory
import heizige.kk.khatkit.app.core.data.model.Avatar
import heizige.kk.khatkit.app.core.data.model.Tag
import heizige.kk.khatkit.app.core.data.model.MessageAnchor
import heizige.kk.khatkit.app.core.data.repository.ConversationRepository
import heizige.kk.khatkit.app.core.data.repository.MemoryRepository
import heizige.kk.khatkit.app.core.data.repository.RoleMemoryRepository
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import kotlin.uuid.Uuid
import heizige.kk.khatkit.app.feature.assistant.detail.helper.AssistantEditManager





private const val TAG = "AssistantDetailViewModel"

@HiltViewModel(assistedFactory = AssistantDetailViewModel.Factory::class)
class AssistantDetailViewModel @AssistedInject constructor(
    @Assisted private val id: String,
    private val settingsStore: SettingsRepository,
    private val memoryRepository: MemoryRepository,
    private val conversationRepository: ConversationRepository,
    private val filesManager: FilesManager,
    private val skillManager: SkillManager,
    private val workspaceRepository: WorkspaceRepository,
    private val roleMemoryRepository: RoleMemoryRepository,
    private val cardProvider: heizige.kk.khatkit.app.core.data.ai.tools.KhatKitToolProvider,
) : ViewModel() {
    @AssistedFactory
    interface Factory {
        fun create(id: String): AssistantDetailViewModel
    }
    private val assistantId = Uuid.parse(id)
    private val assistantEdits = AssistantEditManager(
        settingsStore.settingsFlow.value.assistants.find { it.id == assistantId }
            ?: Assistant(id = assistantId)
    )
    val assistant: StateFlow<Assistant> = assistantEdits.state

    private val _skills = MutableStateFlow<List<SkillMetadata>>(emptyList())
    val skills = _skills.asStateFlow()
    private val _cardCapabilities = MutableStateFlow<List<AssistantCardCapability>>(emptyList())
    internal val cardCapabilities = _cardCapabilities.asStateFlow()

    /** Local inspection only; this does not install packages, request privileges, or contact Hub. */
    fun refreshCapabilities() = viewModelScope.launch(Dispatchers.IO) {
        val cards = cardProvider.chatCards().filter { it.manifest.supportsAi() }
        val bridges = runCatching { cardProvider.capabilities() }
        val dependencies = runCatching { cardProvider.dependencyCacheEntries() }
        _cardCapabilities.value = cards.map { card ->
            AssistantCardCapability(
                card = card,
                missingBridges = card.manifest.requiredBridges - bridges.getOrDefault(emptySet()),
                missingPackages = card.manifest.requiredDependencies.filter { required ->
                    dependencies.getOrDefault(emptyList()).none { it.name == required.name && it.version == required.version }
                }.map { "${it.name}@${it.version}" },
                needsLua = card.engineKind == heizige.kk.khatkit.engine.EngineKind.LUA &&
                    !heizige.kk.khatkit.engine.LuaRuntime.isAvailable,
                checkFailed = bridges.isFailure || dependencies.isFailure,
            )
        }
    }

    init {
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { settings ->
                assistantEdits.acceptStored(settings.assistants.find { it.id == assistantId })
            }
        }
        viewModelScope.launch(Dispatchers.IO) {
            _skills.value = skillManager.listSkills()
        }
    }

    val settings: StateFlow<Settings> =
        settingsStore.settingsFlow.stateIn(viewModelScope, SharingStarted.Eagerly, Settings.dummy())

    val mcpServerConfigs = settingsStore
        .settingsFlow.map { settings ->
            settings.mcpServers
        }.stateIn(
            scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = emptyList()
        )

    suspend fun locateMemorySource(messageId: String): MessageAnchor? =
        conversationRepository.findMessageAnchor(messageId)

    suspend fun readRoleMemory(path: String = "MEMORY.md") =
        roleMemoryRepository.read(assistantId, path)

    suspend fun exportRoleMemory(resolver: ContentResolver, uri: Uri) = withContext(Dispatchers.IO) {
        val bytes = roleMemoryRepository.exportArchive(assistantId)
        checkNotNull(resolver.openOutputStream(uri, "wt")).use { it.write(bytes) }
    }

    suspend fun importRoleMemory(resolver: ContentResolver, uri: Uri): Int = withContext(Dispatchers.IO) {
        val bytes = checkNotNull(resolver.openInputStream(uri)).use { input ->
            val output = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                require(output.size() + count <= RoleMemoryRepository.MAX_ARCHIVE_BYTES)
                output.write(buffer, 0, count)
            }
            output.toByteArray()
        }
        roleMemoryRepository.importArchive(assistantId, bytes)
    }

    suspend fun roleMemoryFiles(): List<String> {
        roleMemoryRepository.importLegacy(assistantId, assistantId.toString(),
            memoryRepository.getMemoriesOfAssistant(assistantId.toString()).map { it.content })
        return (listOf("MEMORY.md") + roleMemoryRepository.list(assistantId)).distinct()
    }

    suspend fun saveRoleMemory(path: String, text: String, version: String, overwrite: Boolean = false) =
        roleMemoryRepository.save(assistantId, path, text, version, overwrite)

    val memories = assistant
        .flatMapLatest { currentAssistant ->
            if (currentAssistant.useGlobalMemory) {
                memoryRepository.getGlobalMemoriesFlow()
            } else {
                memoryRepository.getMemoriesOfAssistantFlow(assistantId.toString())
            }
        }
        .stateIn(
            scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = emptyList()
        )

    val providers = settingsStore
        .settingsFlow
        .map { settings ->
            settings.providers
        }.stateIn(
            scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = emptyList()
        )

    val tags = settingsStore
        .settingsFlow
        .map { settings ->
            settings.assistantTags
        }.stateIn(
            scope = viewModelScope, started = SharingStarted.Eagerly, initialValue = emptyList()
        )

    val workspaces: StateFlow<List<WorkspaceEntity>> = workspaceRepository
        .listFlow()
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = emptyList(),
        )

    fun updateTags(tagIds: List<Uuid>, tags: List<Tag>) {
        viewModelScope.launch {
            val settings = settings.value
            settingsStore.update(
                settings = settings.copy(
                    assistantTags = tags
                )
            )
            update(
                assistant.value.copy(
                    tags = tagIds.toList()
                )
            )
            Log.d(TAG, "updateTags: ${tagIds.joinToString(",")}")
            cleanupUnusedTags()
        }
    }

    fun cleanupUnusedTags() {
        viewModelScope.launch {
            val settings = settings.value
            val validTagIds = settings.assistantTags.map { it.id }.toSet()

            // 清理 assistant 中的无效 tag id
            val cleanedAssistants = settings.assistants.map { assistant ->
                val validTags = assistant.tags.filter { tagId ->
                    validTagIds.contains(tagId)
                }
                if (validTags.size != assistant.tags.size) {
                    assistant.copy(tags = validTags)
                } else {
                    assistant
                }
            }

            // 获取清理后的 assistant 中使用的 tag id
            val usedTagIds = cleanedAssistants.flatMap { it.tags }.toSet()

            // 清理未使用的 tags
            val cleanedTags = settings.assistantTags.filter { tag ->
                usedTagIds.contains(tag.id)
            }

            // 检查是否需要更新
            val needUpdateAssistants = cleanedAssistants != settings.assistants
            val needUpdateTags = cleanedTags.size != settings.assistantTags.size

            if (needUpdateAssistants || needUpdateTags) {
                settingsStore.update(
                    settings = settings.copy(
                        assistants = cleanedAssistants,
                        assistantTags = cleanedTags
                    )
                )
            }
        }
    }

    fun update(assistant: Assistant) {
        // 输入值先回写；保存中的旧快照不能覆盖用户后续按键和 IME 合成区。
        assistantEdits.beginEdit(assistant)
        viewModelScope.launch {
            try {
                settingsStore.update { settings ->
                    settings.copy(
                        assistants = settings.assistants.map {
                            if (it.id == assistant.id) {
                                checkAvatarDelete(old = it, new = assistant)
                                checkBackgroundDelete(old = it, new = assistant)
                                assistant
                            } else {
                                it
                            }
                        }
                    )
                }
            } finally {
                assistantEdits.finishEdit(
                    settingsStore.settingsFlow.value.assistants.find { it.id == assistantId }
                )
            }
        }
    }

    fun addMemory(memory: AssistantMemory) {
        viewModelScope.launch {
            val memoryAssistantId = if (assistant.value.useGlobalMemory) {
                MemoryRepository.GLOBAL_MEMORY_ID
            } else {
                assistantId.toString()
            }
            memoryRepository.addMemory(
                assistantId = memoryAssistantId,
                content = memory.content
            )
        }
    }

    fun updateMemory(memory: AssistantMemory) {
        viewModelScope.launch {
            memoryRepository.updateContent(id = memory.id, content = memory.content)
        }
    }

    fun deleteMemory(memory: AssistantMemory) {
        viewModelScope.launch {
            memoryRepository.deleteMemory(id = memory.id)
        }
    }

    fun checkAvatarDelete(old: Assistant, new: Assistant) {
        if (old.avatar is Avatar.Image && old.avatar != new.avatar) {
            filesManager.deleteChatFiles(listOf(old.avatar.url.toUri()))
        }
    }

    fun checkBackgroundDelete(old: Assistant, new: Assistant) {
        val oldBackground = old.background
        val newBackground = new.background

        if (oldBackground != null && oldBackground != newBackground) {
            try {
                val oldUri = oldBackground.toUri()
                if (oldUri.scheme == "content" || oldUri.scheme == "file") {
                    filesManager.deleteChatFiles(listOf(oldUri))
                }
            } catch (e: Exception) {
                Log.w(TAG, "Failed to delete background file: $oldBackground", e)
            }
        }
    }
}
