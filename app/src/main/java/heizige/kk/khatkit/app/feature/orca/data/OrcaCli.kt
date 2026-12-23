package heizige.kk.khatkit.app.feature.orca.data

import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.workspace.WorkspaceShellStatus

internal enum class OrcaCli(val executable: String, val packageName: String) {
    Claude("claude", "@anthropic-ai/claude-code"),
    Codex("codex", "@openai/codex"),
    Gemini("gemini", "@google/gemini-cli"),
    OpenCode("opencode", "opencode-ai"),
    Aider("aider", "aider-chat"),
}

internal data class CliProgram(val version: String? = null, val versionFailed: Boolean = false)

internal enum class CliFailure {
    Busy, Probe, Dependencies, AptIndex, AptFetch, AptInstall, Dns, Storage, Signature, Download, Timeout, Verification,
}

internal data class CliInventory(
    val programs: Map<OrcaCli, CliProgram>? = null,
    val scanning: Boolean = false,
    val installing: OrcaCli? = null,
    val failedInstall: OrcaCli? = null,
    val failure: CliFailure? = null,
) {
    val busy get() = scanning || installing != null
}

internal fun selectedWorkspace(spaces: List<WorkspaceEntity>, id: String?): WorkspaceEntity? =
    spaces.find { it.id == id } ?: spaces.filter { it.shellStatus == WorkspaceShellStatus.READY.name }
        .maxByOrNull { it.lastAccessAt ?: it.createdAt } ?: spaces.firstOrNull()
