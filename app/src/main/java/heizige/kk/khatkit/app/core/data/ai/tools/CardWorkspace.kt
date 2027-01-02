package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.ai.transformers.loadWorkspaceInstructions
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspacePath
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeRepository
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import heizige.kk.khatkit.bridge.FsBridge
import heizige.kk.khatkit.bridge.UiBridge
import heizige.kk.khatkit.card.CardManifest
import java.io.File
import java.nio.file.Files
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject

private const val MAX_BYTES = 256 * 1024
private val listingTools = setOf("vibe_file_list", "vibe_project_map", "vibe_find_files")
private val fileReaders = setOf(
    "vibe_file_read", "vibe_read_lines", "vibe_code_outline", "vibe_code_context",
    "vibe_edit_preview", "vibe_build_diagnostics",
)
private val editTools = setOf("vibe_file_write", "vibe_file_replace")

internal fun String.isProjectTool(): Boolean {
    if (startsWith("workspace_") || startsWith("coding_") || this in moonBitToolNames) return true
    if (!startsWith("khatkit__")) return false
    val card = removePrefix("khatkit__")
    return card in projectMethods || card in listingTools || card in editTools ||
        card in fileReaders || card == "vibe_code_search"
}

internal fun CardManifest.usesCardWorkspace() =
    name in projectMethods || "fs:workspace" in capabilities && "/workspace" in permissions.fsRead &&
        (name in listingTools || name in editTools || name in fileReaders || name == "vibe_code_search")

internal data class PreparedProject(val fs: ProjectCardFs? = null, val review: UIMessagePart.Text? = null)

/** Captured by the assistant's tool set, never derived from model-supplied workspace IDs. */
class CardWorkspace(
    private val id: String,
    private val cwd: String?,
    private val runId: String?,
    private val repository: WorkspaceRepository,
    private val changes: CodingChangeRepository?,
    private val runs: CodingRunRepository? = null,
    private val assistant: String? = null,
    private val conversation: String? = null,
    private val title: ((Int) -> String)? = null,
) {
    internal suspend fun prepare(
        manifest: CardManifest,
        args: JsonObject,
        interactive: Boolean,
    ): PreparedProject {
        val name = manifest.name
        if (name in projectMethods) {
            val session = ProjectCardSession(
                manifest, jsonToMap(args).filterKeys { !it.startsWith("__khatkit_") }, interactive,
                id, cwd, runId, assistant, conversation, repository, runs, changes, title,
            )
            return PreparedProject(session)
        }
        val path = normalizeWorkspacePath(args.requiredString("path"), cwd)
        val target = repository.resolveProjectPath(id, path)
        val overrides = requireNotNull(repository.getById(id)).toolApprovalOverrides()
        val access = when (name) {
            in listingTools -> listOf("workspace_list_files")
            "vibe_code_search" -> listOf("workspace_list_files", "workspace_read_file", "workspace_search")
            else -> listOf("workspace_read_file")
        }
        check(access.none { resolveWorkspaceToolApproval(it, overrides) }) {
            "Use the workspace tools for operations requiring explicit read approval"
        }
        val save: ((String, String?) -> Unit)? = if (name in editTools) {
            check(interactive && "/workspace" in manifest.permissions.fsWrite) { "Interactive write required" }
            val owner = requireNotNull(runId) { "A coding task is required before writing files" }
            val journal = requireNotNull(changes)
            suspend fun review() = instructionsReviewResponse(repository.loadWorkspaceInstructions(id, cwd, path), args)
            review()?.let { return PreparedProject(review = it) }
            val write: (String, String?) -> Unit = { content, expected ->
                runBlocking {
                    check(review() == null) { "Project instructions changed. Review them again." }
                    val before = journal.snapshot(id, path)
                    check(if (before.exists) before.text == expected else expected == null) { "Target changed" }
                    journal.write(id, owner, path, content, expectedSha256 = before.sha256)
                    Unit
                }
            }
            write
        } else null
        return PreparedProject(ProjectCardFs(name, path, target, cwd, save))
    }
}

/** Only the requested file, or the files returned by this invocation's bounded listing. */
internal open class ProjectCardFs(
    private val name: String,
    private val path: String,
    private val target: File?,
    private val cwd: String? = null,
    private val save: ((String, String?) -> Unit)? = null,
) : FsBridge {
    private val files = mutableMapOf<String, File>().apply { if (target != null) put(path, target) }
    private var inspected = false
    private var original: String? = null
    private var approvedContent: String? = null

    // Bind a single confirmation to the exact edit requested by the assistant, not a card-supplied preview.
    fun confirmationUi(host: UiBridge, title: String, args: JsonObject): UiBridge? {
        if (save == null) return null
        return object : UiBridge by host {
            override fun confirm(title: String, message: String, danger: Boolean): Boolean =
                confirmEdit(host, args)

            private fun confirmEdit(host: UiBridge, args: JsonObject): Boolean {
                approvedContent = null
                check(inspected)
                val replacement: String
                val preview: String
                if (name == "vibe_file_replace") {
                    val old = args.requiredString("old_text")
                    val new = args.requiredString("new_text")
                    val source = requireNotNull(original)
                    val index = source.indexOf(old)
                    require(old.isNotEmpty() && index >= 0 && source.lastIndexOf(old) == index)
                    replacement = source.replaceRange(index, index + old.length, new)
                    preview = "− ${old.take(160)}\n+ ${new.take(160)}"
                } else {
                    require(args.string("expected_content") == original)
                    replacement = args.requiredString("content")
                    preview = replacement.take(240)
                }
                val accepted = host.confirm(title, "$path\n\n$preview", true)
                if (accepted) approvedContent = replacement
                return accepted
            }
        }
    }

    private fun file(request: String): File {
        val normalized = normalizeWorkspacePath(request, cwd)
        val file = files[normalized] ?: error("Outside requested path")
        check(file.canonicalFile == file && !Files.isSymbolicLink(file.toPath())) { "Unsupported symbolic path" }
        return file
    }

    override fun stat(path: String): Map<String, Any?> {
        val file = file(path)
        require(file.exists()) { "File does not exist" }
        return mapOf("path" to path, "name" to file.name, "size" to file.length(), "isDir" to file.isDirectory)
    }

    override fun exists(path: String): Boolean = file(path).exists().also {
        if (!it) inspected = true
    }

    override fun list(path: String, recursive: Boolean, limit: Int): List<Map<String, Any?>> {
        val root = file(path)
        require((name in listingTools || name == "vibe_code_search") && root == target && root.isDirectory)
        return root.walkTopDown().maxDepth(if (recursive) 64 else 1)
            .onEnter {
                it.canonicalFile == it && !Files.isSymbolicLink(it.toPath()) &&
                    (it == root || !recursive || it.name !in setOf(".git", ".gradle", "node_modules", "_build"))
            }
            .drop(1).filter { it.canonicalFile == it && !Files.isSymbolicLink(it.toPath()) }
            .take(limit.coerceIn(1, 300)).map {
                val child = "${this.path}/${it.relativeTo(root).invariantSeparatorsPath}"
                files[child] = it
                stat(child)
            }.toList()
    }

    override fun read(path: String): String {
        val file = file(path)
        require(name !in listingTools && file.isFile && file.length() <= MAX_BYTES)
        val bytes = file.inputStream().use { stream ->
            val buffer = ByteArray(file.length().toInt().coerceIn(0, MAX_BYTES) + 1)
            var size = 0
            while (size < buffer.size) {
                val count = stream.read(buffer, size, buffer.size - size)
                if (count < 0) break
                size += count
            }
            require(size < buffer.size) { "File changed while reading" }
            buffer.copyOf(size)
        }
        require(bytes.size <= MAX_BYTES && 0.toByte() !in bytes) { "Expected a bounded text file" }
        val text = bytes.decodeToString(throwOnInvalidSequence = true)
        if (save != null && !inspected) {
            inspected = true
            original = text
        }
        return text
    }

    override fun write(path: String, content: String, append: Boolean) {
        require(file(path) == target && !append && inspected && content.toByteArray().size <= MAX_BYTES)
        check(approvedContent == content) { "Write was not confirmed" }
        approvedContent = null
        inspected = false
        requireNotNull(save)(content, original)
    }

    private fun unsupported(): Nothing = error("Unsupported workspace card operation")
    override fun copy(src: String, dst: String) = unsupported()
    override fun move(src: String, dst: String) = unsupported()
    override fun mkdir(path: String) = unsupported()
    override fun delete(path: String, recursive: Boolean) = unsupported()
    override fun zip(paths: List<String>, output: String) = unsupported()
    override fun unzip(zipPath: String, output: String) = unsupported()
    override fun readBase64(path: String) = unsupported()
    override fun saveBase64(data: String, outputPath: String) = unsupported()
    override fun openDir(path: String) = unsupported()
}
