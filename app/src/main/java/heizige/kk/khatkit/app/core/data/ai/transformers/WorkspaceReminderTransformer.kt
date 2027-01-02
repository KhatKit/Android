package heizige.kk.khatkit.app.core.data.ai.transformers

import heizige.kk.khatkit.ai.provider.ModelAbility

import heizige.kk.khatkit.ai.core.MessageRole
import heizige.kk.khatkit.ai.ui.UIMessage
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.repository.WorkspaceRepository
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction

/**
 * Workspace 系统提示注入转换器
 *
 * 当助手绑定了一个 shell 已就绪的 workspace 时, 在系统提示词中追加一段引导,
 * 让模型了解 workspace 环境与 workspace_* 工具的使用方式。
 * 同时读取全局、/workspace 和会话当前目录各级祖先的 AGENTS.md。
 */
class WorkspaceReminderTransformer(
    private val workspaceRepository: WorkspaceRepository,
) : InputMessageTransformer {
    override suspend fun transform(
        ctx: TransformerContext,
        messages: List<UIMessage>,
    ): List<UIMessage> {
        if (ModelAbility.TOOL !in ctx.model.abilities) return messages
        val workspaceId = ctx.assistant.workspaceId?.toString() ?: return messages
        val workspace = workspaceRepository.getById(workspaceId) ?: return messages
        // 与 ChatToolFactory.createWorkspaceToolsIfReady 保持一致: 仅在 shell 就绪时注入
        if (workspace.shellStatus != WorkspaceShellStatus.READY.name) return messages

        val instructions = workspaceRepository.loadWorkspaceInstructions(workspaceId, ctx.workspaceCwd)
        val prompt = buildWorkspacePrompt(workspace, instructions.workingDirectory) +
            "\n\n" + instructions.toPrompt()

        // 追加到第一条 system 消息; 若不存在则插入一条
        val systemIndex = messages.indexOfFirst { it.role == MessageRole.SYSTEM }
        return if (systemIndex >= 0) {
            messages.toMutableList().apply {
                this[systemIndex] = this[systemIndex]
                    .appendText("\n\n$prompt")
                    .copy(isSynthetic = true)
            }
        } else {
            listOf(UIMessage.system(prompt).copy(isSynthetic = true)) + messages
        }
    }
}

/** The same bounded Rootfs reader is used for the generation prompt and targeted file edits. */
suspend fun WorkspaceRepository.loadWorkspaceInstructions(
    workspaceId: String,
    cwd: String? = null,
    targetPath: String? = null,
): WorkspaceInstructions = readWorkspaceInstructions(
    cwd = cwd,
    targetPath = targetPath,
    fileSize = { path ->
        try {
            rootfsFileSize(workspaceId, path)
        } catch (error: IllegalArgumentException) {
            // Missing sources are optional. Other IO errors must remain visible.
            if (error.message == "File does not exist: $path") null else throw error
        }
    },
    readFile = { path, limit ->
        val bytes = InstructionBuffer(limit).use { output ->
            exportRootfsFile(workspaceId, path, output)
            output.toByteArray()
        }
        Charsets.UTF_8.newDecoder()
            .onMalformedInput(CodingErrorAction.REPORT)
            .onUnmappableCharacter(CodingErrorAction.REPORT)
            .decode(ByteBuffer.wrap(bytes))
            .toString()
    },
)

private fun buildWorkspacePrompt(workspace: WorkspaceEntity, cwd: String? = null): String = buildString {
    appendLine("<workspace>")
    appendLine("You have access to a persistent Linux workspace named \"${workspace.name}\", running in a proot rootfs environment.")
    appendLine("- The workspace files area is mounted at `/workspace`. Use it as your working directory; files written there persist across turns of this conversation.")
    appendLine("- All paths passed to workspace tools must be absolute and inside the Rootfs (for example `/workspace/notes.md`).")
    appendLine("- Available tools:")
    appendLine("  - `workspace_read_file`: read file contents.")
    appendLine("  - `workspace_write_file` / `workspace_edit_file`: create files, or make precise edits to existing files.")
    appendLine("  - `workspace_shell`: run shell commands (the files area is mounted at /workspace).")
    appendLine("- Prefer `workspace_shell` for tasks that standard Unix tools handle well, and prefer `workspace_edit_file` for targeted edits over rewriting whole files.")
    appendLine("- For requested implementation work, inspect the project, edit, run relevant checks, read the results, and fix failures within the task budget. Do not stop at a plan or claim unverified success.")
    appendLine("- For long checks use `workspace_start_command` when available, then `workspace_read_command` until exit. Report the exit code. Do not leave background commands running unless requested.")
    appendLine("- Respect approval requests and revocations. Never use shell as a substitute for denied tools. Project execution is not Android root.")
    appendLine("- The skills directory is mounted at `/skills`. Each skill is a subdirectory `/skills/<skill-name>/` containing a `SKILL.md` (with `name` and `description` frontmatter) plus any supporting files. Read a skill's `SKILL.md` before using it, and follow its instructions.")
    appendLine("- Built-in skills shipped with the app are mounted at `/builtin_skills/<skill-name>/` with the same layout. Treat `/builtin_skills` as READ-ONLY: you may read files and run scripts there, but never modify, overwrite, or delete anything. A skill in `/skills` with the same name overrides the built-in one.")
    appendLine("- Files the user uploaded are mounted at `/upload`. Treat `/upload` as READ-ONLY: read uploaded files from `/upload/<file-name>`, but never modify, overwrite, or delete anything there. If you need to change an uploaded file, copy it into `/workspace` first and edit the copy.")
    if (!cwd.isNullOrBlank()) {
        appendLine("- Current working directory: `$cwd`. Use this as the default context for file operations and shell commands.")
    }
    append("</workspace>")
}

/** Stops exporting as soon as a changing file exceeds its declared read budget. */
private class InstructionBuffer(private val limit: Long) : ByteArrayOutputStream() {
    override fun write(value: Int) {
        if (count.toLong() + 1 > limit) throw WorkspaceInstructionLimitException()
        super.write(value)
    }

    override fun write(bytes: ByteArray, offset: Int, length: Int) {
        if (count.toLong() + length > limit) throw WorkspaceInstructionLimitException()
        super.write(bytes, offset, length)
    }
}

private fun UIMessage.appendText(extra: String): UIMessage {
    val updatedParts = parts.toMutableList()
    val firstTextIndex = updatedParts.indexOfFirst { it is UIMessagePart.Text }
    if (firstTextIndex >= 0) {
        val text = updatedParts[firstTextIndex] as UIMessagePart.Text
        updatedParts[firstTextIndex] = text.copy(text = text.text + extra)
    } else {
        updatedParts.add(UIMessagePart.Text(extra))
    }
    return copy(parts = updatedParts)
}
