package heizige.kk.khatkit.app.feature.chat.data

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** A task keeps its project and branch even when the assistant's current settings change. */
@Serializable
data class CodingRunBinding(
    val conversationId: String,
    val branchId: String,
    val assistantId: String,
    val workspaceId: String,
    val projectRoot: String = "/workspace",
    val cwd: String = "/workspace",
) {
    init {
        require(conversationId.isNotBlank() && branchId.isNotBlank()) { "Conversation and branch are required" }
        require(assistantId.isNotBlank() && workspaceId.isNotBlank()) { "Assistant and workspace are required" }
        require(projectRoot.isCanonicalWorkspacePath() && cwd.isCanonicalWorkspacePath()) {
            "Project paths must be normalized absolute paths inside /workspace"
        }
        require(cwd == projectRoot || cwd.startsWith(projectRoot.trimEnd('/') + "/")) {
            "Working directory is outside the project"
        }
    }
}

@Serializable
enum class CodingRunStatus {
    @SerialName("running") RUNNING,
    @SerialName("waiting_approval") WAITING_APPROVAL,
    @SerialName("waiting_user") WAITING_USER,
    @SerialName("paused") PAUSED,
    @SerialName("cancelled") CANCELLED,
    @SerialName("interrupted") INTERRUPTED,
    @SerialName("failed") FAILED,
    @SerialName("completed") COMPLETED;

    val wireName: String get() = name.lowercase()
    val isInFlight: Boolean get() = this in setOf(RUNNING, WAITING_APPROVAL, WAITING_USER)
    val canResume: Boolean get() = this in setOf(PAUSED, CANCELLED, INTERRUPTED, FAILED, WAITING_APPROVAL, WAITING_USER)

    companion object {
        fun fromWire(value: String): CodingRunStatus =
            entries.firstOrNull { it.wireName == value } ?: INTERRUPTED
    }
}

@Serializable
enum class CodingStepStatus {
    @SerialName("pending") PENDING,
    @SerialName("running") RUNNING,
    @SerialName("completed") COMPLETED,
    @SerialName("skipped") SKIPPED,
    @SerialName("failed") FAILED,
}

@Serializable
data class CodingPlanStep(
    val id: String,
    val title: String,
    val status: CodingStepStatus = CodingStepStatus.PENDING,
    val note: String? = null,
)

/** STARTED is recorded before execution; after process death its outcome is UNKNOWN, not retryable. */
@Serializable
enum class CodingToolState {
    @SerialName("not_started") NOT_STARTED,
    @SerialName("started") STARTED,
    @SerialName("completed") COMPLETED,
    @SerialName("unknown") UNKNOWN;

    val wireName: String get() = name.lowercase()

    companion object {
        fun fromWire(value: String): CodingToolState =
            entries.firstOrNull { it.wireName == value } ?: UNKNOWN
    }
}

/**
 * Facts and pointers only. Tool arguments, credentials and output bodies remain in their original
 * conversation/log stores rather than being copied into a second execution history.
 */
@Serializable
data class CodingToolEvidence(
    val toolCallId: String,
    val name: String,
    val state: CodingToolState = CodingToolState.COMPLETED,
    val sessionId: String? = null,
    val exitCode: Int? = null,
    val path: String? = null,
    val contentHash: String? = null,
    val logPath: String? = null,
    val failed: Boolean = false,
    val errorCode: String? = null,
    val startedAt: Long? = null,
    val finishedAt: Long? = null,
)

@Serializable
data class CodingRun(
    val id: String,
    val binding: CodingRunBinding,
    val goal: String,
    val status: CodingRunStatus,
    val plan: List<CodingPlanStep> = emptyList(),
    val tools: List<CodingToolEvidence> = emptyList(),
    val constraints: List<String> = emptyList(),
    val verificationCriteria: List<String> = emptyList(),
    val repositoryState: String? = null,
    val createdAt: Long,
    val updatedAt: Long,
    val endedAt: Long? = null,
    val reason: String? = null,
    val verification: CodingVerification = CodingVerification(),
) {
    val hasUncertainExecution: Boolean
        get() = tools.any { it.state == CodingToolState.STARTED || it.state == CodingToolState.UNKNOWN }

    fun hasMissingChanges(changes: List<CodingFileChange>): Boolean =
        tools.count {
            it.name in setOf("workspace_write_file", "workspace_edit_file") &&
                it.state == CodingToolState.COMPLETED && !it.failed && it.contentHash != null
        } > changes.size

    /** A completed tool must never be put back into the model's executable queue. */
    fun toolState(toolCallId: String): CodingToolState? =
        tools.firstOrNull { it.toolCallId == toolCallId }?.state

    fun requireMatchingBinding(expected: CodingRunBinding) {
        require(binding == expected) { "Coding task belongs to a different project or message branch" }
    }
}

private fun String.isCanonicalWorkspacePath(): Boolean =
    !contains('\u0000') &&
        (this == "/workspace" || startsWith("/workspace/")) &&
        !endsWith('/') &&
        split('/').drop(1).all { it.isNotBlank() && it != "." && it != ".." }
