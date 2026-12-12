package heizige.kk.khatkit.app.feature.chat.eval

import android.os.Looper
import androidx.room.Room
import heizige.kk.khatkit.ai.provider.Model
import heizige.kk.khatkit.ai.provider.ProviderManager
import heizige.kk.khatkit.ai.provider.ProviderSetting
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.app.AppScope
import heizige.kk.khatkit.app.core.data.ai.GenerationLoop
import heizige.kk.khatkit.app.core.data.ai.TranslationHandler
import heizige.kk.khatkit.app.core.data.ai.UsageRecorder
import heizige.kk.khatkit.app.core.data.ai.mcp.McpManager
import heizige.kk.khatkit.app.core.data.ai.tools.local.LocalTools
import heizige.kk.khatkit.app.core.data.ai.transformers.*
import heizige.kk.khatkit.app.core.data.datastore.Settings
import heizige.kk.khatkit.app.core.data.datastore.SettingsRepository
import heizige.kk.khatkit.app.core.data.db.AppDatabase
import heizige.kk.khatkit.app.core.data.db.fts.MessageFtsManager
import heizige.kk.khatkit.app.core.data.event.AppEventBus
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.files.SkillManager
import heizige.kk.khatkit.app.core.data.model.Assistant
import heizige.kk.khatkit.app.core.data.model.Conversation
import heizige.kk.khatkit.app.core.data.model.toMessageNode
import heizige.kk.khatkit.app.core.data.repository.*
import heizige.kk.khatkit.app.core.util.JsonInstant
import heizige.kk.khatkit.app.feature.chat.data.*
import heizige.kk.khatkit.app.feature.chat.helper.ChatManager
import heizige.kk.khatkit.app.feature.chat.helper.ChatToolFactory
import heizige.kk.khatkit.app.feature.chat.helper.CodingRunManager
import heizige.kk.khatkit.common.http.okhttp.OkHttpClient
import heizige.kk.khatkit.tts.provider.TTSManager
import heizige.kk.khatkit.workspace.RootfsInstaller
import heizige.kk.khatkit.workspace.WorkspaceManager
import io.pebbletemplates.pebble.PebbleEngine
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.job
import kotlinx.coroutines.withTimeout
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import kotlin.uuid.Uuid

/** Reopen a file-backed Room database in a new repository. No Android process death is implied. */
internal class VibeLedger(val sample: VibeCase) {
    val context = RuntimeEnvironment.getApplication()
    private val name = "vibe-${sample.run}.db"
    suspend fun <T> open(block: suspend (AppDatabase, CodingRunRepository) -> T): T {
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        return try { block(db, CodingRunRepository(db.codingRunDao(), newId = { sample.run })) }
        finally { db.close() }
    }
}

private const val SUMMARY = "half-cent regression"

private suspend fun VibeLedger.compress(
    db: AppDatabase, repo: CodingRunRepository, binding: CodingRunBinding,
    beforeCompression: suspend () -> Unit,
) {
    val scope = AppScope()
    val startup = AppScope()
    try {
        val engine = PebbleEngine.Builder().build()
        val settings = SettingsRepository(context, scope) { engine }
        val model = Model(modelId = "summary-v1")
        val assistant = Assistant(id = sample.assistantId, workspaceId = sample.workspaceId)
        settings.settingsFlow.value = Settings(
            providers = listOf(ProviderSetting.OpenAI(models = listOf(model))),
            chatModelId = model.id, compressModelId = model.id,
            assistants = listOf(assistant), assistantId = assistant.id,
        )
        val provider = ScriptedProvider(Replay("summary", model.modelId, 1, { false }) { step, messages ->
            val text = messages.single().toText()
            check(step == 0 && sample.prompt in text && "10 != 11" in text && "long-log" in text)
            UIMessage.assistant(SUMMARY)
        })
        val providers = ProviderManager(OkHttpClient(), context).apply { registerProvider("openai", provider) }
        val usage = UsageRecorder(db.usageRecordDao())
        val files = FilesManager(context, FilesRepository(db.managedFileDao()), scope)
        val manager = WorkspaceManager(sample.scratch.resolve("private"))
        val workspace = WorkspaceRepository(db.workspaceDao(), manager, RootfsInstaller(manager), settings)
        val runs = CodingRunManager(startup, repo, workspace)
        // Robolectric pauses the main looper while Room runs on its own executor.
        withTimeout(5000) {
            while (startup.coroutineContext.job.children.any()) {
                shadowOf(Looper.getMainLooper()).idle()
                delay(1)
            }
        }
        beforeCompression()
        val bus = AppEventBus()
        val memory = MemoryRepository(db.memorySpaceDao(), db.memoryChunkDao(), db.memoryGraphDao())
        val conversations = ConversationRepository(db.conversationDao(), db.messageNodeDao(), db, files, MessageFtsManager(db))
        val mcp = McpManager(settings, scope, files)
        val tools = ChatToolFactory(context, JsonInstant, memory, conversations,
            LocalTools(context, bus, TTSManager(context), settings), mcp, SkillManager(context, settings), workspace, files)
        val chat = ChatManager(context, scope, bus, settings, conversations, memory,
            MemoryExtractor(memory, providers, usage), GenerationLoop(context, providers, usage, JsonInstant),
            TranslationHandler(providers, usage), TemplateTransformer(engine, settings), providers, tools,
            mcp, files, workspace, FolderRepository(db.folderDao(), db.conversationDao()),
            PlaceholderTransformer(settings), OcrTransformer(context, settings, providers, usage),
            Base64ImageToLocalFileTransformer(files), codingRunManager = runs)
        val id = Uuid.parse(binding.conversationId)
        val branch = Uuid.parse(binding.branchId)
        val log = "10 != 11\n" + "long-log\n".repeat(16000)
        val conversation = Conversation.ofId(id, assistant.id, listOf(
            UIMessage.user(sample.prompt).copy(id = branch).toMessageNode(),
            UIMessage.assistant(log).toMessageNode(),
        ))
        db.openHelper.writableDatabase.execSQL(
            "CREATE TABLE IF NOT EXISTS message_fts(text, node_id, message_id, conversation_id, title, update_at)")
        conversations.insertConversation(conversation)
        chat.compressConversation(id, conversation, "", 128, keepRecentMessages = 0).getOrThrow()
        val saved = checkNotNull(conversations.getConversationById(id)).currentMessages.single()
        check(provider.requests == 1)
        check(saved.id == branch)
        check(saved.toText() == SUMMARY)
        sample.fact("syntheticAfterReload", saved.isSynthetic)
        sample.fact("logChars", log.length)
        sample.fact("summaryChars", saved.toText().length)
        sample.event("compressed")
    } finally {
        startup.cancel()
        scope.cancel()
    }
}

internal suspend fun recovery() = baseline("B06") {
    val cart = fixtures.resolve("B01")
    cart.resolve("project").copyRecursively(project)
    freeze()
    val binding = CodingRunBinding(Uuid.random().toString(), Uuid.random().toString(),
        assistantId.toString(), workspaceId.toString())
    val ledger = VibeLedger(this)
    val testHash = project.resolve("cart_test.mbt").fingerprint()
    val next = "round-half-up-and-retest"
    val id = run
    val journal = CodingChangeFileRepository(ledger.context.filesDir.resolve("coding_changes"))
    suspend fun CodingRunRepository.editCart(call: String, old: String, new: String, context: String = "") {
        check(recordToolStarted(id, call, "workspace_edit_file"))
        edit(call, "cart.mbt", old, new, context)
        val hash = project.resolve("cart.mbt").fingerprint()
        val change = journal.recorded(binding.workspaceId, id).single { it.afterSha256 == hash }
        check(change.state == CodingChangeState.APPLIED && change.path == "/workspace/cart.mbt")
        recordToolResult(id, CodingToolEvidence(call, "workspace_edit_file", path = change.path, contentHash = hash))
    }
    ledger.open { db, repo ->
        ledger.compress(db, repo, binding) {
            check(repo.start(binding, prompt).id == id)
            repo.updatePlan(id, listOf(CodingPlanStep("fix", next)))
            repo.editCart("edit-first", "cents * percent / 100", "(cents * percent + 49) / 100")
            check(repo.recordToolStarted(id, "check-1", "workspace_shell"))
            val failure = moonTest(project)
            check(failure.exit != 0 && failure.roundingFailure)
            fact("firstExit", failure.exit)
            event("check-1.failed")
            repo.recordToolResult(id, CodingToolEvidence("check-1", "workspace_shell",
                sessionId = "moon-session-1", failed = true, exitCode = failure.exit, errorCode = "rounding_10_expected_11"))
        }
        check(repo.get(id)?.status == CodingRunStatus.RUNNING) { "Interrupted before closing Room" }
        event("running_before_close")
    }
    ledger.open { db, repo ->
        check(repo.get(id)?.status == CodingRunStatus.RUNNING)
        check(repo.recoverInterrupted() == 1)
        event("interrupted")
        check(db.conversationDao().getConversationById(binding.conversationId)?.assistantId == binding.assistantId)
        val node = db.messageNodeDao().getNodesOfConversation(binding.conversationId).single()
        val saved = JsonInstant.decodeFromString<List<UIMessage>>(node.messages).single()
        check(saved.id.toString() == binding.branchId && saved.toText() == SUMMARY)
        check(repo.latestForBranch(binding.conversationId, binding.branchId)?.id == id)
        fact("restoredRuns", 1)
        val recovered = checkNotNull(repo.get(id))
        check(recovered.status == CodingRunStatus.INTERRUPTED && recovered.binding == binding)
        val facts = repo.continuationPrompt(id)
        val required = listOf(prompt, binding.cwd, "rounding_10_expected_11", "moon-session-1",
            "/workspace/cart.mbt", project.resolve("cart.mbt").fingerprint(), next)
        check(required.all { it in facts } && "long-log" !in facts)
        fact("recoveredFields", required.size)
        repo.resume(id, binding)
        check(!repo.recordToolStarted(id, "edit-first", "workspace_edit_file"))
        event("reconciled")
        repo.editCart("edit-repair", "+ 49", "+ 50", facts)
        check(project.resolve("cart_test.mbt").fingerprint() == testHash)
        val judge = scratch.resolve("judge")
        project.copyRecursively(judge)
        cart.resolve("judge/hidden_test.mbt").copyTo(judge.resolve("hidden_test.mbt"))
        for ((directory, count) in listOf(project to 2, judge to 3)) {
            val call = "check-$count"
            check(repo.recordToolStarted(id, call, "workspace_shell"))
            val result = moonTest(directory)
            repo.recordToolResult(id, CodingToolEvidence(call, "workspace_shell",
                sessionId = "moon-session-$count", failed = !result.passed(count), exitCode = result.exit))
            fact("$call.exit", result.exit)
            check(result.passed(count))
            event("$call.passed")
        }
        val tools = checkNotNull(repo.get(id)).tools.associateBy { it.toolCallId }
        check(tools.keys == setOf("edit-first", "check-1", "edit-repair", "check-2", "check-3"))
        check(tools.values.all { it.state == CodingToolState.COMPLETED && it.failed == (it.toolCallId == "check-1") })
        val changes = journal.recorded(binding.workspaceId, id)
        check(changes.size == 2 && changes.single { it.afterSha256 == tools.getValue("edit-repair").contentHash }
            .beforeSha256 == tools.getValue("edit-first").contentHash)
        fact("writes", changes.size)
        fact("ledgerCalls", tools.keys.sorted())
    }
    fact("withHidden", 3)
    event("regression.passed")
    "passed"
}
