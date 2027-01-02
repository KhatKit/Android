package heizige.kk.khatkit.app.feature.chat.data

import heizige.kk.khatkit.workspace.WorkspaceCommandRead
import heizige.kk.khatkit.workspace.WorkspaceCommandSession
import heizige.kk.khatkit.workspace.WorkspaceCommandState
import kotlinx.serialization.Serializable

@Serializable
enum class CodingVerificationStatus { NOT_RUN, RUNNING, PASSED, FAILED, PARTIAL, BLOCKED }

@Serializable
enum class VerificationKind { COMPILE, TEST, INTERACTION, MANUAL }

@Serializable
data class VerificationCheck(
    val command: String,
    val kind: VerificationKind,
    val origin: String,
    val required: Boolean = true,
)

@Serializable
data class VerificationTarget(
    val workspace: String,
    val cwd: String,
    val revision: String,
    val inputs: String,
    val toolchain: String,
    val executor: String = "local",
)

@Serializable
data class VerificationAttempt(
    val runId: String,
    val sessionId: String,
    val command: String,
    val target: VerificationTarget?,
    val startedAt: Long,
    val status: CodingVerificationStatus = CodingVerificationStatus.RUNNING,
    val exitCode: Int? = null,
    val assertions: Int? = null,
    val finishedAt: Long? = null,
    val logPath: String? = null,
)

@Serializable
data class CodingVerification(
    val checks: List<VerificationCheck> = emptyList(),
    val attempts: List<VerificationAttempt> = emptyList(),
    val current: VerificationTarget? = null,
    val blocked: Boolean = false,
    val pendingLaunches: Set<String> = emptySet(),
    val repair: CodingRepair = CodingRepair(),
) {
    fun blocksMutation(): Boolean = repairBlock != null ||
        attempts.any { it.status == CodingVerificationStatus.RUNNING }

    fun blocksCompletion(): Boolean = blocksMutation() || repair.pending != null ||
        checks.any { it.required && it.kind in commandKinds && statusFor(it.command) != CodingVerificationStatus.PASSED }

    /** Missing session data and lost logs must survive a process restart as a closed gate. */
    val repairBlock: String? get() {
        repair.stopReason?.let { return it }
        if (pendingLaunches.isNotEmpty()) return "repair_launch_unknown"
        if (attempts.isEmpty()) return null
        if (!consistent || blocked) return "repair_evidence_missing"
        val latest = attempts.associateBy { it.command }
        for (check in checks.filter { it.required }) {
            val attempt = latest[check.command] ?: continue
            if (attempt.status == CodingVerificationStatus.RUNNING) continue
            if (attempt.status == CodingVerificationStatus.BLOCKED || attempt.logPath.isNullOrBlank() ||
                attempt.target == null || attempt.finishedAt == null || attempt.exitCode == null) {
                return "repair_evidence_missing"
            }
        }
        return null
    }

    val consistent: Boolean get() {
        val commands = checks.map { it.command }.toSet()
        return commands.size == checks.size && commands.containsAll(pendingLaunches) &&
            attempts.all { it.command in commands } && attempts.distinctBy { it.sessionId }.size == attempts.size
    }

    fun statusFor(command: String): CodingVerificationStatus {
        if (blocked || !consistent || command in pendingLaunches) return CodingVerificationStatus.BLOCKED
        val check = checks.singleOrNull { it.command == command } ?: return CodingVerificationStatus.BLOCKED
        val attempt = attempts.lastOrNull { it.command == command } ?: return CodingVerificationStatus.NOT_RUN
        return effectiveStatus(check, attempt)
    }

    private fun effectiveStatus(check: VerificationCheck, attempt: VerificationAttempt): CodingVerificationStatus {
        if (attempt.target == null) return CodingVerificationStatus.BLOCKED
        if (attempt.status == CodingVerificationStatus.RUNNING) return CodingVerificationStatus.RUNNING
        if (current == null) return CodingVerificationStatus.BLOCKED
        if (attempt.target != current) return CodingVerificationStatus.PARTIAL
        if (attempt.status == CodingVerificationStatus.PASSED &&
            (attempt.logPath.isNullOrBlank() || attempt.exitCode != 0 || attempt.finishedAt == null ||
                check.kind !in commandKinds || (check.kind == VerificationKind.TEST && (attempt.assertions ?: 0) <= 0))) {
            return CodingVerificationStatus.BLOCKED
        }
        return attempt.status
    }

    val status: CodingVerificationStatus
        get() {
            if (blocked || !consistent || pendingLaunches.isNotEmpty()) return CodingVerificationStatus.BLOCKED
            val latest = attempts.associateBy { it.command }
            if (latest.values.any { it.status == CodingVerificationStatus.RUNNING }) return CodingVerificationStatus.RUNNING
            val required = checks.filter { it.required }
            if (required.isEmpty() || attempts.isEmpty()) return CodingVerificationStatus.NOT_RUN
            val states = required.map { check ->
                latest[check.command]?.let { effectiveStatus(check, it) }
            }
            return when {
                current == null || required.any { latest[it.command]?.let { attempt -> attempt.target == null } == true } ->
                    CodingVerificationStatus.BLOCKED
                CodingVerificationStatus.FAILED in states -> CodingVerificationStatus.FAILED
                CodingVerificationStatus.BLOCKED in states -> CodingVerificationStatus.BLOCKED
                states.all { it == CodingVerificationStatus.PASSED } -> CodingVerificationStatus.PASSED
                else -> CodingVerificationStatus.PARTIAL
            }
        }

    fun launching(command: String) = copy(current = null, pendingLaunches = pendingLaunches + command)

    fun started(runId: String, session: WorkspaceCommandSession, target: VerificationTarget?): CodingVerification {
        if (session.ownerId != runId || (target != null && session.directory != target.cwd) ||
            checks.none { it.command == session.command && it.kind in commandKinds } ||
            attempts.any { it.sessionId == session.id }) return this
        return copy(current = target, pendingLaunches = pendingLaunches - session.command, attempts = attempts + VerificationAttempt(
            runId, session.id, session.command, target, session.startedAt,
            status = if (target == null) CodingVerificationStatus.BLOCKED else CodingVerificationStatus.RUNNING,
        ))
    }

    fun observed(read: WorkspaceCommandRead, target: VerificationTarget?, gradleReport: Int? = null): CodingVerification {
        val session = read.session
        val attempt = attempts.singleOrNull { it.sessionId == session.id } ?: return this
        val check = checks.singleOrNull { it.command == attempt.command } ?: return copy(blocked = true)
        val assertions = if (check.kind == VerificationKind.TEST) read.testCount(gradleReport) else null
        val status = when {
            attempt.target == null || session.ownerId != attempt.runId || session.command != attempt.command ||
                session.directory != attempt.target.cwd || session.startedAt != attempt.startedAt ->
                CodingVerificationStatus.BLOCKED
            session.state == WorkspaceCommandState.RUNNING -> CodingVerificationStatus.RUNNING
            session.state != WorkspaceCommandState.EXITED || session.finishedAt == null ||
                session.exitCode == null || session.failure != null -> CodingVerificationStatus.BLOCKED
            session.exitCode != 0 -> CodingVerificationStatus.FAILED
            !read.logsAvailable || session.truncated || read.hasMore ||
                read.hasSkippedTasks() ||
                (check.kind == VerificationKind.TEST && assertions == null) -> CodingVerificationStatus.BLOCKED
            target != attempt.target -> CodingVerificationStatus.BLOCKED
            else -> CodingVerificationStatus.PASSED
        }
        val updated = attempt.copy(
            status = status, exitCode = session.exitCode, assertions = assertions, finishedAt = session.finishedAt,
            logPath = if (read.logsAvailable) "command_sessions/${session.id}" else null,
        )
        val nextRepair = if (check.required && attempt.status == CodingVerificationStatus.RUNNING &&
            !blocked && consistent && attempts.lastOrNull { it.command == attempt.command } == attempt) {
            repair.observe(updated, read, target)
        } else repair
        return copy(current = target, attempts = attempts.map { if (it == attempt) updated else it }, repair = nextRepair)
    }
}

private val commandKinds = setOf(VerificationKind.TEST, VerificationKind.COMPILE)
private val skipped = Regex("""(?im)\b(?:SKIPPED|NO-SOURCE)\s*$|\b[1-9]\d*\s+skipped\b""")
private val WorkspaceCommandSession.directory get() = "/workspace" + cwd.trim('/').let { if (it.isEmpty()) "" else "/$it" }
private val moonSummary = Regex("""Total tests: (\d+), passed: (\d+), failed: (\d+)\.""")

private val ansi = Regex("""\u001B\[[0-9;]*m""")
private val npmSummary = Regex("""Tests:\s+(\d+) passed, (\d+) total|Tests\s+(\d+) passed \((\d+)\)|(\d+) passing \([^)]+\)""")
private val gradleSummary = Regex("""(\d+) tests? completed(?:, 0 failed)?(?:, 0 skipped)?""")
private val failedSummary = Regex("""(?i)\b[1-9]\d* (?:failed|pending|todo|cancelled|failing)\b|^(?:FAIL |not ok |BUILD FAILED)""")

private fun WorkspaceCommandRead.hasSkippedTasks(): Boolean {
    val text = ansi.replace("$stdout\n$stderr", "")
    // Android builds normally contain unrelated NO-SOURCE tasks (e.g. Java compilation).
    return if (session.command.startsWith("./gradlew ")) text.lineSequence().any {
        skipped.containsMatchIn(it) && (!it.startsWith("> Task ") ||
            it.substringBeforeLast(' ').substringAfterLast(':') in session.command.split(' ').map { arg -> arg.substringAfterLast(':') })
    } else skipped.containsMatchIn(text)
}

internal fun WorkspaceCommandRead.testCount(gradleReport: Int?): Int? {
    val lines = ansi.replace("$stdout\n$stderr", "").lines().map { it.trim() }
    if (lines.any { failedSummary.containsMatchIn(it) }) return null
    if (session.command.startsWith("./gradlew ")) {
        val reports = lines.filter { Regex("""^\d+ tests? completed.*""").matches(it) }
        if (reports.isEmpty()) return gradleReport?.takeIf { it > 0 }
        val count = gradleSummary.matchEntire(reports.singleOrNull() ?: return null)
            ?.groupValues?.get(1)?.toIntOrNull() ?: return null
        return count.takeIf { it > 0 && (gradleReport == null || gradleReport == it) }
    }
    if (session.command.substringBefore(" --") == "npm test") {
        val summaries = lines.filter { it.startsWith("Tests:") || it.startsWith("Tests ") || " passing (" in it }
        if (summaries.isNotEmpty()) {
            val groups = npmSummary.matchEntire(summaries.singleOrNull() ?: return null)?.groupValues ?: return null
            val counts = groups.drop(1).filter(String::isNotEmpty).map { it.toIntOrNull() ?: return null }
            return counts.distinct().singleOrNull()?.takeIf { it > 0 }
        }
        // Node's TAP and spec reporters.
        fun metric(key: String) = lines.map { it.removePrefix("# ").removePrefix("ℹ ") }
            .filter { it.startsWith("$key ") }.singleOrNull()?.substringAfter(' ')?.toIntOrNull()
        return metric("tests")?.takeIf { count ->
            count > 0 && metric("pass") == count && metric("fail") == 0 &&
                listOf("cancelled", "skipped", "todo").all { metric(it) == 0 }
        }
    }
    if (session.command.substringBefore(" --") != "moon test") return null
    val summary = lines.map { it.trim() }.filter { it.startsWith("Total tests:") }.singleOrNull() ?: return null
    val (total, passed, failed) = moonSummary.matchEntire(summary)?.destructured ?: return null
    return total.toIntOrNull()?.takeIf { it > 0 && passed.toIntOrNull() == it && failed == "0" }
}
