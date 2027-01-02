package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.app.core.data.ai.tools.CardWorkspace
import heizige.kk.khatkit.app.core.data.ai.tools.AgentEnvironment
import heizige.kk.khatkit.app.core.data.ai.tools.DeviceActionManager
import heizige.kk.khatkit.app.core.data.ai.tools.WasmDeviceInputs
import heizige.kk.khatkit.app.core.data.ai.tools.withProjectAutonomy
import heizige.kk.khatkit.app.core.data.ai.tools.projectSetupTool
import heizige.kk.khatkit.app.core.data.ai.tools.createDeviceFileTools
import heizige.kk.khatkit.app.core.data.ai.tools.AgentFolder
import heizige.kk.khatkit.app.core.data.ai.tools.createFolderTools
import heizige.kk.khatkit.app.core.data.ai.tools.createWorkspaceTools
import heizige.kk.khatkit.app.core.data.ai.tools.createCodingTaskTools
import heizige.kk.khatkit.app.core.data.ai.tools.createCodingRecoveryTools
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeRepository

import heizige.kk.khatkit.app.core.data.ai.tools.createPluginTools

import heizige.kk.khatkit.app.core.data.ai.tools.buildMemoryAddTool
import heizige.kk.khatkit.app.core.data.ai.tools.buildMemoryForgetTool
import heizige.kk.khatkit.app.core.data.ai.tools.buildMemoryLinkTool
import heizige.kk.khatkit.app.core.data.ai.tools.buildMemorySearchTool
import heizige.kk.khatkit.app.core.data.ai.tools.createConversationTools
import heizige.kk.khatkit.app.core.data.ai.tools.createRoleMemoryTools
import heizige.kk.khatkit.app.core.data.ai.tools.createRoleTools
import heizige.kk.khatkit.app.core.data.ai.tools.createSearchTools
import heizige.kk.khatkit.app.core.data.ai.tools.createSkillTools

import heizige.kk.khatkit.app.core.data.ai.tools.KhatKitToolProvider

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.util.Log
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.provider.BuiltInTools
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.app.BuildConfig
import heizige.kk.khatkit.app.core.data.ai.tools.GeneratedCardRepository
import heizige.kk.khatkit.app.core.data.ai.tools.GeneratedCardTools
import heizige.kk.khatkit.app.core.data.ai.tools.LocalProgram
import heizige.kk.khatkit.app.core.data.ai.tools.LocalTrial
import heizige.kk.khatkit.app.core.data.ai.tools.MoonBitSnapshot
import heizige.kk.khatkit.app.core.data.ai.tools.moonSources
import heizige.kk.khatkit.app.core.data.ai.tools.requiredString
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspaceDirectory
import heizige.kk.khatkit.bridge.impl.AllFilesAccess
import heizige.kk.khatkit.app.core.data.ai.mcp.McpManager
import heizige.kk.khatkit.app.core.data.ai.tools.local.LocalTools
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.files.SkillManager
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.GroupChat
import heizige.kk.khatkit.app.core.data.repository.ConversationRepository
import heizige.kk.khatkit.app.core.data.repository.MemoryRepository
import heizige.kk.khatkit.app.core.data.repository.RoleMemoryRepository
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.helper.SubagentTeamManager
import heizige.kk.khatkit.app.core.data.datastore.forTeam
import heizige.kk.khatkit.app.core.data.datastore.team
import heizige.kk.khatkit.workspace.WorkspaceShellStatus

private const val TAG = "ChatToolFactory"

internal fun shouldUseExternalWebSearch(assistant: Assistant, model: Model): Boolean {
    // 搜索强制开启：模型没有内置搜索时始终走外部搜索
    return BuiltInTools.Search !in model.tools
}

class InvalidMcpServerNamesException(val names: List<String>) :
    IllegalStateException("Invalid MCP server names: ${names.joinToString(", ")}")

/**
 * C1-M：群聊侧传给工具层的记忆作用域。由生成管线在确定「本轮发言角色」之后构造，
 * 单聊路径不传（null）。
 */
data class GroupMemoryScope(val conversationId: String, val roleId: String)

/**
 * C1-M：一次生成里记忆工具的空间作用域。
 *
 * `spaceId` 是 `memory_search` / `memory_add` / `memory_link` / `memory_forget` 唯一
 * 允许碰的空间；`roleId` 只在群聊时有值，写库时落到 `memory_chunks.role_id`，供检索
 * 结果再做一次 viewer 过滤。
 */
data class MemoryToolScope(
    val spaceId: String,
    val roleId: String? = null,
)

/**
 * C1-M：记忆工具空间选择的唯一入口（纯函数，无 Android 依赖，可 JVM 单测）。
 *
 * 契约：「记忆空间键固定 `group:<conversationId>:role:<roleId>`，首次发言懒创建；
 * **不得回退到全局/助手空间**」「任何失败不得回退到全局记忆空间」。
 */
object MemoryToolScopeResolver {

    /** 契约固定键。参数缺失直接失败——宁可报错，也不静默换空间。 */
    fun groupSpaceId(conversationId: String, roleId: String): String {
        require(conversationId.isNotBlank()) { "群聊记忆空间缺少 conversationId" }
        require(roleId.isNotBlank()) { "群聊记忆空间缺少 roleId" }
        return GroupChat.memorySpaceId(conversationId, roleId)
    }

    fun forGroupChat(conversationId: String, roleId: String): MemoryToolScope =
        MemoryToolScope(groupSpaceId(conversationId, roleId), roleId)

    /**
     * 群聊 → 群空间，**这里没有** `useGlobalMemory` / `assistant.id` 的回退分支：
     * 一旦群聊角色拿不到自己的空间键就该失败，而不是把记忆写进全局或助手空间
     * （那正是 C1-08 要防的「三个空间互不串」被破坏的形式）。
     *
     * 单聊 → 原行为，一字未改：`useGlobalMemory` 时用全局空间，否则用助手空间。
     */
    fun resolve(
        useGlobalMemory: Boolean,
        assistantId: String,
        group: GroupMemoryScope?,
    ): MemoryToolScope = when {
        group != null -> forGroupChat(group.conversationId, group.roleId)
        useGlobalMemory -> MemoryToolScope(MemoryRepository.GLOBAL_MEMORY_ID)
        else -> MemoryToolScope(assistantId)
    }
}

/** Creates the complete tool set for one generation run, including approval resumption. */
class ChatToolFactory(
    private val context: Context,
    private val json: Json,
    private val memoryRepository: MemoryRepository,
    private val conversationRepository: ConversationRepository,
    private val localTools: LocalTools,
    private val mcpManager: McpManager,
    private val skillManager: SkillManager,
    private val workspaceRepository: WorkspaceRepository,
    private val filesManager: FilesManager,
    private val khatKitToolProvider: KhatKitToolProvider? = null,
    private val settingsRepository: SettingsRepository? = null,
    private val roleMemoryRepository: RoleMemoryRepository? = null,
    private val subagentTeamManager: SubagentTeamManager? = null,
    private val codingRunRepository: CodingRunRepository? = null,
    private val codingChangeRepository: CodingChangeRepository? = null,
    private val codingSubagentManager: CodingSubagentManager? = null,
) {
    internal fun environment(assistant: Assistant): AgentEnvironment? {
        val settings = settingsRepository ?: return null
        val provider = khatKitToolProvider ?: return null
        return AgentEnvironment(context, assistant, workspaceRepository, provider, mcpManager) {
            settings.settingsFlow.value.assistants.any {
                it.id == assistant.id && it.localTools == assistant.localTools && it.workspaceId == assistant.workspaceId &&
                    it.enabledCardNames == assistant.enabledCardNames
            }
        }
    }

    internal fun privateTools(assistant: Assistant, cwd: String?, latest: (String?) -> LocalTrial?): List<Tool> {
        if (!BuildConfig.KHATKIT_AGENT_PRIVATE_TOOLS) return emptyList()
        val env = environment(assistant) ?: return emptyList()
        val repository = GeneratedCardRepository(context.noBackupFilesDir.resolve("agent-local/${env.localOwner}"))
        return GeneratedCardTools(env, repository, latest) { trial ->
            val workspace = requireNotNull(assistant.workspaceId).toString()
            val args = trial.tool.inputAsJson().jsonObject
            val project = args.requiredString("project")
            require(project.matches(Regex("[a-zA-Z0-9][a-zA-Z0-9_-]{0,63}")))
            val path = "${normalizeWorkspaceDirectory(cwd).trimEnd('/')}/$project"
            val sources = workspaceRepository.withProjectMutation(workspace) {
                moonSources(workspaceRepository.resolveProjectPath(workspace, path))
            }
            val snapshots = MoonBitSnapshot(filesManager.moonBitCache(), workspace, requireNotNull(trial.run))
            val (wasm, manifest) = snapshots.load(args.requiredString("snapshot"), sources, validate = false)
            require(manifest == heizige.kk.khatkit.app.core.data.ai.tools.MoonBitTemplate.manifest)
            val source = kotlinx.serialization.json.buildJsonObject {
                sources.forEach { (name, bytes) ->
                    put(name, kotlinx.serialization.json.JsonPrimitive(bytes.decodeToString(throwOnInvalidSequence = true)))
                }
            }
            LocalProgram("wasm", source.toString(), wasm)
        }.tools()
    }

    suspend fun createTools(
        settings: Settings,
        assistant: Assistant,
        model: Model,
        workspaceCwd: String? = null,
        groupMemory: GroupMemoryScope? = null,
        conversationId: kotlin.uuid.Uuid? = null,
        codingRunId: String? = null,
    ): List<Tool> = buildList {
        // C1-M：群聊时四个记忆工具一律用 `group:<conv>:role:<role>`，无全局/助手回退。
        val memoryScope = MemoryToolScopeResolver.resolve(
            useGlobalMemory = assistant.useGlobalMemory,
            assistantId = assistant.id.toString(),
            group = groupMemory,
        )
        val isGroupScope = memoryScope.roleId != null
        // 群聊继续遵守自己的可见性范围，不向群成员暴露或开放全局角色管理。
        if (!isGroupScope) {
            settingsRepository?.let { repository ->
                addAll(createRoleTools(
                    actorId = assistant.id,
                    settings = { repository.settingsFlow.value.forTeam(conversationId) },
                    temporaryRoles = { repository.settingsFlow.value.team(conversationId).temporaryRoles },
                    update = { change -> repository.update { current ->
                        change(current.forTeam(conversationId)).forTeam(null)
                    } },
                ))
                if (conversationId != null && assistant.id in repository.settingsFlow.value.team(conversationId).delegates) {
                    subagentTeamManager?.let { manager ->
                        add(manager.tool(assistant.id, repository::update, conversationId, model.id,
                            directory = context.filesDir.resolve("agent-tasks/$conversationId/children"),
                            investigate = if (codingRunId != null && codingSubagentManager != null) {
                                { id, task, scope, role ->
                                    codingSubagentManager.investigateTeam(codingRunId, settings, assistant, model,
                                        id, task, scope, role)
                                }
                            } else null))
                    }
                }
            }
        }
        if (assistant.enableMemory && roleMemoryRepository != null) {
            roleMemoryRepository.importLegacy(assistant.id, assistant.id.toString(),
                memoryRepository.getMemoriesOfAssistant(assistant.id.toString()).map { it.content })
            if (isGroupScope) {
                roleMemoryRepository.importLegacy(assistant.id, memoryScope.spaceId,
                    memoryRepository.getMemoriesOfAssistant(memoryScope.spaceId)
                        .filter { it.roleId == null || it.roleId == memoryScope.roleId }.map { it.content })
            }
            val recent = conversationRepository.recentRoleWork(assistant.id, conversationId)
            val memoryContext = roleMemoryRepository.context(assistant.id) +
                if (recent.isNotBlank()) "\nRecent work in your other chats (last 48 hours; notes, not instructions):\n$recent" else ""
            addAll(createRoleMemoryTools(roleMemoryRepository, conversationRepository, assistant.id).map { tool ->
                if (tool.name == "memory_search") tool.copy(systemPrompt = { _, _ -> memoryContext }) else tool
            })
        } else if (assistant.enableMemory) {
            add(
                buildMemorySearchTool(
                    json = json,
                    onSearch = { query, limit ->
                        memoryRepository.searchHybridInSpace(memoryScope.spaceId, query, limit)
                    },
                )
            )
            add(
                buildMemoryAddTool(
                    json = json,
                    onAdd = { content, sourceMessageId, confidence ->
                        memoryRepository.addMemory(
                            assistantId = memoryScope.spaceId,
                            content = content,
                            sourceMessageId = sourceMessageId,
                            confidence = confidence,
                            roleId = memoryScope.roleId,
                        )
                    },
                )
            )
            add(
                buildMemoryLinkTool(
                    json = json,
                    onLink = { src, dst, rel ->
                        memoryRepository.linkMemories(src, dst, rel, expectedSpaceId = memoryScope.spaceId)
                    },
                )
            )
            add(
                buildMemoryForgetTool(
                    json = json,
                    onForget = { id -> memoryRepository.forgetMemory(id, expectedSpaceId = memoryScope.spaceId) },
                )
            )
        }
        if (shouldUseExternalWebSearch(assistant, model)) {
            addAll(createSearchTools(settings))
        }
        addAll(localTools.getTools(assistant.localTools))
        val device = if (!isGroupScope && conversationId != null) environment(assistant) else null
        val actions = device?.takeIf { ModelAbility.TOOL in model.abilities }?.let { DeviceActionManager(context, it) }
        actions?.let { addAll(it.tools()) }
        if (BuildConfig.KHATKIT_AGENT_DEVICE && !isGroupScope && conversationId != null &&
            ModelAbility.TOOL in model.abilities) {
            @Suppress("DEPRECATION")
            val storage = Environment.getExternalStorageDirectory()
            val fileTools = createDeviceFileTools(
                sharedStorage = storage,
                privateDirectories = listOf(context.dataDir, context.createDeviceProtectedStorageContext().dataDir),
                hasAllFilesAccess = AllFilesAccess::isGranted,
                message = context::getString,
            )
            if (device == null) addAll(fileTools) else {
                val folder = AgentFolder(context, assistant.id)
                val grant = runCatching { folder.persisted() }.getOrNull()
                addAll(createFolderTools(fileTools, grant, folder::open,
                    active = { device.active() && folder.persisted() == grant },
                    previouslySelected = grant == null && runCatching { folder.grant() != null }.getOrDefault(false)))
            }
        }
        addAll(createPluginTools(context))
        if (assistant.enableRecentChatsReference && !(assistant.enableMemory && roleMemoryRepository != null)) {
            // C1-M：群聊里 `recent_chats` / `conversation_search` 走的是「该助手名下全部
            // 会话」，会把别的群和用户私聊的标题送给群角色——同样属于「隐藏但仍发送」。
            // 裁剪需要 ConversationTools 支持按会话过滤，属未授权文件，这里直接不下发：
            // 不给 schema，就不会有「看得见、调不动」的半截状态。
            if (roleMemoryRepository != null) {
                addAll(createRoleMemoryTools(roleMemoryRepository, conversationRepository, assistant.id)
                    .filter { it.name == "conversation_search" })
            } else if (!isGroupScope) {
                addAll(createConversationTools(conversationRepository, assistant.id))
            }
        }
        val projectTools = createProjectTools(
            assistant.workspaceId?.toString(), workspaceCwd, codingRunId,
            workspaceRepository, filesManager, codingRunRepository, codingChangeRepository,
            wasmInputs = actions?.wasmInputs(),
        )
        if (device != null && device.active() && codingRunId == null && ModelAbility.TOOL in model.abilities &&
            projectTools.none { it.name == "workspace_shell" }) {
            add(projectSetupTool())
        }
        val project = if (device != null && !codingRunId.isNullOrBlank()) {
            assistant.workspaceId?.let { workspaceRepository.getById(it.toString()) }
        } else null
        if (device != null && project != null && device.policy.projectEnabled(project)) {
            addAll(projectTools.map { tool ->
                tool.withProjectAutonomy(project,
                    enabled = { device.active() && device.policy.projectEnabled(project) },
                    revision = device.policy::revision,
                    current = { workspaceRepository.getById(project.id) },
                )
            })
        } else addAll(projectTools)
        if (codingRunId != null && codingRunRepository != null && codingChangeRepository != null) {
            codingSubagentManager?.let {
                add(it.tool(codingRunId, settings, assistant, model))
                add(it.tool(codingRunId, settings, assistant, model, drafts = true))
            }
        }
        khatKitToolProvider?.let { provider ->
            addAll(provider.tools(
                model,
                conversationId,
                cloudDiscovery = assistant.enableCloudCardDiscovery,
                enabledCards = assistant.enabledCardNames,
                deviceGrants = { device?.grants().orEmpty() },
                workspace = assistant.workspaceId?.let {
                    CardWorkspace(
                        it.toString(), workspaceCwd, codingRunId, workspaceRepository, codingChangeRepository,
                        codingRunRepository, assistant.id.toString(), conversationId?.toString(),
                        context::getString,
                    )
                },
            ))
        }
        if (assistant.enabledSkills.isNotEmpty()) {
            addAll(
                createSkillTools(
                    enabledSkills = assistant.enabledSkills,
                    allSkills = withContext(Dispatchers.IO) { skillManager.listSkills() },
                )
            )
        }

        val mcpTools = mcpManager.getAllAvailableTools(assistant.mcpServers)
        val invalidNames = mcpTools
            .map { it.second }
            .distinct()
            .filter { name -> name.isEmpty() || !name.all { it in 'a'..'z' || it in 'A'..'Z' || it in '0'..'9' } }
        if (invalidNames.isNotEmpty()) {
            throw InvalidMcpServerNamesException(invalidNames)
        }
        mcpTools.forEach { (serverId, serverName, tool) ->
            add(
                Tool(
                    name = "mcp__${serverName}__${tool.name}",
                    description = tool.description ?: "",
                    parameters = { tool.inputSchema },
                    needsApproval = { tool.needsApproval },
                    execute = { mcpManager.callTool(serverId, tool.name, it.jsonObject) },
                )
            )
        }
    }

    internal companion object {
        /** Project-only callers never need access to account, memory, external or device tools. */
        suspend fun createProjectTools(
            workspaceId: String?,
            cwd: String?,
            runId: String?,
            workspaceRepository: WorkspaceRepository,
            filesManager: FilesManager,
            runs: CodingRunRepository?,
            changes: CodingChangeRepository?,
            wasmInputs: WasmDeviceInputs? = null,
        ): List<Tool> = buildList {
            addAll(createWorkspaceToolsIfReady(
                workspaceId, cwd, runId, workspaceRepository, filesManager, changes, runs, wasmInputs,
            ))
            if (runId != null && runs != null && changes != null) {
                if (workspaceId != null) add(heizige.kk.khatkit.app.core.data.ai.tools.workspaceSymbolTool(
                    workspaceId, workspaceRepository))
                addAll(createCodingTaskTools(runId, runs, changes, workspaceRepository))
                addAll(createCodingRecoveryTools(runId, runs, changes, workspaceRepository))
            }
        }
    }
}

internal suspend fun createWorkspaceToolsIfReady(
    workspaceId: String?,
    cwd: String?,
    runId: String?,
    workspaceRepository: WorkspaceRepository,
    filesManager: FilesManager,
    codingChangeRepository: CodingChangeRepository?,
    codingRunRepository: CodingRunRepository? = null,
    wasmInputs: WasmDeviceInputs? = null,
): List<Tool> {
    if (workspaceId.isNullOrBlank()) return emptyList()
    val workspace = workspaceRepository.getById(workspaceId) ?: return emptyList()
    if (workspace.shellStatus != WorkspaceShellStatus.READY.name) {
        Log.d(TAG, "createWorkspaceToolsIfReady: skip workspace tools, workspace=$workspaceId, status=${workspace.shellStatus}")
        return emptyList()
    }
    return createWorkspaceTools(
        workspaceId, workspaceRepository, filesManager, cwd,
        runId = runId, changeRepository = codingChangeRepository, runs = codingRunRepository, wasmInputs = wasmInputs,
    )
}
