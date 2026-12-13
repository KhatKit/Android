package heizige.kk.khatkit.app.feature.chat.helper

import heizige.kk.khatkit.app.feature.chat.data.CodingRepair
import heizige.kk.khatkit.app.feature.chat.data.CodingVerification
import heizige.kk.khatkit.app.feature.chat.data.VerificationCheck
import heizige.kk.khatkit.app.feature.chat.data.VerificationKind
import heizige.kk.khatkit.app.feature.chat.data.VerificationTarget
import heizige.kk.khatkit.workspace.WorkspaceCommandRead
import heizige.kk.khatkit.workspace.WorkspaceCommandSession
import heizige.kk.khatkit.workspace.WorkspaceCommandState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CodingRepairTest {
    private val target = VerificationTarget("project", "/workspace", "revision", "initial", "moon")
    private val initial = CodingVerification(listOf(VerificationCheck("moon check", VerificationKind.COMPILE, "user")))

    private fun CodingVerification.check(
        index: Int,
        error: String = "Error: mismatched type",
        inputs: String = "version$index",
        complete: Boolean = true,
        exit: Int = 1,
        command: String = "moon check",
    ): CodingVerification {
        val session = WorkspaceCommandSession("s$index", "root", "run", command, "",
            WorkspaceCommandState.EXITED, exit, index.toLong(), index + 1L)
        val version = target.copy(inputs = inputs)
        return started("run", session, version).observed(
            WorkspaceCommandRead(session, "", "progress\n$error", 0, 0, !complete, true), version)
    }

    @Test fun sameSessionIsNotAnotherAttemptAndTwoUnchangedErrorsStop() {
        val first = initial.check(1)
        assertEquals(first, first.check(1))
        assertNull(first.repair.stopReason)
        assertEquals("repair_unchanged", first.check(2, inputs = "version1").repair.stopReason)
    }

    @Test fun baselineAllowsThreeRepairsButNoFourth() {
        val third = initial.check(1).check(2).check(3)
        assertNull(third.repair.stopReason)
        assertEquals("repair_issue_limit", third.check(4).repair.stopReason)
        assertEquals(3, third.check(4).repair.rounds)
    }

    @Test fun alternatingFailuresStopAfterSixRepairsAcrossReload() {
        var report = initial
        for (index in 1..7) {
            assertNull(report.repair.stopReason)
            report = report.check(index, "Error: ${index % 2}")
            report = Json.decodeFromString<CodingVerification>(Json.encodeToString(report))
        }
        assertEquals(6, report.repair.rounds)
        assertEquals("repair_total_limit", report.repair.stopReason)
    }

    @Test fun alternatingRequiredCommandsShareOneBudget() {
        var report = initial.copy(checks = initial.checks + VerificationCheck("moon test", VerificationKind.TEST, "user"))
        for (index in 1..7) {
            assertNull(report.repair.stopReason)
            report = report.check(index, command = if (index % 2 == 0) "moon test" else "moon check")
        }
        assertEquals(6, report.repair.rounds)
        assertEquals("repair_total_limit", report.repair.stopReason)
    }

    @Test fun exhaustedCompilerIssueCannotReopenAfterAnotherRequiredCheck() {
        val failed = initial.copy(checks = initial.checks + VerificationCheck("moon test", VerificationKind.TEST, "user"))
            .check(1).check(2).check(3).check(4, command = "moon test")
        assertNull(failed.repair.stopReason)
        val restored = Json.decodeFromString<CodingVerification>(Json.encodeToString(failed))
        val exhausted = restored.check(5, inputs = "version4").repair
        assertEquals("repair_issue_limit", exhausted.stopReason)
        assertEquals(3, exhausted.rounds)
        assertEquals("s5", exhausted.lastFailure?.sessionId)
    }

    @Test fun unchangedTestFailureAfterCompilerErrorStopsOnlyOnSecondSession() {
        val baseline = initial.copy(checks = initial.checks + VerificationCheck("moon test", VerificationKind.TEST, "user"))
            .check(1, inputs = "v1")
        val failed = baseline.check(2, "Failed: checkout", inputs = "v1", command = "moon test")
        assertNull(failed.repair.stopReason)
        assertEquals(failed, failed.check(2, "Failed: checkout", inputs = "v1", command = "moon test"))
        val restored = Json.decodeFromString<CodingVerification>(Json.encodeToString(failed))
        val repeated = restored.check(3, "Failed: checkout", inputs = "v1", command = "moon test")
        assertEquals("repair_unchanged", repeated.repair.stopReason)
        assertEquals(0, repeated.repair.rounds)
    }

    @Test fun incompleteLogsAndMissingToolchainDontChargeRounds() {
        val failed = initial.check(1)
        for (report in listOf(failed.check(2, complete = false), failed.check(2, exit = 127))) {
            assertEquals("repair_evidence_missing", report.repair.stopReason)
            assertEquals(0, report.repair.rounds)
        }
    }

    @Test fun passingLastAllowedRoundPreservesHistory() {
        val report = initial.check(1).check(2).check(3).check(4, exit = 0)
        assertNull(report.repair.stopReason)
        assertEquals(3, report.repair.rounds)
        assertEquals(4, report.attempts.size)
        assertNull(report.repair.pending)
    }

    @Test fun eitherBudgetStopsAndUnknownUsageIsNotFree() {
        val policy = CodingRepair(tokenLimit = 100, costLimitMicros = 40)
        assertEquals("repair_token_limit", policy.charge(100, 1).stopReason)
        assertEquals("repair_cost_limit", policy.charge(40, 20).charge(20, 20).stopReason)
        assertEquals("repair_usage_unknown", policy.charge(null, 1).stopReason)
        assertEquals("repair_usage_unknown", policy.charge(1, null).stopReason)
        assertEquals(17L, policy.charge(17, null).tokens)
        assertEquals(12L, policy.charge(null, 12).costMicros)
    }
}
