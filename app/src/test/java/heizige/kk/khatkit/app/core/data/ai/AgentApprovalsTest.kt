package heizige.kk.khatkit.app.core.data.ai

import heizige.kk.khatkit.ai.ui.UIMessagePart
import heizige.kk.khatkit.ai.ui.ToolApprovalState
import org.junit.Assert.*
import org.junit.Test

class AgentApprovalsTest {
    private var now = 7L
    private val approvals = AgentApprovals { now }
    private val scope = ApprovalScope("a", "chat", "task", "branch", "message", "revision")
    private val call = UIMessagePart.Tool("id", "device_apps", """{"target":"first"}""")

    @Test fun resumedBatchChecksAutomaticCallsBeforeConsumingAnyApproval() {
        val auto = UIMessagePart.Tool("read", "device_info", """{"field":"battery"}""")
        val pending = call.copy(approvalState = ToolApprovalState.Pending)
        val approved = call.copy(approvalState = ToolApprovalState.Approved)
        fun digest(vararg tools: UIMessagePart.Tool) = tools.toList().approvalBatchDigest { null }
        approvals.issue(scope, pending, digest(auto, pending))
        val valid = digest(auto, approved)
        assertTrue(approvals.matchesBatch(scope, approved, valid))
        assertFalse(approvals.matchesBatch(scope, approved, digest(approved, auto)))
        assertFalse(approvals.matchesBatch(scope, approved, digest(approved)))
        assertFalse(approvals.matchesBatch(scope, approved, digest(auto.copy(input = "{}"), approved)))
        assertFalse(approvals.matchesBatch(scope, approved, listOf(auto, approved).approvalBatchDigest { "changed" }))
        assertFalse(AgentApprovals { now }.matchesBatch(scope, approved, valid))
        assertTrue(approvals.consume(scope, approved))
        assertFalse(approvals.matchesBatch(scope, approved, valid))
    }

    @Test fun everyDimensionMustMatchAndConsumptionIsSingleUse() {
        for (other in listOf(scope.copy(assistant = "b"), scope.copy(chat = "other"), scope.copy(task = "other"),
            scope.copy(branch = "other"), scope.copy(message = "other"), scope.copy(revision = "changed"),
            scope.copy(target = "different-backend"))) {
            approvals.issue(scope, call)
            assertFalse(approvals.consume(other, call))
        }
        for (other in listOf(call.copy(toolName = "device_action"), call.copy(toolCallId = "new"),
            call.copy(input = """{"target":"second"}"""))) {
            approvals.issue(scope, call)
            assertFalse(approvals.consume(scope, other))
        }
        approvals.issue(scope, call)
        assertTrue(approvals.consume(scope, call))
        assertFalse(approvals.consume(scope, call))
    }

    @Test fun restartCancellationAndTimeoutInvalidateOnlyRelevantTickets() {
        approvals.issue(scope, call)
        assertFalse(AgentApprovals { now }.consume(scope, call))
        approvals.cancel("other")
        assertTrue(approvals.consume(scope, call))
        approvals.issue(scope, call)
        approvals.cancel(scope.chat)
        assertFalse(approvals.consume(scope, call))
        approvals.issue(scope, call)
        now += 600_000
        assertFalse(approvals.consume(scope, call))
    }
}
