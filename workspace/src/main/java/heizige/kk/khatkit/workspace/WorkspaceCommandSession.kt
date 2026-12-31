package heizige.kk.khatkit.workspace

/** A terminal state never implies success: only EXITED with exitCode == 0 does. */
enum class WorkspaceCommandState {
    RUNNING,
    EXITED,
    TIMED_OUT,
    CANCELLED,
    INTERRUPTED,
}

data class WorkspaceCommandSession(
    val id: String,
    val root: String,
    val ownerId: String,
    val command: String,
    val cwd: String,
    val state: WorkspaceCommandState,
    val exitCode: Int? = null,
    val startedAt: Long,
    val finishedAt: Long? = null,
    val truncated: Boolean = false,
    /** Launch or log IO failures are explicit; they are not fabricated shell exit codes. */
    val failure: String? = null,
    val background: Boolean = false,
)

/**
 * Offsets are UTF-8 byte positions in the retained stdout/stderr files.
 * The reader never splits a UTF-8 code point, so every returned offset can be reused.
 */
data class WorkspaceCommandRead(
    val session: WorkspaceCommandSession,
    val stdout: String,
    val stderr: String,
    val nextStdoutOffset: Long,
    val nextStderrOffset: Long,
    val hasMore: Boolean,
    val logsAvailable: Boolean = false,
)
