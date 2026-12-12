package heizige.kk.khatkit.app.core.data.db.dao

import androidx.room.Dao
import androidx.room.Embedded
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Relation
import androidx.room.Transaction
import heizige.kk.khatkit.app.core.data.db.entity.CodingRunEntity
import heizige.kk.khatkit.app.core.data.db.entity.CodingRunToolEntity
import kotlinx.coroutines.flow.Flow

data class CodingRunWithTools(
    @Embedded val run: CodingRunEntity,
    @Relation(parentColumn = "id", entityColumn = "run_id") val tools: List<CodingRunToolEntity>,
)

@Dao
interface CodingRunDAO {
    @Query("SELECT * FROM coding_runs WHERE verification_report IS NOT NULL AND id > :after ORDER BY id LIMIT 32")
    suspend fun verificationPage(after: String): List<CodingRunEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRun(run: CodingRunEntity): Long

    @Transaction
    @Query("SELECT * FROM coding_runs WHERE id = :id")
    suspend fun get(id: String): CodingRunWithTools?

    @Transaction
    @Query("SELECT * FROM coding_runs WHERE conversation_id = :conversationId AND branch_id = :branchId LIMIT 1")
    suspend fun forBranch(conversationId: String, branchId: String): CodingRunWithTools?

    @Transaction
    @Query("SELECT * FROM coding_runs WHERE conversation_id = :conversationId AND branch_id = :branchId LIMIT 1")
    fun observeForBranch(conversationId: String, branchId: String): Flow<CodingRunWithTools?>

    @Transaction
    @Query("SELECT * FROM coding_runs WHERE id = :id")
    fun observe(id: String): Flow<CodingRunWithTools?>

    @Transaction
    @Query("SELECT * FROM coding_runs WHERE conversation_id = :conversationId ORDER BY updated_at DESC LIMIT :limit")
    fun observeConversation(conversationId: String, limit: Int): Flow<List<CodingRunWithTools>>

    @Transaction
    @Query("SELECT * FROM coding_runs WHERE conversation_id = :conversationId")
    suspend fun forConversation(conversationId: String): List<CodingRunWithTools>

    @Query(
        """
        UPDATE coding_runs SET plan_json = :plan,
          updated_at = CASE WHEN updated_at >= :now THEN updated_at + 1 ELSE :now END
        WHERE id = :id AND status != 'completed'
        """
    )
    suspend fun updatePlan(id: String, plan: String, now: Long): Int

    @Query("UPDATE coding_runs SET verification_report = :report WHERE id = :id AND verification_report IS :previous")
    suspend fun updateVerification(id: String, previous: String?, report: String): Int

    @Query(
        """
        UPDATE coding_runs SET status = :status, reason = :reason, updated_at = :now, ended_at = :endedAt
        WHERE id = :id AND status = :previousStatus AND updated_at = :previousUpdatedAt
          AND (:status != 'completed' OR NOT EXISTS (
            SELECT 1 FROM coding_run_tools
            WHERE run_id = :id AND state IN ('started', 'unknown')
          ))
        """
    )
    suspend fun changeStatus(
        id: String,
        status: String,
        reason: String?,
        now: Long,
        endedAt: Long?,
        previousStatus: String,
        previousUpdatedAt: Long,
    ): Int

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertTool(tool: CodingRunToolEntity): Long

    @Query("SELECT * FROM coding_run_tools WHERE run_id = :runId AND tool_call_id = :toolCallId")
    suspend fun tool(runId: String, toolCallId: String): CodingRunToolEntity?

    @Query(
        """
        UPDATE coding_run_tools SET state = 'started', started_at = :now
        WHERE run_id = :runId AND tool_call_id = :toolCallId AND state = 'not_started'
          AND finished_at IS NULL AND name = :name
          AND EXISTS (SELECT 1 FROM coding_runs WHERE id = :runId AND status = 'running')
        """
    )
    suspend fun claimTool(runId: String, toolCallId: String, name: String, now: Long): Int

    @Transaction
    suspend fun recordToolStarted(tool: CodingRunToolEntity): Boolean {
        insertTool(tool)
        return claimTool(tool.runId, tool.toolCallId, tool.name, tool.createdAt) == 1
    }

    @Query(
        """
        UPDATE coding_run_tools SET state = :state, session_id = :sessionId, exit_code = :exitCode,
          path = :path, content_hash = :contentHash, log_path = :logPath, failed = :failed,
          error_code = :errorCode, finished_at = :finishedAt
        WHERE run_id = :runId AND tool_call_id = :toolCallId AND state != 'completed'
          AND (finished_at IS NULL OR state = 'unknown')
        """
    )
    suspend fun recordToolResult(
        runId: String,
        toolCallId: String,
        state: String,
        sessionId: String?,
        exitCode: Int?,
        path: String?,
        contentHash: String?,
        logPath: String?,
        failed: Boolean,
        errorCode: String?,
        finishedAt: Long,
    ): Int

    @Query(
        """
        UPDATE coding_runs SET updated_at =
          CASE WHEN updated_at >= :now THEN updated_at + 1 ELSE :now END WHERE id = :runId
        """
    )
    suspend fun touch(runId: String, now: Long)

    @Query(
        """
        UPDATE coding_runs SET status = 'interrupted', reason = 'process_restarted',
          updated_at = :now, ended_at = :now
        WHERE status IN ('running', 'waiting_approval', 'waiting_user')
        """
    )
    suspend fun interruptRuns(now: Long): Int

    @Query(
        """
        UPDATE coding_run_tools SET state = 'unknown', error_code = 'process_restarted'
        WHERE state = 'started'
        """
    )
    suspend fun interruptTools(): Int

    @Transaction
    suspend fun recoverInterrupted(now: Long): Int {
        interruptTools()
        return interruptRuns(now)
    }

    @Query("DELETE FROM coding_runs WHERE conversation_id = :conversationId")
    suspend fun deleteForConversation(conversationId: String)
}
