package heizige.kk.khatkit.app.core.data.db.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Project task metadata; tool result bodies continue to live in conversation messages. */
@Entity(
    tableName = "coding_runs",
    indices = [
        Index(value = ["conversation_id", "branch_id"], unique = true),
        Index(value = ["status"]),
        Index(value = ["updated_at"]),
    ],
)
data class CodingRunEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "conversation_id") val conversationId: String,
    @ColumnInfo(name = "branch_id") val branchId: String,
    @ColumnInfo(name = "assistant_id") val assistantId: String,
    @ColumnInfo(name = "workspace_id") val workspaceId: String,
    @ColumnInfo(name = "project_root") val projectRoot: String,
    @ColumnInfo(name = "cwd") val cwd: String,
    @ColumnInfo(name = "goal") val goal: String,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "plan_json", defaultValue = "'[]'") val planJson: String = "[]",
    @ColumnInfo(name = "constraints_json", defaultValue = "'[]'") val constraintsJson: String = "[]",
    @ColumnInfo(name = "verification_json", defaultValue = "'[]'") val verificationJson: String = "[]",
    @ColumnInfo(name = "verification_report") val verificationReport: String? = null,
    @ColumnInfo(name = "repository_state") val repositoryState: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long? = null,
    @ColumnInfo(name = "reason") val reason: String? = null,
)

@Entity(
    tableName = "coding_run_tools",
    primaryKeys = ["run_id", "tool_call_id"],
    foreignKeys = [
        ForeignKey(
            entity = CodingRunEntity::class,
            parentColumns = ["id"],
            childColumns = ["run_id"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["run_id", "created_at"])],
)
data class CodingRunToolEntity(
    @ColumnInfo(name = "run_id") val runId: String,
    @ColumnInfo(name = "tool_call_id") val toolCallId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "state") val state: String,
    @ColumnInfo(name = "session_id") val sessionId: String? = null,
    @ColumnInfo(name = "exit_code") val exitCode: Int? = null,
    @ColumnInfo(name = "path") val path: String? = null,
    @ColumnInfo(name = "content_hash") val contentHash: String? = null,
    @ColumnInfo(name = "log_path") val logPath: String? = null,
    @ColumnInfo(name = "failed", defaultValue = "0") val failed: Boolean = false,
    @ColumnInfo(name = "error_code") val errorCode: String? = null,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "started_at") val startedAt: Long? = null,
    @ColumnInfo(name = "finished_at") val finishedAt: Long? = null,
)
