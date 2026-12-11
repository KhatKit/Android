package heizige.kk.khatkit.workspace

import java.io.File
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

private data class OwnedProcess(val pid: Long, val startTime: String, val group: Long)

private fun processIdentity(pid: Long): OwnedProcess? = runCatching {
    // comm may contain spaces and parentheses; fields after its closing ')' are fixed.
    val fields = File("/proc/$pid/stat").readText().substringAfterLast(") ").split(' ')
    OwnedProcess(pid, fields[19], fields[2].toLong())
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
    val descendants = pid?.let(::descendantsOf).orEmpty().asReversed()
    signalProcesses("TERM", descendants, root)
    destroy()
    runCatching { waitFor(250, TimeUnit.MILLISECONDS) }
    signalProcesses("KILL", descendants, root)
    if (isAlive) destroyForcibly()
}
