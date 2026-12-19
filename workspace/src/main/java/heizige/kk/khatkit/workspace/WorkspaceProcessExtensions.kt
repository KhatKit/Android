package heizige.kk.khatkit.workspace

import java.io.ByteArrayOutputStream
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

/**
 * Give the process its own session where the host supplies setsid. PRoot's own
 * --kill-on-exit remains necessary on Android hosts without that executable.
 */
internal fun isolatedWorkspaceCommand(command: List<String>): List<String> {
    val setsid = listOf("/system/bin/setsid", "/usr/bin/setsid", "/bin/setsid")
        .firstOrNull { File(it).canExecute() }
    return if (setsid == null) command else listOf(setsid) + command
}

/**
 * Keep the command's shell alive until its ordinary background children have been stopped.
 * Otherwise a quick shell exit loses the parent identity before its tree can be inspected.
 * This protocol exists only for the current process; neither tokens nor PIDs are restored.
 */
internal class WorkspaceCommandCompletion(command: String) {
    private val marker = "\u001eKhatKit:${UUID.randomUUID()}:".toByteArray(Charsets.US_ASCII)
    private val pending = ByteArrayOutputStream(marker.size + 4)
    @Volatile var exitCode: Int? = null
        private set

    val guardedCommand: String = buildString {
        // eval parses the original command independently, including exit, exec and syntax errors.
        appendLine("( eval '${command.replace("'", "'\\''")}' )")
        appendLine("__khatkit_exit_code=\$?")
        appendLine("printf '\\036${String(marker, 1, marker.size - 1, Charsets.US_ASCII)}%s\\037' \"\$__khatkit_exit_code\" >&2")
        appendLine("while :; do sleep 60; done")
    }

    /** Strip only the random completion frame, preserving the command's stderr bytes. */
    fun consume(bytes: ByteArray, count: Int): ByteArray {
        val visible = ByteArrayOutputStream(count)
        for (index in 0 until count) {
            val value = bytes[index].toInt() and 0xff
            if (pending.size() == 0 && value != marker[0].toInt()) {
                visible.write(value)
                continue
            }
            pending.write(value)
            val candidate = pending.toByteArray()
            val prefixSize = minOf(candidate.size, marker.size)
            val prefixMatches = (0 until prefixSize).all { candidate[it] == marker[it] }
            if (prefixMatches && candidate.size <= marker.size) continue
            if (prefixMatches && value == 0x1f) {
                val code = String(candidate, marker.size, candidate.size - marker.size - 1, Charsets.US_ASCII)
                    .toIntOrNull()?.takeIf { it in 0..255 }
                if (code != null) {
                    exitCode = code
                    pending.reset()
                    continue
                }
            } else if (prefixMatches && candidate.size <= marker.size + 3 && value in 48..57) {
                continue
            }
            // The marker has no other RS byte, so retaining a final RS handles overlapping input.
            val retainStart = if (value == 0x1e) candidate.size - 1 else candidate.size
            visible.write(candidate, 0, retainStart)
            pending.reset()
            if (retainStart < candidate.size) pending.write(value)
        }
        return visible.toByteArray()
    }

    fun finish(): ByteArray = pending.toByteArray().also { pending.reset() }
}

internal data class OwnedProcess(
    val pid: Long,
    val startTime: String,
    val group: Long,
    val parent: Long,
    val session: Long,
)

internal fun processIdentity(pid: Long): OwnedProcess? = runCatching {
    // comm may contain spaces and parentheses; fields after its closing ')' are fixed.
    val fields = File("/proc/$pid/stat").readText().substringAfterLast(") ").split(' ')
    if (fields[0] == "Z" || fields[0] == "X") return null
    OwnedProcess(pid, fields[19], fields[2].toLong(), fields[1].toLong(), fields[3].toLong())
}.getOrNull()

private fun Process.workspacePid(): Long? = runCatching {
    (Process::class.java.getMethod("pid").invoke(this) as Number).toLong()
}.getOrNull()

private fun descendantsOf(pid: Long): List<OwnedProcess> {
    val found = linkedMapOf<Long, OwnedProcess>()
    fun visit(parent: Long) {
        val children = runCatching {
            File("/proc/$parent/task/$parent/children").readText().trim()
        }.getOrDefault("")
        children.split(Regex("\\s+")).mapNotNull(String::toLongOrNull).forEach { child ->
            if (child > 1 && child != pid && child !in found) {
                processIdentity(child)?.let {
                    found[child] = it
                    visit(child)
                }
            }
        }
    }
    visit(pid)
    return found.values.toList()
}

private fun isolatedGroupMembers(root: OwnedProcess?): List<OwnedProcess> {
    if (root == null || root.group != root.pid || root.pid <= 1 ||
        processIdentity(root.pid)?.startTime != root.startTime
    ) return emptyList()
    // A noninteractive subshell can orphan its `&` children when it exits. They remain
    // in this isolated group even though /proc/<guardian>/children no longer lists them.
    return File("/proc").listFiles().orEmpty().mapNotNull { entry ->
        entry.name.toLongOrNull()?.let(::processIdentity)
            ?.takeIf { it.pid != root.pid && it.group == root.group }
    }
}

private fun signalProcesses(signal: String, identities: List<OwnedProcess>, group: OwnedProcess?) {
    val kill = listOf("/system/bin/kill", "/bin/kill", "/usr/bin/kill")
        .firstOrNull { File(it).canExecute() } ?: return
    val targets = identities.filter { processIdentity(it.pid)?.startTime == it.startTime }
        .map { it.pid.toString() }.toMutableList()
    if (
        group != null && group.pid > 1 && group.group == group.pid &&
        processIdentity(group.pid)?.startTime == group.startTime
    ) {
        targets += "-${group.pid}"
    }
    if (targets.isEmpty()) return
    runCatching {
        ProcessBuilder(listOf(kill, "-$signal", "--") + targets)
            .redirectErrorStream(true)
            .start().apply {
                // kill output is tiny; closing it also avoids retaining pipe descriptors.
                inputStream.close()
                outputStream.close()
                if (!waitFor(500, TimeUnit.MILLISECONDS)) destroyForcibly()
            }
    }
}

/**
 * Stop only this live Process and identities captured from its descendant tree.
 * Never attach to a PID persisted by an earlier app process.
 */
internal fun Process.terminateWorkspaceTree() {
    val pid = workspacePid()
    val root = pid?.let(::processIdentity)
    val descendants = (pid?.let(::descendantsOf).orEmpty() + isolatedGroupMembers(root))
        .distinctBy { it.pid }.asReversed()
    signalProcesses("TERM", descendants, root)
    destroy()
    runCatching { waitFor(250, TimeUnit.MILLISECONDS) }
    signalProcesses("KILL", descendants, root)
    if (isAlive) destroyForcibly()
}
