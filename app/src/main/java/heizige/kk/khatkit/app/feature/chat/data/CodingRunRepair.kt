package heizige.kk.khatkit.app.feature.chat.data

import heizige.kk.khatkit.workspace.WorkspaceCommandRead
import java.security.MessageDigest
import kotlinx.serialization.Serializable

@Serializable
data class RepairFailure(
    val sessionId: String,
    val command: String,
    val issue: String,
    val inputs: String,
    val line: Int,
    val stderr: Boolean,
)

/** A failed baseline opens an issue. A subsequent check of that issue closes one repair round. */
@Serializable
data class CodingRepair(
    val pending: RepairFailure? = null,
    val lastFailure: RepairFailure? = null,
    val rounds: Int = 0,
    val byIssue: Map<String, Int> = emptyMap(),
    val tokenLimit: Long? = null,
    val costLimitMicros: Long? = null,
    val tokens: Long = 0,
    val costMicros: Long = 0,
    val stopReason: String? = null,
) {
    val budgeted: Boolean get() = tokenLimit != null || costLimitMicros != null

    fun charge(used: Long?, micros: Long?, complete: Boolean = true): CodingRepair {
        if (stopReason != null) return this
        val total = tokens + (used ?: 0L).coerceIn(0L, Long.MAX_VALUE - tokens)
        val cost = costMicros + (micros ?: 0L).coerceIn(0L, Long.MAX_VALUE - costMicros)
        return copy(tokens = total, costMicros = cost, stopReason = when {
            tokenLimit != null && total >= tokenLimit -> "repair_token_limit"
            costLimitMicros != null && cost >= costLimitMicros -> "repair_cost_limit"
            budgeted && !complete -> "repair_usage_unknown"
            tokenLimit != null && (used == null || used <= 0) -> "repair_usage_unknown"
            costLimitMicros != null && (micros == null || micros < 0) -> "repair_usage_unknown"
            else -> null
        })
    }

    internal fun observe(attempt: VerificationAttempt, read: WorkspaceCommandRead, current: VerificationTarget?): CodingRepair {
        if (stopReason != null || attempt.status == CodingVerificationStatus.RUNNING) return this
        if (attempt.target == null || attempt.target != current || attempt.logPath == null ||
            read.session.truncated || read.hasMore || attempt.exitCode in setOf(126, 127) ||
            attempt.status !in setOf(CodingVerificationStatus.PASSED, CodingVerificationStatus.FAILED)) {
            return copy(stopReason = "repair_evidence_missing")
        }
        val failure = if (attempt.status == CodingVerificationStatus.FAILED) {
            read.firstFailure(current.inputs) ?: return copy(stopReason = "repair_evidence_missing")
        } else null
        val previous = lastFailure ?: pending
        if (failure != null && failure.issue == previous?.issue && failure.inputs == previous.inputs) {
            return copy(lastFailure = failure, stopReason = "repair_unchanged")
        }
        // A second baseline on unchanged inputs is not a repair of the first.
        // Keep it for repeat detection without replacing the outstanding check.
        val otherCommand = pending != null && pending.command != attempt.command
        if (otherCommand && failure == null) return this
        val baseline = otherCommand && pending.inputs == current.inputs && previous?.command == pending.command
        val repaired = pending?.takeUnless { baseline }
        val total = if (repaired == null) rounds else rounds + 1
        val counts = if (repaired == null) byIssue else byIssue + (repaired.issue to (1 + (byIssue[repaired.issue] ?: 0)))
        return copy(pending = if (baseline) pending else failure, lastFailure = failure, rounds = total, byIssue = counts, stopReason = when {
            failure == null -> null
            total >= 6 -> "repair_total_limit"
            (counts[failure.issue] ?: 0) >= 3 -> "repair_issue_limit"
            else -> null
        })
    }
}

private val diagnostic = Regex("""(?i)\berror\b|\berror\s*\[|\bfail(?:ed|ure)?\b|\bpanic\b|\.mbt:\d+""")

/** Keep a log pointer and fingerprint. Do not duplicate project source or raw diagnostics in Room. */
private fun WorkspaceCommandRead.firstFailure(inputs: String): RepairFailure? {
    for ((isError, text) in listOf(true to stderr, false to stdout)) {
        val line = text.lineSequence().withIndex().firstOrNull { diagnostic.containsMatchIn(it.value) } ?: continue
        val key = session.command + "\u0000" + line.value.trim()
        val issue = MessageDigest.getInstance("SHA-256").digest(key.toByteArray()).joinToString("") { "%02x".format(it) }
        return RepairFailure(session.id, session.command, issue, inputs, line.index + 1, isError)
    }
    return null
}
