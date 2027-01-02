package heizige.kk.khatkit.app.core.data.ai

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.core.TokenUsage
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.core.merge
import heizige.kk.khatkit.ai.core.sum
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ModelAbility
import heizige.kk.khatkit.ai.provider.Provider
import heizige.kk.khatkit.ai.provider.ProviderManager
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.ai.provider.TextGenerationParams
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import heizige.kk.khatkit.app.core.data.ai.tools.REQUEST_PROJECT_SETUP
import heizige.kk.khatkit.app.core.data.ai.tools.discoveryIssue
import heizige.kk.khatkit.app.core.data.ai.tools.AgentDevicePolicy
import heizige.kk.khatkit.app.core.data.ai.tools.requestsProjectSetup
import heizige.kk.khatkit.ai.ui.StreamChunkHandler
import heizige.kk.khatkit.ai.ui.StreamChunk
import heizige.kk.khatkit.ai.ui.handleTextGenerationResult
import heizige.kk.khatkit.ai.ui.limitContext
import heizige.kk.khatkit.app.R
import heizige.kk.khatkit.app.core.data.ai.transformers.IMAGE_PATH_HINT_PREFIX
import heizige.kk.khatkit.app.core.data.ai.transformers.imageAttachmentPathHint
import heizige.kk.khatkit.app.core.data.ai.transformers.InputMessageTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.MessageTransformer
import heizige.kk.khatkit.app.core.data.ai.transformers.OutputMessageTransformer
import heizige.kk.khatkit.app.core.data.files.FileFolders
import heizige.kk.khatkit.app.core.data.ai.transformers.onGenerationFinish
import heizige.kk.khatkit.app.core.data.ai.transformers.transforms
import heizige.kk.khatkit.app.core.data.ai.transformers.visualTransforms
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.findProvider
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.ai.tools.buildRoleIdentity
import heizige.kk.khatkit.app.core.data.model.AssistantMemory
import java.io.File
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import kotlin.time.Clock
import kotlin.uuid.Uuid

private const val TAG = "GenerationHandler"
private const val MAX_PROVIDER_NETWORK_RETRIES = 3
private const val INITIAL_PROVIDER_RETRY_DELAY_MS = 1_000L

private class StreamChunkHandlingException(cause: Throwable) : RuntimeException(cause)
private class BudgetPaused : RuntimeException()
private class AccountingFailure(cause: Throwable) : RuntimeException(cause)

/** One instance per provider attempt. Usage frames are snapshots, independent of message history. */
private class RequestUsage {
    var responseComplete = false
    var snapshot: TokenUsage? = null
        private set
    fun observe(value: TokenUsage) {
        val merged = snapshot.merge(value)
        snapshot = merged.copy(totalTokens = maxOf(merged.totalTokens, value.totalTokens, snapshot?.totalTokens ?: 0))
    }
}

private suspend fun <T> meteredRequest(
    charge: (suspend (tokens: Long?, complete: Boolean) -> Boolean)?,
    request: suspend RequestUsage.() -> T,
): T {
    val usage = RequestUsage()
    if (charge == null) return usage.request()
    val outcome = runCatching { usage.request() }
    val tokens = usage.snapshot?.let {
        maxOf(it.totalTokens.toLong(), it.promptTokens.toLong() + it.completionTokens).takeIf { n -> n > 0 }
    }
    val paused = try {
        withContext(NonCancellable) { charge(tokens, outcome.isSuccess && usage.responseComplete) }
    } catch (error: Throwable) {
        throw AccountingFailure(error)
    }
    currentCoroutineContext().ensureActive()
    if (paused) throw BudgetPaused()
    return outcome.getOrThrow()
}

@Serializable
sealed interface GenerationChunk {
    data class Messages(
        val messages: List<UIMessage>
    ) : GenerationChunk
}

enum class GenerationStopReason { FINISHED, WAITING_APPROVAL, STEP_LIMIT, APPROVAL_DENIED, REPAIR_PAUSED, WORKSPACE_REQUIRED }

/** A workspace is a capability, not a task. Bind the run before reviewing its first tool batch. */
data class CodingActivation(val tools: List<Tool>, val transformer: InputMessageTransformer)

internal fun UIMessage.cancelDeniedBatch(): UIMessage {
    require(getTools().any { !it.isExecuted && it.approvalState is ToolApprovalState.Denied })
    return cancelUnstartedCalls()
}

internal fun UIMessage.cancelUnstartedCalls(): UIMessage {
    return copy(parts = parts.map { part ->
        if (part !is UIMessagePart.Tool || part.isExecuted) return@map part
        val denied = part.approvalState as? ToolApprovalState.Denied
        part.copy(output = listOf(UIMessagePart.Text(buildJsonObject {
            put("ok", JsonPrimitive(false))
            put("code", JsonPrimitive(if (denied == null) "BATCH_CANCELLED" else "USER_DENIED"))
            put("recoverable", JsonPrimitive(false))
            put("retry", JsonPrimitive(false))
            put("error", JsonPrimitive(if (denied == null) "batch_cancelled" else "approval_denied"))
            denied?.let { put("reason", JsonPrimitive(it.reason)) }
            put("not_started", JsonPrimitive(true))
        }.toString())))
    })
}

internal fun UIMessage.hasPartialCodingBatch(): Boolean {
    val calls = getTools()
    return role == MessageRole.ASSISTANT && finishedAt != null &&
        calls.any { it.isExecuted } && calls.any { !it.isExecuted } &&
        calls.all { it.toolCallId.isNotBlank() } && calls.distinctBy { it.toolCallId }.size == calls.size
}

/** Only validated personal batches and coding runs own their unclaimed automatic siblings. */
internal fun UIMessage.callsForExecution(resuming: Boolean, ownsBatch: Boolean) = getTools().filter {
    if (resuming && !ownsBatch) it.canResumeExecution || it.isPending else !it.isExecuted
}

/** A model may emit several probes in one response. Only the first can enter approval. */
internal fun UIMessage.limitRootChecks(): UIMessage {
    if (getTools().count { it.toolName == "verify_root_access" } < 2) return this
    var seen = false
    return copy(parts = parts.map { part ->
        if (part !is UIMessagePart.Tool || part.toolName != "verify_root_access") return@map part
        if (!seen || part.isExecuted) {
            seen = true
            return@map part
        }
        part.copy(output = listOf(UIMessagePart.Text(
            """{"ok":false,"code":"ROOT_CHECK_DUPLICATE","not_started":true,"retry":false}"""
        )))
    })
}

class GenerationLoop(
    private val context: Context,
    private val providerManager: ProviderManager,
    private val usageRecorder: UsageRecorder,
    private val json: Json,
    private val clock: Clock = Clock.System,
) {
    fun generateText(
        settings: Settings,
        model: Model,
        messages: List<UIMessage>,
        inputTransformers: List<InputMessageTransformer> = emptyList(),
        outputTransformers: List<OutputMessageTransformer> = emptyList(),
        assistant: Assistant,
        memories: List<AssistantMemory>? = null,
        tools: List<Tool> = emptyList(),
        maxSteps: Int = 256,
        processingStatus: MutableStateFlow<String?> = MutableStateFlow(null),
        conversationSystemPrompt: String? = null,
        conversationId: Uuid? = null,
        conversationModeInjectionIds: Set<Uuid> = emptySet(),
        conversationLorebookIds: Set<Uuid> = emptySet(),
        workspaceCwd: String? = null,
        onAutoCompress: (suspend (List<UIMessage>) -> List<UIMessage>)? = null,
        onToolStarting: suspend (UIMessagePart.Tool) -> Boolean = { true },
        blocksRetry: (UIMessagePart.Tool) -> Boolean = { false },
        approvalIdentity: (() -> Pair<String, String>)? = null,
        recordCardRun: (String, String) -> Unit = { _, _ -> },
        onToolFinished: suspend (UIMessagePart.Tool) -> Unit = {},
        savedResult: (UIMessagePart.Tool) -> UIMessagePart.Tool? = { null },
        onResultIndexed: (UIMessagePart.Tool) -> Unit = {},
        amendments: () -> List<String> = { emptyList() },
        hasNewGoal: () -> Boolean = { false },
        onStopped: suspend (GenerationStopReason) -> Unit = {},
        onContextOverflow: (suspend (List<UIMessage>) -> List<UIMessage>)? = null,
        codingTask: Boolean = false,
        activateCoding: (suspend (Model) -> CodingActivation)? = null,
        repairStopped: suspend (UIMessagePart.Tool?) -> Boolean = { false },
        chargeRequest: (suspend (tokens: Long?, complete: Boolean) -> Boolean)? = null,
        onStepStarted: () -> Unit = {},
        refreshDeviceTools: (suspend (Model) -> List<Tool>)? = null,
        onCheckpoint: suspend (List<UIMessage>) -> Unit = {},
    ): Flow<GenerationChunk> = flow {
        val provider = model.findProvider(settings.providers) ?: error("Provider not found")
        val providerImpl = providerManager.getProviderByType(provider)
        val failoverChain = ProviderFailover.buildChain(settings, provider, model)

        var messages: List<UIMessage> = messages
        val environment = inputTransformers.filterIsInstance<heizige.kk.khatkit.app.core.data.ai.tools.AgentEnvironment>().singleOrNull()
        val owner = environment?.localOwner ?: AgentDevicePolicy(context, assistant.id).localOwner()
        val outputs = AgentContextManager(File(context.filesDir, "agent-results/$owner/${conversationId ?: Uuid.random()}"))
        val personal = environment != null
        fun scope(message: UIMessage, call: UIMessagePart.Tool, definition: Tool): ApprovalScope? {
            val (branch, task) = approvalIdentity?.invoke() ?: return null
            if (environment == null || conversationId == null || !environment.active()) return null
            return ApprovalScope(assistant.id.toString(), conversationId.toString(), task, branch,
                message.id.toString(), environment.policy.revision(),
                definition.approvalTarget?.invoke(call.inputAsJson()))
        }
        fun bind(message: UIMessage, pending: UIMessagePart.Tool, definition: Tool, batch: String? = null) {
            if (pending.toolName.requiresBoundApproval()) {
                scope(message, pending, definition)?.let { AgentApprovals.pending.issue(it, pending, batch) }
            }
        }
        var registry = AgentToolRegistry(if (tools.isEmpty()) emptyList() else tools + outputs.reader, personal) {
            environment?.discoveryIssue(it)
        }
        var catalogueModel = model.id
        fun rebindCatalogue(candidate: Model, definitions: List<Tool>) {
            registry = registry.rebind(if (definitions.isEmpty()) emptyList() else definitions + outputs.reader)
            catalogueModel = candidate.id
        }
        var codingTask = codingTask
        var transformers = inputTransformers
        var autoCompressedAssistantId: Uuid? = null
        var overflowCompressed = false

        stepLoop@ for (stepIndex in 0 until maxSteps) {
            if (codingTask && repairStopped(null)) {
                onStopped(GenerationStopReason.REPAIR_PAUSED)
                break
            }
            // Include resumed tool batches so callers can carry one budget across approval pauses.
            onStepStarted()
            Log.i(TAG, "streamText: start step #$stepIndex (${model.id})")

            // Check if we have tool calls ready to continue after user interaction.
            val previousCalls = messages.lastOrNull()?.getTools().orEmpty()
            if (previousCalls.any {
                    !it.isExecuted && it.approvalState is ToolApprovalState.Denied &&
                        (codingTask || personal && it.toolName.isAgentOperation())
                }) {
                val stopped = messages.last().cancelDeniedBatch()
                conversationId?.let { AgentApprovals.pending.cancel(it.toString()) }
                messages = messages.dropLast(1) + stopped
                stopped.getTools().filterIndexed { index, _ -> !previousCalls[index].isExecuted }.forEach {
                    onToolFinished(it)
                    onResultIndexed(it)
                }
                onCheckpoint(messages)
                emit(GenerationChunk.Messages(messages))
                onStopped(GenerationStopReason.APPROVAL_DENIED)
                break
            }
            if ((codingTask || personal && previousCalls.hasBoundReview()) && previousCalls.any { it.isPending }) {
                onCheckpoint(messages)
                onStopped(GenerationStopReason.WAITING_APPROVAL)
                break
            }

            // Skip generation if we have approved/denied tool calls to handle
            val resuming = previousCalls.any { it.canResumeExecution } ||
                (codingTask && messages.lastOrNull()?.hasPartialCodingBatch() == true)
            var respondingModel = model
            if (!resuming) {
                val updates = amendments()
                for ((chainIndex, candidate) in failoverChain.withIndex()) {
                    val (candidateProvider, candidateModel) = candidate
                    // A text-only primary may not have built any Android tools. Rebuild on a
                    // tool-capable switch, including the return to the primary on the next step.
                    if (refreshDeviceTools != null && candidateModel.id != catalogueModel &&
                        ModelAbility.TOOL in candidateModel.abilities) {
                        rebindCatalogue(candidateModel, refreshDeviceTools(candidateModel))
                    }
                    // 视觉模型仍保留原图 part，同时也需要可供本地图片工具使用的路径。
                    val messagesForCandidate = if (ModelAbility.TOOL !in candidateModel.abilities) messages else messages.withLocalImagePathHints(
                        uploadDirectory = File(context.filesDir, FileFolders.UPLOAD),
                    )
                    try {
                        generateInternal(
                            amendments = updates,
                            chargeRequest = if (codingTask) chargeRequest else null,
                            assistant = assistant,
                            settings = settings,
                            messages = messagesForCandidate,
                            onUpdateMessages = {
                                messages = it.withoutLocalImagePathHints().transforms(
                                    transformers = outputTransformers,
                                    context = context,
                                    model = candidateModel,
                                    assistant = assistant,
                                    settings = settings
                                )
                                emit(
                                    GenerationChunk.Messages(
                                        messages.visualTransforms(
                                            transformers = outputTransformers,
                                            context = context,
                                            model = candidateModel,
                                            assistant = assistant,
                                            settings = settings
                                        )
                                    )
                                )
                            },
                            transformers = transformers,
                            model = candidateModel,
                            providerImpl = if (candidateProvider.id == provider.id) {
                                providerImpl
                            } else {
                                providerManager.getProviderByType(candidateProvider)
                            },
                            provider = candidateProvider,
                            tools = registry.visibleFor(candidateModel),
                            memories = memories ?: emptyList(),
                            stream = assistant.streamOutput,
                            processingStatus = processingStatus,
                            conversationSystemPrompt = conversationSystemPrompt,
                            conversationId = conversationId,
                            conversationModeInjectionIds = conversationModeInjectionIds,
                            conversationLorebookIds = conversationLorebookIds,
                            workspaceCwd = workspaceCwd,
                        )
                        respondingModel = candidateModel
                        break
                    } catch (_: BudgetPaused) {
                        onStopped(GenerationStopReason.REPAIR_PAUSED)
                        break@stepLoop
                    } catch (error: AccountingFailure) {
                        throw error.cause ?: error
                    } catch (error: CancellationException) {
                        throw error
                    } catch (error: Throwable) {
                        if (!overflowCompressed && onContextOverflow != null && error.isContextBudgetFailure()) {
                            overflowCompressed = true
                            val original = messagesForCandidate.withoutLocalImagePathHints()
                            val compressed = onContextOverflow(original)
                            if (compressed != original) {
                                messages = compressed
                                onCheckpoint(messages)
                                emit(GenerationChunk.Messages(messages))
                                if (stepIndex == maxSteps - 1) onStopped(GenerationStopReason.STEP_LIMIT)
                                continue@stepLoop
                            }
                        }
                        val hasNext = chainIndex < failoverChain.lastIndex &&
                            settings.networkSetting.enableAutoRetry
                        TaskRoutes.router.reportFailure(
                            ModelRouteCandidate(
                                candidateProvider.id.toString(),
                                candidateModel.id.toString(),
                            ),
                            System.currentTimeMillis(),
                        )
                        if (ProviderFailover.isEligible(error)) {
                            heizige.kk.khatkit.ai.util.KeyPool.shared.failLast(
                                candidateProvider.id.toString(),
                                if ((error.message ?: "").contains("429")) 429 else 500,
                                System.currentTimeMillis(),
                            )
                        }
                        if (!hasNext || !ProviderFailover.isEligible(error)) throw error
                        Log.w(
                            TAG,
                            "provider failover: ${candidateProvider.name} 失败，" +
                                "切换下一个 (${chainIndex + 1}/${failoverChain.lastIndex + 1})",
                            error,
                        )
                        messages = messagesForCandidate.withoutLocalImagePathHints()
                    }
                }
                messages = messages.visualTransforms(
                    transformers = outputTransformers,
                    context = context,
                    model = respondingModel,
                    assistant = assistant,
                    settings = settings
                )
                messages = messages.onGenerationFinish(
                    transformers = outputTransformers,
                    context = context,
                    model = respondingModel,
                    assistant = assistant,
                    settings = settings
                )
                messages = messages.slice(0 until messages.lastIndex) + messages.last().copy(
                    finishedAt = clock.now()
                        .toLocalDateTime(TimeZone.currentSystemDefault())
                )
                emit(GenerationChunk.Messages(messages))
                if (hasNewGoal()) {
                    // Superseded tool arguments have not been reviewed or claimed. Acknowledge
                    // them as skipped, then let the model plan against the amended user goal.
                    val last = messages.last()
                    messages = messages.dropLast(1) + last.copy(parts = last.parts.map { part ->
                        if (part is UIMessagePart.Tool && !part.isExecuted) part.copy(
                            output = listOf(UIMessagePart.Text("""{"not_started":true,"reason":"goal_updated"}"""))
                        ) else part
                    })
                    onCheckpoint(messages)
                    emit(GenerationChunk.Messages(messages))
                    if (stepIndex == maxSteps - 1) onStopped(GenerationStopReason.STEP_LIMIT)
                    continue@stepLoop
                }
            }

            // Approval pauses the entire batch. Recheck Auto calls against today's policy
            // and keep reads on the correct side of each write, including after a restart.
            val original = messages.last()
            val lastMessage = if (personal && !resuming) original.limitRootChecks() else original
            if (lastMessage !== original) {
                messages = messages.dropLast(1) + lastMessage
                emit(GenerationChunk.Messages(messages))
            }
            val unsupported = ModelAbility.TOOL !in respondingModel.abilities
            fun batchDigest(message: UIMessage) = message.getTools().approvalBatchDigest { call ->
                // Explicit approvals bind their target separately in ApprovalScope.
                if (call.approvalState !is ToolApprovalState.Auto) return@approvalBatchDigest null
                val definition = registry.all.find { it.name == call.toolName } ?: return@approvalBatchDigest "missing"
                definition.approvalTarget?.invoke(call.inputAsJson())
            }
            val boundResume = personal && !codingTask && resuming && lastMessage.getTools().hasBoundReview()
            val expired = if (boundResume && !unsupported) {
                val batch = batchDigest(lastMessage)
                lastMessage.getTools().any { call ->
                    if (call.isExecuted || call.approvalState !is ToolApprovalState.Approved ||
                        !call.toolName.requiresBoundApproval()) return@any false
                    val definition = registry.all.find { it.name == call.toolName } ?: return@any true
                    scope(lastMessage, call, definition)?.let { AgentApprovals.pending.matchesBatch(it, call, batch) } != true
                }
            } else false
            if (lastMessage.getTools().any { !it.isExecuted && (unsupported || expired || blocksRetry(it)) }) {
                conversationId?.let { AgentApprovals.pending.cancel(it.toString()) }
                val stopped = lastMessage.copy(parts = lastMessage.parts.map { part ->
                    if (part !is UIMessagePart.Tool || part.isExecuted) return@map part
                    val output = if (unsupported || expired) {
                        val error = heizige.kk.khatkit.app.core.data.ai.tools.deviceError(
                            if (unsupported) "MODEL_TOOL_UNSUPPORTED" else "APPROVAL_EXPIRED")
                        JsonObject(error + ("not_started" to JsonPrimitive(true))).toString()
                    } else """{"error":"RETRY_PAUSED","code":"RETRY_PAUSED","not_started":true,"retry":false}"""
                    part.copy(output = listOf(UIMessagePart.Text(output))).also {
                        onToolFinished(it)
                        onResultIndexed(it)
                    }
                })
                messages = messages.dropLast(1) + stopped
                onCheckpoint(messages)
                emit(GenerationChunk.Messages(messages))
                onStopped(GenerationStopReason.REPAIR_PAUSED)
                break
            }
            if (!codingTask && activateCoding != null && registry.needsProject(lastMessage.getTools())) {
                val activation = activateCoding(respondingModel)
                rebindCatalogue(respondingModel, activation.tools)
                transformers = transformers + activation.transformer
                codingTask = true
            }
            val tools = registry.all
            val updatedParts = lastMessage.parts.map { part ->
                if (part !is UIMessagePart.Tool || part.isExecuted || part.approvalState !is ToolApprovalState.Auto) {
                    return@map part
                }
                val definition = tools.find { it.name == part.toolName } ?: return@map part
                val input = part.inputAsJson()
                val review = definition.prepareReview?.invoke(input)
                val reviewedInput = review?.input ?: input
                val pending = review?.requiresApproval == true || definition.needsApproval(reviewedInput)
                if (!pending) part else part.copy(
                    input = if (reviewedInput == input) part.input else reviewedInput.toString(),
                    approvalState = ToolApprovalState.Pending,
                )
            }
            if (updatedParts != lastMessage.parts) {
                val reviewed = lastMessage.copy(parts = updatedParts)
                val batch = if (personal && !codingTask && reviewed.getTools().hasBoundReview()) batchDigest(reviewed) else null
                reviewed.getTools().filter { it.isPending }.forEach { pending ->
                    tools.find { it.name == pending.toolName }?.let { bind(reviewed, pending, it, batch) }
                }
                messages = messages.dropLast(1) + reviewed
                emit(GenerationChunk.Messages(messages))
            }
            val toolsToProcess = messages.last().callsForExecution(resuming, codingTask || boundResume)
            if (toolsToProcess.isEmpty() || toolsToProcess.any { it.isPending }) {
                onCheckpoint(messages)
                onStopped(if (toolsToProcess.isEmpty()) GenerationStopReason.FINISHED else GenerationStopReason.WAITING_APPROVAL)
                break
            }

            // Persist the exact call IDs/arguments before claiming or running any effect.
            onCheckpoint(messages)
            var batchPaused = false
            var waitingForReview = false
            val executedTools = executeToolsInOrder(
                items = toolsToProcess,
                parallelSafe = { call ->
                    AgentToolPolicy.parallel(tools.find { it.name == call.toolName }, call)
                },
                execute = { tool ->
                        if (hasNewGoal() && !resuming) return@executeToolsInOrder tool.copy(
                            output = listOf(UIMessagePart.Text("""{"not_started":true,"reason":"goal_updated"}"""))
                        )
                        if (waitingForReview) return@executeToolsInOrder null
                        if (batchPaused || codingTask && repairStopped(tool) || personal && blocksRetry(tool)) {
                            batchPaused = true
                            return@executeToolsInOrder null
                        }
                        val executed = when (tool.approvalState) {
                            is ToolApprovalState.Denied -> {
                                // Tool was denied by user.
                                val reason = (tool.approvalState as ToolApprovalState.Denied).reason
                                tool.copy(
                                    output = listOf(
                                        UIMessagePart.Text(
                                            json.encodeToString(
                                                buildJsonObject {
                                                    put(
                                                        "error",
                                                        JsonPrimitive("Tool execution denied by user. Reason: ${reason.ifBlank { "No reason provided" }}")
                                                    )
                                                }
                                            )
                                        )
                                    )
                                )
                            }

                            is ToolApprovalState.Answered -> {
                                // Tool was answered by user (e.g., ask_user tool).
                                val answer = (tool.approvalState as ToolApprovalState.Answered).answer
                                tool.copy(output = listOf(UIMessagePart.Text(answer)))
                            }

                            is ToolApprovalState.Pending -> {
                                // Should not reach here, but just in case
                                null
                            }

                            else -> {
                                // Earlier calls can change this file. Bind automatic edits to the latest
                                // snapshot, but never refresh a hash the user already approved.
                                val definition = tools.find { it.name == tool.toolName }
                                val review = if ((codingTask || personal && tool.toolName.isAgentOperation()) &&
                                    tool.approvalState is ToolApprovalState.Auto) {
                                    definition?.prepareReview?.invoke(tool.inputAsJson())
                                } else null
                                if (definition != null && review?.requiresApproval == true) {
                                    waitingForReview = true
                                    return@executeToolsInOrder tool.copy(
                                        input = review.input.toString(), approvalState = ToolApprovalState.Pending,
                                    ).also { pending ->
                                        val remaining = messages.last().let { message ->
                                            message.copy(parts = message.parts.map { if (it == tool) pending else it })
                                        }
                                        bind(remaining, pending, definition,
                                            if (personal && !codingTask) batchDigest(remaining) else null)
                                    }
                                }
                                if (!onToolStarting(tool)) {
                                    return@executeToolsInOrder savedResult(tool) ?: tool.copy(
                                        output = listOf(UIMessagePart.Text(
                                            """{"error":"execution_not_replayed","execution_not_replayed":true,"message":"This call already has a durable execution record. Inspect its original result and current state; do not repeat its effect."}"""
                                        )),
                                    )
                                }
                                // Auto or Approved - execute the tool.
                                val toolStartedAt = clock.now()
                                runCatching {
                                    if (personal && tool.toolName.requiresBoundApproval() &&
                                        tool.approvalState is ToolApprovalState.Approved &&
                                        (definition == null || scope(lastMessage, tool, definition)
                                            ?.let { AgentApprovals.pending.consume(it, tool) } != true)) {
                                        batchPaused = true
                                        conversationId?.let { AgentApprovals.pending.cancel(it.toString()) }
                                        val error = heizige.kk.khatkit.app.core.data.ai.tools.deviceError("APPROVAL_EXPIRED")
                                        return@runCatching tool.copy(output = listOf(UIMessagePart.Text(
                                            JsonObject(error + ("not_started" to JsonPrimitive(true))).toString(),
                                        )))
                                    }
                                    val toolDef = definition ?: error("Tool ${tool.toolName} not found")
                                    val args = runCatching {
                                        json.parseToJsonElement(tool.input.ifBlank { "{}" })
                                    }.getOrElse {
                                        error("Invalid tool arguments JSON for ${tool.toolName}: ${it.message}")
                                    }
                                    Log.i(TAG, "generateText: executing tool ${toolDef.name}")
                                    val hookedArgs = heizige.kk.khatkit.app.core.data.ai.toolpkg.ToolPkgHooks.prepareToolArgs(
                                        enabled = settings.featureFlags.pluginHooksEnabled,
                                        toolName = tool.toolName,
                                        args = args,
                                    )
                                    if (review != null || tool.approvalState is ToolApprovalState.Approved) {
                                        check(hookedArgs == args) { "file_arguments_changed_after_review" }
                                    }
                                    if (hookedArgs != args) {
                                        check(!toolDef.needsApproval(hookedArgs)) { "tool_arguments_require_new_approval" }
                                    }
                                    if (tool.toolName == "device_apps" && tool.approvalState is ToolApprovalState.Auto) {
                                        check(hookedArgs == args && !toolDef.needsApproval(args)) { "APPROVAL_EXPIRED" }
                                    }
                                    val effective = review?.input ?: hookedArgs
                                    val result = if (environment != null && tool.toolName.startsWith("khatkit__")) {
                                        val revision = environment.policy.revision()
                                        val scope = heizige.kk.khatkit.bridge.CardCallScope(
                                            conversationId,
                                            allowsCard = { name ->
                                                environment.active() && environment.policy.revision() == revision &&
                                                    assistant.enabledCardNames?.contains(name) != false
                                            },
                                            recordRun = { id -> recordCardRun(tool.toolCallId, id) },
                                            approvedTool = tool.toolName.takeIf { tool.approvalState is ToolApprovalState.Approved },
                                        )
                                        kotlinx.coroutines.withContext(scope) { toolDef.execute(effective) }
                                    } else if (personal && tool.toolName in setOf("run_script", "wasm_run") &&
                                        tool.approvalState is ToolApprovalState.Approved &&
                                        effective is JsonObject && "device_action" in effective) {
                                        val permit = heizige.kk.khatkit.app.core.data.ai.tools.ScriptActionApproval(tool.toolName, effective)
                                        kotlinx.coroutines.withContext(permit) { toolDef.execute(effective) }
                                    } else toolDef.execute(effective)
                                    tool.copy(
                                        output = result,
                                        startedAt = toolStartedAt,
                                        finishedAt = clock.now(),
                                    )
                                }.getOrElse {
                                    // 取消必须向上传播，否则停止生成会被误报为工具执行错误
                                    if (it is CancellationException) throw it
                                    it.printStackTrace()
                                    tool.copy(
                                        output = listOf(
                                            UIMessagePart.Text(
                                                json.encodeToString(
                                                    buildJsonObject {
                                                        put(
                                                            "error",
                                                            JsonPrimitive(buildString {
                                                                append("[${it.javaClass.simpleName}] ${it.message}")
                                                            })
                                                        )
                                                    }
                                                )
                                            )
                                        ),
                                        startedAt = toolStartedAt,
                                        finishedAt = clock.now(),
                                    )
                                }
                            }
                        }
                        executed?.let {
                            // Keep exit codes and file/session references before presentation limits.
                            val indexed = it.copy(output = outputs.bound(it.output))
                            onToolFinished(if (it.toolName == "run_script") indexed else it)
                            indexed.also(onResultIndexed)
                        }
                },
                onCompleted = { batch ->
                    val completed = batch.filterNotNull()
                    val last = messages.last()
                    val updated = last.copy(parts = last.parts.map { part ->
                        if (part is UIMessagePart.Tool) {
                            completed.find { it.toolCallId == part.toolCallId } ?: part
                        } else part
                    })
                    val closed = if (personal && completed.any { it.stopsAgentBatch() }) {
                        batchPaused = true
                        conversationId?.let { AgentApprovals.pending.cancel(it.toString()) }
                        val calls = updated.getTools()
                        updated.cancelUnstartedCalls().also { stopped ->
                            stopped.getTools().filterIndexed { index, _ -> !calls[index].isExecuted }.forEach {
                                onToolFinished(it)
                                onResultIndexed(it)
                            }
                        }
                    } else updated
                    messages = messages.dropLast(1) + closed
                    // The durable request remains available even if result persistence is interrupted.
                    onCheckpoint(messages)
                    emit(GenerationChunk.Messages(messages))
                },
            ).filterNotNull()

            if (waitingForReview) {
                onStopped(GenerationStopReason.WAITING_APPROVAL)
                break
            }
            if (batchPaused || codingTask && repairStopped(null)) {
                onStopped(GenerationStopReason.REPAIR_PAUSED)
                break
            }
            if (executedTools.isEmpty()) {
                onStopped(GenerationStopReason.WAITING_APPROVAL)
                break
            }
            if (!codingTask && tools.any { it.name == REQUEST_PROJECT_SETUP } &&
                executedTools.last().requestsProjectSetup() && messages.last().getTools().all { it.isExecuted }) {
                onStopped(GenerationStopReason.WORKSPACE_REQUIRED)
                break
            }
            if (refreshDeviceTools != null && executedTools.any { it.needsCatalogueRefresh() }) {
                rebindCatalogue(respondingModel, refreshDeviceTools(respondingModel))
            }

            // 工具执行后通常会继续下一次模型请求；如果这一轮已经达到上下文阈值，
            // 先让上层压缩并替换本地消息，再进入下一步，避免把超长历史继续发送出去。
            val latestAssistant = messages.lastOrNull()
            if (
                onAutoCompress != null &&
                latestAssistant?.role == MessageRole.ASSISTANT &&
                latestAssistant.id != autoCompressedAssistantId &&
                latestAssistant.contextTokens() != null
            ) {
                val compressed = onAutoCompress(messages)
                if (compressed != messages) {
                    messages = compressed
                    autoCompressedAssistantId = latestAssistant.id
                    onCheckpoint(messages)
                    emit(
                        GenerationChunk.Messages(
                            messages.transforms(
                                transformers = outputTransformers,
                                context = context,
                                model = respondingModel,
                                assistant = assistant,
                                settings = settings,
                            )
                        )
                    )
                }
            }
            if (stepIndex == maxSteps - 1) onStopped(GenerationStopReason.STEP_LIMIT)
        }

    }.flowOn(Dispatchers.IO)

    private suspend fun generateInternal(
        amendments: List<String>,
        chargeRequest: (suspend (tokens: Long?, complete: Boolean) -> Boolean)?,
        assistant: Assistant,
        settings: Settings,
        messages: List<UIMessage>,
        onUpdateMessages: suspend (List<UIMessage>) -> Unit,
        transformers: List<MessageTransformer>,
        model: Model,
        providerImpl: Provider<ProviderSetting>,
        provider: ProviderSetting,
        tools: List<Tool>,
        memories: List<AssistantMemory>,
        stream: Boolean,
        processingStatus: MutableStateFlow<String?> = MutableStateFlow(null),
        conversationSystemPrompt: String? = null,
        conversationId: Uuid? = null,
        conversationModeInjectionIds: Set<Uuid> = emptySet(),
        conversationLorebookIds: Set<Uuid> = emptySet(),
        workspaceCwd: String? = null,
    ) {
        val internalMessages = buildList {
            val system = buildString {
                val effectiveSystemPrompt =
                    if (assistant.allowConversationSystemPrompt && !conversationSystemPrompt.isNullOrBlank()) {
                        conversationSystemPrompt
                    } else {
                        assistant.systemPrompt
                    }
                if (effectiveSystemPrompt.isNotBlank()) {
                    append(effectiveSystemPrompt)
                }
                appendLine()
                append(buildRoleIdentity(assistant))

                // 记忆
                if (assistant.enableMemory) {
                    appendLine()
                    append(buildMemoryPrompt(memories = memories))
                }
                // 工具prompt
                tools.forEach { tool ->
                    appendLine()
                    append(tool.systemPrompt(model, messages))
                }
            }
            if (system.isNotBlank()) {
                add(UIMessage.system(prompt = system).copy(isSynthetic = true))
            }
            addAll(messages.limitContext(assistant.contextMessageLimit))
            if (amendments.isNotEmpty()) {
                add(UIMessage.user(amendments.joinToString("\n\n", prefix = "Updates to the current task, in order:\n")))
            }
        }.transforms(
            transformers = transformers,
            context = context,
            model = model,
            assistant = assistant,
            settings = settings,
            conversationModeInjectionIds = conversationModeInjectionIds,
            conversationLorebookIds = conversationLorebookIds,
            processingStatus = processingStatus,
            workspaceCwd = workspaceCwd,
        )

        var messages: List<UIMessage> = messages
        val params = TextGenerationParams(
            model = model,
            temperature = assistant.temperature,
            topP = assistant.topP,
            maxTokens = assistant.maxTokens,
            tools = tools,
            reasoningLevel = assistant.reasoningLevel,
            customHeaders = buildList {
                addAll(assistant.customHeaders)
                addAll(model.customHeaders)
            },
            customBody = buildList {
                addAll(assistant.customBodies)
                addAll(model.customBodies)
            },
            sessionId = (conversationId ?: Uuid.random()).toString(),
        )
        try {
            if (stream) {
                // 每次重试都从本次模型调用开始前的消息快照重新合并，避免将重试响应
                // 追加到已经展示的半截回复后面。预先创建助手消息可让所有尝试复用同一 ID，
                // ChatManager 因而会覆盖当前分支，而不是创建新的候选消息。
                //
                // 「复用末尾助手消息」只在它属于**本次生成自己**时才成立，即它还没被
                // `ChatManager.stampGroupTurn` 盖上 `role_id`。群聊里上一位角色的发言
                // 同样是末尾的 ASSISTANT 消息，但那条已经 `roleId != null`（已提交、
                // 已计入 `committed_role_ids`），复用它会把本角色的回复**并进上一位的
                // 那条消息**（同一个 UIMessage 多出一个 Text part），随后
                // `stampGroupTurn` 因为找不到 `roleId == null` 的助手消息而返回 null，
                // 该角色被误判为「本轮没有产出内容」并写成 role_failed。
                //
                // 真机证据（pipeline 三角色，mock seq=1 角色A、seq=2 角色B）：落库的那条
                // 助手消息 `role_id="a"` 却有 A、B 两段正文，usage 是 B 的；而
                // `group_runs` 是 `status=FAILED / committed=["a"] / skipped=["c"] /
                // reason=role_failed / error_message=本轮没有产出内容`。请求本身是发的，
                // 断的是产出归属，不是模型调用。
                //
                // 单聊不受影响：那里 `roleId` 恒为 null，复用条件与改动前逐字相同。
                val reusableTrailingAssistant = messages.lastOrNull()
                    ?.let { it.role == MessageRole.ASSISTANT && it.roleId == null }
                    ?: false
                val responseBaseMessages =
                    if (reusableTrailingAssistant) {
                        messages
                    } else {
                        messages + UIMessage(
                            role = MessageRole.ASSISTANT,
                            parts = emptyList(),
                            modelId = model.id,
                        )
                    }
                var retryCount = 0

                while (true) {
                    val streamChunkHandler = StreamChunkHandler(model)
                    var attemptMessages = responseBaseMessages
                    try {
                        val requestUsage = meteredRequest(chargeRequest) {
                            providerImpl.streamText(
                                providerSetting = provider,
                                messages = internalMessages,
                                params = params
                            ).collect { chunk ->
                                if (chunk is StreamChunk.Usage) observe(chunk.usage)
                                if (chunk is StreamChunk.Finish) responseComplete = true
                                try {
                                    if (retryCount > 0) {
                                        processingStatus.value = null
                                    }
                                    attemptMessages = streamChunkHandler.handle(attemptMessages, chunk)
                                    onUpdateMessages(attemptMessages)
                                } catch (error: CancellationException) {
                                    throw error
                                } catch (error: Throwable) {
                                    // 下游消息转换或 UI 更新失败不属于网络故障，不能重放模型请求。
                                    throw StreamChunkHandlingException(error)
                                }
                            }
                            snapshot
                        }
                        // 每步结束记录「末次请求 usage / 累计请求次数」：lastUsage 取末次不累加，
                        // usage 才是多步累计值（占用条看 lastUsage，统计行看 usage）
                        messages = attemptMessages.withStepStats(
                            stepBase = responseBaseMessages.lastOrNull(),
                            stepUsage = requestUsage,
                        )
                        onUpdateMessages(messages)
                        runCatching {
                            usageRecorder.record(
                                source = UsageRecorder.SOURCE_CHAT,
                                usage = requestUsage,
                                providerId = provider.id.toString(),
                                modelId = model.id.toString(),
                                modelName = model.modelId,
                                assistantId = assistant.id.toString(),
                                conversationId = conversationId?.toString(),
                            )
                        }
                        break
                    } catch (error: Throwable) {
                        if (error is StreamChunkHandlingException) {
                            throw error.cause ?: error
                        }
                        retryCount = awaitNetworkRetryOrThrow(
                            error = error,
                            retryCount = retryCount,
                            processingStatus = processingStatus,
                            enabled = settings.networkSetting.enableAutoRetry,
                        )
                    }
                }
            } else {
                val result = executeProviderRequestWithRetry(
                    processingStatus = processingStatus,
                    enabled = settings.networkSetting.enableAutoRetry,
                ) {
                    meteredRequest(chargeRequest) {
                        providerImpl.generateText(
                            providerSetting = provider,
                            messages = internalMessages,
                            params = params,
                        ).also {
                            it.usage?.let(::observe)
                            responseComplete = true
                        }
                    }
                }
                // 与流式分支同一个坑：`handleTextGenerationResult` 在末尾消息与
                // `incoming` 同为 ASSISTANT 时会**并进**末尾那条。群聊里末尾那条是上一位
                // 角色已提交的发言（`roleId != null`），并进去会让本角色的产出丢失归属，
                // 随后 `stampGroupTurn` 找不到 `roleId == null` 的消息而误判本轮无产出。
                // 所以这里先把「已提交的末尾助手消息」摘掉，落到追加新消息的分支上。
                val mergeBase =
                    if (messages.lastOrNull()?.let { it.role == MessageRole.ASSISTANT && it.roleId == null } == true) {
                        messages
                    } else if (messages.lastOrNull()?.role == MessageRole.ASSISTANT) {
                        messages.dropLast(1)
                    } else {
                        messages
                    }
                val stepBase = mergeBase.lastOrNull()?.takeIf { it.role == MessageRole.ASSISTANT }
                messages = mergeBase.handleTextGenerationResult(result = result, model = model)
                    .withStepStats(stepBase = stepBase, stepUsage = result.usage)
                runCatching {
                    usageRecorder.record(
                        source = UsageRecorder.SOURCE_CHAT,
                        usage = result.usage,
                        providerId = provider.id.toString(),
                        modelId = model.id.toString(),
                        modelName = model.modelId,
                        assistantId = assistant.id.toString(),
                        conversationId = conversationId?.toString(),
                    )
                }
                onUpdateMessages(messages)
            }
        } finally {
            processingStatus.value = null
        }
    }

    private suspend fun <T> executeProviderRequestWithRetry(
        processingStatus: MutableStateFlow<String?>,
        enabled: Boolean,
        block: suspend () -> T,
    ): T {
        var retryCount = 0
        while (true) {
            try {
                return block()
            } catch (error: Throwable) {
                retryCount = awaitNetworkRetryOrThrow(
                    error = error,
                    retryCount = retryCount,
                    processingStatus = processingStatus,
                    enabled = enabled,
                )
            }
        }
    }

    private suspend fun awaitNetworkRetryOrThrow(
        error: Throwable,
        retryCount: Int,
        processingStatus: MutableStateFlow<String?>,
        enabled: Boolean,
    ): Int {
        // 用户主动停止生成时，底层连接也可能以 IOException("canceled") 收尾；
        // 先检查协程状态，确保取消不会被当作网络波动重新拉起。
        currentCoroutineContext().ensureActive()
        if (!enabled || error !is IOException || retryCount >= MAX_PROVIDER_NETWORK_RETRIES) {
            throw error
        }

        val nextRetryCount = retryCount + 1
        val retryDelay = INITIAL_PROVIDER_RETRY_DELAY_MS shl retryCount
        processingStatus.value = context.getString(
            R.string.chat_generation_network_retrying,
            getNetworkErrorMessage(error),
            nextRetryCount,
            MAX_PROVIDER_NETWORK_RETRIES,
        )
        Log.w(
            TAG,
            "Provider connection failed, retrying in ${retryDelay}ms " +
                    "($nextRetryCount/$MAX_PROVIDER_NETWORK_RETRIES)",
            error,
        )
        delay(retryDelay)
        return nextRetryCount
    }

    private fun getNetworkErrorMessage(error: IOException): String {
        val messageRes = when (error) {
            is UnknownHostException -> R.string.chat_generation_network_unknown_host
            is SocketTimeoutException -> R.string.chat_generation_network_timeout
            is ConnectException, is NoRouteToHostException -> R.string.chat_generation_network_unreachable
            else -> R.string.chat_generation_network_disconnected
        }
        return context.getString(messageRes)
    }

}

/**
 * 给所有模型提供本地图片工具路径；视觉模型仍保留原图 part。
 * 路径提示仅进入当前生成上下文，不写回会话数据库，也不改变聊天气泡。
 */
private fun List<UIMessage>.withLocalImagePathHints(uploadDirectory: File): List<UIMessage> {
    val index = indexOfLast { it.role == MessageRole.USER }
    if (index < 0) return this
    val message = this[index]
    val already = message.parts.filterIsInstance<UIMessagePart.Text>()
        .any { it.text.startsWith(IMAGE_PATH_HINT_PREFIX) }
    if (already) return this
    val hint = imageAttachmentPathHint(
        urls = message.parts.filterIsInstance<UIMessagePart.Image>().map { it.url },
        uploadDirectory = uploadDirectory,
    ) ?: return this
    return toMutableList().also { it[index] = message.copy(parts = message.parts + UIMessagePart.Text(hint)) }
}

/**
 * 给本步产生的助手消息补上用量统计字段。
 *
 * - [stepBase]：本步开始前那条助手消息（多轮工具调用复用它时带着上一步的统计）
 * - [stepUsage]：本步自己的 usage（末次请求），不累加
 * - usage 字段保持「多步累计」语义，与上游 AgentLoop.withStepStats 一致
 */
private fun List<UIMessage>.withStepStats(
    stepBase: UIMessage?,
    stepUsage: TokenUsage?,
): List<UIMessage> {
    val last = lastOrNull() ?: return this
    if (last.role != MessageRole.ASSISTANT) return this
    val updated = last.copy(
        usage = stepBase?.usage.sum(stepUsage) ?: last.usage,
        lastUsage = stepUsage ?: stepBase?.lastUsage ?: last.lastUsage,
        stepCount = (stepBase?.stepCount ?: 0) + 1,
    )
    return dropLast(1) + updated
}

private fun List<UIMessage>.withoutLocalImagePathHints(): List<UIMessage> = map { message ->
    message.copy(
        parts = message.parts.filterNot { part ->
            part is UIMessagePart.Text && part.text.startsWith(IMAGE_PATH_HINT_PREFIX)
        }
    )
}
