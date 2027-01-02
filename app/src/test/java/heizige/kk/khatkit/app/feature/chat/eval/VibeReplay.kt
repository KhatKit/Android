package heizige.kk.khatkit.app.feature.chat.eval

import androidx.room.Room
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.StreamChunk
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.Provider
import heizige.kk.khatkit.ai.provider.ProviderManager
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.ai.provider.TextGenerationParams
import heizige.kk.khatkit.ai.provider.TextGenerationResult
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.ai.GenerationLoop
import heizige.kk.khatkit.app.core.data.ai.CodingActivation
import heizige.kk.khatkit.app.core.data.ai.GenerationStopReason
import heizige.kk.khatkit.app.core.data.ai.UsageRecorder
import heizige.kk.khatkit.app.core.data.ai.transformers.WorkspaceReminderTransformer
import heizige.kk.khatkit.app.core.data.datastore.NetworkSetting
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.repository.FilesRepository
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.util.JsonInstant
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeRepository
import heizige.kk.khatkit.app.feature.chat.helper.createWorkspaceToolsIfReady
import heizige.kk.khatkit.app.feature.chat.helper.restrictCodingReadTools
import heizige.kk.khatkit.workspace.RootfsInstaller
import heizige.kk.khatkit.workspace.WorkspaceManager
import io.pebbletemplates.pebble.PebbleEngine
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient
import org.robolectric.RuntimeEnvironment
import java.io.File
import kotlin.uuid.Uuid

internal data class Replay(
    val task: String,
    val modelRef: String,
    val budget: Int,
    val approve: (UIMessagePart.Tool) -> Boolean,
    val respond: suspend (Int, List<UIMessage>) -> UIMessage,
)

internal enum class StreamEnding { FINISH, DISCONNECT, EOF }

internal class ScriptedProvider(
    val replay: Replay,
    private val streamEnding: StreamEnding = StreamEnding.FINISH,
    private val completion: (suspend (List<UIMessage>, TextGenerationParams) -> TextGenerationResult)? = null,
) : Provider<ProviderSetting.OpenAI> {
    var requests = 0
    override suspend fun listModels(providerSetting: ProviderSetting.OpenAI) = providerSetting.models
    override suspend fun streamText(
        providerSetting: ProviderSetting.OpenAI, messages: List<UIMessage>, params: TextGenerationParams,
    ) = flow {
        val message = replay.respond(requests++, messages)
        message.toText().takeIf { it.isNotBlank() }?.let { text ->
            emit(StreamChunk.TextStart("text"))
            emit(StreamChunk.TextDelta("text", text))
            emit(StreamChunk.TextEnd("text"))
        }
        for (tool in message.getTools()) {
            emit(StreamChunk.ToolCallStart(tool.toolCallId, tool.toolName))
            emit(StreamChunk.ToolCallDelta(tool.toolCallId, inputDelta = tool.input))
            emit(StreamChunk.ToolCallEnd(tool.toolCallId))
        }
        message.usage?.let { repeat(2) { _ -> emit(StreamChunk.Usage(it)) } }
        when (streamEnding) {
            StreamEnding.FINISH -> emit(StreamChunk.Finish("stop"))
            StreamEnding.DISCONNECT -> throw java.io.IOException("partial response")
            StreamEnding.EOF -> Unit
        }
    }

    override suspend fun generateText(
        providerSetting: ProviderSetting.OpenAI, messages: List<UIMessage>, params: TextGenerationParams,
    ): TextGenerationResult {
        val index = requests++
        completion?.let { return it(messages, params) }
        val message = replay.respond(index, messages)
        return TextGenerationResult("step-$index", replay.modelRef, message, usage = message.usage)
    }
}

internal suspend fun Replay.runIn(
    project: File,
    runId: String,
    workspaceId: Uuid = Uuid.random(),
    assistantId: Uuid = Uuid.random(),
    readOnly: Boolean = false,
    allowFullWrite: Boolean = false,
    toolApprovals: String = """{"workspace_edit_file":true}""",
    onAnswer: (String) -> Unit = {},
    onTools: (Set<String>) -> Unit = {},
    onCall: (UIMessagePart.Tool) -> Unit = {},
    onResult: (UIMessagePart.Tool) -> Unit = {},
    codingTask: Boolean = true,
    activateCoding: (suspend (Model) -> CodingActivation)? = null,
    repairStopped: suspend (UIMessagePart.Tool?) -> Boolean = { false },
    stream: Boolean = false,
    autoRetry: Boolean = false,
    streamEnding: StreamEnding = StreamEnding.FINISH,
    chargeRequest: suspend (Long?, Boolean) -> Boolean = { _, _ -> false },
    initialHistory: List<UIMessage> = listOf(UIMessage.user(task)),
    checkpoint: (List<UIMessage>) -> Unit = {},
    fixtureTools: List<Tool>? = null,
    completion: (suspend (List<UIMessage>, TextGenerationParams) -> TextGenerationResult)? = null,
    event: (String) -> Unit,
): String {
    val context = RuntimeEnvironment.getApplication()
    val db = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
    val scope = AppScope()
    try {
        val id = workspaceId
        val manager = WorkspaceManager(project.parentFile.resolve("private"))
        manager.bindWorkspaceDirectory(id.toString(), project.absolutePath)
        manager.ensureWorkspace(id.toString())
        db.workspaceDao().upsert(WorkspaceEntity(
            id.toString(), "Cart", id.toString(), project.absolutePath, "READY", 0, 0,
            toolApprovals = toolApprovals,
        ))
        val store = SettingsRepository(context, scope) { PebbleEngine.Builder().build() }
        val repository = WorkspaceRepository(db.workspaceDao(), manager, RootfsInstaller(manager), store)
        val available = createWorkspaceToolsIfReady(
            id.toString(), "/workspace", runId, repository,
            FilesManager(context, FilesRepository(db.managedFileDao()), scope),
            CodingChangeRepository(context, repository),
        )
        onTools(available.map { it.name }.toSet())
        val tools = fixtureTools ?: if (readOnly) restrictCodingReadTools(available, "/workspace") {
            repository.resolveProjectPath(id.toString(), it)
        } else available.filter {
            it.name == "workspace_edit_file" || it.name == "workspace_read_file" ||
                (allowFullWrite && it.name == "workspace_write_file")
        }
        check(fixtureTools != null || tools.any { it.name == "workspace_read_file" })
        val model = Model(modelId = modelRef)
        val assistant = Assistant(id = assistantId, workspaceId = id, streamOutput = stream)
        val settings = Settings(
            providers = listOf(ProviderSetting.OpenAI(models = listOf(model))),
            assistants = listOf(assistant), networkSetting = NetworkSetting(enableAutoRetry = autoRetry),
        )
        val scripted = ScriptedProvider(this, streamEnding, completion)
        val providers = ProviderManager(OkHttpClient(), context).apply { registerProvider("openai", scripted) }
        val loop = GenerationLoop(context, providers, UsageRecorder(db.usageRecordDao()), JsonInstant)
        val allowedNames = tools.map { it.name }.toSet() + if (fixtureTools != null) setOf("tool_search") else emptySet()
        var history = initialHistory
        var remaining = budget
        var denied = false
        while (remaining > 0) {
            var stop: GenerationStopReason? = null
            val before = scripted.requests
            val resume = history.last().getTools().any { it.canResumeExecution }
            loop.generateText(
                settings, model, history,
                codingTask = codingTask,
                activateCoding = activateCoding,
                repairStopped = repairStopped,
                chargeRequest = chargeRequest,
                inputTransformers = if (fixtureTools == null) listOf(WorkspaceReminderTransformer(repository)) else emptyList(),
                assistant = assistant, tools = tools, maxSteps = remaining, workspaceCwd = "/workspace",
                onCheckpoint = { history = it; checkpoint(it) },
                onStopped = { stop = it },
                onToolStarting = {
                    val allowed = it.toolName in allowedNames
                    if (allowed) onCall(it)
                    event(if (allowed) "start.${it.toolName}" else "rejected.unknown_tool")
                    allowed
                },
                onToolFinished = {
                    if (it.toolName in allowedNames) {
                        onResult(it)
                        event("finish.${it.toolName}")
                    }
                },
            ).collect()
            remaining -= scripted.requests - before + if (resume) 1 else 0
            event(checkNotNull(stop).name)
            if (denied) return "denied"
            if (stop != GenerationStopReason.WAITING_APPROVAL) {
                if (stop == GenerationStopReason.FINISHED) onAnswer(history.last().toText())
                return checkNotNull(stop).name
            }
            val last = history.last()
            check(last.getTools().any { it.approvalState == ToolApprovalState.Pending })
            history = history.dropLast(1) + last.copy(parts = last.parts.map {
                if (it !is UIMessagePart.Tool || !it.isPending || (codingTask && denied)) it
                else if (approve(it)) {
                    event("approved")
                    it.copy(approvalState = ToolApprovalState.Approved)
                } else {
                    denied = true
                    event("denied")
                    it.copy(approvalState = ToolApprovalState.Denied())
                }
            })
        }
        return "STEP_LIMIT"
    } finally {
        scope.cancel()
        db.close()
    }
}
