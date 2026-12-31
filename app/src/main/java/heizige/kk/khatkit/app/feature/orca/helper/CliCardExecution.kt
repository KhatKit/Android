package heizige.kk.khatkit.app.feature.orca.helper

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import heizige.kk.khatkit.app.core.data.ai.tools.CardWorkspace
import heizige.kk.khatkit.app.core.data.ai.tools.KhatKitToolProvider
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.network.McpToolResult
import heizige.kk.khatkit.app.feature.chat.data.*
import heizige.kk.khatkit.app.feature.chat.helper.CodingRunManager
import java.util.UUID
import javax.inject.Inject
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.serialization.json.JsonObject

class CliCardExecutions @Inject constructor(
    internal val provider: KhatKitToolProvider,
    private val workspaces: WorkspaceRepository,
    private val tasks: CodingRunManager,
    private val changes: CodingChangeRepository,
    @ApplicationContext private val context: Context,
) {
    internal fun create(owner: CliCardOwner) = CliCardExecution(owner, provider, workspaces, tasks, changes, context)
}

/** Lazily allocate an independent coding ledger. The CLI never receives assistant or conversation services. */
internal class CliCardExecution(
    val owner: CliCardOwner,
    private val provider: KhatKitToolProvider,
    private val workspaces: WorkspaceRepository,
    private val tasks: CodingRunManager,
    private val changes: CodingChangeRepository,
    private val context: Context,
) : CliCardRuntime {
    private var task: CodingRun? = null
    private val results = CliCardResults(context.filesDir)
    val edits = MutableStateFlow<List<CodingFileChange>>(emptyList())
    private val binding = CodingRunBinding("cli:${owner.session}", owner.generation,
        "cli:${owner.adapter}:${owner.digest}", owner.workspace)

    override suspend fun descriptors(grant: CliCardGrant) = provider.cliCards().filter {
        grant.cards[it.spec.name] == it.pin
    }.map { it.descriptor }

    override suspend fun search(query: String, grant: CliCardGrant) =
        provider.cliSearch(query, grant.cards.keys, grant.cloud)

    override suspend fun install(arguments: JsonObject) = provider.cliInstall(arguments)

    override suspend fun run(name: String, fingerprint: String, arguments: JsonObject): McpToolResult {
        check(workspaces.getById(owner.workspace)?.root == owner.root)
        val run = task ?: checkNotNull(tasks.prepare(binding, "CLI ${owner.adapter} · ${owner.session}"))
            .also { task = it }
        val workspace = CardWorkspace(owner.workspace, null, run.id, workspaces, changes,
            tasks.repository, binding.assistantId, binding.conversationId, context::getString)
        val call = UUID.randomUUID().toString()
        val tool = "khatkit__$name"
        check(tasks.repository.recordToolStarted(run.id, call, tool))
        val result = provider.cliRun(name, fingerprint, arguments, workspace)
        tasks.repository.recordToolResult(run.id, CodingToolEvidence(call, tool,
            failed = result.isError, finishedAt = System.currentTimeMillis()))
        edits.value = changes.list(owner.workspace, run.id)
        return results.protect(name, result)
    }

    override suspend fun read(ref: String, offset: Int) = results.read(ref, offset)

    suspend fun revert(change: CodingFileChange) {
        val run = requireNotNull(task)
        check(change in edits.value && workspaces.getById(owner.workspace)?.root == owner.root)
        try {
            changes.revert(owner.workspace, run.id, change.id)
        } finally {
            edits.value = changes.list(owner.workspace, run.id)
        }
    }

    suspend fun close() {
        results.clear()
        task?.let { tasks.interrupt(it.id, CodingRunStatus.INTERRUPTED, "cli_closed") }
    }
}
