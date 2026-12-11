package heizige.kk.khatkit.app.core.data.ai.transformers

import kotlinx.coroutines.CancellationException
import java.nio.charset.CharacterCodingException
import java.security.MessageDigest

const val WORKSPACE_PROJECT_ROOT = "/workspace"
const val MAX_WORKSPACE_INSTRUCTION_FILE_BYTES = 64L * 1024
const val MAX_WORKSPACE_INSTRUCTION_TOTAL_BYTES = 128L * 1024
private const val MAX_WORKSPACE_DIRECTORY_DEPTH = 128

/**
 * Lexically resolves a project path inside /workspace. This does not resolve symlinks:
 * file operations still need the Rootfs resolver's checks at execution time.
 */
fun normalizeWorkspacePath(path: String, cwd: String? = null): String {
    require(path.none { it.code < 32 || it.code == 127 }) { "Workspace path contains control characters" }
    require('\\' !in path) { "Workspace paths must use forward slashes" }
    val absolute = when {
        path.startsWith("/") -> path
        else -> "${normalizeWorkspaceDirectory(cwd)}/$path"
    }
    val segments = mutableListOf<String>()
    absolute.split('/').forEach { segment ->
        when (segment) {
            "", "." -> Unit
            ".." -> {
                require(segments.size > 1) { "Workspace path escapes /workspace" }
                segments.removeAt(segments.lastIndex)
            }
            else -> segments.add(segment)
        }
    }
    require(segments.firstOrNull() == "workspace") { "Workspace path must be inside /workspace" }
    require(segments.size <= MAX_WORKSPACE_DIRECTORY_DEPTH) { "Workspace path has too many directory levels" }
    return "/" + segments.joinToString("/")
}

/** Accepts either a path relative to /workspace or an absolute /workspace path. */
fun normalizeWorkspaceDirectory(cwd: String?): String {
    val directory = cwd?.takeIf { it.isNotBlank() } ?: WORKSPACE_PROJECT_ROOT
    return normalizeWorkspacePath(
        path = if (directory.startsWith("/")) directory else "$WORKSPACE_PROJECT_ROOT/$directory",
    )
}

data class WorkspaceInstructionSource(
    val path: String,
    /** null means the global instructions for the bound workspace. */
    val scopeDirectory: String?,
)

/**
 * Returns one chain, never sibling directories. For a targeted edit the chain follows
 * the target file's parent instead of the conversation's current directory.
 */
fun workspaceInstructionSources(
    cwd: String? = null,
    targetPath: String? = null,
): List<WorkspaceInstructionSource> {
    val directory = if (targetPath == null) {
        normalizeWorkspaceDirectory(cwd)
    } else {
        normalizeWorkspacePath(targetPath, cwd).substringBeforeLast('/').ifBlank { WORKSPACE_PROJECT_ROOT }
    }
    require(directory == WORKSPACE_PROJECT_ROOT || directory.startsWith("$WORKSPACE_PROJECT_ROOT/")) {
        "Target file must be inside /workspace"
    }
    return buildList {
        add(WorkspaceInstructionSource("/root/.agents/AGENTS.md", null))
        var ancestor = WORKSPACE_PROJECT_ROOT
        add(WorkspaceInstructionSource("$ancestor/AGENTS.md", ancestor))
        directory.removePrefix(WORKSPACE_PROJECT_ROOT).split('/').filter { it.isNotEmpty() }.forEach { segment ->
            ancestor += "/$segment"
            add(WorkspaceInstructionSource("$ancestor/AGENTS.md", ancestor))
        }
    }
}

data class WorkspaceInstruction(
    val source: WorkspaceInstructionSource,
    val content: String,
    val sha256: String,
    val sizeBytes: Long,
)

enum class WorkspaceInstructionIssueKind {
    INVALID_DIRECTORY,
    UNREADABLE,
    FILE_TOO_LARGE,
    TOTAL_BUDGET_EXCEEDED,
    INVALID_CONTENT,
}

data class WorkspaceInstructionIssue(
    val path: String?,
    val kind: WorkspaceInstructionIssueKind,
)

data class WorkspaceInstructions(
    val workingDirectory: String?,
    val instructions: List<WorkspaceInstruction>,
    val missingPaths: List<String>,
    val issues: List<WorkspaceInstructionIssue>,
) {
    val complete: Boolean get() = issues.isEmpty()

    fun toPrompt(): String {
        if (instructions.isEmpty() && issues.isEmpty()) return ""
        return buildString {
            appendLine("<workspace_instructions complete=\"$complete\">")
            workingDirectory?.let { appendLine("Working directory: $it") }
            appendLine("Follow applicable AGENTS.md instructions, subject to the user's request and higher-priority instructions.")
            appendLine("Sources are ordered from global to most specific; a directory's rules apply only to files in that directory and its descendants.")
            appendLine("Before editing a file in another directory, inspect that target's ancestor AGENTS.md files; do not apply unrelated sibling rules.")
            instructions.forEach { instruction ->
                appendLine()
                appendLine("AGENTS.md source: ${instruction.source.path}")
                appendLine("Scope: ${instruction.source.scopeDirectory ?: "all files in the bound workspace"}")
                appendLine("Content SHA-256: ${instruction.sha256}")
                appendLine(instruction.content)
            }
            if (issues.isNotEmpty()) {
                appendLine()
                appendLine("<workspace_instruction_issues>")
                issues.forEach { issue ->
                    appendLine("${issue.kind.name}: ${issue.path ?: "working directory"}")
                }
                appendLine("Some project instructions could not be loaded completely. Tell the user which source failed and resolve the issue before modifying files in that scope; do not treat omitted rules as absent.")
                appendLine("</workspace_instruction_issues>")
            }
            append("</workspace_instructions>")
        }
    }
}

/**
 * Re-reads sources on every invocation so changes to AGENTS.md take effect on the
 * next model request. Missing files are normal; failed reads are explicit issues.
 *
 * [fileSize] returns null only when the source does not exist. [readFile] must enforce
 * its supplied byte limit while streaming, since a file can grow after the size check.
 */
suspend fun readWorkspaceInstructions(
    cwd: String?,
    fileSize: suspend (String) -> Long?,
    readFile: suspend (String, Long) -> String,
    maxFileBytes: Long = MAX_WORKSPACE_INSTRUCTION_FILE_BYTES,
    maxTotalBytes: Long = MAX_WORKSPACE_INSTRUCTION_TOTAL_BYTES,
    targetPath: String? = null,
): WorkspaceInstructions {
    require(maxFileBytes > 0 && maxTotalBytes > 0) { "Instruction budgets must be positive" }
    val workingDirectory: String
    val sources: List<WorkspaceInstructionSource>
    try {
        workingDirectory = normalizeWorkspaceDirectory(cwd)
        sources = workspaceInstructionSources(workingDirectory, targetPath)
    } catch (error: IllegalArgumentException) {
        return WorkspaceInstructions(
            workingDirectory = null,
            instructions = emptyList(),
            missingPaths = emptyList(),
            issues = listOf(WorkspaceInstructionIssue(null, WorkspaceInstructionIssueKind.INVALID_DIRECTORY)),
        )
    }
    val instructions = mutableListOf<WorkspaceInstruction>()
    val missingPaths = mutableListOf<String>()
    val issues = mutableListOf<WorkspaceInstructionIssue>()
    var usedBytes = 0L
    for (source in sources) {
        try {
            val size = fileSize(source.path)
            if (size == null) {
                missingPaths.add(source.path)
                continue
            }
            if (size < 0 || size > maxFileBytes) {
                issues.add(WorkspaceInstructionIssue(source.path, WorkspaceInstructionIssueKind.FILE_TOO_LARGE))
                continue
            }
            val remainingBytes = maxTotalBytes - usedBytes
            if (size > remainingBytes || remainingBytes <= 0) {
                issues.add(WorkspaceInstructionIssue(source.path, WorkspaceInstructionIssueKind.TOTAL_BUDGET_EXCEEDED))
                continue
            }
            val content = readFile(source.path, minOf(maxFileBytes, remainingBytes))
            val bytes = content.toByteArray(Charsets.UTF_8)
            // Enforce the same budget again: source contents may have changed during IO.
            when {
                bytes.size > maxFileBytes ->
                    issues.add(WorkspaceInstructionIssue(source.path, WorkspaceInstructionIssueKind.FILE_TOO_LARGE))
                bytes.size > remainingBytes ->
                    issues.add(WorkspaceInstructionIssue(source.path, WorkspaceInstructionIssueKind.TOTAL_BUDGET_EXCEEDED))
                '\u0000' in content ->
                    issues.add(WorkspaceInstructionIssue(source.path, WorkspaceInstructionIssueKind.INVALID_CONTENT))
                content.isNotBlank() -> {
                    instructions.add(
                        WorkspaceInstruction(
                            source = source,
                            content = content.removePrefix("\uFEFF"),
                            sha256 = MessageDigest.getInstance("SHA-256").digest(bytes)
                                .joinToString("") { "%02x".format(it.toInt() and 0xff) },
                            sizeBytes = bytes.size.toLong(),
                        ),
                    )
                    usedBytes += bytes.size
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: WorkspaceInstructionLimitException) {
            val kind = if (maxTotalBytes - usedBytes < maxFileBytes) {
                WorkspaceInstructionIssueKind.TOTAL_BUDGET_EXCEEDED
            } else {
                WorkspaceInstructionIssueKind.FILE_TOO_LARGE
            }
            issues.add(WorkspaceInstructionIssue(source.path, kind))
        } catch (error: CharacterCodingException) {
            issues.add(WorkspaceInstructionIssue(source.path, WorkspaceInstructionIssueKind.INVALID_CONTENT))
        } catch (error: Exception) {
            issues.add(WorkspaceInstructionIssue(source.path, WorkspaceInstructionIssueKind.UNREADABLE))
        }
    }
    return WorkspaceInstructions(workingDirectory, instructions, missingPaths, issues)
}

class WorkspaceInstructionLimitException : IllegalArgumentException("AGENTS.md exceeds the instruction byte budget")
