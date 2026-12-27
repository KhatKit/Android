package heizige.kk.khatkit.app.feature.orca.data

import heizige.kk.khatkit.workspace.WorkspaceManager
import heizige.kk.khatkit.engine.WasmScriptEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Never copy CLI messages into the assistant database or look in another workspace for a match. */
class CliHistoryRepository @Inject constructor(
    private val manager: WorkspaceManager,
    private val adapters: CliAdapterRepository,
) {
    internal suspend fun read(
        root: String, cli: OrcaCli, since: Long = 0, limit: Int = 20, sessionId: String? = null,
        active: CliHistoryModule? = null,
    ): List<CliHistoryEntry> = withContext(Dispatchers.IO) {
        try {
            // Android may address the same app-private parent through /data/user/0 or /data/data.
            // Normalize the trusted storage parent ONLY. The workspace, rootfs, transcript and all
            // guest-controlled path components must still pass the no-symlink checks in the reader.
            val workspace = manager.workspaceDir(root)
            val base = workspace.parentFile!!.canonicalFile.resolve(workspace.name)
            val files = manager.filesDir(root)
            val project = if (files.parentFile == workspace) base.resolve(files.name) else files
            val linux = base.resolve(manager.linuxDir(root).name)
            val home = linux.resolve("root")
            val present = when (cli) {
                OrcaCli.OpenCode -> home.resolve(".local/share/opencode").direct(true)
                OrcaCli.Codex -> home.resolve(".codex/sessions").direct(true)
                OrcaCli.Gemini -> home.resolve(".gemini/tmp").direct(true)
                OrcaCli.Claude -> home.resolve(".claude/projects").direct(true)
                OrcaCli.Aider -> project.resolve(".aider.chat.history.md").direct()
            }
            if (!present) return@withContext emptyList()
            if (active == null && adapters.releases.value == null) adapters.refresh()
            val release = active?.release ?: adapters.releases.value.orEmpty().singleOrNull { it.manifest.id == cli.executable }
                ?: return@withContext emptyList()
            if (release.manifest.id != cli.executable || "history" !in release.manifest.capabilities ||
                adapters.isRevoked(release)) return@withContext emptyList()
            WasmScriptEngine.Parser(active?.wasm ?: adapters.load(release)).use { parser ->
                CliHistoryReader(linux, project) { event ->
                    check(!adapters.isRevoked(release))
                    parser.handle(event)
                }.read(cli, since, limit, sessionId)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            emptyList() // Workspace was removed or access to an external project directory was revoked.
        }
    }
}

/** Pin the verified PTY bytes for the tab's lifetime, but never share mutable parser state. */
internal class CliHistoryModule(val release: CliRelease, val wasm: ByteArray)

/** Aider can only restore its *entire* shared log. Never pass it off as resuming one segment. */
internal fun CliHistoryEntry.resumeArguments(): List<String>? {
    if (!historyId.matches(id)) return null
    return when (cli) {
        OrcaCli.Claude, OrcaCli.Gemini -> listOf("--resume", id)
        OrcaCli.Codex -> listOf("resume", id)
        OrcaCli.OpenCode -> listOf("--session", id)
        OrcaCli.Aider -> null
    }
}
