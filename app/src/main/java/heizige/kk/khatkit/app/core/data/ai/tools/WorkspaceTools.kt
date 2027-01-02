package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.InputSchema
import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.core.ToolReview
import heizige.kk.khatkit.ai.ui.DiffMetadata
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.ai.ui.toMetadata
import heizige.kk.khatkit.app.core.data.ai.transformers.WorkspaceInstructions
import heizige.kk.khatkit.app.core.data.ai.transformers.loadWorkspaceInstructions
import heizige.kk.khatkit.app.feature.chat.data.CodingRunRepository
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspaceDirectory
import heizige.kk.khatkit.app.core.data.ai.transformers.normalizeWorkspacePath
import heizige.kk.khatkit.app.core.data.files.FilesManager
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.app.core.util.generateUnifiedDiff
import heizige.kk.khatkit.app.feature.chat.data.CodingChangeRepository
import heizige.kk.khatkit.workspace.WorkspaceManager
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

private const val SHELL_TIMEOUT_MAX_SECONDS = 600L
private const val MAX_INLINE_DIFF_CHARS = 256 * 1024

val WorkspaceToolDefaultApprovals: Map<String, Boolean> = mapOf(
    "workspace_read_file" to false,
    "workspace_list_files" to false,
    "workspace_search" to false,
    "workspace_write_file" to false,
    "workspace_edit_file" to false,
    "workspace_shell" to true,
    "workspace_start_command" to true,
    "workspace_read_command" to false,
    "workspace_list_commands" to false,
    "workspace_stop_command" to false,
)

fun resolveWorkspaceToolApproval(name: String, overrides: Map<String, Boolean>): Boolean =
    overrides[name] ?: WorkspaceToolDefaultApprovals[name] ?: false

internal suspend fun createWorkspaceTools(
    workspaceId: String?,
    workspaceRepository: WorkspaceRepository,
    filesManager: FilesManager,
    cwd: String? = null,
    runId: String? = null,
    changeRepository: CodingChangeRepository? = null,
    runs: CodingRunRepository? = null,
    wasmInputs: WasmDeviceInputs? = null,
): List<Tool> {
    if (workspaceId.isNullOrBlank()) return emptyList()
    val approvalOverrides = workspaceRepository.getById(workspaceId)?.toolApprovalOverrides().orEmpty()
    fun needsApproval(name: String) = resolveWorkspaceToolApproval(name, approvalOverrides)
    val workingDirectory = normalizeWorkspaceDirectory(cwd)
    return buildList {
        addAll(createWorkspaceReadTools(workspaceId, workspaceRepository, filesManager, workingDirectory, ::needsApproval))
        add(createWriteFileTool(workspaceId, ::needsApproval, workspaceRepository, workingDirectory, runId, changeRepository))
        add(createEditFileTool(workspaceId, ::needsApproval, workspaceRepository, workingDirectory, runId, changeRepository))
        add(createShellTool(workspaceId, ::needsApproval, workspaceRepository, workingDirectory))
        if (changeRepository != null && heizige.kk.khatkit.app.BuildConfig.KHATKIT_AGENT_MOONBIT) {
            addAll(MoonBitTools(workspaceId, workingDirectory, runId, workspaceRepository, changeRepository,
                filesManager::moonBitCache, wasmInputs).tools())
        }
        if (!runId.isNullOrBlank()) {
            addAll(createWorkspaceCommandTools(workspaceId, runId, workspaceRepository, workingDirectory, ::needsApproval, runs))
        }
    }
}

private fun createWriteFileTool(
    workspaceId: String,
    needsApproval: (String) -> Boolean,
    repository: WorkspaceRepository,
    cwd: String,
    runId: String?,
    changes: CodingChangeRepository?,
) = Tool(
    name = "workspace_write_file",
    description = "Atomically write a UTF-8 project file inside /workspace, with a task change record. " +
        "Read an existing file first and supply its full expected_sha256; new files use absent. " +
        "If instructions_review_required is returned, inspect the applicable rules and repeat with the returned instruction_versions. " +
        "Files are limited to 2 MiB. For a precise edit prefer workspace_edit_file.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                putProjectPath()
                put("text", workspaceStringProperty("Complete UTF-8 file content"))
                put("expected_sha256", workspaceStringProperty("Full hash from workspace_read_file, or absent for a new file"))
                put("overwrite", buildJsonObject {
                    put("type", "boolean")
                    put("description", "Allow replacing an existing file after its hash matches; default true")
                })
                putInstructionVersions()
            },
            required = listOf("path", "text"),
        )
    },
    needsApproval = { needsApproval("workspace_write_file") || it.requiresFileApproval(cwd, runId) },
    prepareReview = { reviewMoonBitChange(it, cwd, workspaceId, changes, edit = false) },
    execute = write@{ input ->
        val changeRepository = requireNotNull(changes) { "Coding task change recording is unavailable" }
        val owner = requireNotNull(runId) { "A coding task is required before writing files" }
        val params = input.jsonObject
        val path = normalizeWorkspacePath(params.requiredString("path"), cwd)
        val instructions = repository.loadWorkspaceInstructions(workspaceId, cwd, path)
        instructionsReviewResponse(instructions, params)?.let { return@write listOf(it) }
        val before = changeRepository.snapshot(workspaceId, path)
        val expected = params.string("expected_sha256") ?: if (!before.exists) "absent" else
            error("expected_sha256 is required for an existing file; read it before writing")
        val text = params.requiredString("text")
        val change = changeRepository.write(
            workspaceId, owner, path, text, expected,
            overwrite = params.boolean("overwrite", true),
        )
        listOf(UIMessagePart.Text(
            text = buildJsonObject {
                put("change_id", change.id)
                put("path", path)
                put("sha256", change.afterSha256)
                put("sizeBytes", text.toByteArray(Charsets.UTF_8).size)
                put("instruction_versions", instructions.versionsJson())
            }.toString(),
            metadata = boundedEditDiff(before.text, text, path),
        ))
    },
)

private fun createEditFileTool(
    workspaceId: String,
    needsApproval: (String) -> Boolean,
    repository: WorkspaceRepository,
    cwd: String,
    runId: String?,
    changes: CodingChangeRepository?,
) = Tool(
    name = "workspace_edit_file",
    description = "Edit a UTF-8 project file inside /workspace with a guarded atomic write and recorded diff. " +
        "old_text must occur once unless replace_all=true. Whitespace-tolerant line matching is used if an exact match is absent. " +
        "An optional expected_sha256 rejects edits based on a stale read. " +
        "If instructions_review_required is returned, inspect the rules and repeat with the returned instruction_versions.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                putProjectPath()
                put("old_text", workspaceStringProperty("Text to replace"))
                put("new_text", workspaceStringProperty("Replacement text"))
                put("expected_sha256", workspaceStringProperty("Optional full-file SHA-256 from the preceding read"))
                put("replace_all", buildJsonObject {
                    put("type", "boolean")
                    put("description", "Replace every occurrence; default false")
                })
                putInstructionVersions()
            },
            required = listOf("path", "old_text", "new_text"),
        )
    },
    needsApproval = { needsApproval("workspace_edit_file") || it.requiresFileApproval(cwd, runId) },
    prepareReview = { reviewMoonBitChange(it, cwd, workspaceId, changes, edit = true) },
    execute = edit@{ input ->
        val changeRepository = requireNotNull(changes) { "Coding task change recording is unavailable" }
        val owner = requireNotNull(runId) { "A coding task is required before editing files" }
        val params = input.jsonObject
        val path = normalizeWorkspacePath(params.requiredString("path"), cwd)
        val instructions = repository.loadWorkspaceInstructions(workspaceId, cwd, path)
        instructionsReviewResponse(instructions, params)?.let { return@edit listOf(it) }
        val oldText = params.requiredString("old_text")
        require(oldText.isNotEmpty()) { "old_text must not be empty" }
        val before = changeRepository.snapshot(workspaceId, path)
        require(before.exists) { "File does not exist: $path" }
        params.string("expected_sha256")?.let {
            require(it == before.sha256) { "file_conflict: the file changed since it was read" }
        }
        val replacement = replaceText(before.text, oldText, params.requiredString("new_text"), params.boolean("replace_all", false))
        val change = changeRepository.write(workspaceId, owner, path, replacement.updated, before.sha256)
        listOf(UIMessagePart.Text(
            text = buildJsonObject {
                put("change_id", change.id)
                put("path", path)
                put("sha256", change.afterSha256)
                put("replacements", replacement.replacements)
                if (replacement.strategy != ExactReplacer.name) put("matchStrategy", replacement.strategy)
                put("sizeBytes", replacement.updated.toByteArray(Charsets.UTF_8).size)
                put("instruction_versions", instructions.versionsJson())
            }.toString(),
            metadata = boundedEditDiff(before.text, replacement.updated, path),
        ))
    },
)

private fun createShellTool(
    workspaceId: String,
    needsApproval: (String) -> Boolean,
    repository: WorkspaceRepository,
    defaultCwd: String,
) = Tool(
    name = "workspace_shell",
    description = "Run a synchronous shell command in the bound Linux Rootfs. The project is mounted at /workspace. " +
        "cwd is an absolute project directory or relative to the current directory ($defaultCwd). " +
        "Default timeout is 30 seconds, maximum 600 seconds. Prefer workspace_start_command for long checks. " +
        "Shell changes are not individually reversible by coding_revert_change.",
    parameters = {
        InputSchema.Obj(
            properties = buildJsonObject {
                put("command", workspaceStringProperty("Shell command to run"))
                put("description", workspaceStringProperty("Optional short description shown as the step title"))
                put("cwd", workspaceStringProperty("Working directory; defaults to $defaultCwd"))
                put("timeout", workspaceIntegerProperty("Timeout seconds, default 30", 1, SHELL_TIMEOUT_MAX_SECONDS))
            },
            required = listOf("command"),
        )
    },
    needsApproval = { needsApproval("workspace_shell") },
    execute = { input ->
        val params = input.jsonObject
        val cwd = normalizeWorkspacePath(params.string("cwd") ?: defaultCwd, defaultCwd)
            .removePrefix("/workspace").trimStart('/')
        val timeout = params.string("timeout")?.toLongOrNull()
            ?.coerceIn(1, SHELL_TIMEOUT_MAX_SECONDS)?.times(1_000)
            ?: WorkspaceManager.DEFAULT_COMMAND_TIMEOUT_MS
        val result = repository.executeCommand(workspaceId, params.requiredString("command"), cwd, timeout)
        listOf(UIMessagePart.Text(buildJsonObject {
            put("exitCode", result.exitCode)
            put("stdout", result.stdout)
            put("stderr", result.stderr)
            put("timedOut", result.timedOut)
            put("truncated", result.truncated)
        }.toString()))
    },
)

/** A path's rules must be visible before the effect, and an edited rule file invalidates approval. */
internal fun instructionsReviewResponse(instructions: WorkspaceInstructions, params: JsonObject): UIMessagePart.Text? {
    if (!instructions.complete) return UIMessagePart.Text(buildJsonObject {
        put("error", "instructions_unavailable")
        put("instructions_complete", false)
        put("instructions", instructions.toPrompt())
    }.toString())
    if (instructions.instructions.isEmpty()) return null
    val supplied = params["instruction_versions"] as? JsonObject
    if (supplied == instructions.versionsJson()) return null
    return UIMessagePart.Text(buildJsonObject {
        put("error", "instructions_review_required")
        put("instructions_complete", true)
        put("instructions", instructions.toPrompt())
        put("instruction_versions", instructions.versionsJson())
    }.toString())
}

private fun WorkspaceInstructions.versionsJson() = buildJsonObject {
    instructions.forEach { put(it.source.path, it.sha256) }
}

private fun boundedEditDiff(before: String, after: String, path: String) =
    if (before.length + after.length <= MAX_INLINE_DIFF_CHARS) {
        generateUnifiedDiff(before, after, path)?.let { DiffMetadata(diff = it).toMetadata() }
    } else null

private fun JsonElement.requiresFileApproval(cwd: String, runId: String?): Boolean {
    val path = runCatching { normalizeWorkspacePath(jsonObject.requiredString("path"), cwd) }.getOrNull()
        ?: return true
    return !runId.isNullOrBlank() && path.isMoonBitTestFile()
}

private fun String.isMoonBitTestFile() = endsWith("_test.mbt") || endsWith("_wbtest.mbt")

// MoonBit also accepts test blocks in ordinary source files. Prefer a prompt to silently
// dropping a test, even if the token occurs in a comment or string.
private val moonBitTestToken = Regex("""\btest\b""")

private suspend fun reviewMoonBitChange(
    input: JsonElement,
    cwd: String,
    workspaceId: String,
    changes: CodingChangeRepository?,
    edit: Boolean,
): ToolReview {
    val params = input as? JsonObject ?: return ToolReview(input, true)
    val path = runCatching { normalizeWorkspacePath(params.requiredString("path"), cwd) }.getOrNull()
        ?: return ToolReview(input, true)
    if (!path.endsWith(".mbt")) return ToolReview(input, false)
    val before = try {
        requireNotNull(changes).snapshot(workspaceId, path)
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        return ToolReview(input, true)
    }
    // Never supply a missing hash for an overwrite. The model must have read that file.
    val bound = if (edit && params.string("expected_sha256") == null) {
        JsonObject(params + ("expected_sha256" to JsonPrimitive(before.sha256)))
    } else params
    return ToolReview(bound, path.isMoonBitTestFile() || moonBitTestToken.containsMatchIn(before.text))
}

private fun JsonObjectBuilder.putProjectPath() {
    put("path", workspaceStringProperty("Absolute path inside /workspace, or relative to the current project directory"))
}

internal fun JsonObjectBuilder.putInstructionVersions() {
    put("instruction_versions", buildJsonObject {
        put("type", "object")
        put("description", "Applicable AGENTS.md source paths mapped to their SHA-256 versions, as returned by the review response")
        put("additionalProperties", buildJsonObject { put("type", "string") })
    })
}

internal fun workspaceStringProperty(description: String) = buildJsonObject {
    put("type", "string")
    put("description", description)
}

internal fun workspaceIntegerProperty(description: String, min: Long, max: Long) = buildJsonObject {
    put("type", "integer")
    put("description", description)
    put("minimum", min)
    put("maximum", max)
}

internal fun JsonObject.string(name: String): String? = this[name]?.jsonPrimitive?.contentOrNull
internal fun JsonObject.requiredString(name: String): String = string(name) ?: error("$name is required")
private fun JsonObject.boolean(name: String, default: Boolean) =
    string(name)?.toBooleanStrictOrNull() ?: default
