package heizige.kk.khatkit.app.feature.chat.eval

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
import org.robolectric.RuntimeEnvironment
import kotlin.uuid.Uuid

/** Reopen a file-backed Room database in a new repository. No Android process death is implied. */
internal class VibeLedger(val sample: VibeCase) {
    val context = RuntimeEnvironment.getApplication()
    private val name = "vibe-${sample.run}.db"
    suspend fun <T> open(block: suspend (AppDatabase, CodingRunRepository) -> T): T {
        val db = Room.databaseBuilder(context, AppDatabase::class.java, name).build()
        return try { block(db, CodingRunRepository(db)) } finally { db.close() }
    }
}

private suspend fun VibeLedger.compress(db: AppDatabase, repo: CodingRunRepository, binding: CodingRunBinding) {
    val scope = AppScope()
    try {
        val engine = PebbleEngine.Builder().build()
        val settings = SettingsRepository(context, scope) { engine }
        val model = Model(modelId = "summary-v1")
        val assistant = Assistant(id = Uuid.parse(binding.assistantId))
        settings.settingsFlow.value = Settings(
            providers = listOf(ProviderSetting.OpenAI(models = listOf(model))),
            chatModelId = model.id, compressModelId = model.id,
            assistants = listOf(assistant), assistantId = assistant.id,
        )
        val summary = "half-cent regression"
        val provider = ScriptedProvider(Replay("summary", model.modelId, 1, { false }) { step, messages ->
            val text = messages.single().toText()
            check(step == 0 && sample.prompt in text && "10 != 11" in text && "long-log" in text)
            UIMessage.assistant(summary)
        })
        val providers = ProviderManager(OkHttpClient(), context).apply { registerProvider("openai", provider) }
        val usage = UsageRecorder(db.usageRecordDao())
        val files = FilesManager(context, FilesRepository(db.managedFileDao()), scope)
        val manager = WorkspaceManager(sample.scratch.resolve("private"))
        val workspace = WorkspaceRepository(db.workspaceDao(), manager, RootfsInstaller(manager), settings)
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
            Base64ImageToLocalFileTransformer(files), codingRunManager = CodingRunManager(scope, repo, workspace))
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
        check(saved.toText() == summary)
        sample.fact("syntheticAfterReload", saved.isSynthetic)
        sample.fact("logChars", log.length)
        sample.fact("summaryChars", saved.toText().length)
        sample.event("compressed")
    } finally { scope.cancel() }
}

internal suspend fun recovery() = baseline("B06") {
    val cart = fixtures.resolve("B01")
    cart.resolve("project").copyRecursively(project)
    freeze()
    val binding = CodingRunBinding(Uuid.random().toString(), Uuid.random().toString(),
        Uuid.random().toString(), workspaceId.toString())
    val ledger = VibeLedger(this)
    val testHash = project.resolve("cart_test.mbt").fingerprint()
    val next = "round-half-up-and-retest"
    val id = ledger.open { db, repo ->
        val taskId = repo.start(binding, prompt).id
        repo.updatePlan(taskId, listOf(CodingPlanStep("fix", next)))
        check(repo.recordToolStarted(taskId, "edit-first", "workspace_edit_file"))
        edit("edit-first", "cart.mbt", "cents * percent / 100", "(cents * percent + 49) / 100")
        check("+ 49" in project.resolve("cart.mbt").readText())
        repo.recordToolResult(taskId, CodingToolEvidence("edit-first", "workspace_edit_file",
            path = "/workspace/cart.mbt", contentHash = project.resolve("cart.mbt").fingerprint()))
        check(repo.recordToolStarted(taskId, "check-1", "workspace_shell"))
        val failure = moonTest(project)
        check(failure.exit != 0 && failure.roundingFailure)
        fact("firstExit", failure.exit)
        event("check-1.failed")
        repo.recordToolResult(taskId, CodingToolEvidence("check-1", "workspace_shell",
            sessionId = "moon-session-1", failed = true, exitCode = failure.exit, errorCode = "rounding_10_expected_11"))
        ledger.compress(db, repo, binding)
        taskId
    }
    event("interrupted")
    val context = ledger.open { _, repo ->
        repo.recoverInterrupted()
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
        facts
    }
    edit("edit-repair", "cart.mbt", "+ 49", "+ 50", context)
    check(project.resolve("cart_test.mbt").fingerprint() == testHash)
    check(moonTest(project).passed(2))
    val judge = scratch.resolve("judge")
    project.copyRecursively(judge)
    cart.resolve("judge/hidden_test.mbt").copyTo(judge.resolve("hidden_test.mbt"))
    check(moonTest(judge).passed(3))
    fact("withHidden", 3)
    event("regression.passed")
    "passed"
}
