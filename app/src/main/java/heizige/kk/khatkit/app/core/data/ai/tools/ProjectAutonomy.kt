package heizige.kk.khatkit.app.core.data.ai.tools

import heizige.kk.khatkit.ai.core.Tool
import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.app.core.data.db.entity.WorkspaceEntity
import heizige.kk.khatkit.app.core.data.repository.WorkspaceCommandGuard
import heizige.kk.khatkit.workspace.WorkspaceShellStatus
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

internal fun WorkspaceEntity.projectIdentity() =
    Json.encodeToString(listOf(id, createdAt.toString(), root, directoryPath))

private class ProjectAuthorizationChanged : Exception()

/** Only for an active, single-chat coding run. No new command executor or global approval override. */
internal fun Tool.withProjectAutonomy(
    workspace: WorkspaceEntity,
    enabled: () -> Boolean,
    revision: () -> String = { "" },
    current: suspend () -> WorkspaceEntity?,
): Tool {
    if (name != "workspace_shell" && name != "workspace_start_command") return this
    val initial = revision()
    fun authorized() = enabled() && initial == revision()
    if (!authorized() || workspace.shellStatus != WorkspaceShellStatus.READY.name) return this
    // Keep explicit user decisions, including an explicit request for per-command review.
    if (name in workspace.toolApprovalOverrides()) return this
    val original = this
    val guard = WorkspaceCommandGuard { latest ->
        if (latest == null || latest.shellStatus != WorkspaceShellStatus.READY.name ||
            latest.projectIdentity() != workspace.projectIdentity() ||
            latest.toolApprovalOverrides()[name] == true || !authorized()) throw ProjectAuthorizationChanged()
    }
    return copy(
        needsApproval = { input ->
            val foreground = input is JsonObject && (input["background"] == null || input["background"] == JsonPrimitive(false))
            !foreground || !authorized()
        },
        execute = { input ->
            try {
                guard.verify(current())
                withContext(guard) { original.execute(input) }
            } catch (_: ProjectAuthorizationChanged) {
                listOf(UIMessagePart.Text("""{"error":"PROJECT_AUTHORIZATION_CHANGED","retry":false}"""))
            }
        },
    )
}
